package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.frostysys.RnaApplication
import com.frostysys.WebContainerActivity
import com.frostysys.data.model.RnaApp
import com.frostysys.runtime.RnaAppManifest
import com.frostysys.runtime.RnaAssetServer
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

private data class SandboxPreset(
    val id: String,
    val name: String,
    val badge: String,
    val entry: String,
    val type: String,
    val uaMode: String,
    val navMode: String,
    val icon: ImageVector,
    val accent: Color,
    val editableUrl: Boolean = false
)

private val CURATED_PRESETS = listOf(
    SandboxPreset(
        id = "rna_wasm_demo",
        name = "Wasm Demo",
        badge = "OFFLINE WASM",
        entry = RnaAssetServer.WASM_DEMO_ENTRY_URL,
        type = RnaAppManifest.TYPE_WASM_BUNDLE,
        uaMode = RnaAppManifest.UA_TV,
        navMode = RnaAppManifest.NAV_DPAD,
        icon = Icons.Default.Code,
        accent = EmeraldSuccess
    ),
    SandboxPreset(
        id = "preset_xbox_cloud",
        name = "Xbox Cloud Gaming",
        badge = "PASSTHROUGH",
        entry = "https://www.xbox.com/play",
        type = RnaAppManifest.TYPE_WEB,
        uaMode = RnaAppManifest.UA_DESKTOP,
        navMode = RnaAppManifest.NAV_PASSTHROUGH,
        icon = Icons.Default.Gamepad,
        accent = Color(0xFF22C55E)
    ),
    SandboxPreset(
        id = "preset_discord",
        name = "Discord",
        badge = "DESKTOP",
        entry = "https://discord.com/app",
        type = RnaAppManifest.TYPE_WEB,
        uaMode = RnaAppManifest.UA_DESKTOP,
        navMode = RnaAppManifest.NAV_CURSOR,
        icon = Icons.Default.Forum,
        accent = Color(0xFF818CF8)
    ),
    SandboxPreset(
        id = "preset_pairdrop",
        name = "PairDrop",
        badge = "D-PAD",
        entry = "https://pairdrop.net",
        type = RnaAppManifest.TYPE_WEB,
        uaMode = RnaAppManifest.UA_DESKTOP,
        navMode = RnaAppManifest.NAV_DPAD,
        icon = Icons.Default.Share,
        accent = CyanPrimary
    ),
    SandboxPreset(
        id = "preset_home_assistant",
        name = "Home Assistant",
        badge = "SELF-HOSTED",
        entry = "http://homeassistant.local:8123",
        type = RnaAppManifest.TYPE_WEB,
        uaMode = RnaAppManifest.UA_DESKTOP,
        navMode = RnaAppManifest.NAV_CURSOR,
        icon = Icons.Default.Home,
        accent = AmberAccent,
        editableUrl = true
    )
)

/**
 * D-Pad-first Sandboxed Web & Wasm App Hub matching RNA TV's dark aesthetic.
 */
