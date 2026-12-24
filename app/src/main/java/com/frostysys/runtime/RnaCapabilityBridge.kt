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

    /**
     * Builds the initial JSON snapshot used by the document-start `window.rna` shim so
     * synchronous reads (`getManifest`, `getNavMode`, `storageGet`) work identically without
     * exposing `@JavascriptInterface` to untrusted subframes.
     */
    fun buildSnapshotJson(): String {
        val storageObj = JSONObject()
        if (manifest.hasPermission(RnaAppManifest.PERM_STORAGE)) {
            runCatching {
                storagePrefs.all.entries.take(MAX_KEYS).forEach { (k, v) ->
                    if (v is String) storageObj.put(k, v)
                }
            }
        }
        val manifestObj = JSONObject().apply {
            put("id", manifest.id)
            put("name", manifest.name)
            put("version", manifest.version)
            put("type", manifest.type)
            put("navMode", navModeProvider())
            put("userAgentMode", manifest.userAgentMode)
        }
        return JSONObject().apply {
            put("manifest", manifestObj)
            put("navMode", navModeProvider())
            put("canStorage", manifest.hasPermission(RnaAppManifest.PERM_STORAGE))
            put("canToast", manifest.hasPermission(RnaAppManifest.PERM_TOAST))
            put("canNav", manifest.hasPermission(RnaAppManifest.PERM_NAV))
            put("canExit", manifest.hasPermission(RnaAppManifest.PERM_EXIT))
            put("storage", storageObj)
            put("maxKeyLen", MAX_KEY_LEN)
            put("maxValueLen", MAX_VALUE_LEN)
            put("maxKeys", MAX_KEYS)
        }.toString()
    }

    /**
     * Handles messages received via `WebViewCompat.addWebMessageListener`.
     * Enforces both `isMainFrame == true` and strict origin match.
     */
    fun handleWebMessage(rawJson: String?, isMainFrame: Boolean, sourceOrigin: String?) {
        if (!isMainFrame) return
        val origin = sourceOrigin?.trim().orEmpty()
        if (!RnaAssetServer.isVirtualOriginUrl(origin) && !isOriginAllowed()) return
        val msg = runCatching { JSONObject(rawJson.orEmpty()) }.getOrNull() ?: return
        when (msg.optString("op")) {
            "storageSet" -> {
                storageSet(msg.optString("key"), msg.optString("value"))
            }
            "storageRemove" -> {
                storageRemove(msg.optString("key"))
            }
            "storageClear" -> {
                storageClear()
            }
            "showToast" -> {
                showToast(msg.optString("message"))
            }
            "requestNavMode" -> {
                requestNavMode(msg.optString("mode"))
            }
            "exitApp" -> {
                exitApp()
            }
        }
    }

    /**
     * Returns a hardened document-start script that defines a frozen `window.rna` backed
     * by the native `__rnaNativePort` WebMessageListener (main-frame virtual-origin only).
     */
    fun buildDocumentStartShimJs(): String {
        val snap = buildSnapshotJson()
        return """
            (function() {
              if (window.__rnaShimInstalled) return;
              window.__rnaShimInstalled = true;
              var _snap = $snap;
              var _store = Object.assign(Object.create(null), _snap.storage || {});
              var _manifest = _snap.manifest || {};
              var _navMode = String(_snap.navMode || 'dpad');
              function _post(obj) {
                try {
                  if (window.$PORT_NAME && typeof window.$PORT_NAME.postMessage === 'function') {
                    window.$PORT_NAME.postMessage(JSON.stringify(obj));
                    return true;
                  }
                } catch (_) {}
                return false;
              }
              var _api = Object.freeze({
                getManifest: function() {
                  return JSON.stringify(Object.assign({}, _manifest, { navMode: _navMode }));
                },
                storageGet: function(k) {
                  if (!_snap.canStorage || typeof k !== 'string' || !k) return null;
                  var sk = k.slice(0, _snap.maxKeyLen || 128);
                  return Object.prototype.hasOwnProperty.call(_store, sk) ? _store[sk] : null;
                },
                storageSet: function(k, v) {
                  if (!_snap.canStorage || typeof k !== 'string' || !k) return false;
                  var sk = k.slice(0, _snap.maxKeyLen || 128);
                  var sv = (v === null || v === undefined ? '' : String(v)).slice(0, _snap.maxValueLen || 65536);
                  var exists = Object.prototype.hasOwnProperty.call(_store, sk);
                  if (!exists && Object.keys(_store).length >= (_snap.maxKeys || 200)) return false;
                  _store[sk] = sv;
                  return _post({ op: 'storageSet', key: sk, value: sv });
                },
                storageRemove: function(k) {
                  if (!_snap.canStorage || typeof k !== 'string' || !k) return false;
                  var sk = k.slice(0, _snap.maxKeyLen || 128);
                  delete _store[sk];
                  return _post({ op: 'storageRemove', key: sk });
                },
                storageClear: function() {
                  if (!_snap.canStorage) return false;
                  _store = Object.create(null);
                  return _post({ op: 'storageClear' });
                },
                showToast: function(msg) {
                  if (!_snap.canToast || typeof msg !== 'string') return false;
                  var s = msg.trim().slice(0, 140);
                  if (!s) return false;
                  return _post({ op: 'showToast', message: s });
                },
                getNavMode: function() {
                  return _navMode;
                },
                requestNavMode: function(mode) {
                  if (!_snap.canNav || typeof mode !== 'string') return false;
                  var m = mode.trim().toLowerCase();
                  if (m === 'mouse') m = 'cursor';
                  if (m === 'gamepad' || m === 'raw') m = 'passthrough';
                  if (m !== 'dpad' && m !== 'cursor' && m !== 'scroll' && m !== 'passthrough') return false;
                  _navMode = m;
                  return _post({ op: 'requestNavMode', mode: m });
                },
                exitApp: function() {
                  if (!_snap.canExit) return false;
                  return _post({ op: 'exitApp' });
                }
              });
              try {
                Object.defineProperty(window, '$JS_OBJECT_NAME', {
                  value: _api,
                  writable: false,
                  configurable: false,
                  enumerable: true
                });
              } catch (_) {
                window.$JS_OBJECT_NAME = _api;
              }
            })();
        """.trimIndent()
    }

    companion object {
        const val JS_OBJECT_NAME = "rna"
        const val PORT_NAME = "__rnaNativePort"
        private const val MAX_KEY_LEN = 128
        private const val MAX_VALUE_LEN = 64 * 1024
        private const val MAX_KEYS = 200
    }
}
