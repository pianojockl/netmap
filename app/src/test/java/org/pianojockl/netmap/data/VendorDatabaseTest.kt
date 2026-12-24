package org.pianojockl.netmap.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.pianojockl.netmap.data.vendor.VendorDatabase

class VendorDatabaseTest {

    private val database = VendorDatabase.fromLines(
        sequenceOf(
            "AABBCC\tExample Vendor",
            "001122\tAnother Vendor",
        ),
    )

    @Test
    fun looksUpNormalizedMac() {
        assertEquals("Example Vendor", database.lookup("aa:bb:cc:dd:ee:ff"))
        assertEquals("Another Vendor", database.lookup("00-11-22-33-44-55"))
    }

    @Test
    fun returnsNullForUnknownOrInvalidMac() {
        assertNull(database.lookup("FF:EE:DD:CC:BB:AA"))
        assertNull(database.lookup("invalid"))
        assertNull(database.lookup(null))
    }
}
