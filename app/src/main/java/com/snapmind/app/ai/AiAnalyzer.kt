package com.snapmind.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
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
    val tags: List<String>,
    val sourceApp: String
)

/**
 * 100% Offline On-Device AI Analyzer:
 * - Google ML Kit Latin + Devanagari (Hindi) Text Recognition
 * - Cactus Compute Mirage 22 MB Visual AI (on-device VLM via JNI when mirage.cact is bundled)
 * - Automatic Source App Name detection (WhatsApp, PhonePe, GPay, Paytm, Instagram, Chrome, etc.)
 */
@Singleton
class AiAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val latinRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val hindiRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    private var mirageHandle: Long = 0L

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

    /**
     * Runs BOTH Latin (English/numbers) and Devanagari (Hindi) ML Kit OCR,
     * merging unique lines cleanly.
     */
    suspend fun extractOcrText(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val latinText = runCatching { latinRecognizer.process(image).await().text }.getOrDefault("")
        val hindiText = runCatching { hindiRecognizer.process(image).await().text }.getOrDefault("")

        val mergedLines = linkedSetOf<String>()
        latinText.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { mergedLines.add(it) }
        hindiText.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { mergedLines.add(it) }
        mergedLines.joinToString("\n")
    }

    suspend fun generateOfflineVisualMetadata(
        bitmap: Bitmap,
        ocrText: String,
        displayName: String = ""
    ): OfflineAiMetadata = withContext(Dispatchers.Default) {
        val detectedApp = detectSourceApp(displayName, ocrText)
        val personCount = countPeopleInBitmap(bitmap)

        if (ensureMirageLoaded()) {
            val scaled = scaleBitmap(bitmap, 512)
            val rgb = bitmapToRgbBytes(scaled)
            val options = """{"conf":0.35,"max_objects":12,"max_tokens":192}"""
            val rawJson = MirageNativeBridge.nativeDescribeRgb(
                mirageHandle, rgb, scaled.width, scaled.height, options
            )
            parseMirageOutput(rawJson, ocrText, detectedApp, personCount)?.let { return@withContext it }
        }
        classifyLocallyFromPixelsAndOcr(bitmap, ocrText, detectedApp, personCount)
    }

    private fun countPeopleInBitmap(bitmap: Bitmap): Int {
        return runCatching {
            val scaled = scaleBitmap(bitmap, 480)
            val evenW = (scaled.width and 1.inv()).coerceAtLeast(2)
            val evenH = (scaled.height and 1.inv()).coerceAtLeast(2)
            val rgb565 = Bitmap.createScaledBitmap(scaled, evenW, evenH, true)
                .copy(Bitmap.Config.RGB_565, false)
            val faces = arrayOfNulls<android.media.FaceDetector.Face>(5)
            val count = android.media.FaceDetector(evenW, evenH, 5).findFaces(rgb565, faces)
            rgb565.recycle()
            count
        }.getOrDefault(0)
    }

    fun detectSourceApp(displayName: String, ocrText: String): String {
        val combined = "$displayName\n$ocrText".lowercase()
        val knownApps = listOf(
            "whatsapp" to "WhatsApp",
            "phonepe" to "PhonePe",
            "gpay" to "Google Pay",
            "google pay" to "Google Pay",
            "paytm" to "Paytm",
            "bhim" to "BHIM UPI",
            "instagram" to "Instagram",
            "youtube" to "YouTube",
            "chrome" to "Chrome",
            "swiggy" to "Swiggy",
            "zomato" to "Zomato",
            "amazon" to "Amazon",
            "flipkart" to "Flipkart",
            "telegram" to "Telegram",
            "snapchat" to "Snapchat",
            "twitter" to "X / Twitter",
            "linkedin" to "LinkedIn",
            "gmail" to "Gmail",
            "settings" to "Settings",
            "github" to "GitHub",
            "snapmind" to "SnapMind"
        )
        return knownApps.firstOrNull { (key, _) -> key in combined }?.second ?: ""
    }

    private fun parseMirageOutput(
        rawJson: String,
        ocrText: String,
        detectedApp: String,
        personCount: Int
    ): OfflineAiMetadata? {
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
            val inferred = classifyLocallyFromPixelsAndOcr(
                null,
                "$desc $ocrText ${detectedLabels.joinToString(" ")}",
                detectedApp,
                personCount
            )
            OfflineAiMetadata(
                title = inferred.title,
                description = if (personCount > 0) "$desc (Detected $personCount person)" else desc,
                tags = (inferred.tags + detectedLabels).distinct().take(8),
                sourceApp = detectedApp
            )
        }.getOrNull()
    }

    private fun classifyLocallyFromPixelsAndOcr(
        bitmap: Bitmap?,
        ocrText: String,
        detectedApp: String,
        personCount: Int = 0
    ): OfflineAiMetadata {
        val lower = ocrText.lowercase()
        val isDark = bitmap?.let { estimateDarkMode(it) } ?: false
        val themeDesc = if (isDark) "dark-mode" else "light-mode"
        val appTag = detectedApp.lowercase().replace(" ", "").takeIf { it.isNotBlank() }
        val personTags = if (personCount > 0) listOf("person", "people") else emptyList()
        val personSuffix = if (personCount > 0) " · $personCount person(s) detected" else ""

        return when {
            listOf("upi", "paid", "₹", "$", "invoice", "receipt", "order #", "total", "भुगतान", "रुपये").any { it in lower } -> {
                OfflineAiMetadata(
                    title = if (detectedApp.isNotBlank()) "$detectedApp Receipt" else "Payment Receipt & Summary",
                    description = "A $themeDesc payment or order receipt showing transaction totals and merchant details.$personSuffix",
                    tags = (listOfNotNull("receipts", "payment", "finance", "invoice", appTag, "offline") + personTags).distinct(),
                    sourceApp = detectedApp
                )
            }
            listOf("fun ", "class ", "import ", "val ", "const ", "error:", "exception", "git ").any { it in lower } -> {
                OfflineAiMetadata(
                    title = "Code & Terminal Snippet",
                    description = "A $themeDesc developer screen containing source code, syntax blocks, or build output.$personSuffix",
                    tags = (listOfNotNull("code", "developer", "terminal", "snippet", appTag, "offline") + personTags).distinct(),
                    sourceApp = detectedApp
                )
            }
            listOf("typing", "online", "reply", "delivered", "last seen", "message", "संदेश").any { it in lower } -> {
                OfflineAiMetadata(
                    title = if (detectedApp.isNotBlank()) "$detectedApp Chat" else "Chat Conversation Thread",
                    description = "A $themeDesc messaging screen with conversation bubbles and timestamps.$personSuffix",
                    tags = (listOfNotNull("chats", "messages", "conversation", appTag, "offline") + personTags).distinct(),
                    sourceApp = detectedApp
                )
            }
            listOf("like", "repost", "followers", "subscribe", "comment", "@").any { it in lower } -> {
                OfflineAiMetadata(
                    title = if (detectedApp.isNotBlank()) "$detectedApp Post" else "Social Media Post",
                    description = "A $themeDesc social feed capture featuring a post, profile handle, and engagement counters.$personSuffix",
                    tags = (listOfNotNull("social", "feed", "post", appTag, "offline") + personTags).distinct(),
                    sourceApp = detectedApp
                )
            }
            else -> {
                val firstLine = ocrText.lines().firstOrNull { it.isNotBlank() }?.take(36)
                    ?: if (personCount > 0) "Person / Portrait Capture"
                    else if (detectedApp.isNotBlank()) "$detectedApp Screenshot"
                    else "Visual Screen Capture"
                OfflineAiMetadata(
                    title = firstLine,
                    description = if (ocrText.isBlank()) {
                        "A $themeDesc visual screenshot indexed locally on-device.$personSuffix"
                    } else {
                        "A $themeDesc screen capture containing: ${ocrText.take(160)}$personSuffix"
                    },
                    tags = (listOfNotNull("notes", "screenshot", "ocr", appTag, "offline") + personTags).distinct(),
                    sourceApp = detectedApp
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
