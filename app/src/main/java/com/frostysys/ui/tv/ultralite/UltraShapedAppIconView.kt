package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import com.frostysys.ui.tv.TvAppIconShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure Android View container that clips its child ImageView to any of the 19 [TvAppIconShape]
 * silhouettes and paints a crisp Material 3 Expressive focus ring & subtle surface fill.
 * Zero Jetpack Compose imports.
 */
class UltraShapedAppIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var iconShape: TvAppIconShape = TvAppIconShape.CIRCLE
    private var ringColor: Int = Color.argb(56, 255, 255, 255)
    private var focusedRing: Boolean = false
    private var moveModeRing: Boolean = false
    private var fillColor: Int = Color.parseColor("#1E202B")

    private val clipPath = Path()
    private val rectF = RectF()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    init {
        setWillNotDraw(false)
        clipChildren = true
        clipToPadding = true
    }

    fun setShape(shape: TvAppIconShape) {
        if (iconShape != shape) {
            iconShape = shape
            rebuildPath(width, height)
            invalidate()
        }
    }

    fun setTileFillColor(color: Int) {
        if (fillColor != color) {
            fillColor = color
            invalidate()
        }
    }

    fun setFocusVisual(focused: Boolean, moveMode: Boolean = false) {
        focusedRing = focused
        moveModeRing = moveMode
        ringColor = when {
            moveMode -> Color.parseColor("#BAC3FF")
            focused -> Color.WHITE
            else -> Color.argb(56, 255, 255, 255)
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildPath(w, h)
    }

    private fun rebuildPath(w: Int, h: Int) {
        clipPath.reset()
        if (w <= 0 || h <= 0) return
        val inset = 2f * resources.displayMetrics.density
        val left = inset
        val top = inset
        val right = w - inset
        val bottom = h - inset
        val rw = right - left
        val rh = bottom - top
        rectF.set(left, top, right, bottom)
        val dp = resources.displayMetrics.density

        when (iconShape) {
            TvAppIconShape.CIRCLE -> {
                clipPath.addOval(rectF, Path.Direction.CW)
            }
            TvAppIconShape.RECTANGLE -> {
                clipPath.addRoundRect(rectF, 14f * dp, 14f * dp, Path.Direction.CW)
            }
            TvAppIconShape.LEAF -> {
                val big = min(rw, rh) * 0.42f
                val sm = 6f * dp
                clipPath.addRoundRect(
                    rectF,
                    floatArrayOf(big, big, sm, sm, big, big, sm, sm),
                    Path.Direction.CW
                )
            }
            TvAppIconShape.SQUARE -> {
                clipPath.addRoundRect(rectF, 4f * dp, 4f * dp, Path.Direction.CW)
            }
            TvAppIconShape.SQUIRCLE -> {
                val r = min(rw, rh) * 0.34f
                clipPath.addRoundRect(rectF, r, r, Path.Direction.CW)
            }
            TvAppIconShape.ROUNDED_SQUARE -> {
                clipPath.addRoundRect(rectF, 18f * dp, 18f * dp, Path.Direction.CW)
            }
            TvAppIconShape.HEXAGON -> addPolygon(left, top, rw, rh, 6, -90f)
            TvAppIconShape.OCTAGON -> addPolygon(left, top, rw, rh, 8, 22.5f)
            TvAppIconShape.DIAMOND -> addPolygon(left, top, rw, rh, 4, 0f)
            TvAppIconShape.PENTAGON -> addPolygon(left, top, rw, rh, 5, -90f)
            TvAppIconShape.SHIELD -> {
                clipPath.moveTo(left + rw * 0.5f, top + rh * 0.03f)
                clipPath.lineTo(left + rw * 0.93f, top + rh * 0.18f)
                clipPath.lineTo(left + rw * 0.88f, top + rh * 0.60f)
                clipPath.quadTo(left + rw * 0.78f, top + rh * 0.86f, left + rw * 0.5f, top + rh * 0.97f)
                clipPath.quadTo(left + rw * 0.22f, top + rh * 0.86f, left + rw * 0.12f, top + rh * 0.60f)
                clipPath.lineTo(left + rw * 0.07f, top + rh * 0.18f)
                clipPath.close()
            }
            TvAppIconShape.TEARDROP -> {
                val big = min(rw, rh) * 0.50f
                val sm = min(rw, rh) * 0.12f
                clipPath.addRoundRect(
                    rectF,
                    floatArrayOf(big, big, big, big, sm, sm, big, big),
                    Path.Direction.CW
                )
            }
            TvAppIconShape.PEBBLE -> {
                val m = min(rw, rh)
                clipPath.addRoundRect(
                    rectF,
                    floatArrayOf(
                        m * 0.44f, m * 0.44f,
                        m * 0.32f, m * 0.32f,
                        m * 0.46f, m * 0.46f,
                        m * 0.28f, m * 0.28f
                    ),
                    Path.Direction.CW
                )
            }
            TvAppIconShape.CLOVER -> addStarScallop(left, top, rw, rh, 4, 0.78f)
            TvAppIconShape.FLOWER -> addStarScallop(left, top, rw, rh, 6, 0.80f)
            TvAppIconShape.STARBURST -> addStarScallop(left, top, rw, rh, 8, 0.82f)
            TvAppIconShape.CAPSULE -> {
                val r = min(rw, rh) * 0.5f
                clipPath.addRoundRect(rectF, r, r, Path.Direction.CW)
            }
            TvAppIconShape.CUT_CORNER -> {
                val c = min(rw, rh) * 0.24f
                clipPath.moveTo(left + c, top)
                clipPath.lineTo(right - c, top)
                clipPath.lineTo(right, top + c)
                clipPath.lineTo(right, bottom - c)
                clipPath.lineTo(right - c, bottom)
                clipPath.lineTo(left + c, bottom)
                clipPath.lineTo(left, bottom - c)
                clipPath.lineTo(left, top + c)
                clipPath.close()
            }
            TvAppIconShape.SCALLOPED_BADGE -> addStarScallop(left, top, rw, rh, 12, 0.88f)
        }
    }

    private fun addPolygon(left: Float, top: Float, rw: Float, rh: Float, sides: Int, rotDeg: Float) {
        val cx = left + rw / 2f
        val cy = top + rh / 2f
        val r = min(rw, rh) / 2f * 0.98f
        val startRad = rotDeg * (PI.toFloat() / 180f)
        for (i in 0 until sides) {
            val angle = startRad + (2f * PI.toFloat() * i / sides)
            val x = cx + r * cos(angle)
            val y = cy + r * sin(angle)
            if (i == 0) clipPath.moveTo(x, y) else clipPath.lineTo(x, y)
        }
        clipPath.close()
    }

    private fun addStarScallop(left: Float, top: Float, rw: Float, rh: Float, lobes: Int, innerRatio: Float) {
        val cx = left + rw / 2f
        val cy = top + rh / 2f
        val outerR = min(rw, rh) / 2f * 0.98f
        val innerR = outerR * innerRatio
        val total = lobes * 2
        for (i in 0 until total) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = (2f * PI.toFloat() * i / total) - (PI.toFloat() / 2f)
            val x = cx + r * cos(angle)
            val y = cy + r * sin(angle)
            if (i == 0) clipPath.moveTo(x, y) else clipPath.lineTo(x, y)
        }
        clipPath.close()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (clipPath.isEmpty) {
            super.dispatchDraw(canvas)
            return
        }
        fillPaint.color = fillColor
        canvas.drawPath(clipPath, fillPaint)

        val save = canvas.save()
        canvas.clipPath(clipPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)

        val dp = resources.displayMetrics.density
        strokePaint.color = ringColor
        strokePaint.strokeWidth = when {
            moveModeRing -> 3f * dp
            focusedRing -> 2.5f * dp
            else -> 1f * dp
        }
        canvas.drawPath(clipPath, strokePaint)
    }
}
