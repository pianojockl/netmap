package org.pianojockl.netmap.scan

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.DatagramSocket
import java.net.Socket

class HostProbeTest {

    @Test
    fun bindFailureDoesNotReportHostAlive() = runBlocking {
        val failingBinder = object : SocketBinder {
            override fun bind(socket: Socket): Boolean = false
            override fun bind(socket: DatagramSocket): Boolean = false
        }
        val probe = DefaultHostProbe(
            socketBinder = failingBinder,
            useIcmp = false,
        )
        assertNull(probe.probe("192.0.2.1"))
    }
}
