package com.snapmind.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScreenshotDao {

    @Query("SELECT * FROM screenshots ORDER BY capturedAtMillis DESC")
    fun observeAll(): Flow<List<ScreenshotEntity>>

    @Query("SELECT * FROM screenshots WHERE id = :id")
    fun observeById(id: Long): Flow<ScreenshotEntity?>

    @Query("SELECT * FROM screenshots WHERE id = :id")
    suspend fun getById(id: Long): ScreenshotEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM screenshots WHERE imageUri = :imageUri)")
    suspend fun existsByUri(imageUri: String): Boolean

    /**
     * Full-Text Search using Room FTS4 MATCH.
     * Supports prefix matching (e.g. "receip*") across AI title, description, tags, and OCR text.
     */
    @Query(
        """
        SELECT screenshots.* FROM screenshots
        JOIN screenshots_fts ON screenshots.id = screenshots_fts.rowid
        WHERE screenshots_fts MATCH :ftsQuery
        ORDER BY screenshots.capturedAtMillis DESC
        """
    )
    fun searchFts(ftsQuery: String): Flow<List<ScreenshotEntity>>

    @Query(
        """
        SELECT * FROM screenshots
        WHERE LOWER(tagsCsv) LIKE '%' || LOWER(:tag) || '%'
        ORDER BY capturedAtMillis DESC
        """
    )
    fun filterByTag(tag: String): Flow<List<ScreenshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScreenshotEntity): Long

    @Update
    suspend fun update(entity: ScreenshotEntity)

    @Query(
        """
        UPDATE screenshots
        SET ocrText = :ocrText,
            status = :status
        WHERE id = :id
        """
    )
    suspend fun updateOcrResult(id: Long, ocrText: String, status: IndexingStatus)

    @Query(
        """
        UPDATE screenshots
        SET aiTitle = :title,
            aiDescription = :description,
            tagsCsv = :tagsCsv,
            ocrText = :ocrText,
            sourceApp = :sourceApp,
            status = :status
        WHERE id = :id
        """
    )
    suspend fun updateMergedAiResult(
        id: Long,
        title: String,
        description: String,
        tagsCsv: String,
        ocrText: String,
        sourceApp: String,
        status: IndexingStatus
    )

    @Query("DELETE FROM screenshots WHERE id = :id")
    suspend fun deleteById(id: Long)
}
