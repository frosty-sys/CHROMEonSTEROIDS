package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import com.frostysys.R
import com.frostysys.ui.tv.TvAppIconShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure Android View container that clips its child ImageView to any of the 19 [TvAppIconShape]
 * silhouettes with smooth rounded polygon/scallop vertices, safe stroke inset (no edge clipping),
 * and Material 3 Expressive focus / golden Move Mode ring.
 */
class UltraShapedAppIconView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var iconShape: TvAppIconShape = TvAppIconShape.CIRCLE
    private var ringColor: Int = Color.argb(18, 255, 255, 255)
    private var focusedRing: Boolean = false
    private var moveModeRing: Boolean = false
    private var fillColor: Int = context.ultraColor(R.color.ultra_surface_container)

    private val clipPath = Path()
    private val rectF = RectF()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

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
            moveMode -> ultraColor(R.color.ultra_amber)
            focused -> ultraColor(R.color.ultra_white)
            else -> Color.argb(18, 255, 255, 255)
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
        val dp = resources.displayMetrics.density
        // Reserve room for max stroke (3dp move-mode ring -> 1.5dp outside path) + anti-aliasing margin.
        val inset = 3.5f * dp
        val left = inset
        val top = inset
        val right = w - inset
        val bottom = h - inset
        if (right <= left || bottom <= top) return
        val rw = right - left
        val rh = bottom - top
        rectF.set(left, top, right, bottom)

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
            TvAppIconShape.HEXAGON -> addRoundedPolygon(left, top, rw, rh, 6, -90f, cornerFrac = 0.22f)
            TvAppIconShape.OCTAGON -> addRoundedPolygon(left, top, rw, rh, 8, 22.5f, cornerFrac = 0.20f)
            TvAppIconShape.DIAMOND -> addRoundedPolygon(left, top, rw, rh, 4, 0f, cornerFrac = 0.24f)
            TvAppIconShape.PENTAGON -> addRoundedPolygon(left, top, rw, rh, 5, -90f, cornerFrac = 0.22f)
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
            TvAppIconShape.CLOVER -> addRoundedStarScallop(left, top, rw, rh, 4, 0.78f, cornerFrac = 0.42f)
            TvAppIconShape.FLOWER -> addRoundedStarScallop(left, top, rw, rh, 6, 0.80f, cornerFrac = 0.42f)
            TvAppIconShape.STARBURST -> addRoundedStarScallop(left, top, rw, rh, 8, 0.82f, cornerFrac = 0.38f)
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
            TvAppIconShape.SCALLOPED_BADGE -> addRoundedStarScallop(left, top, rw, rh, 12, 0.88f, cornerFrac = 0.40f)
        }
    }

    private fun addRoundedPolygon(
        left: Float,
        top: Float,
        rw: Float,
        rh: Float,
        sides: Int,
        rotDeg: Float,
        cornerFrac: Float
    ) {
        val cx = left + rw / 2f
        val cy = top + rh / 2f
        val r = min(rw, rh) / 2f * 0.98f
        val startRad = rotDeg * (PI.toFloat() / 180f)
        val pts = Array(sides) { i ->
            val angle = startRad + (2f * PI.toFloat() * i / sides)
            FloatArray(2).also {
                it[0] = cx + r * cos(angle)
                it[1] = cy + r * sin(angle)
            }
        }
        buildRoundedClosedPath(pts, cornerFrac)
    }

    private fun addRoundedStarScallop(
        left: Float,
        top: Float,
        rw: Float,
        rh: Float,
        lobes: Int,
        innerRatio: Float,
        cornerFrac: Float
    ) {
        val cx = left + rw / 2f
        val cy = top + rh / 2f
        val outerR = min(rw, rh) / 2f * 0.98f
        val innerR = outerR * innerRatio
        val total = lobes * 2
        val pts = Array(total) { i ->
            val r = if (i % 2 == 0) outerR else innerR
            val angle = (2f * PI.toFloat() * i / total) - (PI.toFloat() / 2f)
            FloatArray(2).also {
                it[0] = cx + r * cos(angle)
                it[1] = cy + r * sin(angle)
            }
        }
        buildRoundedClosedPath(pts, cornerFrac)
    }

    private fun buildRoundedClosedPath(pts: Array<FloatArray>, cornerFrac: Float) {
        val n = pts.size
        if (n < 3) return
        val frac = cornerFrac.coerceIn(0.05f, 0.48f)
        for (i in 0 until n) {
            val prev = pts[(i - 1 + n) % n]
            val cur = pts[i]
            val next = pts[(i + 1) % n]

            val dx1 = prev[0] - cur[0]
            val dy1 = prev[1] - cur[1]
            val len1 = hypot(dx1, dy1).coerceAtLeast(0.001f)
            val dx2 = next[0] - cur[0]
            val dy2 = next[1] - cur[1]
            val len2 = hypot(dx2, dy2).coerceAtLeast(0.001f)
            val d = min(len1, len2) * frac

            val pInX = cur[0] + (dx1 / len1) * d
            val pInY = cur[1] + (dy1 / len1) * d
            val pOutX = cur[0] + (dx2 / len2) * d
            val pOutY = cur[1] + (dy2 / len2) * d

            if (i == 0) {
                clipPath.moveTo(pInX, pInY)
            } else {
                clipPath.lineTo(pInX, pInY)
            }
            clipPath.quadTo(cur[0], cur[1], pOutX, pOutY)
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
            else -> 0.75f * dp
        }
        canvas.drawPath(clipPath, strokePaint)
    }
}
