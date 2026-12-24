package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PortProtocol
import org.pianojockl.netmap.domain.PortSpec
import org.pianojockl.netmap.domain.PortState
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

class PortScanner(
    private val concurrency: Int = 64,
    private val timeoutMs: Int = 350,
    private val bannerTimeoutMs: Int = 300,
    private val socketBinder: SocketBinder = SocketBinder.DEFAULT,
    private val portVerifier: ((InetAddress, Int) -> Boolean)? = null,
) {
    suspend fun scan(
        ip: String,
        ports: List<Int>,
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> },
        onOpenPort: (OpenPort) -> Unit = {},
    ): List<OpenPort> = withContext(Dispatchers.IO) {
        val address = InetAddress.getByName(ip)
        scanPortsConcurrently(
            ports = ports,
            concurrency = concurrency,
            onProgress = onProgress,
            worker = { port -> probeTcp(address, port) },
            onResult = onOpenPort,
        ).sortedBy { it.port }
    }

    private fun probeTcp(address: InetAddress, port: Int): OpenPort? {
        val start = System.nanoTime()
        val socket = Socket()
        val connected = try {
            if (!socketBinder.bind(socket)) {
                false
            } else {
                socket.connect(InetSocketAddress(address, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        } finally {
            runCatching { socket.close() }
        }
        if (!connected) return null
        if (portVerifier != null && !portVerifier(address, port)) return null
        return OpenPort(
            port = port,
            service = PortSpec.serviceName(port),
            banner = grabBanner(address, port),
            latencyMs = elapsedMs(start),
            protocol = PortProtocol.TCP,
            state = PortState.OPEN,
        )
    }

    private fun grabBanner(address: InetAddress, port: Int): String? {
        if (port in NO_BANNER_PORTS) return null
        return runCatching {
            Socket().use { socket ->
                if (!socketBinder.bind(socket)) return@use null
                socket.connect(InetSocketAddress(address, port), timeoutMs)
                socket.soTimeout = bannerTimeoutMs
                if (port in HTTP_PORTS) {
                    val request = "HEAD / HTTP/1.0\r\nHost: ${address.hostAddress}\r\nUser-Agent: NetMap\r\n\r\n"
                    socket.getOutputStream().write(request.toByteArray(Charsets.ISO_8859_1))
                    socket.getOutputStream().flush()
                }
                val reader = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val first = reader.readLine()?.trim()
                if (first.isNullOrEmpty()) return@use null
                if (port in HTTP_PORTS) {
                    val serverHeader = generateSequence {
                        runCatching { reader.readLine() }.getOrNull()
                    }
                        .take(20)
                        .takeWhile { it.isNotBlank() }
                        .firstOrNull { it.startsWith("Server:", ignoreCase = true) }
                        ?.trim()
                    if (serverHeader != null) {
                        "${first.take(100)} · ${serverHeader.take(80)}"
                    } else {
                        first.take(140)
                    }
                } else {
                    first.take(140)
                }
            }
        }.getOrNull()
    }

    private fun elapsedMs(startNanos: Long): Long =
        ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)

    companion object {
        private val NO_BANNER_PORTS = setOf(443, 8443, 465, 993, 995, 636)
        private val HTTP_PORTS = setOf(80, 8000, 8008, 8080, 8081, 8086, 8888, 9000)
    }
}
