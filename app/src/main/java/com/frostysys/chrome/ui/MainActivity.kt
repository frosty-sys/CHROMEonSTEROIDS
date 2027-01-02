package com.frostysys.chrome.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.Base64
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsResult
import android.webkit.MimeTypeMap
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.data.ChromeStore
import com.frostysys.chrome.model.BrowserTab
import com.frostysys.chrome.model.DownloadItem
import com.frostysys.chrome.model.SearchEngine
import com.frostysys.chrome.model.ShortcutItem
import com.frostysys.chrome.model.TabGroup
import com.frostysys.chrome.model.TabGroupColor
import com.frostysys.chrome.util.AdBlocker
import com.frostysys.chrome.ai.LocalOpenAiServer
import com.frostysys.chrome.ai.WebAutomationEngine
import com.frostysys.chrome.data.TriggerStore
import com.frostysys.chrome.model.AiModelBinding
import com.frostysys.chrome.model.BrowserTrigger
import com.frostysys.chrome.model.TriggerStep
import com.frostysys.chrome.model.WebAiApiConfig
import com.frostysys.chrome.util.FaviconLoader
import com.frostysys.chrome.util.LogoHelper
import com.frostysys.chrome.util.ToolbarActionCatalog
import com.frostysys.chrome.util.VideoDownloadHelper
import com.frostysys.databinding.ActivityMainBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

open class MainActivity : AppCompatActivity(), WebAutomationEngine.ActiveBrowserHost {

    open val isSecondaryWindow: Boolean = false
    private var windowId: String = "primary"

    companion object {
        const val EXTRA_OPEN_URL = "extra_open_url"
        const val EXTRA_OPEN_STORE_URL = "extra_open_store_url"
        const val EXTRA_RUN_TRIGGER_ID = "extra_run_trigger_id"
        const val EXTRA_RECORD_TRIGGER_URL = "extra_record_trigger_url"
        const val EXTRA_RECORD_AI_API_URL = "extra_record_ai_api_url"
        const val EXTRA_RECORD_AI_API_NAME = "extra_record_ai_api_name"
        private const val SWITCHER_NORMAL = 0
        private const val SWITCHER_INCOGNITO = 1
        private const val SWITCHER_GROUPS = 2
    }

    private enum class RecordMode { NONE, TRIGGER_NAV, TRIGGER_STEPS, AI_NAV, AI_INPUT, AI_SEND, AI_STOP, AI_COPY, AI_NEW_CHAT, AI_MODEL_DROPDOWN, AI_MODEL_OPTION }

    private var recordMode: RecordMode = RecordMode.NONE
    private var recordedTriggerStartUrl: String = ""
    private val recordedTriggerSteps = mutableListOf<TriggerStep>()

    private var aiRecName: String = ""
    private var aiRecUrl: String = ""
    private var aiRecInputSel: String = ""
    private var aiRecSendSel: String = ""
    private var aiRecStopSel: String = ""
    private var aiRecCopySel: String = ""
    private val aiRecNewChatSteps = mutableListOf<TriggerStep>()
    private val aiRecModels = mutableListOf<AiModelBinding>()
    private var pendingModelDropdownSel: String = ""
    private var lastPickedSelector: String = ""
    private var lastPickedLabel: String = ""
    private var lastAutoTriggerFiredKey: String = ""
    private var lastAutoTriggerFiredAt: Long = 0L

    private lateinit var b: ActivityMainBinding
    private val tabs = mutableListOf<BrowserTab>()
    private val tabGroups = mutableListOf<TabGroup>()
    private val webViews = mutableMapOf<String, WebView>()
    private val geckoTabs = mutableMapOf<String, com.frostysys.chrome.engine.GeckoTabController>()
    private var persistentGeckoView: View? = null
    private var geckoFullScreenActive: Boolean = false
    private val innerCanScrollUp = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private var activeTabId: String? = null
    private var activeEngineMode: String = ""
    private var firefoxThemeApplied: Boolean = false
    private var origTopBarBg: android.graphics.drawable.Drawable? = null
    private var origBottomBarBg: android.graphics.drawable.Drawable? = null
    private var origOmniboxBg: android.graphics.drawable.Drawable? = null
    private var origNtpBg: android.graphics.drawable.Drawable? = null
    private var origStatusBarColor: Int? = null
    private var origNavBarColor: Int? = null
    private var switcherMode = SWITCHER_NORMAL
    private var activePopup: PopupWindow? = null
    private var pendingVoiceCallback: ((String) -> Unit)? = null
    private var pendingRuntimePermCallback: ((Boolean) -> Unit)? = null
    private var pendingFilePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingGeckoFileCallback: ((Array<Uri>?) -> Unit)? = null
    private var customFullscreenView: View? = null
    private var customFullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var shownWebViewIncognitoNotice: Boolean = false
    private var lastVolumeKeyDownTimeMs: Long = 0L
    private var lastVolumeKeyCode: Int = 0
    private var downloadReceiverRegistered = false

    private lateinit var tabGridAdapter: TabGridAdapter
    private lateinit var tabGroupAdapter: TabGroupAdapter
    private lateinit var omniboxAdapter: OmniboxSuggestionAdapter
    private lateinit var cometVoiceController: CometVoiceController

