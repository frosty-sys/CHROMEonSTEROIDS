package com.frostysys.ui.tv

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.BuildConfig
import com.frostysys.data.RnaAppEntity
import com.frostysys.data.RnaDatabase
import com.frostysys.data.TvAppCustomEntity
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class TvBackupResult(
    val success: Boolean,
    val message: String,
    val filePath: String = ""
)

data class TvBackupFileInfo(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long
)

object TvBackupRestoreEngine {
    private const val BACKUP_FORMAT_VERSION = 1
    // NOTE: Static-salt checksum detects accidental corruption only; not cryptographic authenticity.
    private const val INTEGRITY_CHECKSUM_DOMAIN = "RNA_TV_INTEGRITY_CHECKSUM_V1"
    private const val MAX_MEDIA_FILE_BYTES = 25L * 1024L * 1024L // 25 MB safety cap per asset

    private val PREF_NAMES_TO_BACKUP = listOf(
        "rna_tv_launcher_prefs",
        "rna_controller_prefs",
        "rna_web_controls_prefs",
        "rna_tv_browser_prefs",
        "rna_adb_prefs",
        "rna_triggers_prefs",
        "rna_slideshow_prefs",
        "rna_app_profiles_prefs",
        "rna_ai_manager_prefs"
    )

    private val ALLOWED_PREF_NAMES = PREF_NAMES_TO_BACKUP.toSet()

    private val SENSITIVE_ALWAYS_EXCLUDED_PREF_KEYS = setOf(
        "trusted_controllers_json",
        "trusted_controller_tokens_v2",
        "paired_companion_token_hash",
        "rna_tv_pairing_lockout_v1",
        "adb_private_key",
        "adb_pairing_code"
    )

    private val SENSITIVE_API_KEY_PREF_KEYS = setOf(
        "ai_router_user_gemini_api_key",
        "ai_router_sandbase_api_key",
        "ai_router_custom_openai_api_key"
    )

    private val ALLOWED_RESTORE_FILE_PREFIXES = listOf(
        "profile_media/",
        "web_apps/",
        "rna_web_bundles/",
        "rna_bundles/",
        "slideshow_photos/",
        "profiles_backup/",
        "imported_"
    )

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun canonicalizeHashes(entryHashes: Map<String, String>): String {
        return entryHashes.entries
            .sortedBy { it.key }
            .joinToString("\n") { "${it.key}=${it.value}" }
    }

    private fun computeIntegrityChecksum(entryHashes: Map<String, String>): String {
        return sha256Hex("$INTEGRITY_CHECKSUM_DOMAIN\n${canonicalizeHashes(entryHashes)}".toByteArray(Charsets.UTF_8))
    }

    /**
     * Optional passphrase-backed HMAC-SHA256 using PBKDF2WithHmacSHA256 (100,000 iterations).
     */
    fun computePassphraseHmacHex(
        entryHashes: Map<String, String>,
        passphrase: String,
        saltBytes: ByteArray
    ): String {
        val spec = javax.crypto.spec.PBEKeySpec(passphrase.toCharArray(), saltBytes, 100_000, 256)
        val keyBytes = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(keyBytes, "HmacSHA256"))
        val digest = mac.doFinal(canonicalizeHashes(entryHashes).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun getLocalBackupDir(context: Context): File {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (downloadsDir != null && (downloadsDir.exists() || downloadsDir.mkdirs()) && downloadsDir.canWrite()) {
            return downloadsDir
        }
        val appDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "RNA_Backups")
        if (!appDir.exists()) appDir.mkdirs()
        return appDir
    }

    fun listAvailableBackupFiles(context: Context): List<TvBackupFileInfo> {
        val dirs = linkedSetOf<File>()
        runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.let { dirs.add(it) }
        }
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let {
            dirs.add(it)
            dirs.add(File(it, "RNA_Backups"))
        }
        dirs.add(File(context.filesDir, "RNA_Backups"))

