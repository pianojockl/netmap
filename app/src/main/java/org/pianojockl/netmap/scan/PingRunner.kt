package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.domain.PingSummary
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

class PingRunner(
    private val sampleCount: Int = 5,
    private val timeoutSeconds: Int = 1,
    private val probe: suspend (String) -> Long? = { host -> systemPing(host, timeoutSeconds) },
) {
    suspend fun ping(
        host: String,
        onProgress: (PingSummary) -> Unit = {},
    ): PingSummary = withContext(Dispatchers.IO) {
        val latencies = mutableListOf<Long>()
        for (index in 0 until sampleCount) {
            ensureActive()
            val latency = probe(host)
            if (latency != null) {
                latencies.add(latency)
            }
            onProgress(buildSummary(sent = index + 1, latencies = latencies))
        }
        buildSummary(sent = sampleCount, latencies = latencies)
    }

    private fun buildSummary(sent: Int, latencies: List<Long>): PingSummary {
        if (latencies.isEmpty()) {
            return PingSummary(sent = sent, received = 0)
        }
        return PingSummary(
            sent = sent,
            received = latencies.size,
            minMs = latencies.minOrNull(),
            avgMs = latencies.average().roundToLong(),
            maxMs = latencies.maxOrNull(),
        )
    }

    companion object {
        private val timeRegex = Regex("""time[=<]\s*([0-9]+(?:\.[0-9]+)?)\s*ms""")

        fun parsePingLatency(output: String): Long? {
            val value = timeRegex.find(output)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
            return value.roundToLong().coerceAtLeast(0L)
        }

        private fun systemPing(host: String, timeoutSeconds: Int): Long? {
            val args = listOf("-c", "1", "-W", timeoutSeconds.toString(), host)
            val commands = listOf(
                listOf("ping") + args,
                listOf("/system/bin/ping") + args,
            )
            for (command in commands) {
                val output = runCatching {
                    val process = ProcessBuilder(command)
                        .redirectErrorStream(true)
                        .start()
                    val finished = process.waitFor((timeoutSeconds + 2).toLong(), TimeUnit.SECONDS)
                    if (!finished) {
                        process.destroyForcibly()
                    }
                    process.inputStream.bufferedReader().use { it.readText() }
                }.getOrNull()
                parsePingLatency(output.orEmpty())?.let { return it }
            }
            val fallbackStart = System.nanoTime()
            val reachable = runCatching {
                InetAddress.getByName(host).isReachable(minOf(timeoutSeconds * 1000, 500))
            }.getOrDefault(false)
            return if (reachable) {
                ((System.nanoTime() - fallbackStart) / 1_000_000L).coerceAtLeast(0L)
            } else {
                null
            }
        }
    }
}
