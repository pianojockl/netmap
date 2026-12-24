package org.pianojockl.netmap.data.history

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.pianojockl.netmap.domain.DiscoveredDevice

@Dao
abstract class HistoryDao {
    @Insert
    abstract suspend fun insertSession(session: ScanSessionEntity): Long

    @Insert
    abstract suspend fun insertDevices(devices: List<ScanDeviceEntity>)

    @Transaction
    open suspend fun saveScan(session: ScanSessionEntity, devices: List<DiscoveredDevice>): Long {
        val sessionId = insertSession(session)
        if (devices.isNotEmpty()) {
            insertDevices(devices.map { ScanDeviceEntity.fromDevice(sessionId, it) })
        }
        return sessionId
    }

    @Query("SELECT * FROM scan_sessions ORDER BY startedAt DESC")
    abstract fun observeSessions(): Flow<List<ScanSessionEntity>>

    @Query("SELECT * FROM scan_sessions WHERE id = :sessionId LIMIT 1")
    abstract suspend fun getSession(sessionId: Long): ScanSessionEntity?

    @Query("SELECT * FROM scan_devices WHERE sessionId = :sessionId ORDER BY id ASC")
    abstract suspend fun devicesForSession(sessionId: Long): List<ScanDeviceEntity>

    @Query("DELETE FROM scan_sessions WHERE id = :id")
    abstract suspend fun deleteSession(id: Long)

    @Query("DELETE FROM scan_sessions")
    abstract suspend fun clearAll()
}
