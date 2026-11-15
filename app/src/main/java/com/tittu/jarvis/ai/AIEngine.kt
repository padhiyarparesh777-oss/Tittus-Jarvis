package com.tittu.jarvis.ai

import com.tittu.jarvis.control.DeviceController
import com.tittu.jarvis.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AiAction(val type: String, val param: String)
data class CmdResult(val reply: String, val action: AiAction? = null)

/**
 * Jarvis ka dimaag — multiple FREE AI models with automatic fallback:
 *  1. Groq (llama-3.3-70b)      — fastest free tier
 *  2. Google Gemini (flash)     — free tier
 *  3. OpenRouter (:free models) — free
 */
object AIEngine {

    private val SYSTEM_PROMPT = """
You are JARVIS, the personal AI assistant of your user "Tittu" (inspired by Iron Man).
Reply in the SAME language/style the user speaks (Hindi, Hinglish or English).
Keep replies SHORT (max 2 sentences) like a real assistant.

You CAN control the phone. When the user asks something that needs a device action,
respond ONLY with this JSON (no markdown, no extra text):
{"reply":"<short spoken reply>","action":{"type":"<action>","param":"<param or empty>"}}

Available action types:
open_app, torch_on, torch_off, call, sms, volume_up, volume_down, mute,
brightness_up, brightness_down, brightness_max, lock_screen, screenshot,
go_back, go_home, recents, notifications, quick_settings, wifi_panel,
bluetooth_settings, battery_status, set_alarm, set_timer, web_search,
open_url, youtube_search, play_media, tap_text, unknown

Examples:
User: whatsapp kholo -> {"reply":"WhatsApp khol diya","action":{"type":"open_app","param":"whatsapp"}}
User: India ka capital? -> {"reply":"India ka capital New Delhi hai","action":null}
User: mummy ko call lagao -> {"reply":"Mummy ko call lagata hoon","action":{"type":"call","param":"mummy"}}
If no action is needed: "action" must be null.
Always output ONLY the JSON object, nothing else.
""".trimIndent()

    suspend fun ask(userText: String): CmdResult = withContext(Dispatchers.IO) {
        val c = DeviceController.ctx()
        val provider = Prefs.get(c, Prefs.PROVIDER, "auto")
        val order = when (provider) {
            "gemini" -> listOf("gemini")
            "groq" -> listOf("groq")
            "openrouter" -> listOf("openrouter")
            else -> listOf("groq", "gemini", "openrouter")
        }
        var lastErr: Exception? = null
        for (p in order) {
            try {
                val content = when (p) {
                    "groq" -> {
                        val key = Prefs.get(c, Prefs.GROQ_KEY)
                        if (key.isBlank()) throw NoKeyException("groq")
                        groq(key, userText)
                    }
                    "gemini" -> {
                        val key = Prefs.get(c, Prefs.GEMINI_KEY)
                        if (key.isBlank()) throw NoKeyException("gemini")
                        gemini(key, userText)
                    }
                    else -> {
                        val key = Prefs.get(c, Prefs.OPENROUTER_KEY)
                        if (key.isBlank()) throw NoKeyException("openrouter")
                        openrouter(key, userText)
                    }
                }
                return@withContext parse(content)
            } catch (e: NoKeyException) {
                lastErr = e
            } catch (e: Exception) {
                lastErr = e
            }
        }
        CmdResult(
            "Koi AI model ready nahi hai. App ke Setup section me ek free API key daalo " +
                "(Groq / Gemini / OpenRouter), phir main poora dimaag laga dunga. " +
                "(Offline device commands abhi bhi chalenge)"
        )
    }

    private class NoKeyException(val who: String) : Exception("no key: $who")

    // ---------------- Providers ----------------

    private fun groq(key: String, userText: String): String {
        val body = JSONObject().apply {
            put("model", "llama-3.3-70b-versatile")
            put("temperature", 0.6)
            put("max_tokens", 300)
            put("messages", org.json.JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                put(JSONObject().put("role", "user").put("content", userText))
            })
        }
        val resp = httpPost(
            "https://api.groq.com/openai/v1/chat/completions",
            body.toString(),
            mapOf("Authorization" to "Bearer $key")
        )
        return JSONObject(resp)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
    }

    private fun gemini(key: String, userText: String): String {
        val body = JSONObject().apply {
            put("contents", org.json.JSONArray().apply {
                put(JSONObject().put("parts", org.json.JSONArray().apply {
                    put(JSONObject().put("text", "$SYSTEM_PROMPT\n\nUser: $userText"))
                }))
            })
            put("generationConfig", JSONObject().put("temperature", 0.6).put("maxOutputTokens", 300))
        }
        val resp = httpPost(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key",
            body.toString(),
            emptyMap()
        )
        return JSONObject(resp)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
            .getJSONObject(0).getString("text")
    }

    private fun openrouter(key: String, userText: String): String {
        val body = JSONObject().apply {
            put("model", "meta-llama/llama-3.3-70b-instruct:free")
            put("max_tokens", 300)
            put("messages", org.json.JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                put(JSONObject().put("role", "user").put("content", userText))
            })
        }
        val resp = httpPost(
            "https://openrouter.ai/api/v1/chat/completions",
            body.toString(),
            mapOf(
                "Authorization" to "Bearer $key",
                "HTTP-Referer" to "https://github.com/padhiyarparesh777-oss/Tittus-Jarvis",
                "X-Title" to "Tittus Jarvis"
            )
        )
        return JSONObject(resp)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
    }

    // ---------------- Helpers ----------------

    private fun parse(content: String): CmdResult {
        val text = content.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return try {
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start >= 0 && end > start) {
                val obj = JSONObject(text.substring(start, end + 1))
                val action = obj.optJSONObject("action")?.let {
                    val type = it.optString("type", "unknown")
                    if (type.isNotBlank() && type != "null" && type != "unknown")
                        AiAction(type, it.optString("param", ""))
                    else null
                }
                CmdResult(obj.optString("reply", text), action)
            } else CmdResult(text, null)
        } catch (e: Exception) {
            CmdResult(text, null)
        }
    }

    private fun httpPost(urlStr: String, body: String, headers: Map<String, String>): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("Content-Type", "application/json")
        headers.forEach { conn.setRequestProperty(it.key, it.value) }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()
        if (code !in 200..299) throw Exception("HTTP $code: ${resp.take(200)}")
        return resp
    }
}
