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
class SocketBinder private constructor(
    private val network: Network?,
    private val localIp: String?,
) {
    fun bind(socket: Socket): Boolean = bindSocketInternal(socket)

    fun bind(socket: DatagramSocket): Boolean = bindDatagramInternal(socket)

    fun canBind(): Boolean {
        if (network == null && localIp == null) return true
        val tcpSocket = Socket()
        val tcpOk = try {
            bindSocketInternal(tcpSocket)
        } finally {
            runCatching { tcpSocket.close() }
        }
        val dgramSocket = DatagramSocket()
        val udpOk = try {
            bindDatagramInternal(dgramSocket)
        } finally {
            runCatching { dgramSocket.close() }
        }
        return tcpOk && udpOk
    }

    private fun bindSocketInternal(socket: Socket): Boolean {
        val ip = localIp
        if (ip != null && runCatching { socket.bind(InetSocketAddress(ip, 0)) }.isSuccess) {
            return true
        }
        val net = network ?: return false
        return runCatching { net.bindSocket(socket) }.isSuccess
    }

    private fun bindDatagramInternal(socket: DatagramSocket): Boolean {
        val ip = localIp
        if (ip != null && runCatching { socket.bind(InetSocketAddress(ip, 0)) }.isSuccess) {
            return true
        }
        val net = network ?: return false
        return runCatching { net.bindSocket(socket) }.isSuccess
    }

    companion object {
        val DEFAULT: SocketBinder = SocketBinder(null, null)

        fun forNetworkHandle(handle: Long?, localIp: String? = null): SocketBinder {
            val network = if (handle != null && Build.VERSION.SDK_INT >= 28) {
                runCatching { Network.fromNetworkHandle(handle) }.getOrNull()
            } else {
                null
            }
            if (network == null && localIp == null) return DEFAULT
            return SocketBinder(network, localIp)
        }
    }
}
