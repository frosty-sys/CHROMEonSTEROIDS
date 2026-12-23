package com.frostysys.ui.tv

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TvBrowserHistoryEntry(
    val url: String,
    val title: String,
    val visitedAt: Long
)

object TvBrowserHistoryStore {
    private const val PREFS_NAME = "rna_tv_browser_prefs"
    private const val MAX_ENTRIES = 250

    private fun keyForProfile(profileId: String): String =
        if (profileId.isBlank() || profileId == "default") "browser_history_v1"
        else "browser_history_v1_$profileId"

    fun loadHistory(context: Context, profileId: String): List<TvBrowserHistoryEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(keyForProfile(profileId), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<TvBrowserHistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("url", "")
                if (u.isNotBlank()) {
                    list.add(
                        TvBrowserHistoryEntry(
                            url = u,
                            title = o.optString("title", u).ifBlank { u },
                            visitedAt = o.optLong("visitedAt", 0L)
                        )
                    )
                }
            }
            list.sortedByDescending { it.visitedAt }
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(context: Context, profileId: String, entries: List<TvBrowserHistoryEntry>) {
        val arr = JSONArray()
        entries.take(MAX_ENTRIES).forEach { e ->
            arr.put(JSONObject().apply {
                put("url", e.url)
                put("title", e.title)
                put("visitedAt", e.visitedAt)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(keyForProfile(profileId), arr.toString())
            .apply()
    }

    fun recordVisit(context: Context, profileId: String, url: String, title: String?) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || cleanUrl.startsWith("about:") || cleanUrl.startsWith("data:")) return
        val existing = loadHistory(context, profileId).toMutableList()
        existing.removeAll { it.url.equals(cleanUrl, ignoreCase = true) }
        val cleanTitle = title?.trim().orEmpty().ifBlank { cleanUrl.removePrefix("https://").removePrefix("http://") }
        existing.add(0, TvBrowserHistoryEntry(cleanUrl, cleanTitle, System.currentTimeMillis()))
        saveHistory(context, profileId, existing)
    }

    fun deleteEntry(context: Context, profileId: String, url: String) {
        val remaining = loadHistory(context, profileId).filterNot { it.url == url }
        saveHistory(context, profileId, remaining)
    }

    fun clearAll(context: Context, profileId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(keyForProfile(profileId))
            .apply()
    }

    /**
     * Applies or exits Private Mode settings on a WebView, wiping session data on exit.
     */
    fun applyPrivateModeToWebView(webView: WebView?, isPrivate: Boolean) {
        if (webView == null) return
        runCatching {
            val s = webView.settings
            s.cacheMode = if (isPrivate) android.webkit.WebSettings.LOAD_NO_CACHE else android.webkit.WebSettings.LOAD_DEFAULT
            @Suppress("DEPRECATION")
            s.saveFormData = !isPrivate
            CookieManager.getInstance().setAcceptCookie(!isPrivate)
            if (isPrivate) {
                webView.clearHistory()
                webView.clearFormData()
                webView.clearCache(true)
            }
        }
    }

    fun wipePrivateSessionData(webView: WebView?) {
        runCatching {
            webView?.clearHistory()
            webView?.clearFormData()
            webView?.clearCache(true)
            CookieManager.getInstance().removeSessionCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    }
}

@Composable
fun TvBrowserHistoryDialog(
    profileId: String,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(TvBrowserHistoryStore.loadHistory(context, profileId)) }
    val closeFocus = remember { FocusRequester() }

    val filtered = remember(entries, query) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) entries
        else entries.filter {
            it.title.lowercase(Locale.US).contains(q) || it.url.lowercase(Locale.US).contains(q)
        }
    }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { closeFocus.requestFocus() }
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
                .background(Brush.radialGradient(listOf(Color(0xFF151C32), Color(0xFF070A12))))
                .testTag("tv_browser_history_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF5121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .fillMaxHeight(0.84f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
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
                            Icon(Icons.Default.History, "History", tint = CyanPrimary, modifier = Modifier.size(26.dp))
                            Text(
                                text = "History",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (entries.isNotEmpty()) {
                                TvDpadDialogButton(
                                    text = "Clear All",
                                    icon = Icons.Default.DeleteSweep,
                                    containerColor = Color(0xFF3A1F29),
                                    contentColor = CoralAccent,
                                    onClick = {
                                        TvBrowserHistoryStore.clearAll(context, profileId)
                                        entries = emptyList()
                                    },
                                    testTag = "history_clear_all_btn"
                                )
                            }
                            TvDpadDialogButton(
                                text = "Close",
                                icon = Icons.Default.Close,
                                containerColor = Color(0xFF252B3F),
                                contentColor = Color.White,
                                onClick = onDismiss,
                                modifier = Modifier.focusRequester(closeFocus),
                                testTag = "history_close_btn"
                            )
                        }
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = CyanPrimary) },
                        placeholder = { Text("Search history...", color = Color(0xFF7D86A5)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanPrimary,
                            unfocusedBorderColor = Color(0xFF333C5C),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0xFF1A2136),
                            unfocusedContainerColor = Color(0xFF171D30)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_search_input")
                    )

                    if (filtered.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Text("No browsing history", color = Color(0xFF8C95B5), fontSize = 15.sp)
                        }
                    } else {
                        val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.US) }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filtered, key = { "${it.url}_${it.visitedAt}" }) { item ->
                                var focused by remember { mutableStateOf(false) }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (focused) Color(0xFF26314E) else Color(0xFF1A2136),
                                    border = BorderStroke(
                                        width = if (focused) 2.dp else 1.dp,
                                        color = if (focused) CyanPrimary else Color(0x22FFFFFF)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .onFocusChanged { focused = it.isFocused }
                                                .clickable {
                                                    onOpenUrl(item.url)
                                                    onDismiss()
                                                }
                                                .focusable()
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${item.url} • ${fmt.format(Date(item.visitedAt))}",
                                                color = Color(0xFF9EA6C4),
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TvDpadDialogButton(
                                            text = "Open",
                                            icon = Icons.Default.OpenInNew,
                                            containerColor = CyanPrimary,
                                            contentColor = Color(0xFF0E121D),
                                            onClick = {
                                                onOpenUrl(item.url)
                                                onDismiss()
                                            }
                                        )
                                        TvDpadDialogButton(
                                            text = "Remove",
                                            icon = Icons.Default.DeleteOutline,
                                            containerColor = Color(0xFF3A1F29),
                                            contentColor = CoralAccent,
                                            onClick = {
                                                TvBrowserHistoryStore.deleteEntry(context, profileId, item.url)
                                                entries = entries.filterNot { it.url == item.url }
                                            }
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
