package com.snapmind.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val sourceApp: String = "",
    val capturedAtMillis: Long,
    val width: Int,
    val height: Int,
    val aiTitle: String = "",
    val aiDescription: String = "",
    val tagsCsv: String = "",
    val ocrText: String = "",
    val searchDateTokens: String = buildDateSearchTokens(capturedAtMillis),
    val status: IndexingStatus = IndexingStatus.PENDING
)

/**
 * Room FTS4 virtual table backed by [ScreenshotEntity] for instant offline full-text search
 * across file name, source app name, standalone month/date formats, AI title, description, tags, and Hindi+English OCR text.
 */
@Fts4(contentEntity = ScreenshotEntity::class)
@Entity(tableName = "screenshots_fts")
data class ScreenshotFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Int,
    val displayName: String,
    val sourceApp: String,
    val searchDateTokens: String,
    val aiTitle: String,
    val aiDescription: String,
    val tagsCsv: String,
    val ocrText: String
)

fun buildDateSearchTokens(timestampMillis: Long): String {
    val date = Date(timestampMillis)
    val patterns = listOf(
        "MMM",         // Dec (standalone short month)
        "MMMM",        // December (standalone full month)
        "yyyy",        // 2026
        "ddMMMyyyy",   // 22Dec2026
        "ddMMMMyyyy",  // 22December2026
        "ddMMyyyy",    // 22122026
        "MMyy",        // 1226
        "ddMM",        // 2212
        "ddMMM",       // 22Dec
        "yyyyMMdd",    // 20261222
        "dd-MM-yyyy",  // 22-12-2026
        "yyyy-MM-dd",  // 2026-12-22
        "dd MMM yyyy", // 22 Dec 2026
        "MMMM yyyy"    // December 2026
    )
    val enTokens = patterns.joinToString(" ") { pattern ->
        SimpleDateFormat(pattern, Locale.ENGLISH).format(date)
    }
    val hiMonth = SimpleDateFormat("MMMM", Locale("hi", "IN")).format(date)
    return "$enTokens $hiMonth"
}
