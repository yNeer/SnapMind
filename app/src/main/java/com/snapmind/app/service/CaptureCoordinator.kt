package com.snapmind.app.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import com.snapmind.app.ui.editor.EditorActivity
import java.io.File
import java.io.FileOutputStream

object CaptureCoordinator {

    fun isAccessibilityEnabled(context: Context): Boolean {
        val expected = "${context.packageName}/${SnapMindAccessibilityService::class.java.name}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun requestCapture(context: Context) {
        val service = SnapMindAccessibilityService.instance
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && service != null) {
            service.captureScreen()
        } else {
            val intent = Intent(context, MediaProjectionPermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchEditorWithBitmap(context: Context, bitmap: Bitmap) {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        val intent = Intent(context, EditorActivity::class.java).apply {
            putExtra(EditorActivity.EXTRA_TEMP_IMAGE_PATH, file.absolutePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(intent)
    }
}
