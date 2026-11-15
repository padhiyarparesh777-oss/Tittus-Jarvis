package com.tittu.jarvis.ui

import android.app.Activity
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tittu.jarvis.util.Prefs

private val providers = listOf("auto", "gemini", "groq", "openrouter")
private val langs = listOf("en-IN", "hi-IN", "en-US")

/**
 * Settings sheet — free AI API keys, provider, voice language.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(activity: Activity, onDismiss: () -> Unit) {
    var provider by remember { mutableStateOf(Prefs.get(activity, Prefs.PROVIDER, "auto")) }
    var gemini by remember { mutableStateOf(Prefs.get(activity, Prefs.GEMINI_KEY)) }
    var groq by remember { mutableStateOf(Prefs.get(activity, Prefs.GROQ_KEY)) }
    var openrouter by remember { mutableStateOf(Prefs.get(activity, Prefs.OPENROUTER_KEY)) }
    var lang by remember { mutableStateOf(Prefs.get(activity, Prefs.VOICE_LANG, "en-IN")) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF07101A),
        contentColor = Hud.text
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 30.dp)
        ) {
            Text("JARVIS CONFIG", color = Hud.cyan, fontSize = 16.sp, fontFamily = FontFamily.Monospace, letterSpacing = 3.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Free API keys (koi ek kaafi hai):\n• Groq — console.groq.com (free, fastest)\n• Gemini — aistudio.google.com/apikey (free)\n• OpenRouter — openrouter.ai/keys (free models)",
                color = Hud.textDim,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(14.dp))

            // Provider selector
            Text("AI PROVIDER", color = Hud.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                providers.forEach { p ->
                    Box(
                        Modifier
                            .clickable { provider = p }
                            .background(
                                if (provider == p) Hud.cyan.copy(alpha = 0.2f) else Color(0xFF0B1620),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            p.uppercase(),
                            color = if (provider == p) Hud.cyan else Hud.textDim,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            KeyField("GEMINI API KEY", gemini) { gemini = it }
            Spacer(Modifier.height(8.dp))
            KeyField("GROQ API KEY", groq) { groq = it }
            Spacer(Modifier.height(8.dp))
            KeyField("OPENROUTER API KEY", openrouter) { openrouter = it }
            Spacer(Modifier.height(12.dp))

            // Voice language
            Text("VOICE LANGUAGE", color = Hud.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                langs.forEach { l ->
                    Box(
                        Modifier
                            .clickable { lang = l }
                            .background(
                                if (lang == l) Hud.cyan.copy(alpha = 0.2f) else Color(0xFF0B1620),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            l,
                            color = if (lang == l) Hud.cyan else Hud.textDim,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    Prefs.set(activity, Prefs.PROVIDER, provider)
                    Prefs.set(activity, Prefs.GEMINI_KEY, gemini.trim())
                    Prefs.set(activity, Prefs.GROQ_KEY, groq.trim())
                    Prefs.set(activity, Prefs.OPENROUTER_KEY, openrouter.trim())
                    Prefs.set(activity, Prefs.VOICE_LANG, lang)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Hud.cyan, contentColor = Hud.bg),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("SAVE", fontFamily = FontFamily.Monospace, letterSpacing = 3.sp)
            }
        }
    }
}

@Composable
private fun KeyField(label: String, value: String, onChange: (String) -> Unit) {
    Column {
        Text(label, color = Hud.textDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.height(2.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = androidx.compose.ui.text.TextStyle(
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