@Composable
fun RnaSandboxHubOverlay(
    context: Context,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val firstTileFocus = remember { FocusRequester() }
    var showAddWebDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<SandboxPreset?>(null) }
    var isImportingBundle by remember { mutableStateOf(false) }

    val bundlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImportingBundle = true
        scope.launch {
            val result = RnaAssetServer.extractRnaBundle(context, uri)
            isImportingBundle = false
            result.onSuccess { imported ->
                val repo = (context.applicationContext as RnaApplication).repository
                val newApp = RnaApp(
                    id = UUID.randomUUID().toString(),
                    packageName = "com.rna.bundle.${imported.manifest.id}",
                    title = imported.manifest.name,
                    version = imported.manifest.version,
                    sourceType = "BUNDLE",
                    sourceUriOrContent = imported.entryVirtualUrl,
                    isTvEnabled = true,
                    isTvFavorite = true,
                    defaultInputMode = if (imported.manifest.defaultNavMode == RnaAppManifest.NAV_CURSOR) "MOUSE" else imported.manifest.defaultNavMode.uppercase(),
                    permissions = imported.manifest.permissions.toList(),
                    showLoadingBar = true,
                    loadingBarColor = "#38BDF8"
                )
                repo.installApp(newApp, useSlotAlias = false, pinShortcut = false)
                Toast.makeText(context, "Loaded ${imported.manifest.name}", Toast.LENGTH_SHORT).show()
                launchManifest(context, imported.manifest)
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Invalid .rna bundle", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstTileFocus.requestFocus() }
    }

    BackHandler {
        if (showAddWebDialog || editingPreset != null) {
            showAddWebDialog = false
            editingPreset = null
        } else {
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF50A0E17))
            .testTag("rna_sandbox_hub_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 42.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = "Web & Wasm Hub",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HubHeaderButton(
                        label = "Add Web App",
                        icon = Icons.Default.Add,
                        accent = CyanPrimary,
                        onClick = { showAddWebDialog = true },
                        testTag = "sandbox_hub_add_web_btn"
                    )
                    HubHeaderButton(
                        label = if (isImportingBundle) "Loading…" else "Load .rna",
                        icon = Icons.Default.FolderOpen,
                        accent = EmeraldSuccess,
                        onClick = {
                            if (!isImportingBundle) {
                                bundlePickerLauncher.launch(arrayOf("*/*"))
                            }
                        },
                        testTag = "sandbox_hub_load_rna_btn"
                    )
                    HubHeaderButton(
                        label = "Close",
                        icon = Icons.Default.Close,
                        accent = Color(0xFF94A3B8),
                        onClick = onDismiss,
                        testTag = "sandbox_hub_close_btn"
                    )
                }
            }

            // Starter Preset Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(CURATED_PRESETS, key = { _, p -> p.id }) { idx, preset ->
                    SandboxPresetCard(
                        preset = preset,
                        onClick = {
                            if (preset.editableUrl) {
                                editingPreset = preset
                            } else {
                                launchManifest(
                                    context,
                                    RnaAppManifest(
                                        id = preset.id,
                                        name = preset.name,
                                        version = "1.0.0",
                                        type = preset.type,
                                        entry = preset.entry,
                                        userAgentMode = preset.uaMode,
                                        defaultNavMode = preset.navMode,
                                        enableAdBlock = preset.type != RnaAppManifest.TYPE_WASM_BUNDLE
                                    )
                                )
                            }
                        },
                        modifier = if (idx == 0) Modifier.focusRequester(firstTileFocus) else Modifier
                    )
                }
            }
        }
    }

    if (showAddWebDialog) {
        AddCustomWebAppDialog(
            initialName = "",
            initialUrl = "https://",
            initialUa = RnaAppManifest.UA_DESKTOP,
            initialNav = RnaAppManifest.NAV_DPAD,
            allowPin = true,
            onDismiss = { showAddWebDialog = false },
            onSubmit = { name, url, ua, nav, pin ->
                showAddWebDialog = false
                val manifest = RnaAppManifest(
                    id = RnaAppManifest.sanitizeId(name.lowercase()),
                    name = name,
                    version = "1.0.0",
                    type = RnaAppManifest.TYPE_WEB,
                    entry = url,
                    userAgentMode = ua,
                    defaultNavMode = nav,
                    enableAdBlock = true
                )
                if (pin) {
                    scope.launch {
                        val repo = (context.applicationContext as RnaApplication).repository
                        val perms = mutableListOf(
                            RnaAppManifest.PERM_INTERNET,
                            RnaAppManifest.PERM_STORAGE,
                            RnaAppManifest.PERM_TOAST,
                            RnaAppManifest.PERM_NAV,
                            RnaAppManifest.PERM_EXIT
                        )
                        if (ua == RnaAppManifest.UA_DESKTOP) perms.add("ua_desktop")
                        repo.installApp(
                            RnaApp(
                                id = UUID.randomUUID().toString(),
                                packageName = "com.rna.web.${manifest.id}",
                                title = name,
                                version = "1.0.0",
                                sourceType = "URL",
                                sourceUriOrContent = url,
                                isTvEnabled = true,
                                isTvFavorite = true,
                                defaultInputMode = if (nav == RnaAppManifest.NAV_CURSOR) "MOUSE" else nav.uppercase(),
                                permissions = perms
                            ),
                            useSlotAlias = false,
                            pinShortcut = false
                        )
                        Toast.makeText(context, "Pinned $name", Toast.LENGTH_SHORT).show()
                    }
                }
                launchManifest(context, manifest)
            }
        )
    }

    editingPreset?.let { preset ->
        AddCustomWebAppDialog(
            initialName = preset.name,
            initialUrl = preset.entry,
            initialUa = preset.uaMode,
            initialNav = preset.navMode,
            allowPin = true,
            onDismiss = { editingPreset = null },
            onSubmit = { name, url, ua, nav, pin ->
                editingPreset = null
                val manifest = RnaAppManifest(
                    id = preset.id,
                    name = name,
                    version = "1.0.0",
                    type = RnaAppManifest.TYPE_WEB,
                    entry = url,
                    userAgentMode = ua,
                    defaultNavMode = nav,
                    enableAdBlock = false
                )
                if (pin) {
                    scope.launch {
                        val repo = (context.applicationContext as RnaApplication).repository
                        repo.installApp(
                            RnaApp(
                                id = UUID.randomUUID().toString(),
                                packageName = "com.rna.preset.${preset.id}",
                                title = name,
                                version = "1.0.0",
                                sourceType = "URL",
                                sourceUriOrContent = url,
                                isTvEnabled = true,
                                isTvFavorite = true,
                                defaultInputMode = if (nav == RnaAppManifest.NAV_CURSOR) "MOUSE" else nav.uppercase(),
                                permissions = listOf("internet", "storage", "toast", "nav", "exit", "ua_desktop")
                            ),
                            useSlotAlias = false,
                            pinShortcut = false
                        )
                        Toast.makeText(context, "Pinned $name", Toast.LENGTH_SHORT).show()
                    }
                }
                launchManifest(context, manifest)
            }
        )
    }
}

