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
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.DownloadItem
import java.io.File

class DownloadsActivity : AppCompatActivity() {

    private val allItems = mutableListOf<DownloadItem>()
    private lateinit var adapter: BrowserListRowAdapter
    private lateinit var etSearch: EditText
    private lateinit var emptyState: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_list_page)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.listPageRoot))

        findViewById<TextView>(R.id.tvListTitle).setText(R.string.downloads)
        findViewById<ImageView>(R.id.ivEmptyIcon).setImageResource(R.drawable.ic_download_done)
        findViewById<TextView>(R.id.tvEmptyText).text = "Your downloaded files appear here"

        val btnClear = findViewById<ImageButton>(R.id.btnListClear)
        btnClear.visibility = View.VISIBLE
        btnClear.setOnClickListener {
            allItems.clear()
            ChromeStore.saveDownloads(this, emptyList())
            renderList()
        }

        findViewById<ImageButton>(R.id.btnListBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { UiAnimUtil.finishWithSlide(this@DownloadsActivity) }
        })

        etSearch = findViewById(R.id.etListSearch)
        emptyState = findViewById(R.id.listEmptyState)

        adapter = BrowserListRowAdapter(
            onClick = { row ->
                val item = allItems.firstOrNull { it.id == row.id } ?: return@BrowserListRowAdapter
                openDownload(item)
            },
            onDelete = { row ->
                allItems.removeAll { it.id == row.id }
                ChromeStore.saveDownloads(this, allItems)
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

        allItems.addAll(ChromeStore.loadDownloads(this))
        renderList()
    }

    private fun openDownload(item: DownloadItem) {
        val f = File(item.filePath)
        if (f.exists()) {
            runCatching {
                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
                startActivity(Intent(Intent.ACTION_VIEW).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }.onFailure {
                Toast.makeText(this, "Saved: ${item.fileName}", Toast.LENGTH_SHORT).show()
            }
        } else {
            setResult(Activity.RESULT_OK, Intent().putExtra(MainActivity.EXTRA_OPEN_URL, item.url))
            UiAnimUtil.finishWithSlide(this)
        }
    }

    private fun renderList() {
        val q = etSearch.text.toString().trim().lowercase()
        val filtered = if (q.isEmpty()) allItems else allItems.filter {
            it.fileName.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
        emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        adapter.submit(filtered.map {
            val sizeLabel = if (it.sizeBytes > 0L) " · ${it.sizeBytes / 1024} KB" else ""
            BrowserListRow(it.id, it.fileName, "${it.status}$sizeLabel", it.url, iconRes = R.drawable.ic_download_done)
        })
    }
}
