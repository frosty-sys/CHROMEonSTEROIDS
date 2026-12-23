package com.frostysys.ui.tv

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallDesktop
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.frostysys.BuildConfig
import com.frostysys.R
import com.frostysys.RnaFileExplorerActivity
import com.frostysys.data.model.RnaApp
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.util.Base64
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.DialogProperties
import com.frostysys.ui.wizard.AppCreationWizardContent
import com.frostysys.ui.wizard.decodeDataUriToImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

private val StudioCanvas = Color(0xFF070A12)
private val StudioRail = Color(0xFF0B0F1A)
private val StudioCard = Color(0xFF101624)
private val StudioCardElevated = Color(0xFF161E31)
private val StudioBorder = Color(0x1EFFFFFF)
private val StudioTextPrimary = Color(0xFFF8FAFC)
private val StudioTextSecondary = Color(0xFF8B98B1)
private val StudioTextMuted = Color(0xFF56637A)

/**
 * 100% TV-First RNA Studio Workspace:
 * Engineered specifically for 10-foot living-room screens & D-Pad focus navigation:
 * - Architectural left navigation rail (Apps, Create App, Manage, Settings, RNA. TV Home)
 * - Dedicated TV-native stages for Apps, Create, Manage, and Settings (zero mobile lists/tabs)
 * - Clean obsidian surfaces, crisp high-contrast white focus frames, zero neon glows
 * - Generous Space Grotesk / Plus Jakarta Sans / JetBrains Mono typography
 */
