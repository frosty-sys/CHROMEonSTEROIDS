package com.frostysys.ui.tv.ultralite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * 5-stop vertical gradient scrim matching the full Compose Home Launcher backdrop legibility curve.
 */
class UltraWallpaperScrimView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.DITHER_FLAG)
    private val colors = intArrayOf(
        Color.argb(122, 12, 14, 20), // Top bar protection
        Color.argb(26, 12, 14, 20),  // Upper open sky
        Color.argb(72, 12, 14, 20),  // Mid shelf blend
        Color.argb(184, 12, 14, 20), // Dock zone
        Color.argb(232, 12, 14, 20)  // Bottom edge
    )
    private val positions = floatArrayOf(0f, 0.24f, 0.56f, 0.78f, 1f)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h > 0) {
            paint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                colors, positions, Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width > 0 && height > 0) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
    }
}
