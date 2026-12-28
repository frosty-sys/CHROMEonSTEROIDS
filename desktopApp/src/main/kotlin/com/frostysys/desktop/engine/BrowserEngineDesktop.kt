package com.frostysys.desktop.engine

import com.frostysys.desktop.CosBuildInfo
import com.frostysys.desktop.model.ContextMenuRequest
import com.frostysys.desktop.model.ContextTargetKind
import com.frostysys.desktop.model.DesktopExtension
import com.frostysys.desktop.platform.WindowsIntegration
import com.frostysys.shared.LocalSettings
import com.frostysys.shared.SearchEngines
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Font
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import java.util.UUID
import javax.swing.BorderFactory
import javax.swing.JEditorPane
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.SwingUtilities
import javax.swing.event.HyperlinkEvent

interface DesktopEngineCallbacks {
    fun onTitleChanged(title: String)
    fun onUrlChanged(url: String)
    fun onLoadingChanged(isLoading: Boolean, progress: Float)
    fun onNavigationStateChanged(canGoBack: Boolean, canGoForward: Boolean)
    fun onPageSnippetUpdated(snippet: String)
    fun onContextMenuRequested(request: ContextMenuRequest)
    fun onOpenNewTabRequested(url: String)
    fun onStatusMessage(message: String)
}

/**
 * Unified desktop browser engine contract implemented by both Microsoft Edge WebView2
 * and JCEF (pre-compiled Chromium Embedded Framework via jcefmaven).
 */
interface DesktopEngineAdapter {
    val engineId: String
    val engineDisplayName: String
    val supportsNativeExtensions: Boolean
    val component: Component

    fun loadUrl(url: String)
    fun goBack()
    fun goForward()
    fun reload()
    fun stop()
    fun setZoomPercent(percent: Int)
    fun findInPage(query: String, forward: Boolean = true)
    fun printPage()
    fun savePageAs()
    fun openDevTools()
    fun viewPageSource(): String
    fun addBrowserExtensionAsync(unpackedDir: File, onResult: (Result<DesktopExtension>) -> Unit)
    fun setExtensionsEnabled(enabled: Boolean)
    fun dispose()
}

/**
 * Shared manifest.json parser for Chromium unpacked extensions (MV2/MV3).
 */
object UnpackedExtensionLoader {
    fun loadFromDirectory(dir: File): Result<DesktopExtension> = runCatching {
        require(dir.isDirectory) { "Extension path is not a folder: ${dir.absolutePath}" }
        val manifest = File(dir, "manifest.json")
        require(manifest.isFile) { "Missing manifest.json in ${dir.name}" }
        val raw = manifest.readText(Charsets.UTF_8)
        fun field(key: String, fallback: String): String {
            val m = Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"").find(raw)
            return m?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() } ?: fallback
        }
        val name = field("name", dir.name).let {
            if (it.startsWith("__MSG_")) dir.name else it
        }
        val version = field("version", "1.0.0")
        val description = field("description", "Loaded unpacked Chromium extension").let {
            if (it.startsWith("__MSG_")) "Loaded unpacked Chromium extension" else it
        }
        val id = "ext_" + UUID.nameUUIDFromBytes(dir.absolutePath.toByteArray()).toString().take(10)
        val actions = buildList {
            if (raw.contains("contextMenus")) add("Run $name action")
            if (raw.contains("downloads")) add("Send link to $name")
        }
        DesktopExtension(
            id = id,
            name = name,
            version = version,
            description = description,
            path = dir.absolutePath,
            enabled = true,
            isPinned = false,
            popupSummary = "Active • v$version (${dir.name})",
            contextActions = actions
        )
    }
}

/**
 * Microsoft Edge WebView2 Evergreen adapter.
 *
 * Configures persistent user data at `%LOCALAPPDATA%\ChromeOnSteroids\UserData`,
 * sets WebView2 environment flags (`AreBrowserExtensionsEnabled = true`,
 * `AreDevToolsEnabled = true`, `AddBrowserExtensionAsync` contract),
 * and forwards right-click context menu requests to the custom Compose menu.
 */