private fun launchManifest(context: Context, manifest: RnaAppManifest) {
    val intent = Intent(context, WebContainerActivity::class.java).apply {
        WebContainerActivity.markInternalIntent(this)
        putExtra(WebContainerActivity.EXTRA_MANIFEST_JSON, manifest.toJsonString())
        putExtra(WebContainerActivity.EXTRA_DIRECT_URL, manifest.entry)
        putExtra(WebContainerActivity.EXTRA_DIRECT_TITLE, manifest.name)
        putExtra(WebContainerActivity.EXTRA_BROWSER_MODE, false)
        putExtra(WebContainerActivity.EXTRA_USER_AGENT_MODE, manifest.userAgentMode)
        putExtra(WebContainerActivity.EXTRA_DEFAULT_NAV_MODE, manifest.defaultNavMode)
        putExtra(WebContainerActivity.EXTRA_ENABLE_ADBLOCK, manifest.enableAdBlock)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

@Composable
private fun HubHeaderButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (focused) Color.White else Color(0xFF171E30),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) accent else Color(0x33FFFFFF)),
        modifier = Modifier
            .height(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else false
            }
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
                contentDescription = label,
                tint = if (focused) Color(0xFF0A0E17) else accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0E17) else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun SandboxPresetCard(
    preset: SandboxPreset,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (focused) Color(0xFF1F2B47) else Color(0xFF141A2A),
        border = BorderStroke(
            width = if (focused) 3.dp else 1.2.dp,
            color = if (focused) preset.accent else Color(0x28FFFFFF)
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .scale(if (focused) 1.03f else 1f)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else false
            }
            .clickable { onClick() }
            .testTag("sandbox_preset_${preset.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = preset.accent.copy(alpha = 0.2f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = preset.icon,
                            contentDescription = preset.name,
                            tint = preset.accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = preset.accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = preset.badge,
                        color = preset.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = preset.name,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AddCustomWebAppDialog(
    initialName: String,
    initialUrl: String,
    initialUa: String,
    initialNav: String,
    allowPin: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (name: String, url: String, uaMode: String, navMode: String, pinToHome: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl) }
    var uaMode by remember { mutableStateOf(initialUa) }
    var navMode by remember { mutableStateOf(initialNav) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141928),
            border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
            modifier = Modifier.widthIn(min = 380.dp, max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add Web App",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("App Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = Color(0xFF3E4760),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; errorMsg = null },
                    label = { Text("URL") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = Color(0xFF3E4760),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeSelectButton(
                        label = "Desktop",
                        selected = uaMode == RnaAppManifest.UA_DESKTOP,
                        onClick = { uaMode = RnaAppManifest.UA_DESKTOP },
                        modifier = Modifier.weight(1f)
                    )
                    ModeSelectButton(
                        label = "TV",
                        selected = uaMode == RnaAppManifest.UA_TV,
                        onClick = { uaMode = RnaAppManifest.UA_TV },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeSelectButton(
                        label = "D-Pad",
                        selected = navMode == RnaAppManifest.NAV_DPAD,
                        onClick = { navMode = RnaAppManifest.NAV_DPAD },
                        modifier = Modifier.weight(1f)
                    )
                    ModeSelectButton(
                        label = "Cursor",
                        selected = navMode == RnaAppManifest.NAV_CURSOR,
                        onClick = { navMode = RnaAppManifest.NAV_CURSOR },
                        modifier = Modifier.weight(1f)
                    )
                    ModeSelectButton(
                        label = "Pass",
                        selected = navMode == RnaAppManifest.NAV_PASSTHROUGH,
                        onClick = { navMode = RnaAppManifest.NAV_PASSTHROUGH },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = Color(0xFFFB7185),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFFCBD5E1))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val trimmedUrl = url.trim().let {
                                if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
                            }
                            if (!RnaAppManifest.isSafeEntry(trimmedUrl, RnaAppManifest.TYPE_WEB)) {
                                errorMsg = "Enter a valid http:// or https:// URL"
                                return@Button
                            }
                            val safeName = name.trim().ifBlank { "Web App" }.take(32)
                            onSubmit(safeName, trimmedUrl, uaMode, navMode, allowPin)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPrimary,
                            contentColor = Color(0xFF0A0E17)
                        )
                    ) {
                        Text(if (allowPin) "Pin & Launch" else "Launch", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeSelectButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            focused -> Color.White
            selected -> CyanPrimary.copy(alpha = 0.25f)
            else -> Color(0xFF1F273B)
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) CyanPrimary else if (selected) CyanPrimary else Color(0x33FFFFFF)
        ),
        modifier = modifier
            .height(48.dp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .onKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else false
            }
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (focused) Color(0xFF0A0E17) else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
