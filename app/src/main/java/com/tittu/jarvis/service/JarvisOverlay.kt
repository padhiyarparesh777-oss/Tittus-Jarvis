package com.tittu.jarvis.service

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import com.tittu.jarvis.MainActivity
import com.tittu.jarvis.data.AssistantPhase
import com.tittu.jarvis.data.JarvisState
import kotlin.math.abs

/**
 * Floating Arc-Reactor mini orb powered by SYSTEM_ALERT_WINDOW.
 * Tap: toggle voice listening. Long press: open full Jarvis HUD. Drag: reposition anywhere.
 */
class JarvisOverlay(
    private val context: Context,
    private val onTapOrb: () -> Unit
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: OrbView? = null
    private var params: WindowManager.LayoutParams? = null

    val isShowing: Boolean
        get() = view != null

    fun show(): Boolean {
        if (view != null) return true
        if (!Settings.canDrawOverlays(context)) return false

        val density = context.resources.displayMetrics.density
        val sizePx = (58 * density).toInt()
        val lp = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (180 * density).toInt()
        }

        val orb = OrbView(context)
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        var moved = false
        var longPressed = false

        val longPressRunnable = Runnable {
            if (!moved) {
                longPressed = true
                openHud()
            }
        }

        orb.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    moved = false
                    longPressed = false
                    v.postDelayed(longPressRunnable, 450L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                        v.removeCallbacks(longPressRunnable)
                        lp.x = startX + dx
                        lp.y = startY + dy
                        try {
                            wm.updateViewLayout(v, lp)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressed && event.actionMasked == MotionEvent.ACTION_UP) {
                        v.performClick()
                        onTapOrb()
                    }
                    true
                }
                else -> false
            }
        }

        return try {
            wm.addView(orb, lp)
            view = orb
            params = lp
            JarvisState.overlayVisible.value = true
            true
        } catch (_: Exception) {
            orb.stopAnim()
            false
        }
    }

    fun hide() {
        val v = view ?: return
        try {
            v.stopAnim()
            wm.removeView(v)
        } catch (_: Exception) {
        } finally {
            view = null
            params = null
            JarvisState.overlayVisible.value = false
        }
    }

    fun refresh() {
        view?.invalidate()
    }

    private fun openHud() {
        try {
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            )
        } catch (_: Exception) {
        }
    }

    private class OrbView(ctx: Context) : View(ctx) {
        private var angle = 0f
        private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 3200L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                angle = it.animatedValue as Float
                invalidate()
            }
            start()
        }

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 4, 12, 24)
            style = Paint.Style.FILL
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val arcBounds = RectF()

        fun stopAnim() {
            animator.cancel()
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(cx, cy) * 0.88f
            val phase = JarvisState.phase.value

            val accent = when (phase) {
                AssistantPhase.LISTENING -> Color.rgb(0, 229, 255)
                AssistantPhase.THINKING -> Color.rgb(120, 240, 255)
                AssistantPhase.SPEAKING -> Color.rgb(0, 255, 198)
                AssistantPhase.ERROR -> Color.rgb(255, 149, 0)
                AssistantPhase.STANDBY -> Color.rgb(8, 145, 178)
            }

            canvas.drawCircle(cx, cy, r, bgPaint)

            ringPaint.color = Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent))
            ringPaint.strokeWidth = r * 0.08f
            canvas.drawCircle(cx, cy, r * 0.88f, ringPaint)

            ringPaint.color = accent
            ringPaint.strokeWidth = r * 0.11f
            val inset = r * 0.88f
            arcBounds.set(cx - inset, cy - inset, cx + inset, cy + inset)
            canvas.drawArc(arcBounds, angle, 95f, false, ringPaint)
            canvas.drawArc(arcBounds, angle + 180f, 70f, false, ringPaint)

            val pulse = if (phase == AssistantPhase.LISTENING) 0.48f else 0.36f
            corePaint.color = Color.argb(110, Color.red(accent), Color.green(accent), Color.blue(accent))
            canvas.drawCircle(cx, cy, r * (pulse + 0.14f), corePaint)
            corePaint.color = accent
            canvas.drawCircle(cx, cy, r * pulse, corePaint)
        }
    }
}
