package org.pianojockl.netmap.domain

enum class PortPreset {
    TOP_20,
    TOP_100,
    WEB,
    COMMON,
    PORT_1_1024,
    FULL,
    CUSTOM,
}

enum class PortListError {
    EMPTY,
    INVALID,
    TOO_MANY,
    UDP_TOO_MANY,
}

class PortListException(val reason: PortListError) : IllegalArgumentException(reason.name)

object PortSpec {
    const val MAX_PORTS = 2048
    const val UDP_MAX_PORTS = 1024

    val TOP_20 = listOf(
        22, 21, 23, 25, 53, 80, 110, 111, 135, 139,
        143, 443, 445, 993, 995, 1723, 3306, 3389, 5900, 8080,
    )

    val TOP_100 = listOf(
        7, 9, 13, 21, 22, 23, 25, 26, 37, 53,
        79, 80, 81, 88, 106, 110, 111, 113, 119, 135,
        139, 143, 144, 179, 199, 389, 427, 443, 444, 445,
        465, 513, 514, 515, 543, 544, 548, 554, 587, 631,
        646, 873, 990, 993, 995, 1025, 1026, 1027, 1028, 1029,
        1110, 1433, 1720, 1723, 1755, 1900, 2000, 2001, 2049, 2121,
        2717, 3000, 3128, 3306, 3389, 3986, 4899, 5000, 5009, 5051,
        5060, 5101, 5190, 5357, 5432, 5631, 5666, 5800, 5900, 6000,
        6001, 6646, 7070, 8000, 8008, 8009, 8080, 8081, 8443, 8888,
        9100, 9999, 10000, 32768, 49152, 49153, 49154, 49155, 49156, 49157,
    )

    val WEB = listOf(80, 443, 8000, 8008, 8080, 8081, 8443, 8888, 9000)

    val COMMON = listOf(
        20, 21, 22, 23, 25, 53, 67, 68, 69, 80, 110, 111, 119, 123, 135, 137, 138, 139,
        143, 161, 162, 179, 389, 427, 443, 445, 465, 500, 514, 515, 548, 554, 587, 631,
        636, 873, 993, 995, 1080, 1194, 1433, 1521, 1701, 1723, 1883, 2049, 2181, 2375,
        2376, 3000, 3306, 3389, 4443, 5000, 5060, 5353, 5432, 5672, 5900, 5985, 5986,
        6379, 6443, 7000, 8000, 8008, 8080, 8081, 8086, 8443, 8888, 9000, 9090, 9200,
        9300, 10000, 11211, 27017,
    )

    private val services: Map<Int, String> = mapOf(
        20 to "FTP-Data", 21 to "FTP", 22 to "SSH", 23 to "Telnet", 25 to "SMTP",
        37 to "Time", 53 to "DNS", 67 to "DHCP", 68 to "DHCP", 69 to "TFTP",
        80 to "HTTP", 88 to "Kerberos", 110 to "POP3", 111 to "RPCbind", 119 to "NNTP",
        123 to "NTP", 135 to "MSRPC", 137 to "NetBIOS", 138 to "NetBIOS", 139 to "NetBIOS",
        143 to "IMAP", 161 to "SNMP", 162 to "SNMP-Trap", 179 to "BGP", 389 to "LDAP",
        427 to "SLP", 443 to "HTTPS", 445 to "SMB", 465 to "SMTPS", 500 to "ISAKMP",
        514 to "Syslog", 515 to "LPD", 548 to "AFP", 554 to "RTSP", 587 to "Submission",
        631 to "IPP", 636 to "LDAPS", 873 to "rsync", 993 to "IMAPS", 995 to "POP3S",
        1080 to "SOCKS", 1194 to "OpenVPN", 1433 to "MSSQL", 1521 to "Oracle",
        1701 to "L2TP", 1723 to "PPTP", 1883 to "MQTT", 1900 to "SSDP", 2049 to "NFS",
        2181 to "ZooKeeper", 2375 to "Docker", 2376 to "Docker TLS", 3000 to "HTTP-Alt",
        3306 to "MySQL", 3389 to "RDP", 4443 to "HTTPS-Alt", 5000 to "UPnP",
        5060 to "SIP", 5353 to "mDNS", 5432 to "PostgreSQL", 5672 to "AMQP",
        5900 to "VNC", 5985 to "WinRM", 5986 to "WinRM TLS", 6379 to "Redis",
        6443 to "Kubernetes", 7000 to "AirPlay", 8000 to "HTTP-Alt", 8008 to "HTTP-Alt",
        8080 to "HTTP-Proxy", 8081 to "HTTP-Alt", 8086 to "InfluxDB", 8443 to "HTTPS-Alt",
        8888 to "HTTP-Alt", 9000 to "HTTP-Alt", 9090 to "Prometheus", 9100 to "JetDirect",
        9200 to "Elasticsearch", 9300 to "Elasticsearch", 10000 to "Webmin",
        11211 to "Memcached", 27017 to "MongoDB", 49152 to "UPnP",
    )

    fun serviceName(port: Int): String = services[port] ?: "unknown"

    fun browserUrl(host: String, port: Int, protocol: PortProtocol = PortProtocol.TCP): String? {
        if (protocol != PortProtocol.TCP) return null
        return when (port) {
            443, 8443 -> "https://$host:$port"
            80, 8000, 8008, 8080, 8081, 8086, 8888, 9000 -> "http://$host:$port"
            else -> null
        }
    }

    fun portsForPreset(preset: PortPreset, customInput: String = ""): Result<List<Int>> =
        runCatching {
            when (preset) {
                PortPreset.TOP_20 -> TOP_20
                PortPreset.TOP_100 -> TOP_100
                PortPreset.WEB -> WEB
                PortPreset.COMMON -> COMMON
                PortPreset.PORT_1_1024 -> (1..1024).toList()
                PortPreset.FULL -> (1..65535).toList()
                PortPreset.CUSTOM -> parsePorts(customInput)
            }
        }

    fun parsePorts(input: String): List<Int> {
        val text = input.trim()
        if (text.isEmpty()) throw PortListException(PortListError.EMPTY)
        val result = sortedSetOf<Int>()
        val tokens = text.split(Regex("[,\\s]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) throw PortListException(PortListError.EMPTY)
        for (token in tokens) {
            if (token.contains('-')) {
                val bounds = token.split('-')
                if (bounds.size != 2) throw PortListException(PortListError.INVALID)
                val start = bounds[0].trim().toIntOrNull()
                    ?: throw PortListException(PortListError.INVALID)
                val end = bounds[1].trim().toIntOrNull()
                    ?: throw PortListException(PortListError.INVALID)
                if (start !in 1..65535 || end !in 1..65535 || start > end) {
                    throw PortListException(PortListError.INVALID)
                }
                if (end - start + 1 > MAX_PORTS) throw PortListException(PortListError.TOO_MANY)
                for (port in start..end) {
                    result.add(port)
                    if (result.size > MAX_PORTS) throw PortListException(PortListError.TOO_MANY)
                }
            } else {
                val port = token.toIntOrNull() ?: throw PortListException(PortListError.INVALID)
                if (port !in 1..65535) throw PortListException(PortListError.INVALID)
                result.add(port)
                if (result.size > MAX_PORTS) throw PortListException(PortListError.TOO_MANY)
            }
        }
        return result.toList()
    }
}
