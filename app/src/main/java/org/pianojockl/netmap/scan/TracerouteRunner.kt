package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.domain.TracerouteHop
import org.pianojockl.netmap.domain.TracerouteParser
import java.net.InetAddress
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class TracerouteRunner(
    private val defaultMaxHops: Int = 30,
    private val defaultTimeoutSeconds: Int = 1,
) {
    suspend fun trace(
        target: String,
        maxHops: Int = defaultMaxHops,
        timeoutSeconds: Int = defaultTimeoutSeconds,
        probesPerHop: Int = 1,
        onHop: (TracerouteHop) -> Unit,
    ): List<TracerouteHop> = withContext(Dispatchers.IO) {
        val resolvedIp = runCatching { InetAddress.getByName(target).hostAddress }.getOrNull()
        val hops = mutableListOf<TracerouteHop>()
        val dnsExecutor = Executors.newFixedThreadPool(2) { runnable ->
            Thread(runnable, "netmap-trace-dns").apply { isDaemon = true }
        }
        try {
            val probeCount = probesPerHop.coerceIn(1, 5)
            val maxTtl = maxHops.coerceIn(1, 64)
            val timeout = timeoutSeconds.coerceIn(1, 10)
            for (ttl in 1..maxTtl) {
                ensureActive()
                var chosenIp: String? = null
                var reached = false
                var allTimedOut = true
                val latencies = mutableListOf<Long>()
                for (probeIndex in 0 until probeCount) {
                    ensureActive()
                    val output = runPing(target, ttl, timeout)
                    val probe = TracerouteParser.parsePingOutput(output, ttl, resolvedIp)
                    if (!probe.hop.timedOut) {
                        allTimedOut = false
                    }
                    if (chosenIp == null && probe.hop.ip != null) {
                        chosenIp = probe.hop.ip
                    }
                    probe.hop.latencyMs?.let { latencies.add(it) }
                    if (probe.reached) {
                        reached = true
                    }
                }
                val minLatency = latencies.minOrNull()
                val hop = TracerouteHop(
                    ttl = ttl,
                    ip = chosenIp,
                    hostname = chosenIp?.let { reverseLookup(it, dnsExecutor) },
                    latencyMs = minLatency,
                    timedOut = allTimedOut || chosenIp == null,
                    isDestination = reached,
                    latenciesMs = latencies,
                )
                hops.add(hop)
                onHop(hop)
                if (reached) break
            }
        } finally {
            dnsExecutor.shutdownNow()
        }
        hops
    }

    private fun runPing(target: String, ttl: Int, timeoutSeconds: Int): String {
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

    private fun reverseLookup(ip: String, executor: ExecutorService): String? {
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
