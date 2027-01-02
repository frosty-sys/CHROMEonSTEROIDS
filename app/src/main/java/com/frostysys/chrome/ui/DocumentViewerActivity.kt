package com.frostysys.chrome.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.print.PrintManager
import android.provider.OpenableColumns
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.frostysys.R
import com.frostysys.chrome.doc.DocxCodec
import com.frostysys.chrome.doc.DocxSanitizer
import com.frostysys.chrome.doc.PdfTextParser
import com.frostysys.chrome.util.HardenedWebViewFactory
import com.frostysys.databinding.ActivityDocumentViewerBinding
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Built-in PDF and DOCX viewer & editor, also registered as Android system handler
 * for application/pdf and OOXML .docx intents.
 * Supports:
 *  - PDF: Native PdfRenderer viewer, zoom, dark invert, Mobile Reflow text view, Text Editor + Save valid PDF, Print, Share.
 *  - DOCX: Pure-Kotlin OOXML parser, Desktop Page Mode, Fluid Mobile Mode, Rich HTML Editor (B/I/U/H1/H2/List), Save valid .docx, Export PDF, Print, Share.
 */
class DocumentViewerActivity : AppCompatActivity() {

    private enum class DocKind { PDF, DOCX }
    private enum class ViewMode { VIEW, MOBILE, EDIT }

    private lateinit var b: ActivityDocumentViewerBinding
    private var docKind: DocKind = DocKind.PDF
    private var mode: ViewMode = ViewMode.VIEW
    private var darkMode: Boolean = false
    private var zoomPct: Int = 100
    private var localFile: File? = null
    private var docTitle: String = "Document"
    private var extractedPdfText: String = ""
    private var docxBodyHtml: String = "<p></p>"

    private var pdfRenderer: PdfRenderer? = null
    private var pdfDescriptor: ParcelFileDescriptor? = null
    private var currentPdfPage: Int = 0
    private var pdfPageCount: Int = 0
    private var pendingSaveContent: (() -> Unit)? = null

