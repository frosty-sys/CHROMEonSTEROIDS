package com.frostysys.chrome.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.frostysys.R
import com.frostysys.chrome.ai.LocalOpenAiServer
import com.frostysys.chrome.ai.WebAutomationEngine
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.TriggerStore
import com.frostysys.chrome.model.BrowserTrigger
import com.frostysys.chrome.model.TriggerStep
import com.frostysys.chrome.model.WebAiApiConfig
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Unified manager for:
 *  1) Website Triggers (`.str`) — Click & Show interactive recorder + Manual/Automatic rule builder.
 *     Zero pre-populated examples are added by default.
 *  2) Steroids AI API Bridge (`.stra`) — Turn standard logged-in AI chat websites into a
 *     local OpenAI-compatible HTTP endpoint (`http://127.0.0.1:11435/v1`).
 */
class TriggersActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_triggers_tab"
        const val TAB_TRIGGERS = 0
        const val TAB_AI_APIS = 1
    }

    private var activeTab = TAB_TRIGGERS
    private lateinit var content: LinearLayout
    private lateinit var tabTriggersView: TextView
    private lateinit var tabAiApisView: TextView

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        when (val res = TriggerStore.importFromUri(this, uri)) {
            is TriggerStore.ImportResult.TriggerImported -> {
                Toast.makeText(this, "Imported trigger: ${res.trigger.name}", Toast.LENGTH_SHORT).show()
                activeTab = TAB_TRIGGERS
                render()
            }
            is TriggerStore.ImportResult.AiApisImported -> {
                Toast.makeText(this, "Imported ${res.count} AI API config(s): ${res.firstName}", Toast.LENGTH_SHORT).show()
                activeTab = TAB_AI_APIS
                render()
            }
            is TriggerStore.ImportResult.Error -> {
                Toast.makeText(this, res.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_triggers)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.triggersRoot))

        activeTab = intent.getIntExtra(EXTRA_INITIAL_TAB, TAB_TRIGGERS)
        content = findViewById(R.id.triggersContent)
        tabTriggersView = findViewById(R.id.tabTriggers)
        tabAiApisView = findViewById(R.id.tabAiApis)

        findViewById<ImageButton>(R.id.btnTriggersBack).setOnClickListener { UiAnimUtil.finishWithSlide(this) }
        findViewById<ImageButton>(R.id.btnTriggersImport).setOnClickListener {
            importLauncher.launch(arrayOf("*/*"))
        }
        findViewById<MaterialButton>(R.id.btnAddTriggerTop).setOnClickListener { showAddTriggerModeChooser() }
        findViewById<MaterialButton>(R.id.btnSteroidsAiApiTop).setOnClickListener {
            if (activeTab != TAB_AI_APIS) {
                activeTab = TAB_AI_APIS
                render()
            } else {
                startAiApiSetupWizard()
            }
        }
        tabTriggersView.setOnClickListener { activeTab = TAB_TRIGGERS; render() }
        tabAiApisView.setOnClickListener { activeTab = TAB_AI_APIS; render() }

        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val isTriggers = activeTab == TAB_TRIGGERS
        tabTriggersView.setBackgroundResource(if (isTriggers) R.drawable.bg_switcher_toggle_selected else 0)
        tabTriggersView.setTextColor(ContextCompat.getColor(this, if (isTriggers) R.color.chrome_text_primary else R.color.chrome_text_secondary))
        tabAiApisView.setBackgroundResource(if (!isTriggers) R.drawable.bg_switcher_toggle_selected else 0)
        tabAiApisView.setTextColor(ContextCompat.getColor(this, if (!isTriggers) R.color.chrome_text_primary else R.color.chrome_text_secondary))

        content.removeAllViews()
        if (isTriggers) renderTriggersTab() else renderAiApisTab()
    }

    // ── TRIGGERS TAB ──────────────────────────────────────────────────────────────────────────────
    private fun renderTriggersTab() {
        val list = TriggerStore.loadTriggers(this)
        if (list.isEmpty()) {
            val emptyCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundResource(R.drawable.bg_chrome_card_24)
                val p = UiAnimUtil.dp(this, 26)
                setPadding(p, p, p, p)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = UiAnimUtil.dp(this@TriggersActivity, 18)
                }
            }
            emptyCard.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_code)
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_accent))
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 42), UiAnimUtil.dp(this, 42))
            })
            emptyCard.addView(TextView(this).apply {
                text = getString(R.string.triggers_empty)
                textSize = 16.5f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_primary))
                setPadding(0, UiAnimUtil.dp(this, 14), 0, UiAnimUtil.dp(this, 6))
            })
            emptyCard.addView(TextView(this).apply {
                text = "Tap + Add Trigger to build a rule manually or record one with Click & Show. You can also import a .str file or open AI API."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_secondary))
                setPadding(0, 0, 0, UiAnimUtil.dp(this, 16))
            })
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            btnRow.addView(MaterialButton(this).apply {
                text = "+ Add Trigger"
                isAllCaps = false
                setOnClickListener { showAddTriggerModeChooser() }
            })
            btnRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Import .str"
                isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = UiAnimUtil.dp(this@TriggersActivity, 10)
                }
                setOnClickListener { importLauncher.launch(arrayOf("*/*")) }
            })
            emptyCard.addView(btnRow)
            content.addView(emptyCard)
            return
        }

        list.forEach { trig ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_chrome_card_24)
                val p = UiAnimUtil.dp(this, 16)
                setPadding(p, p, p, UiAnimUtil.dp(this, 10))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiAnimUtil.dp(this@TriggersActivity, 10)
                }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            titleCol.addView(TextView(this).apply {
                text = trig.name.ifBlank { "Untitled Trigger" }
                textSize = 15.5f
                paint.isFakeBoldText = true
                setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_primary))
            })
            val modeBadge = when {
                trig.floatingEnabled -> "Floating · ${trig.urlPattern.ifBlank { "*" }}"
                trig.mode == BrowserTrigger.MODE_AUTO -> "Auto · ${trig.urlPattern.ifBlank { "*" }}"
                else -> "Manual Play"
            }
            val openBadge = if (!trig.floatingEnabled) "" else when (trig.floatingOpenMode) {
                BrowserTrigger.OPEN_NEW_TAB_BG -> " · Bg tab"
                BrowserTrigger.OPEN_POPUP -> " · Popup"
                else -> " · New tab"
            }
            val stepSummary = when {
                trig.rewriteFrom.isNotBlank() && trig.steps.isNotEmpty() -> "$modeBadge$openBadge · Rewrite + ${trig.steps.size} step(s)"
                trig.rewriteFrom.isNotBlank() -> "$modeBadge$openBadge · URL rewrite"
                else -> "$modeBadge$openBadge · ${trig.steps.size} step(s)"
            }
            titleCol.addView(TextView(this).apply {
                text = stepSummary
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_secondary))
            })
            if (trig.floatingEnabled) {
                topRow.addView(ImageView(this).apply {
                    setImageBitmap(
                        com.frostysys.chrome.util.IconCatalog.renderBitmap(
                            this@TriggersActivity,
                            trig.floatingIcon,
                            UiAnimUtil.dp(this@TriggersActivity, 24),
                            ContextCompat.getColor(this@TriggersActivity, R.color.chrome_accent)
                        )
                    )
                    contentDescription = trig.floatingIcon
                    layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this@TriggersActivity, 24), UiAnimUtil.dp(this@TriggersActivity, 24)).apply {
                        marginEnd = UiAnimUtil.dp(this@TriggersActivity, 8)
                    }
                })
            }
            topRow.addView(titleCol)

            if (trig.mode == BrowserTrigger.MODE_AUTO || trig.floatingEnabled) {
                topRow.addView(MaterialSwitch(this).apply {
                    isChecked = trig.enabled
                    contentDescription = "Enable trigger"
                    setOnCheckedChangeListener { _, checked ->
                        TriggerStore.upsertTrigger(this@TriggersActivity, trig.copy(enabled = checked))
                    }
                })
            }
            card.addView(topRow)

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = UiAnimUtil.dp(this@TriggersActivity, 8)
                }
            }
            actions.addView(MaterialButton(this).apply {
                text = "Play"
                isAllCaps = false
                minimumHeight = UiAnimUtil.dp(this, 40)
                setOnClickListener {
                    startActivity(Intent(this@TriggersActivity, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_RUN_TRIGGER_ID, trig.id)
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                }
            })
            actions.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            actions.addView(makeIconAction(R.drawable.ic_download, "Export .str") {
                val json = TriggerStore.serializeTriggerStr(trig)
                val fn = "${trig.name.ifBlank { "trigger" }}.str"
                val res = TriggerStore.exportToDownloads(this, fn, json)
                Toast.makeText(
                    this,
                    res.fold({ "Saved to $it" }, { "Export failed: ${it.message}" }),
                    Toast.LENGTH_LONG
                ).show()
            })
            actions.addView(makeIconAction(R.drawable.ic_edit, "Edit trigger") {
                showManualTriggerDialog(existing = trig)
            })
            actions.addView(makeIconAction(R.drawable.ic_delete, "Delete trigger") {
                SteroidsExpressiveDialog.showConfirm(
                    context = this,
                    title = "Delete trigger?",
                    message = "Remove \"${trig.name}\"?",
                    badge = "DELETE",
                    iconRes = R.drawable.ic_delete,
                    positiveLabel = "Delete",
                    negativeLabel = "Cancel",
                    destructive = true
                ) { ok ->
                    if (ok) {
                        TriggerStore.deleteTrigger(this, trig.id)
                        render()
                    }
                }
            })
            card.addView(actions)
            content.addView(card)
        }
    }

    private fun showAddTriggerModeChooser() {
        val sheet = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
            val hp = UiAnimUtil.dp(this, 20)
            setPadding(hp, UiAnimUtil.dp(this, 14), hp, UiAnimUtil.dp(this, 24))
        }
        root.addView(View(this).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            alpha = 0.32f
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 38), UiAnimUtil.dp(this, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = UiAnimUtil.dp(this@TriggersActivity, 14)
            }
        })
        root.addView(TextView(this).apply {
            text = "How do you want to add this trigger?"
            textSize = 19f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, UiAnimUtil.dp(this, 14))
        })

        fun addChoice(title: String, sub: String, iconRes: Int, accent: Boolean, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(if (accent) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
                val cp = UiAnimUtil.dp(this, 14)
                setPadding(cp, cp, cp, cp)
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiAnimUtil.dp(this@TriggersActivity, 10)
                }
                setOnClickListener { sheet.dismiss(); onClick() }
            }
            row.addView(ImageView(this).apply {
                setImageResource(iconRes)
                imageTintList = ColorStateList.valueOf(if (accent) Color.parseColor("#22D3EE") else Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 24), UiAnimUtil.dp(this, 24)).apply {
                    marginEnd = UiAnimUtil.dp(this@TriggersActivity, 14)
                }
            })
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this).apply {
                text = title
                textSize = 15.5f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
            })
            col.addView(TextView(this).apply {
                text = sub
                textSize = 12.5f
                setTextColor(Color.parseColor("#94A3B8"))
            })
            row.addView(col)
            root.addView(row)
        }

        addChoice(
            "Click & Show (Interactive Recorder)",
            "Open the website in the browser, tap the buttons you want, and press ✓ to save.",
            R.drawable.ic_steroids,
            accent = true
        ) { startClickAndShowTriggerRecorder() }

        addChoice(
            "Manual / Automatic Rule Builder",
            "Create a Play trigger or automatic URL-match rule with button picker & URL rewrites.",
            R.drawable.ic_tune,
            accent = false
        ) { showManualTriggerDialog(null) }

        addChoice(
            "Import .str or .stra file",
            "Load a shared trigger or AI API configuration from your device.",
            R.drawable.ic_folder,
            accent = false
        ) { importLauncher.launch(arrayOf("*/*")) }

        sheet.setContentView(root)
        UiAnimUtil.configureExpandableBottomSheet(sheet)
        sheet.show()
    }

    private fun startClickAndShowTriggerRecorder() {
        val et = EditText(this).apply {
            hint = "https://example.com"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText("https://")
            setSelection(text.length)
        }
        val wrap = LinearLayout(this).apply {
            val p = UiAnimUtil.dp(this, 20)
            setPadding(p, UiAnimUtil.dp(this, 8), p, 0)
            addView(et)
        }
        SteroidsExpressiveDialog.showInput(
            context = this,
            title = "Click & Show Trigger",
            message = "Enter the starting website URL. You will navigate to the exact page, tap ✓, then click buttons to record steps.",
            badge = "TRIGGER",
            iconRes = R.drawable.ic_globe,
            hint = "https://example.com",
            initialValue = "https://",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
            positiveLabel = "Open in browser",
            negativeLabel = "Cancel"
        ) { raw ->
            if (raw == null) return@showInput
            var url = raw.trim()
            if (url.isBlank()) url = "https://www.google.com"
            if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
            startActivity(Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_RECORD_TRIGGER_URL, url)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        }
    }

    private fun showManualTriggerDialog(existing: BrowserTrigger?) {
        val stepsList = (existing?.steps ?: emptyList()).toMutableList()
        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = UiAnimUtil.dp(this, 20)
            setPadding(p, UiAnimUtil.dp(this, 10), p, UiAnimUtil.dp(this, 10))
        }
        scroll.addView(box)

        val etName = EditText(this).apply {
            hint = "Trigger name"
            setText(existing?.name.orEmpty())
        }
        val etStartUrl = EditText(this).apply {
            hint = "Start URL (e.g. https://example.com)"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.startUrl.orEmpty())
        }

        val rgMode = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val rbManual = RadioButton(this).apply { text = "Run on Demand (Play)"; id = View.generateViewId() }
        val rbAuto = RadioButton(this).apply { text = "Automatic on URL"; id = View.generateViewId() }
        rgMode.addView(rbManual)
        rgMode.addView(rbAuto)
        if (existing?.mode == BrowserTrigger.MODE_AUTO) rbAuto.isChecked = true else rbManual.isChecked = true

        val etPattern = EditText(this).apply {
            hint = "Auto URL match pattern (supports * wildcard)"
            setText(existing?.urlPattern.orEmpty())
        }
        val etRewriteFrom = EditText(this).apply {
            hint = "Optional rewrite FROM (text or regex)"
            setText(existing?.rewriteFrom.orEmpty())
        }
        val etRewriteTo = EditText(this).apply {
            hint = "Optional rewrite TO"
            setText(existing?.rewriteTo.orEmpty())
        }
        val cbRegex = CheckBox(this).apply {
            text = "Treat rewrite FROM as Regex"
            isChecked = existing?.rewriteRegex == true
        }

        val tvSteps = TextView(this).apply {
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_secondary))
            setPadding(0, UiAnimUtil.dp(this, 6), 0, UiAnimUtil.dp(this, 6))
        }
        fun refreshStepsLabel() {
            tvSteps.text = if (stepsList.isEmpty()) "No click steps added yet."
            else stepsList.mapIndexed { i, s -> "${i + 1}. ${s.label.ifBlank { s.selector }} (${s.type})" }.joinToString("\n")
        }
        refreshStepsLabel()

        val pickerBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        pickerBtnRow.addView(MaterialButton(this).apply {
            text = "Pick buttons visually"
            isAllCaps = false
            setOnClickListener {
                val u = etStartUrl.text.toString().trim().let {
                    if (it.isBlank()) "https://www.google.com"
                    else if (!it.startsWith("http")) "https://$it" else it
                }
                showVisualButtonPickerPopup(u) { step ->
                    stepsList.add(step)
                    refreshStepsLabel()
                }
            }
        })
        pickerBtnRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Clear"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = UiAnimUtil.dp(this@TriggersActivity, 8)
            }
            setOnClickListener { stepsList.clear(); refreshStepsLabel() }
        })

        // Floating button above toolbar configuration
        var selectedIconId = existing?.floatingIcon?.ifBlank { "bolt" } ?: "bolt"
        val cbFloating = CheckBox(this).apply {
            text = "Show as floating button above toolbar"
            isChecked = existing?.floatingEnabled == true
        }
        val floatingContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (cbFloating.isChecked) View.VISIBLE else View.GONE
            setPadding(UiAnimUtil.dp(this@TriggersActivity, 8), UiAnimUtil.dp(this@TriggersActivity, 6), 0, 0)
        }
        val iconRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val ivSelectedIcon = ImageView(this).apply {
            setBackgroundResource(R.drawable.bg_circle_surface)
            val pad = UiAnimUtil.dp(this@TriggersActivity, 9)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this@TriggersActivity, 42), UiAnimUtil.dp(this@TriggersActivity, 42)).apply {
                marginEnd = UiAnimUtil.dp(this@TriggersActivity, 10)
            }
        }
        val btnPickIcon = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Pick icon (1,380+ SVG)"
            isAllCaps = false
        }
        fun refreshIconPreview() {
            val entry = com.frostysys.chrome.util.IconCatalog.findById(this, selectedIconId)
            ivSelectedIcon.setImageBitmap(
                com.frostysys.chrome.util.IconCatalog.renderBitmap(
                    this,
                    selectedIconId,
                    UiAnimUtil.dp(this, 24),
                    ContextCompat.getColor(this, R.color.chrome_accent)
                )
            )
            btnPickIcon.text = "Icon: ${entry?.name ?: selectedIconId} (1,380+)"
        }
        refreshIconPreview()
        btnPickIcon.setOnClickListener {
            IconPickerDialog.show(this, selectedIconId) { picked ->
                selectedIconId = picked.id
                refreshIconPreview()
            }
        }
        iconRow.addView(ivSelectedIcon)
        iconRow.addView(btnPickIcon)

        val etFloatingUrl = EditText(this).apply {
            hint = "Site URL to open on tap (optional, defaults to Start URL)"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.floatingTargetUrl.orEmpty())
        }
        val rgOpenMode = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val rbNewTabSwitch = RadioButton(this).apply { text = "New tab & switch to it"; id = View.generateViewId() }
        val rbNewTabBg = RadioButton(this).apply { text = "New tab (don't switch)"; id = View.generateViewId() }
        val rbPopup = RadioButton(this).apply { text = "Popup window with easy close button"; id = View.generateViewId() }
        rgOpenMode.addView(rbNewTabSwitch)
        rgOpenMode.addView(rbNewTabBg)
        rgOpenMode.addView(rbPopup)
        when (existing?.floatingOpenMode) {
            BrowserTrigger.OPEN_NEW_TAB_BG -> rbNewTabBg.isChecked = true
            BrowserTrigger.OPEN_POPUP -> rbPopup.isChecked = true
            else -> rbNewTabSwitch.isChecked = true
        }
        floatingContainer.addView(iconRow)
        floatingContainer.addView(etFloatingUrl)
        floatingContainer.addView(TextView(this).apply { text = "When floating button is tapped:"; textSize = 12.5f; setPadding(0, UiAnimUtil.dp(this, 6), 0, 2) })
        floatingContainer.addView(rgOpenMode)
        cbFloating.setOnCheckedChangeListener { _, checked ->
            floatingContainer.visibility = if (checked) View.VISIBLE else View.GONE
        }

        box.addView(etName)
        box.addView(etStartUrl)
        box.addView(TextView(this).apply { text = "Trigger mode"; textSize = 12.5f; setPadding(0, UiAnimUtil.dp(this, 8), 0, 2) })
        box.addView(rgMode)
        box.addView(etPattern)
        box.addView(cbFloating)
        box.addView(floatingContainer)
        box.addView(etRewriteFrom)
        box.addView(etRewriteTo)
        box.addView(cbRegex)
        box.addView(TextView(this).apply { text = "Recorded steps"; textSize = 13f; paint.isFakeBoldText = true; setPadding(0, UiAnimUtil.dp(this, 10), 0, 2) })
        box.addView(tvSteps)
        box.addView(pickerBtnRow)

        SteroidsExpressiveDialog.show(
            context = this,
            title = if (existing == null) "Manual Trigger Builder" else "Edit Trigger",
            badge = "TRIGGER",
            iconRes = R.drawable.ic_edit,
            customView = scroll,
            primaryLabel = "Save",
            onPrimary = {
                val url = etStartUrl.text.toString().trim().let {
                    if (it.isNotBlank() && !it.startsWith("http")) "https://$it" else it
                }
                val fUrl = etFloatingUrl.text.toString().trim().let {
                    if (it.isNotBlank() && !it.startsWith("http")) "https://$it" else it
                }
                val openMode = when {
                    rbNewTabBg.isChecked -> BrowserTrigger.OPEN_NEW_TAB_BG
                    rbPopup.isChecked -> BrowserTrigger.OPEN_POPUP
                    else -> BrowserTrigger.OPEN_NEW_TAB_SWITCH
                }
                val mode = if (rbAuto.isChecked) BrowserTrigger.MODE_AUTO else BrowserTrigger.MODE_MANUAL
                val trig = BrowserTrigger(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    name = etName.text.toString().trim().ifBlank { "Trigger" },
                    mode = mode,
                    urlPattern = etPattern.text.toString().trim().ifBlank { if (cbFloating.isChecked) "*" else url },
                    startUrl = url,
                    rewriteFrom = etRewriteFrom.text.toString().trim(),
                    rewriteTo = etRewriteTo.text.toString().trim(),
                    rewriteRegex = cbRegex.isChecked,
                    enabled = existing?.enabled ?: true,
                    steps = stepsList.toList(),
                    floatingEnabled = cbFloating.isChecked,
                    floatingIcon = selectedIconId,
                    floatingTargetUrl = fUrl,
                    floatingOpenMode = openMode
                )
                TriggerStore.upsertTrigger(this, trig)
                Toast.makeText(this, "Trigger saved", Toast.LENGTH_SHORT).show()
                render()
            },
            secondaryLabel = "Cancel"
        )
    }

    /** Visual WebView popup allowing users to inspect & click buttons by name OR tap directly on the page. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun showVisualButtonPickerPopup(url: String, onPickStep: (TriggerStep) -> Unit) {
        val sheet = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
            val hp = UiAnimUtil.dp(this, 14)
            setPadding(hp, UiAnimUtil.dp(this, 12), hp, UiAnimUtil.dp(this, 18))
        }
        val tvTitle = TextView(this).apply {
            text = "Tap a button on the page (or List Buttons)"
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            setPadding(UiAnimUtil.dp(this, 6), 0, UiAnimUtil.dp(this, 6), UiAnimUtil.dp(this, 8))
        }
        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            CookieManager.getInstance().setAcceptCookie(true)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                    view?.evaluateJavascript(WebAutomationEngine.buildRecorderScript(), null)
                }
            }
            addJavascriptInterface(object {
                @android.webkit.JavascriptInterface
                fun onElementRecorded(selector: String?, label: String?, isInput: Boolean) {
                    if (selector.isNullOrBlank()) return
                    runOnUiThread {
                        onPickStep(TriggerStep(type = if (isInput) "type" else "click", selector = selector, label = label.orEmpty().ifBlank { selector }))
                        Toast.makeText(this@TriggersActivity, "Added: ${label.orEmpty().ifBlank { selector }}", Toast.LENGTH_SHORT).show()
                    }
                }
            }, "CosPageBridge")
            loadUrl(url)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.56f).toInt()
            )
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiAnimUtil.dp(this@TriggersActivity, 10)
            }
        }
        btnRow.addView(MaterialButton(this).apply {
            text = "List buttons by name"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiAnimUtil.dp(this@TriggersActivity, 8)
            }
            setOnClickListener {
                val js = """
                    (function(){
                      var els=document.querySelectorAll('button,a,[role="button"],[role="tab"],input[type="submit"]');
                      var out=[];
                      for(var i=0;i<els.length&&out.length<40;i++){
                        var e=els[i];
                        var r=e.getBoundingClientRect();
                        if(r.width<6||r.height<6)continue;
                        var lbl=(e.getAttribute('aria-label')||e.innerText||e.value||e.getAttribute('title')||'').replace(/\s+/g,' ').trim();
                        if(!lbl)continue;
                        var sel=e.id?('#'+e.id):(e.getAttribute('aria-label')?(e.tagName.toLowerCase()+'[aria-label="'+e.getAttribute('aria-label')+'"]'):(e.tagName.toLowerCase()));
                        out.push({label:lbl.slice(0,55),selector:sel});
                      }
                      return JSON.stringify(out);
                    })();
                """.trimIndent()
                webView.evaluateJavascript(js) { raw ->
                    val arr = runCatching {
                        val str = JSONTokener(raw ?: "[]").nextValue()?.toString().orEmpty()
                        org.json.JSONArray(str)
                    }.getOrNull()
                    if (arr == null || arr.length() == 0) {
                        Toast.makeText(this@TriggersActivity, "No visible buttons found yet.", Toast.LENGTH_SHORT).show()
                        return@evaluateJavascript
                    }
                    val labels = (0 until arr.length()).map { arr.optJSONObject(it)?.optString("label").orEmpty() }
                    SteroidsExpressiveDialog.showItems(
                        context = this@TriggersActivity,
                        title = "Pick a button",
                        badge = "PICKER",
                        iconRes = R.drawable.ic_check_circle,
                        items = labels.map { it to null },
                        cancelLabel = "Cancel"
                    ) { w ->
                        val o = arr.optJSONObject(w) ?: return@showItems
                        onPickStep(TriggerStep(type = "click", selector = o.optString("selector"), label = o.optString("label")))
                        Toast.makeText(this@TriggersActivity, "Added: ${o.optString("label")}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
        btnRow.addView(MaterialButton(this).apply {
            text = "Done"
            isAllCaps = false
            setOnClickListener { sheet.dismiss() }
        })

        root.addView(tvTitle)
        root.addView(webView)
        root.addView(btnRow)
        sheet.setContentView(root)
        sheet.setOnDismissListener { runCatching { webView.destroy() } }
        UiAnimUtil.configureExpandableBottomSheet(sheet)
        sheet.show()
    }

    // ── STEROIDS AI API (.stra) TAB ───────────────────────────────────────────────────────────────
    private fun renderAiApisTab() {
        // Prominent ToS / account-ban warning banner
        val warnCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_chrome_card_24)
            backgroundTintList = ColorStateList.valueOf(Color.parseColor("#33F28B82"))
            val p = UiAnimUtil.dp(this, 14)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiAnimUtil.dp(this@TriggersActivity, 12)
            }
        }
        warnCard.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_info)
            imageTintList = ColorStateList.valueOf(Color.parseColor("#F28B82"))
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 24), UiAnimUtil.dp(this, 24)).apply {
                marginEnd = UiAnimUtil.dp(this@TriggersActivity, 12)
            }
        })
        warnCard.addView(TextView(this).apply {
            text = "Experimental: Automating web AI chat interfaces may violate provider Terms of Service and risk account bans. Use at your own risk."
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        content.addView(warnCard)

        // Localhost OpenAI-Compatible Server Card
        val serverCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_chrome_card_24)
            val p = UiAnimUtil.dp(this, 16)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiAnimUtil.dp(this@TriggersActivity, 12)
            }
        }
        val host = ChromePrefs.getLocalAiServerHost(this)
        val port = ChromePrefs.getLocalAiServerPort(this)
        val epUrl = "http://$host:$port/v1"
        val isOn = LocalOpenAiServer.isRunning()

        val sTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        sCol.addView(TextView(this).apply {
            text = "Localhost OpenAI Server"
            textSize = 15.5f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_primary))
        })
        sCol.addView(TextView(this).apply {
            text = if (isOn) "Running at $epUrl" else "Stopped · $epUrl"
            textSize = 12f
            setTextColor(if (isOn) ContextCompat.getColor(this@TriggersActivity, R.color.chrome_green) else ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_secondary))
        })
        sTop.addView(sCol)
        sTop.addView(MaterialSwitch(this).apply {
            isChecked = isOn || ChromePrefs.isLocalAiServerEnabled(this@TriggersActivity)
            setOnCheckedChangeListener { _, checked ->
                ChromePrefs.setLocalAiServerEnabled(this@TriggersActivity, checked)
                if (checked) {
                    val ok = LocalOpenAiServer.start(this@TriggersActivity)
                    Toast.makeText(
                        this@TriggersActivity,
                        if (ok) "Server listening on $epUrl" else "Failed: ${LocalOpenAiServer.lastError}",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    LocalOpenAiServer.stop()
                    Toast.makeText(this@TriggersActivity, "Local OpenAI server stopped", Toast.LENGTH_SHORT).show()
                }
                render()
            }
        })
        serverCard.addView(sTop)

        val seenRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiAnimUtil.dp(this@TriggersActivity, 8)
            }
        }
        seenRow.addView(TextView(this).apply {
            text = "Seen mode (show live browser tab actions)"
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        seenRow.addView(MaterialSwitch(this).apply {
            isChecked = ChromePrefs.isLocalAiShowBrowser(this@TriggersActivity)
            setOnCheckedChangeListener { _, checked -> ChromePrefs.setLocalAiShowBrowser(this@TriggersActivity, checked) }
        })
        serverCard.addView(seenRow)

        val serverBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiAnimUtil.dp(this@TriggersActivity, 10)
            }
        }
        serverBtns.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Edit Host/Port/Key"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiAnimUtil.dp(this@TriggersActivity, 6)
            }
            setOnClickListener { showServerConfigDialog() }
        })
        serverBtns.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Copy URL"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = UiAnimUtil.dp(this@TriggersActivity, 6)
            }
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("OpenAI Base URL", epUrl))
                Toast.makeText(this@TriggersActivity, "Copied $epUrl", Toast.LENGTH_SHORT).show()
            }
        })
        serverBtns.addView(MaterialButton(this).apply {
            text = "Test"
            isAllCaps = false
            setOnClickListener { testHealthEndpoint(host, port) }
        })
        serverCard.addView(serverBtns)
        content.addView(serverCard)

        // Setup & Import/Export Row
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiAnimUtil.dp(this@TriggersActivity, 12)
            }
        }
        actionRow.addView(MaterialButton(this).apply {
            text = "+ Setup Web AI Site"
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiAnimUtil.dp(this@TriggersActivity, 8)
            }
            setOnClickListener { startAiApiSetupWizard() }
        })
        actionRow.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Export .stra"
            isAllCaps = false
            setOnClickListener {
                val json = TriggerStore.serializeAllAiApisStra(this@TriggersActivity)
                val res = TriggerStore.exportToDownloads(this@TriggersActivity, "steroids-ai-apis.stra", json)
                Toast.makeText(this@TriggersActivity, res.fold({ "Saved to $it" }, { "Export failed: ${it.message}" }), Toast.LENGTH_LONG).show()
            }
        })
        content.addView(actionRow)

        val apis = TriggerStore.loadAiApis(this)
        if (apis.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "No AI API sites configured yet.\nTap \"+ Setup Web AI Site\" to record any logged-in AI chat site, or import a .stra file."
                textSize = 13.5f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_secondary))
                setPadding(UiAnimUtil.dp(this, 16), UiAnimUtil.dp(this, 24), UiAnimUtil.dp(this, 16), UiAnimUtil.dp(this, 24))
            })
            return
        }

        apis.forEach { cfg ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_chrome_card_24)
                val p = UiAnimUtil.dp(this, 16)
                setPadding(p, p, p, UiAnimUtil.dp(this, 10))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = UiAnimUtil.dp(this@TriggersActivity, 10)
                }
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this).apply {
                text = cfg.name.ifBlank { "Web AI API" }
                textSize = 15.5f
                paint.isFakeBoldText = true
                setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_primary))
            })
            val modelsText = if (cfg.models.isEmpty()) "Default model: ${LocalOpenAiServer.slug(cfg.name)}"
            else "${cfg.models.size} model(s): ${cfg.models.joinToString(", ") { it.apiName }}"
            col.addView(TextView(this).apply {
                text = "${cfg.siteUrl}\n$modelsText"
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_text_secondary))
            })
            top.addView(col)
            top.addView(MaterialSwitch(this).apply {
                isChecked = cfg.enabled
                setOnCheckedChangeListener { _, checked ->
                    TriggerStore.upsertAiApi(this@TriggersActivity, cfg.copy(enabled = checked))
                }
            })
            card.addView(top)

            val btns = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            btns.addView(makeIconAction(R.drawable.ic_download, "Export .stra") {
                val json = TriggerStore.serializeAiApiStra(this, cfg)
                val res = TriggerStore.exportToDownloads(this, "${cfg.name.ifBlank { "ai-api" }}.stra", json)
                Toast.makeText(this, res.fold({ "Saved to $it" }, { "Export failed: ${it.message}" }), Toast.LENGTH_LONG).show()
            })
            btns.addView(makeIconAction(R.drawable.ic_refresh, "Re-record") {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_RECORD_AI_API_URL, cfg.siteUrl)
                    putExtra(MainActivity.EXTRA_RECORD_AI_API_NAME, cfg.name)
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            })
            btns.addView(makeIconAction(R.drawable.ic_delete, "Delete AI API") {
                SteroidsExpressiveDialog.showConfirm(
                    context = this,
                    title = "Delete AI API?",
                    message = "Remove \"${cfg.name}\"?",
                    badge = "DELETE",
                    iconRes = R.drawable.ic_delete,
                    positiveLabel = "Delete",
                    negativeLabel = "Cancel",
                    destructive = true
                ) { ok ->
                    if (ok) {
                        TriggerStore.deleteAiApi(this, cfg.id)
                        render()
                    }
                }
            })
            card.addView(btns)
            content.addView(card)
        }
    }

    private fun startAiApiSetupWizard() {
        val etName = SteroidsExpressiveDialog.makePillInput(this, "Name (e.g. My AI Site)")
        val etUrl = SteroidsExpressiveDialog.makePillInput(
            this,
            "https://...",
            "https://",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(etName)
            addView(etUrl)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "Setup Steroids AI API (.stra)",
            message = "Experimental: Log in to the website, then follow the bottom prompt bar to pick Input, Send, Stop, Copy, New Chat, and Model dropdown selectors.",
            badge = "AI API",
            iconRes = R.drawable.ic_globe,
            customView = box,
            primaryLabel = "Start Setup",
            onPrimary = {
                var url = etUrl.text.toString().trim()
                if (!url.startsWith("http")) url = "https://$url"
                val name = etName.text.toString().trim().ifBlank {
                    runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("Web AI API")
                }
                startActivity(Intent(this, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_RECORD_AI_API_URL, url)
                    putExtra(MainActivity.EXTRA_RECORD_AI_API_NAME, name)
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            },
            secondaryLabel = "Cancel"
        )
    }

    private fun showServerConfigDialog() {
        val etHost = SteroidsExpressiveDialog.makePillInput(
            this,
            "Loopback host (127.0.0.1 or localhost)",
            ChromePrefs.getLocalAiServerHost(this@TriggersActivity)
        )
        val etPort = SteroidsExpressiveDialog.makePillInput(
            this,
            "Port (default 11435)",
            ChromePrefs.getLocalAiServerPort(this@TriggersActivity).toString(),
            InputType.TYPE_CLASS_NUMBER
        )
        val etKey = SteroidsExpressiveDialog.makePillInput(
            this,
            "Required Bearer API Key (auto-generated)",
            ChromePrefs.getOrCreateLocalAiServerKey(this@TriggersActivity)
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(etHost)
            addView(etPort)
            addView(etKey)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "Local OpenAI Server Settings",
            message = "Server binds strictly to loopback (127.0.0.1) and requires this Bearer API key for /v1/* endpoints.",
            badge = "SERVER",
            iconRes = R.drawable.ic_lock,
            customView = box,
            primaryLabel = "Save & Restart",
            onPrimary = {
                val h = etHost.text.toString().trim().ifBlank { "127.0.0.1" }
                val port = etPort.text.toString().toIntOrNull()?.coerceIn(1024, 65535) ?: 11435
                ChromePrefs.setLocalAiServerHost(this, h)
                ChromePrefs.setLocalAiServerPort(this, port)
                val suppliedKey = etKey.text.toString().trim()
                if (suppliedKey.isNotBlank()) {
                    ChromePrefs.setLocalAiServerKey(this, suppliedKey)
                } else {
                    ChromePrefs.getOrCreateLocalAiServerKey(this)
                }
                if (ChromePrefs.isLocalAiServerEnabled(this) || LocalOpenAiServer.isRunning()) {
                    LocalOpenAiServer.restart(this)
                }
                val err = LocalOpenAiServer.lastError
                Toast.makeText(
                    this,
                    if (err.isNotBlank()) err else "Endpoint set to http://$h:$port/v1",
                    Toast.LENGTH_SHORT
                ).show()
                render()
            },
            secondaryLabel = "Cancel"
        )
    }

    private fun testHealthEndpoint(host: String, port: Int) {
        lifecycleScope.launch {
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = (URL("http://$host:$port/health").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 2500
                        readTimeout = 2500
                    }
                    val code = conn.responseCode
                    val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code in 200..299) "OK ($code): ${JSONObject(body).optString("enabledApis")} AI API(s) ready"
                    else "HTTP $code: $body"
                }.getOrElse { "Offline: ${it.message}" }
            }
            Toast.makeText(this@TriggersActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun makeIconAction(iconRes: Int, cd: String, onClick: () -> Unit): ImageButton =
        ImageButton(this).apply {
            setImageResource(iconRes)
            background = null
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@TriggersActivity, R.color.chrome_icon_tint))
            contentDescription = cd
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48))
            setOnClickListener { onClick() }
        }
}
