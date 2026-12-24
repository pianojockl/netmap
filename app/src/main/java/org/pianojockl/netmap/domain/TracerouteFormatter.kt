package org.pianojockl.netmap.domain

object TracerouteFormatter {
    fun format(target: String, hops: List<TracerouteHop>): String = buildString {
        appendLine("Traceroute to $target")
        for (hop in hops) {
            append("Hop ${hop.ttl}: ")
            if (hop.ip == null) {
                append("* timeout")
            } else {
                append(hop.ip)
                if (!hop.hostname.isNullOrBlank()) {
                    append(" (${hop.hostname})")
                }
                val min = hop.minLatencyMs
                val avg = hop.avgLatencyMs
                if (min != null) {
                    if (hop.latenciesMs.size > 1 && avg != null) {
                        append(" · min ${min} ms · avg ${avg} ms")
                    } else {
                        append(" · ${min} ms")
                    }
                }
                if (hop.isDestination) {
                    append(" · destination reached")
                }
            }
            appendLine()
        }
    }.trimEnd()
}
