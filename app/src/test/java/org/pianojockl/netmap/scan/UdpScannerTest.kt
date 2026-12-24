package org.pianojockl.netmap.scan

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pianojockl.netmap.domain.PortProtocol
import org.pianojockl.netmap.domain.PortState
import java.util.Collections

class UdpScannerTest {

    @Test
    fun mapsProbeOutcomesToPortStates() = runBlocking {
        val scanner = UdpScanner(
            concurrency = 4,
            timeoutMs = 1,
            probe = UdpProbe { _, port, _ ->
                when (port) {
                    53 -> UdpProbeOutcome.Response
                    67 -> UdpProbeOutcome.Closed
                    123 -> UdpProbeOutcome.Timeout
                    else -> UdpProbeOutcome.Failed
                }
            },
        )
        val results = scanner.scan("192.0.2.1", listOf(53, 67, 123, 161))

        assertEquals(listOf(53, 67, 123, 161), results.map { it.port })
        assertEquals(
            listOf(
                PortState.OPEN,
                PortState.CLOSED,
                PortState.OPEN_OR_FILTERED,
                PortState.TIMEOUT,
            ),
            results.map { it.state },
        )
        assertTrue(results.all { it.protocol == PortProtocol.UDP })
    }

    @Test
    fun reportsFinalProgressAndSortsResults() = runBlocking {
        val progress = Collections.synchronizedList(mutableListOf<Pair<Int, Int>>())
        val results = UdpScanner(
            concurrency = 2,
            timeoutMs = 1,
            probe = UdpProbe { _, _, _ -> UdpProbeOutcome.Timeout },
        ).scan(
            ip = "192.0.2.1",
            ports = listOf(161, 53, 123),
            onProgress = { scanned, total -> progress.add(scanned to total) },
        )

        assertEquals(listOf(53, 123, 161), results.map { it.port })
        assertEquals(3 to 3, progress.last())
    }
}
