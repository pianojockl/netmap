package org.pianojockl.netmap.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceFingerprinterTest {

    @Test
    fun infersFromHostnamePatterns() {
        assertEquals("AVM FRITZ!", DeviceFingerprinter.infer("fritz.box"))
        assertEquals("AVM FRITZ!", DeviceFingerprinter.infer("fritz.repeater"))
        assertEquals("Xiaomi (Redmi/Poco)", DeviceFingerprinter.infer("Redmi-Note-11-Pro-5G.fritz.box"))
        assertEquals("Xiaomi (Redmi/Poco)", DeviceFingerprinter.infer("M2007J17G.fritz.box"))
        assertEquals("Samsung", DeviceFingerprinter.infer("Samsung-ML2955D.fritz.box"))
        assertEquals("Apple iPhone", DeviceFingerprinter.infer("iPhone-von-Max"))
        assertEquals("Google Pixel", DeviceFingerprinter.infer("Pixel-8"))
    }

    @Test
    fun doesNotTreatFritzBoxDomainAsVendor() {
        assertNull(DeviceFingerprinter.infer("gaia.fritz.box"))
        assertNull(DeviceFingerprinter.infer("PRESTIGE-00226183ad38.fritz.box"))
    }

    @Test
    fun infersFromBanners() {
        assertEquals(
            "AVM FRITZ!",
            DeviceFingerprinter.infer("192.168.178.1", banners = mapOf(80 to "HTTP/1.1 200 OK · Server: AVM FRITZ!Box")),
        )
        assertEquals(
            "Linux/Unix (SSH)",
            DeviceFingerprinter.infer("host", banners = mapOf(22 to "SSH-2.0-OpenSSH_9.6")),
        )
        assertEquals(
            "Synology NAS",
            DeviceFingerprinter.infer("nas", banners = mapOf(5000 to "Server: Synology")),
        )
    }

    @Test
    fun infersFromOpenPorts() {
        assertEquals("Apple iPhone/iPad", DeviceFingerprinter.infer(null, openPorts = listOf(62078)))
        assertEquals("Windows/Samba", DeviceFingerprinter.infer(null, openPorts = listOf(80, 445)))
        assertEquals("Drucker (JetDirect/IPP)", DeviceFingerprinter.infer(null, openPorts = listOf(9100)))
        assertEquals("Linux/Unix (SSH)", DeviceFingerprinter.infer(null, openPorts = listOf(22)))
        assertEquals("Web-Oberfläche (HTTP/HTTPS)", DeviceFingerprinter.infer(null, openPorts = listOf(80)))
    }
}
