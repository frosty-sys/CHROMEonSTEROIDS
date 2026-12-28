package com.frostysys.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.desktop.CosBuildInfo
import com.frostysys.desktop.model.DesktopExtension
import com.frostysys.desktop.platform.DesktopUpdateStatus
import com.frostysys.desktop.platform.WindowsIntegration
import com.frostysys.shared.LocalSettings
import com.frostysys.shared.SearchEngines
import com.frostysys.shared.SteroidsConfig

private data class SettingsNavItem(val id: String, val label: String, val icon: ImageVector)

/**
 * Chrome Desktop Settings 1:1 screen matching the user's attached screenshots.
 * Deliberately local-first: ZERO "You and Google" / ZERO profile / sync section.
 */
@Composable
fun DesktopSettingsScreen(
    selectedSection: String,
    onSectionSelected: (String) -> Unit,
    settings: LocalSettings,
    extensions: List<DesktopExtension>,
    updateStatus: DesktopUpdateStatus,
    onSettingsChanged: (LocalSettings) -> Unit,
    onExtensionsChanged: (List<DesktopExtension>) -> Unit,
    onLoadUnpackedExtension: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var newAlwaysActiveSite by remember { mutableStateOf("") }
    var newStartupUrl by remember { mutableStateOf("") }

    val navItems = remember {
        listOf(
            SettingsNavItem("autofill", "Autofill and passwords", Icons.Default.Key),
            SettingsNavItem("privacy", "Privacy and security", Icons.Default.Shield),
            SettingsNavItem("performance", "Performance", Icons.Default.Speed),
            SettingsNavItem("ai", "Steroids AI", Icons.Default.AutoAwesome),
            SettingsNavItem("appearance", "Appearance", Icons.Default.Palette),
            SettingsNavItem("search", "Search engine", Icons.Default.Search),
            SettingsNavItem("default", "Default browser", Icons.Default.LaptopWindows),
            SettingsNavItem("startup", "On startup", Icons.Default.PowerSettingsNew),
            SettingsNavItem("languages", "Languages", Icons.Default.Translate),
            SettingsNavItem("downloads", "Downloads", Icons.Default.Download),
            SettingsNavItem("accessibility", "Accessibility", Icons.Default.AccessibilityNew),
            SettingsNavItem("system", "System", Icons.Default.Tune),
            SettingsNavItem("reset", "Reset settings", Icons.Default.Restore),
            SettingsNavItem("extensions", "Extensions", Icons.Default.Extension),
            SettingsNavItem("about", "About Chrome on Steroids", Icons.Default.Info)
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(CosDesktopPalette.WindowFrame)) {
        // Settings top header with pill search bar
        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Bolt, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Settings", fontSize = 19.sp, fontWeight = FontWeight.Medium, color = CosDesktopPalette.TextPrimary, modifier = Modifier.width(200.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                placeholder = { Text("Search settings", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                textStyle = TextStyle(fontSize = 13.sp, color = CosDesktopPalette.TextPrimary),
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().height(48.dp)
            )
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Left Sidebar
            LazyColumn(
                modifier = Modifier.width(240.dp).fillMaxHeight().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(navItems.size) { idx ->
                    val item = navItems[idx]
                    val active = selectedSection == item.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(if (active) CosDesktopPalette.ActiveTabBg else Color.Transparent)
                            .then(
                                if (active) Modifier.border(1.dp, CosDesktopPalette.AccentLavender.copy(alpha = 0.6f), RoundedCornerShape(19.dp))
                                else Modifier
                            )
                            .clickable { onSectionSelected(item.id) }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(item.icon, null, tint = if (active) CosDesktopPalette.AccentLavender else CosDesktopPalette.TextSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            item.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                            color = if (active) CosDesktopPalette.TextPrimary else CosDesktopPalette.TextSecondary
                        )
                    }
                }
            }

            // Right Content Pane
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 28.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    when (selectedSection) {
                        "performance" -> {
                            SettingsHeading("Performance")
                            SettingsGroupCard("General") {
                                SettingsToggleRow(
                                    "Memory Saver",
                                    "Frees up memory from inactive tabs so active tabs stay fast.",
                                    settings.memorySaverEnabled
                                ) { onSettingsChanged(settings.copy(memorySaverEnabled = it)) }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                Column(Modifier.padding(14.dp)) {
                                    Text("Always keep these sites active", fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
                                    Text("Sites listed here won't be hibernated by Memory Saver.", fontSize = 11.5.sp, color = CosDesktopPalette.TextSecondary)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = newAlwaysActiveSite,
                                            onValueChange = { newAlwaysActiveSite = it },
                                            placeholder = { Text("example.com", fontSize = 12.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).height(46.dp),
                                            textStyle = TextStyle(fontSize = 12.sp, color = CosDesktopPalette.TextPrimary)
                                        )
                                        Button(onClick = {
                                            val site = newAlwaysActiveSite.trim()
                                            if (site.isNotEmpty()) {
                                                onSettingsChanged(settings.copy(alwaysActiveSites = (settings.alwaysActiveSites + site).distinct()))
                                                newAlwaysActiveSite = ""
                                            }
                                        }) { Text("Add") }
                                    }
                                    if (settings.alwaysActiveSites.isEmpty()) {
                                        Text("No sites added", fontSize = 11.5.sp, color = CosDesktopPalette.TextMuted, modifier = Modifier.padding(top = 6.dp))
                                    } else {
                                        settings.alwaysActiveSites.forEach { site ->
                                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(site, fontSize = 12.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.weight(1f))
                                                TextButton(onClick = { onSettingsChanged(settings.copy(alwaysActiveSites = settings.alwaysActiveSites - site)) }) {
                                                    Text("Remove", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            SettingsGroupCard("Power") {
                                SettingsToggleRow(
                                    "Energy Saver",
                                    "Conserves battery by limiting background activity and smooth visual effects.",
                                    settings.energySaverEnabled
                                ) { onSettingsChanged(settings.copy(energySaverEnabled = it)) }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsRadioRow(
                                    "Turn on only when your battery is at 20% or lower",
                                    settings.energySaverMode == LocalSettings.ENERGY_BATTERY_20
                                ) { onSettingsChanged(settings.copy(energySaverMode = LocalSettings.ENERGY_BATTERY_20)) }
                                SettingsRadioRow(
                                    "Turn on when your computer is unplugged",
                                    settings.energySaverMode == LocalSettings.ENERGY_UNPLUGGED
                                ) { onSettingsChanged(settings.copy(energySaverMode = LocalSettings.ENERGY_UNPLUGGED)) }
                            }
                            Spacer(Modifier.height(8.dp))
                            SettingsGroupCard("Speed — Preload pages") {
                                SettingsRadioRow(
                                    "Standard preloading — Some of the pages you visit are preloaded",
                                    settings.preloadPagesMode == LocalSettings.PRELOAD_STANDARD
                                ) { onSettingsChanged(settings.copy(preloadPagesMode = LocalSettings.PRELOAD_STANDARD)) }
                                SettingsRadioRow(
                                    "Extended preloading — More pages are preloaded for faster navigation",
                                    settings.preloadPagesMode == LocalSettings.PRELOAD_EXTENDED
                                ) { onSettingsChanged(settings.copy(preloadPagesMode = LocalSettings.PRELOAD_EXTENDED)) }
                            }
                        }

                        "search" -> {
                            SettingsHeading("Search engine")
                            SettingsGroupCard("Search engine used in the address bar") {
                                SearchEngines.all.forEach { engine ->
                                    SettingsRadioRow(
                                        "${engine.displayName} (${engine.domain})",
                                        settings.searchEngineId == engine.id
                                    ) { onSettingsChanged(settings.copy(searchEngineId = engine.id)) }
                                }
                            }
                        }

                        "startup" -> {
                            SettingsHeading("On startup")
                            SettingsGroupCard("Startup behavior") {
                                SettingsRadioRow(
                                    "Open the New Tab page",
                                    settings.startupMode == LocalSettings.STARTUP_NTP
                                ) { onSettingsChanged(settings.copy(startupMode = LocalSettings.STARTUP_NTP)) }
                                SettingsRadioRow(
                                    "Continue where you left off",
                                    settings.startupMode == LocalSettings.STARTUP_CONTINUE
                                ) { onSettingsChanged(settings.copy(startupMode = LocalSettings.STARTUP_CONTINUE)) }
                                SettingsRadioRow(
                                    "Open a specific page or set of pages",
                                    settings.startupMode == LocalSettings.STARTUP_SPECIFIC
                                ) { onSettingsChanged(settings.copy(startupMode = LocalSettings.STARTUP_SPECIFIC)) }
                                if (settings.startupMode == LocalSettings.STARTUP_SPECIFIC) {
                                    HorizontalDivider(color = CosDesktopPalette.Divider)
                                    Column(Modifier.padding(14.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(
                                                value = newStartupUrl,
                                                onValueChange = { newStartupUrl = it },
                                                placeholder = { Text("https://example.com", fontSize = 12.sp) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).height(46.dp)
                                            )
                                            Button(onClick = {
                                                val u = newStartupUrl.trim()
                                                if (u.isNotEmpty()) {
                                                    onSettingsChanged(settings.copy(startupUrls = (settings.startupUrls + u).distinct()))
                                                    newStartupUrl = ""
                                                }
                                            }) { Text("Add") }
                                        }
                                        settings.startupUrls.forEach { u ->
                                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(u, fontSize = 12.sp, color = CosDesktopPalette.TextPrimary, modifier = Modifier.weight(1f))
                                                TextButton(onClick = { onSettingsChanged(settings.copy(startupUrls = settings.startupUrls - u)) }) {
                                                    Text("Remove", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "appearance" -> {
                            SettingsHeading("Appearance")
                            SettingsGroupCard("Browser engine & interface") {
                                if (CosBuildInfo.HAS_JCEF) {
                                    SettingsRadioRow(
                                        "Microsoft Edge WebView2 (Default — fast, native Windows engine)",
                                        settings.browserEngine == LocalSettings.ENGINE_WEBVIEW2
                                    ) { onSettingsChanged(settings.copy(browserEngine = LocalSettings.ENGINE_WEBVIEW2)) }
                                    SettingsRadioRow(
                                        "JCEF Chromium (Bundled portable engine — works without WebView2 Runtime)",
                                        settings.browserEngine == LocalSettings.ENGINE_JCEF
                                    ) { onSettingsChanged(settings.copy(browserEngine = LocalSettings.ENGINE_JCEF)) }
                                    HorizontalDivider(color = CosDesktopPalette.Divider)
                                } else {
                                    SettingsInfoRow(
                                        "Browser engine",
                                        "Microsoft Edge WebView2 (WebView2-only edition)"
                                    )
                                    HorizontalDivider(color = CosDesktopPalette.Divider)
                                }
                                SettingsToggleRow("Show home button", "Displays Home shortcut in the toolbar.", settings.showHomeButton) {
                                    onSettingsChanged(settings.copy(showHomeButton = it))
                                }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow("Dark theme", "Uses Chrome-style dark purple/slate palette.", settings.themeMode != "light") {
                                    onSettingsChanged(settings.copy(themeMode = if (it) "dark" else "light"))
                                }
                            }
                        }

                        "system" -> {
                            SettingsHeading("System")
                            SettingsGroupCard("Windows system integration") {
                                SettingsToggleRow(
                                    "Continue running background apps when closed",
                                    "Keeps silent updates & background notifications active.",
                                    settings.runInBackground
                                ) { onSettingsChanged(settings.copy(runInBackground = it)) }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow(
                                    "Use graphics acceleration when available",
                                    "Enables GPU compositing for smoother scrolling and video.",
                                    settings.graphicsAcceleration
                                ) { onSettingsChanged(settings.copy(graphicsAcceleration = it)) }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow(
                                    "Show system notifications",
                                    "Allow websites & completed downloads to display toast notifications.",
                                    settings.showSystemNotifications
                                ) { onSettingsChanged(settings.copy(showSystemNotifications = it)) }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow(
                                    "Launch Chrome on Steroids on Windows startup",
                                    "Registers HKCU\\...\\Run startup entry automatically.",
                                    settings.launchOnOsStartup
                                ) { enabled ->
                                    WindowsIntegration.setLaunchOnWindowsStartup(enabled)
                                    onSettingsChanged(settings.copy(launchOnOsStartup = enabled))
                                }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { WindowsIntegration.openWindowsProxySettings() }.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Open your computer's proxy settings", fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
                                        Text("Opens Windows ms-settings:network-proxy", fontSize = 11.5.sp, color = CosDesktopPalette.TextSecondary)
                                    }
                                    Icon(Icons.Default.OpenInNew, null, tint = CosDesktopPalette.AccentLavender, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        "downloads" -> {
                            SettingsHeading("Downloads")
                            SettingsGroupCard("Location & behavior") {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Location", fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
                                        Text(settings.downloadPath.ifBlank { WindowsIntegration.getDefaultDownloadsDir().absolutePath }, fontSize = 11.5.sp, color = CosDesktopPalette.TextSecondary)
                                    }
                                    Button(onClick = {
                                        WindowsIntegration.openNativeDirectoryPicker("Choose default download folder")?.let { dir ->
                                            onSettingsChanged(settings.copy(downloadPath = dir.absolutePath))
                                        }
                                    }) { Text("Change") }
                                }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow(
                                    "Ask where to save each file before downloading",
                                    "Shows native Windows Save-As dialog for every download.",
                                    settings.askBeforeDownload
                                ) { onSettingsChanged(settings.copy(askBeforeDownload = it)) }
                            }
                        }

                        "privacy" -> {
                            SettingsHeading("Privacy and security")
                            SettingsGroupCard("Local-first protection (no accounts, no sync)") {
                                SettingsToggleRow("Ad & tracker blocker", "Blocks known ad & telemetry domains locally.", settings.adBlockEnabled) {
                                    onSettingsChanged(settings.copy(adBlockEnabled = it))
                                }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow("Always use secure connections (HTTPS-First)", "Upgrades plain HTTP URLs automatically.", settings.httpsFirst) {
                                    onSettingsChanged(settings.copy(httpsFirst = it))
                                }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow("Send \"Do Not Track\" request", "Includes DNT header on outbound requests.", settings.doNotTrack) {
                                    onSettingsChanged(settings.copy(doNotTrack = it))
                                }
                            }
                        }

                        "extensions" -> {
                            SettingsHeading("Extensions")
                            SettingsGroupCard("Installed unpacked Chromium extensions") {
                                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Load MV2 / MV3 unpacked folder (manifest.json)", fontSize = 12.5.sp, color = CosDesktopPalette.TextSecondary)
                                    Button(onClick = onLoadUnpackedExtension) { Text("Load unpacked") }
                                }
                                if (extensions.isNotEmpty()) {
                                    HorizontalDivider(color = CosDesktopPalette.Divider)
                                    extensions.forEach { ext ->
                                        val isPinned = ext.id in settings.pinnedExtensionIds
                                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${ext.name} v${ext.version}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = CosDesktopPalette.TextPrimary)
                                                Text(ext.path, fontSize = 11.sp, color = CosDesktopPalette.TextMuted)
                                            }
                                            TextButton(onClick = {
                                                val next = if (isPinned) settings.pinnedExtensionIds - ext.id else settings.pinnedExtensionIds + ext.id
                                                onSettingsChanged(settings.copy(pinnedExtensionIds = next))
                                            }) { Text(if (isPinned) "Unpin" else "Pin") }
                                            TextButton(onClick = {
                                                onExtensionsChanged(extensions.filterNot { it.id == ext.id })
                                                onSettingsChanged(settings.copy(installedExtensionPaths = settings.installedExtensionPaths - ext.path))
                                            }) { Text("Remove", color = CosDesktopPalette.Danger) }
                                        }
                                    }
                                }
                            }
                        }

                        "about" -> {
                            SettingsHeading("About Chrome on Steroids")
                            SettingsGroupCard("Version & Chrome-style background updates") {
                                SettingsInfoRow(
                                    "Version",
                                    "v${CosBuildInfo.VERSION_NAME} (code ${CosBuildInfo.VERSION_CODE}) • Variant: ${CosBuildInfo.VARIANT_ID}"
                                )
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsInfoRow(
                                    "Persistent local data folder",
                                    WindowsIntegration.getUserDataFolder().absolutePath
                                )
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                SettingsToggleRow(
                                    "Automatic silent background updates",
                                    "Downloads & SHA-256 verifies matching ${CosBuildInfo.VARIANT_ID} releases automatically and applies on relaunch.",
                                    settings.autoUpdateEnabled
                                ) { onSettingsChanged(settings.copy(autoUpdateEnabled = it)) }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(updateStatus.message, fontSize = 12.5.sp, color = CosDesktopPalette.TextPrimary)
                                        if (updateStatus.progressPct in 1..99) {
                                            Spacer(Modifier.height(6.dp))
                                            LinearProgressIndicator(progress = { updateStatus.progressPct / 100f }, modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Button(onClick = onCheckForUpdates, enabled = !updateStatus.checking) {
                                        Text(if (updateStatus.checking) "Checking…" else "Check for updates")
                                    }
                                }
                                HorizontalDivider(color = CosDesktopPalette.Divider)
                                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TextButton(onClick = { onOpenUrl(SteroidsConfig.GITHUB_RELEASES_PAGE) }) { Text("GitHub Releases") }
                                    TextButton(onClick = { onOpenUrl(SteroidsConfig.HELP_DOCS_URL) }) { Text("Help Center") }
                                }
                            }
                        }

                        "ai" -> {
                            SettingsHeading("Steroids AI")
                            SettingsGroupCard("Built-in assistant") {
                                SettingsToggleRow("Enable Ask Steroids side panel", "Reads active tab URL & selected text locally when you open Ask Steroids.", settings.aiEnabled) {
                                    onSettingsChanged(settings.copy(aiEnabled = it))
                                }
                            }
                        }

                        "languages" -> {
                            SettingsHeading("Languages")
                            SettingsGroupCard("Translate") {
                                SettingsToggleRow("Offer to translate pages", "Show quick Google Translate action in Tools & Context menus.", settings.offerTranslate) {
                                    onSettingsChanged(settings.copy(offerTranslate = it))
                                }
                            }
                        }

                        "accessibility" -> {
                            SettingsHeading("Accessibility")
                            SettingsGroupCard("Default zoom") {
                                Column(Modifier.padding(14.dp)) {
                                    Text("Default page zoom: ${settings.zoomPercent}%", fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
                                    Slider(
                                        value = settings.zoomPercent.toFloat(),
                                        onValueChange = { onSettingsChanged(settings.copy(zoomPercent = it.toInt())) },
                                        valueRange = 50f..200f
                                    )
                                }
                            }
                        }

                        "reset" -> {
                            SettingsHeading("Reset settings")
                            SettingsGroupCard("Restore defaults") {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Restores all local-first preferences to defaults without deleting downloaded files.", fontSize = 12.5.sp, color = CosDesktopPalette.TextSecondary, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(12.dp))
                                    Button(onClick = { onSettingsChanged(LocalSettings()) }) { Text("Reset") }
                                }
                            }
                        }

                        else -> {
                            SettingsHeading(navItems.firstOrNull { it.id == selectedSection }?.label ?: "Settings")
                            SettingsGroupCard("Local-first status") {
                                SettingsInfoRow(
                                    "Profiles & accounts",
                                    "Disabled by design — Chrome on Steroids is 100% local-first with zero cloud profiles."
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHeading(title: String) {
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = CosDesktopPalette.TextPrimary, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun SettingsGroupCard(header: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(header, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = CosDesktopPalette.TextSecondary, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = CosDesktopPalette.CardBg,
            border = BorderStroke(1.dp, CosDesktopPalette.CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsToggleRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onToggle(!checked) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = CosDesktopPalette.TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
private fun SettingsRadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 12.5.sp, color = CosDesktopPalette.TextPrimary)
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Text(label, fontSize = 13.sp, color = CosDesktopPalette.TextPrimary)
        Text(value, fontSize = 11.5.sp, color = CosDesktopPalette.TextSecondary)
    }
}
