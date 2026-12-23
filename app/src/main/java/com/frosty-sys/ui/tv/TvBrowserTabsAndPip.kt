package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.WebContainerActivity
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MyApplicationTheme
import com.frostysys.ui.theme.VioletSecondary
import com.frostysys.util.TvWatchNextHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class TvBrowserTabState(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "https://www.google.com",
    val title: String = "New Tab",
    val isPrivate: Boolean = false,
    val isSleeping: Boolean = false,
    val lastActiveMs: Long = System.currentTimeMillis()
)

object TvBrowserTabsManager {
    const val MAX_TABS = 6
    const val KEY_REOPEN_LAST_TABS = "browser_reopen_last_tabs_v1"
    const val KEY_DISABLE_SAFE_RAM_KILL = "browser_disable_safe_ram_autokill_v1"
    private const val KEY_SAVED_TABS_PREFIX = "browser_saved_tabs_v1_"
    private const val KEY_ACTIVE_TAB_PREFIX = "browser_saved_active_tab_v1_"

    fun isReopenLastTabsEnabled(context: Context): Boolean {
        return context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
            .getBoolean(KEY_REOPEN_LAST_TABS, false)
    }

    fun setReopenLastTabsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_REOPEN_LAST_TABS, enabled).apply()
    }

    fun isSafeRamAutoKillDisabled(context: Context): Boolean {
        return context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DISABLE_SAFE_RAM_KILL, false)
    }

    fun setSafeRamAutoKillDisabled(context: Context, disabled: Boolean) {
        context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DISABLE_SAFE_RAM_KILL, disabled).apply()
    }

    fun effectiveMaxTabs(context: Context): Int =
        if (isSafeRamAutoKillDisabled(context)) 99 else MAX_TABS

    /**
     * Marks inactive background tabs as sleeping so WebView memory is freed
     * while preserving each tab's URL and title snapshot for instant wake-up.
     */
    fun sleepInactiveTabs(tabs: List<TvBrowserTabState>, activeTabId: String): List<TvBrowserTabState> {
        val now = System.currentTimeMillis()
        return tabs.map { tab ->
            if (tab.id == activeTabId) {
                tab.copy(isSleeping = false, lastActiveMs = now)
            } else {
                tab.copy(isSleeping = true)
            }
        }
    }

    fun loadInitialTabs(
        context: Context,
        namespace: String,
        initialUrl: String
    ): Pair<List<TvBrowserTabState>, String> {
        val cleanInitial = initialUrl.trim()
        val hasExplicitInitial = cleanInitial.isNotBlank() && !cleanInitial.equals("https://www.google.com", ignoreCase = true)
        if (!isReopenLastTabsEnabled(context)) {
            val tab = TvBrowserTabState(url = cleanInitial.ifBlank { "https://www.google.com" }, title = "RNA Browser")
            return listOf(tab) to tab.id
        }
        val prefs = context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_SAVED_TABS_PREFIX$namespace", null)
        val restored = mutableListOf<TvBrowserTabState>()
        if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length().coerceAtMost(MAX_TABS)) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val u = obj.optString("url", "").trim().ifBlank { "https://www.google.com" }
                    val t = obj.optString("title", "Tab").trim().ifBlank { "Tab" }
                    val id = obj.optString("id", UUID.randomUUID().toString())
                    val priv = obj.optBoolean("isPrivate", false)
                    if (!priv) {
                        restored.add(TvBrowserTabState(id = id, url = u, title = t, isPrivate = false))
                    }
                }
            }
        }
        if (restored.isEmpty()) {
            val tab = TvBrowserTabState(url = cleanInitial.ifBlank { "https://www.google.com" }, title = "RNA Browser")
            return listOf(tab) to tab.id
        }
        if (hasExplicitInitial && restored.none { it.url.equals(cleanInitial, ignoreCase = true) }) {
            val newTab = TvBrowserTabState(url = cleanInitial, title = "RNA Browser")
            val finalTabs = (listOf(newTab) + restored).take(MAX_TABS)
            return finalTabs to newTab.id
        }
        val savedActive = prefs.getString("$KEY_ACTIVE_TAB_PREFIX$namespace", null)
        val activeId = restored.firstOrNull { it.id == savedActive }?.id ?: restored.first().id
        return restored to activeId
    }

    fun persistTabs(
        context: Context,
        namespace: String,
        tabs: List<TvBrowserTabState>,
        activeTabId: String
    ) {
        val prefs = context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
        if (!isReopenLastTabsEnabled(context)) {
            prefs.edit()
                .remove("$KEY_SAVED_TABS_PREFIX$namespace")
                .remove("$KEY_ACTIVE_TAB_PREFIX$namespace")
                .apply()
            return
        }
        val maxTabs = effectiveMaxTabs(context)
        val nonPrivate = tabs.filterNot { it.isPrivate }.take(maxTabs)
        val arr = JSONArray()
        nonPrivate.forEach { tab ->
            arr.put(
                JSONObject().apply {
                    put("id", tab.id)
                    put("url", tab.url)
                    put("title", tab.title)
                    put("isPrivate", false)
                }
            )
        }
        prefs.edit()
            .putString("$KEY_SAVED_TABS_PREFIX$namespace", arr.toString())
            .putString("$KEY_ACTIVE_TAB_PREFIX$namespace", activeTabId)
            .apply()
    }
}

