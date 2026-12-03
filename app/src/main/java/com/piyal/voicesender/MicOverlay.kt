package com.piyal.voicesender

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.abs

class MicOverlay(private val ctx: Context) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val sp = ctx.getSharedPreferences("overlay", Context.MODE_PRIVATE)
    private val d = ctx.resources.displayMetrics.density
    private val size = (46 * d).toInt()
    private val view = MicView(ctx, d)
    private var shown = false

    private val lp = WindowManager.LayoutParams(
        size, size,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        val dm = ctx.resources.displayMetrics
        x = sp.getInt("x", dm.widthPixels - size - (8 * d).toInt())
        y = sp.getInt("y", (dm.heightPixels * 0.55f).toInt())
    }

    init {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        view.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = lp.x
                    startY = lp.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!dragging && (abs(dx) > 12 * d || abs(dy) > 12 * d)) dragging = true
                    if (dragging) {
                        val dm = ctx.resources.displayMetrics
                        lp.x = (startX + dx).toInt().coerceIn(0, dm.widthPixels - size)
                        lp.y = (startY + dy).toInt().coerceIn(0, dm.heightPixels - size)
                        if (shown) wm.updateViewLayout(view, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        sp.edit().putInt("x", lp.x).putInt("y", lp.y).apply()
                    } else {
                        onTap()
                    }
                }
            }
            true
        }
    }

    fun show() {
        if (shown) return
        try {
            wm.addView(view, lp)
            shown = true
        } catch (e: Exception) {
        }
    }

    fun hide() {
        if (!shown) return
        try {
            wm.removeView(view)
        } catch (e: Exception) {
        }
        shown = false
    }

    fun refresh() {
        val on = VoiceService.isRunning && !VoiceService.paused && !VoiceService.voiceOff
        if (view.on != on) {
            view.on = on
            view.invalidate()
        }
    }

    private fun onTap() {
        val svc = VoiceService.instance
        if (VoiceService.isRunning && svc != null) {
            if (VoiceService.voiceOff) {
                VoiceService.voiceOff = false
            } else {
                svc.setPausedState(!VoiceService.paused)
            }
        } else {
            try {
                ctx.startForegroundService(Intent(ctx, VoiceService::class.java))
            } catch (e: Exception) {
                Toast.makeText(ctx, "অ্যাপ খুলে ▶ শোনা শুরু করুন চাপুন", Toast.LENGTH_LONG).show()
            }
        }
        refresh()
    }

    private class MicView(c: Context, private val d: Float) : View(c) {
        var on = false
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#4D16A34A") }
        private val green = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#16A34A") }
        private val gray = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5F6368") }
        private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * d
            strokeCap = Paint.Cap.ROUND
        }
        private val slashBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5F6368")
            style = Paint.Style.STROKE
            strokeWidth = 5f * d
            strokeCap = Paint.Cap.ROUND
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = width / 2f
            if (on) {
                canvas.drawCircle(cx, cy, r, ring)
                canvas.drawCircle(cx, cy, r - 3 * d, green)
            } else {
                canvas.drawCircle(cx, cy, r - 3 * d, gray)
            }
            canvas.drawRoundRect(RectF(cx - 4 * d, cy - 10 * d, cx + 4 * d, cy + 2 * d), 4 * d, 4 * d, white)
            canvas.drawArc(RectF(cx - 7 * d, cy - 7 * d, cx + 7 * d, cy + 6 * d), 0f, 180f, false, line)
            canvas.drawLine(cx, cy + 6 * d, cx, cy + 9.5f * d, line)
            canvas.drawLine(cx - 3.5f * d, cy + 9.5f * d, cx + 3.5f * d, cy + 9.5f * d, line)
            if (!on) {
                canvas.drawLine(cx - 10 * d, cy - 10 * d, cx + 10 * d, cy + 10 * d, slashBg)
                canvas.drawLine(cx - 10 * d, cy - 10 * d, cx + 10 * d, cy + 10 * d, line)
            }
        }
    }
}
