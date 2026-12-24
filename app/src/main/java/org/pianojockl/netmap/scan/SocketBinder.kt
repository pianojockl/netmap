package org.pianojockl.netmap.scan

import android.net.Network
import android.os.Build
import java.net.DatagramSocket
import java.net.Socket

/**
 * Binds scan sockets to the selected LAN network so local traffic does not
 * get routed through an active VPN / tun2socks interface (which can accept
 * every TCP connection locally and produce false-positive hosts/ports).
 */
interface SocketBinder {
    fun bind(socket: Socket): Boolean
    fun bind(socket: DatagramSocket): Boolean

    companion object {
        val DEFAULT: SocketBinder = object : SocketBinder {
            override fun bind(socket: Socket): Boolean = true
            override fun bind(socket: DatagramSocket): Boolean = true
        }

        fun forNetworkHandle(handle: Long?): SocketBinder {
            if (handle == null) return DEFAULT
            val network = if (Build.VERSION.SDK_INT >= 28) {
                runCatching { Network.fromNetworkHandle(handle) }.getOrNull()
            } else {
                null
            } ?: return DEFAULT
            return object : SocketBinder {
                override fun bind(socket: Socket): Boolean =
                    runCatching { network.bindSocket(socket) }.isSuccess

                override fun bind(socket: DatagramSocket): Boolean =
                    runCatching { network.bindSocket(socket) }.isSuccess
            }
        }
    }
}
