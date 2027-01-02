package com.frostysys.chrome.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.frostysys.chrome.model.AiChatMessage
import com.frostysys.chrome.model.AiChatSession
import com.frostysys.chrome.model.BookmarkItem
import com.frostysys.chrome.model.BrowserTab
import com.frostysys.chrome.model.ClosedTabItem
import com.frostysys.chrome.model.DownloadItem
import com.frostysys.chrome.model.HistoryItem
import com.frostysys.chrome.model.ShortcutItem
import com.frostysys.chrome.model.TabGroup
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

object ChromeStore {
    private const val PREFS_NAME = "chrome_on_steroids_store_v1"

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── Active Tabs ───────────────────────────────────────────────────────────────────────────
    private fun tabsKey(windowId: String): String =
        if (windowId == "primary" || windowId.isBlank()) "tabs_json" else "tabs_json_$windowId"

    private fun activeTabKey(windowId: String): String =
        if (windowId == "primary" || windowId.isBlank()) "active_tab_id" else "active_tab_id_$windowId"

    fun loadTabs(ctx: Context, windowId: String = "primary"): MutableList<BrowserTab> {
        val raw = p(ctx).getString(tabsKey(windowId), null) ?: return mutableListOf()
        val list = mutableListOf<BrowserTab>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optBoolean("isIncognito", false)) continue // never persist incognito across restarts
                list.add(
                    BrowserTab(
                        id = o.optString("id"),
                        url = o.optString("url", BrowserTab.NEW_TAB_URL),
                        title = o.optString("title", "New tab"),
                        isIncognito = false,
                        groupId = o.optString("groupId").takeIf { it.isNotBlank() },
                        desktopMode = o.optBoolean("desktopMode", false),
                        lastActiveAtMs = o.optLong("lastActiveAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
        return list
    }

    fun saveTabs(ctx: Context, tabs: List<BrowserTab>, activeTabId: String?, windowId: String = "primary") {
        val arr = JSONArray()
        tabs.filterNot { it.isIncognito }.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("url", t.url)
                    put("title", t.title)
                    put("isIncognito", false)
                    put("groupId", t.groupId ?: "")
                    put("desktopMode", t.desktopMode)
                    put("lastActiveAtMs", t.lastActiveAtMs)
                }
            )
        }
        p(ctx).edit()
            .putString(tabsKey(windowId), arr.toString())
            .putString(activeTabKey(windowId), activeTabId ?: "")
            .apply()
    }

    fun getActiveTabId(ctx: Context, windowId: String = "primary"): String? =
        p(ctx).getString(activeTabKey(windowId), null)?.takeIf { it.isNotBlank() }

    fun clearWindowTabs(ctx: Context, windowId: String) {
        if (windowId == "primary" || windowId.isBlank()) return
        p(ctx).edit().remove(tabsKey(windowId)).remove(activeTabKey(windowId)).apply()
    }

    // ── Tab Thumbnails ────────────────────────────────────────────────────────────────────────
    private fun thumbDir(ctx: Context): File = File(ctx.cacheDir, "tab_thumbs").apply { if (!exists()) mkdirs() }

    fun saveTabThumbnail(ctx: Context, tabId: String, bitmap: Bitmap) {
        runCatching {
            val scaled = if (bitmap.width > 420) {
                val h = (bitmap.height * 420f / bitmap.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, 420, h, true)
            } else bitmap
            FileOutputStream(File(thumbDir(ctx), "$tabId.jpg")).use {
                scaled.compress(Bitmap.CompressFormat.JPEG, 72, it)
            }
        }
    }

    fun loadTabThumbnail(ctx: Context, tabId: String): Bitmap? {
        val f = File(thumbDir(ctx), "$tabId.jpg")
        if (!f.exists()) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    fun deleteTabThumbnail(ctx: Context, tabId: String) {
        runCatching { File(thumbDir(ctx), "$tabId.jpg").delete() }
    }

    // ── Tab Groups ────────────────────────────────────────────────────────────────────────────
    fun loadTabGroups(ctx: Context): MutableList<TabGroup> {
        val raw = p(ctx).getString("tab_groups_json", null) ?: return mutableListOf()
        val list = mutableListOf<TabGroup>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    TabGroup(
                        id = o.optString("id"),
                        title = o.optString("title", ""),
                        colorId = o.optString("colorId", "blue"),
                        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis()),
                        isIncognito = false
                    )
                )
            }
        }
        return list
    }

    fun saveTabGroups(ctx: Context, groups: List<TabGroup>) {
        val arr = JSONArray()
        groups.filterNot { it.isIncognito }.forEach { g ->
            arr.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("title", g.title)
                    put("colorId", g.colorId)
                    put("updatedAtMs", g.updatedAtMs)
                }
            )
        }
        p(ctx).edit().putString("tab_groups_json", arr.toString()).apply()
    }

    // ── Shortcuts (NTP Most Visited) ──────────────────────────────────────────────────────────
    fun defaultShortcuts(): List<ShortcutItem> = listOf(
        ShortcutItem(title = "YouTube", url = "https://m.youtube.com"),
        ShortcutItem(title = "Wikipedia", url = "https://en.m.wikipedia.org"),
        ShortcutItem(title = "GitHub", url = "https://github.com")
    )

    fun loadShortcuts(ctx: Context): MutableList<ShortcutItem> {
        val raw = p(ctx).getString("shortcuts_json", null) ?: return defaultShortcuts().toMutableList()
        val out = mutableListOf<ShortcutItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(ShortcutItem(o.optString("id"), o.optString("title"), o.optString("url")))
            }
        }
        return out
    }

    fun saveShortcuts(ctx: Context, items: List<ShortcutItem>) {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("url", s.url)
            })
        }
        p(ctx).edit().putString("shortcuts_json", arr.toString()).apply()
    }

    // ── Bookmarks ─────────────────────────────────────────────────────────────────────────────
    fun loadBookmarks(ctx: Context): MutableList<BookmarkItem> {
        val raw = p(ctx).getString("bookmarks_json", null)
        if (raw == null) {
            return mutableListOf(
                BookmarkItem(title = "Google", url = "https://www.google.com"),
                BookmarkItem(title = "Wikipedia", url = "https://en.m.wikipedia.org"),
                BookmarkItem(title = "GitHub", url = "https://github.com")
            )
        }
        val out = mutableListOf<BookmarkItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    BookmarkItem(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        url = o.optString("url"),
                        folder = o.optString("folder", "Mobile bookmarks"),
                        createdAtMs = o.optLong("createdAtMs", 0L)
                    )
                )
            }
        }
        return out
    }

    fun saveBookmarks(ctx: Context, items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("url", b.url)
                put("folder", b.folder)
                put("createdAtMs", b.createdAtMs)
            })
        }
        p(ctx).edit().putString("bookmarks_json", arr.toString()).apply()
    }

    fun isBookmarked(ctx: Context, url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return loadBookmarks(ctx).any { it.url.equals(url, ignoreCase = true) }
    }

    fun toggleBookmark(ctx: Context, title: String, url: String): Boolean {
        val list = loadBookmarks(ctx)
        val existing = list.indexOfFirst { it.url.equals(url, ignoreCase = true) }
        return if (existing >= 0) {
            list.removeAt(existing)
            saveBookmarks(ctx, list)
            false
        } else {
            list.add(0, BookmarkItem(title = title.ifBlank { url }, url = url))
            saveBookmarks(ctx, list)
            true
        }
    }

    // ── History ───────────────────────────────────────────────────────────────────────────────
    fun loadHistory(ctx: Context): MutableList<HistoryItem> {
        val raw = p(ctx).getString("history_json", null) ?: return mutableListOf()
        val out = mutableListOf<HistoryItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(HistoryItem(o.optString("id"), o.optString("title"), o.optString("url"), o.optLong("visitedAtMs", 0L)))
            }
        }
        return out
    }

    fun addHistory(ctx: Context, title: String, url: String) {
        if (url.isBlank() || url.startsWith("chrome://")) return
        val list = loadHistory(ctx)
        if (list.firstOrNull()?.url == url) return
        list.add(0, HistoryItem(title = title.ifBlank { url }, url = url))
        saveHistory(ctx, list.take(500))
    }

    fun saveHistory(ctx: Context, items: List<HistoryItem>) {
        val arr = JSONArray()
        items.forEach { h ->
            arr.put(JSONObject().apply {
                put("id", h.id)
                put("title", h.title)
                put("url", h.url)
                put("visitedAtMs", h.visitedAtMs)
            })
        }
        p(ctx).edit().putString("history_json", arr.toString()).apply()
    }

    fun clearHistorySince(ctx: Context, sinceMs: Long) {
        if (sinceMs <= 0L) {
            saveHistory(ctx, emptyList())
        } else {
            val kept = loadHistory(ctx).filter { it.visitedAtMs < sinceMs }
            saveHistory(ctx, kept)
        }
    }

    // ── Recently Closed Tabs ──────────────────────────────────────────────────────────────────
    fun loadClosedTabs(ctx: Context): MutableList<ClosedTabItem> {
        val raw = p(ctx).getString("closed_tabs_json", null) ?: return mutableListOf()
        val out = mutableListOf<ClosedTabItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(ClosedTabItem(o.optString("title"), o.optString("url"), o.optLong("closedAtMs", 0L)))
            }
        }
        return out
    }

    fun addClosedTab(ctx: Context, tab: BrowserTab) {
        if (tab.isIncognito || tab.isNewTab) return
        val list = loadClosedTabs(ctx)
        list.removeAll { it.url == tab.url }
        list.add(0, ClosedTabItem(tab.title.ifBlank { tab.url }, tab.url))
        val arr = JSONArray()
        list.take(30).forEach { c ->
            arr.put(JSONObject().apply {
                put("title", c.title)
                put("url", c.url)
                put("closedAtMs", c.closedAtMs)
            })
        }
        p(ctx).edit().putString("closed_tabs_json", arr.toString()).apply()
    }

    fun clearClosedTabs(ctx: Context) = p(ctx).edit().remove("closed_tabs_json").apply()

    // ── Downloads ─────────────────────────────────────────────────────────────────────────────
    fun loadDownloads(ctx: Context): MutableList<DownloadItem> {
        val raw = p(ctx).getString("downloads_json", null) ?: return mutableListOf()
        val out = mutableListOf<DownloadItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val created = o.optLong("createdAtMs", 0L)
                out.add(
                    DownloadItem(
                        id = o.optString("id"),
                        fileName = o.optString("fileName"),
                        url = o.optString("url"),
                        filePath = o.optString("filePath"),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        status = o.optString("status", DownloadItem.STATUS_COMPLETED),
                        createdAtMs = created,
                        downloadManagerId = o.optLong("downloadManagerId", -1L),
                        mimeType = o.optString("mimeType", ""),
                        downloadedBytes = o.optLong("downloadedBytes", 0L),
                        partPath = o.optString("partPath", ""),
                        speedBytesPerSec = o.optLong("speedBytesPerSec", 0L),
                        etaSeconds = o.optLong("etaSeconds", -1L),
                        etag = o.optString("etag", ""),
                        lastModified = o.optString("lastModified", ""),
                        supportsRange = o.optBoolean("supportsRange", true),
                        errorMessage = o.optString("errorMessage", ""),
                        updatedAtMs = o.optLong("updatedAtMs", created),
                        publicUri = o.optString("publicUri", "")
                    )
                )
            }
        }
        return out
    }

    fun addDownload(ctx: Context, item: DownloadItem) {
        val list = loadDownloads(ctx)
        list.removeAll { it.id == item.id }
        list.add(0, item)
        saveDownloads(ctx, list.take(200))
    }

    fun upsertDownload(ctx: Context, item: DownloadItem) {
        val list = loadDownloads(ctx)
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            list[idx] = item
        } else {
            list.add(0, item)
        }
        saveDownloads(ctx, list.take(200))
    }

    fun updateDownloadByManagerId(
        ctx: Context,
        managerId: Long,
        status: String,
        sizeBytes: Long = -1L,
        filePath: String? = null,
        mimeType: String? = null
    ) {
        val list = loadDownloads(ctx)
        val idx = list.indexOfFirst { it.downloadManagerId == managerId && managerId > 0L }
        if (idx >= 0) {
            val cur = list[idx]
            list[idx] = cur.copy(
                status = status,
                sizeBytes = if (sizeBytes > 0L) sizeBytes else cur.sizeBytes,
                filePath = if (!filePath.isNullOrBlank()) filePath else cur.filePath,
                mimeType = if (!mimeType.isNullOrBlank()) mimeType else cur.mimeType,
                updatedAtMs = System.currentTimeMillis()
            )
            saveDownloads(ctx, list)
        }
    }

    fun saveDownloads(ctx: Context, items: List<DownloadItem>) {
        val arr = JSONArray()
        items.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("fileName", d.fileName)
                put("url", d.url)
                put("filePath", d.filePath)
                put("sizeBytes", d.sizeBytes)
                put("status", d.status)
                put("createdAtMs", d.createdAtMs)
                put("downloadManagerId", d.downloadManagerId)
                put("mimeType", d.mimeType)
                put("downloadedBytes", d.downloadedBytes)
                put("partPath", d.partPath)
                put("speedBytesPerSec", d.speedBytesPerSec)
                put("etaSeconds", d.etaSeconds)
                put("etag", d.etag)
                put("lastModified", d.lastModified)
                put("supportsRange", d.supportsRange)
                put("errorMessage", d.errorMessage)
                put("updatedAtMs", d.updatedAtMs)
                put("publicUri", d.publicUri)
            })
        }
        p(ctx).edit().putString("downloads_json", arr.toString()).apply()
    }

    // ── Steroids Chat History ─────────────────────────────────────────────────────────────────
    fun loadAiChat(ctx: Context): MutableList<AiChatMessage> {
        val raw = p(ctx).getString("steroids_chat_json", null) ?: return mutableListOf()
        val out = mutableListOf<AiChatMessage>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    AiChatMessage(
                        id = o.optString("id"),
                        isUser = o.optBoolean("isUser", false),
                        text = o.optString("text"),
                        modelBadge = o.optString("modelBadge"),
                        attachedTabTitle = o.optString("attachedTabTitle"),
                        isError = o.optBoolean("isError", false),
                        timestampMs = o.optLong("timestampMs", 0L)
                    )
                )
            }
        }
        return out
    }

    fun saveAiChat(ctx: Context, messages: List<AiChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(60).forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("isUser", m.isUser)
                put("text", m.text)
                put("modelBadge", m.modelBadge)
                put("attachedTabTitle", m.attachedTabTitle)
                put("isError", m.isError)
                put("timestampMs", m.timestampMs)
            })
        }
        p(ctx).edit().putString("steroids_chat_json", arr.toString()).apply()
    }

    fun clearAiChat(ctx: Context) = p(ctx).edit().remove("steroids_chat_json").apply()

    // ── Steroids Multi-Session Chat History ───────────────────────────────────────────────────
    fun loadAiSessions(ctx: Context): MutableList<AiChatSession> {
        val raw = p(ctx).getString("steroids_sessions_json", null) ?: return mutableListOf()
        val out = mutableListOf<AiChatSession>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val msgsArr = o.optJSONArray("messages") ?: JSONArray()
                val msgs = mutableListOf<AiChatMessage>()
                for (j in 0 until msgsArr.length()) {
                    val m = msgsArr.optJSONObject(j) ?: continue
                    msgs.add(
                        AiChatMessage(
                            id = m.optString("id"),
                            isUser = m.optBoolean("isUser", false),
                            text = m.optString("text"),
                            modelBadge = m.optString("modelBadge"),
                            attachedTabTitle = m.optString("attachedTabTitle"),
                            isError = m.optBoolean("isError", false),
                            timestampMs = m.optLong("timestampMs", 0L)
                        )
                    )
                }
                if (msgs.isNotEmpty()) {
                    out.add(
                        AiChatSession(
                            id = o.optString("id"),
                            title = o.optString("title", "New chat"),
                            messages = msgs,
                            updatedAtMs = o.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }
        }
        return out
    }

    fun upsertAiSession(ctx: Context, session: AiChatSession) {
        if (session.messages.isEmpty()) return
        val list = loadAiSessions(ctx)
        list.removeAll { it.id == session.id }
        list.add(0, session)
        saveAiSessions(ctx, list.take(50))
    }

    fun deleteAiSession(ctx: Context, sessionId: String) {
        val list = loadAiSessions(ctx).filterNot { it.id == sessionId }
        saveAiSessions(ctx, list)
    }

    fun clearAiSessions(ctx: Context) {
        p(ctx).edit().remove("steroids_sessions_json").apply()
    }

    private fun saveAiSessions(ctx: Context, sessions: List<AiChatSession>) {
        val arr = JSONArray()
        sessions.forEach { s ->
            val msgsArr = JSONArray()
            s.messages.takeLast(60).forEach { m ->
                msgsArr.put(JSONObject().apply {
                    put("id", m.id)
                    put("isUser", m.isUser)
                    put("text", m.text)
                    put("modelBadge", m.modelBadge)
                    put("attachedTabTitle", m.attachedTabTitle)
                    put("isError", m.isError)
                    put("timestampMs", m.timestampMs)
                })
            }
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("updatedAtMs", s.updatedAtMs)
                put("messages", msgsArr)
            })
        }
        p(ctx).edit().putString("steroids_sessions_json", arr.toString()).apply()
    }
}

