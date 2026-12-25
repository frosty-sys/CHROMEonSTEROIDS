package com.frostysys.chrome.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.AiChatMessage
import com.frostysys.chrome.model.BrowserTab
import com.frostysys.chrome.model.TabGroup
import com.frostysys.chrome.model.TabGroupColor
import com.frostysys.chrome.util.FaviconLoader

// ── Tab Grid Adapter ──────────────────────────────────────────────────────────────────────────
class TabGridAdapter(
    private val onSelect: (BrowserTab) -> Unit,
    private val onClose: (BrowserTab) -> Unit,
    private val onLongPress: (BrowserTab) -> Unit
) : RecyclerView.Adapter<TabGridAdapter.VH>() {

    private var items: List<BrowserTab> = emptyList()
    private var activeTabId: String? = null

    fun submit(list: List<BrowserTab>, selectedId: String?) {
        items = list
        activeTabId = selectedId
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.tabCardRoot)
        val favicon: ImageView = v.findViewById(R.id.ivTabFavicon)
        val title: TextView = v.findViewById(R.id.tvTabTitle)
        val close: ImageButton = v.findViewById(R.id.btnCloseTab)
        val thumb: ImageView = v.findViewById(R.id.ivTabThumbnail)
        val placeholder: TextView = v.findViewById(R.id.tvTabPreviewPlaceholder)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(LayoutInflater.from(parent.context).inflate(R.layout.item_tab_card, parent, false))
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val tab = items[pos]
        val ctx = h.itemView.context
        val isSelected = tab.id == activeTabId
        h.root.setBackgroundResource(if (isSelected) R.drawable.bg_tab_card_selected else R.drawable.bg_tab_card_normal)
        h.title.text = when {
            tab.isIncognito && tab.isNewTab -> "Incognito"
            tab.isNewTab -> "New tab"
            else -> tab.title.ifBlank { FaviconLoader.displayHost(tab.url) }
        }
        if (tab.isIncognito && tab.isNewTab) {
            h.favicon.setImageResource(R.drawable.ic_incognito)
        } else if (tab.isNewTab) {
            h.favicon.setImageResource(R.drawable.ic_google_g)
        } else {
            FaviconLoader.load(h.favicon, tab.url, tab.title)
        }

        val bmp = ChromeStore.loadTabThumbnail(ctx, tab.id)
        if (bmp != null) {
            h.thumb.setImageBitmap(bmp)
            h.thumb.visibility = View.VISIBLE
            h.placeholder.visibility = View.GONE
        } else {
            h.thumb.setImageDrawable(null)
            h.thumb.visibility = View.GONE
            h.placeholder.visibility = View.VISIBLE
            h.placeholder.text = when {
                tab.isIncognito && tab.isNewTab -> "You've gone\nIncognito"
                tab.isNewTab -> "New tab"
                else -> FaviconLoader.displayHost(tab.url)
            }
        }
        h.itemView.setOnClickListener { onSelect(tab) }
        h.itemView.setOnLongClickListener { onLongPress(tab); true }
        h.close.setOnClickListener { onClose(tab) }
    }
}

// ── Tab Groups List Adapter ───────────────────────────────────────────────────────────────────
class TabGroupAdapter(
    private val onOpenGroup: (TabGroup) -> Unit,
    private val onGroupMore: (TabGroup, View) -> Unit
) : RecyclerView.Adapter<TabGroupAdapter.VH>() {

    private var groups: List<TabGroup> = emptyList()
    private var allTabs: List<BrowserTab> = emptyList()

    fun submit(list: List<TabGroup>, tabs: List<BrowserTab>) {
        groups = list
        allTabs = tabs
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val g1: ImageView = v.findViewById(R.id.ivG1)
        val g2: ImageView = v.findViewById(R.id.ivG2)
        val g3: ImageView = v.findViewById(R.id.ivG3)
        val g4: ImageView = v.findViewById(R.id.ivG4)
        val dot: View = v.findViewById(R.id.vGroupColorDot)
        val title: TextView = v.findViewById(R.id.tvGroupTitle)
        val meta: TextView = v.findViewById(R.id.tvGroupMeta)
        val more: ImageButton = v.findViewById(R.id.btnGroupMore)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_tab_group, parent, false))

    override fun getItemCount(): Int = groups.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val group = groups[pos]
        val ctx = h.itemView.context
        val memberTabs = allTabs.filter { it.groupId == group.id }
        val colorInt = ContextCompat.getColor(ctx, TabGroupColor.fromId(group.colorId).colorRes)
        h.dot.backgroundTintList = ColorStateList.valueOf(colorInt)
        h.title.text = group.title.ifBlank { "${memberTabs.size} tab${if (memberTabs.size == 1) "" else "s"}" }
        h.meta.text = "${memberTabs.size} tab${if (memberTabs.size == 1) "" else "s"}"
        val slots = listOf(h.g1, h.g2, h.g3, h.g4)
        slots.forEachIndexed { idx, iv ->
            val t = memberTabs.getOrNull(idx)
            if (t == null) {
                iv.setImageDrawable(null)
            } else if (t.isNewTab) {
                iv.setImageResource(R.drawable.ic_google_g)
            } else {
                FaviconLoader.load(iv, t.url, t.title)
            }
        }
        h.itemView.setOnClickListener { onOpenGroup(group) }
        h.more.setOnClickListener { onGroupMore(group, it) }
    }
}

