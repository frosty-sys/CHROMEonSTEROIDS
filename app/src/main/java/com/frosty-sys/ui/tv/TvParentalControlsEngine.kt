package com.frostysys.ui.tv

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CoralAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

const val RNA_PARENTS_PACKAGE_NAME = "com.frostysys.rnatv.parents"

data class TvParentalControlsConfig(
    val parentPinHash: String = "",
    val requirePinForNewProfile: Boolean = false,
    val hiddenPackages: Set<String> = emptySet(),
    val lockedPackages: Set<String> = emptySet(),
    val appDailyLimitMinutes: Map<String, Int> = emptyMap(),
    val bedtimeEnabled: Boolean = false,
    val bedtimeStartHour: Int = 21,
    val bedtimeStartMinute: Int = 0,
    val bedtimeEndHour: Int = 7,
    val bedtimeEndMinute: Int = 0,
    val restrictControlPanelForKids: Boolean = true,
    val restrictSettingsForKids: Boolean = true,
    val enforceAppLimitsOnAllProfiles: Boolean = false
)

object TvParentalControlsEngine {
    private const val KEY_PARENTAL_CONFIG_JSON = "parental_controls_config_v1"
    private const val PIN_SALT = "rna_tv_parental_pin_v1_salt"

    // Temporary unlocks (packageName -> expiryElapsedRealtimeMs) granted after entering Parent PIN
    private val temporaryUnlocks = ConcurrentHashMap<String, Long>()
    @Volatile
    private var bedtimeBypassUntilMs: Long = 0L

    private val SETTINGS_PACKAGES = setOf(
        "com.android.tv.settings",
        "com.android.settings",
        "com.google.android.tv.settings"
    )

