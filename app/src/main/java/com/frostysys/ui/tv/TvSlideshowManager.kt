package com.frostysys.ui.tv

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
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
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class TvSlideshowConfig(
    val folderPath: String = "",
    val selectedPhotoUris: List<String> = emptyList(),
    val intervalSeconds: Int = 15,
    val shuffle: Boolean = false,
    val useInAmbientScreensaver: Boolean = false,
    val useAsHomeWallpaper: Boolean = false
)

object TvSlideshowManager {
    private const val PREFS_NAME = "rna_slideshow_prefs"
    private const val KEY_CONFIG_JSON = "slideshow_config_v1"

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp")

    private val _configFlow = MutableStateFlow(TvSlideshowConfig())
    val configFlow: StateFlow<TvSlideshowConfig> = _configFlow.asStateFlow()

    fun init(context: Context) {
        _configFlow.value = loadConfig(context)
    }

    fun loadConfig(context: Context): TvSlideshowConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return TvSlideshowConfig()
        return runCatching {
            val o = JSONObject(raw)
            val list = mutableListOf<String>()
            val arr = o.optJSONArray("selectedPhotoUris")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { list.add(it) }
                }
            }
            TvSlideshowConfig(
                folderPath = o.optString("folderPath", ""),
                selectedPhotoUris = list,
                intervalSeconds = o.optInt("intervalSeconds", 15).coerceIn(5, 300),
                shuffle = o.optBoolean("shuffle", false),
                useInAmbientScreensaver = o.optBoolean("useInAmbientScreensaver", false),
                useAsHomeWallpaper = o.optBoolean("useAsHomeWallpaper", false)
            )
        }.getOrDefault(TvSlideshowConfig())
    }

    fun saveConfig(context: Context, config: TvSlideshowConfig) {
        val o = JSONObject().apply {
            put("folderPath", config.folderPath)
            put("selectedPhotoUris", JSONArray(config.selectedPhotoUris))
            put("intervalSeconds", config.intervalSeconds)
            put("shuffle", config.shuffle)
            put("useInAmbientScreensaver", config.useInAmbientScreensaver)
            put("useAsHomeWallpaper", config.useAsHomeWallpaper)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CONFIG_JSON, o.toString())
            .apply()
        _configFlow.value = config
    }

    /**
     * Resolves all active photo URIs from both the configured folder (if set) and explicitly picked photos.
     */
    fun resolveActivePhotoUris(config: TvSlideshowConfig): List<String> {
        val uris = linkedSetOf<String>()
        if (config.folderPath.isNotBlank()) {
            val dir = File(config.folderPath)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()
                    ?.filter { f ->
                        f.isFile && f.extension.lowercase() in IMAGE_EXTENSIONS && f.length() > 0L
                    }
                    ?.sortedBy { it.name.lowercase() }
                    ?.forEach { uris.add(Uri.fromFile(it).toString()) }
            }
        }
        config.selectedPhotoUris.forEach { uriStr ->
            if (uriStr.startsWith("file://")) {
                val f = File(Uri.parse(uriStr).path.orEmpty())
                if (f.exists() && f.length() > 0L) uris.add(uriStr)
            } else if (uriStr.isNotBlank()) {
                uris.add(uriStr)
            }
        }
        val list = uris.toList()
        return if (config.shuffle && list.size > 1) list.shuffled() else list
    }

    fun scanCommonPhotoFolders(): List<File> {
        val candidates = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        )
        return candidates.filterNotNull().filter { it.exists() && it.isDirectory }
    }
}

