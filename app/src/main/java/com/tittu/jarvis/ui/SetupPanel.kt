package com.tittu.jarvis.ui

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tittu.jarvis.SetupState
import com.tittu.jarvis.admin.JarvisDeviceAdminReceiver

private data class SetupItem(
    val title: String,
    val subtitle: String,
    val done: Boolean,
    val buildIntent: ((Activity) -> Intent?)? = null,
    val perms: List<String> = emptyList()
)

/**
 * Interactive holographic permission checklist — powers all 9 device permissions.
 */
@Composable
fun SetupPanel(
    activity: Activity,
    refresh: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onLaunchIntent: (Intent) -> Unit,
    onAskPerms: (List<String>) -> Unit
) {
    val items = remember(refresh) { setupItems(activity) }
    val doneCount = items.count { it.done }
    val totalCount = items.size
    val progress by animateFloatAsState(
        targetValue = if (totalCount > 0) doneCount.toFloat() / totalCount else 0f,
        label = "setup_progress"
    )

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Hud.card)
            .border(1.dp, Hud.cardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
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
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (doneCount == totalCount) "ALL READY $doneCount/$totalCount" else "$doneCount/$totalCount ACTIVE",
                color = if (doneCount == totalCount) Hud.emerald else Hud.warn,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = "Toggle Setup",
                tint = Hud.cyanDim,
                modifier = Modifier.padding(start = 6.dp)
            )
        }

        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = if (doneCount == totalCount) Hud.emerald else Hud.cyan,
            trackColor = Color(0xFF0E2030),
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
        )

        AnimatedVisibility(visible = expanded) {
            Column(
                Modifier
                    .padding(top = 6.dp)
                    .heightIn(max = 250.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                items.forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (item.perms.isNotEmpty()) onAskPerms(item.perms)
                                item.buildIntent?.invoke(activity)?.let(onLaunchIntent)
                            }
                            .padding(vertical = 7.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            if (item.done) Icons.Default.Check else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = if (item.done) Hud.emerald else Hud.textDim,
                            modifier = Modifier.height(18.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = if (item.done) Hud.textDim else Hud.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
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
                                "ENABLE →",
                                color = Hud.cyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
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
        title = "1. Microphone & Alerts",
        subtitle = "Voice commands sunne aur foreground alert dikhane ke liye",
        done = SetupState.micGranted(ctx) && SetupState.notificationsGranted(ctx),
        perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    ),
    SetupItem(
        title = "2. Default Assistant",
        subtitle = "Long-press home / power gesture se Jarvis activate",
        done = SetupState.assistantHeld(ctx),
        buildIntent = { act ->
            if (Build.VERSION.SDK_INT >= 29) {
                val rm = act.getSystemService(RoleManager::class.java)
                if (rm?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true) {
                    rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
                } else {
                    Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                }
            } else {
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            }
        }
    ),
    SetupItem(
        title = "3. Accessibility Service",
        subtitle = "Screen tap, back/home, screenshot aur lock fallback",
        done = SetupState.accessibilityOn(ctx),
        buildIntent = { Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
    ),
    SetupItem(
        title = "4. Device Admin",
        subtitle = "Voice se instant phone lock karne ke liye",
        done = SetupState.adminActive(ctx),
        buildIntent = { act ->
            val comp = ComponentName(act, JarvisDeviceAdminReceiver::class.java)
            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
                .putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Jarvis ko voice se phone lock karne ki power do 🔒"
                )
        }
    ),
    SetupItem(
        title = "5. Floating HUD Overlay",
        subtitle = "Screen par floating Arc-Reactor orb dikhane ke liye",
        done = SetupState.overlayGranted(ctx),
        buildIntent = { act ->
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${act.packageName}"))
        }
    ),
    SetupItem(
        title = "6. Modify System Settings",
        subtitle = "Brightness control karne ke liye (WRITE_SETTINGS)",
        done = SetupState.writeGranted(ctx),
        buildIntent = { act ->
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${act.packageName}"))
        }
    ),
    SetupItem(
        title = "7. Calls, SMS & Contacts",
        subtitle = "\"mummy ko call lagao\" aur \"message bhejo\" ke liye",
        done = SetupState.callSmsContactsGranted(ctx),
        perms = listOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_CONTACTS
        )
    ),
    SetupItem(
        title = "8. Battery Optimization Off",
        subtitle = "Background me hamesha active rehne ke liye",
        done = SetupState.batteryOptIgnored(ctx),
        buildIntent = { act ->
            val direct = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${act.packageName}")
            )
            if (direct.resolveActivity(act.packageManager) != null) direct
            else Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
    ),
    SetupItem(
        title = "9. Do Not Disturb Access",
        subtitle = "Voice se phone ko silent / mute mode karne ke liye",
        done = SetupState.dndAccessGranted(ctx),
        buildIntent = { Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }
    )
)