        val found = linkedMapOf<String, TvBackupFileInfo>()
        dirs.forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && f.name.endsWith(".data", ignoreCase = true) && f.length() > 0L) {
                        found[f.absolutePath] = TvBackupFileInfo(
                            file = f,
                            name = f.name,
                            sizeBytes = f.length(),
                            lastModified = f.lastModified()
                        )
                    }
                }
            }
        }
        return found.values.sortedByDescending { it.lastModified }
    }

    suspend fun exportFullBackup(
        context: Context,
        excludeApiKeys: Boolean = true
    ): TvBackupResult = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val fileName = "RNA_TV_Backup_$timestamp.data"
            val tempFile = File(context.cacheDir, fileName)

            val entryHashes = linkedMapOf<String, String>()
            val dao = RnaDatabase.getDatabase(context).rnaAppDao()
            val apps = dao.getAllApps().first()
            val customs = dao.getAllTvCustomizations().first()

            ZipOutputStream(FileOutputStream(tempFile)).use { zos ->
                fun writeEntry(name: String, data: ByteArray) {
                    entryHashes[name] = sha256Hex(data)
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(data)
                    zos.closeEntry()
                }

                // 1. Export allowlisted SharedPreferences only (never dump arbitrary XMLs or auth tokens)
                val allPrefsJson = JSONObject()
                PREF_NAMES_TO_BACKUP.forEach { prefName ->
                    val prefs = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
                    val allMap = prefs.all
                    if (allMap.isNotEmpty()) {
                        val prefObj = JSONObject()
                        allMap.forEach { (k, v) ->
                            if (k in SENSITIVE_ALWAYS_EXCLUDED_PREF_KEYS) return@forEach
                            if (excludeApiKeys && k in SENSITIVE_API_KEY_PREF_KEYS) return@forEach
                            val typed = JSONObject()
                            when (v) {
                                is Boolean -> { typed.put("t", "B"); typed.put("v", v) }
                                is Int -> { typed.put("t", "I"); typed.put("v", v) }
                                is Long -> { typed.put("t", "L"); typed.put("v", v) }
                                is Float -> { typed.put("t", "F"); typed.put("v", v.toDouble()) }
                                is String -> { typed.put("t", "S"); typed.put("v", v) }
                                is Set<*> -> {
                                    typed.put("t", "SS")
                                    typed.put("v", JSONArray(v.filterIsInstance<String>()))
                                }
                            }
                            if (typed.has("t")) prefObj.put(k, typed)
                        }
                        allPrefsJson.put(prefName, prefObj)
                    }
                }
                writeEntry("prefs/shared_prefs.json", allPrefsJson.toString().toByteArray(Charsets.UTF_8))

                // 2. Export Room DB: RNA Apps
                val appsArr = JSONArray()
                apps.forEach { a ->
                    appsArr.put(JSONObject().apply {
                        put("id", a.id)
                        put("packageName", a.packageName)
                        put("title", a.title)
                        put("version", a.version)
                        put("sourceType", a.sourceType)
                        put("sourceUriOrContent", a.sourceUriOrContent)
                        put("iconBase64", a.iconBase64 ?: JSONObject.NULL)
                        put("bannerBase64", a.bannerBase64 ?: JSONObject.NULL)
                        put("isTvEnabled", a.isTvEnabled)
                        put("defaultInputMode", a.defaultInputMode)
                        put("mouseSpeed", a.mouseSpeed.toDouble())
                        put("forceDarkMode", a.forceDarkMode)
                        put("showLoadingBar", a.showLoadingBar)
                        put("loadingBarColor", a.loadingBarColor)
                        put("isInstalled", a.isInstalled)
                        put("isTvFavorite", a.isTvFavorite)
                        put("favoriteOrder", a.favoriteOrder)
                        put("allAppsOrder", a.allAppsOrder)
                        put("permissionsJson", a.permissionsJson)
                        put("assignedSlot", a.assignedSlot ?: JSONObject.NULL)
                        put("isPinnedShortcut", a.isPinnedShortcut)
                        put("createdAt", a.createdAt)
                        put("lastLaunchedAt", a.lastLaunchedAt)
                    })
                }
                writeEntry("db/rna_apps.json", appsArr.toString().toByteArray(Charsets.UTF_8))

                // 3. Export Room DB: TV App Customizations
                val customsArr = JSONArray()
                customs.forEach { c ->
                    customsArr.put(JSONObject().apply {
                        put("packageName", c.packageName)
                        put("customTitle", c.customTitle ?: JSONObject.NULL)
                        put("customLogoUri", c.customLogoUri ?: JSONObject.NULL)
                        put("customColorHex", c.customColorHex ?: JSONObject.NULL)
                        put("isFavorite", c.isFavorite)
                        put("favoriteOrder", c.favoriteOrder)
                        put("allAppsOrder", c.allAppsOrder)
                    })
                }
                writeEntry("db/tv_app_customizations.json", customsArr.toString().toByteArray(Charsets.UTF_8))

                // 4. Export internal user files (profile media, wallpapers, web app bundles, installed .rna bundles, slideshow copies)
                val filesRoot = context.filesDir
                val includeRoots = mutableListOf("profile_media", "web_apps", "rna_web_bundles", "rna_bundles", "slideshow_photos", "profiles_backup")
                filesRoot.listFiles()?.forEach { child ->
                    if (child.isDirectory && child.name.startsWith("imported_")) {
                        includeRoots.add(child.name)
                    }
                }
                includeRoots.distinct().forEach { subName ->
                    val subDir = File(filesRoot, subName)
                    if (subDir.exists()) {
                        subDir.walkTopDown().forEach { f ->
                            if (f.isFile && f.length() in 1L..MAX_MEDIA_FILE_BYTES) {
                                val relPath = f.relativeTo(filesRoot).path.replace('\\', '/')
                                writeEntry("files/$relPath", f.readBytes())
                            }
                        }
                    }
                }

                // 5. Write signed & checksummed manifest.json
                val hashesJson = JSONObject()
                entryHashes.forEach { (k, v) -> hashesJson.put(k, v) }
                val manifest = JSONObject().apply {
                    put("formatVersion", BACKUP_FORMAT_VERSION)
                    put("appVersion", BuildConfig.VERSION_NAME)
                    put("createdAt", System.currentTimeMillis())
                    put("deviceModel", Build.MODEL ?: "AndroidTV")
                    put("rnaAppsCount", apps.size)
                    put("customAppsCount", customs.size)
                    put("entryHashes", hashesJson)
                    put("integrityChecksum", computeIntegrityChecksum(entryHashes))
                }
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            // Copy to user-accessible Downloads location (plus MediaStore on Android 10+)
            val targetDir = getLocalBackupDir(context)
            val destFile = File(targetDir, fileName)
            tempFile.copyTo(destFile, overwrite = true)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val cv = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            FileInputStream(tempFile).use { inp -> inp.copyTo(out) }
                        }
                    }
                }
            }
            tempFile.delete()

            TvBackupResult(
                success = true,
                message = "Saved $fileName",
                filePath = destFile.absolutePath
            )
        } catch (e: Exception) {
            TvBackupResult(false, "Backup failed: ${e.message ?: "unknown error"}")
        }
    }

    suspend fun restoreFullBackup(context: Context, backupFile: File): TvBackupResult = withContext(Dispatchers.IO) {
        try {
            if (!backupFile.exists() || !backupFile.isFile) {
                return@withContext TvBackupResult(false, "Backup file not found")
            }

            // Read all entries into memory with size safety limit
            val entries = linkedMapOf<String, ByteArray>()
            var totalBytes = 0L
            val maxArchiveBytes = 150L * 1024L * 1024L

            ZipInputStream(FileInputStream(backupFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name.replace('\\', '/')
                        if (name.contains("..") || name.startsWith("/")) {
                            return@withContext TvBackupResult(false, "Invalid backup archive path")
                        }
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var n: Int
                        while (zis.read(buf).also { n = it } != -1) {
                            totalBytes += n
                            if (totalBytes > maxArchiveBytes) {
                                return@withContext TvBackupResult(false, "Backup archive too large")
                            }
                            baos.write(buf, 0, n)
                        }
                        entries[name] = baos.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            // 1. Verify manifest integrity checksum (constant-time) and SHA-256 checksum of every entry
            // NOTE: Legacy .data archives use a public-salt checksum (corruption detection only, not signer auth).
            val manifestBytes = entries["manifest.json"]
                ?: return@withContext TvBackupResult(false, "Invalid .data file (missing manifest)")
            val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
            val hashesObj = manifest.optJSONObject("entryHashes")
                ?: return@withContext TvBackupResult(false, "Invalid manifest checksums")
            val storedChecksum = manifest.optString("integrityChecksum", "").ifBlank {
                manifest.optString("signature", "")
            }

            val expectedHashes = linkedMapOf<String, String>()
            val hashKeys = hashesObj.keys()
            while (hashKeys.hasNext()) {
                val k = hashKeys.next()
                expectedHashes[k] = hashesObj.optString(k, "")
            }

            val computedChecksum = computeIntegrityChecksum(expectedHashes)
            if (!com.frostysys.util.RnaKeystoreCrypto.constantTimeEquals(
                    computedChecksum.lowercase(java.util.Locale.US),
                    storedChecksum.lowercase(java.util.Locale.US)
                )
            ) {
                return@withContext TvBackupResult(false, "Backup integrity checksum failed")
            }

            for ((entryName, expectedHash) in expectedHashes) {
                val bytes = entries[entryName]
                    ?: return@withContext TvBackupResult(false, "Missing entry: $entryName")
                if (!sha256Hex(bytes).equals(expectedHash, ignoreCase = true)) {
                    return@withContext TvBackupResult(false, "Corrupted entry: $entryName")
                }
            }

            // 2. Restore allowlisted SharedPreferences only (never overwrite auth tokens or arbitrary XMLs)
            entries["prefs/shared_prefs.json"]?.let { prefBytes ->
                val allPrefs = JSONObject(String(prefBytes, Charsets.UTF_8))
                val pNames = allPrefs.keys()
                while (pNames.hasNext()) {
                    val prefName = pNames.next()
                    if (prefName !in ALLOWED_PREF_NAMES) continue
                    val prefObj = allPrefs.optJSONObject(prefName) ?: continue
                    val editor = context.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
                    val keys = prefObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k in SENSITIVE_ALWAYS_EXCLUDED_PREF_KEYS) continue
                        val typed = prefObj.optJSONObject(k) ?: continue
                        when (typed.optString("t")) {
                            "B" -> editor.putBoolean(k, typed.optBoolean("v"))
                            "I" -> editor.putInt(k, typed.optInt("v"))
                            "L" -> editor.putLong(k, typed.optLong("v"))
                            "F" -> editor.putFloat(k, typed.optDouble("v").toFloat())
                            "S" -> {
                                val strVal = typed.optString("v")
                                if (k in SENSITIVE_API_KEY_PREF_KEYS && strVal.isNotBlank()) {
                                    com.frostysys.util.RnaKeystoreCrypto.putEncrypted(context, editor, k, strVal)
                                } else {
                                    editor.putString(k, strVal)
                                }
                            }
                            "SS" -> {
                                val arr = typed.optJSONArray("v")
                                val set = linkedSetOf<String>()
                                if (arr != null) {
                                    for (i in 0 until arr.length()) {
                                        set.add(arr.optString(i))
                                    }
                                }
                                editor.putStringSet(k, set)
                            }
                        }
                    }
                    editor.commit()
                }
            }

            // 3. Restore Room DB
            val dao = RnaDatabase.getDatabase(context).rnaAppDao()
            entries["db/rna_apps.json"]?.let { appBytes ->
                val arr = JSONArray(String(appBytes, Charsets.UTF_8))
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    dao.insertOrUpdateApp(
                        RnaAppEntity(
                            id = o.optString("id"),
                            packageName = o.optString("packageName"),
                            title = o.optString("title"),
                            version = o.optString("version", "1.0"),
                            sourceType = o.optString("sourceType", "URL"),
                            sourceUriOrContent = o.optString("sourceUriOrContent", ""),
                            iconBase64 = if (o.isNull("iconBase64")) null else o.optString("iconBase64"),
                            bannerBase64 = if (o.isNull("bannerBase64")) null else o.optString("bannerBase64"),
                            isTvEnabled = o.optBoolean("isTvEnabled", true),
                            defaultInputMode = o.optString("defaultInputMode", "MOUSE"),
                            mouseSpeed = o.optDouble("mouseSpeed", 1.2).toFloat(),
                            forceDarkMode = o.optBoolean("forceDarkMode", false),
                            showLoadingBar = o.optBoolean("showLoadingBar", true),
                            loadingBarColor = o.optString("loadingBarColor", "#00E5FF"),
                            isInstalled = o.optBoolean("isInstalled", true),
                            isTvFavorite = o.optBoolean("isTvFavorite", true),
                            favoriteOrder = o.optInt("favoriteOrder", 0),
                            allAppsOrder = o.optInt("allAppsOrder", 0),
                            permissionsJson = o.optString("permissionsJson", ""),
                            assignedSlot = if (o.isNull("assignedSlot")) null else o.optInt("assignedSlot"),
                            isPinnedShortcut = o.optBoolean("isPinnedShortcut", false),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            lastLaunchedAt = o.optLong("lastLaunchedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            entries["db/tv_app_customizations.json"]?.let { customBytes ->
                val arr = JSONArray(String(customBytes, Charsets.UTF_8))
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    dao.upsertTvCustomization(
                        TvAppCustomEntity(
                            packageName = o.optString("packageName"),
                            customTitle = if (o.isNull("customTitle")) null else o.optString("customTitle"),
                            customLogoUri = if (o.isNull("customLogoUri")) null else o.optString("customLogoUri"),
                            customColorHex = if (o.isNull("customColorHex")) null else o.optString("customColorHex"),
                            isFavorite = o.optBoolean("isFavorite", false),
                            favoriteOrder = o.optInt("favoriteOrder", 100),
                            allAppsOrder = o.optInt("allAppsOrder", 100)
                        )
                    )
                }
            }

            // 4. Restore internal media/web bundle files (strict allowlist + canonical Zip Slip check)
            val filesRootCanonical = context.filesDir.canonicalPath
            entries.forEach { (name, bytes) ->
                if (name.startsWith("files/")) {
                    val rel = name.removePrefix("files/").replace('\\', '/').trimStart('/')
                    if (rel.contains("..") || rel.contains('\u0000')) return@forEach
                    if (ALLOWED_RESTORE_FILE_PREFIXES.none { rel.startsWith(it) }) return@forEach
                    val dest = File(context.filesDir, rel)
                    if (dest.canonicalPath.startsWith(filesRootCanonical + File.separator)) {
                        dest.parentFile?.mkdirs()
                        dest.writeBytes(bytes)
                    }
                }
            }

            TvBackupResult(true, "Restore completed")
        } catch (e: Exception) {
            TvBackupResult(false, "Restore failed: ${e.message ?: "unknown error"}")
        }
    }
}

@Composable
fun TvBackupRestoreDialog(
    onRestoreCompleted: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var backups by remember { mutableStateOf(TvBackupRestoreEngine.listAvailableBackupFiles(context)) }
    var showFilePicker by remember { mutableStateOf(false) }
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }
    val createBtnFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { createBtnFocus.requestFocus() }
    }

    fun refreshList() {
        backups = TvBackupRestoreEngine.listAvailableBackupFiles(context)
    }

    BackHandler {
        when {
            showFilePicker -> showFilePicker = false
            pendingRestoreFile != null -> pendingRestoreFile = null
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
                .testTag("tv_backup_restore_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF5121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .fillMaxHeight(0.80f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(26.dp)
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
                            Icon(
                                imageVector = Icons.Default.Backup,
                                contentDescription = "Backup & Restore",
                                tint = CyanPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "Backup & Restore",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        TvDpadDialogButton(
                            text = "Close",
                            icon = Icons.Default.Close,
                            containerColor = Color(0xFF252B3F),
                            contentColor = Color.White,
                            onClick = onDismiss,
                            testTag = "backup_close_btn"
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TvDpadDialogButton(
                            text = if (isBusy) "Working..." else "Create .data Backup",
                            icon = Icons.Default.Backup,
                            containerColor = CyanPrimary,
                            contentColor = Color(0xFF0E121D),
                            onClick = {
                                if (isBusy) return@TvDpadDialogButton
                                isBusy = true
                                statusMessage = null
                                scope.launch {
                                    val res = TvBackupRestoreEngine.exportFullBackup(context)
                                    isBusy = false
                                    statusMessage = res.message
                                    refreshList()
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(createBtnFocus),
                            testTag = "backup_create_btn"
                        )

                        TvDpadDialogButton(
                            text = "Pick .data File",
                            icon = Icons.Default.FolderOpen,
                            containerColor = Color(0xFF252D46),
                            contentColor = Color.White,
                            onClick = { showFilePicker = true },
                            modifier = Modifier.weight(1f),
                            testTag = "backup_pick_file_btn"
                        )
                    }

                    if (isBusy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = CyanPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("Processing .data archive...", color = Color(0xFFB5BCD6), fontSize = 14.sp)
                        }
                    } else if (!statusMessage.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = statusMessage!!,
                                color = EmeraldSuccess,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = "Backups in Downloads",
                        color = Color(0xFF9EA6C4),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (backups.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Text("No .data backups found", color = Color(0xFF7D85A4), fontSize = 15.sp)
                        }
                    } else {
                        val fmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US) }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(backups, key = { it.file.absolutePath }) { item ->
                                val sizeKb = (item.sizeBytes / 1024L).coerceAtLeast(1L)
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF1A2136),
                                    border = BorderStroke(1.dp, Color(0x24FFFFFF)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${fmt.format(Date(item.lastModified))} • ${sizeKb} KB",
                                                color = Color(0xFF9EA6C4),
                                                fontSize = 12.sp
                                            )
                                        }
                                        TvDpadDialogButton(
                                            text = "Restore",
                                            icon = Icons.Default.Restore,
                                            containerColor = EmeraldSuccess,
                                            contentColor = Color(0xFF071A12),
                                            onClick = { pendingRestoreFile = item.file }
                                        )
                                        TvDpadDialogButton(
                                            text = "Delete",
                                            icon = Icons.Default.DeleteOutline,
                                            containerColor = Color(0xFF3A1F29),
                                            contentColor = CoralAccent,
                                            onClick = {
                                                runCatching { item.file.delete() }
                                                refreshList()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showFilePicker) {
                Dialog(
                    onDismissRequest = { showFilePicker = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    RnaFileExplorerScreen(
                        pickerMode = FileExplorerPickerMode.ALL_FILES,
                        onFilePicked = { picked ->
                            showFilePicker = false
                            if (picked.name.endsWith(".data", ignoreCase = true)) {
                                pendingRestoreFile = picked
                            } else {
                                Toast.makeText(context, "Select a .data backup file", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onClose = { showFilePicker = false }
                    )
                }
            }

            pendingRestoreFile?.let { fileToRestore ->
                Dialog(onDismissRequest = { pendingRestoreFile = null }) {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF151B2E)),
                        border = BorderStroke(1.5.dp, AmberAccent)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = "Restore ${fileToRestore.name}?",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TvDpadDialogButton(
                                    text = "Cancel",
                                    icon = Icons.Default.Close,
                                    containerColor = Color(0xFF252B3F),
                                    contentColor = Color.White,
                                    onClick = { pendingRestoreFile = null }
                                )
                                TvDpadDialogButton(
                                    text = "Restore Now",
                                    icon = Icons.Default.Restore,
                                    containerColor = EmeraldSuccess,
                                    contentColor = Color(0xFF071A12),
                                    onClick = {
                                        val target = fileToRestore
                                        pendingRestoreFile = null
                                        isBusy = true
                                        scope.launch {
                                            val res = TvBackupRestoreEngine.restoreFullBackup(context, target)
                                            isBusy = false
                                            statusMessage = res.message
                                            Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                            if (res.success) {
                                                onRestoreCompleted()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
