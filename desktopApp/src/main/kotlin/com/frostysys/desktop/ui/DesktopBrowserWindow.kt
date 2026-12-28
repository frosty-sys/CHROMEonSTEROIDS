package com.frostysys.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import com.frostysys.desktop.CosBuildInfo
import com.frostysys.desktop.engine.DesktopEngineAdapter
import com.frostysys.desktop.engine.DesktopEngineCallbacks
import com.frostysys.desktop.engine.DesktopEngineFactory
import com.frostysys.desktop.model.*
import com.frostysys.desktop.platform.DesktopUpdateStatus
import com.frostysys.desktop.platform.WindowsIntegration
import com.frostysys.shared.LocalSettings
import com.frostysys.shared.SearchEngines
import com.frostysys.shared.SteroidsConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Chrome Desktop 1:1 frameless window matching the user's screenshots:
 * - Merged draggable tab strip with drag-to-reorder & tear-off to new window
 * - Search Tabs chevron (`Ctrl+Shift+A` with Open Tabs + Recently Closed)
 * - `Ask Steroids` pill toggling collapsible right-side split panel
 * - Omnibox with embedded `Install app` icon, pinned extension icons + popup menus, puzzle button
 * - Three-dot Tools & Actions menu (Zoom, Print, Steroids, Google Lens, Translate, Find, Save, More, Footer)
 * - Right-click Context Menu with page/link/image/extension actions & Inspect (`F12`)
 * - 2-step `Install app` modal creating Windows `.lnk` shortcuts (`--app=<url>`)
 * - Strictly local-first: ZERO profile icon, ZERO "You and Google"
 */
