package com.frostysys.runtime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.widget.Toast
import androidx.annotation.Keep
import org.json.JSONObject

/**
 * Capability-gated JS-to-Native bridge exposed as `window.rna` inside sandboxed RNA apps.
 *
 * - Every method checks both the app manifest's granted permissions and the active WebView origin.
 * - Storage is strictly namespaced per sanitized `manifest.id`.
 * - UI actions (`toast`, `requestNavMode`, `exitApp`) are marshaled onto the main thread.
 */
@Keep
class RnaCapabilityBridge(
    context: Context,
    private val manifest: RnaAppManifest,
    private val currentOriginProvider: () -> String,
    private val navModeProvider: () -> String,
    private val onRequestNavMode: (String) -> Boolean,
    private val onExitRequested: () -> Unit
) {
    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val storagePrefsName = "rna_sandbox_storage_${RnaAppManifest.sanitizeId(manifest.id)}"
    private val storagePrefs by lazy {
        appContext.getSharedPreferences(storagePrefsName, Context.MODE_PRIVATE)
    }

    private fun isOriginAllowed(): Boolean {
        val current = currentOriginProvider().trim()
        if (current.isBlank()) return false
        if (manifest.isWasmBundle || RnaAssetServer.isVirtualOriginUrl(manifest.entry)) {
            return RnaAssetServer.isVirtualOriginUrl(current)
        }
        val entryUri = runCatching { android.net.Uri.parse(manifest.entry) }.getOrNull() ?: return false
        val currentUri = runCatching { android.net.Uri.parse(current) }.getOrNull() ?: return false
        val entryScheme = entryUri.scheme?.lowercase() ?: return false
        val currentScheme = currentUri.scheme?.lowercase() ?: return false
        if (entryScheme == "https" && currentScheme != "https") return false
        val entryHost = entryUri.host?.lowercase() ?: return false
        val currentHost = currentUri.host?.lowercase() ?: return false
        if (entryHost.isBlank() || currentHost.isBlank()) return false
        return currentHost == entryHost
    }

    @JavascriptInterface
    fun getManifest(): String {
        if (!isOriginAllowed()) return "{}"
        return JSONObject().apply {
            put("id", manifest.id)
            put("name", manifest.name)
            put("version", manifest.version)
            put("type", manifest.type)
            put("navMode", navModeProvider())
            put("userAgentMode", manifest.userAgentMode)
        }.toString()
    }

    @JavascriptInterface
    fun storageGet(key: String?): String? {
        if (!isOriginAllowed() || !manifest.hasPermission(RnaAppManifest.PERM_STORAGE)) return null
        val safeKey = key?.take(MAX_KEY_LEN)?.takeIf { it.isNotBlank() } ?: return null
        return storagePrefs.getString(safeKey, null)
    }

    @JavascriptInterface
    fun storageSet(key: String?, value: String?): Boolean {
        if (!isOriginAllowed() || !manifest.hasPermission(RnaAppManifest.PERM_STORAGE)) return false
        val safeKey = key?.take(MAX_KEY_LEN)?.takeIf { it.isNotBlank() } ?: return false
        val safeVal = value?.take(MAX_VALUE_LEN) ?: ""
        if (storagePrefs.all.size >= MAX_KEYS && !storagePrefs.contains(safeKey)) return false
        storagePrefs.edit().putString(safeKey, safeVal).apply()
        return true
    }

    @JavascriptInterface
    fun storageRemove(key: String?): Boolean {
        if (!isOriginAllowed() || !manifest.hasPermission(RnaAppManifest.PERM_STORAGE)) return false
        val safeKey = key?.take(MAX_KEY_LEN)?.takeIf { it.isNotBlank() } ?: return false
        storagePrefs.edit().remove(safeKey).apply()
        return true
    }

    @JavascriptInterface
    fun storageClear(): Boolean {
        if (!isOriginAllowed() || !manifest.hasPermission(RnaAppManifest.PERM_STORAGE)) return false
        storagePrefs.edit().clear().apply()
        return true
    }

    @JavascriptInterface
    fun showToast(message: String?): Boolean {
        if (!isOriginAllowed() || !manifest.hasPermission(RnaAppManifest.PERM_TOAST)) return false
        val safeMsg = message?.trim()?.take(140)?.takeIf { it.isNotEmpty() } ?: return false
        mainHandler.post {
            Toast.makeText(appContext, safeMsg, Toast.LENGTH_SHORT).show()
        }
        return true
    }

    @JavascriptInterface
    fun getNavMode(): String {
        if (!isOriginAllowed()) return RnaAppManifest.NAV_DPAD
        return navModeProvider()
    }

    @JavascriptInterface
    fun requestNavMode(mode: String?): Boolean {
        if (!isOriginAllowed() || !manifest.hasPermission(RnaAppManifest.PERM_NAV)) return false
        val normalized = when (mode?.trim()?.lowercase()) {
            RnaAppManifest.NAV_DPAD -> RnaAppManifest.NAV_DPAD
            RnaAppManifest.NAV_CURSOR, "mouse" -> RnaAppManifest.NAV_CURSOR
            RnaAppManifest.NAV_PASSTHROUGH, "gamepad", "raw" -> RnaAppManifest.NAV_PASSTHROUGH
            else -> return false
        }
        mainHandler.post {
            onRequestNavMode(normalized)
        }
        return true
    }

    @JavascriptInterface
    fun exitApp(): Boolean {
        if (!isOriginAllowed() || !manifest.hasPermission(RnaAppManifest.PERM_EXIT)) return false
        mainHandler.post {
            onExitRequested()
        }
        return true
    }

    companion object {
        const val JS_OBJECT_NAME = "rna"
        private const val MAX_KEY_LEN = 128
        private const val MAX_VALUE_LEN = 64 * 1024
        private const val MAX_KEYS = 200
    }
}
