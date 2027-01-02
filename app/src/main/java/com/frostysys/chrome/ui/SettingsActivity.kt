package com.frostysys.chrome.ui

import android.app.role.RoleManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.model.SearchEngine
import com.frostysys.chrome.util.AdBlocker
import com.frostysys.chrome.util.ChromeUpdateInfo
import com.frostysys.chrome.util.ChromeUpdater
import com.frostysys.chrome.util.LogoHelper
import android.content.pm.PackageManager
import android.webkit.CookieManager
import android.widget.CheckBox
import com.frostysys.chrome.util.BackupInspection
import com.frostysys.chrome.util.BackupOptions
import com.frostysys.chrome.util.BackupRestoreManager
import com.frostysys.chrome.util.SitePermissionCatalog
import com.frostysys.chrome.util.SitePermissionEntry
import com.frostysys.chrome.util.ToolbarActionCatalog
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SCREEN = "extra_settings_screen"
        const val SCREEN_ROOT = "root"
        const val SCREEN_SEARCH_ENGINE = "search_engine"
        const val SCREEN_BROWSER_ENGINE = "browser_engine"
        const val SCREEN_PRIVACY = "privacy"
        const val SCREEN_SAFETY_CHECK = "safety_check"
        const val SCREEN_AUTOFILL = "autofill"
        const val SCREEN_TABS = "tabs"
        const val SCREEN_APPEARANCE = "appearance"
        const val SCREEN_ADDRESS_BAR = "address_bar"
        const val SCREEN_ADDRESS_SHORTCUT = "address_shortcut"
        const val SCREEN_STEROIDS = "steroids"
        const val SCREEN_STEROIDS_PERMISSIONS = "steroids_permissions"
        const val SCREEN_STEROIDS_PROVIDERS = "steroids_providers"
        const val SCREEN_ACCESSIBILITY = "accessibility"
        const val SCREEN_SITE_SETTINGS = "site_settings"
        const val SCREEN_ALL_SITES = "all_sites"
        const val SCREEN_SITE_DETAIL = "site_detail"
        const val SCREEN_BACKUP_RESTORE = "backup_restore"
        const val SCREEN_LANGUAGES = "languages"
        const val SCREEN_DOWNLOADS = "downloads"
        const val SCREEN_UPDATES = "updates"
        const val SCREEN_ABOUT = "about"
        const val SCREEN_LOGO = "logo_picker"
        const val SCREEN_STARTUP = "on_startup"
        const val SCREEN_PERFORMANCE = "performance"
    }

    private var selectedSiteHost: String = ""
    private var pendingSitePermCallback: ((Boolean) -> Unit)? = null
    private var pendingBackupOptions = BackupOptions()

    private val customLogoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val ok = LogoHelper.saveCustomLogoFromUri(this, uri)
            Toast.makeText(this, if (ok) "Custom logo saved!" else "Could not load selected image", Toast.LENGTH_SHORT).show()
            if (currentScreen() == SCREEN_LOGO || currentScreen() == SCREEN_APPEARANCE) renderCurrent()
        }
    }

    private val sitePermLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val granted = results.values.all { it }
        pendingSitePermCallback?.invoke(granted)
        pendingSitePermCallback = null
    }

    private var pendingBackupPassphrase: String = ""

    private val backupExportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@registerForActivityResult
        val pass = pendingBackupPassphrase
        pendingBackupPassphrase = ""
        BackupRestoreManager.exportToUri(this, uri, pendingBackupOptions, pass)
            .onSuccess { count ->
                val note = if (pass.isNotEmpty()) " (AES-256-GCM encrypted)" else ""
                Toast.makeText(this, "Backup saved ($count items exported)$note", Toast.LENGTH_LONG).show()
            }
            .onFailure { err ->
                Toast.makeText(this, "Backup failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
    }

    private val backupImportLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        BackupRestoreManager.inspectBackupOutcome(this, uri)
            .onSuccess { outcome ->
                when (outcome) {
                    is com.frostysys.chrome.util.BackupInspectOutcome.Ready -> showBackupImportDialog(outcome.inspection)
                    is com.frostysys.chrome.util.BackupInspectOutcome.PassphraseRequired -> showBackupDecryptDialog(outcome.rawEnvelope)
                }
            }
            .onFailure { err ->
                Toast.makeText(this, err.message ?: "Could not read backup file", Toast.LENGTH_LONG).show()
            }
    }

    private data class SearchEntry(
        val title: String,
        val summary: String,
        val targetScreen: String,
        val keywords: String = "",
        val parentLabel: String = "",
        val directAction: (() -> Unit)? = null
    )

    private val backStack = mutableListOf<String>()
    private var lastUpdateInfo: ChromeUpdateInfo? = null
    private var updateStatusText: String = "Tap \"Check for updates\" to query GitHub Pages / Releases."
    private var isCheckingUpdate: Boolean = false
    private lateinit var tvTitle: TextView
    private lateinit var searchBar: View
    private lateinit var etSearch: EditText
    private lateinit var btnClearSearch: ImageButton
    private lateinit var content: LinearLayout
    private lateinit var inflater: LayoutInflater

    private val searchIndex: List<SearchEntry> by lazy {
        listOf(
            // Top-level & Basics
            SearchEntry("Search engine", "Google, Brave, Bing, Yahoo!, DuckDuckGo", SCREEN_SEARCH_ENGINE, "search engine google brave bing yahoo duckduckgo default"),
            SearchEntry("Browser engine", "Switch between GeckoView and Android WebView", SCREEN_BROWSER_ENGINE, "browser engine geckoview gecko firefox webview switch"),
            SearchEntry("Default browser", "Set Chrome on Steroids as default browser", SCREEN_ROOT, "default browser role app", "Basics") { openDefaultBrowserChooser() },
            SearchEntry("Privacy and security", "Delete data, Ad blocker, HTTPS-First, Do Not Track, DNS", SCREEN_PRIVACY, "privacy security safe"),
            SearchEntry("Safety check", "Review browser protections and updates", SCREEN_SAFETY_CHECK, "safety check audit"),
            SearchEntry("Check for updates on startup", "Notify automatically when a new version is available", SCREEN_UPDATES, "auto check updates startup notify updater geckoview webview", "Updates & installer"),
            SearchEntry("Notifications", "System app notification settings", SCREEN_ROOT, "notifications alerts push", "Advanced") { openAppNotifications() },
            // Privacy toggles
            SearchEntry("Delete browsing data", "History, cookies, cache, AI chats", SCREEN_PRIVACY, "delete clear history cookies cache wipe", "Privacy & security") {
                UiAnimUtil.startSlideActivity(this, Intent(this, DeleteDataActivity::class.java))
            },
            SearchEntry("Ad & Tracker Blocker", "Block ads, trackers, and YouTube redirects", SCREEN_PRIVACY, "adblock ad blocker tracker shield youtube", "Privacy & security"),
            SearchEntry("Third-party cookies", "Allow or block cookies across websites", SCREEN_PRIVACY, "third party cookies tracking", "Privacy & security"),
            SearchEntry("Send \"Do Not Track\" request", "Include DNT header with HTTP requests", SCREEN_PRIVACY, "do not track dnt header", "Privacy & security"),
            SearchEntry("Preload pages", "Faster browsing and searching", SCREEN_PRIVACY, "preload prefetch speed", "Privacy & security"),
            SearchEntry("Lock Incognito tabs", "Require confirmation when switching back", SCREEN_PRIVACY, "lock incognito private biometric", "Privacy & security"),
            SearchEntry("Safe Browsing", "Enhanced, Standard, or No protection", SCREEN_PRIVACY, "safe browsing malware phishing enhanced", "Privacy & security"),
            SearchEntry("Always use secure connections", "Upgrade HTTP links to HTTPS automatically", SCREEN_PRIVACY, "https first ssl tls secure connections", "Privacy & security"),
            SearchEntry("Use secure DNS", "DNS-over-HTTPS resolver (Cloudflare, AdGuard, Quad9, Custom)", SCREEN_PRIVACY, "dns doh cloudflare adguard quad9 custom resolver", "Privacy & security") {
                showModernDnsSelector()
            },
            // Autofill
            SearchEntry("Autofill and passwords", "Save passwords and breach warnings", SCREEN_AUTOFILL, "autofill passwords credentials"),
            SearchEntry("Offer to save passwords", "Ask before saving website sign-ins", SCREEN_AUTOFILL, "save passwords login", "Autofill"),
            SearchEntry("Password breach warning", "Alert if a password appears in a known leak", SCREEN_AUTOFILL, "breach leak password warning", "Autofill"),
            // Tabs
            SearchEntry("Tabs and tab groups", "Inactive tabs archive and group auto-open", SCREEN_TABS, "tabs groups"),
            SearchEntry("Archive inactive tabs", "7, 14, 21 days or Never", SCREEN_TABS, "archive inactive tabs days", "Tabs"),
            SearchEntry("Auto-open tab groups", "Automatically show group view when switching", SCREEN_TABS, "auto open tab group", "Tabs"),
            // Appearance
            SearchEntry("Appearance", "Theme, logo, search bar, top bar slots, toolbar, homepage", SCREEN_APPEARANCE, "appearance ui look style"),
            SearchEntry("Theme", "System default, Light, or Dark mode", SCREEN_APPEARANCE, "theme dark light system mode", "Appearance"),
            SearchEntry("App logo & name", "Turbo Serum, Clean Turbine, custom image, launcher label", SCREEN_LOGO, "logo icon app name stealth chrome", "Appearance"),
            SearchEntry("Show search engine logo", "Display Google or engine logo on home screen", SCREEN_APPEARANCE, "search engine logo ntp home", "Appearance"),
            SearchEntry("Address bar position", "Top or Bottom placement", SCREEN_ADDRESS_BAR, "address bar top bottom url omnibox", "Appearance"),
            SearchEntry("Show tabs button on top bar", "Toggle top-bar tab counter visibility", SCREEN_APPEARANCE, "tabs button top bar hide show", "Appearance"),
            SearchEntry("Top bar left button slot", "Customize left top-bar button (default: Home)", SCREEN_APPEARANCE, "top bar left home downloads button slot customize live voice", "Appearance"),
            SearchEntry("Top bar Tabs button slot", "Assign any menu action, Live Voice Mode, or Hidden", SCREEN_APPEARANCE, "top bar tabs slot customize replace live voice", "Appearance"),
            SearchEntry("Top bar Share button slot", "Replace Share button with any action or Live Voice Mode", SCREEN_ADDRESS_SHORTCUT, "share button slot shortcut replace top bar live voice", "Appearance"),
            SearchEntry("Bottom toolbar", "Customize all 4 bottom buttons (default: Downloads, Steroids, New tab, Tabs)", SCREEN_APPEARANCE, "bottom toolbar navigation bar", "Appearance"),
            SearchEntry("Bottom bar button 1", "Customize first bottom button (default: Downloads)", SCREEN_APPEARANCE, "bottom bar slot 1 home downloads customize live voice", "Appearance"),
            SearchEntry("Bottom bar button 2", "Customize second bottom button (default: Ask Steroids)", SCREEN_APPEARANCE, "bottom bar slot 2 steroids ai customize live voice", "Appearance"),
            SearchEntry("Bottom bar button 3", "Customize third bottom button (default: New tab)", SCREEN_APPEARANCE, "bottom bar slot 3 new tab plus customize live voice", "Appearance"),
            SearchEntry("Bottom bar button 4", "Customize fourth bottom button (default: Tab switcher)", SCREEN_APPEARANCE, "bottom bar slot 4 tabs customize live voice", "Appearance"),
            SearchEntry("Show Steroids in toolbar", "Quick AI assistant button in bottom bar", SCREEN_APPEARANCE, "steroids button toolbar ai", "Appearance"),
            SearchEntry("Pull down to reload", "Swipe down at top of page to refresh (disable if unwanted)", SCREEN_APPEARANCE, "pull down to refresh reload swipe scroll up top disable", "Appearance"),
            SearchEntry("Homepage", "Enable or disable custom homepage URL", SCREEN_APPEARANCE, "homepage home url", "Appearance"),
            SearchEntry("Run setup wizard again", "Re-open onboarding setup flow", SCREEN_APPEARANCE, "setup wizard onboarding welcome", "Appearance") {
                startActivity(Intent(this, SetupWizardActivity::class.java))
            },
            // Steroids AI
            SearchEntry("Steroids in Chrome", "Free AI router, Sandbase, Gemini, Custom OpenAI, .stra", SCREEN_STEROIDS, "steroids ai assistant chat"),
            SearchEntry("Enable AI features", "Turn Steroids AI & Voice Agent on or off globally", SCREEN_STEROIDS, "enable disable ai slop toggle off on", "Steroids"),
            SearchEntry("Volume button voice trigger", "Double-tap or hold Volume button to launch Voice Agent", SCREEN_STEROIDS, "volume button trigger voice agent", "Steroids"),
            SearchEntry("Triggers & AI API bridge", "Record website automation (.str) and local OpenAI API (.stra)", SCREEN_STEROIDS, "triggers automation str stra local openai api server bridge", "Steroids") {
                UiAnimUtil.startSlideActivity(this, Intent(this, TriggersActivity::class.java))
            },
            SearchEntry("Share current tab by default", "Attach active page text when opening Steroids", SCREEN_STEROIDS_PERMISSIONS, "share current tab context attach", "AI Permissions"),
            SearchEntry("Save voice assistant history", "Keep voice commands & replies in AI chat history", SCREEN_STEROIDS_PERMISSIONS, "save voice history chat", "AI Permissions"),
            SearchEntry("Auto-listen after speaking", "Automatically re-open mic after TTS reply finishes", SCREEN_STEROIDS_PERMISSIONS, "auto listen mic hands free continuous tts voice", "AI Permissions"),
            SearchEntry("Hide speech box while speaking", "Hide your live speech box while talking (AI replies still show)", SCREEN_STEROIDS_PERMISSIONS, "hide speech box speaking transcript user voice overlay", "AI Permissions"),
            SearchEntry("Hide AI text display entirely", "Keep voice replies audio-only without showing text cards", SCREEN_STEROIDS_PERMISSIONS, "hide text voice only audio no card transcript ai", "AI Permissions"),
            SearchEntry("Microphone permission", "Allow voice prompts inside Steroids", SCREEN_STEROIDS_PERMISSIONS, "mic microphone audio voice", "AI Permissions"),
            SearchEntry("Precise location", "Allow location context for local queries", SCREEN_STEROIDS_PERMISSIONS, "location gps local", "AI Permissions"),
            SearchEntry("AI providers & API keys", "Kilo, OVHcloud, Pollinations, AI Horde, Sandbase, Gemini, Custom", SCREEN_STEROIDS_PROVIDERS, "providers api keys kilo ovh pollinations horde sandbase gemini openai byok"),
            SearchEntry("AI usage logs", "Inspect recent AI requests and latencies", SCREEN_STEROIDS, "logs usage diagnostics latency", "Steroids") { showUsageLogsDialog() },
            SearchEntry("Reset router metrics", "Clear latency and failure cooldown stats", SCREEN_STEROIDS, "reset metrics cooldown stats", "Steroids"),
            // Accessibility
            SearchEntry("Accessibility", "Default zoom slider, force zoom, simplified view", SCREEN_ACCESSIBILITY, "accessibility zoom font text size"),
            SearchEntry("Default zoom", "Scale page text from 50% to 200%", SCREEN_ACCESSIBILITY, "default zoom slider text scale percent", "Accessibility"),
            SearchEntry("Show zoom option in main menu", "Quick zoom row inside three-dot menu", SCREEN_ACCESSIBILITY, "zoom menu overflow", "Accessibility"),
            SearchEntry("Force enable zoom", "Override website zoom restrictions", SCREEN_ACCESSIBILITY, "force zoom pinch", "Accessibility"),
            SearchEntry("Simplified view for web pages", "Reader-friendly formatting option", SCREEN_ACCESSIBILITY, "simplified reader mode view", "Accessibility"),
            // Site settings
            SearchEntry("Site settings", "All sites, 17 permissions, content settings, auto-remove", SCREEN_SITE_SETTINGS, "site settings permissions all sites"),
            SearchEntry("All sites", "Browse stored cookies, site data, and per-site permissions", SCREEN_ALL_SITES, "all sites cookies storage delete reset", "Site settings"),
            SearchEntry("JavaScript", "Allow or block JavaScript execution", SCREEN_SITE_SETTINGS, "javascript js script", "Site settings"),
            SearchEntry("Block pop-ups and redirects", "Prevent unwanted pop-up tabs", SCREEN_SITE_SETTINGS, "popups pop-ups redirects block", "Site settings"),
            SearchEntry("Desktop site by default", "Request full desktop version of sites", SCREEN_SITE_SETTINGS, "desktop site user agent pc", "Site settings"),
            SearchEntry("Dark theme for websites", "Apply dark styling when supported", SCREEN_SITE_SETTINGS, "dark theme websites force dark", "Site settings"),
            SearchEntry("Backup & restore", "Export or import .data backups across editions", SCREEN_BACKUP_RESTORE, "backup restore export import data bookmarks cookies history"),
            // Languages & Downloads
            SearchEntry("Languages", "Preferred browsing languages", SCREEN_LANGUAGES, "languages locale"),
            SearchEntry("Offer to send pages in other languages", "Google Translate wrapper", SCREEN_LANGUAGES, "translate translation language", "Languages"),
            SearchEntry("Downloads", "Download location and prompts", SCREEN_DOWNLOADS, "downloads files"),
            SearchEntry("Ask where to save files", "Prompt before downloading files", SCREEN_DOWNLOADS, "ask download location save prompt", "Downloads"),
            // Updates, Startup, Performance & About
            SearchEntry("On startup", "New tab page, continue where you left off, or specific pages", SCREEN_STARTUP, "startup pages launch restore tabs open", "Advanced"),
            SearchEntry("Performance", "Memory Saver and preload pages", SCREEN_PERFORMANCE, "performance memory saver preload speed", "Advanced"),
            SearchEntry("Updates & installer", "Check GitHub Releases, verify SHA-256, install APK", SCREEN_UPDATES, "updates installer apk github sha256"),
            SearchEntry("Check for updates", "Query update.json and GitHub Releases API", SCREEN_UPDATES, "check updates latest version", "Updates"),
            SearchEntry("About Chrome", "Version v${BuildConfig.VERSION_NAME}, build ${BuildConfig.VERSION_CODE}, GPL-3.0", SCREEN_ABOUT, "about version build device info license")
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        UiAnimUtil.applySystemBarInsets(findViewById(R.id.settingsRoot))

        inflater = LayoutInflater.from(this)
        tvTitle = findViewById(R.id.tvSettingsTitle)
        searchBar = findViewById(R.id.settingsSearchBar)
        etSearch = findViewById(R.id.etSettingsSearch)
        btnClearSearch = findViewById(R.id.btnSettingsSearchClear)
        content = findViewById(R.id.settingsContent)

        findViewById<ImageButton>(R.id.btnSettingsBack).setOnClickListener { navigateBack() }
        findViewById<ImageButton>(R.id.btnSettingsHelp).setOnClickListener {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.parse(ToolbarActionCatalog.HELP_DOCS_URL)
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
        }

        btnClearSearch.setOnClickListener { etSearch.setText("") }
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                val q = s?.toString().orEmpty()
                btnClearSearch.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
                if (currentScreen() == SCREEN_ROOT) renderRoot(q)
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { navigateBack() }
        })

        val initial = intent.getStringExtra(EXTRA_SCREEN)
            ?: com.frostysys.chrome.util.AppIntents.parseSettingsScreenFromUri(intent?.data)
            ?: SCREEN_ROOT
        backStack.add(initial)
        renderCurrent()
    }

    override fun onResume() {
        super.onResume()
        if (currentScreen() == SCREEN_ROOT && etSearch.text.isNullOrBlank()) {
            renderCurrent()
        }
    }

    private fun currentScreen(): String = backStack.lastOrNull() ?: SCREEN_ROOT

    private fun pushScreen(screen: String) {
        if (currentScreen() == screen) return
        backStack.add(screen)
        content.translationX = 80f
        content.alpha = 0.2f
        renderCurrent()
        content.animate().translationX(0f).alpha(1f).setDuration(190L).start()
    }

    private fun navigateBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
            content.translationX = -60f
            content.alpha = 0.2f
            renderCurrent()
            content.animate().translationX(0f).alpha(1f).setDuration(170L).start()
        } else {
            UiAnimUtil.finishWithSlide(this)
        }
    }

    private fun renderCurrent() {
        content.removeAllViews()
        val screen = currentScreen()
        searchBar.visibility = if (screen == SCREEN_ROOT) View.VISIBLE else View.GONE
        when (screen) {
            SCREEN_ROOT -> renderRoot(etSearch.text.toString())
            SCREEN_SEARCH_ENGINE -> renderSearchEngine()
            SCREEN_BROWSER_ENGINE -> renderBrowserEngine()
            SCREEN_PRIVACY -> renderPrivacy()
            SCREEN_SAFETY_CHECK -> renderSafetyCheck()
            SCREEN_AUTOFILL -> renderAutofill()
            SCREEN_TABS -> renderTabsSettings()
            SCREEN_APPEARANCE -> renderAppearance()
            SCREEN_ADDRESS_BAR -> renderAddressBar()
            SCREEN_ADDRESS_SHORTCUT -> renderAddressShortcut()
            SCREEN_STEROIDS -> renderSteroids()
            SCREEN_STEROIDS_PERMISSIONS -> renderSteroidsPermissions()
            SCREEN_STEROIDS_PROVIDERS -> renderSteroidsProviders()
            SCREEN_ACCESSIBILITY -> renderAccessibility()
            SCREEN_SITE_SETTINGS -> renderSiteSettings()
            SCREEN_ALL_SITES -> renderAllSites()
            SCREEN_SITE_DETAIL -> renderSiteDetail(selectedSiteHost)
            SCREEN_BACKUP_RESTORE -> renderBackupRestore()
            SCREEN_LANGUAGES -> renderLanguages()
            SCREEN_DOWNLOADS -> renderDownloadsSettings()
            SCREEN_UPDATES -> renderUpdates()
            SCREEN_ABOUT -> renderAbout()
            SCREEN_LOGO -> renderLogoPicker()
            SCREEN_STARTUP -> renderStartup()
            SCREEN_PERFORMANCE -> renderPerformance()
        }
    }

    // ── Helper Builders for Chrome M3 Segmented Grouped Cards ─────────────────────────────────
    private fun addSection(title: String) {
        val tv = inflater.inflate(R.layout.item_settings_section, content, false) as TextView
        tv.text = title
        content.addView(tv)
    }

    private fun bgForPos(idx: Int, count: Int): Int = when {
        count <= 1 -> R.drawable.bg_settings_item_single
        idx == 0 -> R.drawable.bg_settings_item_top
        idx == count - 1 -> R.drawable.bg_settings_item_bottom
        else -> R.drawable.bg_settings_item_mid
    }

    private fun addRow(
        idx: Int,
        total: Int,
        title: String,
        summary: String? = null,
        iconRes: Int? = null,
        tintIcon: Boolean = true,
        badge: String? = null,
        showChevron: Boolean = false,
        checked: Boolean? = null,
        radioChecked: Boolean? = null,
        onToggle: ((Boolean) -> Unit)? = null,
        onClick: (() -> Unit)? = null
    ) {
        val v = inflater.inflate(R.layout.item_settings_row, content, false)
        v.setBackgroundResource(bgForPos(idx, total))
        v.findViewById<TextView>(R.id.tvSettingTitle).text = title
        val tvSum = v.findViewById<TextView>(R.id.tvSettingSummary)
        if (!summary.isNullOrBlank()) {
            tvSum.text = summary
            tvSum.visibility = View.VISIBLE
        }
        val ivIcon = v.findViewById<ImageView>(R.id.ivSettingIcon)
        if (iconRes != null) {
            if (tintIcon) {
                ivIcon.imageTintList = ContextCompat.getColorStateList(this, R.color.chrome_icon_tint)
            } else {
                ivIcon.imageTintList = null
            }
            ivIcon.setImageResource(iconRes)
            ivIcon.visibility = View.VISIBLE
        }
        val tvBadge = v.findViewById<TextView>(R.id.tvSettingBadge)
        if (!badge.isNullOrBlank()) {
            tvBadge.text = badge
            tvBadge.visibility = View.VISIBLE
        }
        v.findViewById<View>(R.id.ivSettingChevron).visibility = if (showChevron) View.VISIBLE else View.GONE

        val rb = v.findViewById<RadioButton>(R.id.rbSetting)
        if (radioChecked != null) {
            rb.visibility = View.VISIBLE
            rb.isChecked = radioChecked
        }

        val sw = v.findViewById<MaterialSwitch>(R.id.swSetting)
        if (checked != null && onToggle != null) {
            sw.visibility = View.VISIBLE
            sw.isChecked = checked
            v.setOnClickListener {
                val next = !sw.isChecked
                sw.isChecked = next
                onToggle(next)
            }
        } else {
            v.setOnClickListener { onClick?.invoke() }
        }
        content.addView(v)
    }

    // ── ROOT SETTINGS ─────────────────────────────────────────────────────────────────────────
    private fun renderRoot(rawQuery: String) {
        tvTitle.setText(R.string.settings)
        val q = rawQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
            val hits = searchIndex.filter { entry ->
                val hay = "${entry.title} ${entry.summary} ${entry.keywords} ${entry.parentLabel}".lowercase()
                tokens.all { hay.contains(it) }
            }
            addSection("Matching settings (${hits.size})")
            if (hits.isEmpty()) {
                addRow(0, 1, "No matching settings", "Try searching for a toggle like \"adblock\", \"zoom\", \"dns\", or \"auto-listen\"")
            } else {
                hits.forEachIndexed { idx, entry ->
                    val badgeText = entry.parentLabel.takeIf { it.isNotBlank() }
                    addRow(idx, hits.size, entry.title, entry.summary, badge = badgeText, showChevron = true) {
                        val action = entry.directAction
                        if (action != null) {
                            action()
                        } else {
                            etSearch.setText("")
                            pushScreen(entry.targetScreen)
                        }
                    }
                }
            }
            return
        }

        if (!isDefaultBrowser() && !ChromePrefs.isDefaultBrowserCardDismissed(this)) {
            val card = inflater.inflate(R.layout.item_default_browser_card, content, false)
            card.findViewById<ImageButton>(R.id.btnDismissDefaultBrowser).setOnClickListener {
                ChromePrefs.setDefaultBrowserCardDismissed(this, true)
                renderCurrent()
            }
            card.findViewById<MaterialButton>(R.id.btnOpenDefaultBrowserSettings).setOnClickListener {
                openDefaultBrowserChooser()
            }
            content.addView(card)
        }

        addSection("Basics")
        addRow(0, 6, "Search engine", ChromePrefs.getSearchEngine(this).displayName, R.drawable.ic_search, showChevron = true) { pushScreen(SCREEN_SEARCH_ENGINE) }
        addRow(1, 6, "Browser engine", com.frostysys.chrome.engine.BrowserEngineManager.activeEngineLabel(this), R.drawable.ic_globe, showChevron = true) { pushScreen(SCREEN_BROWSER_ENGINE) }
        addRow(2, 6, "Privacy and security", "Ad blocker, HTTPS-First, browsing data", R.drawable.ic_lock, showChevron = true) { pushScreen(SCREEN_PRIVACY) }
        addRow(3, 6, "Safety check", "Your browser looks good", R.drawable.ic_check_circle, showChevron = true) { pushScreen(SCREEN_SAFETY_CHECK) }
        addRow(4, 6, "Default browser", if (isDefaultBrowser()) "Chrome on Steroids is your default" else "Set Chrome on Steroids as default", R.drawable.ic_globe, showChevron = true) { openDefaultBrowserChooser() }
        addRow(5, 6, "Autofill and passwords", "Password options & breach alerts", R.drawable.ic_info, showChevron = true) { pushScreen(SCREEN_AUTOFILL) }

        addSection("Advanced")
        addRow(0, 13, "On startup", when (ChromePrefs.getStartupMode(this)) {
            ChromePrefs.STARTUP_NTP -> "Open the new tab page"
            ChromePrefs.STARTUP_SPECIFIC -> "Open specific pages (${ChromePrefs.getStartupUrls(this).size})"
            else -> "Continue where you left off"
        }, R.drawable.ic_refresh, showChevron = true) { pushScreen(SCREEN_STARTUP) }
        addRow(1, 13, "Performance", if (ChromePrefs.isMemorySaverEnabled(this)) "Memory Saver on" else "Standard memory", R.drawable.ic_tune, showChevron = true) { pushScreen(SCREEN_PERFORMANCE) }
        addRow(2, 13, "Tabs and tab groups", "Auto-archive after ${ChromePrefs.getInactiveTabDays(this)} days", R.drawable.ic_tab_groups, showChevron = true) { pushScreen(SCREEN_TABS) }
        addRow(3, 13, "Notifications", "System app notification settings", R.drawable.ic_info, showChevron = true) { openAppNotifications() }
        addRow(4, 13, "Appearance", "Theme, address bar, toolbar, homepage", R.drawable.ic_edit, showChevron = true) { pushScreen(SCREEN_APPEARANCE) }
        addRow(5, 13, "Steroids in Chrome", SteroidsAiRouter.getActiveRoutingSummary(this), R.drawable.ic_steroids, badge = "AI", showChevron = true) { pushScreen(SCREEN_STEROIDS) }
        addRow(6, 13, "Accessibility", "Default zoom ${ChromePrefs.getDefaultZoomPercent(this)}%", R.drawable.ic_tune, showChevron = true) { pushScreen(SCREEN_ACCESSIBILITY) }
        addRow(7, 13, "Site settings", "All sites, permissions, cookies, pop-ups", R.drawable.ic_settings, showChevron = true) { pushScreen(SCREEN_SITE_SETTINGS) }
        addRow(8, 13, "Backup & restore", "Export or import .data backups across editions", R.drawable.ic_folder, showChevron = true) { pushScreen(SCREEN_BACKUP_RESTORE) }
        addRow(9, 13, "Languages", ChromePrefs.getPreferredLanguages(this).firstOrNull(), R.drawable.ic_translate, showChevron = true) { pushScreen(SCREEN_LANGUAGES) }
        addRow(10, 13, "Downloads", "Manage downloaded files", R.drawable.ic_download, showChevron = true) { pushScreen(SCREEN_DOWNLOADS) }
        addRow(11, 13, "Updates & installer", "Check for new APK builds & verify SHA-256", R.drawable.ic_download_done, badge = if (lastUpdateInfo?.isUpdateAvailable == true) "NEW" else null, showChevron = true) { pushScreen(SCREEN_UPDATES) }
        addRow(12, 13, "About Chrome", "Chrome on Steroids v${BuildConfig.VERSION_NAME}", R.drawable.ic_info, showChevron = true) { pushScreen(SCREEN_ABOUT) }
    }

    private fun renderStartup() {
        tvTitle.text = "On startup"
        val mode = ChromePrefs.getStartupMode(this)
        addSection("When Chrome on Steroids opens")
        addRow(0, 3, "Open the new tab page", "Start fresh with the New Tab page", R.drawable.ic_plus_box, radioChecked = mode == ChromePrefs.STARTUP_NTP) {
            ChromePrefs.setStartupMode(this, ChromePrefs.STARTUP_NTP)
            renderCurrent()
        }
        addRow(1, 3, "Continue where you left off", "Restore previously open tabs", R.drawable.ic_history, radioChecked = mode == ChromePrefs.STARTUP_CONTINUE) {
            ChromePrefs.setStartupMode(this, ChromePrefs.STARTUP_CONTINUE)
            renderCurrent()
        }
        val urls = ChromePrefs.getStartupUrls(this)
        addRow(2, 3, "Open a specific page or set of pages", if (urls.isEmpty()) "No pages configured yet" else urls.joinToString(", "), R.drawable.ic_globe, radioChecked = mode == ChromePrefs.STARTUP_SPECIFIC) {
            ChromePrefs.setStartupMode(this, ChromePrefs.STARTUP_SPECIFIC)
            renderCurrent()
        }
        addSection("Startup pages")
        addRow(0, 1, "Edit startup URLs", "One URL per line (${urls.size} saved)", R.drawable.ic_edit, showChevron = true) {
            val input = SteroidsExpressiveDialog.makePillInput(
                this,
                "https://example.com",
                urls.joinToString("\n"),
                singleLine = false
            ).apply { minLines = 3 }
            SteroidsExpressiveDialog.show(
                context = this,
                title = "Startup pages",
                message = "Enter one URL per line.",
                badge = "STARTUP",
                iconRes = R.drawable.ic_edit,
                customView = input,
                primaryLabel = "Save",
                onPrimary = {
                    val list = input.text.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }
                    ChromePrefs.setStartupUrls(this, list)
                    if (list.isNotEmpty()) ChromePrefs.setStartupMode(this, ChromePrefs.STARTUP_SPECIFIC)
                    renderCurrent()
                },
                secondaryLabel = "Cancel"
            )
        }
    }

    private fun renderPerformance() {
        tvTitle.text = "Performance"
        addSection("Memory")
        addRow(
            0, 1,
            "Memory Saver",
            "Hibernate inactive tabs to free up RAM while keeping them in your tab strip",
            R.drawable.ic_tune,
            checked = ChromePrefs.isMemorySaverEnabled(this),
            onToggle = { ChromePrefs.setMemorySaverEnabled(this, it) }
        )
        addSection("Speed")
        addRow(
            0, 1,
            "Preload pages",
            "Preload likely next pages for faster browsing",
            R.drawable.ic_refresh,
            checked = ChromePrefs.isPreloadPagesEnabled(this),
            onToggle = { ChromePrefs.setPreloadPagesEnabled(this, it) }
        )
    }

    // ── BASICS SUB-PAGES ──────────────────────────────────────────────────────────────────────
    private fun renderSearchEngine() {
        tvTitle.text = "Search engine"
        addSection("Search engine used in the address bar")
        val current = ChromePrefs.getSearchEngine(this)
        val engines = SearchEngine.entries
        engines.forEachIndexed { idx, eng ->
            addRow(idx, engines.size, eng.displayName, eng.domain, iconRes = LogoHelper.getSearchEngineIconRes(eng), tintIcon = false, radioChecked = eng == current) {
                ChromePrefs.setSearchEngine(this, eng)
                renderCurrent()
            }
        }
    }

    private fun renderBrowserEngine() {
        tvTitle.text = "Browser engine"
        val geckoAvailable = com.frostysys.chrome.engine.BrowserEngineManager.isGeckoAvailableOnDevice()
        val unavailableReason = com.frostysys.chrome.engine.BrowserEngineManager.unavailableReason()
        val currentId = com.frostysys.chrome.engine.BrowserEngineManager.activeEngineId(this)

        addSection("Rendering engine")
        val geckoSubtitle = if (geckoAvailable) {
            "Mozilla GeckoView ${BuildConfig.GECKOVIEW_VERSION.substringBefore('.')} — native WebExtensions, default on Android 8.0+"
        } else {
            unavailableReason ?: "Unavailable on this build or Android version"
        }
        addRow(
            0, 2,
            "GeckoView",
            geckoSubtitle,
            R.drawable.ic_globe,
            radioChecked = currentId == com.frostysys.chrome.engine.BrowserEngineManager.ENGINE_GECKO
        ) {
            if (!geckoAvailable) {
                Toast.makeText(this, unavailableReason ?: "GeckoView unavailable", Toast.LENGTH_LONG).show()
                return@addRow
            }
            ChromePrefs.setBrowserEngine(this, com.frostysys.chrome.engine.BrowserEngineManager.ENGINE_GECKO)
            Toast.makeText(this, "Switched to GeckoView — tabs will reload on return", Toast.LENGTH_SHORT).show()
            renderCurrent()
        }
        addRow(
            1, 2,
            "Android WebView",
            "System Chromium WebView — lightweight, full Android 6.0+ compatibility & legacy extension host",
            R.drawable.ic_settings,
            radioChecked = currentId == com.frostysys.chrome.engine.BrowserEngineManager.ENGINE_WEBVIEW
        ) {
            ChromePrefs.setBrowserEngine(this, com.frostysys.chrome.engine.BrowserEngineManager.ENGINE_WEBVIEW)
            Toast.makeText(this, "Switched to Android WebView — tabs will reload on return", Toast.LENGTH_SHORT).show()
            renderCurrent()
        }

        addSection("Build & compatibility")
        val flavorLabel = if (BuildConfig.HAS_GECKOVIEW) "GeckoView + WebView build" else "WebView-only build"
        addRow(0, 2, "Build variant", flavorLabel, R.drawable.ic_info)
        addRow(
            1, 2,
            "Active engine",
            com.frostysys.chrome.engine.BrowserEngineManager.activeEngineLabel(this),
            R.drawable.ic_check_circle
        )
    }

    private fun renderPrivacy() {
        tvTitle.text = "Privacy and security"
        addSection("Controls")
        addRow(0, 9, "Delete browsing data", "History, cookies, cache, AI chats", R.drawable.ic_delete, showChevron = true) {
            UiAnimUtil.startSlideActivity(this, Intent(this, DeleteDataActivity::class.java))
        }
        addRow(1, 9, "Ad & Tracker Blocker", "Blocked ${AdBlocker.getBlockedCount()} trackers this session", checked = ChromePrefs.isAdBlockEnabled(this), onToggle = {
            ChromePrefs.setAdBlockEnabled(this, it)
            com.frostysys.chrome.engine.BrowserEngineManager.pushFeatureConfig(this)
        })
        addRow(2, 9, "Third-party cookies", "Allow cookies across sites", checked = ChromePrefs.isThirdPartyCookiesEnabled(this), onToggle = { ChromePrefs.setThirdPartyCookiesEnabled(this, it) })
        addRow(3, 9, "Send \"Do Not Track\" request", "Include DNT header with requests", checked = ChromePrefs.isDoNotTrackEnabled(this), onToggle = { ChromePrefs.setDoNotTrackEnabled(this, it) })
        addRow(4, 9, "Preload pages", "Faster browsing and searching", checked = ChromePrefs.isPreloadPagesEnabled(this), onToggle = { ChromePrefs.setPreloadPagesEnabled(this, it) })
        addRow(5, 9, "Lock Incognito tabs", "Require confirmation when switching back", checked = ChromePrefs.isLockIncognitoEnabled(this), onToggle = { ChromePrefs.setLockIncognitoEnabled(this, it) })
        addRow(6, 9, "Safe Browsing", ChromePrefs.getSafeBrowsingMode(this), showChevron = true) {
            val modes = listOf("Enhanced protection", "Standard protection", "No protection")
            SteroidsExpressiveDialog.showSingleChoice(
                context = this,
                title = "Safe Browsing",
                badge = "SECURITY",
                iconRes = R.drawable.ic_lock,
                options = modes,
                selectedIndex = modes.indexOf(ChromePrefs.getSafeBrowsingMode(this))
            ) { w ->
                ChromePrefs.setSafeBrowsingMode(this, modes[w])
                renderCurrent()
            }
        }
        addRow(7, 9, "Always use secure connections", "Upgrade HTTP links to HTTPS", checked = ChromePrefs.isHttpsFirstEnabled(this), onToggle = { ChromePrefs.setHttpsFirstEnabled(this, it) })
        addRow(8, 9, "Use secure DNS", com.frostysys.chrome.util.DnsCatalog.find(ChromePrefs.getSecureDnsMode(this)).name, R.drawable.ic_dns, showChevron = true) {
            showModernDnsSelector()
        }
    }

    private fun showModernDnsSelector() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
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
                bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 14)
            }
        })
        root.addView(TextView(this).apply {
            text = "Secure DNS (DoH)"
            textSize = 20f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "Choose an encrypted resolver with optional ad, malware, or family filtering."
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, UiAnimUtil.dp(this, 4), 0, UiAnimUtil.dp(this, 12))
        })

        val currentId = ChromePrefs.getSecureDnsMode(this)
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        com.frostysys.chrome.util.DnsCatalog.PROVIDERS.forEach { opt ->
            val selected = opt.id.equals(currentId, true) || opt.name.equals(currentId, true)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(if (selected) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
                val cp = UiAnimUtil.dp(this, 14)
                setPadding(cp, UiAnimUtil.dp(this, 12), cp, UiAnimUtil.dp(this, 12))
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 8) }
                setOnClickListener {
                    if (opt.id == "Custom") {
                        SteroidsExpressiveDialog.showInput(
                            context = this@SettingsActivity,
                            title = "Custom DoH Endpoint",
                            badge = "DNS",
                            iconRes = R.drawable.ic_dns,
                            hint = "https://dns.example.com/dns-query",
                            initialValue = ChromePrefs.getCustomDnsUrl(this@SettingsActivity),
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
                            positiveLabel = "Save",
                            negativeLabel = "Cancel"
                        ) { raw ->
                            val url = raw?.trim().orEmpty()
                            if (url.isEmpty()) return@showInput
                            if (url.startsWith("https://")) {
                                ChromePrefs.setCustomDnsUrl(this@SettingsActivity, url)
                                ChromePrefs.setSecureDnsMode(this@SettingsActivity, "Custom")
                                com.frostysys.chrome.util.SecureDnsResolver.clearCache()
                                Toast.makeText(this@SettingsActivity, "Custom DoH enabled", Toast.LENGTH_SHORT).show()
                                sheet.dismiss()
                                renderCurrent()
                            } else {
                                Toast.makeText(this@SettingsActivity, "Enter a valid https:// DoH URL", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        ChromePrefs.setSecureDnsMode(this@SettingsActivity, opt.id)
                        com.frostysys.chrome.util.SecureDnsResolver.clearCache()
                        Toast.makeText(this@SettingsActivity, "DNS set to ${opt.name}", Toast.LENGTH_SHORT).show()
                        sheet.dismiss()
                        renderCurrent()
                    }
                }
            }
            val tc = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(TextView(this).apply {
                text = opt.name
                textSize = 14.5f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
            })
            val badge = TextView(this).apply {
                text = opt.badge
                textSize = 10.5f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_pill_glass)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor(opt.badgeColorHex))
                setPadding(UiAnimUtil.dp(this, 7), UiAnimUtil.dp(this, 2), UiAnimUtil.dp(this, 7), UiAnimUtil.dp(this, 2))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = UiAnimUtil.dp(this@SettingsActivity, 8)
                }
            }
            titleRow.addView(badge)
            tc.addView(titleRow)
            tc.addView(TextView(this).apply {
                text = if (opt.id == "Custom" && ChromePrefs.getCustomDnsUrl(this@SettingsActivity).isNotBlank()) {
                    ChromePrefs.getCustomDnsUrl(this@SettingsActivity)
                } else opt.subtitle
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
                setPadding(0, UiAnimUtil.dp(this, 2), 0, 0)
            })
            card.addView(tc)
            if (selected) {
                card.addView(ImageView(this).apply {
                    setImageResource(R.drawable.ic_check_circle)
                    imageTintList = ColorStateList.valueOf(Color.parseColor("#22D3EE"))
                    layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 20), UiAnimUtil.dp(this, 20))
                })
            }
            listCol.addView(card)
        }

        val scroll = android.widget.ScrollView(this).apply {
            addView(listCol)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.56f).toInt()
            )
        }
        root.addView(scroll)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = UiAnimUtil.dp(this@SettingsActivity, 12) }
        }
        val tvTestStatus = TextView(this).apply {
            text = "Test active DoH"
            textSize = 13f
            paint.isFakeBoldText = true
            setTextColor(Color.parseColor("#22D3EE"))
            setBackgroundResource(R.drawable.bg_cosmic_card)
            gravity = Gravity.CENTER
            minimumHeight = UiAnimUtil.dp(this, 44)
            setPadding(UiAnimUtil.dp(this, 12), 0, UiAnimUtil.dp(this, 12), 0)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiAnimUtil.dp(this@SettingsActivity, 8)
            }
            setOnClickListener {
                text = "Testing…"
                lifecycleScope.launch {
                    val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.frostysys.chrome.util.SecureDnsResolver.testResolver(this@SettingsActivity)
                    }
                    text = if (res.ok) "✓ ${res.latencyMs}ms" else "✗ Failed"
                    Toast.makeText(this@SettingsActivity, "${res.resolverName}: ${res.detail}", Toast.LENGTH_LONG).show()
                }
            }
        }
        val btnSysDns = TextView(this).apply {
            text = "System Private DNS"
            textSize = 13f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_cosmic_card)
            gravity = Gravity.CENTER
            minimumHeight = UiAnimUtil.dp(this, 44)
            setPadding(UiAnimUtil.dp(this, 12), 0, UiAnimUtil.dp(this, 12), 0)
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                }.onFailure {
                    Toast.makeText(this@SettingsActivity, "Open Android Settings → Network → Private DNS", Toast.LENGTH_LONG).show()
                }
            }
        }
        actionRow.addView(tvTestStatus)
        actionRow.addView(btnSysDns)
        root.addView(actionRow)

        sheet.setContentView(root)
        UiAnimUtil.configureExpandableBottomSheet(sheet, scroll)
        sheet.show()
    }

    private fun renderSafetyCheck() {
        tvTitle.text = "Safety check"
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_safety_good)
            val p = UiAnimUtil.dp(this, 18)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiAnimUtil.dp(this@SettingsActivity, 8)
                bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 14)
            }
        }
        val iv = ImageView(this).apply {
            setImageResource(R.drawable.ic_check_circle)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_green))
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = UiAnimUtil.dp(this@SettingsActivity, 14)
            }
        }
        textCol.addView(TextView(this).apply {
            text = "Your browser looks good"
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_green))
            textSize = 18f
            paint.isFakeBoldText = true
        })
        textCol.addView(TextView(this).apply {
            text = "Chrome on Steroids is protecting your browsing session"
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_secondary))
            textSize = 13f
        })
        banner.addView(iv, LinearLayout.LayoutParams(UiAnimUtil.dp(banner, 28), UiAnimUtil.dp(banner, 28)))
        banner.addView(textCol)
        content.addView(banner)

        addRow(0, 4, "Updates", "Chrome on Steroids v${BuildConfig.VERSION_NAME} is up to date", R.drawable.ic_check_circle)
        addRow(1, 4, "Safe Browsing", ChromePrefs.getSafeBrowsingMode(this), R.drawable.ic_lock, showChevron = true) { pushScreen(SCREEN_PRIVACY) }
        addRow(2, 4, "Ad & Tracker Blocker", if (ChromePrefs.isAdBlockEnabled(this)) "Active — blocking trackers" else "Paused", R.drawable.ic_check_circle, showChevron = true) { pushScreen(SCREEN_PRIVACY) }
        addRow(3, 4, "HTTPS-First", if (ChromePrefs.isHttpsFirstEnabled(this)) "Enabled" else "Off", R.drawable.ic_lock, showChevron = true) { pushScreen(SCREEN_PRIVACY) }
    }

    private fun renderAutofill() {
        tvTitle.text = "Autofill and passwords"
        addSection("Passwords")
        addRow(0, 2, "Offer to save passwords", "Ask before saving website sign-ins", checked = ChromePrefs.isSavePasswordsEnabled(this), onToggle = { ChromePrefs.setSavePasswordsEnabled(this, it) })
        addRow(1, 2, "Password breach warning", "Alert if a password appears in a known leak", checked = ChromePrefs.isPasswordBreachWarningEnabled(this), onToggle = { ChromePrefs.setPasswordBreachWarningEnabled(this, it) })
    }

    // ── ADVANCED SUB-PAGES ────────────────────────────────────────────────────────────────────
    private fun renderTabsSettings() {
        tvTitle.text = "Tabs and tab groups"
        addSection("Tab management")
        addRow(0, 2, "Archive inactive tabs", "After ${ChromePrefs.getInactiveTabDays(this)} days", showChevron = true) {
            val opts = listOf("7 days", "14 days", "21 days", "Never")
            val vals = intArrayOf(7, 14, 21, 999)
            SteroidsExpressiveDialog.showSingleChoice(
                context = this,
                title = "Archive inactive tabs",
                badge = "TABS",
                iconRes = R.drawable.ic_tune,
                options = opts,
                selectedIndex = vals.indexOf(ChromePrefs.getInactiveTabDays(this))
            ) { w ->
                ChromePrefs.setInactiveTabDays(this, vals[w])
                renderCurrent()
            }
        }
        addRow(1, 2, "Auto-open tab groups", "Automatically show group view when switching", checked = ChromePrefs.isAutoOpenTabGroups(this), onToggle = { ChromePrefs.setAutoOpenTabGroups(this, it) })
    }

    private fun renderAppearance() {
        tvTitle.text = "Appearance"
        addSection("Display")
        val themeLabel = when (ChromePrefs.getThemeMode(this)) {
            ChromePrefs.THEME_LIGHT -> "Light"
            ChromePrefs.THEME_DARK -> "Dark"
            else -> "System default"
        }
        val totalRows = 17
        addRow(0, totalRows, "Theme", themeLabel, showChevron = true) {
            val labels = listOf("System default", "Light", "Dark")
            val vals = arrayOf(ChromePrefs.THEME_SYSTEM, ChromePrefs.THEME_LIGHT, ChromePrefs.THEME_DARK)
            SteroidsExpressiveDialog.showSingleChoice(
                context = this,
                title = "Theme",
                badge = "DISPLAY",
                iconRes = R.drawable.ic_tune,
                options = labels,
                selectedIndex = vals.indexOf(ChromePrefs.getThemeMode(this))
            ) { w ->
                ChromePrefs.setThemeMode(this, vals[w])
                recreate()
            }
        }
        addRow(1, totalRows, "App logo & name", LogoHelper.selectedLogoLabel(this), R.drawable.ic_image, showChevron = true) { pushScreen(SCREEN_LOGO) }
        addRow(2, totalRows, "Show search engine logo", "Display Google / engine branding on home screen", checked = ChromePrefs.isShowSearchEngineLogo(this), onToggle = { ChromePrefs.setShowSearchEngineLogo(this, it) })
        addRow(3, totalRows, "Address bar", if (ChromePrefs.getAddressBarPosition(this) == ChromePrefs.ADDRESS_BAR_BOTTOM) "Bottom" else "Top", showChevron = true) { pushScreen(SCREEN_ADDRESS_BAR) }
        addRow(4, totalRows, "Show tabs button on top bar", "Hidden by default when using the bottom bar", checked = ChromePrefs.isShowTopBarTabsButton(this), onToggle = {
            ChromePrefs.setShowTopBarTabsButton(this, it)
            renderCurrent()
        })
        addRow(
            5, totalRows,
            "Top bar left button slot",
            ToolbarActionCatalog.find(ChromePrefs.getTopBarHomeSlot(this)).label,
            ToolbarActionCatalog.find(ChromePrefs.getTopBarHomeSlot(this)).iconRes,
            showChevron = true
        ) {
            showToolbarSlotPicker("Top bar left button", ChromePrefs.getTopBarHomeSlot(this)) { chosen ->
                ChromePrefs.setTopBarHomeSlot(this, chosen)
                renderCurrent()
            }
        }
        addRow(
            6, totalRows,
            "Top bar Tabs button slot",
            ToolbarActionCatalog.find(ChromePrefs.getTopBarTabsSlot(this)).label,
            ToolbarActionCatalog.find(ChromePrefs.getTopBarTabsSlot(this)).iconRes,
            showChevron = true
        ) {
            showToolbarSlotPicker("Top bar Tabs button", ChromePrefs.getTopBarTabsSlot(this)) { chosen ->
                ChromePrefs.setTopBarTabsSlot(this, chosen)
                renderCurrent()
            }
        }
        addRow(
            7, totalRows,
            "Top bar Share button slot",
            ToolbarActionCatalog.find(ChromePrefs.getTopBarShareSlot(this)).label,
            ToolbarActionCatalog.find(ChromePrefs.getTopBarShareSlot(this)).iconRes,
            showChevron = true
        ) {
            showToolbarSlotPicker("Top bar Share button", ChromePrefs.getTopBarShareSlot(this)) { chosen ->
                ChromePrefs.setTopBarShareSlot(this, chosen)
                renderCurrent()
            }
        }
        addRow(8, totalRows, "Bottom toolbar", "Downloads, Steroids, New tab, Tabs (customizable)", checked = ChromePrefs.isBottomToolbarEnabled(this), onToggle = { ChromePrefs.setBottomToolbarEnabled(this, it) })
        addRow(
            9, totalRows,
            "Bottom bar button 1",
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot1(this)).label,
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot1(this)).iconRes,
            showChevron = true
        ) {
            showToolbarSlotPicker("Bottom bar button 1", ChromePrefs.getBottomBarSlot1(this)) { chosen ->
                ChromePrefs.setBottomBarSlot1(this, chosen)
                renderCurrent()
            }
        }
        addRow(
            10, totalRows,
            "Bottom bar button 2",
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot2(this)).label,
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot2(this)).iconRes,
            showChevron = true
        ) {
            showToolbarSlotPicker("Bottom bar button 2", ChromePrefs.getBottomBarSlot2(this)) { chosen ->
                ChromePrefs.setBottomBarSlot2(this, chosen)
                renderCurrent()
            }
        }
        addRow(
            11, totalRows,
            "Bottom bar button 3",
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot3(this)).label,
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot3(this)).iconRes,
            showChevron = true
        ) {
            showToolbarSlotPicker("Bottom bar button 3", ChromePrefs.getBottomBarSlot3(this)) { chosen ->
                ChromePrefs.setBottomBarSlot3(this, chosen)
                renderCurrent()
            }
        }
        addRow(
            12, totalRows,
            "Bottom bar button 4",
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot4(this)).label,
            ToolbarActionCatalog.find(ChromePrefs.getBottomBarSlot4(this)).iconRes,
            showChevron = true
        ) {
            showToolbarSlotPicker("Bottom bar button 4", ChromePrefs.getBottomBarSlot4(this)) { chosen ->
                ChromePrefs.setBottomBarSlot4(this, chosen)
                renderCurrent()
            }
        }
        addRow(13, totalRows, "Show Steroids in toolbar", "Quick AI assistant button", checked = ChromePrefs.isShowSteroidsInToolbar(this), onToggle = { ChromePrefs.setShowSteroidsInToolbar(this, it) })
        addRow(14, totalRows, "Pull down to reload", "Only triggers when page cannot scroll up any further", checked = ChromePrefs.isPullToRefreshEnabled(this), onToggle = { ChromePrefs.setPullToRefreshEnabled(this, it) })
        addRow(15, totalRows, "Homepage", if (ChromePrefs.isHomepageEnabled(this)) ChromePrefs.getHomepageUrl(this) else "Off", checked = ChromePrefs.isHomepageEnabled(this), onToggle = { ChromePrefs.setHomepageEnabled(this, it) })
        addRow(16, totalRows, "Run setup wizard again", "Re-open the Comet-style onboarding flow", R.drawable.ic_refresh, showChevron = true) {
            startActivity(Intent(this, SetupWizardActivity::class.java))
        }
    }

    private fun showToolbarSlotPicker(title: String, currentId: String, onPick: (String) -> Unit) {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
            val hp = UiAnimUtil.dp(this, 20)
            setPadding(hp, UiAnimUtil.dp(this, 14), hp, UiAnimUtil.dp(this, 22))
        }
        root.addView(View(this).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            alpha = 0.32f
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 38), UiAnimUtil.dp(this, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 14)
            }
        })
        root.addView(TextView(this).apply {
            text = title
            textSize = 20f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "Pick any action, Live Voice Mode, Tab switcher, or Hidden."
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, UiAnimUtil.dp(this, 4), 0, UiAnimUtil.dp(this, 12))
        })

        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ToolbarActionCatalog.ALL.forEach { action ->
            val selected = action.id == currentId
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(if (selected) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
                val cp = UiAnimUtil.dp(this, 14)
                setPadding(cp, UiAnimUtil.dp(this, 11), cp, UiAnimUtil.dp(this, 11))
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 6) }
                setOnClickListener {
                    sheet.dismiss()
                    onPick(action.id)
                }
            }
            card.addView(ImageView(this).apply {
                setImageResource(action.iconRes)
                imageTintList = ColorStateList.valueOf(if (selected) Color.parseColor("#22D3EE") else Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 20), UiAnimUtil.dp(this, 20)).apply {
                    marginEnd = UiAnimUtil.dp(this@SettingsActivity, 12)
                }
            })
            val tc = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            tc.addView(TextView(this).apply {
                text = action.label
                textSize = 14.5f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
            })
            if (action.subtitle.isNotBlank()) {
                tc.addView(TextView(this).apply {
                    text = action.subtitle
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                })
            }
            card.addView(tc)
            if (selected) {
                card.addView(ImageView(this).apply {
                    setImageResource(R.drawable.ic_check_circle)
                    imageTintList = ColorStateList.valueOf(Color.parseColor("#22D3EE"))
                    layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 18), UiAnimUtil.dp(this, 18))
                })
            }
            listCol.addView(card)
        }

        val scroll = android.widget.ScrollView(this).apply {
            addView(listCol)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.62f).toInt()
            )
        }
        root.addView(scroll)
        sheet.setContentView(root)
        UiAnimUtil.configureExpandableBottomSheet(sheet, scroll)
        sheet.show()
    }

    private fun renderLogoPicker() {
        tvTitle.text = "App logo & name"
        val preview = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = UiAnimUtil.dp(this, 18)
            setPadding(pad, pad, pad, pad)
        }
        val ivPreview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.logo_picker)
        }
        LogoHelper.applySelectedLogo(this, ivPreview)
        preview.addView(ivPreview, LinearLayout.LayoutParams(UiAnimUtil.dp(preview, 84), UiAnimUtil.dp(preview, 84)))
        val nameLabel = if (ChromePrefs.getAppNameMode(this) == LogoHelper.APP_NAME_SHORT) "Chrome" else "Chrome on Steroids"
        preview.addView(TextView(this).apply {
            text = "$nameLabel · ${LogoHelper.selectedLogoLabel(this@SettingsActivity)}"
            textSize = 14.5f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_primary))
            setPadding(0, UiAnimUtil.dp(this, 10), 0, 0)
        })
        content.addView(preview)

        val current = LogoHelper.normalizeStyleId(ChromePrefs.getSelectedLogoStyle(this))
        addSection("Plain transparent logos (zero background box)")
        LogoHelper.PRESETS.forEachIndexed { idx, preset ->
            addRow(idx, LogoHelper.PRESETS.size, preset.title, preset.subtitle, iconRes = preset.drawableRes, tintIcon = false, radioChecked = current == preset.id) {
                ChromePrefs.setSelectedLogoStyle(this, preset.id)
                LogoHelper.applyLauncherIdentity(this, ChromePrefs.getAppNameMode(this), preset.id)
                Toast.makeText(this, "Logo updated (home screen may refresh shortly)", Toast.LENGTH_SHORT).show()
                renderCurrent()
            }
        }

        val currentName = ChromePrefs.getAppNameMode(this)
        addSection("Launcher app name")
        addRow(0, 2, "Chrome on Steroids", "Full playful launcher label", radioChecked = currentName == LogoHelper.APP_NAME_FULL) {
            ChromePrefs.setAppNameMode(this, LogoHelper.APP_NAME_FULL)
            LogoHelper.applyLauncherIdentity(this, LogoHelper.APP_NAME_FULL, current)
            Toast.makeText(this, "App name set to Chrome on Steroids", Toast.LENGTH_SHORT).show()
            renderCurrent()
        }
        addRow(1, 2, "Chrome", "Short stealth launcher label", radioChecked = currentName == LogoHelper.APP_NAME_SHORT) {
            ChromePrefs.setAppNameMode(this, LogoHelper.APP_NAME_SHORT)
            LogoHelper.applyLauncherIdentity(this, LogoHelper.APP_NAME_SHORT, current)
            Toast.makeText(this, "App name set to Chrome", Toast.LENGTH_SHORT).show()
            renderCurrent()
        }

        addSection("Custom in-app image")
        addRow(0, 1, "Pick from device photos", "Uses Android Photo Picker (no storage permission)", R.drawable.ic_image, radioChecked = current == LogoHelper.LOGO_CUSTOM) {
            customLogoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    private fun renderAddressBar() {
        tvTitle.text = "Address bar"
        val cur = ChromePrefs.getAddressBarPosition(this)
        addSection("Choose address bar placement")
        addRow(0, 2, "Top", "Classic Chrome layout", radioChecked = cur == ChromePrefs.ADDRESS_BAR_TOP) {
            ChromePrefs.setAddressBarPosition(this, ChromePrefs.ADDRESS_BAR_TOP); renderCurrent()
        }
        addRow(1, 2, "Bottom", "Easier one-handed reach", radioChecked = cur == ChromePrefs.ADDRESS_BAR_BOTTOM) {
            ChromePrefs.setAddressBarPosition(this, ChromePrefs.ADDRESS_BAR_BOTTOM); renderCurrent()
        }
    }

    private fun renderAddressShortcut() {
        tvTitle.text = "Top bar Share button"
        val cur = ChromePrefs.getTopBarShareSlot(this)
        addSection("Choose action for the Share slot")
        ToolbarActionCatalog.ALL.forEachIndexed { idx, action ->
            addRow(idx, ToolbarActionCatalog.ALL.size, action.label, action.subtitle, iconRes = action.iconRes, radioChecked = cur == action.id) {
                ChromePrefs.setTopBarShareSlot(this, action.id)
                renderCurrent()
            }
        }
    }

    // ── STEROIDS IN CHROME (Keyless AI Router & BYOK) ───────────────────────────────────────
    private fun renderSteroids() {
        tvTitle.text = getString(R.string.steroids_in_chrome)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = UiAnimUtil.dp(this, 20)
            setPadding(pad, UiAnimUtil.dp(this, 12), pad, UiAnimUtil.dp(this, 18))
        }
        val logo = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        LogoHelper.applySelectedLogo(this, logo)
        hero.addView(logo, LinearLayout.LayoutParams(UiAnimUtil.dp(hero, 78), UiAnimUtil.dp(hero, 78)))
        hero.addView(TextView(this).apply {
            text = getString(R.string.steroids_hero_title)
            gravity = Gravity.CENTER
            textSize = 22f
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_primary))
            setPadding(0, UiAnimUtil.dp(this, 14), 0, UiAnimUtil.dp(this, 6))
        })
        hero.addView(TextView(this).apply {
            text = "Keyless multi-provider AI routing out of the box, with optional Sandbase, Gemini, or Custom OpenAI endpoints."
            gravity = Gravity.CENTER
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_secondary))
        })
        content.addView(hero)

        addSection("Preferences")
        addRow(0, 6, "Enable AI features", "Turn Steroids AI & Voice Agent on or off globally", R.drawable.ic_steroids, checked = ChromePrefs.isAiEnabled(this), onToggle = {
            ChromePrefs.setAiEnabled(this, it)
            if (!it) ChromePrefs.setShowSteroidsInToolbar(this, false)
        })
        addRow(1, 6, "Volume button voice trigger", "Double-tap or hold Volume button to launch Voice Agent", R.drawable.ic_mic, checked = ChromePrefs.isVolumeTriggerEnabled(this), onToggle = { ChromePrefs.setVolumeTriggerEnabled(this, it) })
        addRow(2, 6, "Show Steroids in toolbar", "Quick access button in bottom bar", R.drawable.ic_steroids, checked = ChromePrefs.isShowSteroidsInToolbar(this), onToggle = { ChromePrefs.setShowSteroidsInToolbar(this, it) })
        addRow(3, 6, "Triggers & AI API bridge", "Site automations (.str) & localhost OpenAI server (.stra)", R.drawable.ic_code, badge = "NEW", showChevron = true) {
            UiAnimUtil.startSlideActivity(this, Intent(this, TriggersActivity::class.java))
        }
        addRow(4, 6, "Permissions", "Auto-listen, mic, location & share current tab", R.drawable.ic_lock, showChevron = true) { pushScreen(SCREEN_STEROIDS_PERMISSIONS) }
        addRow(5, 6, "AI providers & API keys", SteroidsAiRouter.getActiveRoutingSummary(this), R.drawable.ic_tune, showChevron = true) { pushScreen(SCREEN_STEROIDS_PROVIDERS) }

        addSection("Diagnostics")
        val logs = SteroidsAiRouter.getUsageLogs(this)
        addRow(0, 2, "AI usage logs", "${logs.size} recent request${if (logs.size == 1) "" else "s"}", R.drawable.ic_history, showChevron = true) { showUsageLogsDialog() }
        addRow(1, 2, "Reset router metrics", "Clear latency and failure cooldown stats", R.drawable.ic_refresh) {
            SteroidsAiRouter.resetMetrics(this)
            Toast.makeText(this, "AI router metrics reset", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderSteroidsPermissions() {
        tvTitle.text = "Permissions"
        addSection("Steroids context permissions")
        addRow(0, 7, "Share current tab by default", "Attach active page text when opening Steroids", checked = ChromePrefs.isSteroidsShareTabDefault(this), onToggle = { ChromePrefs.setSteroidsShareTabDefault(this, it) })
        addRow(1, 7, "Save voice assistant history", "Keep voice commands & replies in AI chat history", checked = ChromePrefs.isSaveVoiceHistoryEnabled(this), onToggle = { ChromePrefs.setSaveVoiceHistoryEnabled(this, it) })
        addRow(2, 7, "Auto-listen after speaking", "Re-open mic automatically after the Voice Agent replies", checked = ChromePrefs.isAutoListenAfterSpeakEnabled(this), onToggle = { ChromePrefs.setAutoListenAfterSpeakEnabled(this, it) })
        addRow(3, 7, "Hide speech box while speaking", "Hide your live speech box while talking (AI replies still show)", checked = ChromePrefs.isHideVoiceCardWhenSpeaking(this), onToggle = { ChromePrefs.setHideVoiceCardWhenSpeaking(this, it) })
        addRow(4, 7, "Hide AI text display entirely", "Keep AI replies voice-only without showing the AI response card", checked = ChromePrefs.isHideVoiceTextEntirely(this), onToggle = { ChromePrefs.setHideVoiceTextEntirely(this, it) })
        addRow(5, 7, "Microphone", "Allow voice prompts inside Steroids", checked = ChromePrefs.isSteroidsMicEnabled(this), onToggle = { ChromePrefs.setSteroidsMicEnabled(this, it) })
        addRow(6, 7, "Precise location", "Allow location context for local queries", checked = ChromePrefs.isSteroidsLocationEnabled(this), onToggle = { ChromePrefs.setSteroidsLocationEnabled(this, it) })
    }

    private fun renderSteroidsProviders() {
        tvTitle.text = "AI providers & keys"
        addSection("Free keyless auto-router")
        val providers = SteroidsAiRouter.FREE_PROVIDERS
        providers.forEachIndexed { idx, p ->
            addRow(
                idx,
                providers.size,
                p.displayName,
                "Tier ${idx + 1} · No API key required",
                checked = SteroidsAiRouter.isProviderEnabled(this, p.id),
                onToggle = { SteroidsAiRouter.setProviderEnabled(this, p.id, it) }
            )
        }

        addSection("Optional BYOK providers (AES-256 encrypted)")
        val sandSet = SteroidsAiRouter.getSandbaseKey(this).isNotBlank()
        val gemSet = SteroidsAiRouter.getGeminiKey(this).isNotBlank()
        val custSet = SteroidsAiRouter.isCustomConfigured(this)
        addRow(0, 3, "Sandbase", if (sandSet) "Configured (${SteroidsAiRouter.getSandbaseModels(this).size} models)" else "Optional API key", badge = if (sandSet) "Active" else null, showChevron = true) { showSandbaseDialog() }
        addRow(1, 3, "Google Gemini", if (gemSet) "Model: ${SteroidsAiRouter.getSelectedGeminiModel(this)}" else "Optional API key", badge = if (SteroidsAiRouter.isGeminiEnabled(this)) "Active" else null, showChevron = true) { showGeminiDialog() }
        addRow(2, 3, "Custom OpenAI endpoint", if (custSet) SteroidsAiRouter.getCustomEndpoint(this) else "Ollama, LM Studio, OpenRouter, etc.", badge = if (custSet) "Active" else null, showChevron = true) { showCustomOpenAiDialog() }
    }

    private fun showSandbaseDialog() {
        SteroidsExpressiveDialog.showInput(
            context = this,
            title = "Sandbase API Key",
            badge = "AI KEY",
            iconRes = R.drawable.ic_lock,
            hint = "Sandbase API key (leave empty to clear)",
            initialValue = SteroidsAiRouter.getSandbaseKey(this@SettingsActivity),
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            positiveLabel = "Save & Fetch",
            negativeLabel = "Cancel"
        ) { raw ->
            if (raw == null) return@showInput
            val key = raw.trim()
            if (key.isBlank()) {
                SteroidsAiRouter.saveSandbaseKey(this, "")
                renderCurrent()
            } else {
                SteroidsAiRouter.saveSandbaseKey(this, key)
                lifecycleScope.launch {
                    val res = SteroidsAiRouter.fetchSandbaseModels(key)
                    res.onSuccess {
                        SteroidsAiRouter.saveSandbaseKey(this@SettingsActivity, key, it)
                        Toast.makeText(this@SettingsActivity, "Saved · ${it.size} Sandbase models", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(this@SettingsActivity, "Key saved (fetch failed: ${it.message})", Toast.LENGTH_SHORT).show()
                    }
                    renderCurrent()
                }
            }
        }
    }

    private fun showGeminiDialog() {
        val etKey = SteroidsExpressiveDialog.makePillInput(
            this,
            "Gemini API key (leave empty to clear)",
            SteroidsAiRouter.getGeminiKey(this@SettingsActivity),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val etModel = SteroidsExpressiveDialog.makePillInput(
            this,
            "Model ID (e.g. gemini-2.5-flash-lite)",
            SteroidsAiRouter.getSelectedGeminiModel(this@SettingsActivity)
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(etKey)
            addView(etModel)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "Google Gemini BYOK",
            badge = "AI KEY",
            iconRes = R.drawable.ic_lock,
            customView = box,
            primaryLabel = "Save & Fetch",
            onPrimary = {
                val key = etKey.text.toString().trim()
                val mod = etModel.text.toString().trim().ifBlank { "gemini-2.5-flash-lite" }
                SteroidsAiRouter.saveGeminiKey(this, key, autoEnable = key.isNotBlank())
                SteroidsAiRouter.setSelectedGeminiModel(this, mod)
                if (key.isNotBlank()) {
                    lifecycleScope.launch {
                        val res = SteroidsAiRouter.fetchGeminiModels(key)
                        res.onSuccess {
                            SteroidsAiRouter.saveGeminiModels(this@SettingsActivity, it)
                            Toast.makeText(this@SettingsActivity, "Gemini enabled · ${it.size} models", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(this@SettingsActivity, "Key saved (fetch failed: ${it.message})", Toast.LENGTH_SHORT).show()
                        }
                        renderCurrent()
                    }
                } else {
                    renderCurrent()
                }
            },
            secondaryLabel = "Cancel"
        )
    }

    private fun showCustomOpenAiDialog() {
        val etUrl = SteroidsExpressiveDialog.makePillInput(
            this,
            "Base URL (e.g. https://api.openai.com/v1)",
            SteroidsAiRouter.getCustomEndpoint(this@SettingsActivity),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        )
        val etKey = SteroidsExpressiveDialog.makePillInput(
            this,
            "API key (optional for local LAN Ollama)",
            SteroidsAiRouter.getCustomApiKey(this@SettingsActivity),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val etModel = SteroidsExpressiveDialog.makePillInput(
            this,
            "Model IDs (comma-separated, optional auto-fetch)",
            SteroidsAiRouter.getCustomModels(this@SettingsActivity).joinToString(", ") { it.openAiModelId }
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(etUrl)
            addView(etKey)
            addView(etModel)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "Custom OpenAI Endpoint",
            badge = "ENDPOINT",
            iconRes = R.drawable.ic_globe,
            customView = box,
            primaryLabel = "Save",
            onPrimary = {
                val url = etUrl.text.toString().trim()
                val key = etKey.text.toString().trim()
                val manual = etModel.text.toString().split(",").map { it.trim() }.filter { it.isNotBlank() }
                if (url.isBlank()) {
                    SteroidsAiRouter.saveCustomOpenAi(this, "", "", emptyList())
                    renderCurrent()
                } else if (manual.isNotEmpty()) {
                    runCatching {
                        SteroidsAiRouter.saveCustomOpenAi(this, url, key, manual)
                        Toast.makeText(this, "Custom endpoint saved", Toast.LENGTH_SHORT).show()
                    }.onFailure { Toast.makeText(this, it.message, Toast.LENGTH_LONG).show() }
                    renderCurrent()
                } else {
                    lifecycleScope.launch {
                        val res = SteroidsAiRouter.fetchCustomModels(url, key)
                        res.onSuccess { ids ->
                            runCatching {
                                SteroidsAiRouter.saveCustomOpenAi(this@SettingsActivity, url, key, ids)
                                Toast.makeText(this@SettingsActivity, "Fetched ${ids.size} models", Toast.LENGTH_SHORT).show()
                            }.onFailure { Toast.makeText(this@SettingsActivity, it.message, Toast.LENGTH_LONG).show() }
                        }.onFailure {
                            Toast.makeText(this@SettingsActivity, "Fetch failed: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                        renderCurrent()
                    }
                }
            },
            secondaryLabel = "Cancel"
        )
    }

    private fun showUsageLogsDialog() {
        val logs = SteroidsAiRouter.getUsageLogs(this)
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val text = if (logs.isEmpty()) "No AI requests logged yet." else logs.take(20).joinToString("\n\n") {
            val status = if (it.success) "OK" else "FAIL"
            "[${fmt.format(Date(it.timestampMs))}] $status · ${SteroidsAiRouter.prettyProvider(it.provider)} / ${it.modelName} (${it.latencyMs}ms)\n\"${it.promptSnippet}\""
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "AI Usage Logs",
            message = text,
            badge = "LOGS",
            iconRes = R.drawable.ic_info,
            primaryLabel = "Close",
            secondaryLabel = if (logs.isNotEmpty()) "Clear" else null,
            onSecondary = {
                SteroidsAiRouter.clearLogs(this)
                renderCurrent()
            }
        )
    }

    // ── ACCESSIBILITY (with live "The Wonderful Wizard of Oz" zoom preview card!) ─────────────
    private fun renderAccessibility() {
        tvTitle.text = "Accessibility"
        val curZoom = ChromePrefs.getDefaultZoomPercent(this)

        val previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_chrome_card_24)
            val p = UiAnimUtil.dp(this, 18)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = UiAnimUtil.dp(this@SettingsActivity, 8)
                bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 16)
            }
        }
        val tvPrevTitle = TextView(this).apply {
            text = "The Wonderful Wizard of Oz"
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_primary))
            textSize = 18f * (curZoom / 100f)
            paint.isFakeBoldText = true
        }
        val tvPrevBody = TextView(this).apply {
            text = "Dorothy lived in the midst of the great Kansas prairies, with Uncle Henry, who was a farmer, and Aunt Em."
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_secondary))
            textSize = 13f * (curZoom / 100f)
            setPadding(0, UiAnimUtil.dp(this, 6), 0, 0)
        }
        val tvZoomPct = TextView(this).apply {
            text = "Default zoom: $curZoom%"
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_accent))
            textSize = 13f
            setPadding(0, UiAnimUtil.dp(this, 12), 0, UiAnimUtil.dp(this, 4))
        }
        val seekBar = SeekBar(this).apply {
            max = 150 // 50..200
            progress = curZoom - 50
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, prog: Int, fromUser: Boolean) {
                    val pct = 50 + prog
                    tvZoomPct.text = "Default zoom: $pct%"
                    tvPrevTitle.textSize = 18f * (pct / 100f)
                    tvPrevBody.textSize = 13f * (pct / 100f)
                    ChromePrefs.setDefaultZoomPercent(this@SettingsActivity, pct)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        previewCard.addView(tvPrevTitle)
        previewCard.addView(tvPrevBody)
        previewCard.addView(tvZoomPct)
        previewCard.addView(seekBar)
        content.addView(previewCard)

        addSection("Zoom & reading")
        addRow(0, 3, "Show zoom option in main menu", "Quickly zoom pages from overflow menu", checked = ChromePrefs.isShowZoomInMenu(this), onToggle = { ChromePrefs.setShowZoomInMenu(this, it) })
        addRow(1, 3, "Force enable zoom", "Override website zoom restrictions", checked = ChromePrefs.isForceEnableZoom(this), onToggle = { ChromePrefs.setForceEnableZoom(this, it) })
        addRow(2, 3, "Simplified view for web pages", "Reader-friendly formatting option", checked = ChromePrefs.isSimplifiedViewEnabled(this), onToggle = { ChromePrefs.setSimplifiedViewEnabled(this, it) })
    }

    private fun ensureSiteAndroidPermissions(permKey: String, onDone: (Boolean) -> Unit) {
        val missing = SitePermissionCatalog.missingAndroidPermissions(this, permKey)
        if (missing.isEmpty()) {
            onDone(true)
            return
        }
        pendingSitePermCallback = onDone
        sitePermLauncher.launch(missing.toTypedArray())
    }

    private fun renderSiteSettings() {
        tvTitle.text = "Site settings"
        val knownCount = BackupRestoreManager.collectKnownSiteOrigins(this).size
        addRow(
            0, 1,
            "All sites",
            if (knownCount == 0) "No site data recorded yet" else "$knownCount site(s) stored",
            R.drawable.ic_recent_tabs,
            showChevron = true
        ) { pushScreen(SCREEN_ALL_SITES) }

        addSection("Permissions")
        val perms = SitePermissionCatalog.PERMISSIONS
        perms.forEachIndexed { idx, entry ->
            if (entry.isToggleOnly) {
                val enabled = ChromePrefs.isContentSettingEnabled(this, entry.key, entry.defaultToggleOn)
                addRow(
                    idx, perms.size,
                    entry.title,
                    if (enabled) entry.descriptionAllowed else entry.descriptionBlocked,
                    entry.iconRes,
                    checked = enabled,
                    onToggle = { next ->
                        ChromePrefs.setContentSettingEnabled(this, entry.key, next)
                    }
                )
            } else {
                val mode = ChromePrefs.getGlobalSitePermissionMode(this, entry.key)
                addRow(
                    idx, perms.size,
                    entry.title,
                    SitePermissionCatalog.modeLabel(mode),
                    entry.iconRes,
                    showChevron = true
                ) { showPermissionModeDialog(entry) }
            }
        }

        addSection("Content")
        val contentItems = SitePermissionCatalog.CONTENT_SETTINGS
        val totalContent = contentItems.size + 3
        contentItems.forEachIndexed { idx, entry ->
            val enabled = ChromePrefs.isContentSettingEnabled(this, entry.key, entry.defaultToggleOn)
            addRow(
                idx, totalContent,
                entry.title,
                entry.subtitle,
                entry.iconRes,
                checked = enabled,
                onToggle = { next ->
                    ChromePrefs.setContentSettingEnabled(this, entry.key, next)
                }
            )
        }
        addRow(
            contentItems.size, totalContent,
            "Dark theme for websites",
            "Apply dark styling when supported",
            R.drawable.ic_edit,
            checked = ChromePrefs.isDarkWebsitesEnabled(this),
            onToggle = {
                ChromePrefs.setDarkWebsitesEnabled(this, it)
                com.frostysys.chrome.engine.BrowserEngineManager.pushFeatureConfig(this)
            }
        )
        val zoomCount = ChromePrefs.getAllSiteZooms(this).size
        addRow(
            contentItems.size + 1, totalContent,
            "Saved zoom for sites",
            if (zoomCount == 0) "Using default (${ChromePrefs.getDefaultZoomPercent(this)}%)" else "$zoomCount custom site zoom(s)",
            R.drawable.ic_find_in_page,
            showChevron = true
        ) { pushScreen(SCREEN_ACCESSIBILITY) }
        addRow(
            contentItems.size + 2, totalContent,
            "Data stored",
            "Manage cookies and storage per site",
            R.drawable.ic_folder,
            showChevron = true
        ) { pushScreen(SCREEN_ALL_SITES) }

        addSection("Permissions cleanup")
        addRow(
            0, 1,
            "Automatically remove permissions",
            "Remove permissions from unused sites to protect privacy",
            R.drawable.ic_delete,
            checked = ChromePrefs.isAutoRemovePermissionsEnabled(this),
            onToggle = { ChromePrefs.setAutoRemovePermissionsEnabled(this, it) }
        )
    }

    private fun showPermissionModeDialog(entry: SitePermissionEntry) {
        val options = if (entry.supportsAsk) {
            listOf("Ask first", "Allowed", "Blocked")
        } else {
            listOf("Allowed", "Blocked")
        }
        val values = if (entry.supportsAsk) {
            arrayOf(SitePermissionCatalog.MODE_ASK, SitePermissionCatalog.MODE_ALLOW, SitePermissionCatalog.MODE_BLOCK)
        } else {
            arrayOf(SitePermissionCatalog.MODE_ALLOW, SitePermissionCatalog.MODE_BLOCK)
        }
        val current = ChromePrefs.getGlobalSitePermissionMode(this, entry.key)
        val checkedIdx = values.indexOf(current).coerceAtLeast(0)
        SteroidsExpressiveDialog.showSingleChoice(
            context = this,
            title = entry.title,
            badge = "PERMISSION",
            iconRes = entry.iconRes,
            options = options,
            selectedIndex = checkedIdx
        ) { which ->
            val chosen = values[which]
            if (chosen == SitePermissionCatalog.MODE_ALLOW) {
                ensureSiteAndroidPermissions(entry.key) { granted ->
                    if (granted) {
                        ChromePrefs.setGlobalSitePermissionMode(this, entry.key, chosen)
                    } else {
                        Toast.makeText(this, "Android permission required to allow ${entry.title}", Toast.LENGTH_SHORT).show()
                    }
                    renderCurrent()
                }
            } else {
                ChromePrefs.setGlobalSitePermissionMode(this, entry.key, chosen)
                renderCurrent()
            }
        }
    }

    private fun renderAllSites() {
        tvTitle.text = "All sites"
        val searchPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_omnibox_pill)
            val hp = UiAnimUtil.dp(this@SettingsActivity, 14)
            setPadding(hp, 0, UiAnimUtil.dp(this@SettingsActivity, 4), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                UiAnimUtil.dp(this@SettingsActivity, 48)
            ).apply {
                topMargin = UiAnimUtil.dp(this@SettingsActivity, 4)
                bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 12)
            }
        }
        val searchIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_search)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_icon_tint))
            contentDescription = getString(R.string.cd_search)
            layoutParams = LinearLayout.LayoutParams(
                UiAnimUtil.dp(this@SettingsActivity, 20),
                UiAnimUtil.dp(this@SettingsActivity, 20)
            )
        }
        val searchInput = EditText(this).apply {
            hint = "Search sites"
            setSingleLine(true)
            background = null
            textSize = 15.5f
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_primary))
            setHintTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_hint))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = UiAnimUtil.dp(this@SettingsActivity, 12)
            }
        }
        val btnClear = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            background = null
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_icon_tint))
            contentDescription = getString(R.string.cd_close)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                UiAnimUtil.dp(this@SettingsActivity, 48),
                UiAnimUtil.dp(this@SettingsActivity, 48)
            )
            setOnClickListener { searchInput.setText("") }
        }
        searchPill.addView(searchIcon)
        searchPill.addView(searchInput)
        searchPill.addView(btnClear)
        content.addView(searchPill)

        addRow(0, 1, "Delete browsing data…", "Clear history, cookies, and cached files", R.drawable.ic_delete, showChevron = true) {
            UiAnimUtil.startSlideActivity(this, Intent(this, DeleteDataActivity::class.java))
        }

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        content.addView(listContainer)
        renderAllSitesListOnly(listContainer, "")

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val txt = s?.toString().orEmpty()
                btnClear.visibility = if (txt.isNotEmpty()) View.VISIBLE else View.GONE
                renderAllSitesListOnly(listContainer, txt)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun renderAllSitesListOnly(container: LinearLayout, rawFilter: String) {
        container.removeAllViews()
        val filter = rawFilter.trim().lowercase(Locale.US)
        val dbCookieCounts = BackupRestoreManager.countCookiesByHost(this)
        val hosts = (BackupRestoreManager.collectKnownSiteOrigins(this) + dbCookieCounts.keys)
            .filter { filter.isEmpty() || it.lowercase(Locale.US).contains(filter) }
            .sorted()

        val hdr = inflater.inflate(R.layout.item_settings_section, container, false) as TextView
        hdr.text = "Stored sites (${hosts.size})"
        container.addView(hdr)

        if (hosts.isEmpty()) {
            val emptyRow = inflater.inflate(R.layout.item_settings_row, container, false)
            emptyRow.setBackgroundResource(R.drawable.bg_settings_item_single)
            emptyRow.findViewById<TextView>(R.id.tvSettingTitle).text = "No sites match"
            emptyRow.findViewById<TextView>(R.id.tvSettingSummary).apply {
                text = "Visited websites and custom site rules appear here."
                visibility = View.VISIBLE
            }
            container.addView(emptyRow)
            return
        }

        val cm = runCatching { CookieManager.getInstance() }.getOrNull()
        val badgeBg = ContextCompat.getColor(this, R.color.chrome_surface_variant)
        val badgeFg = ContextCompat.getColor(this, R.color.chrome_text_primary)

        hosts.forEachIndexed { idx, host ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(bgForPos(idx, hosts.size))
                val hp = UiAnimUtil.dp(this@SettingsActivity, 16)
                val vp = UiAnimUtil.dp(this@SettingsActivity, 12)
                setPadding(hp, vp, UiAnimUtil.dp(this@SettingsActivity, 6), vp)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 2)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedSiteHost = host
                    pushScreen(SCREEN_SITE_DETAIL)
                }
            }

            val initial = TextView(this).apply {
                text = host.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                textSize = 15f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                setTextColor(badgeFg)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(badgeBg)
                }
                layoutParams = LinearLayout.LayoutParams(
                    UiAnimUtil.dp(this@SettingsActivity, 36),
                    UiAnimUtil.dp(this@SettingsActivity, 36)
                ).apply { marginEnd = UiAnimUtil.dp(this@SettingsActivity, 14) }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val cookieStr = runCatching { cm?.getCookie("https://$host") }.getOrNull().orEmpty()
            val cmCookieCount = if (cookieStr.isBlank()) 0 else cookieStr.split(";").count { it.trim().isNotEmpty() }
            val cookieCount = maxOf(cmCookieCount, dbCookieCounts[host] ?: 0)
            val forcedWv = ChromePrefs.isSiteForcedWebView(this, host)
            val permCount = ChromePrefs.getAllSitePermissionOverridesForHost(this, host).size
            val summaryParts = buildList {
                if (cookieCount > 0) add("$cookieCount ${if (cookieCount == 1) "cookie" else "cookies"}")
                if (permCount > 0) add("$permCount ${if (permCount == 1) "permission" else "permissions"}")
                if (forcedWv) add("WebView override")
                if (isEmpty()) add("Default permissions")
            }

            textCol.addView(TextView(this).apply {
                text = host
                textSize = 15f
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_primary))
            })
            textCol.addView(TextView(this).apply {
                text = summaryParts.joinToString(" • ")
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_secondary))
            })

            val btnDelete = ImageButton(this).apply {
                setImageResource(R.drawable.ic_delete)
                background = null
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_icon_tint))
                contentDescription = "Delete site data for $host"
                layoutParams = LinearLayout.LayoutParams(
                    UiAnimUtil.dp(this@SettingsActivity, 48),
                    UiAnimUtil.dp(this@SettingsActivity, 48)
                )
                setOnClickListener {
                    showDeleteSiteConfirmDialog(host) {
                        renderAllSitesListOnly(container, rawFilter)
                    }
                }
            }

            row.addView(initial)
            row.addView(textCol)
            row.addView(btnDelete)
            container.addView(row)
        }
    }

    private fun showDeleteSiteConfirmDialog(host: String, onDeleted: () -> Unit) {
        SteroidsExpressiveDialog.showConfirm(
            context = this,
            title = "Delete site data?",
            message = "This will delete all cookies and site data and reset permissions for $host.",
            badge = "DELETE",
            iconRes = R.drawable.ic_delete,
            metaPrimary = host,
            positiveLabel = "Delete & reset",
            negativeLabel = "Cancel",
            destructive = true
        ) { ok ->
            if (ok) {
                clearCookiesForHost(host)
                ChromePrefs.clearAllPerSiteDataForHost(this, host)
                Toast.makeText(this, "Deleted data and reset permissions for $host", Toast.LENGTH_SHORT).show()
                onDeleted()
            }
        }
    }

    private fun clearCookiesForHost(host: String) {
        runCatching {
            val cm = CookieManager.getInstance()
            val url = "https://$host"
            val existing = cm.getCookie(url).orEmpty()
            existing.split(";").forEach { raw ->
                val name = raw.substringBefore("=").trim()
                if (name.isNotEmpty()) {
                    cm.setCookie(url, "$name=; Max-Age=0; path=/")
                }
            }
            cm.flush()
        }
    }

    private fun renderSiteDetail(host: String) {
        val cleanHost = host.ifBlank { "Site" }
        tvTitle.text = cleanHost
        val origin = "https://$cleanHost"

        if (BuildConfig.HAS_GECKOVIEW) {
            addSection("Rendering engine")
            addRow(
                0, 1,
                "Use Android WebView for this site",
                "Override GeckoView and load $cleanHost using Android System WebView",
                R.drawable.ic_tune,
                checked = ChromePrefs.isSiteForcedWebView(this, cleanHost),
                onToggle = { forceWv -> ChromePrefs.setSiteForcedWebView(this, cleanHost, forceWv) }
            )
        }

        addSection("Permissions for $cleanHost")
        val perms = SitePermissionCatalog.PERMISSIONS
        perms.forEachIndexed { idx, entry ->
            val saved = ChromePrefs.getSitePermission(this, origin, entry.key)
            val effective = saved ?: (ChromePrefs.getGlobalSitePermissionMode(this, entry.key) == SitePermissionCatalog.MODE_ALLOW)
            addRow(
                idx, perms.size,
                entry.title,
                when (saved) {
                    true -> "Allowed for this site"
                    false -> "Blocked for this site"
                    null -> "Default (${SitePermissionCatalog.modeLabel(ChromePrefs.getGlobalSitePermissionMode(this, entry.key))})"
                },
                entry.iconRes,
                checked = effective,
                onToggle = { allow ->
                    if (allow) {
                        ensureSiteAndroidPermissions(entry.key) { granted ->
                            ChromePrefs.setSitePermission(this, origin, entry.key, granted)
                            if (!granted) {
                                Toast.makeText(this, "Android permission required for ${entry.title}", Toast.LENGTH_SHORT).show()
                            }
                            renderCurrent()
                        }
                    } else {
                        ChromePrefs.setSitePermission(this, origin, entry.key, false)
                        renderCurrent()
                    }
                }
            )
        }

        addSection("Data & actions")
        val savedZoom = ChromePrefs.getSiteZoomPercent(this, cleanHost)
        addRow(
            0, 2,
            "Saved zoom",
            if (savedZoom != null) "$savedZoom%" else "Using default (${ChromePrefs.getDefaultZoomPercent(this)}%)",
            R.drawable.ic_find_in_page
        )
        addRow(
            1, 2,
            "Delete and reset",
            "Clear cookies, site data, and reset all permissions for $cleanHost",
            R.drawable.ic_delete
        ) {
            showDeleteSiteConfirmDialog(cleanHost) {
                navigateBack()
            }
        }
    }

    private fun renderBackupRestore() {
        tvTitle.text = "Backup & restore"
        addSection("Choose what to include in .data backup")

        val optionsWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_settings_item_single)
            val p = UiAnimUtil.dp(this@SettingsActivity, 16)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = UiAnimUtil.dp(this@SettingsActivity, 12)
            }
        }

        val cbBookmarks = CheckBox(this).apply { text = "Bookmarks"; isChecked = pendingBackupOptions.includeBookmarks }
        val cbSiteData = CheckBox(this).apply {
            text = "Site data, logins & cookies (requires passphrase encryption)"
            isChecked = false
        }
        val cbHistory = CheckBox(this).apply { text = "Browsing history"; isChecked = pendingBackupOptions.includeHistory }
        val cbFavorites = CheckBox(this).apply { text = "Favorites & shortcuts"; isChecked = pendingBackupOptions.includeFavorites }
        val cbPerSite = CheckBox(this).apply { text = "Per-site configs (permissions, zoom, WebView overrides)"; isChecked = pendingBackupOptions.includePerSiteConfigs }
        val cbGeneral = CheckBox(this).apply { text = "General settings"; isChecked = pendingBackupOptions.includeGeneralSettings }
        val accentTint = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.chrome_accent))
        listOf(cbBookmarks, cbSiteData, cbHistory, cbFavorites, cbPerSite, cbGeneral).forEach { cb ->
            cb.setTextColor(ContextCompat.getColor(this, R.color.chrome_text_primary))
            cb.buttonTintList = accentTint
            optionsWrap.addView(cb)
        }
        content.addView(optionsWrap)

        addSection("Actions")
        addRow(0, 2, "Export backup (.data)", "Encrypt with a passphrase (required when exporting cookies)", R.drawable.ic_download, showChevron = true) {
            pendingBackupOptions = BackupOptions(
                includeBookmarks = cbBookmarks.isChecked,
                includeSiteDataAndCookies = cbSiteData.isChecked,
                includeHistory = cbHistory.isChecked,
                includeFavorites = cbFavorites.isChecked,
                includePerSiteConfigs = cbPerSite.isChecked,
                includeGeneralSettings = cbGeneral.isChecked
            )
            promptBackupPassphraseAndExport(requirePassphrase = cbSiteData.isChecked)
        }
        addRow(1, 2, "Restore from .data file", "Import encrypted v3 or legacy backup files", R.drawable.ic_folder, showChevron = true) {
            backupImportLauncher.launch(arrayOf("*/*"))
        }

        addSection("Security & compatibility")
        addRow(
            0, 1,
            "AES-256-GCM passphrase encryption",
            "Exports containing site logins, cookies, or localStorage are encrypted with PBKDF2-HMAC-SHA256 (200,000 iterations) + AES-256-GCM before being saved. Works across GeckoView+WebView and WebView-only editions.",
            R.drawable.ic_lock
        )
    }

    private fun promptBackupPassphraseAndExport(requirePassphrase: Boolean) {
        val etPass = SteroidsExpressiveDialog.makePillInput(
            this,
            if (requirePassphrase) "Passphrase (8+ chars required)" else "Passphrase (optional)",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val etConfirm = SteroidsExpressiveDialog.makePillInput(
            this,
            "Confirm passphrase",
            "",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(etPass)
            addView(etConfirm)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = if (requirePassphrase) "Encrypt backup" else "Protect backup",
            message = if (requirePassphrase) {
                "Site data and session cookies grant full access to signed-in accounts. Enter a passphrase (8+ characters) to encrypt this backup."
            } else {
                "Optional: enter a passphrase (8+ characters) to encrypt this backup with AES-256-GCM, or leave blank."
            },
            badge = "BACKUP",
            iconRes = R.drawable.ic_lock,
            customView = wrap,
            primaryLabel = "Continue",
            onPrimary = {
                val p1 = etPass.text?.toString().orEmpty()
                val p2 = etConfirm.text?.toString().orEmpty()
                if (requirePassphrase && p1.length < 8) {
                    Toast.makeText(this, "Passphrase must be at least 8 characters.", Toast.LENGTH_LONG).show()
                    return@show
                }
                if (p1.isNotEmpty() && p1.length < 8) {
                    Toast.makeText(this, "Use at least 8 characters or leave blank.", Toast.LENGTH_LONG).show()
                    return@show
                }
                if (p1 != p2) {
                    Toast.makeText(this, "Passphrases do not match.", Toast.LENGTH_SHORT).show()
                    return@show
                }
                pendingBackupPassphrase = p1
                backupExportLauncher.launch(BackupRestoreManager.suggestedFileName())
            },
            secondaryLabel = "Cancel"
        )
    }

    private fun showBackupDecryptDialog(envelope: org.json.JSONObject) {
        SteroidsExpressiveDialog.showInput(
            context = this,
            title = "Unlock encrypted backup",
            message = "This .data backup is encrypted with AES-256-GCM. Enter your passphrase to unlock it.",
            badge = "BACKUP",
            iconRes = R.drawable.ic_lock,
            hint = "Backup passphrase",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            positiveLabel = "Decrypt",
            negativeLabel = "Cancel"
        ) { raw ->
            if (raw == null) return@showInput
            BackupRestoreManager.decryptEnvelope(envelope, raw)
                .onSuccess { inspection -> showBackupImportDialog(inspection) }
                .onFailure { err ->
                    Toast.makeText(this, err.message ?: "Decryption failed", Toast.LENGTH_LONG).show()
                }
        }
    }

    private fun showBackupImportDialog(inspection: BackupInspection) {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val hp = UiAnimUtil.dp(this@SettingsActivity, 24)
            val vp = UiAnimUtil.dp(this@SettingsActivity, 12)
            setPadding(hp, vp, hp, vp)
        }
        wrap.addView(TextView(this).apply {
            text = "Backup from v${inspection.sourceVersion} (${inspection.sourceEdition})"
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_text_secondary))
        })
        if (!BuildConfig.HAS_GECKOVIEW && inspection.forcedWebViewHostsCount > 0) {
            wrap.addView(TextView(this).apply {
                text = "Note: This WebView-only edition will safely keep all sites on Android WebView while preserving saved per-site engine overrides."
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.chrome_accent))
                setPadding(0, UiAnimUtil.dp(this@SettingsActivity, 6), 0, UiAnimUtil.dp(this@SettingsActivity, 6))
            })
        }

        val cbBookmarks = CheckBox(this).apply {
            text = "Bookmarks (${inspection.bookmarksCount})"
            isChecked = inspection.bookmarksCount > 0
            isEnabled = inspection.bookmarksCount > 0
        }
        val cbCookies = CheckBox(this).apply {
            val detail = buildList {
                if (inspection.cookieEntriesCount > 0) add("${inspection.cookieEntriesCount} cookies")
                add("${inspection.cookiesHostsCount} sites")
                if (inspection.localStorageFilesCount > 0) add("${inspection.localStorageFilesCount} storage files")
            }.joinToString(" • ")
            text = "Site data, logins & cookies ($detail)"
            isChecked = inspection.cookiesHostsCount > 0 || inspection.localStorageFilesCount > 0
            isEnabled = inspection.cookiesHostsCount > 0 || inspection.localStorageFilesCount > 0
        }
        val cbHistory = CheckBox(this).apply {
            text = "History (${inspection.historyCount})"
            isChecked = inspection.historyCount > 0
            isEnabled = inspection.historyCount > 0
        }
        val cbFavorites = CheckBox(this).apply {
            text = "Favorites & shortcuts (${inspection.favoritesCount})"
            isChecked = inspection.favoritesCount > 0
            isEnabled = inspection.favoritesCount > 0
        }
        val cbPerSite = CheckBox(this).apply {
            text = "Per-site configs"
            isChecked = inspection.hasPerSiteConfigs
            isEnabled = inspection.hasPerSiteConfigs
        }
        val cbGeneral = CheckBox(this).apply {
            text = "General settings"
            isChecked = inspection.hasGeneralSettings
            isEnabled = inspection.hasGeneralSettings
        }
        listOf(cbBookmarks, cbCookies, cbHistory, cbFavorites, cbPerSite, cbGeneral).forEach { wrap.addView(it) }

        SteroidsExpressiveDialog.show(
            context = this,
            title = "Restore backup (.data)",
            badge = "RESTORE",
            iconRes = R.drawable.ic_folder,
            customView = wrap,
            primaryLabel = "Restore",
            onPrimary = {
                val opts = BackupOptions(
                    includeBookmarks = cbBookmarks.isChecked && cbBookmarks.isEnabled,
                    includeSiteDataAndCookies = cbCookies.isChecked && cbCookies.isEnabled,
                    includeHistory = cbHistory.isChecked && cbHistory.isEnabled,
                    includeFavorites = cbFavorites.isChecked && cbFavorites.isEnabled,
                    includePerSiteConfigs = cbPerSite.isChecked && cbPerSite.isEnabled,
                    includeGeneralSettings = cbGeneral.isChecked && cbGeneral.isEnabled
                )
                val summary = BackupRestoreManager.importFromJson(this, inspection.rawJson, opts)
                val total = summary.bookmarksImported + summary.cookieHostsImported +
                    summary.historyImported + summary.favoritesImported +
                    summary.perSiteConfigsImported + summary.generalSettingsImported
                Toast.makeText(
                    this,
                    "Restored $total item(s) (${summary.bookmarksImported} bookmarks, ${summary.cookieHostsImported} cookie sites, ${summary.historyImported} history)",
                    Toast.LENGTH_LONG
                ).show()
                renderCurrent()
            },
            secondaryLabel = "Cancel"
        )
    }

    private fun renderLanguages() {
        tvTitle.text = "Languages"
        addSection("Preferred languages")
        val langs = ChromePrefs.getPreferredLanguages(this)
        langs.forEachIndexed { idx, lang ->
            addRow(idx, langs.size + 1, lang, if (idx == 0) "Primary language" else "Tap to remove") {
                if (langs.size > 1) {
                    val updated = langs.toMutableList().apply { removeAt(idx) }
                    ChromePrefs.setPreferredLanguages(this, updated)
                    renderCurrent()
                }
            }
        }
        addRow(langs.size, langs.size + 1, "Add language", "Add a preferred browsing language", R.drawable.ic_add) {
            val all = listOf("English (United States)", "English (India)", "Spanish", "French", "German", "Hindi", "Japanese", "Chinese (Simplified)")
            SteroidsExpressiveDialog.showItems(
                context = this,
                title = "Add language",
                badge = "LANGUAGES",
                iconRes = R.drawable.ic_globe,
                items = all.map { it to null },
                cancelLabel = "Cancel"
            ) { w ->
                val updated = (langs + all[w]).distinct()
                ChromePrefs.setPreferredLanguages(this, updated)
                renderCurrent()
            }
        }
        addSection("Translation")
        addRow(0, 1, "Offer to send pages in other languages", "Use Google Translate wrapper", checked = ChromePrefs.isOfferTranslate(this), onToggle = { ChromePrefs.setOfferTranslate(this, it) })
    }

    private fun renderDownloadsSettings() {
        tvTitle.text = "Downloads"
        addSection("Storage")
        addRow(0, 3, "Download location", "Device Downloads folder", R.drawable.ic_folder)
        addRow(1, 3, "Ask where to save files", "Prompt before downloading", checked = ChromePrefs.isAskDownloadLocation(this), onToggle = { ChromePrefs.setAskDownloadLocation(this, it) })
        addRow(2, 3, "Open Downloads", "View downloaded files history", R.drawable.ic_download_done, showChevron = true) {
            UiAnimUtil.startSlideActivity(this, Intent(this, DownloadsActivity::class.java))
        }
        val webApps = com.frostysys.chrome.util.WebAppRegistry.list(this)
        addSection("Installed Web Apps (${webApps.size})")
        if (webApps.isEmpty()) {
            addRow(0, 1, "No installed web apps yet", "Use Menu → Add to Home screen → Install Web App on any site", R.drawable.ic_globe)
        } else {
            webApps.forEachIndexed { idx, app ->
                addRow(idx, webApps.size, app.name, app.origin.ifBlank { app.startUrl }, R.drawable.ic_new_window, showChevron = true) {
                    SteroidsExpressiveDialog.showItems(
                        context = this,
                        title = app.name,
                        message = app.startUrl,
                        badge = "WEB APP",
                        iconRes = R.drawable.ic_new_window,
                        items = listOf(
                            "Open Web App" to "Launches in a standalone window",
                            "Remove from list" to "Removes registry entry (home screen icon can be removed manually)"
                        ),
                        cancelLabel = "Close"
                    ) { w ->
                        if (w == 0) {
                            startActivity(
                                com.frostysys.chrome.util.WebAppRegistry.buildLaunchIntent(
                                    this, app.startUrl, app.name
                                )
                            )
                        } else {
                            com.frostysys.chrome.util.WebAppRegistry.remove(this, app.id)
                            renderCurrent()
                        }
                    }
                }
            }
        }
    }

    private fun renderUpdates() {
        tvTitle.text = "Updates & installer"
        val info = lastUpdateInfo
        val currentEdition = com.frostysys.chrome.util.ChromeUpdater.currentEdition()
        val altEdition = com.frostysys.chrome.util.ChromeUpdater.alternateEdition()

        addSection("Installed & Preferences")
        addRow(0, 3, "Installed version", "Chrome on Steroids v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) • ${currentEdition.displayName}", R.drawable.ic_info)
        addRow(1, 3, "Update status", if (isCheckingUpdate) "Checking GitHub Pages update.json…" else updateStatusText, R.drawable.ic_refresh, badge = if (info?.isUpdateAvailable == true) "UPDATE" else null)
        addRow(
            2, 3,
            "Check for updates on startup",
            "Automatically check and notify when Chrome on Steroids opens",
            checked = ChromePrefs.isAutoCheckUpdatesEnabled(this),
            onToggle = { enabled ->
                ChromePrefs.setAutoCheckUpdatesEnabled(this, enabled)
                if (enabled) ChromePrefs.setDismissedUpdateTag(this, "")
            }
        )

        addSection("Actions & Editions")
        val altActionTitle = if (altEdition == com.frostysys.chrome.util.AppEdition.WEBVIEW_ONLY) {
            "Get WebView-only version"
        } else {
            "Get full app (GeckoView + WebView)"
        }
        val altActionSubtitle = if (altEdition == com.frostysys.chrome.util.AppEdition.WEBVIEW_ONLY) {
            "Download lightweight APK without GeckoView (SHA-256 verified)"
        } else {
            "Download full dual-engine APK with GeckoView + WebView (SHA-256 verified)"
        }
        val actionCount = if (info != null) 5 else 4
        var idx = 0
        addRow(idx++, actionCount, "Check for updates", "Updates ${currentEdition.displayName} automatically via SHA-256", R.drawable.ic_refresh, showChevron = true) {
            if (!isCheckingUpdate) checkUpdatesNow()
        }
        if (info != null) {
            val dlLabel = if (info.isUpdateAvailable) "Download & install v${info.version} (${currentEdition.displayName})" else "Re-download & install v${info.version}"
            val shaLabel = if (info.sha256.isNotBlank()) "SHA-256 verified before install (${info.apkName})" else "SHA-256 verified on download (${info.apkName})"
            addRow(idx++, actionCount, dlLabel, shaLabel, R.drawable.ic_download_done, badge = if (info.isUpdateAvailable) "NEW" else null, showChevron = true) {
                ChromeUpdater.startUpdateDownloadDialog(this, lifecycleScope, info)
            }
        }
        addRow(idx++, actionCount, altActionTitle, altActionSubtitle, R.drawable.ic_download, badge = if (altEdition == com.frostysys.chrome.util.AppEdition.WEBVIEW_ONLY) "LITE" else "FULL", showChevron = true) {
            val cachedAlt = info?.forEdition(altEdition)
            if (cachedAlt != null) {
                ChromeUpdater.startUpdateDownloadDialog(this, lifecycleScope, cachedAlt, editionOverride = altEdition)
            } else {
                Toast.makeText(this, "Checking latest ${altEdition.displayName} APK…", Toast.LENGTH_SHORT).show()
                lifecycleScope.launch {
                    val res = ChromeUpdater.checkForUpdates(altEdition)
                    res.onSuccess { fetched ->
                        lastUpdateInfo = ChromeUpdater.checkForUpdates().getOrNull() ?: fetched
                        val target = fetched.forEdition(altEdition) ?: fetched
                        ChromeUpdater.startUpdateDownloadDialog(this@SettingsActivity, lifecycleScope, target, editionOverride = altEdition)
                    }.onFailure { err ->
                        Toast.makeText(this@SettingsActivity, "Could not fetch ${altEdition.displayName}: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        addRow(
            idx++,
            actionCount,
            "Install unknown apps permission",
            if (ChromeUpdater.canInstallApks(this)) "Allowed for Chrome on Steroids" else "Tap to grant permission for in-app updates",
            R.drawable.ic_lock,
            badge = if (ChromeUpdater.canInstallApks(this)) "OK" else "REQ",
            showChevron = true
        ) {
            ChromeUpdater.openInstallPermissionSettings(this)
        }
        addRow(idx, actionCount, "Open GitHub Releases", ChromeUpdater.RELEASES_PAGE_URL, R.drawable.ic_globe, showChevron = true) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ChromeUpdater.RELEASES_PAGE_URL))) }
        }

        if (info != null) {
            addSection("Latest release details")
            addRow(0, 3, info.title, "Source: ${info.source}", R.drawable.ic_info)
            addRow(1, 3, "Summary", info.summary)
            addRow(2, 3, "Expected SHA-256", info.sha256.ifBlank { "Not published in feed yet" })
        }
    }

    private fun checkUpdatesNow() {
        isCheckingUpdate = true
        updateStatusText = "Checking update feed…"
        if (currentScreen() == SCREEN_UPDATES) renderCurrent()
        lifecycleScope.launch {
            val res = ChromeUpdater.checkForUpdates()
            isCheckingUpdate = false
            res.onSuccess { info ->
                lastUpdateInfo = info
                updateStatusText = if (info.isUpdateAvailable) {
                    "Update v${info.version} available (${info.source})"
                } else {
                    "You are up to date (latest: v${info.version})"
                }
            }.onFailure { err ->
                updateStatusText = "Check failed: ${err.message ?: "Network unavailable"}"
                Toast.makeText(this@SettingsActivity, updateStatusText, Toast.LENGTH_SHORT).show()
            }
            if (currentScreen() == SCREEN_UPDATES || currentScreen() == SCREEN_ROOT) renderCurrent()
        }
    }

    private fun renderAbout() {
        tvTitle.text = "About Chrome"
        addSection("Application")
        val flavorTag = if (BuildConfig.HAS_GECKOVIEW) "gecko" else "webview"
        addRow(0, 5, "Application version", "Chrome on Steroids v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}, $flavorTag)")
        addRow(1, 5, "Browser engine", com.frostysys.chrome.engine.BrowserEngineManager.activeEngineLabel(this), R.drawable.ic_globe, showChevron = true) {
            pushScreen(SCREEN_BROWSER_ENGINE)
        }
        addRow(2, 5, "Check for updates", "In-app APK downloader & SHA-256 installer", R.drawable.ic_download_done, showChevron = true) {
            pushScreen(SCREEN_UPDATES)
            checkUpdatesNow()
        }
        addRow(3, 5, "Operating system", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}); ${Build.MODEL}")
        addRow(4, 5, "Legal & Open Source", "Built with Kotlin, AndroidX, Material Components, GeckoView & WebView • GPL-3.0")
    }

    private fun isDefaultBrowser(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = getSystemService(RoleManager::class.java)
                rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER) && rm.isRoleHeld(RoleManager.ROLE_BROWSER)
            } else {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com"))
                val ri = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                ri?.activityInfo?.packageName == packageName
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun openDefaultBrowserChooser() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER) && !rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER), 2001)
                    return
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            } else {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }.onFailure {
            Toast.makeText(this, "Open Android Settings → Apps → Default browser", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openAppNotifications() {
        runCatching {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            }
            startActivity(intent)
        }
    }
}
