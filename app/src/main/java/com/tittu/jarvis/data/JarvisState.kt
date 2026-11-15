package com.tittu.jarvis.data

import kotlinx.coroutines.flow.MutableStateFlow

data class JarvisLog(
    val from: String,
    val text: String,
    val time: Long = System.currentTimeMillis()
)

/** Shared reactive state between service and UI */
object JarvisState {
    val isListening = MutableStateFlow(false)
    val lastHeard = MutableStateFlow("")
    val logs = MutableStateFlow(listOf<JarvisLog>())

    fun addLog(from: String, text: String) {
        if (text.isBlank()) return
        logs.value = (logs.value + JarvisLog(from, text.trim())).takeLast(40)
    }

    fun clear() {
        logs.value = emptyList()
        lastHeard.value = ""
    }
}
