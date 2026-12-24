package org.pianojockl.netmap.data.vendor

import android.content.Context
import org.pianojockl.netmap.domain.IpUtils

class VendorDatabase private constructor(
    private val entries: Map<String, String>,
) {
    fun lookup(mac: String?): String? {
        val prefix = IpUtils.vendorPrefix(mac) ?: return null
        return entries[prefix]
    }

    companion object {
        fun fromLines(lines: Sequence<String>): VendorDatabase {
            val map = HashMap<String, String>()
            lines.forEach { line ->
                val tab = line.indexOf('\t')
                if (tab > 0) {
                    val prefix = line.substring(0, tab).trim().uppercase()
                    val vendor = line.substring(tab + 1).trim()
                    if (prefix.length == 6 && vendor.isNotEmpty()) {
                        map[prefix] = vendor
                    }
                }
            }
            return VendorDatabase(map)
        }

        fun load(context: Context): VendorDatabase {
            val lines = runCatching {
                context.assets.open("oui.tsv").bufferedReader().use { reader ->
                    reader.readLines().asSequence()
                }
            }.getOrDefault(emptySequence())
            return fromLines(lines)
        }
    }
}
