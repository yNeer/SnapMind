package com.snapmind.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class SnapMindConverters {
    @TypeConverter
    fun fromStatus(status: IndexingStatus): String = status.name

    @TypeConverter
    fun toStatus(value: String): IndexingStatus =
        runCatching { IndexingStatus.valueOf(value) }.getOrDefault(IndexingStatus.PENDING)
}

@Database(
    entities = [ScreenshotEntity::class, ScreenshotFtsEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(SnapMindConverters::class)
abstract class SnapMindDatabase : RoomDatabase() {
    abstract fun screenshotDao(): ScreenshotDao
}
