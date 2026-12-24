package org.pianojockl.netmap.domain

object TracerouteParser {
    private val timeRegex = Regex("""time[=<]\s*([0-9]+(?:\.[0-9]+)?)\s*ms""")
    private val bytesFromRegex = Regex("""bytes from\s+([0-9a-fA-F:.]+)""")
    private val fromRegex = Regex("""From\s+([0-9a-fA-F:.]+)""")

    fun parsePingOutput(output: String, ttl: Int, targetIp: String?): PingProbeResult {
        val latency = timeRegex.find(output)?.groupValues?.get(1)?.toDoubleOrNull()?.toLong()

        val bytesMatch = bytesFromRegex.find(output)
        if (bytesMatch != null) {
            val ip = bytesMatch.groupValues[1].removeSuffix(":").trimEnd(',')
            val reached = targetIp == null || ip == targetIp
            return PingProbeResult(
                hop = TracerouteHop(ttl, ip, null, latency, timedOut = false),
                reached = reached,
            )
        }

        val fromMatch = fromRegex.find(output)
        if (fromMatch != null) {
            val ip = fromMatch.groupValues[1].removeSuffix(":").trimEnd(',')
            return PingProbeResult(
                hop = TracerouteHop(ttl, ip, null, latency, timedOut = false),
                reached = false,
            )
        }

        return PingProbeResult(
            hop = TracerouteHop(ttl, null, null, null, timedOut = true),
            reached = false,
        )
    }
}
