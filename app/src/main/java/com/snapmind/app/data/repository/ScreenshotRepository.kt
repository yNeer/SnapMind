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
import android.content.ContentUris
import com.snapmind.app.data.local.StorageFolderPreferences
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScreenshotRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ScreenshotDao,
    private val workManager: WorkManager,
    private val folderPrefs: StorageFolderPreferences
) {
    fun observeAll(): Flow<List<ScreenshotEntity>> = dao.observeAll()

    fun observeById(id: Long): Flow<ScreenshotEntity?> = dao.observeById(id)

    suspend fun scanConfiguredFolders(
        onProgress: (processed: Int, total: Int) -> Unit = { _, _ -> }
    ): Int = withContext(Dispatchers.IO) {
        val selectedPaths = folderPrefs.getSelectedFolderPaths()
        if (selectedPaths.isEmpty()) return@withContext 0

        val scanEmulated = folderPrefs.isEmulatedStorageEnabled()
        val scanSdCard = folderPrefs.isSdCardStorageEnabled()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Images.Media.RELATIVE_PATH
            else MediaStore.Images.Media.DATA
        )

        var added = 0
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val pathCol = cursor.getColumnIndexOrThrow(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Images.Media.RELATIVE_PATH
                    else MediaStore.Images.Media.DATA
                )

                val total = cursor.count.coerceAtLeast(1)
                var processed = 0

                while (cursor.moveToNext()) {
                    processed++
                    onProgress(processed, total)

                    val rawPath = cursor.getString(pathCol) ?: continue
                    val matchesFolder = selectedPaths.any { folder ->
                        rawPath.contains(folder, ignoreCase = true)
                    }
                    if (!matchesFolder) continue

                    val isPrimary = !rawPath.contains("/storage/", ignoreCase = true) ||
                        rawPath.contains("emulated", ignoreCase = true)
                    if (isPrimary && !scanEmulated) continue
                    if (!isPrimary && !scanSdCard) continue

                    val mediaId = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, mediaId).toString()
                    if (dao.existsByUri(uri)) continue

                    val name = cursor.getString(nameCol) ?: "Screenshot_$mediaId.png"
                    val dateMs = cursor.getLong(dateCol) * 1000L
                    val w = cursor.getInt(wCol).coerceAtLeast(1080)
                    val h = cursor.getInt(hCol).coerceAtLeast(2400)

                    val rowId = dao.insert(
                        ScreenshotEntity(
                            imageUri = uri,
                            displayName = name,
                            capturedAtMillis = dateMs,
                            width = w,
                            height = h,
                            status = IndexingStatus.PENDING
                        )
                    )
                    enqueueAnalysisWorker(rowId)
                    added++
                }
            }
        }
        added
    }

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
        val useWebp = folderPrefs.isWebpCompressionEnabled()
        val displayName = if (useWebp) "SnapMind_$now.webp" else "SnapMind_$now.png"
        val savedUri = saveBitmapToMediaStore(bitmap, displayName, useWebp)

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

    private fun saveBitmapToMediaStore(bitmap: Bitmap, displayName: String, useWebp: Boolean): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, if (useWebp) "image/webp" else "image/png")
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
            val format = if (!useWebp) {
                Bitmap.CompressFormat.PNG
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            val quality = if (useWebp) 86 else 100
            if (!bitmap.compress(format, quality, out)) {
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
