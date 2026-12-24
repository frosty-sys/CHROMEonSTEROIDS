package com.frostysys.ui.tv

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.frostysys.BuildConfig
import com.frostysys.MainActivity
import com.frostysys.R
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.RnaScreenRecorderManager
import com.frostysys.ui.theme.AppFontManager
import com.frostysys.util.RnaNetworkPolicy
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Embedded HTTP/1.1 + RFC 6455 WebSocket Server (Port 49215) hosting the pure HTML/CSS/JS
 * RNA Web Companion so any phone/tablet on the same Wi-Fi/Hotspot can scan the TV QR code
 * and immediately use the full TV Remote, Xbox/PSP Gamepad, Tools/ADB Workspace, & APK Install.
 */
object RnaWebCompanionServer {

    private const val WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    private val BUNDLED_LATEST_RELEASE_NOTES = """
# 🚀✨ RNA. TV — v4.2.4 "Updater Fixes, Cross-App Remote, Clean HDMI Selector & Ultra Lite 1:1 Parity" Release

<!-- SUMMARY_START -->
> **RNA. TV v4.2.4 fixes mirror SHA-256 verification and RNA Plugin install bounce-back, adds SHA-256 & signing certificate override warnings, adds Plugin reminder backoff and notification toggles, fixes Tools screen recording stop/transfer, makes remote control work reliably across all apps, cleans up the HDMI input selector, moves Auto-load Wallpapers to the Wallpapers tab, upgrades Ultra Lite Mode's pure-XML Control Panel and About screen to 1:1 visual parity (zero Compose), and adds 5 new Help Center guides (while keeping RNA Plugin at v0.04).**
<!-- SUMMARY_END -->

---

## 📦 Downloads

| Asset | File | Notes |
| :--- | :--- | :--- |
| 📱 **GitHub Release APK** | [`RNA-v4.2.4-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4-github.apk) | Main launcher with verified in-app auto updates |
| 🛡️ **RNA Plugin APK** | [`RNA-Plugin-v0.04-github.apk`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-Plugin-v0.04-github.apk) | Optional pure-Java failsafe HOME launcher (v0.04) |
| 📂 **Source Code Archive** | [`RNA-v4.2.4.source-code.zip`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4.source-code.zip) | Full repository snapshot |
| 🔐 **SHA-256 Checksums** | [`SHA256SUMS.txt`](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/SHA256SUMS.txt) | Verify APK & archive integrity |

**[⬇️ Download RNA. TV APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4-github.apk)** · **[🛡️ Download RNA Plugin APK](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-Plugin-v0.04-github.apk)** · **[📂 Source Code](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/RNA-v4.2.4.source-code.zip)** · **[🔐 Checksums](https://github.com/frosty-sys/rnatv/releases/download/v4.2.4/SHA256SUMS.txt)**

---

## 🌟 At a Glance

| Area | Headline Fix | Modes |
| :--- | :--- | :--- |
| 🔐 **Updater & SHA-256** | Fixes mirror checksum lookup, adds SHA-256 toggle & cert override warning | Updates & More Apps |
| 🛡️ **Plugin & Reminders** | Fixes install bounce-back, adds 1→2→4→8d snooze & notification toggles | TV & Companion |
| 🎥 **Screen Record & Remote** | Fixes authenticated MP4 stop/transfer & cross-app remote key dispatch | Mobile Tools & Remote |
| 📺 **HDMI & Wallpaper** | Hides raw IDs, adds Hide/Restore, moves Auto-load Wallpapers to Wallpapers | Control Panel & Inputs |
| ⚡ **Ultra Lite 1:1** | Pure-XML Control Panel & About screen, softer borders, solid backdrop OFF | Ultra Lite Mode |

---

## 📋 Upgrade & Compatibility Notes

- **✅ Direct Upgrade**: Install over your existing RNA. TV installation. All profiles, layouts, bookmarks, paired remotes, and settings are preserved.
- **📱 Version Info**: `RNA. TV v4.2.4` (`versionCode 424`) • `RNA Plugin v0.04` (`versionCode 4`) • Android 6.0+ (API 23+).
- **💬 Feedback & Security**: Report issues privately via [GitHub Security Advisories](https://github.com/frosty-sys/rnatv/security/advisories).
    """

    private const val MAX_WS_CLIENTS = 8
    private const val MAX_HTTP_THREADS = 16
    private const val MAX_HTTP_QUEUE = 32

    private val threadCounter = AtomicInteger(1)
    private val wsClients = CopyOnWriteArraySet<WsClientHandle>()

    private class WsClientHandle(
        val isActive: () -> Boolean,
        val pushStatus: () -> Unit
    )

