package com.frostysys.shared

/**
 * Variant-strict update asset matcher shared by Android and Windows Desktop updaters.
 * Guarantees:
 * - Android GeckoView+WebView updates ONLY to Android GeckoView+WebView APKs.
 * - Android WebView-only updates ONLY to Android WebView-only APKs.
 * - Windows JCEF+WebView2 updates ONLY to Windows JCEF+WebView2 builds.
 * - Windows WebView2-only updates ONLY to Windows WebView2-only builds.
 */
object UpdateMatcher {

    data class ReleaseAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long = 0L
    )

    fun compareVersions(a: String, b: String): Int {
        val pa = a.removePrefix("v").trim().split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.removePrefix("v").trim().split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(pa.size, pb.size)
        for (i in 0 until maxLen) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean =
        compareVersions(remoteVersion, currentVersion) > 0

    fun matchWindowsAsset(
        assets: List<ReleaseAsset>,
        variant: SteroidsConfig.AppVariant,
        preferPortableZip: Boolean
    ): ReleaseAsset? {
        val ext = if (preferPortableZip) ".zip" else ".exe"
        return when (variant) {
            SteroidsConfig.AppVariant.WINDOWS_JCEF_WEBVIEW2 -> {
                assets.firstOrNull { a ->
                    val n = a.name.lowercase()
                    n.endsWith(ext) && n.contains("windows") && n.contains("jcef-webview2")
                }
            }
            SteroidsConfig.AppVariant.WINDOWS_WEBVIEW2_ONLY -> {
                assets.firstOrNull { a ->
                    val n = a.name.lowercase()
                    n.endsWith(ext) && n.contains("windows") &&
                        n.contains("webview2") && !n.contains("jcef")
                }
            }
            else -> null
        }
    }

    fun matchAndroidAsset(
        assets: List<ReleaseAsset>,
        variant: SteroidsConfig.AppVariant,
        preferredAbi: String
    ): ReleaseAsset? {
        val apks = assets.filter { it.name.lowercase().endsWith(".apk") }
        return when (variant) {
            SteroidsConfig.AppVariant.ANDROID_WEBVIEW -> {
                apks.firstOrNull { it.name.lowercase().contains("-webview.apk") }
            }
            SteroidsConfig.AppVariant.ANDROID_GECKO -> {
                val abi = preferredAbi.lowercase()
                apks.firstOrNull { it.name.lowercase().contains("-$abi.apk") }
                    ?: apks.firstOrNull {
                        val n = it.name.lowercase()
                        n.endsWith("-github.apk") && !n.contains("webview")
                    }
            }
            else -> null
        }
    }

    fun findSha256ForAsset(sha256SumsText: String, assetFileName: String): String? {
        val target = assetFileName.trim().lowercase()
        for (line in sha256SumsText.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val parts = trimmed.split(Regex("\\s+"))
            if (parts.size >= 2) {
                val hash = parts[0].lowercase()
                val file = parts.last().trimStart('*').substringAfterLast('/').lowercase()
                if (file == target && hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' }) {
                    return hash
                }
            }
        }
        return null
    }
}
