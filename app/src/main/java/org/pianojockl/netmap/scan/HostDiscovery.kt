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
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.IpRange
import org.pianojockl.netmap.domain.IpUtils
import org.pianojockl.netmap.domain.ScanProgress
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

class HostDiscovery(
    private val vendorDatabaseProvider: () -> VendorDatabase,
    private val concurrency: Int = 48,
    private val reachableTimeoutMs: Int = 450,
    private val tcpTimeoutMs: Int = 250,
) {
    private val probePorts = listOf(80, 443, 22, 445, 139, 53, 8080, 62078)

    private enum class TcpProbe {
        OPEN,
        REFUSED,
        TIMEOUT,
        FAILED,
    }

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
        val initialArp = withContext(Dispatchers.IO) { IpUtils.readArpTable() }
        val devices = Collections.synchronizedMap(LinkedHashMap<String, DiscoveredDevice>())
        val dnsExecutor = Executors.newFixedThreadPool(4) { runnable ->
            Thread(runnable, "netmap-dns").apply { isDaemon = true }
        }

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
                        val probed = probeHost(ip, gatewayIp, initialArp[ip], vendorDb, dnsExecutor)
                        ensureActive()
                        if (probed != null) {
                            publish(probed)
                        }
                        val done = scanned.incrementAndGet()
                        onProgress(ScanProgress(done, total, found.get(), ip))
                    }
                }
            }
            jobs.awaitAll()

            // Refresh the ARP table after probing: local neighbours that did
            // not answer ICMP/TCP may still have a valid MAC entry.
            val finalArp = withContext(Dispatchers.IO) { IpUtils.readArpTable() }
            for ((ip, mac) in finalArp) {
                if (!range.contains(ip)) continue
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
                    }
                } else {
                    val device = DiscoveredDevice(
                        ip = ip,
                        mac = mac,
                        vendor = vendorDb.lookup(mac),
                        hostname = null,
                        latencyMs = null,
                        openPorts = emptyList(),
                        isGateway = ip == gatewayIp,
                        foundViaArp = true,
                    )
                    publish(device)
                }
            }
        } finally {
            dnsExecutor.shutdownNow()
        }

        devices.values.sortedBy { IpUtils.ipToLong(it.ip) ?: 0L }
    }

    private fun probeHost(
        ip: String,
        gatewayIp: String?,
        knownMac: String?,
        vendorDb: VendorDatabase,
        dnsExecutor: ExecutorService,
    ): DiscoveredDevice? {
        val address = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        var latency: Long? = null
        var alive = false
        val openPorts = mutableListOf<Int>()

        val start = System.nanoTime()
        val reachable = runCatching { address.isReachable(reachableTimeoutMs) }.getOrDefault(false)
        if (reachable) {
            alive = true
            latency = elapsedMs(start)
        } else {
            for (port in probePorts) {
                val probeStart = System.nanoTime()
                when (tcpProbe(address, port, tcpTimeoutMs)) {
                    TcpProbe.OPEN -> {
                        alive = true
                        openPorts.add(port)
                        if (latency == null) latency = elapsedMs(probeStart)
                    }
                    TcpProbe.REFUSED -> {
                        alive = true
                        if (latency == null) latency = elapsedMs(probeStart)
                    }
                    TcpProbe.TIMEOUT, TcpProbe.FAILED -> Unit
                }
                if (alive) break
            }
        }

        if (!alive) return null

        return DiscoveredDevice(
            ip = ip,
            mac = knownMac,
            vendor = vendorDb.lookup(knownMac),
            hostname = reverseLookup(ip, dnsExecutor),
            latencyMs = latency,
            openPorts = openPorts,
            isGateway = ip == gatewayIp,
            foundViaArp = false,
        )
    }

    private fun tcpProbe(address: InetAddress, port: Int, timeoutMs: Int): TcpProbe {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(address, port), timeoutMs)
            }
            TcpProbe.OPEN
        } catch (e: ConnectException) {
            val message = e.message?.lowercase().orEmpty()
            if (message.contains("refused")) TcpProbe.REFUSED else TcpProbe.FAILED
        } catch (_: SocketTimeoutException) {
            TcpProbe.TIMEOUT
        } catch (_: IOException) {
            TcpProbe.FAILED
        } catch (_: Exception) {
            TcpProbe.FAILED
        }
    }

    private fun reverseLookup(ip: String, executor: ExecutorService): String? {
        val future = executor.submit(Callable {
            runCatching {
                val host = InetAddress.getByName(ip).canonicalHostName
                host.takeIf { it != ip && it.isNotBlank() }
            }.getOrNull()
        })
        return try {
            future.get(400, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            null
        } catch (_: Exception) {
            future.cancel(true)
            null
        }
    }

    private fun elapsedMs(startNanos: Long): Long =
        ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)
}