@Composable
fun TvRnaStudioScreen(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    installedApps: List<RnaApp>,
    isDarkTheme: Boolean,
    onToggleDarkTheme: () -> Unit,
    showRecentAppsRow: Boolean,
    onToggleRecentAppsRow: (Boolean) -> Unit,
    onClearRecentApps: () -> Unit,
    onCreateClick: () -> Unit,
    onImportRna: (Uri) -> Unit,
    onLaunchApp: (RnaApp) -> Unit,
    onSaveOnlyApp: (RnaApp) -> Unit,
    onOpenInstaller: (RnaApp) -> Unit,
    onUpdateApp: (RnaApp, Int?, Boolean) -> Unit,
    onExportApp: (RnaApp) -> Unit,
    onUninstallApp: (RnaApp) -> Unit,
    onEnterTvLauncher: () -> Unit
) {
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { onImportRna(it) }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioCanvas)
            .testTag("tv_rna_studio_root")
    ) {
        // ── Architectural Left TV Navigation Rail ──
        Surface(
            color = StudioRail,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .width(238.dp)
                .fillMaxHeight()
                .testTag("tv_sidebar_navigation_rail")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = StudioCardElevated,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground_img),
                                contentDescription = "RNA Studio",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "RNA Studio",
                                color = StudioTextPrimary,
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                letterSpacing = (-0.4).sp
                            )
                            Text(
                                text = "TV WORKSPACE · v${BuildConfig.VERSION_NAME}",
                                color = StudioTextMuted,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp
                            )
                        }
                    }

                    HorizontalDivider(color = StudioBorder, thickness = 1.dp)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioRailItem(
                            label = "Apps",
                            icon = Icons.Default.Apps,
                            selected = selectedTab == 0,
                            onClick = { onSelectTab(0) },
                            testTag = "studio_rail_apps"
                        )
                        StudioRailItem(
                            label = "Create App",
                            icon = Icons.Default.AddCircle,
                            selected = selectedTab == 1,
                            onClick = { onSelectTab(1) },
                            testTag = "studio_rail_create"
                        )
                        StudioRailItem(
                            label = "Manage",
                            icon = Icons.Default.Tune,
                            selected = selectedTab == 2,
                            onClick = { onSelectTab(2) },
                            testTag = "studio_rail_manage"
                        )
                        StudioRailItem(
                            label = "Settings",
                            icon = Icons.Default.Settings,
                            selected = selectedTab == 3,
                            onClick = { onSelectTab(3) },
                            testTag = "studio_rail_settings"
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = StudioBorder, thickness = 1.dp)
                    StudioRailItem(
                        label = if (isDarkTheme) "Light Theme" else "Dark Theme",
                        icon = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                        selected = false,
                        onClick = onToggleDarkTheme,
                        testTag = "topbar_theme_toggle"
                    )
                    StudioRailPrimaryAction(
                        label = "RNA. TV Home",
                        icon = Icons.Default.Tv,
                        onClick = onEnterTvLauncher,
                        testTag = "topbar_tv_launcher_toggle"
                    )
                }
            }
        }

        // ── Main 10-Foot Content Stage ──
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(StudioCanvas)
        ) {
            PerfAnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "TvStudioTabTransition"
            ) { tab ->
                when (tab) {
                    0 -> TvStudioAppsStage(
                        installedApps = installedApps,
                        onCreateClick = onCreateClick,
                        onImportClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        onLaunchApp = onLaunchApp
                    )
                    1 -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 36.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        TvStudioHeader(
                            eyebrow = "APP BUILDER",
                            title = "Create TV Web App",
                            subtitle = "Wrap any website or HTML5 bundle into a dedicated RNA. TV app"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            AppCreationWizardContent(
                                isModal = false,
                                onSaveOnly = onSaveOnlyApp,
                                onAppConfigured = { app, _, _ -> onOpenInstaller(app) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    2 -> TvStudioManageStage(
                        installedApps = installedApps,
                        onLaunchApp = onLaunchApp,
                        onInstallClick = onOpenInstaller,
                        onUpdateApp = onUpdateApp,
                        onExportApp = onExportApp,
                        onUninstallApp = onUninstallApp,
                        onCreateClick = onCreateClick
                    )
                    else -> TvStudioSettingsStage(
                        installedAppsCount = installedApps.size,
                        isDarkTheme = isDarkTheme,
                        onToggleDarkTheme = onToggleDarkTheme,
                        showRecentAppsRow = showRecentAppsRow,
                        onToggleRecentAppsRow = onToggleRecentAppsRow,
                        onClearRecentApps = onClearRecentApps,
                        onImportClick = { filePickerLauncher.launch(arrayOf("*/*")) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TvStudioAppsStage(
    installedApps: List<RnaApp>,
    onCreateClick: () -> Unit,
    onImportClick: () -> Unit,
    onLaunchApp: (RnaApp) -> Unit
) {
    val activeInstalled = remember(installedApps) { installedApps.filter { it.isInstalled } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            TvStudioHeader(
                eyebrow = "RNA STUDIO",
                title = "Your TV Apps",
                subtitle = if (activeInstalled.isEmpty()) {
                    "Create a web app or import a .rna package to start"
                } else {
                    "${activeInstalled.size} installed app${if (activeInstalled.size == 1) "" else "s"} ready to launch"
                },
                modifier = Modifier.weight(1f)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioHeaderActionButton(
                    label = "Import .rna",
                    icon = Icons.Default.FileDownload,
                    primary = false,
                    onClick = onImportClick,
                    testTag = "studio_import_rna_btn"
                )
                StudioHeaderActionButton(
                    label = "New App",
                    icon = Icons.Default.Add,
                    primary = true,
                    onClick = onCreateClick,
                    testTag = "studio_create_app_btn"
                )
            }
        }

        if (activeInstalled.isEmpty()) {
            TvStudioEmptyStage(
                title = "No TV apps installed yet",
                subtitle = "Build a streaming web app, dashboard, or HTML5 game designed for your TV."
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 230.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("studio_apps_grid"),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(activeInstalled, key = { it.id }) { app ->
                    TvStudioAppCard(
                        app = app,
                        onLaunch = { onLaunchApp(app) }
                    )
                }
            }
        }
    }
}

/**
 * 10-Foot TV-First Package Manager Stage (replaces old mobile ManageScreen inside TV Studio).
 */
@Composable
private fun TvStudioManageStage(
    installedApps: List<RnaApp>,
    onLaunchApp: (RnaApp) -> Unit,
    onInstallClick: (RnaApp) -> Unit,
    onUpdateApp: (RnaApp, Int?, Boolean) -> Unit,
    onExportApp: (RnaApp) -> Unit,
    onUninstallApp: (RnaApp) -> Unit,
    onCreateClick: () -> Unit
) {
    var editingApp by remember { mutableStateOf<RnaApp?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            TvStudioHeader(
                eyebrow = "PACKAGE LIBRARY",
                title = "Manage TV Apps",
                subtitle = "${installedApps.size} total · ${installedApps.count { it.isInstalled }} installed on home screen",
                modifier = Modifier.weight(1f)
            )
            StudioHeaderActionButton(
                label = "Create App",
                icon = Icons.Default.Add,
                primary = true,
                onClick = onCreateClick,
                testTag = "studio_manage_create_btn"
            )
        }

        if (installedApps.isEmpty()) {
            TvStudioEmptyStage(
                title = "Your package library is empty",
                subtitle = "Created and imported .rna web apps appear here for editing, exporting, and installation."
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 330.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("studio_manage_grid"),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(installedApps, key = { it.id }) { app ->
                    TvStudioManagePackageCard(
                        app = app,
                        onPrimaryAction = {
                            if (app.isInstalled) onLaunchApp(app) else onInstallClick(app)
                        },
                        onEdit = { editingApp = app },
                        onExport = { onExportApp(app) },
                        onUninstall = { onUninstallApp(app) }
                    )
                }
            }
        }
    }

    editingApp?.let { target ->
        var draftTitle by remember(target.id) { mutableStateOf(target.title) }
        var draftSource by remember(target.id) { mutableStateOf(target.sourceUriOrContent) }
        var draftIconBase64 by remember(target.id) { mutableStateOf(target.iconBase64) }
        var activeStudioPopup by remember(target.id) { mutableStateOf<String?>(null) } // "NAME", "LOGO", "SOURCE"
        var localImages by remember { mutableStateOf<List<File>>(emptyList()) }

        LaunchedEffect(activeStudioPopup) {
            if (activeStudioPopup == "LOGO" && localImages.isEmpty()) {
                localImages = withContext(Dispatchers.IO) {
                    val roots = listOfNotNull(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        Environment.getExternalStorageDirectory()
                    ).distinctBy { it.absolutePath }
                    val found = mutableListOf<File>()
                    val exts = setOf("png", "jpg", "jpeg", "webp")
                    for (root in roots) {
                        if (!root.exists() || !root.canRead()) continue
                        runCatching {
                            root.walkTopDown().maxDepth(3).forEach { f ->
                                if (found.size < 36 && f.isFile && f.extension.lowercase() in exts && f.length() in 512L..(15L * 1024L * 1024L)) {
                                    if (found.none { it.absolutePath == f.absolutePath }) found.add(f)
                                }
                            }
                        }
                    }
                    found
                }
            }
        }

        val liveIconBitmap = remember(draftIconBase64) {
            val raw = draftIconBase64
            if (!raw.isNullOrBlank() && !raw.startsWith("http")) decodeDataUriToImageBitmap(raw) else null
        }

        Dialog(
            onDismissRequest = { editingApp = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = StudioCard,
                border = BorderStroke(1.2.dp, Color(0x3838BDF8)),
                modifier = Modifier
                    .widthIn(min = 420.dp, max = 560.dp)
                    .testTag("studio_edit_app_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header Preview
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(StudioCardElevated)
                                .border(1.dp, StudioBorder, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                liveIconBitmap != null -> Image(
                                    bitmap = liveIconBitmap,
                                    contentDescription = draftTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                draftIconBase64?.startsWith("http") == true -> AsyncImage(
                                    model = draftIconBase64,
                                    contentDescription = draftTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                else -> Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = draftTitle.ifBlank { target.title },
                                color = StudioTextPrimary,
                                fontFamily = DisplayFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (target.sourceType.equals("URL", ignoreCase = true)) draftSource else "Offline HTML5 App",
                                color = StudioTextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(color = StudioBorder)

                    // Select-first sleek tiles
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvStudioEditSelectorTile(
                            title = "App Name",
                            value = draftTitle.ifBlank { target.title },
                            icon = Icons.Default.Edit,
                            accent = CyanPrimary,
                            edited = draftTitle.trim() != target.title,
                            testTag = "studio_edit_tile_name",
                            onClick = { activeStudioPopup = "NAME" }
                        )
                        TvStudioEditSelectorTile(
                            title = "App Logo",
                            value = when {
                                draftIconBase64 != target.iconBase64 -> "Custom Logo Selected"
                                !draftIconBase64.isNullOrBlank() -> "Current Logo"
                                else -> "Default Icon"
                            },
                            icon = Icons.Default.Image,
                            accent = Color(0xFFA78BFA),
                            edited = draftIconBase64 != target.iconBase64,
                            testTag = "studio_edit_tile_logo",
                            onClick = { activeStudioPopup = "LOGO" }
                        )
                        TvStudioEditSelectorTile(
                            title = if (target.sourceType.equals("URL", ignoreCase = true)) "Website URL" else "HTML Source",
                            value = if (target.sourceType.equals("URL", ignoreCase = true)) draftSource else "${draftSource.length} chars",
                            icon = if (target.sourceType.equals("URL", ignoreCase = true)) Icons.Default.Language else Icons.Default.Code,
                            accent = EmeraldSuccess,
                            edited = draftSource.trim() != target.sourceUriOrContent,
                            testTag = "studio_edit_tile_source",
                            onClick = { activeStudioPopup = "SOURCE" }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                    ) {
                        OutlinedButton(
                            onClick = { editingApp = null },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Text("Cancel", color = StudioTextSecondary, fontFamily = BodyFontFamily)
                        }
                        Button(
                            onClick = {
                                val updated = target.copy(
                                    title = draftTitle.trim().ifBlank { target.title },
                                    sourceUriOrContent = draftSource.trim().ifBlank { target.sourceUriOrContent },
                                    iconBase64 = draftIconBase64
                                )
                                onUpdateApp(updated, target.assignedSlot, target.isInstalled)
                                editingApp = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrimary,
                                contentColor = StudioCanvas
                            ),
                            modifier = Modifier.testTag("studio_edit_save_btn")
                        ) {
                            Text("Save Changes", fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Focused Pop-up Editors for Studio App fields
        when (activeStudioPopup) {
            "NAME" -> {
                var fieldDraft by remember(draftTitle) { mutableStateOf(draftTitle) }
                Dialog(onDismissRequest = { activeStudioPopup = null }) {
                    EnableSystemKeyboardInDialog()
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = StudioCard,
                        border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
                        modifier = Modifier.widthIn(min = 340.dp, max = 460.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text("Edit App Name", color = StudioTextPrimary, fontFamily = DisplayFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = fieldDraft,
                                onValueChange = { fieldDraft = it },
                                label = { Text("App Name", fontFamily = BodyFontFamily) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = StudioTextPrimary,
                                    unfocusedTextColor = StudioTextPrimary,
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = StudioBorder,
                                    focusedLabelColor = CyanPrimary,
                                    unfocusedLabelColor = StudioTextSecondary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                            ) {
                                OutlinedButton(onClick = { activeStudioPopup = null }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Cancel", color = StudioTextSecondary)
                                }
                                Button(
                                    onClick = {
                                        draftTitle = fieldDraft.trim().ifBlank { target.title }
                                        activeStudioPopup = null
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = StudioCanvas)
                                ) {
                                    Text("Apply", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            "SOURCE" -> {
                var fieldDraft by remember(draftSource) { mutableStateOf(draftSource) }
                val isUrl = target.sourceType.equals("URL", ignoreCase = true)
                Dialog(onDismissRequest = { activeStudioPopup = null }) {
                    EnableSystemKeyboardInDialog()
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = StudioCard,
                        border = BorderStroke(1.5.dp, EmeraldSuccess.copy(alpha = 0.6f)),
                        modifier = Modifier.widthIn(min = 360.dp, max = 520.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = if (isUrl) "Edit Website URL" else "Edit HTML Source",
                                color = StudioTextPrimary,
                                fontFamily = DisplayFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = fieldDraft,
                                onValueChange = { fieldDraft = it },
                                label = { Text(if (isUrl) "Website URL" else "HTML", fontFamily = BodyFontFamily) },
                                singleLine = isUrl,
                                maxLines = if (isUrl) 1 else 6,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = StudioTextPrimary,
                                    unfocusedTextColor = StudioTextPrimary,
                                    focusedBorderColor = EmeraldSuccess,
                                    unfocusedBorderColor = StudioBorder,
                                    focusedLabelColor = EmeraldSuccess,
                                    unfocusedLabelColor = StudioTextSecondary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                            ) {
                                OutlinedButton(onClick = { activeStudioPopup = null }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Cancel", color = StudioTextSecondary)
                                }
                                Button(
                                    onClick = {
                                        draftSource = fieldDraft.trim().ifBlank { target.sourceUriOrContent }
                                        activeStudioPopup = null
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = StudioCanvas)
                                ) {
                                    Text("Apply", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            "LOGO" -> {
                var logoUrlDraft by remember(draftIconBase64) {
                    mutableStateOf(if (draftIconBase64?.startsWith("http") == true) draftIconBase64.orEmpty() else "")
                }
                Dialog(
                    onDismissRequest = { activeStudioPopup = null },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    EnableSystemKeyboardInDialog()
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = StudioCard,
                        border = BorderStroke(1.5.dp, Color(0x88A78BFA)),
                        modifier = Modifier.widthIn(min = 360.dp, max = 540.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Edit App Logo", color = StudioTextPrimary, fontFamily = DisplayFontFamily, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                if (draftIconBase64 != target.iconBase64) {
                                    OutlinedButton(
                                        onClick = {
                                            draftIconBase64 = target.iconBase64
                                            activeStudioPopup = null
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Reset", fontSize = 12.sp)
                                    }
                                }
                            }

                            if (localImages.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(localImages, key = { it.absolutePath }) { imgFile ->
                                        val thumb = remember(imgFile.absolutePath) {
                                            runCatching {
                                                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                                BitmapFactory.decodeFile(imgFile.absolutePath, opts)?.asImageBitmap()
                                            }.getOrNull()
                                        }
                                        val src = remember { MutableInteractionSource() }
                                        val focused by src.collectIsFocusedAsState()
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(80.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (focused) Color(0xFF1E3A5F) else StudioCardElevated)
                                                .border(
                                                    width = if (focused) 2.dp else 1.dp,
                                                    color = if (focused) Color.White else StudioBorder,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable(interactionSource = src, indication = null) {
                                                    runCatching {
                                                        val decoded = BitmapFactory.decodeFile(imgFile.absolutePath)
                                                        if (decoded != null) {
                                                            val scaled = Bitmap.createScaledBitmap(decoded, 192, 192, true)
                                                            val baos = ByteArrayOutputStream()
                                                            scaled.compress(Bitmap.CompressFormat.PNG, 90, baos)
                                                            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                                                            draftIconBase64 = "data:image/png;base64,$b64"
                                                        }
                                                    }
                                                    activeStudioPopup = null
                                                }
                                                .focusable(interactionSource = src)
                                                .padding(6.dp)
                                        ) {
                                            if (thumb != null) {
                                                Image(
                                                    bitmap = thumb,
                                                    contentDescription = imgFile.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(imgFile.name, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = logoUrlDraft,
                                onValueChange = { logoUrlDraft = it },
                                label = { Text("Logo Image URL (optional)", fontFamily = BodyFontFamily) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = StudioTextPrimary,
                                    unfocusedTextColor = StudioTextPrimary,
                                    focusedBorderColor = Color(0xFFA78BFA),
                                    unfocusedBorderColor = StudioBorder,
                                    focusedLabelColor = Color(0xFFA78BFA),
                                    unfocusedLabelColor = StudioTextSecondary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                            ) {
                                OutlinedButton(onClick = { activeStudioPopup = null }, shape = RoundedCornerShape(12.dp)) {
                                    Text("Cancel", color = StudioTextSecondary)
                                }
                                Button(
                                    onClick = {
                                        if (logoUrlDraft.isNotBlank()) {
                                            draftIconBase64 = logoUrlDraft.trim()
                                        }
                                        activeStudioPopup = null
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA78BFA), contentColor = StudioCanvas)
                                ) {
                                    Text("Apply URL", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvStudioEditSelectorTile(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    edited: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = when {
            focused -> Color.White
            edited -> accent.copy(alpha = 0.14f)
            else -> StudioCardElevated
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = when {
                focused -> Color.White
                edited -> accent.copy(alpha = 0.65f)
                else -> StudioBorder
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .focusable(interactionSource = src)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused) StudioCanvas else accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (focused) Color.White else accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (focused) StudioCanvas else StudioTextPrimary,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = value,
                    color = if (focused) Color(0xFF334155) else StudioTextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = if (focused) StudioCanvas else StudioTextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun TvStudioManagePackageCard(
    app: RnaApp,
    onPrimaryAction: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onUninstall: () -> Unit
) {
    val decodedBitmap = remember(app.iconBase64) {
        val raw = app.iconBase64
        if (!raw.isNullOrBlank()) decodeDataUriToImageBitmap(raw) else null
    }
    val subtitleText = remember(app.sourceType, app.sourceUriOrContent) {
        if (app.sourceType.equals("URL", ignoreCase = true) && app.sourceUriOrContent.isNotBlank()) {
            app.sourceUriOrContent
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
        } else {
            "Offline HTML5 Bundle"
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_manage_card_${app.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioCardElevated),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        decodedBitmap != null -> Image(
                            bitmap = decodedBitmap,
                            contentDescription = app.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        app.iconBase64?.startsWith("http") == true -> AsyncImage(
                            model = app.iconBase64,
                            contentDescription = app.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = app.title,
                            color = StudioTextPrimary,
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (app.isInstalled) EmeraldSuccess.copy(alpha = 0.16f) else StudioCardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (app.isInstalled) EmeraldSuccess.copy(alpha = 0.4f) else StudioBorder
                            )
                        ) {
                            Text(
                                text = if (app.isInstalled) "INSTALLED" else "SAVED",
                                color = if (app.isInstalled) EmeraldSuccess else StudioTextSecondary,
                                fontFamily = MonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.7.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = subtitleText,
                        color = StudioTextSecondary,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioCompactPillButton(
                    label = if (app.isInstalled) "Open" else "Install",
                    icon = if (app.isInstalled) Icons.Default.PlayArrow else Icons.Default.InstallDesktop,
                    accentColor = CyanPrimary,
                    onClick = onPrimaryAction,
                    modifier = Modifier.weight(1f),
                    testTag = "studio_manage_primary_${app.id}"
                )
                StudioCompactPillButton(
                    label = "Edit",
                    icon = Icons.Default.Edit,
                    accentColor = StudioTextPrimary,
                    onClick = onEdit,
                    modifier = Modifier.weight(0.85f),
                    testTag = "studio_manage_edit_${app.id}"
                )
                StudioCompactPillButton(
                    label = "Export",
                    icon = Icons.Default.IosShare,
                    accentColor = StudioTextPrimary,
                    onClick = onExport,
                    modifier = Modifier.weight(0.95f),
                    testTag = "studio_manage_export_${app.id}"
                )
                StudioCompactPillButton(
                    label = "Delete",
                    icon = Icons.Default.DeleteOutline,
                    accentColor = CoralAccent,
                    onClick = onUninstall,
                    modifier = Modifier.weight(0.95f),
                    testTag = "studio_manage_delete_${app.id}"
                )
            }
        }
    }
}

/**
 * 10-Foot TV-First Studio Settings & Tools Stage (replaces old mobile MoreScreen inside TV Studio).
 */
@Composable
private fun TvStudioSettingsStage(
    installedAppsCount: Int,
    isDarkTheme: Boolean,
    onToggleDarkTheme: () -> Unit,
    showRecentAppsRow: Boolean,
    onToggleRecentAppsRow: (Boolean) -> Unit,
    onClearRecentApps: () -> Unit,
    onImportClick: () -> Unit
) {
    val context = LocalContext.current
    var perfMode by remember { mutableStateOf(TvPerformanceMode.isEnabled) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        TvStudioHeader(
            eyebrow = "TV PREFERENCES",
            title = "Studio Settings & Storage",
            subtitle = "Configure display modes, launcher rows, and local packages from your remote"
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("studio_settings_grid"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                TvStudioSettingTile(
                    icon = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                    title = "Workspace Theme",
                    subtitle = if (isDarkTheme) "Obsidian dark canvas active" else "Light surface active",
                    badgeText = if (isDarkTheme) "DARK" else "LIGHT",
                    badgeActive = isDarkTheme,
                    onClick = onToggleDarkTheme,
                    testTag = "studio_setting_theme"
                )
            }
            item {
                TvStudioSettingTile(
                    icon = Icons.Default.History,
                    title = "Recent Apps Row",
                    subtitle = "Show recently opened TV apps on the home screen",
                    badgeText = if (showRecentAppsRow) "ON" else "OFF",
                    badgeActive = showRecentAppsRow,
                    onClick = { onToggleRecentAppsRow(!showRecentAppsRow) },
                    testTag = "studio_setting_recents_row"
                )
            }
            item {
                TvStudioSettingTile(
                    icon = Icons.Default.Speed,
                    title = "Performance",
                    subtitle = "Disable animations across the app",
                    badgeText = if (perfMode) "ON" else "OFF",
                    badgeActive = perfMode,
                    onClick = {
                        val next = !perfMode
                        perfMode = next
                        TvPerformanceMode.setPerformanceMode(context, next)
                    },
                    testTag = "studio_setting_perf_mode"
                )
            }
            item {
                TvStudioSettingTile(
                    icon = Icons.Default.FolderOpen,
                    title = "RNA File Explorer",
                    subtitle = "Browse storage, play MKV/MP4 video with subtitles & audio",
                    badgeText = "OPEN",
                    badgeActive = true,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(context, RnaFileExplorerActivity::class.java))
                        }
                    },
                    testTag = "studio_setting_file_explorer"
                )
            }
            item {
                TvStudioSettingTile(
                    icon = Icons.Default.FileDownload,
                    title = "Import .rna Package",
                    subtitle = "Install an offline web app bundle from local storage",
                    badgeText = "BROWSE",
                    badgeActive = false,
                    onClick = onImportClick,
                    testTag = "studio_setting_import_rna"
                )
            }
            item {
                TvStudioSettingTile(
                    icon = Icons.Default.DeleteOutline,
                    title = "Clear Recent History",
                    subtitle = "Reset recently launched apps list on TV Home",
                    badgeText = "CLEAR",
                    badgeActive = false,
                    onClick = {
                        onClearRecentApps()
                        Toast.makeText(context, "Cleared recent apps history", Toast.LENGTH_SHORT).show()
                    },
                    testTag = "studio_setting_clear_recents"
                )
            }
            item {
                TvStudioSettingTile(
                    icon = Icons.Default.Info,
                    title = "RNA. TV v${BuildConfig.VERSION_NAME}",
                    subtitle = "$installedAppsCount configured packages · com.frostysys.rnatv",
                    badgeText = "v${BuildConfig.VERSION_NAME}",
                    badgeActive = true,
                    onClick = {},
                    testTag = "studio_setting_about"
                )
            }
        }
    }
}

@Composable
private fun TvStudioSettingTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String,
    badgeActive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatPerf(
        targetValue = if (focused) 1.02f else 1f,
        label = "StudioSettingScale"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (focused) Color.White else StudioCard,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Color.White else StudioBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (focused) StudioCanvas else StudioCardElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (focused) Color.White else if (badgeActive) CyanPrimary else StudioTextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    color = if (focused) StudioCanvas else StudioTextPrimary,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = if (focused) Color(0xFF334155) else StudioTextSecondary,
                    fontFamily = BodyFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    focused -> StudioCanvas
                    badgeActive -> CyanPrimary.copy(alpha = 0.16f)
                    else -> StudioCardElevated
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        focused -> StudioCanvas
                        badgeActive -> CyanPrimary.copy(alpha = 0.45f)
                        else -> StudioBorder
                    }
                )
            ) {
                Text(
                    text = badgeText,
                    color = when {
                        focused -> Color.White
                        badgeActive -> CyanPrimary
                        else -> StudioTextSecondary
                    },
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioCompactPillButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (focused) Color.White else StudioCardElevated,
        border = BorderStroke(
            width = if (focused) 1.8.dp else 1.dp,
            color = if (focused) Color.White else StudioBorder
        ),
        modifier = modifier
            .height(38.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) StudioCanvas else accentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = if (focused) StudioCanvas else accentColor,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TvStudioEmptyStage(
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = StudioCard,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(260.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(StudioCardElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Widgets,
                    contentDescription = null,
                    tint = CyanPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = title,
                color = StudioTextPrimary,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                letterSpacing = (-0.4).sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = StudioTextSecondary,
                fontFamily = BodyFontFamily,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun TvStudioAppCard(
    app: RnaApp,
    onLaunch: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val cardScale by animateFloatPerf(
        targetValue = if (focused) 1.03f else 1f,
        label = "StudioAppCardScale"
    )
    val decodedBitmap = remember(app.iconBase64) {
        val raw = app.iconBase64
        if (!raw.isNullOrBlank()) {
            decodeDataUriToImageBitmap(raw)
        } else null
    }
    val subtitleText = remember(app.sourceType, app.sourceUriOrContent) {
        if (app.sourceType.equals("URL", ignoreCase = true) && app.sourceUriOrContent.isNotBlank()) {
            app.sourceUriOrContent
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
        } else {
            "Offline HTML5 App"
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (focused) Color.White else StudioCard,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Color.White else StudioBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .scale(cardScale)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onLaunch() }
            .testTag("studio_app_card_${app.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (focused) Color(0xFF0E1320) else StudioCardElevated),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        decodedBitmap != null -> Image(
                            bitmap = decodedBitmap,
                            contentDescription = app.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        app.iconBase64?.startsWith("http") == true -> AsyncImage(
                            model = app.iconBase64,
                            contentDescription = app.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (focused) Color(0xFF0A0D14) else StudioCardElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Launch ${app.title}",
                        tint = if (focused) Color.White else CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = app.title,
                    color = if (focused) Color(0xFF070A12) else StudioTextPrimary,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    color = if (focused) Color(0xFF334155) else StudioTextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TvStudioHeader(
    eyebrow: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = eyebrow,
            color = CyanPrimary,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 1.4.sp
        )
        Text(
            text = title,
            color = StudioTextPrimary,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.7).sp
        )
        Text(
            text = subtitle,
            color = StudioTextSecondary,
            fontFamily = BodyFontFamily,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun StudioHeaderActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatPerf(
        targetValue = if (focused) 1.04f else 1f,
        label = "StudioActionBtnScale"
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            focused -> Color.White
            primary -> CyanPrimary
            else -> StudioCardElevated
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = when {
                focused -> Color.White
                primary -> Color.Transparent
                else -> StudioBorder
            }
        ),
        modifier = Modifier
            .height(44.dp)
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused || primary) StudioCanvas else StudioTextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (focused || primary) StudioCanvas else StudioTextPrimary,
                fontFamily = BodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        }
    }
}

@Composable
private fun StudioRailItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            focused -> Color.White
            selected -> StudioCardElevated
            else -> Color.Transparent
        },
        border = when {
            focused -> BorderStroke(1.5.dp, Color.White)
            selected -> BorderStroke(1.dp, Color(0x2AFFFFFF))
            else -> null
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    focused -> StudioCanvas
                    selected -> CyanPrimary
                    else -> StudioTextSecondary
                },
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = when {
                    focused -> StudioCanvas
                    selected -> StudioTextPrimary
                    else -> StudioTextSecondary
                },
                fontFamily = BodyFontFamily,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudioRailPrimaryAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (focused) Color.White else CyanPrimary.copy(alpha = 0.14f),
        border = BorderStroke(
            width = if (focused) 1.5.dp else 1.dp,
            color = if (focused) Color.White else CyanPrimary.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (focused) StudioCanvas else CyanPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (focused) StudioCanvas else StudioTextPrimary,
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}
