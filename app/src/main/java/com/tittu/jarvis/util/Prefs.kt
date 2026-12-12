package com.tittu.jarvis.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persistent preferences with AndroidKeyStore AES-256-GCM encryption for API keys.
 */
object Prefs {
    private const val NAME = "jarvis_prefs"
    private const val KEY_ALIAS = "jarvis_api_key_aes"
    private const val ENC_PREFIX = "enc:v1:"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    // String keys
    const val GEMINI_KEY = "gemini_key"
    const val GROQ_KEY = "groq_key"
    const val OPENROUTER_KEY = "openrouter_key"
    const val PROVIDER = "provider"          // auto | gemini | groq | openrouter
    const val VOICE_LANG = "voice_lang"      // en-IN | hi-IN | en-US

    // Boolean keys
    const val OVERLAY_ENABLED = "overlay_enabled"
    const val AUTO_START_BOOT = "auto_start_boot"

    private val secretKeys = setOf(GEMINI_KEY, GROQ_KEY, OPENROUTER_KEY)

    fun get(ctx: Context?, key: String, def: String = ""): String {
        val raw = ctx?.getSharedPreferences(NAME, Context.MODE_PRIVATE)?.getString(key, null) ?: return def
        if (key !in secretKeys) return raw
        if (!raw.startsWith(ENC_PREFIX)) return raw
        return decrypt(raw) ?: def
    }

    fun set(ctx: Context?, key: String, value: String) {
        val prefs = ctx?.getSharedPreferences(NAME, Context.MODE_PRIVATE) ?: return
        val stored = if (key in secretKeys && value.isNotEmpty()) {
            encrypt(value) ?: value
        } else {
            value
        }
        prefs.edit().putString(key, stored).apply()
    }

    fun getBool(ctx: Context?, key: String, def: Boolean = false): Boolean =
        ctx?.getSharedPreferences(NAME, Context.MODE_PRIVATE)?.getBoolean(key, def) ?: def

    fun setBool(ctx: Context?, key: String, value: Boolean) {
        ctx?.getSharedPreferences(NAME, Context.MODE_PRIVATE)?.edit()?.putBoolean(key, value)?.apply()
    }

    fun hasKey(ctx: Context?, provider: String): Boolean = when (provider) {
        "groq" -> get(ctx, GROQ_KEY).isNotBlank()
        "gemini" -> get(ctx, GEMINI_KEY).isNotBlank()
        "openrouter" -> get(ctx, OPENROUTER_KEY).isNotBlank()
        else -> false
    }

    fun configuredProviders(ctx: Context?): List<String> =
        listOf("groq", "gemini", "openrouter").filter { hasKey(ctx, it) }

    private fun getOrCreateSecretKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) existing
            else {
                val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                kg.init(spec)
                kg.generateKey()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun encrypt(plain: String): String? {
        return try {
            val key = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val ct = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            "$ENC_PREFIX$iv:$ct"
        } catch (_: Exception) {
            null
        }
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val payload = encoded.removePrefix(ENC_PREFIX)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return null
            val key = getOrCreateSecretKey() ?: return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }
}
