package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.domain.IpUtils
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

object WolPacket {
    fun build(mac: String?): ByteArray? {
        val normalized = IpUtils.normalizeMac(mac) ?: return null
        val macBytes = normalized.split(':').map { it.toInt(16).toByte() }
        if (macBytes.size != 6) return null
        val packet = ByteArray(6 + 16 * 6)
        for (index in 0 until 6) {
            packet[index] = 0xFF.toByte()
        }
        for (repeat in 0 until 16) {
            val offset = 6 + repeat * 6
            for (index in 0 until 6) {
                packet[offset + index] = macBytes[index]
            }
        }
        return packet
    }
}

class WolSender(
    private val broadcastAddress: String = "255.255.255.255",
    private val port: Int = 9,
    private val socketBinder: SocketBinder = SocketBinder.DEFAULT,
) {
    suspend fun send(mac: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val packet = WolPacket.build(mac) ?: error("Invalid MAC address")
            DatagramSocket(null).use { socket ->
                if (!socketBinder.bind(socket)) error("Could not bind to local network")
                socket.broadcast = true
                val address = InetAddress.getByName(broadcastAddress)
                socket.send(DatagramPacket(packet, packet.size, address, port))
            }
        }
    }
}
