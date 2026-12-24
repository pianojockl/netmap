package org.pianojockl.netmap.scan

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.pianojockl.netmap.domain.PingSummary

class PingRunnerTest {

    @Test
    fun computesSummaryAndReportsProgress() = runBlocking {
        val samples = ArrayDeque<Long?>(listOf(10L, null, 30L, 20L, null))
        val progress = mutableListOf<PingSummary>()
        val summary = PingRunner(
            sampleCount = 5,
            probe = { samples.removeFirst() },
        ).ping("192.0.2.1") { progress.add(it) }

        assertEquals(5, summary.sent)
        assertEquals(3, summary.received)
        assertEquals(10L, summary.minMs)
        assertEquals(20L, summary.avgMs)
        assertEquals(30L, summary.maxMs)
        assertEquals(40, summary.packetLossPercent)
        assertEquals(5, progress.size)
        assertEquals(1, progress.first().sent)
        assertEquals(summary, progress.last())
    }

    @Test
    fun allTimeoutsYieldCompletePacketLoss() = runBlocking {
        val summary = PingRunner(
            sampleCount = 4,
            probe = { null },
        ).ping("192.0.2.1")

        assertEquals(4, summary.sent)
        assertEquals(0, summary.received)
        assertNull(summary.avgMs)
        assertEquals(100, summary.packetLossPercent)
    }

    @Test
    fun parsesPingLatencyFormats() {
        assertEquals(12L, PingRunner.parsePingLatency("64 bytes from 8.8.8.8: time=12.3 ms"))
        assertEquals(1L, PingRunner.parsePingLatency("64 bytes from 8.8.8.8: time<1 ms"))
        assertEquals(0L, PingRunner.parsePingLatency("time=0.4 ms"))
        assertNull(PingRunner.parsePingLatency("Destination Host Unreachable"))
        assertNull(PingRunner.parsePingLatency(""))
    }
}
