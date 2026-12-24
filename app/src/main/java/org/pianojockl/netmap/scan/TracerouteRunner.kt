package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.domain.TracerouteHop
import org.pianojockl.netmap.domain.TracerouteParser
import java.net.InetAddress
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class TracerouteRunner(
    private val maxHops: Int = 30,
    private val timeoutSeconds: Int = 1,
) {
    suspend fun trace(
        target: String,
        onHop: (TracerouteHop) -> Unit,
    ): List<TracerouteHop> = withContext(Dispatchers.IO) {
        val resolvedIp = runCatching { InetAddress.getByName(target).hostAddress }.getOrNull()
        val hops = mutableListOf<TracerouteHop>()
        val dnsExecutor = Executors.newFixedThreadPool(2) { runnable ->
            Thread(runnable, "netmap-trace-dns").apply { isDaemon = true }
        }
        try {
            for (ttl in 1..maxHops) {
                ensureActive()
                val output = runPing(target, ttl)
                val probe = TracerouteParser.parsePingOutput(output, ttl, resolvedIp)
                val hop = probe.hop.copy(
                    hostname = probe.hop.ip?.let { reverseLookup(it, dnsExecutor) },
                    isDestination = probe.reached,
                )
                hops.add(hop)
                onHop(hop)
                if (probe.reached) break
            }
        } finally {
            dnsExecutor.shutdownNow()
        }
        hops
    }

    private fun runPing(target: String, ttl: Int): String {
        val baseArgs = listOf(
            "-c", "1",
            "-W", timeoutSeconds.toString(),
            "-t", ttl.toString(),
            target,
        )
        val commands = listOf(
            listOf("ping") + baseArgs,
            listOf("/system/bin/ping") + baseArgs,
        )
        for (command in commands) {
            val output = runCatching {
                val process = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
                val finished = process.waitFor((timeoutSeconds + 3).toLong(), TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                }
                process.inputStream.bufferedReader().use { it.readText() }
            }.getOrNull()
            if (!output.isNullOrBlank()) return output
        }
        return ""
    }

    private fun reverseLookup(ip: String, executor: java.util.concurrent.ExecutorService): String? {
        val future = executor.submit(Callable {
            runCatching {
                val host = InetAddress.getByName(ip).canonicalHostName
                host.takeIf { it != ip && it.isNotBlank() }
            }.getOrNull()
        })
        return try {
            future.get(350, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            null
        } catch (_: Exception) {
            future.cancel(true)
            null
        }
    }
}
