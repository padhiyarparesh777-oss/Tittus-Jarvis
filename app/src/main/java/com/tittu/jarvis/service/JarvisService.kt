package com.tittu.jarvis.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.tittu.jarvis.MainActivity
import com.tittu.jarvis.R
import com.tittu.jarvis.control.CommandRouter
import com.tittu.jarvis.control.DeviceController
import com.tittu.jarvis.data.AssistantPhase
import com.tittu.jarvis.data.JarvisState
import com.tittu.jarvis.util.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Jarvis core voice engine — always-on microphone foreground service:
 * SpeechRecognizer loop -> CommandRouter -> spoken TTS reply -> listen again.
 */
class JarvisService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var speech: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var listening = false
    private var busy = false
    private var restarts = 0
    private var restartJob: Job? = null
    private var resumeSafetyJob: Job? = null
    private var overlay: JarvisOverlay? = null

    companion object {
        private const val TAG = "JarvisService"
        private const val CHANNEL_ID = "jarvis_channel"
        private const val NOTIF_ID = 1

        const val ACTION_START = "com.tittu.jarvis.START_LISTENING"
        const val ACTION_STOP = "com.tittu.jarvis.STOP_LISTENING"
        const val ACTION_TEXT_CMD = "com.tittu.jarvis.TEXT_CMD"
        const val ACTION_SHOW_OVERLAY = "com.tittu.jarvis.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.tittu.jarvis.HIDE_OVERLAY"
        const val EXTRA_TEXT = "extra_text"

        @Volatile
        var isRunning = false
            private set

        fun start(ctx: Context): Boolean {
            return try {
                val intent = Intent(ctx, JarvisService::class.java).setAction(ACTION_START)
                ctx.startForegroundService(intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "start failed: ${e.message}")
                JarvisState.phase.value = AssistantPhase.ERROR
                JarvisState.addLog("Jarvis", "Service start nahi ho payi: ${e.message}", isError = true)
                false
            }
        }

        fun stop(ctx: Context) {
            try {
                ctx.startService(Intent(ctx, JarvisService::class.java).setAction(ACTION_STOP))
            } catch (_: Exception) {
            }
        }

        fun sendTextCommand(ctx: Context, text: String) {
            try {
                ctx.startService(
                    Intent(ctx, JarvisService::class.java)
                        .setAction(ACTION_TEXT_CMD)
                        .putExtra(EXTRA_TEXT, text)
                )
            } catch (_: Exception) {
            }
        }

        fun setOverlayEnabled(ctx: Context, enabled: Boolean) {
            if (!isRunning) return
            try {
                val action = if (enabled) ACTION_SHOW_OVERLAY else ACTION_HIDE_OVERLAY
                ctx.startService(Intent(ctx, JarvisService::class.java).setAction(action))
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        DeviceController.init(this)
        createChannel()
        if (!startForegroundCompat()) {
            stopSelf()
            return
        }
        initTts()
        overlay = JarvisOverlay(this) {
            if (listening) stopAndShutdown() else {
                listening = true
                if (!busy) startListening()
            }
        }
        if (Prefs.getBool(this, Prefs.OVERLAY_ENABLED, false) && Settings.canDrawOverlays(this)) {
            overlay?.show()
        }
        JarvisState.addLog("Jarvis", "System online. Main ready hoon, sir ⚡")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasMicPermission()) {
            JarvisState.phase.value = AssistantPhase.ERROR
            JarvisState.addLog("Jarvis", "Microphone permission chahiye — Setup section se allow karo", isError = true)
            stopAndShutdown()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP -> {
                stopAndShutdown()
                return START_NOT_STICKY
            }
            ACTION_SHOW_OVERLAY -> {
                overlay?.show()
                return START_STICKY
            }
            ACTION_HIDE_OVERLAY -> {
                overlay?.hide()
                return START_STICKY
            }
            ACTION_TEXT_CMD -> {
                val cmd = intent.getStringExtra(EXTRA_TEXT).orEmpty()
                if (cmd.isNotBlank()) handleCommand(cmd)
                return START_STICKY
            }
            ACTION_START, null -> {
                listening = true
                if (Prefs.getBool(this, Prefs.OVERLAY_ENABLED, false) && Settings.canDrawOverlays(this)) {
                    overlay?.show()
                }
                if (!busy) startListening()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cleanupState()
        speech?.destroy()
        speech = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        overlay?.hide()
        overlay = null
        scope.cancel()
        super.onDestroy()
    }

    private fun stopAndShutdown() {
        cleanupState()
        stopListening()
        tts?.stop()
        overlay?.hide()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupState() {
        listening = false
        busy = false
        restartJob?.cancel()
        resumeSafetyJob?.cancel()
        isRunning = false
        JarvisState.isListening.value = false
        JarvisState.voiceRms.value = 0f
        JarvisState.phase.value = AssistantPhase.STANDBY
        overlay?.refresh()
    }

    private fun hasMicPermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // ---------------- Foreground Notification ----------------

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Jarvis Voice Engine", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun startForegroundCompat(): Boolean {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Tittu's Jarvis")
            .setContentText("System online — listening for commands")
            .setSmallIcon(R.drawable.ic_jarvis)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .build()

        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIF_ID, notification)
            }
            isRunning = true
            JarvisState.isListening.value = true
            JarvisState.phase.value = AssistantPhase.LISTENING
            true
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed: ${e.message}")
            isRunning = false
            JarvisState.isListening.value = false
            JarvisState.phase.value = AssistantPhase.ERROR
            JarvisState.addLog("Jarvis", "Foreground mic start failed: ${e.message}", isError = true)
            false
        }
    }

    // ---------------- TTS ----------------

    private fun initTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyPreferredTtsLanguage()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        scope.launch {
                            JarvisState.phase.value = AssistantPhase.SPEAKING
                            overlay?.refresh()
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        scope.launch { resumeAfterSpeech() }
                    }

                    @Deprecated("Deprecated in API 21")
                    override fun onError(utteranceId: String?) {
                        scope.launch { resumeAfterSpeech() }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        scope.launch { resumeAfterSpeech() }
                    }
                })
            }
        }
    }

    private fun applyPreferredTtsLanguage() {
        val prefLang = Prefs.get(this, Prefs.VOICE_LANG, "en-IN")
        val target = when (prefLang) {
            "hi-IN" -> Locale("hi", "IN")
            "en-US" -> Locale.US
            else -> Locale("en", "IN")
        }
        val res = tts?.setLanguage(target)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            val hi = Locale("hi", "IN")
            if (tts?.setLanguage(hi) == TextToSpeech.LANG_MISSING_DATA ||
                tts?.setLanguage(hi) == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                tts?.setLanguage(Locale.US)
            }
        }
    }

    private fun speak(text: String): Boolean {
        if (!ttsReady || text.isBlank()) return false
        return try {
            applyPreferredTtsLanguage()
            stopListening()
            JarvisState.phase.value = AssistantPhase.SPEAKING
            overlay?.refresh()
            val status = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
            status == TextToSpeech.SUCCESS
        } catch (e: Exception) {
            Log.w(TAG, "tts: ${e.message}")
            false
        }
    }

    private fun resumeAfterSpeech() {
        resumeSafetyJob?.cancel()
        if (listening && !busy) {
            startListening()
        } else if (!listening) {
            JarvisState.phase.value = AssistantPhase.STANDBY
            overlay?.refresh()
        }
    }

    // ---------------- Speech loop ----------------

    private fun scheduleRestart(delayMs: Long) {
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(delayMs)
            if (listening && !busy) startListening()
        }
    }

    private fun startListening() {
        if (!listening || busy) return
        if (!hasMicPermission()) {
            stopAndShutdown()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            JarvisState.phase.value = AssistantPhase.ERROR
            JarvisState.addLog("Jarvis", "Is device par speech recognition available nahi hai", isError = true)
            stopAndShutdown()
            return
        }

        if (speech == null) {
            speech = SpeechRecognizer.createSpeechRecognizer(this)
        }
        val intent = RecognizerIntent.getVoiceDetailsIntent(this)
            ?: Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Prefs.get(this, Prefs.VOICE_LANG, "en-IN"))
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)

        speech?.setRecognitionListener(listener)
        try {
            speech?.startListening(intent)
            JarvisState.phase.value = AssistantPhase.LISTENING
            JarvisState.isListening.value = true
            overlay?.refresh()
        } catch (e: Exception) {
            Log.w(TAG, "startListening: ${e.message}")
            recreateSpeechRecognizer()
            scheduleRestart(1500L)
        }
    }

    private fun stopListening() {
        try {
            speech?.stopListening()
        } catch (_: Exception) {
        }
        JarvisState.voiceRms.value = 0f
    }

    private fun recreateSpeechRecognizer() {
        try {
            speech?.destroy()
        } catch (_: Exception) {
        }
        speech = null
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            restarts = 0
            JarvisState.isListening.value = true
            JarvisState.phase.value = AssistantPhase.LISTENING
            JarvisState.lastHeard.value = ""
            overlay?.refresh()
        }

        override fun onRmsChanged(rmsdB: Float) {
            // SpeechRecognizer typically reports -2f..10f dB
            val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            JarvisState.voiceRms.value = norm
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            JarvisState.voiceRms.value = 0f
        }

        override fun onError(error: Int) {
            JarvisState.voiceRms.value = 0f
            if (!listening || busy) return
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    JarvisState.addLog("Jarvis", "Microphone permission denied", isError = true)
                    stopAndShutdown()
                    return
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    recreateSpeechRecognizer()
                    scheduleRestart(700L)
                    return
                }
                SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_AUDIO -> {
                    restarts++
                    if (restarts >= 3) recreateSpeechRecognizer()
                }
                else -> restarts++
            }

            val wait = when {
                error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 400L
                restarts > 8 -> 5000L
                else -> 1200L
            }
            scheduleRestart(wait)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            list?.firstOrNull()?.let { JarvisState.lastHeard.value = it }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onBeginningOfSpeech() {}

        override fun onResults(results: Bundle?) {
            JarvisState.voiceRms.value = 0f
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = list?.firstOrNull()
            if (text.isNullOrBlank()) {
                scheduleRestart(500L)
                return
            }
            handleCommand(text)
        }
    }

    private fun handleCommand(text: String) {
        busy = true
        restartJob?.cancel()
        resumeSafetyJob?.cancel()
        stopListening()
        JarvisState.lastHeard.value = text
        JarvisState.phase.value = AssistantPhase.THINKING
        overlay?.refresh()
        JarvisState.addLog("You", text)

        scope.launch {
            val result = try {
                CommandRouter.process(text)
            } catch (e: Exception) {
                com.tittu.jarvis.ai.CmdResult(
                    "Sorry sir, ek error aa gaya: ${e.message}",
                    isError = true
                )
            }
            JarvisState.addLog(
                from = "Jarvis",
                text = result.reply,
                actionTag = result.action?.type?.uppercase(),
                isError = result.isError
            )
            val spoke = speak(result.reply)
            busy = false

            if (spoke) {
                // Safety net in case OEM TTS drops UtteranceProgressListener.onDone
                resumeSafetyJob = scope.launch {
                    delay(12000L)
                    if (listening && !busy) startListening()
                }
            } else {
                delay(600L)
                if (listening && !busy) startListening()
                else if (!listening) {
                    JarvisState.phase.value = AssistantPhase.STANDBY
                    overlay?.refresh()
                }
            }
        }
    }
}

/** Reboot ke baad Jarvis auto-start (only if enabled & mic permission already granted). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!Prefs.getBool(context, Prefs.AUTO_START_BOOT, true)) return
        val hasMic = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            JarvisService.start(context)
        }
    }
}
