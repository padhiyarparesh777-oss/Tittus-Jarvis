package com.tittu.jarvis.control

import com.tittu.jarvis.ai.AIEngine
import com.tittu.jarvis.ai.CmdResult

/**
 * Jarvis ka Command Router:
 * 1. Pehle OFFLINE commands try karta hai (torch, calls, volume, apps...) — instant, no internet needed
 * 2. Match na mile to FREE AI models ko command deta hai (jo action JSON return kar sakte hain)
 */
object CommandRouter {

    suspend fun process(textRaw: String): CmdResult {
        val text = textRaw.trim()
        val t = text.lowercase()
        val d = DeviceController

        val offline = offlineCommand(t, d)
        if (offline != null) return offline

        // ---- AI fallback ----
        val ai = AIEngine.ask(text)
        ai.action?.let { executeAction(it) }
        return ai
    }

    private fun offlineCommand(t: String, d: DeviceController): CmdResult? = when {
        // ---------- Screen / system ----------
        t.contains("screenshot") -> CmdResult(d.screenshot())
        t.contains("lock") && !t.contains("unlock") -> CmdResult(d.lockScreen())
        t == "back" || t.contains("go back") || t.contains("wapas jao") || t.contains("peeche jao") ||
            t.contains("back jao") -> CmdResult(d.goBack())
        t.contains("go home") || t.contains("home screen") || t.contains("home pe jao") ||
            t.contains("home par jao") -> CmdResult(d.goHome())
        t.contains("recent") -> CmdResult(d.recents())
        t.contains("notification") -> CmdResult(d.notifications())
        t.contains("quick setting") -> CmdResult(d.quickSettings())

        // ---------- Volume ----------
        t.contains("volume") && (t.contains("up") || t.contains("badha") || t.contains("badhao") || t.contains("tej")) -> CmdResult(d.volumeUp())
        t.contains("volume") && (t.contains("down") || t.contains("kam") || t.contains("ghata")) -> CmdResult(d.volumeDown())
        t.contains("mute") || t.contains("silent karo") || t.contains("awaaz band") || t.contains("awaz band") -> CmdResult(d.mute())

        // ---------- Brightness ----------
        t.contains("brightness") || (t.contains("screen light") && t.contains("badha")) -> when {
            t.contains("max") || t.contains("full") || t.contains("poora") -> CmdResult(d.brightness("max"))
            t.contains("kam") || t.contains("down") || t.contains("ghata") -> CmdResult(d.brightness("down"))
            else -> CmdResult(d.brightness("up"))
        }

        // ---------- Torch ----------
        t.contains("torch") || t.contains("flashlight") || t.contains("flash light") ||
            t.contains("light on") || t.contains("light off") || t.contains("light jalao") ||
            t.contains("light bujha") -> {
            val on = !t.contains("off") && !t.contains("band") && !t.contains("bujha")
            CmdResult(d.torch(on))
        }

        // ---------- Info ----------
        t.contains("battery") -> CmdResult(d.battery())
        t.contains("alarm") -> {
            val hour = Regex("(\\d{1,2})\\s*(?::\\s*(\\d{1,2}))?\\s*(?:baje|o'?clock|am|pm|bajay)").find(t)
            CmdResult(
                d.setAlarm(
                    hour?.groupValues?.get(1)?.toIntOrNull(),
                    hour?.groupValues?.get(2)?.toIntOrNull()
                )
            )
        }
        t.contains("timer") -> {
            val min = Regex("(\\d+)\\s*(?:minute|min|ka)").find(t)?.groupValues?.get(1)?.toIntOrNull()
            CmdResult(d.setTimer(min))
        }
        t == "time" || t.contains("kya time") || t.contains("kitne baje") || t.contains("what time") -> CmdResult(d.timeNow())
        t == "date" || t.contains("aaj ki date") || t.contains("what.*date") || t.contains("aaj konsa") || t.contains("aaj kaun") -> CmdResult(d.dateNow())

        // ---------- Connectivity ----------
        t.contains("wifi") || t.contains("wi-fi") || t.contains("internet setting") -> CmdResult(d.wifiPanel())
        t.contains("bluetooth") -> CmdResult(d.bluetoothSettings())

        // ---------- Calls ----------
        (t.startsWith("call ") || t.contains("ko call") || t.contains("call lagao") ||
            t.contains("call karo") || t.contains("phone lagao") || t.contains("phone laga")) -> {
            var name = t
                .replace(Regex("^(call|dial)\\s+"), "")
                .replace(Regex("\\b(ko call|call lagao|call karo|call laga do|phone lagao|phone laga do|call)\\b"), "")
                .replace(Regex("\\b(ko|par|pe)\\s*$"), "")
                .trim()
            if (name.isBlank() && t.contains("call ")) name = t.substringAfter("call ").trim()
            CmdResult(d.call(name))
        }

        // ---------- SMS ----------
        (t.contains("message") || t.contains("sms") || t.contains("msg")) -> {
            val saying = t.substringAfter("saying", "").ifBlank {
                t.substringAfter("that ", "").ifBlank { t.substringAfter("bata do ", "") }
            }
            var to = t.substringAfter("message ", "").substringAfter("sms ", "").substringAfter("msg ", "")
            to = to.substringBefore(" saying").substringBefore(" that").substringBefore(" bata do")
                .substringBefore(" ko").trim()
            if (saying.isBlank()) CmdResult(d.sendSms(to, ""))
            else CmdResult(d.sendSms(to, saying.trim()))
        }

        // ---------- Media / YouTube ----------
        t.contains("youtube") -> {
            val q = t.substringAfter("youtube pe", "").ifBlank {
                t.substringAfter("on youtube", "").ifBlank { t.substringAfter("youtube", "") }
            }.replace(Regex("^(chalao|play|search karo|kholo)\\s*"), "").trim()
            CmdResult(d.youtubeSearch(q))
        }
        t == "play" || t == "pause" || t == "music" || t.contains("music chalao") ||
            t.contains("gaana chalao") || t.contains("gana chalao") || t.contains("play music") -> CmdResult(d.playPauseMedia())

        // ---------- Web search ----------
        (t.startsWith("search ") || t.contains("search karo") || t.contains("google karo") ||
            t.contains("google pe ")) -> {
            val q = t
                .replace(Regex("\\b(search karo|search|google karo|google pe|on google|google)\\b"), "")
                .replace(Regex("^\\s*\\d+\\s*"), "").trim()
            CmdResult(d.webSearch(q))
        }

        // ---------- Screen tap (accessibility) ----------
        (t.startsWith("tap ") || t.startsWith("click ") || t.contains("tap karo")) -> {
            val target = t.substringAfter("tap ").substringAfter("click ")
                .replace(Regex("\\b(karo|on screen|par|pe)\\b"), "").trim()
            if (target.isBlank()) null else CmdResult(d.tapOnText(target))
        }

        // ---------- Open apps ----------
        (t.startsWith("open ") || t.contains("kholo") || t.contains("khol do") || t.contains("launch")) -> {
            var name = t
                .replace(Regex("\\b(open|launch|kholo|khol do|khol de|app|please|the)\\b"), " ")
                .replace(Regex("[?!.]+$"), "").trim()
            if (name.isBlank()) null else CmdResult(d.openApp(name))
        }

        else -> null
    }

    private fun executeAction(action: com.tittu.jarvis.ai.AiAction) {
        val d = DeviceController
        val p = action.param.trim()
        when (action.type.lowercase()) {
            "open_app" -> d.openApp(p)
            "torch_on" -> d.torch(true)
            "torch_off" -> d.torch(false)
            "call" -> d.call(p)
            "sms" -> {
                val parts = p.split(" saying ", " that ", limit = 2)
                if (parts.size == 2) d.sendSms(parts[0], parts[1]) else d.sendSms(p, "")
            }
            "volume_up" -> d.volumeUp()
            "volume_down" -> d.volumeDown()
            "mute" -> d.mute()
            "brightness_up" -> d.brightness("up")
            "brightness_down" -> d.brightness("down")
            "brightness_max" -> d.brightness("max")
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
            "set_alarm" -> d.setAlarm(p.toIntOrNull(), null)
            "set_timer" -> d.setTimer(p.toIntOrNull())
            "web_search" -> d.webSearch(p)
            "open_url" -> d.openUrl(p)
            "youtube_search" -> d.youtubeSearch(p)
            "play_media" -> d.playPauseMedia()
            "tap_text" -> d.tapOnText(p)
        }
    }
}
