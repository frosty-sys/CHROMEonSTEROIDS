package com.frostysys.runtime

import androidx.annotation.Keep
import com.frostysys.WebContainerActivity
import com.frostysys.data.model.RnaApp
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * Unified, validated manifest for RNA TV sandboxed web apps and offline `.rna`/`.wasm` bundles.
 */
@Keep
data class RnaAppManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val type: String = TYPE_WEB,
    val entry: String,
    val userAgentMode: String = UA_TV,
    val defaultNavMode: String = NAV_DPAD,
    val permissions: Set<String> = DEFAULT_PERMISSIONS,
    val enableAdBlock: Boolean = true,
    val icon: String? = null
) {
    val isWasmBundle: Boolean get() = type == TYPE_WASM_BUNDLE

    fun toInputModeInt(): Int = when (defaultNavMode) {
        NAV_CURSOR -> WebContainerActivity.MODE_MOUSE
        NAV_PASSTHROUGH -> WebContainerActivity.MODE_PASSTHROUGH
        else -> WebContainerActivity.MODE_DPAD
    }

    fun toJsonString(): String {
        val permArr = JSONArray()
        permissions.sorted().forEach { permArr.put(it) }
        return JSONObject().apply {
            put("id", id)
            put("name", name)
            put("version", version)
            put("type", type)
            put("entry", entry)
            put("userAgentMode", userAgentMode)
            put("defaultNavMode", defaultNavMode)
            put("permissions", permArr)
            put("enableAdBlock", enableAdBlock)
            if (!icon.isNullOrBlank()) put("icon", icon)
        }.toString(2)
    }

    fun hasPermission(permission: String): Boolean {
        return permissions.contains(permission.lowercase()) ||
            permissions.contains(permission.uppercase())
    }

    companion object {
        const val TYPE_WEB = "web"
        const val TYPE_WASM_BUNDLE = "wasm_bundle"

        const val UA_DESKTOP = "desktop"
        const val UA_TV = "tv"
        const val UA_MOBILE = "mobile"

        const val NAV_DPAD = "dpad"
        const val NAV_CURSOR = "cursor"
        const val NAV_PASSTHROUGH = "passthrough"

        const val PERM_STORAGE = "storage"
        const val PERM_TOAST = "toast"
        const val PERM_NAV = "nav"
        const val PERM_EXIT = "exit"
        const val PERM_INTERNET = "internet"

        val DEFAULT_PERMISSIONS: Set<String> = setOf(
            PERM_STORAGE,
            PERM_TOAST,
            PERM_NAV,
            PERM_EXIT,
            PERM_INTERNET
        )

        val KNOWN_PERMISSIONS: Set<String> = setOf(
            PERM_STORAGE,
            PERM_TOAST,
            PERM_NAV,
            PERM_EXIT,
            PERM_INTERNET,
            "gamepad"
        )

        private val SAFE_ID_REGEX = Regex("[^a-zA-Z0-9._-]")
        private val SAFE_ENTRY_SCHEME = setOf("http", "https")

        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        fun sanitizeId(raw: String): String {
            val cleaned = raw.trim().replace(SAFE_ID_REGEX, "_").trim('_').take(64)
            return cleaned.ifBlank { "rna_app" }
        }

        fun normalizeUserAgentMode(raw: String?): String = when (raw?.trim()?.lowercase()) {
            UA_DESKTOP -> UA_DESKTOP
            UA_MOBILE -> UA_MOBILE
            else -> UA_TV
        }

        fun normalizeNavMode(raw: String?): String = when (raw?.trim()?.lowercase()) {
            NAV_CURSOR, "mouse" -> NAV_CURSOR
            NAV_PASSTHROUGH, "gamepad", "raw" -> NAV_PASSTHROUGH
            else -> NAV_DPAD
        }

        fun resolveUserAgent(mode: String, defaultWebViewUa: String): String = when (normalizeUserAgentMode(mode)) {
            UA_DESKTOP -> DESKTOP_USER_AGENT
            UA_MOBILE -> MOBILE_USER_AGENT
            else -> defaultWebViewUa.replace("; wv", "")
        }

        /**
         * Returns true only when [rawUrl] is an http/https URL or a safe relative bundle entry path.
         */
        fun isSafeEntry(rawUrl: String, type: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return false
            val lower = trimmed.lowercase()
            if (lower.startsWith("javascript:") ||
                lower.startsWith("data:") ||
                lower.startsWith("vbscript:") ||
                lower.startsWith("file:///android_res")
            ) {
                return false
            }
            if (type == TYPE_WASM_BUNDLE) {
                if (lower.startsWith("https://${RnaAssetServer.VIRTUAL_HOST}/")) return true
                if (lower.startsWith("http://") || lower.startsWith("https://")) return true
                if (trimmed.contains("..") || trimmed.contains("\\")) return false
                return !trimmed.contains(":")
            }
            return runCatching {
                val uri = URI(trimmed)
                val scheme = uri.scheme?.lowercase()
                scheme != null && scheme in SAFE_ENTRY_SCHEME && !uri.host.isNullOrBlank()
            }.getOrDefault(false)
        }

        /**
         * Parses and validates a manifest JSON string with strict safe defaults.
         * Returns `null` if the JSON is malformed or its `entry` fails safety validation.
         */
        fun parseJson(jsonText: String): RnaAppManifest? {
            return runCatching {
                val obj = JSONObject(jsonText)
                val rawType = obj.optString("type", "").trim().lowercase()
                val legacySource = obj.optString("sourceType", "").trim().uppercase()
                val resolvedType = when {
                    rawType == TYPE_WASM_BUNDLE || rawType == "bundle" || rawType == "wasm" -> TYPE_WASM_BUNDLE
                    rawType == TYPE_WEB -> TYPE_WEB
                    legacySource == "BUNDLE" -> TYPE_WASM_BUNDLE
                    else -> TYPE_WEB
                }

                val rawEntry = obj.optString("entry", "")
                    .ifBlank { obj.optString("sourceUriOrContent", "") }
                    .trim()

                val safeEntry = when {
                    resolvedType == TYPE_WASM_BUNDLE && rawEntry.startsWith("file://", ignoreCase = true) -> {
                        "index.html"
                    }
                    else -> rawEntry
                }
                if (!isSafeEntry(safeEntry, resolvedType)) return@runCatching null

                val rawId = obj.optString("id", "").ifBlank { obj.optString("packageName", "rna_app") }
                val rawName = obj.optString("name", "")
                    .ifBlank { obj.optString("title", "RNA App") }
                    .trim()
                    .take(40)
                    .ifBlank { "RNA App" }
                val rawVersion = obj.optString("version", "1.0.0").trim().take(20).ifBlank { "1.0.0" }
                val rawUa = obj.optString("userAgentMode", UA_TV)
                val rawNav = obj.optString("defaultNavMode", "")
                    .ifBlank { obj.optString("defaultInputMode", NAV_DPAD) }
                val enableAdBlock = obj.optBoolean("enableAdBlock", resolvedType != TYPE_WASM_BUNDLE)
                val icon = obj.optString("icon", "").trim().ifBlank { null }

                val perms = mutableSetOf<String>()
                val arr = obj.optJSONArray("permissions")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val p = arr.optString(i, "").trim().lowercase()
                        if (p in KNOWN_PERMISSIONS) perms.add(p)
                    }
                }
                if (perms.isEmpty()) {
                    perms.addAll(DEFAULT_PERMISSIONS)
                }

                RnaAppManifest(
                    id = sanitizeId(rawId),
                    name = rawName,
                    version = rawVersion,
                    type = resolvedType,
                    entry = safeEntry,
                    userAgentMode = normalizeUserAgentMode(rawUa),
                    defaultNavMode = normalizeNavMode(rawNav),
                    permissions = perms,
                    enableAdBlock = enableAdBlock,
                    icon = icon
                )
            }.getOrNull()
        }

        /**
         * Derives a validated [RnaAppManifest] from an existing [RnaApp] Room entity.
         */
        fun fromRnaApp(app: RnaApp): RnaAppManifest {
            val isBundle = app.sourceType.equals("BUNDLE", ignoreCase = true)
            val perms = app.permissions
                .map { it.trim().lowercase() }
                .filter { it in KNOWN_PERMISSIONS }
                .toMutableSet()
            // Ensure core runtime capabilities stay consistent for sandboxed apps
            perms.add(PERM_STORAGE)
            perms.add(PERM_TOAST)
            perms.add(PERM_NAV)
            perms.add(PERM_EXIT)

            val uaMode = perms.firstOrNull { it == "ua_desktop" }?.let { UA_DESKTOP }
                ?: if (app.sourceUriOrContent.contains("xbox.com/play", true) ||
                    app.sourceUriOrContent.contains("discord.com", true) ||
                    app.sourceUriOrContent.contains("pairdrop.net", true)
                ) {
                    UA_DESKTOP
                } else {
                    UA_TV
                }

            val navMode = when (app.defaultInputMode.trim().uppercase()) {
                "MOUSE", "CURSOR" -> NAV_CURSOR
                "PASSTHROUGH", "GAMEPAD" -> NAV_PASSTHROUGH
                else -> NAV_DPAD
            }

            return RnaAppManifest(
                id = sanitizeId(app.id),
                name = app.title.ifBlank { "RNA App" }.take(40),
                version = app.version.ifBlank { "1.0.0" },
                type = if (isBundle) TYPE_WASM_BUNDLE else TYPE_WEB,
                entry = app.sourceUriOrContent.trim(),
                userAgentMode = uaMode,
                defaultNavMode = navMode,
                permissions = perms,
                enableAdBlock = !isBundle,
                icon = app.iconBase64
            )
        }
    }
}
