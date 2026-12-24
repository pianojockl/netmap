package org.pianojockl.netmap.data.history

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ScanSessionEntity::class, ScanDeviceEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao

    companion object {
        fun create(context: Context): HistoryDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                HistoryDatabase::class.java,
                "history.db",
            ).build()
    }
}
