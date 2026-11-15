package com.tittu.jarvis

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tittu.jarvis.admin.JarvisDeviceAdminReceiver
import com.tittu.jarvis.data.JarvisState
import com.tittu.jarvis.service.JarvisService
import com.tittu.jarvis.ui.Hud
import com.tittu.jarvis.ui.HudCanvas
import com.tittu.jarvis.ui.HudScaffold
import com.tittu.jarvis.ui.HeardText
import com.tittu.jarvis.ui.LogPanel
import com.tittu.jarvis.ui.SettingsSheet
import com.tittu.jarvis.ui.SetupPanel

class MainActivity : ComponentActivity() {

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { bump() }

    private val assistantLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { bump() }

    private val adminLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { bump() }

    private val settingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { bump() }

    private val refresh = mutableIntStateOf(0)

    private fun bump() {
        refresh.intValue++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { JarvisApp() }
    }

    override fun onResume() {
        super.onResume()
        bump()
    }

    @Composable
    private fun JarvisApp() {
        val listening by JarvisState.isListening.collectAsState()
        val lastHeard by JarvisState.lastHeard.collectAsState()
        val logs by JarvisState.logs.collectAsState()
        val showSettings = remember { mutableStateOf(false) }
        val showSetup = remember { mutableStateOf(false) }

        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Hud.cyan,
                background = Hud.bg,
                surface = Hud.bg
            )
        ) {
            HudScaffold(
                listening = listening,
                lastHeard = lastHeard,
                logs = logs,
                onMicToggle = { toggleListening() },
                onOpenSettings = { showSettings.value = true }
            ) {
                Column(Modifier.fillMaxSize()) {
                    // ---- HUD rings (Iron Man core visual) ----
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                    ) {
                        HudCanvas(
                            listening = listening,
                            modifier = Modifier.fillMaxSize()
                        )
                        HeardText(
                            lastHeard = lastHeard,
                            listening = listening,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    // ---- Permission setup ----
                    SetupPanel(
                        activity = this@MainActivity,
                        refresh = refresh.intValue,
                        expanded = showSetup.value,
                        onToggleExpand = { showSetup.value = !showSetup.value },
                        onOpenSettingsIntent = { settingsLauncher.launch(it) },
                        onAskPerms = { permLauncher.launch(it.toTypedArray()) }
                    )

                    Spacer(Modifier.height(4.dp))

                    LogPanel(logs)
                }
            }

            if (showSettings.value) {
                SettingsSheet(
                    activity = this@MainActivity,
                    onDismiss = { showSettings.value = false }
                )
            }
        }
    }

    private fun toggleListening() {
        if (JarvisService.isRunning) {
            val i = Intent(this, JarvisService::class.java)
            i.action = JarvisService.ACTION_STOP
            startService(i)
        } else {
            JarvisService.start(this)
        }
    }
}

/** Permission state checks — live status shown in HUD setup panel */
object SetupState {
    fun micGranted(ctx: Context) =
        ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    fun assistantHeld(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = ctx.getSystemService(android.app.role.RoleManager::class.java) ?: return false
            return rm.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT)
        }
        return false
    }

    fun accessibilityOn(ctx: Context): Boolean {
        val svc = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return svc.contains("com.tittu.jarvis")
    }

    fun adminActive(ctx: Context): Boolean {
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(ctx, JarvisDeviceAdminReceiver::class.java))
    }

    fun overlayGranted(ctx: Context) = Settings.canDrawOverlays(ctx)
    fun writeGranted(ctx: Context) = Settings.System.canWrite(ctx)

    fun callSmsContactsGranted(ctx: Context): Boolean {
        val p = android.content.pm.PackageManager.PERMISSION_GRANTED
        return ctx.checkSelfPermission(android.Manifest.permission.CALL_PHONE) == p &&
            ctx.checkSelfPermission(android.Manifest.permission.SEND_SMS) == p &&
            ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == p
    }
}
