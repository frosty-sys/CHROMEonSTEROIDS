package com.frostysys.ui.tv

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.frostysys.RnaHomeInterceptorService

/**
 * Global reactive Performance & Ultra Performance state for RNA. TV.
 *
 * - [isEnabled] ("Performance"): Disables animations across the standard Material 3 UI.
 * - [isUltraMode] ("Ultra Performance"): Disabled by default and only configurable in Control Panel.
 *   Replaces heavy Material 3 Expressive surfaces/shadows/gradients with the dedicated pure-Foundation
 *   Ultra UI engine across Home, All Apps, Control Panel, Browser, RNA AI, File Explorer, Audio, and Video.
 * - [isUltraAnimationsEnabled] ("Ultra Settings → Optimized Animations"): Disabled by default.
 *   When enabled in Ultra Performance mode, activates GPU-only 90ms graphicsLayer scale/alpha transitions
 *   with zero measure/layout invalidation.
 */
object TvPerformanceMode {
    const val KEY_PERFORMANCE_MODE = "performance_mode_enabled"
    const val KEY_CONTROL_PERFORMANCE_MODE = "control_performance_mode"
    const val KEY_ULTRA_MODE = "ultra_lite_mode_enabled"
    const val KEY_ULTRA_ANIMATIONS = "ultra_lite_animations_enabled"
    const val KEY_ULTRA_SOLID_BACKDROP = "ultra_lite_solid_backdrop"
    const val KEY_ULTRA_LOW_MEM_BITMAPS = "ultra_lite_low_mem_bitmaps"
    const val KEY_ULTRA_XML_ANIMATIONS = "ultra_lite_xml_animations_enabled"
    const val KEY_ULTRA_USE_LITE_FILE_MANAGER = "ultra_lite_use_lite_file_manager"
    const val KEY_ULTRA_USE_LITE_AI_APP = "ultra_lite_use_lite_ai_app"

    var isEnabled by mutableStateOf(false)
    var isUltraMode by mutableStateOf(false)
    var isUltraAnimationsEnabled by mutableStateOf(false)
    var isUltraSolidBackdrop by mutableStateOf(false)
    var isUltraLowMemBitmaps by mutableStateOf(true)
    /** Optional custom XML animation toggle for the native View Ultra Lite UI (OFF by default). */
    var isUltraXmlAnimationsEnabled by mutableStateOf(false)
    /** Opt-in: use Ultra Lite File Manager instead of the full File Explorer (OFF by default). */
    var useUltraLiteFileManager by mutableStateOf(false)
    /** Opt-in: use Ultra Lite AI App instead of the full RNA. AI app (OFF by default). */
    var useUltraLiteAiApp by mutableStateOf(false)

    val animationsDisabled: Boolean
        get() = isEnabled || (isUltraMode && !isUltraAnimationsEnabled)

    val useUltraOptimizedAnimations: Boolean
        get() = isUltraMode && isUltraAnimationsEnabled

    fun syncFromPrefs(context: Context) {
        val prefs = context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        val perf = prefs.getBoolean(KEY_PERFORMANCE_MODE, false) ||
            prefs.getBoolean(KEY_CONTROL_PERFORMANCE_MODE, false)
        val ultra = prefs.getBoolean(KEY_ULTRA_MODE, false)
        isEnabled = perf
        isUltraMode = ultra
        isUltraAnimationsEnabled = prefs.getBoolean(KEY_ULTRA_ANIMATIONS, false)
        isUltraSolidBackdrop = prefs.getBoolean(KEY_ULTRA_SOLID_BACKDROP, false)
        isUltraLowMemBitmaps = prefs.getBoolean(KEY_ULTRA_LOW_MEM_BITMAPS, true)
        isUltraXmlAnimationsEnabled = prefs.getBoolean(KEY_ULTRA_XML_ANIMATIONS, false)
        useUltraLiteFileManager = prefs.getBoolean(KEY_ULTRA_USE_LITE_FILE_MANAGER, false)
        useUltraLiteAiApp = prefs.getBoolean(KEY_ULTRA_USE_LITE_AI_APP, false)
    }

    fun setPerformanceMode(context: Context, enabled: Boolean) {
        isEnabled = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_PERFORMANCE_MODE, enabled)
            .putBoolean(KEY_CONTROL_PERFORMANCE_MODE, enabled)
            .commit()
    }

    fun setUltraMode(context: Context, enabled: Boolean) {
        isUltraMode = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_ULTRA_MODE, enabled)
            .commit()
    }

    fun setUltraAnimationsEnabled(context: Context, enabled: Boolean) {
        isUltraAnimationsEnabled = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_ULTRA_ANIMATIONS, enabled)
            .commit()
    }

    fun setUltraSolidBackdrop(context: Context, enabled: Boolean) {
        isUltraSolidBackdrop = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_ULTRA_SOLID_BACKDROP, enabled)
            .commit()
    }

    fun setUltraXmlAnimationsEnabled(context: Context, enabled: Boolean) {
        isUltraXmlAnimationsEnabled = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_ULTRA_XML_ANIMATIONS, enabled)
            .commit()
    }

    fun setUltraLowMemBitmaps(context: Context, enabled: Boolean) {
        isUltraLowMemBitmaps = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_ULTRA_LOW_MEM_BITMAPS, enabled)
            .commit()
    }

    fun setUltraUseLiteFileManager(context: Context, enabled: Boolean) {
        useUltraLiteFileManager = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_ULTRA_USE_LITE_FILE_MANAGER, enabled)
            .commit()
    }

    fun setUltraUseLiteAiApp(context: Context, enabled: Boolean) {
        useUltraLiteAiApp = enabled
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putBoolean(KEY_ULTRA_USE_LITE_AI_APP, enabled)
            .commit()
    }

    fun <T> animSpec(normal: AnimationSpec<T>): AnimationSpec<T> =
        when {
            animationsDisabled -> snap()
            useUltraOptimizedAnimations -> tween(durationMillis = 90, easing = FastOutSlowInEasing)
            else -> normal
        }

    fun duration(normalMs: Int): Int =
        when {
            animationsDisabled -> 0
            useUltraOptimizedAnimations -> normalMs.coerceAtMost(90)
            else -> normalMs
        }
}

