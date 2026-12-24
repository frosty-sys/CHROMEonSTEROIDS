package com.frostysys.ui.tv.ultralite

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.Choreographer
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import com.frostysys.ui.tv.TvPerformanceMode
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Zero-dependency Choreographer damped-spring & ViewPropertyAnimator engine for Ultra-Lite Mode.
 *
 * Respects [TvPerformanceMode]:
 * - If animations are disabled (Performance Mode ON or Ultra Animations OFF): snaps instantly.
 * - If Ultra Optimized Animations ON: 0.55x duration, 0.95f damping ratio.
 * - Otherwise (full Ultra-Lite motion parity): crisp M3 Expressive springs & crossfades.
 */
object UltraMotionEngine {
    private val expressDecel = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val standardDecel = DecelerateInterpolator(1.6f)
    private val activeSprings = WeakHashMap<View, SpringRunner>()
    private val activePulses = WeakHashMap<View, ObjectAnimator>()

    val effectiveAnimationsEnabled: Boolean
        get() = TvPerformanceMode.isUltraXmlAnimationsEnabled ||
            TvPerformanceMode.isUltraAnimationsEnabled

    private fun scaleDuration(baseMs: Long): Long {
        if (!effectiveAnimationsEnabled) return 0L
        return if (TvPerformanceMode.useUltraOptimizedAnimations) {
            (baseMs * 0.55f).toLong().coerceAtLeast(45L)
        } else {
            baseMs
        }
    }

    private fun dampingRatio(base: Float): Float =
        if (TvPerformanceMode.useUltraOptimizedAnimations) 0.95f else base

    fun animateFocusScale(
        view: View,
        focused: Boolean,
        targetScale: Float = 1.08f,
        stiffness: Float = 420f,
        damping: Float = 0.72f
    ) {
        val target = if (focused) targetScale else 1f
        val targetZ = if (focused) 12f else 0f
        view.translationZ = targetZ

        activeSprings.remove(view)?.cancel()
        if (!effectiveAnimationsEnabled) {
            view.scaleX = target
            view.scaleY = target
            return
        }

        val runner = SpringRunner(
            view = view,
            target = target,
            stiffness = if (TvPerformanceMode.useUltraOptimizedAnimations) stiffness * 1.4f else stiffness,
            dampingRatio = dampingRatio(damping)
        )
        activeSprings[view] = runner
        runner.start()
    }

    fun startMoveModePulse(view: View) {
        stopMoveModePulse(view)
        if (!effectiveAnimationsEnabled) {
            view.scaleX = 1.12f
            view.scaleY = 1.12f
            return
        }
        val anim = ObjectAnimator.ofFloat(view, View.SCALE_X, 1.08f, 1.15f).apply {
            duration = scaleDuration(420L)
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = standardDecel
            addUpdateListener {
                val s = it.animatedValue as Float
                view.scaleY = s
            }
        }
        activePulses[view] = anim
        anim.start()
    }

    fun stopMoveModePulse(view: View) {
        activePulses.remove(view)?.cancel()
    }

    fun animateTabEnter(view: View, direction: Int) {
        view.animate().cancel()
        val dur = scaleDuration(220L)
        if (dur == 0L) {
            view.alpha = 1f
            view.translationX = 0f
            return
        }
        val slide = (direction * 28f * view.resources.displayMetrics.density)
        view.alpha = 0f
        view.translationX = slide
        view.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(dur)
            .setInterpolator(expressDecel)
            .start()
    }

