package com.tittu.jarvis.ui

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tittu.jarvis.SetupState

private data class SetupItem(
    val title: String,
    val subtitle: String,
    val done: Boolean,
    val open: (Activity) -> Unit,
    val perms: List<String> = emptyList()
)

/**
 * Setup checklist — Jarvis ko full power dene ke liye sab permissions ek jagah.
 */
@Composable
fun SetupPanel(
    activity: Activity,
    refresh: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenSettingsIntent: (Intent) -> Unit,
    onAskPerms: (List<String>) -> Unit
) {
    val ctx: Context = activity
    val doneCount = setupItems(ctx).count { it.done }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .background(Color(0xFF07101A), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "SYSTEM SETUP",
                color = Hud.cyan,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                "$doneCount/8",
                color = if (doneCount == 8) Hud.cyan else Hud.warn,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                null,
                tint = Hud.cyanDim
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column {
                setupItems(ctx).forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (item.perms.isNotEmpty()) onAskPerms(item.perms)
                                item.open(activity)
                            }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            if (item.done) Icons.Default.Check else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = if (item.done) Hud.cyan else Hud.textDim,
                            modifier = Modifier.height(18.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = if (item.done) Hud.textDim else Hud.text,
                                fontSize = 13.sp
                            )
                            Text(
                                item.subtitle,
                                color = Hud.textDim,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 13.sp
                            )
                        }
                        if (!item.done) {
                            Text(
                                "SETUP →",
                                color = Hud.cyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun setupItems(ctx: Context): List<SetupItem> = listOf(
    SetupItem(
        "1. Microphone",
        "Voice commands sunne ke liye (RECORD_AUDIO + notifications)",
        SetupState.micGranted(ctx),
        open = { },
        perms = listOf(
            android.Manifest.permission.RECORD_AUDIO,
            android.Manifest.permission.POST_NOTIFICATIONS
        )
    ),
    SetupItem(
        "2. Default Assistant",
        "Long-press home / power gesture se Jarvis activate",
        SetupState.assistantHeld(ctx),
        open = { act ->
            if (Build.VERSION.SDK_INT >= 29) {
                val rm = act.getSystemService(RoleManager::class.java)
                if (rm?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true) {
                    act.startActivityForResult(
                        rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT), 101
                    )
                } else {
                    act.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                }
            } else {
                act.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }
        }
    ),
    SetupItem(
        "3. Accessibility Service",
        "Screen par tap, back/home, screenshot — Jarvis ke haath",
        SetupState.accessibilityOn(ctx),
        open = { act ->
            act.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    ),
    SetupItem(
        "4. Device Admin",
        "Voice se phone lock karne ke liye",
        SetupState.adminActive(ctx),
        open = { act ->
            val dpm = act.getSystemService(Context.DEVICE_POLICY_SERVICE) as android.app.admin.DevicePolicyManager
            val comp = android.content.ComponentName(act, com.tittu.jarvis.admin.JarvisDeviceAdminReceiver::class.java)
            act.startActivity(
                Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
                    .putExtra(
                        android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Jarvis ko voice se phone lock karne ki power do 🔒"
                    )
            )
        }
    ),
    SetupItem(
        "5. Display Over Apps",
        "HUD har screen par dikhne ke liye (SYSTEM_ALERT_WINDOW)",
        SetupState.overlayGranted(ctx),
        open = { act ->
            act.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${act.packageName}")
                )
            )
        }
    ),
    SetupItem(
        "6. Modify System Settings",
        "Brightness control ke liye (WRITE_SETTINGS)",
        SetupState.writeGranted(ctx),
        open = { act ->
            act.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${act.packageName}")
                )
            )
        }
    ),
    SetupItem(
        "7. Calls, SMS & Contacts",
        "\"mummy ko call lagao\", \"message bhejo\" ke liye",
        SetupState.callSmsContactsGranted(ctx),
        open = { },
        perms = listOf(
            android.Manifest.permission.CALL_PHONE,
            android.Manifest.permission.SEND_SMS,
            android.Manifest.permission.READ_CONTACTS
        )
    ),
    SetupItem(
        "8. Battery Optimization Off",
        "Jarvis ko background me hamesha chalaye rakhne ke liye",
        isIgnoringBatteryOpt(ctx),
        open = { act ->
            act.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(Uri.parse("package:${act.packageName}"))
            )
        }
    )
)

private fun isIgnoringBatteryOpt(ctx: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 23) {
        (ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager)
            .isIgnoringBatteryOptimizations(ctx.packageName)
    } else true
