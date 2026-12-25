package org.pianojockl.netmap.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.pianojockl.netmap.domain.AndroidNetworkInfo
import org.pianojockl.netmap.domain.NetworkInfoProvider
import org.pianojockl.netmap.domain.NetworkInterfacesSnapshot
import org.pianojockl.netmap.domain.OsNetworkInterface
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.NetworkInterface

class NetworkInterfacesProvider(context: Context) {
    private val appContext = context.applicationContext

    fun snapshot(): NetworkInterfacesSnapshot {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val networks = if (cm == null) {
            emptyList()
        } else {
            runCatching {
                cm.allNetworks.orEmpty().mapNotNull { network ->
                    buildNetworkInfo(cm, network, network == active)
                }
            }.getOrDefault(emptyList())
        }.sortedWith(
            compareByDescending<AndroidNetworkInfo> { it.isActive }
                .thenBy { it.transport.ordinal }
                .thenBy { it.interfaceName.orEmpty() },
        )
        val activeInfo = networks.firstOrNull { it.isActive }
        val osInterfaces = runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            if (interfaces == null) {
                emptyList()
            } else {
                enumerationToList(interfaces).map { buildOsInterface(it) }
            }
        }.getOrDefault(emptyList()).sortedWith(
            compareByDescending<OsNetworkInterface> { it.isUp && !it.isLoopback }
                .thenBy { it.isLoopback }
                .thenBy { it.name },
        )
        return NetworkInterfacesSnapshot(
            activeNetwork = activeInfo,
            networks = networks,
            osInterfaces = osInterfaces,
        )
    }

    private fun buildNetworkInfo(
        cm: ConnectivityManager,
        network: Network,
        isActive: Boolean,
    ): AndroidNetworkInfo? {
        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
        val lp = runCatching { cm.getLinkProperties(network) }.getOrNull()
        if (caps == null && lp == null) return null
        val ipv4 = lp?.linkAddresses.orEmpty()
            .filter { it.address is Inet4Address }
            .map { "${it.address.hostAddress}/${it.prefixLength}" }
        val ipv6 = lp?.linkAddresses.orEmpty()
            .filter { it.address is Inet6Address }
            .map { "${it.address.hostAddress}/${it.prefixLength}" }
        return AndroidNetworkInfo(
            handle = runCatching { network.networkHandle }.getOrNull(),
            isActive = isActive,
            transport = NetworkInfoProvider.networkTransport(caps),
            interfaceName = lp?.interfaceName,
            ipv4Addresses = ipv4,
            ipv6Addresses = ipv6,
            gateway = NetworkInfoProvider.gatewayOf(lp),
            dnsServers = lp?.dnsServers.orEmpty().mapNotNull { it.hostAddress },
            routes = lp?.routes.orEmpty().map { it.toString() },
            hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            hasVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
        )
    }

    private fun buildOsInterface(networkInterface: NetworkInterface): OsNetworkInterface {
        val hardware = runCatching {
            networkInterface.hardwareAddress
                ?.joinToString(":") { byte -> "%02X".format(byte.toInt() and 0xFF) }
        }.getOrNull()
        val addresses = runCatching {
            enumerationToList(networkInterface.inetAddresses)
                .mapNotNull { it.hostAddress }
                .sorted()
        }.getOrDefault(emptyList())
        return OsNetworkInterface(
            name = networkInterface.name,
            displayName = networkInterface.displayName,
            index = networkInterface.index,
            isUp = runCatching { networkInterface.isUp }.getOrDefault(false),
            isLoopback = runCatching { networkInterface.isLoopback }.getOrDefault(false),
            isVirtual = runCatching { networkInterface.isVirtual }.getOrDefault(false),
            isPointToPoint = runCatching { networkInterface.isPointToPoint }.getOrDefault(false),
            supportsMulticast = runCatching { networkInterface.supportsMulticast() }.getOrDefault(false),
            mtu = runCatching { networkInterface.mtu }.getOrDefault(0),
            hardwareAddress = hardware,
            addresses = addresses,
        )
    }

    private fun <T> enumerationToList(enumeration: java.util.Enumeration<T>): List<T> {
        val list = ArrayList<T>()
        while (enumeration.hasMoreElements()) {
            list.add(enumeration.nextElement())
        }
        return list
    }
}
