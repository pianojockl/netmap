package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.pianojockl.netmap.domain.OpenPort
import org.pianojockl.netmap.domain.PortSpec
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class PortScanner(
    private val concurrency: Int = 64,
    private val timeoutMs: Int = 350,
    private val bannerTimeoutMs: Int = 300,
) {
    suspend fun scan(
        ip: String,
        ports: List<Int>,
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> },
        onOpenPort: (OpenPort) -> Unit = {},
    ): List<OpenPort> = coroutineScope {
        val address = InetAddress.getByName(ip)
        val semaphore = Semaphore(concurrency)
        val scanned = AtomicInteger(0)
        val total = ports.size
        val open = Collections.synchronizedList(mutableListOf<OpenPort>())

        val jobs = ports.map { port ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val start = System.nanoTime()
                    val isOpen = runCatching {
                        Socket().use { socket ->
                            socket.connect(InetSocketAddress(address, port), timeoutMs)
                            true
                        }
                    }.getOrDefault(false)
                    ensureActive()
                    val done = scanned.incrementAndGet()
                    if (isOpen) {
                        val result = OpenPort(
                            port = port,
                            service = PortSpec.serviceName(port),
                            banner = grabBanner(address, port),
                            latencyMs = elapsedMs(start),
                        )
                        open.add(result)
                        onOpenPort(result)
                    }
                    onProgress(done, total)
                }
            }
        }
        jobs.awaitAll()
        open.sortedBy { it.port }
    }

    private fun grabBanner(address: InetAddress, port: Int): String? {
        if (port in NO_BANNER_PORTS) return null
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(address, port), timeoutMs)
                socket.soTimeout = bannerTimeoutMs
                if (port in HTTP_PORTS) {
                    val request = "HEAD / HTTP/1.0\r\nHost: ${address.hostAddress}\r\n\r\n"
                    socket.getOutputStream().write(request.toByteArray(Charsets.ISO_8859_1))
                    socket.getOutputStream().flush()
                }
                val reader = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val line = reader.readLine()?.trim()
                line?.takeIf { it.isNotEmpty() }?.take(140)
            }
        }.getOrNull()
    }

    private fun elapsedMs(startNanos: Long): Long =
        ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(0L)

    companion object {
        private val NO_BANNER_PORTS = setOf(443, 8443, 465, 993, 995, 636)
        private val HTTP_PORTS = setOf(80, 8000, 8008, 8080, 8081, 8888, 9000)
    }
}