    private val saveDocLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri == null) return@registerForActivityResult
        performExportToUri(uri)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityDocumentViewerBinding.inflate(layoutInflater)
        setContentView(b.root)

        HardenedWebViewFactory.configure(
            webView = b.docWebView,
            ctx = this,
            isIncognito = true,
            allowJs = true,
            allowDomStorage = false,
            allowThirdPartyCookies = false
        )
        b.docWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return true
                return HardenedWebViewFactory.handleExternalScheme(this@DocumentViewerActivity, uri)
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val scheme = request?.url?.scheme?.lowercase(Locale.US).orEmpty()
                if (scheme == "data" || scheme == "about") return null
                // Block all external network/file/content requests inside the sandboxed doc viewer
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
        }

        wireToolbar()
        loadFromIntent(intent)
    }

    override fun onDestroy() {
        closePdfRenderer()
        runCatching { b.docWebView.destroy() }
        super.onDestroy()
    }

    private fun wireToolbar() {
        b.btnDocBack.setOnClickListener { finish() }
        b.btnDocMobileMode.setOnClickListener {
            setMode(if (mode == ViewMode.MOBILE) ViewMode.VIEW else ViewMode.MOBILE)
        }
        b.btnDocEdit.setOnClickListener {
            setMode(if (mode == ViewMode.EDIT) ViewMode.VIEW else ViewMode.EDIT)
        }
        b.chipDocModeView.setOnClickListener { setMode(ViewMode.VIEW) }
        b.chipDocModeMobile.setOnClickListener { setMode(ViewMode.MOBILE) }
        b.chipDocModeEdit.setOnClickListener { setMode(ViewMode.EDIT) }
        b.chipDocDark.setOnClickListener {
            darkMode = !darkMode
            b.chipDocDark.text = if (darkMode) "Light" else "Dark"
            renderCurrentMode()
        }
        b.chipDocZoomOut.setOnClickListener {
            zoomPct = (zoomPct - 15).coerceAtLeast(60)
            renderCurrentMode()
        }
        b.chipDocZoomIn.setOnClickListener {
            zoomPct = (zoomPct + 15).coerceAtMost(240)
            renderCurrentMode()
        }
        b.btnPdfPrev.setOnClickListener {
            if (currentPdfPage > 0) {
                currentPdfPage--
                renderPdfPages()
            }
        }
        b.btnPdfNext.setOnClickListener {
            if (currentPdfPage < pdfPageCount - 1) {
                currentPdfPage++
                renderPdfPages()
            }
        }

        // DOCX rich editor formatting controls
        b.fmtBold.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('bold')", null) }
        b.fmtItalic.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('italic')", null) }
        b.fmtUnderline.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('underline')", null) }
        b.fmtH1.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('formatBlock','H1')", null) }
        b.fmtH2.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('formatBlock','H2')", null) }
        b.fmtBullet.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('insertUnorderedList')", null) }
        b.fmtUndo.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('undo')", null) }
        b.fmtRedo.setOnClickListener { b.docWebView.evaluateJavascript("window.__fmt('redo')", null) }

        b.btnDocSave.setOnClickListener { promptSaveDocument() }
        b.btnDocMore.setOnClickListener { anchor ->
            val pm = PopupMenu(this, anchor)
            pm.menu.add(0, 1, 0, "Share file")
            pm.menu.add(0, 2, 1, "Print / Save as PDF")
            if (docKind == DocKind.DOCX) pm.menu.add(0, 3, 2, "Export text as PDF")
            pm.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> shareCurrentFile()
                    2 -> printCurrentDocument()
                    3 -> exportDocxAsPdf()
                }
                true
            }
            pm.show()
        }
    }

    private fun loadFromIntent(intent: Intent?) {
        val uri = intent?.data ?: intent?.getStringExtra(EXTRA_URL)?.let { Uri.parse(it) }
        if (uri == null) {
            Toast.makeText(this, "No document provided", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val explicitMime = intent?.type ?: intent?.getStringExtra(EXTRA_MIME).orEmpty()
        docTitle = resolveDisplayName(uri)
        b.tvDocTitle.text = docTitle
        docKind = detectKind(uri.toString(), docTitle, explicitMime)
        b.tvDocSubtitle.text = if (docKind == DocKind.PDF) "PDF Viewer & Editor" else "DOCX Viewer & Editor"

        showLoading(true, if (uri.scheme == "http" || uri.scheme == "https") "Downloading document…" else "Opening document…")
        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) { materializeUriToCache(uri, docTitle) }
            if (file == null || !file.isFile || file.length() == 0L) {
                showLoading(false)
                Toast.makeText(this@DocumentViewerActivity, "Could not open document.", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            localFile = file
            if (docKind == DocKind.PDF) {
                openPdfFile(file)
            } else {
                openDocxFile(file)
            }
            showLoading(false)
            renderCurrentMode()
        }
    }

    private suspend fun openPdfFile(file: File) = withContext(Dispatchers.IO) {
        closePdfRenderer()
        runCatching {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            pdfDescriptor = pfd
            pdfRenderer = renderer
            pdfPageCount = renderer.pageCount
            currentPdfPage = 0
        }
        extractedPdfText = PdfTextParser.extractText(file).ifBlank {
            "(No selectable text stream detected — scanned image PDF. You can type replacement notes or new text here and save as a PDF.)"
        }
    }

    private suspend fun openDocxFile(file: File) = withContext(Dispatchers.IO) {
        docxBodyHtml = DocxSanitizer.sanitizeBodyHtml(DocxCodec.docxToHtmlBody(file))
    }

    private fun setMode(next: ViewMode) {
        // Capture active edits before switching views
        if (mode == ViewMode.EDIT && docKind == DocKind.PDF) {
            extractedPdfText = b.etPdfEditor.text?.toString().orEmpty()
        } else if (mode == ViewMode.EDIT && docKind == DocKind.DOCX) {
            b.docWebView.evaluateJavascript("window.__getDocHtml()") { raw ->
                val unquoted = unquoteJsString(raw)
                if (unquoted.isNotBlank()) docxBodyHtml = unquoted
                mode = next
                renderCurrentMode()
            }
            return
        }
        mode = next
        renderCurrentMode()
    }

    private fun renderCurrentMode() {
        b.tvDocSubtitle.text = buildString {
            append(if (docKind == DocKind.PDF) "PDF" else "DOCX")
            append(" · ")
            append(
                when (mode) {
                    ViewMode.VIEW -> "Page view"
                    ViewMode.MOBILE -> "Mobile mode"
                    ViewMode.EDIT -> "Edit mode"
                }
            )
            append(" · ${zoomPct}%")
        }

        b.pdfScrollView.visibility = View.GONE
        b.pdfFooterBar.visibility = View.GONE
        b.docWebView.visibility = View.GONE
        b.etPdfEditor.visibility = View.GONE
        b.docxFormatBar.visibility = View.GONE

        if (docKind == DocKind.PDF) {
            when (mode) {
                ViewMode.VIEW -> {
                    b.pdfScrollView.visibility = View.VISIBLE
                    b.pdfFooterBar.visibility = if (pdfPageCount > 0) View.VISIBLE else View.GONE
                    renderPdfPages()
                }
                ViewMode.MOBILE -> {
                    b.docWebView.visibility = View.VISIBLE
                    val safeHtml = extractedPdfText
                        .split(Regex("\n{2,}"))
                        .joinToString("") { para ->
                            "<p>${para.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")}</p>"
                        }
                    val html = DocxSanitizer.injectCsp(
                        DocxCodec.buildPreviewHtml(safeHtml, mobileMode = true, darkMode = darkMode, editable = false, fontScalePct = zoomPct)
                    )
                    b.docWebView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                }
                ViewMode.EDIT -> {
                    b.etPdfEditor.visibility = View.VISIBLE
                    if (b.etPdfEditor.text.toString() != extractedPdfText) {
                        b.etPdfEditor.setText(extractedPdfText)
                    }
                    b.etPdfEditor.textSize = (15f * zoomPct / 100f).coerceIn(11f, 28f)
                }
            }
        } else {
            b.docWebView.visibility = View.VISIBLE
            val isMobile = mode == ViewMode.MOBILE || mode == ViewMode.EDIT
            val editable = mode == ViewMode.EDIT
            b.docxFormatBar.visibility = if (editable) View.VISIBLE else View.GONE
            val safeBody = DocxSanitizer.sanitizeBodyHtml(docxBodyHtml)
            val html = DocxSanitizer.injectCsp(
                DocxCodec.buildPreviewHtml(safeBody, mobileMode = isMobile, darkMode = darkMode, editable = editable, fontScalePct = zoomPct)
            )
            b.docWebView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        }
    }

    private fun renderPdfPages() {
        val renderer = pdfRenderer ?: return
        b.pdfPageContainer.removeAllViews()
        b.tvPdfPageIndicator.text = "${currentPdfPage + 1} / $pdfPageCount"
        b.btnPdfPrev.isEnabled = currentPdfPage > 0
        b.btnPdfNext.isEnabled = currentPdfPage < pdfPageCount - 1

        val screenW = (resources.displayMetrics.widthPixels - UiAnimUtil.dp(b.root, 24)).coerceAtLeast(320)
        val targetW = (screenW * zoomPct / 100f).toInt().coerceIn(320, 2400)

        runCatching {
            renderer.openPage(currentPdfPage).use { page ->
                val scale = targetW.toFloat() / page.width.coerceAtLeast(1)
                val targetH = (page.height * scale).toInt().coerceAtLeast(100)
                val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                val iv = ImageView(this).apply {
                    setImageBitmap(bmp)
                    adjustViewBounds = true
                    layoutParams = LinearLayout.LayoutParams(targetW, LinearLayout.LayoutParams.WRAP_CONTENT)
                    if (darkMode) {
                        val inv = floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f
                        )
                        colorFilter = ColorMatrixColorFilter(ColorMatrix(inv))
                    }
                }
                b.pdfPageContainer.addView(iv)
            }
        }
    }

    private fun promptSaveDocument() {
        val baseName = docTitle.substringBeforeLast('.').ifBlank { "document" }
        val suggested = if (docKind == DocKind.PDF) "${baseName}_edited.pdf" else "${baseName}_edited.docx"
        if (docKind == DocKind.PDF && mode == ViewMode.EDIT) {
            extractedPdfText = b.etPdfEditor.text?.toString().orEmpty()
        }
        if (docKind == DocKind.DOCX && mode == ViewMode.EDIT) {
            b.docWebView.evaluateJavascript("window.__getDocHtml()") { raw ->
                val html = unquoteJsString(raw)
                if (html.isNotBlank()) docxBodyHtml = html
                saveDocLauncher.launch(suggested)
            }
        } else {
            saveDocLauncher.launch(suggested)
        }
    }

    private fun performExportToUri(destUri: Uri) {
        lifecycleScope.launch {
            showLoading(true, "Saving document…")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val exportsDir = File(cacheDir, "exports").apply { mkdirs() }
                    val tempOut = File(exportsDir, "export_${System.currentTimeMillis()}.${if (docKind == DocKind.PDF) "pdf" else "docx"}")
                    val generated = if (docKind == DocKind.PDF) {
                        if (mode == ViewMode.EDIT) {
                            PdfTextParser.writeTextToPdf(extractedPdfText, tempOut, docTitle.substringBeforeLast('.'))
                        } else {
                            localFile?.copyTo(tempOut, overwrite = true)
                            tempOut.isFile
                        }
                    } else {
                        DocxCodec.writeHtmlToDocx(docxBodyHtml, tempOut)
                    }
                    if (!generated) return@runCatching false
                    contentResolver.openOutputStream(destUri)?.use { out ->
                        tempOut.inputStream().use { it.copyTo(out) }
                    } ?: return@runCatching false
                    localFile = tempOut
                    if (docKind == DocKind.PDF) openPdfFile(tempOut)
                    true
                }.getOrDefault(false)
            }
            showLoading(false)
            Toast.makeText(this@DocumentViewerActivity, if (ok) "Saved successfully!" else "Save failed.", Toast.LENGTH_SHORT).show()
            if (ok && mode != ViewMode.EDIT) renderCurrentMode()
        }
    }

    private fun exportDocxAsPdf() {
        b.docWebView.evaluateJavascript("window.__getDocText()") { raw ->
            val plain = unquoteJsString(raw).ifBlank { docTitle }
            lifecycleScope.launch {
                val exportsDir = File(cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportsDir, "${docTitle.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")}.pdf")
                val ok = withContext(Dispatchers.IO) { PdfTextParser.writeTextToPdf(plain, outFile, docTitle.substringBeforeLast('.')) }
                if (ok) {
                    val uri = FileProvider.getUriForFile(this@DocumentViewerActivity, "$packageName.fileprovider", outFile)
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }, "Share exported PDF"))
                }
            }
        }
    }

    private fun shareCurrentFile() {
        val f = localFile ?: return
        val mime = if (docKind == DocKind.PDF) "application/pdf" else DOCX_MIME
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Share $docTitle"))
    }

    private fun printCurrentDocument() {
        val pm = getSystemService(PRINT_SERVICE) as PrintManager
        val adapter = b.docWebView.createPrintDocumentAdapter(docTitle)
        pm.print(docTitle, adapter, null)
    }

    private fun materializeUriToCache(uri: Uri, name: String): File? {
        val ext = if (docKind == DocKind.PDF) "pdf" else "docx"
        val exportsDir = File(cacheDir, "exports").apply { mkdirs() }
        val out = File(exportsDir, "doc_${System.currentTimeMillis()}_${name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40)}.$ext")
        return if (uri.scheme == "http" || uri.scheme == "https") {
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            runCatching {
                client.newCall(Request.Builder().url(uri.toString()).build()).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    resp.body?.byteStream()?.use { input ->
                        FileOutputStream(out).use { input.copyTo(it) }
                    } ?: return null
                }
                out
            }.getOrNull()
        } else {
            runCatching {
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(out).use { input.copyTo(it) }
                } ?: return null
                out
            }.getOrNull()
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) return c.getString(0) ?: "document"
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "document" } ?: "document"
    }

    private fun detectKind(url: String, name: String, mime: String): DocKind {
        val lower = "${url.lowercase(Locale.US)} ${name.lowercase(Locale.US)} ${mime.lowercase(Locale.US)}"
        return if (lower.contains(".docx") || lower.contains("wordprocessingml")) DocKind.DOCX else DocKind.PDF
    }

    private fun unquoteJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching {
            org.json.JSONArray("[$raw]").getString(0)
        }.getOrDefault(raw.trim('"'))
    }

    private fun showLoading(show: Boolean, msg: String = "Opening document…") {
        b.docLoadingView.visibility = if (show) View.VISIBLE else View.GONE
        b.tvDocLoading.text = msg
    }

    private fun closePdfRenderer() {
        runCatching { pdfRenderer?.close() }
        runCatching { pdfDescriptor?.close() }
        pdfRenderer = null
        pdfDescriptor = null
    }

    companion object {
        const val EXTRA_URL = "extra_doc_url"
        const val EXTRA_MIME = "extra_doc_mime"
        const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

        fun isSupportedDocUrl(url: String, mime: String = ""): Boolean {
            val clean = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
            val m = mime.lowercase(Locale.US)
            return clean.endsWith(".pdf") || clean.endsWith(".docx") ||
                m == "application/pdf" || m == DOCX_MIME
        }
    }
}
