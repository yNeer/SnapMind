package com.snapmind.app.service

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.database.ContentObserver
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import com.snapmind.app.SnapMindApplication
import com.snapmind.app.data.local.StorageFolderPreferences
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Overrides the native screenshot experience:
 * Watches MediaStore for newly captured system screenshots (e.g. Power + VolDown)
 * in the user's configured folders and immediately launches SnapMind's Crop & Doodle Editor.
 */
@AndroidEntryPoint
class ScreenshotObserverService : Service() {

    @Inject
    lateinit var folderPrefs: StorageFolderPreferences

    private var observer: ContentObserver? = null
    private var lastHandledUri: String? = null
    private var lastHandledTimeMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIF_ID, buildNotification())

        val handler = Handler(Looper.getMainLooper())
        val contentObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                if (uri == null || !folderPrefs.isNativeOverrideEnabled()) return
                handlePotentialScreenshot(uri)
            }
        }
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            contentObserver
        )
        observer = contentObserver
    }

    private fun handlePotentialScreenshot(uri: Uri) {
        val now = System.currentTimeMillis()
        if (uri.toString() == lastHandledUri && (now - lastHandledTimeMs) < 2500L) return

        val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.RELATIVE_PATH
        } else {
            MediaStore.Images.Media.DATA
        }
        val nameCol = MediaStore.Images.Media.DISPLAY_NAME

        runCatching {
            contentResolver.query(uri, arrayOf(pathCol, nameCol), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use
                val path = c.getString(c.getColumnIndexOrThrow(pathCol)).orEmpty()
                val name = c.getString(c.getColumnIndexOrThrow(nameCol)).orEmpty()

                // Ignore SnapMind's own saved files to avoid re-opening the editor
                if (path.contains("SnapMind", ignoreCase = true) || name.startsWith("SnapMind_")) return@use

                val isSelectedFolder = folderPrefs.getSelectedFolderPaths().any {
                    path.contains(it, ignoreCase = true)
                } || path.contains("Screenshots", ignoreCase = true)

                if (!isSelectedFolder) return@use

                lastHandledUri = uri.toString()
                lastHandledTimeMs = now

                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { bmp ->
                        CaptureCoordinator.launchEditorWithBitmap(applicationContext, bmp)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        observer?.let { contentResolver.unregisterContentObserver(it) }
        observer = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, SnapMindApplication.CHANNEL_CAPTURE)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("SnapMind Native Override Active")
            .setContentText("New system screenshots open directly in SnapMind Editor.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    companion object {
        private const val NOTIF_ID = 1004
    }
}
