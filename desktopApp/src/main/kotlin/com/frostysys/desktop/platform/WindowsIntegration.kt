package com.frostysys.desktop.platform

import com.frostysys.shared.LocalSettings
import com.frostysys.shared.SteroidsConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Native Windows integrations for Chrome on Steroids Desktop:
 * - Persistent `%LOCALAPPDATA%\ChromeOnSteroids\UserData`
 * - Local-first JSON settings persistence (`settings.json`)
 * - WebView2 Evergreen Runtime check + installer bootstrap
 * - Native Windows file picker / save dialog via AWT FileDialog
 * - Start Menu & Desktop `.lnk` shortcut installer (`--app=<url>`)
 * - Launch-on-Windows-startup Registry toggle & Proxy settings launcher
 */
object WindowsIntegration {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val isWindows: Boolean =
        System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)

    fun appDataRoot(): File {
        val local = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
        val base = if (local != null) File(local) else File(System.getProperty("user.home"), ".local/share")
        return File(base, SteroidsConfig.WINDOWS_USER_DATA_DIR_NAME).apply { mkdirs() }
    }

    fun getUserDataFolder(): File = File(appDataRoot(), "UserData").apply { mkdirs() }

    fun getSettingsFile(): File = File(appDataRoot(), "settings.json")

    fun getPendingUpdateDir(): File = File(appDataRoot(), "PendingUpdate").apply { mkdirs() }

    fun getDefaultDownloadsDir(): File {
        val dl = File(System.getProperty("user.home"), "Downloads")
        if (!dl.exists()) dl.mkdirs()
        return dl
    }

    fun loadSettings(): LocalSettings {
        val file = getSettingsFile()
        if (!file.exists()) return LocalSettings(downloadPath = getDefaultDownloadsDir().absolutePath)
        val parsed = runCatching { LocalSettings.fromJson(file.readText(Charsets.UTF_8)) }.getOrNull()
            ?: LocalSettings()
        return if (parsed.downloadPath.isBlank()) {
            parsed.copy(downloadPath = getDefaultDownloadsDir().absolutePath)
        } else parsed
    }

    fun saveSettings(settings: LocalSettings) {
        runCatching {
            val file = getSettingsFile()
            file.parentFile?.mkdirs()
            file.writeText(settings.toJson(), Charsets.UTF_8)
        }
    }

    /**
     * Checks whether the Microsoft Edge WebView2 Evergreen Runtime is installed on Windows.
     */
    fun isWebView2RuntimeInstalled(): Boolean {
        if (!isWindows) return false
        val edgeClientKey = "SOFTWARE\\WOW6432Node\\Microsoft\\EdgeUpdate\\Clients\\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}"
        val edgeClientKeyNative = "SOFTWARE\\Microsoft\\EdgeUpdate\\Clients\\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}"
        val regChecks = listOf(
            "HKLM\\$edgeClientKey",
            "HKLM\\$edgeClientKeyNative",
            "HKCU\\$edgeClientKeyNative"
        )
        for (key in regChecks) {
            val ok = runCatching {
                val p = ProcessBuilder("reg", "query", key, "/v", "pv")
                    .redirectErrorStream(true)
                    .start()
                val out = p.inputStream.bufferedReader().readText()
                val exit = p.waitFor()
                exit == 0 && out.contains("pv") && !out.contains("0.0.0.0")
            }.getOrDefault(false)
            if (ok) return true
        }
        val pf86 = System.getenv("ProgramFiles(x86)")
        if (!pf86.isNullOrBlank()) {
            val appDir = File(pf86, "Microsoft\\EdgeWebView\\Application")
            if (appDir.isDirectory && appDir.listFiles()?.any { it.isDirectory } == true) {
                return true
            }
        }
        return false
    }

    /**
     * Downloads the official Microsoft Edge WebView2 Evergreen Bootstrapper and runs it.
     */
    fun bootstrapWebView2EvergreenInstaller(onStatus: (String) -> Unit): Boolean {
        if (!isWindows) {
            onStatus("WebView2 bootstrapper is only supported on Windows.")
            return false
        }
        return runCatching {
            onStatus("Downloading Microsoft Edge WebView2 installer…")
            val dest = File(System.getProperty("java.io.tmpdir"), "MicrosoftEdgeWebview2Setup.exe")
            val req = Request.Builder().url(SteroidsConfig.WEBVIEW2_EVERGREEN_BOOTSTRAPPER_URL).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.byteStream()?.use { input ->
                    dest.outputStream().use { out -> input.copyTo(out) }
                } ?: error("Empty installer body")
            }
            onStatus("Launching WebView2 installer…")
            ProcessBuilder(dest.absolutePath, "/silent", "/install").start()
            true
        }.getOrElse { err ->
            onStatus("Could not install WebView2 runtime: ${err.message}")
            false
        }
    }

    /**
     * Native Windows file open dialog (`IFileOpenDialog` via AWT FileDialog).
     */
    fun openNativeFilePicker(
        title: String = "Select file",
        allowMultiple: Boolean = false,
        allowedExtensions: List<String> = emptyList()
    ): List<File> {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
        dialog.isMultipleMode = allowMultiple
        if (allowedExtensions.isNotEmpty()) {
            val normalized = allowedExtensions.map { it.trim().trimStart('.').lowercase() }.toSet()
            dialog.setFilenameFilter { _, name ->
                val ext = name.substringAfterLast('.', "").lowercase()
                ext in normalized
            }
        }
        dialog.isVisible = true
        return dialog.files?.toList().orEmpty()
    }

    /**
     * Native Windows folder picker for unpacked Chromium extensions or download folder.
     */
    fun openNativeDirectoryPicker(title: String = "Select folder"): File? {
        val chooser = javax.swing.JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
        }
        return if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile
        } else null
    }

    /**
     * Native Windows Save-As dialog.
     */
    fun saveNativeFileDialog(
        suggestedName: String,
        title: String = "Save as"
    ): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
        dialog.file = suggestedName
        dialog.isVisible = true
        val dir = dialog.directory ?: return null
        val file = dialog.file ?: return null
        return File(dir, file)
    }

    /**
     * Creates a real `.lnk` Start Menu shortcut inside
     * `%APPDATA%\Microsoft\Windows\Start Menu\Programs\Chrome on Steroids Apps\`
     * (and optionally on Desktop) launching this executable with `--app=<url>`.
     */
    fun installWebAppShortcut(
        title: String,
        url: String,
        addDesktopShortcut: Boolean
    ): Result<List<File>> = runCatching {
        val cleanUrl = url.trim()
        require(cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true)) {
            "Only http/https web apps can be installed."
        }
        val safeName = title.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .take(64)
            .ifBlank { "Web App" }

        val exePath = resolveCurrentExecutablePath()
        val created = mutableListOf<File>()

        if (isWindows) {
            val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                ?: error("APPDATA environment variable missing")
            val menuDir = File(appData, "Microsoft\\Windows\\Start Menu\\Programs\\${SteroidsConfig.WINDOWS_START_MENU_FOLDER}")
            menuDir.mkdirs()
            val startMenuLnk = File(menuDir, "$safeName.lnk")
            createWindowsLnk(startMenuLnk, exePath, "--app=$cleanUrl", safeName)
            created.add(startMenuLnk)

            if (addDesktopShortcut) {
                val desktopDir = File(System.getProperty("user.home"), "Desktop")
                desktopDir.mkdirs()
                val desktopLnk = File(desktopDir, "$safeName.lnk")
                createWindowsLnk(desktopLnk, exePath, "--app=$cleanUrl", safeName)
                created.add(desktopLnk)
            }
        } else {
            val appsDir = File(appDataRoot(), "apps").apply { mkdirs() }
            val meta = File(appsDir, "$safeName.desktop")
            meta.writeText(
                "[Desktop Entry]\nType=Application\nName=$safeName\nExec=\"$exePath\" \"--app=$cleanUrl\"\n",
                Charsets.UTF_8
            )
            created.add(meta)
        }
        created
    }

    private fun psSingleQuote(value: String): String = "'" + value.replace("'", "''") + "'"

    private fun createWindowsLnk(lnkFile: File, targetExe: String, arguments: String, description: String) {
        val workDir = File(targetExe).parentFile?.absolutePath ?: System.getProperty("user.home")
        val script = buildString {
            append("\$ws = New-Object -ComObject WScript.Shell; ")
            append("\$s = \$ws.CreateShortcut(${psSingleQuote(lnkFile.absolutePath)}); ")
            append("\$s.TargetPath = ${psSingleQuote(targetExe)}; ")
            append("\$s.Arguments = ${psSingleQuote(arguments)}; ")
            append("\$s.WorkingDirectory = ${psSingleQuote(workDir)}; ")
            append("\$s.Description = ${psSingleQuote(description)}; ")
            append("\$s.Save()")
        }
        val proc = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script)
            .redirectErrorStream(true)
            .start()
        val exit = proc.waitFor()
        if (exit != 0) {
            val msg = proc.inputStream.bufferedReader().readText().trim()
            error("Shortcut creation failed (exit $exit): $msg")
        }
    }

    fun resolveCurrentExecutablePath(): String {
        val procPath = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull()
        if (!procPath.isNullOrBlank()) return procPath
        return System.getProperty("java.home") + File.separator + "bin" + File.separator +
            if (isWindows) "javaw.exe" else "java"
    }

    fun openWindowsProxySettings() {
        runCatching {
            if (isWindows) {
                ProcessBuilder("cmd.exe", "/c", "start", "", "ms-settings:network-proxy").start()
            }
        }
    }

    fun setLaunchOnWindowsStartup(enabled: Boolean) {
        if (!isWindows) return
        val runKey = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
        val exe = resolveCurrentExecutablePath()
        runCatching {
            if (enabled) {
                ProcessBuilder("reg", "add", runKey, "/v", "ChromeOnSteroids", "/t", "REG_SZ", "/d", "\"$exe\"", "/f")
                    .start()
                    .waitFor()
            } else {
                ProcessBuilder("reg", "delete", runKey, "/v", "ChromeOnSteroids", "/f")
                    .start()
                    .waitFor()
            }
        }
    }
}