    private val setupWizardLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        applyAppearancePreferences()
        renderNtp()
        renderActiveTab()
        if (res.resultCode == Activity.RESULT_OK && res.data?.getBooleanExtra(SetupWizardActivity.EXTRA_OPEN_GOOGLE_LOGIN, false) == true) {
            loadInActiveTab("https://accounts.google.com")
        }
    }

    private val singlePermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val cb = pendingRuntimePermCallback
        pendingRuntimePermCallback = null
        cb?.invoke(granted)
    }

    private val multiPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val allGranted = results.values.isNotEmpty() && results.values.all { it }
        val cb = pendingRuntimePermCallback
        pendingRuntimePermCallback = null
        cb?.invoke(allGranted)
    }

    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val dmId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (dmId <= 0L) return
            syncDownloadStatusFromManager(dmId)
        }
    }

    private val openUrlLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.getStringExtra(EXTRA_OPEN_URL)?.takeIf { it.isNotBlank() }?.let { loadInActiveTab(it) }
        }
    }

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        val cb = pendingVoiceCallback
        pendingVoiceCallback = null
        if (!spoken.isNullOrBlank()) {
            if (cb != null) cb(spoken) else navigateQueryOrUrl(spoken)
        }
    }

    private val fileChooserLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val data = res.data
        val uris: Array<Uri>? = if (res.resultCode == Activity.RESULT_OK && data != null) {
            val clip = data.clipData
            when {
                clip != null && clip.itemCount > 0 -> {
                    Array(clip.itemCount) { i -> clip.getItemAt(i).uri }.filterNotNull().toTypedArray().takeIf { it.isNotEmpty() }
                }
                data.data != null -> data.data?.let { arrayOf(it) }
                else -> WebChromeClient.FileChooserParams.parseResult(res.resultCode, data)
            }
        } else {
            null
        }
        pendingFilePathCallback?.let { cb ->
            pendingFilePathCallback = null
            runCatching { cb.onReceiveValue(uris) }
        }
        pendingGeckoFileCallback?.let { cb ->
            pendingGeckoFileCallback = null
            runCatching { cb(uris) }
        }
    }

    private fun launchSystemFileChooser(
        intent: Intent,
        webCallback: ValueCallback<Array<Uri>>? = null,
        geckoCallback: ((Array<Uri>?) -> Unit)? = null
    ): Boolean {
        pendingFilePathCallback?.let { runCatching { it.onReceiveValue(null) } }
        pendingGeckoFileCallback?.let { runCatching { it(null) } }
        pendingFilePathCallback = webCallback
        pendingGeckoFileCallback = geckoCallback
        return runCatching {
            fileChooserLauncher.launch(Intent.createChooser(intent, "Choose file"))
            true
        }.getOrElse {
            pendingFilePathCallback?.let { cb ->
                pendingFilePathCallback = null
                runCatching { cb.onReceiveValue(null) }
            }
            pendingGeckoFileCallback?.let { cb ->
                pendingGeckoFileCallback = null
                runCatching { cb(null) }
            }
            Toast.makeText(this, "No file or image picker app available", Toast.LENGTH_SHORT).show()
            false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ChromePrefs.applyThemeMode(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        UiAnimUtil.applySystemBarInsets(b.rootContainer)

        windowId = if (isSecondaryWindow) {
            intent?.data?.takeIf { it.scheme.equals("cos-window", true) }?.host?.takeIf { it.isNotBlank() }
                ?: ("win_" + java.util.UUID.randomUUID().toString().take(12))
        } else {
            "primary"
        }
        loadState()
        setupAdapters()
        setupClicks()
        setupOmnibox()
        setupTabSwitcher()
        setupFindBar()
        setupBackNavigation()

        b.webSwipeRefresh.setColorSchemeColors(ContextCompat.getColor(this, R.color.chrome_accent))
        // Require a deliberate pull at scrollY == 0 so scrolling up on webpages never triggers accidental reload
        b.webSwipeRefresh.setDistanceToTriggerSync(UiAnimUtil.dp(this, 170))
        b.webSwipeRefresh.setSlingshotDistance(UiAnimUtil.dp(this, 110))
        b.webSwipeRefresh.setOnChildScrollUpCallback { _, _ ->
            if (!ChromePrefs.isPullToRefreshEnabled(this)) return@setOnChildScrollUpCallback true
            val tab = activeTab() ?: return@setOnChildScrollUpCallback true
            if (isGeckoTabActive(tab.id)) {
                return@setOnChildScrollUpCallback true // Let GeckoView own vertical touch scroll
            }
            val wv = currentWebView() ?: return@setOnChildScrollUpCallback true
            wv.scrollY > 0 || wv.canScrollVertically(-1) || (innerCanScrollUp[tab.id] == true)
        }
        b.webSwipeRefresh.setOnRefreshListener {
            if (!ChromePrefs.isPullToRefreshEnabled(this)) {
                b.webSwipeRefresh.isRefreshing = false
                return@setOnRefreshListener
            }
            val gt = currentGeckoTab()
            if (gt != null) {
                gt.reload()
                b.webSwipeRefresh.isRefreshing = false
            } else {
                currentWebView()?.reload() ?: run { b.webSwipeRefresh.isRefreshing = false }
            }
        }

        SteroidsAiRouter.preWarmProviderCatalogs(this)
        com.frostysys.chrome.ext.ExtensionBackgroundHost.tabsProvider = { buildTabsJsonForExtensions() }
        runCatching { com.frostysys.chrome.ext.ExtensionBackgroundHost.ensureAllRunning(this) }

        cometVoiceController = CometVoiceController(
            host = this,
            centerPill = b.cometCenterPill,
            waveBar = b.cometWaveBar,
            btnStop = b.btnCometStop,
            stopSquare = b.cometStopSquare,
            overlayStack = b.cometOverlayStack,
            userSpeechCard = b.cometUserSpeechCard,
            tvUserSpeech = b.tvCometUserSpeech,
            responseCard = b.cometResponseCard,
            cardGlowBg = b.cometCardGlowBg,
            tvTranscript = b.tvCometTranscript,
            btnMute = b.btnCometMute,
            btnMic = b.btnCometMic,
            typingRow = b.cometTypingRow,
            etTypeInput = b.etCometTypeInput,
            btnTypeSend = b.btnCometTypeSend,
            bottomOffsetDp = {
                val hasBottomAddr = ChromePrefs.getAddressBarPosition(this) == ChromePrefs.ADDRESS_BAR_BOTTOM &&
                    activeTab()?.isNewTab == false
                val hasBottomBar = b.bottomToolbar.visibility == View.VISIBLE
                when {
                    hasBottomBar && hasBottomAddr -> 120
                    hasBottomBar || hasBottomAddr -> 64
                    else -> 12
                }
            },
            onExecuteAction = { action, value, extra -> executeAgentAction(action, value, extra) }
        )

        WebAutomationEngine.registerActiveBrowserHost(this)
        setupRecorderBar()
        handleIncomingIntent(intent)
        registerDownloadReceiver()
        activeEngineMode = com.frostysys.chrome.engine.BrowserEngineManager.activeEngineId(this)
        com.frostysys.chrome.engine.BrowserEngineManager.setCurrentActivity(this)
        com.frostysys.chrome.engine.BrowserEngineManager.setHostHandlers(
            onAmoInstallRequest = { directUrl, pageUrl, title ->
                handleGeckoAmoInstallRequest(directUrl, pageUrl, title)
            },
            onOpenNewTab = { url ->
                runOnUiThread { createNewTab(url, false) }
            }
        )
        com.frostysys.chrome.engine.BrowserEngineManager.setThemeChangedListener {
            runOnUiThread { applyFirefoxThemeIfActive() }
        }
        com.frostysys.chrome.engine.BrowserEngineManager.setAutomationRecordListener { selector, label, isInput ->
            runOnUiThread { handleRecordedElement(selector, label, isInput) }
        }
        com.frostysys.chrome.engine.BrowserEngineManager.pushFeatureConfig(this)
        applyAppearancePreferences()
        renderActiveTab()
        renderNtp()

        val isDebuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val skipSetupForDebug = isDebuggable && intent?.getBooleanExtra("extra_skip_setup", false) == true
        if (!ChromePrefs.isSetupCompleted(this) && !skipSetupForDebug) {
            setupWizardLauncher.launch(Intent(this, SetupWizardActivity::class.java))
        } else if (!skipSetupForDebug) {
            maybeCheckForUpdatesOnLaunch()
        }
    }

    private fun maybeCheckForUpdatesOnLaunch() {
        if (!ChromePrefs.isAutoCheckUpdatesEnabled(this)) return
        lifecycleScope.launch {
            val res = com.frostysys.chrome.util.ChromeUpdater.checkForUpdates()
            res.onSuccess { info ->
                if (!info.isUpdateAvailable) return@onSuccess
                if (ChromePrefs.getDismissedUpdateTag(this@MainActivity) == info.tagName) return@onSuccess
                if (isFinishing || isDestroyed) return@onSuccess
                com.frostysys.chrome.util.ChromeUpdater.showUpdateAvailableDialog(
                    activity = this@MainActivity,
                    scope = lifecycleScope,
                    info = info,
                    onLater = { ChromePrefs.setDismissedUpdateTag(this@MainActivity, info.tagName) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        WebAutomationEngine.registerActiveBrowserHost(this)
        com.frostysys.chrome.engine.BrowserEngineManager.setCurrentActivity(this)
        com.frostysys.chrome.engine.BrowserEngineManager.setHostHandlers(
            onAmoInstallRequest = { directUrl, pageUrl, title ->
                handleGeckoAmoInstallRequest(directUrl, pageUrl, title)
            },
            onOpenNewTab = { url ->
                runOnUiThread { createNewTab(url, false) }
            }
        )
        com.frostysys.chrome.engine.BrowserEngineManager.setThemeChangedListener {
            runOnUiThread { applyFirefoxThemeIfActive() }
        }
        com.frostysys.chrome.engine.BrowserEngineManager.setAutomationRecordListener { selector, label, isInput ->
            runOnUiThread { handleRecordedElement(selector, label, isInput) }
        }
        val currentEngine = com.frostysys.chrome.engine.BrowserEngineManager.activeEngineId(this)
        if (activeEngineMode.isNotEmpty() && activeEngineMode != currentEngine) {
            activeEngineMode = currentEngine
            releaseAllBrowserViews()
            Toast.makeText(
                this,
                "Switched to ${com.frostysys.chrome.engine.BrowserEngineManager.activeEngineLabel(this)}",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            activeEngineMode = currentEngine
        }
        com.frostysys.chrome.engine.BrowserEngineManager.pushFeatureConfig(this)
        currentWebView()?.onResume()
        currentGeckoTab()?.let {
            it.setActive(true)
            it.attachToPersistentView()
        }
        applyAppearancePreferences()
        renderNtp()
        renderActiveTab()
    }

    override fun onPause() {
        captureActiveThumbnail()
        currentGeckoTab()?.setActive(false)
        currentWebView()?.onPause()
        saveTabsScoped()
        ChromeStore.saveTabGroups(this, tabGroups)
        runCatching { CookieManager.getInstance().flush() }
        super.onPause()
    }

    override fun onStop() {
        runCatching { CookieManager.getInstance().flush() }
        super.onStop()
    }

    override fun onDestroy() {
        if (::cometVoiceController.isInitialized) cometVoiceController.destroy()
        com.frostysys.chrome.ext.ExtensionBackgroundHost.stopAll()
        WebAutomationEngine.registerActiveBrowserHost(null)
        activePopup?.dismiss()
        if (downloadReceiverRegistered) {
            runCatching { unregisterReceiver(downloadCompleteReceiver) }
            downloadReceiverRegistered = false
        }
        com.frostysys.chrome.engine.BrowserEngineManager.setCurrentActivity(null)
        releaseAllBrowserViews()
        super.onDestroy()
    }

    private fun releaseAllBrowserViews() {
        webViews.values.forEach { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        webViews.clear()
        geckoTabs.values.forEach { gt ->
            runCatching { gt.destroy() }
        }
        geckoTabs.clear()
        persistentGeckoView?.let { gv ->
            com.frostysys.chrome.engine.BrowserEngineManager.detachSessionFromPersistentView(gv)
            (gv.parent as? ViewGroup)?.removeView(gv)
        }
        persistentGeckoView = null
        b.webViewHost.removeAllViews()
    }

    private fun saveTabsScoped() {
        ChromeStore.saveTabs(this, tabs, activeTabId, windowId)
    }

    private fun openNewWindow(initialUrl: String? = null) {
        val newWinId = "win_" + java.util.UUID.randomUUID().toString().take(12)
        val launchIntent = Intent(this, SecondaryBrowserActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("cos-window://$newWinId")
            var flags = Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                Intent.FLAG_ACTIVITY_NEW_TASK
            val isTabletOrSplit = isInMultiWindowMode || resources.configuration.smallestScreenWidthDp >= 600
            if (isTabletOrSplit) {
                flags = flags or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
            }
            addFlags(flags)
            if (!initialUrl.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_URL, initialUrl)
            }
        }
        runCatching { startActivity(launchIntent) }
            .onFailure { Toast.makeText(this, "Could not open new window", Toast.LENGTH_SHORT).show() }
    }

    override fun getVisibleWebViewForBridge(): WebView? = currentWebView()
    override fun loadUrlInVisibleTab(url: String) {
        runOnUiThread { loadInActiveTab(url) }
    }

    fun getActiveTabForAgent(): BrowserTab? = activeTab()

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun registerDownloadReceiver() {
        if (downloadReceiverRegistered) return
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(downloadCompleteReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(downloadCompleteReceiver, filter)
        }
        downloadReceiverRegistered = true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if ((code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            ChromePrefs.isAiEnabled(this) &&
            ChromePrefs.isVolumeTriggerEnabled(this)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (code == lastVolumeKeyCode && (now - lastVolumeKeyDownTimeMs) in 80L..420L) {
                        lastVolumeKeyDownTimeMs = 0L
                        launchVoiceAgent()
                        return true
                    }
                    lastVolumeKeyDownTimeMs = now
                    lastVolumeKeyCode = code
                } else if (event.isLongPress) {
                    launchVoiceAgent()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_OPEN_URL)?.takeIf { it.isNotBlank() }?.let { openUrl ->
            intent.removeExtra(EXTRA_OPEN_URL)
            b.rootContainer.post {
                if (tabs.size == 1 && tabs.first().isNewTab) loadInActiveTab(openUrl)
                else createNewTab(openUrl, false)
            }
            return
        }
        intent.getStringExtra(EXTRA_OPEN_STORE_URL)?.takeIf { it.isNotBlank() }?.let { storeUrl ->
            intent.removeExtra(EXTRA_OPEN_STORE_URL)
            b.rootContainer.post { openStoreInNewTab(storeUrl) }
            return
        }
        intent.getStringExtra(EXTRA_RUN_TRIGGER_ID)?.takeIf { it.isNotBlank() }?.let { id ->
            intent.removeExtra(EXTRA_RUN_TRIGGER_ID)
            runSavedTriggerById(id)
            return
        }
        intent.getStringExtra(EXTRA_RECORD_TRIGGER_URL)?.takeIf { it.isNotBlank() }?.let { url ->
            intent.removeExtra(EXTRA_RECORD_TRIGGER_URL)
            startTriggerRecording(url)
            return
        }
        intent.getStringExtra(EXTRA_RECORD_AI_API_URL)?.takeIf { it.isNotBlank() }?.let { url ->
            val name = intent.getStringExtra(EXTRA_RECORD_AI_API_NAME).orEmpty().ifBlank { "Web AI API" }
            intent.removeExtra(EXTRA_RECORD_AI_API_URL)
            intent.removeExtra(EXTRA_RECORD_AI_API_NAME)
            startAiApiRecording(name, url)
            return
        }

        when (intent.action) {
            com.frostysys.chrome.util.AppIntents.ACTION_OPEN_INCOGNITO -> {
                createNewTab(url = BrowserTab.INCOGNITO_URL, incognito = true)
                return
            }
            com.frostysys.chrome.util.AppIntents.ACTION_OPEN_DINO -> {
                createNewTab(url = "steroids://dino", incognito = false)
                return
            }
            com.frostysys.chrome.util.AppIntents.ACTION_OPEN_AI -> {
                b.rootContainer.post { showAskSteroidsSheet() }
                return
            }
            com.frostysys.chrome.util.AppIntents.ACTION_OPEN_VOICE_AGENT -> {
                b.rootContainer.post { launchVoiceAgent() }
                return
            }
            com.frostysys.chrome.util.AppIntents.ACTION_OPEN_TABS -> {
                b.rootContainer.post { openTabSwitcher() }
                return
            }
            com.frostysys.chrome.util.AppIntents.ACTION_DOWNLOAD_URL -> {
                val dlUrl = intent.getStringExtra(com.frostysys.chrome.util.AppIntents.EXTRA_URL) ?: intent.dataString
                val dlName = intent.getStringExtra(com.frostysys.chrome.util.AppIntents.EXTRA_FILE_NAME)
                if (!dlUrl.isNullOrBlank() && (dlUrl.startsWith("http://") || dlUrl.startsWith("https://"))) {
                    promptExternalDownload(dlUrl, dlName)
                }
                return
            }
        }

        val dataUri = intent.data
        if (dataUri != null && dataUri.scheme.equals(com.frostysys.chrome.util.AppIntents.SCHEME, ignoreCase = true)) {
            val host = dataUri.host?.lowercase().orEmpty()
            when (host) {
                "dino" -> createNewTab(url = "steroids://dino", incognito = false)
                "incognito" -> createNewTab(url = BrowserTab.INCOGNITO_URL, incognito = true)
                "newtab", "home" -> createNewTab(url = BrowserTab.NEW_TAB_URL, incognito = false)
                "ai" -> b.rootContainer.post { showAskSteroidsSheet() }
                "voice" -> b.rootContainer.post { launchVoiceAgent() }
                "tabs" -> b.rootContainer.post { openTabSwitcher() }
                "open" -> dataUri.getQueryParameter("url")?.takeIf { it.isNotBlank() }?.let { createNewTab(url = it, incognito = false) }
                "download" -> dataUri.getQueryParameter("url")?.takeIf { it.isNotBlank() }?.let { dlUrl ->
                    promptExternalDownload(dlUrl, dataUri.getQueryParameter("name"))
                }
                else -> com.frostysys.chrome.util.AppIntents.routeDeepLinkToActivity(this, dataUri)?.let {
                    startActivity(it)
                }
            }
            return
        }

        val dataUrl = intent.dataString
        if (!dataUrl.isNullOrBlank() && (dataUrl.startsWith("http://") || dataUrl.startsWith("https://"))) {
            createNewTab(url = dataUrl, incognito = false)
        } else if (intent.action == Intent.ACTION_WEB_SEARCH) {
            val q = intent.getStringExtra("query") ?: return
            createNewTab(url = buildSearchUrl(q), incognito = false)
        }
    }

    private fun loadState() {
        tabs.clear()
        tabGroups.clear()
        tabGroups.addAll(ChromeStore.loadTabGroups(this))
        val startupMode = ChromePrefs.getStartupMode(this)
        val startupUrls = ChromePrefs.getStartupUrls(this)
        when (startupMode) {
            ChromePrefs.STARTUP_NTP -> {
                val first = BrowserTab(url = BrowserTab.NEW_TAB_URL, title = "New tab")
                tabs.add(first)
                activeTabId = first.id
            }
            ChromePrefs.STARTUP_SPECIFIC -> {
                if (startupUrls.isNotEmpty()) {
                    startupUrls.forEach { raw ->
                        val normalized = if (raw.contains("://")) raw else "https://$raw"
                        tabs.add(BrowserTab(url = normalized, title = FaviconLoader.displayHost(normalized)))
                    }
                    activeTabId = tabs.first().id
                } else {
                    val first = BrowserTab(url = BrowserTab.NEW_TAB_URL, title = "New tab")
                    tabs.add(first)
                    activeTabId = first.id
                }
            }
            else -> {
                tabs.addAll(ChromeStore.loadTabs(this, windowId))
                if (tabs.isEmpty()) {
                    val first = BrowserTab(url = BrowserTab.NEW_TAB_URL, title = "New tab")
                    tabs.add(first)
                    activeTabId = first.id
                } else {
                    val savedActive = ChromeStore.getActiveTabId(this, windowId)
                    activeTabId = tabs.firstOrNull { it.id == savedActive }?.id ?: tabs.first().id
                }
            }
        }
    }

    private fun activeTab(): BrowserTab? = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    private fun currentWebView(): WebView? = activeTabId?.let { webViews[it] }
    private fun currentGeckoTab(): com.frostysys.chrome.engine.GeckoTabController? = activeTabId?.let { geckoTabs[it] }
    private fun isGeckoTabActive(tabId: String?): Boolean = tabId != null && geckoTabs.containsKey(tabId)
    private fun useGeckoEngine(): Boolean = com.frostysys.chrome.engine.BrowserEngineManager.isUsingGecko(this)
    private fun useGeckoForUrl(url: String): Boolean =
        useGeckoEngine() && (isDinoUrl(url) || !ChromePrefs.isSiteForcedWebView(this, url))
    private fun useGeckoForTab(tab: BrowserTab): Boolean = useGeckoForUrl(tab.url)

    private fun switchTabEngineAndReload(tab: BrowserTab, forceWebView: Boolean) {
        ChromePrefs.setSiteForcedWebView(this, tab.url, forceWebView)
        geckoTabs.remove(tab.id)?.let { gt ->
            runCatching { gt.destroy() }
        }
        webViews.remove(tab.id)?.let { wv ->
            runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
            runCatching { wv.destroy() }
        }
        renderActiveTab()
        val label = if (forceWebView) "Android WebView" else "GeckoView"
        Toast.makeText(this, "Switched ${FaviconLoader.displayHost(tab.url)} to $label", Toast.LENGTH_SHORT).show()
    }

    private fun setupAdapters() {
        tabGridAdapter = TabGridAdapter(
            onSelect = { tab ->
                activeTabId = tab.id
                tab.lastActiveAtMs = System.currentTimeMillis()
                closeTabSwitcher()
                renderActiveTab()
            },
            onClose = { tab -> closeTab(tab) },
            onLongPress = { tab -> showTabContextDialog(tab) }
        )
        tabGroupAdapter = TabGroupAdapter(
            onOpenGroup = { group -> showTabGroupModal(group) },
            onGroupMore = { group, _ -> showTabGroupOptions(group) }
        )
        omniboxAdapter = OmniboxSuggestionAdapter(
            onPick = { sug ->
                closeOmnibox()
                loadInActiveTab(sug.targetUrl)
            },
            onInsert = { sug ->
                b.etOmniboxInput.setText(if (sug.isUrl) sug.targetUrl else sug.title)
                b.etOmniboxInput.setSelection(b.etOmniboxInput.text.length)
            }
        )
        b.rvOmniboxSuggestions.layoutManager = LinearLayoutManager(this)
        b.rvOmniboxSuggestions.adapter = omniboxAdapter
    }

    private fun setupClicks() {
        // NTP controls
        b.ivNtpAppLogo.setOnClickListener {
            UiAnimUtil.startSlideActivity(
                this,
                Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SCREEN, SettingsActivity.SCREEN_LOGO)
            )
        }
        b.ntpOmnibox.setOnClickListener { openOmnibox("") }
        b.btnNtpOmniboxPlus.setOnClickListener { showAskSteroidsSheet() }
        b.btnNtpVoice.setOnClickListener {
            if (ChromePrefs.isAiEnabled(this)) launchVoiceAgent() else launchVoiceSearch(null)
        }
        b.btnNtpLens.setOnClickListener { launchGoogleLens() }
        b.btnNtpAiMode.setOnClickListener { showAskSteroidsSheet() }
        b.btnNtpIncognito.setOnClickListener { createNewTab(BrowserTab.INCOGNITO_URL, incognito = true) }
        b.btnNtpAccount.setOnClickListener {
            UiAnimUtil.startSlideActivity(this, Intent(this, SettingsActivity::class.java))
        }
        b.btnNtpMore.setOnClickListener { showChromeOverflowMenu(it, isWebpage = false) }
        b.btnIncognitoMore.setOnClickListener { showChromeOverflowMenu(it, isWebpage = false) }
        b.incognitoOmnibox.setOnClickListener { openOmnibox("") }

        // Web address bar
        b.btnWebHome.setOnClickListener { triggerToolbarAction(ChromePrefs.getTopBarHomeSlot(this)) }
        b.ivSiteStatus.setOnClickListener { showSiteInfoSheet() }
        b.webOmniboxPill.setOnClickListener { openOmnibox(activeTab()?.url.orEmpty()) }
        b.webOmniboxPill.setOnLongClickListener { showSiteInfoSheet(); true }
        b.btnWebShortcut.setOnClickListener { triggerToolbarAction(ChromePrefs.getTopBarShareSlot(this)) }
        b.btnWebTabs.setOnClickListener { triggerToolbarAction(ChromePrefs.getTopBarTabsSlot(this)) }
        b.btnWebMore.setOnClickListener { showChromeOverflowMenu(it, isWebpage = true) }

        // Bottom toolbar (all 4 slots customizable; default: Downloads, Steroids, New tab, Tabs)
        b.btnBottomHome.setOnClickListener { triggerToolbarAction(ChromePrefs.getBottomBarSlot1(this)) }
        b.btnBottomSteroids.setOnClickListener { triggerToolbarAction(ChromePrefs.getBottomBarSlot2(this)) }
        b.btnBottomNewTab.setOnClickListener { triggerToolbarAction(ChromePrefs.getBottomBarSlot3(this)) }
        b.btnBottomTabs.setOnClickListener { triggerToolbarAction(ChromePrefs.getBottomBarSlot4(this)) }
    }

    private fun applyAppearancePreferences() {
        val aiOn = ChromePrefs.isAiEnabled(this)
        val showBottom = ChromePrefs.isBottomToolbarEnabled(this) && recordMode == RecordMode.NONE
        b.bottomToolbar.visibility = if (showBottom) View.VISIBLE else View.GONE
        b.recordingPromptBar.visibility = if (recordMode != RecordMode.NONE) View.VISIBLE else View.GONE
        b.btnNtpAiMode.visibility = if (aiOn) View.VISIBLE else View.GONE
        // Hide second New Tab / plus button in top search bar when bottom toolbar is enabled or AI is off
        b.btnNtpOmniboxPlus.visibility = if (!showBottom && aiOn) View.VISIBLE else View.GONE
        val ptrEnabled = ChromePrefs.isPullToRefreshEnabled(this)
        b.webSwipeRefresh.isEnabled = ptrEnabled
        if (!ptrEnabled) b.webSwipeRefresh.isRefreshing = false

        LogoHelper.applySelectedLogo(this, b.ivNtpAppLogo)

        // Move webpage address bar between top & bottom of browserColumn
        val posBottom = ChromePrefs.getAddressBarPosition(this) == ChromePrefs.ADDRESS_BAR_BOTTOM
        val col = b.browserColumn
        col.removeView(b.topWebToolbar)
        if (posBottom) {
            val insertIdx = col.indexOfChild(b.bottomToolbar).coerceAtLeast(col.childCount)
            col.addView(b.topWebToolbar, insertIdx)
        } else {
            col.addView(b.topWebToolbar, 0)
        }

        // Apply all customizable top-bar slots (Left default: Home, Share default: Share, Tabs default: Hidden)
        applyTopBarSlot(
            container = b.btnWebHome,
            iconView = b.ivWebHomeIcon,
            countView = b.tvWebHomeTabCount,
            actionId = ChromePrefs.getTopBarHomeSlot(this)
        )
        applyTopBarSlot(
            container = b.btnWebShortcut,
            iconView = b.ivWebShortcutIcon,
            countView = b.tvWebShortcutTabCount,
            actionId = ChromePrefs.getTopBarShareSlot(this)
        )
        applyTopBarSlot(
            container = b.btnWebTabs,
            iconView = b.ivWebTabsCustomIcon,
            countView = b.tvWebTabCount,
            actionId = ChromePrefs.getTopBarTabsSlot(this)
        )

        // Apply all customizable bottom-bar slots (defaults: Downloads, Steroids, New tab, Tabs)
        applyTopBarSlot(
            container = b.btnBottomHome,
            iconView = b.ivBottomHomeIcon,
            countView = b.tvBottomHomeTabCount,
            actionId = ChromePrefs.getBottomBarSlot1(this)
        )
        val slot2Action = ChromePrefs.getBottomBarSlot2(this)
        applyTopBarSlot(
            container = b.btnBottomSteroids,
            iconView = b.ivBottomSteroidsIcon,
            countView = b.tvBottomSteroidsTabCount,
            actionId = if (slot2Action == ToolbarActionCatalog.ASK_STEROIDS && !ChromePrefs.isShowSteroidsInToolbar(this)) {
                ToolbarActionCatalog.NONE
            } else slot2Action
        )
        applyTopBarSlot(
            container = b.btnBottomNewTab,
            iconView = b.ivBottomNewTabIcon,
            countView = b.tvBottomNewTabCount,
            actionId = ChromePrefs.getBottomBarSlot3(this)
        )
        applyTopBarSlot(
            container = b.btnBottomTabs,
            iconView = b.ivBottomTabsCustomIcon,
            countView = b.tvBottomTabCount,
            actionId = ChromePrefs.getBottomBarSlot4(this)
        )

        updateNtpBrandWordmark()
        updateTabCounts()
        applyFirefoxThemeIfActive()
        if (::cometVoiceController.isInitialized) cometVoiceController.updateCardBottomMargin()
    }

    private fun applyFirefoxThemeIfActive() {
        val palette = com.frostysys.chrome.util.FirefoxThemeHelper.getActivePalette(this)
        if (!useGeckoEngine() || palette == null) {
            if (firefoxThemeApplied) {
                origTopBarBg?.let { b.topWebToolbar.background = it }
                origBottomBarBg?.let { b.bottomToolbar.background = it }
                origOmniboxBg?.let { b.webOmniboxPill.background = it }
                origNtpBg?.let { b.ntpScrollView.background = it }
                val defaultIcon = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.chrome_icon_tint))
                val defaultText = ContextCompat.getColor(this, R.color.chrome_text_primary)
                b.tvWebUrl.setTextColor(defaultText)
                b.tvWebTabCount.setTextColor(defaultText)
                b.tvBottomTabCount.setTextColor(defaultText)
                listOf(
                    b.ivWebHomeIcon, b.ivWebShortcutIcon, b.ivWebTabsCustomIcon,
                    b.ivBottomHomeIcon, b.ivBottomSteroidsIcon, b.ivBottomNewTabIcon,
                    b.ivBottomTabsCustomIcon, b.btnWebMore, b.ivSiteStatus
                ).forEach { it.imageTintList = defaultIcon }
                origStatusBarColor?.let { window.statusBarColor = it }
                origNavBarColor?.let { window.navigationBarColor = it }
                firefoxThemeApplied = false
            }
            return
        }

        if (!firefoxThemeApplied) {
            origTopBarBg = b.topWebToolbar.background
            origBottomBarBg = b.bottomToolbar.background
            origOmniboxBg = b.webOmniboxPill.background
            origNtpBg = b.ntpScrollView.background
            origStatusBarColor = window.statusBarColor
            origNavBarColor = window.navigationBarColor
            firefoxThemeApplied = true
        }

        val frameBg = palette.toolbarColor ?: palette.frameColor
        val iconTintColor = palette.iconsColor
            ?: palette.toolbarTextColor
            ?: frameBg?.let { com.frostysys.chrome.util.FirefoxThemeHelper.contrastTextFor(it) }
            ?: ContextCompat.getColor(this, R.color.chrome_icon_tint)
        val iconCsl = ColorStateList.valueOf(iconTintColor)

        frameBg?.let { bg ->
            b.topWebToolbar.setBackgroundColor(bg)
            b.bottomToolbar.setBackgroundColor(bg)
            window.statusBarColor = palette.frameColor ?: bg
            window.navigationBarColor = bg
            val darkBar = com.frostysys.chrome.util.FirefoxThemeHelper.isColorDark(bg)
            val insetsCtrl = androidx.core.view.WindowCompat.getInsetsController(window, b.rootContainer)
            insetsCtrl.isAppearanceLightStatusBars = !darkBar
            insetsCtrl.isAppearanceLightNavigationBars = !darkBar
        }

        val fieldBg = palette.toolbarFieldColor
        if (fieldBg != null) {
            val pillDrawable = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = UiAnimUtil.dp(this@MainActivity, 24).toFloat()
                setColor(fieldBg)
            }
            b.webOmniboxPill.background = pillDrawable
            val fieldText = palette.toolbarFieldTextColor
                ?: com.frostysys.chrome.util.FirefoxThemeHelper.contrastTextFor(fieldBg)
            b.tvWebUrl.setTextColor(fieldText)
            b.ivSiteStatus.imageTintList = ColorStateList.valueOf(fieldText)
        } else {
            b.tvWebUrl.setTextColor(iconTintColor)
            b.ivSiteStatus.imageTintList = iconCsl
        }

        b.tvWebTabCount.setTextColor(iconTintColor)
        b.tvBottomTabCount.setTextColor(iconTintColor)
        listOf(
            b.ivWebHomeIcon, b.ivWebShortcutIcon, b.ivWebTabsCustomIcon,
            b.ivBottomHomeIcon, b.ivBottomSteroidsIcon, b.ivBottomNewTabIcon,
            b.ivBottomTabsCustomIcon, b.btnWebMore
        ).forEach { it.imageTintList = iconCsl }

        palette.ntpBackgroundColor?.let { ntpBg ->
            b.ntpScrollView.setBackgroundColor(ntpBg)
        }
    }

    private fun applyTopBarSlot(
        container: View,
        iconView: ImageView,
        countView: TextView,
        actionId: String
    ) {
        val aiAction = actionId == ToolbarActionCatalog.ASK_STEROIDS || actionId == ToolbarActionCatalog.LIVE_VOICE
        if (actionId == ToolbarActionCatalog.NONE || (aiAction && !ChromePrefs.isAiEnabled(this))) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        val spec = ToolbarActionCatalog.find(actionId)
        container.contentDescription = spec.label
        if (actionId == ToolbarActionCatalog.TABS) {
            iconView.visibility = View.GONE
            countView.visibility = View.VISIBLE
        } else {
            countView.visibility = View.GONE
            iconView.visibility = View.VISIBLE
            val res = if (actionId == ToolbarActionCatalog.BOOKMARK && ChromeStore.isBookmarked(this, activeTab()?.url)) {
                R.drawable.ic_star_filled
            } else spec.iconRes
            iconView.setImageResource(res)
        }
    }

    private fun triggerToolbarAction(actionId: String) {
        val tab = activeTab()
        val wv = currentWebView()
        when (actionId) {
            ToolbarActionCatalog.NONE -> Unit
            ToolbarActionCatalog.HOME -> {
                val home = ChromePrefs.getHomepageUrl(this)
                loadInActiveTab(if (home.isBlank() || home == "chrome://newtab") BrowserTab.NEW_TAB_URL else home)
            }
            ToolbarActionCatalog.TABS -> openTabSwitcher()
            ToolbarActionCatalog.SHARE -> shareCurrentPage()
            ToolbarActionCatalog.BACK -> {
                val gt = currentGeckoTab()
                if (gt != null) { if (gt.canGoBack) gt.goBack() }
                else if (wv?.canGoBack() == true) wv.goBack()
            }
            ToolbarActionCatalog.FORWARD -> {
                val gt = currentGeckoTab()
                if (gt != null) { if (gt.canGoForward) gt.goForward() }
                else if (wv?.canGoForward() == true) wv.goForward()
            }
            ToolbarActionCatalog.RELOAD -> {
                val gt = currentGeckoTab()
                if (gt != null) gt.reload() else wv?.reload()
            }
            ToolbarActionCatalog.BOOKMARK -> {
                if (tab != null && !tab.isNewTab) {
                    val saved = ChromeStore.toggleBookmark(this, tab.title, tab.url)
                    Toast.makeText(this, if (saved) "Bookmarked" else "Bookmark removed", Toast.LENGTH_SHORT).show()
                    applyAppearancePreferences()
                }
            }
            ToolbarActionCatalog.FULLSCREEN -> toggleFullscreenMode()
            ToolbarActionCatalog.NEW_TAB -> createNewTab(
                if (tab?.isIncognito == true) BrowserTab.INCOGNITO_URL else BrowserTab.NEW_TAB_URL,
                tab?.isIncognito == true
            )
            ToolbarActionCatalog.NEW_INCOGNITO_TAB -> createNewTab(BrowserTab.INCOGNITO_URL, true)
            ToolbarActionCatalog.ADD_TO_GROUP -> tab?.let { showAddToGroupDialog(it) }
            ToolbarActionCatalog.NEW_WINDOW -> openNewWindow()
            ToolbarActionCatalog.HISTORY -> openUrlLauncher.launch(Intent(this, HistoryActivity::class.java))
            ToolbarActionCatalog.DELETE_DATA -> UiAnimUtil.startSlideActivity(this, Intent(this, DeleteDataActivity::class.java))
            ToolbarActionCatalog.DOWNLOADS_QUICK -> openUrlLauncher.launch(Intent(this, DownloadsActivity::class.java))
            ToolbarActionCatalog.BOOKMARKS_LIST -> openUrlLauncher.launch(Intent(this, BookmarksActivity::class.java))
            ToolbarActionCatalog.RECENT_TABS -> openUrlLauncher.launch(Intent(this, RecentTabsActivity::class.java))
            ToolbarActionCatalog.INSTALL_SHORTCUT -> showInstallAndShortcutSheet()
            ToolbarActionCatalog.FIND_IN_PAGE -> openFindBar()
            ToolbarActionCatalog.TRANSLATE -> translateCurrentPage()
            ToolbarActionCatalog.VIEW_SOURCE -> openViewSourceForCurrentTab()
            ToolbarActionCatalog.DESKTOP_SITE -> {
                if (tab != null) {
                    tab.desktopMode = !tab.desktopMode
                    val gt = currentGeckoTab()
                    if (gt != null) {
                        gt.setDesktopMode(tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this))
                        gt.reload()
                    } else {
                        wv?.let { applyWebViewPrefs(it, tab); it.reload() }
                    }
                    Toast.makeText(this, if (tab.desktopMode) "Desktop site ON" else "Desktop site OFF", Toast.LENGTH_SHORT).show()
                }
            }
            ToolbarActionCatalog.VOICE_SEARCH -> launchVoiceSearch(null)
            ToolbarActionCatalog.LIVE_VOICE -> launchVoiceAgent()
            ToolbarActionCatalog.ASK_STEROIDS -> showAskSteroidsSheet()
            ToolbarActionCatalog.TRIGGERS -> UiAnimUtil.startSlideActivity(this, Intent(this, TriggersActivity::class.java))
            ToolbarActionCatalog.EXTENSIONS -> showExtensionsQuickSheet()
            ToolbarActionCatalog.SETTINGS -> UiAnimUtil.startSlideActivity(this, Intent(this, SettingsActivity::class.java))
            ToolbarActionCatalog.CUSTOMISE_NTP -> showCustomiseNtpSheet()
            ToolbarActionCatalog.HELP -> openHelpDocumentation()
            else -> Unit
        }
    }

    private fun openHelpDocumentation() {
        loadInActiveTab(ToolbarActionCatalog.HELP_DOCS_URL)
    }

    // ── NTP Rendering (Clean, Authentic Search Engine Branding, Zero Fake News) ───────────────
    private fun updateNtpBrandWordmark() {
        val eng = ChromePrefs.getSearchEngine(this)
        b.tvNtpOmniboxHint.text = "Search ${eng.displayName} or type URL"
        val showLogo = ChromePrefs.isShowSearchEngineLogo(this)
        b.llNtpBrand.visibility = if (showLogo) View.VISIBLE else View.GONE
        if (!showLogo) return
        if (eng == SearchEngine.GOOGLE) {
            b.ivNtpEngineIcon.visibility = View.GONE
            val ssb = SpannableStringBuilder("Google")
            val cols = intArrayOf(
                Color.parseColor("#4285F4"),
                Color.parseColor("#EA4335"),
                Color.parseColor("#FBBC04"),
                Color.parseColor("#4285F4"),
                Color.parseColor("#34A853"),
                Color.parseColor("#EA4335")
            )
            cols.forEachIndexed { idx, c ->
                ssb.setSpan(ForegroundColorSpan(c), idx, idx + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            b.tvNtpLogo.text = ssb
            b.tvNtpLogo.textSize = 48f
        } else {
            b.ivNtpEngineIcon.setImageResource(LogoHelper.getSearchEngineIconRes(eng))
            b.ivNtpEngineIcon.visibility = View.VISIBLE
            b.tvNtpLogo.setTextColor(eng.badgeColor)
            b.tvNtpLogo.text = eng.displayName
            b.tvNtpLogo.textSize = if (eng == SearchEngine.BING) 32f else 38f
        }
    }

    private fun renderNtp() {
        updateNtpBrandWordmark()
        LogoHelper.applySelectedLogo(this, b.ivNtpAppLogo)
        val showShortcuts = ChromePrefs.isShowShortcuts(this)
        b.ntpShortcutsCard.visibility = if (showShortcuts) View.VISIBLE else View.GONE
        if (showShortcuts) {
            b.ntpShortcutsCard.removeAllViews()
            val shortcuts = ChromeStore.loadShortcuts(this).take(3)
            shortcuts.forEach { sc ->
                val v = layoutInflater.inflate(R.layout.item_shortcut, b.ntpShortcutsCard, false)
                FaviconLoader.load(v.findViewById(R.id.ivShortcutIcon), sc.url, sc.title)
                v.findViewById<TextView>(R.id.tvShortcutLabel).text = sc.title
                v.setOnClickListener { loadInActiveTab(sc.url) }
                v.setOnLongClickListener {
                    showShortcutOptions(sc)
                    true
                }
                b.ntpShortcutsCard.addView(v)
            }
            val addView = layoutInflater.inflate(R.layout.item_shortcut, b.ntpShortcutsCard, false)
            val iv = addView.findViewById<ImageView>(R.id.ivShortcutIcon)
            iv.setImageResource(R.drawable.ic_add)
            iv.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.chrome_icon_tint))
            addView.findViewById<TextView>(R.id.tvShortcutLabel).setText(R.string.add_new)
            addView.setOnClickListener { showAddShortcutDialog() }
            b.ntpShortcutsCard.addView(addView)
        }
    }

    private fun showShortcutOptions(sc: ShortcutItem) {
        SteroidsExpressiveDialog.showItems(
            context = this,
            title = sc.title,
            message = sc.url,
            badge = "SHORTCUT",
            iconRes = R.drawable.ic_globe,
            items = listOf(
                "Open in new tab" to "Loads inside a normal tab",
                "Open in new window" to "Opens in a separate browser window",
                "Remove shortcut" to "Hide from New Tab page"
            )
        ) { which ->
            when (which) {
                0 -> createNewTab(sc.url, false)
                1 -> openNewWindow(sc.url)
                2 -> {
                    val list = ChromeStore.loadShortcuts(this)
                    val removedIdx = list.indexOfFirst { it.id == sc.id }
                    if (removedIdx >= 0) {
                        list.removeAt(removedIdx)
                        ChromeStore.saveShortcuts(this, list)
                        renderNtp()
                        Snackbar.make(b.rootContainer, R.string.site_hidden_msg, Snackbar.LENGTH_LONG)
                            .setAction(R.string.undo) {
                                val restore = ChromeStore.loadShortcuts(this)
                                restore.add(removedIdx.coerceAtMost(restore.size), sc)
                                ChromeStore.saveShortcuts(this, restore)
                                renderNtp()
                            }.show()
                    }
                }
            }
        }
    }

    private fun showAddShortcutDialog() {
        val etName = SteroidsExpressiveDialog.makePillInput(this, "Name (e.g. Reddit)")
        val etUrl = SteroidsExpressiveDialog.makePillInput(
            this,
            "URL (e.g. reddit.com)",
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        )
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(etName)
            addView(etUrl)
        }
        SteroidsExpressiveDialog.show(
            context = this,
            title = "Add shortcut",
            badge = "NEW TAB",
            iconRes = R.drawable.ic_add,
            customView = box,
            primaryLabel = "Add",
            onPrimary = {
                var url = etUrl.text.toString().trim()
                if (url.isBlank()) return@show
                if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) url = "https://$url"
                val name = etName.text.toString().trim().ifBlank { FaviconLoader.displayHost(url) }
                val list = ChromeStore.loadShortcuts(this)
                list.add(0, ShortcutItem(title = name, url = url))
                ChromeStore.saveShortcuts(this, list)
                renderNtp()
            },
            secondaryLabel = "Cancel"
        )
    }

    // ── Tabs & WebView Management ─────────────────────────────────────────────────────────────
    private fun createNewTab(url: String, incognito: Boolean, groupId: String? = null): BrowserTab {
        captureActiveThumbnail()
        val tab = BrowserTab(
            url = url,
            title = if (incognito) "Incognito" else "New tab",
            isIncognito = incognito,
            groupId = groupId
        )
        tabs.add(tab)
        activeTabId = tab.id
        saveTabsScoped()
        renderActiveTab()
        updateTabCounts()
        return tab
    }

    private fun closeTab(tab: BrowserTab) {
        val idx = tabs.indexOfFirst { it.id == tab.id }
        if (idx < 0) return
        if (!tab.isIncognito && !tab.isNewTab) ChromeStore.addClosedTab(this, tab)
        ChromeStore.deleteTabThumbnail(this, tab.id)
        webViews.remove(tab.id)?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        geckoTabs.remove(tab.id)?.let { gt ->
            runCatching { gt.destroy() }
        }
        tabs.removeAt(idx)
        if (tabs.isEmpty()) {
            val fresh = BrowserTab()
            tabs.add(fresh)
            activeTabId = fresh.id
        } else if (activeTabId == tab.id) {
            activeTabId = tabs.getOrNull((idx - 1).coerceAtLeast(0))?.id ?: tabs.first().id
        }
        saveTabsScoped()
        updateTabCounts()
        refreshSwitcherLists()
        renderActiveTab()
    }

    private fun loadInActiveTab(rawUrl: String) {
        val tab = activeTab() ?: createNewTab(BrowserTab.NEW_TAB_URL, false)
        var target = rawUrl.trim()
        if (target == BrowserTab.NEW_TAB_URL || target == BrowserTab.INCOGNITO_URL) {
            tab.url = target
            tab.title = if (tab.isIncognito) "Incognito" else "New tab"
            saveTabsScoped()
            renderActiveTab()
            return
        }
        if (isDinoUrl(target)) {
            tab.url = "steroids://dino"
            tab.title = "Dino Game"
            if (useGeckoEngine()) {
                val gt = getOrCreateGeckoTab(tab)
                if (gt != null) {
                    gt.loadUrl(buildGeckoDinoAssetUrl())
                } else {
                    getOrCreateWebView(tab).loadUrl(buildDinoAssetUrl(offline = false, failedUrl = "", errName = ""))
                }
            } else {
                getOrCreateWebView(tab).loadUrl(buildDinoAssetUrl(offline = false, failedUrl = "", errName = ""))
            }
            saveTabsScoped()
            renderActiveTab()
            return
        }
        if (DocumentViewerActivity.isSupportedDocUrl(target)) {
            openInDocumentViewer(target)
            return
        }
        if (ChromePrefs.isHttpsFirstEnabled(this) && target.startsWith("http://", true)) {
            target = "https://" + target.removePrefix("http://")
        }
        if (ChromePrefs.isAdBlockEnabled(this)) {
            AdBlocker.maybeInjectYouTubeDot(target)?.let { target = it }
        }
        if (target.startsWith("http", true)) {
            ChromePrefs.recordKnownSiteHost(this, target)
        }
        tab.url = target
        tab.lastActiveAtMs = System.currentTimeMillis()
        val wantGecko = useGeckoForUrl(target)
        if (!wantGecko && geckoTabs.containsKey(tab.id)) {
            geckoTabs.remove(tab.id)?.let { gt ->
                runCatching { (gt.view.parent as? ViewGroup)?.removeView(gt.view) }
                runCatching { gt.destroy() }
            }
        } else if (wantGecko && webViews.containsKey(tab.id)) {
            webViews.remove(tab.id)?.let { wv ->
                runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
                runCatching { wv.destroy() }
            }
        }
        if (wantGecko) {
            val gt = getOrCreateGeckoTab(tab)
            if (gt != null) {
                gt.loadUrl(target)
            } else {
                getOrCreateWebView(tab).loadUrl(target)
            }
        } else {
            getOrCreateWebView(tab).loadUrl(target)
        }
        saveTabsScoped()
        renderActiveTab()
    }

    private fun ensurePersistentGeckoView(): View? {
        persistentGeckoView?.let { gv ->
            if (gv.parent !== b.webViewHost) {
                (gv.parent as? ViewGroup)?.removeView(gv)
                b.webViewHost.addView(
                    gv,
                    FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                )
            }
            return gv
        }
        val gv = com.frostysys.chrome.engine.BrowserEngineManager.createPersistentGeckoView(this) ?: return null
        persistentGeckoView = gv
        b.webViewHost.addView(
            gv,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        return gv
    }

    private fun renderActiveTab() {
        val tab = activeTab() ?: return
        updateTabCounts()

        if (tab.isNewTab) {
            b.topWebToolbar.visibility = View.GONE
            b.findBar.visibility = View.GONE
            b.pageProgressBar.visibility = View.GONE
            b.webSwipeRefresh.visibility = View.GONE
            geckoTabs.values.forEach { it.setActive(false) }
            persistentGeckoView?.visibility = View.GONE
            webViews.values.forEach { it.visibility = View.GONE }
            renderFloatingTriggerButtons("")
            if (tab.isIncognito) {
                b.ntpScrollView.visibility = View.GONE
                b.incognitoNtpView.visibility = View.VISIBLE
            } else {
                b.ntpScrollView.visibility = View.VISIBLE
                b.incognitoNtpView.visibility = View.GONE
            }
            return
        }

        b.ntpScrollView.visibility = View.GONE
        b.incognitoNtpView.visibility = View.GONE
        b.topWebToolbar.visibility = View.VISIBLE
        b.webSwipeRefresh.visibility = View.VISIBLE
        b.tvWebUrl.text = if (isDinoUrl(tab.url)) "steroids://dino" else FaviconLoader.displayHost(tab.url)
        b.ivSiteStatus.setImageResource(if (isDinoUrl(tab.url)) R.drawable.ic_info else if (FaviconLoader.isSecureUrl(tab.url)) R.drawable.ic_lock else R.drawable.ic_info)

        if (useGeckoForTab(tab)) {
            val gt = getOrCreateGeckoTab(tab)
            val gv = ensurePersistentGeckoView()
            if (gt != null && gv != null) {
                // Keep ONE persistent GeckoView attached to b.webViewHost; toggle visibility only.
                webViews.values.forEach { it.visibility = View.GONE }
                gv.visibility = View.VISIBLE
                geckoTabs.forEach { (id, ctrl) -> ctrl.setActive(id == tab.id) }
                com.frostysys.chrome.engine.BrowserEngineManager.attachTabToPersistentView(gv, gt)
                gt.setDesktopMode(tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this))
                gt.setJavascriptEnabled(ChromePrefs.isJsEnabled(this))
                gt.setTrackingProtection(ChromePrefs.isAdBlockEnabled(this))
                com.frostysys.chrome.engine.BrowserEngineManager.pushFeatureConfig(this)
                renderFloatingTriggerButtons(tab.url)
                if (gt.currentUrl.isBlank()) {
                    gt.loadUrl(if (isDinoUrl(tab.url)) buildGeckoDinoAssetUrl() else tab.url)
                }
                return
            }
        }

        // Switching to a WebView tab: deactivate Gecko sessions and hide (never detach) persistent GeckoView.
        geckoTabs.values.forEach { it.setActive(false) }
        persistentGeckoView?.visibility = View.GONE
        val wv = getOrCreateWebView(tab)
        webViews.forEach { (id, view) -> view.visibility = if (id == tab.id) View.VISIBLE else View.GONE }
        if (wv.parent !== b.webViewHost) {
            (wv.parent as? ViewGroup)?.removeView(wv)
            b.webViewHost.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        applyWebViewPrefs(wv, tab)
        com.frostysys.chrome.ext.ExtensionBackgroundHost.registerActiveTab(wv, tab.url, tab.title)
        renderFloatingTriggerButtons(tab.url)
        if (wv.url.isNullOrBlank()) {
            if (isDinoUrl(tab.url)) {
                wv.loadUrl(buildDinoAssetUrl(offline = false, failedUrl = "", errName = ""))
            } else {
                wv.loadUrl(tab.url)
            }
        }
    }

    private fun getOrCreateGeckoTab(tab: BrowserTab): com.frostysys.chrome.engine.GeckoTabController? {
        geckoTabs[tab.id]?.let { return it }
        val ctrl = com.frostysys.chrome.engine.BrowserEngineManager.createGeckoTab(
            context = this,
            incognito = tab.isIncognito,
            desktopMode = tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this),
            jsEnabled = ChromePrefs.isJsEnabled(this),
            trackingProtection = ChromePrefs.isAdBlockEnabled(this),
            callbacks = object : com.frostysys.chrome.engine.GeckoTabCallbacks {
                override fun onLocationChanged(url: String) {
                    if (url.startsWith("resource://android/assets/dino/")) {
                        tab.url = "steroids://dino"
                    } else if (!url.startsWith("about:blank")) {
                        tab.url = url
                    }
                    if (activeTabId == tab.id) {
                        b.tvWebUrl.text = if (isDinoUrl(tab.url)) "steroids://dino" else FaviconLoader.displayHost(tab.url)
                        b.ivSiteStatus.setImageResource(
                            if (isDinoUrl(tab.url)) R.drawable.ic_info
                            else if (FaviconLoader.isSecureUrl(tab.url)) R.drawable.ic_lock
                            else R.drawable.ic_info
                        )
                        renderFloatingTriggerButtons(tab.url)
                    }
                }

                override fun onTitleChanged(title: String) {
                    tab.title = title
                    if (!tab.isIncognito && !tab.isNewTab && tab.url.startsWith("http", true)) {
                        ChromeStore.addHistory(this@MainActivity, title, tab.url)
                    }
                }

                override fun onProgressChanged(progress: Int) {
                    if (activeTabId == tab.id) {
                        if (progress in 1..99) {
                            b.pageProgressBar.visibility = View.VISIBLE
                            b.pageProgressBar.progress = progress
                        } else {
                            b.pageProgressBar.visibility = View.GONE
                        }
                    }
                }

                override fun onPageStart(url: String) {
                    if (activeTabId == tab.id) {
                        b.pageProgressBar.visibility = View.VISIBLE
                    }
                }

                override fun onPageStop(success: Boolean) {
                    if (activeTabId == tab.id) {
                        b.pageProgressBar.visibility = View.GONE
                        b.webSwipeRefresh.isRefreshing = false
                    }
                    saveTabsScoped()
                }

                override fun onSecurityChanged(info: com.frostysys.chrome.engine.GeckoSecuritySummary) {
                    if (activeTabId == tab.id) {
                        b.ivSiteStatus.setImageResource(
                            if (isDinoUrl(tab.url)) R.drawable.ic_info
                            else if (info.isSecure) R.drawable.ic_lock
                            else R.drawable.ic_info
                        )
                    }
                }

                override fun onFullScreenChanged(fullScreen: Boolean) {
                    geckoFullScreenActive = fullScreen
                    val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    if (fullScreen) {
                        controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                        b.topWebToolbar.visibility = View.GONE
                        b.bottomToolbar.visibility = View.GONE
                    } else if (!isFullscreenActive) {
                        controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                        if (activeTab()?.isNewTab == false) b.topWebToolbar.visibility = View.VISIBLE
                        b.bottomToolbar.visibility = if (ChromePrefs.isBottomToolbarEnabled(this@MainActivity)) View.VISIBLE else View.GONE
                    }
                }

                override fun onSessionCrashed(url: String, autoReloaded: Boolean) {
                    if (autoReloaded) {
                        Toast.makeText(this@MainActivity, "Recovering tab…", Toast.LENGTH_SHORT).show()
                    } else if (activeTabId == tab.id) {
                        Snackbar.make(b.rootContainer, "This tab crashed", Snackbar.LENGTH_INDEFINITE)
                            .setAction("Reload") { geckoTabs[tab.id]?.loadUrl(url.ifBlank { tab.url }) }
                            .show()
                    }
                }

                override fun onExternalDownload(
                    url: String,
                    contentDisposition: String?,
                    mimeType: String?,
                    contentLength: Long
                ) {
                    enqueueDownload(url, null, contentDisposition, mimeType, contentLength)
                }

                override fun onNewTabRequested(url: String) {
                    createNewTab(url, tab.isIncognito)
                }

                override fun onRequestAndroidPermissions(permissions: List<String>, callback: (Boolean) -> Unit) {
                    ensureRuntimePermissions(permissions) { granted -> callback(granted) }
                }

                override fun onPromptSitePermission(origin: String, permissionKey: String, callback: (Boolean) -> Unit) {
                    val hostLabel = FaviconLoader.displayHost(origin)
                    val entry = com.frostysys.chrome.util.SitePermissionCatalog.byKey(permissionKey)
                    val titleLabel = entry?.title ?: permissionKey.replaceFirstChar { it.uppercase() }
                    val androidPerms = com.frostysys.chrome.util.SitePermissionCatalog.androidPermissionsFor(permissionKey)
                    SteroidsExpressiveDialog.showConfirm(
                        context = this@MainActivity,
                        title = "$titleLabel request",
                        message = "$hostLabel wants to use $titleLabel.",
                        badge = "PERMISSION",
                        iconRes = R.drawable.ic_lock,
                        metaPrimary = hostLabel,
                        positiveLabel = "Allow",
                        negativeLabel = "Block"
                    ) { allow ->
                        if (allow) {
                            if (androidPerms.isNotEmpty()) {
                                ensureRuntimePermissions(androidPerms) { granted ->
                                    ChromePrefs.setSitePermission(this@MainActivity, origin, permissionKey, granted)
                                    callback(granted)
                                }
                            } else {
                                ChromePrefs.setSitePermission(this@MainActivity, origin, permissionKey, true)
                                callback(true)
                            }
                        } else {
                            ChromePrefs.setSitePermission(this@MainActivity, origin, permissionKey, false)
                            callback(false)
                        }
                    }
                }

                override fun onFileChooserRequested(
                    mimeTypes: List<String>,
                    allowMultiple: Boolean,
                    callback: (Array<Uri>?) -> Unit
                ) {
                    val cleanMimes = mimeTypes.map { it.trim() }.filter { it.isNotBlank() && it != "*/*" }
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = if (cleanMimes.size == 1) cleanMimes.first() else "*/*"
                        if (cleanMimes.size > 1) {
                            putExtra(Intent.EXTRA_MIME_TYPES, cleanMimes.toTypedArray())
                        }
                        if (allowMultiple) {
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        }
                    }
                    launchSystemFileChooser(intent = intent, geckoCallback = callback)
                }
            }
        ) ?: return null
        geckoTabs[tab.id] = ctrl
        return ctrl
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebView(tab: BrowserTab): WebView {
        webViews[tab.id]?.let { return it }
        val wv = WebView(this).apply {
            com.frostysys.chrome.util.HardenedWebViewFactory.configure(
                webView = this,
                ctx = this@MainActivity,
                isIncognito = tab.isIncognito,
                allowJs = ChromePrefs.isJsEnabled(this@MainActivity),
                allowDomStorage = !tab.isIncognito,
                allowThirdPartyCookies = !tab.isIncognito && ChromePrefs.isThirdPartyCookiesEnabled(this@MainActivity)
            )
            if (tab.isIncognito && !useGeckoEngine() && !shownWebViewIncognitoNotice) {
                shownWebViewIncognitoNotice = true
                Toast.makeText(
                    this@MainActivity,
                    "Note: Android WebView Incognito clears history/cache, but 1st-party cookies are shared by the OS WebView.",
                    Toast.LENGTH_LONG
                ).show()
            }

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val reqUri = request?.url ?: return super.shouldInterceptRequest(view, request)
                    val u = reqUri.toString()
                    val isMain = request.isForMainFrame
                    // Serve extension web_accessible_resources requested from browsing tabs
                    val virtExtId = com.frostysys.chrome.ext.ExtensionEngine.extractExtensionIdFromVirtualUrl(u)
                    if (virtExtId != null) {
                        return com.frostysys.chrome.ext.ExtensionEngine.interceptExtensionResource(
                            ctx = this@MainActivity,
                            extId = virtExtId,
                            uri = reqUri,
                            activeUrl = tab.url,
                            enforceWebAccessible = true
                        )
                    }
                    if (!isMain && ChromePrefs.isAdBlockEnabled(this@MainActivity) && AdBlocker.isAdOrTracker(u, false)) {
                        return AdBlocker.emptyResponseForUrl(u)
                    }
                    val initiatorHost = runCatching { Uri.parse(tab.url).host.orEmpty() }.getOrDefault("")
                    if (!isMain && com.frostysys.chrome.ext.ExtensionRuleEngine.shouldBlockRequest(this@MainActivity, u, false, initiatorHost)) {
                        return AdBlocker.emptyResponseForUrl(u)
                    }
                    if (!isMain) {
                        val host = reqUri.host.orEmpty()
                        if (host.isNotBlank() && com.frostysys.chrome.util.SecureDnsResolver.checkCachedAndWarmAsync(this@MainActivity, host)) {
                            return AdBlocker.emptyResponseForUrl(u)
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: android.webkit.WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) {
                        val failedUrl = request.url?.toString().orEmpty()
                        val ytFallback = AdBlocker.stripYouTubeDot(failedUrl)
                        if (ytFallback != null) {
                            view?.post { view.loadUrl(ytFallback) }
                            return
                        }
                        if (!failedUrl.startsWith("file://")) {
                            val code = error?.errorCode ?: 0
                            val errName = when (code) {
                                android.webkit.WebViewClient.ERROR_HOST_LOOKUP -> "ERR_NAME_NOT_RESOLVED"
                                android.webkit.WebViewClient.ERROR_CONNECT -> "ERR_CONNECTION_FAILED"
                                android.webkit.WebViewClient.ERROR_TIMEOUT -> "ERR_CONNECTION_TIMED_OUT"
                                else -> "ERR_INTERNET_DISCONNECTED"
                            }
                            if (code == android.webkit.WebViewClient.ERROR_HOST_LOOKUP ||
                                code == android.webkit.WebViewClient.ERROR_CONNECT ||
                                code == android.webkit.WebViewClient.ERROR_TIMEOUT ||
                                !isNetworkAvailable()
                            ) {
                                view?.post { view.loadUrl(buildDinoAssetUrl(offline = true, failedUrl = failedUrl, errName = errName)) }
                            }
                        }
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: android.webkit.SslErrorHandler?,
                    error: android.net.http.SslError?
                ) {
                    val failedUrl = error?.url.orEmpty()
                    val fallback = AdBlocker.stripYouTubeDot(failedUrl)
                    if (fallback != null) {
                        handler?.cancel()
                        view?.post { view.loadUrl(fallback) }
                    } else {
                        super.onReceivedSslError(view, handler, error)
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    if (!url.isNullOrBlank()) {
                        handleLiveUrlChanged(tab, view, url)
                    }
                }

                override fun onReceivedHttpAuthRequest(
                    view: WebView?,
                    handler: android.webkit.HttpAuthHandler?,
                    host: String?,
                    realm: String?
                ) {
                    com.frostysys.chrome.util.WebViewDialogHelper.showHttpAuth(
                        this@MainActivity, host.orEmpty(), realm.orEmpty()
                    ) { user, pass ->
                        if (user != null && pass != null) handler?.proceed(user, pass) else handler?.cancel()
                    }
                }

                override fun onSafeBrowsingHit(
                    view: WebView?,
                    request: WebResourceRequest?,
                    threatType: Int,
                    callback: android.webkit.SafeBrowsingResponse?
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        callback?.backToSafety(true)
                    } else {
                        super.onSafeBrowsingHit(view, request, threatType, callback)
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val rawUrl = uri.toString()
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (isDinoUrl(rawUrl)) {
                        loadInActiveTab("steroids://dino")
                        return true
                    }
                    if (scheme == "http" || scheme == "https") {
                        // Intercept direct CRX/XPI extension package links from Chrome, Firefox, Edge, Opera, or any website
                        if (com.frostysys.chrome.ext.ExtensionStore.isDirectExtensionDownloadUrl(rawUrl)) {
                            installExtensionWithFeedback(rawUrl)
                            return true
                        }
                        if (DocumentViewerActivity.isSupportedDocUrl(rawUrl)) {
                            openInDocumentViewer(rawUrl)
                            return true
                        }
                        return false
                    }
                    if (scheme == "file" && com.frostysys.chrome.util.HardenedWebViewFactory.isExactDinoAssetUrl(rawUrl)) {
                        return false
                    }
                    return com.frostysys.chrome.util.HardenedWebViewFactory.handleExternalScheme(this@MainActivity, uri)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (!url.isNullOrBlank()) {
                        val isDinoAsset = url.startsWith("file:///android_asset/dino/")
                        val displayUrl = if (isDinoAsset) {
                            if (url.contains("offline=1")) {
                                Uri.parse(url).getQueryParameter("url").orEmpty().ifBlank { "steroids://dino" }
                            } else "steroids://dino"
                        } else url
                        if (!isDinoAsset) tab.url = url
                        if (activeTabId == tab.id) {
                            b.tvWebUrl.text = if (displayUrl == "steroids://dino") "steroids://dino" else FaviconLoader.displayHost(displayUrl)
                            b.ivSiteStatus.setImageResource(if (!isDinoAsset && FaviconLoader.isSecureUrl(displayUrl)) R.drawable.ic_lock else R.drawable.ic_info)
                            b.pageProgressBar.visibility = if (isDinoAsset) View.GONE else View.VISIBLE
                        }
                        if (!url.startsWith("file://")) {
                            applyWebViewPrefs(view ?: return, tab, url)
                            innerCanScrollUp[tab.id] = false
                            com.frostysys.chrome.util.ScrollGuard.inject(view)
                            val userDesktop = tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this@MainActivity)
                            if (com.frostysys.chrome.util.DesktopModeHelper.shouldUseCwsMobileReflow(url, userDesktop)) {
                                com.frostysys.chrome.util.DesktopModeHelper.injectCwsMobileReflow(view)
                            } else if (userDesktop) {
                                com.frostysys.chrome.util.DesktopModeHelper.injectDesktopEmulation(view)
                            }
                            com.frostysys.chrome.ext.ExtensionEngine.injectContentScripts(this@MainActivity, view, url, "document_start")
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    b.webSwipeRefresh.isRefreshing = false
                    if (activeTabId == tab.id) b.pageProgressBar.visibility = View.GONE
                    if (!url.isNullOrBlank()) {
                        if (url.startsWith("file:///android_asset/dino/")) {
                            tab.title = "Dino Game"
                            if (activeTabId == tab.id) {
                                if (url.contains("offline=1")) {
                                    val failed = Uri.parse(url).getQueryParameter("url").orEmpty()
                                    b.tvWebUrl.text = if (failed.isNotBlank()) FaviconLoader.displayHost(failed) else "steroids://dino"
                                } else {
                                    b.tvWebUrl.text = "steroids://dino"
                                }
                                b.ivSiteStatus.setImageResource(R.drawable.ic_info)
                                renderFloatingTriggerButtons("")
                            }
                            return
                        }
                        tab.url = url
                        tab.title = view?.title?.takeIf { it.isNotBlank() } ?: FaviconLoader.displayHost(url)
                        if (activeTabId == tab.id) {
                            b.tvWebUrl.text = FaviconLoader.displayHost(url)
                            b.ivSiteStatus.setImageResource(if (FaviconLoader.isSecureUrl(url)) R.drawable.ic_lock else R.drawable.ic_info)
                            renderFloatingTriggerButtons(url)
                        }
                        if (!tab.isIncognito) {
                            ChromeStore.addHistory(this@MainActivity, tab.title, url)
                            runCatching { CookieManager.getInstance().flush() }
                        }
                        val userDesktop = tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this@MainActivity)
                        if (com.frostysys.chrome.util.DesktopModeHelper.shouldUseCwsMobileReflow(url, userDesktop)) {
                            com.frostysys.chrome.util.DesktopModeHelper.injectCwsMobileReflow(view)
                        } else if (userDesktop) {
                            com.frostysys.chrome.util.DesktopModeHelper.removeCwsMobileReflow(view)
                            com.frostysys.chrome.util.DesktopModeHelper.injectDesktopEmulation(view)
                        }
                        if (ChromePrefs.isAdBlockEnabled(this@MainActivity)) {
                            AdBlocker.injectCosmeticAndCookieDismiss(view)
                        }
                        com.frostysys.chrome.util.ScrollGuard.inject(view)
                        VideoDownloadHelper.injectPageObservers(view)
                        com.frostysys.chrome.ext.ExtensionBackgroundHost.registerActiveTab(view, url, tab.title)
                        com.frostysys.chrome.ext.ExtensionEngine.injectContentScripts(this@MainActivity, view, url, "document_idle")
                        com.frostysys.chrome.ext.ExtensionEngine.injectStoreHelper(view, url)
                        if (recordMode != RecordMode.NONE) {
                            view?.evaluateJavascript(WebAutomationEngine.buildRecorderScript(), null)
                        }
                        // Guard against mobile YouTube returning a blank dark screen on trailing-dot host
                        if (url.contains("youtube.com./", ignoreCase = true) || url.contains("youtube.com.", ignoreCase = true)) {
                            view?.postDelayed({
                                view.evaluateJavascript(
                                    "(function(){try{if(!location.hostname.endsWith('.'))return 'ok';var hasApp=!!(document.querySelector('ytm-app,ytd-app,video,#movie_player'));var txt=(document.body&&document.body.innerText||'').trim().length;return (!hasApp&&txt<20)?'blank':'ok';}catch(e){return 'ok';}})()"
                                ) { res ->
                                    if (res?.contains("blank") == true) {
                                        AdBlocker.stripYouTubeDot(url)?.let { clean ->
                                            view.loadUrl(clean)
                                        }
                                    }
                                }
                            }, 3200L)
                        }
                        saveTabsScoped()
                        com.frostysys.chrome.ext.ExtensionBackgroundHost.notifyTabEvent("onUpdated", tabs.indexOfFirst { it.id == tab.id } + 1, url, tab.title)
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (activeTabId == tab.id) {
                        b.pageProgressBar.progress = newProgress
                        b.pageProgressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) tab.title = title
                }

                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    com.frostysys.chrome.util.WebViewDialogHelper.showAlert(
                        this@MainActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty()
                    ) { result?.confirm() }
                    return true
                }

                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    com.frostysys.chrome.util.WebViewDialogHelper.showConfirm(
                        this@MainActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty()
                    ) { ok -> if (ok) result?.confirm() else result?.cancel() }
                    return true
                }

                override fun onJsPrompt(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    defaultValue: String?,
                    result: android.webkit.JsPromptResult?
                ): Boolean {
                    com.frostysys.chrome.util.WebViewDialogHelper.showPrompt(
                        this@MainActivity, FaviconLoader.displayHost(url.orEmpty()), message.orEmpty(), defaultValue.orEmpty()
                    ) { value -> if (value != null) result?.confirm(value) else result?.cancel() }
                    return true
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) { callback?.onCustomViewHidden(); return }
                    if (customFullscreenView != null) { callback?.onCustomViewHidden(); return }
                    customFullscreenView = view
                    customFullscreenCallback = callback
                    (window.decorView as? android.widget.FrameLayout)?.addView(
                        view,
                        android.widget.FrameLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        runCatching {
                            androidx.core.view.WindowCompat.getInsetsController(window, view)
                                .hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                        }
                    }
                }

                override fun onHideCustomView() {
                    val v = customFullscreenView ?: return
                    (window.decorView as? android.widget.FrameLayout)?.removeView(v)
                    customFullscreenView = null
                    customFullscreenCallback?.onCustomViewHidden()
                    customFullscreenCallback = null
                    runCatching {
                        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                            .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                    }
                }

                override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                    val safeOrigin = origin ?: run { callback?.invoke(origin, false, false); return }
                    val hostLabel = FaviconLoader.displayHost(safeOrigin)
                    val saved = ChromePrefs.getSitePermission(this@MainActivity, safeOrigin, "location")
                    val globalMode = ChromePrefs.getGlobalSitePermissionMode(this@MainActivity, "location")
                    if (saved == false || (saved == null && globalMode == com.frostysys.chrome.util.SitePermissionCatalog.MODE_BLOCK)) {
                        callback?.invoke(safeOrigin, false, false)
                        return
                    }
                    if (saved == true || globalMode == com.frostysys.chrome.util.SitePermissionCatalog.MODE_ALLOW) {
                        ensureRuntimePermission(Manifest.permission.ACCESS_FINE_LOCATION) { granted ->
                            callback?.invoke(safeOrigin, granted, true)
                        }
                        return
                    }
                    SteroidsExpressiveDialog.showConfirm(
                        context = this@MainActivity,
                        title = "Location request",
                        message = "$hostLabel wants to know your location.",
                        badge = "PERMISSION",
                        iconRes = R.drawable.ic_lock,
                        metaPrimary = hostLabel,
                        positiveLabel = "Allow",
                        negativeLabel = "Block"
                    ) { allow ->
                        if (allow) {
                            ensureRuntimePermission(Manifest.permission.ACCESS_FINE_LOCATION) { granted ->
                                ChromePrefs.setSitePermission(this@MainActivity, safeOrigin, "location", granted)
                                callback?.invoke(safeOrigin, granted, true)
                            }
                        } else {
                            ChromePrefs.setSitePermission(this@MainActivity, safeOrigin, "location", false)
                            callback?.invoke(safeOrigin, false, false)
                        }
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    val req = request ?: return
                    val origin = req.origin?.toString().orEmpty()
                    val hostLabel = FaviconLoader.displayHost(origin)
                    val needsCam = req.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                    val needsMic = req.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                    val neededAndroidPerms = mutableListOf<String>()
                    if (needsCam) neededAndroidPerms.add(Manifest.permission.CAMERA)
                    if (needsMic) neededAndroidPerms.add(Manifest.permission.RECORD_AUDIO)

                    if (neededAndroidPerms.isEmpty()) {
                        req.deny()
                        return
                    }

                    val camExplicit = if (needsCam) ChromePrefs.getSitePermission(this@MainActivity, origin, "camera") else true
                    val micExplicit = if (needsMic) {
                        ChromePrefs.getSitePermission(this@MainActivity, origin, "microphone")
                            ?: ChromePrefs.getSitePermission(this@MainActivity, origin, "mic")
                    } else true
                    val camGlobal = ChromePrefs.getGlobalSitePermissionMode(this@MainActivity, "camera")
                    val micGlobal = ChromePrefs.getGlobalSitePermissionMode(this@MainActivity, "microphone")
                    val camEffective = camExplicit ?: when (camGlobal) {
                        com.frostysys.chrome.util.SitePermissionCatalog.MODE_ALLOW -> true
                        com.frostysys.chrome.util.SitePermissionCatalog.MODE_BLOCK -> false
                        else -> null
                    }
                    val micEffective = micExplicit ?: when (micGlobal) {
                        com.frostysys.chrome.util.SitePermissionCatalog.MODE_ALLOW -> true
                        com.frostysys.chrome.util.SitePermissionCatalog.MODE_BLOCK -> false
                        else -> null
                    }
                    if (camEffective == false || micEffective == false) {
                        req.deny()
                        return
                    }
                    if (camEffective == true && micEffective == true) {
                        ensureRuntimePermissions(neededAndroidPerms) { ok ->
                            if (ok) req.grant(req.resources) else req.deny()
                        }
                        return
                    }

                    val label = listOfNotNull(if (needsCam) "camera" else null, if (needsMic) "microphone" else null).joinToString(" and ")
                    runOnUiThread {
                        SteroidsExpressiveDialog.showConfirm(
                            context = this@MainActivity,
                            title = "Site permission",
                            message = "$hostLabel wants to use your $label.",
                            badge = "PERMISSION",
                            iconRes = R.drawable.ic_lock,
                            metaPrimary = hostLabel,
                            positiveLabel = "Allow",
                            negativeLabel = "Block"
                        ) { allow ->
                            if (allow) {
                                ensureRuntimePermissions(neededAndroidPerms) { ok ->
                                    if (needsCam) ChromePrefs.setSitePermission(this@MainActivity, origin, "camera", ok)
                                    if (needsMic) ChromePrefs.setSitePermission(this@MainActivity, origin, "microphone", ok)
                                    if (ok) req.grant(req.resources) else req.deny()
                                }
                            } else {
                                if (needsCam) ChromePrefs.setSitePermission(this@MainActivity, origin, "camera", false)
                                if (needsMic) ChromePrefs.setSitePermission(this@MainActivity, origin, "microphone", false)
                                req.deny()
                            }
                        }
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    val cb = filePathCallback ?: return false
                    val accepts = fileChooserParams?.acceptTypes.orEmpty()
                        .flatMap { it.split(",") }
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .map { raw ->
                            when {
                                raw.startsWith(".") -> MimeTypeMap.getSingleton()
                                    .getMimeTypeFromExtension(raw.removePrefix(".").lowercase(java.util.Locale.US))
                                    ?: raw
                                else -> raw
                            }
                        }
                        .filter { it.contains("/") && it != "*/*" }
                        .distinct()
                    val allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = if (accepts.size == 1) accepts.first() else "*/*"
                        if (accepts.size > 1) {
                            putExtra(Intent.EXTRA_MIME_TYPES, accepts.toTypedArray())
                        }
                        if (allowMultiple) {
                            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                        }
                    }
                    return launchSystemFileChooser(intent = intent, webCallback = cb)
                }
            }

            setOnLongClickListener {
                val hit = hitTestResult
                val extra = hit.extra.orEmpty().trim()
                val pageUrl = tab.url
                when (hit.type) {
                    WebView.HitTestResult.IMAGE_TYPE,
                    WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                        if (extra.startsWith("http", ignoreCase = true) || extra.startsWith("data:", ignoreCase = true)) {
                            showMobileContextMenu(
                                title = "Image options",
                                subtitle = FaviconLoader.displayHost(extra),
                                items = listOf(
                                    "Open image in new tab" to { createNewTab(extra, tab.isIncognito) },
                                    "Download image" to { enqueueDownload(extra, null, null, "image/*", 0L) },
                                    "Copy image address" to { copyTextToClipboard(extra, "Image URL copied") },
                                    "Search image with Google Lens" to { searchWithGoogleLens(extra) },
                                    "Ask Steroids about this page" to { showAskSteroidsSheet() },
                                    "Print page…" to { printCurrentPage() }
                                )
                            )
                            true
                        } else false
                    }
                    WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                        if (extra.startsWith("http", ignoreCase = true)) {
                            showMobileContextMenu(
                                title = "Link options",
                                subtitle = extra.take(80),
                                items = listOf(
                                    "Open in new tab" to { createNewTab(extra, tab.isIncognito) },
                                    "Open in new window" to { openNewWindow(extra) },
                                    "Open in Incognito tab" to { createNewTab(extra, true) },
                                    "Copy link address" to { copyTextToClipboard(extra, "Link copied") },
                                    "Share link" to {
                                        startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, extra)
                                                },
                                                "Share link"
                                            )
                                        )
                                    },
                                    "Download link" to { enqueueDownload(extra, null, null, null, 0L) }
                                )
                            )
                            true
                        } else false
                    }
                    else -> {
                        if (!pageUrl.startsWith("http", ignoreCase = true)) false
                        else {
                            showMobileContextMenu(
                                title = tab.title.ifBlank { FaviconLoader.displayHost(pageUrl) },
                                subtitle = FaviconLoader.displayHost(pageUrl),
                                items = listOf(
                                    "Search this tab with Google Lens" to { searchWithGoogleLens(pageUrl) },
                                    "Ask Steroids" to { showAskSteroidsSheet() },
                                    "Print…" to { printCurrentPage() },
                                    "View page source" to { openViewSourceForCurrentTab() }
                                )
                            )
                            true
                        }
                    }
                }
            }

            setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                enqueueDownload(url, userAgent, contentDisposition, mimetype, contentLength)
            }

            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                if (b.findBar.visibility == View.VISIBLE) {
                    b.tvFindCount.text = if (numberOfMatches == 0) "0/0" else "${activeMatchOrdinal + 1}/$numberOfMatches"
                }
            }
            addJavascriptInterface(object {
                @android.webkit.JavascriptInterface
                fun onUrlChanged(newUrl: String?) {
                    if (!newUrl.isNullOrBlank()) {
                        runOnUiThread { handleLiveUrlChanged(tab, this@apply, newUrl) }
                    }
                }

                @android.webkit.JavascriptInterface
                fun onVideoLongPressed(srcUrl: String?, pageUrl: String?, title: String?) {
                    runOnUiThread {
                        showVideoDownloadSheet(
                            videoSrc = srcUrl.orEmpty(),
                            pageUrl = pageUrl.orEmpty().ifBlank { tab.url },
                            title = title.orEmpty().ifBlank { tab.title }
                        )
                    }
                }

                @android.webkit.JavascriptInterface
                fun onElementRecorded(selector: String?, label: String?, isInput: Boolean) {
                    if (selector.isNullOrBlank()) return
                    runOnUiThread { handleRecordedElement(selector, label.orEmpty(), isInput) }
                }
            }, "CosPageBridge")
            addJavascriptInterface(object {
                @android.webkit.JavascriptInterface
                fun setCanScrollUp(canScroll: Boolean) {
                    innerCanScrollUp[tab.id] = canScroll
                }
            }, "CosScrollBridge")
            addJavascriptInterface(object {
                @android.webkit.JavascriptInterface
                fun saveHighScore(score: Int) {
                    ChromePrefs.setDinoHighScore(this@MainActivity, score)
                }

                @android.webkit.JavascriptInterface
                fun onRetryUrl(retryUrl: String?) {
                    val u = retryUrl.orEmpty().trim()
                    runOnUiThread {
                        if (u.isNotBlank() && (u.startsWith("http://", true) || u.startsWith("https://", true))) {
                            loadInActiveTab(u)
                        } else {
                            reload()
                        }
                    }
                }
            }, "CosDinoBridge")
            // Replace unrestricted CosExtBridge on untrusted browsing tabs with origin-restricted WebMessageListeners
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER)) {
                val allowedStoreOrigins = setOf(
                    "https://chromewebstore.google.com",
                    "https://chrome.google.com",
                    "https://addons.mozilla.org",
                    "https://microsoftedge.microsoft.com",
                    "https://addons.opera.com"
                )
                runCatching {
                    androidx.webkit.WebViewCompat.addWebMessageListener(
                        this,
                        "CosStoreBridge",
                        allowedStoreOrigins
                    ) { _, message, sourceOrigin, isMainFrame, _ ->
                        if (!isMainFrame) return@addWebMessageListener
                        val originStr = sourceOrigin.toString().lowercase(java.util.Locale.US)
                        if (allowedStoreOrigins.none { originStr.startsWith(it) }) return@addWebMessageListener
                        val raw = message.data ?: return@addWebMessageListener
                        val json = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return@addWebMessageListener
                        val action = json.optString("action")
                        val target = when (action) {
                            "install_id" -> json.optString("id").trim()
                            "install_url" -> json.optString("url").trim()
                            else -> ""
                        }
                        if (target.isBlank()) return@addWebMessageListener
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            SteroidsExpressiveDialog.showConfirm(
                                context = this@MainActivity,
                                title = "Install extension?",
                                message = "This extension will be installed into Chrome on Steroids.",
                                badge = "EXTENSION",
                                iconRes = R.drawable.ic_extension,
                                metaPrimary = FaviconLoader.displayHost(originStr),
                                metaSecondary = target,
                                positiveLabel = "Install",
                                negativeLabel = "Cancel"
                            ) { ok ->
                                if (ok) installExtensionWithFeedback(target)
                            }
                        }
                    }
                }

                // Narrow content-script messaging channel: NO nativeFetch, NO installFromStore, NO queryTabsJson.
                // Note: AndroidX WebKit rejects bare "https://*"/"http://*" with IllegalArgumentException;
                // use "*" and strictly filter to http/https origins inside the listener.
                runCatching {
                    androidx.webkit.WebViewCompat.addWebMessageListener(
                        this,
                        "CosExtMsgBridge",
                        setOf("*")
                    ) { _, message, sourceOrigin, isMainFrame, _ ->
                        if (!isMainFrame) return@addWebMessageListener
                        val originStr = sourceOrigin.toString().lowercase(java.util.Locale.US)
                        if (!originStr.startsWith("https://") && !originStr.startsWith("http://")) return@addWebMessageListener
                        val raw = message.data ?: return@addWebMessageListener
                        if (raw.length > 256 * 1024) return@addWebMessageListener
                        val json = runCatching { org.json.JSONObject(raw) }.getOrNull() ?: return@addWebMessageListener
                        val extId = json.optString("extId").trim()
                        if (extId.isBlank()) return@addWebMessageListener
                        val installed = com.frostysys.chrome.ext.ExtensionStore.get(this@MainActivity, extId)
                        if (installed == null || !installed.enabled) return@addWebMessageListener
                        when (json.optString("type")) {
                            "runtime_msg" -> {
                                com.frostysys.chrome.ext.ExtensionBackgroundHost.routeMessage(
                                    installed.id,
                                    json.optString("msgJson", "{}"),
                                    "content",
                                    json.optString("reqId")
                                )
                            }
                            "runtime_reply" -> {
                                com.frostysys.chrome.ext.ExtensionBackgroundHost.routeMessageReply(
                                    installed.id,
                                    json.optString("reqId"),
                                    json.optString("replyJson", "null")
                                )
                            }
                            "storage_set" -> {
                                val area = json.optString("area", "local")
                                if (area in setOf("local", "sync", "session")) {
                                    runCatching {
                                        val items = org.json.JSONObject(json.optString("itemsJson", "{}"))
                                        com.frostysys.chrome.ext.ExtensionStore.setStorageKeys(this@MainActivity, installed.id, area, items)
                                    }
                                }
                            }
                            "storage_remove" -> {
                                val area = json.optString("area", "local")
                                if (area in setOf("local", "sync", "session")) {
                                    runCatching {
                                        val arr = org.json.JSONArray(json.optString("keysJson", "[]"))
                                        val keys = (0 until arr.length()).map { arr.optString(it) }
                                        com.frostysys.chrome.ext.ExtensionStore.removeStorageKeys(this@MainActivity, installed.id, area, keys)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Register true document_start scripts early when supported by WebView
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT) &&
                ChromePrefs.isExtensionsEnabled(this@MainActivity)
            ) {
                runCatching {
                    val enabled = com.frostysys.chrome.ext.ExtensionStore.list(this@MainActivity).filter { it.enabled }
                    for (ext in enabled) {
                        val startScripts = ext.contentScripts.filter { it.runAt == "document_start" }
                        if (startScripts.isEmpty()) continue
                        val patternsJson = org.json.JSONArray().apply {
                            startScripts.forEach { cs -> cs.matches.forEach { put(it) } }
                        }.toString()
                        val codeBuf = StringBuilder()
                        codeBuf.append("(function(){var u=location.href;if(!/^https?:/i.test(u))return;")
                        codeBuf.append("var pats=").append(patternsJson).append(";")
                        codeBuf.append("var ok=pats.some(function(p){if(p==='<all_urls>')return true;var re=new RegExp('^'+p.replace(/[.+?^\${}()|[\\]\\\\]/g,'\\\\$&').replace(/\\*/g,'.*')+'$','i');return re.test(u);});")
                        codeBuf.append("if(!ok)return;")
                        codeBuf.append(com.frostysys.chrome.ext.ExtensionEngine.buildChromeApiShimJs(this@MainActivity, ext, "", "content"))
                        for (cs in startScripts) {
                            for (jsRel in cs.jsFiles) {
                                val f = com.frostysys.chrome.ext.ExtensionStore.resolveSafeExtensionFile(this@MainActivity, ext.id, jsRel) ?: continue
                                if (f.isFile) {
                                    val txt = runCatching { f.readText(Charsets.UTF_8) }.getOrDefault("")
                                    if (txt.isNotBlank()) codeBuf.append("\ntry{\n").append(txt).append("\n}catch(e){}")
                                }
                            }
                        }
                        codeBuf.append("})();")
                        runCatching {
                            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(this, codeBuf.toString(), setOf("*"))
                        }
                    }
                }
            }
        }
        applyWebViewPrefs(wv, tab)
        webViews[tab.id] = wv
        return wv
    }

    private fun handleLiveUrlChanged(tab: BrowserTab, view: WebView?, newUrl: String) {
        val clean = newUrl.trim()
        if (clean.startsWith("file:///android_asset/dino/")) {
            if (activeTabId == tab.id) {
                b.tvWebUrl.text = if (clean.contains("offline=1")) {
                    Uri.parse(clean).getQueryParameter("url")?.takeIf { it.isNotBlank() }?.let { FaviconLoader.displayHost(it) } ?: "steroids://dino"
                } else "steroids://dino"
                b.ivSiteStatus.setImageResource(R.drawable.ic_info)
                renderFloatingTriggerButtons("")
            }
            return
        }
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return
        val changed = tab.url != clean
        tab.url = clean
        if (activeTabId == tab.id) {
            b.tvWebUrl.text = FaviconLoader.displayHost(clean)
            b.ivSiteStatus.setImageResource(if (FaviconLoader.isSecureUrl(clean)) R.drawable.ic_lock else R.drawable.ic_info)
            renderFloatingTriggerButtons(clean)
        }
        if (changed) {
            com.frostysys.chrome.ext.ExtensionBackgroundHost.registerActiveTab(view, clean, tab.title)
            if (!tab.isIncognito) {
                ChromeStore.addHistory(this, tab.title.ifBlank { FaviconLoader.displayHost(clean) }, clean)
            }
            if (com.frostysys.chrome.ext.ExtensionStore.isStoreHost(clean)) {
                com.frostysys.chrome.ext.ExtensionEngine.injectStoreHelper(view, clean)
            }
            // Evaluate user-defined Automatic URL Triggers (.str) when not recording
            if (recordMode == RecordMode.NONE && view != null) {
                val now = System.currentTimeMillis()
                val matches = TriggerStore.findMatchingAutoTriggers(this, clean)
                for (trig in matches) {
                    val key = "${trig.id}:$clean"
                    if (key == lastAutoTriggerFiredKey && now - lastAutoTriggerFiredAt < 4_000L) continue
                    lastAutoTriggerFiredKey = key
                    lastAutoTriggerFiredAt = now
                    val rewritten = TriggerStore.maybeApplyUrlRewrite(trig, clean)
                    if (rewritten != null) {
                        view.loadUrl(rewritten)
                        return
                    }
                    if (trig.steps.isNotEmpty()) {
                        lifecycleScope.launch {
                            delay(900L)
                            WebAutomationEngine.replaySteps(view, trig.steps)
                        }
                    }
                }
            }
            saveTabsScoped()
        }
    }

    /** Handles "Add to Steroids" / .xpi install clicks intercepted inside GeckoView AMO tabs. */
    private fun handleGeckoAmoInstallRequest(directUrl: String, pageUrl: String, title: String) {
        val target = directUrl.ifBlank { pageUrl }.trim()
        if (target.isBlank()) {
            com.frostysys.chrome.engine.BrowserEngineManager.notifyAmoInstallResult(false, "Missing add-on URL")
            return
        }
        installNativeGeckoAmoAddon(target, title)
    }

    private fun installNativeGeckoAmoAddon(urlOrSlug: String, fallbackTitle: String = "") {
        val label = fallbackTitle.substringBefore(" –").substringBefore(" -").trim()
        Toast.makeText(
            this,
            if (label.isNotBlank()) "Installing $label natively…" else "Preparing native Firefox add-on…",
            Toast.LENGTH_SHORT
        ).show()
        if (b.storeInstallBar.visibility == View.VISIBLE) {
            b.btnStoreBarInstall.isEnabled = false
            b.btnStoreBarInstall.text = "Installing…"
            b.tvStoreBarSubtitle.text = "Resolving signed .xpi package…"
        }
        lifecycleScope.launch {
            val resolved = com.frostysys.chrome.ext.ExtensionStore.resolveAmoXpiUrl(urlOrSlug)
            resolved.onFailure { err ->
                val msg = err.message ?: "Could not resolve .xpi URL"
                com.frostysys.chrome.engine.BrowserEngineManager.notifyAmoInstallResult(false, msg)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                if (b.storeInstallBar.visibility == View.VISIBLE) {
                    b.btnStoreBarInstall.isEnabled = true
                    b.btnStoreBarInstall.text = "Retry"
                    b.tvStoreBarSubtitle.text = msg
                }
            }.onSuccess { xpiUrl ->
                com.frostysys.chrome.engine.BrowserEngineManager.installGeckoExtension(
                    this@MainActivity,
                    xpiUrl
                ) { ok, message ->
                    com.frostysys.chrome.engine.BrowserEngineManager.notifyAmoInstallResult(ok, message)
                    Toast.makeText(
                        this@MainActivity,
                        message,
                        if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG
                    ).show()
                    if (b.storeInstallBar.visibility == View.VISIBLE) {
                        b.btnStoreBarInstall.isEnabled = true
                        b.btnStoreBarInstall.text = if (ok) "Added" else "Retry"
                        b.tvStoreBarSubtitle.text = message
                    }
                }
            }
        }
    }

    /** Shows a crisp native Android install bar on Chrome, Firefox, Edge, and Opera extension pages. */
    private fun syncStoreInstallBar(url: String) {
        val bar = b.storeInstallBar
        if (recordMode != RecordMode.NONE || url.isBlank()) {
            bar.visibility = View.GONE
            return
        }
        val info = com.frostysys.chrome.ext.ExtensionStore.detectStorePage(url)
        if (info == null) {
            bar.visibility = View.GONE
            return
        }
        val isGecko = useGeckoEngine()
        val isAmo = info.source == "amo"
        if (isGecko && isAmo) {
            bar.visibility = View.VISIBLE
            b.tvStoreBarTitle.text = "Add to Chrome on Steroids"
            b.tvStoreBarSubtitle.text = "Native GeckoView • ${info.idOrSlug}"
            b.btnStoreBarInstall.isEnabled = true
            b.btnStoreBarInstall.text = "Add"
            b.btnStoreBarInstall.backgroundTintList = android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor("#38BDF8")
            )
            b.btnStoreBarInstall.setOnClickListener {
                installNativeGeckoAmoAddon(info.canonicalUrl, info.idOrSlug)
            }
            return
        }

        val installed = com.frostysys.chrome.ext.ExtensionStore.findInstalledForStore(this, info)
        bar.visibility = View.VISIBLE
        b.tvStoreBarTitle.text = installed?.name ?: "Add to Chrome on Steroids"
        b.tvStoreBarSubtitle.text = when {
            isGecko -> "${info.storeLabel} (experimental) • ${info.idOrSlug}"
            installed != null -> "${info.storeLabel} • Installed v${installed.version}"
            else -> "${info.storeLabel} (experimental) • ${info.idOrSlug}"
        }
        b.btnStoreBarInstall.isEnabled = true
        b.btnStoreBarInstall.text = if (installed != null) "Update" else "Add"
        b.btnStoreBarInstall.backgroundTintList = android.content.res.ColorStateList.valueOf(
            android.graphics.Color.parseColor(if (installed != null) "#4ADE80" else "#38BDF8")
        )
        b.btnStoreBarInstall.setOnClickListener {
            installExtensionWithFeedback(info.canonicalUrl)
        }
    }

    private fun installExtensionWithFeedback(urlOrId: String) {
        if (useGeckoEngine() && (urlOrId.contains("addons.mozilla.org", true) || urlOrId.endsWith(".xpi", true))) {
            installNativeGeckoAmoAddon(urlOrId)
            return
        }
        b.btnStoreBarInstall.isEnabled = false
        b.btnStoreBarInstall.text = "Installing…"
        Toast.makeText(this, "Downloading extension…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val res = com.frostysys.chrome.ext.ExtensionStore.installFromAnyStore(this@MainActivity, urlOrId) { msg ->
                runOnUiThread {
                    if (b.storeInstallBar.visibility == View.VISIBLE) {
                        b.tvStoreBarSubtitle.text = msg
                    }
                }
            }
            res.onSuccess { ext ->
                if (useGeckoEngine()) {
                    com.frostysys.chrome.ext.ExtensionStore.ensureGeckoIdInManifest(this@MainActivity, ext.id)
                    com.frostysys.chrome.ext.ExtensionStore.registerFallbackContentScriptsForGecko(this@MainActivity, ext)
                }
                Toast.makeText(
                    this@MainActivity,
                    "Added ${ext.name} v${ext.version}!",
                    Toast.LENGTH_SHORT
                ).show()
                activeTab()?.url?.let { syncStoreInstallBar(it) }
                activeTab()?.let { webViews[it.id] }?.evaluateJavascript(
                    "(function(){var bs=document.querySelectorAll('button,[role=\"button\"],a.AMInstallButton-button');for(var i=0;i<bs.length;i++){var t=(bs[i].innerText||'').toLowerCase();if(t.indexOf('installing')!==-1||t.indexOf('add to steroids')!==-1){bs[i].textContent='Added ✓';bs[i].disabled=false;}}})();",
                    null
                )
            }.onFailure { err ->
                Toast.makeText(this@MainActivity, err.message ?: "Extension install failed", Toast.LENGTH_LONG).show()
                b.btnStoreBarInstall.isEnabled = true
                b.btnStoreBarInstall.text = "Retry"
                b.tvStoreBarSubtitle.text = err.message ?: "Install failed"
                activeTab()?.let { webViews[it.id] }?.evaluateJavascript(
                    "(function(){var bs=document.querySelectorAll('button,[role=\"button\"],a.AMInstallButton-button');for(var i=0;i<bs.length;i++){var t=(bs[i].innerText||'').toLowerCase();if(t.indexOf('installing')!==-1){bs[i].textContent='Retry';bs[i].disabled=false;}}})();",
                    null
                )
            }
        }
    }

    /** Renders compact floating SVG icon buttons above the bottom toolbar for matching triggers. */
    private fun renderFloatingTriggerButtons(url: String) {
        syncStoreInstallBar(url)
        val bar = b.floatingTriggerBar
        val scroll = b.floatingTriggerScroll
        bar.removeAllViews()
        if (url.isBlank() || (!url.startsWith("http://", true) && !url.startsWith("https://", true))) {
            scroll.visibility = View.GONE
            return
        }
        val matches = TriggerStore.findMatchingFloatingTriggers(this, url)
        if (matches.isEmpty()) {
            scroll.visibility = View.GONE
            return
        }
        scroll.visibility = View.VISIBLE
        matches.forEach { trig ->
            val holder = FrameLayout(this).apply {
                setBackgroundResource(R.drawable.bg_circle_surface)
                backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E61E293B"))
                elevation = UiAnimUtil.dp(this@MainActivity, 5).toFloat()
                isClickable = true
                isFocusable = true
                contentDescription = trig.name.ifBlank { "Trigger" }
                layoutParams = LinearLayout.LayoutParams(
                    UiAnimUtil.dp(this@MainActivity, 44),
                    UiAnimUtil.dp(this@MainActivity, 44)
                ).apply {
                    marginStart = UiAnimUtil.dp(this@MainActivity, 8)
                }
                setOnClickListener { executeFloatingTrigger(trig, url) }
            }
            holder.addView(ImageView(this).apply {
                setImageBitmap(
                    com.frostysys.chrome.util.IconCatalog.renderBitmap(
                        this@MainActivity,
                        trig.floatingIcon,
                        UiAnimUtil.dp(this@MainActivity, 22),
                        android.graphics.Color.parseColor("#38BDF8")
                    )
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = FrameLayout.LayoutParams(
                    UiAnimUtil.dp(this@MainActivity, 22),
                    UiAnimUtil.dp(this@MainActivity, 22),
                    Gravity.CENTER
                )
            })
            bar.addView(holder)
        }
    }

    private fun executeFloatingTrigger(trig: com.frostysys.chrome.model.BrowserTrigger, currentUrl: String) {
        val rewritten = TriggerStore.maybeApplyUrlRewrite(trig, currentUrl)
        val targetUrl = rewritten
            ?: trig.floatingTargetUrl.takeIf { it.isNotBlank() }
            ?: trig.startUrl.takeIf { it.isNotBlank() }
            ?: currentUrl
        val isIncog = activeTab()?.isIncognito == true
        when (trig.floatingOpenMode) {
            com.frostysys.chrome.model.BrowserTrigger.OPEN_NEW_TAB_BG -> {
                val bgTab = BrowserTab(
                    url = targetUrl,
                    title = trig.name.ifBlank { FaviconLoader.displayHost(targetUrl) },
                    isIncognito = isIncog
                )
                tabs.add(bgTab)
                val bgWv = getOrCreateWebView(bgTab)
                bgWv.loadUrl(targetUrl)
                saveTabsScoped()
                updateTabCounts()
                Toast.makeText(this, "Opened ${trig.name.ifBlank { "page" }} in background tab", Toast.LENGTH_SHORT).show()
                if (trig.steps.isNotEmpty()) {
                    lifecycleScope.launch {
                        delay(1_400L)
                        WebAutomationEngine.replaySteps(bgWv, trig.steps)
                    }
                }
            }
            com.frostysys.chrome.model.BrowserTrigger.OPEN_POPUP -> {
                showTriggerPopupWindow(trig, targetUrl)
            }
            else -> {
                val newTab = createNewTab(targetUrl, isIncog)
                val wv = getOrCreateWebView(newTab)
                if (trig.steps.isNotEmpty()) {
                    lifecycleScope.launch {
                        delay(1_400L)
                        WebAutomationEngine.replaySteps(wv, trig.steps)
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showTriggerPopupWindow(trig: com.frostysys.chrome.model.BrowserTrigger, url: String) {
        val dialog = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiAnimUtil.dp(this@MainActivity, 14), UiAnimUtil.dp(this@MainActivity, 8), UiAnimUtil.dp(this@MainActivity, 6), UiAnimUtil.dp(this@MainActivity, 8))
        }
        val tvTitle = TextView(this).apply {
            text = trig.name.ifBlank { FaviconLoader.displayHost(url) }
            textSize = 14.5f
            paint.isFakeBoldText = true
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(android.graphics.Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnOpenTab = ImageButton(this).apply {
            setImageResource(R.drawable.ic_tab_groups)
            imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#CBD5E1"))
            background = ContextCompat.getDrawable(this@MainActivity, android.R.drawable.list_selector_background)
            contentDescription = "Open in full tab"
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this@MainActivity, 44), UiAnimUtil.dp(this@MainActivity, 44))
            setOnClickListener {
                dialog.dismiss()
                createNewTab(url, activeTab()?.isIncognito == true)
            }
        }
        val btnClose = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
            background = ContextCompat.getDrawable(this@MainActivity, android.R.drawable.list_selector_background)
            contentDescription = "Close popup"
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this@MainActivity, 48), UiAnimUtil.dp(this@MainActivity, 48))
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(tvTitle)
        header.addView(btnOpenTab)
        header.addView(btnClose)
        root.addView(header)

        val popupWv = WebView(this).apply {
            val isIncog = activeTab()?.isIncognito == true
            com.frostysys.chrome.util.HardenedWebViewFactory.configure(
                webView = this,
                ctx = this@MainActivity,
                isIncognito = isIncog,
                allowJs = ChromePrefs.isJsEnabled(this@MainActivity),
                allowDomStorage = !isIncog,
                allowThirdPartyCookies = !isIncog && ChromePrefs.isThirdPartyCookiesEnabled(this@MainActivity)
            )
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: android.webkit.SslErrorHandler?,
                    error: android.net.http.SslError?
                ) {
                    handler?.cancel()
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val s = uri.scheme?.lowercase().orEmpty()
                    if (s == "http" || s == "https") return false
                    return com.frostysys.chrome.util.HardenedWebViewFactory.handleExternalScheme(this@MainActivity, uri)
                }

                override fun onPageFinished(view: WebView?, loaded: String?) {
                    view?.title?.takeIf { it.isNotBlank() }?.let { tvTitle.text = it }
                    if (trig.steps.isNotEmpty() && view != null) {
                        lifecycleScope.launch {
                            delay(500L)
                            WebAutomationEngine.replaySteps(view, trig.steps)
                        }
                    }
                }
            }
            loadUrl(url)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.72f).toInt()
            )
        }
        root.addView(popupWv)
        dialog.setContentView(root)
        dialog.setOnDismissListener { popupWv.destroy() }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.94f).toInt(),
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun showVideoDownloadSheet(videoSrc: String, pageUrl: String, title: String) {
        val normalizedPage = VideoDownloadHelper.normalizeYouTubeDotIfPresent(pageUrl)
        val hasDirectSrc = VideoDownloadHelper.isDirectVideoUrl(videoSrc)
        val isPlatform = VideoDownloadHelper.isPlatformVideoUrl(normalizedPage)
        val targetForResolve = if (isPlatform || !hasDirectSrc) normalizedPage else videoSrc
        val displayTitle = title.replace(" - YouTube", "", ignoreCase = true).ifBlank { "Video" }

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
                bottomMargin = UiAnimUtil.dp(this@MainActivity, 14)
            }
        })
        root.addView(TextView(this).apply {
            text = "Download video"
            textSize = 20f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "$displayTitle\n${FaviconLoader.displayHost(normalizedPage)}"
            textSize = 12.5f
            maxLines = 2
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, UiAnimUtil.dp(this, 4), 0, UiAnimUtil.dp(this, 14))
        })

        fun addSheetOption(label: String, subtitle: String, iconRes: Int, accent: Boolean = false, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(if (accent) R.drawable.bg_cosmic_card_selected else R.drawable.bg_cosmic_card)
                val p = UiAnimUtil.dp(this, 14)
                setPadding(p, UiAnimUtil.dp(this, 13), p, UiAnimUtil.dp(this, 13))
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiAnimUtil.dp(this@MainActivity, 8) }
                setOnClickListener {
                    sheet.dismiss()
                    onClick()
                }
            }
            val iv = ImageView(this).apply {
                setImageResource(iconRes)
                imageTintList = ColorStateList.valueOf(if (accent) Color.parseColor("#22D3EE") else Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 22), UiAnimUtil.dp(this, 22)).apply {
                    marginEnd = UiAnimUtil.dp(this@MainActivity, 14)
                }
            }
            val tc = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            tc.addView(TextView(this).apply {
                text = label
                textSize = 15f
                paint.isFakeBoldText = true
                setTextColor(Color.WHITE)
            })
            tc.addView(TextView(this).apply {
                text = subtitle
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
            })
            row.addView(iv)
            row.addView(tc)
            root.addView(row)
        }

        if (hasDirectSrc && !isPlatform) {
            addSheetOption(
                "Download video directly",
                "Queue the direct video file via Download Manager",
                R.drawable.ic_download,
                accent = true
            ) {
                val safeName = VideoDownloadHelper.sanitizeFileName(displayTitle, "mp4")
                enqueueDownload(videoSrc, currentWebView()?.settings?.userAgentString, "attachment; filename=\"$safeName\"", "video/mp4", 0L)
            }
        } else {
            addSheetOption(
                "Download video (MP4)",
                if (isPlatform) "Resolve ${FaviconLoader.displayHost(normalizedPage)} stream via Cobalt API" else "Attempt automatic extraction & download",
                R.drawable.ic_download,
                accent = true
            ) {
                resolveAndDownloadPlatformVideo(targetForResolve, displayTitle, audioOnly = false)
            }
            addSheetOption(
                "Download audio (MP3)",
                "Extract audio track for offline listening",
                R.drawable.ic_mic
            ) {
                resolveAndDownloadPlatformVideo(targetForResolve, displayTitle, audioOnly = true)
            }
        }

        addSheetOption(
            "Copy video link",
            normalizedPage.take(64),
            R.drawable.ic_share
        ) {
            val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Video URL", if (hasDirectSrc) videoSrc else normalizedPage))
            Toast.makeText(this, "Video link copied", Toast.LENGTH_SHORT).show()
        }

        if (hasDirectSrc) {
            addSheetOption(
                "Open direct video in new tab",
                "Play or inspect the raw media stream",
                R.drawable.ic_new_window
            ) {
                createNewTab(videoSrc, activeTab()?.isIncognito == true)
            }
        }

        sheet.setContentView(root)
        UiAnimUtil.configureExpandableBottomSheet(sheet)
        sheet.show()
    }

    private fun resolveAndDownloadPlatformVideo(targetUrl: String, title: String, audioOnly: Boolean) {
        Toast.makeText(this, if (audioOnly) "Resolving audio stream…" else "Resolving video stream…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val res = VideoDownloadHelper.resolveWithCobalt(targetUrl, title, audioOnly)
            if (res.ok && res.downloadUrl.isNotBlank()) {
                val safeUa = currentWebView()?.settings?.userAgentString ?: com.frostysys.chrome.util.DesktopModeHelper.DESKTOP_USER_AGENT
                if (res.pickerOptions.size > 1) {
                    SteroidsExpressiveDialog.showItems(
                        context = this@MainActivity,
                        title = "Choose media stream",
                        badge = "MEDIA",
                        iconRes = R.drawable.ic_download,
                        items = res.pickerOptions.map { it.first to null },
                        cancelLabel = "Cancel"
                    ) { which ->
                        val pickedUrl = res.pickerOptions[which].second
                        enqueueDownload(
                            pickedUrl,
                            safeUa,
                            "attachment; filename=\"${res.suggestedFileName}\"",
                            res.mimeType,
                            0L
                        )
                    }
                } else {
                    enqueueDownload(
                        res.downloadUrl,
                        safeUa,
                        "attachment; filename=\"${res.suggestedFileName}\"",
                        res.mimeType,
                        0L
                    )
                }
            } else {
                SteroidsExpressiveDialog.show(
                    context = this@MainActivity,
                    title = "Could not fetch direct stream",
                    message = "${res.errorMessage}\n\nPublic download servers sometimes rate-limit YouTube. You can copy the link or open cobalt.tools in a new tab.",
                    badge = "MEDIA",
                    iconRes = R.drawable.ic_info,
                    tone = SteroidsExpressiveDialog.Tone.ERROR,
                    primaryLabel = "Open in tab",
                    onPrimary = {
                        createNewTab("https://cobalt.tools/?u=${URLEncoder.encode(targetUrl, "UTF-8")}", activeTab()?.isIncognito == true)
                    },
                    secondaryLabel = "Copy link",
                    onSecondary = {
                        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Video URL", targetUrl))
                        Toast.makeText(this@MainActivity, "Link copied", Toast.LENGTH_SHORT).show()
                    },
                    tertiaryLabel = "Close"
                )
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyWebViewPrefs(wv: WebView, tab: BrowserTab, targetUrl: String = tab.url) {
        wv.settings.javaScriptEnabled = ChromePrefs.isJsEnabled(this)
        wv.settings.textZoom = ChromePrefs.getDefaultZoomPercent(this)
        wv.settings.javaScriptCanOpenWindowsAutomatically = !ChromePrefs.isBlockPopupsEnabled(this)
        val userDesktop = tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this)
        val useDesktopUa = com.frostysys.chrome.util.DesktopModeHelper.shouldUseDesktopUa(targetUrl, userDesktop)
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        wv.settings.userAgentString = if (useDesktopUa) {
            com.frostysys.chrome.util.DesktopModeHelper.DESKTOP_USER_AGENT
        } else null
    }

    fun ensureRuntimePermission(permission: String, onResult: (Boolean) -> Unit) {
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            onResult(true)
            return
        }
        pendingRuntimePermCallback = onResult
        singlePermissionLauncher.launch(permission)
    }

    private fun ensureRuntimePermissions(permissions: List<String>, onResult: (Boolean) -> Unit) {
        val missing = permissions.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            onResult(true)
            return
        }
        pendingRuntimePermCallback = onResult
        multiPermissionLauncher.launch(missing.toTypedArray())
    }

    private fun enqueueDownload(url: String, ua: String?, disposition: String?, mime: String?, size: Long) {
        if (com.frostysys.chrome.ext.ExtensionStore.isDirectExtensionDownloadUrl(url) ||
            mime.equals("application/x-chrome-extension", true) ||
            mime.equals("application/x-xpinstall", true)
        ) {
            installExtensionWithFeedback(url)
            return
        }
        if (DocumentViewerActivity.isSupportedDocUrl(url, mime.orEmpty())) {
            openInDocumentViewer(url, mime.orEmpty())
            return
        }
        if (url.startsWith("data:", ignoreCase = true)) {
            saveDataUrlDownload(url, mime)
            return
        }
        if (url.startsWith("blob:", ignoreCase = true)) {
            Toast.makeText(this, "Blob download started — opening source…", Toast.LENGTH_SHORT).show()
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            return
        }

        val resolvedMime = mime?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(MimeTypeMap.getFileExtensionFromUrl(url).lowercase(Locale.US))
            ?: "application/octet-stream"
        var fileName = URLUtil.guessFileName(url, disposition, resolvedMime).ifBlank { "download" }
        fileName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (!fileName.contains('.')) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime)
            if (!ext.isNullOrBlank()) fileName = "$fileName.$ext"
        }

        val startEnqueue = {
            runCatching {
                val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                val referer = activeTab()?.url?.takeIf { it.startsWith("http") }
                val res = com.frostysys.chrome.download.DownloadEngine.startOrResume(
                    ctx = this,
                    url = url,
                    fileName = fileName,
                    mimeType = resolvedMime,
                    expectedSize = size,
                    userAgent = ua,
                    cookies = cookies,
                    referer = referer
                )
                val msg = when {
                    res.resumedFromDifferentLink -> "Resuming $fileName from new link (${com.frostysys.chrome.download.DownloadEngine.formatSize(res.item.downloadedBytes)} saved)"
                    res.resumedFromExisting -> "Continuing $fileName from ${com.frostysys.chrome.download.DownloadEngine.formatSize(res.item.downloadedBytes)}"
                    else -> "Downloading $fileName to Downloads/Chrome on Steroids"
                }
                Snackbar.make(b.rootContainer, msg, Snackbar.LENGTH_LONG)
                    .setAction("View") { openUrlLauncher.launch(Intent(this, DownloadsActivity::class.java)) }
                    .show()
            }.onFailure {
                Toast.makeText(this, "Download failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }

        val maybeRequestNotificationsAndStart = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                ensureRuntimePermission(Manifest.permission.POST_NOTIFICATIONS) { _ ->
                    startEnqueue()
                }
            } else {
                startEnqueue()
            }
        }

        if (com.frostysys.chrome.download.DownloadEngine.needsLegacyWritePermission()) {
            ensureRuntimePermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) { ok ->
                if (ok) maybeRequestNotificationsAndStart()
                else Toast.makeText(this, "Storage permission needed to save to Downloads/Chrome on Steroids", Toast.LENGTH_SHORT).show()
            }
        } else {
            maybeRequestNotificationsAndStart()
        }
    }

    private fun saveDataUrlDownload(dataUrl: String, fallbackMime: String?) {
        runCatching {
            val comma = dataUrl.indexOf(',')
            if (comma <= 0) error("Invalid data URL")
            val meta = dataUrl.substring(5, comma)
            val mime = meta.substringBefore(';').ifBlank { fallbackMime ?: "application/octet-stream" }
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
            val bytes = if (meta.contains(";base64", ignoreCase = true)) {
                Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
            } else {
                dataUrl.substring(comma + 1).toByteArray(Charsets.UTF_8)
            }
            val fileName = "download_${System.currentTimeMillis()}.$ext"
            com.frostysys.chrome.download.DownloadEngine.saveDirectBytesToDownloads(
                ctx = this,
                fileName = fileName,
                mimeType = mime,
                sourceUrl = "data:$mime",
                bytes = bytes
            )
            Snackbar.make(b.rootContainer, "Saved $fileName to Downloads/Chrome on Steroids", Snackbar.LENGTH_SHORT)
                .setAction("Open") { openUrlLauncher.launch(Intent(this, DownloadsActivity::class.java)) }
                .show()
        }.onFailure {
            Toast.makeText(this, "Failed to save data download: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun syncDownloadStatusFromManager(dmId: Long) {
        val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val q = DownloadManager.Query().setFilterById(dmId)
        runCatching {
            dm.query(q)?.use { c ->
                if (c.moveToFirst()) {
                    val statusInt = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val size = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val mime = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE))
                    val statusLabel = when (statusInt) {
                        DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                        DownloadManager.STATUS_FAILED -> "Failed"
                        DownloadManager.STATUS_PAUSED -> "Paused"
                        else -> "Downloading"
                    }
                    ChromeStore.updateDownloadByManagerId(this, dmId, statusLabel, size, mimeType = mime)
                    if (statusInt == DownloadManager.STATUS_SUCCESSFUL) {
                        Snackbar.make(b.rootContainer, "File downloaded", Snackbar.LENGTH_LONG)
                            .setAction("Open") { openUrlLauncher.launch(Intent(this, DownloadsActivity::class.java)) }
                            .show()
                    }
                }
            }
        }
    }

    private fun captureActiveThumbnail() {
        val tab = activeTab() ?: return
        if (tab.isNewTab || tab.isIncognito) return
        val wv = webViews[tab.id] ?: return
        if (wv.width <= 0 || wv.height <= 0) return
        runCatching {
            val bmp = Bitmap.createBitmap(wv.width, wv.height.coerceAtMost((wv.width * 1.35f).toInt()), Bitmap.Config.RGB_565)
            wv.draw(Canvas(bmp))
            lifecycleScope.launch(Dispatchers.IO) { ChromeStore.saveTabThumbnail(this@MainActivity, tab.id, bmp) }
        }
    }

    private fun updateTabCounts() {
        val normalCount = tabs.count { !it.isIncognito }
        val label = if (normalCount > 99) ":D" else normalCount.toString()
        val display = if (activeTab()?.isIncognito == true) "I" else label
        b.tvBottomTabCount.text = display
        b.tvBottomHomeTabCount.text = display
        b.tvBottomSteroidsTabCount.text = display
        b.tvBottomNewTabCount.text = display
        b.tvWebHomeTabCount.text = display
        b.tvWebTabCount.text = display
        b.tvWebShortcutTabCount.text = display
        b.tvSegNormalCount.text = label
    }

    // ── Omnibox Overlay ───────────────────────────────────────────────────────────────────────
    private fun setupOmnibox() {
        b.btnOmniBack.setOnClickListener { closeOmnibox() }
        b.btnOmniClear.setOnClickListener { b.etOmniboxInput.setText("") }
        b.btnOmniVoice.setOnClickListener { launchVoiceSearch { b.etOmniboxInput.setText(it); navigateQueryOrUrl(it) } }
        b.etOmniboxInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                navigateQueryOrUrl(b.etOmniboxInput.text.toString())
                true
            } else false
        }
        b.etOmniboxInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bIdx: Int, c: Int) {
                val q = s?.toString().orEmpty()
                b.btnOmniClear.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
                updateOmniboxSuggestions(q)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun openOmnibox(initialText: String) {
        b.etOmniboxInput.setText(if (initialText.startsWith("chrome://")) "" else initialText)
        b.etOmniboxInput.selectAll()
        UiAnimUtil.animateFadeIn(b.omniboxOverlay, 150L)
        b.etOmniboxInput.requestFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(b.etOmniboxInput, InputMethodManager.SHOW_IMPLICIT)
        updateOmniboxSuggestions(b.etOmniboxInput.text.toString())
    }

    private fun closeOmnibox() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(b.etOmniboxInput.windowToken, 0)
        UiAnimUtil.animateFadeOut(b.omniboxOverlay, 120L)
    }

    private fun updateOmniboxSuggestions(raw: String) {
        val q = raw.trim()
        val list = mutableListOf<OmniboxSuggestion>()
        if (q.isNotBlank()) {
            if (looksLikeUrl(q)) {
                val norm = if (q.startsWith("http://", true) || q.startsWith("https://", true)) q else "https://$q"
                list.add(OmniboxSuggestion(title = q, subtitle = norm, targetUrl = norm, isUrl = true))
            }
            list.add(OmniboxSuggestion(title = q, subtitle = "${ChromePrefs.getSearchEngine(this).displayName} Search", targetUrl = buildSearchUrl(q)))
        }
        val hist = ChromeStore.loadHistory(this)
        val filtered = if (q.isBlank()) hist.take(8) else hist.filter {
            it.title.contains(q, true) || it.url.contains(q, true)
        }.take(6)
        filtered.forEach { h -> list.add(OmniboxSuggestion(h.title, h.url, h.url, isHistory = true)) }
        omniboxAdapter.submit(list)
    }

    private fun navigateQueryOrUrl(raw: String) {
        val q = raw.trim()
        if (q.isBlank()) return
        closeOmnibox()
        val url = when {
            isDinoUrl(q) -> "steroids://dino"
            com.frostysys.chrome.util.HardenedWebViewFactory.resolveBangShortcut(q) != null ->
                com.frostysys.chrome.util.HardenedWebViewFactory.resolveBangShortcut(q).orEmpty()
            looksLikeUrl(q) -> if (q.startsWith("http://", true) || q.startsWith("https://", true)) q else "https://$q"
            else -> buildSearchUrl(q)
        }
        loadInActiveTab(url)
    }

    private fun looksLikeUrl(s: String): Boolean {
        if (s.contains(' ')) return false
        return isDinoUrl(s) || s.startsWith("http://", true) || s.startsWith("https://", true) || s.matches(Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$"))
    }

    private fun buildSearchUrl(query: String): String {
        val enc = URLEncoder.encode(query, "UTF-8")
        return ChromePrefs.getSearchEngine(this).searchUrlTemplate.format(enc)
    }

    // ── Tab Switcher & Tab Groups Overlay ─────────────────────────────────────────────────────
    private fun setupTabSwitcher() {
        b.rvTabGrid.layoutManager = GridLayoutManager(this, 2)
        b.rvTabGrid.adapter = tabGridAdapter
        androidx.recyclerview.widget.ItemTouchHelper(object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
            0,
            androidx.recyclerview.widget.ItemTouchHelper.LEFT or androidx.recyclerview.widget.ItemTouchHelper.RIGHT
        ) {
            override fun onMove(
                recyclerView: androidx.recyclerview.widget.RecyclerView,
                viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder,
                target: androidx.recyclerview.widget.RecyclerView.ViewHolder
            ): Boolean = false

            override fun onChildDraw(
                c: android.graphics.Canvas,
                recyclerView: androidx.recyclerview.widget.RecyclerView,
                viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                if (actionState == androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_SWIPE) {
                    val ratio = (kotlin.math.abs(dX) / viewHolder.itemView.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    viewHolder.itemView.alpha = 1f - ratio * 0.75f
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            }

            override fun clearView(
                recyclerView: androidx.recyclerview.widget.RecyclerView,
                viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder
            ) {
                super.clearView(recyclerView, viewHolder)
                viewHolder.itemView.alpha = 1f
            }

            override fun onSwiped(viewHolder: androidx.recyclerview.widget.RecyclerView.ViewHolder, direction: Int) {
                val pos = viewHolder.bindingAdapterPosition
                if (pos == androidx.recyclerview.widget.RecyclerView.NO_POSITION) return
                val inc = switcherMode == SWITCHER_INCOGNITO
                val q = b.etSearchTabs.text.toString().trim().lowercase()
                val visible = tabs.filter { it.isIncognito == inc }.filter {
                    q.isEmpty() || it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
                }
                visible.getOrNull(pos)?.let { tab ->
                    closeTab(tab)
                    Toast.makeText(this@MainActivity, "Tab closed", Toast.LENGTH_SHORT).show()
                } ?: refreshSwitcherLists()
            }
        }).attachToRecyclerView(b.rvTabGrid)
        b.rvTabGroups.layoutManager = LinearLayoutManager(this)
        b.rvTabGroups.adapter = tabGroupAdapter

        b.btnSwitcherAdd.setOnClickListener {
            when (switcherMode) {
                SWITCHER_INCOGNITO -> { createNewTab(BrowserTab.INCOGNITO_URL, true); closeTabSwitcher() }
                SWITCHER_GROUPS -> createTabGroupWithDialog(null)
                else -> { createNewTab(BrowserTab.NEW_TAB_URL, false); closeTabSwitcher() }
            }
        }
        b.segNormalTabs.setOnClickListener { switcherMode = SWITCHER_NORMAL; refreshSwitcherLists() }
        b.segIncognitoTabs.setOnClickListener { switcherMode = SWITCHER_INCOGNITO; refreshSwitcherLists() }
        b.segTabGroups.setOnClickListener { switcherMode = SWITCHER_GROUPS; refreshSwitcherLists() }
        b.btnSwitcherMore.setOnClickListener { showSwitcherMenu() }
        b.etSearchTabs.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bIdx: Int, c: Int) { refreshSwitcherLists() }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun openTabSwitcher() {
        captureActiveThumbnail()
        switcherMode = if (activeTab()?.isIncognito == true) SWITCHER_INCOGNITO else SWITCHER_NORMAL
        b.etSearchTabs.setText("")
        refreshSwitcherLists()
        UiAnimUtil.animateOverlayEnter(b.tabSwitcherOverlay)
    }

    private fun closeTabSwitcher() {
        UiAnimUtil.animateOverlayExit(b.tabSwitcherOverlay)
    }

    private fun refreshSwitcherLists() {
        updateTabCounts()
        b.segNormalTabs.setBackgroundResource(if (switcherMode == SWITCHER_NORMAL) R.drawable.bg_switcher_toggle_selected else 0)
        b.segIncognitoTabs.setBackgroundResource(if (switcherMode == SWITCHER_INCOGNITO) R.drawable.bg_switcher_toggle_selected else 0)
        b.segTabGroups.setBackgroundResource(if (switcherMode == SWITCHER_GROUPS) R.drawable.bg_switcher_toggle_selected else 0)

        val q = b.etSearchTabs.text.toString().trim().lowercase()
        if (switcherMode == SWITCHER_GROUPS) {
            b.rvTabGrid.visibility = View.GONE
            b.rvTabGroups.visibility = View.VISIBLE
            val filtered = if (q.isEmpty()) tabGroups else tabGroups.filter { it.title.lowercase().contains(q) }
            tabGroupAdapter.submit(filtered, tabs)
            b.tvSwitcherEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            b.tvSwitcherEmpty.text = "No tab groups yet.\nTap + to create one."
        } else {
            b.rvTabGroups.visibility = View.GONE
            b.rvTabGrid.visibility = View.VISIBLE
            val inc = switcherMode == SWITCHER_INCOGNITO
            val filtered = tabs.filter { it.isIncognito == inc }.filter {
                q.isEmpty() || it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
            }
            tabGridAdapter.submit(filtered, activeTabId)
            b.tvSwitcherEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            b.tvSwitcherEmpty.text = if (inc) "No Incognito tabs open" else "No tabs open"
        }
    }

    private fun showSwitcherMenu() {
        SteroidsExpressiveDialog.showItems(
            context = this,
            title = "Tabs menu",
            badge = "TABS",
            iconRes = R.drawable.ic_new_window,
            items = listOf(
                "New tab" to null,
                "New Incognito tab" to null,
                "New window" to "Open a separate browser window",
                "New tab group" to null,
                "Close all tabs" to null,
                "Close Incognito tabs" to null,
                "Settings" to null
            )
        ) { w ->
            when (w) {
                0 -> { createNewTab(BrowserTab.NEW_TAB_URL, false); closeTabSwitcher() }
                1 -> { createNewTab(BrowserTab.INCOGNITO_URL, true); closeTabSwitcher() }
                2 -> { closeTabSwitcher(); openNewWindow() }
                3 -> createTabGroupWithDialog(null)
                4 -> {
                    tabs.filterNot { it.isIncognito }.toList().forEach { closeTab(it) }
                    refreshSwitcherLists()
                }
                5 -> {
                    tabs.filter { it.isIncognito }.toList().forEach { closeTab(it) }
                    refreshSwitcherLists()
                }
                6 -> UiAnimUtil.startSlideActivity(this, Intent(this, SettingsActivity::class.java))
            }
        }
    }

    private fun showTabContextDialog(tab: BrowserTab) {
        SteroidsExpressiveDialog.showItems(
            context = this,
            title = tab.title.ifBlank { "Tab options" },
            message = tab.url.takeIf { !tab.isNewTab },
            badge = "TAB",
            iconRes = R.drawable.ic_globe,
            items = listOf(
                "Add tab to group" to null,
                "Move to new window" to null,
                "Close tab" to null
            )
        ) { w ->
            when (w) {
                0 -> showAddToGroupDialog(tab)
                1 -> {
                    openNewWindow(tab.url.takeIf { !tab.isNewTab })
                    closeTab(tab)
                }
                2 -> closeTab(tab)
            }
        }
    }

    private fun showAddToGroupDialog(tab: BrowserTab) {
        val names = mutableListOf("+ Create new group")
        names.addAll(tabGroups.map { it.title.ifBlank { "Unnamed group" } })
        SteroidsExpressiveDialog.showItems(
            context = this,
            title = "Add tab to group",
            badge = "GROUPS",
            iconRes = R.drawable.ic_add,
            items = names.map { it to null }
        ) { w ->
            if (w == 0) {
                createTabGroupWithDialog(tab)
            } else {
                tab.groupId = tabGroups[w - 1].id
                saveTabsScoped()
                Toast.makeText(this, "Added to ${names[w]}", Toast.LENGTH_SHORT).show()
                refreshSwitcherLists()
            }
        }
    }

    private fun createTabGroupWithDialog(initialTab: BrowserTab?) {
        SteroidsExpressiveDialog.showInput(
            context = this,
            title = getString(R.string.new_tab_group),
            badge = "GROUPS",
            iconRes = R.drawable.ic_add,
            hint = "Group name (e.g. Research)",
            positiveLabel = "Create",
            negativeLabel = "Cancel"
        ) { raw ->
            if (raw == null) return@showInput
            val g = TabGroup(title = raw.trim().ifBlank { "Tab group" }, colorId = TabGroupColor.BLUE.id)
            tabGroups.add(0, g)
            initialTab?.groupId = g.id
            ChromeStore.saveTabGroups(this, tabGroups)
            saveTabsScoped()
            switcherMode = SWITCHER_GROUPS
            refreshSwitcherLists()
        }
    }

    private fun showTabGroupOptions(group: TabGroup) {
        SteroidsExpressiveDialog.showItems(
            context = this,
            title = group.title.ifBlank { "Tab group" },
            badge = "GROUP",
            iconRes = R.drawable.ic_globe,
            items = listOf(
                "Open group" to null,
                "Delete group" to "Tabs will be ungrouped"
            )
        ) { w ->
            if (w == 0) {
                showTabGroupModal(group)
            } else {
                val backupTabs = tabs.filter { it.groupId == group.id }
                backupTabs.forEach { it.groupId = null }
                tabGroups.removeAll { it.id == group.id }
                ChromeStore.saveTabGroups(this, tabGroups)
                saveTabsScoped()
                refreshSwitcherLists()
                Snackbar.make(b.rootContainer, "Group closed", Snackbar.LENGTH_LONG).setAction(R.string.undo) {
                    tabGroups.add(0, group)
                    backupTabs.forEach { it.groupId = group.id }
                    ChromeStore.saveTabGroups(this, tabGroups)
                    saveTabsScoped()
                    refreshSwitcherLists()
                }.show()
            }
        }
    }

    private fun showTabGroupModal(group: TabGroup) {
        val dialog = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val v = layoutInflater.inflate(R.layout.dialog_tab_group, null)
        dialog.setContentView(v)

        val etTitle = v.findViewById<EditText>(R.id.etDialogGroupTitle)
        val dot = v.findViewById<View>(R.id.vDialogGroupDot)
        val picker = v.findViewById<LinearLayout>(R.id.llGroupColorPicker)
        val rv = v.findViewById<RecyclerView>(R.id.rvGroupTabs)

        etTitle.setText(group.title)
        dot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, TabGroupColor.fromId(group.colorId).colorRes))

        TabGroupColor.entries.forEach { gc ->
            val circle = View(this).apply {
                setBackgroundResource(R.drawable.bg_circle_surface)
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this@MainActivity, gc.colorRes))
                layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 28), UiAnimUtil.dp(this, 28)).apply {
                    marginEnd = UiAnimUtil.dp(this@MainActivity, 10)
                }
                setOnClickListener {
                    group.colorId = gc.id
                    dot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this@MainActivity, gc.colorRes))
                    ChromeStore.saveTabGroups(this@MainActivity, tabGroups)
                    refreshSwitcherLists()
                }
            }
            picker.addView(circle)
        }

        val innerAdapter = TabGridAdapter(
            onSelect = { tab ->
                activeTabId = tab.id
                dialog.dismiss()
                closeTabSwitcher()
                renderActiveTab()
            },
            onClose = { tab ->
                closeTab(tab)
                refreshSwitcherLists()
                dialog.dismiss()
            },
            onLongPress = {}
        )
        rv.layoutManager = GridLayoutManager(this, 2)
        rv.adapter = innerAdapter
        innerAdapter.submit(tabs.filter { it.groupId == group.id }, activeTabId)

        v.findViewById<View>(R.id.btnGroupBack).setOnClickListener { dialog.dismiss() }
        v.findViewById<View>(R.id.btnDialogGroupAdd).setOnClickListener {
            createNewTab(BrowserTab.NEW_TAB_URL, false, groupId = group.id)
            dialog.dismiss()
            closeTabSwitcher()
        }
        v.findViewById<View>(R.id.btnDialogGroupMore).setOnClickListener {
            dialog.dismiss()
            showTabGroupOptions(group)
        }
        dialog.setOnDismissListener {
            group.title = etTitle.text.toString().trim()
            ChromeStore.saveTabGroups(this, tabGroups)
            refreshSwitcherLists()
        }
        dialog.show()
    }

    // ── Overflow Popup Menu (1:1 Chrome Beta) ─────────────────────────────────────────────────
    private fun showChromeOverflowMenu(anchor: View, isWebpage: Boolean) {
        activePopup?.dismiss()
        val menuView = LayoutInflater.from(this).inflate(R.layout.popup_chrome_menu, null)
        val popup = PopupWindow(menuView, UiAnimUtil.dp(menuView, 290), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 16f
            animationStyle = R.style.ChromePopupMenuAnimation
        }
        activePopup = popup

        val tab = activeTab()
        val wv = currentWebView()
        if (isWebpage && tab != null && !tab.isNewTab) {
            menuView.findViewById<View>(R.id.menuWebActionRow).visibility = View.VISIBLE
            menuView.findViewById<View>(R.id.menuWebActionDivider).visibility = View.VISIBLE
            menuView.findViewById<View>(R.id.menuWebOnlySection).visibility = View.VISIBLE

            val btnBack = menuView.findViewById<ImageButton>(R.id.menuBtnBack)
            val btnFwd = menuView.findViewById<ImageButton>(R.id.menuBtnForward)
            val btnBm = menuView.findViewById<ImageButton>(R.id.menuBtnBookmark)
            val gt = currentGeckoTab()
            btnBack.alpha = if ((gt?.canGoBack ?: wv?.canGoBack()) == true) 1f else 0.35f
            btnFwd.alpha = if ((gt?.canGoForward ?: wv?.canGoForward()) == true) 1f else 0.35f
            btnBm.setImageResource(if (ChromeStore.isBookmarked(this, tab.url)) R.drawable.ic_star_filled else R.drawable.ic_star)

            btnBack.setOnClickListener {
                if (gt != null) gt.goBack() else wv?.goBack()
                popup.dismiss()
            }
            btnFwd.setOnClickListener {
                if (gt != null) gt.goForward() else wv?.goForward()
                popup.dismiss()
            }
            btnBm.setOnClickListener {
                val saved = ChromeStore.toggleBookmark(this, tab.title, tab.url)
                Toast.makeText(this, if (saved) "Bookmarked" else "Bookmark removed", Toast.LENGTH_SHORT).show()
                popup.dismiss()
            }
            menuView.findViewById<View>(R.id.menuBtnDownload).setOnClickListener {
                popup.dismiss()
                openUrlLauncher.launch(Intent(this, DownloadsActivity::class.java))
            }
            menuView.findViewById<View>(R.id.menuBtnReload).setOnClickListener {
                if (gt != null) gt.reload() else wv?.reload()
                popup.dismiss()
            }
            menuView.findViewById<View>(R.id.menuBtnFullscreen).setOnClickListener { popup.dismiss(); toggleFullscreenMode() }

            menuView.findViewById<View>(R.id.menuInstallShortcut).setOnClickListener { popup.dismiss(); showInstallAndShortcutSheet() }
            menuView.findViewById<View>(R.id.menuShare).setOnClickListener { popup.dismiss(); shareCurrentPage() }
            menuView.findViewById<View>(R.id.menuFindInPage).setOnClickListener { popup.dismiss(); openFindBar() }
            menuView.findViewById<View>(R.id.menuTranslate).setOnClickListener { popup.dismiss(); translateCurrentPage() }
            menuView.findViewById<View>(R.id.menuPrint).setOnClickListener { popup.dismiss(); printCurrentPage() }
            menuView.findViewById<View>(R.id.menuSearchLens).setOnClickListener { popup.dismiss(); searchWithGoogleLens(tab.url) }
            menuView.findViewById<View>(R.id.menuViewSource).setOnClickListener { popup.dismiss(); openViewSourceForCurrentTab() }
            val cbDesktop = menuView.findViewById<CheckBox>(R.id.cbDesktopSite)
            val isCws = com.frostysys.chrome.util.DesktopModeHelper.isChromeWebStoreUrl(tab.url)
            cbDesktop.isChecked = tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this)
            menuView.findViewById<View>(R.id.menuDesktopSite).setOnClickListener {
                tab.desktopMode = !tab.desktopMode
                if (gt != null) {
                    gt.setDesktopMode(tab.desktopMode || ChromePrefs.isDesktopSiteDefault(this))
                    gt.reload()
                } else {
                    wv?.let {
                        applyWebViewPrefs(it, tab, tab.url)
                        if (isCws && !tab.desktopMode) {
                            Toast.makeText(this, "Chrome Web Store kept on desktop site with mobile UI reflow", Toast.LENGTH_SHORT).show()
                        }
                        it.reload()
                    }
                }
                popup.dismiss()
            }
            if (ChromePrefs.isShowZoomInMenu(this)) {
                menuView.findViewById<View>(R.id.menuZoomRow).visibility = View.VISIBLE
                menuView.findViewById<TextView>(R.id.tvMenuZoom).text = "Zoom: ${ChromePrefs.getDefaultZoomPercent(this)}%"
                menuView.findViewById<View>(R.id.menuZoomRow).setOnClickListener {
                    popup.dismiss()
                    UiAnimUtil.startSlideActivity(this, Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_SCREEN, SettingsActivity.SCREEN_ACCESSIBILITY))
                }
            }
        }

        val askRow = menuView.findViewById<View>(R.id.menuAskSteroids)
        askRow.visibility = if (ChromePrefs.isAiEnabled(this)) View.VISIBLE else View.GONE

        menuView.findViewById<View>(R.id.menuNewTab).setOnClickListener { popup.dismiss(); createNewTab(BrowserTab.NEW_TAB_URL, false) }
        menuView.findViewById<View>(R.id.menuNewIncognitoTab).setOnClickListener { popup.dismiss(); createNewTab(BrowserTab.INCOGNITO_URL, true) }
        menuView.findViewById<View>(R.id.menuAddToGroup).setOnClickListener { popup.dismiss(); activeTab()?.let { showAddToGroupDialog(it) } }
        menuView.findViewById<View>(R.id.menuNewWindow).setOnClickListener { popup.dismiss(); openNewWindow() }
        menuView.findViewById<View>(R.id.menuHistory).setOnClickListener { popup.dismiss(); openUrlLauncher.launch(Intent(this, HistoryActivity::class.java)) }
        menuView.findViewById<View>(R.id.menuDeleteData).setOnClickListener { popup.dismiss(); UiAnimUtil.startSlideActivity(this, Intent(this, DeleteDataActivity::class.java)) }
        menuView.findViewById<View>(R.id.menuDownloads).setOnClickListener { popup.dismiss(); openUrlLauncher.launch(Intent(this, DownloadsActivity::class.java)) }
        menuView.findViewById<View>(R.id.menuBookmarks).setOnClickListener { popup.dismiss(); openUrlLauncher.launch(Intent(this, BookmarksActivity::class.java)) }
        menuView.findViewById<View>(R.id.menuRecentTabs).setOnClickListener { popup.dismiss(); openUrlLauncher.launch(Intent(this, RecentTabsActivity::class.java)) }
        askRow.setOnClickListener { popup.dismiss(); showAskSteroidsSheet() }
        menuView.findViewById<View>(R.id.menuTriggers).setOnClickListener {
            popup.dismiss()
            UiAnimUtil.startSlideActivity(this, Intent(this, TriggersActivity::class.java))
        }
        menuView.findViewById<View>(R.id.menuExtensions).setOnClickListener {
            popup.dismiss()
            showExtensionsQuickSheet()
        }
        menuView.findViewById<View>(R.id.menuSettings).setOnClickListener { popup.dismiss(); UiAnimUtil.startSlideActivity(this, Intent(this, SettingsActivity::class.java)) }
        menuView.findViewById<View>(R.id.menuCustomiseNtp).setOnClickListener { popup.dismiss(); showCustomiseNtpSheet() }
        menuView.findViewById<View>(R.id.menuHelp).setOnClickListener {
            popup.dismiss()
            openHelpDocumentation()
        }

        // Exact right-edge alignment clamped inside screen bounds (fixes offset-right bug!)
        val loc = IntArray(2)
        anchor.getLocationInWindow(loc)
        val menuWidth = UiAnimUtil.dp(menuView, 290)
        val screenW = resources.displayMetrics.widthPixels
        val margin = UiAnimUtil.dp(menuView, 8)
        val targetX = (loc[0] + anchor.width - menuWidth).coerceIn(margin, (screenW - menuWidth - margin).coerceAtLeast(margin))
        val targetY = (loc[1] + anchor.height / 2).coerceAtLeast(margin)
        popup.showAtLocation(b.rootContainer, Gravity.TOP or Gravity.START, targetX, targetY)
    }

    private fun copyTextToClipboard(text: String, toastMessage: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Chrome on Steroids", text))
        Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show()
    }

    private fun showMobileContextMenu(
        title: String,
        subtitle: String,
        items: List<Pair<String, () -> Unit>>
    ) {
        SteroidsExpressiveDialog.showItems(
            context = this,
            title = title,
            message = subtitle.takeIf { it.isNotBlank() },
            badge = "OPTIONS",
            iconRes = R.drawable.ic_info,
            items = items.map { it.first to null },
            cancelLabel = "Close"
        ) { idx ->
            items.getOrNull(idx)?.second?.invoke()
        }
    }

    private fun printCurrentPage() {
        val gt = currentGeckoTab()
        if (gt != null) {
            gt.printPage()
            return
        }
        val wv = currentWebView()
        if (wv == null) {
            Toast.makeText(this, "Open a webpage first to print", Toast.LENGTH_SHORT).show()
            return
        }
        val pm = getSystemService(Context.PRINT_SERVICE) as android.print.PrintManager
        val jobName = (activeTab()?.title?.takeIf { it.isNotBlank() } ?: "ChromeOnSteroids") + " - Print"
        val adapter = wv.createPrintDocumentAdapter(jobName)
        pm.print(jobName, adapter, android.print.PrintAttributes.Builder().build())
    }

    private fun searchWithGoogleLens(targetUrl: String) {
        val clean = targetUrl.trim()
        val lensUrl = if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            "https://lens.google.com/uploadbyurl?url=" + Uri.encode(clean)
        } else {
            "https://images.google.com/"
        }
        createNewTab(lensUrl, activeTab()?.isIncognito == true)
    }

    private fun showCustomiseNtpSheet() {
        val dialog = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val v = layoutInflater.inflate(R.layout.dialog_customise_ntp, null)
        dialog.setContentView(v)

        val swShortcuts = v.findViewById<MaterialSwitch>(R.id.swNtpShortcuts)
        swShortcuts.isChecked = ChromePrefs.isShowShortcuts(this)
        swShortcuts.setOnCheckedChangeListener { _, checked -> ChromePrefs.setShowShortcuts(this, checked); renderNtp() }

        val swSearchLogo = v.findViewById<MaterialSwitch>(R.id.swNtpSearchLogo)
        swSearchLogo.isChecked = ChromePrefs.isShowSearchEngineLogo(this)
        swSearchLogo.setOnCheckedChangeListener { _, checked -> ChromePrefs.setShowSearchEngineLogo(this, checked); renderNtp() }

        val rgPos = v.findViewById<RadioGroup>(R.id.rgAddressPos)
        if (ChromePrefs.getAddressBarPosition(this) == ChromePrefs.ADDRESS_BAR_BOTTOM) {
            v.findViewById<RadioButton>(R.id.rbPosBottom).isChecked = true
        } else {
            v.findViewById<RadioButton>(R.id.rbPosTop).isChecked = true
        }
        rgPos.setOnCheckedChangeListener { _, id ->
            ChromePrefs.setAddressBarPosition(this, if (id == R.id.rbPosBottom) ChromePrefs.ADDRESS_BAR_BOTTOM else ChromePrefs.ADDRESS_BAR_TOP)
            applyAppearancePreferences()
        }

        val rgTheme = v.findViewById<RadioGroup>(R.id.rgThemeMode)
        when (ChromePrefs.getThemeMode(this)) {
            ChromePrefs.THEME_LIGHT -> v.findViewById<RadioButton>(R.id.rbThemeLight).isChecked = true
            ChromePrefs.THEME_DARK -> v.findViewById<RadioButton>(R.id.rbThemeDark).isChecked = true
            else -> v.findViewById<RadioButton>(R.id.rbThemeSystem).isChecked = true
        }
        rgTheme.setOnCheckedChangeListener { _, id ->
            val mode = when (id) {
                R.id.rbThemeLight -> ChromePrefs.THEME_LIGHT
                R.id.rbThemeDark -> ChromePrefs.THEME_DARK
                else -> ChromePrefs.THEME_SYSTEM
            }
            dialog.dismiss()
            ChromePrefs.setThemeMode(this, mode)
            recreate()
        }
        dialog.show()
    }

    // ── Find in Page Bar ──────────────────────────────────────────────────────────────────────
    private fun setupFindBar() {
        b.btnFindClose.setOnClickListener {
            val gt = currentGeckoTab()
            if (gt != null) gt.clearFind() else currentWebView()?.clearMatches()
            b.findBar.visibility = View.GONE
        }
        b.btnFindNext.setOnClickListener {
            val gt = currentGeckoTab()
            if (gt != null) {
                gt.findNext(true) { cur, total -> b.tvFindCount.text = "$cur/$total" }
            } else {
                currentWebView()?.findNext(true)
            }
        }
        b.btnFindPrev.setOnClickListener {
            val gt = currentGeckoTab()
            if (gt != null) {
                gt.findNext(false) { cur, total -> b.tvFindCount.text = "$cur/$total" }
            } else {
                currentWebView()?.findNext(false)
            }
        }
        b.etFindQuery.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, bIdx: Int, c: Int) {
                val q = s?.toString().orEmpty()
                val gt = currentGeckoTab()
                if (gt != null) {
                    gt.findAll(q) { cur, total -> b.tvFindCount.text = if (total > 0) "$cur/$total" else "" }
                } else {
                    currentWebView()?.findAllAsync(q)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun openFindBar() {
        b.findBar.visibility = View.VISIBLE
        b.etFindQuery.requestFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(b.etFindQuery, InputMethodManager.SHOW_IMPLICIT)
    }

    // ── Helpers: Steroids Sheet, Voice Agent, Google Lens, Site Info, View Source, Web App ────
    private var isFullscreenActive = false

    private fun toggleFullscreenMode() {
        isFullscreenActive = !isFullscreenActive
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        if (isFullscreenActive) {
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            b.topWebToolbar.visibility = View.GONE
            b.bottomToolbar.visibility = View.GONE
            Toast.makeText(this, "Fullscreen ON — press Back to exit", Toast.LENGTH_SHORT).show()
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            if (activeTab()?.isNewTab == false) b.topWebToolbar.visibility = View.VISIBLE
            b.bottomToolbar.visibility = if (ChromePrefs.isBottomToolbarEnabled(this)) View.VISIBLE else View.GONE
        }
    }

    private fun showInstallAndShortcutSheet() {
        val tab = activeTab() ?: return
        if (tab.isNewTab) {
            Toast.makeText(this, "Open a website first to install or create a shortcut", Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val v = layoutInflater.inflate(R.layout.dialog_install_shortcut, null)
        dialog.setContentView(v)

        val ivInstallFav = v.findViewById<ImageView>(R.id.ivInstallFavicon)
        val ivShortcutFav = v.findViewById<ImageView>(R.id.ivShortcutFavicon)
        val ivCorner = v.findViewById<ImageView>(R.id.ivShortcutCornerBadge)
        FaviconLoader.load(ivInstallFav, tab.url, tab.title)
        FaviconLoader.load(ivShortcutFav, tab.url, tab.title)
        com.frostysys.chrome.util.LogoHelper.applySelectedLogo(this, ivCorner)

        // Card 1: Install as standalone Web App — fetch real manifest/icon, show confirmation, pin WITHOUT stealing focus!
        v.findViewById<View>(R.id.cardInstallWebApp).setOnClickListener {
            dialog.dismiss()
            showInstallWebAppConfirmation(tab.title, tab.url, openInWebApp = true)
        }

        // Card 2: Create shortcut — ask Browser vs Separate Web App Window
        v.findViewById<View>(R.id.cardCreateShortcut).setOnClickListener {
            dialog.dismiss()
            SteroidsExpressiveDialog.showItems(
                context = this,
                title = "How should this shortcut open?",
                badge = "SHORTCUT",
                iconRes = R.drawable.ic_add,
                items = listOf(
                    "Open in Chrome on Steroids" to "Opens inside a normal browser tab",
                    "Separate Web App window" to "Standalone app window respecting your chosen engine"
                ),
                cancelLabel = "Cancel"
            ) { idx ->
                showInstallWebAppConfirmation(tab.title, tab.url, openInWebApp = (idx == 1))
            }
        }
        dialog.show()
    }

    private fun showInstallWebAppConfirmation(pageTitle: String, pageUrl: String, openInWebApp: Boolean) {
        Toast.makeText(this, "Fetching site icon…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val meta = com.frostysys.chrome.util.WebAppRegistry.fetchMetadata(pageUrl, pageTitle)
            if (isFinishing || isDestroyed) return@launch
            val nameInput = SteroidsExpressiveDialog.makePillInput(
                this@MainActivity,
                "App name",
                meta.name
            )
            SteroidsExpressiveDialog.show(
                context = this@MainActivity,
                title = if (openInWebApp) "Install Web App" else "Create shortcut",
                message = if (openInWebApp) {
                    "Adds a standalone app icon to your home screen using your real site icon."
                } else {
                    "Pins a direct shortcut to your home screen."
                },
                badge = if (openInWebApp) "WEB APP" else "SHORTCUT",
                iconRes = R.drawable.ic_globe,
                iconBitmap = meta.iconBitmap,
                metaPrimary = FaviconLoader.displayHost(meta.origin),
                metaSecondary = meta.startUrl,
                customView = nameInput,
                primaryLabel = if (openInWebApp) "Install" else "Add shortcut",
                onPrimary = {
                    val chosenName = nameInput.text?.toString()?.trim()?.ifBlank { meta.name } ?: meta.name
                    pinSiteShortcut(
                        chosenName,
                        meta.startUrl,
                        openInWebApp,
                        meta.origin,
                        meta.iconBitmap,
                        meta.display,
                        meta.themeColor
                    )
                },
                secondaryLabel = "Cancel"
            )
        }
    }

    private fun pinSiteShortcut(
        title: String,
        url: String,
        openInWebApp: Boolean,
        originOverride: String? = null,
        iconBitmap: android.graphics.Bitmap? = null,
        display: String = "standalone",
        themeColor: String = ""
    ) {
        val label = title.ifBlank { FaviconLoader.displayHost(url) }.take(28)
        val origin = originOverride ?: com.frostysys.chrome.util.WebAppRegistry.computeOrigin(url)
        val shortcutId = com.frostysys.chrome.util.WebAppRegistry.shortcutIdFor(origin, url)
        val iconPath = if (openInWebApp && iconBitmap != null) {
            com.frostysys.chrome.util.WebAppRegistry.saveIconToDisk(this, shortcutId, iconBitmap)
        } else ""

        val launchIntent = if (openInWebApp) {
            com.frostysys.chrome.util.WebAppRegistry.buildLaunchIntent(this, url, label)
        } else {
            Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(url)
            }
        }
        val iconCompat = if (iconBitmap != null && !iconBitmap.isRecycled) {
            androidx.core.graphics.drawable.IconCompat.createWithAdaptiveBitmap(
                com.frostysys.chrome.util.WebAppRegistry.createAdaptiveBitmap(iconBitmap, themeColor.ifBlank { null })
            )
        } else {
            androidx.core.graphics.drawable.IconCompat.createWithResource(
                this,
                com.frostysys.chrome.util.LogoHelper.getSelectedLogoRes(this)
            )
        }
        val shortcut = androidx.core.content.pm.ShortcutInfoCompat.Builder(this, shortcutId)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(iconCompat)
            .setIntent(launchIntent)
            .build()

        val supported = androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(this)
        if (!supported) {
            Toast.makeText(this, "Launcher does not support pinned shortcuts", Toast.LENGTH_SHORT).show()
            return
        }

        // Broadcast IntentSender callback saves to persistent WebAppRegistry ONLY after launcher confirms;
        // never auto-launch WebAppActivity here because that steals focus from the system pin dialog!
        val successSender = if (openInWebApp) {
            val callbackIntent = Intent(this, com.frostysys.chrome.util.WebAppPinnedReceiver::class.java).apply {
                action = com.frostysys.chrome.util.WebAppRegistry.ACTION_WEBAPP_PINNED
                putExtra(com.frostysys.chrome.util.WebAppRegistry.EXTRA_APP_ID, shortcutId)
                putExtra(com.frostysys.chrome.util.WebAppRegistry.EXTRA_APP_NAME, label)
                putExtra(com.frostysys.chrome.util.WebAppRegistry.EXTRA_START_URL, url)
                putExtra(com.frostysys.chrome.util.WebAppRegistry.EXTRA_ORIGIN, origin)
                putExtra(com.frostysys.chrome.util.WebAppRegistry.EXTRA_DISPLAY, display)
                putExtra(com.frostysys.chrome.util.WebAppRegistry.EXTRA_THEME_COLOR, themeColor)
                putExtra(com.frostysys.chrome.util.WebAppRegistry.EXTRA_ICON_PATH, iconPath)
            }
            val piFlags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) android.app.PendingIntent.FLAG_MUTABLE else 0)
            android.app.PendingIntent.getBroadcast(
                this,
                shortcutId.hashCode(),
                callbackIntent,
                piFlags
            ).intentSender
        } else null

        androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(this, shortcut, successSender)
        if (openInWebApp) {
            Snackbar.make(b.rootContainer, "Confirm home screen prompt to install $label", Snackbar.LENGTH_LONG)
                .setAction("Open App") { startActivity(launchIntent) }
                .show()
        } else {
            Toast.makeText(this, "Confirm home screen prompt to add $label", Toast.LENGTH_SHORT).show()
        }
    }

    fun getActiveWebViewForAgent(): WebView? = currentWebView()

    fun extractPageTextForAgent(cb: (String) -> Unit) {
        val gt = currentGeckoTab()
        if (gt != null) {
            com.frostysys.chrome.ai.BrowserAgentHelper.extractPageTextGecko(this, cb)
            return
        }
        val wv = currentWebView()
        if (wv == null) {
            cb("")
            return
        }
        val js = "(function(){try{var t=(document.body&&document.body.innerText)||'';return t.replace(/\\s+/g,' ').slice(0,5500);}catch(e){return '';}})();"
        runCatching {
            wv.evaluateJavascript(js) { raw ->
                val text = runCatching {
                    if (raw == null || raw == "null") ""
                    else org.json.JSONTokener(raw).nextValue()?.toString().orEmpty()
                }.getOrDefault("")
                cb(text)
            }
        }.onFailure { cb("") }
    }

    fun extractInteractiveElementsForAgent(cb: (String) -> Unit) {
        val gt = currentGeckoTab()
        if (gt != null) {
            com.frostysys.chrome.ai.BrowserAgentHelper.extractInteractiveElementsGecko(this, cb)
            return
        }
        com.frostysys.chrome.ai.BrowserAgentHelper.extractInteractiveElements(currentWebView(), cb)
    }

    private fun showAskSteroidsSheet() {
        SteroidsSheetDialog(
            hostActivity = this,
            currentTab = activeTab(),
            activeWebView = currentWebView(),
            onExecuteAgentAction = { action, value, extra -> executeAgentAction(action, value, extra) },
            onOpenVoiceAgent = { launchVoiceAgent() }
        ).show()
    }

    private fun launchVoiceAgent() {
        if (::cometVoiceController.isInitialized && cometVoiceController.isOpen) {
            cometVoiceController.close()
            return
        }
        ensureRuntimePermission(Manifest.permission.RECORD_AUDIO) { granted ->
            if (!granted) {
                Toast.makeText(this, "Microphone permission is required for the Voice Agent", Toast.LENGTH_SHORT).show()
                return@ensureRuntimePermission
            }
            if (::cometVoiceController.isInitialized) {
                cometVoiceController.open()
            } else {
                VoiceAgentDialog(this) { action, value, extra ->
                    executeAgentAction(action, value, extra)
                }.show()
            }
        }
    }

    /** Opens an extension store cleanly in a fresh desktop-mode tab so previous tab history never overrides it. */
    private fun openStoreInNewTab(storeUrl: String) {
        val url = storeUrl.trim()
        if (url.isBlank()) return
        runCatching { closeTabSwitcher() }
        runCatching { closeOmnibox() }
        activePopup?.dismiss()
        if (::cometVoiceController.isInitialized && cometVoiceController.isOpen) cometVoiceController.close()

        val tab = createNewTab(url = url, incognito = false)
        tab.desktopMode = true
        tab.url = url
        tab.title = when {
            url.contains("chromewebstore", true) -> "Chrome Web Store"
            url.contains("addons.mozilla.org", true) -> "Chrome on Steroids Add-ons"
            url.contains("microsoftedge.microsoft.com", true) -> "Edge Add-ons"
            url.contains("addons.opera.com", true) -> "Opera Add-ons"
            else -> FaviconLoader.displayHost(url)
        }
        if (useGeckoEngine()) {
            val gt = getOrCreateGeckoTab(tab)
            if (gt != null) {
                gt.setDesktopMode(true)
                gt.loadUrl(url)
                saveTabsScoped()
                renderActiveTab()
                updateTabCounts()
                return
            }
        }
        val wv = getOrCreateWebView(tab)
        applyWebViewPrefs(wv, tab, url)
        wv.stopLoading()
        wv.loadUrl(url)
        saveTabsScoped()
        renderActiveTab()
        updateTabCounts()
    }

    fun executeAgentAction(action: String, value: String, extra: String = "") {
        val gt = currentGeckoTab()
        when (action) {
            "click_element" -> {
                if (gt != null) {
                    com.frostysys.chrome.ai.BrowserAgentHelper.clickElementGecko(this, value) { ok, label ->
                        if (!ok) {
                            Toast.makeText(this, "Couldn't find \"$value\" on this page", Toast.LENGTH_SHORT).show()
                        } else if (label.isNotBlank()) {
                            Toast.makeText(this, "Tapped: $label", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    com.frostysys.chrome.ai.BrowserAgentHelper.clickElement(currentWebView(), value) { ok, label ->
                        if (!ok) {
                            Toast.makeText(this, "Couldn't find \"$value\" on this page", Toast.LENGTH_SHORT).show()
                        } else if (label.isNotBlank()) {
                            Toast.makeText(this, "Tapped: $label", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            "type_text" -> {
                if (gt != null) {
                    com.frostysys.chrome.ai.BrowserAgentHelper.typeIntoElementGecko(
                        this,
                        value,
                        extra.ifBlank { value },
                        submit = true
                    )
                } else {
                    com.frostysys.chrome.ai.BrowserAgentHelper.typeIntoElement(
                        currentWebView(),
                        value,
                        extra.ifBlank { value },
                        submit = true
                    )
                }
            }
            "open_url" -> if (value.isNotBlank()) loadInActiveTab(value)
            "search" -> if (value.isNotBlank()) loadInActiveTab(buildSearchUrl(value))
            "go_back" -> if (gt != null) { if (gt.canGoBack) gt.goBack() } else currentWebView()?.takeIf { it.canGoBack() }?.goBack()
            "go_forward" -> if (gt != null) { if (gt.canGoForward) gt.goForward() } else currentWebView()?.takeIf { it.canGoForward() }?.goForward()
            "reload" -> if (gt != null) gt.reload() else currentWebView()?.reload()
            "new_tab" -> createNewTab(BrowserTab.NEW_TAB_URL, false)
            "new_incognito_tab" -> createNewTab(BrowserTab.INCOGNITO_URL, true)
            "close_tab" -> activeTab()?.let { closeTab(it) }
            "scroll_down" -> if (gt != null) com.frostysys.chrome.ai.BrowserAgentHelper.scrollGecko(this, down = true) else currentWebView()?.pageDown(false)
            "scroll_up" -> if (gt != null) com.frostysys.chrome.ai.BrowserAgentHelper.scrollGecko(this, down = false) else currentWebView()?.pageUp(false)
            "fullscreen" -> toggleFullscreenMode()
            "view_source" -> openViewSourceForCurrentTab()
            "open_history" -> openUrlLauncher.launch(Intent(this, HistoryActivity::class.java))
            "open_bookmarks" -> openUrlLauncher.launch(Intent(this, BookmarksActivity::class.java))
            "open_downloads" -> openUrlLauncher.launch(Intent(this, DownloadsActivity::class.java))
            "open_settings" -> UiAnimUtil.startSlideActivity(this, Intent(this, SettingsActivity::class.java))
            "summarize_page" -> showAskSteroidsSheet()
        }
    }

    // ── Guided Interactive Recorder (.str Triggers & .stra Steroids AI API) ───────────────────────
    private fun setupRecorderBar() {
        b.btnRecordCancel.setOnClickListener { exitRecordingMode("Recording cancelled") }
        b.btnRecordSkip.setOnClickListener { onRecordSkip() }
        b.btnRecordAddMore.setOnClickListener { onRecordAddMoreModel() }
        b.btnRecordTick.setOnClickListener { onRecordTick() }
    }

    private fun runSavedTriggerById(id: String) {
        val trig = TriggerStore.loadTriggers(this).firstOrNull { it.id == id } ?: run {
            Toast.makeText(this, "Trigger not found", Toast.LENGTH_SHORT).show()
            return
        }
        if (trig.startUrl.isNotBlank()) {
            loadInActiveTab(trig.startUrl)
        }
        Toast.makeText(this, "Running trigger: ${trig.name}", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            delay(if (trig.startUrl.isNotBlank()) 2_200L else 300L)
            val gt = currentGeckoTab()
            if (gt != null) {
                val arr = org.json.JSONArray()
                trig.steps.forEach { st ->
                    arr.put(org.json.JSONObject().put("type", st.type).put("selector", st.selector).put("value", st.value))
                }
                com.frostysys.chrome.engine.BrowserEngineManager.sendGeckoAgentCommand(
                    this@MainActivity,
                    org.json.JSONObject().put("cmd", "automation_replay").put("steps", arr)
                ) { ok, res, _ ->
                    val label = if (ok) "Trigger finished ($res/${trig.steps.size} steps)" else "Trigger replay unavailable"
                    Toast.makeText(this@MainActivity, label, Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            val wv = currentWebView() ?: return@launch
            val done = WebAutomationEngine.replaySteps(wv, trig.steps)
            Toast.makeText(this@MainActivity, "Trigger finished ($done/${trig.steps.size} steps)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startTriggerRecording(url: String) {
        recordedTriggerSteps.clear()
        recordedTriggerStartUrl = url
        recordMode = RecordMode.TRIGGER_NAV
        loadInActiveTab(url)
        updateRecorderBarUi()
    }

    private fun startAiApiRecording(name: String, url: String) {
        aiRecName = name
        aiRecUrl = url
        aiRecInputSel = ""
        aiRecSendSel = ""
        aiRecStopSel = ""
        aiRecCopySel = ""
        aiRecNewChatSteps.clear()
        aiRecModels.clear()
        pendingModelDropdownSel = ""
        lastPickedSelector = ""
        lastPickedLabel = ""
        recordMode = RecordMode.AI_NAV
        loadInActiveTab(url)
        updateRecorderBarUi()
    }

    private fun updateRecorderBarUi() {
        val active = recordMode != RecordMode.NONE
        b.recordingPromptBar.visibility = if (active) View.VISIBLE else View.GONE
        b.bottomToolbar.visibility = if (!active && ChromePrefs.isBottomToolbarEnabled(this)) View.VISIBLE else View.GONE
        b.btnRecordAddMore.visibility = if (recordMode == RecordMode.AI_MODEL_DROPDOWN || recordMode == RecordMode.AI_MODEL_OPTION) View.VISIBLE else View.GONE
        b.btnRecordSkip.visibility = if (recordMode in listOf(RecordMode.AI_STOP, RecordMode.AI_COPY, RecordMode.AI_NEW_CHAT, RecordMode.AI_MODEL_DROPDOWN)) View.VISIBLE else View.GONE

        when (recordMode) {
            RecordMode.NONE -> Unit
            RecordMode.TRIGGER_NAV -> {
                b.tvRecordStepBadge.text = "CLICK & SHOW · STEP 1/2"
                b.tvRecordPromptText.text = "Navigate to the exact page, then tap ✓"
            }
            RecordMode.TRIGGER_STEPS -> {
                b.tvRecordStepBadge.text = "CLICK & SHOW · ${recordedTriggerSteps.size} STEP(S)"
                b.tvRecordPromptText.text = "Click buttons on the website to record, then tap ✓ to save"
            }
            RecordMode.AI_NAV -> {
                b.tvRecordStepBadge.text = "AI API SETUP · 1/7"
                b.tvRecordPromptText.text = "Log in to your AI site, then tap ✓"
            }
            RecordMode.AI_INPUT -> {
                b.tvRecordStepBadge.text = "AI API SETUP · 2/7"
                b.tvRecordPromptText.text = if (lastPickedSelector.isBlank()) "Click the text box where prompts are typed" else "Selected: ${lastPickedLabel.ifBlank { lastPickedSelector }} — tap ✓ to test"
            }
            RecordMode.AI_SEND -> {
                b.tvRecordStepBadge.text = "AI API SETUP · 3/7"
                b.tvRecordPromptText.text = if (lastPickedSelector.isBlank()) "Click the Send / Enter button" else "Send: ${lastPickedLabel.ifBlank { lastPickedSelector }} — tap ✓"
            }
            RecordMode.AI_STOP -> {
                b.tvRecordStepBadge.text = "AI API SETUP · 4/7"
                b.tvRecordPromptText.text = if (lastPickedSelector.isBlank()) "Click the Stop button (or Skip)" else "Stop: ${lastPickedLabel.ifBlank { lastPickedSelector }} — tap ✓"
            }
            RecordMode.AI_COPY -> {
                b.tvRecordStepBadge.text = "AI API SETUP · 5/7"
                b.tvRecordPromptText.text = if (lastPickedSelector.isBlank()) "Click the Copy button on an AI reply (or Skip)" else "Copy: ${lastPickedLabel.ifBlank { lastPickedSelector }} — tap ✓"
            }
            RecordMode.AI_NEW_CHAT -> {
                b.tvRecordStepBadge.text = "AI API SETUP · 6/7 (${aiRecNewChatSteps.size} steps)"
                b.tvRecordPromptText.text = "Click Menu → New Chat if wanted, then ✓ (or Skip)"
            }
            RecordMode.AI_MODEL_DROPDOWN -> {
                b.tvRecordStepBadge.text = "AI API MODELS · ${aiRecModels.size} SAVED"
                b.tvRecordPromptText.text = if (lastPickedSelector.isBlank()) "Click model dropdown (or Skip / ✓ to finish)" else "Dropdown picked — now click the model or tap ✓"
            }
            RecordMode.AI_MODEL_OPTION -> {
                b.tvRecordStepBadge.text = "AI API MODELS · ${aiRecModels.size} SAVED"
                b.tvRecordPromptText.text = if (lastPickedSelector.isBlank()) "Now click a model option inside the menu" else "Model: ${lastPickedLabel.ifBlank { lastPickedSelector }} — tap ✓ to name it"
            }
        }
    }

    private fun handleRecordedElement(selector: String, label: String, isInput: Boolean) {
        if (recordMode == RecordMode.NONE) return
        when (recordMode) {
            RecordMode.TRIGGER_STEPS -> {
                recordedTriggerSteps.add(TriggerStep(type = "click", selector = selector, label = label.ifBlank { selector }))
                Toast.makeText(this, "Recorded step ${recordedTriggerSteps.size}: ${label.ifBlank { selector }}", Toast.LENGTH_SHORT).show()
                updateRecorderBarUi()
            }
            RecordMode.AI_NEW_CHAT -> {
                aiRecNewChatSteps.add(TriggerStep(type = "click", selector = selector, label = label.ifBlank { selector }))
                Toast.makeText(this, "New-chat step ${aiRecNewChatSteps.size}: ${label.ifBlank { selector }}", Toast.LENGTH_SHORT).show()
                updateRecorderBarUi()
            }
            RecordMode.AI_INPUT, RecordMode.AI_SEND, RecordMode.AI_STOP, RecordMode.AI_COPY, RecordMode.AI_MODEL_DROPDOWN, RecordMode.AI_MODEL_OPTION -> {
                lastPickedSelector = selector
                lastPickedLabel = label.ifBlank { if (isInput) "Text box" else "Button" }
                Toast.makeText(this, "Selected: $lastPickedLabel", Toast.LENGTH_SHORT).show()
                updateRecorderBarUi()
            }
            else -> Unit
        }
    }

    private fun onRecordSkip() {
        lastPickedSelector = ""
        lastPickedLabel = ""
        when (recordMode) {
            RecordMode.AI_STOP -> recordMode = RecordMode.AI_COPY
            RecordMode.AI_COPY -> recordMode = RecordMode.AI_NEW_CHAT
            RecordMode.AI_NEW_CHAT -> recordMode = RecordMode.AI_MODEL_DROPDOWN
            RecordMode.AI_MODEL_DROPDOWN, RecordMode.AI_MODEL_OPTION -> {
                promptFinishSaveAiApi()
                return
            }
            else -> Unit
        }
        updateRecorderBarUi()
    }

    private fun onRecordAddMoreModel() {
        lastPickedSelector = ""
        lastPickedLabel = ""
        pendingModelDropdownSel = ""
        recordMode = RecordMode.AI_MODEL_DROPDOWN
        updateRecorderBarUi()
    }

    private fun onRecordTick() {
        val wv = currentWebView()
        val gt = currentGeckoTab()
        when (recordMode) {
            RecordMode.TRIGGER_NAV -> {
                recordedTriggerStartUrl = activeTab()?.url ?: recordedTriggerStartUrl
                recordMode = RecordMode.TRIGGER_STEPS
                if (gt != null) {
                    com.frostysys.chrome.engine.BrowserEngineManager.sendGeckoAgentCommand(
                        this,
                        org.json.JSONObject().put("cmd", "automation_record_start")
                    ) { _, _, _ -> }
                } else {
                    wv?.evaluateJavascript(WebAutomationEngine.buildRecorderScript(), null)
                }
                updateRecorderBarUi()
            }
            RecordMode.TRIGGER_STEPS -> {
                promptSaveRecordedTrigger()
            }
            RecordMode.AI_NAV -> {
                aiRecUrl = activeTab()?.url ?: aiRecUrl
                recordMode = RecordMode.AI_INPUT
                lastPickedSelector = ""
                if (gt != null) {
                    com.frostysys.chrome.engine.BrowserEngineManager.sendGeckoAgentCommand(
                        this,
                        org.json.JSONObject().put("cmd", "automation_record_start")
                    ) { _, _, _ -> }
                } else {
                    wv?.evaluateJavascript(WebAutomationEngine.buildRecorderScript(), null)
                }
                updateRecorderBarUi()
            }
            RecordMode.AI_INPUT -> {
                if (lastPickedSelector.isBlank() || wv == null) {
                    Toast.makeText(this, "Tap the prompt text box first", Toast.LENGTH_SHORT).show()
                    return
                }
                val sel = lastPickedSelector
                lifecycleScope.launch {
                    val ok = WebAutomationEngine.typeIntoSelector(wv, sel, "example")
                    if (ok) {
                        aiRecInputSel = sel
                        lastPickedSelector = ""
                        lastPickedLabel = ""
                        recordMode = RecordMode.AI_SEND
                        Toast.makeText(this@MainActivity, "Test typed \"example\" ✓ Now click Send!", Toast.LENGTH_SHORT).show()
                        updateRecorderBarUi()
                    } else {
                        Toast.makeText(this@MainActivity, "Could not type into that box — please pick again", Toast.LENGTH_LONG).show()
                    }
                }
            }
            RecordMode.AI_SEND -> {
                if (lastPickedSelector.isBlank()) {
                    Toast.makeText(this, "Tap the Send button first", Toast.LENGTH_SHORT).show()
                    return
                }
                aiRecSendSel = lastPickedSelector
                lastPickedSelector = ""
                lastPickedLabel = ""
                recordMode = RecordMode.AI_STOP
                updateRecorderBarUi()
            }
            RecordMode.AI_STOP -> {
                aiRecStopSel = lastPickedSelector
                lastPickedSelector = ""
                lastPickedLabel = ""
                recordMode = RecordMode.AI_COPY
                updateRecorderBarUi()
            }
            RecordMode.AI_COPY -> {
                aiRecCopySel = lastPickedSelector
                lastPickedSelector = ""
                lastPickedLabel = ""
                recordMode = RecordMode.AI_NEW_CHAT
                updateRecorderBarUi()
            }
            RecordMode.AI_NEW_CHAT -> {
                lastPickedSelector = ""
                lastPickedLabel = ""
                recordMode = RecordMode.AI_MODEL_DROPDOWN
                updateRecorderBarUi()
            }
            RecordMode.AI_MODEL_DROPDOWN -> {
                if (lastPickedSelector.isBlank()) {
                    promptFinishSaveAiApi()
                } else {
                    pendingModelDropdownSel = lastPickedSelector
                    lastPickedSelector = ""
                    lastPickedLabel = ""
                    recordMode = RecordMode.AI_MODEL_OPTION
                    updateRecorderBarUi()
                }
            }
            RecordMode.AI_MODEL_OPTION -> {
                if (lastPickedSelector.isBlank()) {
                    promptFinishSaveAiApi()
                } else {
                    val optSel = lastPickedSelector
                    val optLbl = lastPickedLabel
                    val ddSel = pendingModelDropdownSel
                    SteroidsExpressiveDialog.showInput(
                        context = this,
                        title = "Name this model",
                        badge = "AI API",
                        iconRes = R.drawable.ic_edit,
                        hint = "OpenAI API model name (e.g. gpt-web-fast)",
                        initialValue = LocalOpenAiServer.slug(optLbl),
                        positiveLabel = "Save model",
                        negativeLabel = "Cancel"
                    ) { raw ->
                        if (raw == null) return@showInput
                        val apiName = raw.trim().ifBlank { LocalOpenAiServer.slug(optLbl) }
                        aiRecModels.add(AiModelBinding(apiName, ddSel, optSel, optLbl))
                        lastPickedSelector = ""
                        lastPickedLabel = ""
                        pendingModelDropdownSel = ""
                        recordMode = RecordMode.AI_MODEL_DROPDOWN
                        Toast.makeText(this, "Added model \"$apiName\" — tap + for another or ✓ to finish", Toast.LENGTH_LONG).show()
                        updateRecorderBarUi()
                    }
                }
            }
            RecordMode.NONE -> Unit
        }
    }

    private fun promptSaveRecordedTrigger() {
        SteroidsExpressiveDialog.showInput(
            context = this,
            title = "Save Trigger (${recordedTriggerSteps.size} steps)",
            badge = "TRIGGER",
            iconRes = R.drawable.ic_check_circle,
            hint = "Trigger name",
            initialValue = FaviconLoader.displayHost(recordedTriggerStartUrl).ifBlank { "Recorded trigger" },
            positiveLabel = "Save",
            negativeLabel = "Keep recording"
        ) { raw ->
            if (raw == null) return@showInput
            val trig = BrowserTrigger(
                name = raw.trim().ifBlank { "Recorded trigger" },
                mode = BrowserTrigger.MODE_MANUAL,
                urlPattern = recordedTriggerStartUrl,
                startUrl = recordedTriggerStartUrl,
                steps = recordedTriggerSteps.toList()
            )
            TriggerStore.upsertTrigger(this, trig)
            exitRecordingMode("Saved trigger: ${trig.name}")
            UiAnimUtil.startSlideActivity(this, Intent(this, TriggersActivity::class.java))
        }
    }

    private fun promptFinishSaveAiApi() {
        val cfg = WebAiApiConfig(
            name = aiRecName.ifBlank { FaviconLoader.displayHost(aiRecUrl).ifBlank { "Web AI API" } },
            siteUrl = aiRecUrl,
            enabled = true,
            runInBackground = true,
            openNewChatEachRequest = aiRecNewChatSteps.isNotEmpty(),
            inputSelector = aiRecInputSel,
            sendSelector = aiRecSendSel,
            stopSelector = aiRecStopSel,
            copySelector = aiRecCopySel,
            newChatSteps = aiRecNewChatSteps.toList(),
            models = aiRecModels.toList()
        )
        TriggerStore.upsertAiApi(this, cfg)
        exitRecordingMode("Saved AI API: ${cfg.name}")
        UiAnimUtil.startSlideActivity(
            this,
            Intent(this, TriggersActivity::class.java).putExtra(TriggersActivity.EXTRA_INITIAL_TAB, TriggersActivity.TAB_AI_APIS)
        )
    }

    private fun exitRecordingMode(toastMsg: String) {
        recordMode = RecordMode.NONE
        if (currentGeckoTab() != null) {
            com.frostysys.chrome.engine.BrowserEngineManager.sendGeckoAgentCommand(
                this,
                org.json.JSONObject().put("cmd", "automation_record_stop")
            ) { _, _, _ -> }
        } else {
            WebAutomationEngine.disableRecorder(currentWebView())
        }
        updateRecorderBarUi()
        Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show()
    }

    private fun launchGoogleLens() {
        val candidates = listOf(
            packageManager.getLaunchIntentForPackage("com.google.ar.lens"),
            Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://lens.google.com/")).setPackage("com.google.android.googlequicksearchbox")
        )
        for (intent in candidates) {
            if (intent != null) {
                val ok = runCatching {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                    true
                }.getOrDefault(false)
                if (ok) return
            }
        }
        Toast.makeText(this, "Google Lens app not found — opening web version", Toast.LENGTH_SHORT).show()
        loadInActiveTab("https://lens.google.com")
    }

    private fun openViewSourceForCurrentTab() {
        val tab = activeTab() ?: return
        if (tab.isNewTab) {
            Toast.makeText(this, "Open a webpage first to view its source", Toast.LENGTH_SHORT).show()
            return
        }
        val launchWithHtml: (String) -> Unit = { html ->
            val cacheFile = File(cacheDir, "view_source_temp.html")
            runCatching { cacheFile.writeText(html, Charsets.UTF_8) }
            val intent = Intent(this, ViewSourceActivity::class.java)
                .putExtra(ViewSourceActivity.EXTRA_URL, tab.url)
                .putExtra(ViewSourceActivity.EXTRA_HTML_FILE, cacheFile.absolutePath)
            UiAnimUtil.startSlideActivity(this, intent)
        }
        if (currentGeckoTab() != null) {
            com.frostysys.chrome.engine.BrowserEngineManager.sendGeckoAgentCommand(
                this,
                org.json.JSONObject().put("cmd", "get_outer_html")
            ) { ok, html, _ ->
                if (ok && html.isNotBlank()) {
                    launchWithHtml(html)
                } else {
                    Toast.makeText(this, "Could not read page source in GeckoView", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        val wv = currentWebView()
        if (wv == null) {
            Toast.makeText(this, "Open a webpage first to view its source", Toast.LENGTH_SHORT).show()
            return
        }
        wv.evaluateJavascript("document.documentElement ? document.documentElement.outerHTML : ''") { raw ->
            val decoded = runCatching {
                if (raw.isNullOrBlank() || raw == "null") "" else JSONTokener(raw).nextValue()?.toString().orEmpty()
            }.getOrDefault("")
            launchWithHtml(decoded)
        }
    }

    private fun showSiteInfoSheet() {
        val tab = activeTab() ?: return
        if (tab.isNewTab) return
        val wv = currentWebView()
        val gt = currentGeckoTab()
        val geckoSec = gt?.securitySummary
        val host = geckoSec?.host?.ifBlank { FaviconLoader.displayHost(tab.url) } ?: FaviconLoader.displayHost(tab.url)
        val secure = geckoSec?.isSecure ?: FaviconLoader.isSecureUrl(tab.url)
        val origin = runCatching {
            val u = Uri.parse(tab.url)
            "${u.scheme}://${u.host}"
        }.getOrDefault(tab.url)

        val dialog = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val v = layoutInflater.inflate(R.layout.dialog_site_info, null)
        dialog.setContentView(v)

        val ivBadge = v.findViewById<ImageView>(R.id.ivSiteInfoBadge)
        val tvHost = v.findViewById<TextView>(R.id.tvSiteInfoHost)
        val tvSec = v.findViewById<TextView>(R.id.tvSiteInfoSecurity)
        val tvCert = v.findViewById<TextView>(R.id.tvSiteCertDetails)

        tvHost.text = host
        if (secure) {
            ivBadge.setImageResource(R.drawable.ic_lock)
            val green = ContextCompat.getColor(this, R.color.chrome_green)
            ivBadge.imageTintList = ColorStateList.valueOf(green)
            tvSec.text = "Connection is secure (HTTPS)"
            tvSec.setTextColor(green)
        } else {
            ivBadge.setImageResource(R.drawable.ic_info)
            val red = ContextCompat.getColor(this, R.color.chrome_red)
            ivBadge.imageTintList = ColorStateList.valueOf(red)
            tvSec.text = "Not secure (HTTP)"
            tvSec.setTextColor(red)
        }

        val cert = wv?.certificate
        val df = SimpleDateFormat("MMM dd, yyyy", Locale.US)
        tvCert.text = if (geckoSec != null && wv == null) {
            val modeLine = "Security: ${geckoSec.securityMode}"
            val issuedTo = geckoSec.subject.takeIf { it.isNotBlank() }?.let { "\nIssued to: $it" }.orEmpty()
            val issuedBy = geckoSec.issuer.takeIf { it.isNotBlank() }?.let { "\nIssued by: $it" }.orEmpty()
            modeLine + issuedTo + issuedBy
        } else if (cert != null) {
            "Issued to: ${cert.issuedTo.cName.ifBlank { host }}\n" +
                "Issued by: ${cert.issuedBy.oName.ifBlank { cert.issuedBy.cName }}\n" +
                "Valid: ${df.format(cert.validNotBeforeDate)} – ${df.format(cert.validNotAfterDate)}"
        } else if (secure) {
            "TLS connection active · certificate info pending page load."
        } else {
            "No TLS certificate (unencrypted connection)."
        }

        val rowWebView = v.findViewById<View>(R.id.rowSiteUseWebView)
        val swWebView = v.findViewById<MaterialSwitch>(R.id.swSiteUseWebView)
        val tvEngineSub = v.findViewById<TextView>(R.id.tvSiteEngineSubtitle)
        if (useGeckoEngine() && !isDinoUrl(tab.url)) {
            rowWebView.visibility = View.VISIBLE
            val isForcedWv = ChromePrefs.isSiteForcedWebView(this, tab.url)
            swWebView.isChecked = isForcedWv
            tvEngineSub.text = if (isForcedWv) {
                "Currently using Android WebView for this site"
            } else {
                "Currently using GeckoView for this site"
            }
            swWebView.setOnCheckedChangeListener { _, checked ->
                dialog.dismiss()
                switchTabEngineAndReload(tab, checked)
            }
        } else {
            rowWebView.visibility = View.GONE
        }

        val swCam = v.findViewById<MaterialSwitch>(R.id.swSiteCamera)
        val swMic = v.findViewById<MaterialSwitch>(R.id.swSiteMic)
        val swLoc = v.findViewById<MaterialSwitch>(R.id.swSiteLocation)

        fun bindPermissionSwitch(sw: MaterialSwitch, permKey: String, legacyKey: String? = null) {
            val saved = ChromePrefs.getSitePermission(this, origin, permKey)
                ?: legacyKey?.let { ChromePrefs.getSitePermission(this, origin, it) }
            sw.isChecked = saved == true
            sw.setOnCheckedChangeListener { _, isChecked ->
                if (!isChecked) {
                    ChromePrefs.setSitePermission(this, origin, permKey, false)
                    return@setOnCheckedChangeListener
                }
                val missing = com.frostysys.chrome.util.SitePermissionCatalog.missingAndroidPermissions(this, permKey)
                if (missing.isEmpty()) {
                    ChromePrefs.setSitePermission(this, origin, permKey, true)
                } else {
                    ensureRuntimePermissions(missing) { granted ->
                        if (granted) {
                            ChromePrefs.setSitePermission(this, origin, permKey, true)
                        } else {
                            sw.isChecked = false
                            ChromePrefs.setSitePermission(this, origin, permKey, false)
                            Toast.makeText(this, "Android permission required to enable $permKey", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        bindPermissionSwitch(swCam, "camera")
        bindPermissionSwitch(swMic, "microphone", legacyKey = "mic")
        bindPermissionSwitch(swLoc, "location")

        val btnMore = v.findViewById<View>(R.id.btnMoreSitePerms)
        val ivChevron = v.findViewById<ImageView>(R.id.ivMoreSitePermsChevron)
        val moreContainer = v.findViewById<LinearLayout>(R.id.containerMoreSitePerms)
        val secondarySwitches = mutableListOf<MaterialSwitch>()
        var morePopulated = false

        btnMore.setOnClickListener {
            val expanding = moreContainer.visibility != View.VISIBLE
            if (expanding && !morePopulated) {
                morePopulated = true
                val textPrimary = ContextCompat.getColor(this, R.color.chrome_text_primary)
                val iconTint = ContextCompat.getColor(this, R.color.chrome_icon_tint)
                com.frostysys.chrome.util.SitePermissionCatalog.SECONDARY_PERMISSIONS.forEach { entry ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        minimumHeight = UiAnimUtil.dp(this@MainActivity, 48)
                    }
                    val icon = ImageView(this).apply {
                        setImageResource(entry.iconRes)
                        imageTintList = ColorStateList.valueOf(iconTint)
                        layoutParams = LinearLayout.LayoutParams(
                            UiAnimUtil.dp(this@MainActivity, 20),
                            UiAnimUtil.dp(this@MainActivity, 20)
                        ).apply { marginEnd = UiAnimUtil.dp(this@MainActivity, 12) }
                    }
                    val label = TextView(this).apply {
                        text = entry.title
                        textSize = 14f
                        setTextColor(textPrimary)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    val sw = MaterialSwitch(this)
                    bindPermissionSwitch(sw, entry.key)
                    secondarySwitches.add(sw)
                    row.addView(icon)
                    row.addView(label)
                    row.addView(sw)
                    moreContainer.addView(row)
                }
            }
            moreContainer.visibility = if (expanding) View.VISIBLE else View.GONE
            ivChevron.animate().rotation(if (expanding) 90f else 0f).setDuration(150L).start()
        }

        v.findViewById<View>(R.id.btnResetSitePerms).setOnClickListener {
            ChromePrefs.clearSitePermissions(this, origin)
            swCam.isChecked = false
            swMic.isChecked = false
            swLoc.isChecked = false
            secondarySwitches.forEach { it.isChecked = false }
            Toast.makeText(this, "Site permissions reset for $host", Toast.LENGTH_SHORT).show()
        }

        // About This Site: opens in a separate overlay dialog WITHOUT closing or navigating away from active tab!
        v.findViewById<View>(R.id.btnAboutThisSite).setOnClickListener {
            dialog.dismiss()
            showAboutThisSiteOverlay(host)
        }
        dialog.show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showAboutThisSiteOverlay(host: String) {
        val searchUrl = buildSearchUrl("about $host")
        val overlayDialog = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.chrome_bg))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiAnimUtil.dp(this, 16), UiAnimUtil.dp(this, 10), UiAnimUtil.dp(this, 8), UiAnimUtil.dp(this, 10))
        }
        header.addView(TextView(this).apply {
            text = "About $host"
            textSize = 16f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.chrome_text_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val btnClose = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            background = null
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@MainActivity, R.color.chrome_icon_tint))
            contentDescription = getString(R.string.cd_close)
            setOnClickListener { overlayDialog.dismiss() }
        }
        header.addView(btnClose, LinearLayout.LayoutParams(UiAnimUtil.dp(this, 48), UiAnimUtil.dp(this, 48)))

        val miniWebView = WebView(this).apply {
            val isIncog = activeTab()?.isIncognito == true
            com.frostysys.chrome.util.HardenedWebViewFactory.configure(
                webView = this,
                ctx = this@MainActivity,
                isIncognito = isIncog,
                allowJs = true,
                allowDomStorage = !isIncog,
                allowThirdPartyCookies = !isIncog && ChromePrefs.isThirdPartyCookiesEnabled(this@MainActivity)
            )
            webViewClient = object : WebViewClient() {
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: android.webkit.SslErrorHandler?,
                    error: android.net.http.SslError?
                ) {
                    handler?.cancel()
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val s = uri.scheme?.lowercase().orEmpty()
                    if (s == "http" || s == "https") return false
                    return com.frostysys.chrome.util.HardenedWebViewFactory.handleExternalScheme(this@MainActivity, uri)
                }
            }
            loadUrl(searchUrl)
        }
        container.addView(header)
        container.addView(miniWebView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (resources.displayMetrics.heightPixels * 0.65f).toInt()
        ))
        overlayDialog.setContentView(container)
        overlayDialog.setOnDismissListener { miniWebView.destroy() }
        overlayDialog.show()
    }

    private fun launchVoiceSearch(cb: ((String) -> Unit)?) {
        pendingVoiceCallback = cb
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Chrome on Steroids")
        }
        runCatching { voiceLauncher.launch(intent) }.onFailure {
            pendingVoiceCallback = null
            Toast.makeText(this, "Voice search unavailable on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareCurrentPage() {
        val t = activeTab() ?: return
        if (!t.isNewTab) shareUrl(t.title, t.url)
    }

    private fun shareUrl(title: String, url: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(Intent.createChooser(send, "Share"))
    }

    private fun translateCurrentPage() {
        val t = activeTab() ?: return
        if (!t.isNewTab) {
            val wrapped = "https://translate.google.com/translate?sl=auto&tl=en&u=${URLEncoder.encode(t.url, "UTF-8")}"
            loadInActiveTab(wrapped)
        }
    }

    private fun isDinoUrl(raw: String): Boolean {
        val low = raw.trim().lowercase(Locale.US)
        return low == "steroids://dino" || low == "chrome://dino" ||
            low.startsWith("steroids://dino/") || low.startsWith("chrome://dino/")
    }

    private fun isNightModeActive(): Boolean {
        return when (ChromePrefs.getThemeMode(this)) {
            ChromePrefs.THEME_DARK -> true
            ChromePrefs.THEME_LIGHT -> false
            else -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun buildGeckoDinoAssetUrl(): String {
        val isNight = isNightModeActive()
        val theme = if (isNight) "dark" else "light"
        return "resource://android/assets/dino/dino.html?theme=$theme&night=${if (isNight) "1" else "0"}"
    }

    private fun buildDinoAssetUrl(offline: Boolean, failedUrl: String, errName: String): String {
        val isNight = isNightModeActive()
        val theme = if (isNight) "dark" else "light"
        val hi = ChromePrefs.getDinoHighScore(this)
        val encUrl = URLEncoder.encode(failedUrl, "UTF-8")
        val encErr = URLEncoder.encode(errName.ifBlank { "ERR_INTERNET_DISCONNECTED" }, "UTF-8")
        return "file:///android_asset/dino/dino.html?offline=${if (offline) "1" else "0"}&url=$encUrl&err=$encErr&theme=$theme&night=${if (isNight) "1" else "0"}&hi=$hi"
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
    }

    private fun openInDocumentViewer(url: String, mime: String = "") {
        val intent = Intent(this, DocumentViewerActivity::class.java).apply {
            putExtra(DocumentViewerActivity.EXTRA_URL, url)
            if (mime.isNotBlank()) putExtra(DocumentViewerActivity.EXTRA_MIME, mime)
        }
        UiAnimUtil.startSlideActivity(this, intent)
    }

    private fun buildTabsJsonForExtensions(): String {
        val arr = org.json.JSONArray()
        tabs.forEachIndexed { idx, t ->
            arr.put(
                org.json.JSONObject().apply {
                    put("id", idx + 1)
                    put("index", idx)
                    put("active", t.id == activeTabId)
                    put("highlighted", t.id == activeTabId)
                    put("currentWindow", true)
                    put("incognito", t.isIncognito)
                    put("url", t.url)
                    put("title", t.title)
                }
            )
        }
        return arr.toString()
    }

    private val extensionHostBridge by lazy {
        object : ExtensionPopupDialog.HostBridge {
            override fun activeTabUrl(): String = activeTab()?.url.orEmpty()
            override fun activeTabTitle(): String = activeTab()?.title.orEmpty()
            override fun activeTabWebView(): WebView? = currentWebView()
            override fun openNewTab(url: String) {
                createNewTab(url, activeTab()?.isIncognito == true)
            }
            override fun navigateActiveTab(url: String) {
                loadInActiveTab(url)
            }
            override fun reloadActiveTab() {
                currentWebView()?.reload()
            }
            override fun allTabsJson(): String = buildTabsJsonForExtensions()
        }
    }

    private fun showStoresModal(includeFirefox: Boolean) {
        val stores = buildList {
            if (includeFirefox) {
                add(Triple("Firefox Add-ons", "Experimental in WebView mode", Pair("#EA580C", com.frostysys.chrome.ext.ExtensionStore.AMO_HOME_URL)))
            }
            add(Triple("Chrome Web Store", "Experimental", Pair("#2563EB", com.frostysys.chrome.ext.ExtensionStore.CWS_HOME_URL)))
            add(Triple("Edge Add-ons", "Experimental", Pair("#0284C7", com.frostysys.chrome.ext.ExtensionStore.EDGE_HOME_URL)))
            add(Triple("Opera Add-ons", "Experimental", Pair("#DC2626", com.frostysys.chrome.ext.ExtensionStore.OPERA_HOME_URL)))
        }
        SteroidsExpressiveDialog.showItems(
            context = this,
            title = if (includeFirefox) "Extension Stores (Experimental)" else "More Stores (Experimental)",
            message = if (includeFirefox) {
                "Android WebView uses an experimental extension shim. Switch to GeckoView in Settings for native Firefox extensions and themes."
            } else {
                "These stores run via compatibility mode. Use the Firefox Store for native GeckoView add-ons & themes."
            },
            badge = "STORES",
            iconRes = R.drawable.ic_extension,
            items = stores.map { (title, sub, _) -> title to sub },
            cancelLabel = "Close"
        ) { idx ->
            openStoreInNewTab(stores[idx].third.second)
        }
    }

    private fun showExtensionsQuickSheet() {
        val isGecko = useGeckoEngine()
        val sheet = BottomSheetDialog(this, R.style.Theme_ChromeOnSteroids_BottomSheet)
        val scroll = android.widget.ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_steroids_sheet)
            val hp = UiAnimUtil.dp(this, 18)
            setPadding(hp, UiAnimUtil.dp(this, 14), hp, UiAnimUtil.dp(this, 22))
        }
        root.addView(View(this).apply {
            setBackgroundResource(R.drawable.bg_pill_white)
            alpha = 0.3f
            layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 36), UiAnimUtil.dp(this, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = UiAnimUtil.dp(this@MainActivity, 12)
            }
        })
        root.addView(TextView(this).apply {
            text = "Extensions"
            textSize = 19f
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
        })
        val subtitleTv = TextView(this).apply {
            text = if (isGecko) "Loading native GeckoView add-ons…" else "Tap an extension to open its popup on this page."
            textSize = 12.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, UiAnimUtil.dp(this, 4), 0, UiAnimUtil.dp(this, 12))
        }
        root.addView(subtitleTv)

        val listHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(listHolder)

        if (isGecko) {
            com.frostysys.chrome.engine.BrowserEngineManager.listGeckoExtensions(this) { nativeList ->
                val active = nativeList.filter { it.enabled }
                subtitleTv.text = if (active.isEmpty()) {
                    "No active add-ons yet — tap Store to install native Firefox extensions & themes."
                } else {
                    "Native GeckoView add-ons. Tap one to open its popup or options."
                }
                listHolder.removeAllViews()
                active.forEach { ext ->
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setBackgroundResource(R.drawable.bg_cosmic_card)
                        val p = UiAnimUtil.dp(this, 12)
                        setPadding(p, p, p, p)
                        isClickable = true
                        isFocusable = true
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = UiAnimUtil.dp(this@MainActivity, 8) }
                        setOnClickListener {
                            sheet.dismiss()
                            com.frostysys.chrome.engine.BrowserEngineManager.openGeckoExtensionPopup(
                                this@MainActivity,
                                ext.id
                            ) { ok, msg ->
                                if (!ok) Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    val iv = ImageView(this).apply {
                        if (ext.icon != null) setImageBitmap(ext.icon) else setImageResource(R.drawable.ic_extension)
                        layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 30), UiAnimUtil.dp(this, 30)).apply {
                            marginEnd = UiAnimUtil.dp(this@MainActivity, 12)
                        }
                    }
                    val tc = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    tc.addView(TextView(this).apply {
                        text = ext.name
                        textSize = 14.5f
                        paint.isFakeBoldText = true
                        setTextColor(Color.WHITE)
                        maxLines = 1
                    })
                    val kindLabel = when {
                        ext.isTheme -> "Theme · Active"
                        ext.hasPopup -> "Open popup"
                        ext.hasOptions -> "Open options"
                        else -> "Active natively"
                    }
                    tc.addView(TextView(this).apply {
                        text = "v${ext.version} · $kindLabel"
                        textSize = 11.5f
                        setTextColor(Color.parseColor("#94A3B8"))
                    })
                    row.addView(iv)
                    row.addView(tc)
                    listHolder.addView(row)
                }
            }
        } else {
            val enabledList = com.frostysys.chrome.ext.ExtensionStore.list(this).filter { it.enabled }
            subtitleTv.text = if (enabledList.isEmpty()) {
                "No active extensions yet — tap View Stores to browse experimental stores."
            } else {
                "Tap an extension to open its popup on this page."
            }
            enabledList.forEach { ext ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_cosmic_card)
                    val p = UiAnimUtil.dp(this, 12)
                    setPadding(p, p, p, p)
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiAnimUtil.dp(this@MainActivity, 8) }
                    setOnClickListener {
                        sheet.dismiss()
                        if (ext.popupPath.isNotBlank()) {
                            ExtensionPopupDialog.show(this@MainActivity, ext, ext.popupPath, "", extensionHostBridge)
                        } else if (ext.optionsPath.isNotBlank()) {
                            ExtensionPopupDialog.show(this@MainActivity, ext, ext.optionsPath, "Options", extensionHostBridge)
                        } else {
                            Toast.makeText(this@MainActivity, "${ext.name} runs automatically on matching pages", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                val iv = ImageView(this).apply {
                    val bmp = com.frostysys.chrome.ext.ExtensionStore.loadIconBitmap(this@MainActivity, ext)
                    if (bmp != null) setImageBitmap(bmp) else setImageResource(R.drawable.ic_extension)
                    layoutParams = LinearLayout.LayoutParams(UiAnimUtil.dp(this, 30), UiAnimUtil.dp(this, 30)).apply {
                        marginEnd = UiAnimUtil.dp(this@MainActivity, 12)
                    }
                }
                val tc = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                tc.addView(TextView(this).apply {
                    text = ext.name
                    textSize = 14.5f
                    paint.isFakeBoldText = true
                    setTextColor(Color.WHITE)
                    maxLines = 1
                })
                tc.addView(TextView(this).apply {
                    text = "v${ext.version} · ${if (ext.popupPath.isNotBlank()) "Open popup" else "Active content script"}"
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                })
                row.addView(iv)
                row.addView(tc)
                listHolder.addView(row)
            }
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, UiAnimUtil.dp(this, 8), 0, 0)
        }
        fun addActionChip(label: String, bgHex: String, weight: Float = 0f, onClick: () -> Unit) {
            btnRow.addView(com.google.android.material.button.MaterialButton(this).apply {
                text = label
                isAllCaps = false
                textSize = 12.5f
                setTextColor(Color.WHITE)
                insetTop = 0
                insetBottom = 0
                minimumWidth = 0
                minWidth = 0
                setPadding(UiAnimUtil.dp(this, 16), 0, UiAnimUtil.dp(this, 16), 0)
                backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor(bgHex))
                layoutParams = LinearLayout.LayoutParams(
                    if (weight > 0f) 0 else LinearLayout.LayoutParams.WRAP_CONTENT,
                    UiAnimUtil.dp(this@MainActivity, 46),
                    weight
                ).apply { marginEnd = UiAnimUtil.dp(this@MainActivity, 8) }
                setOnClickListener {
                    sheet.dismiss()
                    onClick()
                }
            })
        }

        if (isGecko) {
            addActionChip("Store", "#EA580C", weight = 1f) {
                openStoreInNewTab(com.frostysys.chrome.ext.ExtensionStore.AMO_HOME_URL)
            }
            addActionChip("More", "#334155", weight = 0f) {
                showStoresModal(includeFirefox = false)
            }
        } else {
            addActionChip("View Stores", "#2563EB", weight = 1f) {
                showStoresModal(includeFirefox = true)
            }
        }
        btnRow.addView(com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Manage"
            isAllCaps = false
            textSize = 12.5f
            setTextColor(Color.WHITE)
            insetTop = 0
            insetBottom = 0
            minimumWidth = 0
            minWidth = 0
            setPadding(UiAnimUtil.dp(this, 16), 0, UiAnimUtil.dp(this, 16), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                UiAnimUtil.dp(this@MainActivity, 46)
            )
            setOnClickListener {
                sheet.dismiss()
                UiAnimUtil.startSlideActivity(this@MainActivity, Intent(this@MainActivity, ExtensionsActivity::class.java))
            }
        })
        root.addView(btnRow)

        scroll.addView(root)
        sheet.setContentView(scroll)
        UiAnimUtil.configureExpandableBottomSheet(sheet, scroll)
        sheet.show()
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    geckoFullScreenActive && currentGeckoTab()?.exitFullScreenIfActive() == true -> Unit
                    currentGeckoTab()?.exitFullScreenIfActive() == true -> Unit
                    customFullscreenView != null -> {
                        val wv = currentWebView()
                        if (wv != null) wv.webChromeClient?.onHideCustomView() else {
                            (window.decorView as? android.widget.FrameLayout)?.removeView(customFullscreenView)
                            customFullscreenView = null
                            customFullscreenCallback?.onCustomViewHidden()
                            customFullscreenCallback = null
                        }
                    }
                    ::cometVoiceController.isInitialized && cometVoiceController.isOpen -> cometVoiceController.close()
                    isFullscreenActive -> toggleFullscreenMode()
                    activePopup?.isShowing == true -> activePopup?.dismiss()
                    b.tabSwitcherOverlay.visibility == View.VISIBLE -> closeTabSwitcher()
                    b.omniboxOverlay.visibility == View.VISIBLE -> closeOmnibox()
                    b.findBar.visibility == View.VISIBLE -> {
                        val gt = currentGeckoTab()
                        if (gt != null) gt.clearFind() else currentWebView()?.clearMatches()
                        b.findBar.visibility = View.GONE
                    }
                    activeTab()?.isNewTab == false && (currentGeckoTab()?.canGoBack == true || currentWebView()?.canGoBack() == true) -> {
                        val gt = currentGeckoTab()
                        if (gt != null) gt.goBack() else currentWebView()?.goBack()
                    }
                    activeTab()?.isNewTab == false -> loadInActiveTab(BrowserTab.NEW_TAB_URL)
                    else -> finish()
                }
            }
        })
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (customFullscreenView != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                enterPictureInPictureMode(
                    android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(android.util.Rational(16, 9))
                        .build()
                )
            }
        }
    }
    private fun promptExternalDownload(dlUrl: String, dlName: String?) {
        val cleanUrl = dlUrl.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return
        val label = dlName?.takeIf { it.isNotBlank() } ?: cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { cleanUrl }
        b.rootContainer.post {
            SteroidsExpressiveDialog.showConfirm(
                context = this,
                title = "Download file?",
                message = "Another app requested downloading this file.",
                badge = "DOWNLOAD",
                iconRes = R.drawable.ic_download,
                metaPrimary = label,
                metaSecondary = FaviconLoader.displayHost(cleanUrl),
                positiveLabel = "Download",
                negativeLabel = "Cancel"
            ) { ok ->
                if (ok) {
                    val safeName = dlName?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val disp = if (!safeName.isNullOrBlank()) "attachment; filename=\"$safeName\"" else null
                    enqueueDownload(cleanUrl, null, disp, null, 0L)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            com.frostysys.chrome.ext.ExtensionBackgroundHost.trimMemory(keepCount = if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) 0 else 2)
        }
    }
}
