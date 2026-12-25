package com.frostysys.chrome.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.DownloadItem
import com.frostysys.chrome.util.FaviconLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class ViewSourceActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_HTML_FILE = "extra_html_file"
    }

    private var pageUrl: String = ""
    private var rawHtml: String = ""
    private var wrapLines: Boolean = false
    private var highlightJob: Job? = null

    private lateinit var tvCode: TextView
    private lateinit var tvStats: TextView
    private lateinit var pbLoading: ProgressBar
    private lateinit var hsv: HorizontalScrollView
    private lateinit var etSearch: EditText

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_view_source)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.viewSourceRoot))

        pageUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        val cachePath = intent.getStringExtra(EXTRA_HTML_FILE).orEmpty()

        findViewById<TextView>(R.id.tvSourceUrl).text = pageUrl
        tvCode = findViewById(R.id.tvSourceCode)
        tvStats = findViewById(R.id.tvSourceStats)
        pbLoading = findViewById(R.id.pbSourceLoading)
        hsv = findViewById(R.id.hsvSourceHorizontal)
        etSearch = findViewById(R.id.etSourceSearch)

        findViewById<ImageButton>(R.id.btnSourceBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { UiAnimUtil.finishWithSlide(this@ViewSourceActivity) }
        })

        findViewById<ImageButton>(R.id.btnSourceWrap).setOnClickListener {
            wrapLines = !wrapLines
            hsv.isFillViewport = wrapLines
            tvCode.maxWidth = if (wrapLines) resources.displayMetrics.widthPixels - UiAnimUtil.dp(this, 28) else Int.MAX_VALUE
            Toast.makeText(this, if (wrapLines) "Word wrap ON" else "Word wrap OFF", Toast.LENGTH_SHORT).show()
        }

        findViewById<ImageButton>(R.id.btnSourceCopy).setOnClickListener {
            if (rawHtml.isNotBlank()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("HTML Source", rawHtml.take(200_000)))
                Toast.makeText(this, "Source copied to clipboard", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Nothing to copy yet", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<ImageButton>(R.id.btnSourceDownload).setOnClickListener {
            saveSourceHtml()
        }

        findViewById<ImageButton>(R.id.btnSourceShare).setOnClickListener {
            if (rawHtml.isNotBlank()) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Source: $pageUrl")
                    putExtra(Intent.EXTRA_TEXT, rawHtml.take(100_000))
                }
                startActivity(Intent.createChooser(send, "Share HTML Source"))
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                renderSourceAsync(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Safely read cached HTML off the UI thread (eliminates TransactionTooLargeException crash!)
        if (cachePath.isNotBlank()) {
            pbLoading.visibility = View.VISIBLE
            tvCode.text = "Loading source…"
            lifecycleScope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val f = File(cachePath)
                        if (f.exists() && f.length() > 0L) f.readText(Charsets.UTF_8) else ""
                    }.getOrDefault("")
                }
                pbLoading.visibility = View.GONE
                if (loaded.isNotBlank()) {
                    rawHtml = loaded
                    renderSourceAsync("")
                } else if (pageUrl.startsWith("http://") || pageUrl.startsWith("https://")) {
                    fetchRawSource(pageUrl)
                } else {
                    tvCode.text = "No HTML source available for this page."
                }
            }
        } else if (pageUrl.startsWith("http://") || pageUrl.startsWith("https://")) {
            fetchRawSource(pageUrl)
        } else {
            tvCode.text = "No HTML source available for this page."
        }
    }

    private fun saveSourceHtml() {
        if (rawHtml.isBlank()) {
            Toast.makeText(this, "Source is not loaded yet", Toast.LENGTH_SHORT).show()
            return
        }
        val safeHost = FaviconLoader.displayHost(pageUrl).replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "page" }
        val fileName = "${safeHost}_source_${System.currentTimeMillis() / 1000}.html"
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = rawHtml.toByteArray(Charsets.UTF_8)
                    val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val cv = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                            put(MediaStore.Downloads.MIME_TYPE, "text/html")
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }
                        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                            ?: error("Could not create download entry")
                        contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        uri.toString()
                    } else {
                        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                            ?: filesDir
                        if (!dir.exists()) dir.mkdirs()
                        val out = File(dir, fileName)
                        FileOutputStream(out).use { it.write(bytes) }
                        out.absolutePath
                    }
                    ChromeStore.addDownload(
                        this@ViewSourceActivity,
                        DownloadItem(
                            fileName = fileName,
                            url = pageUrl,
                            filePath = path,
                            sizeBytes = bytes.size.toLong(),
                            status = "Completed",
                            mimeType = "text/html"
                        )
                    )
                    fileName
                }
            }
            saved.onSuccess {
                Toast.makeText(this@ViewSourceActivity, "Saved $it to Downloads", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(this@ViewSourceActivity, "Save failed: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchRawSource(url: String) {
        pbLoading.visibility = View.VISIBLE
        tvCode.text = "Fetching source from $url…"
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 Chrome/131.0").build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        resp.body?.string().orEmpty()
                    }
                }
            }
            pbLoading.visibility = View.GONE
            res.onSuccess { html ->
                rawHtml = html
                renderSourceAsync(etSearch.text.toString())
            }.onFailure { err ->
                tvCode.text = "Failed to load source:\n${err.message}"
            }
        }
    }

    private fun renderSourceAsync(query: String) {
        highlightJob?.cancel()
        highlightJob = lifecycleScope.launch {
            val pair = withContext(Dispatchers.Default) {
                val text = rawHtml.take(150_000)
                val lines = text.lines()
                val numWidth = lines.size.toString().length.coerceAtLeast(2)
                val ssb = SpannableStringBuilder()
                var matches = 0
                val q = query.trim()

                lines.forEachIndexed { idx, line ->
                    val prefix = "${(idx + 1).toString().padStart(numWidth, ' ')}  "
                    val pStart = ssb.length
                    ssb.append(prefix)
                    ssb.setSpan(ForegroundColorSpan(Color.parseColor("#FF6E7681")), pStart, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

                    val lStart = ssb.length
                    ssb.append(line)
                    if (line.trimStart().startsWith("<")) {
                        ssb.setSpan(ForegroundColorSpan(Color.parseColor("#FF7EE787")), lStart, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    if (q.isNotEmpty()) {
                        var from = 0
                        while (true) {
                            val found = line.indexOf(q, from, ignoreCase = true)
                            if (found < 0) break
                            matches++
                            ssb.setSpan(
                                BackgroundColorSpan(Color.parseColor("#FF9E6A03")),
                                lStart + found,
                                lStart + found + q.length,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                            )
                            ssb.setSpan(
                                ForegroundColorSpan(Color.WHITE),
                                lStart + found,
                                lStart + found + q.length,
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                            )
                            from = found + q.length
                        }
                    }
                    if (idx < lines.lastIndex) ssb.append('\n')
                }
                if (rawHtml.length > 150_000) ssb.append("\n\n… (truncated at 150 KB for smooth rendering; Download saves the full HTML)")
                val stats = if (q.isNotEmpty()) "$matches hits · ${lines.size} lines" else "${lines.size} lines · ${rawHtml.length / 1024} KB"
                ssb to stats
            }
            tvCode.text = pair.first
            tvStats.text = pair.second
        }
    }
}
