package com.frostysys.ui.tv

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.StringReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.EnumSet
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class NetworkShareProtocol(val label: String) {
    SMB("SMB"),
    WEBDAV("WebDAV")
}

data class SavedNetworkShare(
    val id: String,
    val name: String,
    val protocol: NetworkShareProtocol,
    val host: String,
    val port: Int,
    val shareOrBasePath: String,
    val username: String,
    val password: String,
    val anonymous: Boolean
) {
    val effectivePort: Int
        get() = when {
            port > 0 -> port
            protocol == NetworkShareProtocol.SMB -> 445
            host.trim().startsWith("https://", ignoreCase = true) -> 443
            else -> 80
        }

    fun buildResumeKey(relativePath: String): String {
        val cleanRel = relativePath.trimStart('/')
        return "$SHARE_VIDEO_KEY_PREFIX$id|$cleanRel"
    }

    companion object {
        const val SHARE_VIDEO_KEY_PREFIX = "RNA_SHARE_VID:"
    }
}

data class RemoteShareEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val mimeType: String = ""
) {
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
}

object RnaNetworkShareEngine {

    private const val PREFS_SHARES = "rna_tv_network_shares_prefs"
    private const val KEY_SHARES_JSON = "saved_network_shares_v1"

    private val videoExtensions = setOf("mp4", "mkv", "mov", "webm", "avi", "m2ts", "ts", "mts", "m4v", "3gp")
    private val audioExtensions = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "opus")
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic")

    fun isVideoEntry(entry: RemoteShareEntry): Boolean = !entry.isDirectory && entry.extension in videoExtensions
    fun isAudioEntry(entry: RemoteShareEntry): Boolean = !entry.isDirectory && entry.extension in audioExtensions
    fun isImageEntry(entry: RemoteShareEntry): Boolean = !entry.isDirectory && entry.extension in imageExtensions
    fun isApkEntry(entry: RemoteShareEntry): Boolean = !entry.isDirectory && entry.extension == "apk"
    fun isRnaEntry(entry: RemoteShareEntry): Boolean = !entry.isDirectory && entry.extension == "rna"

    fun guessMimeType(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "ts", "m2ts", "mts" -> "video/mp2t"
            "3gp" -> "video/3gpp"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "aac" -> "audio/aac"
            "ogg", "opus" -> "audio/ogg"
            "m4a" -> "audio/mp4"
            "apk" -> "application/vnd.android.package-archive"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val smbConfig: SmbConfig by lazy {
        SmbConfig.builder()
            .withTimeout(12, TimeUnit.SECONDS)
            .withSoTimeout(25, TimeUnit.SECONDS)
            .withMultiProtocolNegotiate(true)
            .build()
    }

    fun loadSavedShares(context: Context): List<SavedNetworkShare> {
        val prefs = context.getSharedPreferences(PREFS_SHARES, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SHARES_JSON, "[]") ?: "[]"
        val list = mutableListOf<SavedNetworkShare>()
        var migratedPlaintext = false
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val proto = runCatching {
                    NetworkShareProtocol.valueOf(obj.optString("protocol", "SMB"))
                }.getOrDefault(NetworkShareProtocol.SMB)
                val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
                val host = obj.optString("host", "").trim()
                if (host.isBlank()) continue
                val rawPass = obj.optString("password", "")
                val plainPass = when {
                    rawPass.isEmpty() -> ""
                    rawPass.startsWith(com.frostysys.util.RnaKeystoreCrypto.VERSION_PREFIX) -> {
                        com.frostysys.util.RnaKeystoreCrypto.decrypt(rawPass, context)
                    }
                    else -> {
                        migratedPlaintext = true
                        rawPass
                    }
                }
                list.add(
                    SavedNetworkShare(
                        id = id,
                        name = obj.optString("name", host).ifBlank { host },
                        protocol = proto,
                        host = host,
                        port = obj.optInt("port", if (proto == NetworkShareProtocol.SMB) 445 else 80),
                        shareOrBasePath = obj.optString("shareOrBasePath", ""),
                        username = obj.optString("username", ""),
                        password = plainPass,
                        anonymous = obj.optBoolean("anonymous", false)
                    )
                )
            }
        }
        if (migratedPlaintext && list.isNotEmpty()) {
            runCatching { persistShares(context, list) }
        }
        return list
    }

    fun saveShare(context: Context, share: SavedNetworkShare) {
        val current = loadSavedShares(context).toMutableList()
        val idx = current.indexOfFirst { it.id == share.id }
        if (idx >= 0) current[idx] = share else current.add(share)
        persistShares(context, current)
    }

    fun deleteShare(context: Context, shareId: String) {
        val current = loadSavedShares(context).filterNot { it.id == shareId }
        persistShares(context, current)
    }

    fun findShareById(context: Context, shareId: String): SavedNetworkShare? {
        return loadSavedShares(context).firstOrNull { it.id == shareId }
    }

    private fun persistShares(context: Context, shares: List<SavedNetworkShare>) {
        val arr = JSONArray()
        shares.forEach { s ->
            val encPass = if (s.password.isNotEmpty()) {
                val enc = com.frostysys.util.RnaKeystoreCrypto.encrypt(s.password, context)
                if (enc.startsWith(com.frostysys.util.RnaKeystoreCrypto.VERSION_PREFIX)) enc else ""
            } else {
                ""
            }
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("protocol", s.protocol.name)
                    put("host", s.host)
                    put("port", s.port)
                    put("shareOrBasePath", s.shareOrBasePath)
                    put("username", s.username)
                    put("password", encPass)
                    put("anonymous", s.anonymous)
                }
            )
        }
        context.getSharedPreferences(PREFS_SHARES, Context.MODE_PRIVATE)
            .edit().putString(KEY_SHARES_JSON, arr.toString()).apply()
    }

    internal fun buildSmbAuth(share: SavedNetworkShare): AuthenticationContext {
        if (share.anonymous || share.username.isBlank()) {
            return AuthenticationContext.anonymous()
        }
        val rawUser = share.username.trim()
        val domain = if (rawUser.contains('\\')) rawUser.substringBefore('\\') else ""
        val user = if (rawUser.contains('\\')) rawUser.substringAfter('\\') else rawUser
        return AuthenticationContext(user, share.password.toCharArray(), domain)
    }

    internal fun splitSmbShareAndSubPath(share: SavedNetworkShare, relativePath: String): Pair<String, String> {
        val cleanedRoot = share.shareOrBasePath.replace('\\', '/').trim('/')
        val shareName = cleanedRoot.substringBefore('/')
        val rootSub = if (cleanedRoot.contains('/')) cleanedRoot.substringAfter('/') else ""
        val cleanRel = relativePath.replace('\\', '/').trim('/')
        val combined = listOf(rootSub, cleanRel).filter { it.isNotBlank() }.joinToString("\\")
        return shareName to combined
    }

    internal fun buildWebDavUrl(share: SavedNetworkShare, relativePath: String, asDirectory: Boolean = false): String {
        val rawHost = share.host.trim().trimEnd('/')
        val hasScheme = rawHost.startsWith("http://", ignoreCase = true) ||
            rawHost.startsWith("https://", ignoreCase = true)
        val baseWithScheme = if (hasScheme) rawHost else "http://$rawHost"
        val parsed = Uri.parse(baseWithScheme)
        val scheme = parsed.scheme ?: "http"
        val hostPart = parsed.host ?: rawHost
        val explicitPort = parsed.port
        val portSuffix = when {
            explicitPort > 0 -> ":$explicitPort"
            share.port > 0 && !(scheme == "http" && share.port == 80) && !(scheme == "https" && share.port == 443) -> ":${share.port}"
            else -> ""
        }
        val existingPath = parsed.encodedPath.orEmpty().trim('/')
        val shareBase = share.shareOrBasePath.trim('/')
        val rel = relativePath.trim('/')
        val allSegments = listOf(existingPath, shareBase, rel)
            .filter { it.isNotBlank() }
            .flatMap { it.split('/') }
            .filter { it.isNotBlank() }
            .joinToString("/") { seg -> Uri.encode(seg) }
        val suffix = if (asDirectory) "/" else ""
        return if (allSegments.isBlank()) {
            "$scheme://$hostPart$portSuffix/"
        } else {
            "$scheme://$hostPart$portSuffix/$allSegments$suffix"
        }
    }

    internal fun buildWebDavAuthHeader(share: SavedNetworkShare): String? {
        if (share.anonymous || share.username.isBlank()) return null
        return Credentials.basic(share.username.trim(), share.password)
    }

    suspend fun listShareDirectory(
        share: SavedNetworkShare,
        subPath: String = ""
    ): Result<List<RemoteShareEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            when (share.protocol) {
                NetworkShareProtocol.SMB -> listSmbDirectory(share, subPath)
                NetworkShareProtocol.WEBDAV -> listWebDavDirectory(share, subPath)
            }
        }
    }

    private fun listSmbDirectory(share: SavedNetworkShare, subPath: String): List<RemoteShareEntry> {
        val (shareName, smbDir) = splitSmbShareAndSubPath(share, subPath)
        require(shareName.isNotBlank()) { "SMB share name is required" }

        val client = SMBClient(smbConfig)
        return client.use { c ->
            c.connect(share.host.trim(), share.effectivePort).use { connection ->
                val session = connection.authenticate(buildSmbAuth(share))
                session.use { sess ->
                    val diskShare = sess.connectShare(shareName) as? DiskShare
                        ?: throw IllegalStateException("Not a disk share: $shareName")
                    diskShare.use { ds ->
                        val items = ds.list(smbDir)
                        val cleanSub = subPath.replace('\\', '/').trim('/')
                        items.mapNotNull { info ->
                            val name = info.fileName ?: return@mapNotNull null
                            if (name == "." || name == ".." || name.startsWith(".")) return@mapNotNull null
                            val isDir = EnumWithValue.EnumUtils.isSet(
                                info.fileAttributes,
                                FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                            )
                            val rel = if (cleanSub.isBlank()) name else "$cleanSub/$name"
                            RemoteShareEntry(
                                name = name,
                                relativePath = rel,
                                isDirectory = isDir,
                                sizeBytes = if (isDir) 0L else info.endOfFile,
                                mimeType = if (isDir) "" else guessMimeType(name)
                            )
                        }.sortedWith(
                            compareBy<RemoteShareEntry>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) })
                        )
                    }
                }
            }
        }
    }

    private fun listWebDavDirectory(share: SavedNetworkShare, subPath: String): List<RemoteShareEntry> {
        return runCatching {
            val url = buildWebDavUrl(share, subPath, asDirectory = true)
            val propfindXml = """<?xml version="1.0" encoding="utf-8"?><D:propfind xmlns:D="DAV:">  <D:prop>    <D:displayname/>    <D:getcontentlength/>    <D:getcontenttype/>    <D:resourcetype/>  </D:prop></D:propfind>""".toRequestBody("application/xml; charset=utf-8".toMediaType())
            val reqBuilder = Request.Builder()
                .url(url)
                .method("PROPFIND", propfindXml)
                .header("Depth", "1")
            buildWebDavAuthHeader(share)?.let { reqBuilder.header("Authorization", it) }
            val xmlBody = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 207) {
                    throw IllegalStateException("WebDAV HTTP ${resp.code}")
                }
                resp.body?.string().orEmpty()
            }
            parseWebDavPropfindXml(xmlBody, url, subPath)
        }.getOrElse { exc ->
            android.util.Log.e("RnaNetworkShareEngine", "WebDAV listing failed for ${share.name} ($subPath): ${exc.message}")
            emptyList()
        }
    }

    private fun parseWebDavPropfindXml(
        xml: String,
        requestUrl: String,
        currentSubPath: String
    ): List<RemoteShareEntry> {
        if (xml.isBlank()) return emptyList()
        val entries = mutableListOf<RemoteShareEntry>()
        val requestPathNormalized = Uri.parse(requestUrl).path.orEmpty().trimEnd('/')
        val cleanSub = currentSubPath.trim('/')

        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }

        var inResponse = false
        var currentTag = ""
        var href = ""
        var isCollection = false
        var contentLength = 0L
        var contentType = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':').lowercase(Locale.ROOT)
                    currentTag = tag
                    if (tag == "response") {
                        inResponse = true
                        href = ""
                        isCollection = false
                        contentLength = 0L
                        contentType = ""
                    } else if (inResponse && tag == "collection") {
                        isCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            when (currentTag) {
                                "href" -> href += txt
                                "getcontentlength" -> contentLength = txt.toLongOrNull() ?: contentLength
                                "getcontenttype" -> contentType = txt
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':').lowercase(Locale.ROOT)
                    if (tag == "response" && inResponse) {
                        inResponse = false
                        val rawPath = runCatching {
                            val u = Uri.parse(href)
                            u.path ?: href
                        }.getOrDefault(href)
                        val decodedPath = runCatching {
                            URLDecoder.decode(rawPath, "UTF-8")
                        }.getOrDefault(rawPath).trimEnd('/')

                        val isSelf = decodedPath.equals(requestPathNormalized, ignoreCase = true) ||
                            decodedPath.equals(URLDecoder.decode(requestPathNormalized, "UTF-8"), ignoreCase = true)
                        if (!isSelf && decodedPath.isNotBlank()) {
                            val name = decodedPath.substringAfterLast('/').trim()
                            if (name.isNotBlank() && !name.startsWith(".")) {
                                val rel = if (cleanSub.isBlank()) name else "$cleanSub/$name"
                                val finalIsDir = isCollection || href.endsWith("/")
                                entries.add(
                                    RemoteShareEntry(
                                        name = name,
                                        relativePath = rel,
                                        isDirectory = finalIsDir,
                                        sizeBytes = if (finalIsDir) 0L else contentLength,
                                        mimeType = if (finalIsDir) "" else contentType.ifBlank { guessMimeType(name) }
                                    )
                                )
                            }
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        return entries.sortedWith(
            compareBy<RemoteShareEntry>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) })
        )
    }

    suspend fun downloadRemoteFile(
        share: SavedNetworkShare,
        entry: RemoteShareEntry,
        destFile: File,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.mkdirs()
            when (share.protocol) {
                NetworkShareProtocol.SMB -> downloadSmbFile(share, entry.relativePath, entry.sizeBytes, destFile, onProgress)
                NetworkShareProtocol.WEBDAV -> downloadWebDavFile(share, entry.relativePath, entry.sizeBytes, destFile, onProgress)
            }
            destFile
        }
    }

    private fun downloadSmbFile(
        share: SavedNetworkShare,
        relativePath: String,
        expectedSize: Long,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ) {
        val (shareName, smbPath) = splitSmbShareAndSubPath(share, relativePath)
        SMBClient(smbConfig).use { client ->
            client.connect(share.host.trim(), share.effectivePort).use { conn ->
                conn.authenticate(buildSmbAuth(share)).use { session ->
                    val ds = session.connectShare(shareName) as DiskShare
                    ds.use { diskShare ->
                        diskShare.openFile(
                            smbPath,
                            EnumSet.of(AccessMask.GENERIC_READ),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OPEN,
                            null
                        ).use { rf ->
                            val total = rf.fileInformation.standardInformation.endOfFile.takeIf { it > 0L } ?: expectedSize
                            val buf = ByteArray(65536)
                            var offset = 0L
                            BufferedOutputStream(FileOutputStream(destFile), 65536).use { out ->
                                while (true) {
                                    val read = rf.read(buf, offset, 0, buf.size)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                    offset += read
                                    onProgress(offset, total)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun downloadWebDavFile(
        share: SavedNetworkShare,
        relativePath: String,
        expectedSize: Long,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ) {
        val url = buildWebDavUrl(share, relativePath, asDirectory = false)
        val reqBuilder = Request.Builder().url(url).get()
        buildWebDavAuthHeader(share)?.let { reqBuilder.header("Authorization", it) }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Empty body")
            val total = body.contentLength().takeIf { it > 0L } ?: expectedSize
            val buf = ByteArray(65536)
            var copied = 0L
            body.byteStream().use { input ->
                BufferedOutputStream(FileOutputStream(destFile), 65536).use { out ->
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        copied += r
                        onProgress(copied, total)
                    }
                }
            }
        }
    }

    /**
     * Local HTTP Range proxy so Android MediaPlayer streams SMB2/3 and authenticated WebDAV videos
     * seamlessly with full D-Pad Seekbar support.
     */
    object StreamProxy {
        private data class StreamTarget(
            val share: SavedNetworkShare,
            val relativePath: String,
            val knownSizeBytes: Long,
            val mimeType: String
        )

        private val targets = ConcurrentHashMap<String, StreamTarget>()
        private val executor = Executors.newCachedThreadPool()
        private var serverSocket: ServerSocket? = null
        private var boundPort: Int = -1

        @Synchronized
        private fun ensureStarted(): Int {
            val existing = serverSocket
            if (existing != null && !existing.isClosed && boundPort > 0) {
                return boundPort
            }
            val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            boundPort = ss.localPort
            val acceptThread = Thread {
                while (!ss.isClosed) {
                    try {
                        val sock = ss.accept()
                        executor.submit { handleClient(sock) }
                    } catch (_: Exception) {
                        break
                    }
                }
            }.apply {
                isDaemon = true
                name = "RnaShareStreamProxy"
            }
            acceptThread.start()
            return boundPort
        }

        fun registerStream(share: SavedNetworkShare, entry: RemoteShareEntry): String {
            val port = ensureStarted()
            val token = UUID.randomUUID().toString()
            val cleanName = Uri.encode(entry.name)
            targets[token] = StreamTarget(
                share = share,
                relativePath = entry.relativePath,
                knownSizeBytes = entry.sizeBytes,
                mimeType = entry.mimeType.ifBlank { guessMimeType(entry.name) }
            )
            return "http://127.0.0.1:$port/stream/$token/$cleanName"
        }

        private fun handleClient(socket: Socket) {
            socket.use { sock ->
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val path = parts[1]
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase(Locale.US)] =
                            line.substring(idx + 1).trim()
                    }
                }

                val token = path.removePrefix("/stream/").substringBefore('/').substringBefore('?')
                val target = targets[token]
                if (target == null) {
                    val out = sock.getOutputStream()
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    out.flush()
                    return
                }

                when (target.share.protocol) {
                    NetworkShareProtocol.SMB -> serveSmbStream(sock, target, method, headers["range"])
                    NetworkShareProtocol.WEBDAV -> serveWebDavStream(sock, target, method, headers["range"])
                }
            }
        }

        private fun parseRangeHeader(rangeHeader: String?, totalSize: Long): Pair<Long, Long>? {
            if (rangeHeader.isNullOrBlank() || totalSize <= 0L) return null
            val clean = rangeHeader.trim().lowercase(Locale.US)
            if (!clean.startsWith("bytes=")) return null
            val spec = clean.removePrefix("bytes=").substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash < 0) return null
            val startStr = spec.substring(0, dash).trim()
            val endStr = spec.substring(dash + 1).trim()
            val start: Long
            val end: Long
            if (startStr.isEmpty()) {
                val suffix = endStr.toLongOrNull() ?: return null
                start = (totalSize - suffix).coerceAtLeast(0L)
                end = totalSize - 1L
            } else {
                start = startStr.toLongOrNull() ?: return null
                end = if (endStr.isEmpty()) totalSize - 1L else (endStr.toLongOrNull() ?: (totalSize - 1L)).coerceAtMost(totalSize - 1L)
            }
            if (start > end || start >= totalSize) return null
            return start to end
        }

        private fun serveSmbStream(
            sock: Socket,
            target: StreamTarget,
            method: String,
            rangeHeader: String?
        ) {
            val out = BufferedOutputStream(sock.getOutputStream(), 65536)
            val (shareName, smbPath) = splitSmbShareAndSubPath(target.share, target.relativePath)
            SMBClient(smbConfig).use { client ->
                client.connect(target.share.host.trim(), target.share.effectivePort).use { conn ->
                    conn.authenticate(buildSmbAuth(target.share)).use { sess ->
                        val ds = sess.connectShare(shareName) as DiskShare
                        ds.use { diskShare ->
                            diskShare.openFile(
                                smbPath,
                                EnumSet.of(AccessMask.GENERIC_READ),
                                null,
                                SMB2ShareAccess.ALL,
                                SMB2CreateDisposition.FILE_OPEN,
                                null
                            ).use { rf ->
                                val totalSize = rf.fileInformation.standardInformation.endOfFile
                                    .takeIf { it > 0L } ?: target.knownSizeBytes
                                val range = parseRangeHeader(rangeHeader, totalSize)
                                val start = range?.first ?: 0L
                                val end = range?.second ?: (totalSize - 1L).coerceAtLeast(0L)
                                val contentLength = if (totalSize > 0L) (end - start + 1L) else 0L

                                val headerSb = StringBuilder()
                                if (range != null) {
                                    headerSb.append("HTTP/1.1 206 Partial Content\r\n")
                                    headerSb.append("Content-Range: bytes $start-$end/$totalSize\r\n")
                                } else {
                                    headerSb.append("HTTP/1.1 200 OK\r\n")
                                }
                                headerSb.append("Accept-Ranges: bytes\r\n")
                                headerSb.append("Content-Type: ${target.mimeType}\r\n")
                                headerSb.append("Content-Length: $contentLength\r\n")
                                headerSb.append("Connection: close\r\n\r\n")
                                out.write(headerSb.toString().toByteArray())
                                out.flush()

                                if (method == "HEAD" || contentLength <= 0L) return

                                val buf = ByteArray(65536)
                                var offset = start
                                var remaining = contentLength
                                while (remaining > 0L) {
                                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                    val read = rf.read(buf, offset, 0, toRead)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                    offset += read
                                    remaining -= read
                                }
                                out.flush()
                            }
                        }
                    }
                }
            }
        }

        private fun serveWebDavStream(
            sock: Socket,
            target: StreamTarget,
            method: String,
            rangeHeader: String?
        ) {
            val out = BufferedOutputStream(sock.getOutputStream(), 65536)
            val url = buildWebDavUrl(target.share, target.relativePath, asDirectory = false)
            val reqBuilder = Request.Builder().url(url)
            if (method == "HEAD") {
                reqBuilder.head()
            } else {
                reqBuilder.get()
                if (!rangeHeader.isNullOrBlank()) {
                    reqBuilder.header("Range", rangeHeader)
                }
            }
            buildWebDavAuthHeader(target.share)?.let { reqBuilder.header("Authorization", it) }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val statusLine = "HTTP/1.1 ${resp.code} ${resp.message.ifBlank { "OK" }}\r\n"
                val headerSb = StringBuilder(statusLine)
                headerSb.append("Accept-Ranges: bytes\r\n")
                val cType = resp.header("Content-Type") ?: target.mimeType
                headerSb.append("Content-Type: $cType\r\n")
                val cRange = resp.header("Content-Range")
                if (!cRange.isNullOrBlank()) {
                    headerSb.append("Content-Range: $cRange\r\n")
                }
                val cLen = resp.header("Content-Length")?.toLongOrNull()
                    ?: resp.body?.contentLength()?.takeIf { it >= 0L }
                    ?: target.knownSizeBytes.takeIf { it > 0L }
                if (cLen != null) {
                    headerSb.append("Content-Length: $cLen\r\n")
                }
                headerSb.append("Connection: close\r\n\r\n")
                out.write(headerSb.toString().toByteArray())
                out.flush()

                if (method == "HEAD") return
                val body = resp.body ?: return
                val buf = ByteArray(65536)
                body.byteStream().use { input ->
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                    out.flush()
                }
            }
        }
    }
}