@Composable
fun TvSlideshowManagerDialog(
    onStartScreensaverNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(TvSlideshowManager.loadConfig(context)) }
    var showPickPhotoExplorer by remember { mutableStateOf(false) }
    var showPickFolderExplorer by remember { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }

    val resolvedPhotos = remember(config) { TvSlideshowManager.resolveActivePhotoUris(config) }

    fun update(next: TvSlideshowConfig) {
        config = next
        TvSlideshowManager.saveConfig(context, next)
    }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { firstFocus.requestFocus() }
    }

    BackHandler {
        when {
            showPickPhotoExplorer -> showPickPhotoExplorer = false
            showPickFolderExplorer -> showPickFolderExplorer = false
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF151C32), Color(0xFF070A12))))
                .testTag("tv_slideshow_manager_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF5121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .fillMaxHeight(0.84f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, "Slideshow", tint = CyanPrimary, modifier = Modifier.size(26.dp))
                            Text(
                                text = "Slideshow",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "(${resolvedPhotos.size} photos)",
                                color = Color(0xFF9EA6C4),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (resolvedPhotos.isNotEmpty()) {
                                TvDpadDialogButton(
                                    text = "Start Now",
                                    icon = Icons.Default.PlayArrow,
                                    containerColor = EmeraldSuccess,
                                    contentColor = Color(0xFF071A12),
                                    onClick = {
                                        if (!config.useInAmbientScreensaver) {
                                            update(config.copy(useInAmbientScreensaver = true))
                                        }
                                        onDismiss()
                                        onStartScreensaverNow()
                                    },
                                    testTag = "slideshow_start_now_btn"
                                )
                            }
                            TvDpadDialogButton(
                                text = "Close",
                                icon = Icons.Default.Close,
                                containerColor = Color(0xFF252B3F),
                                contentColor = Color.White,
                                onClick = onDismiss,
                                testTag = "slideshow_close_btn"
                            )
                        }
                    }

                    // Action Buttons: Add Photo / Pick Folder / Clear
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvDpadDialogButton(
                            text = "Add Photo",
                            icon = Icons.Default.AddPhotoAlternate,
                            containerColor = CyanPrimary,
                            contentColor = Color(0xFF0E121D),
                            onClick = { showPickPhotoExplorer = true },
                            modifier = Modifier.focusRequester(firstFocus),
                            testTag = "slideshow_add_photo_btn"
                        )
                        TvDpadDialogButton(
                            text = if (config.folderPath.isBlank()) "Select Photo Folder" else "Change Folder",
                            icon = Icons.Default.FolderOpen,
                            containerColor = Color(0xFF252D46),
                            contentColor = Color.White,
                            onClick = { showPickFolderExplorer = true },
                            testTag = "slideshow_select_folder_btn"
                        )
                        if (config.folderPath.isNotBlank() || config.selectedPhotoUris.isNotEmpty()) {
                            TvDpadDialogButton(
                                text = "Clear All",
                                icon = Icons.Default.DeleteOutline,
                                containerColor = Color(0xFF3A1F29),
                                contentColor = CoralAccent,
                                onClick = {
                                    update(config.copy(folderPath = "", selectedPhotoUris = emptyList()))
                                }
                            )
                        }
                    }

                    if (config.folderPath.isNotBlank()) {
                        Text(
                            text = "Folder: ${config.folderPath}",
                            color = CyanPrimary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Preview Strip
                    if (resolvedPhotos.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                        ) {
                            items(resolvedPhotos.take(24), key = { it }) { uriStr ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF1D243B),
                                    border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                                    modifier = Modifier.size(width = 140.dp, height = 90.dp)
                                ) {
                                    AsyncImage(
                                        model = uriStr,
                                        contentDescription = "Slideshow photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }

                    // Settings List
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            SlideshowToggleRow(
                                title = "Use in Ambient Screensaver",
                                icon = Icons.Default.PhotoLibrary,
                                checked = config.useInAmbientScreensaver,
                                onToggle = { update(config.copy(useInAmbientScreensaver = !config.useInAmbientScreensaver)) },
                                testTag = "slideshow_ambient_toggle"
                            )
                        }
                        item {
                            SlideshowToggleRow(
                                title = "Use Slideshow as Home Wallpapers",
                                icon = Icons.Default.Wallpaper,
                                checked = config.useAsHomeWallpaper,
                                onToggle = { update(config.copy(useAsHomeWallpaper = !config.useAsHomeWallpaper)) },
                                testTag = "slideshow_home_wallpaper_toggle"
                            )
                        }
                        item {
                            SlideshowToggleRow(
                                title = "Shuffle Photos",
                                icon = Icons.Default.Shuffle,
                                checked = config.shuffle,
                                onToggle = { update(config.copy(shuffle = !config.shuffle)) },
                                testTag = "slideshow_shuffle_toggle"
                            )
                        }
                        item {
                            val intervals = listOf(5, 10, 15, 30, 60, 120)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF1A2136),
                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Icon(Icons.Default.Timer, null, tint = AmberAccent, modifier = Modifier.size(20.dp))
                                    Text(
                                        text = "Interval",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    intervals.forEach { sec ->
                                        var f by remember { mutableStateOf(false) }
                                        val sel = config.intervalSeconds == sec
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = when {
                                                f -> Color.White
                                                sel -> CyanPrimary.copy(alpha = 0.25f)
                                                else -> Color(0xFF252E47)
                                            },
                                            border = BorderStroke(
                                                if (f) 2.dp else 1.dp,
                                                if (f || sel) CyanPrimary else Color(0x28FFFFFF)
                                            ),
                                            modifier = Modifier
                                                .onFocusChanged { f = it.isFocused }
                                                .clickable { update(config.copy(intervalSeconds = sec)) }
                                                .focusable()
                                        ) {
                                            Text(
                                                text = if (sec >= 60) "${sec / 60}m" else "${sec}s",
                                                color = if (f) Color(0xFF0E121D) else if (sel) CyanPrimary else Color.White,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showPickPhotoExplorer) {
                Dialog(
                    onDismissRequest = { showPickPhotoExplorer = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    RnaFileExplorerScreen(
                        pickerMode = FileExplorerPickerMode.IMAGES_FOR_WALLPAPER,
                        onSelectWallpaperImage = { pickedUri ->
                            val persisted = TvProfilePersistenceStore.persistCustomProfileMediaUri(
                                context = context,
                                sourceUri = Uri.parse(pickedUri),
                                prefix = "slideshow"
                            )
                            val updated = (config.selectedPhotoUris + persisted).distinct()
                            update(config.copy(selectedPhotoUris = updated))
                            showPickPhotoExplorer = false
                            Toast.makeText(context, "Photo added to Slideshow", Toast.LENGTH_SHORT).show()
                        },
                        onFilePicked = { file ->
                            val persisted = TvProfilePersistenceStore.persistCustomProfileMediaUri(
                                context = context,
                                sourceUri = Uri.fromFile(file),
                                prefix = "slideshow"
                            )
                            val updated = (config.selectedPhotoUris + persisted).distinct()
                            update(config.copy(selectedPhotoUris = updated))
                            showPickPhotoExplorer = false
                        },
                        onClose = { showPickPhotoExplorer = false }
                    )
                }
            }

            if (showPickFolderExplorer) {
                // Pick any image inside the target folder to bind its parent folder!
                Dialog(
                    onDismissRequest = { showPickFolderExplorer = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    RnaFileExplorerScreen(
                        pickerMode = FileExplorerPickerMode.IMAGES_FOR_WALLPAPER,
                        onSelectWallpaperImage = { pickedUri ->
                            val path = Uri.parse(pickedUri).path.orEmpty()
                            val parent = File(path).parentFile
                            if (parent != null && parent.exists() && parent.isDirectory) {
                                update(config.copy(folderPath = parent.absolutePath))
                                Toast.makeText(context, "Folder: ${parent.name}", Toast.LENGTH_SHORT).show()
                            }
                            showPickFolderExplorer = false
                        },
                        onFilePicked = { file ->
                            val folder = if (file.isDirectory) file else file.parentFile
                            if (folder != null && folder.exists()) {
                                update(config.copy(folderPath = folder.absolutePath))
                                Toast.makeText(context, "Folder: ${folder.name}", Toast.LENGTH_SHORT).show()
                            }
                            showPickFolderExplorer = false
                        },
                        onClose = { showPickFolderExplorer = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun SlideshowToggleRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (focused) Color(0xFF26304B) else Color(0xFF1A2136),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) CyanPrimary else Color(0x22FFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable { onToggle() }
            .focusable()
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Icon(icon, title, tint = if (checked) CyanPrimary else Color(0xFF9EA6C4), modifier = Modifier.size(20.dp))
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF0E121D),
                    checkedTrackColor = CyanPrimary
                )
            )
        }
    }
}
