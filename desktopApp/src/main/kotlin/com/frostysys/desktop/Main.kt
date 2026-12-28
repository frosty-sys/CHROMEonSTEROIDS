package com.frostysys.desktop

import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.frostysys.desktop.engine.UnpackedExtensionLoader
import com.frostysys.desktop.model.BrowserWindowState
import com.frostysys.desktop.model.DesktopExtension
import com.frostysys.desktop.model.DesktopTab
import com.frostysys.desktop.platform.DesktopUpdateStatus
import com.frostysys.desktop.platform.DesktopUpdater
import com.frostysys.desktop.platform.WindowsIntegration
import com.frostysys.desktop.ui.ChromeOnSteroidsDesktopTheme
import com.frostysys.desktop.ui.DesktopBrowserWindowContent
import com.frostysys.shared.LocalSettings
import kotlinx.coroutines.launch
import java.io.File

/**
 * Entry point for Chrome on Steroids Windows Desktop (Kotlin Multiplatform + Compose Multiplatform).
 *
 * Supports:
 * - `--app=<url>` standalone installed web app launch mode (from Start Menu / Desktop `.lnk` shortcuts)
 * - Multi-window tear-off tabs
 * - Persistent local-first settings at `%LOCALAPPDATA%\ChromeOnSteroids\settings.json`
 * - Silent Chrome-style background updater (`applyStagedUpdateOnExitIfPending()` on exit)
 */
fun main(args: Array<String>) {
    val appUrlArg = args.firstOrNull { it.startsWith("--app=", ignoreCase = true) }
        ?.substringAfter("=")
        ?.trim()
        ?.takeIf { it.isNotBlank() }

    val initialSettings = WindowsIntegration.loadSettings()
    val webView2Missing = WindowsIntegration.isWindows && !WindowsIntegration.isWebView2RuntimeInstalled()

    // Hydrate previously loaded unpacked extensions
    val initialExtensions = initialSettings.installedExtensionPaths.mapNotNull { path ->
        UnpackedExtensionLoader.loadFromDirectory(File(path)).getOrNull()
    }

    val startTabs = when {
        appUrlArg != null -> listOf(DesktopTab(url = appUrlArg, title = appUrlArg.substringAfter("://").substringBefore("/")))
        initialSettings.startupMode == LocalSettings.STARTUP_SPECIFIC && initialSettings.startupUrls.isNotEmpty() -> {
            initialSettings.startupUrls.map { DesktopTab(url = it, title = it.substringAfter("://").substringBefore("/")) }
        }
        else -> listOf(DesktopTab(url = "chrome://newtab", title = "New Tab"))
    }

    application {
        val scope = rememberCoroutineScope()
        var settings by remember { mutableStateOf(initialSettings) }
        var extensions by remember { mutableStateOf<List<DesktopExtension>>(initialExtensions) }
        var updateStatus by remember { mutableStateOf(DesktopUpdateStatus()) }
        var windows by remember {
            mutableStateOf(
                listOf(
                    BrowserWindowState(
                        tabs = startTabs,
                        activeTabId = startTabs.first().id,
                        isAppMode = appUrlArg != null,
                        appTitle = appUrlArg?.substringAfter("://")?.substringBefore("/").orEmpty()
                    )
                )
            )
        }

        // Silent Chrome-style background update check on launch (variant-strict)
        LaunchedEffect(Unit) {
            if (settings.autoUpdateEnabled) {
                val res = DesktopUpdater.checkAndStageInBackground(autoDownload = true) { progress ->
                    updateStatus = progress
                }
                updateStatus = res
            }
        }

        fun persistSettings(next: LocalSettings) {
            settings = next
            WindowsIntegration.saveSettings(next)
        }

        fun exitAppCleanly() {
            WindowsIntegration.saveSettings(settings)
            DesktopUpdater.applyStagedUpdateOnExitIfPending()
            exitApplication()
        }

        ChromeOnSteroidsDesktopTheme(darkTheme = settings.themeMode != "light") {
            windows.forEach { winModel ->
                key(winModel.windowId) {
                    val wState = rememberWindowState(width = 1240.dp, height = 800.dp)
                    Window(
                        onCloseRequest = {
                            val remaining = windows.filterNot { it.windowId == winModel.windowId }
                            if (remaining.isEmpty()) exitAppCleanly() else windows = remaining
                        },
                        state = wState,
                        title = if (winModel.isAppMode) winModel.appTitle else CosBuildInfo.DISPLAY_NAME,
                        undecorated = true
                    ) {
                        DesktopBrowserWindowContent(
                            windowState = wState,
                            initialTabs = winModel.tabs,
                            initialActiveTabId = winModel.activeTabId,
                            isAppMode = winModel.isAppMode,
                            appTitle = winModel.appTitle,
                            settings = settings,
                            extensions = extensions,
                            updateStatus = updateStatus,
                            webView2Missing = webView2Missing,
                            onSettingsChanged = ::persistSettings,
                            onExtensionsChanged = { extensions = it },
                            onCheckForUpdates = {
                                scope.launch {
                                    updateStatus = DesktopUpdater.checkAndStageInBackground(autoDownload = true) { st ->
                                        updateStatus = st
                                    }
                                }
                            },
                            onTearOffTab = { tornTab ->
                                windows = windows + BrowserWindowState(
                                    tabs = listOf(tornTab),
                                    activeTabId = tornTab.id
                                )
                            },
                            onMinimize = { wState.isMinimized = true },
                            onToggleMaximize = {
                                wState.placement = if (wState.placement == WindowPlacement.Maximized) {
                                    WindowPlacement.Floating
                                } else {
                                    WindowPlacement.Maximized
                                }
                            },
                            onCloseWindow = {
                                val remaining = windows.filterNot { it.windowId == winModel.windowId }
                                if (remaining.isEmpty()) exitAppCleanly() else windows = remaining
                            }
                        )
                    }
                }
            }
        }
    }
}
