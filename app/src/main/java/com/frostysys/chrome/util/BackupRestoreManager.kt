package com.frostysys.chrome.util

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import com.frostysys.BuildConfig
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.BookmarkItem
import com.frostysys.chrome.model.HistoryItem
import com.frostysys.chrome.model.ShortcutItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class BackupOptions(
    val includeBookmarks: Boolean = true,
    val includeSiteDataAndCookies: Boolean = false,
    val includeHistory: Boolean = true,
    val includeFavorites: Boolean = true,
    val includePerSiteConfigs: Boolean = true,
    val includeGeneralSettings: Boolean = true
)

data class BackupInspection(
    val formatVersion: Int,
    val sourceVersion: String,
    val sourceEdition: String,
    val exportedAt: String,
    val bookmarksCount: Int,
    val cookiesHostsCount: Int,
    val historyCount: Int,
    val favoritesCount: Int,
    val hasPerSiteConfigs: Boolean,
    val forcedWebViewHostsCount: Int,
    val hasGeneralSettings: Boolean,
    val rawJson: JSONObject,
    val cookieEntriesCount: Int = 0,
    val localStorageFilesCount: Int = 0,
    val isEncrypted: Boolean = false
)

sealed class BackupInspectOutcome {
    data class Ready(val inspection: BackupInspection) : BackupInspectOutcome()
    data class PassphraseRequired(val rawEnvelope: JSONObject) : BackupInspectOutcome()
}

data class BackupImportSummary(
    val bookmarksImported: Int = 0,
    val cookieHostsImported: Int = 0,
    val historyImported: Int = 0,
    val favoritesImported: Int = 0,
    val perSiteConfigsImported: Int = 0,
    val generalSettingsImported: Int = 0,
    val preservedForcedWebViewInWebViewEdition: Int = 0
)

private data class PortableCookie(
    val domain: String,
    val name: String,
    val value: String,
    val path: String,
    val isSecure: Boolean,
    val isHttpOnly: Boolean,
    val expiryEpochSec: Long,
    val sameSite: Int // -1 unspecified, 0 none, 1 lax, 2 strict
)

/**
 * Cross-edition `.data` Backup & Restore manager (format v2, backward-compatible with v1).
 * Exports and restores REAL cookies from:
 *  1. Android WebView Chromium SQLite DB (`app_webview/Default/Cookies` & `app_webview/Cookies`)
 *  2. Mozilla GeckoView SQLite DB (`files/mozilla/<profile>/cookies.sqlite`)
 *  3. `CookieManager.getCookie()` fallback across known hosts & root domains
 * Plus WebView `Local Storage/leveldb` files so Google logins and site storage genuinely restore
 * across updates and between GeckoView+WebView (`com.frostysys.chromeonsteroids`)
 * and WebView-only (`com.frostysys.chromeonsteroids2`).
 */
object BackupRestoreManager {
    private const val FORMAT_ID = "chrome_on_steroids_backup"
    private const val ENCRYPTED_FORMAT_ID = "chrome_on_steroids_backup_enc"
    private const val FORMAT_VERSION = 3
    private const val KDF_ITERATIONS = 200_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val CHROME_EPOCH_OFFSET_SEC = 11644473600L // seconds between 1601-01-01 and 1970-01-01
    private const val MAX_LOCAL_STORAGE_TOTAL_BYTES = 24L * 1024L * 1024L // 24 MB safety cap

