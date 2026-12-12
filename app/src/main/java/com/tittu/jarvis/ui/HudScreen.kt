package com.tittu.jarvis.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tittu.jarvis.data.AssistantPhase
import com.tittu.jarvis.data.JarvisLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object Hud {
    val bg = Color(0xFF03060C)
    val card = Color(0xCC071320)
    val cardBorder = Color(0x3D00E5FF)
    val cyan = Color(0xFF00E5FF)
    val cyanBright = Color(0xFF88F5FF)
    val cyanDim = Color(0xFF0E7490)
    val cyanGlow = Color(0x5500E5FF)
    val emerald = Color(0xFF00FFA3)
    val warn = Color(0xFFFFB020)
    val error = Color(0xFFFF4D6D)
    val text = Color(0xFFD6F7FF)
    val textDim = Color(0xFF5A8A99)
}

@Composable
fun HudScaffold(
    phase: AssistantPhase,
    batteryPct: Int,
    isCharging: Boolean,
    activeProvider: String,
    overlayActive: Boolean,
    onToggleOverlay: () -> Unit,
    onClearLogs: () -> Unit,
    onOpenSettings: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF091B2D), Hud.bg),
                    radius = 1200f
                )
            )
    ) {
        // Subtle Stark HUD corner brackets
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 1.2.dp.toPx()
            val len = 20.dp.toPx()
            val pad = 10.dp.toPx()
            val c = Hud.cyan.copy(alpha = 0.18f)
            // Top-left
            drawLine(c, Offset(pad, pad), Offset(pad + len, pad), stroke)
            drawLine(c, Offset(pad, pad), Offset(pad, pad + len), stroke)
            // Top-right
            drawLine(c, Offset(size.width - pad, pad), Offset(size.width - pad - len, pad), stroke)
            drawLine(c, Offset(size.width - pad, pad), Offset(size.width - pad, pad + len), stroke)
            // Bottom-left
            drawLine(c, Offset(pad, size.height - pad), Offset(pad + len, size.height - pad), stroke)
            drawLine(c, Offset(pad, size.height - pad), Offset(pad, size.height - pad - len), stroke)
            // Bottom-right
            drawLine(c, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - len, size.height - pad), stroke)
            drawLine(c, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - len), stroke)
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // ---- Top Telemetry Header ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "J.A.R.V.I.S.",
                        color = Hud.cyan,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 5.sp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val (dotColor, statusText) = when (phase) {
                            AssistantPhase.LISTENING -> Hud.cyan to "ONLINE // LISTENING"
                            AssistantPhase.THINKING -> Hud.cyanBright to "NEURAL // PROCESSING"
                            AssistantPhase.SPEAKING -> Hud.emerald to "VOICE // RESPONDING"
                            AssistantPhase.ERROR -> Hud.error to "ALERT // CHECK STATUS"
                            AssistantPhase.STANDBY -> Hud.textDim to "STANDBY // READY"
                        }
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            statusText,
                            color = dotColor,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        )
                    }
                }

                // Telemetry chips
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (batteryPct >= 0) {
                        TelemetryBadge(
                            icon = if (isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                            label = "$batteryPct%",
                            tint = if (isCharging) Hud.emerald else Hud.cyanDim
                        )
                    }
                    TelemetryBadge(
                        label = activeProvider,
                        tint = if (activeProvider == "OFFLINE") Hud.warn else Hud.cyan
                    )
                }

                IconButton(onClick = onToggleOverlay, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Layers,
                        contentDescription = "Floating Orb",
                        tint = if (overlayActive) Hud.cyan else Hud.textDim,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onClearLogs, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Clear History",
                        tint = Hud.textDim,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Hud.cyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            content()
        }
    }
}

