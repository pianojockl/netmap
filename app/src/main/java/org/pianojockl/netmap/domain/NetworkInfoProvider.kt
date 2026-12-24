package org.pianojockl.netmap.domain

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address

class NetworkInfoProvider(private val context: Context) {
    fun snapshot(): NetworkSnapshot {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = if (cm != null && network != null) cm.getNetworkCapabilities(network) else null
        val lp = if (cm != null && network != null) cm.getLinkProperties(network) else null

        val transport = when {
            caps == null -> NetworkTransport.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> NetworkTransport.BLUETOOTH
            else -> NetworkTransport.OTHER
        }

        val ipv4Link = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val localIp = (ipv4Link?.address as? Inet4Address)?.hostAddress
        val prefix = ipv4Link?.prefixLength
        val gateway = lp?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress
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
        )
    }
}