    fun crossfadeBackdrop(
        incoming: View,
        outgoing: View,
        isSlideshow: Boolean,
        overlaysToKeepOnTop: List<View> = emptyList(),
        onEnd: (() -> Unit)? = null
    ) {
        incoming.animate().cancel()
        outgoing.animate().cancel()
        val dur = scaleDuration(if (isSlideshow) 550L else 420L)
        if (dur == 0L) {
            incoming.alpha = 1f
            incoming.visibility = View.VISIBLE
            incoming.bringToFront()
            overlaysToKeepOnTop.forEach { it.bringToFront() }
            outgoing.alpha = 0f
            outgoing.visibility = View.GONE
            onEnd?.invoke()
            return
        }
        incoming.alpha = 0f
        incoming.visibility = View.VISIBLE
        incoming.bringToFront()
        overlaysToKeepOnTop.forEach { it.bringToFront() }
        incoming.animate()
            .alpha(1f)
            .setDuration(dur)
            .setInterpolator(expressDecel)
            .withEndAction {
                outgoing.alpha = 0f
                outgoing.visibility = View.GONE
                onEnd?.invoke()
            }
            .start()
    }

    fun animateDrawerIn(panel: View, fromLeft: Boolean) {
        panel.animate().cancel()
        val dur = scaleDuration(280L)
        val offset = (if (fromLeft) -480f else 480f) * panel.resources.displayMetrics.density
        if (dur == 0L) {
            panel.translationX = 0f
            panel.alpha = 1f
            return
        }
        panel.translationX = offset
        panel.alpha = 0.85f
        panel.animate()
            .translationX(0f)
            .alpha(1f)
            .setDuration(dur)
            .setInterpolator(expressDecel)
            .start()
    }

    fun animateDrawerOut(panel: View, toLeft: Boolean, onEnd: () -> Unit) {
        panel.animate().cancel()
        val dur = scaleDuration(210L)
        val offset = (if (toLeft) -480f else 480f) * panel.resources.displayMetrics.density
        if (dur == 0L) {
            onEnd()
            return
        }
        panel.animate()
            .translationX(offset)
            .alpha(0f)
            .setDuration(dur)
            .setInterpolator(expressDecel)
            .withEndAction(onEnd)
            .start()
    }

    fun animateModalPopIn(panel: View) {
        panel.animate().cancel()
        val dur = scaleDuration(210L)
        if (dur == 0L) {
            panel.scaleX = 1f
            panel.scaleY = 1f
            panel.alpha = 1f
            return
        }
        panel.scaleX = 0.94f
        panel.scaleY = 0.94f
        panel.alpha = 0f
        panel.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(dur)
            .setInterpolator(expressDecel)
            .start()
    }

    fun animateBottomPadding(view: View, targetBottomPx: Int) {
        val startBottom = view.paddingBottom
        if (startBottom == targetBottomPx) return
        val dur = scaleDuration(260L)
        if (dur == 0L) {
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, targetBottomPx)
            return
        }
        ValueAnimator.ofInt(startBottom, targetBottomPx).apply {
            duration = dur
            interpolator = expressDecel
            addUpdateListener { va ->
                val cur = va.animatedValue as Int
                view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, cur)
            }
            start()
        }
    }

    private class SpringRunner(
        private val view: View,
        private val target: Float,
        private val stiffness: Float,
        private val dampingRatio: Float
    ) : Choreographer.FrameCallback {
        private var current = view.scaleX
        private var velocity = 0f
        private var lastTimeNs = 0L
        private var cancelled = false

        fun start() {
            Choreographer.getInstance().postFrameCallback(this)
        }

        fun cancel() {
            cancelled = true
            Choreographer.getInstance().removeFrameCallback(this)
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (cancelled || !view.isAttachedToWindow) return
            if (lastTimeNs == 0L) {
                lastTimeNs = frameTimeNanos
                Choreographer.getInstance().postFrameCallback(this)
                return
            }
            val dt = ((frameTimeNanos - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
            lastTimeNs = frameTimeNanos

            val c = 2f * dampingRatio * sqrt(stiffness)
            val force = -stiffness * (current - target) - c * velocity
            velocity += force * dt
            current += velocity * dt

            if (abs(current - target) < 0.0015f && abs(velocity) < 0.005f) {
                view.scaleX = target
                view.scaleY = target
                activeSprings.remove(view)
                return
            }
            view.scaleX = current
            view.scaleY = current
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
}
