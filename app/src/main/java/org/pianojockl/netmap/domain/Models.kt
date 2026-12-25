package org.pianojockl.netmap.domain

enum class NetworkTransport {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    BLUETOOTH,
    OTHER,
    NONE,
}

data class NetworkSnapshot(
    val transport: NetworkTransport = NetworkTransport.NONE,
    val interfaceName: String? = null,
    val localIp: String? = null,
    val prefixLength: Int? = null,
    val gateway: String? = null,
    val dnsServers: List<String> = emptyList(),
    val cidr: String? = null,
    val networkHandle: Long? = null,
    val isActive: Boolean = false,
)

data class AndroidNetworkInfo(
    val handle: Long? = null,
    val isActive: Boolean = false,
    val transport: NetworkTransport = NetworkTransport.OTHER,
    val interfaceName: String? = null,
    val ipv4Addresses: List<String> = emptyList(),
    val ipv6Addresses: List<String> = emptyList(),
    val gateway: String? = null,
    val dnsServers: List<String> = emptyList(),
    val routes: List<String> = emptyList(),
    val hasInternet: Boolean = false,
    val hasVpn: Boolean = false,
    val isValidated: Boolean = false,
)

data class OsNetworkInterface(
    val name: String,
    val displayName: String? = null,
    val index: Int = 0,
    val isUp: Boolean = false,
    val isLoopback: Boolean = false,
    val isVirtual: Boolean = false,
    val isPointToPoint: Boolean = false,
    val supportsMulticast: Boolean = false,
    val mtu: Int = 0,
    val hardwareAddress: String? = null,
    val addresses: List<String> = emptyList(),
)

data class NetworkInterfacesSnapshot(
    val activeNetwork: AndroidNetworkInfo? = null,
    val networks: List<AndroidNetworkInfo> = emptyList(),
    val osInterfaces: List<OsNetworkInterface> = emptyList(),
)

data class DiscoveredDevice(
    val ip: String,
    val mac: String? = null,
    val vendor: String? = null,
    val hostname: String? = null,
    val latencyMs: Long? = null,
    val openPorts: List<Int> = emptyList(),
    val isGateway: Boolean = false,
    val foundViaArp: Boolean = false,
)

enum class PortProtocol {
    TCP,
    UDP,
}

enum class PortState {
    OPEN,
    CLOSED,
    OPEN_OR_FILTERED,
    TIMEOUT,
}

data class OpenPort(
    val port: Int,
    val service: String,
    val banner: String? = null,
    val latencyMs: Long? = null,
    val protocol: PortProtocol = PortProtocol.TCP,
    val state: PortState = PortState.OPEN,
)

data class PingSummary(
    val sent: Int = 0,
    val received: Int = 0,
    val minMs: Long? = null,
    val avgMs: Long? = null,
    val maxMs: Long? = null,
) {
    val packetLossPercent: Int
        get() = if (sent <= 0) 0 else ((sent - received) * 100 / sent)
}

data class ScanProgress(
    val scanned: Int = 0,
    val total: Int = 0,
    val found: Int = 0,
    val currentIp: String? = null,
) {
    val fraction: Float
        get() = if (total <= 0) 0f else scanned.toFloat() / total.toFloat()
}

data class ScanResult(
    val network: String,
    val startedAt: Long,
    val finishedAt: Long,
    val devices: List<DiscoveredDevice>,
)

data class TracerouteHop(
    val ttl: Int,
    val ip: String?,
    val hostname: String? = null,
    val latencyMs: Long? = null,
    val timedOut: Boolean = false,
    val isDestination: Boolean = false,
    val latenciesMs: List<Long> = emptyList(),
) {
    val minLatencyMs: Long?
        get() = latenciesMs.minOrNull() ?: latencyMs

    val avgLatencyMs: Long?
        get() = latenciesMs.takeIf { it.isNotEmpty() }?.average()?.toLong() ?: latencyMs
}

data class PingProbeResult(
    val hop: TracerouteHop,
    val reached: Boolean,
)

data class DiscoveredService(
    val name: String,
    val type: String,
    val host: String? = null,
    val port: Int? = null,
    val addresses: List<String> = emptyList(),
)

enum class TargetError {
    EMPTY,
    INVALID,
    TOO_LARGE,
}

sealed interface TargetParseResult {
    data class Success(
        val range: IpRange,
        val normalized: String,
    ) : TargetParseResult

    data class Failure(
        val error: TargetError,
    ) : TargetParseResult
}
