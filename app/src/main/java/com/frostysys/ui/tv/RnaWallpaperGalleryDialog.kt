package com.frostysys.ui.tv

import android.graphics.Bitmap
import android.widget.Toast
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.frostysys.ui.theme.BodyFontFamily
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.DisplayFontFamily
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun RnaDeleteWallpaperConfirmDialog(
    fileName: String,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { cancelFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141722),
            border = BorderStroke(1.2.dp, CoralAccent.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.46f)
                .testTag("wallpaper_delete_confirm_dialog")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = CoralAccent.copy(alpha = 0.16f),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = CoralAccent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Text(
                    text = "Delete this wallpaper?",
                    color = Color.White,
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                Text(
                    text = fileName,
                    color = Color(0xFF9E9FAF),
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    var cancelFocused by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (cancelFocused) Color.White else Color(0xFF1D2232),
                            contentColor = if (cancelFocused) Color(0xFF0E111A) else Color.White
                        ),
                        border = BorderStroke(
                            width = if (cancelFocused) 2.dp else 1.dp,
                            color = if (cancelFocused) Color.White else Color(0x33FFFFFF)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .focusRequester(cancelFocus)
                            .onFocusChanged { cancelFocused = it.isFocused }
                            .testTag("wallpaper_delete_cancel_btn")
                    ) {
                        Text(
                            text = "Cancel",
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    var deleteFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = onConfirmDelete,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (deleteFocused) Color.White else CoralAccent,
                            contentColor = Color(0xFF12131A)
                        ),
                        border = BorderStroke(
                            width = if (deleteFocused) 2.dp else 1.dp,
                            color = if (deleteFocused) CoralAccent else Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .onFocusChanged { deleteFocused = it.isFocused }
                            .testTag("wallpaper_delete_confirm_btn")
                    ) {
                        Text(
                            text = "Delete",
                            fontFamily = DisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RnaWallpaperGalleryDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val closeFocus = remember { FocusRequester() }
    val downloadingNames by RnaWallpaperRepository.downloadingFileNames.collectAsState()
    val omittedNames by RnaWallpaperRepository.omittedFileNames.collectAsState()
    val localWallpapers by RnaWallpaperRepository.wallpapers.collectAsState()

    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<RnaRemoteGalleryItem>>(emptyList()) }

    fun reloadList() {
        scope.launch {
            isLoading = true
            loadError = null
            val res = RnaWallpaperRepository.fetchRemoteGalleryItems(context)
            res.onSuccess { list ->
                items = list
                if (list.isEmpty()) {
                    loadError = "No wallpapers found"
                }
            }.onFailure { err ->
                loadError = err.message ?: "Failed to load gallery"
            }
            isLoading = false
        }
    }

    DisposableEffect(Unit) {
        RnaWallpaperRepository.notifyPickerVisibilityChanged(true)
        onDispose { RnaWallpaperRepository.notifyPickerVisibilityChanged(false) }
    }

    LaunchedEffect(Unit) {
        reloadList()
        delay(80L)
        runCatching { closeFocus.requestFocus() }
    }

    val installedUriMap = remember(localWallpapers, omittedNames) {
        localWallpapers.associate { it.fileName to it.uri }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF10131E),
            border = BorderStroke(1.dp, Color(0x28FFFFFF)),
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .height(600.dp)
                .testTag("wallpaper_gallery_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Wallpaper Gallery",
                        color = Color.White,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    )
                    var closeFocused by remember { mutableStateOf(false) }
                    Surface(
                        shape = CircleShape,
                        color = if (closeFocused) Color.White else Color(0xFF202536),
                        border = BorderStroke(1.dp, if (closeFocused) Color.White else Color(0x26FFFFFF)),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .focusRequester(closeFocus)
                            .onFocusChanged { closeFocused = it.isFocused }
                            .clickable(onClick = onDismiss)
                            .focusable()
                            .testTag("wallpaper_gallery_close_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = if (closeFocused) Color(0xFF10131E) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = CyanPrimary, strokeWidth = 3.dp)
                        }
                    }
                    loadError != null && items.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = loadError ?: "Unable to load gallery",
                                    color = CoralAccent,
                                    fontFamily = BodyFontFamily,
                                    fontSize = 14.sp
                                )
                                Button(
                                    onClick = { reloadList() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanPrimary,
                                        contentColor = Color(0xFF0E111A)
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("wallpaper_gallery_retry_btn")
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(items, key = { _, it -> it.fileName }) { index, item ->
                                val installedUri = installedUriMap[item.fileName]
                                val isInstalled = installedUri != null
                                val isDownloading = downloadingNames.contains(item.fileName)
                                var isFocused by remember { mutableStateOf(false) }

                                // Zero main-thread disk I/O: use pre-resolved local URI when available
                                val previewRequest = remember(item.remoteUrl, installedUri, item.localFileUri) {
                                    val dataSource: Any = when {
                                        item.isBundled -> item.remoteUrl
                                        !installedUri.isNullOrBlank() -> installedUri
                                        !item.localFileUri.isNullOrBlank() -> item.localFileUri
                                        else -> item.remoteUrl
                                    }
                                    val thumbW = if (TvPerformanceMode.isUltraMode || TvPerformanceMode.isEnabled) 320 else 360
                                    val thumbH = if (TvPerformanceMode.isUltraMode || TvPerformanceMode.isEnabled) 180 else 202
                                    ImageRequest.Builder(context)
                                        .data(dataSource)
                                        .size(thumbW, thumbH)
                                        .precision(Precision.INEXACT)
                                        .bitmapConfig(Bitmap.Config.RGB_565)
                                        .allowHardware(false)
                                        .diskCachePolicy(if (item.isBundled || isInstalled) CachePolicy.DISABLED else CachePolicy.ENABLED)
                                        .crossfade(false)
                                        .build()
                                }

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF1B1F2E),
                                    border = BorderStroke(
                                        width = if (isFocused) 3.dp else 1.dp,
                                        color = when {
                                            isFocused -> Color.White
                                            isInstalled -> CyanPrimary.copy(alpha = 0.65f)
                                            else -> EmeraldSuccess.copy(alpha = 0.55f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .onFocusChanged { isFocused = it.isFocused }
                                        .clickable(enabled = !isDownloading) {
                                            if (isInstalled) {
                                                Toast.makeText(context, "Already installed", Toast.LENGTH_SHORT).show()
                                            } else {
                                                scope.launch {
                                                    val ok = RnaWallpaperRepository.downloadSingleWallpaper(
                                                        context,
                                                        item.fileName
                                                    )
                                                    Toast.makeText(
                                                        context,
                                                        if (ok) "Downloaded ${item.fileName}" else "Download failed",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                        .focusable()
                                        .testTag("gallery_wallpaper_card_$index")
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        AsyncImage(
                                            model = previewRequest,
                                            contentDescription = item.fileName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        if (!isInstalled) {
                                            // Subtle translucent green overlay so artwork stays clearly visible
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color(0x3D16A34A))
                                            )
                                        }

                                        if (isDownloading) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color(0x73000000)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    color = EmeraldSuccess,
                                                    strokeWidth = 3.dp,
                                                    modifier = Modifier.size(34.dp)
                                                )
                                            }
                                        } else if (isInstalled) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xD90E1320),
                                                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.7f)),
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Downloaded",
                                                        tint = CyanPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "Installed",
                                                        color = Color.White,
                                                        fontFamily = DisplayFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xD914532D),
                                                border = BorderStroke(1.dp, EmeraldSuccess),
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CloudDownload,
                                                        contentDescription = "Download",
                                                        tint = EmeraldSuccess,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "Download",
                                                        color = Color.White,
                                                        fontFamily = DisplayFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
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
internal fun RnaOmittedWallpapersDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val omittedSet by RnaWallpaperRepository.omittedFileNames.collectAsState()
    val downloadingNames by RnaWallpaperRepository.downloadingFileNames.collectAsState()
    val omittedList = remember(omittedSet) { omittedSet.toList().sorted() }
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        RnaWallpaperRepository.getOmittedSet(context)
        delay(60L)
        runCatching { closeFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF10131E),
            border = BorderStroke(1.dp, Color(0x28FFFFFF)),
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .height(460.dp)
                .testTag("omitted_wallpapers_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Omitted Wallpapers",
                        color = Color.White,
                        fontFamily = DisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                    var closeFocused by remember { mutableStateOf(false) }
                    Surface(
                        shape = CircleShape,
                        color = if (closeFocused) Color.White else Color(0xFF202536),
                        border = BorderStroke(1.dp, if (closeFocused) Color.White else Color(0x26FFFFFF)),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .focusRequester(closeFocus)
                            .onFocusChanged { closeFocused = it.isFocused }
                            .clickable(onClick = onDismiss)
                            .focusable()
                            .testTag("omitted_wallpapers_close_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = if (closeFocused) Color(0xFF10131E) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (omittedList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No omitted wallpapers",
                            color = Color(0xFF9E9FAF),
                            fontFamily = BodyFontFamily,
                            fontSize = 15.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(omittedList, key = { _, name -> name }) { index, name ->
                            val isRestoring = downloadingNames.contains(name)
                            var rowFocused by remember { mutableStateOf(false) }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (rowFocused) Color(0xFF20283E) else Color(0xFF181C2A),
                                border = BorderStroke(
                                    width = if (rowFocused) 2.dp else 1.dp,
                                    color = if (rowFocused) Color.White else Color(0x1FFFFFFF)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = name,
                                        color = Color.White,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val ok = RnaWallpaperRepository.restoreOmittedWallpaper(context, name)
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "Restored $name" else "Failed to restore",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        enabled = !isRestoring,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (rowFocused) Color.White else CyanPrimary,
                                            contentColor = Color(0xFF0E111A)
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .onFocusChanged { rowFocused = it.isFocused }
                                            .testTag("restore_omitted_wallpaper_$index")
                                    ) {
                                        if (isRestoring) {
                                            CircularProgressIndicator(
                                                color = Color(0xFF0E111A),
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Restore,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Restore",
                                                fontFamily = DisplayFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
