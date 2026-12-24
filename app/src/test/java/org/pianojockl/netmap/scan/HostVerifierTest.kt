package org.pianojockl.netmap.scan

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HostVerifierTest {

    @Test
    fun filtersOutUnverifiedFakeHosts() = runBlocking {
        val probe = VerifyingHostProbe(
            delegate = object : HostProbe {
                override suspend fun probe(ip: String): ProbeObservation =
                    ProbeObservation(latencyMs = 1, openPorts = listOf(80))
            },
            verifier = HostVerifier { _, _ -> null },
        )
        assertNull(probe.probe("192.0.2.1"))
    }

    @Test
    fun keepsVerifiedHosts() = runBlocking {
        val probe = VerifyingHostProbe(
            delegate = object : HostProbe {
                override suspend fun probe(ip: String): ProbeObservation =
                    ProbeObservation(latencyMs = 5, openPorts = listOf(80))
            },
            verifier = HostVerifier { _, observation -> observation },
        )
        assertNotNull(probe.probe("192.0.2.1"))
    }

    @Test
    fun skipsVerifierWhenProbeFindsNothing() = runBlocking {
        var called = false
        val probe = VerifyingHostProbe(
            delegate = object : HostProbe {
                override suspend fun probe(ip: String): ProbeObservation? = null
            },
            verifier = HostVerifier { _, observation ->
                called = true
                observation
            },
        )
        assertNull(probe.probe("192.0.2.1"))
        assertFalse(called)
    }

    @Test
    fun knowsWhichPortsCanBeVerifiedByProtocol() {
        assertTrue(PortVerifier.canVerify(80))
        assertTrue(PortVerifier.canVerify(443))
        assertTrue(PortVerifier.canVerify(22))
        assertTrue(PortVerifier.canVerify(8080))
        assertFalse(PortVerifier.canVerify(445))
        assertFalse(PortVerifier.canVerify(53))
        assertEquals(false, PortVerifier.canVerify(139))
    }
}
