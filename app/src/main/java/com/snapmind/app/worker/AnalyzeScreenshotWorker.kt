package com.snapmind.app.worker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.snapmind.app.ai.AiAnalyzer
import com.snapmind.app.data.local.IndexingStatus
import com.snapmind.app.data.local.ScreenshotDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * 100% Offline WorkManager CoroutineWorker:
 * 1. Runs Google ML Kit on-device OCR.
 * 2. Runs on-device Visual AI (Mirage 22 MB VLM / local pixel+OCR classifier) to generate
 *    a concise Title, Description, and 5-8 searchable Tags.
 * 3. Merges everything into Room + FTS4 with zero network calls.
 */
@HiltWorker
class AnalyzeScreenshotWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val dao: ScreenshotDao,
    private val aiAnalyzer: AiAnalyzer
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val screenshotId = inputData.getLong(KEY_SCREENSHOT_ID, -1L)
        if (screenshotId <= 0L) return Result.failure()

        val entity = dao.getById(screenshotId) ?: return Result.failure()
        val bitmap = decodeBitmap(Uri.parse(entity.imageUri)) ?: return Result.failure()

        return try {
            val ocrText = runCatching { aiAnalyzer.extractOcrText(bitmap) }
                .getOrDefault(entity.ocrText)

            dao.updateOcrResult(screenshotId, ocrText, IndexingStatus.OCR_ONLY)

            val metadata = aiAnalyzer.generateOfflineVisualMetadata(bitmap, ocrText, entity.displayName)
            dao.updateMergedAiResult(
                id = screenshotId,
                title = metadata.title,
                description = metadata.description,
                tagsCsv = metadata.tags.joinToString(","),
                ocrText = ocrText,
                sourceApp = metadata.sourceApp,
                status = IndexingStatus.AI_READY
            )
            Result.success()
        } catch (_: Exception) {
            dao.updateOcrResult(screenshotId, entity.ocrText, IndexingStatus.FAILED)
            Result.failure()
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeBitmap(uri: Uri): Bitmap? {
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }

    companion object {
        const val KEY_SCREENSHOT_ID = "screenshot_id"
    }
}