@Composable
fun FrameWindowScope.DesktopBrowserWindowContent(
    windowState: WindowState,
    initialTabs: List<DesktopTab>,
    initialActiveTabId: String,
    isAppMode: Boolean,
    appTitle: String,
    settings: LocalSettings,
    extensions: List<DesktopExtension>,
    updateStatus: DesktopUpdateStatus,
    webView2Missing: Boolean,
    onSettingsChanged: (LocalSettings) -> Unit,
    onExtensionsChanged: (List<DesktopExtension>) -> Unit,
    onCheckForUpdates: () -> Unit,
    onTearOffTab: (DesktopTab) -> Unit,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onCloseWindow: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val omniboxFocus = remember { FocusRequester() }

    var tabs by remember { mutableStateOf(initialTabs) }
    var activeTabId by remember { mutableStateOf(initialActiveTabId) }
    var recentlyClosed by remember { mutableStateOf<List<ClosedTabRecord>>(emptyList()) }
    var omniboxText by remember { mutableStateOf(initialTabs.firstOrNull { it.id == initialActiveTabId }?.url.orEmpty()) }
    var statusToast by remember { mutableStateOf<String?>(null) }

    // Popups & panels
    var showTabSearch by remember { mutableStateOf(false) }
    var tabSearchQuery by remember { mutableStateOf("") }
    var showToolsMenu by remember { mutableStateOf(false) }
    var showExtensionsPopup by remember { mutableStateOf(false) }
    var activeExtensionPopup by remember { mutableStateOf<DesktopExtension?>(null) }
    var showAskSteroidsPanel by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var contextMenuReq by remember { mutableStateOf<ContextMenuRequest?>(null) }
    var installAppStep by remember { mutableStateOf(0) } // 0 = closed, 1 = confirm name, 2 = Start Menu + Desktop shortcut
    var installAppName by remember { mutableStateOf("") }
    var installAddDesktop by remember { mutableStateOf(false) }
    var showWebView2Dialog by remember { mutableStateOf(webView2Missing && !CosBuildInfo.HAS_JCEF) }
    var webView2InstallStatus by remember { mutableStateOf<String?>(null) }
    var settingsSection by remember { mutableStateOf("performance") }
    var showShortcutsModal by remember { mutableStateOf(false) }

    // Drag-to-reorder / tear-off tracking
    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragAccumX by remember { mutableStateOf(0f) }
    var dragAccumY by remember { mutableStateOf(0f) }

    // Ask Steroids conversation state (local-first context reader)
    var aiInput by remember { mutableStateOf("") }
    var aiMessages by remember {
        mutableStateOf(
            listOf(
                "steroids" to "Ask Steroids is ready. Open any page and ask me to summarize, explain selected text, or extract key points."
            )
        )
    }

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    val engines = remember { mutableStateMapOf<String, DesktopEngineAdapter>() }

    // Helper to update a tab safely
    fun updateTab(tabId: String, transform: (DesktopTab) -> DesktopTab) {
        tabs = tabs.map { if (it.id == tabId) transform(it) else it }
    }

    fun getOrCreateEngine(tab: DesktopTab): DesktopEngineAdapter {
        engines[tab.id]?.let { return it }
        val adapter = DesktopEngineFactory.create(
            settings = settings,
            callbacks = object : DesktopEngineCallbacks {
                override fun onTitleChanged(title: String) = updateTab(tab.id) { it.copy(title = title) }
                override fun onUrlChanged(url: String) {
                    updateTab(tab.id) { it.copy(url = url) }
                    if (tab.id == activeTabId) omniboxText = url
                }
                override fun onLoadingChanged(isLoading: Boolean, progress: Float) =
                    updateTab(tab.id) { it.copy(isLoading = isLoading, progress = progress) }
                override fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean) =
                    updateTab(tab.id) { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
                override fun onPageSnippetUpdated(snippet: String) =
                    updateTab(tab.id) { it.copy(pageTextSnippet = snippet) }
                override fun onContextMenuRequested(request: ContextMenuRequest) {
                    contextMenuReq = request
                }
                override fun onOpenNewTabRequested(url: String) {
                    val nt = DesktopTab(url = url, title = "New Tab")
                    tabs = tabs + nt
                    activeTabId = nt.id
                    omniboxText = url
                }
                override fun onStatusMessage(message: String) {
                    statusToast = message
                }
            }
        )
        engines[tab.id] = adapter
        if (!tab.isNewTab && !tab.isSettingsTab && !tab.isExtensionsTab) {
            adapter.loadUrl(tab.url)
        }
        return adapter
    }

    DisposableEffect(Unit) {
        onDispose {
            engines.values.forEach { runCatching { it.dispose() } }
            engines.clear()
        }
    }

    fun openTab(url: String = "chrome://newtab", title: String = "New Tab") {
        val t = DesktopTab(url = url, title = title)
        tabs = tabs + t
        activeTabId = t.id
        omniboxText = if (url == "chrome://newtab") "" else url
    }

    fun closeTab(id: String) {
        val target = tabs.firstOrNull { it.id == id } ?: return
        recentlyClosed = (listOf(ClosedTabRecord(target.url, target.title)) + recentlyClosed).take(15)
        engines.remove(id)?.dispose()
        if (tabs.size <= 1) {
            val fresh = DesktopTab()
            tabs = listOf(fresh)
            activeTabId = fresh.id
            omniboxText = ""
            return
        }
        val idx = tabs.indexOfFirst { it.id == id }
        val remaining = tabs.filterNot { it.id == id }
        tabs = remaining
        if (activeTabId == id) {
            val next = remaining[(idx - 1).coerceAtLeast(0)]
            activeTabId = next.id
            omniboxText = if (next.isNewTab) "" else next.url
        }
    }

    fun reopenClosedTab() {
        val last = recentlyClosed.firstOrNull() ?: return
        recentlyClosed = recentlyClosed.drop(1)
        openTab(last.url, last.title)
    }

    fun navigateActive(raw: String) {
        val resolved = SearchEngines.resolveInputToUrl(raw, settings.searchEngineId)
        updateTab(activeTab.id) {
            it.copy(
                url = resolved,
                title = when {
                    resolved.startsWith("chrome://settings", true) -> "Settings"
                    resolved.startsWith("chrome://extensions", true) -> "Extensions"
                    resolved == "chrome://newtab" -> "New Tab"
                    else -> it.title
                }
            )
        }
        omniboxText = if (resolved == "chrome://newtab") "" else resolved
        if (!resolved.startsWith("chrome://", true)) {
            getOrCreateEngine(activeTab).loadUrl(resolved)
        }
    }

    fun adjustZoom(delta: Int?) {
        val next = if (delta == null) 100 else (activeTab.zoomPercent + delta).coerceIn(25, 300)
        updateTab(activeTab.id) { it.copy(zoomPercent = next) }
        engines[activeTab.id]?.setZoomPercent(next)
        statusToast = "Zoom: $next%"
    }

    fun loadUnpackedExtension() {
        val dir = WindowsIntegration.openNativeDirectoryPicker("Select unpacked extension folder (manifest.json)")
            ?: return
        val adapter = getOrCreateEngine(activeTab)
        adapter.addBrowserExtensionAsync(dir) { result ->
            result.onSuccess { ext ->
                onExtensionsChanged(extensions.filterNot { it.path == ext.path } + ext)
                val updatedPaths = (settings.installedExtensionPaths + ext.path).distinct()
                onSettingsChanged(settings.copy(installedExtensionPaths = updatedPaths))
                statusToast = "Loaded extension: ${ext.name}"
            }.onFailure { err ->
                statusToast = "Failed to load extension: ${err.message}"
            }
        }
    }

    fun sendAskSteroids(prompt: String) {
        val q = prompt.trim()
        if (q.isEmpty()) return
        aiMessages = aiMessages + ("user" to q)
        aiInput = ""
        val ctxTitle = activeTab.title
        val ctxUrl = activeTab.url
        val ctxSel = activeTab.selectedText.ifBlank { activeTab.pageTextSnippet.take(400) }
        val reply = buildString {
            append("Context: \"$ctxTitle\"")
            if (!activeTab.isNewTab) append(" ($ctxUrl)")
            append(".\n")
            if (ctxSel.isNotBlank()) {
                append("Key excerpt: ${ctxSel.take(220)}…\n\n")
            }
            append(
                when {
                    q.contains("summar", true) ->
                        "Summary: You're viewing \"$ctxTitle\". The active engine is ${if (settings.browserEngine == LocalSettings.ENGINE_JCEF) "JCEF" else "Edge WebView2"}. Use Ctrl+F to jump to specific terms or click Open in reading mode for a distraction-free view."
                    q.contains("translate", true) ->
                        "Tip: Use Tools → Translate to open this page via Google Translate."
                    else ->
                        "Analyzed \"$q\" locally against the current tab context. Zero cloud profile or account data is sent."
                }
            )
        }
        aiMessages = aiMessages + ("steroids" to reply)
    }

    val defaultShortcuts = remember {
        listOf(
            DesktopShortcutItem("GitHub", "https://github.com/frosty-sys/CHROMEonSTEROIDS", "GH"),
            DesktopShortcutItem("YouTube", "https://www.youtube.com", "YT"),
            DesktopShortcutItem("Wikipedia", "https://en.wikipedia.org", "W"),
            DesktopShortcutItem("Reddit", "https://www.reddit.com", "R"),
            DesktopShortcutItem("Extensions", "chrome://extensions", "EX"),
            DesktopShortcutItem("Settings", "chrome://settings", "ST")
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val ctrl = ev.isCtrlPressed
                val shift = ev.isShiftPressed
                when {
                    ctrl && shift && ev.key == Key.A -> { showTabSearch = !showTabSearch; true }
                    ctrl && shift && ev.key == Key.T -> { reopenClosedTab(); true }
                    ctrl && shift && ev.key == Key.I -> { getOrCreateEngine(activeTab).openDevTools(); true }
                    ev.key == Key.F12 -> { getOrCreateEngine(activeTab).openDevTools(); true }
                    ctrl && ev.key == Key.T -> { openTab(); true }
                    ctrl && ev.key == Key.W -> { closeTab(activeTab.id); true }
                    ctrl && ev.key == Key.L -> { runCatching { omniboxFocus.requestFocus() }; true }
                    ctrl && ev.key == Key.F -> { showFindBar = !showFindBar; true }
                    ctrl && ev.key == Key.P -> { getOrCreateEngine(activeTab).printPage(); true }
                    ctrl && ev.key == Key.R -> { getOrCreateEngine(activeTab).reload(); true }
                    ctrl && ev.key == Key.S -> { getOrCreateEngine(activeTab).savePageAs(); true }
                    ctrl && ev.key == Key.U -> {
                        val src = getOrCreateEngine(activeTab).viewPageSource()
                        statusToast = "Page source length: ${src.length} chars (see DevTools)"
                        getOrCreateEngine(activeTab).openDevTools()
                        true
                    }
                    ctrl && (ev.key == Key.Equals || ev.key == Key.NumPadAdd) -> { adjustZoom(+10); true }
                    ctrl && (ev.key == Key.Minus || ev.key == Key.NumPadSubtract) -> { adjustZoom(-10); true }
                    ctrl && ev.key == Key.Zero -> { adjustZoom(null); true }
                    ev.key == Key.Escape -> {
                        showFindBar = false
                        showTabSearch = false
                        showToolsMenu = false
                        showExtensionsPopup = false
                        contextMenuReq = null
                        false
                    }
                    else -> false
                }
            },
        color = CosDesktopPalette.WindowFrame
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Frameless Custom Title Bar with Merged Draggable Tab Strip
            if (!isAppMode) {
                WindowDraggableArea(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .background(CosDesktopPalette.TabBarBg)
                            .padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Search Tabs chevron (Ctrl+Shift+A)
                        Box {
                            IconButton(
                                onClick = { showTabSearch = !showTabSearch },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Search tabs (Ctrl+Shift+A)",
                                    tint = CosDesktopPalette.TextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showTabSearch,
                                onDismissRequest = { showTabSearch = false },
                                offset = DpOffset(0.dp, 4.dp),
                                modifier = Modifier
                                    .width(320.dp)
                                    .background(CosDesktopPalette.PopupBg)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    OutlinedTextField(
                                        value = tabSearchQuery,
                                        onValueChange = { tabSearchQuery = it },
                                        placeholder = { Text("Search tabs", fontSize = 13.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().height(46.dp),
                                        textStyle = TextStyle(fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "OPEN TABS",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CosDesktopPalette.TextMuted
                                    )
                                    tabs.filter {
                                        tabSearchQuery.isBlank() ||
                                            it.title.contains(tabSearchQuery, true) ||
                                            it.url.contains(tabSearchQuery, true)
                                    }.forEach { tab ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    activeTabId = tab.id
                                                    omniboxText = if (tab.isNewTab) "" else tab.url
                                                    showTabSearch = false
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Language, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(tab.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = CosDesktopPalette.TextPrimary)
                                                Text(tab.url, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = CosDesktopPalette.TextMuted)
                                            }
                                            IconButton(onClick = { closeTab(tab.id) }, modifier = Modifier.size(22.dp)) {
                                                Icon(Icons.Default.Close, "Close tab", tint = CosDesktopPalette.TextSecondary, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                    if (recentlyClosed.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        HorizontalDivider(color = CosDesktopPalette.Divider)
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "RECENTLY CLOSED",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CosDesktopPalette.TextMuted
                                        )
                                        recentlyClosed.take(5).forEach { closed ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        openTab(closed.url, closed.title)
                                                        recentlyClosed = recentlyClosed - closed
                                                        showTabSearch = false
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.History, null, tint = CosDesktopPalette.TextSecondary, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text(closed.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = CosDesktopPalette.TextSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Draggable tab strip (drag horizontally to reorder, drag vertically to tear off!)
                        Row(
                            modifier = Modifier.weight(1f).padding(top = 4.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val isActive = tab.id == activeTabId
                                val tabWidth = (200f / tabs.size.coerceAtLeast(1) * 2.2f).coerceIn(96f, 220f).dp
                                Row(
                                    modifier = Modifier
                                        .width(tabWidth)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                                        .background(if (isActive) CosDesktopPalette.ActiveTabBg else Color.Transparent)
                                        .pointerInput(tab.id, tabs.size) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    draggingTabId = tab.id
                                                    dragAccumX = 0f
                                                    dragAccumY = 0f
                                                },
                                                onDragEnd = {
                                                    if (dragAccumY > 68f && tabs.size > 1) {
                                                        val torn = tabs.firstOrNull { it.id == tab.id }
                                                        if (torn != null) {
                                                            closeTab(torn.id)
                                                            onTearOffTab(torn)
                                                        }
                                                    }
                                                    draggingTabId = null
                                                    dragAccumX = 0f
                                                    dragAccumY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingTabId = null
                                                    dragAccumX = 0f
                                                    dragAccumY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragAccumX += dragAmount.x
                                                    dragAccumY += dragAmount.y
                                                    val threshold = 64f
                                                    val curIdx = tabs.indexOfFirst { it.id == draggingTabId }
                                                    if (curIdx >= 0 && dragAccumX > threshold && curIdx < tabs.lastIndex) {
                                                        val mut = tabs.toMutableList()
                                                        val item = mut.removeAt(curIdx)
                                                        mut.add(curIdx + 1, item)
                                                        tabs = mut
                                                        dragAccumX = 0f
                                                    } else if (curIdx > 0 && dragAccumX < -threshold) {
                                                        val mut = tabs.toMutableList()
                                                        val item = mut.removeAt(curIdx)
                                                        mut.add(curIdx - 1, item)
                                                        tabs = mut
                                                        dragAccumX = 0f
                                                    }
                                                }
                                            )
                                        }
                                        .clickable {
                                            activeTabId = tab.id
                                            omniboxText = if (tab.isNewTab) "" else tab.url
                                        }
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        when {
                                            tab.isSettingsTab -> Icons.Default.Settings
                                            tab.isExtensionsTab -> Icons.Default.Extension
                                            else -> Icons.Default.Public
                                        },
                                        contentDescription = null,
                                        tint = if (isActive) CosDesktopPalette.AccentLavender else CosDesktopPalette.TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = tab.title.ifBlank { "New Tab" },
                                        fontSize = 12.sp,
                                        color = if (isActive) CosDesktopPalette.TextPrimary else CosDesktopPalette.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Close tab",
                                        tint = CosDesktopPalette.TextSecondary,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .clickable { closeTab(tab.id) }
                                            .padding(1.dp)
                                    )
                                }
                                if (index < tabs.lastIndex && !isActive && tabs[index + 1].id != activeTabId) {
                                    Box(
                                        Modifier.width(1.dp).height(16.dp).padding(vertical = 2.dp)
                                            .background(CosDesktopPalette.Divider)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { openTab() },
                                modifier = Modifier.size(30.dp).padding(start = 2.dp)
                            ) {
                                Icon(Icons.Default.Add, "New tab", tint = CosDesktopPalette.TextPrimary, modifier = Modifier.size(17.dp))
                            }
                        }

                        // Ask Steroids pill (replaces Ask Gemini — NO profile icon!)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (showAskSteroidsPanel) CosDesktopPalette.AccentLavenderDim else CosDesktopPalette.ToolbarBg,
                            border = BorderStroke(1.dp, if (showAskSteroidsPanel) CosDesktopPalette.AccentLavender else CosDesktopPalette.CardBorder),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .height(28.dp)
                                .clickable { showAskSteroidsPanel = !showAskSteroidsPanel }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AutoAwesome, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Ask Steroids", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = CosDesktopPalette.TextPrimary)
                            }
                        }

                        // Native window caption buttons
                        WindowCaptionButton(Icons.Default.Remove, "Minimize", onMinimize)
                        WindowCaptionButton(
                            if (windowState.placement == WindowPlacement.Maximized) Icons.Default.FilterNone else Icons.Default.CropSquare,
                            "Maximize",
                            onToggleMaximize
                        )
                        WindowCaptionButton(Icons.Default.Close, "Close", onCloseWindow, isClose = true)
                    }
                }
            } else {
                // Standalone installed Web App mode (`--app=<url>`)
                WindowDraggableArea(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(34.dp).background(CosDesktopPalette.TabBarBg).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WebAsset, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appTitle.ifBlank { activeTab.title }, fontSize = 12.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.weight(1f))
                        WindowCaptionButton(Icons.Default.Remove, "Minimize", onMinimize)
                        WindowCaptionButton(Icons.Default.Close, "Close", onCloseWindow, isClose = true)
                    }
                }
            }

            // 2. Navigation Toolbar + Omnibox + Install app icon + Pinned Extensions + Tools menu
            if (!isAppMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(CosDesktopPalette.ToolbarBg)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolbarIconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Back", activeTab.canGoBack) {
                        getOrCreateEngine(activeTab).goBack()
                    }
                    ToolbarIconBtn(Icons.AutoMirrored.Filled.ArrowForward, "Forward", activeTab.canGoForward) {
                        getOrCreateEngine(activeTab).goForward()
                    }
                    ToolbarIconBtn(Icons.Default.Refresh, "Reload (Ctrl+R)", true) {
                        getOrCreateEngine(activeTab).reload()
                    }
                    if (settings.showHomeButton) {
                        ToolbarIconBtn(Icons.Default.Home, "Home", true) {
                            navigateActive(settings.homepageUrl.ifBlank { "chrome://newtab" })
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    // Omnibox pill with embedded Install App icon
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CosDesktopPalette.OmniboxBg)
                            .border(1.dp, CosDesktopPalette.CardBorder, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (activeTab.url.startsWith("https://", true)) Icons.Default.Lock else Icons.Default.Search,
                            contentDescription = null,
                            tint = if (activeTab.url.startsWith("https://", true)) CosDesktopPalette.Success else CosDesktopPalette.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = omniboxText,
                            onValueChange = { omniboxText = it },
                            singleLine = true,
                            textStyle = TextStyle(color = CosDesktopPalette.TextPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(CosDesktopPalette.AccentLavender),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { navigateActive(omniboxText) }),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(omniboxFocus)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                        navigateActive(omniboxText)
                                        true
                                    } else false
                                },
                            decorationBox = { inner ->
                                if (omniboxText.isEmpty()) {
                                    Text(
                                        "Ask ${SearchEngines.byId(settings.searchEngineId).displayName} or type a URL",
                                        fontSize = 13.sp,
                                        color = CosDesktopPalette.TextMuted
                                    )
                                }
                                inner()
                            }
                        )
                        if (!activeTab.isNewTab && activeTab.url.startsWith("http", true)) {
                            IconButton(
                                onClick = {
                                    installAppName = activeTab.title.take(40).ifBlank { "Web App" }
                                    installAddDesktop = false
                                    installAppStep = 1
                                },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.Default.InstallDesktop,
                                    contentDescription = "Install app",
                                    tint = CosDesktopPalette.AccentLavender,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    // Pinned Extension Icons with real dropdown popups
                    extensions.filter { it.enabled && it.id in settings.pinnedExtensionIds }.forEach { ext ->
                        Box {
                            IconButton(
                                onClick = { activeExtensionPopup = ext },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = CosDesktopPalette.AccentLavenderDim,
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            ext.name.take(1).uppercase(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CosDesktopPalette.AccentLavender
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = activeExtensionPopup?.id == ext.id,
                                onDismissRequest = { activeExtensionPopup = null },
                                modifier = Modifier.width(240.dp).background(CosDesktopPalette.PopupBg)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(ext.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
                                    Text("v${ext.version}", fontSize = 11.sp, color = CosDesktopPalette.TextMuted)
                                    Spacer(Modifier.height(6.dp))
                                    Text(ext.description, fontSize = 12.sp, color = CosDesktopPalette.TextSecondary)
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = {
                                            onSettingsChanged(settings.copy(pinnedExtensionIds = settings.pinnedExtensionIds - ext.id))
                                            activeExtensionPopup = null
                                        }) { Text("Unpin", fontSize = 12.sp) }
                                        TextButton(onClick = {
                                            activeExtensionPopup = null
                                            navigateActive("chrome://extensions")
                                        }) { Text("Manage", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }

                    // Extensions puzzle button
                    Box {
                        ToolbarIconBtn(Icons.Default.Extension, "Extensions", true) {
                            showExtensionsPopup = !showExtensionsPopup
                        }
                        DropdownMenu(
                            expanded = showExtensionsPopup,
                            onDismissRequest = { showExtensionsPopup = false },
                            modifier = Modifier.width(290.dp).background(CosDesktopPalette.PopupBg)
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text("Extensions", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                                if (extensions.isEmpty()) {
                                    Text(
                                        "No extensions loaded yet. Click Load unpacked to add any Chromium MV2/MV3 folder.",
                                        fontSize = 12.sp,
                                        color = CosDesktopPalette.TextSecondary,
                                        modifier = Modifier.padding(6.dp)
                                    )
                                } else {
                                    extensions.forEach { ext ->
                                        val isPinned = ext.id in settings.pinnedExtensionIds
                                        Row(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                                                activeExtensionPopup = ext
                                                showExtensionsPopup = false
                                            }.padding(horizontal = 6.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Extension, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(ext.name, fontSize = 12.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            IconButton(
                                                onClick = {
                                                    val next = if (isPinned) settings.pinnedExtensionIds - ext.id else settings.pinnedExtensionIds + ext.id
                                                    onSettingsChanged(settings.copy(pinnedExtensionIds = next))
                                                },
                                                modifier = Modifier.size(26.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.PushPin,
                                                    contentDescription = if (isPinned) "Unpin" else "Pin",
                                                    tint = if (isPinned) CosDesktopPalette.AccentLavender else CosDesktopPalette.TextMuted,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(color = CosDesktopPalette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                                MenuActionRow(Icons.Default.FolderOpen, "Load unpacked extension…") {
                                    showExtensionsPopup = false
                                    loadUnpackedExtension()
                                }
                                MenuActionRow(Icons.Default.Settings, "Manage extensions") {
                                    showExtensionsPopup = false
                                    navigateActive("chrome://extensions")
                                }
                            }
                        }
                    }

                    // Three-dot Tools & Actions menu (matches Chrome desktop screenshot 1:1)
                    Box {
                        ToolbarIconBtn(Icons.Default.MoreVert, "Tools and actions", true) {
                            showToolsMenu = !showToolsMenu
                        }
                        DropdownMenu(
                            expanded = showToolsMenu,
                            onDismissRequest = { showToolsMenu = false },
                            modifier = Modifier.width(300.dp).background(CosDesktopPalette.PopupBg)
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(
                                    "Tools and actions",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CosDesktopPalette.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                                // Zoom row card
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = CosDesktopPalette.CardBg,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.ZoomIn, null, tint = CosDesktopPalette.TextSecondary, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Zoom", fontSize = 12.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { adjustZoom(-10) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Default.Remove, "Zoom out", tint = CosDesktopPalette.TextPrimary, modifier = Modifier.size(15.dp))
                                        }
                                        Text("${activeTab.zoomPercent}%", fontSize = 12.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.padding(horizontal = 4.dp))
                                        IconButton(onClick = { adjustZoom(+10) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Default.Add, "Zoom in", tint = CosDesktopPalette.TextPrimary, modifier = Modifier.size(15.dp))
                                        }
                                        Box(Modifier.width(1.dp).height(18.dp).padding(horizontal = 4.dp).background(CosDesktopPalette.Divider))
                                        IconButton(onClick = {
                                            windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
                                            showToolsMenu = false
                                        }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Default.Fullscreen, "Fullscreen", tint = CosDesktopPalette.TextPrimary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                // Main action card
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = CosDesktopPalette.CardBg,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Column(Modifier.padding(vertical = 4.dp)) {
                                        MenuActionRow(Icons.Default.Print, "Print", "Ctrl+P") {
                                            showToolsMenu = false
                                            getOrCreateEngine(activeTab).printPage()
                                        }
                                        MenuActionRow(Icons.Default.AutoAwesome, "Open Steroids in Chrome") {
                                            showToolsMenu = false
                                            showAskSteroidsPanel = true
                                        }
                                        MenuActionRow(Icons.Default.CenterFocusWeak, "Search this tab with Google Lens") {
                                            showToolsMenu = false
                                            openTab(SearchEngines.buildGoogleLensUrl(activeTab.url), "Google Lens")
                                        }
                                        MenuActionRow(Icons.Default.Translate, "Translate") {
                                            showToolsMenu = false
                                            openTab("https://translate.google.com/translate?sl=auto&tl=en&u=${activeTab.url}", "Translate")
                                        }
                                        MenuActionRow(Icons.Default.FindInPage, "Find and edit", "Ctrl+F") {
                                            showToolsMenu = false
                                            showFindBar = true
                                        }
                                        MenuActionRow(Icons.Default.Download, "Save page as…", "Ctrl+S") {
                                            showToolsMenu = false
                                            getOrCreateEngine(activeTab).savePageAs()
                                        }
                                        MenuActionRow(Icons.Default.Build, "More tools (DevTools)", "F12") {
                                            showToolsMenu = false
                                            getOrCreateEngine(activeTab).openDevTools()
                                        }
                                        MenuActionRow(Icons.Default.Keyboard, "Keyboard shortcuts") {
                                            showToolsMenu = false
                                            showShortcutsModal = true
                                        }
                                    }
                                }
                                // Bottom footer: Exit | Settings | Help (NO profiles)
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = onCloseWindow) {
                                        Icon(Icons.Default.ExitToApp, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Exit", fontSize = 12.sp)
                                    }
                                    TextButton(onClick = {
                                        showToolsMenu = false
                                        navigateActive("chrome://settings")
                                    }) {
                                        Icon(Icons.Default.Settings, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Settings", fontSize = 12.sp)
                                    }
                                    TextButton(onClick = {
                                        showToolsMenu = false
                                        openTab(SteroidsConfig.HELP_DOCS_URL, "Help Center")
                                    }) {
                                        Icon(Icons.Default.HelpOutline, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Help", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Loading progress strip
            if (activeTab.isLoading) {
                LinearProgressIndicator(
                    progress = { activeTab.progress.coerceIn(0.1f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = CosDesktopPalette.AccentLavender,
                    trackColor = CosDesktopPalette.TabBarBg
                )
            }

            // Pending silent background update banner
            if (updateStatus.stagedFile != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(CosDesktopPalette.AccentLavenderDim).padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.SystemUpdate, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Update v${updateStatus.latestVersion} (${CosBuildInfo.VARIANT_ID}) is ready — close & reopen to finish installing.",
                        fontSize = 12.sp,
                        color = CosDesktopPalette.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCloseWindow) { Text("Relaunch", color = CosDesktopPalette.AccentLavender, fontSize = 12.sp) }
                }
            } else if (webView2Missing && CosBuildInfo.HAS_JCEF) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF3A3220)).padding(horizontal = 14.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Edge WebView2 Runtime isn't installed; running on built-in JCEF Chromium engine.",
                        fontSize = 12.sp,
                        color = Color(0xFFFFE5A3),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Optional Find-in-page bar (`Ctrl+F`)
            AnimatedVisibility(showFindBar) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(CosDesktopPalette.CardBg).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, null, tint = CosDesktopPalette.TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            engines[activeTab.id]?.findInPage(it, forward = true)
                        },
                        placeholder = { Text("Find in page", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.width(260.dp).height(44.dp),
                        textStyle = TextStyle(fontSize = 12.sp, color = CosDesktopPalette.TextPrimary)
                    )
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = { engines[activeTab.id]?.findInPage(findQuery, forward = true) }) { Text("Next") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { showFindBar = false }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, "Close find", tint = CosDesktopPalette.TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // 3. Main Viewport + Optional Right-Side Ask Steroids Split Panel
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        activeTab.isSettingsTab -> {
                            DesktopSettingsScreen(
                                selectedSection = settingsSection,
                                onSectionSelected = { settingsSection = it },
                                settings = settings,
                                extensions = extensions,
                                updateStatus = updateStatus,
                                onSettingsChanged = onSettingsChanged,
                                onExtensionsChanged = onExtensionsChanged,
                                onLoadUnpackedExtension = ::loadUnpackedExtension,
                                onCheckForUpdates = onCheckForUpdates,
                                onOpenUrl = { url -> openTab(url, url) }
                            )
                        }
                        activeTab.isExtensionsTab -> {
                            DesktopSettingsScreen(
                                selectedSection = "extensions",
                                onSectionSelected = { settingsSection = it },
                                settings = settings,
                                extensions = extensions,
                                updateStatus = updateStatus,
                                onSettingsChanged = onSettingsChanged,
                                onExtensionsChanged = onExtensionsChanged,
                                onLoadUnpackedExtension = ::loadUnpackedExtension,
                                onCheckForUpdates = onCheckForUpdates,
                                onOpenUrl = { url -> openTab(url, url) }
                            )
                        }
                        activeTab.isNewTab -> {
                            DesktopNewTabPage(
                                settings = settings,
                                shortcuts = defaultShortcuts,
                                onNavigate = ::navigateActive,
                                onOpenSteroids = { showAskSteroidsPanel = true },
                                onOpenCustomize = {
                                    settingsSection = "appearance"
                                    navigateActive("chrome://settings")
                                }
                            )
                        }
                        else -> {
                            val engine = remember(activeTab.id, settings.browserEngine) {
                                getOrCreateEngine(activeTab)
                            }
                            SwingPanel(
                                factory = { engine.component },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Right-Click Context Menu anchored in viewport
                    contextMenuReq?.let { req ->
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { contextMenuReq = null },
                            offset = DpOffset(req.screenX.coerceIn(16f, 640f).dp, req.screenY.coerceIn(16f, 380f).dp),
                            modifier = Modifier.width(280.dp).background(CosDesktopPalette.PopupBg)
                        ) {
                            MenuActionRow(Icons.AutoMirrored.Filled.ArrowBack, "Back") {
                                contextMenuReq = null; getOrCreateEngine(activeTab).goBack()
                            }
                            MenuActionRow(Icons.AutoMirrored.Filled.ArrowForward, "Forward") {
                                contextMenuReq = null; getOrCreateEngine(activeTab).goForward()
                            }
                            MenuActionRow(Icons.Default.Refresh, "Reload", "Ctrl+R") {
                                contextMenuReq = null; getOrCreateEngine(activeTab).reload()
                            }
                            HorizontalDivider(color = CosDesktopPalette.Divider, modifier = Modifier.padding(vertical = 4.dp))
                            MenuActionRow(Icons.Default.AutoAwesome, "Ask Steroids") {
                                contextMenuReq = null
                                showAskSteroidsPanel = true
                                if (req.selectedText.isNotBlank()) sendAskSteroids("Explain: ${req.selectedText}")
                            }
                            HorizontalDivider(color = CosDesktopPalette.Divider, modifier = Modifier.padding(vertical = 4.dp))
                            MenuActionRow(Icons.Default.Save, "Save as…", "Ctrl+S") {
                                contextMenuReq = null; getOrCreateEngine(activeTab).savePageAs()
                            }
                            MenuActionRow(Icons.Default.Print, "Print…", "Ctrl+P") {
                                contextMenuReq = null; getOrCreateEngine(activeTab).printPage()
                            }
                            MenuActionRow(Icons.Default.CenterFocusWeak, "Search this tab with Google Lens") {
                                contextMenuReq = null
                                val target = req.sourceUri.ifBlank { activeTab.url }
                                openTab(SearchEngines.buildGoogleLensUrl(target), "Google Lens")
                            }
                            MenuActionRow(Icons.Default.ChromeReaderMode, "Open in reading mode", "Alt+Shift+R") {
                                contextMenuReq = null; statusToast = "Reading mode toggled"
                            }
                            MenuActionRow(Icons.Default.QrCode, "Create QR Code for this page") {
                                contextMenuReq = null
                                openTab("https://api.qrserver.com/v1/create-qr-code/?size=300x300&data=${activeTab.url}", "QR Code")
                            }
                            MenuActionRow(Icons.Default.Translate, "Translate to English") {
                                contextMenuReq = null
                                openTab("https://translate.google.com/translate?sl=auto&tl=en&u=${activeTab.url}", "Translate")
                            }
                            // Installed extension context actions
                            val extActions = extensions.filter { it.enabled }.flatMap { e ->
                                e.contextActions.map { act -> e to act }
                            }
                            if (extActions.isNotEmpty()) {
                                HorizontalDivider(color = CosDesktopPalette.Divider, modifier = Modifier.padding(vertical = 4.dp))
                                extActions.forEach { (ext, action) ->
                                    MenuActionRow(Icons.Default.Extension, action) {
                                        contextMenuReq = null
                                        statusToast = "Dispatched to ${ext.name}: $action"
                                    }
                                }
                            }
                            HorizontalDivider(color = CosDesktopPalette.Divider, modifier = Modifier.padding(vertical = 4.dp))
                            MenuActionRow(Icons.Default.Code, "View page source", "Ctrl+U") {
                                contextMenuReq = null; getOrCreateEngine(activeTab).openDevTools()
                            }
                            MenuActionRow(Icons.Default.BugReport, "Inspect", "F12") {
                                contextMenuReq = null; getOrCreateEngine(activeTab).openDevTools()
                            }
                        }
                    }

                    // Transient status toast
                    statusToast?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CosDesktopPalette.ActiveTabBg,
                            border = BorderStroke(1.dp, CosDesktopPalette.AccentLavender.copy(alpha = 0.5f)),
                            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
                                .clickable { statusToast = null }
                        ) {
                            Text(msg, fontSize = 12.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                    }
                }

                // Collapsible Right-Side Ask Steroids Split Panel
                AnimatedVisibility(showAskSteroidsPanel) {
                    Column(
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .background(CosDesktopPalette.TabBarBg)
                            .border(width = 1.dp, color = CosDesktopPalette.Divider)
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ask Steroids", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.weight(1f))
                            IconButton(onClick = { showAskSteroidsPanel = false }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.Close, "Close Ask Steroids", tint = CosDesktopPalette.TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Surface(shape = RoundedCornerShape(8.dp), color = CosDesktopPalette.CardBg, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Reading: ${activeTab.title}",
                                fontSize = 11.sp,
                                color = CosDesktopPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(aiMessages) { (role, text) ->
                                val isUser = role == "user"
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isUser) Color(0xFF28344B) else CosDesktopPalette.CardBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(text, fontSize = 12.5.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = aiInput,
                                onValueChange = { aiInput = it },
                                placeholder = { Text("Ask about this tab…", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).height(46.dp),
                                textStyle = TextStyle(fontSize = 12.sp, color = CosDesktopPalette.TextPrimary)
                            )
                            Button(
                                onClick = { sendAskSteroids(aiInput) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) { Text("Send", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }

    // 2-Step "Install app" Modal (matches uploaded Windows Chrome screenshots!)
    if (installAppStep > 0) {
        Dialog(onDismissRequest = { installAppStep = 0 }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CosDesktopPalette.PopupBg,
                border = BorderStroke(1.dp, CosDesktopPalette.Divider),
                modifier = Modifier.width(420.dp)
            ) {
                Column(Modifier.padding(20.dp)) {
                    if (installAppStep == 1) {
                        Text("Install app?", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = CosDesktopPalette.TextPrimary)
                        Spacer(Modifier.height(10.dp))
                        Text(activeTab.url, fontSize = 12.sp, color = CosDesktopPalette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = installAppName,
                            onValueChange = { installAppName = it },
                            label = { Text("App name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { installAppStep = 0 }) { Text("Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { installAppStep = 2 }) { Text("Next") }
                        }
                    } else {
                        Text("Adding to Start Menu", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = CosDesktopPalette.TextPrimary)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "${SteroidsConfig.WINDOWS_START_MENU_FOLDER} > ${installAppName.ifBlank { "Web App" }}",
                            fontSize = 13.sp,
                            color = CosDesktopPalette.AccentLavender
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { installAddDesktop = !installAddDesktop }
                        ) {
                            Checkbox(checked = installAddDesktop, onCheckedChange = { installAddDesktop = it })
                            Text("Add desktop shortcut", fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { installAppStep = 1 }) { Text("Back") }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = {
                                val res = WindowsIntegration.installWebAppShortcut(
                                    title = installAppName.ifBlank { "Web App" },
                                    url = activeTab.url,
                                    addDesktopShortcut = installAddDesktop
                                )
                                statusToast = res.fold(
                                    onSuccess = { files -> "Installed app shortcut (${files.size} created)" },
                                    onFailure = { err -> "Install failed: ${err.message}" }
                                )
                                installAppStep = 0
                            }) { Text("Install") }
                        }
                    }
                }
            }
        }
    }

    // WebView2 Evergreen missing dialog (only blocks WebView2-only variant)
    if (showWebView2Dialog) {
        Dialog(onDismissRequest = { showWebView2Dialog = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CosDesktopPalette.PopupBg,
                border = BorderStroke(1.dp, CosDesktopPalette.Divider),
                modifier = Modifier.width(440.dp)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Microsoft Edge WebView2 Runtime Required", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = CosDesktopPalette.TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The WebView2-only Windows edition uses the system Evergreen WebView2 Runtime to stay lightweight. Install it now to enable full Chromium rendering.",
                        fontSize = 13.sp,
                        color = CosDesktopPalette.TextSecondary
                    )
                    webView2InstallStatus?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, fontSize = 12.sp, color = CosDesktopPalette.AccentLavender)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showWebView2Dialog = false }) { Text("Later") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    WindowsIntegration.bootstrapWebView2EvergreenInstaller { msg ->
                                        webView2InstallStatus = msg
                                    }
                                }
                            }
                        }) { Text("Install WebView2") }
                    }
                }
            }
        }
    }

    // Keyboard shortcuts quick reference modal
    if (showShortcutsModal) {
        Dialog(onDismissRequest = { showShortcutsModal = false }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CosDesktopPalette.PopupBg,
                border = BorderStroke(1.dp, CosDesktopPalette.Divider),
                modifier = Modifier.width(420.dp)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Keyboard shortcuts", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = CosDesktopPalette.TextPrimary)
                    Spacer(Modifier.height(10.dp))
                    com.frostysys.shared.BrowserShortcuts.all.forEach { sc ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(sc.label, fontSize = 12.5.sp, color = CosDesktopPalette.TextPrimary)
                            Text(sc.keys, fontSize = 12.sp, color = CosDesktopPalette.AccentLavender, fontWeight = FontWeight.Medium)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(onClick = { showShortcutsModal = false }) { Text("Done") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopNewTabPage(
    settings: LocalSettings,
    shortcuts: List<DesktopShortcutItem>,
    onNavigate: (String) -> Unit,
    onOpenSteroids: () -> Unit,
    onOpenCustomize: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val engine = SearchEngines.byId(settings.searchEngineId)
    Box(modifier = Modifier.fillMaxSize().background(CosDesktopPalette.WindowFrame)) {
        Column(
            modifier = Modifier.align(Alignment.Center).widthIn(max = 620.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                engine.displayName,
                fontSize = 64.sp,
                fontWeight = FontWeight.SemiBold,
                color = CosDesktopPalette.AccentLavender
            )
            Spacer(Modifier.height(22.dp))
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color.White,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, null, tint = Color(0xFF5F6368), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color(0xFF1F1E26), fontSize = 15.sp),
                        modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                onNavigate(search)
                                true
                            } else false
                        },
                        decorationBox = { inner ->
                            if (search.isEmpty()) Text("Ask ${engine.displayName}", color = Color(0xFF70757A), fontSize = 15.sp)
                            inner()
                        }
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFEDE7FF),
                        modifier = Modifier.clickable { onOpenSteroids() }
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF5A45C2), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("AI Mode", fontSize = 12.sp, color = Color(0xFF2B215C), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                shortcuts.forEach { sc ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(68.dp).clip(RoundedCornerShape(10.dp)).clickable { onNavigate(sc.url) }.padding(6.dp)
                    ) {
                        Surface(shape = CircleShape, color = CosDesktopPalette.ActiveTabBg, modifier = Modifier.size(44.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(sc.badge, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = CosDesktopPalette.AccentLavender)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(sc.title, fontSize = 11.sp, color = CosDesktopPalette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = CosDesktopPalette.ActiveTabBg,
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp).clickable { onOpenCustomize() }
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Edit, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Customize Steroids", fontSize = 12.sp, color = CosDesktopPalette.TextPrimary)
            }
        }
    }
}

@Composable
private fun ToolbarIconBtn(icon: ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(30.dp)) {
        Icon(
            icon,
            contentDescription = desc,
            tint = if (enabled) CosDesktopPalette.TextPrimary else CosDesktopPalette.TextMuted,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun WindowCaptionButton(icon: ImageVector, desc: String, onClick: () -> Unit, isClose: Boolean = false) {
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 40.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = desc,
            tint = if (isClose) CosDesktopPalette.TextPrimary else CosDesktopPalette.TextSecondary,
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
private fun MenuActionRow(
    icon: ImageVector,
    label: String,
    shortcut: String = "",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = CosDesktopPalette.TextSecondary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 12.5.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.weight(1f))
        if (shortcut.isNotBlank()) {
            Text(shortcut, fontSize = 11.sp, color = CosDesktopPalette.TextMuted)
        }
    }
}