// ── Omnibox Suggestions Adapter ───────────────────────────────────────────────────────────────
data class OmniboxSuggestion(
    val title: String,
    val subtitle: String = "",
    val targetUrl: String,
    val isHistory: Boolean = false,
    val isUrl: Boolean = false
)

class OmniboxSuggestionAdapter(
    private val onPick: (OmniboxSuggestion) -> Unit,
    private val onInsert: (OmniboxSuggestion) -> Unit
) : RecyclerView.Adapter<OmniboxSuggestionAdapter.VH>() {

    private var items: List<OmniboxSuggestion> = emptyList()

    fun submit(list: List<OmniboxSuggestion>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.ivSugIcon)
        val title: TextView = v.findViewById(R.id.tvSugTitle)
        val sub: TextView = v.findViewById(R.id.tvSugSub)
        val insert: ImageButton = v.findViewById(R.id.btnSugInsert)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_omnibox_suggestion, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val s = items[pos]
        h.icon.setImageResource(
            when {
                s.isHistory -> R.drawable.ic_history
                s.isUrl -> R.drawable.ic_globe
                else -> R.drawable.ic_search
            }
        )
        h.title.text = s.title
        if (s.subtitle.isNotBlank()) {
            h.sub.text = s.subtitle
            h.sub.visibility = View.VISIBLE
        } else {
            h.sub.visibility = View.GONE
        }
        h.itemView.setOnClickListener { onPick(s) }
        h.insert.setOnClickListener { onInsert(s) }
    }
}

// ── Steroids AI Chat Messages Adapter ─────────────────────────────────────────────────────────
class AiMessageAdapter : RecyclerView.Adapter<AiMessageAdapter.VH>() {

    private var items: List<AiChatMessage> = emptyList()

    fun submit(list: List<AiChatMessage>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val userBubble: TextView = v.findViewById(R.id.tvUserBubble)
        val aiGroup: View = v.findViewById(R.id.aiReplyGroup)
        val badge: TextView = v.findViewById(R.id.tvAiModelBadge)
        val body: TextView = v.findViewById(R.id.tvAiBody)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_ai_message, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val m = items[pos]
        if (m.isUser) {
            h.userBubble.visibility = View.VISIBLE
            h.aiGroup.visibility = View.GONE
            h.userBubble.text = m.text
        } else {
            h.userBubble.visibility = View.GONE
            h.aiGroup.visibility = View.VISIBLE
            h.badge.text = m.modelBadge.ifBlank { "Steroids" }
            h.body.text = formatSimpleMarkdown(m.text)
            h.body.setTextColor(if (m.isError) Color.parseColor("#F28B82") else Color.parseColor("#E8EAED"))
        }
    }

    private fun formatSimpleMarkdown(raw: String): CharSequence {
        val ssb = android.text.SpannableStringBuilder()
        val boldPattern = Regex("\\*\\*(.+?)\\*\\*")
        var last = 0
        boldPattern.findAll(raw).forEach { match ->
            ssb.append(raw.substring(last, match.range.first))
            val start = ssb.length
            ssb.append(match.groupValues[1])
            ssb.setSpan(
                android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                start,
                ssb.length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            last = match.range.last + 1
        }
        if (last < raw.length) ssb.append(raw.substring(last))
        return ssb
    }
}
