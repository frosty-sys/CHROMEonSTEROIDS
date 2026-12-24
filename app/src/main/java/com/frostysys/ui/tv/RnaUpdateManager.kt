package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.BuildConfig
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RnaParsedUpdateInfo(
    val remoteVersionRaw: String,
    val remoteVersionNormalized: String,
    val isNewerThanInstalled: Boolean,
    val firstSentence: String,
    val fullChangelog: String,
    val apkDownloadUrl: String = "",
    val apkAssetName: String = "",
    val apkSizeBytes: Long = 0L,
    val releasePageUrl: String = "",
    val sourceLabel: String = "GitHub Releases",
    val expectedSha256: String = "",
    val checksumsUrl: String = ""
)

data class RnaPluginUpdateInfo(
    val installedVersion: String?,
    val remoteVersion: String,
    val updateAvailable: Boolean,
    val apkDownloadUrl: String = "",
    val apkAssetName: String = "",
    val releasePageUrl: String = RnaUpdateManager.GITHUB_RELEASES_PAGE_URL,
    val expectedSha256: String = "",
    val checksumsUrl: String = ""
)

/**
 * Shared update version parser, changelog cache, and exponential-backoff reminder engine
 * for both Android TV and Mobile companion screens.
 *
 * Primary update source: GitHub Releases API (frosty-sys/rnatv)
 *   Extracts tag_name, release description body, and preferred *-github.apk download asset.
 * Fallback update source: GitHub Pages description.txt if update.json and GitHub API are unreachable.
 *
 * Reminder backoff schedule on "Remind Me Later":
 *   1st dismiss -> 1 day
 *   2nd dismiss -> 2 days
 *   3rd dismiss -> 4 days
 *   4th+ dismiss -> 8 days (capped at 8 days)
 */
object RnaUpdateManager {
    const val GITHUB_REPO = "frosty-sys/rnatv"
    const val GITHUB_PAGES_UPDATE_JSON_URL = "https://frosty-sys.github.io/rnatv/update.json"
    const val GITHUB_RELEASES_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
    const val GITHUB_RELEASES_LIST_API_URL = "https://api.github.com/repos/$GITHUB_REPO/releases?per_page=20"
    const val GITHUB_RELEASES_PAGE_URL = "https://github.com/$GITHUB_REPO/releases/latest"
    const val RNA_PLUGIN_PACKAGE = "com.frostysys.rnaplugin"
    const val EXTRA_OPEN_PLUGIN_UI = "com.frostysys.rnaplugin.EXTRA_OPEN_PLUGIN_UI"

    fun applyPluginLaunchExtrasIfNeeded(intent: Intent, targetPackage: String? = null): Intent {
        val pkg = targetPackage ?: intent.`package` ?: intent.component?.packageName
        if (pkg == RNA_PLUGIN_PACKAGE) {
            intent.putExtra(EXTRA_OPEN_PLUGIN_UI, true)
        }
        return intent
    }

    const val PLUGIN_JSON_URL = "https://frosty-sys.github.io/rnatv/update/plugin.json"
    const val PLUGIN_VERSION_TXT_URL = "https://frosty-sys.github.io/rnatv/update/plugin.txt"
    const val RNA_PLUGIN_DESCRIPTION = "Rock-solid failsafe launcher written in pure Java and legacy XML Views. Protects your TV from boot loops with an automatic crash-loop circuit breaker, escalating recovery tools, and an emergency ADB console."
    const val KEY_UPDATE_REMINDERS_ENABLED = "rna_update_reminders_enabled"
    const val KEY_PLUGIN_UPDATE_REMINDERS_ENABLED = "rna_plugin_update_reminders_enabled"
    const val KEY_DISABLE_SHA256_CHECK = "rna_disable_sha256_check"
    private const val KEY_REMIND_VERSION = "rna_update_remind_version"
    private const val KEY_REMIND_BACKOFF_DAYS = "rna_update_remind_backoff_days"
    private const val KEY_REMIND_NEXT_AT_MS = "rna_update_remind_next_at_ms"
    private const val KEY_PLUGIN_REMIND_VERSION = "rna_plugin_remind_version"
    private const val KEY_PLUGIN_REMIND_BACKOFF_DAYS = "rna_plugin_remind_backoff_days"
    private const val KEY_PLUGIN_REMIND_NEXT_AT_MS = "rna_plugin_remind_next_at_ms"
    private const val CACHE_TTL_MS = 30L * 60L * 1000L // 30 minutes so TV launchers left open for days refresh
    private val SUMMARY_TAG_REGEX = Regex(
        """<!--\s*SUMMARY_START\s*-->([\s\S]*?)<!--\s*SUMMARY_END\s*-->""",
        RegexOption.IGNORE_CASE
    )

    @Volatile
    var cachedUpdateInfo: RnaParsedUpdateInfo? = null
        private set

    @Volatile
    private var lastFetchedAtMs: Long = 0L

