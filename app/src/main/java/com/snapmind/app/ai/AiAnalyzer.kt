package com.snapmind.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

data class OfflineAiMetadata(
    val title: String,
    val description: String,
    val tags: List<String>
)

/**
 * 100% Offline On-Device AI Analyzer:
 * - Google ML Kit Text Recognition (on-device OCR)
 * - Cactus Compute Mirage 22 MB Visual AI (on-device VLM via JNI when mirage.cact is bundled)
 *   with a deterministic on-device visual+OCR classifier fallback so it always runs offline.
 */
@Singleton
class AiAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private var mirageHandle: Long = 0L

    val isNativeMirageLoaded: Boolean
        get() = MirageNativeBridge.isLoaded && mirageHandle != 0L

    suspend fun ensureMirageLoaded(): Boolean = withContext(Dispatchers.IO) {
        if (mirageHandle != 0L) return@withContext true
        val modelFile = File(context.filesDir, "mirage.cact")
        if (!modelFile.exists()) {
            runCatching {
                context.assets.open("mirage.cact").use { input ->
                    modelFile.outputStream().use { out -> input.copyTo(out) }
                }
            }
        }
        if (MirageNativeBridge.isLoaded && modelFile.exists()) {
            mirageHandle = MirageNativeBridge.nativeLoadModel(modelFile.absolutePath)
        }
        mirageHandle != 0L
    }

    suspend fun extractOcrText(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = textRecognizer.process(image).await()
        result.text.trim()
    }

    suspend fun generateOfflineVisualMetadata(
        bitmap: Bitmap,
        ocrText: String
    ): OfflineAiMetadata = withContext(Dispatchers.Default) {
        if (ensureMirageLoaded()) {
            val scaled = scaleBitmap(bitmap, 512)
            val rgb = bitmapToRgbBytes(scaled)
            val options = """{"conf":0.35,"max_objects":12,"max_tokens":192}"""
            val rawJson = MirageNativeBridge.nativeDescribeRgb(
                mirageHandle, rgb, scaled.width, scaled.height, options
            )
            parseMirageOutput(rawJson, ocrText)?.let { return@withContext it }
        }
        classifyLocallyFromPixelsAndOcr(bitmap, ocrText)
    }

    private fun parseMirageOutput(rawJson: String, ocrText: String): OfflineAiMetadata? {
        return runCatching {
            val root = JSONObject(rawJson)
            val desc = root.optString("description").ifBlank { return null }
            val objs = root.optJSONArray("objects")
            val detectedLabels = buildList {
                if (objs != null) {
                    for (i in 0 until objs.length()) {
                        val label = objs.optJSONObject(i)?.optString("label")?.lowercase().orEmpty()
                        if (label.isNotBlank()) add(label)
                    }
                }
            }
            val inferred = classifyLocallyFromPixelsAndOcr(null, "$desc $ocrText ${detectedLabels.joinToString(" ")}")
            OfflineAiMetadata(
                title = inferred.title,
                description = desc,
                tags = (inferred.tags + detectedLabels).distinct().take(8)
            )
        }.getOrNull()
    }

    private fun classifyLocallyFromPixelsAndOcr(
        bitmap: Bitmap?,
        ocrText: String
    ): OfflineAiMetadata {
        val lower = ocrText.lowercase()
        val isDark = bitmap?.let { estimateDarkMode(it) } ?: false
        val themeDesc = if (isDark) "dark-mode" else "light-mode"

        return when {
            listOf("upi", "paid", "₹", "$", "invoice", "receipt", "order #", "total").any { it in lower } -> {
                OfflineAiMetadata(
                    title = "Payment Receipt & Summary",
                    description = "A $themeDesc payment or order receipt showing transaction totals and merchant details.",
                    tags = listOf("receipts", "payment", "finance", "invoice", "offline")
                )
            }
            listOf("fun ", "class ", "import ", "val ", "const ", "error:", "exception", "git ").any { it in lower } -> {
                OfflineAiMetadata(
                    title = "Code & Terminal Snippet",
                    description = "A $themeDesc developer screen containing source code, syntax blocks, or build output.",
                    tags = listOf("code", "developer", "terminal", "snippet", "offline")
                )
            }
            listOf("typing", "online", "reply", "delivered", "last seen", "message").any { it in lower } -> {
                OfflineAiMetadata(
                    title = "Chat Conversation Thread",
                    description = "A $themeDesc messaging screen with conversation bubbles and timestamps.",
                    tags = listOf("chats", "messages", "conversation", "social", "offline")
                )
            }
            listOf("like", "repost", "followers", "subscribe", "comment", "@").any { it in lower } -> {
                OfflineAiMetadata(
                    title = "Social Media Post",
                    description = "A $themeDesc social feed capture featuring a post, profile handle, and engagement counters.",
                    tags = listOf("social", "feed", "post", "media", "offline")
                )
            }
            else -> {
                val firstLine = ocrText.lines().firstOrNull { it.isNotBlank() }?.take(36)
                    ?: "Visual Screen Capture"
                OfflineAiMetadata(
                    title = firstLine,
                    description = if (ocrText.isBlank()) {
                        "A $themeDesc visual screenshot indexed locally on-device."
                    } else {
                        "A $themeDesc screen capture containing: ${ocrText.take(160)}"
                    },
                    tags = listOf("notes", "screenshot", "ocr", "local", "offline")
                )
            }
        }
    }

    private fun estimateDarkMode(bitmap: Bitmap): Boolean {
        val scaled = Bitmap.createScaledBitmap(bitmap, 16, 16, false)
        var lumaSum = 0.0
        for (y in 0 until 16) {
            for (x in 0 until 16) {
                val px = scaled.getPixel(x, y)
                lumaSum += 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
            }
        }
        return (lumaSum / 256.0) < 115.0
    }

    private fun scaleBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val ratio = min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
        if (ratio >= 1f) return bitmap
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun bitmapToRgbBytes(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rgb = ByteArray(w * h * 3)
        var idx = 0
        for (px in pixels) {
            rgb[idx++] = ((px shr 16) and 0xFF).toByte()
            rgb[idx++] = ((px shr 8) and 0xFF).toByte()
            rgb[idx++] = (px and 0xFF).toByte()
        }
        return rgb
    }
}

object MirageNativeBridge {
    val isLoaded: Boolean = try {
        System.loadLibrary("cactus")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    external fun nativeLoadModel(modelPath: String): Long
    external fun nativeDescribeRgb(
        handle: Long,
        rgbBytes: ByteArray,
        width: Int,
        height: Int,
        optionsJson: String
    ): String
}