@Composable
private fun TelemetryBadge(
    label: String,
    tint: Color,
    icon: ImageVector? = null
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF071625))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(11.dp))
        }
        Text(
            label,
            color = tint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * Animated Iron Man Arc-Reactor Core with real-time RMS voice waveform.
 */
@Composable
fun HudCanvas(
    phase: AssistantPhase,
    voiceRms: Float,
    onTapCore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = phase == AssistantPhase.LISTENING || phase == AssistantPhase.THINKING || phase == AssistantPhase.SPEAKING
    val accent = when (phase) {
        AssistantPhase.SPEAKING -> Hud.emerald
        AssistantPhase.ERROR -> Hud.error
        AssistantPhase.THINKING -> Hud.cyanBright
        else -> Hud.cyan
    }

    val smoothRms by animateFloatAsState(
        targetValue = voiceRms.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "rms"
    )

    val t = rememberInfiniteTransition(label = "hud_anim")
    val sweep1 by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing)),
        label = "s1"
    )
    val sweep2 by t.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(5800, easing = LinearEasing)),
        label = "s2"
    )
    val sweep3 by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "s3"
    )
    val pulse by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (active) 750 else 2100), RepeatMode.Reverse),
        label = "pulse"
    )
    val wavePhase by t.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(if (active) 800 else 2200, easing = LinearEasing)),
        label = "wave"
    )

    Canvas(
        modifier
            .fillMaxSize()
            .clickable { onTapCore() }
    ) {
        val c = Offset(center.x, center.y - size.height * 0.06f)
        val maxR = (size.minDimension / 2.05f) * 0.88f
        val amp = when {
            phase == AssistantPhase.LISTENING -> 0.45f + smoothRms * 1.15f
            phase == AssistantPhase.SPEAKING -> 0.85f
            phase == AssistantPhase.THINKING -> 0.65f
            else -> 0.25f
        }

        // Faint coordinate rings
        for (i in 1..3) {
            drawCircle(
                color = accent.copy(alpha = 0.06f),
                radius = maxR * (0.35f + i * 0.21f),
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // 60 compass ticks
        for (i in 0 until 60) {
            val angle = Math.toRadians((i * 6).toDouble())
            val r1 = maxR
            val r2 = maxR * if (i % 5 == 0) 0.90f else 0.95f
            drawLine(
                color = accent.copy(alpha = if (i % 5 == 0) 0.55f else 0.20f),
                start = Offset(c.x + r1 * cos(angle).toFloat(), c.y + r1 * sin(angle).toFloat()),
                end = Offset(c.x + r2 * cos(angle).toFloat(), c.y + r2 * sin(angle).toFloat()),
                strokeWidth = if (i % 5 == 0) 1.8.dp.toPx() else 0.9.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Outer rotating arcs
        drawArc(
            color = accent,
            startAngle = sweep1,
            sweepAngle = 78f,
            useCenter = false,
            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(c.x - maxR * 0.94f, c.y - maxR * 0.94f),
            size = Size(maxR * 1.88f, maxR * 1.88f)
        )
        drawArc(
            color = accent.copy(alpha = 0.6f),
            startAngle = sweep1 + 180f,
            sweepAngle = 52f,
            useCenter = false,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(c.x - maxR * 0.94f, c.y - maxR * 0.94f),
            size = Size(maxR * 1.88f, maxR * 1.88f)
        )

        // Middle counter-rotating segmented arcs
        drawArc(
            color = accent.copy(alpha = 0.6f),
            startAngle = sweep2,
            sweepAngle = 115f,
            useCenter = false,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(c.x - maxR * 0.72f, c.y - maxR * 0.72f),
            size = Size(maxR * 1.44f, maxR * 1.44f)
        )
        drawArc(
            color = accent.copy(alpha = 0.3f),
            startAngle = sweep2 + 195f,
            sweepAngle = 60f,
            useCenter = false,
            style = Stroke(width = 1.dp.toPx()),
            topLeft = Offset(c.x - maxR * 0.72f, c.y - maxR * 0.72f),
            size = Size(maxR * 1.44f, maxR * 1.44f)
        )

        // Fast inner telemetry ring when active
        if (active) {
            drawArc(
                color = accent.copy(alpha = 0.75f),
                startAngle = sweep3,
                sweepAngle = 45f,
                useCenter = false,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset(c.x - maxR * 0.54f, c.y - maxR * 0.54f),
                size = Size(maxR * 1.08f, maxR * 1.08f)
            )
            drawArc(
                color = accent.copy(alpha = 0.75f),
                startAngle = sweep3 + 180f,
                sweepAngle = 45f,
                useCenter = false,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset(c.x - maxR * 0.54f, c.y - maxR * 0.54f),
                size = Size(maxR * 1.08f, maxR * 1.08f)
            )
        }

        // Arc-Reactor Core
        val coreR = maxR * (0.31f + 0.04f * pulse + smoothRms * 0.05f)
        drawCircle(
            color = accent.copy(alpha = 0.18f + 0.16f * pulse),
            radius = coreR * 1.35f,
            center = c
        )
        drawCircle(
            color = accent.copy(alpha = 0.45f),
            radius = coreR,
            center = c,
            style = Stroke(1.8.dp.toPx())
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(accent.copy(alpha = 0.85f), accent.copy(alpha = 0.15f), Color.Transparent),
                center = c,
                radius = coreR
            ),
            radius = coreR * 0.82f,
            center = c
        )

        // Reactor triangular coils
        for (i in 0 until 3) {
            val a = Math.toRadians((i * 120 + pulse * 36).toDouble())
            val tip = Offset(c.x + coreR * 0.62f * cos(a).toFloat(), c.y + coreR * 0.62f * sin(a).toFloat())
            val left = Offset(c.x + coreR * 0.34f * cos(a + 0.5).toFloat(), c.y + coreR * 0.34f * sin(a + 0.5).toFloat())
            val right = Offset(c.x + coreR * 0.34f * cos(a - 0.5).toFloat(), c.y + coreR * 0.34f * sin(a - 0.5).toFloat())
            drawLine(accent, tip, left, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            drawLine(accent, tip, right, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        }

        // Voice-reactive 44-bar equalizer below core
        val bars = 44
        val spanW = size.width * 0.78f
        val barW = spanW / bars
        val baseY = size.height - 18.dp.toPx()
        for (i in 0 until bars) {
            val x = c.x - spanW / 2f + i * barW + barW * 0.5f
            val dist = abs(i - bars / 2f) / (bars / 2f)
            val wave = 0.28f + abs(sin(wavePhase * 2.2 + i * 0.45)).toFloat() * 0.72f
            val h = (12.dp.toPx() * amp) * (1f - dist * 0.55f) * wave
            drawLine(
                color = accent.copy(alpha = 0.25f + 0.65f * (1f - dist)),
                start = Offset(x, baseY - h),
                end = Offset(x, baseY + h),
                strokeWidth = (barW * 0.42f).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun HeardText(lastHeard: String, phase: AssistantPhase, modifier: Modifier = Modifier) {
    val label = when {
        lastHeard.isNotBlank() -> lastHeard.uppercase(Locale.ENGLISH)
        phase == AssistantPhase.LISTENING -> "LISTENING..."
        phase == AssistantPhase.THINKING -> "PROCESSING..."
        phase == AssistantPhase.SPEAKING -> "SPEAKING..."
        else -> "TAP REACTOR OR TYPE"
    }
    Box(
        modifier
            .padding(horizontal = 24.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x99040A14))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (lastHeard.isNotBlank()) Hud.text else Hud.textDim,
            fontSize = if (lastHeard.isNotBlank()) 12.sp else 11.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            maxLines = 2,
            letterSpacing = 1.sp
        )
    }
}

private data class QuickChip(val label: String, val command: String, val icon: ImageVector)

private val quickChips = listOf(
    QuickChip("Torch On", "torch on", Icons.Default.Bolt),
    QuickChip("Torch Off", "torch off", Icons.Default.Bolt),
    QuickChip("Battery", "battery", Icons.Default.BatteryStd),
    QuickChip("Screenshot", "screenshot", Icons.Default.Layers),
    QuickChip("Wi-Fi", "wifi settings", Icons.Default.Wifi),
    QuickChip("Play/Pause", "music chalao", Icons.Default.MusicNote),
    QuickChip("Lock", "lock karo", Icons.Default.Lock)
)

@Composable
fun QuickActionRow(onRunCommand: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(quickChips) { chip ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF081624))
                    .border(1.dp, Hud.cardBorder, RoundedCornerShape(20.dp))
                    .clickable { onRunCommand(chip.command) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(chip.icon, contentDescription = null, tint = Hud.cyan, modifier = Modifier.size(13.dp))
                Text(
                    chip.label,
                    color = Hud.text,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun LogPanel(logs: List<JarvisLog>, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val ctx = LocalContext.current

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }

    if (logs.isEmpty()) {
        Box(
            modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.TopStart
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Hud.card)
                    .border(1.dp, Hud.cardBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Text(
                    "// JARVIS TELEMETRY READY",
                    color = Hud.cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Voice ya text se try karo:\n" +
                        "• \"torch on\" / \"whatsapp kholo\"\n" +
                        "• \"mummy ko call lagao\" / \"10 minute timer\"\n" +
                        "• \"shaam 6 baje alarm lagao\" / \"screenshot\"\n" +
                        "• Ya AI se koi bhi sawal puchho!",
                    color = Hud.textDim,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 17.sp
                )
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier.padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(logs) { log ->
            val isUser = log.from == "You"
            val accent = when {
                isUser -> Hud.warn
                log.isError -> Hud.error
                else -> Hud.cyan
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isUser) Color(0xFF101520) else Hud.card)
                    .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                    .clickable { copyToClipboard(ctx, log.text) }
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isUser) "YOU" else "JARVIS",
                        color = accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.5.sp
                    )
                    if (!log.actionTag.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            log.actionTag,
                            color = Hud.cyanBright,
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF0A2236))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        formatTime(log.time),
                        color = Hud.textDim,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Copy",
                        tint = Hud.textDim.copy(alpha = 0.6f),
                        modifier = Modifier.size(11.dp)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    log.text,
                    color = if (isUser) Hud.warn.copy(alpha = 0.92f) else Hud.text,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
fun CommandDock(
    text: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    listening: Boolean,
    phase: AssistantPhase,
    onMicToggle: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            singleLine = true,
            placeholder = {
                Text(
                    "Type command or ask Jarvis...",
                    color = Hud.textDim,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            trailingIcon = {
                if (text.isNotBlank()) {
                    IconButton(onClick = onSend) {
                        Icon(Icons.Default.Send, contentDescription = "Send", tint = Hud.cyan)
                    }
                }
            },
            shape = RoundedCornerShape(24.dp),
            textStyle = TextStyle(
                color = Hud.text,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF06111D),
                unfocusedContainerColor = Color(0xFF06111D),
                focusedBorderColor = Hud.cyan,
                unfocusedBorderColor = Hud.cardBorder,
                cursorColor = Hud.cyan
            ),
            modifier = Modifier.weight(1f)
        )

        MicButton(listening = listening, phase = phase, onClick = onMicToggle)
    }
}

@Composable
fun MicButton(listening: Boolean, phase: AssistantPhase, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "mic_pulse")
    val scale by pulse.animateFloat(
        initialValue = 0.92f,
        targetValue = if (listening) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            tween(if (listening) 650 else 1900),
            RepeatMode.Reverse
        ),
        label = "mic_scale"
    )
    val ringColor = if (phase == AssistantPhase.ERROR) Hud.error else Hud.cyan
    Box(
        Modifier
            .size(54.dp)
            .clip(CircleShape)
            .clickable { onClick() }
            .border(
                width = if (listening) 2.5.dp else 1.5.dp,
                brush = Brush.linearGradient(listOf(ringColor, Hud.cyanDim)),
                shape = CircleShape
            )
            .background(
                brush = Brush.radialGradient(
                    listOf(
                        if (listening) Hud.cyanGlow else Color(0xFF071625),
                        Color(0xFF040A12)
                    )
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (listening) Icons.Default.Stop else Icons.Default.Mic,
            contentDescription = if (listening) "Stop Listening" else "Start Listening",
            tint = ringColor,
            modifier = Modifier.size(26.dp * scale)
        )
    }
}

private fun formatTime(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.ENGLISH).format(Date(ms))

private fun copyToClipboard(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Jarvis", text))
    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}
