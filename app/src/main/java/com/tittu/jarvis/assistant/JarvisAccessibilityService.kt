package com.tittu.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.tittu.jarvis.control.DeviceController
import com.tittu.jarvis.service.JarvisService

/**
 * Accessibility service = Jarvis ke haath.
 * Screen padh sakta hai, tap kar sakta hai, gestures, screenshots — sab device control.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        DeviceController.accessibility = this
        Log.i("JarvisA11y", "Accessibility connected — Jarvis ke haath active")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive — commands are driven by voice, not events
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        DeviceController.accessibility = null
        super.onDestroy()
    }

    fun takeScreenshotNow() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    { it.run() },
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val ok = DeviceController.saveScreenshot(
                                this@JarvisAccessibilityService, screenshot
                            )
                            Log.i("JarvisA11y", "screenshot saved: $ok")
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w("JarvisA11y", "screenshot failed: $errorCode")
                        }
                    }
                )
            } catch (e: Exception) {
                Log.w("JarvisA11y", "takeScreenshot: ${e.message}")
            }
        }
    }
}
