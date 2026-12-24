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
        val vpnActive: Boolean,
        val vpnCapturesLan: Boolean,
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

        val transport = when {
            caps == null -> NetworkTransport.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> NetworkTransport.BLUETOOTH
            else -> NetworkTransport.OTHER
        }

        val ipv4Link = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val localIp = (ipv4Link?.address as? Inet4Address)?.hostAddress
        val prefix = ipv4Link?.prefixLength
        val gateway = lp?.routes
            ?.asSequence()
            ?.filter { it.isDefaultRoute }
            ?.mapNotNull { (it.gateway as? Inet4Address)?.hostAddress }
            ?.firstOrNull { it.isNotBlank() && it != "0.0.0.0" }
            ?: lp?.routes
                ?.asSequence()
                ?.mapNotNull { (it.gateway as? Inet4Address)?.hostAddress }
                ?.firstOrNull { it.isNotBlank() && it != "0.0.0.0" }
        val dns = lp?.dnsServers
            ?.mapNotNull { (it as? Inet4Address)?.hostAddress }
            .orEmpty()
        val cidr = if (localIp != null && prefix != null) {
            IpUtils.cidrFor(localIp, prefix)
        } else {
            null
        }

        val handle = selected.network?.let { network ->
            runCatching { network.networkHandle }.getOrNull()
        }

        return NetworkSnapshot(
            transport = transport,
            interfaceName = lp?.interfaceName,
            localIp = localIp,
            prefixLength = prefix,
            gateway = gateway,
            dnsServers = dns,
            cidr = cidr,
            networkHandle = handle,
            vpnActive = selected.vpnActive,
            vpnCapturesLan = selected.vpnCapturesLan,
        )
    }

    private fun selectNetwork(cm: ConnectivityManager?): SelectedNetwork {
        if (cm == null) return SelectedNetwork(null, null, null, false, false)
        val active = cm.activeNetwork
        val candidates = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())
        val vpnActive = candidates.any { network ->
            runCatching {
                cm.getNetworkCapabilities(network)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }.getOrDefault(false)
        }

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

        // Prefer a real Wi-Fi/Ethernet LAN over a VPN tunnel interface, even if
        // the VPN is the active default network.
        val best = candidates
            .map { it to score(it) }
            .filter { it.second > -50 }
            .maxByOrNull { it.second }
            ?.first
        val chosen = best ?: active
        if (chosen == null) return SelectedNetwork(null, null, null, vpnActive, false)
        val chosenCapabilities = runCatching { cm.getNetworkCapabilities(chosen) }.getOrNull()
        val chosenLinkProperties = runCatching { cm.getLinkProperties(chosen) }.getOrNull()
        val localAddress = chosenLinkProperties?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }
            ?.address
        val gatewayAddress = chosenLinkProperties?.routes
            ?.firstOrNull { it.isDefaultRoute }
            ?.gateway
        val vpnCapturesLan = candidates.any { network ->
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                ?: return@any false
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@any false
            val routes = runCatching { cm.getLinkProperties(network)?.routes }
                .getOrNull()
                .orEmpty()
            val local = localAddress
            val gateway = gatewayAddress
            val matchesLocal = if (local != null) {
                routes.any { route -> runCatching { route.matches(local) }.getOrDefault(false) }
            } else {
                false
            }
            val matchesGateway = if (gateway != null) {
                routes.any { route -> runCatching { route.matches(gateway) }.getOrDefault(false) }
            } else {
                false
            }
            matchesLocal || matchesGateway
        }
        return SelectedNetwork(
            network = chosen,
            capabilities = chosenCapabilities,
            linkProperties = chosenLinkProperties,
            vpnActive = vpnActive,
            vpnCapturesLan = vpnCapturesLan,
        )
    }
}
