package com.frostysys.chrome.ui

import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.google.android.material.button.MaterialButton

class DeleteDataActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_delete_data)
        UiAnimUtil.applySystemBarInsets(findViewById(android.R.id.content))

        findViewById<ImageButton>(R.id.btnDeleteBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { UiAnimUtil.finishWithSlide(this@DeleteDataActivity) }
        })

        val spRange = findViewById<Spinner>(R.id.spTimeRange)
        val ranges = listOf("Last 15 minutes", "Last hour", "Last 24 hours", "Last 7 days", "Last 4 weeks", "All time")
        spRange.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, ranges)
        spRange.setSelection(5)

        val cbHistory = findViewById<CheckBox>(R.id.cbDelHistory)
        val cbCookies = findViewById<CheckBox>(R.id.cbDelCookies)
        val cbCache = findViewById<CheckBox>(R.id.cbDelCache)
        val cbAiChat = findViewById<CheckBox>(R.id.cbDelAiChat)
        val cbSite = findViewById<CheckBox>(R.id.cbDelSiteSettings)

        val histCount = ChromeStore.loadHistory(this).size
        val chatCount = ChromeStore.loadAiChat(this).size
        findViewById<TextView>(R.id.tvDelSummary).text =
            "Currently stored: $histCount history items, $chatCount Steroids AI messages."

        findViewById<MaterialButton>(R.id.btnConfirmDeleteData).setOnClickListener {
            val now = System.currentTimeMillis()
            val sinceMs = when (spRange.selectedItemPosition) {
                0 -> now - 15 * 60_000L
                1 -> now - 60 * 60_000L
                2 -> now - 24 * 60 * 60_000L
                3 -> now - 7L * 24 * 60 * 60_000L
                4 -> now - 28L * 24 * 60 * 60_000L
                else -> 0L
            }
            if (cbHistory.isChecked) ChromeStore.clearHistorySince(this, sinceMs)
            if (cbCookies.isChecked) {
                runCatching {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                }
            }
            if (cbCache.isChecked) {
                runCatching {
                    WebView(this).apply { clearCache(true); destroy() }
                }
            }
            if (cbAiChat.isChecked) ChromeStore.clearAiChat(this)
            if (cbSite.isChecked) {
                runCatching { WebStorage.getInstance().deleteAllData() }
            }
            Toast.makeText(this, "Selected browsing data deleted", Toast.LENGTH_SHORT).show()
            UiAnimUtil.finishWithSlide(this)
        }
    }
}
