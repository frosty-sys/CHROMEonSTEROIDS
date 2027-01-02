package com.frostysys.chrome.ui

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.frostysys.R
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.engine.BrowserEngineManager
import com.frostysys.chrome.engine.NativeGeckoExtension
import com.frostysys.chrome.ext.ExtensionBackgroundHost
import com.frostysys.chrome.ext.ExtensionRuleEngine
import com.frostysys.chrome.ext.ExtensionStore
import com.frostysys.chrome.model.ChromeExtension
import com.frostysys.databinding.ActivityExtensionsBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.launch

class ExtensionsActivity : AppCompatActivity() {

    private lateinit var b: ActivityExtensionsBinding

    private fun useGecko(): Boolean = BrowserEngineManager.isUsingGecko(this)

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        if (useGecko()) {
            setStatus("Installing local .xpi natively in GeckoView…")
            BrowserEngineManager.installGeckoExtension(this, uri.toString()) { ok, msg ->
                setStatus(msg)
                Toast.makeText(this, msg, if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                renderList()
            }
            return@registerForActivityResult
        }
        setStatus("Unpacking local extension package…")
        lifecycleScope.launch {
            val res = ExtensionStore.installFromUri(this@ExtensionsActivity, uri)
            res.onSuccess { ext ->
                ExtensionRuleEngine.invalidate()
                ExtensionBackgroundHost.restartExtension(this@ExtensionsActivity, ext)
                setStatus("Installed ${ext.name} v${ext.version}")
                Toast.makeText(this@ExtensionsActivity, "Installed ${ext.name}", Toast.LENGTH_SHORT).show()
                renderList()
            }.onFailure { err ->
                setStatus("Install failed: ${err.message}")
                Toast.makeText(this@ExtensionsActivity, err.message ?: "Failed to install extension", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        b = ActivityExtensionsBinding.inflate(layoutInflater)
        setContentView(b.root)

        // Ensure header clears status bar/cutout and scroll area clears navigation bar
        UiAnimUtil.applySystemBarInsets(b.extHeader, top = true, bottom = false)
        UiAnimUtil.applySystemBarInsets(b.extScrollView, top = false, bottom = true)

        b.btnExtBack.setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        b.swExtensionsGlobal.isChecked = ChromePrefs.isExtensionsEnabled(this)
        b.swExtensionsGlobal.setOnCheckedChangeListener { _, checked ->
            ChromePrefs.setExtensionsEnabled(this, checked)
            ExtensionRuleEngine.invalidate()
            if (checked) {
                ExtensionBackgroundHost.ensureAllRunning(this)
            } else {
                ExtensionBackgroundHost.stopAll()
            }
            Toast.makeText(this, if (checked) "Extensions enabled" else "Extensions paused", Toast.LENGTH_SHORT).show()
        }

        val launchImport = {
            importLauncher.launch(
                arrayOf(
                    "application/x-chrome-extension",
                    "application/x-xpinstall",
                    "application/zip",
                    "application/octet-stream",
                    "*/*"
                )
            )
        }
        b.btnExtImportFile.setOnClickListener { launchImport() }
        b.btnImportLocalCrx.setOnClickListener { launchImport() }

        val openStoreUrl: (String) -> Unit = { storeUrl ->
            val intent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(storeUrl)
                putExtra(MainActivity.EXTRA_OPEN_STORE_URL, storeUrl)
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
        }
        if (useGecko()) {
            b.btnOpenFirefoxStore.text = "Store"
            b.btnOpenWebStore.text = "Chrome (exp)"
            b.btnOpenEdgeStore.text = "Edge (exp)"
            b.btnOpenOperaStore.text = "Opera (exp)"
        } else {
            b.btnOpenFirefoxStore.text = "Firefox (exp)"
            b.btnOpenWebStore.text = "Chrome (exp)"
            b.btnOpenEdgeStore.text = "Edge (exp)"
            b.btnOpenOperaStore.text = "Opera (exp)"
        }
        b.btnOpenWebStore.setOnClickListener { openStoreUrl(ExtensionStore.CWS_HOME_URL) }
        b.btnOpenFirefoxStore.setOnClickListener { openStoreUrl(ExtensionStore.AMO_HOME_URL) }
        b.btnOpenEdgeStore.setOnClickListener { openStoreUrl(ExtensionStore.EDGE_HOME_URL) }
        b.btnOpenOperaStore.setOnClickListener { openStoreUrl(ExtensionStore.OPERA_HOME_URL) }

        b.btnInstallByUrl.setOnClickListener {
            val raw = b.etStoreUrlOrId.text?.toString().orEmpty().trim()
            if (raw.isBlank()) {
                Toast.makeText(this, "Paste a Chrome, Firefox, Edge, or Opera store URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            installFromStore(raw)
        }

        intent.getStringExtra(EXTRA_INSTALL_ID)?.takeIf { it.isNotBlank() }?.let { id ->
            intent.removeExtra(EXTRA_INSTALL_ID)
            b.etStoreUrlOrId.setText(id)
            if (callingPackage == packageName) {
                installFromStore(id)
            } else {
                SteroidsExpressiveDialog.showConfirm(
                    context = this,
                    title = "Install extension?",
                    message = "An external app requested installing this extension.",
                    badge = "EXTENSION",
                    iconRes = R.drawable.ic_extension,
                    metaPrimary = id,
                    positiveLabel = "Install",
                    negativeLabel = "Cancel"
                ) { ok ->
                    if (ok) installFromStore(id)
                }
            }
        }

        renderList()
    }

    override fun onResume() {
        super.onResume()
        BrowserEngineManager.setCurrentActivity(this)
        BrowserEngineManager.setHostHandlers(
            onAmoInstallRequest = null,
            onOpenNewTab = { url ->
                val intent = Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse(url)
                    putExtra(MainActivity.EXTRA_OPEN_STORE_URL, url)
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(intent)
            }
        )
        renderList()
    }

    private fun installFromStore(urlOrId: String) {
        if (useGecko() && (urlOrId.contains("addons.mozilla.org", true) || urlOrId.startsWith("amo:", true) || urlOrId.endsWith(".xpi", true))) {
            b.btnInstallByUrl.isEnabled = false
            setStatus("Resolving Firefox add-on package…")
            lifecycleScope.launch {
                val res = ExtensionStore.resolveAmoXpiUrl(urlOrId)
                res.onFailure { err ->
                    b.btnInstallByUrl.isEnabled = true
                    setStatus("Error: ${err.message}")
                    Toast.makeText(this@ExtensionsActivity, err.message ?: "Lookup failed", Toast.LENGTH_LONG).show()
                }.onSuccess { xpiUrl ->
                    BrowserEngineManager.installGeckoExtension(this@ExtensionsActivity, xpiUrl) { ok, msg ->
                        b.btnInstallByUrl.isEnabled = true
                        if (ok) b.etStoreUrlOrId.setText("")
                        setStatus(msg)
                        Toast.makeText(this@ExtensionsActivity, msg, if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                        renderList()
                    }
                }
            }
            return
        }
        b.btnInstallByUrl.isEnabled = false
        setStatus("Fetching extension package…")
        lifecycleScope.launch {
            val res = ExtensionStore.installFromAnyStore(this@ExtensionsActivity, urlOrId) { msg ->
                runOnUiThread { setStatus(msg) }
            }
            b.btnInstallByUrl.isEnabled = true
            res.onSuccess { ext ->
                ExtensionRuleEngine.invalidate()
                ExtensionBackgroundHost.restartExtension(this@ExtensionsActivity, ext)
                if (useGecko()) {
                    ExtensionStore.ensureGeckoIdInManifest(this@ExtensionsActivity, ext.id)
                    ExtensionStore.registerFallbackContentScriptsForGecko(this@ExtensionsActivity, ext)
                }
                b.etStoreUrlOrId.setText("")
                setStatus("Installed ${ext.name} v${ext.version} (${ExtensionStore.sourceLabel(ext.source)})")
                Toast.makeText(this@ExtensionsActivity, "Installed ${ext.name}!", Toast.LENGTH_SHORT).show()
                renderList()
            }.onFailure { err ->
                setStatus("Error: ${err.message}")
                Toast.makeText(this@ExtensionsActivity, err.message ?: "Download failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun updateExtensionFromStore(ext: ChromeExtension) {
        setStatus("Updating ${ext.name}…")
        lifecycleScope.launch {
            val res = ExtensionStore.updateExtension(this@ExtensionsActivity, ext) { msg ->
                runOnUiThread { setStatus(msg) }
            }
            res.onSuccess { updated ->
                ExtensionRuleEngine.invalidate()
                ExtensionBackgroundHost.restartExtension(this@ExtensionsActivity, updated)
                setStatus("Updated ${updated.name} to v${updated.version}")
                Toast.makeText(this@ExtensionsActivity, "Updated ${updated.name}!", Toast.LENGTH_SHORT).show()
                renderList()
            }.onFailure { err ->
                setStatus("Update failed: ${err.message}")
                Toast.makeText(this@ExtensionsActivity, err.message ?: "Update failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setStatus(msg: String) {
        b.tvExtStatus.text = msg
        b.tvExtStatus.visibility = View.VISIBLE
    }

    private fun renderList() {
        if (useGecko()) {
            b.tvInstalledHeader.text = "Native GeckoView add-ons…"
            b.llExtContainer.removeAllViews()
            BrowserEngineManager.listGeckoExtensions(this) { items ->
                b.tvInstalledHeader.text = "Native GeckoView add-ons (${items.size})"
                b.tvExtEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
                if (items.isEmpty()) {
                    b.tvExtEmpty.text = "No native GeckoView add-ons installed yet. Tap Store to add Firefox extensions & themes."
                }
                b.llExtContainer.removeAllViews()
                items.forEach { ext ->
                    b.llExtContainer.addView(buildNativeGeckoCard(ext))
                }
            }
            return
        }
        val items = ExtensionStore.list(this)
        b.tvInstalledHeader.text = "Installed extensions (${items.size})"
        b.tvExtEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        b.llExtContainer.removeAllViews()

        items.forEach { ext ->
            b.llExtContainer.addView(buildExtensionCard(ext))
        }
    }

    private fun buildNativeGeckoCard(ext: NativeGeckoExtension): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_chrome_card_24)
            val p = UiAnimUtil.dp(this, 16)
            setPadding(p, p, p, UiAnimUtil.dp(this, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiAnimUtil.dp(this@ExtensionsActivity, 12) }
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(this).apply {
            if (ext.icon != null) setImageBitmap(ext.icon) else setImageResource(R.drawable.ic_extension)
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 40), UiAnimUtil.dp(this, 40)).apply {
                marginEnd = UiAnimUtil.dp(this@ExtensionsActivity, 12)
            }
        }
        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        infoCol.addView(TextView(this).apply {
            text = ext.name
            textSize = 15.5f
            paint.isFakeBoldText = true
            setTextColor(getColor(R.color.chrome_text_primary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        infoCol.addView(TextView(this).apply {
            val type = if (ext.isTheme) "Theme" else "WebExtension"
            text = "v${ext.version} · $type · GeckoView native"
            textSize = 12f
            setTextColor(getColor(R.color.chrome_text_secondary))
        })
        val sw = MaterialSwitch(this).apply {
            isChecked = ext.enabled
            contentDescription = "Toggle ${ext.name}"
            setOnCheckedChangeListener { _, checked ->
                BrowserEngineManager.setGeckoExtensionEnabled(this@ExtensionsActivity, ext.id, checked) { ok, msg ->
                    if (!ok) {
                        Toast.makeText(this@ExtensionsActivity, msg, Toast.LENGTH_SHORT).show()
                        renderList()
                    }
                }
            }
        }
        topRow.addView(icon)
        topRow.addView(infoCol)
        topRow.addView(sw)
        card.addView(topRow)

        if (ext.description.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = ext.description
                textSize = 13f
                setTextColor(getColor(R.color.chrome_text_secondary))
                setPadding(0, UiAnimUtil.dp(this, 8), 0, 0)
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
        }

        val summary = buildList {
            if (ext.isTheme) add("Native theme")
            if (ext.hasPopup) add("Popup")
            if (ext.hasOptions) add("Options")
            if (ext.permissions.isNotEmpty()) add("${ext.permissions.size} perm(s)")
        }.joinToString(" · ")
        if (summary.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = summary
                textSize = 11.5f
                setTextColor(Color.parseColor("#8AB4F8"))
                setPadding(0, UiAnimUtil.dp(this, 6), 0, 0)
            })
        }

        card.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.chrome_divider))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiAnimUtil.dp(this@ExtensionsActivity, 1)
            ).apply { topMargin = UiAnimUtil.dp(this@ExtensionsActivity, 10) }
        })

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiAnimUtil.dp(this, 2), 0, 0)
        }
        val leftBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        if (ext.hasPopup) {
            leftBtns.addView(buildCompactActionButton("Open") {
                BrowserEngineManager.openGeckoExtensionPopup(this@ExtensionsActivity, ext.id) { ok, msg ->
                    if (!ok) Toast.makeText(this@ExtensionsActivity, msg, Toast.LENGTH_SHORT).show()
                }
            })
        }
        if (ext.hasOptions) {
            leftBtns.addView(buildCompactActionButton("Options") {
                BrowserEngineManager.openGeckoExtensionOptions(this@ExtensionsActivity, ext.id) { ok, msg ->
                    if (!ok) Toast.makeText(this@ExtensionsActivity, msg, Toast.LENGTH_SHORT).show()
                }
            })
        }
        leftBtns.addView(buildCompactActionButton("Details") {
            val msg = buildString {
                appendLine("ID: ${ext.id}")
                appendLine("Version: ${ext.version}")
                appendLine("Engine: GeckoView native")
                appendLine("Type: ${if (ext.isTheme) "Theme" else "WebExtension"}")
                if (ext.permissions.isNotEmpty()) {
                    appendLine()
                    appendLine("Permissions:")
                    ext.permissions.forEach { appendLine("• $it") }
                }
            }
            SteroidsExpressiveDialog.show(
                context = this@ExtensionsActivity,
                title = ext.name,
                message = msg.trim(),
                badge = "DETAILS",
                iconRes = R.drawable.ic_extension,
                primaryLabel = "OK"
            )
        })
        actionsRow.addView(leftBtns)
        actionsRow.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_delete)
            setColorFilter(Color.parseColor("#F28B82"))
            setBackgroundResource(resolveSelectableBg())
            contentDescription = "Remove ${ext.name}"
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48))
            setOnClickListener {
                SteroidsExpressiveDialog.showConfirm(
                    context = this@ExtensionsActivity,
                    title = "Remove ${ext.name}?",
                    message = "This uninstalls the add-on from GeckoView.",
                    badge = "REMOVE",
                    iconRes = R.drawable.ic_delete,
                    positiveLabel = "Remove",
                    negativeLabel = "Cancel",
                    destructive = true
                ) { ok ->
                    if (ok) {
                        BrowserEngineManager.uninstallGeckoExtension(this@ExtensionsActivity, ext.id) { uok, msg ->
                            if (!uok) Toast.makeText(this@ExtensionsActivity, msg, Toast.LENGTH_LONG).show()
                            renderList()
                        }
                    }
                }
            }
        })
        card.addView(actionsRow)
        return card
    }

    private fun buildCompactActionButton(label: String, onClick: () -> Unit): MaterialButton =
        MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = label
            textSize = 12.5f
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            minHeight = UiAnimUtil.dp(this, 40)
            minimumHeight = UiAnimUtil.dp(this, 40)
            insetTop = 0
            insetBottom = 0
            setPadding(UiAnimUtil.dp(this, 10), 0, UiAnimUtil.dp(this, 10), 0)
            setTextColor(getColor(R.color.chrome_accent))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                UiAnimUtil.dp(this@ExtensionsActivity, 44)
            )
            setOnClickListener { onClick() }
        }

    private fun buildExtensionCard(ext: ChromeExtension): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_chrome_card_24)
            val p = UiAnimUtil.dp(this, 16)
            setPadding(p, p, p, UiAnimUtil.dp(this, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiAnimUtil.dp(this@ExtensionsActivity, 12) }
        }

        // Top Row: Icon + Name/Version + Enable Switch
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(this).apply {
            val bmp = ExtensionStore.loadIconBitmap(this@ExtensionsActivity, ext)
            if (bmp != null) setImageBitmap(bmp) else setImageResource(R.drawable.ic_extension)
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 40), UiAnimUtil.dp(this, 40)).apply {
                marginEnd = UiAnimUtil.dp(this@ExtensionsActivity, 12)
            }
        }
        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        infoCol.addView(TextView(this).apply {
            text = ext.name
            textSize = 15.5f
            paint.isFakeBoldText = true
            setTextColor(getColor(R.color.chrome_text_primary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        infoCol.addView(TextView(this).apply {
            text = "v${ext.version} · MV${ext.manifestVersion} · ${ExtensionStore.sourceLabel(ext.source)}"
            textSize = 12f
            setTextColor(getColor(R.color.chrome_text_secondary))
        })
        val sw = MaterialSwitch(this).apply {
            isChecked = ext.enabled
            contentDescription = "Toggle ${ext.name}"
            setOnCheckedChangeListener { _, checked ->
                ExtensionStore.setEnabled(this@ExtensionsActivity, ext.id, checked)
                ExtensionRuleEngine.invalidate()
                if (checked) {
                    ExtensionBackgroundHost.restartExtension(this@ExtensionsActivity, ext.copy(enabled = true))
                } else {
                    ExtensionBackgroundHost.stopExtension(ext.id)
                }
            }
        }
        topRow.addView(icon)
        topRow.addView(infoCol)
        topRow.addView(sw)
        card.addView(topRow)

        if (ext.description.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = ext.description
                textSize = 13f
                setTextColor(getColor(R.color.chrome_text_secondary))
                setPadding(0, UiAnimUtil.dp(this, 8), 0, 0)
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
        }

        // Script / Capability summary pill
        val detailsText = buildList {
            if (ext.contentScripts.isNotEmpty()) add("${ext.contentScripts.size} script(s)")
            if (ext.backgroundScript.isNotBlank() || ext.backgroundPage.isNotBlank()) add("Background")
            if (ext.dnrRulePaths.isNotEmpty()) add("${ext.dnrRulePaths.size} DNR ruleset(s)")
            if (ext.popupPath.isNotBlank()) add("Popup")
            if (ext.optionsPath.isNotBlank()) add("Options")
            if (ext.permissions.isNotEmpty()) add("${ext.permissions.size} perm(s)")
        }.joinToString(" · ")
        if (detailsText.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = detailsText
                textSize = 11.5f
                setTextColor(Color.parseColor("#8AB4F8"))
                setPadding(0, UiAnimUtil.dp(this, 6), 0, 0)
            })
        }

        // Divider above actions
        card.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.chrome_divider))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiAnimUtil.dp(this@ExtensionsActivity, 1)
            ).apply {
                topMargin = UiAnimUtil.dp(this@ExtensionsActivity, 10)
            }
        })

        // Responsive action bar: scrollable compact buttons on left + FIXED Refresh & Delete icons on right
        // Guarantees the Delete button is ALWAYS visible even when Popup + Options + Details are all present.
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiAnimUtil.dp(this, 2), 0, 0)
        }

        val leftScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val leftBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (ext.popupPath.isNotBlank()) {
            leftBtns.addView(buildCompactActionButton("Open") {
                ExtensionPopupDialog.show(this@ExtensionsActivity, ext, ext.popupPath)
            })
        }
        if (ext.optionsPath.isNotBlank()) {
            leftBtns.addView(buildCompactActionButton("Options") {
                ExtensionPopupDialog.show(this@ExtensionsActivity, ext, ext.optionsPath, "Options")
            })
        }
        leftBtns.addView(buildCompactActionButton("Details") {
            showDetailsDialog(ext)
        })
        leftScroll.addView(leftBtns)
        actionsRow.addView(leftScroll)

        // Fixed right-aligned Update + Remove cluster (never overflows!)
        if (ExtensionStore.isUpdatableSource(ext.source)) {
            actionsRow.addView(ImageButton(this).apply {
                setImageResource(R.drawable.ic_refresh)
                setColorFilter(getColor(R.color.chrome_icon_tint))
                setBackgroundResource(resolveSelectableBg())
                contentDescription = "Update ${ext.name}"
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48))
                setOnClickListener { updateExtensionFromStore(ext) }
            })
        }
        actionsRow.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_delete)
            setColorFilter(Color.parseColor("#F28B82"))
            setBackgroundResource(resolveSelectableBg())
            contentDescription = "Remove ${ext.name}"
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48))
            setOnClickListener {
                SteroidsExpressiveDialog.showConfirm(
                    context = this@ExtensionsActivity,
                    title = "Remove ${ext.name}?",
                    message = "This deletes the extension files and saved extension storage.",
                    badge = "REMOVE",
                    iconRes = R.drawable.ic_delete,
                    positiveLabel = "Remove",
                    negativeLabel = "Cancel",
                    destructive = true
                ) { ok ->
                    if (ok) {
                        ExtensionBackgroundHost.stopExtension(ext.id)
                        ExtensionStore.remove(this@ExtensionsActivity, ext.id)
                        ExtensionRuleEngine.invalidate()
                        renderList()
                    }
                }
            }
        })

        card.addView(actionsRow)
        return card
    }

    private fun resolveSelectableBg(): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
        return tv.resourceId
    }

    private fun showDetailsDialog(ext: ChromeExtension) {
        val perms = (ext.permissions + ext.hostPermissions).distinct()
        val msg = buildString {
            appendLine("ID: ${ext.id}")
            appendLine("Version: ${ext.version} (Manifest v${ext.manifestVersion})")
            appendLine("Source: ${ExtensionStore.sourceLabel(ext.source)}")
            appendLine("Browser identity: ${if (ext.source.equals("amo", true)) "Firefox WebExtension" else "Chromium Extension"}")
            if (ext.popupPath.isNotBlank()) appendLine("Popup: ${ext.popupPath}")
            if (ext.optionsPath.isNotBlank()) appendLine("Options: ${ext.optionsPath}")
            if (ext.backgroundPage.isNotBlank()) appendLine("Background page: ${ext.backgroundPage}")
            else if (ext.backgroundScript.isNotBlank()) appendLine("Background: ${ext.backgroundScript}")
            if (ext.dnrRulePaths.isNotEmpty()) appendLine("DNR rulesets: ${ext.dnrRulePaths.joinToString()}")
            appendLine("Content script groups: ${ext.contentScripts.size}")
            if (perms.isNotEmpty()) {
                appendLine()
                appendLine("Permissions:")
                perms.forEach { appendLine("• $it") }
            }
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = ext.name,
            message = msg.trim(),
            badge = "DETAILS",
            iconRes = R.drawable.ic_extension,
            primaryLabel = "OK"
        )
    }

    companion object {
        const val EXTRA_INSTALL_ID = "extra_install_ext_id"
    }
}
