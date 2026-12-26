package com.frostysys.chrome.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.frostysys.R

/**
 * Lightweight Chrome-style circular download progress ring drawn around the Pause / Continue icon.
 */
class DownloadProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    var indeterminate: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var isPausedState: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val strokeWidthPx = resources.displayMetrics.density * 3.2f
    private val rect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.chrome_surface_pill)
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        color = ContextCompat.getColor(context, R.color.chrome_divider)
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.chrome_green)
    }
    private var spinAngle = -90f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = (minOf(width, height) / 2f) - strokeWidthPx / 2f - 1f
        if (r <= 0f) return

        canvas.drawCircle(cx, cy, r - strokeWidthPx / 2f, bgPaint)
        rect.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        arcPaint.color = ContextCompat.getColor(
            context,
            if (isPausedState) R.color.chrome_text_secondary else R.color.chrome_green
        )
        if (indeterminate && !isPausedState) {
            canvas.drawArc(rect, spinAngle, 100f, false, arcPaint)
            spinAngle = (spinAngle + 6f) % 360f
            postInvalidateOnAnimation()
        } else if (progress > 0f) {
            canvas.drawArc(rect, -90f, progress * 360f, false, arcPaint)
        }
    }
}
