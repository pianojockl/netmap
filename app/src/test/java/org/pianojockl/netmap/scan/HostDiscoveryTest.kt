package org.pianojockl.netmap.scan

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.pianojockl.netmap.data.vendor.VendorDatabase
import org.pianojockl.netmap.domain.DiscoveredDevice
import org.pianojockl.netmap.domain.IpRange
import org.pianojockl.netmap.domain.IpUtils
import org.pianojockl.netmap.domain.ScanProgress
import org.pianojockl.netmap.domain.TargetParseResult

class HostDiscoveryTest {

    private val vendorDb = VendorDatabase.fromLines(
        sequenceOf("AABBCC\tExample Vendor"),
    )

    private fun probe(block: suspend (String) -> ProbeObservation?): HostProbe =
        object : HostProbe {
            override suspend fun probe(ip: String): ProbeObservation? = block(ip)
        }

    private fun resolver(block: (String) -> String?): () -> HostnameResolver = {
        object : HostnameResolver {
            override fun resolve(ip: String): String? = block(ip)
        }
    }

    private fun discovery(
        probe: HostProbe,
        arp: () -> Map<String, String> = { emptyMap() },
        hostnames: (String) -> String? = { null },
        concurrency: Int = 16,
    ) = HostDiscovery(
        vendorDatabaseProvider = { vendorDb },
        probe = probe,
        arpReader = arp,
        hostnameResolverFactory = resolver(hostnames),
        concurrency = concurrency,
    )

    private fun range(target: String): IpRange =
        (IpUtils.parseTarget(target) as TargetParseResult.Success).range

    @Test
    fun discoversAliveHostsAndReportsProgress() = runBlocking {
        val found = mutableListOf<DiscoveredDevice>()
        val progress = mutableListOf<ScanProgress>()
        val devices = discovery(
            probe = probe { ip ->
                when (ip) {
                    "192.168.1.1" -> ProbeObservation(latencyMs = 5, openPorts = listOf(80, 443))
                    "192.168.1.3" -> ProbeObservation(latencyMs = 12)
                    else -> null
                }
            },
        ).discover(
            range = range("192.168.1.1-4"),
            gatewayIp = "192.168.1.1",
            onProgress = { progress.add(it) },
            onDevice = { found.add(it) },
        )

        assertEquals(listOf("192.168.1.1", "192.168.1.3"), devices.map { it.ip })
        assertEquals(listOf(80, 443), devices.first().openPorts)
        assertTrue(devices.first().isGateway)
        assertEquals(2, found.size)
        assertEquals(4, progress.size)
        assertTrue(progress.all { it.total == 4 })
        assertEquals(4, progress.last().scanned)
        assertEquals(2, progress.last().found)
    }

    @Test
    fun addsArpOnlyDevicesWithVendor() = runBlocking {
        val progress = mutableListOf<ScanProgress>()
        val arp = mapOf(
            "192.168.1.2" to "aa:bb:cc:dd:ee:ff",
            "10.0.0.1" to "00:11:22:33:44:55",
        )
        val devices = discovery(
            probe = probe { null },
            arp = { arp },
        ).discover(
            range = range("192.168.1.1-4"),
            gatewayIp = null,
            onProgress = { progress.add(it) },
            onDevice = {},
        )

        assertEquals(listOf("192.168.1.2"), devices.map { it.ip })
        val device = devices.single()
        assertTrue(device.foundViaArp)
        assertEquals("AA:BB:CC:DD:EE:FF", device.mac)
        assertEquals("Example Vendor", device.vendor)
        assertNull(device.latencyMs)
        assertEquals(1, progress.last().found)
        assertEquals(4, progress.last().scanned)
    }

    @Test
    fun enrichesAliveDeviceFromSecondArpRead() = runBlocking {
        var calls = 0
        val arpReader: () -> Map<String, String> = {
            calls += 1
            if (calls == 1) emptyMap() else mapOf("192.168.1.1" to "aa:bb:cc:dd:ee:ff")
        }
        val devices = discovery(
            probe = probe { ip ->
                if (ip == "192.168.1.1") ProbeObservation(latencyMs = 7) else null
            },
            arp = arpReader,
        ).discover(
            range = range("192.168.1.0/30"),
            gatewayIp = null,
            onProgress = {},
            onDevice = {},
        )

        val device = devices.single()
        assertEquals("AA:BB:CC:DD:EE:FF", device.mac)
        assertEquals("Example Vendor", device.vendor)
        assertFalse(device.foundViaArp)
        assertEquals(7L, device.latencyMs)
    }

    @Test
    fun resolvesHostname() = runBlocking {
        val devices = discovery(
            probe = probe { ProbeObservation(latencyMs = 3) },
            hostnames = { ip -> if (ip == "192.168.1.1") "router.local" else null },
        ).discover(
            range = range("192.168.1.1-2"),
            gatewayIp = null,
            onProgress = {},
            onDevice = {},
        )

        assertEquals("router.local", devices.first { it.ip == "192.168.1.1" }.hostname)
    }

    @Test
    fun cancellationStopsRunningScan() = runBlocking {
        val job = launch {
            discovery(
                probe = probe {
                    delay(10_000)
                    null
                },
            ).discover(
                range = range("192.168.1.0/30"),
                gatewayIp = null,
                onProgress = {},
                onDevice = {},
            )
        }
        delay(50)
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
    }
}