    fun isUpdateRemindersEnabled(context: Context): Boolean {
        return context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).getBoolean(KEY_UPDATE_REMINDERS_ENABLED, true)
    }

    fun setUpdateRemindersEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit().putBoolean(KEY_UPDATE_REMINDERS_ENABLED, enabled).apply()
    }

    fun isPluginUpdateRemindersEnabled(context: Context): Boolean {
        return context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).getBoolean(KEY_PLUGIN_UPDATE_REMINDERS_ENABLED, true)
    }

    fun setPluginUpdateRemindersEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit().putBoolean(KEY_PLUGIN_UPDATE_REMINDERS_ENABLED, enabled).apply()
    }

    fun isSha256CheckDisabled(context: Context): Boolean {
        return context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).getBoolean(KEY_DISABLE_SHA256_CHECK, false)
    }

    fun setSha256CheckDisabled(context: Context, disabled: Boolean) {
        context.getSharedPreferences(
            RnaHomeInterceptorService.PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit().putBoolean(KEY_DISABLE_SHA256_CHECK, disabled).apply()
    }

    /**
     * Parses raw text from description.html:
     * - Extracts version before the first '-' (stripping leading 'v'/'V' and whitespace)
     * - Compares semantically against installed BuildConfig.VERSION_NAME
     * - Extracts the first sentence (up to the first full stop '.') after the '-'
     */
    fun parseDescription(
        rawText: String,
        installedVersion: String = BuildConfig.VERSION_NAME,
        sourceLabel: String = "GitHub Pages"
    ): RnaParsedUpdateInfo {
        val rawNormalized = rawText.replace("\r\n", "\n").replace("\r", "\n")
        val cleaned = stripHtmlComments(rawNormalized).trim()
        val firstLine = cleaned.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val dashIdx = firstLine.indexOf('-')
        val looksLikeLegacyHeader = dashIdx in 1..24 &&
            normalizeVersionString(firstLine.substring(0, dashIdx)).isNotBlank() &&
            !firstLine.startsWith("#")

        val versionPartRaw = if (looksLikeLegacyHeader) {
            firstLine.substring(0, dashIdx).trim()
        } else {
            Regex("""[vV](\d+(?:\.\d+)+)""").find(firstLine)?.value.orEmpty()
        }
        val bodyForSummary = if (looksLikeLegacyHeader) {
            val fullDashIdx = rawNormalized.indexOf('-')
            if (fullDashIdx >= 0 && fullDashIdx + 1 < rawNormalized.length) {
                rawNormalized.substring(fullDashIdx + 1).trim()
            } else rawNormalized
        } else {
            rawNormalized
        }

        val normalizedRemote = normalizeVersionString(versionPartRaw)
        val isNewer = normalizedRemote.isNotBlank() && compareVersions(normalizedRemote, installedVersion) > 0
        val summary = extractReleaseSummary(bodyForSummary)

        return RnaParsedUpdateInfo(
            remoteVersionRaw = if (versionPartRaw.isNotBlank()) versionPartRaw else normalizedRemote,
            remoteVersionNormalized = normalizedRemote,
            isNewerThanInstalled = isNewer,
            firstSentence = summary,
            fullChangelog = cleaned,
            sourceLabel = sourceLabel
        )
    }

    fun parseGitHubReleaseJson(
        rawJson: String,
        installedVersion: String = BuildConfig.VERSION_NAME
    ): RnaParsedUpdateInfo? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val tagName = obj.optString("tag_name").trim()
            val releaseName = obj.optString("name").trim()
            val htmlUrl = obj.optString("html_url").trim().ifBlank { GITHUB_RELEASES_PAGE_URL }
            val rawBody = obj.optString("body")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
            val cleanedBody = stripHtmlComments(rawBody).trim()

            val normalizedRemote = normalizeVersionString(tagName.ifBlank { releaseName })
            if (normalizedRemote.isBlank() && cleanedBody.isBlank()) return@runCatching null

            val remoteDisplay = when {
                tagName.isNotBlank() -> tagName
                normalizedRemote.isNotBlank() -> "v$normalizedRemote"
                else -> releaseName
            }

            var bestUrl = ""
            var bestName = ""
            var bestSize = 0L
            var bestScore = -1
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").trim()
                    val dlUrl = asset.optString("browser_download_url").trim()
                    if (!name.endsWith(".apk", ignoreCase = true) || dlUrl.isBlank()) continue
                    val lower = name.lowercase()
                    // Never select RNA Plugin APKs as an RNA TV update
                    if (isPluginAsset(name, dlUrl)) continue
                    val score = when {
                        lower.startsWith("rna-v") && (lower.contains("-github.apk") || lower.contains("_github.apk")) -> 4
                        lower.contains("-github.apk") || lower.contains("_github.apk") -> 3
                        !lower.contains("fdroid") && !lower.contains("f-droid") -> 2
                        else -> 0
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestUrl = dlUrl
                        bestName = name
                        bestSize = asset.optLong("size", 0L)
                    }
                }
            }

            val changelog = if (cleanedBody.isNotBlank()) {
                cleanedBody
            } else {
                "# ${releaseName.ifBlank { "RNA. TV $remoteDisplay" }}\n\nA new release is available on GitHub Releases."
            }
            val summary = extractReleaseSummary(rawBody)
                .ifBlank { releaseName.ifBlank { "RNA. TV $remoteDisplay is available." } }
            val isNewer = normalizedRemote.isNotBlank() && compareVersions(normalizedRemote, installedVersion) > 0

            RnaParsedUpdateInfo(
                remoteVersionRaw = remoteDisplay,
                remoteVersionNormalized = normalizedRemote,
                isNewerThanInstalled = isNewer,
                firstSentence = summary,
                fullChangelog = changelog,
                apkDownloadUrl = bestUrl,
                apkAssetName = bestName,
                apkSizeBytes = bestSize,
                releasePageUrl = htmlUrl,
                sourceLabel = "GitHub Releases"
            )
        }.getOrNull()
    }

    private fun stripHtmlComments(text: String): String {
        return text.replace(Regex("""<!--[\s\S]*?-->"""), "").trim()
    }

    private fun looksTruncatedAtBrandDot(s: String): Boolean {
        val t = s.trim()
        return t.length <= 45 && t.endsWith("RNA.", ignoreCase = true)
    }

    fun parsePagesUpdateJson(
        rawJson: String,
        installedVersion: String = BuildConfig.VERSION_NAME
    ): RnaParsedUpdateInfo? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val tagName = obj.optString("tag_name").trim()
            val version = obj.optString("version").trim()
            val title = obj.optString("name").trim()
            val rawBody = obj.optString("body").replace("\r\n", "\n").replace("\r", "\n")
            val body = stripHtmlComments(rawBody).trim()
            val rawApkUrl = obj.optString("apk_url").trim()
            val rawApkName = obj.optString("apk_name").trim()
            val apkSize = obj.optLong("apk_size", 0L)
            val htmlUrl = obj.optString("html_url").trim().ifBlank { GITHUB_RELEASES_PAGE_URL }
            val source = obj.optString("source").trim().ifBlank { "GitHub Pages" }
            val normalizedRemote = normalizeVersionString(version.ifBlank { tagName.ifBlank { title } })
            if (normalizedRemote.isBlank() && body.isBlank()) return@runCatching null
            val displayTag = tagName.ifBlank { "v$normalizedRemote" }

            // Safety guard: never allow a poisoned update.json to serve the plugin APK as RNA TV
            val isPoisonedPlugin = isPluginAsset(rawApkName, rawApkUrl)
            val apkUrl = if (isPoisonedPlugin || rawApkUrl.isBlank()) {
                "https://github.com/$GITHUB_REPO/releases/download/$displayTag/RNA-$displayTag-github.apk"
            } else {
                rawApkUrl
            }
            val apkName = if (isPoisonedPlugin || rawApkName.isBlank()) {
                "RNA-$displayTag-github.apk"
            } else {
                rawApkName
            }
            val safeApkSize = if (isPoisonedPlugin) 0L else apkSize

            // Prefer explicit "summary" field, then extract from raw body BEFORE falling back to legacy "first_sentence"
            val explicitSummary = obj.optString("summary").trim()
                .takeIf { it.isNotBlank() && !looksTruncatedAtBrandDot(it) }
            val bodySummary = extractReleaseSummary(rawBody)
                .takeIf { it.isNotBlank() && !looksTruncatedAtBrandDot(it) }
            val legacyFirst = obj.optString("first_sentence").trim()
                .takeIf { it.isNotBlank() && !looksTruncatedAtBrandDot(it) }
            val summary = explicitSummary
                ?: bodySummary
                ?: legacyFirst
                ?: title.ifBlank { "RNA. TV $displayTag is available." }

            val expectedSha = obj.optString("sha256").trim().lowercase()
            val checksumsUrl = obj.optString("sha256sums_url").trim()
            val isNewer = normalizedRemote.isNotBlank() && compareVersions(normalizedRemote, installedVersion) > 0
            RnaParsedUpdateInfo(
                remoteVersionRaw = displayTag,
                remoteVersionNormalized = normalizedRemote,
                isNewerThanInstalled = isNewer,
                firstSentence = summary,
                fullChangelog = body.ifBlank { "# $title" },
                apkDownloadUrl = apkUrl,
                apkAssetName = apkName,
                apkSizeBytes = safeApkSize,
                releasePageUrl = htmlUrl,
                sourceLabel = source,
                expectedSha256 = expectedSha,
                checksumsUrl = checksumsUrl
            )
        }.getOrNull()
    }

    private fun fetchJsonFromUrl(url: String, acceptHeader: String = "application/json"): String? {
        var currentUrl = url
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 9000
                readTimeout = 12000
                requestMethod = "GET"
                setRequestProperty("Accept", acceptHeader)
                if (currentUrl.contains("api.github.com", ignoreCase = true)) {
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
                setRequestProperty("User-Agent", "RNA-TV-Launcher/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        currentUrl = URL(URL(currentUrl), loc).toString()
                        redirects++
                        continue
                    }
                    return null
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                return conn.inputStream.bufferedReader().use { it.readText() }
            } catch (_: Exception) {
                return null
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        return null
    }

    private fun fetchGitHubLatestReleaseJson(): String? {
        var currentUrl = GITHUB_RELEASES_API_URL
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10000
                readTimeout = 15000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "RNA-TV-Launcher/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        currentUrl = URL(URL(currentUrl), loc).toString()
                        redirects++
                        continue
                    }
                    return null
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                return conn.inputStream.bufferedReader().use { it.readText() }
            } catch (_: Exception) {
                return null
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        return null
    }

    fun normalizeVersionString(raw: String): String {
        val match = Regex("""[vV]?\s*(\d+(?:\.\d+)*)""").find(raw)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    /**
     * Semantic dot-separated version comparison.
     * Returns > 0 if [remote] > [installed], 0 if equal, < 0 if older.
     */
    fun compareVersions(remote: String, installed: String): Int {
        val rParts = normalizeVersionString(remote).split('.').mapNotNull { it.toIntOrNull() }
        val iParts = normalizeVersionString(installed).split('.').mapNotNull { it.toIntOrNull() }
        if (rParts.isEmpty() || iParts.isEmpty()) return 0
        val maxLen = maxOf(rParts.size, iParts.size)
        for (idx in 0 until maxLen) {
            val rv = rParts.getOrElse(idx) { 0 }
            val iv = iParts.getOrElse(idx) { 0 }
            if (rv != iv) return rv.compareTo(iv)
        }
        return 0
    }

    private fun cleanBlockquoteLines(block: String): String {
        return block.lines()
            .map { it.trim().removePrefix(">").trim() }
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun unwrapOuterBold(text: String): String {
        val s = text.trim()
        if (s.startsWith("**") && s.endsWith("**") && s.length > 4) {
            val inner = s.substring(2, s.length - 2).trim()
            if (!inner.contains("**")) return inner
        }
        return s
    }

    private fun truncateClean(text: String, maxLen: Int = 380): String {
        val s = text.replace(Regex("\\s+"), " ").trim()
        if (s.length <= maxLen) return s
        val cutIdx = s.lastIndexOf(' ', maxLen).takeIf { it > 40 } ?: maxLen
        return s.substring(0, cutIdx).trimEnd(' ', ',', ';', ':', '-') + "…"
    }

    /**
     * Extracts the dedicated release summary from raw Markdown:
     * 1. Preferred: block between `<!-- SUMMARY_START -->` and `<!-- SUMMARY_END -->`
     * 2. Fallback (older releases): first contiguous `> ` blockquote after heading
     * 3. Last resort: first prose paragraph (never splits at `RNA.` or version decimals)
     */
    fun extractReleaseSummary(rawBody: String): String {
        val normalized = rawBody.replace("\r\n", "\n").replace("\r", "\n")

        val tagged = SUMMARY_TAG_REGEX.find(normalized)
            ?.groupValues?.getOrNull(1)
            ?.let { unwrapOuterBold(cleanBlockquoteLines(it)) }
            .orEmpty()
        if (tagged.isNotBlank()) return tagged

        val cleanLines = stripHtmlComments(normalized).lines()
        for (idx in cleanLines.indices) {
            val trimmed = cleanLines[idx].trim()
            if (trimmed.isBlank() || trimmed.startsWith("#")) continue
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                var j = idx
                while (j < cleanLines.size && cleanLines[j].trim().startsWith(">")) {
                    val q = cleanLines[j].trim().removePrefix(">").trim()
                    if (q.isNotBlank()) quoteLines.add(q)
                    j++
                }
                val joined = unwrapOuterBold(quoteLines.joinToString(" "))
                if (joined.isNotBlank()) return truncateClean(joined)
            }
            break
        }

        val paraLines = mutableListOf<String>()
        for (rawLine in cleanLines) {
            val line = rawLine.trim()
            if (line.isBlank()) {
                if (paraLines.isNotEmpty()) break
                continue
            }
            if (line.startsWith("#") ||
                line.startsWith("|") ||
                line.startsWith("---") ||
                line.startsWith("***") ||
                line.startsWith("___") ||
                line.startsWith("![") ||
                line.startsWith("[![") ||
                line.startsWith("<")
            ) {
                if (paraLines.isNotEmpty()) break
                continue
            }
            val cleaned = line.removePrefix(">").trim().replace(Regex("""^[•*\-+]\s+"""), "")
            if (cleaned.isNotBlank()) paraLines.add(cleaned)
        }
        return if (paraLines.isNotEmpty()) truncateClean(paraLines.joinToString(" ")) else ""
    }

    fun extractFirstSentence(body: String): String = extractReleaseSummary(body)

    fun toPlainSummaryText(summaryMarkdown: String): String {
        return summaryMarkdown
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    suspend fun fetchLatestUpdateInfo(
        context: Context,
        forceRefresh: Boolean = false
    ): RnaParsedUpdateInfo? = withContext(Dispatchers.IO) {
        if (BuildConfig.IS_FDROID) return@withContext null
        val cacheFresh = cachedUpdateInfo != null && (System.currentTimeMillis() - lastFetchedAtMs) < CACHE_TTL_MS
        if (!forceRefresh && cacheFresh) {
            return@withContext cachedUpdateInfo
        }
        if (!hasActiveInternetConnection(context)) return@withContext cachedUpdateInfo

        // 1. Primary: GitHub Pages static update.json (auto-deployed, zero API rate limits!)
        val pagesJson = fetchJsonFromUrl(GITHUB_PAGES_UPDATE_JSON_URL, "application/json")
        if (!pagesJson.isNullOrBlank()) {
            val parsedPages = parsePagesUpdateJson(pagesJson, BuildConfig.VERSION_NAME)
            if (parsedPages != null) {
                cachedUpdateInfo = parsedPages
                lastFetchedAtMs = System.currentTimeMillis()
                return@withContext parsedPages
            }
        }

        // 2. Secondary: Direct GitHub Releases latest API
        val ghJson = fetchGitHubLatestReleaseJson()
        if (!ghJson.isNullOrBlank()) {
            val parsedGh = parseGitHubReleaseJson(ghJson, BuildConfig.VERSION_NAME)
            if (parsedGh != null) {
                cachedUpdateInfo = parsedGh
                lastFetchedAtMs = System.currentTimeMillis()
                return@withContext parsedGh
            }
        }

        // 3. Fallback: GitHub Pages description.txt endpoint
        val raw = fetchRemoteRawText(
            url = RNA_UPDATE_DESC_URL
        ) ?: return@withContext cachedUpdateInfo
        if (raw.isBlank()) return@withContext cachedUpdateInfo
        val baseParsed = parseDescription(raw, BuildConfig.VERSION_NAME, sourceLabel = "GitHub Pages")
        val parsed = if (baseParsed.remoteVersionNormalized.isNotBlank()) {
            val ver = baseParsed.remoteVersionNormalized
            baseParsed.copy(
                apkDownloadUrl = "https://github.com/$GITHUB_REPO/releases/download/v$ver/RNA-v$ver-github.apk",
                apkAssetName = "RNA-v$ver-github.apk"
            )
        } else {
            baseParsed.copy(apkDownloadUrl = RNA_UPDATE_APK_URL, apkAssetName = "RNA-v${BuildConfig.VERSION_NAME}-github.apk")
        }
        cachedUpdateInfo = parsed
        lastFetchedAtMs = System.currentTimeMillis()
        parsed
    }

    fun shouldShowUpdateReminder(context: Context, info: RnaParsedUpdateInfo): Boolean {
        if (BuildConfig.IS_FDROID) return false
        if (!isUpdateRemindersEnabled(context)) return false
        if (!info.isNewerThanInstalled || info.remoteVersionNormalized.isBlank()) return false

        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val snoozedVersion = prefs.getString(KEY_REMIND_VERSION, "").orEmpty()
        val nextRemindAt = prefs.getLong(KEY_REMIND_NEXT_AT_MS, 0L)

        // If a newer remote version arrived than the one previously snoozed, remind immediately
        if (snoozedVersion.isNotBlank() && compareVersions(info.remoteVersionNormalized, snoozedVersion) > 0) {
            return true
        }
        return System.currentTimeMillis() >= nextRemindAt
    }

    /**
     * Records a "Remind Me Later" click and returns the chosen backoff interval in days (1 -> 2 -> 4 -> 8 -> 8).
     */
    fun recordRemindMeLater(context: Context, remoteVersionNormalized: String): Int {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val prevVersion = prefs.getString(KEY_REMIND_VERSION, "").orEmpty()
        val prevDays = if (prevVersion == remoteVersionNormalized) {
            prefs.getInt(KEY_REMIND_BACKOFF_DAYS, 0)
        } else {
            0
        }
        val nextDays = when {
            prevDays <= 0 -> 1
            prevDays < 2 -> 2
            prevDays < 4 -> 4
            else -> 8
        }
        val nextAtMs = System.currentTimeMillis() + nextDays * 24L * 3600L * 1000L
        prefs.edit()
            .putString(KEY_REMIND_VERSION, remoteVersionNormalized)
            .putInt(KEY_REMIND_BACKOFF_DAYS, nextDays)
            .putLong(KEY_REMIND_NEXT_AT_MS, nextAtMs)
            .apply()
        return nextDays
    }

    fun shouldShowPluginUpdateReminder(context: Context, info: RnaPluginUpdateInfo): Boolean {
        if (BuildConfig.IS_FDROID) return false
        if (!isUpdateRemindersEnabled(context) || !isPluginUpdateRemindersEnabled(context)) return false
        if (!info.updateAvailable || info.remoteVersion.isBlank()) return false

        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val snoozedVersion = prefs.getString(KEY_PLUGIN_REMIND_VERSION, "").orEmpty()
        val nextRemindAt = prefs.getLong(KEY_PLUGIN_REMIND_NEXT_AT_MS, 0L)
        if (snoozedVersion.isNotBlank() && compareVersions(info.remoteVersion, snoozedVersion) > 0) {
            return true
        }
        return System.currentTimeMillis() >= nextRemindAt
    }

    /**
     * Records a "Later" click on RNA Plugin update reminder (1 -> 2 -> 4 -> 8 days backoff).
     */
    fun recordPluginRemindMeLater(context: Context, remoteVersion: String): Int {
        val normalized = normalizeVersionString(remoteVersion).ifBlank { remoteVersion.trim() }
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val prevVersion = prefs.getString(KEY_PLUGIN_REMIND_VERSION, "").orEmpty()
        val prevDays = if (prevVersion == normalized) {
            prefs.getInt(KEY_PLUGIN_REMIND_BACKOFF_DAYS, 0)
        } else {
            0
        }
        val nextDays = when {
            prevDays <= 0 -> 1
            prevDays < 2 -> 2
            prevDays < 4 -> 4
            else -> 8
        }
        val nextAtMs = System.currentTimeMillis() + nextDays * 24L * 3600L * 1000L
        prefs.edit()
            .putString(KEY_PLUGIN_REMIND_VERSION, normalized)
            .putInt(KEY_PLUGIN_REMIND_BACKOFF_DAYS, nextDays)
            .putLong(KEY_PLUGIN_REMIND_NEXT_AT_MS, nextAtMs)
            .apply()
        return nextDays
    }

    fun getInstalledPluginVersion(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val info = pm.getPackageInfo(RNA_PLUGIN_PACKAGE, 0)
            info.versionName?.trim()?.takeIf { it.isNotBlank() } ?: "0.00"
        }.getOrNull()
    }

    fun isPluginInstalled(context: Context): Boolean = getInstalledPluginVersion(context) != null

    fun isPluginAsset(name: String, url: String = ""): Boolean {
        return name.contains("plugin", ignoreCase = true) || url.contains("plugin", ignoreCase = true)
    }

    data class PluginFeedInfo(
        val version: String,
        val apkUrl: String,
        val apkName: String,
        val releasePageUrl: String,
        val expectedSha256: String = "",
        val checksumsUrl: String = ""
    )

    fun parsePluginFeedJson(rawJson: String): PluginFeedInfo? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val version = obj.optString("version").trim().ifBlank {
                obj.optString("tag_name").trim().removePrefix("v").removePrefix("V")
            }
            val apkUrl = obj.optString("apk_url").trim()
            val apkName = obj.optString("apk_name").trim()
                .ifBlank { "RNA-Plugin-v${version.ifBlank { "0.04" }}-github.apk" }
            val htmlUrl = obj.optString("html_url").trim().ifBlank { GITHUB_RELEASES_PAGE_URL }
            val sha256 = obj.optString("sha256").trim().lowercase()
            val checksumsUrl = obj.optString("sha256sums_url").trim()
            if (version.isBlank() && apkUrl.isBlank()) return@runCatching null
            if (apkUrl.isNotBlank() && !isPluginAsset(apkName, apkUrl)) return@runCatching null
            PluginFeedInfo(
                version = version.ifBlank { "0.04" },
                apkUrl = apkUrl,
                apkName = apkName,
                releasePageUrl = htmlUrl,
                expectedSha256 = sha256,
                checksumsUrl = checksumsUrl
            )
        }.getOrNull()
    }

    suspend fun fetchLatestPluginFeed(): PluginFeedInfo? = withContext(Dispatchers.IO) {
        val raw = fetchJsonFromUrl(PLUGIN_JSON_URL, "application/json") ?: return@withContext null
        parsePluginFeedJson(raw)
    }

    suspend fun fetchLatestPluginVersion(): String? = withContext(Dispatchers.IO) {
        fetchLatestPluginFeed()?.version?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        val raw = fetchJsonFromUrl(PLUGIN_VERSION_TXT_URL, "text/plain") ?: return@withContext null
        raw.trim().lines().firstOrNull { it.isNotBlank() }?.trim()
    }

    private fun extractPluginAssetFromReleaseObj(obj: JSONObject): Triple<String, String, String>? {
        val htmlUrl = obj.optString("html_url").trim().ifBlank { GITHUB_RELEASES_PAGE_URL }
        val assets = obj.optJSONArray("assets") ?: return null
        var bestUrl = ""
        var bestName = ""
        var bestScore = -1
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val dlUrl = asset.optString("browser_download_url").trim()
            if (!name.endsWith(".apk", ignoreCase = true) || dlUrl.isBlank()) continue
            if (!isPluginAsset(name, dlUrl)) continue
            val lower = name.lowercase()
            val score = when {
                lower.contains("rna-plugin") && (lower.contains("-github.apk") || lower.contains("_github.apk")) -> 3
                lower.contains("rna-plugin") -> 2
                else -> 1
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = dlUrl
                bestName = name
            }
        }
        return if (bestUrl.isNotBlank()) Triple(bestUrl, bestName, htmlUrl) else null
    }

    suspend fun findPluginApkAssetFromGitHub(): Triple<String, String, String>? = withContext(Dispatchers.IO) {
        // 1. Primary: auto-generated static update/plugin.json (zero GitHub API rate limits)
        val feed = fetchLatestPluginFeed()
        if (feed != null && feed.apkUrl.isNotBlank()) {
            return@withContext Triple(feed.apkUrl, feed.apkName, feed.releasePageUrl)
        }

        // 2. Fallback: latest GitHub release
        val ghJson = fetchGitHubLatestReleaseJson()
        if (!ghJson.isNullOrBlank()) {
            runCatching { extractPluginAssetFromReleaseObj(JSONObject(ghJson)) }.getOrNull()?.let {
                return@withContext it
            }
        }

        // 3. Fallback: scan recent GitHub releases in case the latest release didn't bundle a plugin APK
        val listJson = fetchJsonFromUrl(GITHUB_RELEASES_LIST_API_URL, "application/vnd.github+json")
        if (!listJson.isNullOrBlank()) {
            runCatching {
                val arr = org.json.JSONArray(listJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft", false)) continue
                    extractPluginAssetFromReleaseObj(obj)?.let { return@runCatching it }
                }
                null
            }.getOrNull()?.let { return@withContext it }
        }
        null
    }

    /**
     * Checks plugin.json (with plugin.txt fallback) only when RNA Plugin is installed.
     * Suppresses notification when remote trimmed version matches installed versionName.
     */
    suspend fun checkPluginUpdateIfInstalled(context: Context): RnaPluginUpdateInfo? = withContext(Dispatchers.IO) {
        if (BuildConfig.IS_FDROID) return@withContext null
        val installed = getInstalledPluginVersion(context) ?: return@withContext null
        if (!hasActiveInternetConnection(context)) return@withContext null
        val feed = fetchLatestPluginFeed()
        val remote = feed?.version?.takeIf { it.isNotBlank() } ?: fetchLatestPluginVersion() ?: return@withContext null
        val cleanRemote = remote.trim().removePrefix("v").removePrefix("V")
        val cleanInstalled = installed.trim().removePrefix("v").removePrefix("V")
        if (cleanRemote.isBlank() || cleanRemote.equals(cleanInstalled, ignoreCase = true)) {
            return@withContext null
        }
        val asset = if (feed != null && feed.apkUrl.isNotBlank()) {
            Triple(feed.apkUrl, feed.apkName, feed.releasePageUrl)
        } else {
            findPluginApkAssetFromGitHub()
        }
        RnaPluginUpdateInfo(
            installedVersion = installed,
            remoteVersion = remote,
            updateAvailable = true,
            apkDownloadUrl = asset?.first.orEmpty(),
            apkAssetName = asset?.second ?: "RNA-Plugin-v$cleanRemote-github.apk",
            releasePageUrl = asset?.third ?: GITHUB_RELEASES_PAGE_URL,
            expectedSha256 = feed?.expectedSha256.orEmpty(),
            checksumsUrl = feed?.checksumsUrl.orEmpty()
        )
    }

    suspend fun fetchPluginStoreStatus(context: Context): RnaPluginUpdateInfo = withContext(Dispatchers.IO) {
        val installed = getInstalledPluginVersion(context)
        val online = hasActiveInternetConnection(context)
        val feed = if (online) fetchLatestPluginFeed() else null
        val remote = feed?.version?.takeIf { it.isNotBlank() }
            ?: (if (online) fetchLatestPluginVersion().orEmpty() else "")
        val cleanRemote = remote.trim().removePrefix("v").removePrefix("V")
        val cleanInstalled = installed?.trim()?.removePrefix("v")?.removePrefix("V").orEmpty()
        val updateAvailable = installed != null && cleanRemote.isNotBlank() &&
            !cleanRemote.equals(cleanInstalled, ignoreCase = true)
        val asset = when {
            feed != null && feed.apkUrl.isNotBlank() -> Triple(feed.apkUrl, feed.apkName, feed.releasePageUrl)
            online -> findPluginApkAssetFromGitHub()
            else -> null
        }
        RnaPluginUpdateInfo(
            installedVersion = installed,
            remoteVersion = remote.ifBlank { "0.04" },
            updateAvailable = updateAvailable,
            apkDownloadUrl = asset?.first.orEmpty(),
            apkAssetName = asset?.second ?: "RNA-Plugin-v${cleanRemote.ifBlank { "0.04" }}-github.apk",
            releasePageUrl = asset?.third ?: GITHUB_RELEASES_PAGE_URL,
            expectedSha256 = feed?.expectedSha256.orEmpty(),
            checksumsUrl = feed?.checksumsUrl.orEmpty()
        )
    }

    suspend fun downloadAndInstallPluginApk(
        context: Context,
        preferredUrl: String = "",
        preferredAssetName: String = "",
        expectedSha256Hint: String = "",
        checksumsUrlHint: String = "",
        onStatus: (String) -> Unit = {},
        onProgress: ((ApkDownloadStatus) -> Unit)? = null
    ): Boolean {
        suspend fun emitStatus(msg: String) = withContext(Dispatchers.Main) { onStatus(msg) }
        suspend fun emitProgress(status: ApkDownloadStatus) = withContext(Dispatchers.Main) { onProgress?.invoke(status) }

        if (BuildConfig.IS_FDROID) {
            val msg = "Unavailable in F-Droid build"
            emitStatus(msg)
            emitProgress(ApkDownloadStatus.Error(msg))
            return false
        }
        if (!hasActiveInternetConnection(context)) {
            val msg = "No internet connection"
            emitStatus(msg)
            emitProgress(ApkDownloadStatus.Error(msg))
            return false
        }
        emitStatus("Finding RNA Plugin release...")
        emitProgress(ApkDownloadStatus.Downloading(0f, 0f, 0f, 0.02f))

        val feed = if (preferredUrl.isBlank()) fetchLatestPluginFeed() else null
        val asset = if (preferredUrl.isNotBlank()) {
            Triple(preferredUrl, preferredAssetName.ifBlank { "RNA-Plugin-v0.04-github.apk" }, GITHUB_RELEASES_PAGE_URL)
        } else {
            findPluginApkAssetFromGitHub()
        }
        if (asset == null) {
            val msg = "RNA Plugin APK was not found on GitHub Releases."
            emitStatus(msg)
            emitProgress(ApkDownloadStatus.Error(msg))
            return false
        }
        val (originalUrl, assetName, _) = asset
        if (!com.frostysys.util.RnaApkVerifier.isTrustedReleaseUrl(originalUrl)) {
            val msg = "Blocked untrusted plugin download URL."
            emitStatus(msg)
            emitProgress(ApkDownloadStatus.Error(msg))
            return false
        }

        val shaHint = expectedSha256Hint.ifBlank { feed?.expectedSha256.orEmpty() }
        val sumsHint = checksumsUrlHint.ifBlank { feed?.checksumsUrl.orEmpty() }
        val fallbackUrls = buildList {
            add(originalUrl)
            val pagesMirror = "$RNA_APPS_BASE_URL/plugin/plugin.apk"
            if (!originalUrl.equals(pagesMirror, ignoreCase = true)) add(pagesMirror)
        }

        emitStatus("Downloading $assetName...")
        return withContext(Dispatchers.IO) {
            var lastError = "Download failed"
            for (candidateUrl in fallbackUrls) {
                if (!com.frostysys.util.RnaApkVerifier.isTrustedReleaseUrl(candidateUrl)) continue
                try {
                    val conn = openResilientConnection(candidateUrl, connectTimeoutMs = 12000, readTimeoutMs = 25000)
                    val code = conn.responseCode
                    val contentType = conn.contentType?.lowercase().orEmpty()
                    if (code != HttpURLConnection.HTTP_OK || contentType.contains("text/html")) {
                        conn.disconnect()
                        lastError = "Download failed (HTTP $code)"
                        continue
                    }
                    val totalBytes = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                        conn.contentLengthLong
                    } else {
                        conn.contentLength.toLong()
                    }
                    val dest = com.frostysys.util.RnaApkVerifier.stagedApkFile(context, assetName)
                    val tmp = java.io.File(dest.parentFile, "${dest.name}.tmp")
                    if (tmp.exists()) runCatching { tmp.delete() }
                    var written = 0L
                    var verifiedMagic = false
                    var lastEmitMs = 0L
                    conn.inputStream.use { input ->
                        val magic = ByteArray(4)
                        var mOff = 0
                        while (mOff < 4) {
                            val r = input.read(magic, mOff, 4 - mOff)
                            if (r <= 0) break
                            mOff += r
                        }
                        if (mOff == 4 &&
                            magic[0] == 0x50.toByte() &&
                            magic[1] == 0x4B.toByte() &&
                            magic[2] == 0x03.toByte() &&
                            magic[3] == 0x04.toByte()
                        ) {
                            verifiedMagic = true
                            java.io.FileOutputStream(tmp).use { out ->
                                out.write(magic, 0, 4)
                                written += 4
                                val buf = ByteArray(32 * 1024)
                                var r: Int
                                while (input.read(buf).also { r = it } != -1) {
                                    out.write(buf, 0, r)
                                    written += r
                                    val now = android.os.SystemClock.elapsedRealtime()
                                    if (now - lastEmitMs >= 100L || (totalBytes > 0L && written >= totalBytes)) {
                                        lastEmitMs = now
                                        val dlMb = written.toFloat() / (1024f * 1024f)
                                        val totMb = if (totalBytes > 0L) totalBytes.toFloat() / (1024f * 1024f) else (dlMb + 1.5f)
                                        val remMb = (totMb - dlMb).coerceAtLeast(0f)
                                        val frac = if (totalBytes > 0L) (written.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.99f) else (dlMb / totMb).coerceIn(0.08f, 0.92f)
                                        emitProgress(ApkDownloadStatus.Downloading(dlMb, remMb, totMb, frac))
                                    }
                                }
                                out.flush()
                            }
                        }
                    }
                    conn.disconnect()
                    if (!verifiedMagic || written < 10_000L) {
                        runCatching { tmp.delete() }
                        lastError = "Downloaded plugin file is invalid or incomplete."
                        continue
                    }
                    if (dest.exists()) runCatching { dest.delete() }
                    if (!tmp.renameTo(dest)) {
                        tmp.copyTo(dest, overwrite = true)
                        runCatching { tmp.delete() }
                    }

                    emitStatus("Verifying $assetName...")
                    val fallbackSums = buildList {
                        if (sumsHint.isNotBlank()) add(sumsHint)
                        com.frostysys.util.RnaApkVerifier.deriveChecksumsUrl(candidateUrl)?.let { add(it) }
                        add(com.frostysys.util.RnaApkVerifier.WEBSITE_CHECKSUMS_URL)
                    }.distinct()
                    val expectedSha = shaHint.ifBlank {
                        com.frostysys.util.RnaApkVerifier.fetchExpectedSha256ForAsset(
                            originalReleaseUrl = originalUrl,
                            assetFileName = assetName,
                            fallbackSumsUrls = fallbackSums
                        ).orEmpty()
                    }
                    val verify = com.frostysys.util.RnaApkVerifier.verifyUpdateApk(
                        context = context,
                        apkFile = dest,
                        expectedPackageName = RNA_PLUGIN_PACKAGE,
                        requireUpgradeVersion = false,
                        expectedSha256Hex = expectedSha.takeIf { it.isNotBlank() },
                        requireChecksum = true
                    )
                    val finalMb = (written.toFloat() / (1024f * 1024f)).coerceAtLeast(0.01f)
                    if (!verify.ok && verify.checksumFailed) {
                        val reason = verify.reason.ifBlank { "SHA-256 checksum failed" }
                        emitStatus("SHA-256 checksum failed")
                        emitProgress(
                            ApkDownloadStatus.ChecksumFailed(
                                apkFile = dest,
                                expectedSha = verify.expectedSha256,
                                actualSha = verify.actualSha256,
                                reason = reason,
                                downloadedMb = finalMb
                            )
                        )
                        return@withContext false
                    }
                    if (!verify.ok) {
                        val reason = verify.reason.ifBlank { "RNA Plugin APK verification failed." }
                        emitStatus(reason)
                        emitProgress(ApkDownloadStatus.Error(reason))
                        return@withContext false
                    }
                    emitProgress(ApkDownloadStatus.Completed(dest, finalMb))
                    withContext(Dispatchers.Main) {
                        onStatus("Opening installer...")
                        promptInstallApkFile(context, dest)
                    }
                    return@withContext true
                } catch (e: Exception) {
                    lastError = "Download failed: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            emitStatus(lastError)
            emitProgress(ApkDownloadStatus.Error(lastError))
            false
        }
    }
}

