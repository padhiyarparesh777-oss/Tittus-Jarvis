package com.tittu.jarvis

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tittu.jarvis.admin.JarvisDeviceAdminReceiver
import com.tittu.jarvis.ai.AIEngine
import com.tittu.jarvis.control.CommandRouter
import com.tittu.jarvis.control.DeviceController
import com.tittu.jarvis.data.AssistantPhase
import com.tittu.jarvis.data.JarvisState
import com.tittu.jarvis.service.JarvisService
import com.tittu.jarvis.ui.CommandDock
import com.tittu.jarvis.ui.HeardText
import com.tittu.jarvis.ui.Hud
import com.tittu.jarvis.ui.HudCanvas
import com.tittu.jarvis.ui.HudScaffold
import com.tittu.jarvis.ui.LogPanel
import com.tittu.jarvis.ui.QuickActionRow
import com.tittu.jarvis.ui.SettingsSheet
import com.tittu.jarvis.ui.SetupPanel
import com.tittu.jarvis.util.Prefs
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { bump() }

    private val settingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { bump() }

    private val refresh = mutableIntStateOf(0)

    private fun bump() {
        refresh.intValue++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceController.init(this)
        syncProviderBadge()
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { JarvisApp() }
    }

    override fun onResume() {
        super.onResume()
        syncProviderBadge()
        bump()
    }

    private fun syncProviderBadge() {
        val pref = Prefs.get(this, Prefs.PROVIDER, "auto")
        val configured = Prefs.configuredProviders(this)
        JarvisState.activeProvider.value = when {
            configured.isEmpty() -> "OFFLINE"
            pref != "auto" -> pref.uppercase()
            else -> configured.first().uppercase()
        }
    }

    @Composable
    private fun JarvisApp() {
        val listening by JarvisState.isListening.collectAsState()
        val phase by JarvisState.phase.collectAsState()
        val voiceRms by JarvisState.voiceRms.collectAsState()
        val lastHeard by JarvisState.lastHeard.collectAsState()
        val activeProvider by JarvisState.activeProvider.collectAsState()
        val overlayVisible by JarvisState.overlayVisible.collectAsState()
        val logs by JarvisState.logs.collectAsState()

        val scope = rememberCoroutineScope()
        var showSettings by remember { mutableStateOf(false) }
        var showSetup by remember { mutableStateOf(false) }
        var inputText by remember { mutableStateOf("") }
        var batteryPct by remember { mutableIntStateOf(DeviceController.batteryPercent(this)) }
        var isCharging by remember { mutableStateOf(DeviceController.isCharging(this)) }

        LaunchedEffect(refresh.intValue, logs.size) {
            batteryPct = DeviceController.batteryPercent(this@MainActivity)
            isCharging = DeviceController.isCharging(this@MainActivity)
        }

        val submitCommand: (String) -> Unit = { raw ->
            val cmd = raw.trim()
            if (cmd.isNotEmpty()) {
                if (JarvisService.isRunning) {
                    JarvisService.sendTextCommand(this@MainActivity, cmd)
                } else {
                    JarvisState.lastHeard.value = cmd
                    JarvisState.addLog("You", cmd)
                    JarvisState.phase.value = AssistantPhase.THINKING
                    scope.launch {
                        val res = try {
                            CommandRouter.process(cmd)
                        } catch (e: Exception) {
                            com.tittu.jarvis.ai.CmdResult(
                                "Error: ${e.message}",
                                isError = true
                            )
                        }
                        JarvisState.addLog(
                            from = "Jarvis",
                            text = res.reply,
                            actionTag = res.action?.type?.uppercase() ?: res.provider,
                            isError = res.isError
                        )
                        JarvisState.phase.value =
                            if (res.isError) AssistantPhase.ERROR else AssistantPhase.STANDBY
                    }
                }
            }
        }

        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Hud.cyan,
                background = Hud.bg,
                surface = Hud.bg
            )
        ) {
            HudScaffold(
                phase = phase,
                batteryPct = batteryPct,
                isCharging = isCharging,
                activeProvider = activeProvider,
                overlayActive = overlayVisible || Prefs.getBool(this@MainActivity, Prefs.OVERLAY_ENABLED, false),
                onToggleOverlay = { toggleOverlay() },
                onClearLogs = {
                    JarvisState.clear()
                    AIEngine.clearHistory()
                    Toast.makeText(this@MainActivity, "Conversation cleared", Toast.LENGTH_SHORT).show()
                },
                onOpenSettings = { showSettings = true }
            ) {
                Column(Modifier.fillMaxSize()) {
                    // ---- Arc-Reactor Core ----
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(196.dp)
                    ) {
                        HudCanvas(
                            phase = phase,
                            voiceRms = voiceRms,
                            onTapCore = { toggleListening() },
                            modifier = Modifier.fillMaxSize()
                        )
                        HeardText(
                            lastHeard = lastHeard,
                            phase = phase,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    // ---- Quick One-Tap Commands ----
                    QuickActionRow(onRunCommand = submitCommand)

                    Spacer(Modifier.height(6.dp))

                    // ---- Permission Setup Checklist ----
                    SetupPanel(
                        activity = this@MainActivity,
                        refresh = refresh.intValue,
                        expanded = showSetup,
                        onToggleExpand = { showSetup = !showSetup },
                        onLaunchIntent = { intent ->
                            try {
                                settingsLauncher.launch(intent)
                            } catch (e: Exception) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Screen open nahi ho payi: ${e.message}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onAskPerms = { perms -> permLauncher.launch(perms.toTypedArray()) }
                    )

                    Spacer(Modifier.height(6.dp))

                    // ---- Conversation & Telemetry Logs ----
                    LogPanel(
                        logs = logs,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    // ---- Bottom Command Input + Arc-Mic Dock ----
                    CommandDock(
                        text = inputText,
                        onTextChange = { inputText = it },
                        onSend = {
                            val toSend = inputText
                            inputText = ""
                            submitCommand(toSend)
                        },
                        listening = listening,
                        phase = phase,
                        onMicToggle = { toggleListening() }
                    )
                }
            }

            if (showSettings) {
                SettingsSheet(
                    activity = this@MainActivity,
                    onSaved = {
                        syncProviderBadge()
                        val wantOverlay = Prefs.getBool(this@MainActivity, Prefs.OVERLAY_ENABLED, false)
                        JarvisService.setOverlayEnabled(this@MainActivity, wantOverlay)
                    },
                    onDismiss = { showSettings = false }
                )
            }
        }
    }

    private fun toggleListening() {
        if (JarvisService.isRunning) {
            JarvisService.stop(this)
            return
        }
        if (!SetupState.micGranted(this)) {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permLauncher.launch(perms.toTypedArray())
            JarvisState.addLog("Jarvis", "Microphone permission allow karo to voice listening start hogi.")
            return
        }
        JarvisService.start(this)
    }

    private fun toggleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            try {
                settingsLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:$packageName")
                    )
                )
                Toast.makeText(this, "Display Over Apps allow karo", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
            }
            return
        }
        val next = !Prefs.getBool(this, Prefs.OVERLAY_ENABLED, false)
        Prefs.setBool(this, Prefs.OVERLAY_ENABLED, next)
        if (JarvisService.isRunning) {
            JarvisService.setOverlayEnabled(this, next)
        }
        Toast.makeText(
            this,
            if (next) "Floating Orb ON (active with Jarvis service)" else "Floating Orb OFF",
            Toast.LENGTH_SHORT
        ).show()
    }
}

/** Live permission state checks shown in HUD setup checklist. */
object SetupState {
    fun micGranted(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun notificationsGranted(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

    fun assistantHeld(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = ctx.getSystemService(android.app.role.RoleManager::class.java) ?: return false
            return rm.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT)
        }
        return false
    }

    fun accessibilityOn(ctx: Context): Boolean {
        val svc = Settings.Secure.getString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return svc.split(':').any { it.startsWith("${ctx.packageName}/") }
    }

    fun adminActive(ctx: Context): Boolean {
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(ctx, JarvisDeviceAdminReceiver::class.java))
    }

    fun overlayGranted(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun writeGranted(ctx: Context): Boolean = Settings.System.canWrite(ctx)

    fun callSmsContactsGranted(ctx: Context): Boolean {
        val p = PackageManager.PERMISSION_GRANTED
        return ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == p &&
            ctx.checkSelfPermission(Manifest.permission.SEND_SMS) == p &&
            ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == p
    }

    fun batteryOptIgnored(ctx: Context): Boolean =
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(ctx.packageName)

    fun dndAccessGranted(ctx: Context): Boolean =
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted
}
