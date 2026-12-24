package org.pianojockl.netmap.scan

import android.net.Network
import android.os.Build
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Binds scan sockets to the selected LAN network so local traffic does not
 * get routed through an active VPN / tun2socks interface (which can accept
 * every TCP connection locally and produce false-positive hosts/ports).
 *
 * When the platform denies the per-network bind (e.g. VPN lockdown), it falls
 * back to binding the socket to the Wi-Fi/Ethernet source address, which makes
 * the kernel pick the physical network even while a local VPN is active.
 */
interface SocketBinder {
    fun bind(socket: Socket): Boolean
    fun bind(socket: DatagramSocket): Boolean
    fun canBindTcp(): Boolean = true
    fun canBindUdp(): Boolean = true
    fun canBind(): Boolean = canBindTcp() && canBindUdp()

    companion object {
        val DEFAULT: SocketBinder = object : SocketBinder {
            override fun bind(socket: Socket): Boolean = true
            override fun bind(socket: DatagramSocket): Boolean = true
        }

        fun forNetworkHandle(handle: Long?, localIp: String? = null): SocketBinder {
            val network = if (handle != null && Build.VERSION.SDK_INT >= 28) {
                runCatching { Network.fromNetworkHandle(handle) }.getOrNull()
            } else {
                null
            }
            if (network == null && localIp == null) return DEFAULT
            return NetworkSocketBinder(network, localIp)
        }
    }
}

private class NetworkSocketBinder(
    private val network: Network?,
    private val localIp: String?,
) : SocketBinder {
    override fun bind(socket: Socket): Boolean {
        val net = network
        if (net != null && runCatching { net.bindSocket(socket) }.isSuccess) {
            return true
        }
        val ip = localIp ?: return false
        return runCatching { socket.bind(InetSocketAddress(ip, 0)) }.isSuccess
    }

    override fun bind(socket: DatagramSocket): Boolean {
        val net = network
        if (net != null && runCatching { net.bindSocket(socket) }.isSuccess) {
            return true
        }
        val ip = localIp ?: return false
        return runCatching { socket.bind(InetSocketAddress(ip, 0)) }.isSuccess
    }

    override fun canBindTcp(): Boolean {
        if (network == null && localIp == null) return true
        val socket = Socket()
        return try {
            bind(socket)
        } finally {
            runCatching { socket.close() }
        }
    }

    override fun canBindUdp(): Boolean {
        if (network == null && localIp == null) return true
        val socket = DatagramSocket(null)
        return try {
            bind(socket)
        } finally {
            runCatching { socket.close() }
        }
    }
}
