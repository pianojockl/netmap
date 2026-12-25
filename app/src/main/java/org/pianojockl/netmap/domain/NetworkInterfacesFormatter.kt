package org.pianojockl.netmap.domain

object NetworkInterfacesFormatter {
    fun format(snapshot: NetworkInterfacesSnapshot): String = buildString {
        appendLine("NetMap network diagnostics")
        appendLine()
        appendLine("Active network for NetMap:")
        val active = snapshot.activeNetwork
        if (active == null) {
            appendLine("  (none)")
        } else {
            formatAndroidNetwork(active, "  ")
        }
        appendLine()
        appendLine("Android networks (${snapshot.networks.size}):")
        for (network in snapshot.networks) {
            formatAndroidNetwork(network, "  ")
            appendLine()
        }
        appendLine("OS interfaces (${snapshot.osInterfaces.size}):")
        for (iface in snapshot.osInterfaces) {
            val flags = buildList {
                add(if (iface.isUp) "UP" else "DOWN")
                if (iface.isLoopback) add("LOOPBACK")
                if (iface.isVirtual) add("VIRTUAL")
                if (iface.isPointToPoint) add("P2P")
                if (iface.supportsMulticast) add("MULTICAST")
            }.joinToString(",")
            appendLine("  ${iface.name} [interface ${iface.index}] flags=$flags mtu=${iface.mtu}")
            iface.displayName?.let { appendLine("    displayName=$it") }
            iface.hardwareAddress?.let { appendLine("    mac=$it") }
            if (iface.addresses.isEmpty()) {
                appendLine("    addresses=(none)")
            } else {
                appendLine("    addresses=${iface.addresses.joinToString(", ")}")
            }
        }
    }.trimEnd()

    private fun StringBuilder.formatAndroidNetwork(network: AndroidNetworkInfo, indent: String) {
        val flags = buildList {
            if (network.isActive) add("ACTIVE")
            if (network.hasVpn) add("VPN")
            if (network.hasInternet) add("INTERNET")
            if (network.isValidated) add("VALIDATED")
        }.joinToString(",")
        appendLine("${indent}transport=${network.transport} interface=${network.interfaceName ?: "?"} handle=${network.handle ?: "?"} flags=$flags")
        appendLine("${indent}ipv4=${network.ipv4Addresses.joinToString(", ").ifEmpty { "(none)" }}")
        if (network.ipv6Addresses.isNotEmpty()) {
            appendLine("${indent}ipv6=${network.ipv6Addresses.joinToString(", ")}")
        }
        appendLine("${indent}gateway=${network.gateway ?: "(none)"} dns=${network.dnsServers.joinToString(", ").ifEmpty { "(none)" }}")
        if (network.routes.isNotEmpty()) {
            appendLine("${indent}routes=${network.routes.joinToString("; ")}")
        }
    }
}
