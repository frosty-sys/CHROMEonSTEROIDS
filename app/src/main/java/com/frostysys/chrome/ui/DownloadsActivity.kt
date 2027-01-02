package com.frostysys.chrome.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.R
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.download.DownloadEngine
import com.frostysys.chrome.model.DownloadItem
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DownloadsActivity : AppCompatActivity() {

    private sealed class ListEntry {
        data class Header(val title: String) : ListEntry()
        data class Row(val item: DownloadItem) : ListEntry()
    }

    private val categories = listOf("All", "Videos", "Audio", "Images", "Pages", "Other")
    private var selectedCategory = "All"

    private val allItems = mutableListOf<DownloadItem>()
    private val selectedIds = linkedSetOf<String>()
    private var isSelectMode = false
    private var pendingResumeId: String? = null

    private lateinit var toolbarNormal: View
    private lateinit var toolbarSelect: View
    private lateinit var tvSelectedCount: TextView
    private lateinit var tvStorage: TextView
    private lateinit var llSearchBar: View
    private lateinit var etSearch: EditText
    private lateinit var llChips: LinearLayout
    private lateinit var emptyState: View
    private lateinit var rv: RecyclerView
    private lateinit var adapter: DownloadsAdapter

    private val writePermLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val id = pendingResumeId
        pendingResumeId = null
        if (ok && id != null) {
            DownloadEngine.resumeById(this, id)
        } else if (!ok) {
            Toast.makeText(this, "Storage permission needed to save to ${DownloadEngine.publicFolderDisplay()}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_downloads)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.downloadsRoot))

        DownloadEngine.ensureInitialized(this)

        toolbarNormal = findViewById(R.id.llDlToolbarNormal)
        toolbarSelect = findViewById(R.id.llDlToolbarSelect)
        tvSelectedCount = findViewById(R.id.tvDlSelectedCount)
        tvStorage = findViewById(R.id.tvDlStorageSummary)
        llSearchBar = findViewById(R.id.llDlSearchBar)
        etSearch = findViewById(R.id.etDlSearch)
        llChips = findViewById(R.id.llDlChips)
        emptyState = findViewById(R.id.dlEmptyState)
        rv = findViewById(R.id.rvDlItems)

        updateStorageHeader()

        findViewById<ImageButton>(R.id.btnDlBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        findViewById<ImageButton>(R.id.btnDlSettings).setOnClickListener {
            UiAnimUtil.startSlideActivity(
                this,
                Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SCREEN, SettingsActivity.SCREEN_DOWNLOADS)
            )
        }
        findViewById<ImageButton>(R.id.btnDlSearchToggle).setOnClickListener {
            val showing = llSearchBar.visibility == View.VISIBLE
            llSearchBar.visibility = if (showing) View.GONE else View.VISIBLE
            if (showing) etSearch.setText("") else etSearch.requestFocus()
        }
        findViewById<ImageButton>(R.id.btnDlSearchClear).setOnClickListener {
            etSearch.setText("")
            llSearchBar.visibility = View.GONE
        }
        findViewById<ImageButton>(R.id.btnDlClear).setOnClickListener {
            SteroidsExpressiveDialog.showConfirm(
                context = this,
                title = "Clear download list?",
                message = "This removes items from your download history without deleting completed files from ${DownloadEngine.publicFolderDisplay()}.",
                badge = "DOWNLOADS",
                iconRes = R.drawable.ic_delete,
                positiveLabel = "Clear",
                negativeLabel = "Cancel",
                destructive = true
            ) { ok ->
                if (ok) {
                    allItems.filter { it.isActive }.forEach { DownloadEngine.pause(this, it.id) }
                    allItems.clear()
                    ChromeStore.saveDownloads(this, emptyList())
                    renderList()
                }
            }
        }

        findViewById<ImageButton>(R.id.btnDlSelectClose).setOnClickListener { exitSelectionMode() }
        findViewById<ImageButton>(R.id.btnDlSelectShare).setOnClickListener { shareSelectedItems() }
        findViewById<ImageButton>(R.id.btnDlSelectDelete).setOnClickListener { confirmDeleteSelected() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isSelectMode) {
                    exitSelectionMode()
                } else {
                    UiAnimUtil.finishWithSlide(this@DownloadsActivity)
                }
            }
        })

        adapter = DownloadsAdapter()
        rv.layoutManager = LinearLayoutManager(this)
        rv.itemAnimator = null
        rv.adapter = adapter

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { renderList() }
            override fun afterTextChanged(s: Editable?) {}
        })

        renderChips()
        reloadItems()

        lifecycleScope.launch {
            DownloadEngine.changes.collectLatest {
                reloadItems()
                updateStorageHeader()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reloadItems()
        updateStorageHeader()
    }

    private fun reloadItems() {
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
                "Using %.2f GB of %.2f GB • %s",
                used / 1_073_741_824.0,
                total / 1_073_741_824.0,
                DownloadEngine.publicFolderDisplay()
            )
        }.onFailure {
            tvStorage.text = DownloadEngine.publicFolderDisplay()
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

    private fun dateHeaderFor(item: DownloadItem): String {
        val now = System.currentTimeMillis()
        val ts = if (item.updatedAtMs > 0L) item.updatedAtMs else item.createdAtMs
        if (item.isActive || item.isResumable || (now - ts) < 5 * 60_000L) {
            return "Just now"
        }
        val calNow = Calendar.getInstance()
        val calItem = Calendar.getInstance().apply { timeInMillis = ts }
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val dateStr = fmt.format(Date(ts))
        return when {
            calNow.get(Calendar.YEAR) == calItem.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) == calItem.get(Calendar.DAY_OF_YEAR) -> "Today - $dateStr"
            calNow.get(Calendar.YEAR) == calItem.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) - calItem.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday - $dateStr"
            else -> dateStr
        }
    }

    private fun renderList() {
        val q = etSearch.text.toString().trim().lowercase(Locale.US)
        val filtered = allItems.filter { item ->
            val catOk = selectedCategory == "All" || guessCategory(item) == selectedCategory
            val qOk = q.isEmpty() || item.fileName.lowercase(Locale.US).contains(q) || item.url.lowercase(Locale.US).contains(q)
            catOk && qOk
        }.sortedWith(
            compareByDescending<DownloadItem> { it.isActive || it.isResumable }
                .thenByDescending { if (it.updatedAtMs > 0L) it.updatedAtMs else it.createdAtMs }
        )

        val entries = mutableListOf<ListEntry>()
        var lastHeader: String? = null
        filtered.forEach { item ->
            val h = dateHeaderFor(item)
            if (h != lastHeader) {
                entries.add(ListEntry.Header(h))
                lastHeader = h
            }
            entries.add(ListEntry.Row(item))
        }

        emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        adapter.submit(entries)
    }

    private fun toggleSelection(itemId: String) {
        if (!selectedIds.add(itemId)) selectedIds.remove(itemId)
        if (selectedIds.isEmpty()) {
            exitSelectionMode()
        } else {
            isSelectMode = true
            toolbarNormal.visibility = View.GONE
            toolbarSelect.visibility = View.VISIBLE
            tvSelectedCount.text = "${selectedIds.size} selected"
            adapter.notifyDataSetChanged()
        }
    }

    private fun exitSelectionMode() {
        isSelectMode = false
        selectedIds.clear()
        toolbarSelect.visibility = View.GONE
        toolbarNormal.visibility = View.VISIBLE
        adapter.notifyDataSetChanged()
    }

    private fun resolveShareUri(item: DownloadItem): Uri? {
        if (item.publicUri.startsWith("content://")) return Uri.parse(item.publicUri)
        if (item.filePath.startsWith("content://")) return Uri.parse(item.filePath)
        if (item.filePath.isNotBlank()) {
            val f = File(item.filePath)
            if (f.exists()) {
                return runCatching { FileProvider.getUriForFile(this, "$packageName.fileprovider", f) }.getOrNull()
            }
        }
        return null
    }

    private fun openDownload(item: DownloadItem) {
        if (item.isActive) {
            DownloadEngine.pause(this, item.id)
            return
        }
        if (item.isResumable) {
            triggerResume(item)
            return
        }
        val uri = resolveShareUri(item)
        if (uri != null) {
            runCatching {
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

    private fun triggerResume(item: DownloadItem) {
        if (DownloadEngine.needsLegacyWritePermission() && !DownloadEngine.hasWritePermission(this)) {
            pendingResumeId = item.id
            writePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        DownloadEngine.resumeById(this, item.id)
    }

    private fun showNewLinkDialog(item: DownloadItem) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = UiAnimUtil.dp(this, 20)
            setPadding(pad, UiAnimUtil.dp(this, 10), pad, 0)
        }
        val savedAmt = DownloadEngine.formatSize(item.downloadedBytes)
        container.addView(TextView(this).apply {
            text = "Saved $savedAmt of ${item.fileName}. You can paste a fresh link below, OR simply go back to the browser and tap the download link for the same file again — Chrome on Steroids will automatically resume right where it stopped."
            textSize = 13.5f
            setTextColor(ContextCompat.getColor(this@DownloadsActivity, R.color.chrome_text_secondary))
        })
        val etUrl = SteroidsExpressiveDialog.makePillInput(
            this,
            "https://example.com/file",
            item.url,
            android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        )
        container.addView(etUrl)

        SteroidsExpressiveDialog.show(
            context = this,
            title = "Continue from new link",
            badge = "RESUME",
            iconRes = R.drawable.ic_download,
            customView = container,
            primaryLabel = "Continue",
            onPrimary = {
                val url = etUrl.text.toString().trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    if (DownloadEngine.needsLegacyWritePermission() && !DownloadEngine.hasWritePermission(this)) {
                        pendingResumeId = item.id
                        writePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        DownloadEngine.resumeById(this, item.id, overrideUrl = url)
                    }
                } else {
                    Toast.makeText(this, "Enter a valid http/https link", Toast.LENGTH_SHORT).show()
                }
            },
            secondaryLabel = "Open browser",
            onSecondary = { UiAnimUtil.finishWithSlide(this) },
            tertiaryLabel = "Cancel"
        )
    }

    private fun shareSingle(item: DownloadItem) {
        val uri = resolveShareUri(item)
        if (uri == null) {
            Toast.makeText(this, "File not ready to share yet", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = guessMime(item)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share ${item.fileName}"))
        }
    }

    private fun shareSelectedItems() {
        val uris = ArrayList<Uri>()
        allItems.filter { it.id in selectedIds }.forEach { item ->
            resolveShareUri(item)?.let { uris.add(it) }
        }
        if (uris.isEmpty()) {
            Toast.makeText(this, "No completed files selected", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0]) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(intent, "Share ${uris.size} file(s)")) }
        exitSelectionMode()
    }

    private fun showRenameDialog(item: DownloadItem) {
        SteroidsExpressiveDialog.showInput(
            context = this,
            title = "Rename file",
            badge = "DOWNLOAD",
            iconRes = R.drawable.ic_edit,
            hint = "File name",
            initialValue = item.fileName,
            positiveLabel = "Save",
            negativeLabel = "Cancel"
        ) { raw ->
            val name = raw?.trim().orEmpty()
            if (name.isNotBlank()) {
                val ok = DownloadEngine.renameItem(this, item.id, name)
                if (!ok) Toast.makeText(this, "Could not rename file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun confirmDeleteSingle(item: DownloadItem) {
        val cb = CheckBox(this).apply {
            text = "Also delete file from storage"
            isChecked = true
            setTextColor(androidx.core.content.ContextCompat.getColor(this@DownloadsActivity, R.color.chrome_text_primary))
            buttonTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(this@DownloadsActivity, R.color.chrome_accent)
            )
            minimumHeight = UiAnimUtil.dp(this, 48)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "Delete ${item.fileName}?",
            badge = "DELETE",
            iconRes = R.drawable.ic_delete,
            tone = SteroidsExpressiveDialog.Tone.ERROR,
            customView = cb,
            primaryLabel = "Delete",
            primaryDestructive = true,
            onPrimary = { DownloadEngine.deleteItem(this, item.id, cb.isChecked) },
            secondaryLabel = "Cancel"
        )
    }

    private fun confirmDeleteSelected() {
        val ids = selectedIds.toList()
        if (ids.isEmpty()) return
        val cb = CheckBox(this).apply {
            text = "Also delete files from storage"
            isChecked = true
            setTextColor(androidx.core.content.ContextCompat.getColor(this@DownloadsActivity, R.color.chrome_text_primary))
            buttonTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(this@DownloadsActivity, R.color.chrome_accent)
            )
            minimumHeight = UiAnimUtil.dp(this, 48)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "Delete ${ids.size} item(s)?",
            badge = "DELETE",
            iconRes = R.drawable.ic_delete,
            tone = SteroidsExpressiveDialog.Tone.ERROR,
            customView = cb,
            primaryLabel = "Delete",
            primaryDestructive = true,
            onPrimary = {
                ids.forEach { DownloadEngine.deleteItem(this, it, cb.isChecked) }
                exitSelectionMode()
            },
            secondaryLabel = "Cancel"
        )
    }

    private fun showItemOverflowMenu(anchor: View, item: DownloadItem) {
        val pm = PopupMenu(this, anchor)
        if (item.isResumable) {
            pm.menu.add(0, 1, 0, "Continue")
            pm.menu.add(0, 2, 1, "Continue from new link")
        }
        pm.menu.add(0, 3, 2, "Share")
        pm.menu.add(0, 4, 3, "Rename")
        pm.menu.add(0, 5, 4, "Delete")
        pm.setOnMenuItemClickListener { mi ->
            when (mi.itemId) {
                1 -> triggerResume(item)
                2 -> showNewLinkDialog(item)
                3 -> shareSingle(item)
                4 -> showRenameDialog(item)
                5 -> confirmDeleteSingle(item)
            }
            true
        }
        pm.show()
    }

    private inner class DownloadsAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private val rows = mutableListOf<ListEntry>()

        fun submit(newRows: List<ListEntry>) {
            rows.clear()
            rows.addAll(newRows)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = when (rows[position]) {
            is ListEntry.Header -> 0
            is ListEntry.Row -> 1
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 0) {
                HeaderVH(inf.inflate(R.layout.item_download_header, parent, false))
            } else {
                RowVH(inf.inflate(R.layout.item_download_row, parent, false))
            }
        }

        override fun getItemCount(): Int = rows.size

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val entry = rows[position]) {
                is ListEntry.Header -> (holder as HeaderVH).tv.text = entry.title
                is ListEntry.Row -> (holder as RowVH).bind(entry.item)
            }
        }
    }

    private class HeaderVH(v: View) : RecyclerView.ViewHolder(v) {
        val tv: TextView = v.findViewById(R.id.tvDlDateHeader)
    }

    private inner class RowVH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.dlRowRoot)
        val flLeading: FrameLayout = v.findViewById(R.id.flDlLeading)
        val dpvRing: DownloadProgressView = v.findViewById(R.id.dpvDlRing)
        val ivRingAction: ImageView = v.findViewById(R.id.ivDlRingAction)
        val flIconCircle: View = v.findViewById(R.id.flDlIconCircle)
        val ivFileIcon: ImageView = v.findViewById(R.id.ivDlFileIcon)
        val flSelectedBadge: View = v.findViewById(R.id.flDlSelectedBadge)
        val tvTitle: TextView = v.findViewById(R.id.tvDlTitle)
        val tvSubtitle: TextView = v.findViewById(R.id.tvDlSubtitle)
        val tvMessage: TextView = v.findViewById(R.id.tvDlMessage)
        val llActions: View = v.findViewById(R.id.llDlActionPills)
        val btnContinue: TextView = v.findViewById(R.id.btnDlContinue)
        val btnNewLink: TextView = v.findViewById(R.id.btnDlNewLink)
        val btnCancel: ImageButton = v.findViewById(R.id.btnDlCancel)
        val btnMore: ImageButton = v.findViewById(R.id.btnDlMore)

        fun bind(item: DownloadItem) {
            val selected = item.id in selectedIds
            tvTitle.text = item.fileName

            val activeOrResumable = item.isActive || item.isResumable
            if (selected) {
                dpvRing.visibility = View.GONE
                ivRingAction.visibility = View.GONE
                flIconCircle.visibility = View.GONE
                flSelectedBadge.visibility = View.VISIBLE
            } else if (activeOrResumable) {
                flIconCircle.visibility = View.GONE
                flSelectedBadge.visibility = View.GONE
                dpvRing.visibility = View.VISIBLE
                ivRingAction.visibility = View.VISIBLE
                dpvRing.isPausedState = !item.isActive
                if (item.sizeBytes > 0L) {
                    dpvRing.indeterminate = false
                    dpvRing.progress = item.downloadedBytes.toFloat() / item.sizeBytes.toFloat()
                } else {
                    dpvRing.indeterminate = item.isActive
                    dpvRing.progress = 0f
                }
                ivRingAction.setImageResource(if (item.isActive) R.drawable.ic_pause else R.drawable.ic_play_arrow)
                ivRingAction.imageTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(
                        this@DownloadsActivity,
                        if (item.isActive) R.color.chrome_green else R.color.chrome_text_primary
                    )
                )
            } else {
                dpvRing.visibility = View.GONE
                ivRingAction.visibility = View.GONE
                flSelectedBadge.visibility = View.GONE
                flIconCircle.visibility = View.VISIBLE
                val iconRes = when (guessCategory(item)) {
                    "Images" -> R.drawable.ic_image
                    "Pages" -> R.drawable.ic_globe
                    else -> R.drawable.ic_download_done
                }
                ivFileIcon.setImageResource(iconRes)
            }

            if (activeOrResumable) {
                tvSubtitle.text = DownloadEngine.buildActiveSubtitle(item)
                val showMsg = !item.isActive && item.errorMessage.isNotBlank()
                tvMessage.visibility = if (showMsg) View.VISIBLE else View.GONE
                tvMessage.text = item.errorMessage
                llActions.visibility = if (item.isResumable) View.VISIBLE else View.GONE
                btnNewLink.visibility = if (
                    item.status == DownloadItem.STATUS_OFFLINE ||
                    item.status == DownloadItem.STATUS_LINK_EXPIRED ||
                    item.status == DownloadItem.STATUS_FAILED
                ) View.VISIBLE else View.GONE

                btnCancel.visibility = View.VISIBLE
                btnMore.visibility = if (item.isResumable) View.VISIBLE else View.GONE
            } else {
                val host = runCatching { Uri.parse(item.url).host.orEmpty() }.getOrDefault("")
                val sizeStr = DownloadEngine.formatSize(item.sizeBytes)
                val statusPrefix = if (item.status == DownloadItem.STATUS_COMPLETED) "" else "${item.status} • "
                tvSubtitle.text = statusPrefix + listOf(sizeStr, host).filter { it.isNotBlank() }.joinToString(" • ")
                tvMessage.visibility = View.GONE
                llActions.visibility = View.GONE
                btnCancel.visibility = View.GONE
                btnMore.visibility = View.VISIBLE
            }

            flLeading.setOnClickListener {
                if (isSelectMode) {
                    toggleSelection(item.id)
                } else if (item.isActive) {
                    DownloadEngine.pause(this@DownloadsActivity, item.id)
                } else if (item.isResumable) {
                    triggerResume(item)
                } else {
                    openDownload(item)
                }
            }

            btnContinue.setOnClickListener { triggerResume(item) }
            btnNewLink.setOnClickListener { showNewLinkDialog(item) }
            btnCancel.setOnClickListener {
                SteroidsExpressiveDialog.showConfirm(
                    context = this@DownloadsActivity,
                    title = "Cancel ${item.fileName}?",
                    message = "This will stop the download and remove its saved partial file.",
                    badge = "CANCEL",
                    iconRes = R.drawable.ic_delete,
                    positiveLabel = "Cancel download",
                    negativeLabel = "Keep",
                    destructive = true
                ) { ok ->
                    if (ok) DownloadEngine.cancel(this@DownloadsActivity, item.id, removeFromList = true)
                }
            }
            btnMore.setOnClickListener { v -> showItemOverflowMenu(v, item) }

            root.setOnClickListener {
                if (isSelectMode) {
                    toggleSelection(item.id)
                } else {
                    openDownload(item)
                }
            }
            root.setOnLongClickListener {
                toggleSelection(item.id)
                true
            }
        }
    }
}
