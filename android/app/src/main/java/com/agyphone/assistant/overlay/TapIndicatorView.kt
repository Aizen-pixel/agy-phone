package com.agyphone.assistant.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import kotlin.math.pow

/**
 * Full-screen non-touchable transparent View that renders an expanding cyan/violet ring
 * animation at (x, y) whenever [showTap] is called (driven by AppBus.tapEvents).
 */
class TapIndicatorView(context: Context) : View(context) {

    private data class ActiveRipple(
        val x: Float,
        val y: Float,
        val startTimeMs: Long
    )

    private val ripples = mutableListOf<ActiveRipple>()
    private val density = context.resources.displayMetrics.density

    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
        color = Color.parseColor("#00E5FF")
    }

    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.parseColor("#A855F7")
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#00E5FF")
    }

    fun showTap(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        synchronized(ripples) {
            ripples.add(ActiveRipple(x, y, now))
            // Cap simultaneous ripples
            if (ripples.size > 8) {
                ripples.removeAt(0)
            }
        }
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        var hasActive = false

        synchronized(ripples) {
            val iter = ripples.iterator()
            while (iter.hasNext()) {
                val ripple = iter.next()
                val elapsed = now - ripple.startTimeMs
                if (elapsed >= DURATION_MS) {
                    iter.remove()
                    continue
                }
                hasActive = true
                val t = (elapsed.toFloat() / DURATION_MS).coerceIn(0f, 1f)
                val eased = 1f - (1f - t).pow(3)
                val alphaFactor = (1f - t).coerceIn(0f, 1f)

                val outerRadius = (12f + 44f * eased) * density
                outerRingPaint.alpha = (230 * alphaFactor).toInt()
                canvas.drawCircle(ripple.x, ripple.y, outerRadius, outerRingPaint)

                val innerRadius = (6f + 28f * eased) * density
                innerRingPaint.alpha = (200 * alphaFactor).toInt()
                canvas.drawCircle(ripple.x, ripple.y, innerRadius, innerRingPaint)

                val dotRadius = (5.5f * (1f - 0.5f * t)) * density
                centerDotPaint.alpha = (240 * alphaFactor).toInt()
                canvas.drawCircle(ripple.x, ripple.y, dotRadius, centerDotPaint)
            }
        }

        if (hasActive) {
            postInvalidateOnAnimation()
        }
    }

    companion object {
        private const val DURATION_MS = 560L
    }
}