/**
 * Shared live progress dialog for RNA Plugin downloads launched from RNA ADB, update reminders,
 * or anywhere outside the More Apps detail screen. Uses RNA TV's Material 3 Expressive dark UI.
 */
@Composable
fun RnaPluginDownloadProgressDialog(
    visible: Boolean,
    assetTitle: String,
    status: ApkDownloadStatus,
    statusText: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onInstallNow: (java.io.File) -> Unit
) {
    if (!visible) return
    val context = LocalContext.current
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(status::class) {
        runCatching { closeFocus.requestFocus() }
    }
    Dialog(
        onDismissRequest = {
            if (status !is ApkDownloadStatus.Downloading) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            onDismiss()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB3050810))
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF101524),
                border = BorderStroke(1.2.dp, CyanPrimary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .testTag("rna_plugin_download_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = EmeraldSuccess.copy(alpha = 0.16f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "RNA Plugin",
                                color = Color.White,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                            Text(
                                text = statusText.ifBlank { assetTitle },
                                color = CyanPrimary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    when (status) {
                        is ApkDownloadStatus.Downloading -> {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { status.progressFraction.coerceIn(0.02f, 1f) },
                                color = CyanPrimary,
                                trackColor = Color(0xFF263047),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${(status.progressFraction * 100).toInt()}% • ${String.format(java.util.Locale.US, "%.2f MB", status.downloadedMb)}",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (status.totalMb > 0f) {
                                    Text(
                                        text = "${String.format(java.util.Locale.US, "%.2f MB left", status.remainingMb)}",
                                        color = EmeraldSuccess,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        is ApkDownloadStatus.Completed -> {
                            Text(
                                text = "Verified ${status.apkFile.name} (${String.format(java.util.Locale.US, "%.2f MB", status.downloadedMb)}).",
                                color = EmeraldSuccess,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Button(
                                onClick = { onInstallNow(status.apkFile) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = Color(0xFF071A12)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .focusRequester(closeFocus)
                                    .testTag("plugin_dl_install_now_btn")
                            ) {
                                Text("Install APK Now", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        is ApkDownloadStatus.ChecksumFailed -> {
                            Text(
                                text = if (status.certFailed) "Signing certificate warning" else "SHA-256 checksum failed",
                                color = Color(0xFFF59E0B),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val detail = when {
                                status.certFailed -> status.reason.ifBlank { status.apkFile.name }
                                status.expectedSha.isNotBlank() && status.actualSha.isNotBlank() ->
                                    "exp ${status.expectedSha.take(10)}… · got ${status.actualSha.take(10)}…"
                                status.reason.isNotBlank() -> status.reason
                                else -> status.apkFile.name
                            }
                            Text(
                                text = detail,
                                color = Color(0xFF9E9FAF),
                                fontSize = 11.5.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        RnaBackgroundUpdateManager.clearTargetState(
                                            context,
                                            RnaBackgroundUpdateManager.TARGET_PLUGIN,
                                            status.apkFile
                                        )
                                        onDismiss()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("plugin_dl_checksum_cancel_btn")
                                ) {
                                    Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { onInstallNow(status.apkFile) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF10131C)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .focusRequester(closeFocus)
                                        .testTag("plugin_dl_checksum_install_anyway_btn")
                                ) {
                                    Text("Install Anyway", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        is ApkDownloadStatus.Error -> {
                            Text(
                                text = status.message,
                                color = Color(0xFFFF8A80),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { openSafeExternalUrl(context, RnaUpdateManager.GITHUB_RELEASES_PAGE_URL) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Releases", color = Color.White, fontSize = 12.5.sp)
                                }
                                Button(
                                    onClick = onRetry,
                                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = Color(0xFF07111C)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .focusRequester(closeFocus)
                                        .testTag("plugin_dl_retry_btn")
                                ) {
                                    Text("Retry", fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                        ApkDownloadStatus.Idle -> {}
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("plugin_dl_close_btn")
                    ) {
                        Text(
                            text = if (status is ApkDownloadStatus.Downloading) "Hide" else "Close",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared Update Reminder Popup for both TV (D-Pad friendly) and Mobile (touch friendly).
 */
@Composable
fun RnaUpdateReminderDialog(
    isTv: Boolean,
    isDarkTheme: Boolean = true,
    updateInfo: RnaParsedUpdateInfo,
    onUpdateNow: () -> Unit,
    onRemindLater: (Int) -> Unit,
    context: Context
) {
    val bg = if (isDarkTheme || isTv) Color(0xFF101524) else Color.White
    val border = if (isDarkTheme || isTv) Color(0x33FFFFFF) else Color(0x1E0F172A)
    val textPrimary = if (isDarkTheme || isTv) Color(0xFFF8FAFC) else Color(0xFF0B1220)
    val textSecondary = if (isDarkTheme || isTv) Color(0xFFCBD5E1) else Color(0xFF475569)
    val accent = if (isDarkTheme || isTv) CyanPrimary else Color(0xFF0284C7)

    val updateBtnFocus = remember { FocusRequester() }
    var showFullChangelog by remember { mutableStateOf(false) }

    LaunchedEffect(showFullChangelog) {
        if (isTv && !showFullChangelog) {
            runCatching { updateBtnFocus.requestFocus() }
        }
    }

    if (showFullChangelog) {
        RnaFullChangelogDialog(
            isTv = isTv,
            isDarkTheme = isDarkTheme,
            versionLabel = updateInfo.remoteVersionRaw.ifBlank { "v${updateInfo.remoteVersionNormalized}" },
            fullChangelog = updateInfo.fullChangelog.ifBlank { updateInfo.firstSentence },
            onDismiss = { showFullChangelog = false }
        )
        return
    }

    Dialog(
        onDismissRequest = {
            val days = RnaUpdateManager.recordRemindMeLater(context, updateInfo.remoteVersionNormalized)
            onRemindLater(days)
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            val days = RnaUpdateManager.recordRemindMeLater(context, updateInfo.remoteVersionNormalized)
            onRemindLater(days)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xA6050810))
                .padding(horizontal = if (isTv) 48.dp else 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = bg,
                border = BorderStroke(1.2.dp, border),
                shadowElevation = if (isTv) 0.dp else 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isTv) 580.dp else 440.dp)
                    .testTag("rna_update_reminder_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = EmeraldSuccess.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.55f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdateAlt,
                                    contentDescription = null,
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "New Update Available",
                                color = textPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                            Text(
                                text = "v${updateInfo.remoteVersionNormalized}  •  Current: v${BuildConfig.VERSION_NAME}",
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (updateInfo.firstSentence.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isDarkTheme || isTv) Color(0xFF171E32) else Color(0xFFF1F5FA),
                            border = BorderStroke(1.dp, border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RnaMarkdownInlineText(
                                    markdown = updateInfo.firstSentence,
                                    color = textSecondary,
                                    boldColor = textPrimary,
                                    accentColor = accent,
                                    codeBgColor = if (isDarkTheme || isTv) Color(0xFF0E1526) else Color(0xFFE2E8F0),
                                    fontFamily = BodyFontFamily,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                                if (updateInfo.fullChangelog.isNotBlank()) {
                                    var seeAllFocused by remember { mutableStateOf(false) }
                                    OutlinedButton(
                                        onClick = { showFullChangelog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (seeAllFocused) 2.dp else 1.dp,
                                            color = if (seeAllFocused) Color.White else accent.copy(alpha = 0.6f)
                                        ),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (seeAllFocused) accent else Color.Transparent,
                                            contentColor = if (seeAllFocused) Color(0xFF07111C) else accent
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .onFocusChanged { seeAllFocused = it.isFocused }
                                            .testTag("update_reminder_see_all_btn")
                                    ) {
                                        Text(
                                            text = "See all",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        var laterFocused by remember { mutableStateOf(false) }
                        OutlinedButton(
                            onClick = {
                                val days = RnaUpdateManager.recordRemindMeLater(context, updateInfo.remoteVersionNormalized)
                                Toast.makeText(
                                    context,
                                    "Reminder snoozed for $days ${if (days == 1) "day" else "days"}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                onRemindLater(days)
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                width = if (laterFocused) 2.dp else 1.dp,
                                color = if (laterFocused) Color.White else border
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (laterFocused) Color.White else Color.Transparent,
                                contentColor = if (laterFocused) Color(0xFF0A0D16) else textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .onFocusChanged { laterFocused = it.isFocused }
                                .testTag("update_reminder_later_btn")
                        ) {
                            Text(
                                text = "Remind Me Later",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                        }

                        var updateFocused by remember { mutableStateOf(false) }
                        Button(
                            onClick = onUpdateNow,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (updateFocused) Color.White else accent,
                                contentColor = Color(0xFF07111C)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .focusRequester(updateBtnFocus)
                                .onFocusChanged { updateFocused = it.isFocused }
                                .testTag("update_reminder_now_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Update Now",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full Changelog Popup opened via the "More" button on both TV and Mobile Updates screens.
 */
@Composable
fun RnaFullChangelogDialog(
    isTv: Boolean,
    isDarkTheme: Boolean = true,
    versionLabel: String,
    fullChangelog: String,
    onDismiss: () -> Unit
) {
    val bg = if (isDarkTheme || isTv) Color(0xFF101524) else Color.White
    val border = if (isDarkTheme || isTv) Color(0x33FFFFFF) else Color(0x1E0F172A)
    val textPrimary = if (isDarkTheme || isTv) Color(0xFFF8FAFC) else Color(0xFF0B1220)
    val textSecondary = if (isDarkTheme || isTv) Color(0xFFD5DFEE) else Color(0xFF334155)
    val accent = if (isDarkTheme || isTv) CyanPrimary else Color(0xFF0284C7)

    val scrollState = rememberScrollState()
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (isTv) runCatching { closeFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xA6050810))
                .clickable(enabled = !isTv) { onDismiss() }
                .padding(horizontal = if (isTv) 48.dp else 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = bg,
                border = BorderStroke(1.2.dp, border),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isTv) 680.dp else 500.dp)
                    .clickable(enabled = false) {}
                    .testTag("rna_full_changelog_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Full Changelog",
                                color = textPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                            if (versionLabel.isNotBlank()) {
                                Text(
                                    text = versionLabel,
                                    color = accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (!isTv) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = textSecondary
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isDarkTheme || isTv) Color(0xFF161D30) else Color(0xFFF4F7FB),
                        border = BorderStroke(1.dp, border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = if (isTv) 340.dp else 400.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(scrollState)
                                    .padding(
                                        start = 16.dp,
                                        top = 16.dp,
                                        bottom = 16.dp,
                                        end = if (isTv) 68.dp else 16.dp
                                    )
                            ) {
                                RnaMarkdownBlockView(
                                    markdown = fullChangelog,
                                    textColor = textSecondary,
                                    headingColor = textPrimary,
                                    accentColor = accent,
                                    codeBgColor = if (isDarkTheme || isTv) Color(0xFF0B1120) else Color(0xFFE2E8F0),
                                    codeTextColor = textPrimary,
                                    codeBorderColor = border,
                                    inlineCodeBgColor = if (isDarkTheme || isTv) Color(0xFF1E293B) else Color(0xFFE2E8F0),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    blockSpacing = 8.dp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (isTv) {
                                TvRightSideScrollArrows(
                                    scrollState = scrollState,
                                    accentColor = accent,
                                    upTestTag = "full_changelog_scroll_up_btn",
                                    downTestTag = "full_changelog_scroll_down_btn",
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 10.dp)
                                )
                            }
                        }
                    }

                    val context = LocalContext.current
                    val tvLinks = remember(fullChangelog, isTv) {
                        if (isTv) extractSafeMarkdownLinks(fullChangelog, maxCount = 8) else emptyList()
                    }
                    if (isTv && tvLinks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tvLinks.forEachIndexed { idx, (label, url) ->
                                var linkFocused by remember { mutableStateOf(false) }
                                OutlinedButton(
                                    onClick = { openSafeExternalUrl(context, url) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (linkFocused) 2.dp else 1.dp,
                                        color = if (linkFocused) Color.White else accent.copy(alpha = 0.55f)
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (linkFocused) accent else Color(0xFF141C2E),
                                        contentColor = if (linkFocused) Color(0xFF07111C) else accent
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .onFocusChanged { linkFocused = it.isFocused }
                                        .testTag("full_changelog_link_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.OpenInNew,
                                        contentDescription = "Open $label",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 180.dp)
                                    )
                                }
                            }
                        }
                    }

                    var btnFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (btnFocused) Color.White else accent,
                            contentColor = Color(0xFF07111C)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .focusRequester(closeFocus)
                            .onFocusChanged { btnFocused = it.isFocused }
                            .focusable()
                            .testTag("full_changelog_close_btn")
                    ) {
                        Text(
                            text = "Close",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp
                        )
                    }
                }
            }
        }
    }
}
