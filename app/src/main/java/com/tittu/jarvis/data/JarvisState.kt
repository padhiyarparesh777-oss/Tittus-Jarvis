package com.tittu.jarvis.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

enum class AssistantPhase {
    STANDBY,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

data class JarvisLog(
    val from: String,
    val text: String,
    val actionTag: String? = null,
    val isError: Boolean = false,
    val time: Long = System.currentTimeMillis()
)

/** Shared reactive state between background services and HUD UI. */
object JarvisState {
    val isListening = MutableStateFlow(false)
    val phase = MutableStateFlow(AssistantPhase.STANDBY)
    val lastHeard = MutableStateFlow("")
    val voiceRms = MutableStateFlow(0f) // Normalized 0f..1f
    val activeProvider = MutableStateFlow("OFFLINE")
    val overlayVisible = MutableStateFlow(false)
    val logs = MutableStateFlow<List<JarvisLog>>(emptyList())

    fun addLog(
        from: String,
        text: String,
        actionTag: String? = null,
        isError: Boolean = false
    ) {
        val clean = text.trim()
        if (clean.isBlank()) return
        logs.update { current ->
            (current + JarvisLog(from = from, text = clean, actionTag = actionTag, isError = isError))
                .takeLast(60)
        }
    }

    fun clear() {
        logs.value = emptyList()
        lastHeard.value = ""
    }
}
