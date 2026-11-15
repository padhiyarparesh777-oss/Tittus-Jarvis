package com.tittu.jarvis.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tittu.jarvis.data.JarvisLog
import com.tittu.jarvis.data.JarvisState
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ---------------- Theme ----------------

object Hud {
    val bg = Color(0xFF04070F)
    val cyan = Color(0xFF00E5FF)
    val cyanDim = Color(0xFF0891B2)
    val cyanGlow = Color(0x6600E5FF)
    val text = Color(0xFFBFEFFB)
    val textDim = Color(0xFF3D6B78)
    val warn = Color(0xFFFF9500)
}

@Composable
fun HudScaffold(
    listening: Boolean,
    lastHeard: String,
    logs: List<JarvisLog>,
    onMicToggle: () -> Unit,
    onOpenSettings: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Hud.bg)
    ) {
        Column(Modifier.fillMaxSize()) {
            // ---- Top bar ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "J A R V I S",
                        color = Hud.cyan,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 6.sp
                    )
                    Text(
                        if (listening) "SYSTEM ONLINE — LISTENING" else "STANDBY",
                        color = if (listening) Hud.cyanDim else Hud.textDim,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, "Settings", tint = Hud.cyanDim)
                }
            }

            content()
        }

        // ---- Mic FAB ----
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        ) {
            MicButton(listening = listening, onClick = onMicToggle)
        }
    }
}

@Composable
fun MicButton(listening: Boolean, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(
        initialValue = 0.9f,
        targetValue = if (listening) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            tween(if (listening) 700 else 2000),
            RepeatMode.Reverse
        ),
        label = "scale"
    )
    Box(
        Modifier
            .size(76.dp)
            .clickable { onClick() }
            .border(
                width = if (listening) 3.dp else 1.5.dp,
                brush = Brush.linearGradient(listOf(Hud.cyan, Hud.cyanDim)),
                shape = CircleShape
            )
            .background(
                brush = Brush.radialGradient(
                    listOf(
                        if (listening) Hud.cyanGlow else Color.Transparent,
                        Color.Transparent
                    )
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (listening) Icons.Default.Stop else Icons.Default.Mic,
            contentDescription = "Mic",
            tint = Hud.cyan,
            modifier = Modifier.size(34.dp * scale)
        )
    }
}

/**
 * Iron Man style HUD — rotating rings, tick marks, arc-reactor core, waveform.
 */
