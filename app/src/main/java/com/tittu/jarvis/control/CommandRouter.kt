package com.tittu.jarvis.control

import com.tittu.jarvis.ai.AIEngine
import com.tittu.jarvis.ai.AiAction
import com.tittu.jarvis.ai.CmdResult
import java.util.Locale

/**
 * Command Router:
 *  1. Matches fast offline Hinglish/English device commands first (zero latency, works offline).
 *  2. Falls back to AIEngine (Groq / Gemini / OpenRouter) and executes any returned device action.
 */
object CommandRouter {

    private val lockWordRegex = Regex("\\block\\b")
    private val dateRegex = Regex("\\bwhat.*date\\b")
    private val alarmRegex = Regex("(\\d{1,2})(?:\\s*:\\s*(\\d{1,2}))?\\s*(am|pm|baje|bajay|o'?clock)?")
    private val hoursRegex = Regex("(\\d+)\\s*(?:hours?|hrs?|hr|ghant[ae])\\b")
    private val minsRegex = Regex("(\\d+)\\s*(?:minutes?|mins?|min|m)\\b")
    private val secsRegex = Regex("(\\d+)\\s*(?:seconds?|secs?|sec|s)\\b")
    private val fallbackTimerRegex = Regex("(\\d+)\\s*(?:ka\\s+)?timer")
    private val percentRegex = Regex("(\\d{1,3})\\s*%?")
    private val questionWordsRegex = Regex("\\b(what|why|how|when|who|meaning|explain|kya|kyun|kaise|kab|kaun)\\b")

    suspend fun process(textRaw: String): CmdResult {
        val text = textRaw.trim()
        if (text.isBlank()) return CmdResult("Kuch boliye ya type karein, sir.", isError = true)

        val offlineAction = parseOffline(text)
        if (offlineAction != null) {
            val outcome = executeAction(offlineAction)
            return CmdResult(
                reply = outcome.reply,
                action = offlineAction,
                provider = "OFFLINE",
                isError = !outcome.success
            )
        }

        val ai = AIEngine.ask(text)
        val action = ai.action ?: return ai
        val outcome = executeAction(action)
        val finalReply = if (outcome.success) {
            ai.reply
        } else {
            "${ai.reply} (${outcome.reply})"
        }
        return ai.copy(reply = finalReply, isError = ai.isError || !outcome.success)
    }