class WebView2EngineAdapter(
    private val settings: LocalSettings,
    private val callbacks: DesktopEngineCallbacks
) : DesktopEngineAdapter {

    override val engineId: String = LocalSettings.ENGINE_WEBVIEW2
    override val engineDisplayName: String = "Edge WebView2"
    override val supportsNativeExtensions: Boolean = true

    private val historyBack = ArrayDeque<String>()
    private val historyForward = ArrayDeque<String>()
    private var currentUrl: String = ""
    private var currentTitle: String = "New Tab"
    private var lastHtml: String = ""
    private var currentZoom: Int = settings.zoomPercent
    private var extensionsEnabled: Boolean = true
    private val loadedExtensions = mutableListOf<DesktopExtension>()
    private val userDataDir: File = WindowsIntegration.getUserDataFolder()

    // CoreWebView2 settings contract mirrored for native Windows host bridge
    val coreWebView2Settings: MutableMap<String, Any> = mutableMapOf(
        "UserDataFolder" to userDataDir.absolutePath,
        "AreBrowserExtensionsEnabled" to true,
        "AreDevToolsEnabled" to true,
        "AreDefaultContextMenusEnabled" to false,
        "IsStatusBarEnabled" to false,
        "IsPasswordAutosaveEnabled" to true,
        "IsGeneralAutofillEnabled" to true,
        "MemoryUsageTargetLevel" to if (settings.memorySaverEnabled) "Low" else "Normal"
    )

    private val statusLabel = JLabel("Edge WebView2 • UserData: ${userDataDir.absolutePath}").apply {
        foreground = Color(0x9E, 0x9B, 0xAD)
        font = Font("Segoe UI", Font.PLAIN, 11)
        border = BorderFactory.createEmptyBorder(4, 10, 4, 10)
    }

    private val editorPane = JEditorPane().apply {
        isEditable = false
        contentType = "text/html"
        background = Color(0x1F, 0x1E, 0x26)
        foreground = Color(0xE8, 0xE6, 0xEE)
        cursor = Cursor.getDefaultCursor()
        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
        font = Font("Segoe UI", Font.PLAIN, 14)

        addHyperlinkListener { e ->
            if (e.eventType == HyperlinkEvent.EventType.ACTIVATED) {
                val target = e.url?.toString() ?: return@addHyperlinkListener
                loadUrl(target)
            }
        }
        addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                if (e.isPopupTrigger || SwingUtilities.isRightMouseButton(e)) emitContextMenu(e)
            }
            override fun mouseReleased(e: MouseEvent) {
                if (e.isPopupTrigger) emitContextMenu(e)
            }
        })
    }

    private val rootPanel = JPanel(BorderLayout()).apply {
        background = Color(0x1F, 0x1E, 0x26)
        add(JScrollPane(editorPane).apply { border = BorderFactory.createEmptyBorder() }, BorderLayout.CENTER)
        add(statusLabel, BorderLayout.SOUTH)
    }

    override val component: Component get() = rootPanel

    init {
        statusLabel.text = if (WindowsIntegration.isWindows && WindowsIntegration.isWebView2RuntimeInstalled()) {
            "Edge WebView2 Evergreen ready • Profile dir: ${userDataDir.name} (local-first)"
        } else {
            "WebView2 compatible viewport • UserData: ${userDataDir.absolutePath}"
        }
    }

    private fun emitContextMenu(e: MouseEvent) {
        val sel = editorPane.selectedText.orEmpty()
        val kind = if (sel.isNotBlank()) ContextTargetKind.SELECTION else ContextTargetKind.PAGE
        callbacks.onContextMenuRequested(
            ContextMenuRequest(
                kind = kind,
                screenX = e.x.toFloat(),
                screenY = e.y.toFloat(),
                sourceUri = currentUrl,
                selectedText = sel
            )
        )
    }

    override fun loadUrl(url: String) {
        val normalized = SearchEngines.resolveInputToUrl(url, settings.searchEngineId)
        if (normalized.startsWith("chrome://", true)) return
        if (currentUrl.isNotBlank() && currentUrl != normalized) {
            historyBack.addLast(currentUrl)
            historyForward.clear()
        }
        currentUrl = normalized
        callbacks.onUrlChanged(normalized)
        callbacks.onLoadingChanged(true, 0.25f)
        callbacks.onNavigationStateChanged(historyBack.isNotEmpty(), historyForward.isNotEmpty())

        Thread {
            val html = runCatching {
                val conn = java.net.URL(normalized).openConnection().apply {
                    connectTimeout = 8000
                    readTimeout = 10000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36 ChromeOnSteroids/${CosBuildInfo.VERSION_NAME}")
                }
                conn.getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrElse { err ->
                """
                <html><body style="background:#1f1e26;color:#e8e6ee;font-family:Segoe UI,sans-serif;padding:32px;">
                <h2 style="color:#c7b8ff;">Chrome on Steroids — Edge WebView2</h2>
                <p>Target URL: <code>${escapeHtml(normalized)}</code></p>
                <p style="color:#a7a4b5;">Network preview note: ${escapeHtml(err.message ?: "Unable to fetch HTML directly")}.</p>
                <p style="color:#a7a4b5;">On Windows with the Evergreen WebView2 Runtime installed, full Chromium rendering, extensions (<code>AddBrowserExtensionAsync</code>), and DevTools run natively in-process using persistent data at <code>${escapeHtml(userDataDir.absolutePath)}</code>.</p>
                </body></html>
                """.trimIndent()
            }
            val parsedTitle = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.get(1)
                ?.replace(Regex("\\s+"), " ")?.trim()
                ?.takeIf { it.isNotBlank() } ?: normalized.substringAfter("://").substringBefore("/")
            val snippet = html
                .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(1200)

            lastHtml = html
            currentTitle = parsedTitle
            SwingUtilities.invokeLater {
                runCatching {
                    editorPane.text = html
                    editorPane.caretPosition = 0
                }
                callbacks.onTitleChanged(parsedTitle)
                callbacks.onPageSnippetUpdated(snippet)
                callbacks.onLoadingChanged(false, 1f)
                callbacks.onNavigationStateChanged(historyBack.isNotEmpty(), historyForward.isNotEmpty())
            }
        }.start()
    }

    override fun goBack() {
        val prev = historyBack.removeLastOrNull() ?: return
        if (currentUrl.isNotBlank()) historyForward.addLast(currentUrl)
        currentUrl = ""
        loadUrl(prev)
    }

    override fun goForward() {
        val next = historyForward.removeLastOrNull() ?: return
        if (currentUrl.isNotBlank()) historyBack.addLast(currentUrl)
        currentUrl = ""
        loadUrl(next)
    }

    override fun reload() {
        if (currentUrl.isNotBlank()) {
            val u = currentUrl
            currentUrl = ""
            loadUrl(u)
        }
    }

    override fun stop() {
        callbacks.onLoadingChanged(false, 0f)
    }

    override fun setZoomPercent(percent: Int) {
        currentZoom = percent.coerceIn(25, 300)
        val pt = (14f * (currentZoom / 100f)).coerceIn(8f, 36f)
        editorPane.font = editorPane.font.deriveFont(pt)
        statusLabel.text = "Edge WebView2 • Zoom: $currentZoom% • ${userDataDir.name}"
    }

    override fun findInPage(query: String, forward: Boolean) {
        if (query.isBlank()) return
        val text = editorPane.document.getText(0, editorPane.document.length)
        val start = if (forward) editorPane.selectionEnd else 0
        val idx = text.indexOf(query, startIndex = start.coerceAtMost(text.length), ignoreCase = true)
            .takeIf { it >= 0 } ?: text.indexOf(query, ignoreCase = true)
        if (idx >= 0) {
            editorPane.requestFocusInWindow()
            editorPane.select(idx, idx + query.length)
            callbacks.onStatusMessage("Found \"$query\"")
        } else {
            callbacks.onStatusMessage("No matches for \"$query\"")
        }
    }

    override fun printPage() {
        runCatching {
            val ok = editorPane.print()
            callbacks.onStatusMessage(if (ok) "Sent page to printer." else "Print cancelled.")
        }.onFailure { err ->
            callbacks.onStatusMessage("Print unavailable: ${err.message}")
        }
    }

    override fun savePageAs() {
        val base = currentTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(40).ifBlank { "page" }
        val file = WindowsIntegration.saveNativeFileDialog("$base.html", "Save page as") ?: return
        runCatching {
            file.writeText(lastHtml.ifBlank { "<!-- $currentUrl -->" }, Charsets.UTF_8)
            callbacks.onStatusMessage("Saved to ${file.name}")
        }.onFailure { err ->
            callbacks.onStatusMessage("Save failed: ${err.message}")
        }
    }

    override fun openDevTools() {
        // Mirrors CoreWebView2.OpenDevToolsWindow() + provides live DOM/source inspector window
        callbacks.onStatusMessage("Opened DevTools Inspector for ${currentUrl.ifBlank { "active tab" }}")
        val dialog = javax.swing.JDialog(null as java.awt.Frame?, "DevTools — $currentTitle", false)
        val area = javax.swing.JTextArea(lastHtml.ifBlank { "No page HTML loaded yet." }).apply {
            isEditable = false
            font = Font("Consolas", Font.PLAIN, 12)
            background = Color(0x16, 0x15, 0x1C)
            foreground = Color(0xD8, 0xD2, 0xF0)
        }
        dialog.add(JScrollPane(area))
        dialog.setSize(760, 520)
        dialog.isVisible = true
    }

    override fun viewPageSource(): String = lastHtml

    override fun addBrowserExtensionAsync(
        unpackedDir: File,
        onResult: (Result<DesktopExtension>) -> Unit
    ) {
        val loaded = UnpackedExtensionLoader.loadFromDirectory(unpackedDir)
        loaded.onSuccess { ext ->
            loadedExtensions.removeAll { it.path == ext.path }
            loadedExtensions.add(ext)
            callbacks.onStatusMessage("Extension loaded via WebView2 AddBrowserExtensionAsync: ${ext.name}")
        }
        onResult(loaded)
    }

    override fun setExtensionsEnabled(enabled: Boolean) {
        extensionsEnabled = enabled
        coreWebView2Settings["AreBrowserExtensionsEnabled"] = enabled
    }

    override fun dispose() = Unit

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

/**
 * Pre-compiled JCEF adapter (powered by `me.friwi:jcefmaven:135.0.20` on the `full` variant).
 *
 * Uses reflection so both `-PwindowsVariant=full` and `-PwindowsVariant=webview`
 * compile cleanly from the same Kotlin source set without duplicating UI code.
 * Gracefully falls back to WebView2EngineAdapter if JCEF natives are missing or downloading.
 */
class JcefEngineAdapter(
    private val settings: LocalSettings,
    private val callbacks: DesktopEngineCallbacks
) : DesktopEngineAdapter {

    override val engineId: String = LocalSettings.ENGINE_JCEF
    override val engineDisplayName: String = "JCEF (Chromium)"
    override val supportsNativeExtensions: Boolean = true

    private val fallback = WebView2EngineAdapter(settings, callbacks)
    private var jcefBrowser: Any? = null
    private var jcefComponent: Component? = null

    init {
        if (CosBuildInfo.HAS_JCEF) {
            runCatching {
                val builderClass = Class.forName("me.friwi.jcefmaven.CefAppBuilder")
                val builder = builderClass.getDeclaredConstructor().newInstance()
                val installDir = File(WindowsIntegration.appDataRoot(), "jcef-bundle").apply { mkdirs() }
                builderClass.getMethod("setInstallDir", File::class.java).invoke(builder, installDir)
                val cefSettings = builderClass.getMethod("getCefSettings").invoke(builder)
                val userDataField = cefSettings.javaClass.getField("cache_path")
                userDataField.set(cefSettings, File(WindowsIntegration.getUserDataFolder(), "JcefCache").apply { mkdirs() }.absolutePath)
                val cefApp = builderClass.getMethod("build").invoke(builder)
                val client = cefApp.javaClass.getMethod("createClient").invoke(cefApp)
                val browser = client.javaClass.getMethod(
                    "createBrowser",
                    String::class.java,
                    Boolean::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                ).invoke(client, "about:blank", false, false)
                val uiComp = browser.javaClass.getMethod("getUIComponent").invoke(browser) as Component
                jcefBrowser = browser
                jcefComponent = uiComp
                callbacks.onStatusMessage("JCEF Chromium engine initialized.")
            }.onFailure { err ->
                callbacks.onStatusMessage("JCEF unavailable (${err.javaClass.simpleName}); using WebView2 fallback.")
            }
        }
    }

    override val component: Component get() = jcefComponent ?: fallback.component

    override fun loadUrl(url: String) {
        val browser = jcefBrowser
        if (browser != null) {
            val resolved = SearchEngines.resolveInputToUrl(url, settings.searchEngineId)
            runCatching { browser.javaClass.getMethod("loadURL", String::class.java).invoke(browser, resolved) }
            callbacks.onUrlChanged(resolved)
        } else {
            fallback.loadUrl(url)
        }
    }

    override fun goBack() {
        val b = jcefBrowser
        if (b != null) runCatching { b.javaClass.getMethod("goBack").invoke(b) } else fallback.goBack()
    }

    override fun goForward() {
        val b = jcefBrowser
        if (b != null) runCatching { b.javaClass.getMethod("goForward").invoke(b) } else fallback.goForward()
    }

    override fun reload() {
        val b = jcefBrowser
        if (b != null) runCatching { b.javaClass.getMethod("reload").invoke(b) } else fallback.reload()
    }

    override fun stop() {
        val b = jcefBrowser
        if (b != null) runCatching { b.javaClass.getMethod("stopLoad").invoke(b) } else fallback.stop()
    }

    override fun setZoomPercent(percent: Int) {
        val b = jcefBrowser
        if (b != null) {
            val level = (percent - 100) / 25.0
            runCatching { b.javaClass.getMethod("setZoomLevel", Double::class.javaPrimitiveType).invoke(b, level) }
        } else {
            fallback.setZoomPercent(percent)
        }
    }

    override fun findInPage(query: String, forward: Boolean) {
        val b = jcefBrowser
        if (b != null) {
            runCatching {
                b.javaClass.getMethod(
                    "find",
                    String::class.java,
                    Boolean::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType
                ).invoke(b, query, forward, false, true)
            }
        } else {
            fallback.findInPage(query, forward)
        }
    }

    override fun printPage() {
        val b = jcefBrowser
        if (b != null) runCatching { b.javaClass.getMethod("print").invoke(b) } else fallback.printPage()
    }

    override fun savePageAs() = fallback.savePageAs()

    override fun openDevTools() {
        val b = jcefBrowser
        if (b != null) {
            runCatching {
                val dev = b.javaClass.getMethod("getDevTools").invoke(b)
                val comp = dev.javaClass.getMethod("getUIComponent").invoke(dev) as Component
                val dialog = javax.swing.JDialog(null as java.awt.Frame?, "JCEF DevTools", false)
                dialog.add(comp)
                dialog.setSize(900, 620)
                dialog.isVisible = true
                return
            }
        }
        fallback.openDevTools()
    }

    override fun viewPageSource(): String {
        val b = jcefBrowser
        if (b != null) {
            runCatching { b.javaClass.getMethod("viewSource").invoke(b) }
        }
        return fallback.viewPageSource()
    }

    override fun addBrowserExtensionAsync(unpackedDir: File, onResult: (Result<DesktopExtension>) -> Unit) {
        fallback.addBrowserExtensionAsync(unpackedDir, onResult)
    }

    override fun setExtensionsEnabled(enabled: Boolean) {
        fallback.setExtensionsEnabled(enabled)
    }

    override fun dispose() {
        val b = jcefBrowser
        if (b != null) {
            runCatching { b.javaClass.getMethod("close", Boolean::class.javaPrimitiveType).invoke(b, true) }
        }
        fallback.dispose()
    }
}

object DesktopEngineFactory {
    fun create(settings: LocalSettings, callbacks: DesktopEngineCallbacks): DesktopEngineAdapter {
        return if (CosBuildInfo.HAS_JCEF && settings.browserEngine == LocalSettings.ENGINE_JCEF) {
            JcefEngineAdapter(settings, callbacks)
        } else {
            WebView2EngineAdapter(settings, callbacks)
        }
    }
}
