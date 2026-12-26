package com.frostysys.chrome.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.frostysys.R
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.ext.ExtensionStore
import com.frostysys.chrome.model.ChromeExtension
import com.frostysys.databinding.ActivityExtensionsBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.launch

class ExtensionsActivity : AppCompatActivity() {

    private lateinit var b: ActivityExtensionsBinding

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        setStatus("Unpacking local extension package…")
        lifecycleScope.launch {
            val res = ExtensionStore.installFromUri(this@ExtensionsActivity, uri)
            res.onSuccess { ext ->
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
        b = ActivityExtensionsBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.btnExtBack.setOnClickListener { finish() }
        b.swExtensionsGlobal.isChecked = ChromePrefs.isExtensionsEnabled(this)
        b.swExtensionsGlobal.setOnCheckedChangeListener { _, checked ->
            ChromePrefs.setExtensionsEnabled(this, checked)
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
                data = android.net.Uri.parse(storeUrl)
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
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
            installFromStore(id)
        }

        renderList()
    }

    override fun onResume() {
        super.onResume()
        renderList()
    }

    private fun installFromStore(urlOrId: String) {
        b.btnInstallByUrl.isEnabled = false
        setStatus("Fetching extension package…")
        lifecycleScope.launch {
            val res = ExtensionStore.installFromAnyStore(this@ExtensionsActivity, urlOrId) { msg ->
                runOnUiThread { setStatus(msg) }
            }
            b.btnInstallByUrl.isEnabled = true
            res.onSuccess { ext ->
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
        val items = ExtensionStore.list(this)
        b.tvInstalledHeader.text = "Installed extensions (${items.size})"
        b.tvExtEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        b.llExtContainer.removeAllViews()

        items.forEach { ext ->
            b.llExtContainer.addView(buildExtensionCard(ext))
        }
    }

    private fun buildExtensionCard(ext: ChromeExtension): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_chrome_card_24)
            val p = UiAnimUtil.dp(this, 16)
            setPadding(p, p, p, UiAnimUtil.dp(this, 12))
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
            })
        }

        // Script / Permission summary pill
        val detailsText = buildList {
            if (ext.contentScripts.isNotEmpty()) add("${ext.contentScripts.size} content script(s)")
            if (ext.popupPath.isNotBlank()) add("Popup UI")
            if (ext.optionsPath.isNotBlank()) add("Options")
            if (ext.permissions.isNotEmpty()) add("${ext.permissions.size} permission(s)")
        }.joinToString(" · ")
        if (detailsText.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = detailsText
                textSize = 11.5f
                setTextColor(Color.parseColor("#8AB4F8"))
                setPadding(0, UiAnimUtil.dp(this, 6), 0, 0)
            })
        }

        // Action Row
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiAnimUtil.dp(this, 8), 0, 0)
        }

        if (ext.popupPath.isNotBlank()) {
            actions.addView(MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = "Open"
                textSize = 12.5f
                isAllCaps = false
                setOnClickListener {
                    ExtensionPopupDialog.show(this@ExtensionsActivity, ext, ext.popupPath)
                }
            })
        }
        if (ext.optionsPath.isNotBlank()) {
            actions.addView(MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                text = "Options"
                textSize = 12.5f
                isAllCaps = false
                setOnClickListener {
                    ExtensionPopupDialog.show(this@ExtensionsActivity, ext, ext.optionsPath, "Options")
                }
            })
        }
        actions.addView(MaterialButton(this, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
            text = "Details"
            textSize = 12.5f
            isAllCaps = false
            setOnClickListener { showDetailsDialog(ext) }
        })

        actions.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })

        if (ExtensionStore.isUpdatableSource(ext.source)) {
            actions.addView(ImageButton(this).apply {
                setImageResource(R.drawable.ic_refresh)
                setColorFilter(getColor(R.color.chrome_icon_tint))
                background = null
                contentDescription = "Update ${ext.name}"
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48))
                setOnClickListener { updateExtensionFromStore(ext) }
            })
        }
        actions.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_delete)
            setColorFilter(Color.parseColor("#F28B82"))
            background = null
            contentDescription = "Remove ${ext.name}"
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48))
            setOnClickListener {
                AlertDialog.Builder(this@ExtensionsActivity)
                    .setTitle("Remove ${ext.name}?")
                    .setMessage("This deletes the extension files and saved extension storage.")
                    .setPositiveButton("Remove") { _, _ ->
                        ExtensionStore.remove(this@ExtensionsActivity, ext.id)
                        renderList()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        })

        card.addView(actions)
        return card
    }

    private fun showDetailsDialog(ext: ChromeExtension) {
        val perms = (ext.permissions + ext.hostPermissions).distinct()
        val msg = buildString {
            appendLine("ID: ${ext.id}")
            appendLine("Version: ${ext.version} (Manifest v${ext.manifestVersion})")
            appendLine("Source: ${ExtensionStore.sourceLabel(ext.source)}")
            if (ext.popupPath.isNotBlank()) appendLine("Popup: ${ext.popupPath}")
            if (ext.optionsPath.isNotBlank()) appendLine("Options: ${ext.optionsPath}")
            if (ext.backgroundScript.isNotBlank()) appendLine("Background: ${ext.backgroundScript}")
            appendLine("Content script groups: ${ext.contentScripts.size}")
            if (perms.isNotEmpty()) {
                appendLine()
                appendLine("Permissions:")
                perms.forEach { appendLine("• $it") }
            }
        }
        AlertDialog.Builder(this)
            .setTitle(ext.name)
            .setMessage(msg.trim())
            .setPositiveButton("OK", null)
            .show()
    }

    companion object {
        const val EXTRA_INSTALL_ID = "extra_install_ext_id"
    }
}