    /**
     * Pure-Kotlin offline command matcher (tested directly on JVM).
     */
    internal fun parseOffline(textRaw: String): AiAction? {
        val t = textRaw.trim().lowercase()
        if (t.isBlank()) return null

        return when {
            // ---------- Screen / System ----------
            t.contains("screenshot") || t.contains("screen shot") -> AiAction("screenshot")
            lockWordRegex.containsMatchIn(t) && !t.contains("unlock") -> AiAction("lock_screen")
            t == "back" || t.contains("go back") || t.contains("wapas jao") ||
                t.contains("peeche jao") || t.contains("back jao") -> AiAction("go_back")
            t.contains("go home") || t.contains("home screen") || t.contains("home pe jao") ||
                t.contains("home par jao") -> AiAction("go_home")
            t.contains("recent") -> AiAction("recents")
            t.contains("quick setting") -> AiAction("quick_settings")
            t.contains("notification") -> AiAction("notifications")

            // ---------- Volume / Mute ----------
            t.contains("unmute") || t.contains("awaaz on") || t.contains("awaz on") ||
                t.contains("sound on") -> AiAction("unmute")
            t.contains("volume") && (t.contains("up") || t.contains("badha") || t.contains("badhao") || t.contains("tej")) ->
                AiAction("volume_up")
            t.contains("volume") && (t.contains("down") || t.contains("kam") || t.contains("ghata")) ->
                AiAction("volume_down")
            t == "mute" || t.contains("mute karo") || t.contains("phone mute") ||
                t.contains("silent karo") || t.contains("awaaz band") || t.contains("awaz band") ->
                AiAction("mute")

            // ---------- Brightness ----------
            t.contains("brightness") || (t.contains("screen light") && t.contains("badha")) -> when {
                t.contains("max") || t.contains("full") || t.contains("poora") -> AiAction("brightness_max")
                t.contains("min") || t.contains("lowest") -> AiAction("brightness_min")
                t.contains("kam") || t.contains("down") || t.contains("ghata") -> AiAction("brightness_down")
                t.contains("%") || Regex("\\bbrightness\\s+\\d{1,3}\\b").containsMatchIn(t) -> {
                    val pct = percentRegex.find(t.substringAfter("brightness"))?.groupValues?.get(1)?.toIntOrNull()
                    if (pct != null) AiAction("brightness_set", pct.toString()) else AiAction("brightness_up")
                }
                else -> AiAction("brightness_up")
            }

            // ---------- Torch ----------
            t.contains("torch") || t.contains("flashlight") || t.contains("flash light") ||
                t.contains("light on") || t.contains("light off") ||
                t.contains("light jalao") || t.contains("light bujha") -> {
                val on = !t.contains("off") && !t.contains("band") && !t.contains("bujha")
                AiAction(if (on) "torch_on" else "torch_off")
            }

            // ---------- Telemetry / Time / Alarm / Timer ----------
            t.contains("battery") -> AiAction("battery_status")
            t.contains("alarm") -> AiAction("set_alarm", parseAlarmParam(t))
            t.contains("timer") -> AiAction("set_timer", (parseTimerSeconds(t) ?: 0).toString())
            t == "time" || t.contains("kya time") || t.contains("kitne baje") || t.contains("what time") ||
                t.contains("time kya") -> AiAction("time_now")
            t == "date" || t.contains("aaj ki date") || t.contains("aaj ki tarikh") ||
                t.contains("today's date") || t.contains("todays date") ||
                dateRegex.containsMatchIn(t) || t.contains("aaj konsa") || t.contains("aaj kaun") ->
                AiAction("date_now")

            // ---------- Connectivity ----------
            t.contains("wifi") || t.contains("wi-fi") || t.contains("internet setting") ->
                AiAction("wifi_panel")
            t.contains("bluetooth") -> AiAction("bluetooth_settings")

            // ---------- Calls ----------
            t.startsWith("call ") || t.startsWith("dial ") || t.contains("ko call") ||
                t.contains("call lagao") || t.contains("call karo") ||
                t.contains("phone lagao") || t.contains("phone laga") -> {
                var name = t
                    .replace(Regex("^(call|dial)\\s+"), "")
                    .replace(
                        Regex(
                            "\\b(ko\\s+call\\s+lagao|ko\\s+call\\s+karo|ko\\s+call\\s+laga\\s+do|" +
                                "call\\s+lagao|call\\s+karo|call\\s+laga\\s+do|" +
                                "phone\\s+lagao|phone\\s+laga\\s+do|phone\\s+laga|ko\\s+call|call|dial)\\b"
                        ),
                        " "
                    )
                    .replace(Regex("\\b(ko|par|pe|to)\\s*$"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (name.isBlank() && t.contains("call ")) name = t.substringAfter("call ").trim()
                if (name.isBlank()) null else AiAction("call", name)
            }

            // ---------- WhatsApp message ----------
            t.contains("whatsapp") && (t.contains("message") || t.contains("msg") || t.contains("bhejo") || t.contains("send")) -> {
                val (beforeBody, saying) = splitMessageBodyMarkers(t)
                val target = beforeBody
                    .replace(Regex("\\b(whatsapp|pe|par|on|ko|to|message|msg|bhejo|bhej|do|send|likho)\\b"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                AiAction("whatsapp", "$target|$saying")
            }

            // ---------- SMS (require explicit send intent so questions about messages go to AI) ----------
            hasSmsSendIntent(t) -> {
                val (beforeBody, saying) = splitMessageBodyMarkers(t)
                val to = beforeBody
                    .replace(Regex("\\b(send|sms|message|msg|bhejo|bhej|bata|do|likho|ko|to)\\b"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                AiAction("sms", "$to|$saying")
            }

            // ---------- Media / YouTube ----------
            t.contains("youtube") -> {
                val q = t.substringAfter("youtube pe", "")
                    .ifBlank { t.substringAfter("on youtube", "") }
                    .ifBlank { t.substringAfter("youtube", "") }
                    .replace(Regex("^(pe|par|me|mein|chalao|play|search karo|kholo)\\s+"), "")
                    .trim()
                AiAction("youtube_search", q)
            }
            t.contains("next song") || t.contains("next track") || t.contains("agla gaana") ||
                t.contains("agla gana") -> AiAction("media_next")
            t.contains("previous song") || t.contains("previous track") || t.contains("pichla gaana") ||
                t.contains("pichla gana") -> AiAction("media_prev")
            t == "play" || t == "pause" || t == "music" || t.contains("music chalao") ||
                t.contains("gaana chalao") || t.contains("gana chalao") ||
                t.contains("play music") || t.contains("pause music") -> AiAction("play_media")

            // ---------- Web search ----------
            t.startsWith("search ") || t.contains("search karo") ||
                t.contains("google karo") || t.contains("google pe ") -> {
                val q = t
                    .replace(Regex("\\b(search karo|search|google karo|google pe|on google|google)\\b"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (q.isBlank()) null else AiAction("web_search", q)
            }

            // ---------- Screen tap (accessibility) ----------
            t.startsWith("tap ") || t.startsWith("click ") || t.contains("tap karo") -> {
                val target = t.substringAfter("tap ").substringAfter("click ")
                    .replace(Regex("\\b(karo|on screen|par|pe)\\b"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (target.isBlank()) null else AiAction("tap_text", target)
            }

            // ---------- Open apps ----------
            (t.startsWith("open ") || t.startsWith("launch ") || t.contains("kholo") || t.contains("khol do")) &&
                !questionWordsRegex.containsMatchIn(t) -> {
                val name = t
                    .replace(Regex("\\b(open|launch|kholo|khol do|khol de|app|please|the)\\b"), " ")
                    .replace(Regex("[?!.]+$"), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (name.isBlank()) null else AiAction("open_app", name)
            }

            else -> null
        }
    }

    private fun hasSmsSendIntent(t: String): Boolean {
        val mentionsMsg = t.contains("sms") || t.contains("message") || t.contains("msg")
        if (!mentionsMsg) return false
        return t.startsWith("sms ") || t.startsWith("msg ") || t.startsWith("message ") ||
            t.contains("send sms") || t.contains("send message") || t.contains("send msg") ||
            t.contains("bhejo") || t.contains("bhej do") || t.contains("bata do") ||
            t.contains("saying") || t.contains("ko message") || t.contains("ko sms") || t.contains("ko msg")
    }

    private fun splitMessageBodyMarkers(t: String): Pair<String, String> {
        val markers = listOf(" saying ", " that ", " bata do ki ", " bata do ", " ki ")
        for (marker in markers) {
            val idx = t.indexOf(marker)
            if (idx >= 0) {
                return t.substring(0, idx) to t.substring(idx + marker.length).trim()
            }
        }
        return t to ""
    }

    internal fun parseAlarmParam(t: String): String {
        val m = alarmRegex.find(t) ?: return ""
        var hour = m.groupValues[1].toIntOrNull() ?: return ""
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val meridiem = m.groupValues[3].lowercase()
        val isPm = meridiem == "pm" || t.contains(" pm") || t.contains("shaam") ||
            t.contains("sham") || t.contains("dopahar") || t.contains("raat") || t.contains("rat")
        val isAm = meridiem == "am" || t.contains(" am") || t.contains("subah") || t.contains("morning")
        if (isPm && hour in 1..11) hour += 12
        else if (isAm && hour == 12) hour = 0
        if (hour !in 0..23 || min !in 0..59) return ""
        return String.format(Locale.ENGLISH, "%02d:%02d", hour, min)
    }

    internal fun parseTimerSeconds(t: String): Int? {
        val hrs = hoursRegex.find(t)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = minsRegex.find(t)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val secs = secsRegex.find(t)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val total = hrs * 3600 + mins * 60 + secs
        if (total > 0) return total
        val fallbackMin = fallbackTimerRegex.find(t)?.groupValues?.get(1)?.toIntOrNull()
        return if (fallbackMin != null && fallbackMin > 0) fallbackMin * 60 else null
    }

    internal fun executeAction(action: AiAction): ActionOutcome {
        val d = DeviceController
        val p = action.param.trim()
        return when (action.type.lowercase()) {
            "open_app" -> d.openApp(p)
            "torch_on" -> d.torch(true)
            "torch_off" -> d.torch(false)
            "call" -> d.call(p)
            "sms" -> {
                val (target, body) = splitTargetAndBody(p)
                d.sendSms(target, body)
            }
            "whatsapp" -> {
                val (target, body) = splitTargetAndBody(p)
                d.sendWhatsApp(target, body)
            }
            "volume_up" -> d.volumeUp()
            "volume_down" -> d.volumeDown()
            "mute" -> d.mute()
            "unmute" -> d.unmute()
            "brightness_up" -> d.brightness("up")
            "brightness_down" -> d.brightness("down")
            "brightness_max" -> d.brightness("max")
            "brightness_min" -> d.brightness("min")
            "brightness_set" -> d.brightness("set", p.toIntOrNull())
            "lock_screen" -> d.lockScreen()
            "screenshot" -> d.screenshot()
            "go_back" -> d.goBack()
            "go_home" -> d.goHome()
            "recents" -> d.recents()
            "notifications" -> d.notifications()
            "quick_settings" -> d.quickSettings()
            "wifi_panel" -> d.wifiPanel()
            "bluetooth_settings" -> d.bluetoothSettings()
            "battery_status" -> d.battery()
            "time_now" -> d.timeNow()
            "date_now" -> d.dateNow()
            "set_alarm" -> {
                val parts = p.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull()
                val m = parts.getOrNull(1)?.toIntOrNull()
                d.setAlarm(h, m)
            }
            "set_timer" -> {
                val sec = p.toIntOrNull()?.takeIf { it > 0 } ?: parseTimerSeconds(p)
                d.setTimer(sec)
            }
            "web_search" -> d.webSearch(p)
            "open_url" -> d.openUrl(p)
            "youtube_search" -> d.youtubeSearch(p)
            "play_media" -> d.playPauseMedia()
            "media_next" -> d.nextMedia()
            "media_prev" -> d.prevMedia()
            "tap_text" -> d.tapOnText(p)
            else -> ActionOutcome("Unknown action: ${action.type}", false)
        }
    }

    private fun splitTargetAndBody(param: String): Pair<String, String> {
        if (param.contains("|")) {
            val parts = param.split("|", limit = 2)
            return parts[0].trim() to parts.getOrElse(1) { "" }.trim()
        }
        val parts = param.split(" saying ", " that ", limit = 2)
        return if (parts.size == 2) parts[0].trim() to parts[1].trim() else param.trim() to ""
    }
}
