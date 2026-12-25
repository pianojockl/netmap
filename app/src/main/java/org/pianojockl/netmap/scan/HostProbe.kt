package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

data class ProbeObservation(
    val latencyMs: Long? = null,
    val openPorts: List<Int> = emptyList(),
)

interface HostProbe {
    suspend fun probe(ip: String): ProbeObservation?
}

class DefaultHostProbe(
    private val reachableTimeoutMs: Int = 350,
    private val tcpTimeoutMs: Int = 200,
    private val probePorts: List<Int> = DEFAULT_PROBE_PORTS,
) : HostProbe {
    private enum class TcpState {
        OPEN,
        REFUSED,
        TIMEOUT,
        FAILED,
    }

    private data class TcpResult(
        val port: Int,
        val state: TcpState,
        val latencyMs: Long,
    )

    override suspend fun probe(ip: String): ProbeObservation? = withContext(Dispatchers.IO) {
        val address = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return@withContext null
        coroutineScope {
            val reachableDeferred = async {
                val start = System.nanoTime()
                val reachable = runCatching {
                    address.isReachable(reachableTimeoutMs)
                }.getOrDefault(false)
                if (reachable) elapsedMs(start) else null
            }
            val tcpDeferred = probePorts.map { port ->
                async { probeTcp(address, port, tcpTimeoutMs) }
            }
            val reachableLatency = reachableDeferred.await()
            val tcpResults = tcpDeferred.awaitAll()
            val openPorts = tcpResults
                .filter { it.state == TcpState.OPEN }
                .map { it.port }
                .sorted()
            val hasRefused = tcpResults.any { it.state == TcpState.REFUSED }
            if (reachableLatency == null && openPorts.isEmpty() && !hasRefused) {
                return@coroutineScope null
            }
            val tcpLatency = tcpResults
                .filter { it.state == TcpState.OPEN || it.state == TcpState.REFUSED }
                .minOfOrNull { it.latencyMs }
            ProbeObservation(
                latencyMs = reachableLatency ?: tcpLatency,
                openPorts = openPorts,
            )
        }
    }

    private fun probeTcp(address: InetAddress, port: Int, timeoutMs: Int): TcpResult {
        val start = System.nanoTime()
        val state = try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(address, port), timeoutMs)
            }
            TcpState.OPEN
        } catch (e: ConnectException) {
            val message = e.message?.lowercase().orEmpty()
            if (message.contains("refused")) TcpState.REFUSED else TcpState.FAILED
        } catch (_: SocketTimeoutException) {
            TcpState.TIMEOUT
        } catch (_: IOException) {
            TcpState.FAILED
        } catch (_: Exception) {
            TcpState.FAILED
        }
        return TcpResult(port, state, elapsedMs(start))
    }

    private fun elapsedMs(startNanos: Long): Long =
        ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)

    companion object {
        val DEFAULT_PROBE_PORTS = listOf(80, 443, 22, 445, 139)
    }
}
