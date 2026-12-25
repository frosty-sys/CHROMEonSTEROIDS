package com.frostysys.chrome.ui

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.DownloadItem
import java.io.File
import java.util.Locale

class DownloadsActivity : AppCompatActivity() {

    private val categories = listOf("All", "Videos", "Audio", "Images", "Pages", "Other")
    private var selectedCategory = "All"

    private val allItems = mutableListOf<DownloadItem>()
    private lateinit var adapter: BrowserListRowAdapter
    private lateinit var etSearch: EditText
    private lateinit var emptyState: View
    private lateinit var llChips: LinearLayout
    private lateinit var tvStorage: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_downloads)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.downloadsRoot))

        tvStorage = findViewById(R.id.tvDlStorageSummary)
        llChips = findViewById(R.id.llDlChips)
        etSearch = findViewById(R.id.etDlSearch)
        emptyState = findViewById(R.id.dlEmptyState)

        updateStorageHeader()

        findViewById<ImageButton>(R.id.btnDlBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        findViewById<ImageButton>(R.id.btnDlSettings).setOnClickListener {
            UiAnimUtil.startSlideActivity(
                this,
                Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SCREEN, SettingsActivity.SCREEN_DOWNLOADS)
            )
        }
        findViewById<ImageButton>(R.id.btnDlClear).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Clear download list?")
                .setMessage("This removes items from your download history without deleting files from storage.")
                .setPositiveButton("Clear") { _, _ ->
                    allItems.clear()
                    ChromeStore.saveDownloads(this, emptyList())
                    renderList()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { UiAnimUtil.finishWithSlide(this@DownloadsActivity) }
        })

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

        val rv = findViewById<RecyclerView>(R.id.rvDlItems)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { renderList() }
            override fun afterTextChanged(s: Editable?) {}
        })

        renderChips()
        allItems.addAll(ChromeStore.loadDownloads(this))
        renderList()
    }

    override fun onResume() {
        super.onResume()
        allItems.clear()
        allItems.addAll(ChromeStore.loadDownloads(this))
        renderList()
    }

    private fun updateStorageHeader() {
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val avail = stat.availableBlocksLong * stat.blockSizeLong
            val used = (total - avail).coerceAtLeast(0L)
            tvStorage.text = String.format(
                Locale.US,
                "Using %.2f GB of %.2f GB",
                used / 1_073_741_824.0,
                total / 1_073_741_824.0
            )
        }.onFailure {
            tvStorage.text = "Device Downloads storage"
        }
    }

    private fun renderChips() {
        llChips.removeAllViews()
        categories.forEach { cat ->
            val selected = cat == selectedCategory
            val chip = TextView(this).apply {
                text = if (selected) "✓ $cat" else cat
                textSize = 13.5f
                gravity = Gravity.CENTER
                minHeight = UiAnimUtil.dp(this, 36)
                setPadding(UiAnimUtil.dp(this, 16), 0, UiAnimUtil.dp(this, 16), 0)
                setBackgroundResource(R.drawable.bg_ntp_action_pill)
                backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(
                        this@DownloadsActivity,
                        if (selected) R.color.chrome_green_bg else R.color.chrome_surface_pill
                    )
                )
                setTextColor(
                    ContextCompat.getColor(
                        this@DownloadsActivity,
                        if (selected) R.color.chrome_green else R.color.chrome_text_primary
                    )
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    UiAnimUtil.dp(this, 38)
                ).apply {
                    marginEnd = UiAnimUtil.dp(this@DownloadsActivity, 8)
                }
                setOnClickListener {
                    selectedCategory = cat
                    renderChips()
                    renderList()
                }
            }
            llChips.addView(chip)
        }
    }

    private fun guessCategory(item: DownloadItem): String {
        val ext = item.fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = item.mimeType.lowercase(Locale.US)
        return when {
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi") -> "Videos"
            mime.startsWith("audio/") || ext in setOf("mp3", "wav", "m4a", "ogg", "flac", "aac") -> "Audio"
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "gif", "webp", "svg") -> "Images"
            mime.startsWith("text/html") || ext in setOf("html", "htm", "mht", "mhtml") -> "Pages"
            else -> "Other"
        }
    }

    private fun guessMime(item: DownloadItem): String {
        if (item.mimeType.isNotBlank()) return item.mimeType
        val ext = item.fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext == "apk") return "application/vnd.android.package-archive"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    private fun openDownload(item: DownloadItem) {
        val f = File(item.filePath)
        if (f.exists()) {
            runCatching {
                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, guessMime(item))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(Intent.createChooser(intent, "Open ${item.fileName}"))
            }.onFailure {
                Toast.makeText(this, "No app found to open ${item.fileName}", Toast.LENGTH_SHORT).show()
            }
        } else {
            setResult(Activity.RESULT_OK, Intent().putExtra(MainActivity.EXTRA_OPEN_URL, item.url))
            UiAnimUtil.finishWithSlide(this)
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes >= 1_048_576L -> String.format(Locale.US, "%.2f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format(Locale.US, "%d KB", bytes / 1024L)
        else -> "$bytes B"
    }

    private fun renderList() {
        val q = etSearch.text.toString().trim().lowercase(Locale.US)
        val filtered = allItems.filter { item ->
            val catOk = selectedCategory == "All" || guessCategory(item) == selectedCategory
            val qOk = q.isEmpty() || item.fileName.lowercase(Locale.US).contains(q) || item.url.lowercase(Locale.US).contains(q)
            catOk && qOk
        }
        emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        adapter.submit(filtered.map { item ->
            val sizeStr = formatSize(item.sizeBytes)
            val host = runCatching { android.net.Uri.parse(item.url).host.orEmpty() }.getOrDefault("")
            val subtitle = listOf(item.status, sizeStr, host).filter { it.isNotBlank() }.joinToString(" · ")
            val icon = when (guessCategory(item)) {
                "Images" -> R.drawable.ic_image
                "Pages" -> R.drawable.ic_globe
                else -> R.drawable.ic_download_done
            }
            BrowserListRow(item.id, item.fileName, subtitle, item.url, iconRes = icon)
        })
    }
}
