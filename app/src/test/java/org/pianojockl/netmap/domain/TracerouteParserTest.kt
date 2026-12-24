package org.pianojockl.netmap.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TracerouteParserTest {

    @Test
    fun parsesIntermediateHopFromTtlExceeded() {
        val output = """
            PING 8.8.8.8 (8.8.8.8) 56(84) bytes of data.
            From 192.168.1.1: icmp_seq=1 Time to live exceeded
        """.trimIndent()
        val result = TracerouteParser.parsePingOutput(output, ttl = 1, targetIp = "8.8.8.8")
        assertEquals("192.168.1.1", result.hop.ip)
        assertEquals(1, result.hop.ttl)
        assertFalse(result.hop.timedOut)
        assertFalse(result.reached)
    }

    @Test
    fun parsesDestinationWithLatency() {
        val output = """
            PING 8.8.8.8 (8.8.8.8) 56(84) bytes of data.
            64 bytes from 8.8.8.8: icmp_seq=1 ttl=117 time=12.3 ms
        """.trimIndent()
        val result = TracerouteParser.parsePingOutput(output, ttl = 8, targetIp = "8.8.8.8")
        assertEquals("8.8.8.8", result.hop.ip)
        assertEquals(12L, result.hop.latencyMs)
        assertTrue(result.reached)
        assertFalse(result.hop.timedOut)
    }

    @Test
    fun parsesTimeout() {
        val output = """
            PING 10.0.0.99 (10.0.0.99) 56(84) bytes of data.
            1 packets transmitted, 0 received, 100% packet loss, time 0ms
        """.trimIndent()
        val result = TracerouteParser.parsePingOutput(output, ttl = 3, targetIp = "10.0.0.99")
        assertNull(result.hop.ip)
        assertTrue(result.hop.timedOut)
        assertFalse(result.reached)
    }
}
