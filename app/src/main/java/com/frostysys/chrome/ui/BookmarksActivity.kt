package com.frostysys.chrome.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.BookmarkItem

class BookmarksActivity : AppCompatActivity() {

    private val allItems = mutableListOf<BookmarkItem>()
    private lateinit var adapter: BrowserListRowAdapter
    private lateinit var etSearch: EditText
    private lateinit var emptyState: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_list_page)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.listPageRoot))

        findViewById<TextView>(R.id.tvListTitle).setText(R.string.bookmarks)
        findViewById<ImageView>(R.id.ivEmptyIcon).setImageResource(R.drawable.ic_star)
        findViewById<TextView>(R.id.tvEmptyText).text = "No bookmarks yet"

        val btnAdd = findViewById<ImageButton>(R.id.btnListAction)
        btnAdd.visibility = View.VISIBLE
        btnAdd.setOnClickListener { showAddOrEditDialog(null) }

        findViewById<ImageButton>(R.id.btnListBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { UiAnimUtil.finishWithSlide(this@BookmarksActivity) }
        })

        etSearch = findViewById(R.id.etListSearch)
        emptyState = findViewById(R.id.listEmptyState)

        adapter = BrowserListRowAdapter(
            onClick = { row ->
                setResult(Activity.RESULT_OK, Intent().putExtra(MainActivity.EXTRA_OPEN_URL, row.url))
                UiAnimUtil.finishWithSlide(this)
            },
            onDelete = { row ->
                allItems.removeAll { it.id == row.id }
                ChromeStore.saveBookmarks(this, allItems)
                renderList()
            },
            onLongClick = { row ->
                allItems.firstOrNull { it.id == row.id }?.let { showAddOrEditDialog(it) }
            }
        )

        val rv = findViewById<RecyclerView>(R.id.rvListItems)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { renderList() }
            override fun afterTextChanged(s: Editable?) {}
        })

        allItems.addAll(ChromeStore.loadBookmarks(this))
        renderList()
    }

    private fun renderList() {
        val q = etSearch.text.toString().trim().lowercase()
        val filtered = if (q.isEmpty()) allItems else allItems.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
        emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        adapter.submit(filtered.map { BrowserListRow(it.id, it.title, it.url, it.url) })
    }

    private fun showAddOrEditDialog(existing: BookmarkItem?) {
        val etTitle = SteroidsExpressiveDialog.makePillInput(this, "Name", existing?.title.orEmpty())
        val etUrl = SteroidsExpressiveDialog.makePillInput(
            this,
            "https://example.com",
            existing?.url.orEmpty(),
            android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(etTitle)
            addView(etUrl)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = if (existing == null) "Add bookmark" else "Edit bookmark",
            badge = "BOOKMARK",
            iconRes = R.drawable.ic_edit,
            customView = box,
            primaryLabel = "Save",
            onPrimary = {
                var url = etUrl.text.toString().trim()
                if (url.isBlank()) return@show
                if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) url = "https://$url"
                val title = etTitle.text.toString().trim().ifBlank { url }
                if (existing == null) {
                    allItems.add(0, BookmarkItem(title = title, url = url))
                } else {
                    val idx = allItems.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) allItems[idx] = existing.copy(title = title, url = url)
                }
                ChromeStore.saveBookmarks(this, allItems)
                renderList()
            },
            secondaryLabel = "Cancel"
        )
    }
}
