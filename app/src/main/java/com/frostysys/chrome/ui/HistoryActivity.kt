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
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.HistoryItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryActivity : AppCompatActivity() {

    private val allItems = mutableListOf<HistoryItem>()
    private lateinit var adapter: BrowserListRowAdapter
    private lateinit var etSearch: EditText
    private lateinit var emptyState: View
    private val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_list_page)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.listPageRoot))

        findViewById<TextView>(R.id.tvListTitle).setText(R.string.history)
        findViewById<ImageView>(R.id.ivEmptyIcon).setImageResource(R.drawable.ic_history)
        findViewById<TextView>(R.id.tvEmptyText).text = "Pages you visit appear here"

        val btnClear = findViewById<ImageButton>(R.id.btnListClear)
        btnClear.visibility = View.VISIBLE
        btnClear.setOnClickListener {
            UiAnimUtil.startSlideActivity(this, Intent(this, DeleteDataActivity::class.java))
        }

        findViewById<ImageButton>(R.id.btnListBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { UiAnimUtil.finishWithSlide(this@HistoryActivity) }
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
                ChromeStore.saveHistory(this, allItems)
                renderList()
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
    }

    override fun onResume() {
        super.onResume()
        allItems.clear()
        allItems.addAll(ChromeStore.loadHistory(this))
        renderList()
    }

    private fun renderList() {
        val q = etSearch.text.toString().trim().lowercase()
        val filtered = if (q.isEmpty()) allItems else allItems.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
        emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        adapter.submit(filtered.map {
            val ts = if (it.visitedAtMs > 0L) " · ${fmt.format(Date(it.visitedAtMs))}" else ""
            BrowserListRow(it.id, it.title, "${it.url}$ts", it.url)
        })
    }
}
