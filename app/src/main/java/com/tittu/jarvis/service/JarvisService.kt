package com.tittu.jarvis.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.tittu.jarvis.R
import com.tittu.jarvis.control.CommandRouter
import com.tittu.jarvis.control.DeviceController
import com.tittu.jarvis.data.JarvisState
import com.tittu.jarvis.util.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Jarvis ka core voice engine — always-on foreground service:
 * SpeechRecognizer loop -> CommandRouter -> spoken reply (TTS) -> listen again.
 */
class JarvisService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var speech: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var listening = false
    private var busy = false
    private var restarts = 0

    companion object {
        private const val TAG = "JarvisService"
        private const val CHANNEL_ID = "jarvis_channel"
        private const val NOTIF_ID = 1
        const val ACTION_START = "com.tittu.jarvis.START_LISTENING"
        const val ACTION_STOP = "com.tittu.jarvis.STOP_LISTENING"

        var isRunning = false
            private set

        fun start(ctx: Context) {
            try {
                ctx.startForegroundService(Intent(ctx, JarvisService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "start failed: ${e.message}")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        DeviceController.init(this)
        createChannel()
        startForegroundCompat()
        initTts()
        JarvisState.addLog("Jarvis", "System online. Main ready hoon, sir ⚡")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> listening = false
            ACTION_START, null -> listening = true
        }
        if (listening && !busy) startListening()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        listening = false
        speech?.destroy()
        speech = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        isRunning = false
        scope.cancel()
        super.onDestroy()
    }

    // ---------------- Foreground ----------------

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Jarvis Voice Engine", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun startForegroundCompat() {
        val n: Notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Tittu's Jarvis")
            .setContentText("Listening for commands...")
            .setSmallIcon(R.drawable.ic_jarvis)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        isRunning = true
        JarvisState.isListening.value = true
    }

    // ---------------- TTS ----------------

    private fun initTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                // Hinglish feel: try hi-IN then default
                val hi = Locale("hi", "IN")
                if (tts?.setLanguage(hi) == TextToSpeech.LANG_MISSING_DATA ||
                    tts?.setLanguage(hi) == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts?.setLanguage(Locale.US)
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        scope.launch { if (listening && !busy) startListening() }
                    }
                    override fun onError(utteranceId: String?) {
                        scope.launch { if (listening && !busy) startListening() }
                    }
                })
            }
        }
    }

    private fun speak(text: String) {
        if (!ttsReady) return
        try {
            speech?.stopListening()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
        } catch (e: Exception) {
            Log.w(TAG, "tts: ${e.message}")
        }
    }

    // ---------------- Speech loop ----------------

    private fun startListening() {
        if (!listening || busy) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            JarvisState.addLog("Jarvis", "Is device par speech recognition available nahi hai")
            return
        }
        if (speech == null) speech = SpeechRecognizer.createSpeechRecognizer(this)
        val intent = RecognizerIntent.getVoiceDetailsIntent(this)
            ?: Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Prefs.get(this, Prefs.VOICE_LANG, "en-IN"))
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        speech?.setRecognitionListener(listener)
        try {
            speech?.startListening(intent)
        } catch (e: Exception) {
            Log.w(TAG, "startListening: ${e.message}")
            scope.launch {
                delay(1500)
                if (listening && !busy) startListening()
            }
        }
    }

    private fun stopListening() {
        try {
            speech?.stopListening()
        } catch (_: Exception) {
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: android.os.Bundle?) {
            restarts = 0
            JarvisState.isListening.value = true
            JarvisState.lastHeard.value = ""
        }

        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            if (!listening) return
            restarts++
            val wait = if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                400L
            } else if (restarts > 8) 5000L else 1500L
            scope.launch {
                delay(wait)
                if (listening && !busy) startListening()
            }
        }

        override fun onPartialResults(partialResults: android.os.Bundle?) {
            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            list?.firstOrNull()?.let { JarvisState.lastHeard.value = it }
        }

        override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        override fun onBeginningOfSpeech() {}

        override fun onResults(results: android.os.Bundle?) {
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = list?.firstOrNull()
            if (text.isNullOrBlank()) {
                scope.launch { delay(600); if (listening && !busy) startListening() }
                return
            }
            handleCommand(text)
        }
    }

    private fun handleCommand(text: String) {
        busy = true
        stopListening()
        JarvisState.lastHeard.value = text
        JarvisState.addLog("You", text)
        scope.launch {
            val reply = try {
                CommandRouter.process(text).reply
            } catch (e: Exception) {
                "Sorry sir, ek error aa gaya: ${e.message}"
            }
            JarvisState.addLog("Jarvis", reply)
            speak(reply)
            busy = false
            // listening resumes via TTS onDone; if TTS dead, resume directly
            delay(1500)
            if (!ttsReady && listening && !busy) startListening()
        }
    }
}

/**
 * Assistant role hook — jab user long-press home / assistant gesture use karta hai.
 */
class JarvisVoiceSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: android.os.Bundle?): VoiceInteractionSession =
        JarvisVoiceSession(this)
}

class JarvisVoiceSession(private val context: android.content.Context) :
    VoiceInteractionSession(context) {

    override fun onShow(args: android.os.Bundle?, showRequestId: Int) {
        JarvisService.start(context)
        try {
            hide()
        } catch (_: Exception) {
        }
    }

    override fun onCreateContentView(): android.view.View? = null
}

/** Reboot ke baad Jarvis wapas start */
class BootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
        if (intent.action == android.content.Intent.ACTION_BOOT_COMPLETED) {
            JarvisService.start(context)
        }
    }
}
