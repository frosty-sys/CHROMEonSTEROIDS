package com.frostysys.ui.tv

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsInputHdmi
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.RnaTvKeyboardBridge
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.AppFontManager
import com.frostysys.ui.theme.AppFontPickerDialog
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.launch

const val RNA_HELP_PACKAGE_NAME = "com.rna.help"
const val RNA_HELP_UNIQUE_KEY = "rna_builtin_help"
const val KEY_HELP_APP_ENABLED = "rna_help_app_enabled"

const val RNA_BROWSER_APP_PACKAGE_NAME = "com.rna.browser"
const val RNA_BROWSER_APP_UNIQUE_KEY = "rna_builtin_browser"
const val KEY_BROWSER_AS_STANDALONE_APP = "rna_browser_as_standalone_app"

private data class HelpCategory(
    val id: Int,
    val title: String,
    val icon: ImageVector,
    val accent: Color
)

private data class HelpGuideItem(
    val title: String,
    val plainExplanation: String,
    val tip: String? = null,
    val icon: ImageVector,
    val accent: Color,
    val primaryActionLabel: String? = null,
    val isToggle: Boolean = false,
    val isToggleOn: Boolean = false,
    val onPrimaryAction: (() -> Unit)? = null,
    val secondaryActionLabel: String? = null,
    val onSecondaryAction: (() -> Unit)? = null
)

private val HelpBg = Color(0xFF0A0D16)
private val HelpSidebarBg = Color(0xFF101524)
private val HelpCardBg = Color(0xFF141A2B)
private val HelpBorder = Color(0x24FFFFFF)

/**
 * Built-in RNA TV Help & Interactive Feature Guide.
 * Written in friendly, everyday language for non-technical users, with live quick buttons
 * to toggle settings or try every RNA TV feature right away.
 */
