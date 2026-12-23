package com.frostysys.ui.tabs

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.ui.tv.RnaControllerNetworkBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Composable
internal fun MobileBackupRestoreWindow(
    palette: MobilePalette,
    tvIp: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var excludeApiKeys by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val cleanIp = tvIp.trim()
        if (cleanIp.isBlank()) {
            statusText = "Enter TV IP in ADB & Setup"
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isBusy = true
            statusText = "Restoring..."
            val msg = uploadUriBinaryToTv(
                context = context,
                uri = uri,
                url = "http://$cleanIp:${RnaControllerNetworkBridge.WEB_COMPANION_PORT}/api/bridge/backup/import"
            )
            statusText = msg
            isBusy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Export .data Backup",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Exclude API keys",
                        color = palette.textPrimary,
                        fontSize = 14.sp
                    )
                    Switch(
                        checked = excludeApiKeys,
                        onCheckedChange = { excludeApiKeys = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                        modifier = Modifier.testTag("mobile_backup_exclude_keys_switch")
                    )
                }
                Button(
                    enabled = !isBusy,
                    onClick = {
                        val cleanIp = tvIp.trim()
                        if (cleanIp.isBlank()) {
                            statusText = "Enter TV IP in ADB & Setup"
                            return@Button
                        }
                        scope.launch {
                            isBusy = true
                            statusText = "Exporting..."
                            val res = downloadTvBackupToPhone(context, cleanIp, excludeApiKeys)
                            statusText = res
                            isBusy = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("mobile_backup_export_btn")
                ) {
                    Text("Download .data Backup", fontWeight = FontWeight.Bold)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Restore .data Backup",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("mobile_backup_import_btn")
                ) {
                    Text("Select .data File", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        statusText?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
internal fun MobilePushSyncWindow(
    palette: MobilePalette,
    tvIp: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var titleInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val rnaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val cleanIp = tvIp.trim()
        if (cleanIp.isBlank()) {
            statusText = "Enter TV IP in ADB & Setup"
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isBusy = true
            statusText = "Installing..."
            val msg = uploadUriBinaryToTv(
                context = context,
                uri = uri,
                url = "http://$cleanIp:${RnaControllerNetworkBridge.WEB_COMPANION_PORT}/api/bridge/push-rna-bundle"
            )
            statusText = msg
            isBusy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Push Link to TV",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    placeholder = { Text("Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mobile_push_url_input")
                )
                Button(
                    enabled = !isBusy,
                    onClick = {
                        val cleanIp = tvIp.trim()
                        val cleanUrl = urlInput.trim()
                        if (cleanIp.isBlank()) {
                            statusText = "Enter TV IP in ADB & Setup"
                            return@Button
                        }
                        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
                            statusText = "Enter a valid http(s) URL"
                            return@Button
                        }
                        scope.launch {
                            isBusy = true
                            statusText = "Sending..."
                            val res = pushBookmarkJsonToTv(cleanIp, titleInput.trim(), cleanUrl)
                            statusText = res
                            if (res == "Sent to TV") {
                                titleInput = ""
                                urlInput = ""
                            }
                            isBusy = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B), contentColor = Color(0xFF0B0E14)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("mobile_push_bookmark_btn")
                ) {
                    Text("Send to TV", fontWeight = FontWeight.Bold)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Push .rna Bundle",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { rnaLauncher.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("mobile_push_rna_btn")
                ) {
                    Text("Select .rna File", color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        statusText?.let { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

private suspend fun downloadTvBackupToPhone(
    context: Context,
    tvIp: String,
    excludeApiKeys: Boolean
): String = withContext(Dispatchers.IO) {
    try {
        val excludeParam = if (excludeApiKeys) "1" else "0"
        val conn = URL("http://$tvIp:${RnaControllerNetworkBridge.WEB_COMPANION_PORT}/api/bridge/backup/export?excludeKeys=$excludeParam")
            .openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 30000
        conn.requestMethod = "GET"
        val code = conn.responseCode
        if (code != 200) {
            return@withContext "Export failed (HTTP $code)"
        }
        val cd = conn.getHeaderField("Content-Disposition").orEmpty()
        val fileName = Regex("filename=\"([^\"]+)\"").find(cd)?.groupValues?.getOrNull(1)
            ?: "RNA_TV_Backup_${System.currentTimeMillis()}.data"
        val bytes = conn.inputStream.use { it.readBytes() }
        conn.disconnect()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                return@withContext "Saved Downloads/$fileName"
            }
        }
        @Suppress("DEPRECATION")
        val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        dlDir.mkdirs()
        FileOutputStream(File(dlDir, fileName)).use { it.write(bytes) }
        "Saved Downloads/$fileName"
    } catch (e: Exception) {
        e.message ?: "Export failed"
    }
}

private suspend fun uploadUriBinaryToTv(
    context: Context,
    uri: Uri,
    url: String
): String = withContext(Dispatchers.IO) {
    try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext "Could not read file"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 30000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/octet-stream")
        conn.setFixedLengthStreamingMode(bytes.size)
        conn.outputStream.use { it.write(bytes) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        val obj = runCatching { JSONObject(body) }.getOrNull()
        when {
            obj == null -> "Done"
            obj.optString("status") == "OK" -> {
                val appName = obj.optString("appName")
                if (appName.isNotBlank()) "Installed $appName"
                else obj.optString("message", "Done")
            }
            else -> obj.optString("error", obj.optString("message", "Failed"))
        }
    } catch (e: Exception) {
        e.message ?: "Upload failed"
    }
}

private suspend fun pushBookmarkJsonToTv(
    tvIp: String,
    title: String,
    url: String
): String = withContext(Dispatchers.IO) {
    try {
        val payload = JSONObject().put("title", title).put("url", url).toString().toByteArray(Charsets.UTF_8)
        val conn = URL("http://$tvIp:${RnaControllerNetworkBridge.WEB_COMPANION_PORT}/api/bridge/push-bookmark")
            .openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 10000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setFixedLengthStreamingMode(payload.size)
        conn.outputStream.use { it.write(payload) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        val obj = runCatching { JSONObject(body) }.getOrNull()
        if (obj?.optString("status") == "OK") obj.optString("message", "Sent to TV")
        else obj?.optString("error", "Push failed") ?: "Push failed"
    } catch (e: Exception) {
        e.message ?: "Push failed"
    }
}
