package com.frostysys.ui.tv

import android.content.Context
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
    val sourceLabel: String = "GitHub Releases"
)

/**
 * Shared update version parser, changelog cache, and exponential-backoff reminder engine
 * for both Android TV and Mobile companion screens.
 *
 * Primary update source: GitHub Releases API (frosty-sys/rnatv)
 *   Extracts tag_name, release description body, and preferred *-github.apk download asset.
 * Fallback update source: legacy edvanced.ct.ws description endpoint if GitHub is unreachable.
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
    const val GITHUB_RELEASES_PAGE_URL = "https://github.com/$GITHUB_REPO/releases/latest"
    const val KEY_UPDATE_REMINDERS_ENABLED = "rna_update_reminders_enabled"
    private const val KEY_REMIND_VERSION = "rna_update_remind_version"
    private const val KEY_REMIND_BACKOFF_DAYS = "rna_update_remind_backoff_days"
    private const val KEY_REMIND_NEXT_AT_MS = "rna_update_remind_next_at_ms"

    @Volatile
    var cachedUpdateInfo: RnaParsedUpdateInfo? = null
        private set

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

    /**
     * Parses raw text from description.html:
     * - Extracts version before the first '-' (stripping leading 'v'/'V' and whitespace)
     * - Compares semantically against installed BuildConfig.VERSION_NAME
     * - Extracts the first sentence (up to the first full stop '.') after the '-'
     */
    fun parseDescription(
        rawText: String,
        installedVersion: String = BuildConfig.VERSION_NAME,
        sourceLabel: String = "edvanced.ct.ws"
    ): RnaParsedUpdateInfo {
        val cleaned = stripHtmlComments(rawText).trim()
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
            val fullDashIdx = cleaned.indexOf('-')
            if (fullDashIdx >= 0 && fullDashIdx + 1 < cleaned.length) {
                cleaned.substring(fullDashIdx + 1).trim()
            } else cleaned
        } else {
            cleaned
        }

        val normalizedRemote = normalizeVersionString(versionPartRaw)
        val isNewer = normalizedRemote.isNotBlank() && compareVersions(normalizedRemote, installedVersion) > 0
        val firstSentence = extractFirstSentence(bodyForSummary)

        return RnaParsedUpdateInfo(
            remoteVersionRaw = if (versionPartRaw.isNotBlank()) versionPartRaw else normalizedRemote,
            remoteVersionNormalized = normalizedRemote,
            isNewerThanInstalled = isNewer,
            firstSentence = firstSentence,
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
                    val score = when {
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
            val summary = extractFirstSentence(changelog)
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

    fun parsePagesUpdateJson(
        rawJson: String,
        installedVersion: String = BuildConfig.VERSION_NAME
    ): RnaParsedUpdateInfo? {
        return runCatching {
            val obj = JSONObject(rawJson)
            val tagName = obj.optString("tag_name").trim()
            val version = obj.optString("version").trim()
            val title = obj.optString("name").trim()
            val body = stripHtmlComments(
                obj.optString("body").replace("\r\n", "\n").replace("\r", "\n")
            ).trim()
            val apkUrl = obj.optString("apk_url").trim()
            val apkName = obj.optString("apk_name").trim()
            val apkSize = obj.optLong("apk_size", 0L)
            val htmlUrl = obj.optString("html_url").trim().ifBlank { GITHUB_RELEASES_PAGE_URL }
            val source = obj.optString("source").trim().ifBlank { "GitHub Pages" }
            val normalizedRemote = normalizeVersionString(version.ifBlank { tagName.ifBlank { title } })
            if (normalizedRemote.isBlank() && body.isBlank()) return@runCatching null
            val displayTag = tagName.ifBlank { "v$normalizedRemote" }
            val summary = obj.optString("first_sentence").trim()
                .ifBlank { extractFirstSentence(body) }
                .ifBlank { title.ifBlank { "RNA. TV $displayTag is available." } }
            val isNewer = normalizedRemote.isNotBlank() && compareVersions(normalizedRemote, installedVersion) > 0
            RnaParsedUpdateInfo(
                remoteVersionRaw = displayTag,
                remoteVersionNormalized = normalizedRemote,
                isNewerThanInstalled = isNewer,
                firstSentence = summary,
                fullChangelog = body.ifBlank { "# $title" },
                apkDownloadUrl = apkUrl,
                apkAssetName = apkName,
                apkSizeBytes = apkSize,
                releasePageUrl = htmlUrl,
                sourceLabel = source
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

    fun extractFirstSentence(body: String): String {
        val trimmed = stripHtmlComments(body).trim()
        if (trimmed.isEmpty()) return ""
        val candidateLine = trimmed.lines()
            .map { it.trim() }
            .firstOrNull { line ->
                line.isNotBlank() &&
                    !line.startsWith("#") &&
                    !line.startsWith("|") &&
                    !line.startsWith("---") &&
                    !line.startsWith("***") &&
                    !line.startsWith("![") &&
                    !line.startsWith("[![") &&
                    !line.startsWith("<")
            }
            ?.removePrefix(">")
            ?.replace(Regex("""^[•*\-+]\s+"""), "")
            ?.replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            ?.replace("**", "")
            ?.replace("__", "")
            ?.replace("`", "")
            ?.trim()
            .orEmpty()
        if (candidateLine.isBlank()) return ""
        // Match a real sentence-ending period (not a decimal/version number like v4.0.3)
        val sentenceEnd = Regex("""(?<!\d)\.(?=\s|$)|[!?](?=\s|$)""").find(candidateLine)
        return if (sentenceEnd != null) {
            candidateLine.substring(0, sentenceEnd.range.last + 1)
                .replace(Regex("\\s+"), " ")
                .trim()
        } else {
            candidateLine.replace(Regex("\\s+"), " ").trim()
        }
    }

    suspend fun fetchLatestUpdateInfo(
        context: Context,
        forceRefresh: Boolean = false
    ): RnaParsedUpdateInfo? = withContext(Dispatchers.IO) {
        if (BuildConfig.IS_FDROID) return@withContext null
        if (!forceRefresh) {
            cachedUpdateInfo?.let { return@withContext it }
        }
        if (!hasActiveInternetConnection(context)) return@withContext cachedUpdateInfo

        // 1. Primary: GitHub Pages static update.json (auto-deployed, zero API rate limits!)
        val pagesJson = fetchJsonFromUrl(GITHUB_PAGES_UPDATE_JSON_URL, "application/json")
        if (!pagesJson.isNullOrBlank()) {
            val parsedPages = parsePagesUpdateJson(pagesJson, BuildConfig.VERSION_NAME)
            if (parsedPages != null) {
                cachedUpdateInfo = parsedPages
                return@withContext parsedPages
            }
        }

        // 2. Secondary: Direct GitHub Releases latest API
        val ghJson = fetchGitHubLatestReleaseJson()
        if (!ghJson.isNullOrBlank()) {
            val parsedGh = parseGitHubReleaseJson(ghJson, BuildConfig.VERSION_NAME)
            if (parsedGh != null) {
                cachedUpdateInfo = parsedGh
                return@withContext parsedGh
            }
        }

        // 3. Seamless fallback: legacy edvanced.ct.ws description endpoint
        val raw = fetchRemoteRawText(
            url = RNA_UPDATE_DESC_URL,
            fallbackUrl = "https://edvanced.ct.ws/update/description.txt"
        ) ?: return@withContext cachedUpdateInfo
        if (raw.isBlank()) return@withContext cachedUpdateInfo
        val parsed = parseDescription(raw, BuildConfig.VERSION_NAME, sourceLabel = "edvanced.ct.ws")
            .copy(apkDownloadUrl = RNA_UPDATE_APK_URL, apkAssetName = "rna.apk")
        cachedUpdateInfo = parsed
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
    LaunchedEffect(Unit) {
        if (isTv) {
            runCatching { updateBtnFocus.requestFocus() }
        }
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
                    .widthIn(max = if (isTv) 540.dp else 440.dp)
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
                            RnaMarkdownInlineText(
                                markdown = updateInfo.firstSentence,
                                color = textSecondary,
                                boldColor = textPrimary,
                                accentColor = accent,
                                codeBgColor = if (isDarkTheme || isTv) Color(0xFF0E1526) else Color(0xFFE2E8F0),
                                fontFamily = BodyFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                modifier = Modifier.padding(16.dp)
                            )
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
