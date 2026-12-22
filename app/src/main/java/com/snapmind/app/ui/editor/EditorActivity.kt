package com.snapmind.app.ui.editor

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.snapmind.app.data.repository.ScreenshotRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

@AndroidEntryPoint
class EditorActivity : ComponentActivity() {

    @Inject
    lateinit var repository: ScreenshotRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val tempPath = intent.getStringExtra(EXTRA_TEMP_IMAGE_PATH)
        val imageUriStr = intent.getStringExtra(EXTRA_IMAGE_URI)
        val bitmap = when {
            tempPath != null -> BitmapFactory.decodeFile(tempPath)
            imageUriStr != null -> runCatching {
                contentResolver.openInputStream(Uri.parse(imageUriStr))?.use {
                    BitmapFactory.decodeStream(it)
                }
            }.getOrNull()
            else -> null
        }

        if (bitmap == null) {
            finish()
            return
        }

        setContent {
            CropDoodleEditorScreen(
                sourceBitmap = bitmap,
                onSaveAndIndex = { finalBitmap ->
                    lifecycleScope.launch {
                        repository.saveAndEnqueueAnalysis(finalBitmap)
                        tempPath?.let { File(it).delete() }
                        Toast.makeText(this@EditorActivity, "Saved WebP & indexing offline...", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                },
                onShare = { finalBitmap ->
                    val shareFile = File(File(cacheDir, "captures").apply { mkdirs() }, "share_${System.currentTimeMillis()}.png")
                    FileOutputStream(shareFile).use { finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    val uri = FileProvider.getUriForFile(this@EditorActivity, "$packageName.fileprovider", shareFile)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Share Screenshot"))
                },
                onDiscard = {
                    tempPath?.let { File(it).delete() }
                    finish()
                }
            )
        }
    }

    companion object {
        const val EXTRA_TEMP_IMAGE_PATH = "extra_temp_image_path"
        const val EXTRA_IMAGE_URI = "extra_image_uri"
    }
}
