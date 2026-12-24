package org.pianojockl.netmap.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.netmap.domain.ArpTable
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

fun interface HostVerifier {
    suspend fun verify(ip: String, observation: ProbeObservation): Boolean
}

/**
 * Wraps a probe whose traffic may still pass through a local VPN/TUN proxy and
 * requires independent evidence that the host actually exists on the LAN.
 */
class VerifyingHostProbe(
    private val delegate: HostProbe,
    private val verifier: HostVerifier,
) : HostProbe {
    override suspend fun probe(ip: String): ProbeObservation? {
        val observation = delegate.probe(ip) ?: return null
        return if (verifier.verify(ip, observation)) observation else null
    }
}

class DefaultHostVerifier(
    private val arpReader: () -> Map<String, String> = { ArpTable.read() },
    private val socketBinder: SocketBinder = SocketBinder.DEFAULT,
    private val pingTimeoutSeconds: Int = 1,
) : HostVerifier {
    override suspend fun verify(ip: String, observation: ProbeObservation): Boolean =
        withContext(Dispatchers.IO) {
            val arp = runCatching { arpReader() }.getOrDefault(emptyMap())
            if (arp.containsKey(ip)) return@withContext true
            if (systemPingSucceeds(ip, pingTimeoutSeconds)) return@withContext true
            val address = runCatching { InetAddress.getByName(ip) }.getOrNull()
                ?: return@withContext false
            for (port in observation.openPorts) {
                if (PortVerifier.verify(address, port, socketBinder)) {
                    return@withContext true
                }
            }
            false
        }

    private fun systemPingSucceeds(ip: String, timeoutSeconds: Int): Boolean {
        val args = listOf("-c", "1", "-W", timeoutSeconds.toString(), ip)
        val commands = listOf(
            listOf("ping") + args,
            listOf("/system/bin/ping") + args,
        )
        for (command in commands) {
            val output = runCatching {
                val process = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
                val finished = process.waitFor((timeoutSeconds + 2).toLong(), TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                }
                process.inputStream.bufferedReader().use { it.readText() }
            }.getOrNull().orEmpty()
            if (output.contains("bytes from") || output.contains("time=") || output.contains("time<")) {
                return true
            }
        }
        return false
    }
}

object PortVerifier {
    private val HTTP_PORTS = setOf(80, 8000, 8008, 8080, 8081, 8086, 8888, 9000)
    private val TLS_PORTS = setOf(443, 8443)
    private val BANNER_PREFIXES = mapOf(
        21 to "220",
        22 to "SSH-",
        25 to "220",
        110 to "+OK",
        143 to "* OK",
        587 to "220",
    )

    fun canVerify(port: Int): Boolean =
        port in HTTP_PORTS || port in TLS_PORTS || port in BANNER_PREFIXES

    fun verify(
        address: InetAddress,
        port: Int,
        binder: SocketBinder,
        timeoutMs: Int = 800,
    ): Boolean {
        return try {
            when {
                port in HTTP_PORTS -> verifyHttp(address, port, binder, timeoutMs)
                port in TLS_PORTS -> verifyTls(address, port, binder, timeoutMs)
                port in BANNER_PREFIXES -> verifyBanner(
                    address = address,
                    port = port,
                    expectedPrefix = BANNER_PREFIXES.getValue(port),
                    binder = binder,
                    timeoutMs = timeoutMs,
                )
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun openSocket(
        address: InetAddress,
        port: Int,
        binder: SocketBinder,
        timeoutMs: Int,
    ): Socket? {
        val socket = Socket()
        if (!binder.bind(socket)) {
            runCatching { socket.close() }
            return null
        }
        return try {
            socket.connect(InetSocketAddress(address, port), timeoutMs)
            socket
        } catch (_: Exception) {
            runCatching { socket.close() }
            null
        }
    }

    private fun verifyHttp(
        address: InetAddress,
        port: Int,
        binder: SocketBinder,
        timeoutMs: Int,
    ): Boolean {
        val socket = openSocket(address, port, binder, timeoutMs) ?: return false
        return socket.use { s ->
            s.soTimeout = timeoutMs
            val request = "HEAD / HTTP/1.0\r\nHost: ${address.hostAddress}\r\nUser-Agent: NetMap\r\n\r\n"
            s.getOutputStream().write(request.toByteArray(Charsets.ISO_8859_1))
            s.getOutputStream().flush()
            val line = s.getInputStream()
                .bufferedReader(Charsets.ISO_8859_1)
                .readLine()
                ?.trim()
                .orEmpty()
            line.startsWith("HTTP/")
        }
    }

    private fun verifyBanner(
        address: InetAddress,
        port: Int,
        expectedPrefix: String,
        binder: SocketBinder,
        timeoutMs: Int,
    ): Boolean {
        val socket = openSocket(address, port, binder, timeoutMs) ?: return false
        return socket.use { s ->
            s.soTimeout = timeoutMs
            val line = s.getInputStream()
                .bufferedReader(Charsets.ISO_8859_1)
                .readLine()
                ?.trim()
                .orEmpty()
            line.startsWith(expectedPrefix)
        }
    }

    private fun verifyTls(
        address: InetAddress,
        port: Int,
        binder: SocketBinder,
        timeoutMs: Int,
    ): Boolean {
        val raw = openSocket(address, port, binder, timeoutMs) ?: return false
        return try {
            val ssl = sslContext.socketFactory
                .createSocket(raw, address.hostAddress, port, true) as SSLSocket
            ssl.use { socket ->
                socket.soTimeout = timeoutMs
                socket.startHandshake()
                true
            }
        } catch (_: Exception) {
            runCatching { raw.close() }
            false
        }
    }

    private val sslContext: SSLContext = SSLContext.getInstance("TLS").apply {
        init(
            null,
            arrayOf(
                object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                },
            ),
            null,
        )
    }
}
