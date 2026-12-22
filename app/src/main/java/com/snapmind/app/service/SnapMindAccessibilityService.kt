package com.snapmind.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi

class SnapMindAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun captureScreen() {
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardwareBitmap = Bitmap.wrapHardwareBuffer(
                        screenshot.hardwareBuffer,
                        screenshot.colorSpace
                    )
                    val softwareBitmap = hardwareBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                    screenshot.hardwareBuffer.close()
                    hardwareBitmap?.recycle()

                    if (softwareBitmap != null) {
                        CaptureCoordinator.launchEditorWithBitmap(
                            this@SnapMindAccessibilityService,
                            softwareBitmap
                        )
                    }
                }

                override fun onFailure(errorCode: Int) {
                    // Fallback to MediaProjection if Accessibility takeScreenshot fails
                    CaptureCoordinator.requestCapture(this@SnapMindAccessibilityService)
                }
            }
        )
    }

    companion object {
        @Volatile
        var instance: SnapMindAccessibilityService? = null
            private set
    }
}
