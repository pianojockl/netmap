package org.pianojockl.netmap.scan

import java.net.InetAddress
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

interface HostnameResolver : AutoCloseable {
    fun resolve(ip: String): String?
    override fun close() = Unit
}

class DnsHostnameResolver(
    private val timeoutMs: Long = 400,
    threads: Int = 4,
) : HostnameResolver {
    private val executor: ExecutorService = Executors.newFixedThreadPool(threads) { runnable ->
        Thread(runnable, "netmap-dns").apply { isDaemon = true }
    }

    override fun resolve(ip: String): String? {
        val future = executor.submit(Callable {
            runCatching {
                val host = InetAddress.getByName(ip).canonicalHostName
                host.takeIf { it != ip && it.isNotBlank() }
            }.getOrNull()
        })
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            null
        } catch (_: Exception) {
            future.cancel(true)
            null
        }
    }

    override fun close() {
        executor.shutdownNow()
    }
}
