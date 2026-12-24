package org.pianojockl.netmap.data.history

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.pianojockl.netmap.domain.DiscoveredDevice

@Entity(tableName = "scan_sessions")
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val network: String,
    val startedAt: Long,
    val finishedAt: Long,
    val deviceCount: Int,
)

@Entity(
    tableName = "scan_devices",
    foreignKeys = [
        ForeignKey(
            entity = ScanSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class ScanDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val ip: String,
    val mac: String? = null,
    val vendor: String? = null,
    val hostname: String? = null,
    val latencyMs: Long? = null,
    val openPorts: String = "",
    val isGateway: Boolean = false,
    val foundViaArp: Boolean = false,
) {
    fun portList(): List<Int> =
        openPorts.split(',').mapNotNull { it.trim().toIntOrNull() }

    fun toDiscoveredDevice(): DiscoveredDevice = DiscoveredDevice(
        ip = ip,
        mac = mac,
        vendor = vendor,
        hostname = hostname,
        latencyMs = latencyMs,
        openPorts = portList(),
        isGateway = isGateway,
        foundViaArp = foundViaArp,
    )

    companion object {
        fun fromDevice(sessionId: Long, device: DiscoveredDevice): ScanDeviceEntity =
            ScanDeviceEntity(
                sessionId = sessionId,
                ip = device.ip,
                mac = device.mac,
                vendor = device.vendor,
                hostname = device.hostname,
                latencyMs = device.latencyMs,
                openPorts = device.openPorts.joinToString(","),
                isGateway = device.isGateway,
                foundViaArp = device.foundViaArp,
            )
    }
}
