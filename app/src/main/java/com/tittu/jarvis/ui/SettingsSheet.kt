package com.tittu.jarvis.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tittu.jarvis.util.Prefs

private val providers = listOf("auto", "groq", "gemini", "openrouter")
private val langs = listOf("en-IN", "hi-IN", "en-US")

/**
 * Settings sheet — encrypted API keys (masked), AI provider, voice language, orb & boot toggles.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    activity: Activity,
    onSaved: () -> Unit,
    onDismiss: () -> Unit
) {
    var provider by remember { mutableStateOf(Prefs.get(activity, Prefs.PROVIDER, "auto")) }
    var gemini by remember { mutableStateOf(Prefs.get(activity, Prefs.GEMINI_KEY)) }
    var groq by remember { mutableStateOf(Prefs.get(activity, Prefs.GROQ_KEY)) }
    var openrouter by remember { mutableStateOf(Prefs.get(activity, Prefs.OPENROUTER_KEY)) }
    var lang by remember { mutableStateOf(Prefs.get(activity, Prefs.VOICE_LANG, "en-IN")) }
    var overlayEnabled by remember { mutableStateOf(Prefs.getBool(activity, Prefs.OVERLAY_ENABLED, false)) }
    var autoStartBoot by remember { mutableStateOf(Prefs.getBool(activity, Prefs.AUTO_START_BOOT, true)) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF06101C),
        contentColor = Hud.text
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                "JARVIS CONFIGURATION",
                color = Hud.cyan,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "API keys Android Keystore AES-256 se encrypted save hoti hain:\n" +
                    "• Groq — console.groq.com (fastest)\n" +
                    "• Gemini — aistudio.google.com/apikey\n" +
                    "• OpenRouter — openrouter.ai/keys (:free)",
                color = Hud.textDim,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(14.dp))

            // Provider selector
            Text("AI PROVIDER", color = Hud.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                providers.forEach { p ->
                    val hasKey = when (p) {
                        "groq" -> groq.isNotBlank()
                        "gemini" -> gemini.isNotBlank()
                        "openrouter" -> openrouter.isNotBlank()
                        else -> groq.isNotBlank() || gemini.isNotBlank() || openrouter.isNotBlank()
                    }
                    val selected = provider == p
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { provider = p }
                            .background(if (selected) Hud.cyan.copy(alpha = 0.2f) else Color(0xFF0B1826))
                            .border(
                                1.dp,
                                if (selected) Hud.cyan else Color(0xFF12283B),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (hasKey) Hud.emerald else Hud.textDim)
                        )
                        Text(
                            p.uppercase(),
                            color = if (selected) Hud.cyan else Hud.textDim,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            SecretKeyField("GROQ API KEY", groq) { groq = it }
            Spacer(Modifier.height(10.dp))
            SecretKeyField("GEMINI API KEY", gemini) { gemini = it }
            Spacer(Modifier.height(10.dp))
            SecretKeyField("OPENROUTER API KEY", openrouter) { openrouter = it }
            Spacer(Modifier.height(14.dp))

            // Voice language
            Text("VOICE LANGUAGE", color = Hud.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                langs.forEach { l ->
                    val selected = lang == l
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { lang = l }
                            .background(if (selected) Hud.cyan.copy(alpha = 0.2f) else Color(0xFF0B1826))
                            .border(
                                1.dp,
                                if (selected) Hud.cyan else Color(0xFF12283B),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            l,
                            color = if (selected) Hud.cyan else Hud.textDim,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            SettingToggleRow(
                title = "Floating Mini Orb",
                subtitle = "Screen par draggable Arc-Reactor orb (Overlay permission chahiye)",
                checked = overlayEnabled,
                onCheckedChange = { overlayEnabled = it }
            )
            SettingToggleRow(
                title = "Auto-Start on Reboot",
                subtitle = "Phone restart hone ke baad Jarvis start kare",
                checked = autoStartBoot,
                onCheckedChange = { autoStartBoot = it }
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    Prefs.set(activity, Prefs.PROVIDER, provider)
                    Prefs.set(activity, Prefs.GEMINI_KEY, gemini.trim())
                    Prefs.set(activity, Prefs.GROQ_KEY, groq.trim())
                    Prefs.set(activity, Prefs.OPENROUTER_KEY, openrouter.trim())
                    Prefs.set(activity, Prefs.VOICE_LANG, lang)
                    Prefs.setBool(activity, Prefs.OVERLAY_ENABLED, overlayEnabled)
                    Prefs.setBool(activity, Prefs.AUTO_START_BOOT, autoStartBoot)
                    onSaved()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Hud.cyan, contentColor = Hud.bg),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "SAVE CONFIG",
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 3.sp
                )
            }
        }
    }
}

@Composable
private fun SecretKeyField(label: String, value: String, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Hud.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            if (value.isNotBlank()) {
                Text("CONFIGURED", color = Hud.emerald, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
        }
        Spacer(Modifier.height(3.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (visible) "Hide key" else "Show key",
                        tint = Hud.cyanDim
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(
                color = Hud.text,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Hud.cyan,
                unfocusedBorderColor = Hud.cyanDim.copy(alpha = 0.4f),
                cursorColor = Hud.cyan
            )
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Hud.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                color = Hud.textDim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 13.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Hud.bg,
                checkedTrackColor = Hud.cyan,
                uncheckedThumbColor = Hud.textDim,
                uncheckedTrackColor = Color(0xFF0B1826)
            )
        )
    }
}
