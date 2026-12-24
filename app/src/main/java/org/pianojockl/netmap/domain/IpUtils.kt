package org.pianojockl.netmap.domain

import java.io.File
import java.util.concurrent.TimeUnit

data class IpRange(
    val start: Long,
    val end: Long,
    val network: Long = start,
    val broadcast: Long = end,
    val prefixLength: Int? = null,
) {
    val size: Int
        get() = (end - start + 1).toInt().coerceAtLeast(0)

    fun ips(): List<String> =
        List(size) { IpUtils.formatIpv4(start + it) }

    fun contains(ip: String): Boolean {
        val value = IpUtils.parseIpv4(ip) ?: return false
        return value in start..end
    }
}

object IpUtils {
    const val MAX_SCAN_HOSTS = 1024

    fun parseIpv4(input: String): Long? {
        val parts = input.trim().split('.')
        if (parts.size != 4) return null
        var result = 0L
        for (part in parts) {
            if (part.isEmpty() || part.length > 3) return null
            if (part.any { !it.isDigit() }) return null
            if (part.length > 1 && part.startsWith('0')) return null
            val value = part.toIntOrNull() ?: return null
            if (value !in 0..255) return null
            result = (result shl 8) or value.toLong()
        }
        return result and 0xFFFFFFFFL
    }

    fun formatIpv4(value: Long): String {
        val v = value and 0xFFFFFFFFL
        return "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"
    }

    fun ipToLong(ip: String): Long? = parseIpv4(ip)

    fun isValidIpv4(input: String): Boolean = parseIpv4(input.trim()) != null

    fun cidrFor(ip: String, prefixLength: Int): String? {
        val value = parseIpv4(ip) ?: return null
        if (prefixLength !in 0..32) return null
        val mask = maskFor(prefixLength)
        return "${formatIpv4(value and mask)}/$prefixLength"
    }

    fun parseTarget(raw: String): TargetParseResult {
        val text = raw.trim()
        if (text.isEmpty()) return TargetParseResult.Failure(TargetError.EMPTY)

        if (text.contains('/')) {
            val parts = text.split('/')
            if (parts.size != 2) return TargetParseResult.Failure(TargetError.INVALID)
            val ip = parseIpv4(parts[0]) ?: return TargetParseResult.Failure(TargetError.INVALID)
            val prefix = parts[1].trim().toIntOrNull()
                ?: return TargetParseResult.Failure(TargetError.INVALID)
            if (prefix !in 0..32) return TargetParseResult.Failure(TargetError.INVALID)

            val mask = maskFor(prefix)
            val network = ip and mask
            val broadcast = network or (mask.inv() and 0xFFFFFFFFL)
            val start: Long
            val end: Long
            if (prefix <= 30) {
                start = network + 1
                end = broadcast - 1
            } else {
                start = network
                end = broadcast
            }
            val count = end - start + 1
            if (count <= 0) return TargetParseResult.Failure(TargetError.INVALID)
            if (count > MAX_SCAN_HOSTS) return TargetParseResult.Failure(TargetError.TOO_LARGE)
            val normalized = "${formatIpv4(network)}/$prefix"
            return TargetParseResult.Success(IpRange(start, end, network, broadcast, prefix), normalized)
        }

        if (text.contains('-')) {
            val parts = text.split('-')
            if (parts.size != 2) return TargetParseResult.Failure(TargetError.INVALID)
            val left = parts[0].trim()
            val right = parts[1].trim()
            val startIp = parseIpv4(left) ?: return TargetParseResult.Failure(TargetError.INVALID)
            val endIp = if (right.contains('.')) {
                parseIpv4(right) ?: return TargetParseResult.Failure(TargetError.INVALID)
            } else {
                val lastOctet = right.toIntOrNull()
                    ?: return TargetParseResult.Failure(TargetError.INVALID)
                if (lastOctet !in 0..255) return TargetParseResult.Failure(TargetError.INVALID)
                (startIp and 0xFFFFFF00L) or lastOctet.toLong()
            }
            if (endIp < startIp) return TargetParseResult.Failure(TargetError.INVALID)
            val count = endIp - startIp + 1
            if (count > MAX_SCAN_HOSTS) return TargetParseResult.Failure(TargetError.TOO_LARGE)
            val normalized = "${formatIpv4(startIp)}-${formatIpv4(endIp)}"
            return TargetParseResult.Success(IpRange(startIp, endIp, startIp, endIp, null), normalized)
        }

        val ip = parseIpv4(text) ?: return TargetParseResult.Failure(TargetError.INVALID)
        return TargetParseResult.Success(IpRange(ip, ip, ip, ip, 32), formatIpv4(ip))
    }

    fun normalizeMac(mac: String?): String? {
        if (mac == null) return null
        val hex = mac.trim().lowercase()
            .replace(":", "")
            .replace("-", "")
            .replace(".", "")
        if (hex.length != 12 || hex.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
        if (hex == "000000000000") return null
        return hex.chunked(2).joinToString(":") { it.uppercase() }
    }

    fun vendorPrefix(mac: String?): String? {
        val normalized = normalizeMac(mac) ?: return null
        return normalized.replace(":", "").take(6)
    }

    fun readArpTable(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        runCatching {
            val file = File("/proc/net/arp")
            if (file.canRead()) {
                file.readLines().drop(1).forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        val ip = parts[0]
                        val flags = parts[2]
                        val mac = parts[3]
                        val normalized = normalizeMac(mac)
                        if (flags != "0x0" && isValidIpv4(ip) && normalized != null) {
                            result[ip] = normalized
                        }
                    }
                }
            }
        }
        if (result.isEmpty()) {
            runCatching {
                val process = ProcessBuilder("ip", "neigh", "show")
                    .redirectErrorStream(true)
                    .start()
                val output = process.inputStream.bufferedReader().use { it.readText() }
                process.waitFor(1, TimeUnit.SECONDS)
                output.lineSequence().forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    val ip = parts.firstOrNull() ?: return@forEach
                    val lladdrIndex = parts.indexOf("lladdr")
                    val mac = if (lladdrIndex >= 0 && lladdrIndex + 1 < parts.size) {
                        parts[lladdrIndex + 1]
                    } else {
                        null
                    }
                    val normalized = normalizeMac(mac)
                    if (isValidIpv4(ip) && normalized != null) {
                        result[ip] = normalized
                    }
                }
            }
        }
        return result
    }

    private fun maskFor(prefix: Int): Long =
        if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
}