    fun hashPin(pin: String): String {
        val clean = pin.trim()
        if (clean.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$PIN_SALT:$clean".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return true
        return hashPin(pin).equals(storedHash, ignoreCase = true)
    }

    fun loadConfig(context: Context): TvParentalControlsConfig {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PARENTAL_CONFIG_JSON, null) ?: return TvParentalControlsConfig()
        return runCatching {
            val obj = JSONObject(raw)
            val hidden = mutableSetOf<String>()
            val hiddenArr = obj.optJSONArray("hiddenPackages")
            if (hiddenArr != null) {
                for (i in 0 until hiddenArr.length()) {
                    hiddenArr.optString(i).takeIf { it.isNotBlank() }?.let { hidden.add(it) }
                }
            }
            val locked = mutableSetOf<String>()
            val lockedArr = obj.optJSONArray("lockedPackages")
            if (lockedArr != null) {
                for (i in 0 until lockedArr.length()) {
                    lockedArr.optString(i).takeIf { it.isNotBlank() }?.let { locked.add(it) }
                }
            }
            val limits = mutableMapOf<String, Int>()
            val limitsObj = obj.optJSONObject("appDailyLimitMinutes")
            if (limitsObj != null) {
                val keys = limitsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = limitsObj.optInt(k, 0)
                    if (k.isNotBlank() && v > 0) limits[k] = v
                }
            }
            TvParentalControlsConfig(
                parentPinHash = obj.optString("parentPinHash", ""),
                requirePinForNewProfile = obj.optBoolean("requirePinForNewProfile", false),
                hiddenPackages = hidden,
                lockedPackages = locked,
                appDailyLimitMinutes = limits,
                bedtimeEnabled = obj.optBoolean("bedtimeEnabled", false),
                bedtimeStartHour = obj.optInt("bedtimeStartHour", 21).coerceIn(0, 23),
                bedtimeStartMinute = obj.optInt("bedtimeStartMinute", 0).coerceIn(0, 59),
                bedtimeEndHour = obj.optInt("bedtimeEndHour", 7).coerceIn(0, 23),
                bedtimeEndMinute = obj.optInt("bedtimeEndMinute", 0).coerceIn(0, 59),
                restrictControlPanelForKids = obj.optBoolean("restrictControlPanelForKids", true),
                restrictSettingsForKids = obj.optBoolean("restrictSettingsForKids", true),
                enforceAppLimitsOnAllProfiles = obj.optBoolean("enforceAppLimitsOnAllProfiles", false)
            )
        }.getOrDefault(TvParentalControlsConfig())
    }

    fun saveConfig(context: Context, config: TvParentalControlsConfig) {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val obj = JSONObject().apply {
            put("parentPinHash", config.parentPinHash)
            put("requirePinForNewProfile", config.requirePinForNewProfile)
            put("hiddenPackages", JSONArray(config.hiddenPackages.toList()))
            put("lockedPackages", JSONArray(config.lockedPackages.toList()))
            put("appDailyLimitMinutes", JSONObject().apply {
                config.appDailyLimitMinutes.forEach { (k, v) -> if (v > 0) put(k, v) }
            })
            put("bedtimeEnabled", config.bedtimeEnabled)
            put("bedtimeStartHour", config.bedtimeStartHour)
            put("bedtimeStartMinute", config.bedtimeStartMinute)
            put("bedtimeEndHour", config.bedtimeEndHour)
            put("bedtimeEndMinute", config.bedtimeEndMinute)
            put("restrictControlPanelForKids", config.restrictControlPanelForKids)
            put("restrictSettingsForKids", config.restrictSettingsForKids)
            put("enforceAppLimitsOnAllProfiles", config.enforceAppLimitsOnAllProfiles)
        }
        prefs.edit().putString(KEY_PARENTAL_CONFIG_JSON, obj.toString()).apply()
    }

    fun hasAnyParentProfile(profiles: List<TvUserProfile>): Boolean =
        profiles.any { it.isParentProfile }

    fun getActiveProfile(context: Context): TvUserProfile? {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val profiles = loadTvProfiles(prefs)
        val activeId = getActiveTvProfileId(prefs)
        return profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
    }

    fun isActiveProfileChild(context: Context): Boolean {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val profiles = loadTvProfiles(prefs)
        if (!hasAnyParentProfile(profiles)) return false
        val activeId = getActiveTvProfileId(prefs)
        val active = profiles.firstOrNull { it.id == activeId } ?: return false
        return active.isChildProfile && !active.isParentProfile
    }

    fun grantTemporaryUnlock(packageName: String, durationMs: Long = 30 * 60_000L) {
        temporaryUnlocks[packageName] = android.os.SystemClock.elapsedRealtime() + durationMs
    }

    fun grantBedtimeBypass(durationMs: Long = 30 * 60_000L) {
        bedtimeBypassUntilMs = android.os.SystemClock.elapsedRealtime() + durationMs
    }

    fun clearAllTemporaryUnlocks() {
        temporaryUnlocks.clear()
        bedtimeBypassUntilMs = 0L
    }

    fun isTemporarilyUnlocked(packageName: String): Boolean {
        val until = temporaryUnlocks[packageName] ?: return false
        if (android.os.SystemClock.elapsedRealtime() <= until) return true
        temporaryUnlocks.remove(packageName)
        return false
    }

    fun isInBedtimeWindow(config: TvParentalControlsConfig, now: Calendar = Calendar.getInstance()): Boolean {
        if (!config.bedtimeEnabled) return false
        if (android.os.SystemClock.elapsedRealtime() <= bedtimeBypassUntilMs) return false
        val curMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val startMins = config.bedtimeStartHour * 60 + config.bedtimeStartMinute
        val endMins = config.bedtimeEndHour * 60 + config.bedtimeEndMinute
        return if (startMins == endMins) {
            false
        } else if (startMins < endMins) {
            curMins in startMins until endMins
        } else {
            curMins >= startMins || curMins < endMins
        }
    }

    fun isPackageHiddenForProfile(context: Context, profile: TvUserProfile, pkg: String): Boolean {
        if (pkg == RNA_PARENTS_PACKAGE_NAME) return !profile.isParentProfile
        if (!profile.isChildProfile || profile.isParentProfile) return false
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        if (!hasAnyParentProfile(loadTvProfiles(prefs))) return false
        val config = loadConfig(context)
        if (pkg in config.hiddenPackages) return true
        if (config.restrictSettingsForKids && pkg in SETTINGS_PACKAGES) return true
        return false
    }

    fun isPackagePinLockedForProfile(context: Context, profile: TvUserProfile, pkg: String): Boolean {
        if (isTemporarilyUnlocked(pkg)) return false
        val config = loadConfig(context)
        val isChild = profile.isChildProfile && !profile.isParentProfile
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val hasParent = hasAnyParentProfile(loadTvProfiles(prefs))
        if (isChild && hasParent) {
            if (pkg in config.lockedPackages) return true
            if (config.restrictSettingsForKids && pkg in SETTINGS_PACKAGES) return true
            if (isInBedtimeWindow(config)) return true
        }
        if ((isChild && hasParent) || (config.enforceAppLimitsOnAllProfiles && !profile.isParentProfile)) {
            val limitMins = config.appDailyLimitMinutes[pkg] ?: 0
            if (limitMins > 0 && getAppDailyUsageMinutes(context, pkg) >= limitMins) return true
        }
        return false
    }

    fun getAppDailyUsageMinutes(context: Context, packageName: String): Int {
        return TvScreenTimeEngine.getTodayUsageMinutes(context, packageName)
    }

    fun setAppDailyLimitMinutes(context: Context, packageName: String, limitMinutes: Int) {
        val current = loadConfig(context)
        val updatedLimits = current.appDailyLimitMinutes.toMutableMap()
        if (limitMinutes <= 0) {
            updatedLimits.remove(packageName)
        } else {
            updatedLimits[packageName] = limitMinutes
        }
        saveConfig(
            context,
            current.copy(
                appDailyLimitMinutes = updatedLimits,
                enforceAppLimitsOnAllProfiles = if (limitMinutes > 0) true else current.enforceAppLimitsOnAllProfiles
            )
        )
    }

    /**
     * Called by RnaHomeInterceptorService whenever a foreground package changes or on periodic tick.
     * Returns a short block reason if the foreground app must be blocked for the active Child profile
     * or an app with an active Screen Time daily limit.
     */
    fun evaluateForegroundBlock(context: Context, packageName: String): String? {
        if (packageName.isBlank() || packageName == context.packageName) return null
        if (packageName == "android" || packageName == "com.android.systemui") return null
        val config = loadConfig(context)
        val isChild = isActiveProfileChild(context)
        val activeProfile = getActiveProfile(context)

        if (isChild) {
            if (config.restrictSettingsForKids && packageName in SETTINGS_PACKAGES) {
                if (!isTemporarilyUnlocked(packageName)) {
                    return "Settings restricted for child profile"
                }
            }
            if (packageName in config.hiddenPackages && !isTemporarilyUnlocked(packageName)) {
                return "App hidden by Parental Controls"
            }
            if (packageName in config.lockedPackages && !isTemporarilyUnlocked(packageName)) {
                return "App locked by Parental Controls"
            }
            if (isInBedtimeWindow(config) && !isTemporarilyUnlocked(packageName)) {
                return "Bedtime active (${formatHm(config.bedtimeStartHour, config.bedtimeStartMinute)} – ${formatHm(config.bedtimeEndHour, config.bedtimeEndMinute)})"
            }
        }

        val shouldEnforceLimit = isChild || (config.enforceAppLimitsOnAllProfiles && activeProfile?.isParentProfile != true)
        val limitMins = config.appDailyLimitMinutes[packageName] ?: 0
        if (shouldEnforceLimit && limitMins > 0 && !isTemporarilyUnlocked(packageName)) {
            val used = getAppDailyUsageMinutes(context, packageName)
            if (used >= limitMins) {
                return "Daily limit reached (${limitMins}m)"
            }
        }
        return null
    }

    fun formatHm(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
}

