package com.frostysys.chrome.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.util.FaviconLoader

data class BrowserListRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val iconRes: Int? = null,
    val showDelete: Boolean = true
)

class BrowserListRowAdapter(
    private val onClick: (BrowserListRow) -> Unit,
    private val onDelete: (BrowserListRow) -> Unit,
    private val onLongClick: ((BrowserListRow) -> Unit)? = null
) : RecyclerView.Adapter<BrowserListRowAdapter.VH>() {

    private var items: List<BrowserListRow> = emptyList()

    fun submit(list: List<BrowserListRow>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.ivRowIcon)
        val title: TextView = v.findViewById(R.id.tvRowTitle)
        val sub: TextView = v.findViewById(R.id.tvRowSubtitle)
        val del: ImageButton = v.findViewById(R.id.btnRowDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_browser_list_row, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val row = items[pos]
        h.title.text = row.title
        h.sub.text = row.subtitle
        if (row.iconRes != null) {
            h.icon.setImageResource(row.iconRes)
        } else {
            FaviconLoader.load(h.icon, row.url, row.title)
        }
        h.del.visibility = if (row.showDelete) View.VISIBLE else View.GONE
        h.itemView.setOnClickListener { onClick(row) }
        h.itemView.setOnLongClickListener {
            onLongClick?.invoke(row)
            onLongClick != null
        }
        h.del.setOnClickListener { onDelete(row) }
    }
}