    @Volatile
    private var started = false
    private var serverSocket: ServerSocket? = null
    private val acceptExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "rna-web-accept").apply { isDaemon = true }
    }
    private val clientPool = ThreadPoolExecutor(
        2,
        MAX_HTTP_THREADS,
        30L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue<Runnable>(MAX_HTTP_QUEUE)
    ) { r ->
        Thread(r, "rna-web-client-${threadCounter.getAndIncrement()}").apply { isDaemon = true }
    }
    private val wsTickerExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "rna-ws-ticker").apply { isDaemon = true }
    }
    @Volatile
    private var wsTickerStarted = false
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var cachedLogoPng: ByteArray? = null

    private fun ensureWsTickerStarted() {
        if (wsTickerStarted) return
        synchronized(this) {
            if (wsTickerStarted) return
            wsTickerStarted = true
            wsTickerExecutor.scheduleAtFixedRate({
                try {
                    if (wsClients.isEmpty()) return@scheduleAtFixedRate
                    for (handle in wsClients) {
                        if (!handle.isActive()) {
                            wsClients.remove(handle)
                            continue
                        }
                        runCatching { handle.pushStatus() }
                    }
                } catch (_: Exception) {
                }
            }, 2L, 2L, TimeUnit.SECONDS)
        }
    }

    fun ensureStarted(context: Context) {
        if (started) return
        val appCtx = context.applicationContext
        synchronized(this) {
            if (started) return
            started = true
            ensureWsTickerStarted()
            acceptExecutor.execute {
                try {
                    val server = ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(RnaControllerNetworkBridge.WEB_COMPANION_PORT))
                    }
                    serverSocket = server
                    while (started && !server.isClosed) {
                        val socket = server.accept()
                        try {
                            clientPool.execute { handleHttpClient(appCtx, socket) }
                        } catch (_: RejectedExecutionException) {
                            runCatching {
                                socket.getOutputStream().use { os ->
                                    writeEmptyResponse(os, 503, "Service Unavailable")
                                }
                            }
                            runCatching { socket.close() }
                        }
                    }
                } catch (_: Exception) {
                    started = false
                }
            }
        }
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val contentLength: Long
    )

    private data class PendingAgentCmd(
        val command: String,
        val createdAtMs: Long = System.currentTimeMillis()
    )
    private val pendingAgentConfirmations = java.util.concurrent.ConcurrentHashMap<String, PendingAgentCmd>()

    private fun extractBearerToken(req: HttpRequest): String {
        val auth = req.headers["authorization"].orEmpty().trim()
        if (auth.startsWith("Bearer ", ignoreCase = true)) {
            return auth.substring(7).trim()
        }
        // RNA-05: Never accept bearer tokens in URL query parameters
        return ""
    }

    private fun getBoundLocalHosts(): Set<String> {
        val out = mutableSetOf("127.0.0.1", "localhost", "::1")
        runCatching {
            val ifaces = java.net.NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val nif = ifaces.nextElement()
                if (!nif.isUp) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val host = addrs.nextElement().hostAddress?.substringBefore('%')?.lowercase(Locale.US)
                    if (!host.isNullOrBlank()) out.add(host)
                }
            }
        }
        return out
    }

    private fun isHostHeaderAllowed(req: HttpRequest): Boolean {
        val rawHost = req.headers["host"].orEmpty().trim().lowercase(Locale.US)
        if (rawHost.isEmpty()) return false
        val hostOnly = if (rawHost.startsWith("[")) {
            rawHost.substringAfter("[").substringBefore("]")
        } else {
            rawHost.substringBefore(":")
        }
        val portPart = if (rawHost.startsWith("[")) {
            rawHost.substringAfter("]:", "")
        } else if (rawHost.contains(":")) {
            rawHost.substringAfter(":")
        } else ""
        if (portPart.isNotEmpty() && portPart != RnaControllerNetworkBridge.WEB_COMPANION_PORT.toString()) return false
        return hostOnly in getBoundLocalHosts()
    }

    private fun isSameOriginAllowed(req: HttpRequest): Boolean {
        if (!isHostHeaderAllowed(req)) return false
        val origin = req.headers["origin"].orEmpty().trim()
        if (origin.isEmpty()) return true
        val host = req.headers["host"].orEmpty().trim()
        val originHostPort = runCatching {
            val u = java.net.URI(origin)
            val h = u.host?.lowercase(Locale.US).orEmpty()
            if (u.port > 0) "$h:${u.port}" else h
        }.getOrDefault("")
        if (originHostPort.isEmpty()) return false
        // RNA-05: Strict Origin == Host match (no wildcard RFC1918 cross-origin bypass)
        return originHostPort.equals(host, ignoreCase = true)
    }

    private fun handleHttpClient(context: Context, socket: Socket) {
        try {
            if (!RnaNetworkPolicy.isPrivateLanAddress(socket.inetAddress)) {
                socket.close()
                return
            }
            socket.tcpNoDelay = true
            socket.soTimeout = 180_000
            val input = BufferedInputStream(socket.getInputStream(), 32 * 1024)
            val output = socket.getOutputStream()

            val req = parseHttpHeader(input) ?: return
            if (!isHostHeaderAllowed(req)) {
                writeJsonResponse(output, 403, JSONObject().put("status", "FORBIDDEN").put("error", "Invalid Host header."))
                return
            }
            val upgradeHeader = req.headers["upgrade"].orEmpty()
            if (req.path == "/ws" && upgradeHeader.equals("websocket", ignoreCase = true)) {
                if (!isSameOriginAllowed(req)) {
                    writeJsonResponse(output, 403, JSONObject().put("status", "FORBIDDEN"))
                    return
                }
                // RNA-05: Authenticate via first WebSocket frame (`{"type":"AUTH","token":"..."}`) within 5s
                val headerToken = extractBearerToken(req)
                val preAuthed = headerToken.isNotBlank() && RnaControllerNetworkBridge.verifyBearerToken(headerToken)
                handleWebSocketSession(socket, input, output, req.headers, preAuthed)
                return
            }

            if (req.method == "OPTIONS") {
                if (!isSameOriginAllowed(req)) {
                    writeEmptyResponse(output, 403, "Forbidden")
                } else {
                    writeEmptyResponse(output, 204, "No Content")
                }
                return
            }

            if (req.method == "POST" && !isSameOriginAllowed(req)) {
                writeJsonResponse(output, 403, JSONObject().put("status", "FORBIDDEN").put("error", "Cross-origin request blocked."))
                return
            }

            val isPublicRoute = (req.method == "GET" && (
                req.path == "/" ||
                    req.path == "/index.html" ||
                    req.path == "/styles.css" ||
                    req.path == "/app.js" ||
                    req.path == "/logo.png" ||
                    (req.path.startsWith("/fonts/") && req.path.endsWith(".ttf")) ||
                    req.path == "/api/bootstrap" ||
                    req.path == "/api/install/info" ||
                    req.path == "/api/install/rna.apk"
                )) || (req.method == "POST" && req.path == "/api/pair")

            if (!isPublicRoute) {
                val token = extractBearerToken(req)
                if (!RnaControllerNetworkBridge.verifyBearerToken(token)) {
                    writeJsonResponse(
                        output,
                        401,
                        JSONObject()
                            .put("status", "UNAUTHORIZED")
                            .put("error", "Pairing required. Enter the 6-character code shown on TV.")
                    )
                    return
                }
            }

            when {
                req.method == "GET" && (req.path == "/" || req.path == "/index.html") -> {
                    serveAsset(context, output, "web_companion/index.html", "text/html; charset=utf-8")
                }
                req.method == "GET" && req.path == "/styles.css" -> {
                    serveAsset(context, output, "web_companion/styles.css", "text/css; charset=utf-8")
                }
                req.method == "GET" && req.path == "/app.js" -> {
                    serveAsset(context, output, "web_companion/app.js", "application/javascript; charset=utf-8")
                }
                req.method == "GET" && req.path == "/logo.png" -> {
                    val png = getOrRenderLogoPng(context)
                    if (png != null) {
                        writeBytesResponse(output, 200, "image/png", png, cacheControl = "public, max-age=86400")
                    } else {
                        writeEmptyResponse(output, 404, "Not Found")
                    }
                }
                req.method == "GET" && req.path.startsWith("/fonts/") && req.path.endsWith(".ttf") -> {
                    val fontId = req.path.removePrefix("/fonts/").removeSuffix(".ttf")
                    serveFontTtf(context, output, fontId)
                }
                req.method == "GET" && req.path == "/api/bootstrap" -> {
                    val isAuthed = RnaControllerNetworkBridge.verifyBearerToken(extractBearerToken(req))
                    handleBootstrap(context, output, isAuthed)
                }
                req.method == "POST" && req.path == "/api/pair" -> {
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    if (RnaControllerNetworkBridge.isPairingLockedOut(senderIp)) {
                        writeJsonResponse(
                            output,
                            429,
                            JSONObject()
                                .put("status", "LOCKED_OUT")
                                .put("retryAfterSeconds", RnaControllerNetworkBridge.remainingLockoutSeconds(senderIp))
                                .put("error", "Too many failed attempts. Wait ${RnaControllerNetworkBridge.remainingLockoutSeconds(senderIp)}s.")
                        )
                        return
                    }
                    val body = readBodyJson(input, req.contentLength)
                    val pin = body.optString("pin").trim().uppercase(Locale.US)
                    val deviceId = body.optString("deviceId").trim().ifBlank { java.util.UUID.randomUUID().toString() }
                    val deviceName = body.optString("deviceName", "Web Remote").ifBlank { "Web Remote" }.take(24)
                    val mode = RnaPhoneControllerMode.fromId(body.optString("mode"))
                    val assignedSlot = RnaControllerNetworkBridge.validatePinAndAssignSlot(
                        pin = pin,
                        deviceId = deviceId,
                        deviceName = deviceName,
                        ipAddress = senderIp,
                        mode = mode
                    )
                    val statusCode: Int
                    val resp = if (assignedSlot != null) {
                        statusCode = 200
                        val token = RnaControllerNetworkBridge.issueAndStoreBearerToken(deviceId)
                        RnaControllerNetworkBridge.saveTrustedController(deviceId, deviceName)
                        RnaControllerNetworkBridge.buildSuccessHandshakeJson(assignedSlot, token)
                    } else if (RnaControllerNetworkBridge.isPairingLockedOut(senderIp)) {
                        statusCode = 429
                        JSONObject()
                            .put("status", "LOCKED_OUT")
                            .put("retryAfterSeconds", RnaControllerNetworkBridge.remainingLockoutSeconds(senderIp))
                            .put("error", "Too many failed attempts. Wait ${RnaControllerNetworkBridge.remainingLockoutSeconds(senderIp)}s.")
                    } else if (RnaControllerNetworkBridge.connectedControllers.value.size >= RnaControllerNetworkBridge.MAX_CONTROLLERS) {
                        statusCode = 200
                        JSONObject().put("status", "FULL")
                    } else {
                        statusCode = 200
                        JSONObject().put("status", "INVALID_PIN")
                    }
                    writeJsonResponse(output, statusCode, resp)
                }
                req.method == "POST" && req.path == "/api/reconnect" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    val deviceId = body.optString("deviceId")
                    val deviceName = body.optString("deviceName", "Web Remote").ifBlank { "Web Remote" }.take(24)
                    val mode = RnaPhoneControllerMode.fromId(body.optString("mode"))
                    val token = extractBearerToken(req)
                    val resp = if (RnaControllerNetworkBridge.isTrustedController(deviceId) &&
                        RnaControllerNetworkBridge.verifyBearerToken(token, deviceId)
                    ) {
                        val slot = RnaControllerNetworkBridge.assignOrReuseSlotForTrustedDevice(
                            deviceId = deviceId,
                            deviceName = deviceName,
                            ipAddress = senderIp,
                            mode = mode
                        )
                        if (slot != null) {
                            RnaControllerNetworkBridge.buildSuccessHandshakeJson(slot, token)
                        } else {
                            JSONObject().put("status", "FULL")
                        }
                    } else {
                        JSONObject().put("status", "UNPAIRED")
                    }
                    writeJsonResponse(output, 200, resp)
                }
                req.method == "POST" && req.path == "/api/controller/info" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val deviceId = body.optString("deviceId")
                    val deviceName = body.optString("deviceName", "Web Remote")
                    val mode = RnaPhoneControllerMode.fromId(body.optString("mode"))
                    RnaControllerNetworkBridge.updateControllerNameAndMode(deviceId, deviceName, mode)
                    writeJsonResponse(output, 200, JSONObject().put("status", "OK"))
                }
                req.method == "POST" && req.path == "/api/disconnect" -> {
                    val body = readBodyJson(input, req.contentLength)
                    RnaControllerNetworkBridge.disconnectController(body.optString("deviceId"))
                    writeJsonResponse(output, 200, JSONObject().put("status", "OK"))
                }
                req.method == "GET" && req.path == "/api/apps" -> {
                    val arr = JSONArray()
                    RnaControllerNetworkBridge.exportedTvAppsCache.forEach { app ->
                        arr.put(JSONObject().apply {
                            put("packageName", app.packageName)
                            put("title", app.title)
                            put("iconBase64", app.iconBase64)
                            put("isRnaWebApp", app.isRnaWebApp)
                        })
                    }
                    writeJsonResponse(output, 200, JSONObject().put("apps", arr))
                }
                req.method == "POST" && req.path == "/api/remote" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    val deviceId = body.optString("deviceId")
                    val cmd = body.optString("cmd")
                    val arg = body.optString("arg")
                    RnaControllerNetworkBridge.touchControllerActivity(deviceId, senderIp, cmd)
                    RnaControllerNetworkBridge.executeRemoteCommandOnTv(cmd, arg)
                    writeJsonResponse(
                        output,
                        200,
                        JSONObject().put("status", "OK")
                            .put("volumePercent", RnaControllerNetworkBridge.getTvCurrentVolumePercent())
                    )
                }
                req.method == "POST" && req.path == "/api/text" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    val deviceId = body.optString("deviceId")
                    val text = body.optString("text")
                    if (text.isNotBlank()) {
                        RnaControllerNetworkBridge.touchControllerActivity(deviceId, senderIp, "Text Input")
                        RnaControllerNetworkBridge.injectRemoteTextIfTextBoxOpen(text)
                    }
                    writeJsonResponse(output, 200, JSONObject().put("status", "OK"))
                }
                req.method == "POST" && req.path == "/api/beam" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    handleBeam(context, output, senderIp, body)
                }
                req.method == "POST" && req.path == "/api/find-tv" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    RnaControllerNetworkBridge.touchControllerActivity(body.optString("deviceId"), senderIp, "Find My TV Ping")
                    RnaControllerNetworkBridge.playFindMyTvAlertOnTv(context)
                    writeJsonResponse(output, 200, JSONObject().put("status", "OK"))
                }
                req.method == "GET" && req.path == "/api/poll" -> {
                    val now = System.currentTimeMillis()
                    val ageMs = if (RnaControllerNetworkBridge.pendingFindPhoneTriggeredAtMs > 0L) {
                        (now - RnaControllerNetworkBridge.pendingFindPhoneTriggeredAtMs).coerceAtLeast(0L)
                    } else Long.MAX_VALUE
                    writeJsonResponse(output, 200, JSONObject().apply {
                        put("status", "OK")
                        put("volumePercent", RnaControllerNetworkBridge.getTvCurrentVolumePercent())
                        put("findPhonePingId", if (ageMs <= 25_000L) RnaControllerNetworkBridge.pendingFindPhonePingId else "")
                        put("findPhoneAgeMs", ageMs)
                    })
                }
                req.method == "POST" && req.path == "/api/gemini-key" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    val deviceId = body.optString("deviceId")
                    val apiKey = body.optString("apiKey").trim()
                    val modelId = body.optString("modelId").trim()
                    RnaControllerNetworkBridge.touchControllerActivity(deviceId, senderIp, "Submit Gemini API Key")
                    RnaFreeAiRouter.saveUserGeminiApiKey(
                        context = context,
                        apiKey = apiKey,
                        autoActivate = apiKey.isNotBlank()
                    )
                    if (modelId.isNotBlank()) {
                        RnaFreeAiRouter.setSelectedGeminiModel(context, modelId)
                    }
                    mainHandler.post {
                        val msg = if (apiKey.isNotBlank()) {
                            "Google AI API Key received & activated!"
                        } else {
                            "Cleared custom API Key — Free AI active."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                    writeJsonResponse(output, 200, JSONObject().put("status", "OK"))
                }
                req.method == "GET" && req.path == "/api/ai-state" -> {
                    writeJsonResponse(output, 200, RnaFreeAiRouter.buildAiManagementSnapshotJson(context))
                }
                req.method == "POST" && req.path == "/api/ai-config" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    val deviceId = body.optString("deviceId")
                    RnaControllerNetworkBridge.touchControllerActivity(deviceId, senderIp, "Add AI API")
                    val res = RnaControllerNetworkBridge.applyAiApiConfigFromJson(context, body)
                    val ok = res.optString("status") == "OK"
                    if (ok) {
                        val label = res.optString("label", "AI API")
                        val removed = res.optBoolean("removed", false)
                        mainHandler.post {
                            Toast.makeText(
                                context,
                                if (removed) "$label removed from TV." else "$label updated on TV!",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                    val snap = RnaFreeAiRouter.buildAiManagementSnapshotJson(context).apply {
                        if (!ok) {
                            put("status", "ERROR")
                            put("message", res.optString("message", "Failed to save AI API"))
                        }
                    }
                    writeJsonResponse(output, if (ok) 200 else 400, snap)
                }
                req.method == "POST" && req.path == "/api/ai-manage" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"
                    RnaControllerNetworkBridge.touchControllerActivity(body.optString("deviceId"), senderIp, "Manage AI")
                    val updated = RnaFreeAiRouter.applyAiManagementAction(context, body)
                    writeJsonResponse(output, 200, updated)
                }
                req.method == "POST" && req.path == "/api/ai-fetch-models" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val provider = body.optString("provider").trim().lowercase(Locale.US)
                    val apiKey = body.optString("apiKey").trim()
                    val endpointUrl = body.optString("endpointUrl").trim()
                    val resp = when (provider) {
                        "google", "gemini" -> {
                            val fetched = runBlocking { RnaFreeAiRouter.fetchGoogleModels(apiKey) }
                            fetched.fold(
                                onSuccess = { list ->
                                    val arr = JSONArray()
                                    list.forEach { s ->
                                        arr.put(
                                            JSONObject()
                                                .put("id", s.id)
                                                .put("displayName", s.displayName)
                                                .put("openAiModelId", s.openAiModelId)
                                                .put("provider", s.provider)
                                                .put("rateLimitBadge", s.rateLimitBadge)
                                                .put("contextBadge", s.contextBadge)
                                                .put("hasVision", s.hasVision)
                                        )
                                    }
                                    JSONObject().put("status", "OK").put("models", arr)
                                },
                                onFailure = { err ->
                                    JSONObject().put("status", "ERROR").put("message", err.message ?: "Failed to fetch Google models")
                                }
                            )
                        }
                        "sandbase" -> {
                            val fetched = runBlocking { RnaFreeAiRouter.fetchSandBaseModels(apiKey) }
                            fetched.fold(
                                onSuccess = { list ->
                                    val arr = JSONArray()
                                    list.forEach { s ->
                                        arr.put(
                                            JSONObject()
                                                .put("id", s.id)
                                                .put("displayName", s.displayName)
                                                .put("openAiModelId", s.openAiModelId)
                                                .put("provider", s.provider)
                                                .put("rateLimitBadge", s.rateLimitBadge)
                                                .put("contextBadge", s.contextBadge)
                                                .put("hasVision", s.hasVision)
                                                .put("isSandBaseDefault", RnaFreeAiRouter.isSandBaseDefaultModel(s))
                                                .put("requiresRateLimitWarning", RnaFreeAiRouter.isSandBaseWarningRequired(s))
                                        )
                                    }
                                    JSONObject().put("status", "OK").put("models", arr)
                                },
                                onFailure = { err ->
                                    JSONObject().put("status", "ERROR").put("message", err.message ?: "Failed to fetch SandBase models")
                                }
                            )
                        }
                        "custom_openai", "custom" -> {
                            val normalized = RnaFreeAiRouter.normalizeOpenAiBaseUrl(endpointUrl)
                            if (!RnaNetworkPolicy.isHttpsOrPrivateLanUrl(normalized)) {
                                JSONObject().put("status", "ERROR").put("message", "Use https:// for public endpoints (http:// is allowed only on local LAN).")
                            } else {
                                val fetched = runBlocking { RnaFreeAiRouter.fetchCustomOpenAiModels(normalized, apiKey) }
                                fetched.fold(
                                    onSuccess = { ids ->
                                        val arr = JSONArray()
                                        ids.forEach { mid ->
                                            arr.put(JSONObject().put("id", mid).put("displayName", mid).put("openAiModelId", mid))
                                        }
                                        JSONObject().put("status", "OK").put("models", arr)
                                    },
                                    onFailure = { err ->
                                        JSONObject().put("status", "ERROR").put("message", err.message ?: "Failed to fetch models")
                                    }
                                )
                            }
                        }
                        else -> JSONObject().put("status", "ERROR").put("message", "Unknown provider")
                    }
                    writeJsonResponse(output, if (resp.optString("status") == "OK") 200 else 400, resp)
                }
                req.method == "POST" && req.path == "/api/tv-settings" -> {
                    val body = readBodyJson(input, req.contentLength)
                    if (body.has("perfMode")) {
                        val nextPerf = body.optBoolean("perfMode")
                        mainHandler.post { TvPerformanceMode.setPerformanceMode(context, nextPerf) }
                    }
                    if (body.has("fontId")) {
                        val fontId = body.optString("fontId")
                        mainHandler.post { AppFontManager.selectFont(context, fontId) }
                    }
                    writeJsonResponse(output, 200, JSONObject().put("status", "OK"))
                }
                req.method == "GET" && req.path == "/api/bridge/status" -> {
                    writeJsonResponse(output, 200, buildBridgeStatusJson(context))
                }
                req.method == "POST" && req.path == "/api/bridge/connect" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val manualPort = body.optInt("port", 0).takeIf { it in 1..65535 }
                    val res = runBlocking { RnaAdbEngine.autoConnectLocalTv(context, manualPort) }
                    val statusJson = buildBridgeStatusJson(context).apply {
                        put("connectSuccess", res.success)
                        put("connectError", res.error)
                    }
                    writeJsonResponse(output, 200, statusJson)
                }
                req.method == "POST" && req.path == "/api/bridge/disconnect" -> {
                    RnaAdbEngine.disconnect()
                    writeJsonResponse(output, 200, buildBridgeStatusJson(context))
                }
                req.method == "GET" && req.path == "/api/bridge/apps" -> {
                    writeJsonResponse(output, 200, buildBridgeAppsJson(context))
                }
                req.method == "POST" && req.path == "/api/bridge/app-action" -> {
                    val body = readBodyJson(input, req.contentLength)
                    handleBridgeAppAction(context, output, body)
                }
                req.method == "POST" && req.path == "/api/bridge/shell" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val cmd = body.optString("command").trim()
                    if (!RnaAdbEngine.isMobileBridgeAllowed(context)) {
                        writeJsonResponse(output, 200, JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "TV ADB Bridge is disabled in RNA ADB → Advanced on TV.")
                        })
                    } else if (!RnaAdbEngine.isConnected) {
                        writeJsonResponse(output, 200, JSONObject().apply {
                            put("status", "ERROR")
                            put("needsAdb", true)
                            put("error", "RNA ADB on TV is not connected yet. Connect ADB on the 4th tab.")
                        })
                    } else {
                        val res = runBlocking { RnaAdbEngine.executeShell(cmd, timeoutMs = 25_000L) }
                        writeJsonResponse(output, 200, JSONObject().apply {
                            put("status", if (res.success) "OK" else "ERROR")
                            put("output", res.output)
                            put("error", res.error)
                        })
                    }
                }
                req.method == "POST" && req.path == "/api/bridge/agent" -> {
                    val body = readBodyJson(input, req.contentLength)
                    handleBridgeAgent(context, output, body)
                }
                req.method == "POST" && req.path == "/api/bridge/agent/confirm" -> {
                    val body = readBodyJson(input, req.contentLength)
                    handleBridgeAgentConfirm(body, output)
                }
                req.method == "POST" && req.path == "/api/bridge/push-file" -> {
                    handleBridgePushFile(context, req, input, output)
                }
                req.method == "POST" && req.path == "/api/bridge/screenshot" -> {
                    val png = runBlocking {
                        RnaScreenRecorderManager.captureUniversalScreenshotPng(
                            context = context,
                            allowProjectionFallback = true
                        )
                    }
                    if (png != null && png.isNotEmpty()) {
                        writeBytesResponse(
                            output,
                            200,
                            "image/png",
                            png,
                            extraHeaders = mapOf("Content-Disposition" to "inline; filename=\"RNA_TV_${System.currentTimeMillis()}.png\"")
                        )
                    } else {
                        writeJsonResponse(
                            output,
                            500,
                            JSONObject().put("error", "Could not capture TV screenshot. Approve screen capture prompt on TV if shown.")
                        )
                    }
                }
                req.method == "POST" && req.path == "/api/bridge/record/start" -> {
                    val started = runBlocking {
                        RnaScreenRecorderManager.startRecordingAndAwaitStart(
                            context = context,
                            showTimerBadge = true
                        )
                    }
                    if (started) {
                        writeJsonResponse(output, 200, JSONObject().put("status", "OK"))
                    } else {
                        writeJsonResponse(output, 200, JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "Approve the screen capture permission prompt on TV to start recording.")
                        })
                    }
                }
                req.method == "POST" && req.path == "/api/bridge/record/stop" -> {
                    val tmpMp4 = runBlocking { RnaScreenRecorderManager.stopRecordingAndAwaitFile(context) }
                    if (tmpMp4 == null || !tmpMp4.exists() || tmpMp4.length() <= 0L) {
                        writeJsonResponse(
                            output,
                            500,
                            JSONObject().put("error", "Recording file was empty or unavailable.")
                        )
                    } else {
                        val fileName = "RNA_TV_Record_${System.currentTimeMillis()}.mp4"
                        streamFileResponse(
                            output = output,
                            file = tmpMp4,
                            contentType = "video/mp4",
                            downloadName = fileName
                        )
                        runCatching { tmpMp4.delete() }
                    }
                }
                req.method == "GET" && req.path == "/api/install/info" -> {
                    val refresh = req.query["refresh"] == "1"
                    handleInstallInfo(context, output, refresh)
                }
                req.method == "GET" && req.path == "/api/install/rna.apk" -> {
                    val apkFile = runCatching { File(context.applicationInfo.sourceDir) }.getOrNull()
                    if (apkFile != null && apkFile.exists() && apkFile.canRead()) {
                        streamFileResponse(
                            output = output,
                            file = apkFile,
                            contentType = "application/vnd.android.package-archive",
                            downloadName = "RNA-v${BuildConfig.VERSION_NAME}.apk"
                        )
                    } else {
                        writeEmptyResponse(output, 404, "APK Not Accessible")
                    }
                }
                req.method == "GET" && req.path == "/api/bridge/backup/export" -> {
                    val includeKeysConfirmed = req.query["excludeKeys"] == "0" && req.query["confirmIncludeKeys"] == "1"
                    val excludeKeys = !includeKeysConfirmed
                    val res = runBlocking { TvBackupRestoreEngine.exportFullBackup(context, excludeApiKeys = excludeKeys) }
                    val f = File(res.filePath)
                    if (res.success && f.exists() && f.canRead()) {
                        streamFileResponse(
                            output = output,
                            file = f,
                            contentType = "application/octet-stream",
                            downloadName = f.name
                        )
                    } else {
                        writeJsonResponse(output, 500, JSONObject().put("status", "ERROR").put("error", res.message))
                    }
                }
                req.method == "POST" && req.path == "/api/bridge/backup/import" -> {
                    val maxBytes = 60 * 1024 * 1024
                    if (req.contentLength <= 0 || req.contentLength > maxBytes) {
                        writeJsonResponse(output, 400, JSONObject().put("status", "ERROR").put("error", "Invalid backup file size."))
                    } else {
                        val tmp = File(context.cacheDir, "import_${System.currentTimeMillis()}.data")
                        runCatching {
                            tmp.outputStream().use { fos ->
                                val buf = ByteArray(8192)
                                    var remaining = req.contentLength
                                    while (remaining > 0L) {
                                        val r = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                                        if (r <= 0) break
                                        fos.write(buf, 0, r)
                                        remaining -= r.toLong()
                                    }
                            }
                            val res = runBlocking { TvBackupRestoreEngine.restoreFullBackup(context, tmp) }
                            writeJsonResponse(output, 200, JSONObject().put("status", if (res.success) "OK" else "ERROR").put("message", res.message))
                        }.onFailure { err ->
                            writeJsonResponse(output, 500, JSONObject().put("status", "ERROR").put("error", err.message ?: "Import failed"))
                        }
                        runCatching { tmp.delete() }
                    }
                }
                req.method == "POST" && req.path == "/api/bridge/push-bookmark" -> {
                    val body = readBodyJson(input, req.contentLength)
                    val url = body.optString("url").trim()
                    val title = body.optString("title").trim().ifBlank { url }
                    if (url.isBlank() || (!url.startsWith("http://", true) && !url.startsWith("https://", true))) {
                        writeJsonResponse(output, 400, JSONObject().put("status", "ERROR").put("error", "Enter a valid http(s) URL."))
                    } else {
                        mainHandler.post {
                            val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
                            val key = "phone_pushed_bookmarks_v1"
                            val arr = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())
                            arr.put(JSONObject().put("title", title).put("url", url).put("ts", System.currentTimeMillis()))
                            prefs.edit().putString(key, arr.toString()).apply()
                            runCatching {
                                val intent = Intent(context, com.frostysys.WebContainerActivity::class.java).apply {
                                    com.frostysys.WebContainerActivity.markInternalIntent(this)
                                    putExtra(com.frostysys.WebContainerActivity.EXTRA_DIRECT_URL, url)
                                    putExtra(com.frostysys.WebContainerActivity.EXTRA_DIRECT_TITLE, title)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        }
                        writeJsonResponse(output, 200, JSONObject().put("status", "OK").put("message", "Sent to TV"))
                    }
                }
                req.method == "POST" && req.path == "/api/bridge/push-rna-bundle" -> {
                    val maxBytes = 60 * 1024 * 1024
                    if (req.contentLength <= 0 || req.contentLength > maxBytes) {
                        writeJsonResponse(output, 400, JSONObject().put("status", "ERROR").put("error", "Invalid .rna bundle size."))
                    } else {
                        val tmp = File(context.cacheDir, "pushed_${System.currentTimeMillis()}.rna")
                        runCatching {
                            tmp.outputStream().use { fos ->
                                val buf = ByteArray(8192)
                                    var remaining = req.contentLength
                                    while (remaining > 0L) {
                                        val r = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                                        if (r <= 0) break
                                        fos.write(buf, 0, r)
                                        remaining -= r.toLong()
                                    }
                            }
                            val parsedApp = com.frostysys.util.RnaPackageEngine.parseRnaPackage(context, android.net.Uri.fromFile(tmp))
                            if (parsedApp != null) {
                                runBlocking {
                                    com.frostysys.data.RnaDatabase.getDatabase(context).rnaAppDao()
                                        .insertOrUpdateApp(com.frostysys.data.RnaAppEntity.fromDomain(parsedApp))
                                }
                                writeJsonResponse(output, 200, JSONObject().put("status", "OK").put("appName", parsedApp.title))
                            } else {
                                writeJsonResponse(output, 400, JSONObject().put("status", "ERROR").put("error", "Invalid .rna package"))
                            }
                        }.onFailure { err ->
                            writeJsonResponse(output, 500, JSONObject().put("status", "ERROR").put("error", err.message ?: "Install failed"))
                        }
                        runCatching { tmp.delete() }
                    }
                }
                else -> writeEmptyResponse(output, 404, "Not Found")
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun handleBootstrap(context: Context, output: OutputStream, authenticated: Boolean) {
        val fontsArr = JSONArray()
        AppFontManager.allFonts.forEach { f ->
            fontsArr.put(JSONObject().put("id", f.id).put("name", f.displayName))
        }
        val modelsArr = JSONArray()
        RnaFreeAiRouter.AVAILABLE_GEMINI_MODELS.forEach { m ->
            modelsArr.put(JSONObject().put("id", m.id).put("name", m.displayName).put("badge", m.badge))
        }
        val resp = JSONObject().apply {
            put("versionName", BuildConfig.VERSION_NAME)
            put("versionCode", BuildConfig.VERSION_CODE)
            put("isFdroid", BuildConfig.IS_FDROID)
            put("tvIp", RnaControllerNetworkBridge.tvLocalIp.value)
            put("tvModel", Build.MODEL.orEmpty())
            put("perfMode", TvPerformanceMode.isEnabled)
            put("fontId", AppFontManager.selectedFontId)
            put("fonts", fontsArr)
            put("authenticated", authenticated)
            if (authenticated) {
                val startersArr = JSONArray()
                RnaAdbAiAssistant.agentStarterPrompts.forEach { startersArr.put(it) }
                val presetsArr = JSONArray()
                RnaAdbAiAssistant.quickPresets.take(6).forEach { p ->
                    presetsArr.put(JSONObject().put("title", p.title).put("command", p.command))
                }
                val appsArr = JSONArray()
                RnaControllerNetworkBridge.exportedTvAppsCache.forEach { app ->
                    appsArr.put(JSONObject().apply {
                        put("packageName", app.packageName)
                        put("title", app.title)
                        put("iconBase64", app.iconBase64)
                        put("isRnaWebApp", app.isRnaWebApp)
                    })
                }
                put("geminiModels", modelsArr)
                put("selectedGeminiModel", RnaFreeAiRouter.getSelectedGeminiModel(context))
                put("hasGeminiKey", RnaFreeAiRouter.getUserGeminiApiKey(context).isNotBlank())
                put("hasSandBaseKey", RnaFreeAiRouter.getSandBaseApiKey(context).isNotBlank())
                put("hasCustomOpenAi", RnaFreeAiRouter.isCustomOpenAiConfigured(context))
                put("fallbackDisabled", RnaFreeAiRouter.isFallbackChainDisabled(context))
                put("agentStarterPrompts", startersArr)
                put("shellPresets", presetsArr)
                put("apps", appsArr)
                put("volumePercent", RnaControllerNetworkBridge.getTvCurrentVolumePercent())
            }
        }
        writeJsonResponse(output, 200, resp)
    }

    private fun handleBeam(context: Context, output: OutputStream, senderIp: String, body: JSONObject) {
        val deviceId = body.optString("deviceId")
        val text = body.optString("text").trim()
        val beamMode = body.optString("mode", "CLIPBOARD").uppercase(Locale.US)
        RnaControllerNetworkBridge.touchControllerActivity(deviceId, senderIp, "Beam: $beamMode")
        if (text.isBlank()) {
            writeJsonResponse(output, 200, JSONObject().put("status", "ERROR").put("message", "Empty content"))
            return
        }
        when (beamMode) {
            "CLIPBOARD" -> {
                mainHandler.post {
                    runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("RNA Beam", text))
                        Toast.makeText(context, "Copied to TV clipboard", Toast.LENGTH_SHORT).show()
                    }
                }
                writeJsonResponse(output, 200, JSONObject().put("status", "OK").put("message", "Copied to TV clipboard"))
            }
            "TYPE" -> {
                mainHandler.post {
                    runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("RNA Beam", text))
                    }
                }
                val injected = RnaControllerNetworkBridge.injectRemoteTextIfTextBoxOpen(text)
                writeJsonResponse(
                    output,
                    200,
                    JSONObject().put("status", "OK")
                        .put("message", if (injected) "Typed on TV & copied" else "Copied to TV clipboard")
                )
            }
            "OPEN_BROWSER" -> {
                val normalized = RnaControllerNetworkBridge.normalizeBeamedBrowserUrl(text)
                mainHandler.post {
                    val opened = RnaControllerNetworkBridge.onRemoteOpenBrowserUrl != null
                    RnaControllerNetworkBridge.onRemoteOpenBrowserUrl?.invoke(normalized)
                    if (!opened) {
                        context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putString("pending_external_browser_url", normalized)
                            .apply()
                        runCatching {
                            val intent = Intent(context, MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                                )
                                putExtra(MainActivity.EXTRA_OPEN_TV_LAUNCHER, true)
                                putExtra(MainActivity.EXTRA_OPEN_TV_BROWSER_URL, normalized)
                            }
                            context.startActivity(intent)
                        }
                    }
                }
                writeJsonResponse(output, 200, JSONObject().put("status", "OK").put("message", "Opened on TV Browser"))
            }
            "DOWNLOAD" -> {
                val dlUrl = RnaControllerNetworkBridge.normalizeBeamedDownloadUrl(text)
                if (dlUrl == null) {
                    writeJsonResponse(output, 200, JSONObject().put("status", "ERROR").put("message", "Enter an HTTP or HTTPS URL"))
                } else {
                    clientPool.execute {
                        val savedName = RnaControllerNetworkBridge.downloadBeamedUrlToTv(context, dlUrl)
                        mainHandler.post {
                            val toastText = if (savedName != null) "Downloaded $savedName" else "Download failed"
                            Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
                        }
                    }
                    writeJsonResponse(output, 200, JSONObject().put("status", "OK").put("message", "Downloading on TV..."))
                }
            }
            else -> writeJsonResponse(output, 200, JSONObject().put("status", "ERROR").put("message", "Unsupported mode"))
        }
    }

    private fun buildBridgeStatusJson(context: Context): JSONObject {
        val snap = RnaAdbEngine.connectionState.value
        val allowed = RnaAdbEngine.isMobileBridgeAllowed(context)
        val connected = RnaAdbEngine.isConnected
        return JSONObject().apply {
            put("status", "OK")
            put("reachable", true)
            put("bridgeAllowed", allowed)
            put("tvAdbConnected", connected)
            put("tvAdbHost", snap.host)
            put("tvAdbPort", snap.port)
            put("tvModel", Build.MODEL.orEmpty())
            put("tvAndroidVersion", "Android ${Build.VERSION.RELEASE.orEmpty()} (API ${Build.VERSION.SDK_INT})")
            put("message", snap.statusMessage)
        }
    }

    private fun buildBridgeAppsJson(context: Context): JSONObject {
        val arr = JSONArray()
        runCatching {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            val pkgs = pm.getInstalledPackages(PackageManager.MATCH_DISABLED_COMPONENTS)
            pkgs.forEach { pkg ->
                val ai = pkg.applicationInfo ?: return@forEach
                val label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pkg.packageName)
                val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkg.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    pkg.versionCode.toLong()
                }
                arr.put(JSONObject().apply {
                    put("packageName", pkg.packageName)
                    put("label", label)
                    put("versionName", pkg.versionName.orEmpty())
                    put("versionCode", vCode)
                    put("isSystem", isSystem)
                    put("isEnabled", ai.enabled)
                })
            }
        }
        return JSONObject().put("status", "OK").put("apps", arr)
    }

    private fun handleBridgeAppAction(context: Context, output: OutputStream, body: JSONObject) {
        val pkg = body.optString("packageName").trim()
        val action = body.optString("action").trim().lowercase(Locale.US)
        val isSystem = body.optBoolean("isSystem", false)
        if (action == "launch" && pkg.isNotBlank()) {
            RnaControllerNetworkBridge.executeRemoteCommandOnTv("LAUNCH_APP", pkg)
            writeJsonResponse(output, 200, JSONObject().put("status", "OK").put("output", "Launched $pkg"))
            return
        }
        if (!RnaAdbEngine.isMobileBridgeAllowed(context) || !RnaAdbEngine.isConnected) {
            writeJsonResponse(output, 200, JSONObject().apply {
                put("status", "ERROR")
                put("needsAdb", true)
                put("error", "ADB required for $action. Connect ADB on the 4th tab.")
            })
            return
        }
        val res = runBlocking {
            when (action) {
                "disable" -> RnaAdbEngine.disablePackage(pkg)
                "enable" -> RnaAdbEngine.enablePackage(pkg)
                "uninstall" -> RnaAdbEngine.uninstallPackage(pkg, isSystem)
                "force_stop" -> RnaAdbEngine.forceStopPackage(pkg)
                "clear_cache" -> RnaAdbEngine.clearPackageCache(pkg)
                "launch" -> RnaAdbEngine.launchPackage(pkg)
                else -> AdbCommandResult(false, "", "Unknown app action: $action")
            }
        }
        writeJsonResponse(output, 200, JSONObject().apply {
            put("status", if (res.success) "OK" else "ERROR")
            put("output", res.output)
            put("error", res.error)
        })
    }

    private fun handleBridgeAgent(context: Context, output: OutputStream, body: JSONObject) {
        if (!RnaAdbEngine.isMobileBridgeAllowed(context) || !RnaAdbEngine.isConnected) {
            writeJsonResponse(output, 200, JSONObject().apply {
                put("status", "ERROR")
                put("needsAdb", true)
                put("error", "ADB AI Shell needs an ADB connection. Connect ADB on the 4th tab (ADB & Setup).")
            })
            return
        }
        val prompt = body.optString("prompt").trim()
        if (prompt.isEmpty()) {
            writeJsonResponse(output, 200, JSONObject().put("status", "ERROR").put("error", "Empty prompt"))
            return
        }
        val histJson = body.optJSONArray("history") ?: JSONArray()
        val existingHistory = ArrayList<AdbAgentMessage>(histJson.length())
        for (i in 0 until histJson.length()) {
            val m = histJson.optJSONObject(i) ?: continue
            val role = runCatching { AdbAgentRole.valueOf(m.optString("role", "USER")) }.getOrDefault(AdbAgentRole.USER)
            existingHistory.add(
                AdbAgentMessage(
                    id = m.optLong("id", AdbAgentMessage.nextMsgId()),
                    role = role,
                    text = m.optString("text"),
                    command = m.optString("command"),
                    commandOutput = m.optString("commandOutput"),
                    isError = m.optBoolean("isError", false),
                    modelUsed = m.optString("modelUsed")
                )
            )
        }

        val addedMessages = mutableListOf<AdbAgentMessage>()
        var pendingConfirmToken: String? = null
        var pendingConfirmCmd: String? = null
        runBlocking {
            RnaAdbAiAssistant.runAgentTurn(
                context = context,
                existingHistory = existingHistory,
                userPrompt = prompt,
                shellExecutor = { cmd -> RnaAdbEngine.executeShell(cmd) },
                onMessageAppended = { msg -> addedMessages.add(msg) },
                onStatusChanged = { },
                onConfirmCommand = { cmd ->
                    if (pendingConfirmToken == null) {
                        val now = System.currentTimeMillis()
                        pendingAgentConfirmations.entries.removeIf { now - it.value.createdAtMs > 120_000L }
                        while (pendingAgentConfirmations.size >= 32) {
                            val first = pendingAgentConfirmations.keys.firstOrNull() ?: break
                            pendingAgentConfirmations.remove(first)
                        }
                        val tok = com.frostysys.util.RnaKeystoreCrypto.generateBearerToken().take(24)
                        pendingAgentConfirmations[tok] = PendingAgentCmd(cmd, now)
                        pendingConfirmToken = tok
                        pendingConfirmCmd = cmd
                    }
                    false
                }
            )
        }
        val outArr = JSONArray()
        addedMessages.forEach { m ->
            outArr.put(JSONObject().apply {
                put("id", m.id)
                put("role", m.role.name)
                put("text", m.text)
                put("command", m.command)
                put("commandOutput", m.commandOutput)
                put("isError", m.isError)
                put("modelUsed", m.modelUsed)
            })
        }
        val resp = JSONObject().put("status", if (pendingConfirmToken != null) "PENDING_CONFIRMATION" else "OK")
            .put("messages", outArr)
        if (pendingConfirmToken != null && pendingConfirmCmd != null) {
            resp.put("confirmToken", pendingConfirmToken)
            resp.put("command", pendingConfirmCmd)
        }
        writeJsonResponse(output, 200, resp)
    }

    private fun handleBridgeAgentConfirm(body: JSONObject, output: OutputStream) {
        val tok = body.optString("confirmToken").trim()
        val approved = body.optBoolean("approved", false)
        val entry = if (tok.isNotEmpty()) pendingAgentConfirmations.remove(tok) else null
        if (entry == null || System.currentTimeMillis() - entry.createdAtMs > 120_000L) {
            writeJsonResponse(output, 404, JSONObject().put("status", "ERROR").put("error", "Confirmation token expired or invalid."))
            return
        }
        if (!approved) {
            writeJsonResponse(output, 200, JSONObject().put("status", "CANCELLED").put("command", entry.command))
            return
        }
        if (RnaAdbAiAssistant.isBlockedDestructive(entry.command)) {
            writeJsonResponse(output, 403, JSONObject().put("status", "ERROR").put("error", "Destructive command blocked."))
            return
        }
        val res = runBlocking { RnaAdbEngine.executeShell(entry.command, timeoutMs = 25_000L) }
        writeJsonResponse(output, 200, JSONObject().apply {
            put("status", if (res.success) "OK" else "ERROR")
            put("command", entry.command)
            put("output", res.output)
            put("error", res.error)
        })
    }

    private fun handleBridgePushFile(
        context: Context,
        req: HttpRequest,
        input: InputStream,
        output: OutputStream
    ) {
        val rawName = req.query["fileName"].orEmpty().ifBlank { "rna_file_${System.currentTimeMillis()}" }
        val safeName = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("[^a-zA-Z0-9._-]".toRegex(), "_")
            .trimStart('.')
            .take(120)
            .ifBlank { "rna_file_${System.currentTimeMillis()}" }
        val autoInstallApk = req.query["autoInstall"] == "true" || req.query["autoInstall"] == "1"
        val totalSize = req.contentLength
        if (totalSize <= 0L || totalSize > 512L * 1024L * 1024L) {
            writeJsonResponse(output, 400, JSONObject().put("status", "ERROR").put("error", "Invalid file size"))
            return
        }
        val dlDir = if (autoInstallApk) {
            File(context.cacheDir, "adb_bridge_apks").apply { mkdirs() }
        } else {
            (Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "received_files")).apply { mkdirs() }
        }
        val outFile = File(dlDir, safeName)
        if (!outFile.canonicalPath.startsWith(dlDir.canonicalPath + File.separator)) {
            writeJsonResponse(output, 400, JSONObject().put("status", "ERROR").put("error", "Invalid filename"))
            return
        }
        var received = 0L
        FileOutputStream(outFile).use { fos ->
            val buf = ByteArray(32 * 1024)
            while (received < totalSize) {
                val toRead = minOf(buf.size.toLong(), totalSize - received).toInt()
                val n = input.read(buf, 0, toRead)
                if (n <= 0) break
                fos.write(buf, 0, n)
                received += n
            }
            fos.flush()
        }
        if (received < totalSize) {
            runCatching { outFile.delete() }
            writeJsonResponse(output, 200, JSONObject().put("status", "ERROR").put("error", "Incomplete upload"))
            return
        }
        if (autoInstallApk) {
            // Always surface the interactive TV Package Installer so physical TV confirmation is required
            mainHandler.post {
                runCatching { promptInstallApkFile(context, outFile) }
            }
            writeJsonResponse(output, 200, JSONObject().apply {
                put("status", "OK")
                put("output", "Opened TV Package Installer for $safeName")
            })
        } else {
            mainHandler.post {
                Toast.makeText(context, "Received file from Web: Downloads/$safeName", Toast.LENGTH_LONG).show()
            }
            writeJsonResponse(output, 200, JSONObject().apply {
                put("status", "OK")
                put("output", "Saved to TV Downloads/$safeName")
            })
        }
    }

    private fun handleInstallInfo(context: Context, output: OutputStream, refresh: Boolean) {
        val apkSize = runCatching { File(context.applicationInfo.sourceDir).length() }.getOrDefault(0L)
        var remoteInfo = RnaUpdateManager.cachedUpdateInfo
        if (refresh && !BuildConfig.IS_FDROID) {
            remoteInfo = runCatching { runBlocking { RnaUpdateManager.fetchLatestUpdateInfo(context, forceRefresh = true) } }.getOrNull()
                ?: remoteInfo
        }
        val notes = remoteInfo?.fullChangelog?.takeIf { it.isNotBlank() } ?: BUNDLED_LATEST_RELEASE_NOTES.trim()
        val summaryMd = remoteInfo?.firstSentence?.takeIf { it.isNotBlank() }
            ?: RnaUpdateManager.extractReleaseSummary(BUNDLED_LATEST_RELEASE_NOTES)
                .ifBlank { "RNA. TV v${BuildConfig.VERSION_NAME} is available." }
        val resolvedApkUrl = remoteInfo?.apkDownloadUrl
            ?.takeIf { it.isNotBlank() && !RnaUpdateManager.isPluginAsset(remoteInfo.apkAssetName, it) }
            ?: RnaUpdateManager.GITHUB_RELEASES_PAGE_URL
        val json = JSONObject().apply {
            put("versionName", BuildConfig.VERSION_NAME)
            put("versionCode", BuildConfig.VERSION_CODE)
            put("isFdroid", BuildConfig.IS_FDROID)
            put("apkSizeBytes", apkSize)
            put("releaseNotes", notes)
            put("summary", summaryMd)
            put("firstSentence", summaryMd)
            put("remoteVersion", remoteInfo?.remoteVersionRaw ?: "v${BuildConfig.VERSION_NAME}")
            put("githubApkUrl", resolvedApkUrl)
            put("releasePageUrl", remoteInfo?.releasePageUrl?.takeIf { it.isNotBlank() } ?: RnaUpdateManager.GITHUB_RELEASES_PAGE_URL)
            put("updateSource", remoteInfo?.sourceLabel ?: "GitHub Releases")
            put("fdroidUrl", "https://f-droid.org/packages/${context.packageName}")
        }
        writeJsonResponse(output, 200, json)
    }

    // ══════════════════════════════════════════════════════════════════════════
    // RFC 6455 WEBSOCKET REAL-TIME GAMEPAD, TOUCHPAD & REMOTE SESSION
    // ══════════════════════════════════════════════════════════════════════════

    private fun handleWebSocketSession(
        socket: Socket,
        input: BufferedInputStream,
        output: OutputStream,
        headers: Map<String, String>,
        preAuthenticated: Boolean = false
    ) {
        if (wsClients.size >= MAX_WS_CLIENTS) {
            writeEmptyResponse(output, 503, "Too Many WebSocket Connections")
            return
        }
        val key = headers["sec-websocket-key"] ?: run {
            writeEmptyResponse(output, 400, "Bad Request")
            return
        }
        val acceptBytes = MessageDigest.getInstance("SHA-1")
            .digest((key.trim() + WS_GUID).toByteArray(StandardCharsets.UTF_8))
        val acceptKey = Base64.encodeToString(acceptBytes, Base64.NO_WRAP)

        val handshake = buildString {
            append("HTTP/1.1 101 Switching Protocols\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            append("Sec-WebSocket-Accept: ").append(acceptKey).append("\r\n\r\n")
        }
        output.write(handshake.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
        socket.soTimeout = if (preAuthenticated) 0 else 5_000

        val writeLock = Any()
        val wsOpen = java.util.concurrent.atomic.AtomicBoolean(true)
        val wsAuthenticated = java.util.concurrent.atomic.AtomicBoolean(preAuthenticated)
        val senderIp = socket.inetAddress?.hostAddress ?: "127.0.0.1"

        fun sendTextFrame(text: String) {
            if (!wsOpen.get()) return
            val payload = text.toByteArray(StandardCharsets.UTF_8)
            synchronized(writeLock) {
                try {
                    output.write(0x81)
                    when {
                        payload.size <= 125 -> output.write(payload.size)
                        payload.size <= 65535 -> {
                            output.write(126)
                            output.write((payload.size ushr 8) and 0xFF)
                            output.write(payload.size and 0xFF)
                        }
                        else -> {
                            output.write(127)
                            val len = payload.size.toLong()
                            for (shift in 56 downTo 0 step 8) {
                                output.write(((len ushr shift) and 0xFF).toInt())
                            }
                        }
                    }
                    output.write(payload)
                    output.flush()
                } catch (_: Exception) {
                    wsOpen.set(false)
                }
            }
        }

        fun sendStatusFrame() {
            if (!wsAuthenticated.get()) return
            val now = System.currentTimeMillis()
            val ageMs = if (RnaControllerNetworkBridge.pendingFindPhoneTriggeredAtMs > 0L) {
                (now - RnaControllerNetworkBridge.pendingFindPhoneTriggeredAtMs).coerceAtLeast(0L)
            } else Long.MAX_VALUE
            val pingId = if (ageMs <= 25_000L) RnaControllerNetworkBridge.pendingFindPhonePingId else ""
            val vol = RnaControllerNetworkBridge.getTvCurrentVolumePercent()
            sendTextFrame("STATUS|$vol|$pingId|$ageMs")
        }

        // Register with shared ticker (no dedicated per-socket sleeping thread)
        val wsHandle = WsClientHandle(
            isActive = { wsOpen.get() && !socket.isClosed },
            pushStatus = { if (wsAuthenticated.get()) sendStatusFrame() }
        )
        wsClients.add(wsHandle)

        try {
            while (wsOpen.get() && !socket.isClosed) {
                val b1 = input.read()
                if (b1 < 0) break
                val b2 = input.read()
                if (b2 < 0) break

                val opcode = b1 and 0x0F
                val masked = (b2 and 0x80) != 0
                var len = (b2 and 0x7F).toLong()
                if (len == 126L) {
                    val hi = input.read()
                    val lo = input.read()
                    if (hi < 0 || lo < 0) break
                    len = ((hi shl 8) or lo).toLong()
                } else if (len == 127L) {
                    var l = 0L
                    for (i in 0 until 8) {
                        val v = input.read()
                        if (v < 0) throw EOFException()
                        l = (l shl 8) or v.toLong()
                    }
                    len = l
                }
                if (len > 1_048_576L) break

                val maskKey = ByteArray(4)
                if (masked) {
                    readExact(input, maskKey)
                }
                val payload = ByteArray(len.toInt())
                if (payload.isNotEmpty()) {
                    readExact(input, payload)
                    if (masked) {
                        for (i in payload.indices) {
                            payload[i] = (payload[i].toInt() xor (maskKey[i and 3].toInt() and 0xFF)).toByte()
                        }
                    }
                }

                when (opcode) {
                    0x8 -> { // Close
                        wsOpen.set(false)
                        synchronized(writeLock) {
                            runCatching {
                                output.write(0x88)
                                output.write(0x00)
                                output.flush()
                            }
                        }
                        break
                    }
                    0x9 -> { // Ping -> Pong
                        synchronized(writeLock) {
                            runCatching {
                                output.write(0x8A)
                                output.write(payload.size.coerceAtMost(125))
                                if (payload.isNotEmpty()) output.write(payload, 0, payload.size.coerceAtMost(125))
                                output.flush()
                            }
                        }
                    }
                    0x1 -> { // Text
                        val msg = String(payload, StandardCharsets.UTF_8).trim()
                        if (!wsAuthenticated.get()) {
                            val authJson = runCatching { JSONObject(msg) }.getOrNull()
                            val tok = if (authJson?.optString("type") == "AUTH") {
                                authJson.optString("token").trim()
                            } else if (msg.startsWith("AUTH|")) {
                                msg.split('|').getOrNull(1).orEmpty().trim()
                            } else ""
                            if (tok.isNotBlank() && RnaControllerNetworkBridge.verifyBearerToken(tok)) {
                                wsAuthenticated.set(true)
                                runCatching { socket.soTimeout = 0 }
                                sendStatusFrame()
                            } else {
                                sendTextFrame("AUTH_ERR|Unauthorized")
                                wsOpen.set(false)
                                break
                            }
                            continue
                        }
                        if (msg.startsWith("{")) {
                            val j = runCatching { JSONObject(msg) }.getOrNull()
                            if (j?.optString("type") == "AUTH") {
                                sendStatusFrame()
                                continue
                            }
                        }
                        val parts = msg.split('|')
                        when (parts.firstOrNull()) {
                            "AUTH" -> {
                                sendStatusFrame()
                            }
                            "GP" -> if (parts.size >= 11) {
                                val deviceId = parts[1]
                                val slot = parts[2].toIntOrNull()?.coerceIn(1, 2) ?: 1
                                val mask = parts[3].toIntOrNull() ?: 0
                                val lx = parts[4].toFloatOrNull() ?: 0f
                                val ly = parts[5].toFloatOrNull() ?: 0f
                                val rx = parts[6].toFloatOrNull() ?: 0f
                                val ry = parts[7].toFloatOrNull() ?: 0f
                                val lt = parts[8].toFloatOrNull() ?: 0f
                                val rt = parts[9].toFloatOrNull() ?: 0f
                                val hatX = parts[10].toFloatOrNull() ?: 0f
                                val hatY = parts.getOrNull(11)?.toFloatOrNull() ?: 0f
                                val isPpsspp = parts.getOrNull(12) == "1"
                                val propAnalog = parts.getOrNull(13) == "1"
                                RnaControllerNetworkBridge.touchControllerActivity(
                                    deviceId,
                                    senderIp,
                                    if (isPpsspp) "Web PPSSPP P$slot" else "Web Xbox P$slot"
                                )
                                RnaControllerNetworkBridge.dispatchSpoofedXboxGamepadFrameOnTv(
                                    XboxGamepadFrame(
                                        slot = slot,
                                        buttonBitmask = mask,
                                        axisX = lx,
                                        axisY = ly,
                                        axisZ = rx,
                                        axisRZ = ry,
                                        axisLTrigger = lt,
                                        axisRTrigger = rt,
                                        axisHatX = hatX,
                                        axisHatY = hatY,
                                        isPpssppMode = isPpsspp,
                                        proportionalAnalog = propAnalog
                                    )
                                )
                            }
                            "TP" -> if (parts.size >= 5) {
                                val deviceId = parts[1]
                                val dx = parts[2].toFloatOrNull() ?: 0f
                                val dy = parts[3].toFloatOrNull() ?: 0f
                                val action = parts[4]
                                RnaControllerNetworkBridge.touchControllerActivity(deviceId, senderIp, "Touchpad: $action")
                                RnaControllerNetworkBridge.handleTouchpadPacketOnTv(dx, dy, action)
                            }
                            "RM" -> if (parts.size >= 3) {
                                val deviceId = parts[1]
                                val cmd = parts[2]
                                val arg = parts.getOrNull(3).orEmpty()
                                RnaControllerNetworkBridge.touchControllerActivity(deviceId, senderIp, cmd)
                                RnaControllerNetworkBridge.executeRemoteCommandOnTv(cmd, arg)
                            }
                        }
                    }
                }
            }
        } finally {
            wsOpen.set(false)
            wsClients.remove(wsHandle)
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // HTTP PARSING & STREAMING HELPERS
    // ══════════════════════════════════════════════════════════════════════════

    private fun parseHttpHeader(input: InputStream): HttpRequest? {
        val rawLine = readHeaderLine(input) ?: return null
        if (rawLine.isBlank()) return null
        val parts = rawLine.split(' ')
        if (parts.size < 2) return null
        val method = parts[0].uppercase(Locale.US)
        val fullTarget = parts[1]
        val qIdx = fullTarget.indexOf('?')
        val rawPath = if (qIdx >= 0) fullTarget.substring(0, qIdx) else fullTarget
        val path = runCatching { URLDecoder.decode(rawPath, "UTF-8") }.getOrDefault(rawPath)
        val query = mutableMapOf<String, String>()
        if (qIdx >= 0 && qIdx + 1 < fullTarget.length) {
            fullTarget.substring(qIdx + 1).split('&').forEach { kv ->
                val eq = kv.indexOf('=')
                if (eq > 0) {
                    val k = runCatching { URLDecoder.decode(kv.substring(0, eq), "UTF-8") }.getOrDefault("")
                    val v = runCatching { URLDecoder.decode(kv.substring(eq + 1), "UTF-8") }.getOrDefault("")
                    if (k.isNotEmpty()) query[k] = v
                }
            }
        }

        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readHeaderLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.US)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }
        val contentLength = headers["content-length"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        return HttpRequest(method, path, query, headers, contentLength)
    }

    private fun readHeaderLine(input: InputStream): String? {
        val sb = StringBuilder()
        var sawByte = false
        while (true) {
            val ch = input.read()
            if (ch < 0) return if (sawByte) sb.toString() else null
            sawByte = true
            if (ch == '\n'.code) break
            if (ch != '\r'.code) sb.append(ch.toChar())
            if (sb.length > 8192) break
        }
        return sb.toString()
    }

    private fun readExact(input: InputStream, dest: ByteArray) {
        var off = 0
        while (off < dest.size) {
            val n = input.read(dest, off, dest.size - off)
            if (n <= 0) throw EOFException()
            off += n
        }
    }

    private fun readBodyJson(input: InputStream, contentLength: Long): JSONObject {
        if (contentLength <= 0L || contentLength > 4L * 1024L * 1024L) return JSONObject()
        val buf = ByteArray(contentLength.toInt())
        readExact(input, buf)
        val raw = String(buf, StandardCharsets.UTF_8)
        return runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
    }

    private fun serveAsset(context: Context, output: OutputStream, assetPath: String, contentType: String) {
        val bytes = runCatching { context.assets.open(assetPath).use { it.readBytes() } }.getOrNull()
        if (bytes == null) {
            writeEmptyResponse(output, 404, "Asset Not Found")
        } else {
            writeBytesResponse(output, 200, contentType, bytes, cacheControl = "no-store")
        }
    }

    private fun serveFontTtf(context: Context, output: OutputStream, fontId: String) {
        val resId: Int? = when (fontId) {
            "space_grotesk" -> R.font.space_grotesk
            "plus_jakarta_sans" -> R.font.plus_jakarta_sans
            "jetbrains_mono" -> R.font.jetbrains_mono
            else -> AppFontManager.allFonts.firstOrNull { it.id == fontId }?.fontResId
        }
        if (resId == null) {
            writeEmptyResponse(output, 404, "Font Not Found")
            return
        }
        val bytes = runCatching { context.resources.openRawResource(resId).use { it.readBytes() } }.getOrNull()
        if (bytes == null) {
            writeEmptyResponse(output, 404, "Font Error")
        } else {
            writeBytesResponse(output, 200, "font/ttf", bytes, cacheControl = "public, max-age=86400")
        }
    }

    private fun getOrRenderLogoPng(context: Context): ByteArray? {
        cachedLogoPng?.let { return it }
        return runCatching {
            val drawable = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground_img) ?: return null
            val w = 192
            val h = 192
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 95, baos)
            bmp.recycle()
            baos.toByteArray().also { cachedLogoPng = it }
        }.getOrNull()
    }

    private fun writeJsonResponse(output: OutputStream, status: Int, obj: JSONObject) {
        writeBytesResponse(
            output = output,
            status = status,
            contentType = "application/json; charset=utf-8",
            bytes = obj.toString().toByteArray(StandardCharsets.UTF_8),
            cacheControl = "no-store"
        )
    }

    private fun writeEmptyResponse(output: OutputStream, status: Int, reason: String) {
        val header = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Content-Length: 0\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
    }

    private fun writeBytesResponse(
        output: OutputStream,
        status: Int,
        contentType: String,
        bytes: ByteArray,
        cacheControl: String = "no-store",
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val header = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("Cache-Control: ").append(cacheControl).append("\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            extraHeaders.forEach { (k, v) -> append(k).append(": ").append(v).append("\r\n") }
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun streamFileResponse(
        output: OutputStream,
        file: File,
        contentType: String,
        downloadName: String
    ) {
        val safeDlName = downloadName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(file.length()).append("\r\n")
            append("Content-Disposition: attachment; filename=\"").append(safeDlName).append("\"\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        FileInputStream(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
            }
        }
        output.flush()
    }
}
