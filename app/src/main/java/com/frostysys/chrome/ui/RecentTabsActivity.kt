package com.frostysys.chrome.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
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

class RecentTabsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_list_page)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.listPageRoot))

        findViewById<TextView>(R.id.tvListTitle).setText(R.string.recent_tabs)
        findViewById<View>(R.id.listSearchContainer).visibility = View.GONE
        findViewById<ImageView>(R.id.ivEmptyIcon).setImageResource(R.drawable.ic_recent_tabs)
        findViewById<TextView>(R.id.tvEmptyText).text = "No recently closed tabs"

        val emptyState = findViewById<View>(R.id.listEmptyState)
        val closed = ChromeStore.loadClosedTabs(this)

        val adapter = BrowserListRowAdapter(
            onClick = { row ->
                setResult(Activity.RESULT_OK, Intent().putExtra(MainActivity.EXTRA_OPEN_URL, row.url))
                UiAnimUtil.finishWithSlide(this)
            },
            onDelete = {}
        )

        val btnClear = findViewById<ImageButton>(R.id.btnListClear)
        btnClear.visibility = View.VISIBLE
        btnClear.setOnClickListener {
            ChromeStore.clearClosedTabs(this)
            adapter.submit(emptyList())
            emptyState.visibility = View.VISIBLE
        }

        findViewById<ImageButton>(R.id.btnListBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { UiAnimUtil.finishWithSlide(this@RecentTabsActivity) }
        })

        val rv = findViewById<RecyclerView>(R.id.rvListItems)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        if (closed.isEmpty()) {
            emptyState.visibility = View.VISIBLE
        } else {
            emptyState.visibility = View.GONE
            adapter.submit(closed.mapIndexed { idx, c ->
                BrowserListRow("$idx-${c.url}", c.title, c.url, c.url, showDelete = false)
            })
        }
    }
}