@Composable
internal fun RnaHelpTvAppScreen(
    performanceModeEnabled: Boolean,
    onTogglePerformanceMode: (Boolean) -> Unit,
    ultraModeEnabled: Boolean,
    onToggleUltraMode: (Boolean) -> Unit,
    browserAsStandaloneApp: Boolean,
    onToggleBrowserAsStandaloneApp: (Boolean) -> Unit,
    autoKillBackgroundApps: Boolean,
    onToggleAutoKillBackgroundApps: (Boolean) -> Unit,
    updateRemindersEnabled: Boolean,
    onToggleUpdateReminders: (Boolean) -> Unit,
    showRecentAppsRow: Boolean,
    onToggleRecentAppsRow: (Boolean) -> Unit,
    singleRowHomeApps: Boolean,
    onToggleSingleRowHomeApps: (Boolean) -> Unit,
    showYoutubeSearchBar: Boolean,
    onToggleYoutubeSearchBar: (Boolean) -> Unit,
    aiTtsEnabled: Boolean,
    onToggleAiTts: (Boolean) -> Unit,
    replaceGoogleAssistantEnabled: Boolean,
    onToggleReplaceGoogleAssistant: (Boolean) -> Unit,
    rnaAiAppEnabled: Boolean,
    onToggleRnaAiAppEnabled: (Boolean) -> Unit,
    onOpenControlPanel: () -> Unit,
    onOpenTriggersAndMacros: () -> Unit,
    onOpenKeyRemapper: () -> Unit,
    onOpenKeyLinksEditor: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onOpenRnaAiApp: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenFileExplorer: () -> Unit,
    onOpenWallpapers: () -> Unit,
    onOpenAmbientMode: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenHdmiSelector: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenRnaStudio: () -> Unit,
    onOpenSetupWizard: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onDisableHelpApp: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedCategory by remember { mutableIntStateOf(0) }
    var showFontPicker by remember { mutableStateOf(false) }
    var isCleaningRam by remember { mutableStateOf(false) }
    val firstCategoryFocus = remember { FocusRequester() }

    BackHandler {
        if (showFontPicker) {
            showFontPicker = false
        } else {
            onClose()
        }
    }

    LaunchedEffect(Unit) {
        runCatching { firstCategoryFocus.requestFocus() }
    }

    if (showFontPicker) {
        AppFontPickerDialog(
            isTv = true,
            isDarkTheme = true,
            onDismiss = { showFontPicker = false }
        )
    }

    val categories = remember {
        listOf(
            HelpCategory(0, "Functions Guide", Icons.Default.Explore, CyanPrimary),
            HelpCategory(1, "Getting Started", Icons.Default.Home, EmeraldSuccess),
            HelpCategory(2, "AI & Voice", Icons.Default.AutoAwesome, VioletSecondary),
            HelpCategory(3, "Speed & Ultra", Icons.Default.Bolt, AmberAccent),
            HelpCategory(4, "Look & Comfort", Icons.Default.TextFields, CyanPrimary),
            HelpCategory(5, "Phone & Gaming", Icons.Default.SportsEsports, EmeraldSuccess)
        )
    }

    val itemsForCategory: List<HelpGuideItem> = when (selectedCategory) {
        0 -> listOf(
            HelpGuideItem(
                title = "Triggers & Macros (Automatic Routines)",
                plainExplanation = "Make your TV do things automatically — for example, open YouTube when the TV turns on, switch to an HDMI port at boot, or dim the screen at night.",
                tip = "Great for kids or elders so their favorite app opens automatically when turning on the TV.",
                icon = Icons.Default.FlashOn,
                accent = AmberAccent,
                primaryActionLabel = "Open Triggers & Macros",
                onPrimaryAction = {
                    onClose()
                    onOpenTriggersAndMacros()
                }
            ),
            HelpGuideItem(
                title = "Remote Key Remapper",
                plainExplanation = "Change what unused buttons on your TV remote do. You can assign Single Press, Double Press, Triple Press, or Long Press on any button to launch apps, open AI, or switch HDMI.",
                tip = "Turn an unused Netflix or colored button on your remote into a quick shortcut.",
                icon = Icons.Default.Gamepad,
                accent = CyanPrimary,
                primaryActionLabel = "Open Key Remapper",
                onPrimaryAction = {
                    onClose()
                    onOpenKeyRemapper()
                }
            ),
            HelpGuideItem(
                title = "Key Link Editor (Phone & Controller Mapping)",
                plainExplanation = "Customize how buttons from your paired phone remote, Xbox controller, or PSP gamepad behave inside specific TV apps and games.",
                icon = Icons.Default.SportsEsports,
                accent = VioletSecondary,
                primaryActionLabel = "Open Key Link Editor",
                onPrimaryAction = {
                    onClose()
                    onOpenKeyLinksEditor()
                }
            ),
            HelpGuideItem(
                title = "RNA TV Keyboard (Built-In System Keyboard)",
                plainExplanation = "A clean, fast on-screen keyboard built for TV remotes with quick symbols and instant phone typing support. Works across YouTube, Browser, and all TV apps.",
                icon = Icons.Default.Keyboard,
                accent = CyanPrimary,
                primaryActionLabel = "Keyboard Setup",
                onPrimaryAction = { RnaTvKeyboardBridge.openStandaloneSettings(context) }
            ),
            HelpGuideItem(
                title = "System Updates & More Apps",
                plainExplanation = "Check for new RNA. TV versions, read what's new, and install curated companion TV apps directly from the built-in drawer.",
                icon = Icons.Default.SystemUpdateAlt,
                accent = EmeraldSuccess,
                primaryActionLabel = "Open Updates",
                onPrimaryAction = {
                    onClose()
                    onOpenUpdates()
                },
                secondaryActionLabel = if (updateRemindersEnabled) "Reminders: ON" else "Reminders: OFF",
                onSecondaryAction = { onToggleUpdateReminders(!updateRemindersEnabled) }
            ),
            HelpGuideItem(
                title = "RNA Studio (Turn Any Website into a TV App)",
                plainExplanation = "Create your own TV apps from any website URL or HTML page, complete with a custom icon and remote cursor controls.",
                icon = Icons.Default.Edit,
                accent = VioletSecondary,
                primaryActionLabel = "Open RNA Studio",
                onPrimaryAction = {
                    onClose()
                    onOpenRnaStudio()
                }
            ),
            HelpGuideItem(
                title = "Devices, Wi-Fi, Bluetooth & Phone Remote",
                plainExplanation = "Pair your Android phone using a 4-digit code to control your TV with a touchpad, keyboard, or game controller — plus manage Wi-Fi & Bluetooth.",
                icon = Icons.Default.Devices,
                accent = CyanPrimary,
                primaryActionLabel = "Open Devices",
                onPrimaryAction = {
                    onClose()
                    onOpenDevices()
                }
            ),
            HelpGuideItem(
                title = "Wallpapers & Ambient Screensaver",
                plainExplanation = "Pick static art, live video wallpapers, or your own photo slideshow. Launch Ambient Mode anytime to turn your TV into a calm gallery clock.",
                icon = Icons.Default.WbTwilight,
                accent = AmberAccent,
                primaryActionLabel = "Open Wallpapers",
                onPrimaryAction = {
                    onClose()
                    onOpenWallpapers()
                },
                secondaryActionLabel = "Try Ambient Mode",
                onSecondaryAction = {
                    onClose()
                    onOpenAmbientMode()
                }
            ),
            HelpGuideItem(
                title = "First-Time Setup Wizard & Android Settings",
                plainExplanation = "Re-run the guided RNA. TV setup anytime to check permissions (Accessibility & Default Launcher), or jump straight into your TV's Android Settings.",
                icon = Icons.Default.Settings,
                accent = EmeraldSuccess,
                primaryActionLabel = "Run Setup Wizard",
                onPrimaryAction = {
                    onClose()
                    onOpenSetupWizard()
                },
                secondaryActionLabel = "Android Settings",
                onSecondaryAction = {
                    onClose()
                    onOpenAndroidSettings()
                }
            )
        )

        1 -> listOf(
            HelpGuideItem(
                title = "Press & Hold Any App Icon for Quick Options",
                plainExplanation = "Hold the OK / Select button on any app tile to Move it, Pin or Unpin it from Home Favorites, rename it, change its icon, or view App Info.",
                tip = "You can even press & hold this Help app icon anytime to disable it if you no longer need it.",
                icon = Icons.Default.Widgets,
                accent = CyanPrimary,
                primaryActionLabel = "Open Control Panel",
                onPrimaryAction = {
                    onClose()
                    onOpenControlPanel()
                }
            ),
            HelpGuideItem(
                title = "Browser Tab or Standalone Browser App",
                plainExplanation = "Browse the web on your TV with an easy cursor and ad-friendly speed. Prefer a cleaner top bar? Switch Browser into a regular app icon in All Apps.",
                icon = Icons.Default.Language,
                accent = CyanPrimary,
                primaryActionLabel = if (browserAsStandaloneApp) "Standalone App: ON" else "Top Bar Tab",
                isToggle = true,
                isToggleOn = browserAsStandaloneApp,
                onPrimaryAction = { onToggleBrowserAsStandaloneApp(!browserAsStandaloneApp) },
                secondaryActionLabel = "Open Browser",
                onSecondaryAction = {
                    onClose()
                    onOpenBrowser()
                }
            ),
            HelpGuideItem(
                title = "File Explorer & Built-In Video Player",
                plainExplanation = "Browse USB drives and internal TV storage to open videos, music, photos, and APK installers right from your couch.",
                icon = Icons.Default.Folder,
                accent = AmberAccent,
                primaryActionLabel = "Open File Explorer",
                onPrimaryAction = {
                    onClose()
                    onOpenFileExplorer()
                }
            ),
            HelpGuideItem(
                title = "TV Input & HDMI Switcher",
                plainExplanation = "Quickly switch between HDMI 1, HDMI 2, HDMI 3, AV, and live TV inputs right from the top bar without searching for your original TV remote.",
                icon = Icons.Default.SettingsInputHdmi,
                accent = EmeraldSuccess,
                primaryActionLabel = "Open HDMI Switcher",
                onPrimaryAction = {
                    onClose()
                    onOpenHdmiSelector()
                }
            ),
            HelpGuideItem(
                title = "Smart Update Reminders",
                plainExplanation = "RNA. TV checks for newer versions automatically and reminds you gently. If you tap Remind Me Later, it waits 1, 2, 4, then 8 days before asking again.",
                icon = Icons.Default.NotificationsActive,
                accent = EmeraldSuccess,
                primaryActionLabel = if (updateRemindersEnabled) "Reminders ON" else "Reminders OFF",
                isToggle = true,
                isToggleOn = updateRemindersEnabled,
                onPrimaryAction = { onToggleUpdateReminders(!updateRemindersEnabled) }
            ),
            HelpGuideItem(
                title = "Hide or Disable This Help App",
                plainExplanation = "Once you feel comfortable with RNA. TV, you can hide this Help app here, by pressing & holding its icon, or in Control Panel → System & AI.",
                icon = Icons.Default.VisibilityOff,
                accent = Color(0xFFF87171),
                primaryActionLabel = "Disable Help App",
                onPrimaryAction = {
                    onDisableHelpApp()
                    onClose()
                }
            )
        )

        2 -> listOf(
            HelpGuideItem(
                title = "Voice AI Overlay (Ask Anything or Control Your TV)",
                plainExplanation = "Tap the microphone icon on the top bar to ask questions, open apps (\"Open YouTube\"), search the web, or change wallpapers by voice.",
                tip = "All live voice conversations are automatically saved inside your RNA AI chat history.",
                icon = Icons.Default.Mic,
                accent = CyanPrimary,
                primaryActionLabel = "Try Voice AI Now",
                onPrimaryAction = {
                    onClose()
                    onOpenVoiceAssistant()
                }
            ),
            HelpGuideItem(
                title = "RNA AI Full-Screen App & Autonomous Agent",
                plainExplanation = "Chat with AI on the big screen, browse your saved conversation History, or turn on Agent Mode to let RNA AI navigate TV screens for you.",
                icon = Icons.Default.AutoAwesome,
                accent = VioletSecondary,
                primaryActionLabel = if (rnaAiAppEnabled) "RNA AI App: ON" else "RNA AI App: Hidden",
                isToggle = true,
                isToggleOn = rnaAiAppEnabled,
                onPrimaryAction = { onToggleRnaAiAppEnabled(!rnaAiAppEnabled) },
                secondaryActionLabel = "Open RNA AI",
                onSecondaryAction = {
                    onClose()
                    onOpenRnaAiApp()
                }
            ),
            HelpGuideItem(
                title = "Use RNA AI Instead of Google Assistant",
                plainExplanation = "Pressing the Voice / Assistant button on your TV remote can launch RNA AI directly over any app when Accessibility Service is enabled.",
                icon = Icons.Default.Mic,
                accent = AmberAccent,
                primaryActionLabel = if (replaceGoogleAssistantEnabled) "Active" else "Off",
                isToggle = true,
                isToggleOn = replaceGoogleAssistantEnabled,
                onPrimaryAction = { onToggleReplaceGoogleAssistant(!replaceGoogleAssistantEnabled) }
            ),
            HelpGuideItem(
                title = "Spoken AI Replies (Text-to-Speech)",
                plainExplanation = "Choose whether RNA AI reads its answers out loud through your TV speakers or stays quiet on screen.",
                icon = Icons.Default.RecordVoiceOver,
                accent = EmeraldSuccess,
                primaryActionLabel = if (aiTtsEnabled) "Voice Replies ON" else "Muted",
                isToggle = true,
                isToggleOn = aiTtsEnabled,
                onPrimaryAction = { onToggleAiTts(!aiTtsEnabled) }
            )
        )

        3 -> listOf(
            HelpGuideItem(
                title = "Performance Mode (Zero Lag Animations)",
                plainExplanation = "Turns off fancy UI animations across the launcher so older or budget Android TV boxes feel noticeably snappier.",
                icon = Icons.Default.Speed,
                accent = CyanPrimary,
                primaryActionLabel = if (performanceModeEnabled) "Performance ON" else "Standard",
                isToggle = true,
                isToggleOn = performanceModeEnabled,
                onPrimaryAction = { onTogglePerformanceMode(!performanceModeEnabled) }
            ),
            HelpGuideItem(
                title = "Ultra Performance Mode (Lightest on TV RAM)",
                plainExplanation = "Uses RNA TV's ultra-lightweight rendering engine with low-RAM bitmaps and zero shadows while keeping the familiar RNA TV look.",
                tip = "Ideal for 1GB–2GB RAM TV sticks and older Android 6–9 smart TVs.",
                icon = Icons.Default.Bolt,
                accent = EmeraldSuccess,
                primaryActionLabel = if (ultraModeEnabled) "Ultra Mode ON" else "Off",
                isToggle = true,
                isToggleOn = ultraModeEnabled,
                onPrimaryAction = { onToggleUltraMode(!ultraModeEnabled) }
            ),
            HelpGuideItem(
                title = "Auto-Kill Closed Apps (ADB)",
                plainExplanation = "Uses ADB to force-stop unused background apps and the stock Android TV launcher so only RNA TV (or RNA TV + your active app) stays in RAM.",
                icon = Icons.Default.CleaningServices,
                accent = AmberAccent,
                primaryActionLabel = if (autoKillBackgroundApps) "ADB Guard ON" else "Off",
                isToggle = true,
                isToggleOn = autoKillBackgroundApps,
                onPrimaryAction = { onToggleAutoKillBackgroundApps(!autoKillBackgroundApps) },
                secondaryActionLabel = if (isCleaningRam) "Stopping..." else "Kill Unused Apps (ADB)",
                onSecondaryAction = {
                    if (!isCleaningRam) {
                        isCleaningRam = true
                        scope.launch {
                            val report = TvResourceOptimizer.killUnusedAppsViaAdb(context, activeForegroundPackage = null, trimCaches = true)
                            isCleaningRam = false
                            val msg = if (!report.adbConnected) {
                                "Connect ADB Tools first"
                            } else {
                                "Stopped ${report.killedPackageCount} apps • ${report.availableRamMb} MB free"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            ),
            HelpGuideItem(
                title = "All-App Instant Caching",
                plainExplanation = "RNA TV now caches icons and metadata for ALL installed apps (not just Favorites), so opening Home or All Apps loads immediately without waiting.",
                icon = Icons.Default.PlayArrow,
                accent = CyanPrimary
            )
        )

        4 -> listOf(
            HelpGuideItem(
                title = "App Fonts (System Default + 50+ Custom Fonts)",
                plainExplanation = "Switch between your TV's clean System Default font, RNA Default, or over 50 curated display and modern fonts with instant live preview.",
                tip = "Currently active: ${AppFontManager.selectedOption.displayName}",
                icon = Icons.Default.TextFields,
                accent = CyanPrimary,
                primaryActionLabel = "Choose Font",
                onPrimaryAction = { showFontPicker = true }
            ),
            HelpGuideItem(
                title = "Single-Row or Two-Row Home Dock",
                plainExplanation = "Show a clean single strip of favorite apps so more of your wallpaper shines through, or a compact two-row grid for more apps at once.",
                icon = Icons.Default.Home,
                accent = EmeraldSuccess,
                primaryActionLabel = if (singleRowHomeApps) "1-Row Dock" else "2-Row Dock",
                isToggle = true,
                isToggleOn = singleRowHomeApps,
                onPrimaryAction = { onToggleSingleRowHomeApps(!singleRowHomeApps) }
            ),
            HelpGuideItem(
                title = "Recent Apps Row & Home YouTube Search Bar",
                plainExplanation = "Show your most recently used apps right above Favorites, or turn on a quick YouTube search bar directly on the Home screen.",
                icon = Icons.Default.Search,
                accent = AmberAccent,
                primaryActionLabel = if (showRecentAppsRow) "Recent Row: ON" else "Recent Row: OFF",
                isToggle = true,
                isToggleOn = showRecentAppsRow,
                onPrimaryAction = { onToggleRecentAppsRow(!showRecentAppsRow) },
                secondaryActionLabel = if (showYoutubeSearchBar) "YT Search: ON" else "YT Search: OFF",
                onSecondaryAction = { onToggleYoutubeSearchBar(!showYoutubeSearchBar) }
            ),
            HelpGuideItem(
                title = "19 App Icon Shapes, Night Filter & Sleep Timer",
                plainExplanation = "Pick Circles, Wide TV Banners, Squircles, Hexagons, or Shields in Control Panel — plus add a warm Night Eye-Care filter or automatic Sleep Timer.",
                icon = Icons.Default.NightlightRound,
                accent = VioletSecondary,
                primaryActionLabel = "Open Control Panel",
                onPrimaryAction = {
                    onClose()
                    onOpenControlPanel()
                }
            )
        )

        else -> listOf(
            HelpGuideItem(
                title = "Use Your Phone as a Wireless TV Remote & Touchpad",
                plainExplanation = "Install RNA. TV on your Android phone, open the Remote tab, and type the 4-digit code shown in Devices on your TV. Both devices just need to be on the same Wi-Fi.",
                icon = Icons.Default.Devices,
                accent = CyanPrimary,
                primaryActionLabel = "Show Pairing Code",
                onPrimaryAction = {
                    onClose()
                    onOpenDevices()
                }
            ),
            HelpGuideItem(
                title = "Xbox Controller & PPSSPP / PSP Gamepad Mode",
                plainExplanation = "Rotate your phone to landscape inside the Remote to get a full Xbox controller or a dedicated PSP layout with a big analog stick for playing PPSSPP games on your TV.",
                tip = "Turn on 'Proportional PSP Analog' in mobile Settings for smoother diagonal steering in PSP games.",
                icon = Icons.Default.SportsEsports,
                accent = EmeraldSuccess,
                primaryActionLabel = "Open Key Links",
                onPrimaryAction = {
                    onClose()
                    onOpenKeyLinksEditor()
                }
            ),
            HelpGuideItem(
                title = "Sleep Timer & Late-Night Comfort",
                plainExplanation = "Set a 15–90 minute sleep timer in Control Panel to automatically pause your movie and dim the TV screen if you fall asleep.",
                icon = Icons.Default.Bedtime,
                accent = VioletSecondary,
                primaryActionLabel = "Open Control Panel",
                onPrimaryAction = {
                    onClose()
                    onOpenControlPanel()
                }
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HelpBg)
            .testTag("rna_help_tv_app_screen")
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Category Navigation Rail
            Column(
                modifier = Modifier
                    .width(268.dp)
                    .fillMaxHeight()
                    .background(HelpSidebarBg)
                    .padding(horizontal = 20.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmeraldSuccess.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.55f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.HelpOutline,
                                contentDescription = null,
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "RNA Help",
                            color = Color.White,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        Text(
                            text = "Simple Feature Guide",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }

                categories.forEachIndexed { idx, category ->
                    var focused by remember { mutableStateOf(false) }
                    val selected = selectedCategory == category.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                when {
                                    focused -> Color.White
                                    selected -> category.accent.copy(alpha = 0.18f)
                                    else -> Color.Transparent
                                }
                            )
                            .border(
                                width = if (focused) 2.dp else if (selected) 1.dp else 0.dp,
                                color = when {
                                    focused -> Color.White
                                    selected -> category.accent.copy(alpha = 0.7f)
                                    else -> Color.Transparent
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .then(if (idx == 0) Modifier.focusRequester(firstCategoryFocus) else Modifier)
                            .onFocusChanged {
                                focused = it.isFocused
                                if (it.isFocused) selectedCategory = category.id
                            }
                            .clickable { selectedCategory = category.id }
                            .focusable()
                            .padding(horizontal = 14.dp, vertical = 13.dp)
                            .testTag("help_category_${category.id}")
                    ) {
                        Icon(
                            imageVector = category.icon,
                            contentDescription = null,
                            tint = when {
                                focused -> Color(0xFF0A0D16)
                                selected -> category.accent
                                else -> Color(0xFF94A3B8)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = category.title,
                            color = when {
                                focused -> Color(0xFF0A0D16)
                                selected -> Color.White
                                else -> Color(0xFFCBD5E1)
                            },
                            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 14.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                var backFocused by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (backFocused) Color.White else Color(0xFF192033))
                        .border(
                            width = if (backFocused) 2.dp else 1.dp,
                            color = if (backFocused) Color.White else HelpBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .onFocusChanged { backFocused = it.isFocused }
                        .clickable { onClose() }
                        .focusable()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("help_back_home_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Home",
                        tint = if (backFocused) Color(0xFF0A0D16) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Back to Home",
                        color = if (backFocused) Color(0xFF0A0D16) else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }

            // Right Interactive Guide Cards Pane
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 32.dp, vertical = 26.dp)
            ) {
                val activeCat = categories.firstOrNull { it.id == selectedCategory } ?: categories.first()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(activeCat.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = activeCat.icon,
                                contentDescription = null,
                                tint = activeCat.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = activeCat.title,
                            color = Color.White,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp
                        )
                    }
                    Text(
                        text = "Press any button below to try or change it",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(itemsForCategory, key = { it.title }) { item ->
                        HelpInteractiveGuideCard(item = item)
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpInteractiveGuideCard(item: HelpGuideItem) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = HelpCardBg,
        border = BorderStroke(1.dp, HelpBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(item.accent.copy(alpha = 0.16f))
                    .border(1.dp, item.accent.copy(alpha = 0.4f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = item.accent,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    text = item.plainExplanation,
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
                if (!item.tip.isNullOrBlank()) {
                    Text(
                        text = "Tip: ${item.tip}",
                        color = item.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (item.primaryActionLabel != null || item.secondaryActionLabel != null) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    if (item.primaryActionLabel != null && item.onPrimaryAction != null) {
                        HelpQuickActionButton(
                            label = item.primaryActionLabel,
                            accent = item.accent,
                            isToggle = item.isToggle,
                            isToggleOn = item.isToggleOn,
                            onClick = item.onPrimaryAction
                        )
                    }
                    if (item.secondaryActionLabel != null && item.onSecondaryAction != null) {
                        HelpQuickActionButton(
                            label = item.secondaryActionLabel,
                            accent = Color(0xFF94A3B8),
                            isToggle = false,
                            isToggleOn = false,
                            onClick = item.onSecondaryAction
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpQuickActionButton(
    label: String,
    accent: Color,
    isToggle: Boolean,
    isToggleOn: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        focused -> Color.White
        isToggle && isToggleOn -> accent.copy(alpha = 0.24f)
        isToggle -> Color(0xFF1D2438)
        else -> accent.copy(alpha = 0.18f)
    }
    val borderColor = when {
        focused -> Color.White
        isToggle && isToggleOn -> accent
        isToggle -> HelpBorder
        else -> accent.copy(alpha = 0.65f)
    }
    val textColor = when {
        focused -> Color(0xFF0A0D16)
        isToggle && !isToggleOn -> Color(0xFFCBD5E1)
        else -> Color.White
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (isToggle && isToggleOn) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = if (focused) Color(0xFF0A0D16) else accent,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1
        )
    }
}
