package com.tittu.jarvis.control

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.tittu.jarvis.admin.JarvisDeviceAdminReceiver
import com.tittu.jarvis.assistant.JarvisAccessibilityService
import com.tittu.jarvis.data.JarvisState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ActionOutcome(val reply: String, val success: Boolean = true)

/**
 * Hands of Jarvis — safely executes device actions and returns structured status + Hinglish reply.
 */
object DeviceController {

    var accessibility: JarvisAccessibilityService? = null
    private var appCtx: Context? = null

    private val appAliases = mapOf(
        "yt" to "youtube",
        "insta" to "instagram",
        "ig" to "instagram",
        "wp" to "whatsapp",
        "watsapp" to "whatsapp",
        "whats app" to "whatsapp",
        "fb" to "facebook",
        "gm" to "gmail",
        "mail" to "gmail",
        "calc" to "calculator",
        "tele" to "telegram",
        "tg" to "telegram",
        "msg" to "messages",
        "cam" to "camera"
    )

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun ctx(): Context? = appCtx

    // ---------------- Torch ----------------

    fun torch(on: Boolean): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        return try {
            val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ActionOutcome("Is phone me flashlight nahi hai", false)
            cm.setTorchMode(id, on)
            ActionOutcome(if (on) "Torch on kar diya ⚡" else "Torch off kar diya")
        } catch (e: Exception) {
            ActionOutcome("Torch control nahi hua: ${e.message}", false)
        }
    }

    // ---------------- Apps ----------------

    fun openApp(queryRaw: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val cleaned = queryRaw.trim().lowercase().replace(Regex("[?!.]+$"), "")
        if (cleaned.isEmpty()) return ActionOutcome("Kaunsi app kholni hai?", false)
        val query = appAliases[cleaned] ?: cleaned

        when {
            query == "settings" || query == "setting" -> {
                val ok = safeStartActivity(c, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return if (ok) ActionOutcome("Settings khol di") else ActionOutcome("Settings nahi khuli", false)
            }
            query == "camera" -> {
                val ok = safeStartActivity(
                    c,
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                if (ok) return ActionOutcome("Camera khol di")
            }
            query == "phone" || query == "dialer" -> {
                val ok = safeStartActivity(c, Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                if (ok) return ActionOutcome("Dialer khol di")
            }
        }

        return try {
            val pm = c.packageManager
            val candidates = pm.getInstalledApplications(0)
                .mapNotNull { ai ->
                    val launch = pm.getLaunchIntentForPackage(ai.packageName) ?: return@mapNotNull null
                    val label = ai.loadLabel(pm).toString()
                    val lower = label.lowercase()
                    val score = when {
                        lower == query -> 0
                        lower.startsWith(query) -> 1
                        lower.split(Regex("\\s+")).any { it == query } -> 2
                        lower.contains(query) -> 3
                        else -> return@mapNotNull null
                    }
                    Triple(score, label, launch)
                }
                .sortedWith(compareBy<Triple<Int, String, Intent>> { it.first }.thenBy { it.second.length })

            val match = candidates.firstOrNull()
            if (match != null && safeStartActivity(c, match.third)) {
                ActionOutcome("${match.second} khol diya")
            } else {
                ActionOutcome("Ye app nahi mili: $cleaned", false)
            }
        } catch (e: Exception) {
            ActionOutcome("App kholne me dikkat: ${e.message}", false)
        }
    }

    // ---------------- Calls / SMS / WhatsApp ----------------

    fun call(target: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val cleanTarget = target.trim()
        if (cleanTarget.isBlank()) return ActionOutcome("Kisko call karna hai?", false)

        val number = extractRawPhoneNumber(cleanTarget)
            ?: resolveContact(c, cleanTarget)
            ?: return ActionOutcome("Contact '$cleanTarget' nahi mila (Contacts permission check karo)", false)

        return try {
            if (c.checkSelfPermission(android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                val ok = safeStartActivity(
                    c,
                    Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                if (ok) ActionOutcome("Call lagata hoon: $cleanTarget")
                else ActionOutcome("Call app available nahi hai", false)
            } else {
                val ok = safeStartActivity(
                    c,
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                if (ok) ActionOutcome("Dialer khol diya ($cleanTarget). Direct call ke liye CALL_PHONE permission allow karo.")
                else ActionOutcome("Dialer nahi khul paya", false)
            }
        } catch (e: Exception) {
            ActionOutcome("Call nahi lag payi: ${e.message}", false)
        }
    }

    fun sendSms(numberOrName: String, message: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val target = numberOrName.trim()
        val body = message.trim()
        if (target.isBlank()) return ActionOutcome("Kisko message bhejna hai?", false)

        val number = extractRawPhoneNumber(target) ?: resolveContact(c, target) ?: target
        val hasDigits = number.any { it.isDigit() }

        return try {
            if (body.isNotBlank() &&
                hasDigits &&
                c.checkSelfPermission(android.Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
            ) {
                val sm = if (Build.VERSION.SDK_INT >= 31) {
                    c.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION") SmsManager.getDefault()
                }
                val parts = sm.divideMessage(body)
                if (parts.size > 1) {
                    sm.sendMultipartTextMessage(number, null, parts, null, null)
                } else {
                    sm.sendTextMessage(number, null, body, null, null)
                }
                ActionOutcome("Message bhej diya: $target")
            } else {
                val smsTarget = if (hasDigits) number else ""
                val ok = safeStartActivity(
                    c,
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$smsTarget"))
                        .putExtra("sms_body", body)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                if (ok) {
                    val hint = if (body.isBlank()) "message type karke bhej do"
                    else if (!hasDigits) "contact select karke bhej do"
                    else "direct bhejne ke liye SEND_SMS permission do"
                    ActionOutcome("Messaging app khol di — $hint.")
                } else {
                    ActionOutcome("Messaging app nahi mili", false)
                }
            }
        } catch (e: Exception) {
            ActionOutcome("Message nahi gaya: ${e.message}", false)
        }
    }

    fun sendWhatsApp(target: String, message: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val cleanTarget = target.trim()
        val body = message.trim()
        if (cleanTarget.isBlank()) return openApp("whatsapp")

        val resolved = extractRawPhoneNumber(cleanTarget) ?: resolveContact(c, cleanTarget)
        val digits = resolved?.filter { it.isDigit() } ?: ""
        return if (digits.length >= 10) {
            val url = "https://wa.me/$digits" + if (body.isNotBlank()) "?text=${Uri.encode(body)}" else ""
            val ok = safeStartActivity(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            if (ok) ActionOutcome("WhatsApp chat khol di: $cleanTarget")
            else ActionOutcome("WhatsApp nahi khul paya", false)
        } else {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_TEXT, body.ifBlank { cleanTarget })
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (safeStartActivity(c, intent)) {
                ActionOutcome("WhatsApp khol diya — '$cleanTarget' select karo")
            } else {
                openApp("whatsapp")
            }
        }
    }

    private fun extractRawPhoneNumber(input: String): String? {
        val stripped = input.filter { it.isDigit() || it == '+' }
        return if (stripped.count { it.isDigit() } >= 3 && input.all { it.isDigit() || it in "+-() " }) {
            stripped
        } else null
    }

    private fun resolveContact(c: Context, name: String): String? {
        return try {
            if (c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                return null
            }
            val queryLower = name.lowercase().trim()
            val cursor = c.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                ),
                null, null, null
            ) ?: return null

            var startsMatch: String? = null
            var containsMatch: String? = null
            cursor.use {
                val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                if (numIdx < 0 || nameIdx < 0) return null
                while (it.moveToNext()) {
                    val cn = it.getString(nameIdx)?.lowercase()?.trim() ?: continue
                    val num = it.getString(numIdx) ?: continue
                    if (cn == queryLower) return@use num
                    if (startsMatch == null && cn.startsWith(queryLower)) startsMatch = num
                    if (containsMatch == null && cn.contains(queryLower)) containsMatch = num
                }
                startsMatch ?: containsMatch
            }
        } catch (_: Exception) {
            null
        }
    }

    // ---------------- Volume / Brightness ----------------

    fun volumeUp(): ActionOutcome = adjustVolume(AudioManager.ADJUST_RAISE)
    fun volumeDown(): ActionOutcome = adjustVolume(AudioManager.ADJUST_LOWER)

    fun mute(): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        return try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                am.ringerMode = AudioManager.RINGER_MODE_SILENT
                ActionOutcome("Silent mode on kar diya 🔇")
            } else {
                ActionOutcome(
                    "Media mute kar diya 🔇 (Phone silent karne ke liye Setup me Do Not Disturb access allow karo)",
                    true
                )
            }
        } catch (e: Exception) {
            ActionOutcome("Mute nahi ho paya: ${e.message}", false)
        }
    }

    fun unmute(): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        return try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            }
            ActionOutcome("Sound wapas on kar diya 🔊")
        } catch (e: Exception) {
            ActionOutcome("Unmute nahi ho paya: ${e.message}", false)
        }
    }

    private fun adjustVolume(dir: Int): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        return ActionOutcome(if (dir == AudioManager.ADJUST_RAISE) "Volume badha diya 🔊" else "Volume kam kar diya 🔉")
    }

    fun brightness(direction: String, percent: Int? = null): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        return try {
            if (!Settings.System.canWrite(c)) {
                return ActionOutcome("WRITE_SETTINGS permission chahiye — Setup section se allow karo", false)
            }
            Settings.System.putInt(
                c.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val realMax = 255
            val cur = Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val step = realMax / 5
            val next = when {
                percent != null -> (percent.coerceIn(5, 100) * realMax / 100).coerceIn(10, realMax)
                direction == "up" -> (cur + step).coerceAtMost(realMax)
                direction == "down" -> (cur - step).coerceAtLeast(15)
                direction == "max" -> realMax
                direction == "min" -> 25
                else -> cur
            }
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
            val pct = (next * 100) / realMax
            ActionOutcome("Brightness $pct% par set kar di")
        } catch (e: Exception) {
            ActionOutcome("Brightness nahi badli: ${e.message}", false)
        }
    }

    // ---------------- System UI (via accessibility) ----------------

    fun goBack(): ActionOutcome = global(AccessibilityService.GLOBAL_ACTION_BACK, "Wapas chale gaye")
    fun goHome(): ActionOutcome = global(AccessibilityService.GLOBAL_ACTION_HOME, "Home screen par aa gaye")
    fun recents(): ActionOutcome = global(AccessibilityService.GLOBAL_ACTION_RECENTS, "Recent apps khol diye")
    fun notifications(): ActionOutcome =
        global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notification panel khol diya")
    fun quickSettings(): ActionOutcome =
        global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Quick settings khol diye")

    private fun global(action: Int, ok: String): ActionOutcome {
        val svc = accessibility ?: return ActionOutcome(
            "Accessibility service off hai — Setup section se enable karo",
            false
        )
        val performed = svc.performGlobalAction(action)
        return if (performed) ActionOutcome(ok) else ActionOutcome("Action perform nahi ho paya", false)
    }

    fun tapOnText(query: String): ActionOutcome {
        val svc = accessibility ?: return ActionOutcome("Accessibility service off hai — Setup section se enable karo", false)
        if (query.isBlank()) return ActionOutcome("Screen par kya click karna hai?", false)
        return try {
            val root = svc.rootInActiveWindow ?: return ActionOutcome("Active screen nahi mili", false)
            val nodes = root.findAccessibilityNodeInfosByText(query)
            val target = nodes?.firstOrNull { it.isClickable } ?: nodes?.firstOrNull()
            if (target != null) {
                val clicked = if (target.isClickable) {
                    target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                } else {
                    var p: AccessibilityNodeInfo? = target.parent
                    var ok = false
                    while (p != null && !ok) {
                        ok = p.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        p = p.parent
                    }
                    ok
                }
                if (clicked) ActionOutcome("Screen par '$query' tap kar diya")
                else ActionOutcome("Screen par '$query' click nahi ho paya", false)
            } else {
                ActionOutcome("Screen par '$query' nahi dikha", false)
            }
        } catch (e: Exception) {
            ActionOutcome("Tap nahi hua: ${e.message}", false)
        }
    }

    fun screenshot(): ActionOutcome {
        val svc = accessibility ?: return ActionOutcome(
            "Accessibility service off hai — Setup section se enable karo",
            false
        )
        return if (Build.VERSION.SDK_INT >= 30) {
            svc.takeScreenshotNow { ok ->
                JarvisState.addLog(
                    "Jarvis",
                    if (ok) "Screenshot Pictures/Jarvis me save ho gaya 📸"
                    else "Screenshot save karne me error aaya",
                    actionTag = "SCREENSHOT",
                    isError = !ok
                )
            }
            ActionOutcome("Screenshot le raha hoon 📸")
        } else {
            ActionOutcome("Screenshot ke liye Android 11+ chahiye", false)
        }
    }

    @androidx.annotation.RequiresApi(30)
    internal fun saveScreenshot(screenshot: AccessibilityService.ScreenshotResult): Boolean {
        var hw: Bitmap? = null
        var bmp: Bitmap? = null
        return try {
            hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                ?: return false
            bmp = hw.copy(Bitmap.Config.ARGB_8888, false) ?: return false
            val c = ctx() ?: return false
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "jarvis_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= 29) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Jarvis")
                }
            }
            val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            c.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false
            true
        } catch (_: Exception) {
            false
        } finally {
            bmp?.recycle()
            hw?.recycle()
            try {
                screenshot.hardwareBuffer.close()
            } catch (_: Exception) {
            }
        }
    }

    // ---------------- Lock (device admin + API 28+ accessibility fallback) ----------------

    fun lockScreen(): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val dpm = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isAdminActive(ComponentName(c, JarvisDeviceAdminReceiver::class.java))) {
            dpm.lockNow()
            return ActionOutcome("Phone lock kar diya 🔒")
        }
        val svc = accessibility
        if (Build.VERSION.SDK_INT >= 28 && svc != null) {
            if (svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) {
                return ActionOutcome("Phone lock kar diya 🔒")
            }
        }
        return ActionOutcome("Device admin ya Accessibility off hai — Setup section se activate karo", false)
    }

    // ---------------- Telemetry & Info ----------------

    fun battery(): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        return ActionOutcome("Battery $level% hai${if (charging) ", charging chal rahi hai ⚡" else ""}")
    }

    fun batteryPercent(c: Context): Int = try {
        val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    } catch (_: Exception) {
        -1
    }

    fun isCharging(c: Context): Boolean = try {
        val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        bm.isCharging
    } catch (_: Exception) {
        false
    }

    fun timeNow(): ActionOutcome =
        ActionOutcome("Abhi ${SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())} ho rahe hain")

    fun dateNow(): ActionOutcome =
        ActionOutcome("Aaj ${SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date())} hai")

    // ---------------- Settings panels / Alarms / Web / Media ----------------

    fun wifiPanel(): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        return if (Build.VERSION.SDK_INT >= 29) {
            val ok = safeStartActivity(
                c,
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            if (ok) ActionOutcome("Wi-Fi / Internet panel khol diya")
            else openSettingsFallback(c, Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings khol di")
        } else {
            openSettingsFallback(c, Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings khol di")
        }
    }

    fun bluetoothSettings(): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        return openSettingsFallback(c, Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings khol di")
    }

    private fun openSettingsFallback(c: Context, action: String, okText: String): ActionOutcome {
        val ok = safeStartActivity(c, Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return if (ok) ActionOutcome(okText) else ActionOutcome("Settings screen nahi khuli", false)
    }

    fun setAlarm(hour: Int?, minute: Int?): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val i = Intent(AlarmClock.ACTION_SET_ALARM).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (hour != null && hour in 0..23) i.putExtra(AlarmClock.EXTRA_HOUR, hour)
        if (minute != null && minute in 0..59) i.putExtra(AlarmClock.EXTRA_MINUTES, minute)
        i.putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        return if (safeStartActivity(c, i)) {
            val label = if (hour != null) String.format(Locale.ENGLISH, " (%02d:%02d)", hour, minute ?: 0) else ""
            ActionOutcome("Alarm set karne ke liye clock khol di$label")
        } else {
            ActionOutcome("Clock app nahi mili", false)
        }
    }

    /**
     * @param totalSeconds Total timer duration in seconds (Android AlarmClock.EXTRA_LENGTH uses seconds).
     */
    fun setTimer(totalSeconds: Int?): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val i = Intent(AlarmClock.ACTION_SET_TIMER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (totalSeconds != null && totalSeconds > 0) {
            i.putExtra(AlarmClock.EXTRA_LENGTH, totalSeconds)
        }
        return if (safeStartActivity(c, i)) {
            val desc = when {
                totalSeconds == null || totalSeconds <= 0 -> ""
                totalSeconds >= 60 && totalSeconds % 60 == 0 -> " (${totalSeconds / 60} min)"
                totalSeconds >= 60 -> " (${totalSeconds / 60} min ${totalSeconds % 60} sec)"
                else -> " ($totalSeconds sec)"
            }
            ActionOutcome("Timer set karne ke liye clock khol di$desc")
        } else {
            ActionOutcome("Clock app nahi mili", false)
        }
    }

    fun webSearch(q: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        if (q.isBlank()) return ActionOutcome("Kya search karna hai?", false)
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH)
            .putExtra("query", q)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (safeStartActivity(c, webSearchIntent)) {
            return ActionOutcome("Google par search kar raha hoon: $q")
        }
        val browserIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(q)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (safeStartActivity(c, browserIntent)) {
            ActionOutcome("Browser me search kar raha hoon: $q")
        } else {
            ActionOutcome("Search browser nahi mila", false)
        }
    }

    fun youtubeSearch(q: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        if (q.isBlank()) return openApp("youtube")
        val ok = safeStartActivity(
            c,
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return if (ok) ActionOutcome("YouTube par '$q' search kar raha hoon")
        else ActionOutcome("YouTube nahi khul paya", false)
    }

    fun openUrl(u: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        val clean = u.trim()
        if (clean.isBlank()) return ActionOutcome("Kaunsa link kholna hai?", false)
        val url = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
        return if (safeStartActivity(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            ActionOutcome("$url khol diya")
        } else {
            ActionOutcome("Link nahi khula — browser nahi mila", false)
        }
    }

    fun playPauseMedia(): ActionOutcome = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Music play/pause kar diya 🎵")
    fun nextMedia(): ActionOutcome = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "Agla gaana chala diya ⏭️")
    fun prevMedia(): ActionOutcome = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Pichla gaana chala diya ⏮️")

    private fun dispatchMediaKey(keyCode: Int, reply: String): ActionOutcome {
        val c = ctx() ?: return ActionOutcome("Phone context ready nahi hai", false)
        return try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            ActionOutcome(reply)
        } catch (e: Exception) {
            ActionOutcome("Media control error: ${e.message}", false)
        }
    }

    private fun safeStartActivity(c: Context, intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            c.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
