package com.tittu.jarvis.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.view.View
import com.tittu.jarvis.MainActivity
import com.tittu.jarvis.service.JarvisService

/**
 * Digital Assistant role entry point (Android Settings -> Default digital assistant app).
 */
class JarvisVoiceInteractionService : VoiceInteractionService()

class JarvisVoiceSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        JarvisVoiceSession(this)
}

class JarvisVoiceSession(private val ctx: Context) : VoiceInteractionSession(ctx) {

    override fun onShow(args: Bundle?, showRequestId: Int) {
        super.onShow(args, showRequestId)
        val hasMic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            JarvisService.start(ctx)
        } else {
            try {
                ctx.startActivity(
                    Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }
        try {
            hide()
        } catch (_: Exception) {
        }
    }

    override fun onCreateContentView(): View? = null
}
