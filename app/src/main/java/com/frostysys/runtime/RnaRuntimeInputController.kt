package com.frostysys.runtime

import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import com.frostysys.WebContainerActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Low-allocation native Kotlin D-Pad, Virtual Cursor, Scroll, and Passthrough input engine.
 *
 * - Zero idle coroutines/loops: movement runs ONLY while a direction key is held and cancels on release.
 * - Smooth acceleration curve on hold, instant stop on key-up, edge auto-scroll, genuine hover & click MotionEvents.
 * - `MODE_PASSTHROUGH` passes raw key events directly to WebView (ideal for Xbox Cloud Gaming & EmulatorJS).
 * - Strict Back stack: close Quick-Menu -> blur active IME/input -> navigate WebView back -> exit app.
 */
class RnaRuntimeInputController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val webViewProvider: () -> WebView?,
    private val topBarHeightProvider: () -> Int,
    private val isBrowserModeProvider: () -> Boolean,
    private val mouseSpeedProvider: () -> Float,
    private val screenSizeProvider: () -> Pair<Float, Float>,
    private val getInputMode: () -> Int,
    private val setInputMode: (Int) -> Unit,
    private val getCursorPos: () -> Pair<Float, Float>,
    private val setCursorPos: (Float, Float) -> Unit,
    private val setCursorPressed: (Boolean) -> Unit,
    private val setActiveDirection: (Int) -> Unit,
    private val getActiveDirection: () -> Int,
    private val onModeBannerRequested: () -> Unit,
    private val onToggleQuickMenu: () -> Unit,
    private val onExitRequested: () -> Unit,
    private val decorViewDispatch: (MotionEvent) -> Boolean,
    private val customKeyMappingsProvider: () -> Map<Int, String> = { emptyMap() }
) {
    private var movementJob: Job? = null
    private var holdOkJob: Job? = null
    private var isOkDown = false
    private var okDownTimeMs = 0L
    private var isLongPressTriggered = false
    private var holdBackJob: Job? = null
    private var isBackDown = false
    private var isBackLongPressTriggered = false
    private var lastHoverDispatchMs = 0L

    private fun isOkKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A

    private fun ensureWebViewFocus(): WebView? {
        val wv = webViewProvider() ?: return null
        if (!wv.isFocusable) wv.isFocusable = true
        if (!wv.isFocusableInTouchMode) wv.isFocusableInTouchMode = true
        if (!wv.hasFocus()) wv.requestFocus()
        return wv
    }

    private fun startOkHoldTimer(event: KeyEvent?, holdMs: Long = OK_LONG_PRESS_MS) {
        if (!isOkDown) {
            isOkDown = true
            isLongPressTriggered = false
            okDownTimeMs = event?.eventTime ?: SystemClock.uptimeMillis()
            holdOkJob?.cancel()
            holdOkJob = scope.launch {
                delay(holdMs)
                if (isOkDown && !isLongPressTriggered) {
                    isLongPressTriggered = true
                    cycleInputMode()
                }
            }
        } else if (!isLongPressTriggered && event != null && okDownTimeMs > 0L) {
            // Fallback for remotes that deliver repeated ACTION_DOWN events
            if (event.eventTime - okDownTimeMs >= holdMs) {
                isLongPressTriggered = true
                holdOkJob?.cancel()
                holdOkJob = null
                cycleInputMode()
            }
        }
    }

    fun cancelAllJobs() {
        movementJob?.cancel()
        movementJob = null
        holdOkJob?.cancel()
        holdOkJob = null
        holdBackJob?.cancel()
        holdBackJob = null
        setActiveDirection(0)
        isOkDown = false
        okDownTimeMs = 0L
        isLongPressTriggered = false
        isBackDown = false
        isBackLongPressTriggered = false
    }

    fun handleKeyDown(keyCode: Int, event: KeyEvent?, quickMenuOpen: Boolean): Boolean {
        if (!quickMenuOpen && event?.repeatCount == 0) {
            val mappedAction = customKeyMappingsProvider()[keyCode]
            if (!mappedAction.isNullOrBlank()) {
                when (mappedAction) {
                    "MODE:DPAD" -> { setInputMode(WebContainerActivity.MODE_DPAD); onModeBannerRequested(); return true }
                    "MODE:CURSOR" -> { setInputMode(WebContainerActivity.MODE_MOUSE); onModeBannerRequested(); return true }
                    "MODE:PASSTHROUGH" -> { setInputMode(WebContainerActivity.MODE_PASSTHROUGH); onModeBannerRequested(); return true }
                    else -> {
                        webViewProvider()?.evaluateJavascript(RnaAppProfilesStore.dispatchWebKeyJs(mappedAction), null)
                        return true
                    }
                }
            }
        }

        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (event?.repeatCount == 0) {
                cancelAllJobs()
                onToggleQuickMenu()
            }
            return true
        }

        if (quickMenuOpen) {
            return false // Let Compose handle Quick-Menu D-Pad navigation
        }

        val mode = getInputMode()

        // Passthrough mode routes gameplay/app keys straight to WebView (except Menu, long-press Back, and hold OK to exit)
        if (mode == WebContainerActivity.MODE_PASSTHROUGH) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                startBackLongPressTimer()
                return true
            }
            if (isOkKey(keyCode)) {
                startOkHoldTimer(event, OK_LONG_PRESS_MS)
                return true
            }
            val wv = ensureWebViewFocus()
            return if (event != null) dispatchRawKeyToWebView(wv, event) else false
        }

        when {
            keyCode == KeyEvent.KEYCODE_BACK -> {
                startBackLongPressTimer()
                return true
            }

            isOkKey(keyCode) -> {
                startOkHoldTimer(event, OK_LONG_PRESS_MS)
                return true
            }

            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (mode == WebContainerActivity.MODE_DPAD) {
                    val repeat = event?.repeatCount ?: 0
                    if (repeat == 0 || repeat % 2 == 0) {
                        val wv = webViewProvider()
                        if (wv != null && !wv.hasFocus()) {
                            wv.requestFocus()
                        }
                        val dir = when (keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> "UP"
                            KeyEvent.KEYCODE_DPAD_DOWN -> "DOWN"
                            KeyEvent.KEYCODE_DPAD_LEFT -> "LEFT"
                            else -> "RIGHT"
                        }
                        RnaWebViewDpadHelper.moveDirection(wv, dir)
                    }
                    return true
                }
                if (getActiveDirection() != keyCode) {
                    setActiveDirection(keyCode)
                    startContinuousMovement(keyCode)
                }
                return true
            }
        }
        return false
    }

    fun handleKeyUp(keyCode: Int, quickMenuOpen: Boolean, event: KeyEvent? = null): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            return true
        }
        if (quickMenuOpen) {
            return false
        }

        if (keyCode == KeyEvent.KEYCODE_BACK) {
            val longPressed = isBackLongPressTriggered
            isBackDown = false
            holdBackJob?.cancel()
            holdBackJob = null
            isBackLongPressTriggered = false
            if (!longPressed) {
                handleShortBack()
            }
            return true
        }

        val mode = getInputMode()
        if (mode == WebContainerActivity.MODE_PASSTHROUGH) {
            if (isOkKey(keyCode)) {
                val longPressed = isLongPressTriggered
                isOkDown = false
                okDownTimeMs = 0L
                holdOkJob?.cancel()
                holdOkJob = null
                isLongPressTriggered = false
                if (!longPressed) {
                    val wv = ensureWebViewFocus()
                    val now = SystemClock.uptimeMillis()
                    val downTap = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
                    val upTap = KeyEvent(now, now + 20L, KeyEvent.ACTION_UP, keyCode, 0)
                    dispatchRawKeyToWebView(wv, downTap)
                    dispatchRawKeyToWebView(wv, upTap)
                }
                return true
            }
            val wv = ensureWebViewFocus()
            return if (event != null) dispatchRawKeyToWebView(wv, event) else false
        }

        if (keyCode == getActiveDirection()) {
            setActiveDirection(0)
            movementJob?.cancel()
            movementJob = null
            return true
        }

        if (isOkKey(keyCode)) {
            isOkDown = false
            okDownTimeMs = 0L
            holdOkJob?.cancel()
            holdOkJob = null
            if (!isLongPressTriggered) {
                when (mode) {
                    WebContainerActivity.MODE_DPAD -> activateFocusedNode()
                    WebContainerActivity.MODE_MOUSE -> {
                        val (cx, cy) = getCursorPos()
                        simulateCursorClick(cx, cy)
                    }
                    WebContainerActivity.MODE_SCROLL -> {
                        setInputMode(WebContainerActivity.MODE_MOUSE)
                        onModeBannerRequested()
                    }
                }
            }
            isLongPressTriggered = false
            return true
        }
        return false
    }

    private fun startBackLongPressTimer() {
        if (isBackDown) return
        isBackDown = true
        isBackLongPressTriggered = false
        holdBackJob?.cancel()
        holdBackJob = scope.launch {
            delay(500L)
            if (isBackDown && !isBackLongPressTriggered) {
                isBackLongPressTriggered = true
                cancelAllJobs()
                onToggleQuickMenu()
            }
        }
    }

    fun handleShortBack() {
        val wv = webViewProvider()
        if (wv == null) {
            onExitRequested()
            return
        }
        // Step 1: check if a text input inside the page is focused and dismiss IME first
        wv.evaluateJavascript(RnaSpatialNavScript.BLUR_INPUT_JS) { result ->
            val blurredInput = result?.trim()?.equals("true", ignoreCase = true) == true
            if (blurredInput) {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(wv.windowToken, 0)
                return@evaluateJavascript
            }
            // Step 2: navigate browser history if available
            if (wv.canGoBack()) {
                wv.goBack()
            } else {
                // Step 3: cleanly exit back to RNA TV launcher
                onExitRequested()
            }
        }
    }

    fun cycleInputMode() {
        val next = when (getInputMode()) {
            WebContainerActivity.MODE_DPAD -> WebContainerActivity.MODE_MOUSE
            WebContainerActivity.MODE_MOUSE -> WebContainerActivity.MODE_SCROLL
            WebContainerActivity.MODE_SCROLL -> WebContainerActivity.MODE_PASSTHROUGH
            else -> WebContainerActivity.MODE_DPAD
        }
        applyInputMode(next)
    }

    fun applyInputMode(nextMode: Int) {
        movementJob?.cancel()
        movementJob = null
        setActiveDirection(0)
        val wv = webViewProvider()
        if (nextMode != WebContainerActivity.MODE_DPAD) {
            RnaWebViewDpadHelper.clearFocus(wv)
        }
        if (nextMode == WebContainerActivity.MODE_DPAD || nextMode == WebContainerActivity.MODE_PASSTHROUGH) {
            wv?.apply {
                isFocusable = true
                isFocusableInTouchMode = true
                requestFocus()
            }
        }
        setInputMode(nextMode)
        onModeBannerRequested()
    }

    private fun activateFocusedNode() {
        val wv = webViewProvider() ?: return
        RnaWebViewDpadHelper.activateFocused(wv) { result ->
            if (result.contains("INPUT")) {
                wv.requestFocus()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(wv, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    private fun startContinuousMovement(keyCode: Int) {
        movementJob?.cancel()
        movementJob = scope.launch {
            var ticks = 0
            val speedMultiplier = mouseSpeedProvider().coerceIn(0.5f, 3.0f)
            val (screenW, screenH) = screenSizeProvider()
            val edgeMarginX = screenW * 0.08f
            val edgeMarginY = screenH * 0.12f

            while (isActive && getActiveDirection() == keyCode) {
                ticks++
                val accel = (0.85f + (ticks.coerceAtMost(24) * 0.09f)) * speedMultiplier
                val mode = getInputMode()
                val wv = webViewProvider()

                if (mode == WebContainerActivity.MODE_MOUSE) {
                    val delta = 8.5f * accel
                    var (cx, cy) = getCursorPos()
                    val topBarPx = if (isBrowserModeProvider()) topBarHeightProvider().toFloat() else 0f
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            cx = (cx - delta).coerceAtLeast(6f)
                            if (cx < edgeMarginX) {
                                wv?.scrollBy((-12 * speedMultiplier).toInt(), 0)
                                wv?.evaluateJavascript("window.scrollBy(-14, 0);", null)
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            cx = (cx + delta).coerceAtMost(screenW - 6f)
                            if (cx > screenW - edgeMarginX) {
                                wv?.scrollBy((12 * speedMultiplier).toInt(), 0)
                                wv?.evaluateJavascript("window.scrollBy(14, 0);", null)
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            cy = (cy - delta).coerceAtLeast(6f)
                            if (cy < edgeMarginY + topBarPx) {
                                val amt = (-14 * accel).toInt()
                                wv?.scrollBy(0, amt)
                                wv?.evaluateJavascript("window.scrollBy(0, $amt);", null)
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            cy = (cy + delta).coerceAtMost(screenH - 6f)
                            if (cy > screenH - edgeMarginY) {
                                val amt = (14 * accel).toInt()
                                wv?.scrollBy(0, amt)
                                wv?.evaluateJavascript("window.scrollBy(0, $amt);", null)
                            }
                        }
                    }
                    setCursorPos(cx, cy)
                    dispatchHoverMove(wv, cx, cy - topBarPx)
                } else if (mode == WebContainerActivity.MODE_SCROLL) {
                    val step = (24f * accel).toInt()
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            wv?.scrollBy(0, -step)
                            wv?.evaluateJavascript("window.scrollBy(0, -$step);", null)
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            wv?.scrollBy(0, step)
                            wv?.evaluateJavascript("window.scrollBy(0, $step);", null)
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            wv?.scrollBy(-step, 0)
                            wv?.evaluateJavascript("window.scrollBy(-$step, 0);", null)
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            wv?.scrollBy(step, 0)
                            wv?.evaluateJavascript("window.scrollBy($step, 0);", null)
                        }
                    }
                }
                delay(16L)
            }
        }
    }

    private fun dispatchHoverMove(wv: WebView?, x: Float, webY: Float) {
        if (wv == null || webY < 0f) return
        val now = SystemClock.uptimeMillis()
        if (now - lastHoverDispatchMs < 32L) return // Throttle hover synthesis to ~30Hz for low-RAM TVs
        lastHoverDispatchMs = now
        val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_HOVER_MOVE, x, webY, 0).apply {
            source = InputDevice.SOURCE_MOUSE
        }
        wv.dispatchGenericMotionEvent(ev)
        ev.recycle()
    }

    fun simulateCursorClick(x: Float, y: Float) {
        setCursorPressed(true)
        val downTime = SystemClock.uptimeMillis()
        val topBarPx = if (isBrowserModeProvider()) topBarHeightProvider() else 0

        if (topBarPx > 0 && y <= topBarPx) {
            val downEvent = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
            val upEvent = MotionEvent.obtain(downTime, downTime + 45L, MotionEvent.ACTION_UP, x, y, 0)
            decorViewDispatch(downEvent)
            scope.launch {
                delay(50L)
                decorViewDispatch(upEvent)
                downEvent.recycle()
                upEvent.recycle()
                setCursorPressed(false)
            }
            return
        }

        val wv = webViewProvider()
        if (wv == null) {
            setCursorPressed(false)
            return
        }
        val webY = (y - topBarPx).coerceAtLeast(1f)
        val downEvent = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, webY, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        val upEvent = MotionEvent.obtain(downTime, downTime + 45L, MotionEvent.ACTION_UP, x, webY, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        wv.dispatchTouchEvent(downEvent)
        wv.postDelayed({
            if (wv.isAttachedToWindow) {
                wv.dispatchTouchEvent(upEvent)
            }
            downEvent.recycle()
            upEvent.recycle()
            setCursorPressed(false)
        }, 50L)

        val density = context.resources.displayMetrics.density.coerceAtLeast(0.5f)
        val cssX = (x / density).toInt()
        val cssY = (webY / density).toInt()
        wv.evaluateJavascript(
            """
            (function() {
                var el = document.elementFromPoint($cssX, $cssY);
                if (el) {
                    el.focus();
                    var tag = (el.tagName || '').toUpperCase();
                    if (tag === 'INPUT' || tag === 'TEXTAREA' || el.isContentEditable) return 'INPUT';
                }
                return 'OK';
            })();
            """.trimIndent()
        ) { res ->
            if (res?.contains("INPUT") == true) {
                wv.requestFocus()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(wv, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    fun dispatchRawKeyToWebView(view: View?, event: KeyEvent?): Boolean {
        if (view == null || event == null) return false
        return view.dispatchKeyEvent(event)
    }

    companion object {
        const val OK_LONG_PRESS_MS = 600L
    }
}
