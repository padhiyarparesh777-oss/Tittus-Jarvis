package com.tittu.jarvis.control

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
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
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.tittu.jarvis.assistant.JarvisAccessibilityService
import com.tittu.jarvis.admin.JarvisDeviceAdminReceiver
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Haath-pair (hands) of Jarvis — controls every part of the phone.
 * Actions return a short Hinglish reply to be spoken back.
 */
object DeviceController {

    var accessibility: JarvisAccessibilityService? = null
    private var appCtx: Context? = null

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    fun ctx(): Context? = appCtx

    // ---------------- Torch ----------------

    fun torch(on: Boolean): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        return try {
            val cm = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "Is phone me flashlight nahi hai"
            cm.setTorchMode(id, on)
            if (on) "Torch on kar diya ⚡" else "Torch off kar diya"
        } catch (e: Exception) {
            "Torch control nahi hua: ${e.message}"
        }
    }

    // ---------------- Apps ----------------

    fun openApp(queryRaw: String): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val query = queryRaw.trim().lowercase().replace(Regex("[?!.]+$"), "")
        if (query.isEmpty()) return "Kaunsi app kholni hai?"

        // System shortcuts
        when {
            query.contains("setting") -> {
                open(c, Settings.ACTION_SETTINGS); return "Settings khol di"
            }
            query.contains("camera") -> {
                open(
                    c,
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ); return "Camera khol di"
            }
            query.contains("phone") || query.contains("dialer") -> {
                open(c, Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "Dialer khol di"
            }
        }

        return try {
            val pm = c.packageManager
            val app = pm.getInstalledApplications(0).firstOrNull { ai ->
                val label = ai.loadLabel(pm).toString().lowercase()
                label == query || label.startsWith(query) || label.contains(query)
            }
            if (app != null) {
                pm.getLaunchIntentForPackage(app.packageName)?.let {
                    open(c, it)
                    return "${app.loadLabel(pm)} khol diya"
                }
            }
            "Ye app nahi mili: $query"
        } catch (e: Exception) {
            "App kholne me dikkat: ${e.message}"
        }
    }

    fun installedApps(): List<String> {
        val c = ctx() ?: return emptyList()
        return try {
            val pm = c.packageManager
            pm.getInstalledApplications(0)
                .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                .map { it.loadLabel(pm).toString() }
                .sorted()
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------------- Calls / SMS ----------------

    fun call(target: String): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        if (target.isBlank()) return "Kisko call karna hai?"
        val number = resolveContact(c, target) ?: target
        return try {
            if (c.checkSelfPermission(android.Manifest.permission.CALL_PHONE) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                c.startActivity(
                    Intent(Intent.ACTION_CALL, Uri.parse("tel:$number"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "Call lagata hoon: $target"
            } else {
                c.startActivity(
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "Dialer khol diya ($target). CALL_PHONE permission do to direct call lagayega."
            }
        } catch (e: Exception) {
            "Call nahi lag payi: ${e.message}"
        }
    }

    fun sendSms(numberOrName: String, message: String): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        if (numberOrName.isBlank()) return "Kisko bhejna hai?"
        val number = resolveContact(c, numberOrName) ?: numberOrName
        return try {
            if (c.checkSelfPermission(android.Manifest.permission.SEND_SMS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED && number.any { it.isDigit() }
            ) {
                val sm = if (Build.VERSION.SDK_INT >= 31)
                    c.getSystemService(SmsManager::class.java)
                else @Suppress("DEPRECATION") SmsManager.getDefault()
                sm.sendTextMessage(number, null, message, null, null)
                "Message bhej diya: $numberOrName"
            } else {
                c.startActivity(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number"))
                        .putExtra("sms_body", message)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "Messaging app khol di — SEND_SMS permission do to khud bhej dunga."
            }
        } catch (e: Exception) {
            "Message nahi gaya: ${e.message}"
        }
    }

    private fun resolveContact(c: Context, name: String): String? {
        return try {
            if (c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) return null
            val cursor = c.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                ),
                null, null, null
            ) ?: return null
            cursor.use {
                val numIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val nameIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                while (it.moveToNext()) {
                    val cn = it.getString(nameIdx)?.lowercase() ?: continue
                    if (cn.contains(name.lowercase())) return@use it.getString(numIdx)
                }
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    // ---------------- Volume / Brightness ----------------

    fun volumeUp(): String = adjustVolume(AudioManager.ADJUST_RAISE)
    fun volumeDown(): String = adjustVolume(AudioManager.ADJUST_LOWER)
    fun mute(): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
        am.ringerMode = AudioManager.RINGER_MODE_SILENT
        return "Silent mode on kar diya 🔇"
    }

    private fun adjustVolume(dir: Int): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
        return if (dir == AudioManager.ADJUST_RAISE) "Volume badha diya 🔊" else "Volume kam kar diya 🔉"
    }

    fun brightness(direction: String): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        return try {
            if (Settings.System.canWrite(c)) {
                val realMax = 255
                val cur = Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
                val step = realMax / 5
                val next = when (direction) {
                    "up" -> (cur + step).coerceAtMost(realMax)
                    "down" -> (cur - step).coerceAtLeast(10)
                    "max" -> realMax
                    else -> cur
                }
                Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
                "Brightness ${if (direction == "max") "full" else "adjust"} kar diya ($next/$realMax)"
            } else {
                "WRITE_SETTINGS permission chahiye — Setup section se allow karo"
            }
        } catch (e: Exception) {
            "Brightness nahi badli: ${e.message}"
        }
    }

    // ---------------- System UI (via accessibility) ----------------

    fun goBack(): String = global(AccessibilityService.GLOBAL_ACTION_BACK, "Wapas chale gaye")
    fun goHome(): String = global(AccessibilityService.GLOBAL_ACTION_HOME, "Home screen par aa gaye")
    fun recents(): String = global(AccessibilityService.GLOBAL_ACTION_RECENTS, "Recent apps khol diye")
    fun notifications(): String =
        global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notification panel khol diya")
    fun quickSettings(): String =
        global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Quick settings khol diye")

    private fun global(action: Int, ok: String): String =
        if (accessibility != null) {
            accessibility?.performGlobalAction(action)
            ok
        } else "Accessibility service off hai — Setup section se enable karo"

    fun tapOnText(query: String): String {
        val svc = accessibility ?: return "Accessibility service off hai"
        return try {
            val nodes = svc.rootInActiveWindow?.findAccessibilityNodeInfosByText(query)
            val target = nodes?.firstOrNull { it.isClickable }
                ?: nodes?.firstOrNull()
            if (target != null) {
                if (target.isClickable) target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                else {
                    var p: AccessibilityNodeInfo? = target.parent
                    var clicked = false
                    while (p != null && !clicked) {
                        clicked = p.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        p = p.parent
                    }
                    if (!clicked) return "Screen par '$query' click nahi ho paya"
                }
                "Screen par '$query' tap kar diya"
            } else "Screen par '$query' nahi dikha"
        } catch (e: Exception) {
            "Tap nahi hua: ${e.message}"
        }
    }

    fun screenshot(): String {
        val svc = accessibility
        if (svc == null) return "Accessibility service off hai — Setup section se enable karo"
        return if (Build.VERSION.SDK_INT >= 30) {
            svc.takeScreenshotNow()
            "Screenshot le raha hoon 📸"
        } else "Screenshot ke liye Android 11+ chahiye"
    }

    internal fun saveScreenshot(service: JarvisAccessibilityService, screenshot: AccessibilityService.ScreenshotResult): Boolean {
        return try {
            val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                ?: return false
            val bmp = hw.copy(Bitmap.Config.ARGB_8888, false)
            screenshot.hardwareBuffer.close()
            if (bmp == null) return false
            val c = ctx() ?: return false
            val values = android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "jarvis_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= 29)
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Jarvis")
            }
            val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            val out: OutputStream? = c.contentResolver.openOutputStream(uri)
            out?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            true
        } catch (e: Exception) {
            false
        }
    }

    // ---------------- Lock (device admin) ----------------

    fun lockScreen(): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val dpm = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
        return if (dpm.isAdminActive(android.content.ComponentName(c, JarvisDeviceAdminReceiver::class.java))) {
            dpm.lockNow()
            "Phone lock kar diya 🔒"
        } else "Device admin off hai — Setup section se activate karo"
    }

    // ---------------- Info ----------------

    fun battery(): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        return "Battery $level% hai${if (charging) ", charging chal rahi hai ⚡" else ""}"
    }

    fun timeNow(): String =
        "Abhi ${SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date())} ho rahe hain"

    fun dateNow(): String =
        "Aaj ${SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date())} hai"

    // ---------------- Settings panels / web ----------------

    fun wifiPanel(): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        return if (Build.VERSION.SDK_INT >= 29) {
            open(c, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "WiFi panel khol diya — turn on/off aap kar do"
        } else {
            open(c, Settings.ACTION_WIFI_SETTINGS)
            "WiFi settings khol di"
        }
    }

    fun bluetoothSettings(): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        open(c, Settings.ACTION_BLUETOOTH_SETTINGS)
        return "Bluetooth settings khol di"
    }

    fun setAlarm(hour: Int?, minute: Int?): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
        if (hour != null && hour in 0..23) i.putExtra(AlarmClock.EXTRA_HOUR, hour)
        if (minute != null && minute in 0..59) i.putExtra(AlarmClock.EXTRA_MINUTES, minute)
        i.putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        return if (i.resolveActivity(c.packageManager) != null) {
            open(c, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Alarm set karne ke liye clock khol di${if (hour != null) " (${hour}:${minute ?: 0})" else ""}"
        } else "Clock app nahi mili"
    }

    fun setTimer(minutes: Int?): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
        if (minutes != null && minutes > 0) i.putExtra(AlarmClock.EXTRA_LENGTH, minutes)
        return if (i.resolveActivity(c.packageManager) != null) {
            open(c, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Timer set karne ke liye clock khol di${if (minutes != null) " ($minutes min)" else ""}"
        } else "Clock app nahi mili"
    }

    fun webSearch(q: String): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        if (q.isBlank()) return "Kya search karna hai?"
        open(
            c,
            Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "Google par search kar raha hoon: $q"
    }

    fun youtubeSearch(q: String): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        if (q.isBlank()) {
            openApp("youtube"); return "YouTube khol di"
        }
        open(
            c,
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q)}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return "YouTube par '$q' chala raha hoon"
    }

    fun openUrl(u: String): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val url = if (u.startsWith("http")) u else "https://$u"
        return try {
            open(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "$url khol diya"
        } catch (e: Exception) {
            "Link nahi khula: ${e.message}"
        }
    }

    fun playPauseMedia(): String {
        val c = ctx() ?: return "Phone context ready nahi hai"
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        return "Music play/pause kar diya 🎵"
    }

    private fun open(c: Context, action: String) =
        c.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun open(c: Context, intent: Intent) =
        c.startActivity(intent)
}