@Composable
fun HudCanvas(listening: Boolean, modifier: Modifier = Modifier) {
    val t1 = rememberInfiniteTransition(label = "ring1")
    val t2 = rememberInfiniteTransition(label = "ring2")
    val t3 = rememberInfiniteTransition(label = "wave")

    val sweep1 by t1.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)),
        label = "s1"
    )
    val sweep2 by t2.animateFloat(
        initialValue = 360f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(6500, easing = LinearEasing)),
        label = "s2"
    )
    val pulse by t3.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (listening) 900 else 2200), RepeatMode.Reverse),
        label = "pulse"
    )
    val wavePhase by t3.animateFloat(
        initialValue = 0f, targetValue = 6.28f,
        animationSpec = infiniteRepeatable(tween(if (listening) 900 else 2500, easing = LinearEasing)),
        label = "wave"
    )

    Canvas(modifier.fillMaxSize()) {
        val c = center
        val maxR = size.minDimension / 2.15f
        val amp = if (listening) 1f else 0.35f

        // faint background grid circles
        for (i in 1..3) {
            drawCircle(
                color = Hud.cyan.copy(alpha = 0.05f),
                radius = maxR * (0.35f + i * 0.2f),
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // tick marks (60 around)
        for (i in 0 until 60) {
            val angle = Math.toRadians((i * 6).toDouble())
            val r1 = maxR * 0.98f
            val r2 = maxR * if (i % 5 == 0) 0.90f else 0.94f
            drawLine(
                color = Hud.cyan.copy(alpha = if (i % 5 == 0) 0.5f else 0.2f),
                start = Offset(
                    c.x + r1 * cos(angle).toFloat(),
                    c.y + r1 * sin(angle).toFloat()
                ),
                end = Offset(
                    c.x + r2 * cos(angle).toFloat(),
                    c.y + r2 * sin(angle).toFloat()
                ),
                strokeWidth = if (i % 5 == 0) 2.dp.toPx() else 1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // outer rotating arcs
        drawArc(
            color = Hud.cyan,
            startAngle = sweep1,
            sweepAngle = 70f,
            useCenter = false,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(c.x - maxR * 0.95f, c.y - maxR * 0.95f),
            size = Size(maxR * 1.9f, maxR * 1.9f)
        )
        drawArc(
            color = Hud.cyanDim.copy(alpha = 0.7f),
            startAngle = sweep1 + 180f,
            sweepAngle = 40f,
            useCenter = false,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(c.x - maxR * 0.95f, c.y - maxR * 0.95f),
            size = Size(maxR * 1.9f, maxR * 1.9f)
        )

        // middle dashed ring (opposite rotation)
        drawArc(
            color = Hud.cyan.copy(alpha = 0.55f),
            startAngle = sweep2,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(c.x - maxR * 0.72f, c.y - maxR * 0.72f),
            size = Size(maxR * 1.44f, maxR * 1.44f)
        )
        drawArc(
            color = Hud.cyan.copy(alpha = 0.25f),
            startAngle = sweep2 + 200f,
            sweepAngle = 55f,
            useCenter = false,
            style = Stroke(width = 1.dp.toPx()),
            topLeft = Offset(c.x - maxR * 0.72f, c.y - maxR * 0.72f),
            size = Size(maxR * 1.44f, maxR * 1.44f)
        )

        // arc-reactor core (pulsing glow)
        val coreR = maxR * (0.30f + 0.04f * pulse)
        drawCircle(color = Hud.cyanGlow.copy(alpha = 0.35f + 0.25f * pulse), radius = coreR * 1.25f, center = c)
        drawCircle(color = Hud.cyan.copy(alpha = 0.35f), radius = coreR, center = c, style = Stroke(2.dp.toPx()))
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Hud.cyan.copy(alpha = 0.9f), Hud.cyan.copy(alpha = 0.15f), Color.Transparent),
                center = c,
                radius = coreR
            ),
            radius = coreR * 0.75f,
            center = c
        )
        // core triangles (reactor look)
        for (i in 0 until 3) {
            val a = Math.toRadians((i * 120 + pulse * 40).toDouble())
            val tip = Offset(
                c.x + coreR * 0.6f * cos(a).toFloat(),
                c.y + coreR * 0.6f * sin(a).toFloat()
            )
            val left = Offset(
                c.x + coreR * 0.35f * cos(a + 0.5).toFloat(),
                c.y + coreR * 0.35f * sin(a + 0.5).toFloat()
            )
            val right = Offset(
                c.x + coreR * 0.35f * cos(a - 0.5).toFloat(),
                c.y + coreR * 0.35f * sin(a - 0.5).toFloat()
            )
            drawLine(Hud.cyan, tip, left, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Hud.cyan, tip, right, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }

        // waveform bars below center
        val bars = 40
        val barW = (size.width * 0.72f) / bars
        val baseY = c.y + maxR * 0.55f
        for (i in 0 until bars) {
            val x = c.x - (size.width * 0.36f) + i * barW
            val dist = abs(i - bars / 2f) / (bars / 2f)
            val h = (size.height * 0.045f * amp) *
                (1 - dist * 0.6f) *
                (0.35f + abs(sin(wavePhase * 2 + i * 0.5)).toFloat())
            drawLine(
                color = Hud.cyan.copy(alpha = 0.25f + 0.55f * (1 - dist)),
                start = Offset(x, baseY - h),
                end = Offset(x, baseY + h),
                strokeWidth = barW * 0.45f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun HeardText(lastHeard: String, listening: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            when {
                lastHeard.isNotBlank() -> lastHeard.uppercase(Locale.ENGLISH)
                listening -> "LISTENING..."
                else -> "TAP MIC TO SPEAK"
            },
            color = if (lastHeard.isNotBlank()) Hud.text else Hud.textDim,
            fontSize = if (lastHeard.isNotBlank()) 16.sp else 13.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun LogPanel(logs: List<JarvisLog>) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        logs.takeLast(12).forEach { log ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .background(
                        Color(0xFF08121C),
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    if (log.from == "You") "⬤" else "▲",
                    color = if (log.from == "You") Hud.warn else Hud.cyan,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(top = 3.dp, end = 8.dp)
                )
                Text(
                    log.text,
                    color = if (log.from == "You") Hud.warn.copy(alpha = 0.85f) else Hud.text,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    time(log.time),
                    color = Hud.textDim,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        if (logs.isEmpty()) {
            Text(
                "// no commands yet — bol ke dekho:\n// \"torch on\"  \"whatsapp kholo\"\n// \"battery\"  \"screenshot\"  \"lock karo\"",
                color = Hud.textDim,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(110.dp)) // space for mic FAB
    }
}

private fun time(ms: Long): String =
    SimpleDateFormat_("HH:mm:ss").format(Date(ms))

private fun SimpleDateFormat_(pattern: String) = java.text.SimpleDateFormat(pattern, Locale.ENGLISH)