    /** RFC 2898 PBKDF2-HMAC-SHA256 using HmacSHA256 directly so it works on API 23+. */
    private fun pbkdf2HmacSha256(password: CharArray, salt: ByteArray, iterations: Int, keyBytes: Int = 32): ByteArray {
        val passBytes = String(password).toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(passBytes, "HmacSHA256"))
        }
        val hLen = mac.macLength
        val blocks = (keyBytes + hLen - 1) / hLen
        val out = ByteArray(blocks * hLen)
        val intBuf = ByteArray(4)
        for (block in 1..blocks) {
            intBuf[0] = (block ushr 24).toByte()
            intBuf[1] = (block ushr 16).toByte()
            intBuf[2] = (block ushr 8).toByte()
            intBuf[3] = block.toByte()
            mac.reset()
            mac.update(salt)
            var u = mac.doFinal(intBuf)
            val t = u.copyOf()
            for (i in 2..iterations) {
                mac.reset()
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, out, (block - 1) * hLen, hLen)
        }
        passBytes.fill(0)
        return out.copyOf(keyBytes)
    }

    private fun encryptPayload(plaintextJson: String, passphrase: String): JSONObject {
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = pbkdf2HmacSha256(passphrase.toCharArray(), salt, KDF_ITERATIONS, 32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))
        key.fill(0)
        return JSONObject().apply {
            put("format", ENCRYPTED_FORMAT_ID)
            put("format_version", FORMAT_VERSION)
            put("kdf", "PBKDF2-HMAC-SHA256")
            put("iterations", KDF_ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(ct, Base64.NO_WRAP))
        }
    }

    fun decryptEnvelope(envelope: JSONObject, passphrase: String): Result<BackupInspection> = runCatching {
        require(passphrase.isNotEmpty()) { "Passphrase is required to decrypt this backup." }
        val iterations = envelope.optInt("iterations", KDF_ITERATIONS).coerceIn(10_000, 1_000_000)
        val salt = Base64.decode(envelope.getString("salt"), Base64.DEFAULT)
        val iv = Base64.decode(envelope.getString("iv"), Base64.DEFAULT)
        val ct = Base64.decode(envelope.getString("ciphertext"), Base64.DEFAULT)
        val key = pbkdf2HmacSha256(passphrase.toCharArray(), salt, iterations, 32)
        val plainBytes = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.doFinal(ct)
        } catch (_: Throwable) {
            error("Incorrect passphrase or corrupted backup file.")
        } finally {
            key.fill(0)
        }
        val innerJson = JSONObject(String(plainBytes, Charsets.UTF_8))
        buildInspection(innerJson, isEncrypted = true)
    }

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val ed = if (BuildConfig.HAS_GECKOVIEW) "gecko" else "webview"
        return "ChromeOnSteroids-$ed-$stamp.data"
    }

    fun collectKnownSiteOrigins(ctx: Context): Set<String> {
        val hosts = mutableSetOf<String>()
        hosts.addAll(ChromePrefs.getKnownSiteHosts(ctx))
        runCatching {
            ChromeStore.loadBookmarks(ctx).forEach {
                val h = ChromePrefs.normalizeHost(it.url)
                if (h.contains(".")) hosts.add(h)
            }
        }
        runCatching {
            ChromeStore.loadHistory(ctx).forEach {
                val h = ChromePrefs.normalizeHost(it.url)
                if (h.contains(".")) hosts.add(h)
            }
        }
        runCatching {
            ChromeStore.loadShortcuts(ctx).forEach {
                val h = ChromePrefs.normalizeHost(it.url)
                if (h.contains(".")) hosts.add(h)
            }
        }
        return hosts
    }

    /** Counts real cookies per normalized host from WebView/GeckoView SQLite cookie DBs (safe temp copy). */
    fun countCookiesByHost(ctx: Context): Map<String, Int> {
        val counts = mutableMapOf<String, MutableSet<String>>()
        collectAllPortableCookies(ctx, emptySet()).forEach { c ->
            val host = c.domain.trimStart('.').lowercase(Locale.US)
            if (host.contains(".")) {
                counts.getOrPut(host) { mutableSetOf() }.add("${c.path}|${c.name}")
            }
        }
        return counts.mapValues { it.value.size }
    }

    private fun webViewCookieDbCandidates(ctx: Context): List<File> {
        val dataDir = ctx.applicationInfo.dataDir?.let { File(it) } ?: ctx.filesDir.parentFile ?: return emptyList()
        return listOf(
            File(dataDir, "app_webview/Default/Cookies"),
            File(dataDir, "app_webview/Cookies"),
            File(dataDir, "app_webview/Default/Network/Cookies")
        ).filter { it.isFile && it.length() > 0L }
    }

    private fun webViewLocalStorageDir(ctx: Context): File? {
        val dataDir = ctx.applicationInfo.dataDir?.let { File(it) } ?: ctx.filesDir.parentFile ?: return null
        return File(dataDir, "app_webview/Default/Local Storage/leveldb")
    }

    private fun geckoCookieDbFiles(ctx: Context): List<File> {
        val mozillaDir = File(ctx.filesDir, "mozilla")
        if (!mozillaDir.isDirectory) return emptyList()
        return mozillaDir.listFiles()
            ?.filter { it.isDirectory }
            ?.map { File(it, "cookies.sqlite") }
            ?.filter { it.isFile && it.length() > 0L }
            .orEmpty()
    }

    private fun copySqliteWithWal(src: File, tempBase: File): File? = runCatching {
        if (!src.isFile) return null
        src.copyTo(tempBase, overwrite = true)
        listOf("-wal", "-shm").forEach { suffix ->
            val sidecar = File(src.parentFile, src.name + suffix)
            if (sidecar.isFile) {
                sidecar.copyTo(File(tempBase.parentFile, tempBase.name + suffix), overwrite = true)
            }
        }
        tempBase
    }.getOrNull()

    private fun cleanupTempSqlite(tempBase: File) {
        runCatching { tempBase.delete() }
        runCatching { File(tempBase.parentFile, tempBase.name + "-wal").delete() }
        runCatching { File(tempBase.parentFile, tempBase.name + "-shm").delete() }
    }

    private fun tableColumns(db: SQLiteDatabase, table: String): Set<String> {
        val cols = mutableSetOf<String>()
        runCatching {
            db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext() && nameIdx >= 0) {
                    cols.add(c.getString(nameIdx).lowercase(Locale.US))
                }
            }
        }
        return cols
    }

    private fun readWebViewSqliteCookies(ctx: Context): List<PortableCookie> {
        val out = mutableListOf<PortableCookie>()
        webViewCookieDbCandidates(ctx).forEachIndexed { idx, dbFile ->
            val tmp = File(ctx.cacheDir, "cos_wv_cookies_$idx.sqlite")
            try {
                copySqliteWithWal(dbFile, tmp) ?: return@forEachIndexed
                SQLiteDatabase.openDatabase(tmp.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    val cols = tableColumns(db, "cookies")
                    if (!cols.contains("host_key") || !cols.contains("name") || !cols.contains("value")) return@use
                    val secureCol = if (cols.contains("is_secure")) "is_secure" else "0"
                    val httpOnlyCol = if (cols.contains("is_httponly")) "is_httponly" else "0"
                    val expiryCol = if (cols.contains("expires_utc")) "expires_utc" else "0"
                    val sameSiteCol = if (cols.contains("samesite")) "samesite" else "-1"
                    val pathCol = if (cols.contains("path")) "path" else "'/'"
                    val sql = "SELECT host_key, name, value, $pathCol, $secureCol, $httpOnlyCol, $expiryCol, $sameSiteCol FROM cookies"
                    db.rawQuery(sql, null).use { c ->
                        while (c.moveToNext()) {
                            val domain = c.getString(0)?.trim().orEmpty()
                            val name = c.getString(1)?.trim().orEmpty()
                            val value = c.getString(2).orEmpty()
                            val path = c.getString(3)?.takeIf { it.isNotBlank() } ?: "/"
                            val isSecure = c.getInt(4) != 0
                            val isHttpOnly = c.getInt(5) != 0
                            val rawExpiry = c.getLong(6)
                            val expirySec = if (rawExpiry > 0L) {
                                ((rawExpiry / 1_000_000L) - CHROME_EPOCH_OFFSET_SEC).coerceAtLeast(0L)
                            } else 0L
                            val sameSite = c.getInt(7)
                            if (domain.isNotEmpty() && name.isNotEmpty()) {
                                out.add(PortableCookie(domain, name, value, path, isSecure, isHttpOnly, expirySec, sameSite))
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                cleanupTempSqlite(tmp)
            }
        }
        return out
    }

    private fun readGeckoSqliteCookies(ctx: Context): List<PortableCookie> {
        val out = mutableListOf<PortableCookie>()
        geckoCookieDbFiles(ctx).forEachIndexed { idx, dbFile ->
            val tmp = File(ctx.cacheDir, "cos_gv_cookies_$idx.sqlite")
            try {
                copySqliteWithWal(dbFile, tmp) ?: return@forEachIndexed
                SQLiteDatabase.openDatabase(tmp.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    val cols = tableColumns(db, "moz_cookies")
                    if (!cols.contains("host") || !cols.contains("name") || !cols.contains("value")) return@use
                    val secureCol = if (cols.contains("issecure")) "isSecure" else "0"
                    val httpOnlyCol = if (cols.contains("ishttponly")) "isHttpOnly" else "0"
                    val expiryCol = if (cols.contains("expiry")) "expiry" else "0"
                    val sameSiteCol = if (cols.contains("samesite")) "sameSite" else "-1"
                    val pathCol = if (cols.contains("path")) "path" else "'/'"
                    val sql = "SELECT host, name, value, $pathCol, $secureCol, $httpOnlyCol, $expiryCol, $sameSiteCol FROM moz_cookies"
                    db.rawQuery(sql, null).use { c ->
                        while (c.moveToNext()) {
                            val domain = c.getString(0)?.trim().orEmpty()
                            val name = c.getString(1)?.trim().orEmpty()
                            val value = c.getString(2).orEmpty()
                            val path = c.getString(3)?.takeIf { it.isNotBlank() } ?: "/"
                            val isSecure = c.getInt(4) != 0
                            val isHttpOnly = c.getInt(5) != 0
                            val rawExpiry = c.getLong(6)
                            // Newer Firefox/Gecko versions store expiry in milliseconds if > 10^11
                            val expirySec = if (rawExpiry > 100_000_000_000L) rawExpiry / 1000L else rawExpiry
                            val sameSite = c.getInt(7)
                            if (domain.isNotEmpty() && name.isNotEmpty()) {
                                out.add(PortableCookie(domain, name, value, path, isSecure, isHttpOnly, expirySec, sameSite))
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                cleanupTempSqlite(tmp)
            }
        }
        return out
    }

    private fun rootDomainOf(host: String): String? {
        val parts = host.trimStart('.').lowercase(Locale.US).split(".").filter { it.isNotBlank() }
        if (parts.size < 2) return null
        return if (parts.size >= 3 && parts[parts.size - 2].length <= 3 && parts.last().length == 2) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }

    private fun collectAllPortableCookies(ctx: Context, knownHosts: Set<String>): List<PortableCookie> {
        runCatching { CookieManager.getInstance().flush() }
        val dedup = LinkedHashMap<String, PortableCookie>()

        // Prefer structured SQLite cookies (full domain, path, secure, httpOnly, expiry, sameSite)
        (readWebViewSqliteCookies(ctx) + readGeckoSqliteCookies(ctx)).forEach { c ->
            val key = "${c.domain.lowercase(Locale.US)}|${c.path}|${c.name}"
            val prev = dedup[key]
            if (prev == null || (prev.value.isEmpty() && c.value.isNotEmpty()) || c.expiryEpochSec > prev.expiryEpochSec) {
                dedup[key] = c
            }
        }

        // Supplement with CookieManager.getCookie() across known hosts and root domains
        if (knownHosts.isNotEmpty()) {
            val cm = runCatching { CookieManager.getInstance() }.getOrNull()
            val expanded = mutableSetOf<String>()
            knownHosts.forEach { h ->
                val clean = h.trimStart('.').lowercase(Locale.US)
                if (clean.contains(".")) {
                    expanded.add(clean)
                    rootDomainOf(clean)?.let { expanded.add(it) }
                }
            }
            expanded.forEach { host ->
                val raw = runCatching { cm?.getCookie("https://$host") }.getOrNull().orEmpty()
                if (raw.isNotBlank()) {
                    raw.split(";").forEach { part ->
                        val kv = part.trim()
                        val eq = kv.indexOf('=')
                        if (eq > 0) {
                            val name = kv.substring(0, eq).trim()
                            val value = kv.substring(eq + 1).trim()
                            val alreadyPresent = dedup.values.any {
                                it.name == name && (it.domain.equals(host, true) || it.domain.equals(".$host", true))
                            }
                            if (!alreadyPresent) {
                                // Persist fallback cookies for 1 year so they don't vanish as session cookies
                                val fallbackExp = (System.currentTimeMillis() / 1000L) + 31_536_000L
                                dedup["$host|/|$name"] = PortableCookie(
                                    domain = host,
                                    name = name,
                                    value = value,
                                    path = "/",
                                    isSecure = true,
                                    isHttpOnly = false,
                                    expiryEpochSec = fallbackExp,
                                    sameSite = -1
                                )
                            }
                        }
                    }
                }
            }
        }
        return dedup.values.toList()
    }

    private fun formatRfc1123Expiry(epochSec: Long): String {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("GMT")
        return fmt.format(Date(epochSec * 1000L))
    }

    private fun buildSetCookieHeader(c: PortableCookie): String {
        val sb = StringBuilder()
        sb.append("${c.name}=${c.value}")
        if (c.domain.startsWith(".")) {
            sb.append("; Domain=${c.domain}")
        }
        sb.append("; Path=${c.path.ifBlank { "/" }}")
        if (c.isSecure || c.name.startsWith("__Secure-") || c.name.startsWith("__Host-")) {
            sb.append("; Secure")
        }
        if (c.isHttpOnly) sb.append("; HttpOnly")
        when (c.sameSite) {
            0 -> sb.append("; SameSite=None")
            1 -> sb.append("; SameSite=Lax")
            2 -> sb.append("; SameSite=Strict")
        }
        val nowSec = System.currentTimeMillis() / 1000L
        if (c.expiryEpochSec > nowSec) {
            sb.append("; Expires=${formatRfc1123Expiry(c.expiryEpochSec)}")
            sb.append("; Max-Age=${(c.expiryEpochSec - nowSec).coerceAtLeast(1L)}")
        }
        return sb.toString()
    }

    private fun writeCookiesToGeckoSqlite(ctx: Context, cookies: List<PortableCookie>) {
        if (!BuildConfig.HAS_GECKOVIEW || cookies.isEmpty()) return
        geckoCookieDbFiles(ctx).forEach { dbFile ->
            runCatching {
                SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                    val cols = tableColumns(db, "moz_cookies")
                    if (!cols.contains("host") || !cols.contains("name") || !cols.contains("value")) return@use
                    val hasOriginAttrs = cols.contains("originattributes")
                    val hasBaseDomain = cols.contains("basedomain")
                    val hasCreation = cols.contains("creationtime")
                    val hasLastAccessed = cols.contains("lastaccessed")
                    val hasSameSite = cols.contains("samesite")
                    val hasInBrowser = cols.contains("inbrowser")
                    val hasSchemeMap = cols.contains("schememap")
                    val hasRawSameSite = cols.contains("rawsamesite")
                    val nowMicros = System.currentTimeMillis() * 1000L

                    // Detect whether existing expiry column uses seconds or milliseconds
                    var usesMillis = false
                    runCatching {
                        db.rawQuery("SELECT MAX(expiry) FROM moz_cookies", null).use { cur ->
                            if (cur.moveToFirst() && cur.getLong(0) > 100_000_000_000L) usesMillis = true
                        }
                    }

                    db.beginTransaction()
                    try {
                        cookies.forEach { c ->
                            val nowSec = System.currentTimeMillis() / 1000L
                            val expSec = if (c.expiryEpochSec > nowSec) c.expiryEpochSec else nowSec + 31_536_000L
                            val expVal = if (usesMillis) expSec * 1000L else expSec
                            val cv = android.content.ContentValues().apply {
                                put("host", c.domain)
                                put("name", c.name)
                                put("value", c.value)
                                put("path", c.path.ifBlank { "/" })
                                put("isSecure", if (c.isSecure) 1 else 0)
                                put("isHttpOnly", if (c.isHttpOnly) 1 else 0)
                                put("expiry", expVal)
                                if (hasOriginAttrs) put("originAttributes", "")
                                if (hasBaseDomain) put("baseDomain", rootDomainOf(c.domain) ?: c.domain.trimStart('.'))
                                if (hasCreation) put("creationTime", nowMicros)
                                if (hasLastAccessed) put("lastAccessed", nowMicros)
                                if (hasSameSite) put("sameSite", if (c.sameSite in 0..2) c.sameSite else 0)
                                if (hasRawSameSite) put("rawSameSite", if (c.sameSite in 0..2) c.sameSite else 0)
                                if (hasInBrowser) put("inBrowser", 0)
                                if (hasSchemeMap) put("schemeMap", if (c.isSecure) 2 else 1)
                            }
                            db.insertWithOnConflict("moz_cookies", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                }
            }
        }
    }

    private fun exportLocalStorageFiles(ctx: Context): JSONObject {
        val out = JSONObject()
        val dir = webViewLocalStorageDir(ctx) ?: return out
        if (!dir.isDirectory) return out
        var totalBytes = 0L
        dir.listFiles()
            ?.filter { it.isFile && it.name != "LOCK" && it.length() > 0L }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val len = file.length()
                if (totalBytes + len <= MAX_LOCAL_STORAGE_TOTAL_BYTES) {
                    runCatching {
                        val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                        out.put(file.name, b64)
                        totalBytes += len
                    }
                }
            }
        return out
    }

    private fun importLocalStorageFiles(ctx: Context, filesJson: JSONObject): Int {
        val dir = webViewLocalStorageDir(ctx) ?: return 0
        runCatching { dir.mkdirs() }
        if (!dir.isDirectory) return 0
        var count = 0
        filesJson.keys().forEach { name ->
            // Guard against path traversal in untrusted backup files
            val safeName = File(name).name
            if (safeName.isBlank() || safeName != name || safeName == "LOCK" || safeName.contains("..")) return@forEach
            val b64 = filesJson.optString(name, "")
            if (b64.isNotBlank()) {
                runCatching {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    File(dir, safeName).writeBytes(bytes)
                    count++
                }
            }
        }
        return count
    }

    fun exportToUri(
        ctx: Context,
        uri: Uri,
        options: BackupOptions,
        passphrase: String = ""
    ): Result<Int> = runCatching {
        if (options.includeSiteDataAndCookies && passphrase.length < 8) {
            error("A passphrase of at least 8 characters is required when exporting cookies and session data.")
        }
        val root = JSONObject().apply {
            put("format", FORMAT_ID)
            put("format_version", FORMAT_VERSION)
            put("app_version", BuildConfig.VERSION_NAME)
            put("app_version_code", BuildConfig.VERSION_CODE)
            put("package_name", ctx.packageName)
            put("source_edition", if (BuildConfig.HAS_GECKOVIEW) "gecko" else "webview")
            put("exported_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date()))
        }

        var totalItems = 0

        if (options.includeBookmarks) {
            val arr = JSONArray()
            ChromeStore.loadBookmarks(ctx).forEach { b ->
                arr.put(JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("url", b.url)
                    put("folder", b.folder)
                    put("createdAtMs", b.createdAtMs)
                })
                totalItems++
            }
            root.put("bookmarks", arr)
        }

        if (options.includeHistory) {
            val arr = JSONArray()
            ChromeStore.loadHistory(ctx).forEach { h ->
                arr.put(JSONObject().apply {
                    put("id", h.id)
                    put("title", h.title)
                    put("url", h.url)
                    put("visitedAtMs", h.visitedAtMs)
                })
                totalItems++
            }
            root.put("history", arr)
        }

        if (options.includeFavorites) {
            val arr = JSONArray()
            ChromeStore.loadShortcuts(ctx).forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("url", s.url)
                })
                totalItems++
            }
            root.put("favorites", arr)
        }

        if (options.includeSiteDataAndCookies) {
            val origins = collectKnownSiteOrigins(ctx).toMutableSet()
            val portableCookies = collectAllPortableCookies(ctx, origins)

            val entriesArr = JSONArray()
            val legacyCookiesObj = JSONObject()
            val legacyGroups = mutableMapOf<String, MutableList<String>>()

            portableCookies.forEach { c ->
                val cleanHost = c.domain.trimStart('.').lowercase(Locale.US)
                if (cleanHost.contains(".")) origins.add(cleanHost)
                entriesArr.put(JSONObject().apply {
                    put("domain", c.domain)
                    put("name", c.name)
                    put("value", c.value)
                    put("path", c.path)
                    put("secure", c.isSecure)
                    put("httpOnly", c.isHttpOnly)
                    put("expiry", c.expiryEpochSec)
                    put("sameSite", c.sameSite)
                })
                if (cleanHost.isNotEmpty()) {
                    legacyGroups.getOrPut(cleanHost) { mutableListOf() }.add("${c.name}=${c.value}")
                }
                totalItems++
            }
            legacyGroups.forEach { (host, pairs) ->
                legacyCookiesObj.put(host, pairs.joinToString("; "))
            }

            val localStorageObj = exportLocalStorageFiles(ctx)
            totalItems += localStorageObj.length()

            val siteDataObj = JSONObject().apply {
                put("known_hosts", JSONArray(origins.sorted()))
                put("cookie_entries", entriesArr)
                put("cookies", legacyCookiesObj) // kept for backward compatibility
                put("webview_local_storage", localStorageObj)
            }
            root.put("site_data", siteDataObj)
        }

        if (options.includePerSiteConfigs) {
            val perSite = ChromePrefs.exportPerSiteConfigsJson(ctx)
            root.put("per_site_configs", perSite)
            totalItems += (perSite.optJSONArray("force_webview_hosts")?.length() ?: 0)
            totalItems += (perSite.optJSONObject("site_perms")?.length() ?: 0)
        }

        if (options.includeGeneralSettings) {
            root.put("general_settings", ChromePrefs.exportGeneralSettingsJson(ctx))
            totalItems++
        }

        val finalOutput = if (passphrase.isNotEmpty()) {
            encryptPayload(root.toString(), passphrase).toString()
        } else {
            root.toString()
        }

        val stream = ctx.contentResolver.openOutputStream(uri)
            ?: error("Could not open destination .data file for writing.")
        stream.use { out ->
            out.write(finalOutput.toByteArray(Charsets.UTF_8))
            out.flush()
        }
        totalItems
    }

    fun inspectBackupOutcome(ctx: Context, uri: Uri): Result<BackupInspectOutcome> = runCatching {
        val stream = ctx.contentResolver.openInputStream(uri)
            ?: error("Could not open selected .data file.")
        val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val json = JSONObject(raw)
        when (json.optString("format", "")) {
            ENCRYPTED_FORMAT_ID -> BackupInspectOutcome.PassphraseRequired(json)
            FORMAT_ID -> BackupInspectOutcome.Ready(buildInspection(json, isEncrypted = false))
            else -> error("This file is not a valid Chrome on Steroids .data backup.")
        }
    }

    fun inspectBackup(ctx: Context, uri: Uri): Result<BackupInspection> = runCatching {
        when (val out = inspectBackupOutcome(ctx, uri).getOrThrow()) {
            is BackupInspectOutcome.Ready -> out.inspection
            is BackupInspectOutcome.PassphraseRequired -> error("This backup is encrypted. Please enter your passphrase.")
        }
    }

    private fun buildInspection(json: JSONObject, isEncrypted: Boolean): BackupInspection {
        if (json.optString("format", "") != FORMAT_ID) {
            error("This file is not a valid Chrome on Steroids .data backup.")
        }
        val perSite = json.optJSONObject("per_site_configs")
        val sd = json.optJSONObject("site_data")
        val cookieEntries = sd?.optJSONArray("cookie_entries")
        val entriesCount = cookieEntries?.length() ?: 0
        val legacyHosts = sd?.optJSONObject("cookies")?.length() ?: 0
        val lsCount = sd?.optJSONObject("webview_local_storage")?.length() ?: 0
        val uniqueEntryHosts = if (cookieEntries != null && entriesCount > 0) {
            val set = mutableSetOf<String>()
            for (i in 0 until cookieEntries.length()) {
                val d = cookieEntries.optJSONObject(i)?.optString("domain", "")?.trimStart('.')?.lowercase(Locale.US).orEmpty()
                if (d.isNotEmpty()) set.add(d)
            }
            set.size
        } else legacyHosts

        return BackupInspection(
            formatVersion = json.optInt("format_version", 1),
            sourceVersion = json.optString("app_version", "unknown"),
            sourceEdition = json.optString("source_edition", "unknown"),
            exportedAt = json.optString("exported_at", ""),
            bookmarksCount = json.optJSONArray("bookmarks")?.length() ?: 0,
            cookiesHostsCount = uniqueEntryHosts,
            historyCount = json.optJSONArray("history")?.length() ?: 0,
            favoritesCount = json.optJSONArray("favorites")?.length() ?: 0,
            hasPerSiteConfigs = perSite != null,
            forcedWebViewHostsCount = perSite?.optJSONArray("force_webview_hosts")?.length() ?: 0,
            hasGeneralSettings = json.optJSONObject("general_settings") != null,
            rawJson = json,
            cookieEntriesCount = entriesCount,
            localStorageFilesCount = lsCount,
            isEncrypted = isEncrypted
        )
    }

    fun importFromJson(ctx: Context, root: JSONObject, options: BackupOptions): BackupImportSummary {
        var bookmarksImported = 0
        var cookieHostsImported = 0
        var historyImported = 0
        var favoritesImported = 0
        var perSiteImported = 0
        var settingsImported = 0
        var preservedForcedWv = 0

        if (options.includeBookmarks) {
            root.optJSONArray("bookmarks")?.let { arr ->
                val existing = ChromeStore.loadBookmarks(ctx)
                val seenUrls = existing.map { it.url.lowercase(Locale.US) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url", "").trim()
                    if (url.isEmpty() || !seenUrls.add(url.lowercase(Locale.US))) continue
                    existing.add(
                        BookmarkItem(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            title = o.optString("title", url),
                            url = url,
                            folder = o.optString("folder", "Mobile bookmarks"),
                            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                        )
                    )
                    bookmarksImported++
                }
                ChromeStore.saveBookmarks(ctx, existing)
            }
        }

        if (options.includeHistory) {
            root.optJSONArray("history")?.let { arr ->
                val existing = ChromeStore.loadHistory(ctx)
                val seen = existing.map { "${it.url}|${it.visitedAtMs}" }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url", "").trim()
                    val ts = o.optLong("visitedAtMs", 0L)
                    if (url.isEmpty() || !seen.add("$url|$ts")) continue
                    existing.add(
                        HistoryItem(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            title = o.optString("title", url),
                            url = url,
                            visitedAtMs = ts
                        )
                    )
                    historyImported++
                }
                existing.sortByDescending { it.visitedAtMs }
                ChromeStore.saveHistory(ctx, existing.take(500))
            }
        }

        if (options.includeFavorites) {
            root.optJSONArray("favorites")?.let { arr ->
                val existing = ChromeStore.loadShortcuts(ctx)
                val seenUrls = existing.map { it.url.lowercase(Locale.US) }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url", "").trim()
                    if (url.isEmpty() || !seenUrls.add(url.lowercase(Locale.US))) continue
                    existing.add(
                        ShortcutItem(
                            id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                            title = o.optString("title", url),
                            url = url
                        )
                    )
                    favoritesImported++
                }
                ChromeStore.saveShortcuts(ctx, existing)
            }
        }

        if (options.includeSiteDataAndCookies) {
            root.optJSONObject("site_data")?.let { sd ->
                sd.optJSONArray("known_hosts")?.let { hosts ->
                    for (i in 0 until hosts.length()) {
                        val h = hosts.optString(i)
                        if (h.isNotBlank()) ChromePrefs.recordKnownSiteHost(ctx, h)
                    }
                }

                val cm = runCatching { CookieManager.getInstance() }.getOrNull()
                runCatching { cm?.setAcceptCookie(true) }

                val restoredHosts = mutableSetOf<String>()
                val portableList = mutableListOf<PortableCookie>()

                // 1) Preferred v2 structured cookies with exact Domain/Path/Secure/HttpOnly/Expires/SameSite
                val entriesArr = sd.optJSONArray("cookie_entries")
                if (entriesArr != null && entriesArr.length() > 0) {
                    for (i in 0 until entriesArr.length()) {
                        val o = entriesArr.optJSONObject(i) ?: continue
                        val domain = o.optString("domain", "").trim()
                        val name = o.optString("name", "").trim()
                        if (domain.isEmpty() || name.isEmpty()) continue
                        val c = PortableCookie(
                            domain = domain,
                            name = name,
                            value = o.optString("value", ""),
                            path = o.optString("path", "/").ifBlank { "/" },
                            isSecure = o.optBoolean("secure", true),
                            isHttpOnly = o.optBoolean("httpOnly", false),
                            expiryEpochSec = o.optLong("expiry", 0L),
                            sameSite = o.optInt("sameSite", -1)
                        )
                        portableList.add(c)
                        val cleanHost = domain.trimStart('.').lowercase(Locale.US)
                        if (cleanHost.isNotEmpty()) {
                            ChromePrefs.recordKnownSiteHost(ctx, cleanHost)
                            restoredHosts.add(cleanHost)
                            if (cm != null) {
                                val scheme = if (c.isSecure || name.startsWith("__Secure-") || name.startsWith("__Host-")) "https" else "http"
                                val targetUrl = "$scheme://$cleanHost"
                                val header = buildSetCookieHeader(c)
                                runCatching { cm.setCookie(targetUrl, header) }
                            }
                        }
                    }
                } else {
                    // 2) Legacy v1 fallback string cookies
                    sd.optJSONObject("cookies")?.let { cookies ->
                        val fallbackExp = (System.currentTimeMillis() / 1000L) + 31_536_000L
                        cookies.keys().forEach { host ->
                            val rawCookieStr = cookies.optString(host, "")
                            if (rawCookieStr.isNotBlank()) {
                                val cleanHost = host.trimStart('.').lowercase(Locale.US)
                                ChromePrefs.recordKnownSiteHost(ctx, cleanHost)
                                restoredHosts.add(cleanHost)
                                rawCookieStr.split(";").forEach { part ->
                                    val kv = part.trim()
                                    val eq = kv.indexOf('=')
                                    if (eq > 0) {
                                        val name = kv.substring(0, eq).trim()
                                        val value = kv.substring(eq + 1).trim()
                                        val c = PortableCookie(cleanHost, name, value, "/", true, false, fallbackExp, -1)
                                        portableList.add(c)
                                        if (cm != null) {
                                            runCatching { cm.setCookie("https://$cleanHost", buildSetCookieHeader(c)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Flush immediately to WebView disk database
                runCatching { cm?.flush() }

                // 3) Also restore directly into GeckoView cookies.sqlite when running GeckoView edition
                writeCookiesToGeckoSqlite(ctx, portableList)

                // 4) Restore WebView localStorage leveldb snapshot
                sd.optJSONObject("webview_local_storage")?.let { lsObj ->
                    importLocalStorageFiles(ctx, lsObj)
                }

                cookieHostsImported = restoredHosts.size
            }
        }

        if (options.includePerSiteConfigs) {
            root.optJSONObject("per_site_configs")?.let { psc ->
                perSiteImported = ChromePrefs.importPerSiteConfigsJson(ctx, psc)
                if (!BuildConfig.HAS_GECKOVIEW) {
                    preservedForcedWv = psc.optJSONArray("force_webview_hosts")?.length() ?: 0
                }
            }
        }

        if (options.includeGeneralSettings) {
            root.optJSONObject("general_settings")?.let { gs ->
                settingsImported = ChromePrefs.importGeneralSettingsJson(ctx, gs)
            }
        }

        return BackupImportSummary(
            bookmarksImported = bookmarksImported,
            cookieHostsImported = cookieHostsImported,
            historyImported = historyImported,
            favoritesImported = favoritesImported,
            perSiteConfigsImported = perSiteImported,
            generalSettingsImported = settingsImported,
            preservedForcedWebViewInWebViewEdition = preservedForcedWv
        )
    }
}
