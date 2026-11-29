package com.maith.assistant

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * Custom view that draws "Welcome!" with a stroke-draw animation (like SVG stroke-dashoffset),
 * then fills in the text, then drifts upward — matching the HTML splash animation.
 */
class WelcomeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    // Load Dancing Script from assets
    private val typeface: Typeface? by lazy {
        try {
            Typeface.createFromAsset(context.assets, "fonts/DancingScript-SemiBold.ttf")
        } catch (e: Exception) {
            Typeface.DEFAULT_BOLD
        }
    }

    private val textSize = 180f   // px — big, like 72sp~120px on most phones
    private val text = "Welcome!"

    // Animation state
    private var progress = 0f        // 0..1 stroke draw
    private var fillAlpha = 0f       // 0..1 fill opacity
    private var translateY = 0f      // px offset upward (negative = up)

    // Full path of the text
    private val textPath = Path()
    private val drawnPath = Path()
    private var totalLength = 0f
    private var pathReady = false

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2200
        interpolator = android.view.animation.DecelerateInterpolator()
        startDelay = 100
        addUpdateListener { va ->
            val v = va.animatedValue as Float
            progress = v
            fillAlpha = if (v > 0.95f) (v - 0.95f) / 0.05f else 0f
            invalidate()
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: Animator) {
                // After stroke done, trigger move-up
                ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 1000
                    startDelay = 500
                    interpolator = android.view.animation.DecelerateInterpolator()
                    addUpdateListener { va2 ->
                        val t = va2.animatedValue as Float
                        // Move up to -40% of screen height + 110dp
                        val targetY = -(height * 0.4f) + 110 * resources.displayMetrics.density
                        translateY = targetY * t
                        scaleX = 1f + 0.1667f * t
                        scaleY = 1f + 0.1667f * t
                        invalidate()
                    }
                }.start()
            }
        })
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildTextPath(w, h)
    }

    private fun buildTextPath(w: Int, h: Int) {
        val tf = typeface ?: return
        textPaint.typeface = tf
        textPaint.textSize = textSize.coerceAtMost(w * 0.78f)

        textPath.reset()
        textPaint.getTextPath(text, 0, text.length,
            (w - textPaint.measureText(text)) / 2f,
            h / 2f + textPaint.textSize / 3f,
            textPath)

        val pm = PathMeasure(textPath, false)
        totalLength = 0f
        do { totalLength += pm.length } while (pm.nextContour())
        pathReady = totalLength > 0f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!pathReady) return

        val color = ContextCompat.getColor(context, R.color.maith_text)
        canvas.save()
        canvas.translate(0f, translateY)

        // ── Stroke draw ──
        textPaint.color = color
        textPaint.alpha = 255
        textPaint.typeface = typeface ?: Typeface.DEFAULT_BOLD

        val pm = PathMeasure(textPath, false)
        var drawn = 0f
        val target = totalLength * progress
        var remaining = target
        do {
            val segLen = pm.length
            if (remaining <= 0f) break
            val take = remaining.coerceAtMost(segLen)
            drawnPath.reset()
            pm.getSegment(0f, take, drawnPath, true)
            canvas.drawPath(drawnPath, textPaint)
            drawn += take
            remaining -= segLen
        } while (pm.nextContour())

        // ── Fill ──
        if (fillAlpha > 0f) {
            fillPaint.color = color
            fillPaint.alpha = (fillAlpha * 255).toInt()
            fillPaint.typeface = typeface ?: Typeface.DEFAULT_BOLD
            fillPaint.textSize = textPaint.textSize
            canvas.drawPath(textPath, fillPaint)
        }

        canvas.restore()
    }

    fun startAnimation() {
        if (!pathReady) {
            post {
                buildTextPath(width, height)
                animator.start()
            }
        } else {
            animator.start()
        }
    }
}
