package org.pianojockl.netmap.domain

import java.io.File
import java.util.concurrent.TimeUnit

object ArpTable {
    fun read(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        try {
            val file = File("/proc/net/arp")
            if (file.canRead()) {
                result.putAll(parseProcNetArp(file.readLines()))
            }
        } catch (_: Exception) {
            // Fall through to the ip-neigh fallback below.
        }
        if (result.isEmpty()) {
            try {
                val process = ProcessBuilder("ip", "neigh", "show")
                    .redirectErrorStream(true)
                    .start()
                val output = process.inputStream.bufferedReader().use { it.readText() }
                process.waitFor(1, TimeUnit.SECONDS)
                result.putAll(parseIpNeigh(output.lineSequence().toList()))
            } catch (_: Exception) {
                // ARP information is optional.
            }
        }
        return result
    }

    fun parseProcNetArp(lines: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("IP address", ignoreCase = true)) continue
            val parts = trimmed.split(Regex("\\s+"))
            if (parts.size < 4) continue
            val ip = parts[0]
            val flags = parts[2]
            val normalized = IpUtils.normalizeMac(parts[3]) ?: continue
            if (flags != "0x0" && IpUtils.isValidIpv4(ip)) {
                result[ip] = normalized
            }
        }
        return result
    }

    fun parseIpNeigh(lines: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split(Regex("\\s+"))
            val ip = parts.firstOrNull() ?: continue
            if (!IpUtils.isValidIpv4(ip)) continue
            val lladdrIndex = parts.indexOf("lladdr")
            if (lladdrIndex < 0 || lladdrIndex + 1 >= parts.size) continue
            val normalized = IpUtils.normalizeMac(parts[lladdrIndex + 1]) ?: continue
            result[ip] = normalized
        }
        return result
    }
}
