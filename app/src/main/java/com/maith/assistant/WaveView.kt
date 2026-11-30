package com.maith.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * Animated 3-layer wave background. One base color, three shades
 * (dark at bottom, saturated in middle, dark on top — per user request:
 * top dark, middle saturated, bottom dark). All waves drift right,
 * except the middle one which drifts left.
 */
class WaveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    // Base accent color, resolved at draw time from theme
    private var baseColor = Color.parseColor("#B4552D")

    // phase offsets for animation (radians)
    private var phaseTop = 0f
    private var phaseMid = 0f
    private var phaseBot = 0f

    private val speed = 0.015f  // radians per frame

    private val animatorRunnable = object : Runnable {
        override fun run() {
            phaseTop += speed        // → right
            phaseBot += speed        // → right
            phaseMid -= speed        // ← left (middle goes opposite)
            invalidate()
            postDelayed(this, 16)    // ~60fps
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(animatorRunnable)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(animatorRunnable)
    }

    fun setBaseColor(color: Int) {
        baseColor = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        // 3 shades: bottom dark, middle saturated (base), top dark
        val dark = darken(baseColor, 0.55f)
        val mid = baseColor
        val topDark = darken(baseColor, 0.75f)

        // Wave parameters: amplitude & vertical position per layer
        drawWave(canvas, topDark, h * 0.15f, h * 0.38f, phaseTop, 1.6f)
        drawWave(canvas, mid,    h * 0.30f, h * 0.55f, phaseMid, 2.2f)
        drawWave(canvas, dark,   h * 0.48f, h * 0.75f, phaseBot, 1.2f)
    }

    private fun drawWave(canvas: Canvas, color: Int, amplitude: Float, baseY: Float, phase: Float, freq: Float) {
        paint.color = color
        paint.style = Paint.Style.FILL
        path.reset()
        path.moveTo(0f, height.toFloat())
        val step = 8f
        var x = 0f
        while (x <= width.toFloat()) {
            val y = baseY + amplitude * kotlin.math.sin(freq * x / width.toFloat() * 2 * Math.PI + phase).toFloat()
            path.lineTo(x, y)
            x += step
        }
        path.lineTo(width.toFloat(), height.toFloat())
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
