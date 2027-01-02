package com.frostysys.chrome.ai

import android.content.Context
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.TriggerStore
import com.frostysys.chrome.model.WebAiApiConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID

/**
 * Lightweight pure-Kotlin OpenAI-compatible localhost HTTP server (zero external Gradle deps).
 * Exposes enabled `.stra` Web AI API bridge configs at:
 *   GET  /health
 *   GET  /v1/models
 *   POST /v1/chat/completions  (supports JSON & SSE stream: true)
 */
object LocalOpenAiServer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val MAX_CONCURRENT_COMPLETIONS = 2
    private const val COMPLETION_TIMEOUT_MS = 60_000L
    private val completionSlots = java.util.concurrent.Semaphore(MAX_CONCURRENT_COMPLETIONS, true)

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var running = false
    @Volatile var lastError: String = ""
        private set
    @Volatile var activeEndpoint: String = ""
        private set

    fun isRunning(): Boolean = running && serverSocket?.isClosed == false

    @Synchronized
    fun start(ctx: Context): Boolean {
        if (isRunning()) return true
        val app = ctx.applicationContext
        val rawHost = ChromePrefs.getLocalAiServerHost(app).trim().ifBlank { "127.0.0.1" }
        val port = ChromePrefs.getLocalAiServerPort(app)
        // Always ensure a 32-byte Keystore-backed Bearer token exists before binding
        ChromePrefs.getOrCreateLocalAiServerKey(app)
        return try {
            val addr = when (rawHost.lowercase()) {
                "127.0.0.1", "localhost" -> InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
                "::1", "[::1]" -> InetAddress.getLoopbackAddress()
                else -> {
                    running = false
                    lastError = "Refusing to bind Local AI Server to non-loopback address ($rawHost). Use 127.0.0.1 or localhost."
                    return false
                }
            }
            val ss = ServerSocket(port, 16, addr)
            serverSocket = ss
            running = true
            lastError = ""
            activeEndpoint = "http://$rawHost:$port/v1"
            scope.launch { acceptLoop(app, ss) }
            true
        } catch (e: Exception) {
            running = false
            lastError = e.message ?: "Failed to bind $rawHost:$port"
            false
        }
    }

    @Synchronized
    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeEndpoint = ""
    }

    fun restart(ctx: Context): Boolean {
        stop()
        return start(ctx)
    }

    private fun acceptLoop(app: Context, ss: ServerSocket) {
        while (running && !ss.isClosed) {
            val sock = runCatching { ss.accept() }.getOrNull() ?: break
            scope.launch { handleClient(app, sock) }
        }
        running = false
    }

    private fun handleClient(app: Context, socket: Socket) {
        socket.use { s ->
            s.soTimeout = 120_000
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            val headerBytes = ByteArrayOutputStream()
            var prev3 = -1; var prev2 = -1; var prev1 = -1
            var foundEnd = false
            while (headerBytes.size() < 65_536) {
                val b = input.read()
                if (b == -1) break
                headerBytes.write(b)
                if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                    foundEnd = true
                    break
                }
                prev3 = prev2; prev2 = prev1; prev1 = b
            }
            if (!foundEnd) return

            val headerLines = headerBytes.toString("UTF-8").split("\r\n").filter { it.isNotEmpty() }
            if (headerLines.isEmpty()) return
            val reqParts = headerLines[0].split(" ")
            val method = reqParts.getOrNull(0)?.uppercase().orEmpty()
            val path = reqParts.getOrNull(1)?.substringBefore("?").orEmpty()

            val headers = mutableMapOf<String, String>()
            for (i in 1 until headerLines.size) {
                val colon = headerLines[i].indexOf(':')
                if (colon > 0) {
                    headers[headerLines[i].substring(0, colon).trim().lowercase()] =
                        headerLines[i].substring(colon + 1).trim()
                }
            }

            if (method == "OPTIONS") {
                sendResponse(output, 204, "No Content", "text/plain", "")
                return
            }

            // Mandatory Bearer API key guard (constant-time comparison) for all non-health endpoints
            val expectedKey = ChromePrefs.getOrCreateLocalAiServerKey(app)
            if (path != "/health" && path != "/") {
                val auth = headers["authorization"].orEmpty()
                val provided = if (auth.startsWith("Bearer ", ignoreCase = true)) {
                    auth.substring(7).trim()
                } else {
                    headers["x-api-key"].orEmpty().trim()
                }
                val expectedBytes = expectedKey.toByteArray(Charsets.UTF_8)
                val providedBytes = provided.toByteArray(Charsets.UTF_8)
                val ok = providedBytes.isNotEmpty() && MessageDigest.isEqual(expectedBytes, providedBytes)
                if (!ok) {
                    val err = JSONObject().put("error", JSONObject().put("message", "Invalid or missing Bearer API key").put("type", "auth_error"))
                    sendResponse(output, 401, "Unauthorized", "application/json", err.toString())
                    return
                }
            }

            val contentLen = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 4 * 1024 * 1024) ?: 0
            val bodyBuf = ByteArray(contentLen)
            var readTotal = 0
            while (readTotal < contentLen) {
                val n = input.read(bodyBuf, readTotal, contentLen - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            val bodyStr = String(bodyBuf, 0, readTotal, Charsets.UTF_8)

            when {
                method == "GET" && (path == "/health" || path == "/") -> {
                    val apis = TriggerStore.getEnabledAiApis(app)
                    val json = JSONObject()
                        .put("status", "ok")
                        .put("service", "Chrome on Steroids Local OpenAI Bridge")
                        .put("endpoint", activeEndpoint)
                        .put("enabledApis", apis.size)
                    sendResponse(output, 200, "OK", "application/json", json.toString())
                }
                method == "GET" && (path == "/v1/models" || path == "/models") -> {
                    val data = JSONArray()
                    val nowSec = System.currentTimeMillis() / 1000L
                    TriggerStore.getEnabledAiApis(app).forEach { cfg ->
                        if (cfg.models.isEmpty()) {
                            data.put(
                                JSONObject()
                                    .put("id", slug(cfg.name))
                                    .put("object", "model")
                                    .put("created", nowSec)
                                    .put("owned_by", "chrome-on-steroids-stra")
                            )
                        } else {
                            cfg.models.forEach { m ->
                                data.put(
                                    JSONObject()
                                        .put("id", m.apiName)
                                        .put("object", "model")
                                        .put("created", nowSec)
                                        .put("owned_by", cfg.name)
                                )
                            }
                        }
                    }
                    sendResponse(output, 200, "OK", "application/json", JSONObject().put("object", "list").put("data", data).toString())
                }
                method == "POST" && (path == "/v1/chat/completions" || path == "/chat/completions") -> {
                    handleChatCompletion(app, bodyStr, output)
                }
                else -> {
                    val err = JSONObject().put("error", JSONObject().put("message", "Not found: $method $path"))
                    sendResponse(output, 404, "Not Found", "application/json", err.toString())
                }
            }
        }
    }

    private fun handleChatCompletion(app: Context, bodyStr: String, output: OutputStream) {
        val reqJson = runCatching { JSONObject(bodyStr) }.getOrElse {
            sendResponse(output, 400, "Bad Request", "application/json", """{"error":{"message":"Invalid JSON"}}""")
            return
        }
        val requestedModel = reqJson.optString("model").trim()
        val wantsStream = reqJson.optBoolean("stream", false)
        val msgs = reqJson.optJSONArray("messages") ?: JSONArray()
        val flattenedPrompt = buildString {
            for (i in 0 until msgs.length()) {
                val m = msgs.optJSONObject(i) ?: continue
                val role = m.optString("role", "user")
                val content = m.optString("content", "")
                if (content.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    if (msgs.length() > 1 && role != "user") append("${role.uppercase()}: ")
                    append(content)
                }
            }
        }.trim()

        if (flattenedPrompt.isBlank()) {
            sendResponse(output, 400, "Bad Request", "application/json", """{"error":{"message":"messages is empty"}}""")
            return
        }

        val targetConfig = resolveTargetConfig(app, requestedModel)
        if (targetConfig == null) {
            sendResponse(
                output,
                404,
                "Not Found",
                "application/json",
                """{"error":{"message":"No enabled .stra Web AI API configured for model '$requestedModel'."}}"""
            )
            return
        }

        val acquired = completionSlots.tryAcquire(5, java.util.concurrent.TimeUnit.SECONDS)
        if (!acquired) {
            sendResponse(output, 429, "Too Many Requests", "application/json", """{"error":{"message":"Server busy — max concurrent AI completions reached"}}""")
            return
        }
        val timedOut: Boolean
        val result: Result<String>? = try {
            val res = runBlocking(Dispatchers.IO) {
                kotlinx.coroutines.withTimeoutOrNull(COMPLETION_TIMEOUT_MS) {
                    WebAutomationEngine.runWebAiCompletion(app, targetConfig, requestedModel.ifBlank { null }, flattenedPrompt)
                }
            }
            timedOut = (res == null)
            res
        } finally {
            completionSlots.release()
        }
        if (timedOut || result == null) {
            val eJson = JSONObject().put(
                "error",
                JSONObject()
                    .put("message", "Completion timed out after ${COMPLETION_TIMEOUT_MS / 1000}s")
                    .put("type", "timeout_error")
            )
            sendResponse(output, 408, "Request Timeout", "application/json", eJson.toString())
            return
        }
        result.onSuccess { reply ->
            val modelId = requestedModel.ifBlank { slug(targetConfig.name) }
            val created = System.currentTimeMillis() / 1000L
            val id = "chatcmpl-${UUID.randomUUID().toString().take(12)}"
            if (wantsStream) {
                val chunk = JSONObject()
                    .put("id", id)
                    .put("object", "chat.completion.chunk")
                    .put("created", created)
                    .put("model", modelId)
                    .put("choices", JSONArray().put(
                        JSONObject()
                            .put("index", 0)
                            .put("delta", JSONObject().put("role", "assistant").put("content", reply))
                            .put("finish_reason", JSONObject.NULL)
                    ))
                val doneChunk = JSONObject()
                    .put("id", id)
                    .put("object", "chat.completion.chunk")
                    .put("created", created)
                    .put("model", modelId)
                    .put("choices", JSONArray().put(
                        JSONObject()
                            .put("index", 0)
                            .put("delta", JSONObject())
                            .put("finish_reason", "stop")
                    ))
                val sse = "data: $chunk\n\ndata: $doneChunk\n\ndata: [DONE]\n\n"
                sendResponse(output, 200, "OK", "text/event-stream", sse)
            } else {
                val resp = JSONObject()
                    .put("id", id)
                    .put("object", "chat.completion")
                    .put("created", created)
                    .put("model", modelId)
                    .put("choices", JSONArray().put(
                        JSONObject()
                            .put("index", 0)
                            .put("message", JSONObject().put("role", "assistant").put("content", reply))
                            .put("finish_reason", "stop")
                    ))
                    .put("usage", JSONObject().put("prompt_tokens", flattenedPrompt.length / 4).put("completion_tokens", reply.length / 4).put("total_tokens", (flattenedPrompt.length + reply.length) / 4))
                sendResponse(output, 200, "OK", "application/json", resp.toString())
            }
        }.onFailure { err ->
            val eJson = JSONObject().put("error", JSONObject().put("message", err.message ?: "Bridge error").put("type", "bridge_error"))
            sendResponse(output, 502, "Bad Gateway", "application/json", eJson.toString())
        }
    }

    private fun resolveTargetConfig(app: Context, requestedModel: String): WebAiApiConfig? {
        val enabled = TriggerStore.getEnabledAiApis(app)
        if (enabled.isEmpty()) return null
        if (requestedModel.isNotBlank()) {
            enabled.firstOrNull { cfg -> cfg.models.any { it.apiName.equals(requestedModel, true) } }?.let { return it }
            enabled.firstOrNull { slug(it.name).equals(requestedModel, true) || it.name.equals(requestedModel, true) }?.let { return it }
        }
        return enabled.first()
    }

    private fun sendResponse(out: OutputStream, code: Int, statusText: String, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: $contentType; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        runCatching {
            out.write(headers)
            if (bytes.isNotEmpty()) out.write(bytes)
            out.flush()
        }
    }

    fun slug(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "web-ai" }
}
