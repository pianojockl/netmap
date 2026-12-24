package org.pianojockl.netmap.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class TracerouteFormatterTest {

    @Test
    fun formatsHopsWithLatencyAndDestination() {
        val hops = listOf(
            TracerouteHop(ttl = 1, ip = "192.168.1.1", hostname = "router.local", latencyMs = 2, latenciesMs = listOf(2L, 5L)),
            TracerouteHop(ttl = 2, ip = null, timedOut = true),
            TracerouteHop(
                ttl = 3,
                ip = "8.8.8.8",
                hostname = "dns.google",
                latencyMs = 12,
                latenciesMs = listOf(12L, 14L, 16L),
                isDestination = true,
            ),
        )
        val text = TracerouteFormatter.format("8.8.8.8", hops)

        assertTrue(text.contains("Traceroute to 8.8.8.8"))
        assertTrue(text.contains("Hop 1: 192.168.1.1 (router.local) · min 2 ms · avg 3 ms"))
        assertTrue(text.contains("Hop 2: * timeout"))
        assertTrue(text.contains("Hop 3: 8.8.8.8 (dns.google) · min 12 ms · avg 14 ms · destination reached"))
    }
}
