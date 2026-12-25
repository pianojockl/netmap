package org.pianojockl.netmap.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkInterfacesFormatterTest {

    @Test
    fun formatsAndroidAndOsInterfaces() {
        val snapshot = NetworkInterfacesSnapshot(
            activeNetwork = AndroidNetworkInfo(
                handle = 42,
                isActive = true,
                transport = NetworkTransport.WIFI,
                interfaceName = "wlan0",
                ipv4Addresses = listOf("192.168.178.81/24"),
                gateway = "192.168.178.1",
                dnsServers = listOf("192.168.178.1"),
                hasInternet = true,
                isValidated = true,
            ),
            networks = listOf(
                AndroidNetworkInfo(
                    handle = 7,
                    isActive = false,
                    transport = NetworkTransport.VPN,
                    interfaceName = "tun0",
                    ipv4Addresses = listOf("10.111.222.1/24"),
                    hasVpn = true,
                    hasInternet = true,
                ),
            ),
            osInterfaces = listOf(
                OsNetworkInterface(
                    name = "wlan0",
                    index = 5,
                    isUp = true,
                    mtu = 1500,
                    hardwareAddress = "AA:BB:CC:DD:EE:FF",
                    addresses = listOf("192.168.178.81"),
                ),
                OsNetworkInterface(
                    name = "tun0",
                    index = 12,
                    isUp = true,
                    isVirtual = true,
                    mtu = 1500,
                    addresses = listOf("10.111.222.1"),
                ),
            ),
        )
        val text = NetworkInterfacesFormatter.format(snapshot)
        assertTrue(text.contains("Active network for NetMap:"))
        assertTrue(text.contains("transport=WIFI interface=wlan0 handle=42 flags=ACTIVE,INTERNET,VALIDATED"))
        assertTrue(text.contains("transport=VPN interface=tun0 handle=7 flags=VPN,INTERNET"))
        assertTrue(text.contains("wlan0 [interface 5] flags=UP mtu=1500"))
        assertTrue(text.contains("mac=AA:BB:CC:DD:EE:FF"))
        assertTrue(text.contains("tun0 [interface 12] flags=UP,VIRTUAL"))
    }
}
