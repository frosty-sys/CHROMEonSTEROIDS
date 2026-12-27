package com.frostysys.chrome.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.frostysys.R

data class SitePermissionEntry(
    val key: String,
    val title: String,
    val iconRes: Int,
    val descriptionAllowed: String = "Allowed",
    val descriptionAsk: String = "Ask first",
    val descriptionBlocked: String = "Blocked",
    val isContentSetting: Boolean = false,
    val supportsAsk: Boolean = true,
    val defaultMode: String = SitePermissionCatalog.MODE_ASK,
    val androidPermissions: List<String> = emptyList(),
    val primaryInSiteInfo: Boolean = false,
    val isToggleOnly: Boolean = false,
    val defaultToggleOn: Boolean = true,
    val subtitle: String? = null
)

object SitePermissionCatalog {
    const val MODE_ALLOW = "allow"
    const val MODE_ASK = "ask"
    const val MODE_BLOCK = "block"

    val PERMISSIONS: List<SitePermissionEntry> = listOf(
        SitePermissionEntry(
            key = "location",
            title = "Location",
            iconRes = R.drawable.ic_globe,
            descriptionAllowed = "Sites can ask for or use your location",
            descriptionAsk = "Ask before allowing sites to know your location",
            descriptionBlocked = "Blocked from knowing your location",
            defaultMode = MODE_ASK,
            androidPermissions = listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            primaryInSiteInfo = true
        ),
        SitePermissionEntry(
            key = "camera",
            title = "Camera",
            iconRes = R.drawable.ic_image,
            descriptionAllowed = "Sites can use your camera",
            descriptionAsk = "Ask before allowing sites to use your camera",
            descriptionBlocked = "Blocked from using your camera",
            defaultMode = MODE_ASK,
            androidPermissions = listOf(Manifest.permission.CAMERA),
            primaryInSiteInfo = true
        ),
        SitePermissionEntry(
            key = "microphone",
            title = "Microphone",
            iconRes = R.drawable.ic_mic,
            descriptionAllowed = "Sites can use your microphone",
            descriptionAsk = "Ask before allowing sites to use your microphone",
            descriptionBlocked = "Blocked from using your microphone",
            defaultMode = MODE_ASK,
            androidPermissions = listOf(Manifest.permission.RECORD_AUDIO),
            primaryInSiteInfo = true
        ),
        SitePermissionEntry(
            key = "notifications",
            title = "Notifications",
            iconRes = R.drawable.ic_info,
            descriptionAllowed = "Sites can send notifications",
            descriptionAsk = "Ask before allowing sites to send notifications",
            descriptionBlocked = "Blocked from sending notifications",
            defaultMode = MODE_ASK,
            androidPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                listOf(Manifest.permission.POST_NOTIFICATIONS)
            } else emptyList()
        ),
        SitePermissionEntry(
            key = "motion_sensors",
            title = "Motion sensors",
            iconRes = R.drawable.ic_refresh,
            descriptionAllowed = "Allow sites to use motion sensors",
            descriptionAsk = "Ask before allowing motion sensors",
            descriptionBlocked = "Do not allow sites to use motion sensors",
            supportsAsk = false,
            defaultMode = MODE_ALLOW
        ),
        SitePermissionEntry(
            key = "nfc",
            title = "NFC devices",
            iconRes = R.drawable.ic_dns,
            descriptionAllowed = "Allow sites to communicate with NFC tags",
            descriptionAsk = "Ask when a site wants to use NFC",
            descriptionBlocked = "Do not allow sites to use NFC",
            defaultMode = MODE_ASK
        ),
        SitePermissionEntry(
            key = "usb",
            title = "USB devices",
            iconRes = R.drawable.ic_code,
            descriptionAllowed = "Allow sites to request access to USB devices",
            descriptionAsk = "Ask when a site wants to connect to a USB device",
            descriptionBlocked = "Do not allow sites to connect to USB devices",
            defaultMode = MODE_ASK
        ),
        SitePermissionEntry(
            key = "serial",
            title = "Serial ports",
            iconRes = R.drawable.ic_code,
            descriptionAllowed = "Allow sites to request access to serial ports",
            descriptionAsk = "Ask when a site wants to connect to a serial port",
            descriptionBlocked = "Do not allow sites to connect to serial ports",
            defaultMode = MODE_ASK
        ),
        SitePermissionEntry(
            key = "clipboard",
            title = "Clipboard",
            iconRes = R.drawable.ic_copy,
            descriptionAllowed = "Allow sites to read text and images from clipboard",
            descriptionAsk = "Ask when a site wants to read the clipboard",
            descriptionBlocked = "Do not allow sites to read the clipboard",
            defaultMode = MODE_ASK
        ),
        SitePermissionEntry(
            key = "background_sync",
            title = "Background sync",
            iconRes = R.drawable.ic_refresh,
            descriptionAllowed = "Allow recently closed sites to finish sending data",
            descriptionAsk = "Ask first",
            descriptionBlocked = "Do not allow recently closed sites to sync",
            supportsAsk = false,
            defaultMode = MODE_ALLOW,
            isToggleOnly = true,
            defaultToggleOn = true
        ),
        SitePermissionEntry(
            key = "automatic_downloads",
            title = "Automatic downloads",
            iconRes = R.drawable.ic_download,
            descriptionAllowed = "Allow sites to download multiple files automatically",
            descriptionAsk = "Ask when a site tries to download multiple files",
            descriptionBlocked = "Do not allow automatic downloads",
            defaultMode = MODE_ASK,
            isToggleOnly = true,
            defaultToggleOn = true
        ),
        SitePermissionEntry(
            key = "vr",
            title = "Virtual reality",
            iconRes = R.drawable.ic_fullscreen,
            descriptionAllowed = "Allow sites to use virtual reality devices and data",
            descriptionAsk = "Ask when a site wants to use VR",
            descriptionBlocked = "Do not allow sites to use VR",
            defaultMode = MODE_ASK,
            androidPermissions = listOf(Manifest.permission.CAMERA)
        ),
        SitePermissionEntry(
            key = "ar",
            title = "Augmented reality",
            iconRes = R.drawable.ic_lens,
            descriptionAllowed = "Allow sites to create a 3D map of your surroundings",
            descriptionAsk = "Ask when a site wants to use AR",
            descriptionBlocked = "Do not allow sites to use AR",
            defaultMode = MODE_ASK,
            androidPermissions = listOf(Manifest.permission.CAMERA)
        ),
        SitePermissionEntry(
            key = "midi",
            title = "MIDI devices",
            iconRes = R.drawable.ic_volume_up,
            descriptionAllowed = "Allow sites to use MIDI devices",
            descriptionAsk = "Ask when a site wants to control MIDI devices",
            descriptionBlocked = "Do not allow sites to use MIDI devices",
            defaultMode = MODE_ASK
        ),
        SitePermissionEntry(
            key = "media_autoplay",
            title = "Autoplay",
            iconRes = R.drawable.ic_play_arrow,
            descriptionAllowed = "Sites can automatically play audio and video",
            descriptionAsk = "Ask before autoplaying media",
            descriptionBlocked = "Block automatic media playback",
            defaultMode = MODE_ALLOW
        ),
        SitePermissionEntry(
            key = "local_network",
            title = "Local network access",
            iconRes = R.drawable.ic_dns,
            descriptionAllowed = "Allow sites to connect to devices on your local network",
            descriptionAsk = "Ask when a site wants to access your local network",
            descriptionBlocked = "Block sites from accessing your local network",
            defaultMode = MODE_ASK
        ),
        SitePermissionEntry(
            key = "window_management",
            title = "Window management",
            iconRes = R.drawable.ic_new_window,
            descriptionAllowed = "Allow sites to manage windows across displays",
            descriptionAsk = "Ask when a site wants to manage windows",
            descriptionBlocked = "Block window management",
            defaultMode = MODE_ASK
        )
    )

    val SECONDARY_PERMISSIONS: List<SitePermissionEntry> =
        PERMISSIONS.filterNot { it.primaryInSiteInfo }

    val CONTENT_SETTINGS: List<SitePermissionEntry> = listOf(
        SitePermissionEntry(
            key = "cookies",
            title = "Third-party cookies",
            iconRes = R.drawable.ic_lock,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = false,
            subtitle = "Allow third-party cookies across sites"
        ),
        SitePermissionEntry(
            key = "javascript",
            title = "JavaScript",
            iconRes = R.drawable.ic_code,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Sites can use JavaScript"
        ),
        SitePermissionEntry(
            key = "popups",
            title = "Pop-ups and redirects",
            iconRes = R.drawable.ic_new_window,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = false,
            subtitle = "Block sites from showing pop-ups and redirects"
        ),
        SitePermissionEntry(
            key = "intrusive_ads",
            title = "Intrusive ads",
            iconRes = R.drawable.ic_block,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = false,
            subtitle = "Block ads on sites that show intrusive ads"
        ),
        SitePermissionEntry(
            key = "sound",
            title = "Sound",
            iconRes = R.drawable.ic_volume_up,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Allow sites to play sound"
        ),
        SitePermissionEntry(
            key = "protected_content",
            title = "Protected content",
            iconRes = R.drawable.ic_lock,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Allow sites to play DRM-protected media"
        ),
        SitePermissionEntry(
            key = "desktop_site",
            title = "Desktop site",
            iconRes = R.drawable.ic_desktop,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = false,
            subtitle = "Request desktop version of websites"
        ),
        SitePermissionEntry(
            key = "images",
            title = "Images",
            iconRes = R.drawable.ic_image,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Show images on websites"
        ),
        SitePermissionEntry(
            key = "third_party_signin",
            title = "Third-party sign-in",
            iconRes = R.drawable.ic_person,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Allow sign-in prompts from identity services"
        ),
        SitePermissionEntry(
            key = "auto_verify",
            title = "Auto-verify",
            iconRes = R.drawable.ic_check_circle,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Allow sites to verify you are human automatically"
        ),
        SitePermissionEntry(
            key = "on_device_site_data",
            title = "On-device site data",
            iconRes = R.drawable.ic_folder,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Allow sites to save data on your device"
        ),
        SitePermissionEntry(
            key = "js_optimizer",
            title = "JavaScript optimizer",
            iconRes = R.drawable.ic_tune,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Speed up sites with JIT optimization"
        ),
        SitePermissionEntry(
            key = "auto_download_default",
            title = "Automatic downloads",
            iconRes = R.drawable.ic_download,
            isContentSetting = true,
            isToggleOnly = true,
            defaultToggleOn = true,
            subtitle = "Allow sites to download multiple files"
        )
    )

    private val byKeyMap: Map<String, SitePermissionEntry> =
        (PERMISSIONS + CONTENT_SETTINGS).associateBy { it.key }

    fun byKey(key: String): SitePermissionEntry? = byKeyMap[key]

    fun modeLabel(mode: String): String = when (mode.lowercase()) {
        MODE_ALLOW -> "Allowed"
        MODE_BLOCK -> "Blocked"
        else -> "Ask first"
    }

    fun androidPermissionsFor(key: String): List<String> =
        byKeyMap[key]?.androidPermissions ?: emptyList()

    fun hasMissingAndroidPermissions(context: Context, key: String): Boolean {
        val perms = androidPermissionsFor(key)
        if (perms.isEmpty()) return false
        return perms.any { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
    }

    fun missingAndroidPermissions(context: Context, key: String): List<String> =
        androidPermissionsFor(key).filter { perm ->
            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
        }
}
