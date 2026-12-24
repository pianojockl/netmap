package org.pianojockl.netmap.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WolSenderTest {

    @Test
    fun buildsMagicPacketWithSixteenRepeats() {
        val packet = WolPacket.build("aa:bb:cc:dd:ee:ff")
        requireNotNull(packet)
        assertEquals(102, packet.size)
        for (index in 0 until 6) {
            assertEquals(0xFF.toByte(), packet[index])
        }
        val mac = byteArrayOf(
            0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(),
            0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte(),
        )
        for (repeat in 0 until 16) {
            for (index in 0 until 6) {
                assertEquals(mac[index], packet[6 + repeat * 6 + index])
            }
        }
    }

    @Test
    fun rejectsInvalidMacAddresses() {
        assertNull(WolPacket.build("invalid"))
        assertNull(WolPacket.build("00:00:00:00:00:00"))
        assertNull(WolPacket.build(null))
    }

    @Test
    fun acceptsCommonMacFormats() {
        val compact = WolPacket.build("AABBCCDDEEFF")
        val dashed = WolPacket.build("aa-bb-cc-dd-ee-ff")
        assertTrue(compact != null && compact.contentEquals(dashed))
    }
}
