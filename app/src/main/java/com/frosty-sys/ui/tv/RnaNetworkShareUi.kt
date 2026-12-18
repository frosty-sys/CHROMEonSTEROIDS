package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NetworkShareBrowserStage(
    activeShare: SavedNetworkShare?,
    currentSubPath: String,
    isUltraMode: Boolean,
    firstItemFocusRequester: FocusRequester,
    onSelectShare: (SavedNetworkShare) -> Unit,
    onNavigateSubPath: (String) -> Unit,
    onStreamRemoteVideo: (streamUrl: String, title: String, identityKey: String) -> Unit,
    onOpenDownloadedAudio: (File) -> Unit,
    onOpenDownloadedImage: (File) -> Unit,
    onRequestApkInstall: (File) -> Unit,
    onCloseSharesRoot: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var savedShares by remember { mutableStateOf(RnaNetworkShareEngine.loadSavedShares(context)) }
    var shareEntries by remember { mutableStateOf<List<RemoteShareEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var editingShareTarget by remember { mutableStateOf<SavedNetworkShare?>(null) }
    var showAddShareDialog by remember { mutableStateOf(false) }
    var contextEntryTarget by remember { mutableStateOf<RemoteShareEntry?>(null) }

    var transferringLabel by remember { mutableStateOf<String?>(null) }
    var transferReadBytes by remember { mutableLongStateOf(0L) }
    var transferTotalBytes by remember { mutableLongStateOf(0L) }

    LaunchedEffect(activeShare?.id, currentSubPath, reloadNonce) {
        val share = activeShare
        if (share == null) {
            savedShares = RnaNetworkShareEngine.loadSavedShares(context)
            shareEntries = emptyList()
            loadError = null
            isLoading = false
        } else {
            isLoading = true
            loadError = null
            val res = RnaNetworkShareEngine.listShareDirectory(share, currentSubPath)
            res.onSuccess { list ->
                shareEntries = list
            }.onFailure { err ->
                shareEntries = emptyList()
                loadError = err.message ?: "Connection failed"
            }
            isLoading = false
        }
    }

    fun startTransferToCacheAndHandle(
        share: SavedNetworkShare,
        entry: RemoteShareEntry,
        saveToDownloadsOnly: Boolean = false
    ) {
        val destDir = if (saveToDownloadsOnly) {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "browser_downloads")
        } else {
            File(context.cacheDir, "network_share_cache")
        }
        destDir.mkdirs()
        val destFile = File(destDir, entry.name)

        transferringLabel = entry.name
        transferReadBytes = 0L
        transferTotalBytes = entry.sizeBytes.coerceAtLeast(1L)

        scope.launch {
            val result = RnaNetworkShareEngine.downloadRemoteFile(
                share = share,
                entry = entry,
                destFile = destFile,
                onProgress = { read, total ->
                    transferReadBytes = read
                    if (total > 0L) transferTotalBytes = total
                }
            )
            transferringLabel = null
            result.onSuccess { file ->
                if (saveToDownloadsOnly) {
                    Toast.makeText(context, "Saved to Downloads/${file.name}", Toast.LENGTH_LONG).show()
                } else {
                    when {
                        RnaNetworkShareEngine.isApkEntry(entry) -> onRequestApkInstall(file)
                        RnaNetworkShareEngine.isRnaEntry(entry) -> launchRnaPackageInstaller(context, file)
                        RnaNetworkShareEngine.isAudioEntry(entry) -> onOpenDownloadedAudio(file)
                        RnaNetworkShareEngine.isImageEntry(entry) -> onOpenDownloadedImage(file)
                        else -> launchOpenWithChooser(context, file)
                    }
                }
            }.onFailure { err ->
                Toast.makeText(context, "Transfer failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun activateRemoteEntry(entry: RemoteShareEntry) {
        val share = activeShare ?: return
        if (entry.isDirectory) {
            onNavigateSubPath(entry.relativePath)
            return
        }
        if (RnaNetworkShareEngine.isVideoEntry(entry)) {
            val streamUrl = RnaNetworkShareEngine.StreamProxy.registerStream(share, entry)
            onStreamRemoteVideo(
                streamUrl,
                entry.name,
                share.buildResumeKey(entry.relativePath)
            )
            return
        }
        startTransferToCacheAndHandle(share, entry, saveToDownloadsOnly = false)
    }

    BackHandler(enabled = showAddShareDialog || editingShareTarget != null || contextEntryTarget != null) {
        when {
            contextEntryTarget != null -> contextEntryTarget = null
            showAddShareDialog -> showAddShareDialog = false
            editingShareTarget != null -> editingShareTarget = null
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Action Toolbar for Network Shares
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Lan,
                    contentDescription = null,
                    tint = CyanPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (activeShare == null) {
                        "Network Shares"
                    } else {
                        val pathDisplay = currentSubPath.trim('/').let { if (it.isBlank()) "/" else "/$it" }
                        "${activeShare.name} • $pathDisplay"
                    },
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeShare == null) {
                    ShareToolbarButton(
                        label = "Add Share",
                        icon = Icons.Default.Add,
                        accentColor = CyanPrimary,
                        testTag = "net_share_add_btn",
                        onClick = { showAddShareDialog = true }
                    )
                } else {
                    ShareToolbarButton(
                        label = "Shares",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        accentColor = Color(0xFF94A3B8),
                        testTag = "net_share_root_btn",
                        onClick = onCloseSharesRoot
                    )
                    ShareToolbarButton(
                        label = "Refresh",
                        icon = Icons.Default.Refresh,
                        accentColor = CyanPrimary,
                        testTag = "net_share_refresh_btn",
                        onClick = { reloadNonce++ }
                    )
                }
            }
        }

        if (activeShare == null) {
            if (savedShares.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isUltraMode) Color(0xFF101522) else Color(0xFF111829))
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lan,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "No SMB or WebDAV shares saved",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        ShareToolbarButton(
                            label = "Add Share",
                            icon = Icons.Default.Add,
                            accentColor = CyanPrimary,
                            testTag = "net_share_empty_add_btn",
                            modifier = Modifier.focusRequester(firstItemFocusRequester),
                            onClick = { showAddShareDialog = true }
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(savedShares, key = { _, s -> s.id }) { idx, share ->
                        SavedShareRowCard(
                            share = share,
                            isUltraMode = isUltraMode,
                            modifier = if (idx == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
                            onOpen = { onSelectShare(share) },
                            onEdit = { editingShareTarget = share },
                            onDelete = {
                                RnaNetworkShareEngine.deleteShare(context, share.id)
                                savedShares = RnaNetworkShareEngine.loadSavedShares(context)
                            }
                        )
                    }
                }
            }
        } else {
            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CyanPrimary)
                    }
                }
                loadError != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF13192B))
                            .border(1.dp, Color(0x44EF4444), RoundedCornerShape(18.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOff,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = loadError ?: "Unable to connect",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            ShareToolbarButton(
                                label = "Retry",
                                icon = Icons.Default.Refresh,
                                accentColor = CyanPrimary,
                                testTag = "net_share_retry_btn",
                                modifier = Modifier.focusRequester(firstItemFocusRequester),
                                onClick = { reloadNonce++ }
                            )
                        }
                    }
                }
                shareEntries.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Folder is empty",
                            color = Color(0xFF94A3B8),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(shareEntries, key = { _, e -> e.relativePath }) { idx, entry ->
                            RemoteEntryRowCard(
                                entry = entry,
                                isUltraMode = isUltraMode,
                                modifier = if (idx == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
                                onActivate = { activateRemoteEntry(entry) },
                                onMoreActions = { contextEntryTarget = entry }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddShareDialog || editingShareTarget != null) {
        AddOrEditNetworkShareDialog(
            initialShare = editingShareTarget,
            onDismiss = {
                showAddShareDialog = false
                editingShareTarget = null
            },
            onSave = { saved ->
                RnaNetworkShareEngine.saveShare(context, saved)
                savedShares = RnaNetworkShareEngine.loadSavedShares(context)
                showAddShareDialog = false
                editingShareTarget = null
            }
        )
    }

    val actionEntry = contextEntryTarget
    if (actionEntry != null && activeShare != null) {
        val focusFirst = remember { FocusRequester() }
        LaunchedEffect(actionEntry.relativePath) {
            delay(50L)
            runCatching { focusFirst.requestFocus() }
        }
        Dialog(onDismissRequest = { contextEntryTarget = null }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF111827),
                border = BorderStroke(1.5.dp, Color(0x38FFFFFF)),
                modifier = Modifier.width(420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = actionEntry.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!actionEntry.isDirectory) {
                        Box(modifier = Modifier.focusRequester(focusFirst)) {
                            ShareMenuActionRow(
                                label = when {
                                    RnaNetworkShareEngine.isVideoEntry(actionEntry) -> "Stream Video"
                                    RnaNetworkShareEngine.isApkEntry(actionEntry) -> "Install APK"
                                    else -> "Open"
                                },
                                icon = if (RnaNetworkShareEngine.isVideoEntry(actionEntry)) Icons.Default.PlayArrow else Icons.Default.Android
                            ) {
                                contextEntryTarget = null
                                activateRemoteEntry(actionEntry)
                            }
                        }
                        ShareMenuActionRow(
                            label = "Save to Downloads",
                            icon = Icons.Default.Download
                        ) {
                            contextEntryTarget = null
                            startTransferToCacheAndHandle(activeShare, actionEntry, saveToDownloadsOnly = true)
                        }
                    } else {
                        Box(modifier = Modifier.focusRequester(focusFirst)) {
                            ShareMenuActionRow(
                                label = "Open Folder",
                                icon = Icons.Default.Folder
                            ) {
                                contextEntryTarget = null
                                activateRemoteEntry(actionEntry)
                            }
                        }
                    }
                    ShareMenuActionRow(
                        label = "Cancel",
                        icon = Icons.Default.Close
                    ) {
                        contextEntryTarget = null
                    }
                }
            }
        }
    }

    if (transferringLabel != null) {
        Dialog(onDismissRequest = {}) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF111827),
                border = BorderStroke(1.5.dp, CyanPrimary),
                modifier = Modifier.width(420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = transferringLabel.orEmpty(),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val progress = (transferReadBytes.toFloat() / transferTotalBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        color = CyanPrimary,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "${formatBytesSize(transferReadBytes)} / ${formatBytesSize(transferTotalBytes)}",
                        color = Color(0xFF94A3B8),
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedShareRowCard(
    share: SavedNetworkShare,
    isUltraMode: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Color(0xFF1E2B45) else if (isUltraMode) Color(0xFF101522) else Color(0xFF111829))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) CyanPrimary else Color.White.copy(alpha = 0.1f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("net_share_card_${share.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CyanPrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Storage,
                    contentDescription = share.name,
                    tint = CyanPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = share.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val pathSuffix = share.shareOrBasePath.trim('/').let { if (it.isBlank()) "" else "/$it" }
                Text(
                    text = "${share.protocol.label} • ${share.host}$pathSuffix",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontFamily = MonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShareSmallIconBtn(
                icon = Icons.Default.Edit,
                contentDescription = "Edit Share",
                tint = CyanPrimary,
                onClick = onEdit
            )
            ShareSmallIconBtn(
                icon = Icons.Default.DeleteOutline,
                contentDescription = "Delete Share",
                tint = Color(0xFFEF4444),
                onClick = onDelete
            )
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteEntryRowCard(
    entry: RemoteShareEntry,
    isUltraMode: Boolean,
    modifier: Modifier = Modifier,
    onActivate: () -> Unit,
    onMoreActions: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val (icon, tint) = when {
        entry.isDirectory -> Icons.Default.Folder to CyanPrimary
        RnaNetworkShareEngine.isVideoEntry(entry) -> Icons.Default.Movie to Color(0xFFA855F7)
        RnaNetworkShareEngine.isAudioEntry(entry) -> Icons.Default.AudioFile to Color(0xFFF59E0B)
        RnaNetworkShareEngine.isImageEntry(entry) -> Icons.Default.Image to Color(0xFFEC4899)
        RnaNetworkShareEngine.isApkEntry(entry) -> Icons.Default.Android to EmeraldSuccess
        RnaNetworkShareEngine.isRnaEntry(entry) -> Icons.Default.Apps to CyanPrimary
        else -> Icons.AutoMirrored.Filled.InsertDriveFile to Color(0xFF94A3B8)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Color(0xFF1E2B45) else if (isUltraMode) Color(0xFF101522) else Color(0xFF111829))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) CyanPrimary else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                onClick = onActivate,
                onLongClick = onMoreActions
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = entry.name,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (entry.isDirectory) "Folder" else formatBytesSize(entry.sizeBytes),
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!entry.isDirectory) {
                ShareSmallIconBtn(
                    icon = Icons.Default.Download,
                    contentDescription = "Save to Downloads",
                    tint = EmeraldSuccess,
                    onClick = onMoreActions
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
private fun ShareSmallIconBtn(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (focused) Color.White else Color(0xFF1E293B),
        border = BorderStroke(1.dp, if (focused) tint else Color.White.copy(alpha = 0.12f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (focused) Color(0xFF0A0F1A) else tint,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun ShareToolbarButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) accentColor else Color(0xFF1E293B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (focused) Color(0xFF090D16) else Color.White,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            color = if (focused) Color(0xFF090D16) else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ShareMenuActionRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) CyanPrimary else Color(0xFF1E293B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(12.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (focused) Color(0xFF090D16) else Color.White,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            color = if (focused) Color(0xFF090D16) else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun AddOrEditNetworkShareDialog(
    initialShare: SavedNetworkShare?,
    onDismiss: () -> Unit,
    onSave: (SavedNetworkShare) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var protocol by remember { mutableStateOf(initialShare?.protocol ?: NetworkShareProtocol.SMB) }
    var nameText by remember { mutableStateOf(initialShare?.name.orEmpty()) }
    var hostText by remember { mutableStateOf(initialShare?.host.orEmpty()) }
    var sharePathText by remember { mutableStateOf(initialShare?.shareOrBasePath.orEmpty()) }
    var portText by remember {
        mutableStateOf(
            initialShare?.port?.takeIf { it > 0 }?.toString()
                ?: if (protocol == NetworkShareProtocol.SMB) "445" else "80"
        )
    }
    var anonymous by remember { mutableStateOf(initialShare?.anonymous ?: false) }
    var usernameText by remember { mutableStateOf(initialShare?.username.orEmpty()) }
    var passwordText by remember { mutableStateOf(initialShare?.password.orEmpty()) }

    var testingConnection by remember { mutableStateOf(false) }
    var testStatusText by remember { mutableStateOf<String?>(null) }

    // 0: name, 1: host, 2: path, 3: port, 4: username, 5: password
    var activeRnaKbField by remember { mutableIntStateOf(-1) }
    val firstFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { firstFocus.requestFocus() }
    }

    fun buildCandidateShare(): SavedNetworkShare {
        val defaultPort = when {
            protocol == NetworkShareProtocol.SMB -> 445
            hostText.trim().startsWith("https://", ignoreCase = true) -> 443
            else -> 80
        }
        val cleanHost = hostText.trim()
        return SavedNetworkShare(
            id = initialShare?.id ?: UUID.randomUUID().toString(),
            name = nameText.trim().ifBlank { cleanHost.ifBlank { "Network Share" } },
            protocol = protocol,
            host = cleanHost,
            port = portText.trim().toIntOrNull() ?: defaultPort,
            shareOrBasePath = sharePathText.trim(),
            username = if (anonymous) "" else usernameText.trim(),
            password = if (anonymous) "" else passwordText,
            anonymous = anonymous
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF101626),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.65f)),
                modifier = Modifier
                    .width(540.dp)
                    .heightIn(max = 580.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(22.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (initialShare == null) "Add Network Share" else "Edit Network Share",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NetworkShareProtocol.entries.forEachIndexed { idx, proto ->
                            val selected = protocol == proto
                            var pf by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .then(if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (pf) Color.White else if (selected) CyanPrimary else Color(0xFF1E293B))
                                    .border(
                                        1.dp,
                                        if (pf || selected) CyanPrimary else Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .onFocusChanged { pf = it.isFocused }
                                    .focusable()
                                    .clickable {
                                        protocol = proto
                                        if (portText == "445" || portText == "80" || portText == "443" || portText.isBlank()) {
                                            portText = if (proto == NetworkShareProtocol.SMB) "445" else "80"
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                                    .testTag("net_share_proto_${proto.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = proto.label,
                                    color = if (pf || selected) Color(0xFF070A12) else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    @Composable
                    fun shareTextField(
                        label: String,
                        value: String,
                        fieldId: Int,
                        isPassword: Boolean = false,
                        onChange: (String) -> Unit
                    ) {
                        val fReq = remember { FocusRequester() }
                        OutlinedTextField(
                            value = value,
                            onValueChange = onChange,
                            label = { Text(label) },
                            singleLine = true,
                            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanPrimary,
                                unfocusedBorderColor = Color(0x44FFFFFF),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedLabelColor = CyanPrimary,
                                unfocusedLabelColor = Color(0xFF94A3B8),
                                focusedContainerColor = Color(0xFF0A0F1D),
                                unfocusedContainerColor = Color(0xFF0A0F1D)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(fReq)
                                .tvKeyboardFieldTrigger(
                                    context = context,
                                    view = view,
                                    focusRequester = fReq,
                                    keyboardController = keyboardController,
                                    onOpenRnaKeyboard = { activeRnaKbField = fieldId }
                                )
                        )
                    }

                    shareTextField("Display Name", nameText, 0) { nameText = it }
                    shareTextField(
                        if (protocol == NetworkShareProtocol.SMB) "Host / IP (e.g. 192.168.1.10)" else "Server URL (e.g. http://192.168.1.10)",
                        hostText,
                        1
                    ) { hostText = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(2f)) {
                            shareTextField(
                                if (protocol == NetworkShareProtocol.SMB) "Share Name (e.g. Media)" else "Base Path (e.g. /dav)",
                                sharePathText,
                                2
                            ) { sharePathText = it }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            shareTextField("Port", portText, 3) { portText = it }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF161E31))
                            .clickable { anonymous = !anonymous }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Guest / Anonymous",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Switch(
                            checked = anonymous,
                            onCheckedChange = { anonymous = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = CyanPrimary)
                        )
                    }

                    if (!anonymous) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                shareTextField("Username", usernameText, 4) { usernameText = it }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                shareTextField("Password", passwordText, 5, isPassword = true) { passwordText = it }
                            }
                        }
                    }

                    if (!testStatusText.isNullOrBlank()) {
                        Text(
                            text = testStatusText.orEmpty(),
                            color = if (testStatusText!!.startsWith("Connected")) EmeraldSuccess else Color(0xFFF87171),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShareToolbarButton(
                            label = if (testingConnection) "Testing..." else "Test",
                            icon = Icons.Default.Lan,
                            accentColor = Color(0xFF38BDF8),
                            testTag = "net_share_test_btn",
                            onClick = {
                                val cand = buildCandidateShare()
                                if (cand.host.isBlank()) {
                                    testStatusText = "Enter host first"
                                    return@ShareToolbarButton
                                }
                                testingConnection = true
                                testStatusText = null
                                scope.launch {
                                    val res = RnaNetworkShareEngine.listShareDirectory(cand, "")
                                    testingConnection = false
                                    testStatusText = res.fold(
                                        onSuccess = { items -> "Connected (${items.size} items)" },
                                        onFailure = { err -> err.message ?: "Connection failed" }
                                    )
                                }
                            }
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShareToolbarButton(
                                label = "Cancel",
                                icon = Icons.Default.Close,
                                accentColor = Color(0xFF94A3B8),
                                testTag = "net_share_cancel_btn",
                                onClick = onDismiss
                            )
                            ShareToolbarButton(
                                label = "Save",
                                icon = Icons.Default.Check,
                                accentColor = EmeraldSuccess,
                                testTag = "net_share_save_btn",
                                onClick = {
                                    val cand = buildCandidateShare()
                                    if (cand.host.isBlank()) {
                                        testStatusText = "Host is required"
                                        return@ShareToolbarButton
                                    }
                                    if (cand.protocol == NetworkShareProtocol.SMB && cand.shareOrBasePath.isBlank()) {
                                        testStatusText = "SMB Share Name is required"
                                        return@ShareToolbarButton
                                    }
                                    onSave(cand)
                                }
                            )
                        }
                    }
                }
            }

            if (activeRnaKbField >= 0) {
                val curVal = when (activeRnaKbField) {
                    0 -> nameText
                    1 -> hostText
                    2 -> sharePathText
                    3 -> portText
                    4 -> usernameText
                    5 -> passwordText
                    else -> ""
                }
                fun updateVal(nv: String) {
                    when (activeRnaKbField) {
                        0 -> nameText = nv
                        1 -> hostText = nv
                        2 -> sharePathText = nv
                        3 -> portText = nv
                        4 -> usernameText = nv
                        5 -> passwordText = nv
                    }
                }
                RnaTvKeyboardOverlay(
                    visible = activeRnaKbField >= 0 && isRnaKeyboardDefaultIme(context),
                    currentText = curVal,
                    onTextChange = { updateVal(it) },
                    onCommitText = { updateVal(curVal + it) },
                    onBackspace = { if (curVal.isNotEmpty()) updateVal(curVal.dropLast(1)) },
                    onSubmit = { activeRnaKbField = -1 },
                    onDismiss = { activeRnaKbField = -1 }
                )
            }
        }
    }
}
