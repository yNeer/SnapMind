package com.snapmind.app.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.snapmind.app.data.local.IndexingStatus
import com.snapmind.app.data.local.ScreenshotDao
import com.snapmind.app.data.local.ScreenshotEntity
import com.snapmind.app.worker.AnalyzeScreenshotWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScreenshotRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ScreenshotDao,
    private val workManager: WorkManager
) {
    fun observeAll(): Flow<List<ScreenshotEntity>> = dao.observeAll()

    fun observeById(id: Long): Flow<ScreenshotEntity?> = dao.observeById(id)

    fun search(rawQuery: String): Flow<List<ScreenshotEntity>> {
        val sanitized = rawQuery.trim()
            .replace(Regex("[^a-zA-Z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { "$it*" }
        return if (sanitized.isBlank()) dao.observeAll() else dao.searchFts(sanitized)
    }

    fun filterByTag(tag: String): Flow<List<ScreenshotEntity>> = dao.filterByTag(tag)

    /**
     * Saves the flattened cropped/annotated bitmap to MediaStore (Pictures/SnapMind),
     * inserts a PENDING record into Room, and enqueues [AnalyzeScreenshotWorker].
     */
    suspend fun saveAndEnqueueAnalysis(bitmap: Bitmap): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val displayName = "SnapMind_$now.png"
        val savedUri = saveBitmapToMediaStore(bitmap, displayName)

        val entity = ScreenshotEntity(
            imageUri = savedUri.toString(),
            displayName = displayName,
            capturedAtMillis = now,
            width = bitmap.width,
            height = bitmap.height,
            status = IndexingStatus.PENDING
        )
        val rowId = dao.insert(entity)
        enqueueAnalysisWorker(rowId)
        rowId
    }

    fun enqueueAnalysisWorker(screenshotId: Long, requireNetworkForRetry: Boolean = false) {
        val constraints = Constraints.Builder()
            .apply {
                if (requireNetworkForRetry) {
                    setRequiredNetworkType(NetworkType.CONNECTED)
                }
            }
            .build()

        val request = OneTimeWorkRequestBuilder<AnalyzeScreenshotWorker>()
            .setInputData(workDataOf(AnalyzeScreenshotWorker.KEY_SCREENSHOT_ID to screenshotId))
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            "analyze_screenshot_$screenshotId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    suspend fun updateDescription(id: Long, title: String, description: String, tagsCsv: String) {
        val current = dao.getById(id) ?: return
        dao.update(
            current.copy(
                aiTitle = title,
                aiDescription = description,
                tagsCsv = tagsCsv
            )
        )
    }

    suspend fun deleteScreenshot(id: Long) {
        val item = dao.getById(id)
        if (item != null) {
            runCatching {
                context.contentResolver.delete(Uri.parse(item.imageUri), null, null)
            }
            dao.deleteById(id)
        }
    }

    private fun saveBitmapToMediaStore(bitmap: Bitmap, displayName: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SnapMind")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val uri = resolver.insert(collection, values)
            ?: throw IOException("Failed to create MediaStore entry for $displayName")

        resolver.openOutputStream(uri)?.use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw IOException("Failed to compress bitmap")
            }
        } ?: throw IOException("Failed to open output stream for $uri")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
