package com.tittu.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.tittu.jarvis.control.DeviceController

/**
 * Accessibility service = Jarvis ke haath.
 * Screen padh sakta hai, tap kar sakta hai, gestures, lock, screenshots — sab device control.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        DeviceController.accessibility = this
        Log.i(TAG, "Accessibility connected — Jarvis ke haath active")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive — commands are driven by voice/text, not accessibility events
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (DeviceController.accessibility === this) {
            DeviceController.accessibility = null
        }
        super.onDestroy()
    }

    fun takeScreenshotNow(onResult: (Boolean) -> Unit = {}) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    ContextCompat.getMainExecutor(this),
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val ok = DeviceController.saveScreenshot(screenshot)
                            Log.i(TAG, "screenshot saved: $ok")
                            onResult(ok)
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "screenshot failed: $errorCode")
                            onResult(false)
                        }
                    }
                )
            } catch (e: Exception) {
                Log.w(TAG, "takeScreenshot: ${e.message}")
                onResult(false)
            }
        } else {
            onResult(false)
        }
    }

    companion object {
        private const val TAG = "JarvisA11y"
    }
}