/**
 * Ultra-optimized GPU-only focus scale modifier.
 * - When Ultra Optimized Animations are OFF (default), returns [this] immediately with zero allocation.
 * - When enabled, uses a 90ms `graphicsLayer` scale transform (render-thread only, zero layout pass).
 */
@Composable
fun Modifier.ultraGpuFocusScale(
    focused: Boolean,
    targetScale: Float = 1.035f
): Modifier {
    if (!TvPerformanceMode.useUltraOptimizedAnimations) return this
    val scale by animateFloatAsState(
        targetValue = if (focused) targetScale else 1f,
        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
        label = "UltraGpuFocusScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Performance-aware float animation. When animations are disabled,
 * returns [targetValue] immediately without spawning an animation coroutine or Choreographer frame.
 */
@Composable
fun animateFloatPerf(
    targetValue: Float,
    animationSpec: AnimationSpec<Float> = spring(),
    label: String = "FloatPerf"
): State<Float> {
    if (TvPerformanceMode.animationsDisabled) {
        return rememberUpdatedState(targetValue)
    }
    val effectiveSpec = if (TvPerformanceMode.useUltraOptimizedAnimations) {
        tween(durationMillis = 90, easing = FastOutSlowInEasing)
    } else {
        animationSpec
    }
    return animateFloatAsState(
        targetValue = targetValue,
        animationSpec = effectiveSpec,
        label = label
    )
}

/**
 * Performance-aware Dp animation.
 */
@Composable
fun animateDpPerf(
    targetValue: Dp,
    animationSpec: AnimationSpec<Dp> = spring(),
    label: String = "DpPerf"
): State<Dp> {
    if (TvPerformanceMode.animationsDisabled || TvPerformanceMode.useUltraOptimizedAnimations) {
        return rememberUpdatedState(targetValue)
    }
    return animateDpAsState(
        targetValue = targetValue,
        animationSpec = animationSpec,
        label = label
    )
}

/**
 * Performance-aware Color animation.
 */
@Composable
fun animateColorPerf(
    targetValue: Color,
    animationSpec: AnimationSpec<Color> = spring(),
    label: String = "ColorPerf"
): State<Color> {
    if (TvPerformanceMode.animationsDisabled || TvPerformanceMode.useUltraOptimizedAnimations) {
        return rememberUpdatedState(targetValue)
    }
    return animateColorAsState(
        targetValue = targetValue,
        animationSpec = animationSpec,
        label = label
    )
}

/**
 * Performance-aware AnimatedVisibility:
 * - Zero overhead when animations are disabled.
 * - GPU-only 90ms fade when Ultra Optimized Animations are enabled.
 */
@Composable
fun PerfAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn(),
    exit: ExitTransition = fadeOut(),
    content: @Composable () -> Unit
) {
    if (TvPerformanceMode.animationsDisabled) {
        if (visible) {
            if (modifier === Modifier) {
                content()
            } else {
                androidx.compose.foundation.layout.Box(modifier = modifier) {
                    content()
                }
            }
        }
    } else if (TvPerformanceMode.useUltraOptimizedAnimations) {
        AnimatedVisibility(
            visible = visible,
            modifier = modifier,
            enter = fadeIn(tween(90, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(90, easing = FastOutSlowInEasing))
        ) {
            content()
        }
    } else {
        AnimatedVisibility(
            visible = visible,
            modifier = modifier,
            enter = enter,
            exit = exit
        ) {
            content()
        }
    }
}

/**
 * Performance-aware AnimatedContent:
 * - Instant swap when animations are disabled.
 * - GPU-only 90ms crossfade when Ultra Optimized Animations are enabled.
 */
@Composable
fun <S> PerfAnimatedContent(
    targetState: S,
    modifier: Modifier = Modifier,
    transitionSpec: AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        fadeIn() togetherWith fadeOut()
    },
    label: String = "PerfAnimatedContent",
    content: @Composable (targetState: S) -> Unit
) {
    if (TvPerformanceMode.animationsDisabled) {
        if (modifier === Modifier) {
            content(targetState)
        } else {
            androidx.compose.foundation.layout.Box(modifier = modifier) {
                content(targetState)
            }
        }
    } else if (TvPerformanceMode.useUltraOptimizedAnimations) {
        AnimatedContent(
            targetState = targetState,
            modifier = modifier,
            transitionSpec = {
                fadeIn(tween(90, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(90, easing = FastOutSlowInEasing))
            },
            label = label
        ) { state ->
            content(state)
        }
    } else {
        AnimatedContent(
            targetState = targetState,
            modifier = modifier,
            transitionSpec = transitionSpec,
            label = label
        ) { state ->
            content(state)
        }
    }
}
