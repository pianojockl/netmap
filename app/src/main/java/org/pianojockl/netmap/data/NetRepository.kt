package org.pianojockl.netmap.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.data.history.HistoryDao
import org.pianojockl.netmap.data.history.ScanSessionEntity
import org.pianojockl.netmap.data.vendor.VendorDatabase
import org.pianojockl.netmap.domain.ArpTable
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.DiscoveredService
import org.pianojockl.netmap.domain.IpUtils
import org.pianojockl.netmap.domain.NetworkInfoProvider
import org.pianojockl.netmap.domain.NetworkInterfacesSnapshot
import org.pianojockl.netmap.domain.NetworkSnapshot
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PingSummary
import org.pianojockl.netmap.domain.PortProtocol
import org.pianojockl.netmap.domain.PortState
import org.pianojockl.netmap.domain.ScanProgress
import org.pianojockl.netmap.domain.ScanResult
import org.pianojockl.netmap.domain.TargetParseResult
import org.pianojockl.netmap.domain.TracerouteHop
import org.pianojockl.netmap.scan.HostDiscovery
import org.pianojockl.netmap.scan.NsdScanner
import org.pianojockl.netmap.scan.PingRunner
import org.pianojockl.netmap.scan.PortScanner
import org.pianojockl.netmap.scan.TracerouteRunner
import org.pianojockl.netmap.scan.UdpScanner
import org.pianojockl.netmap.scan.WolSender
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

class InterfaceBindingException(
    val interfaceName: String?,
) : Exception("Could not bind to selected network interface")

class NetRepository(
    context: Context,
    private val historyDao: HistoryDao,
    private val vendorDatabaseProvider: () -> VendorDatabase,
) {
    private val appContext = context.applicationContext
    private val networkInfoProvider = NetworkInfoProvider(appContext)
    private val networkInterfacesProvider = NetworkInterfacesProvider(appContext)
    private val tracerouteRunner = TracerouteRunner()
    private val nsdScanner = NsdScanner(appContext)
    private val cachedDevices = ConcurrentHashMap<String, DiscoveredDevice>()
    private val networkBindingMutex = Mutex()

    @Volatile
    private var preferredNetwork: NetworkSnapshot? = null

    fun networkSnapshot(): NetworkSnapshot = networkInfoProvider.snapshot()

    fun availableNetworks(): List<NetworkSnapshot> = networkInfoProvider.availableNetworks()

    fun selectPreferredNetwork(network: NetworkSnapshot?) {
        preferredNetwork = network
    }

    fun networkInterfacesSnapshot(): NetworkInterfacesSnapshot =
        networkInterfacesProvider.snapshot()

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
        val selected = preferredNetwork ?: networkInfoProvider.snapshot()
        val discovery = HostDiscovery(vendorDatabaseProvider)
        val startedAt = System.currentTimeMillis()
        val devices = withPreferredNetwork {
            discovery.discover(
                range = parsed.range,
                gatewayIp = selected.gateway,
                onProgress = onProgress,
            ) { device ->
                cachedDevices[device.ip] = device
                onDevice(device)
            }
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
        val results = withPreferredNetwork {
            when (protocol) {
                PortProtocol.TCP -> PortScanner().scan(ip, ports, onProgress, onResult)
                PortProtocol.UDP -> UdpScanner().scan(ip, ports, onProgress, onResult)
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
    ): PingSummary = withPreferredNetwork {
        PingRunner().ping(host, onProgress)
    }

    suspend fun wakeOnLan(mac: String): Result<Unit> = withPreferredNetwork {
        WolSender().send(mac)
    }

    suspend fun traceroute(
        target: String,
        maxHops: Int = 30,
        timeoutSeconds: Int = 1,
        probesPerHop: Int = 1,
        onHop: (TracerouteHop) -> Unit,
    ): List<TracerouteHop> = withPreferredNetwork {
        tracerouteRunner.trace(
            target = target,
            maxHops = maxHops,
            timeoutSeconds = timeoutSeconds,
            probesPerHop = probesPerHop,
            onHop = onHop,
        )
    }

    private suspend fun <T> withPreferredNetwork(block: suspend () -> T): T =
        networkBindingMutex.withLock {
            val selected = preferredNetwork
            val handle = selected?.networkHandle
            if (selected == null ||
                selected.isActive ||
                handle == null ||
                Build.VERSION.SDK_INT < 23
            ) {
                return@withLock block()
            }
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@withLock block()
            // Use the actual Network object from ConnectivityManager rather
            // than reconstructing it from a handle string.
            val network = networkInfoProvider.networkForHandle(handle)
                ?: if (Build.VERSION.SDK_INT >= 28) {
                    runCatching { Network.fromNetworkHandle(handle) }.getOrNull()
                } else {
                    null
                } ?: throw InterfaceBindingException(selected.interfaceName)
            val bound = runCatching { cm.bindProcessToNetwork(network) }.getOrDefault(false)
            if (!bound) {
                // Some VPN setups (e.g. RethinkDNS "Exclude Private IPs")
                // already route the LAN directly through the default network.
                if (selected.gateway != null && gatewayReachable(selected.gateway)) {
                    return@withLock block()
                }
                throw InterfaceBindingException(selected.interfaceName)
            }
            try {
                block()
            } finally {
                runCatching { cm.bindProcessToNetwork(null) }
            }
        }

    private suspend fun gatewayReachable(gateway: String): Boolean = withContext(Dispatchers.IO) {
        val args = listOf("-c", "1", "-W", "1", gateway)
        val commands = listOf(
            listOf("ping") + args,
            listOf("/system/bin/ping") + args,
        )
        for (command in commands) {
            val output = runCatching {
                val process = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
                val finished = process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                }
                process.inputStream.bufferedReader().use { it.readText() }
            }.getOrNull().orEmpty()
            if (output.contains("bytes from") || output.contains("time=") || output.contains("time<")) {
                return@withContext true
            }
        }
        false
    }

    fun discoverServices(): Flow<DiscoveredService> = nsdScanner.discover()

    suspend fun deleteSession(id: Long) = historyDao.deleteSession(id)

    suspend fun clearHistory() = historyDao.clearAll()

    private fun reverseLookup(ip: String): String? =
        runCatching {
            val host = InetAddress.getByName(ip).canonicalHostName
            host.takeIf { it != ip && it.isNotBlank() }
        }.getOrNull()
}
