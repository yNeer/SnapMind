package com.snapmind.app.ai

import android.content.Context
import com.snapmind.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class DownloadProgress {
    data object Idle : DownloadProgress()
    data class Downloading(val percent: Int, val downloadedMb: Float, val totalMb: Float) : DownloadProgress()
    data object Completed : DownloadProgress()
    data class Error(val message: String) : DownloadProgress()
}

object ResourceDownloader {
    private const val MIRAGE_WEIGHTS_URL =
        "https://huggingface.co/Cactus-Compute/mirage/resolve/main/mirage.cact"

    fun areResourcesReady(context: Context): Boolean {
        if (!BuildConfig.REQUIRES_ONLINE_RESOURCE_DOWNLOAD) return true
        val file = File(context.filesDir, "mirage.cact")
        return file.exists() && file.length() > 1_000_000L
    }

    fun downloadMirageResources(context: Context): Flow<DownloadProgress> = flow {
        val target = File(context.filesDir, "mirage.cact")
        if (target.exists() && target.length() > 1_000_000L) {
            emit(DownloadProgress.Completed)
            return@flow
        }

        emit(DownloadProgress.Downloading(0, 0f, 21.6f))
        val tmpFile = File(context.filesDir, "mirage.cact.tmp")

        try {
            val conn = (URL(MIRAGE_WEIGHTS_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            conn.connect()
            if (conn.responseCode !in 200..299) {
                emit(DownloadProgress.Error("HTTP ${conn.responseCode} while fetching AI weights"))
                return@flow
            }

            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: 22_600_000L
            val totalMb = totalBytes / (1024f * 1024f)
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)

            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 99)
                        emit(DownloadProgress.Downloading(pct, downloaded / (1024f * 1024f), totalMb))
                    }
                }
            }
            tmpFile.renameTo(target)
            emit(DownloadProgress.Completed)
        } catch (e: Exception) {
            tmpFile.delete()
            emit(DownloadProgress.Error(e.localizedMessage ?: "Network error during download"))
        }
    }.flowOn(Dispatchers.IO)
}
