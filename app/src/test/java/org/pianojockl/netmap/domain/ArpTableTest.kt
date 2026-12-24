package org.pianojockl.netmap.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArpTableTest {

    @Test
    fun parsesProcNetArpAndSkipsInvalidEntries() {
        val lines = listOf(
            "IP address       HW type     Flags       HW address            Mask     Device",
            "192.168.1.1      0x1         0x2         aa:bb:cc:dd:ee:ff     *        wlan0",
            "192.168.1.2      0x1         0x0         11:22:33:44:55:66     *        wlan0",
            "192.168.1.3      0x1         0x2         00:00:00:00:00:00     *        wlan0",
            "not-an-ip        0x1         0x2         aa:bb:cc:dd:ee:ff     *        wlan0",
        )
        val parsed = ArpTable.parseProcNetArp(lines)
        assertEquals(mapOf("192.168.1.1" to "AA:BB:CC:DD:EE:FF"), parsed)
    }

    @Test
    fun parsesIpNeighOutput() {
        val lines = listOf(
            "192.168.1.10 dev wlan0 lladdr 00:11:22:33:44:55 REACHABLE",
            "192.168.1.11 dev wlan0 FAILED",
            "192.168.1.12 dev wlan0 lladdr 00:00:00:00:00:00 STALE",
            "fe80::1 dev wlan0 lladdr aa:bb:cc:dd:ee:ff router REACHABLE",
        )
        val parsed = ArpTable.parseIpNeigh(lines)
        assertEquals(mapOf("192.168.1.10" to "00:11:22:33:44:55"), parsed)
        assertTrue(parsed.keys.all { IpUtils.isValidIpv4(it) })
    }
}