/**
 * D-Pad friendly 4-digit PIN entry modal used for Profile Lock, Parent PIN setup, and Locked Apps.
 */
@Composable
fun TvPinPadDialog(
    title: String,
    isSettingNewPin: Boolean = false,
    expectedPinHash: String = "",
    onPinVerified: (enteredPin: String) -> Unit,
    onDismiss: () -> Unit
) {
    var entered by remember { mutableStateOf("") }
    var firstEntry by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val firstKeyFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { firstKeyFocus.requestFocus() }
    }

    fun handleDigit(digit: String) {
        if (entered.length >= 4) return
        errorMsg = null
        val next = entered + digit
        entered = next
        if (next.length == 4) {
            if (isSettingNewPin) {
                val prev = firstEntry
                if (prev == null) {
                    firstEntry = next
                    entered = ""
                } else if (prev == next) {
                    onPinVerified(next)
                } else {
                    errorMsg = "PINs did not match"
                    firstEntry = null
                    entered = ""
                }
            } else {
                if (TvParentalControlsEngine.verifyPin(next, expectedPinHash)) {
                    onPinVerified(next)
                } else {
                    errorMsg = "Incorrect PIN"
                    entered = ""
                }
            }
        }
    }

    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xD9070A12))
                .testTag("tv_pin_pad_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14192B)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
                modifier = Modifier.width(360.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "PIN",
                            tint = CyanPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isSettingNewPin && firstEntry != null) "Confirm PIN" else title,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // 4 PIN dots
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        repeat(4) { idx ->
                            val filled = idx < entered.length
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) CyanPrimary else Color(0xFF28304A))
                            )
                        }
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg!!,
                            color = CoralAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("C", "0", "⌫")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEachIndexed { rIdx, rowKeys ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rowKeys.forEachIndexed { cIdx, key ->
                                    var focused by remember { mutableStateOf(false) }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (focused) Color.White else Color(0xFF202740),
                                        border = BorderStroke(
                                            width = if (focused) 2.5.dp else 1.dp,
                                            color = if (focused) CyanPrimary else Color(0x2EFFFFFF)
                                        ),
                                        modifier = Modifier
                                            .size(width = 86.dp, height = 50.dp)
                                            .then(
                                                if (rIdx == 0 && cIdx == 0) Modifier.focusRequester(firstKeyFocus)
                                                else Modifier
                                            )
                                            .onFocusChanged { focused = it.isFocused }
                                            .clickable {
                                                when (key) {
                                                    "C" -> {
                                                        entered = ""
                                                        errorMsg = null
                                                    }
                                                    "⌫" -> {
                                                        if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                                    }
                                                    else -> handleDigit(key)
                                                }
                                            }
                                            .focusable()
                                            .testTag("pin_key_$key")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (key == "⌫") {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                    contentDescription = "Backspace",
                                                    tint = if (focused) Color(0xFF0E121D) else Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = key,
                                                    color = if (focused) Color(0xFF0E121D) else Color.White,
                                                    fontSize = 20.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    TvDpadDialogButton(
                        text = "Cancel",
                        icon = Icons.Default.Close,
                        containerColor = Color(0xFF252B3F),
                        contentColor = Color.White,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "pin_cancel_btn"
                    )
                }
            }
        }
    }
}

