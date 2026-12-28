package com.frostysys.shared

/**
 * Shared release & platform identity constants used across Android and Windows Desktop (KMP).
 */
object SteroidsConfig {
    const val APP_NAME = "Chrome on Steroids"
    const val VERSION_NAME = "0.18"
    const val VERSION_CODE = 22
    const val REPO_SLUG = "frosty-sys/CHROMEonSTEROIDS"
    const val GITHUB_RELEASES_API = "https://api.github.com/repos/$REPO_SLUG/releases/latest"
    const val GITHUB_RELEASES_PAGE = "https://github.com/$REPO_SLUG/releases"
    const val UPDATE_FEED_URL = "https://frosty-sys.github.io/CHROMEonSTEROIDS/update.json"
    const val HELP_DOCS_URL = "https://frosty-sys.github.io/CHROMEonSTEROIDS/help/index.html"
    const val WEBVIEW2_EVERGREEN_BOOTSTRAPPER_URL =
        "https://go.microsoft.com/fwlink/p/?LinkId=2124703"

    const val WINDOWS_USER_DATA_DIR_NAME = "ChromeOnSteroids"
    const val WINDOWS_START_MENU_FOLDER = "Chrome on Steroids Apps"

    enum class AppVariant(val id: String, val displayName: String) {
        ANDROID_GECKO("android-gecko", "Android (GeckoView + WebView)"),
        ANDROID_WEBVIEW("android-webview", "Android (WebView-only)"),
        WINDOWS_JCEF_WEBVIEW2("windows-jcef-webview2", "Windows (JCEF + WebView2)"),
        WINDOWS_WEBVIEW2_ONLY("windows-webview2-only", "Windows (WebView2-only)")
    }

    fun releaseAssetBase(version: String = VERSION_NAME): String =
        "ChromeOnSteroids-v${version.removePrefix("v")}"

    fun androidApkName(abi: String, version: String = VERSION_NAME): String {
        val base = releaseAssetBase(version)
        return when (abi.lowercase()) {
            "arm64-v8a" -> "$base-github-arm64-v8a.apk"
            "armeabi-v7a" -> "$base-github-armeabi-v7a.apk"
            "x86_64" -> "$base-github-x86_64.apk"
            "webview" -> "$base-github-webview.apk"
            else -> "$base-github.apk"
        }
    }

    fun windowsInstallerName(variant: AppVariant, version: String = VERSION_NAME): String {
        val base = releaseAssetBase(version)
        return when (variant) {
            AppVariant.WINDOWS_JCEF_WEBVIEW2 -> "$base-windows-jcef-webview2-setup.exe"
            AppVariant.WINDOWS_WEBVIEW2_ONLY -> "$base-windows-webview2-setup.exe"
            else -> "$base-windows-jcef-webview2-setup.exe"
        }
    }

    fun windowsPortableZipName(variant: AppVariant, version: String = VERSION_NAME): String {
        val base = releaseAssetBase(version)
        return when (variant) {
            AppVariant.WINDOWS_JCEF_WEBVIEW2 -> "$base-windows-jcef-webview2-portable.zip"
            AppVariant.WINDOWS_WEBVIEW2_ONLY -> "$base-windows-webview2-portable.zip"
            else -> "$base-windows-jcef-webview2-portable.zip"
        }
    }
}
