package com.snapmind.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey

enum class IndexingStatus {
    PENDING,
    OCR_ONLY,
    AI_READY,
    FAILED
}

@Entity(tableName = "screenshots")
data class ScreenshotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val imageUri: String,
    val displayName: String,
    val capturedAtMillis: Long,
    val width: Int,
    val height: Int,
    val aiTitle: String = "",
    val aiDescription: String = "",
    val tagsCsv: String = "", // Comma-separated tags e.g. "receipt,upi,finance,coffee"
    val ocrText: String = "",
    val status: IndexingStatus = IndexingStatus.PENDING
)

/**
 * Room FTS4 virtual table backed by [ScreenshotEntity] for instant offline full-text search
 * across AI title, AI description, tags, and extracted ML Kit OCR text.
 */
@Fts4(contentEntity = ScreenshotEntity::class)
@Entity(tableName = "screenshots_fts")
data class ScreenshotFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Int,
    val aiTitle: String,
    val aiDescription: String,
    val tagsCsv: String,
    val ocrText: String
)
