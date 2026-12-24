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
import org.pianojockl.netmap.domain.PingSummary
import org.pianojockl.netmap.domain.PortProtocol
import org.pianojockl.netmap.domain.PortState
import org.pianojockl.netmap.domain.ScanProgress
import org.pianojockl.netmap.domain.ScanResult
import org.pianojockl.netmap.domain.TargetParseResult
import org.pianojockl.netmap.domain.TracerouteHop
import org.pianojockl.netmap.scan.DefaultHostProbe
import org.pianojockl.netmap.scan.DefaultHostVerifier
import org.pianojockl.netmap.scan.DefaultUdpProbe
import org.pianojockl.netmap.scan.HostDiscovery
import org.pianojockl.netmap.scan.NsdScanner
import org.pianojockl.netmap.scan.PingRunner
import org.pianojockl.netmap.scan.PortScanner
import org.pianojockl.netmap.scan.PortVerifier
import org.pianojockl.netmap.scan.SocketBinder
import org.pianojockl.netmap.scan.SystemPing
import org.pianojockl.netmap.scan.TracerouteRunner
import org.pianojockl.netmap.scan.UdpScanner
import org.pianojockl.netmap.scan.VerifyingHostProbe
import org.pianojockl.netmap.scan.WolSender
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

class LocalNetworkBlockedException : Exception("Local network blocked by VPN")

class NetRepository(
    context: Context,
    private val historyDao: HistoryDao,
    private val vendorDatabaseProvider: () -> VendorDatabase,
) {
    private val appContext = context.applicationContext
    private val networkInfoProvider = NetworkInfoProvider(appContext)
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
        val lanCaptured = isLanCapturedByVpn(snapshot)
        val binder = SocketBinder.forNetworkHandle(snapshot.networkHandle, snapshot.localIp)
        val effectiveBinder = if (lanCaptured && binder.canBindTcp()) {
            binder
        } else {
            SocketBinder.DEFAULT
        }
        val baseProbe = DefaultHostProbe(
            socketBinder = effectiveBinder,
            useIcmp = !lanCaptured,
        )
        val probe = if (lanCaptured) {
            val arpSnapshot = withContext(Dispatchers.IO) { ArpTable.read() }
            VerifyingHostProbe(
                delegate = baseProbe,
                verifier = DefaultHostVerifier(
                    arpReader = { arpSnapshot },
                    socketBinder = effectiveBinder,
                ),
            )
        } else {
            baseProbe
        }
        val discovery = HostDiscovery(
            vendorDatabaseProvider = vendorDatabaseProvider,
            probe = probe,
        )
        val startedAt = System.currentTimeMillis()
        val devices = discovery.discover(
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
        protocol: PortProtocol = PortProtocol.TCP,
        onProgress: (Int, Int) -> Unit,
        onResult: (OpenPort) -> Unit,
    ): List<OpenPort> {
        val snapshot = networkInfoProvider.snapshot()
        val lanCaptured = isLanCapturedByVpn(snapshot)
        val binder = SocketBinder.forNetworkHandle(snapshot.networkHandle, snapshot.localIp)
        val results = when (protocol) {
            PortProtocol.TCP -> {
                val effectiveBinder = if (lanCaptured && binder.canBindTcp()) {
                    binder
                } else {
                    SocketBinder.DEFAULT
                }
                val verifier = if (lanCaptured) {
                    { address: InetAddress, port: Int ->
                        PortVerifier.verify(address, port, effectiveBinder)
                    }
                } else {
                    null
                }
                PortScanner(
                    socketBinder = effectiveBinder,
                    portVerifier = verifier,
                ).scan(ip, ports, onProgress, onResult)
            }
            PortProtocol.UDP -> {
                val effectiveBinder = if (lanCaptured && binder.canBindUdp()) {
                    binder
                } else {
                    SocketBinder.DEFAULT
                }
                UdpScanner(probe = DefaultUdpProbe(socketBinder = effectiveBinder))
                    .scan(ip, ports, onProgress, onResult)
            }
        }
        cachedDevices[ip]?.let { device ->
            val openPorts = if (protocol == PortProtocol.TCP) {
                results.filter { it.state == PortState.OPEN }.map { it.port }
            } else {
                (device.openPorts + results.filter { it.state == PortState.OPEN }.map { it.port })
                    .distinct()
                    .sorted()
            }
            cachedDevices[ip] = device.copy(openPorts = openPorts)
        }
        return results
    }

    suspend fun ping(
        host: String,
        onProgress: (PingSummary) -> Unit,
    ): PingSummary {
        val snapshot = networkInfoProvider.snapshot()
        val lanCaptured = isLanCapturedByVpn(snapshot)
        val binder = SocketBinder.forNetworkHandle(snapshot.networkHandle, snapshot.localIp)
        val effectiveBinder = if (lanCaptured && binder.canBindTcp()) {
            binder
        } else {
            SocketBinder.DEFAULT
        }
        return PingRunner(
            socketBinder = effectiveBinder,
            useSystemPing = true,
        ).ping(host, onProgress)
    }

    suspend fun wakeOnLan(mac: String): Result<Unit> {
        val snapshot = networkInfoProvider.snapshot()
        val lanCaptured = isLanCapturedByVpn(snapshot)
        val binder = SocketBinder.forNetworkHandle(snapshot.networkHandle, snapshot.localIp)
        val lanBinding = binder.canBindUdp()
        if (lanCaptured && !lanBinding) {
            return Result.failure(LocalNetworkBlockedException())
        }
        val effectiveBinder = if (lanBinding) binder else SocketBinder.DEFAULT
        return WolSender(socketBinder = effectiveBinder).send(mac)
    }

    private suspend fun isLanCapturedByVpn(snapshot: NetworkSnapshot): Boolean {
        if (!snapshot.vpnActive) return false
        if (!snapshot.vpnCapturesLan) return false
        val gateway = snapshot.gateway ?: return true
        return !withContext(Dispatchers.IO) { SystemPing.succeeds(gateway, timeoutSeconds = 1) }
    }

    suspend fun traceroute(
        target: String,
        maxHops: Int = 30,
        timeoutSeconds: Int = 1,
        probesPerHop: Int = 1,
        onHop: (TracerouteHop) -> Unit,
    ): List<TracerouteHop> = tracerouteRunner.trace(
        target = target,
        maxHops = maxHops,
        timeoutSeconds = timeoutSeconds,
        probesPerHop = probesPerHop,
        onHop = onHop,
    )

    fun discoverServices(): Flow<DiscoveredService> = nsdScanner.discover()

    suspend fun deleteSession(id: Long) = historyDao.deleteSession(id)

    suspend fun clearHistory() = historyDao.clearAll()

    private fun reverseLookup(ip: String): String? =
        runCatching {
            val host = InetAddress.getByName(ip).canonicalHostName
            host.takeIf { it != ip && it.isNotBlank() }
        }.getOrNull()
}
