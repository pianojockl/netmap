package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PortProtocol
import org.pianojockl.netmap.domain.PortSpec
import org.pianojockl.netmap.domain.PortState
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.PortUnreachableException
import java.net.SocketTimeoutException

sealed interface UdpProbeOutcome {
    data object Response : UdpProbeOutcome
    data object Closed : UdpProbeOutcome
    data object Timeout : UdpProbeOutcome
    data object Failed : UdpProbeOutcome
}

fun interface UdpProbe {
    fun probe(address: InetAddress, port: Int, timeoutMs: Int): UdpProbeOutcome
}

class DefaultUdpProbe(
    private val socketBinder: SocketBinder = SocketBinder.DEFAULT,
) : UdpProbe {
    override fun probe(address: InetAddress, port: Int, timeoutMs: Int): UdpProbeOutcome {
        return try {
            DatagramSocket(null).use { socket ->
                if (!socketBinder.bind(socket)) {
                    UdpProbeOutcome.Failed
                } else {
                    socket.connect(address, port)
                    socket.soTimeout = timeoutMs
                    val payload = ByteArray(1)
                    socket.send(DatagramPacket(payload, payload.size))
                    val response = ByteArray(512)
                    socket.receive(DatagramPacket(response, response.size))
                    UdpProbeOutcome.Response
                }
            }
        } catch (_: PortUnreachableException) {
            UdpProbeOutcome.Closed
        } catch (_: SocketTimeoutException) {
            UdpProbeOutcome.Timeout
        } catch (e: IOException) {
            val message = e.message?.lowercase().orEmpty()
            if (message.contains("unreachable") || message.contains("refused")) {
                UdpProbeOutcome.Closed
            } else {
                UdpProbeOutcome.Failed
            }
        }
    }
}

class UdpScanner(
    private val concurrency: Int = 48,
    private val timeoutMs: Int = 350,
    private val probe: UdpProbe = DefaultUdpProbe(),
) {
    suspend fun scan(
        ip: String,
        ports: List<Int>,
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> },
        onResult: (OpenPort) -> Unit = {},
    ): List<OpenPort> = withContext(Dispatchers.IO) {
        val address = InetAddress.getByName(ip)
        scanPortsConcurrently(
            ports = ports,
            concurrency = concurrency,
            onProgress = onProgress,
            worker = { port -> scanPort(address, port) },
            onResult = onResult,
        ).sortedBy { it.port }
    }

    private fun scanPort(address: InetAddress, port: Int): OpenPort {
        val outcome = probe.probe(address, port, timeoutMs)
        val state = when (outcome) {
            UdpProbeOutcome.Response -> PortState.OPEN
            UdpProbeOutcome.Closed -> PortState.CLOSED
            UdpProbeOutcome.Timeout -> PortState.OPEN_OR_FILTERED
            UdpProbeOutcome.Failed -> PortState.TIMEOUT
        }
        return OpenPort(
            port = port,
            service = PortSpec.serviceName(port),
            protocol = PortProtocol.UDP,
            state = state,
        )
    }
}
