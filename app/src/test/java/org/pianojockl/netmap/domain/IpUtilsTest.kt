package org.pianojockl.netmap.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IpUtilsTest {

    @Test
    fun parseIpv4AndFormatRoundTrip() {
        val value = IpUtils.parseIpv4("192.168.1.42")
        assertNotNull(value)
        assertEquals("192.168.1.42", IpUtils.formatIpv4(value!!))
    }

    @Test
    fun parseIpv4RejectsInvalidInput() {
        assertNull(IpUtils.parseIpv4("256.1.1.1"))
        assertNull(IpUtils.parseIpv4("192.168.1"))
        assertNull(IpUtils.parseIpv4("01.2.3.4"))
        assertNull(IpUtils.parseIpv4("a.b.c.d"))
    }

    @Test
    fun parseCidrUsesUsableHostRange() {
        val result = IpUtils.parseTarget("192.168.1.0/24")
        assertTrue(result is TargetParseResult.Success)
        val success = result as TargetParseResult.Success
        assertEquals("192.168.1.0/24", success.normalized)
        assertEquals("192.168.1.1", IpUtils.formatIpv4(success.range.start))
        assertEquals("192.168.1.254", IpUtils.formatIpv4(success.range.end))
        assertEquals(254, success.range.size)
    }

    @Test
    fun parseCidrIncludesHostsForSlash31AndSlash32() {
        val slash31 = IpUtils.parseTarget("10.0.0.0/31") as TargetParseResult.Success
        assertEquals(2, slash31.range.size)
        assertEquals("10.0.0.0", IpUtils.formatIpv4(slash31.range.start))
        assertEquals("10.0.0.1", IpUtils.formatIpv4(slash31.range.end))

        val slash32 = IpUtils.parseTarget("10.0.0.5/32") as TargetParseResult.Success
        assertEquals(1, slash32.range.size)
        assertEquals("10.0.0.5", IpUtils.formatIpv4(slash32.range.start))
    }

    @Test
    fun parseCidrRejectsTooLargeNetwork() {
        val result = IpUtils.parseTarget("10.0.0.0/16")
        assertTrue(result is TargetParseResult.Failure)
        assertEquals(TargetError.TOO_LARGE, (result as TargetParseResult.Failure).error)
    }

    @Test
    fun parseRangeWithLastOctetShorthand() {
        val result = IpUtils.parseTarget("192.168.1.10-50") as TargetParseResult.Success
        assertEquals("192.168.1.10", IpUtils.formatIpv4(result.range.start))
        assertEquals("192.168.1.50", IpUtils.formatIpv4(result.range.end))
        assertEquals(41, result.range.size)
        assertTrue(result.normalized.contains("192.168.1.50"))
    }

    @Test
    fun parseRangeWithFullAddresses() {
        val result = IpUtils.parseTarget("10.0.0.250-10.0.1.5") as TargetParseResult.Success
        assertEquals(12, result.range.size)
    }

    @Test
    fun parseSingleIpProducesOneHostRange() {
        val result = IpUtils.parseTarget("172.16.0.9") as TargetParseResult.Success
        assertEquals(1, result.range.size)
        assertEquals("172.16.0.9", result.normalized)
    }

    @Test
    fun parseTargetReportsEmptyAndInvalid() {
        assertEquals(
            TargetError.EMPTY,
            (IpUtils.parseTarget("  ") as TargetParseResult.Failure).error,
        )
        assertEquals(
            TargetError.INVALID,
            (IpUtils.parseTarget("192.168.1.0/33") as TargetParseResult.Failure).error,
        )
        assertEquals(
            TargetError.INVALID,
            (IpUtils.parseTarget("192.168.1.50-10") as TargetParseResult.Failure).error,
        )
    }

    @Test
    fun normalizesMacAddresses() {
        assertEquals("AA:BB:CC:DD:EE:FF", IpUtils.normalizeMac("aa-bb-cc-dd-ee-ff"))
        assertEquals("AA:BB:CC:DD:EE:FF", IpUtils.normalizeMac("aabb.ccdd.eeff"))
        assertNull(IpUtils.normalizeMac("00:00:00:00:00:00"))
        assertNull(IpUtils.normalizeMac("not-a-mac"))
    }

    @Test
    fun vendorPrefixUsesFirstThreeOctets() {
        assertEquals("AA BB CC".replace(" ", ""), IpUtils.vendorPrefix("aa:bb:cc:dd:ee:ff"))
        assertNull(IpUtils.vendorPrefix(null))
    }

    @Test
    fun cidrForComputesNetworkAddress() {
        assertEquals("192.168.1.0/24", IpUtils.cidrFor("192.168.1.42", 24))
        assertFalse(IpUtils.isValidIpv4("999.1.1.1"))
    }
}
