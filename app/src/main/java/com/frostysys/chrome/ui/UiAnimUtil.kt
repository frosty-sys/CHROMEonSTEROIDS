package com.frostysys.chrome.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.frostysys.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

object UiAnimUtil {

    /** Apply edge-to-edge system bar padding safely on API 23–36+. */
    fun applySystemBarInsets(view: View, top: Boolean = true, bottom: Boolean = true) {
        val baseL = view.paddingLeft
        val baseT = view.paddingTop
        val baseR = view.paddingRight
        val baseB = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(
                baseL + sys.left,
                baseT + if (top) sys.top else 0,
                baseR + sys.right,
                baseB + if (bottom) sys.bottom else 0
            )
            insets
        }
    }

    /**
     * Expands a BottomSheetDialog immediately and prevents nested ScrollView upward drags from
     * collapsing/dismissing the sheet instead of scrolling its list.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun configureExpandableBottomSheet(dialog: BottomSheetDialog, scrollView: View? = null) {
        fun expandNow() {
            dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)?.let { sheet ->
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
                behavior.isHideable = true
            }
        }
        dialog.setOnShowListener { expandNow() }
        if (scrollView != null) {
            ViewCompat.setNestedScrollingEnabled(scrollView, false)
            var downY = 0f
            scrollView.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downY = ev.rawY
                        if (v.canScrollVertically(1) || v.canScrollVertically(-1)) {
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = ev.rawY - downY
                        val pullingDownAtTop = dy > 10f && !v.canScrollVertically(-1)
                        val canScroll = v.canScrollVertically(1) || v.canScrollVertically(-1)
                        v.parent?.requestDisallowInterceptTouchEvent(canScroll && !pullingDownAtTop)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
        }
    }

    @Suppress("DEPRECATION")
    fun startSlideActivity(activity: Activity, intent: Intent) {
        activity.startActivity(intent)
        activity.overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    @Suppress("DEPRECATION")
    fun finishWithSlide(activity: Activity) {
        activity.finish()
        activity.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }

    fun animateOverlayEnter(view: View) {
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.scaleX = 0.94f
        view.scaleY = 0.94f
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(200L)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()
    }

    fun animateOverlayExit(view: View, onEnd: (() -> Unit)? = null) {
        view.animate()
            .alpha(0f)
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(160L)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                view.visibility = View.GONE
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
                onEnd?.invoke()
            }
            .start()
    }

    fun animateFadeIn(view: View, durationMs: Long = 180L) {
        view.visibility = View.VISIBLE
        view.alpha = 0f
        view.animate().alpha(1f).setDuration(durationMs).setInterpolator(DecelerateInterpolator()).start()
    }

    fun animateFadeOut(view: View, durationMs: Long = 140L) {
        view.animate().alpha(0f).setDuration(durationMs).withEndAction {
            view.visibility = View.GONE
            view.alpha = 1f
        }.start()
    }

    fun startShimmerPulse(view: View): ObjectAnimator {
        return ObjectAnimator.ofFloat(view, View.ALPHA, 0.45f, 1.0f).apply {
            duration = 650L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    fun dp(view: View, dp: Int): Int = dp(view.context, dp)

    fun dp(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()
}
