package org.pianojockl.netmap.domain

/**
 * Lightweight, non-intrusive device fingerprinting from hostname patterns,
 * already observed open ports and protocol banners. This is a best-effort
 * hint when no MAC address is available (Android 10+ blocks the ARP/neighbor
 * table for normal apps, so OUI vendor lookup cannot run).
 */
object DeviceFingerprinter {
    fun infer(
        hostname: String?,
        openPorts: List<Int> = emptyList(),
        banners: Map<Int, String> = emptyMap(),
    ): String? {
        val host = hostname?.lowercase().orEmpty()
        val bannerText = banners.values.joinToString(" ").lowercase()
        val combined = "$host $bannerText"

        if (bannerText.contains("fritz")) return "AVM FRITZ!"
        if (bannerText.contains("synology")) return "Synology NAS"
        if (bannerText.contains("openwrt")) return "OpenWrt Router"
        if (bannerText.contains("openssh") || bannerText.contains("dropbear")) {
            return "Linux/Unix (SSH)"
        }
        if (bannerText.contains("microsoft") || bannerText.contains("windows")) {
            return "Windows"
        }

        when {
            combined.contains("iphone") -> return "Apple iPhone"
            combined.contains("ipad") -> return "Apple iPad"
            combined.contains("macbook") || combined.contains("imac") -> return "Apple Mac"
            host == "fritz.box" || host.startsWith("fritz.repeater") || host.contains("fritz!") ->
                return "AVM FRITZ!"
            combined.contains("redmi") || combined.contains("xiaomi") || combined.contains("poco") ->
                return "Xiaomi (Redmi/Poco)"
            Regex("""^m\d{4}[a-z0-9]+""").containsMatchIn(host) -> return "Xiaomi (Redmi/Poco)"
            combined.contains("samsung") || combined.contains("galaxy") ||
                Regex("""^sm-[a-z0-9]+""").containsMatchIn(host) -> return "Samsung"
            combined.contains("pixel") -> return "Google Pixel"
            combined.contains("oneplus") -> return "OnePlus"
            combined.contains("huawei") -> return "Huawei"
            combined.contains("oppo") -> return "OPPO"
            combined.contains("vivo") -> return "vivo"
            combined.contains("motorola") || combined.contains("moto") -> return "Motorola"
            combined.contains("sony") || combined.contains("playstation") -> return "Sony"
            combined.contains("xbox") -> return "Microsoft Xbox"
            combined.contains("nintendo") -> return "Nintendo"
            combined.contains("tesla") -> return "Tesla"
            combined.contains("sonos") -> return "Sonos"
            combined.contains("roku") -> return "Roku"
            combined.contains("chromecast") || combined.contains("googlehome") -> return "Google"
            combined.contains("echo") || combined.contains("firetv") || combined.contains("amazon") ->
                return "Amazon"
            combined.contains("espressif") || combined.contains("esp_") -> return "Espressif (ESP)"
            combined.contains("raspberry") || combined.contains("raspberrypi") -> return "Raspberry Pi"
            combined.contains("unifi") || combined.contains("ubiquiti") -> return "Ubiquiti (UniFi)"
            combined.contains("synology") -> return "Synology NAS"
            combined.contains("qnap") -> return "QNAP NAS"
            combined.contains("printer") || combined.contains("drucker") -> return "Drucker"
            combined.contains("android_") -> return "Android-Gerät"
        }

        if (openPorts.isNotEmpty()) {
            if (62078 in openPorts) return "Apple iPhone/iPad"
            if (3389 in openPorts) return "Windows (RDP)"
            if (139 in openPorts || 445 in openPorts) return "Windows/Samba"
            if (9100 in openPorts || 515 in openPorts || 631 in openPorts) return "Drucker (JetDirect/IPP)"
            if (8008 in openPorts || 8009 in openPorts) return "Google Chromecast"
            if (5000 in openPorts || 7000 in openPorts) return "Apple AirPlay / Streaming"
            if (548 in openPorts) return "Apple (AFP)"
            if (22 in openPorts) return "Linux/Unix (SSH)"
            if (53 in openPorts) return "Router / DNS"
            if (1883 in openPorts) return "IoT (MQTT)"
            if (80 in openPorts || 443 in openPorts) return "Web-Oberfläche (HTTP/HTTPS)"
        }
        return null
    }
}
