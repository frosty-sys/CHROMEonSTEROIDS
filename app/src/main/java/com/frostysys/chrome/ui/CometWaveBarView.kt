package com.frostysys.chrome.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.sin

/**
 * Silky 60fps dot-matrix equalizer bar inspired by the Comet live voice bar.
 * Smoothly blends between warm amber/gold (listening/thinking) and cool cyan/teal (speaking/idle).
 */
class CometWaveBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mode { IDLE, LISTENING, THINKING, SPEAKING }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cols = 18
    private val rows = 5
    private var phase = 0f
    private var currentLevel = 0.25f
    private var targetLevel = 0.25f
    private var colorMix = 0f // 0 = cyan/teal, 1 = amber/gold
    private var targetColorMix = 1f
    private val argb = ArgbEvaluator()
    private var animator: ValueAnimator? = null

    private val colorCyan = 0xFF38BDF8.toInt()
    private val colorTeal = 0xFF14B8A6.toInt()
    private val colorAmber = 0xFFF59E0B.toInt()
    private val colorGold = 0xFFFBBF24.toInt()

    fun setMode(mode: Mode) {
        when (mode) {
            Mode.IDLE -> {
                targetLevel = 0.2f
                targetColorMix = 0.15f
            }
            Mode.LISTENING -> {
                targetLevel = 0.55f
                targetColorMix = 0.92f
            }
            Mode.THINKING -> {
                targetLevel = 0.65f
                targetColorMix = 0.78f
            }
            Mode.SPEAKING -> {
                targetLevel = 0.85f
                targetColorMix = 0.12f
            }
        }
        invalidate()
    }

    fun setAudioLevel(level: Float) {
        targetLevel = level.coerceIn(0.18f, 1.0f)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnim()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    private fun startAnim() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, (Math.PI * 200).toFloat()).apply {
            duration = 60_000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val raw = anim.animatedValue as Float
                phase = raw
                currentLevel += (targetLevel - currentLevel) * 0.12f
                colorMix += (targetColorMix - colorMix) * 0.08f
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val padX = w * 0.08f
        val padY = h * 0.18f
        val usableW = w - padX * 2f
        val usableH = h - padY * 2f
        val dx = usableW / (cols - 1).coerceAtLeast(1)
        val dy = usableH / (rows - 1).coerceAtLeast(1)
        val baseRadius = (minOf(dx, dy) * 0.34f).coerceIn(2.0f, 5.5f)
        val midRow = (rows - 1) / 2f
        val midCol = (cols - 1) / 2f

        for (c in 0 until cols) {
            val colNorm = 1f - (abs(c - midCol) / midCol.coerceAtLeast(1f))
            val env = 0.25f + 0.75f * (colNorm * colNorm)
            val w1 = (sin(phase * 1.45f + c * 0.58f) + 1f) * 0.5f
            val w2 = (sin(phase * 2.15f - c * 0.34f) + 1f) * 0.5f
            val amp = ((w1 * 0.62f + w2 * 0.38f) * currentLevel * env).coerceIn(0.08f, 1f)
            val activeRows = amp * midRow

            val warmCol = argb.evaluate(c / (cols - 1f), colorAmber, colorGold) as Int
            val coolCol = argb.evaluate(c / (cols - 1f), colorCyan, colorTeal) as Int
            val dotColor = argb.evaluate(colorMix, coolCol, warmCol) as Int

            for (r in 0 until rows) {
                val dist = abs(r - midRow)
                val lit = (1f - (dist / (activeRows + 0.65f))).coerceIn(0f, 1f)
                val alpha = (34 + lit * 221).toInt().coerceIn(28, 255)
                paint.color = (dotColor and 0x00FFFFFF) or (alpha shl 24)
                val cx = padX + c * dx
                val cy = padY + r * dy
                val rad = baseRadius * (0.68f + lit * 0.42f)
                canvas.drawCircle(cx, cy, rad, paint)
            }
        }
    }
}
