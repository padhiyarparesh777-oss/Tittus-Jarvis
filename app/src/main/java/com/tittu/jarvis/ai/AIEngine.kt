package com.tittu.jarvis.ai

import com.tittu.jarvis.control.DeviceController
import com.tittu.jarvis.data.JarvisState
import com.tittu.jarvis.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AiAction(val type: String, val param: String = "")
data class CmdResult(
    val reply: String,
    val action: AiAction? = null,
    val provider: String? = null,
    val isError: Boolean = false
)

data class ChatTurn(val user: String, val assistant: String)

/**
 * Multi-provider AI brain with rolling conversation memory and automatic fallback:
 *  1. Groq (llama-3.3-70b-versatile)
 *  2. Google Gemini (gemini-2.5-flash)
 *  3. OpenRouter (meta-llama/llama-3.3-70b-instruct:free)
 */
object AIEngine {

    private const val MAX_HISTORY_TURNS = 6
    private val history = ArrayDeque<ChatTurn>()

    private val SYSTEM_PROMPT = """
You are JARVIS, the personal AI assistant of your user "Tittu" (inspired by Iron Man).
Reply in the SAME language/style the user speaks (Hindi, Hinglish or English).
Keep replies SHORT and sharp (max 2-3 sentences) like a real voice assistant.

You CAN control the phone. Always respond ONLY with a valid JSON object (no markdown fences, no extra text):
{"reply":"<short spoken reply>","action":{"type":"<action>","param":"<param or empty>"}}
If no device action is needed, set "action" to null.

Available action types:
open_app, torch_on, torch_off, call, sms, whatsapp, volume_up, volume_down, mute, unmute,
brightness_up, brightness_down, brightness_max, brightness_min, brightness_set, lock_screen,
screenshot, go_back, go_home, recents, notifications, quick_settings, wifi_panel,
bluetooth_settings, battery_status, time_now, date_now, set_alarm, set_timer, web_search,
open_url, youtube_search, play_media, media_next, media_prev, tap_text, unknown

Param format rules:
- open_app: app name (e.g. "whatsapp")
- call: contact name or phone number
- sms: "<contact_or_number>|<message>"
- whatsapp: "<contact_or_number>|<message>"
- brightness_set: percentage "0"-"100"
- set_alarm: "HH:mm" (24-hour, e.g. "07:30" or "19:00")
- set_timer: total seconds as integer string (e.g. "600" for 10 min)
- web_search / youtube_search / open_url / tap_text: query or url or label
""".trimIndent()

    fun clearHistory() {
        synchronized(history) { history.clear() }
    }

    internal fun snapshotHistory(): List<ChatTurn> =
        synchronized(history) { history.toList() }

    private fun recordTurn(userText: String, reply: String) {
        if (userText.isBlank() || reply.isBlank()) return
        synchronized(history) {
            if (history.size >= MAX_HISTORY_TURNS) history.removeFirst()
            history.addLast(ChatTurn(userText, reply))
        }
    }

    internal fun selectProviders(providerPref: String): List<String> = when (providerPref.lowercase()) {
        "gemini" -> listOf("gemini")
        "groq" -> listOf("groq")
        "openrouter" -> listOf("openrouter")
        else -> listOf("groq", "gemini", "openrouter")
    }

    suspend fun ask(userText: String): CmdResult = withContext(Dispatchers.IO) {
        val c = DeviceController.ctx()
        val providerPref = Prefs.get(c, Prefs.PROVIDER, "auto")
        val order = selectProviders(providerPref)
        val turns = snapshotHistory()

        var missingKeys = 0
        val errors = mutableListOf<String>()

        for (p in order) {
            try {
                val content = when (p) {
                    "groq" -> {
                        val key = Prefs.get(c, Prefs.GROQ_KEY).trim()
                        if (key.isBlank()) throw NoKeyException("groq")
                        groq(key, turns, userText)
                    }
                    "gemini" -> {
                        val key = Prefs.get(c, Prefs.GEMINI_KEY).trim()
                        if (key.isBlank()) throw NoKeyException("gemini")
                        gemini(key, turns, userText)
                    }
                    else -> {
                        val key = Prefs.get(c, Prefs.OPENROUTER_KEY).trim()
                        if (key.isBlank()) throw NoKeyException("openrouter")
                        openrouter(key, turns, userText)
                    }
                }
                val parsed = parseResponse(content, p.uppercase())
                JarvisState.activeProvider.value = p.uppercase()
                recordTurn(userText, parsed.reply)
                return@withContext parsed
            } catch (_: NoKeyException) {
                missingKeys++
            } catch (e: Exception) {
                errors += "${p.uppercase()}: ${summarizeError(e)}"
            }
        }

        formatFailureMessage(missingKeys, order.size, errors, providerPref)
    }

