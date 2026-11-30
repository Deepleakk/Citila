package com.maith.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * Splash wordmark with handwriting reveal animation.
 * Text is drawn with a clipping rect that expands left→right,
 * simulating a pen writing the word. Uses Caveat font.
 */
class SplashView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var text: String = "Citila"
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 220f
        typeface = try {
            Typeface.createFromAsset(context.assets, "fonts/Caveat-SemiBold.ttf")
        } catch (e: Exception) {
            Typeface.DEFAULT_BOLD
        }
        color = 0xFFE07B4F.toInt()  // dark-theme accent (amber)
        style = Paint.Style.FILL
    }

    private var progress = 0f  // 0..1
    private var animator: android.animation.ValueAnimator? = null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0) return

        // Scale text to fit width
        val tw = paint.measureText(text)
        paint.textSize = 220f * (w * 0.85f / tw).coerceAtMost(1.4f)

        val cx = w / 2f
        val cy = h / 2f + paint.textSize / 3f

        // Clip rect expands left→right to reveal text like handwriting
        val revealW = w * progress
        canvas.save()
        canvas.clipRect(RectF(0f, 0f, revealW, h))
        canvas.drawText(text, cx - paint.measureText(text) / 2f, cy, paint)
        canvas.restore()
    }

    fun playAnimation() {
        animator?.cancel()
        progress = 0f
        animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1800
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }
}
