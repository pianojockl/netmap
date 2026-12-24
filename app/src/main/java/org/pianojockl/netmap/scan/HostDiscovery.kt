package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.data.vendor.VendorDatabase
import org.pianojockl.netmap.domain.ArpTable
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.IpRange
import org.pianojockl.netmap.domain.IpUtils
import org.pianojockl.netmap.domain.ScanProgress
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class HostDiscovery(
    private val vendorDatabaseProvider: () -> VendorDatabase,
    private val probe: HostProbe = DefaultHostProbe(),
    private val arpReader: () -> Map<String, String> = { ArpTable.read() },
    private val hostnameResolverFactory: () -> HostnameResolver = { DnsHostnameResolver() },
    private val concurrency: Int = 48,
) {
    suspend fun discover(
        range: IpRange,
        gatewayIp: String?,
        onProgress: (ScanProgress) -> Unit,
        onDevice: (DiscoveredDevice) -> Unit,
    ): List<DiscoveredDevice> = coroutineScope {
        val ips = range.ips()
        val total = ips.size
        val scanned = AtomicInteger(0)
        val found = AtomicInteger(0)
        val vendorDb = withContext(Dispatchers.IO) { vendorDatabaseProvider() }
        val initialArp = withContext(Dispatchers.IO) { arpReader() }
        val devices = Collections.synchronizedMap(LinkedHashMap<String, DiscoveredDevice>())
        val hostnameResolver = hostnameResolverFactory()

        fun publish(device: DiscoveredDevice) {
            val existing = devices.put(device.ip, device)
            if (existing == null) {
                found.incrementAndGet()
            }
            onDevice(device)
        }

        try {
            val semaphore = Semaphore(concurrency)
            val jobs = ips.map { ip ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val observation = probe.probe(ip)
                        ensureActive()
                        if (observation != null) {
                            val mac = IpUtils.normalizeMac(initialArp[ip])
                            publish(
                                DiscoveredDevice(
                                    ip = ip,
                                    mac = mac,
                                    vendor = vendorDb.lookup(mac),
                                    hostname = hostnameResolver.resolve(ip),
                                    latencyMs = observation.latencyMs,
                                    openPorts = observation.openPorts,
                                    isGateway = ip == gatewayIp,
                                    foundViaArp = false,
                                ),
                            )
                        }
                        val done = scanned.incrementAndGet()
                        onProgress(ScanProgress(done, total, found.get(), ip))
                    }
                }
            }
            jobs.awaitAll()

            ensureActive()

            // Refresh the ARP table after probing: local neighbours that did
            // not answer ICMP/TCP may still have a valid MAC entry.
            val finalArp = withContext(Dispatchers.IO) { arpReader() }
            var arpChanged = false
            for ((ip, rawMac) in finalArp) {
                if (!range.contains(ip)) continue
                val mac = IpUtils.normalizeMac(rawMac) ?: continue
                val existing = devices[ip]
                if (existing != null) {
                    if (existing.mac == null) {
                        val updated = existing.copy(
                            mac = mac,
                            vendor = vendorDb.lookup(mac),
                            foundViaArp = existing.latencyMs == null && existing.openPorts.isEmpty(),
                        )
                        devices[ip] = updated
                        onDevice(updated)
                        arpChanged = true
                    }
                } else {
                    publish(
                        DiscoveredDevice(
                            ip = ip,
                            mac = mac,
                            vendor = vendorDb.lookup(mac),
                            hostname = null,
                            latencyMs = null,
                            openPorts = emptyList(),
                            isGateway = ip == gatewayIp,
                            foundViaArp = true,
                        ),
                    )
                    arpChanged = true
                }
            }
            if (arpChanged) {
                onProgress(ScanProgress(total, total, found.get(), null))
            }
        } finally {
            hostnameResolver.close()
        }

        devices.values.sortedBy { IpUtils.ipToLong(it.ip) ?: 0L }
    }
}
