package com.frostysys

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.view.WindowManager
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.frostysys.ui.theme.MyApplicationTheme
import com.frostysys.ui.tv.FileExplorerPickerMode
import com.frostysys.ui.tv.RnaFileExplorerScreen
import com.frostysys.ui.tv.TvPerformanceMode
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder

class RnaFileExplorerActivity : ComponentActivity() {
    private var resolvedInitialPath by mutableStateOf<String?>(null)
    private var resolvedInitialCategory by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvPerformanceMode.syncFromPrefs(this)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        handleIncomingIntent(intent)

        setContent {
            MyApplicationTheme {
                RnaFileExplorerScreen(
                    initialPath = resolvedInitialPath,
                    initialCategory = resolvedInitialCategory,
                    pickerMode = FileExplorerPickerMode.NONE,
                    onFilePicked = null,
                    onClose = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun isBlockedPrivatePath(candidate: File): Boolean {
        return runCatching {
            val canon = candidate.canonicalPath
            val dataCanon = applicationInfo.dataDir?.let { File(it).canonicalPath }.orEmpty()
            val filesCanon = filesDir.canonicalPath
            val openedCanon = File(filesDir, "external_opened_files").canonicalPath
            // Allow only external_opened_files inside our private storage
            if (canon.startsWith(openedCanon + File.separator) || canon == openedCanon) {
                return@runCatching false
            }
            (dataCanon.isNotEmpty() && (canon == dataCanon || canon.startsWith(dataCanon + File.separator))) ||
                canon == filesCanon || canon.startsWith(filesCanon + File.separator)
        }.getOrDefault(true)
    }

    private fun handleIncomingIntent(incomingIntent: Intent?) {
        val autoPlayVideoPath = incomingIntent?.getStringExtra(EXTRA_AUTO_PLAY_VIDEO_PATH)
        if (!autoPlayVideoPath.isNullOrBlank()) {
            val f = File(autoPlayVideoPath)
            if (!isBlockedPrivatePath(f)) {
                resolvedInitialPath = f.absolutePath
                resolvedInitialCategory = null
                return
            }
        }
        val explicitPath = incomingIntent?.getStringExtra(EXTRA_INITIAL_PATH)
        val explicitCategory = incomingIntent?.getStringExtra(EXTRA_INITIAL_CATEGORY)
        if (!explicitPath.isNullOrBlank()) {
            val f = File(explicitPath)
            if (!isBlockedPrivatePath(f)) {
                resolvedInitialPath = f.absolutePath
                resolvedInitialCategory = explicitCategory
                return
            }
        }
        val uri: Uri? = incomingIntent?.data ?: incomingIntent?.let {
            @Suppress("DEPRECATION")
            it.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
        if (uri != null) {
            val localFile = resolveUriToReadableFile(uri, incomingIntent?.type)
            if (localFile != null && localFile.exists() && !isBlockedPrivatePath(localFile)) {
                resolvedInitialPath = localFile.absolutePath
                resolvedInitialCategory = explicitCategory
                return
            }
        }
        resolvedInitialPath = null
        resolvedInitialCategory = explicitCategory
    }

    private fun resolveUriToReadableFile(uri: Uri, mimeTypeHint: String?): File? {
        try {
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val path = uri.path ?: return null
                val direct = File(path)
                if (direct.exists() && !isBlockedPrivatePath(direct)) return direct
                val decoded = File(URLDecoder.decode(path, "UTF-8"))
                if (decoded.exists() && !isBlockedPrivatePath(decoded)) return decoded
                return null
            }

            // Try matching direct external storage path if encoded in content:// URI
            val uriPath = uri.path.orEmpty()
            val extRoot = Environment.getExternalStorageDirectory()
            if (extRoot != null) {
                val extCanon = extRoot.canonicalPath
                val primaryIdx = uriPath.indexOf("primary:")
                if (primaryIdx >= 0) {
                    val rel = uriPath.substring(primaryIdx + "primary:".length)
                    val candidate = File(extRoot, rel)
                    if (candidate.canonicalPath.startsWith(extCanon + File.separator) &&
                        candidate.exists() && candidate.canRead() && !isBlockedPrivatePath(candidate)
                    ) return candidate
                }
                val rootIdx = uriPath.indexOf("/storage/")
                if (rootIdx >= 0) {
                    val sub = uriPath.substring(rootIdx)
                    val candidate = File(sub)
                    if (!sub.contains("..") && candidate.exists() && candidate.canRead() && !isBlockedPrivatePath(candidate)) {
                        return candidate
                    }
                }
            }

            // Determine display name and extension from ContentResolver
            var displayName: String? = null
            try {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            displayName = cursor.getString(idx)
                        }
                    }
                }
            } catch (_: Exception) {
            }

            if (displayName.isNullOrBlank()) {
                displayName = uri.lastPathSegment?.substringAfterLast('/')
            }

            val resolvedMime = mimeTypeHint ?: try { contentResolver.getType(uri) } catch (_: Exception) { null }
            val extFromMime = resolvedMime?.let {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(it)
            }

            val safeBaseName = (displayName ?: "opened_file")
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^a-zA-Z0-9._\\- ()]"), "_")
                .trimStart('.')
                .ifBlank { "opened_file" }

            val finalFileName = if (!safeBaseName.contains('.') && !extFromMime.isNullOrBlank()) {
                "$safeBaseName.$extFromMime"
            } else {
                safeBaseName
            }

            val targetDir = File(filesDir, "external_opened_files").apply { mkdirs() }
            val targetFile = File(targetDir, finalFileName)
            if (!targetFile.canonicalPath.startsWith(targetDir.canonicalPath + File.separator)) {
                return null
            }
            val maxCopyBytes = 250L * 1024L * 1024L
            var copied = 0L
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        copied += read
                        if (copied > maxCopyBytes) {
                            runCatching { targetFile.delete() }
                            return null
                        }
                        output.write(buf, 0, read)
                    }
                }
            }
            if (targetFile.exists() && targetFile.length() > 0L) {
                return targetFile
            }
        } catch (_: Exception) {
        }
        return null
    }

    companion object {
        const val EXTRA_INITIAL_PATH = "extra_initial_path"
        const val EXTRA_INITIAL_CATEGORY = "extra_initial_category"
        const val EXTRA_AUTO_PLAY_VIDEO_PATH = "extra_auto_play_video_path"
    }
}
