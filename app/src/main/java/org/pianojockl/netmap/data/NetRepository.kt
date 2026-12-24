package org.pianojockl.netmap.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.data.history.HistoryDao
import org.pianojockl.netmap.data.history.ScanSessionEntity
import org.pianojockl.netmap.data.vendor.VendorDatabase
import org.pianojockl.netmap.domain.ArpTable
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.DiscoveredService
import org.pianojockl.netmap.domain.IpUtils
import org.pianojockl.netmap.domain.NetworkInfoProvider
import org.pianojockl.netmap.domain.NetworkSnapshot
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.ScanProgress
import org.pianojockl.netmap.domain.ScanResult
import org.pianojockl.netmap.domain.TargetParseResult
import org.pianojockl.netmap.domain.TracerouteHop
import org.pianojockl.netmap.scan.HostDiscovery
import org.pianojockl.netmap.scan.NsdScanner
import org.pianojockl.netmap.scan.PortScanner
import org.pianojockl.netmap.scan.TracerouteRunner
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

class NetRepository(
    context: Context,
    private val historyDao: HistoryDao,
    private val vendorDatabaseProvider: () -> VendorDatabase,
) {
    private val appContext = context.applicationContext
    private val networkInfoProvider = NetworkInfoProvider(appContext)
    private val hostDiscovery = HostDiscovery(vendorDatabaseProvider)
    private val portScanner = PortScanner()
    private val tracerouteRunner = TracerouteRunner()
    private val nsdScanner = NsdScanner(appContext)
    private val cachedDevices = ConcurrentHashMap<String, DiscoveredDevice>()

    fun networkSnapshot(): NetworkSnapshot = networkInfoProvider.snapshot()

    fun observeNetwork(): Flow<NetworkSnapshot> = networkInfoProvider.observe()

    fun observeHistory(): Flow<List<ScanSessionEntity>> = historyDao.observeSessions()

    suspend fun historySession(sessionId: Long): ScanSessionEntity? =
        historyDao.getSession(sessionId)

    suspend fun historyDevices(sessionId: Long): List<DiscoveredDevice> =
        historyDao.devicesForSession(sessionId)
            .map { it.toDiscoveredDevice() }
            .sortedBy { IpUtils.ipToLong(it.ip) ?: 0L }

    suspend fun scanNetwork(
        target: String,
        onProgress: (ScanProgress) -> Unit,
        onDevice: (DiscoveredDevice) -> Unit,
    ): ScanResult {
        val parsed = when (val result = IpUtils.parseTarget(target)) {
            is TargetParseResult.Success -> result
            is TargetParseResult.Failure -> throw IllegalArgumentException("Invalid target: ${result.error}")
        }
        val snapshot = networkInfoProvider.snapshot()
        val startedAt = System.currentTimeMillis()
        val devices = hostDiscovery.discover(
            range = parsed.range,
            gatewayIp = snapshot.gateway,
            onProgress = onProgress,
        ) { device ->
            cachedDevices[device.ip] = device
            onDevice(device)
        }
        val finishedAt = System.currentTimeMillis()
        val scanResult = ScanResult(
            network = parsed.normalized,
            startedAt = startedAt,
            finishedAt = finishedAt,
            devices = devices,
        )
        try {
            historyDao.saveScan(
                session = ScanSessionEntity(
                    network = parsed.normalized,
                    startedAt = startedAt,
                    finishedAt = finishedAt,
                    deviceCount = devices.size,
                ),
                devices = devices,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // History is best-effort; the scan result is still returned.
        }
        return scanResult
    }

    fun cachedDevice(ip: String): DiscoveredDevice? = cachedDevices[ip]

    fun cacheDevices(devices: List<DiscoveredDevice>) {
        devices.forEach { device -> cachedDevices[device.ip] = device }
    }

    suspend fun enrichDevice(ip: String): DiscoveredDevice {
        val arp = withContext(Dispatchers.IO) { ArpTable.read() }
        val vendorDb = withContext(Dispatchers.IO) { vendorDatabaseProvider() }
        val existing = cachedDevices[ip]
        val mac = arp[ip] ?: existing?.mac
        val hostname = withContext(Dispatchers.IO) { reverseLookup(ip) } ?: existing?.hostname
        val updated = (existing ?: DiscoveredDevice(ip)).copy(
            mac = mac,
            vendor = vendorDb.lookup(mac),
            hostname = hostname,
        )
        cachedDevices[ip] = updated
        return updated
    }

    suspend fun scanPorts(
        ip: String,
        ports: List<Int>,
        onProgress: (Int, Int) -> Unit,
        onOpenPort: (OpenPort) -> Unit,
    ): List<OpenPort> {
        val open = portScanner.scan(ip, ports, onProgress, onOpenPort)
        cachedDevices[ip]?.let { device ->
            cachedDevices[ip] = device.copy(openPorts = open.map { it.port })
        }
        return open
    }

    suspend fun traceroute(
        target: String,
        onHop: (TracerouteHop) -> Unit,
    ): List<TracerouteHop> = tracerouteRunner.trace(target, onHop)

    fun discoverServices(): Flow<DiscoveredService> = nsdScanner.discover()

    suspend fun deleteSession(id: Long) = historyDao.deleteSession(id)

    suspend fun clearHistory() = historyDao.clearAll()

    private fun reverseLookup(ip: String): String? =
        runCatching {
            val host = InetAddress.getByName(ip).canonicalHostName
            host.takeIf { it != ip && it.isNotBlank() }
        }.getOrNull()
}
