package com.frostysys.runtime

import android.content.Context
import android.net.Uri
import android.view.KeyEvent
import org.json.JSONObject

/**
 * Per-app runtime profile storing nav mode, User-Agent, ad-block, zoom,
 * and custom TV remote button -> web keyboard / nav-mode mappings per app ID or URL host.
 */
data class RnaPerAppProfile(
    val key: String,
    val navMode: String = "dpad",        // "dpad" | "cursor" | "scroll" | "passthrough"
    val userAgentMode: String = "desktop", // "desktop" | "tv" | "mobile"
    val enableAdBlock: Boolean = true,
    val zoomPercent: Int = 100,
    val remoteKeyMappings: Map<Int, String> = emptyMap() // Android KeyEvent keyCode -> web key or "MODE:*"
)

object RnaAppProfilesStore {
    const val PREFS_NAME = "rna_app_profiles_prefs"
    private const val KEY_PREFIX = "profile_"

    val AVAILABLE_REMOTE_KEYS: List<Pair<Int, String>> = listOf(
        KeyEvent.KEYCODE_PROG_RED to "Red",
        KeyEvent.KEYCODE_PROG_GREEN to "Green",
        KeyEvent.KEYCODE_PROG_YELLOW to "Yellow",
        KeyEvent.KEYCODE_PROG_BLUE to "Blue",
        KeyEvent.KEYCODE_MEDIA_REWIND to "Rewind",
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to "Fast Forward",
        KeyEvent.KEYCODE_MENU to "Menu",
        KeyEvent.KEYCODE_INFO to "Info"
    )

    val AVAILABLE_WEB_ACTIONS: List<Pair<String, String>> = listOf(
        "Space" to "Space (Play/Pause)",
        "f" to "F (Fullscreen)",
        "Escape" to "Esc",
        "Enter" to "Enter",
        "ArrowLeft" to "Arrow Left",
        "ArrowRight" to "Arrow Right",
        "ArrowUp" to "Arrow Up",
        "ArrowDown" to "Arrow Down",
        "m" to "M (Mute)",
        "MODE:DPAD" to "Switch to D-Pad",
        "MODE:CURSOR" to "Switch to Cursor",
        "MODE:PASSTHROUGH" to "Switch to Passthrough"
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun resolveProfileKey(appId: String?, url: String?): String {
        val cleanId = appId?.trim().orEmpty()
        if (cleanId.isNotBlank()) return "app:$cleanId"
        val host = runCatching { Uri.parse(url.orEmpty()).host?.lowercase() }.getOrNull().orEmpty()
        return if (host.isNotBlank()) "host:$host" else "default"
    }

    fun getProfile(context: Context, key: String): RnaPerAppProfile? {
        val raw = prefs(context).getString("$KEY_PREFIX$key", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val map = linkedMapOf<Int, String>()
            val mapObj = obj.optJSONObject("remoteKeyMappings")
            if (mapObj != null) {
                val it = mapObj.keys()
                while (it.hasNext()) {
                    val kStr = it.next()
                    val code = kStr.toIntOrNull() ?: continue
                    val target = mapObj.optString(kStr).trim()
                    if (target.isNotBlank()) map[code] = target
                }
            }
            RnaPerAppProfile(
                key = key,
                navMode = obj.optString("navMode", "dpad"),
                userAgentMode = obj.optString("userAgentMode", "desktop"),
                enableAdBlock = obj.optBoolean("enableAdBlock", true),
                zoomPercent = obj.optInt("zoomPercent", 100).coerceIn(50, 200),
                remoteKeyMappings = map
            )
        }.getOrNull()
    }

    fun saveProfile(context: Context, profile: RnaPerAppProfile) {
        val mapObj = JSONObject()
        profile.remoteKeyMappings.forEach { (code, action) ->
            if (action.isNotBlank()) mapObj.put(code.toString(), action)
        }
        val obj = JSONObject().apply {
            put("navMode", profile.navMode)
            put("userAgentMode", profile.userAgentMode)
            put("enableAdBlock", profile.enableAdBlock)
            put("zoomPercent", profile.zoomPercent.coerceIn(50, 200))
            put("remoteKeyMappings", mapObj)
        }
        prefs(context).edit().putString("$KEY_PREFIX${profile.key}", obj.toString()).apply()
    }

    fun setKeyMapping(context: Context, profileKey: String, remoteKeyCode: Int, webAction: String?) {
        val existing = getProfile(context, profileKey) ?: RnaPerAppProfile(key = profileKey)
        val updatedMap = existing.remoteKeyMappings.toMutableMap()
        if (webAction.isNullOrBlank()) {
            updatedMap.remove(remoteKeyCode)
        } else {
            updatedMap[remoteKeyCode] = webAction
        }
        saveProfile(context, existing.copy(remoteKeyMappings = updatedMap))
    }

    fun dispatchWebKeyJs(webKey: String): String {
        val safeKey = webKey.replace("\\", "\\\\").replace("'", "\\'")
        val codeName = when (webKey) {
            " " -> "Space"
            "Space" -> "Space"
            else -> safeKey
        }
        val actualKey = if (webKey == "Space") " " else safeKey
        return """
            (function(){
              var t = document.activeElement || document.body;
              ['keydown','keyup'].forEach(function(ev){
                t.dispatchEvent(new KeyboardEvent(ev,{key:'$actualKey',code:'$codeName',bubbles:true,cancelable:true}));
              });
            })();
        """.trimIndent()
    }
}