@Composable
fun TvBrowserTabsSwitcherDialog(
    tabs: List<TvBrowserTabState>,
    activeTabId: String,
    reopenLastTabs: Boolean,
    onToggleReopenLastTabs: (Boolean) -> Unit,
    onSelectTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onCloseTab: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val newTabFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { newTabFocus.requestFocus() }
    }
    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xF0151C32), Color(0xF8070A12))))
                .testTag("tv_browser_tabs_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF7121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .fillMaxHeight(0.80f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Tab, null, tint = CyanPrimary, modifier = Modifier.size(24.dp))
                            val maxTabsAllowed = TvBrowserTabsManager.effectiveMaxTabs(androidx.compose.ui.platform.LocalContext.current)
                            val capLabel = if (maxTabsAllowed > TvBrowserTabsManager.MAX_TABS) "∞" else "$maxTabsAllowed"
                            Text(
                                text = "Tabs (${tabs.size}/$capLabel)",
                                color = Color.White,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            var reopenFocused by remember { mutableStateOf(false) }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (reopenFocused) Color(0xFF283454) else Color(0xFF1A2136),
                                border = BorderStroke(1.dp, if (reopenFocused) CyanPrimary else Color(0x28FFFFFF)),
                                modifier = Modifier
                                    .onFocusChanged { reopenFocused = it.isFocused }
                                    .clickable { onToggleReopenLastTabs(!reopenLastTabs) }
                                    .focusable()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Reopen on launch", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    Switch(
                                        checked = reopenLastTabs,
                                        onCheckedChange = null,
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = CyanPrimary)
                                    )
                                }
                            }

                            val canAddMoreTabs = tabs.size < TvBrowserTabsManager.effectiveMaxTabs(androidx.compose.ui.platform.LocalContext.current)
                            if (canAddMoreTabs) {
                                TvDpadDialogButton(
                                    text = "New Tab",
                                    icon = Icons.Default.Add,
                                    containerColor = CyanPrimary,
                                    contentColor = Color(0xFF0E121D),
                                    onClick = onNewTab,
                                    modifier = Modifier.focusRequester(newTabFocus),
                                    testTag = "browser_tabs_new_btn"
                                )
                            }

                            TvDpadDialogButton(
                                text = "Done",
                                icon = Icons.Default.Close,
                                containerColor = Color(0xFF252D46),
                                contentColor = Color.White,
                                onClick = onDismiss,
                                modifier = if (!canAddMoreTabs) Modifier.focusRequester(newTabFocus) else Modifier,
                                testTag = "browser_tabs_done_btn"
                            )
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(tabs, key = { _, t -> t.id }) { idx, tab ->
                            val isActive = tab.id == activeTabId
                            var cardFocused by remember { mutableStateOf(false) }
                            val host = remember(tab.url) {
                                TvBrowserAdBlocker.normalizeSiteHost(tab.url).ifBlank { "web" }
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = when {
                                    cardFocused -> Color(0xFF263354)
                                    isActive -> Color(0xFF1D2948)
                                    else -> Color(0xFF181F34)
                                },
                                border = BorderStroke(
                                    width = if (cardFocused || isActive) 2.dp else 1.dp,
                                    color = when {
                                        cardFocused -> Color.White
                                        isActive -> CyanPrimary
                                        tab.isPrivate -> VioletSecondary.copy(alpha = 0.6f)
                                        else -> Color(0x28FFFFFF)
                                    }
                                ),
                                modifier = Modifier
                                    .height(148.dp)
                                    .onFocusChanged { cardFocused = it.isFocused }
                                    .clickable { onSelectTab(tab.id) }
                                    .focusable()
                                    .testTag("browser_tab_card_$idx")
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (tab.isPrivate) Icons.Default.VisibilityOff else Icons.Default.Language,
                                                contentDescription = null,
                                                tint = if (tab.isPrivate) VioletSecondary else CyanPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = host,
                                                color = if (tab.isPrivate) VioletSecondary else CyanPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (tab.isSleeping && !isActive) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = Color(0xFF283044)
                                                ) {
                                                    Text(
                                                        text = "Sleeping",
                                                        color = AmberAccent,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (tabs.size > 1) {
                                            var closeFocused by remember { mutableStateOf(false) }
                                            Surface(
                                                shape = CircleShape,
                                                color = if (closeFocused) CoralAccent else Color(0xFF28314B),
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .onFocusChanged { closeFocused = it.isFocused }
                                                    .clickable { onCloseTab(tab.id) }
                                                    .focusable()
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.Close, "Close Tab", tint = Color.White, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = tab.title.ifBlank { host },
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tab.url,
                                            color = Color(0xFF8C95B5),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isActive) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = CyanPrimary.copy(alpha = 0.22f)
                                            ) {
                                                Text(
                                                    text = "ACTIVE",
                                                    color = CyanPrimary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Black,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

enum class PipCorner(val label: String) {
    TOP_RIGHT("Top Right"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    TOP_LEFT("Top Left");

    fun next(): PipCorner = entries[(ordinal + 1) % entries.size]
}

data class RnaFloatingWebPipState(
    val visible: Boolean = false,
    val url: String = "",
    val title: String = "",
    val isPrivate: Boolean = false,
    val isMuted: Boolean = false,
    val corner: PipCorner = PipCorner.BOTTOM_RIGHT,
    val renderInAppOverlay: Boolean = false
)

/**
 * Floating Mini-WebView Corner Card (Picture-in-Picture):
 * - Pins any sports stream, live cam, or web video into a floating corner window while navigating the TV.
 * - Uses system overlay (WindowManager) when Accessibility/Overlay is active, or clean in-app overlay otherwise.
 * - Closing PiP (including via Back button) automatically adds the stream to Continue Watching if enabled.
 */
object RnaFloatingWebPipController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(RnaFloatingWebPipState())
    val state: StateFlow<RnaFloatingWebPipState> = _state.asStateFlow()

    var onRequestExpandUrl: ((url: String, title: String) -> Unit)? = null

    private var pipOverlayView: ComposeView? = null
    private var pipWindowParams: WindowManager.LayoutParams? = null
    private var pipWindowManager: WindowManager? = null
    private var activePipWebView: WebView? = null

    fun showFloatingPip(
        context: Context,
        url: String,
        title: String,
        isPrivate: Boolean = false
    ) {
        val cleanUrl = url.trim().ifBlank { return }
        val cleanTitle = title.trim().ifBlank {
            TvBrowserAdBlocker.normalizeSiteHost(cleanUrl).ifBlank { "Floating Stream" }
        }
        val appCtx = context.applicationContext
        val a11yService = RnaHomeInterceptorService.instance
        val hasOverlayPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appCtx)

        val currentCorner = _state.value.corner
        if (hasOverlayPerm || a11yService != null) {
            _state.value = RnaFloatingWebPipState(
                visible = true,
                url = cleanUrl,
                title = cleanTitle,
                isPrivate = isPrivate,
                isMuted = false,
                corner = currentCorner,
                renderInAppOverlay = false
            )
            attachSystemPipWindow(a11yService ?: appCtx, hasOverlayPerm)
        } else {
            // In-app fallback when system overlay permissions aren't enabled yet
            _state.value = RnaFloatingWebPipState(
                visible = true,
                url = cleanUrl,
                title = cleanTitle,
                isPrivate = isPrivate,
                isMuted = false,
                corner = currentCorner,
                renderInAppOverlay = true
            )
        }
        Toast.makeText(context, "Pinned to Floating Mini-WebView", Toast.LENGTH_SHORT).show()
    }

    fun cycleCorner(context: Context) {
        val cur = _state.value
        if (!cur.visible) return
        val nextCorner = cur.corner.next()
        _state.value = cur.copy(corner = nextCorner)
        updateSystemWindowGravity(context, nextCorner)
    }

    fun toggleMute() {
        val cur = _state.value
        if (!cur.visible) return
        val nextMuted = !cur.isMuted
        _state.value = cur.copy(isMuted = nextMuted)
        val muteJs = "document.querySelectorAll('video,audio').forEach(function(m){m.muted=${if (nextMuted) "true" else "false"};});"
        activePipWebView?.evaluateJavascript(muteJs, null)
    }

    fun expandBackToBrowser(context: Context) {
        val cur = _state.value
        val targetUrl = cur.url
        val targetTitle = cur.title
        dismissInternal(saveToWatchNext = false, context = context)
        if (targetUrl.isNotBlank()) {
            val cb = onRequestExpandUrl
            if (cb != null) {
                cb(targetUrl, targetTitle)
            } else {
                context.startActivity(
                    Intent(context, WebContainerActivity::class.java).apply {
                        WebContainerActivity.markInternalIntent(this)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        putExtra(WebContainerActivity.EXTRA_DIRECT_URL, targetUrl)
                        putExtra(WebContainerActivity.EXTRA_DIRECT_TITLE, targetTitle)
                    }
                )
            }
        }
    }

    fun closeWithContinueWatchingSave(context: Context) {
        dismissInternal(saveToWatchNext = true, context = context)
    }

    private fun dismissInternal(saveToWatchNext: Boolean, context: Context) {
        val snapshot = _state.value
        _state.value = RnaFloatingWebPipState(visible = false)

        if (saveToWatchNext &&
            snapshot.visible &&
            !snapshot.isPrivate &&
            snapshot.url.isNotBlank() &&
            TvWatchNextHelper.isContinueWatchingEnabled(context)
        ) {
            scope.launch {
                val host = TvBrowserAdBlocker.normalizeSiteHost(snapshot.url).ifBlank { "RNA. Browser" }
                TvWatchNextHelper.recordOrQueuePlayNext(
                    context = context.applicationContext,
                    title = snapshot.title.ifBlank { host },
                    subtitle = "Mini-WebView • $host",
                    sourceApp = "RNA. Browser",
                    posterArtUri = "",
                    targetUrlOrIntent = snapshot.url,
                    packageName = null,
                    progressFraction = 0.5f,
                    progressLabel = "Resume Stream"
                )
            }
        }

        removeSystemPipWindow()
        runCatching {
            activePipWebView?.stopLoading()
            activePipWebView?.destroy()
        }
        activePipWebView = null
    }

    private fun gravityForCorner(corner: PipCorner): Int = when (corner) {
        PipCorner.TOP_RIGHT -> Gravity.TOP or Gravity.END
        PipCorner.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.END
        PipCorner.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.START
        PipCorner.TOP_LEFT -> Gravity.TOP or Gravity.START
    }

    private fun attachSystemPipWindow(hostContext: Context, hasOverlayPerm: Boolean) {
        removeSystemPipWindow()
        val wm = hostContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val dm = hostContext.resources.displayMetrics
        val density = dm.density.coerceAtLeast(1f)
        val widthPx = (360f * density).toInt()
        val heightPx = (232f * density).toInt()
        val marginPx = (20f * density).toInt()

        val windowType = when {
            hostContext is RnaHomeInterceptorService && !hasOverlayPerm ->
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else ->
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = gravityForCorner(_state.value.corner)
            x = marginPx
            y = marginPx
        }

        val composeView = ComposeView(hostContext).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MyApplicationTheme(darkTheme = true) {
                    RnaFloatingWebPipCard(
                        onCycleCorner = { cycleCorner(hostContext) },
                        onToggleMute = { toggleMute() },
                        onExpand = { expandBackToBrowser(hostContext) },
                        onClose = { closeWithContinueWatchingSave(hostContext) },
                        onWebViewCreated = { wv -> activePipWebView = wv }
                    )
                }
            }
        }

        val added = runCatching {
            wm.addView(composeView, params)
            true
        }.getOrDefault(false)

        if (added) {
            pipOverlayView = composeView
            pipWindowParams = params
            pipWindowManager = wm
        } else {
            // Fall back cleanly to in-app overlay if OEM refuses overlay window
            _state.value = _state.value.copy(renderInAppOverlay = true)
        }
    }

    private fun updateSystemWindowGravity(context: Context, corner: PipCorner) {
        val view = pipOverlayView ?: return
        val params = pipWindowParams ?: return
        val wm = pipWindowManager ?: return
        params.gravity = gravityForCorner(corner)
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun removeSystemPipWindow() {
        val view = pipOverlayView ?: return
        runCatching { pipWindowManager?.removeView(view) }
        pipOverlayView = null
        pipWindowParams = null
        pipWindowManager = null
    }
}

@Composable
fun RnaInAppFloatingPipOverlayHost() {
    val pipState by RnaFloatingWebPipController.state.collectAsState()
    val context = LocalContext.current
    if (!pipState.visible || !pipState.renderInAppOverlay) return

    BackHandler(enabled = true) {
        RnaFloatingWebPipController.closeWithContinueWatchingSave(context)
    }

    val align = when (pipState.corner) {
        PipCorner.TOP_RIGHT -> Alignment.TopEnd
        PipCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
        PipCorner.BOTTOM_LEFT -> Alignment.BottomStart
        PipCorner.TOP_LEFT -> Alignment.TopStart
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Box(
            modifier = Modifier
                .align(align)
                .width(360.dp)
                .height(232.dp)
        ) {
            RnaFloatingWebPipCard(
                onCycleCorner = { RnaFloatingWebPipController.cycleCorner(context) },
                onToggleMute = { RnaFloatingWebPipController.toggleMute() },
                onExpand = { RnaFloatingWebPipController.expandBackToBrowser(context) },
                onClose = { RnaFloatingWebPipController.closeWithContinueWatchingSave(context) },
                onWebViewCreated = {}
            )
        }
    }
}

@Composable
private fun RnaFloatingWebPipCard(
    onCycleCorner: () -> Unit,
    onToggleMute: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onWebViewCreated: (WebView) -> Unit
) {
    val context = LocalContext.current
    val pipState by RnaFloatingWebPipController.state.collectAsState()
    var pipWebView by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(pipState.url) {
        onDispose {
            runCatching {
                pipWebView?.stopLoading()
                pipWebView?.destroy()
            }
            pipWebView = null
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF5101524),
        border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.8f)),
        shadowElevation = 18.dp,
        modifier = Modifier
            .fillMaxSize()
            .testTag("rna_floating_web_pip_card")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact PiP Control Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF171E33))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.PictureInPictureAlt, null, tint = CyanPrimary, modifier = Modifier.size(15.dp))
                Text(
                    text = pipState.title.ifBlank { "Mini-WebView" },
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                PipMiniIconBtn(
                    icon = if (pipState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    desc = "Mute",
                    tint = if (pipState.isMuted) AmberAccent else Color.White,
                    onClick = onToggleMute
                )
                PipMiniIconBtn(
                    icon = Icons.Default.Refresh,
                    desc = "Corner",
                    tint = CyanPrimary,
                    onClick = onCycleCorner
                )
                PipMiniIconBtn(
                    icon = Icons.Default.OpenInFull,
                    desc = "Expand",
                    tint = EmeraldSuccess,
                    onClick = onExpand
                )
                PipMiniIconBtn(
                    icon = Icons.Default.Close,
                    desc = "Close PiP",
                    tint = CoralAccent,
                    onClick = onClose
                )
            }

            // Live Mini WebView
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                mediaPlaybackRequiresUserGesture = false
                                com.frostysys.util.RnaWebSecurityPolicy.applyHardenedWebSettings(this)
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: android.webkit.SslErrorHandler?,
                                    error: android.net.http.SslError?
                                ) {
                                    com.frostysys.util.RnaWebSecurityPolicy.handleSslError(handler)
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url?.toString() ?: return false
                                    return !com.frostysys.util.RnaWebSecurityPolicy.isAllowedWebNavigation(
                                        url = target,
                                        allowVirtualOrigin = false
                                    )
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString() ?: return super.shouldInterceptRequest(view, request)
                                    if (TvBrowserAdBlocker.isActiveForSite(ctx, pipState.url) &&
                                        TvBrowserAdBlocker.isAdOrTrackerUrl(reqUrl)
                                    ) {
                                        return TvBrowserAdBlocker.emptyBlockedResponse()
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    TvBrowserAdBlocker.injectCookieAndNagAutoDismissIfEnabled(ctx, view, url ?: pipState.url)
                                }
                            }
                            webChromeClient = WebChromeClient()
                            loadUrl(pipState.url)
                            pipWebView = this
                            onWebViewCreated(this)
                        }
                    },
                    update = { wv ->
                        if (wv.url != pipState.url && pipState.url.isNotBlank()) {
                            wv.loadUrl(pipState.url)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun PipMiniIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tint: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = CircleShape,
        color = if (focused) Color.White else Color(0xFF252E47),
        modifier = Modifier
            .size(28.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable()
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, desc, tint = if (focused) Color(0xFF0E121D) else tint, modifier = Modifier.size(15.dp))
        }
    }
}
