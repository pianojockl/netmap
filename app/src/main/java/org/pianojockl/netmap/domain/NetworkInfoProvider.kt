package org.pianojockl.netmap.domain

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address

class NetworkInfoProvider(private val context: Context) {
    private data class SelectedNetwork(
        val network: Network?,
        val capabilities: NetworkCapabilities?,
        val linkProperties: LinkProperties?,
    )

    fun observe(): Flow<NetworkSnapshot> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(snapshot())
            close()
            awaitClose { }
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(snapshot())
            }

            override fun onLost(network: Network) {
                trySend(snapshot())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(snapshot())
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                trySend(snapshot())
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val registered = runCatching {
            cm.registerNetworkCallback(request, callback)
        }.isSuccess
        trySend(snapshot())
        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    fun snapshot(): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val selected = selectNetwork(cm)
        val caps = selected.capabilities
        val lp = selected.linkProperties

        val transport = networkTransport(caps)

        val ipv4Link = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val localIp = (ipv4Link?.address as? Inet4Address)?.hostAddress
        val prefix = ipv4Link?.prefixLength
        val gateway = gatewayOf(lp)
        val dns = lp?.dnsServers
            ?.mapNotNull { (it as? Inet4Address)?.hostAddress }
            .orEmpty()
        val cidr = if (localIp != null && prefix != null) {
            IpUtils.cidrFor(localIp, prefix)
        } else {
            null
        }

        return NetworkSnapshot(
            transport = transport,
            interfaceName = lp?.interfaceName,
            localIp = localIp,
            prefixLength = prefix,
            gateway = gateway,
            dnsServers = dns,
            cidr = cidr,
            networkHandle = selected.network?.let { network ->
                runCatching { network.networkHandle }.getOrNull()
            },
            isActive = selected.network != null && selected.network == cm?.activeNetwork,
        )
    }

    fun networkForHandle(handle: Long): Network? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        return runCatching {
            cm.allNetworks.orEmpty().firstOrNull { network ->
                runCatching { network.networkHandle }.getOrNull() == handle
            }
        }.getOrNull()
    }

    fun availableNetworks(): List<NetworkSnapshot> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return listOf(snapshot())
        val active = cm.activeNetwork
        val result = runCatching {
            cm.allNetworks.orEmpty().mapNotNull { network ->
                val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                    ?: return@mapNotNull null
                val lp = runCatching { cm.getLinkProperties(network) }.getOrNull()
                    ?: return@mapNotNull null
                val ipv4Link = lp.linkAddresses.firstOrNull { it.address is Inet4Address }
                    ?: return@mapNotNull null
                val localIp = (ipv4Link.address as? Inet4Address)?.hostAddress
                    ?: return@mapNotNull null
                val prefix = ipv4Link.prefixLength
                NetworkSnapshot(
                    transport = networkTransport(caps),
                    interfaceName = lp.interfaceName,
                    localIp = localIp,
                    prefixLength = prefix,
                    gateway = gatewayOf(lp),
                    dnsServers = lp.dnsServers.mapNotNull { it.hostAddress },
                    cidr = IpUtils.cidrFor(localIp, prefix),
                    networkHandle = runCatching { network.networkHandle }.getOrNull(),
                    isActive = network == active,
                )
            }
        }.getOrDefault(emptyList())
        if (result.isEmpty()) return listOf(snapshot())
        return result.sortedWith(
            compareByDescending<NetworkSnapshot> { networkScore(it) }
                .thenBy { it.interfaceName.orEmpty() },
        )
    }

    private fun networkScore(network: NetworkSnapshot): Int {
        var score = when (network.transport) {
            NetworkTransport.WIFI -> 50
            NetworkTransport.ETHERNET -> 40
            NetworkTransport.VPN -> -100
            NetworkTransport.CELLULAR -> 5
            else -> 10
        }
        if (network.isActive) score += 5
        return score
    }

    private fun selectNetwork(cm: ConnectivityManager?): SelectedNetwork {
        if (cm == null) return SelectedNetwork(null, null, null)
        val active = cm.activeNetwork
        val candidates = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())

        fun score(network: Network): Int {
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return -1000
            val lp = runCatching { cm.getLinkProperties(network) }.getOrNull() ?: return -1000
            if (lp.linkAddresses.none { it.address is Inet4Address }) return -1000
            var score = 0
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> score -= 100
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> score += 50
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> score += 40
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> score += 5
                else -> score += 10
            }
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) score += 10
            if (network == active) score += 5
            return score
        }

        // Prefer a real Wi-Fi/Ethernet LAN over a VPN tunnel interface for the
        // displayed local network.
        val best = candidates
            .map { it to score(it) }
            .filter { it.second > -50 }
            .maxByOrNull { it.second }
            ?.first
        val chosen = best ?: active
        if (chosen == null) return SelectedNetwork(null, null, null)
        return SelectedNetwork(
            network = chosen,
            capabilities = runCatching { cm.getNetworkCapabilities(chosen) }.getOrNull(),
            linkProperties = runCatching { cm.getLinkProperties(chosen) }.getOrNull(),
        )
    }

    companion object {
        fun networkTransport(caps: NetworkCapabilities?): NetworkTransport = when {
            caps == null -> NetworkTransport.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> NetworkTransport.BLUETOOTH
            else -> NetworkTransport.OTHER
        }

        fun gatewayOf(linkProperties: LinkProperties?): String? =
            linkProperties?.routes
                ?.asSequence()
                ?.filter { it.isDefaultRoute }
                ?.mapNotNull { (it.gateway as? Inet4Address)?.hostAddress }
                ?.firstOrNull { it.isNotBlank() && it != "0.0.0.0" }
                ?: linkProperties?.routes
                    ?.asSequence()
                    ?.mapNotNull { (it.gateway as? Inet4Address)?.hostAddress }
                    ?.firstOrNull { it.isNotBlank() && it != "0.0.0.0" }
    }
}
