package com.tittu.jarvis.util

import android.content.Context

object Prefs {
    private const val NAME = "jarvis_prefs"

    // Keys
    const val GEMINI_KEY = "gemini_key"
    const val GROQ_KEY = "groq_key"
    const val OPENROUTER_KEY = "openrouter_key"
    const val PROVIDER = "provider"          // auto | gemini | groq | openrouter
    const val VOICE_LANG = "voice_lang"      // en-IN | hi-IN

    fun get(ctx: Context?, key: String, def: String = ""): String =
        ctx?.getSharedPreferences(NAME, 0)?.getString(key, def) ?: def

    fun set(ctx: Context?, key: String, value: String) {
        ctx?.getSharedPreferences(NAME, 0)?.edit()?.putString(key, value)?.apply()
    }
}