/**
 * Dialog shown when enabling "Set as Parental Account" (or from the Parents app)
 * to assign which other profiles are Child profiles.
 */
@Composable
fun TvAssignChildProfilesDialog(
    profiles: List<TvUserProfile>,
    parentProfileId: String,
    onSaveChildAssignments: (childProfileIds: Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val otherProfiles = remember(profiles, parentProfileId) {
        profiles.filter { it.id != parentProfileId && !it.isParentProfile }
    }
    var selectedIds by remember(otherProfiles) {
        mutableStateOf(otherProfiles.filter { it.isChildProfile }.map { it.id }.toSet())
    }
    val saveFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { saveFocus.requestFocus() }
    }

    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xD9070A12))
                .testTag("tv_assign_child_profiles_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14192B)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth(0.56f)
                    .fillMaxHeight(0.68f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FamilyRestroom,
                            contentDescription = "Assign Child Profiles",
                            tint = CyanPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Assign Child Profiles",
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    if (otherProfiles.isEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Text(
                                text = "No other profiles yet",
                                color = Color(0xFF9EA6C4),
                                fontSize = 15.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(otherProfiles, key = { it.id }) { prof ->
                                val isChild = prof.id in selectedIds
                                var focused by remember { mutableStateOf(false) }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (focused) Color(0xFF28324F) else Color(0xFF1B2238),
                                    border = BorderStroke(
                                        width = if (focused) 2.5.dp else 1.dp,
                                        color = if (focused) CyanPrimary else Color(0x28FFFFFF)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focused = it.isFocused }
                                        .clickable {
                                            selectedIds = if (isChild) selectedIds - prof.id else selectedIds + prof.id
                                        }
                                        .focusable()
                                        .testTag("assign_child_row_${prof.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        TvProfileAvatarImage(
                                            avatarUri = prof.avatarUri,
                                            contentDescription = prof.name,
                                            modifier = Modifier.size(42.dp)
                                        )
                                        Text(
                                            text = prof.name,
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (isChild) "Child" else "Standard",
                                            color = if (isChild) AmberAccent else Color(0xFF9EA6C4),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Checkbox(
                                            checked = isChild,
                                            onCheckedChange = null,
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = CyanPrimary,
                                                checkmarkColor = Color(0xFF0E121D),
                                                uncheckedColor = Color(0xFF6B7494)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TvDpadDialogButton(
                            text = "Cancel",
                            icon = Icons.Default.Close,
                            containerColor = Color(0xFF252B3F),
                            contentColor = Color.White,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )
                        TvDpadDialogButton(
                            text = "Save",
                            icon = Icons.Default.Check,
                            containerColor = CyanPrimary,
                            contentColor = Color(0xFF0E121D),
                            onClick = { onSaveChildAssignments(selectedIds) },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(saveFocus),
                            testTag = "assign_child_save_btn"
                        )
                    }
                }
            }
        }
    }
}

private data class ParentalAppEntry(
    val packageName: String,
    val label: String
)

/**
 * Full-screen Parents App available inside any profile marked as a Parent Profile.
 */
@Composable
fun TvParentsAppDialog(
    profiles: List<TvUserProfile>,
    activeProfile: TvUserProfile,
    onUpdateProfiles: (List<TvUserProfile>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(TvParentalControlsEngine.loadConfig(context)) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Profiles, 1: Apps & Limits, 2: Bedtime & Access
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showAssignChildrenDialog by remember { mutableStateOf(false) }
    val firstTabFocus = remember { FocusRequester() }

    val installedApps = remember(context) {
        val pm = context.packageManager
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN, null).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        val leanback = android.content.Intent(android.content.Intent.ACTION_MAIN, null).apply {
            addCategory(android.content.Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val map = linkedMapOf<String, String>()
        (pm.queryIntentActivities(leanback, 0) + pm.queryIntentActivities(intent, 0)).forEach { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@forEach
            if (pkg == context.packageName) return@forEach
            if (!map.containsKey(pkg)) {
                map[pkg] = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            }
        }
        map.entries.map { ParentalAppEntry(it.key, it.value) }.sortedBy { it.label.lowercase(Locale.US) }
    }

    fun persistConfig(updated: TvParentalControlsConfig) {
        config = updated
        TvParentalControlsEngine.saveConfig(context, updated)
    }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { firstTabFocus.requestFocus() }
    }

    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF151C32), Color(0xFF070A12))))
                .testTag("tv_parents_app_dialog")
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF5121728)),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .fillMaxHeight(0.88f)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left sidebar
                    Surface(
                        color = Color(0xFF181F34),
                        modifier = Modifier
                            .width(240.dp)
                            .fillMaxHeight()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CyanPrimary.copy(alpha = 0.18f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Shield,
                                            contentDescription = "Parents",
                                            tint = CyanPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Parents",
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            HorizontalDivider(color = Color(0x26FFFFFF))

                            ParentsSidebarBtn(
                                title = "Profiles & PIN",
                                icon = Icons.Default.FamilyRestroom,
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                modifier = Modifier.focusRequester(firstTabFocus),
                                testTag = "parents_tab_profiles"
                            )
                            ParentsSidebarBtn(
                                title = "Apps & Limits",
                                icon = Icons.Default.Apps,
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                testTag = "parents_tab_apps"
                            )
                            ParentsSidebarBtn(
                                title = "Bedtime & Access",
                                icon = Icons.Default.Bedtime,
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                testTag = "parents_tab_bedtime"
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            TvDpadDialogButton(
                                text = "Close",
                                icon = Icons.Default.Close,
                                containerColor = Color(0xFF252B3F),
                                contentColor = Color.White,
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "parents_close_btn"
                            )
                        }
                    }

                    // Right content
                    Column(
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(24.dp)
                    ) {
                        when (selectedTab) {
                            0 -> {
                                Text(
                                    text = "Profiles & PIN",
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )

                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    item {
                                        ParentsToggleRow(
                                            title = "Lock Parent Profile",
                                            icon = Icons.Default.Lock,
                                            checked = activeProfile.isLocked,
                                            onCheckedChange = { locked ->
                                                val updatedList = profiles.map { p ->
                                                    if (p.id == activeProfile.id) {
                                                        p.copy(
                                                            isLocked = locked,
                                                            lockPinHash = if (locked) config.parentPinHash else p.lockPinHash
                                                        )
                                                    } else p
                                                }
                                                onUpdateProfiles(updatedList)
                                            },
                                            testTag = "parents_lock_account_toggle"
                                        )
                                    }
                                    item {
                                        ParentsToggleRow(
                                            title = "Require PIN for New Profiles",
                                            icon = Icons.Default.Person,
                                            checked = config.requirePinForNewProfile,
                                            onCheckedChange = { req ->
                                                if (req && config.parentPinHash.isBlank()) {
                                                    showSetPinDialog = true
                                                }
                                                persistConfig(config.copy(requirePinForNewProfile = req))
                                            },
                                            testTag = "parents_pin_new_profile_toggle"
                                        )
                                    }
                                    item {
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            TvDpadDialogButton(
                                                text = if (config.parentPinHash.isBlank()) "Set Parent PIN" else "Change Parent PIN",
                                                icon = Icons.Default.Security,
                                                containerColor = CyanPrimary,
                                                contentColor = Color(0xFF0E121D),
                                                onClick = { showSetPinDialog = true },
                                                modifier = Modifier.weight(1f),
                                                testTag = "parents_set_pin_btn"
                                            )
                                            TvDpadDialogButton(
                                                text = "Assign Child Profiles",
                                                icon = Icons.Default.FamilyRestroom,
                                                containerColor = Color(0xFF252D46),
                                                contentColor = Color.White,
                                                onClick = { showAssignChildrenDialog = true },
                                                modifier = Modifier.weight(1f),
                                                testTag = "parents_assign_children_btn"
                                            )
                                        }
                                    }
                                    item {
                                        val childCount = profiles.count { it.isChildProfile && !it.isParentProfile }
                                        Text(
                                            text = "Child Profiles: $childCount",
                                            color = Color(0xFF9FA8C7),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(top = 6.dp)
                                        )
                                    }
                                }
                            }

                            1 -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Apps & Daily Limits",
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (!KeyRemapperBridge.hasUsageStatsPermission(context)) {
                                        TvDpadDialogButton(
                                            text = "Grant Usage Access",
                                            icon = Icons.Default.AccessTime,
                                            containerColor = AmberAccent,
                                            contentColor = Color(0xFF14110A),
                                            onClick = { KeyRemapperBridge.requestUsageStatsPermission(context) },
                                            testTag = "parents_grant_usage_btn"
                                        )
                                    }
                                }

                                val limitPresets = remember { listOf(0, 15, 30, 45, 60, 90, 120, 180) }

                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    items(installedApps, key = { it.packageName }) { app ->
                                        val isHidden = app.packageName in config.hiddenPackages
                                        val isLocked = app.packageName in config.lockedPackages
                                        val limitMin = config.appDailyLimitMinutes[app.packageName] ?: 0
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = Color(0xFF1A2136),
                                            border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = app.label,
                                                    color = Color.White,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )

                                                ParentsMiniPill(
                                                    label = if (isHidden) "Hidden" else "Visible",
                                                    active = isHidden,
                                                    activeColor = CoralAccent,
                                                    onClick = {
                                                        val next = if (isHidden) config.hiddenPackages - app.packageName else config.hiddenPackages + app.packageName
                                                        persistConfig(config.copy(hiddenPackages = next))
                                                    }
                                                )

                                                ParentsMiniPill(
                                                    label = if (isLocked) "PIN Lock" else "Unlocked",
                                                    active = isLocked,
                                                    activeColor = VioletSecondary,
                                                    onClick = {
                                                        val next = if (isLocked) config.lockedPackages - app.packageName else config.lockedPackages + app.packageName
                                                        persistConfig(config.copy(lockedPackages = next))
                                                    }
                                                )

                                                ParentsMiniPill(
                                                    label = if (limitMin <= 0) "No Limit" else "${limitMin}m/day",
                                                    active = limitMin > 0,
                                                    activeColor = AmberAccent,
                                                    onClick = {
                                                        val curIdx = limitPresets.indexOf(limitMin).coerceAtLeast(0)
                                                        val nextMin = limitPresets[(curIdx + 1) % limitPresets.size]
                                                        val nextMap = config.appDailyLimitMinutes.toMutableMap()
                                                        if (nextMin <= 0) nextMap.remove(app.packageName) else nextMap[app.packageName] = nextMin
                                                        persistConfig(config.copy(appDailyLimitMinutes = nextMap))
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                Text(
                                    text = "Bedtime & Restrictions",
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )

                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    item {
                                        ParentsToggleRow(
                                            title = "Bedtime Schedule",
                                            icon = Icons.Default.Bedtime,
                                            checked = config.bedtimeEnabled,
                                            onCheckedChange = { persistConfig(config.copy(bedtimeEnabled = it)) },
                                            testTag = "parents_bedtime_toggle"
                                        )
                                    }
                                    if (config.bedtimeEnabled) {
                                        item {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                ParentsTimeAdjustCard(
                                                    label = "Start",
                                                    hour = config.bedtimeStartHour,
                                                    minute = config.bedtimeStartMinute,
                                                    onChange = { h, m ->
                                                        persistConfig(config.copy(bedtimeStartHour = h, bedtimeStartMinute = m))
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                ParentsTimeAdjustCard(
                                                    label = "End",
                                                    hour = config.bedtimeEndHour,
                                                    minute = config.bedtimeEndMinute,
                                                    onChange = { h, m ->
                                                        persistConfig(config.copy(bedtimeEndHour = h, bedtimeEndMinute = m))
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                    item {
                                        ParentsToggleRow(
                                            title = "Restrict Control Panel for Kids",
                                            icon = Icons.Default.VisibilityOff,
                                            checked = config.restrictControlPanelForKids,
                                            onCheckedChange = { persistConfig(config.copy(restrictControlPanelForKids = it)) },
                                            testTag = "parents_restrict_cp_toggle"
                                        )
                                    }
                                    item {
                                        ParentsToggleRow(
                                            title = "Restrict Android Settings for Kids",
                                            icon = Icons.Default.Security,
                                            checked = config.restrictSettingsForKids,
                                            onCheckedChange = { persistConfig(config.copy(restrictSettingsForKids = it)) },
                                            testTag = "parents_restrict_settings_toggle"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showSetPinDialog) {
                TvPinPadDialog(
                    title = "Set 4-Digit Parent PIN",
                    isSettingNewPin = true,
                    onPinVerified = { newPin ->
                        val hashed = TvParentalControlsEngine.hashPin(newPin)
                        persistConfig(config.copy(parentPinHash = hashed))
                        val updatedProfiles = profiles.map { p ->
                            if (p.id == activeProfile.id && p.isLocked) p.copy(lockPinHash = hashed) else p
                        }
                        onUpdateProfiles(updatedProfiles)
                        showSetPinDialog = false
                        Toast.makeText(context, "Parent PIN saved", Toast.LENGTH_SHORT).show()
                    },
                    onDismiss = { showSetPinDialog = false }
                )
            }

            if (showAssignChildrenDialog) {
                TvAssignChildProfilesDialog(
                    profiles = profiles,
                    parentProfileId = activeProfile.id,
                    onSaveChildAssignments = { childIds ->
                        val updatedProfiles = profiles.map { p ->
                            if (p.id == activeProfile.id || p.isParentProfile) p
                            else p.copy(isChildProfile = p.id in childIds)
                        }
                        onUpdateProfiles(updatedProfiles)
                        showAssignChildrenDialog = false
                    },
                    onDismiss = { showAssignChildrenDialog = false }
                )
            }
        }
    }
}

@Composable
private fun ParentsSidebarBtn(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            focused -> Color.White
            selected -> CyanPrimary.copy(alpha = 0.20f)
            else -> Color.Transparent
        },
        border = BorderStroke(
            width = if (focused) 2.dp else if (selected) 1.dp else 0.dp,
            color = when {
                focused -> CyanPrimary
                selected -> CyanPrimary.copy(alpha = 0.6f)
                else -> Color.Transparent
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = when {
                    focused -> Color(0xFF0E121D)
                    selected -> CyanPrimary
                    else -> Color(0xFFAEB5CE)
                },
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                color = when {
                    focused -> Color(0xFF0E121D)
                    selected -> Color.White
                    else -> Color(0xFFC5CBE0)
                },
                fontSize = 14.sp,
                fontWeight = if (selected || focused) FontWeight.ExtraBold else FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ParentsToggleRow(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String = ""
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (focused) Color(0xFF26304B) else Color(0xFF1A2136),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) CyanPrimary else Color(0x24FFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable { onCheckedChange(!checked) }
            .focusable()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (checked) CyanPrimary else Color(0xFF9EA6C4),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF0E121D),
                    checkedTrackColor = CyanPrimary
                )
            )
        }
    }
}

@Composable
private fun ParentsMiniPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            focused -> Color.White
            active -> activeColor.copy(alpha = 0.24f)
            else -> Color(0xFF242C45)
        },
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) CyanPrimary else if (active) activeColor else Color(0x28FFFFFF)
        ),
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .focusable()
    ) {
        Text(
            text = label,
            color = when {
                focused -> Color(0xFF0E121D)
                active -> activeColor
                else -> Color(0xFFB5BCD6)
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ParentsTimeAdjustCard(
    label: String,
    hour: Int,
    minute: Int,
    onChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1A2136),
        border = BorderStroke(1.dp, Color(0x24FFFFFF)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column {
                Text(label, color = Color(0xFF9EA6C4), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = TvParentalControlsEngine.formatHm(hour, minute),
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ParentsMiniPill(
                    label = "-30m",
                    active = false,
                    activeColor = CyanPrimary,
                    onClick = {
                        val total = ((hour * 60 + minute) - 30 + 1440) % 1440
                        onChange(total / 60, total % 60)
                    }
                )
                ParentsMiniPill(
                    label = "+30m",
                    active = false,
                    activeColor = CyanPrimary,
                    onClick = {
                        val total = ((hour * 60 + minute) + 30) % 1440
                        onChange(total / 60, total % 60)
                    }
                )
            }
        }
    }
}
