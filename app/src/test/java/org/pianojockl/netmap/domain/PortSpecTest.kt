package org.pianojockl.netmap.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PortSpecTest {

    @Test
    fun parsesCommaSeparatedPortsAndRanges() {
        assertEquals(
            listOf(22, 80, 443, 8000, 8001, 8002),
            PortSpec.parsePorts("22, 80, 443, 8000-8002"),
        )
    }

    @Test
    fun parsesWhitespaceAndSortsDuplicates() {
        assertEquals(
            listOf(22, 53, 80),
            PortSpec.parsePorts("80 22 53 80"),
        )
    }

    @Test
    fun rejectsInvalidPorts() {
        val zero = assertThrows(PortListException::class.java) { PortSpec.parsePorts("0") }
        assertEquals(PortListError.INVALID, zero.reason)

        val tooHigh = assertThrows(PortListException::class.java) { PortSpec.parsePorts("70000") }
        assertEquals(PortListError.INVALID, tooHigh.reason)

        val reversed = assertThrows(PortListException::class.java) { PortSpec.parsePorts("90-80") }
        assertEquals(PortListError.INVALID, reversed.reason)

        val empty = assertThrows(PortListException::class.java) { PortSpec.parsePorts("  ") }
        assertEquals(PortListError.EMPTY, empty.reason)
    }

    @Test
    fun rejectsTooManyPorts() {
        val error = assertThrows(PortListException::class.java) { PortSpec.parsePorts("1-3000") }
        assertEquals(PortListError.TOO_MANY, error.reason)
    }

    @Test
    fun presetsHaveExpectedSizes() {
        assertEquals(20, PortSpec.TOP_20.size)
        assertEquals(100, PortSpec.TOP_100.size)
        assertTrue(PortSpec.TOP_20.contains(443))
        assertEquals(PortSpec.WEB, PortSpec.portsForPreset(PortPreset.WEB).getOrThrow())
        assertEquals(
            listOf(22, 443),
            PortSpec.portsForPreset(PortPreset.CUSTOM, "22,443").getOrThrow(),
        )
    }

    @Test
    fun serviceNameFallsBackToUnknown() {
        assertEquals("SSH", PortSpec.serviceName(22))
        assertEquals("unknown", PortSpec.serviceName(65000))
    }
}