    internal fun formatFailureMessage(
        missingKeys: Int,
        totalProviders: Int,
        errors: List<String>,
        providerPref: String
    ): CmdResult {
        if (missingKeys >= totalProviders) {
            return CmdResult(
                reply = "Koi AI API key configured nahi hai (${providerPref.uppercase()}). " +
                    "Settings (⚙) me Groq, Gemini ya OpenRouter ki free key daalo — offline commands abhi bhi chalenge.",
                isError = true
            )
        }
        val detail = errors.lastOrNull() ?: "network error"
        return CmdResult(
            reply = "AI server se response nahi mila ($detail). Internet ya API key check karo.",
            isError = true
        )
    }

    private fun summarizeError(e: Exception): String {
        val msg = e.message ?: e.javaClass.simpleName
        return when {
            msg.contains("HTTP 401") || msg.contains("HTTP 403") -> "invalid API key"
            msg.contains("HTTP 429") -> "rate limit reached"
            msg.contains("HTTP 400") -> "bad request"
            msg.contains("HTTP 5") -> "server error"
            msg.contains("UnknownHost", ignoreCase = true) -> "no internet"
            msg.contains("timeout", ignoreCase = true) -> "request timeout"
            else -> msg.take(60)
        }
    }

    private class NoKeyException(who: String) : Exception("no key: $who")

    // ---------------- Providers ----------------

    private fun groq(key: String, turns: List<ChatTurn>, userText: String): String {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            turns.forEach { t ->
                put(JSONObject().put("role", "user").put("content", t.user))
                put(JSONObject().put("role", "assistant").put("content", t.assistant))
            }
            put(JSONObject().put("role", "user").put("content", userText))
        }
        val body = JSONObject().apply {
            put("model", "llama-3.3-70b-versatile")
            put("temperature", 0.5)
            put("max_tokens", 350)
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", messages)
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

    private fun gemini(key: String, turns: List<ChatTurn>, userText: String): String {
        val contents = JSONArray().apply {
            turns.forEach { t ->
                put(
                    JSONObject().put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", t.user)))
                )
                put(
                    JSONObject().put("role", "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", t.assistant)))
                )
            }
            put(
                JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", userText)))
            )
        }
        val body = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
            )
            put("contents", contents)
            put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.5)
                    .put("maxOutputTokens", 350)
                    .put("responseMimeType", "application/json")
            )
        }
        val resp = httpPost(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",
            body.toString(),
            mapOf("x-goog-api-key" to key)
        )
        return JSONObject(resp)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
            .getJSONObject(0).getString("text")
    }

    private fun openrouter(key: String, turns: List<ChatTurn>, userText: String): String {
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            turns.forEach { t ->
                put(JSONObject().put("role", "user").put("content", t.user))
                put(JSONObject().put("role", "assistant").put("content", t.assistant))
            }
            put(JSONObject().put("role", "user").put("content", userText))
        }
        val body = JSONObject().apply {
            put("model", "meta-llama/llama-3.3-70b-instruct:free")
            put("temperature", 0.5)
            put("max_tokens", 350)
            put("messages", messages)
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

    // ---------------- Parsing & HTTP ----------------

    internal fun parseResponse(content: String, provider: String? = null): CmdResult {
        val stripped = content.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return try {
            val start = stripped.indexOf('{')
            val end = stripped.lastIndexOf('}')
            if (start >= 0 && end > start) {
                val obj = JSONObject(stripped.substring(start, end + 1))
                val actionObj = obj.optJSONObject("action")
                val action = actionObj?.let {
                    val type = it.optString("type", "").trim()
                    if (type.isNotBlank() && type != "null" && type != "unknown") {
                        val rawParam = it.opt("param")
                        val param = if (rawParam == null || rawParam == JSONObject.NULL) "" else rawParam.toString()
                        AiAction(type, param)
                    } else null
                }
                val reply = obj.optString("reply", "").ifBlank { stripped }
                CmdResult(reply = reply, action = action, provider = provider)
            } else {
                CmdResult(reply = stripped, action = null, provider = provider)
            }
        } catch (_: Exception) {
            CmdResult(reply = stripped, action = null, provider = provider)
        }
    }

    private fun httpPost(urlStr: String, body: String, headers: Map<String, String>): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw Exception("HTTP $code: ${resp.take(200)}")
            resp
        } finally {
            conn.disconnect()
        }
    }
}
