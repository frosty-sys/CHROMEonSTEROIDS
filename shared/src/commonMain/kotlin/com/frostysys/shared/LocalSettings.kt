package com.frostysys.shared

/**
 * Local-first browser settings model shared across Android and Windows Desktop (KMP).
 * Deliberately contains ZERO profile, account, or cloud sync fields.
 */
data class LocalSettings(
    val startupMode: String = STARTUP_CONTINUE,
    val startupUrls: List<String> = emptyList(),
    val searchEngineId: String = SearchEngines.GOOGLE.id,
    val downloadPath: String = "",
    val askBeforeDownload: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val memorySaverEnabled: Boolean = false,
    val energySaverEnabled: Boolean = false,
    val energySaverMode: String = ENERGY_BATTERY_20,
    val preloadPagesMode: String = PRELOAD_STANDARD,
    val graphicsAcceleration: Boolean = true,
    val runInBackground: Boolean = false,
    val showSystemNotifications: Boolean = true,
    val launchOnOsStartup: Boolean = false,
    val browserEngine: String = ENGINE_WEBVIEW2,
    val autoUpdateEnabled: Boolean = true,
    val themeMode: String = "dark",
    val homepageUrl: String = "chrome://newtab",
    val showHomeButton: Boolean = true,
    val showBookmarksBar: Boolean = false,
    val zoomPercent: Int = 100,
    val pinnedExtensionIds: Set<String> = emptySet(),
    val installedExtensionPaths: List<String> = emptyList(),
    val alwaysActiveSites: List<String> = emptyList(),
    val aiEnabled: Boolean = true,
    val offerTranslate: Boolean = true,
    val httpsFirst: Boolean = true,
    val doNotTrack: Boolean = false
) {
    fun toJson(): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"startupMode\": ").append(q(startupMode)).append(",\n")
        sb.append("  \"startupUrls\": ").append(qList(startupUrls)).append(",\n")
        sb.append("  \"searchEngineId\": ").append(q(searchEngineId)).append(",\n")
        sb.append("  \"downloadPath\": ").append(q(downloadPath)).append(",\n")
        sb.append("  \"askBeforeDownload\": ").append(askBeforeDownload).append(",\n")
        sb.append("  \"adBlockEnabled\": ").append(adBlockEnabled).append(",\n")
        sb.append("  \"memorySaverEnabled\": ").append(memorySaverEnabled).append(",\n")
        sb.append("  \"energySaverEnabled\": ").append(energySaverEnabled).append(",\n")
        sb.append("  \"energySaverMode\": ").append(q(energySaverMode)).append(",\n")
        sb.append("  \"preloadPagesMode\": ").append(q(preloadPagesMode)).append(",\n")
        sb.append("  \"graphicsAcceleration\": ").append(graphicsAcceleration).append(",\n")
        sb.append("  \"runInBackground\": ").append(runInBackground).append(",\n")
        sb.append("  \"showSystemNotifications\": ").append(showSystemNotifications).append(",\n")
        sb.append("  \"launchOnOsStartup\": ").append(launchOnOsStartup).append(",\n")
        sb.append("  \"browserEngine\": ").append(q(browserEngine)).append(",\n")
        sb.append("  \"autoUpdateEnabled\": ").append(autoUpdateEnabled).append(",\n")
        sb.append("  \"themeMode\": ").append(q(themeMode)).append(",\n")
        sb.append("  \"homepageUrl\": ").append(q(homepageUrl)).append(",\n")
        sb.append("  \"showHomeButton\": ").append(showHomeButton).append(",\n")
        sb.append("  \"showBookmarksBar\": ").append(showBookmarksBar).append(",\n")
        sb.append("  \"zoomPercent\": ").append(zoomPercent.coerceIn(25, 300)).append(",\n")
        sb.append("  \"pinnedExtensionIds\": ").append(qList(pinnedExtensionIds.toList())).append(",\n")
        sb.append("  \"installedExtensionPaths\": ").append(qList(installedExtensionPaths)).append(",\n")
        sb.append("  \"alwaysActiveSites\": ").append(qList(alwaysActiveSites)).append(",\n")
        sb.append("  \"aiEnabled\": ").append(aiEnabled).append(",\n")
        sb.append("  \"offerTranslate\": ").append(offerTranslate).append(",\n")
        sb.append("  \"httpsFirst\": ").append(httpsFirst).append(",\n")
        sb.append("  \"doNotTrack\": ").append(doNotTrack).append("\n")
        sb.append("}")
        return sb.toString()
    }

    companion object {
        const val STARTUP_NTP = "ntp"
        const val STARTUP_CONTINUE = "continue"
        const val STARTUP_SPECIFIC = "specific"

        const val ENERGY_BATTERY_20 = "battery_20"
        const val ENERGY_UNPLUGGED = "unplugged"

        const val PRELOAD_STANDARD = "standard"
        const val PRELOAD_EXTENDED = "extended"

        const val ENGINE_WEBVIEW2 = "webview2"
        const val ENGINE_JCEF = "jcef"
        const val ENGINE_GECKO = "gecko"
        const val ENGINE_ANDROID_WEBVIEW = "webview"

        fun fromJson(raw: String): LocalSettings {
            if (raw.isBlank()) return LocalSettings()
            fun str(key: String, def: String): String {
                val m = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"").find(raw) ?: return def
                return unescapeJson(m.groupValues[1])
            }
            fun bool(key: String, def: Boolean): Boolean {
                val m = Regex("\"$key\"\\s*:\\s*(true|false)").find(raw) ?: return def
                return m.groupValues[1] == "true"
            }
            fun int(key: String, def: Int): Int {
                val m = Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(raw) ?: return def
                return m.groupValues[1].toIntOrNull() ?: def
            }
            fun strList(key: String): List<String> {
                val m = Regex("\"$key\"\\s*:\\s*\\[(.*?)]", setOf(RegexOption.DOT_MATCHES_ALL)).find(raw) ?: return emptyList()
                val body = m.groupValues[1]
                return Regex("\"((?:\\\\.|[^\"])*)\"").findAll(body)
                    .map { unescapeJson(it.groupValues[1]) }
                    .filter { it.isNotBlank() }
                    .toList()
            }
            return LocalSettings(
                startupMode = str("startupMode", STARTUP_CONTINUE),
                startupUrls = strList("startupUrls"),
                searchEngineId = str("searchEngineId", SearchEngines.GOOGLE.id),
                downloadPath = str("downloadPath", ""),
                askBeforeDownload = bool("askBeforeDownload", false),
                adBlockEnabled = bool("adBlockEnabled", true),
                memorySaverEnabled = bool("memorySaverEnabled", false),
                energySaverEnabled = bool("energySaverEnabled", false),
                energySaverMode = str("energySaverMode", ENERGY_BATTERY_20),
                preloadPagesMode = str("preloadPagesMode", PRELOAD_STANDARD),
                graphicsAcceleration = bool("graphicsAcceleration", true),
                runInBackground = bool("runInBackground", false),
                showSystemNotifications = bool("showSystemNotifications", true),
                launchOnOsStartup = bool("launchOnOsStartup", false),
                browserEngine = str("browserEngine", ENGINE_WEBVIEW2),
                autoUpdateEnabled = bool("autoUpdateEnabled", true),
                themeMode = str("themeMode", "dark"),
                homepageUrl = str("homepageUrl", "chrome://newtab"),
                showHomeButton = bool("showHomeButton", true),
                showBookmarksBar = bool("showBookmarksBar", false),
                zoomPercent = int("zoomPercent", 100).coerceIn(25, 300),
                pinnedExtensionIds = strList("pinnedExtensionIds").toSet(),
                installedExtensionPaths = strList("installedExtensionPaths"),
                alwaysActiveSites = strList("alwaysActiveSites"),
                aiEnabled = bool("aiEnabled", true),
                offerTranslate = bool("offerTranslate", true),
                httpsFirst = bool("httpsFirst", true),
                doNotTrack = bool("doNotTrack", false)
            )
        }

        private fun escapeJson(s: String): String =
            s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t")

        private fun unescapeJson(s: String): String = buildString(s.length) {
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        '"' -> append('"')
                        '\\' -> append('\\')
                        'n' -> append('\n')
                        'r' -> append('\r')
                        't' -> append('\t')
                        else -> append(s[i + 1])
                    }
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }

        private fun q(s: String): String = "\"${escapeJson(s)}\""
        private fun qList(items: List<String>): String =
            items.joinToString(prefix = "[", postfix = "]", separator = ", ") { q(it) }
    }
}
