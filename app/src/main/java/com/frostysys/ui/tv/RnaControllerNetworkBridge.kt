package com.frostysys.ui.tv

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.webkit.WebView
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.util.RnaKeystoreCrypto
import com.frostysys.util.RnaNetworkPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.PrintWriter
import java.lang.ref.WeakReference
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class PendingPairingApproval(
    val id: String,
    val deviceName: String,
    val ipAddress: String,
    val targetSlot: Int,
    val requestedAtMs: Long = System.currentTimeMillis()
)

enum class RnaPhoneControllerMode(val id: String, val label: String) {
    REMOTE("REMOTE", "TV Remote"),
    XBOX_GAMEPAD("XBOX_GAMEPAD", "Xbox Controller");

    companion object {
        fun fromId(id: String?): RnaPhoneControllerMode {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: REMOTE
        }
    }
}

data class ConnectedPhoneController(
    val deviceId: String,
    val deviceName: String,
    val ipAddress: String,
    val slot: Int, // 1 = Xbox Controller 1 (Player 1), 2 = Xbox Controller 2 (Player 2)
    val mode: RnaPhoneControllerMode,
    val connectedAt: Long = System.currentTimeMillis(),
    val lastActiveAt: Long = System.currentTimeMillis(),
    val lastInputSummary: String = "Connected"
) {
    val controllerName: String get() = deviceName
    val slotIndex: Int get() = slot
    val virtualDeviceId: Int
        get() = if (slot == 1) RnaControllerNetworkBridge.SPOOFED_XBOX_DEVICE_ID_SLOT_1
        else RnaControllerNetworkBridge.SPOOFED_XBOX_DEVICE_ID_SLOT_2
}

data class TvExportedAppInfo(
    val packageName: String,
    val title: String,
    val iconBase64: String,
    val isRnaWebApp: Boolean = false
)

typealias ExportedTvAppInfo = TvExportedAppInfo

data class TvAdbBridgeStatus(
    val reachable: Boolean = false,
    val bridgeAllowed: Boolean = false,
    val tvAdbConnected: Boolean = false,
    val tvAdbHost: String = "",
    val tvAdbPort: Int = 5555,
    val tvModel: String = "",
    val tvAndroidVersion: String = "",
    val message: String = ""
)

data class BridgeTvAppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val isSystem: Boolean,
    val isEnabled: Boolean
)

/**
 * Full Xbox Wireless Controller state for a single controller slot (Slot 1 or Slot 2).
 * Maps every physical Xbox button & analog axis to Android's official InputDevice constants:
 * - A Button: KEYCODE_BUTTON_A (bit 0)
 * - B Button: KEYCODE_BUTTON_B (bit 1)
 * - X Button: KEYCODE_BUTTON_X (bit 2)
 * - Y Button: KEYCODE_BUTTON_Y (bit 3)
 * - LB (Left Bumper): KEYCODE_BUTTON_L1 (bit 4)
 * - RB (Right Bumper): KEYCODE_BUTTON_R1 (bit 5)
 * - Left Stick Click: KEYCODE_BUTTON_THUMBL (bit 6)
 * - Right Stick Click: KEYCODE_BUTTON_THUMBR (bit 7)
 * - Start Button: KEYCODE_BUTTON_START (bit 8)
 * - Back/View Button: KEYCODE_BUTTON_SELECT (bit 9)
 * - Xbox Guide (RNA) Button: KEYCODE_BUTTON_MODE (bit 10)
 * - D-Pad Up/Down/Left/Right: KEYCODE_DPAD_* (bits 11..14) + AXIS_HAT_X / AXIS_HAT_Y
 * - Left Analog Stick: AXIS_X / AXIS_Y
 * - Right Analog Stick: AXIS_Z / AXIS_RZ
 * - LT / RT Analog Triggers: AXIS_LTRIGGER / AXIS_RTRIGGER
 */
data class XboxGamepadFrame(
    val slot: Int = 1,
    val buttonBitmask: Int = 0,
    val axisX: Float = 0f,
    val axisY: Float = 0f,
    val axisZ: Float = 0f,
    val axisRZ: Float = 0f,
    val axisLTrigger: Float = 0f,
    val axisRTrigger: Float = 0f,
    val axisHatX: Float = 0f,
    val axisHatY: Float = 0f,
    val isPpssppMode: Boolean = false,
    val proportionalAnalog: Boolean = false
) {
    fun isButtonDown(bitIndex: Int): Boolean = (buttonBitmask and (1 shl bitIndex)) != 0
}

object XboxButtonBits {
    const val BIT_A = 0
    const val BIT_B = 1
    const val BIT_X = 2
    const val BIT_Y = 3
    const val BIT_LB = 4
    const val BIT_RB = 5
    const val BIT_THUMBL = 6
    const val BIT_THUMBR = 7
    const val BIT_START = 8
    const val BIT_SELECT = 9
    const val BIT_MODE = 10
    const val BIT_DPAD_UP = 11
    const val BIT_DPAD_DOWN = 12
    const val BIT_DPAD_LEFT = 13
    const val BIT_DPAD_RIGHT = 14
    const val BIT_LT = 15
    const val BIT_RT = 16

    val bitToKeyCode: Map<Int, Int> = mapOf(
        BIT_A to KeyEvent.KEYCODE_BUTTON_A,
        BIT_B to KeyEvent.KEYCODE_BUTTON_B,
        BIT_X to KeyEvent.KEYCODE_BUTTON_X,
        BIT_Y to KeyEvent.KEYCODE_BUTTON_Y,
        BIT_LB to KeyEvent.KEYCODE_BUTTON_L1,
        BIT_RB to KeyEvent.KEYCODE_BUTTON_R1,
        BIT_THUMBL to KeyEvent.KEYCODE_BUTTON_THUMBL,
        BIT_THUMBR to KeyEvent.KEYCODE_BUTTON_THUMBR,
        BIT_START to KeyEvent.KEYCODE_BUTTON_START,
        BIT_SELECT to KeyEvent.KEYCODE_BUTTON_SELECT,
        BIT_MODE to KeyEvent.KEYCODE_BUTTON_MODE,
        BIT_DPAD_UP to KeyEvent.KEYCODE_DPAD_UP,
        BIT_DPAD_DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
        BIT_DPAD_LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
        BIT_DPAD_RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT,
        BIT_LT to KeyEvent.KEYCODE_BUTTON_L2,
        BIT_RT to KeyEvent.KEYCODE_BUTTON_R2
    )

    // Canonical PPSSPP built-in default keyboard keycodes (Core/KeyMapDefaults.cpp):
    // Works out-of-the-box with PPSSPP on Android TV via IME sendKeyEvent / KeyEvent without duplicate bindings
    // or Accessibility Back/Click interference.
    val bitToPpssppKeyCode: Map<Int, Int> = mapOf(
        BIT_A to KeyEvent.KEYCODE_Z,           // PSP Cross (×)
        BIT_B to KeyEvent.KEYCODE_X,           // PSP Circle (○)
        BIT_X to KeyEvent.KEYCODE_A,           // PSP Square (□)
        BIT_Y to KeyEvent.KEYCODE_S,           // PSP Triangle (△)
        BIT_LB to KeyEvent.KEYCODE_Q,          // PSP L Shoulder
        BIT_RB to KeyEvent.KEYCODE_W,          // PSP R Shoulder
        BIT_START to KeyEvent.KEYCODE_SPACE,   // PSP START
        BIT_SELECT to KeyEvent.KEYCODE_V,      // PSP SELECT
        BIT_DPAD_UP to KeyEvent.KEYCODE_DPAD_UP,
        BIT_DPAD_DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
        BIT_DPAD_LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
        BIT_DPAD_RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT,
        BIT_LT to KeyEvent.KEYCODE_ESCAPE,     // PPSSPP Pause / Menu
        BIT_RT to KeyEvent.KEYCODE_TAB,        // PPSSPP Fast-Forward (Hold)
        BIT_THUMBL to KeyEvent.KEYCODE_F2,     // PPSSPP Quick Save State
        BIT_THUMBR to KeyEvent.KEYCODE_F4,     // PPSSPP Quick Load State
        BIT_MODE to KeyEvent.KEYCODE_BUTTON_MODE
    )

    // PPSSPP built-in Analog Stick keyboard directions (Up=I, Down=K, Left=J, Right=L)
    val ppssppAnalogDirKeyCodes: IntArray = intArrayOf(
        KeyEvent.KEYCODE_I,
        KeyEvent.KEYCODE_K,
        KeyEvent.KEYCODE_J,
        KeyEvent.KEYCODE_L
    )

    // PPSSPP Right Stick / Camera keyboard directions for Xbox layout (Up=Num8, Down=Num2, Left=Num4, Right=Num6)
    val ppssppRightAnalogDirKeyCodes: IntArray = intArrayOf(
        KeyEvent.KEYCODE_NUMPAD_8,
        KeyEvent.KEYCODE_NUMPAD_2,
        KeyEvent.KEYCODE_NUMPAD_4,
        KeyEvent.KEYCODE_NUMPAD_6
    )

    // Generic hardware gamepad buttons (BUTTON_1 .. BUTTON_16) recognized by PPSSPP, RetroArch, and TV Quick Actions Pro
    val bitToGenericButtonKeyCode: Map<Int, Int> = mapOf(
        BIT_A to KeyEvent.KEYCODE_BUTTON_1,
        BIT_B to KeyEvent.KEYCODE_BUTTON_2,
        BIT_X to KeyEvent.KEYCODE_BUTTON_3,
        BIT_Y to KeyEvent.KEYCODE_BUTTON_4,
        BIT_LB to KeyEvent.KEYCODE_BUTTON_5,
        BIT_RB to KeyEvent.KEYCODE_BUTTON_6,
        BIT_LT to KeyEvent.KEYCODE_BUTTON_7,
        BIT_RT to KeyEvent.KEYCODE_BUTTON_8,
        BIT_SELECT to KeyEvent.KEYCODE_BUTTON_9,
        BIT_START to KeyEvent.KEYCODE_BUTTON_10,
        BIT_THUMBL to KeyEvent.KEYCODE_BUTTON_11,
        BIT_THUMBR to KeyEvent.KEYCODE_BUTTON_12,
        BIT_DPAD_UP to KeyEvent.KEYCODE_BUTTON_13,
        BIT_DPAD_DOWN to KeyEvent.KEYCODE_BUTTON_14,
        BIT_DPAD_LEFT to KeyEvent.KEYCODE_BUTTON_15,
        BIT_DPAD_RIGHT to KeyEvent.KEYCODE_BUTTON_16
    )
}

/**
 * Central Network Bridge & Xbox Controller Spoofer for RNA TV & Mobile.
 * Supports:
 * - Up to 2 simultaneous phones connected over the same Wi-Fi network or mobile hotspot.
 * - 6-character alphanumeric PIN pairing for Controller 1 and a separate code for Controller 2.
 * - Automatic zero-PIN reconnection when a previously paired phone opens the Controller screen on the same network.
 * - Zero-lag UDP gamepad streaming + Android KeyEvent/MotionEvent Xbox Controller spoofing (Device IDs 1001 & 1002).
 * - Exporting TV app names, package names, and icon logos to the phone so the phone can add TV apps as remote buttons.
 * - Sending text from the phone's Keyboard button to whatever text box is currently open on the TV (ignored if none open).
 */
object RnaControllerNetworkBridge {

    const val TCP_PORT = 49210
    const val UDP_PORT = 49211
    const val WEB_COMPANION_PORT = 49215
    const val MAX_CONTROLLERS = 2

    @Volatile private var activeBridgeRecordPid: String = ""
    @Volatile private var activeBridgeRecordPath: String = ""

    // Distinct spoofed Android InputDevice IDs for Player 1 and Player 2 Xbox Wireless Controllers
    const val SPOOFED_XBOX_DEVICE_ID_SLOT_1 = 1001
    const val SPOOFED_XBOX_DEVICE_ID_SLOT_2 = 1002

    private const val PREF_TRUSTED_CONTROLLERS_JSON = "rna_tv_trusted_phone_controllers_v1"
    private const val PREF_PAIRED_TOKEN_HASHES_ENC = "paired_companion_token_hash"
    private const val PREF_ACTIVE_LAN_KEYS_ENC = "trusted_controller_tokens_v2"
    private const val PREF_PHONE_DEVICE_ID = "rna_phone_controller_device_id_v1"
    private const val PREF_PHONE_BEARER_TOKEN_ENC = "rna_phone_paired_token_v2"
    private const val PREF_PHONE_CONTROLLER_NAME = "rna_phone_controller_custom_name_v1"
    private const val PREF_PHONE_LAST_TV_IP = "rna_phone_controller_last_tv_ip_v1"
    private const val PREF_PHONE_SHORTCUT_APPS_JSON = "rna_phone_controller_shortcut_apps_v1"

    private const val PREF_PAIR_LOCKOUT_MAP = "rna_tv_pairing_lockout_v1"
    private const val PAIRING_CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val PAIRING_CODE_LENGTH = 6
    private const val PAIRING_CODE_TTL_MS = 60_000L
    private const val MAX_FAILED_PAIR_ATTEMPTS = 5
    private const val PAIR_LOCKOUT_MS = 5 * 60_000L
    private const val MAX_TRACKED_LOCKOUT_IPS = 64
    private val secureRandom = SecureRandom()

    // Ephemeral, process-local credentials for same-process loopback fallback (RAM-only, never persisted)
    private val localProcessToken: String = RnaKeystoreCrypto.generateBearerToken()
    private val localProcessDeviceId: String = "self_" + RnaKeystoreCrypto.generateBearerToken().take(12)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private data class IpLockoutState(
        var attempts: Int = 0,
        var lockoutUntilMs: Long = 0L,
        var lastSeenMs: Long = System.currentTimeMillis()
    )

    @Volatile private var pinSlot1GeneratedAtMs: Long = System.currentTimeMillis()
    @Volatile private var pinSlot2GeneratedAtMs: Long = System.currentTimeMillis()
    private val pairLockoutMap = java.util.LinkedHashMap<String, IpLockoutState>(16, 0.75f, true)
    @Volatile private var pairLockoutLoaded = false
    private val pendingApprovalDeferreds = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val activeSessionLanTokens = ConcurrentHashMap<String, String>()
    private val activeSessionIds = ConcurrentHashMap<String, String>()
    private val lastSeenTcpSeq = ConcurrentHashMap<String, Long>()
    private val udpReplayWindows = ConcurrentHashMap<String, RnaKeystoreCrypto.UdpReplayWindow>()
    @Volatile private var activePhoneUdpSessionId: String = ""
    @Volatile private var activePhoneTcpSessionId: String = ""
    private val phoneUdpSeq = java.util.concurrent.atomic.AtomicLong(0L)
    private val phoneTcpSeq = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile private var pendingPhoneEcdhKeyPair: java.security.KeyPair? = null

    // ── TV Server StateFlows ──
    private val _pinCodeSlot1 = MutableStateFlow(generateSecurePairingCode())
    val pinCodeSlot1: StateFlow<String> = _pinCodeSlot1.asStateFlow()

    private val _pinCodeSlot2 = MutableStateFlow(generateSecurePairingCode())
    val pinCodeSlot2: StateFlow<String> = _pinCodeSlot2.asStateFlow()

    private val _pendingPairingApproval = MutableStateFlow<PendingPairingApproval?>(null)
    val pendingPairingApproval: StateFlow<PendingPairingApproval?> = _pendingPairingApproval.asStateFlow()

    private val _isSlot2PairingOpen = MutableStateFlow(false)
    val isSlot2PairingOpen: StateFlow<Boolean> = _isSlot2PairingOpen.asStateFlow()
    val isSecondSlotPinVisible: StateFlow<Boolean> get() = isSlot2PairingOpen

    private val _lastActionStatus = MutableStateFlow("")
    val lastActionStatus: StateFlow<String> = _lastActionStatus.asStateFlow()

    private val _connectedControllers = MutableStateFlow<List<ConnectedPhoneController>>(emptyList())
    val connectedControllers: StateFlow<List<ConnectedPhoneController>> = _connectedControllers.asStateFlow()

    private val _tvLocalIp = MutableStateFlow("Detecting...")
    val tvLocalIp: StateFlow<String> = _tvLocalIp.asStateFlow()

    private val _gamepadStateSlot1 = MutableStateFlow(XboxGamepadFrame(slot = 1))
    val gamepadStateSlot1: StateFlow<XboxGamepadFrame> = _gamepadStateSlot1.asStateFlow()

    private val _gamepadStateSlot2 = MutableStateFlow(XboxGamepadFrame(slot = 2))
    val gamepadStateSlot2: StateFlow<XboxGamepadFrame> = _gamepadStateSlot2.asStateFlow()

    // ── Phone Client StateFlows ──
    private val _phoneConnectedState = MutableStateFlow(false)
    val phoneConnectedState: StateFlow<Boolean> = _phoneConnectedState.asStateFlow()

    private val _phoneAssignedSlot = MutableStateFlow(1)
    val phoneAssignedSlot: StateFlow<Int> = _phoneAssignedSlot.asStateFlow()

    private val _phoneConnectionStatusMessage = MutableStateFlow("")
    val phoneConnectionStatusMessage: StateFlow<String> = _phoneConnectionStatusMessage.asStateFlow()

    private val _phoneTvVolumePercent = MutableStateFlow(50)
    val phoneTvVolumePercent: StateFlow<Int> = _phoneTvVolumePercent.asStateFlow()

    private val _phoneAvailableTvApps = MutableStateFlow<List<TvExportedAppInfo>>(emptyList())
    val phoneAvailableTvApps: StateFlow<List<TvExportedAppInfo>> = _phoneAvailableTvApps.asStateFlow()

    private val _findTvAlertMessage = MutableStateFlow<String?>(null)
    val findTvAlertMessage: StateFlow<String?> = _findTvAlertMessage.asStateFlow()

    @Volatile
    internal var pendingFindPhonePingId: String = ""

    @Volatile
    internal var pendingFindPhoneTriggeredAtMs: Long = 0L

    @Volatile
    private var activePhoneTvIp: String = ""

    @Volatile
    private var activePhoneDeviceId: String = ""

    @Volatile
    private var activePhoneBearerToken: String = ""

    @Volatile
    private var activePhoneButtonBitmask: Int = 0

    // Tracks whichever Activity in RNA is currently in RESUMED state (or null when an external app is in the foreground)
    @Volatile
    var activeForegroundActivityRef: WeakReference<Activity>? = null

    // ── TV Action Callbacks (wired by GoogleTvLauncherScreen / MainActivity / TvBrowserTab) ──
    var appContextRef: WeakReference<Context>? = null
    var activeWebViewRef: WeakReference<WebView>? = null
    var onRemoteNavigateHome: (() -> Unit)? = null
    var onRemoteOpenRecentApps: (() -> Unit)? = null
    var onRemoteOpenTaskbar: (() -> Unit)? = null
    var onRemoteOpenAiBar: (() -> Unit)? = null
    var onRemoteLaunchAppByPackage: ((String) -> Unit)? = null
    var onRemoteOpenBrowserUrl: ((String) -> Unit)? = null
    var onRemoteInjectComposeText: ((String) -> Boolean)? = null

    @Volatile
    internal var exportedTvAppsCache: List<TvExportedAppInfo> = emptyList()

    @Volatile
    private var isServerRunning = false
    private var tcpServerSocket: ServerSocket? = null
    private var udpServerSocket: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private val previousSlotFrames = ConcurrentHashMap<Int, XboxGamepadFrame>()
    private val lastAnalogNavTimestamp = ConcurrentHashMap<Int, Long>()
    private val previousPpssppAnalogMask = ConcurrentHashMap<Int, Int>()
    private val previousPpssppRightAnalogMask = ConcurrentHashMap<Int, Int>()
    private val ppssppKeyDownTimes = ConcurrentHashMap<Int, Long>()

    private fun generateSecurePairingCode(avoidPin: String? = null): String {
        repeat(8) {
            val sb = StringBuilder(PAIRING_CODE_LENGTH)
            for (i in 0 until PAIRING_CODE_LENGTH) {
                sb.append(PAIRING_CODE_ALPHABET[secureRandom.nextInt(PAIRING_CODE_ALPHABET.length)])
            }
            val candidate = sb.toString()
            if (candidate != avoidPin) return candidate
        }
        val sb = StringBuilder(PAIRING_CODE_LENGTH)
        for (i in 0 until PAIRING_CODE_LENGTH) {
            sb.append(PAIRING_CODE_ALPHABET[secureRandom.nextInt(PAIRING_CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    private fun refreshExpiredPinsIfNeeded() {
        val now = System.currentTimeMillis()
        if (now - pinSlot1GeneratedAtMs > PAIRING_CODE_TTL_MS) {
            _pinCodeSlot1.value = generateSecurePairingCode(avoidPin = _pinCodeSlot1.value)
            pinSlot1GeneratedAtMs = now
        }
        if (now - pinSlot2GeneratedAtMs > PAIRING_CODE_TTL_MS) {
            _pinCodeSlot2.value = generateSecurePairingCode(avoidPin = _pinCodeSlot2.value)
            pinSlot2GeneratedAtMs = now
        }
    }

    private fun ensureLockoutLoadedLocked() {
        if (pairLockoutLoaded) return
        pairLockoutLoaded = true
        val ctx = appContextRef?.get() ?: return
        runCatching {
            val prefs = ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(PREF_PAIR_LOCKOUT_MAP, null) ?: return
            val obj = JSONObject(raw)
            val now = System.currentTimeMillis()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val ip = keys.next()
                val e = obj.optJSONObject(ip) ?: continue
                val until = e.optLong("until", 0L)
                val attempts = e.optInt("attempts", 0)
                val seen = e.optLong("seen", now)
                if (until > now || (attempts > 0 && now - seen < PAIR_LOCKOUT_MS)) {
                    pairLockoutMap[ip] = IpLockoutState(attempts, until, seen)
                }
            }
            pruneLockoutMapLocked(now)
        }
    }

    private fun pruneLockoutMapLocked(now: Long) {
        val it = pairLockoutMap.entries.iterator()
        while (it.hasNext()) {
            val e = it.next().value
            if (e.lockoutUntilMs <= now && now - e.lastSeenMs > PAIR_LOCKOUT_MS) {
                it.remove()
            }
        }
        while (pairLockoutMap.size > MAX_TRACKED_LOCKOUT_IPS) {
            val oldest = pairLockoutMap.entries.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            } else break
        }
    }

    private fun persistLockoutMapLocked() {
        val ctx = appContextRef?.get() ?: return
        runCatching {
            val obj = JSONObject()
            for ((ip, st) in pairLockoutMap) {
                obj.put(ip, JSONObject().apply {
                    put("attempts", st.attempts)
                    put("until", st.lockoutUntilMs)
                    put("seen", st.lastSeenMs)
                })
            }
            ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_PAIR_LOCKOUT_MAP, obj.toString())
                .apply()
        }
    }

    private fun normalizeLockoutIp(ip: String?): String {
        val clean = ip?.trim().orEmpty().take(64)
        return if (clean.isEmpty()) "__unknown__" else clean
    }

    fun isPairingLockedOut(ipAddress: String? = null): Boolean {
        val now = System.currentTimeMillis()
        synchronized(pairLockoutMap) {
            ensureLockoutLoadedLocked()
            val key = normalizeLockoutIp(ipAddress)
            return if (ipAddress != null) {
                val st = pairLockoutMap[key] ?: return false
                now < st.lockoutUntilMs
            } else {
                pairLockoutMap.values.any { now < it.lockoutUntilMs }
            }
        }
    }

    fun remainingLockoutSeconds(ipAddress: String? = null): Long {
        val now = System.currentTimeMillis()
        synchronized(pairLockoutMap) {
            ensureLockoutLoadedLocked()
            val rem = if (ipAddress != null) {
                val st = pairLockoutMap[normalizeLockoutIp(ipAddress)] ?: return 0L
                st.lockoutUntilMs - now
            } else {
                pairLockoutMap.values.maxOfOrNull { it.lockoutUntilMs - now } ?: 0L
            }
            return if (rem > 0L) ((rem + 999L) / 1000L) else 0L
        }
    }

    private fun recordFailedPairingAttempt(ipAddress: String? = null) {
        val now = System.currentTimeMillis()
        synchronized(pairLockoutMap) {
            ensureLockoutLoadedLocked()
            val key = normalizeLockoutIp(ipAddress)
            val st = pairLockoutMap.getOrPut(key) { IpLockoutState(lastSeenMs = now) }
            st.lastSeenMs = now
            st.attempts += 1
            if (st.attempts >= MAX_FAILED_PAIR_ATTEMPTS) {
                st.lockoutUntilMs = now + PAIR_LOCKOUT_MS
                st.attempts = 0
            }
            pruneLockoutMapLocked(now)
            persistLockoutMapLocked()
        }
    }

    private fun resetFailedPairingAttempts(ipAddress: String? = null) {
        synchronized(pairLockoutMap) {
            ensureLockoutLoadedLocked()
            if (ipAddress == null) {
                pairLockoutMap.clear()
            } else {
                pairLockoutMap.remove(normalizeLockoutIp(ipAddress))
            }
            persistLockoutMapLocked()
        }
    }

    fun resolvePendingPairing(requestId: String, approved: Boolean) {
        val deferred = pendingApprovalDeferreds.remove(requestId)
        if (_pendingPairingApproval.value?.id == requestId) {
            _pendingPairingApproval.value = null
        }
        deferred?.complete(approved)
    }

    private fun awaitInteractiveTvApproval(
        deviceName: String,
        ipAddress: String,
        targetSlot: Int
    ): Boolean {
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<Boolean>()
        pendingApprovalDeferreds[reqId] = deferred
        _pendingPairingApproval.value = PendingPairingApproval(
            id = reqId,
            deviceName = deviceName,
            ipAddress = ipAddress,
            targetSlot = targetSlot
        )
        return try {
            runBlocking {
                withTimeoutOrNull(45_000L) { deferred.await() } ?: false
            }
        } finally {
            pendingApprovalDeferreds.remove(reqId)
            if (_pendingPairingApproval.value?.id == reqId) {
                _pendingPairingApproval.value = null
            }
        }
    }

    fun regeneratePinSlot1() {
        refreshLocalIpAddress()
        _pinCodeSlot1.value = generateSecurePairingCode(avoidPin = _pinCodeSlot1.value)
        pinSlot1GeneratedAtMs = System.currentTimeMillis()
    }

    fun regeneratePinForSlot(context: Context, slot: Int) {
        refreshLocalIpAddress()
        if (slot == 2) {
            _pinCodeSlot2.value = generateSecurePairingCode(avoidPin = _pinCodeSlot2.value)
            pinSlot2GeneratedAtMs = System.currentTimeMillis()
            _isSlot2PairingOpen.value = true
        } else {
            _pinCodeSlot1.value = generateSecurePairingCode(avoidPin = _pinCodeSlot1.value)
            pinSlot1GeneratedAtMs = System.currentTimeMillis()
        }
    }

    fun enableSecondControllerSlot(context: Context) {
        openSlot2PairingWithNewPin()
    }

    fun openSlot2PairingWithNewPin() {
        refreshLocalIpAddress()
        _pinCodeSlot2.value = generateSecurePairingCode(avoidPin = _pinCodeSlot2.value)
        pinSlot2GeneratedAtMs = System.currentTimeMillis()
        _isSlot2PairingOpen.value = true
    }

    fun closeSlot2Pairing() {
        _isSlot2PairingOpen.value = false
    }

    fun refreshTvIpAddresses(): String = refreshLocalIpAddress()

    fun refreshLocalIpAddress(): String {
        val ip = detectBestLocalIpv4()
        _tvLocalIp.value = ip
        refreshExpiredPinsIfNeeded()
        return ip
    }

    private fun isIgnoredCellularOrTunnelInterface(name: String): Boolean {
        val lower = name.lowercase(java.util.Locale.US)
        return lower.startsWith("rmnet") ||
            lower.startsWith("v4-rmnet") ||
            lower.startsWith("ccmni") ||
            lower.startsWith("pdp") ||
            lower.startsWith("seth_lte") ||
            lower.startsWith("tun") ||
            lower.startsWith("ppp") ||
            lower.startsWith("dummy")
    }

    private fun isPreferredLanInterface(name: String): Boolean {
        val lower = name.lowercase(java.util.Locale.US)
        return lower.startsWith("wlan") ||
            lower.startsWith("eth") ||
            lower.startsWith("en") ||
            lower.startsWith("ap") ||
            lower.startsWith("swlan") ||
            lower.startsWith("softap") ||
            lower.startsWith("rndis") ||
            lower.startsWith("usb")
    }

    private fun detectBestLocalIpv4(): String {
        return try {
            val preferred = mutableListOf<String>()
            val secondary = mutableListOf<String>()
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val ifName = nif.name.orEmpty()
                if (isIgnoredCellularOrTunnelInterface(ifName)) continue
                val isLan = isPreferredLanInterface(ifName)
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                            if (isLan) preferred.add(host) else secondary.add(host)
                        }
                    }
                }
            }
            val all = preferred + secondary
            all.firstOrNull { it.startsWith("192.168.") }
                ?: all.firstOrNull()
                ?: "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }

    /**
     * Updates the cached list of TV apps (with names, packageNames, and compact Base64 icons)
     * so any phone connecting to the TV immediately receives the TV's app catalog.
     */
    fun updateExportedTvAppsFromUnifiedList(apps: List<UnifiedLauncherApp>) {
        scope.launch {
            val exported = apps.take(40).map { app ->
                val iconB64 = encodeAppIconToCompactBase64(app)
                TvExportedAppInfo(
                    packageName = app.packageName,
                    title = app.title,
                    iconBase64 = iconB64,
                    isRnaWebApp = app.isRnaWebApp
                )
            }
            exportedTvAppsCache = exported
        }
    }

    private fun encodeAppIconToCompactBase64(app: UnifiedLauncherApp): String {
        return try {
            if (!app.customLogoUri.isNullOrBlank() && app.customLogoUri.startsWith("data:image")) {
                return app.customLogoUri
            }
            val bmp: Bitmap? = app.cachedBitmap?.asAndroidBitmap()
                ?: app.nativeIcon?.toBitmap(64, 64)
            if (bmp != null) {
                val scaled = Bitmap.createScaledBitmap(bmp, 56, 56, true)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.PNG, 85, baos)
                "data:image/png;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Starts the TV-side TCP & UDP Controller Server if not already running.
     */
    fun ensureTvControllerServerStarted(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = WeakReference(appCtx)
        refreshLocalIpAddress()
        RnaWebCompanionServer.ensureStarted(appCtx)
        if (isServerRunning) return
        isServerRunning = true

        // Acquire Wi-Fi multicast lock so Android TV chipsets don't filter UDP discovery broadcasts
        runCatching {
            val wifiMgr = appCtx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wifiMgr != null && multicastLock == null) {
                multicastLock = wifiMgr.createMulticastLock("rna_tv_controller_discovery").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }

        // 1. Start UDP Discovery & Zero-Lag Gamepad Input Listener
        scope.launch {
            try {
                val socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(UDP_PORT))
                }
                udpServerSocket = socket
                val buf = ByteArray(2048)
                while (isServerRunning && !socket.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val msg = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                    val senderIp = packet.address?.hostAddress ?: "127.0.0.1"
                    handleIncomingUdpPacket(socket, packet, senderIp, msg)
                }
            } catch (_: Exception) {
                isServerRunning = false
            }
        }

        // 2. Start TCP Pairing, Auto-Reconnect, App Catalog Sync & Text Input Server
        scope.launch {
            try {
                val server = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(TCP_PORT))
                }
                tcpServerSocket = server
                while (isServerRunning && !server.isClosed) {
                    val client = server.accept()
                    scope.launch {
                        handleTcpClient(client)
                    }
                }
            } catch (_: Exception) {
                isServerRunning = false
            }
        }
    }

    private fun handleIncomingUdpPacket(
        socket: DatagramSocket,
        packet: DatagramPacket,
        senderIp: String,
        rawMsg: String
    ) {
        if (!RnaNetworkPolicy.isPrivateLanAddress(packet.address)) return
        // RNA-07: Only accept ENC2:<deviceId>|<sessionId>|<seq>|<iv>:<ct> authenticated frames with replay protection
        var isEncrypted = false
        var verifiedDeviceId = ""
        val msg = if (rawMsg.startsWith("ENC2:")) {
            val sep = rawMsg.indexOf('|')
            if (sep <= 5) return
            val deviceId = rawMsg.substring(5, sep)
            val isSelf = packet.address?.isLoopbackAddress == true &&
                RnaKeystoreCrypto.constantTimeEquals(deviceId, localProcessDeviceId)
            val key = if (isSelf) localProcessToken else (getSessionLanToken(deviceId) ?: return)
            val decrypted = RnaKeystoreCrypto.decryptUdpFrame(key, rawMsg) ?: return
            val (sessionId, seq, plaintext) = decrypted
            if (!isSelf) {
                val win = udpReplayWindows[deviceId] ?: return
                if (!win.accept(sessionId, seq)) return
            } else {
                val win = udpReplayWindows.getOrPut(localProcessDeviceId) { RnaKeystoreCrypto.UdpReplayWindow(sessionId) }
                if (!win.accept(sessionId, seq)) return
            }
            isEncrypted = true
            verifiedDeviceId = deviceId
            plaintext
        } else {
            rawMsg
        }
        when {
            msg.startsWith("RNA_DISCOVER") -> {
                refreshExpiredPinsIfNeeded()
                val localIp = refreshLocalIpAddress()
                val reply = "RNA_TV_HERE|$localIp|$TCP_PORT|$UDP_PORT|0"
                val replyBytes = reply.toByteArray(Charsets.UTF_8)
                val outPacket = DatagramPacket(replyBytes, replyBytes.size, packet.address, packet.port)
                runCatching { socket.send(outPacket) }
            }

            msg.startsWith("GP|") -> {
                if (!isEncrypted) return
                val parts = msg.split("|")
                if (parts.size >= 12) {
                    val deviceId = parts[1]
                    if (deviceId != verifiedDeviceId) return
                    val isSelf = packet.address?.isLoopbackAddress == true && deviceId == localProcessDeviceId
                    if (!isSelf && _connectedControllers.value.none { it.deviceId == deviceId }) return
                    val slot = parts[2].toIntOrNull()?.coerceIn(1, 2) ?: 1
                    val bitmask = parts[3].toIntOrNull() ?: 0
                    val lx = parts[4].toFloatOrNull() ?: 0f
                    val ly = parts[5].toFloatOrNull() ?: 0f
                    val rx = parts[6].toFloatOrNull() ?: 0f
                    val ry = parts[7].toFloatOrNull() ?: 0f
                    val lt = parts[8].toFloatOrNull() ?: 0f
                    val rt = parts[9].toFloatOrNull() ?: 0f
                    val hatX = parts[10].toFloatOrNull() ?: 0f
                    val hatY = parts[11].toFloatOrNull() ?: 0f
                    val isPpssppMode = parts.getOrNull(12) == "1"
                    val proportionalAnalog = parts.getOrNull(13) == "1"

                    val frame = XboxGamepadFrame(
                        slot = slot,
                        buttonBitmask = bitmask,
                        axisX = lx.coerceIn(-1f, 1f),
                        axisY = ly.coerceIn(-1f, 1f),
                        axisZ = rx.coerceIn(-1f, 1f),
                        axisRZ = ry.coerceIn(-1f, 1f),
                        axisLTrigger = lt.coerceIn(0f, 1f),
                        axisRTrigger = rt.coerceIn(0f, 1f),
                        axisHatX = hatX.coerceIn(-1f, 1f),
                        axisHatY = hatY.coerceIn(-1f, 1f),
                        isPpssppMode = isPpssppMode,
                        proportionalAnalog = proportionalAnalog
                    )
                    touchControllerActivity(
                        deviceId,
                        senderIp,
                        if (isPpssppMode) "PPSSPP Pad #$slot Active" else "Xbox Gamepad #$slot Active"
                    )
                    dispatchSpoofedXboxGamepadFrameOnTv(frame)
                }
            }

            msg.startsWith("RM|") -> {
                if (!isEncrypted) return
                val parts = msg.split("|", limit = 4)
                if (parts.size >= 3) {
                    val deviceId = parts[1]
                    if (deviceId != verifiedDeviceId) return
                    val isSelf = packet.address?.isLoopbackAddress == true && deviceId == localProcessDeviceId
                    if (!isSelf && _connectedControllers.value.none { it.deviceId == deviceId }) return
                    val cmd = parts[2]
                    val arg = parts.getOrNull(3).orEmpty()
                    touchControllerActivity(deviceId, senderIp, "Remote: $cmd")
                    executeRemoteCommandOnTv(cmd, arg)
                }
            }

            msg.startsWith("TP|") -> {
                if (!isEncrypted) return
                val parts = msg.split("|", limit = 5)
                if (parts.size >= 5) {
                    val deviceId = parts[1]
                    if (deviceId != verifiedDeviceId) return
                    val isSelf = packet.address?.isLoopbackAddress == true && deviceId == localProcessDeviceId
                    if (!isSelf && _connectedControllers.value.none { it.deviceId == deviceId }) return
                    val dx = parts[2].toFloatOrNull() ?: 0f
                    val dy = parts[3].toFloatOrNull() ?: 0f
                    val action = parts[4].trim().ifBlank { "MOVE" }
                    touchControllerActivity(deviceId, senderIp, "Touchpad: $action")
                    handleTouchpadPacketOnTv(dx, dy, action)
                }
            }
        }
    }

    private fun handleTcpClient(client: Socket) {
        try {
            if (!RnaNetworkPolicy.isPrivateLanAddress(client.inetAddress)) {
                client.close()
                return
            }
            client.soTimeout = 55000
            val senderIp = client.inetAddress?.hostAddress ?: "127.0.0.1"
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val writer = PrintWriter(client.getOutputStream(), true)

            val line = reader.readLine()?.trim() ?: run {
                client.close()
                return
            }

            val outerReq = JSONObject(line)
            var suppliedToken = outerReq.optString("token").trim()
            var suppliedDeviceId = outerReq.optString("deviceId").trim()

            // Unwrap ENC2 encrypted TCP envelopes when present (used for sensitive secrets/text)
            val req: JSONObject = if (outerReq.optString("type") == "ENC2_ENVELOPE") {
                val encFrame = outerReq.optString("payload").trim()
                val envelopeSessionId = outerReq.optString("sessionId").trim()
                val envelopeSeq = outerReq.optLong("seq", -1L)
                val isSelfLoopback = client.inetAddress?.isLoopbackAddress == true &&
                    suppliedToken.isNotEmpty() &&
                    RnaKeystoreCrypto.constantTimeEquals(suppliedToken, localProcessToken)
                val authorized = isSelfLoopback || verifyBearerToken(suppliedToken, suppliedDeviceId.ifBlank { null })
                if (!authorized || encFrame.isEmpty() || envelopeSeq <= 0L) {
                    writer.println(JSONObject().apply {
                        put("status", "UNAUTHORIZED")
                        put("message", "Pairing required.")
                    }.toString())
                    return
                }
                val expectedSessionId = if (isSelfLoopback) "loopback" else activeSessionIds[suppliedDeviceId].orEmpty()
                if (expectedSessionId.isEmpty() || envelopeSessionId != expectedSessionId) {
                    writer.println(JSONObject().apply {
                        put("status", "UNAUTHORIZED")
                        put("message", "Session expired. Please reconnect.")
                    }.toString())
                    return
                }
                val sessionSecret = if (isSelfLoopback) localProcessToken else (getSessionLanToken(suppliedDeviceId) ?: return)
                val tcpKey = RnaKeystoreCrypto.deriveSessionKeyBytes(sessionSecret, "RNA-TCP-V2")
                val aad = "$suppliedDeviceId|$envelopeSessionId|$envelopeSeq|RNA-TCP-V2"
                val decrypted = RnaKeystoreCrypto.decryptWithKeyBytes(tcpKey, encFrame, aad)
                    ?: run {
                        writer.println(JSONObject().put("status", "UNAUTHORIZED").put("message", "Invalid encrypted envelope.").toString())
                        return
                    }
                val seqKey = if (isSelfLoopback) "__loopback__" else "$suppliedDeviceId|$envelopeSessionId"
                val acceptedSeq = synchronized(lastSeenTcpSeq) {
                    val prev = lastSeenTcpSeq[seqKey] ?: 0L
                    if (envelopeSeq <= prev) {
                        false
                    } else {
                        lastSeenTcpSeq[seqKey] = envelopeSeq
                        true
                    }
                }
                if (!acceptedSeq) {
                    writer.println(JSONObject().put("status", "UNAUTHORIZED").put("message", "Replayed encrypted envelope rejected.").toString())
                    return
                }
                JSONObject(decrypted).also { inner ->
                    if (!inner.has("deviceId") && suppliedDeviceId.isNotBlank()) inner.put("deviceId", suppliedDeviceId)
                }
            } else {
                outerReq
            }
            val type = req.optString("type")
            if (suppliedDeviceId.isBlank()) suppliedDeviceId = req.optString("deviceId").trim()

            // RNA-01: Every TCP operation except initial pairing & AUTO_RECONNECT requires a valid bearer token
            // (or the ephemeral RAM-only process token strictly on 127.0.0.1 loopback).
            if (type != "PAIR_WITH_PIN" && type != "AUTO_RECONNECT") {
                val isSelfLoopback = client.inetAddress?.isLoopbackAddress == true &&
                    suppliedToken.isNotEmpty() &&
                    RnaKeystoreCrypto.constantTimeEquals(suppliedToken, localProcessToken)
                val authorized = isSelfLoopback || verifyBearerToken(suppliedToken, suppliedDeviceId.ifBlank { null })
                if (!authorized) {
                    writer.println(JSONObject().apply {
                        put("status", "UNAUTHORIZED")
                        put("message", "Pairing required. Enter the 6-character code shown on TV.")
                    }.toString())
                    return
                }
            }

            when (type) {
                "PAIR_WITH_PIN" -> {
                    val pin = req.optString("pin").trim().uppercase(java.util.Locale.US)
                    val deviceId = suppliedDeviceId.ifBlank { UUID.randomUUID().toString() }
                    val deviceName = req.optString("deviceName").ifBlank { "RNA Phone" }.take(24)
                    val mode = RnaPhoneControllerMode.fromId(req.optString("mode"))
                    val clientPubKeyB64 = req.optString("clientPubKey").trim()

                    if (isPairingLockedOut(senderIp)) {
                        writer.println(JSONObject().apply {
                            put("status", "LOCKED_OUT")
                            put("message", "Too many failed attempts. Wait ${remainingLockoutSeconds(senderIp)}s.")
                        }.toString())
                        return
                    }

                    val clientPubKey = RnaKeystoreCrypto.decodeEcdhPublicKey(clientPubKeyB64)
                    if (clientPubKey == null) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("message", "Secure ECDH handshake required. Please update RNA on your phone.")
                        }.toString())
                        return
                    }

                    val assignedSlot = validatePinAndAssignSlot(pin, deviceId, deviceName, senderIp, mode)
                    if (assignedSlot != null) {
                        val serverKp = RnaKeystoreCrypto.generateEcdhKeyPair()
                        val saltB64 = RnaKeystoreCrypto.generateSaltB64(16)
                        val derivedKey = if (serverKp != null) {
                            RnaKeystoreCrypto.derivePinAuthenticatedKey(serverKp.private, clientPubKey, pin, saltB64)
                        } else null
                        if (serverKp == null || derivedKey == null) {
                            writer.println(JSONObject().put("status", "ERROR").put("message", "Key agreement failed on TV.").toString())
                            return
                        }
                        val issuedToken = issueAndStoreBearerToken(deviceId)
                        val sessionId = RnaKeystoreCrypto.generateSaltB64(12)
                        activeSessionIds[deviceId] = sessionId
                        lastSeenTcpSeq.keys.removeIf { it.startsWith("$deviceId|") }
                        udpReplayWindows[deviceId] = RnaKeystoreCrypto.UdpReplayWindow(sessionId)
                        saveTrustedController(deviceId, deviceName)
                        val secretPayload = JSONObject().apply {
                            put("token", issuedToken)
                            put("sessionId", sessionId)
                        }.toString()
                        val encPayload = RnaKeystoreCrypto.encryptWithKeyBytes(derivedKey, secretPayload, "RNA-PAIR-V2|$deviceId")
                        val resp = buildSuccessHandshakeJson(assignedSlot, bearerToken = null).apply {
                            put("serverPubKey", RnaKeystoreCrypto.encodePublicKeyB64(serverKp.public))
                            put("salt", saltB64)
                            put("encPayload", encPayload.orEmpty())
                        }
                        writer.println(resp.toString())
                    } else {
                        val err = JSONObject().apply {
                            put("status", if (isPairingLockedOut(senderIp)) "LOCKED_OUT" else "ERROR")
                            put("message", when {
                                isPairingLockedOut(senderIp) -> "Too many failed attempts. Wait ${remainingLockoutSeconds(senderIp)}s."
                                _connectedControllers.value.size >= MAX_CONTROLLERS -> "Maximum of 2 controllers already connected to TV."
                                else -> "Pairing denied, expired, or invalid 6-character code."
                            })
                        }
                        writer.println(err.toString())
                    }
                }

                "AUTO_RECONNECT" -> {
                    val deviceId = suppliedDeviceId
                    val deviceName = req.optString("deviceName").ifBlank { "RNA Phone" }.take(24)
                    val mode = RnaPhoneControllerMode.fromId(req.optString("mode"))

                    if (isTrustedController(deviceId) && verifyBearerToken(suppliedToken, deviceId)) {
                        val assignedSlot = assignOrReuseSlotForTrustedDevice(deviceId, deviceName, senderIp, mode)
                        if (assignedSlot != null) {
                            val sessionId = RnaKeystoreCrypto.generateSaltB64(12)
                            activeSessionIds[deviceId] = sessionId
                            lastSeenTcpSeq.keys.removeIf { it.startsWith("$deviceId|") }
                            udpReplayWindows[deviceId] = RnaKeystoreCrypto.UdpReplayWindow(sessionId)
                            val resp = buildSuccessHandshakeJson(assignedSlot, bearerToken = null).apply {
                                put("sessionId", sessionId)
                            }
                            writer.println(resp.toString())
                        } else {
                            writer.println(JSONObject().apply {
                                put("status", "ERROR")
                                put("message", "2 controllers are already connected to TV.")
                            }.toString())
                        }
                    } else {
                        writer.println(JSONObject().apply {
                            put("status", "NEEDS_PIN")
                            put("message", "Enter the 6-character RNA Controller code shown on TV.")
                        }.toString())
                    }
                }

                "UPDATE_CONTROLLER_INFO" -> {
                    val deviceId = suppliedDeviceId
                    val deviceName = req.optString("deviceName").ifBlank { "RNA Phone" }.take(24)
                    val mode = RnaPhoneControllerMode.fromId(req.optString("mode"))
                    updateControllerNameAndMode(deviceId, deviceName, mode)
                    saveTrustedController(deviceId, deviceName)
                    val slot = _connectedControllers.value.firstOrNull { it.deviceId == deviceId }?.slot ?: 1
                    writer.println(JSONObject().apply {
                        put("status", "OK")
                        put("slot", slot)
                    }.toString())
                }

                "SEND_TEXT" -> {
                    val deviceId = req.optString("deviceId")
                    val text = req.optString("text")
                    touchControllerActivity(deviceId, senderIp, "Keyboard Text")
                    val injected = injectRemoteTextIfTextBoxOpen(text)
                    writer.println(JSONObject().apply {
                        put("status", if (injected) "SENT" else "IGNORED_NO_TEXTBOX")
                    }.toString())
                }

                "LAUNCH_APP" -> {
                    val deviceId = req.optString("deviceId")
                    val pkg = req.optString("packageName")
                    touchControllerActivity(deviceId, senderIp, "Launch App")
                    executeRemoteCommandOnTv("LAUNCH_APP", pkg)
                    writer.println(JSONObject().apply { put("status", "OK") }.toString())
                }

                "REMOTE_CMD" -> {
                    val deviceId = req.optString("deviceId")
                    val cmd = req.optString("cmd")
                    val arg = req.optString("arg")
                    touchControllerActivity(deviceId, senderIp, cmd)
                    executeRemoteCommandOnTv(cmd, arg)
                    writer.println(JSONObject().apply { put("status", "OK") }.toString())
                }

                "SUBMIT_GEMINI_API_KEY" -> {
                    val deviceId = req.optString("deviceId")
                    val apiKey = req.optString("apiKey").trim()
                    val modelId = req.optString("modelId").trim()
                    touchControllerActivity(deviceId, senderIp, "Submit Gemini API Key")
                    val ctx = appContextRef?.get()
                    if (ctx != null) {
                        RnaFreeAiRouter.saveUserGeminiApiKey(
                            context = ctx,
                            apiKey = apiKey,
                            autoActivate = apiKey.isNotBlank()
                        )
                        if (modelId.isNotBlank()) {
                            RnaFreeAiRouter.setSelectedGeminiModel(ctx, modelId)
                        }
                        mainHandler.post {
                            val msg = if (apiKey.isNotBlank()) {
                                "Google AI API Key received from Phone & activated!"
                            } else {
                                "Cleared custom API Key — switched to Free AI Fallback Chain."
                            }
                            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                    writer.println(JSONObject().apply { put("status", "OK") }.toString())
                }

                "SUBMIT_AI_API_CONFIG" -> {
                    val deviceId = req.optString("deviceId")
                    touchControllerActivity(deviceId, senderIp, "Submit AI API Config")
                    val ctx = appContextRef?.get()
                    if (ctx != null) {
                        val res = applyAiApiConfigFromJson(ctx, req)
                        val label = res.optString("label", "AI API")
                        val removed = res.optBoolean("removed", false)
                        mainHandler.post {
                            val msg = if (removed) "$label removed from TV." else "$label updated on TV!"
                            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                        }
                        writer.println(RnaFreeAiRouter.buildAiManagementSnapshotJson(ctx).toString())
                    } else {
                        writer.println(JSONObject().put("status", "ERROR").toString())
                    }
                }

                "GET_AI_STATE" -> {
                    val ctx = appContextRef?.get()
                    if (ctx != null) {
                        writer.println(RnaFreeAiRouter.buildAiManagementSnapshotJson(ctx).toString())
                    } else {
                        writer.println(JSONObject().put("status", "ERROR").toString())
                    }
                }

                "MANAGE_AI_ACTION" -> {
                    val deviceId = req.optString("deviceId")
                    touchControllerActivity(deviceId, senderIp, "Manage AI")
                    val ctx = appContextRef?.get()
                    if (ctx != null) {
                        val updated = RnaFreeAiRouter.applyAiManagementAction(ctx, req)
                        writer.println(updated.toString())
                    } else {
                        writer.println(JSONObject().put("status", "ERROR").toString())
                    }
                }

                "ADB_BRIDGE_STATUS" -> {
                    val ctx = appContextRef?.get()
                    val snap = RnaAdbEngine.connectionState.value
                    val allowed = RnaAdbEngine.isMobileBridgeAllowed(ctx)
                    val connected = RnaAdbEngine.isConnected
                    writer.println(JSONObject().apply {
                        put("status", "OK")
                        put("bridgeAllowed", allowed)
                        put("tvAdbConnected", connected)
                        put("tvAdbHost", snap.host)
                        put("tvAdbPort", snap.port)
                        put("tvModel", android.os.Build.MODEL.orEmpty())
                        put("tvAndroidVersion", "Android ${android.os.Build.VERSION.RELEASE.orEmpty()} (API ${android.os.Build.VERSION.SDK_INT})")
                        put("message", snap.statusMessage)
                    }.toString())
                }

                "ADB_BRIDGE_EXEC" -> {
                    val ctx = appContextRef?.get()
                    val command = req.optString("command").trim()
                    if (!RnaAdbEngine.isMobileBridgeAllowed(ctx)) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "TV ADB Bridge is disabled in RNA ADB → Advanced on TV.")
                        }.toString())
                    } else if (!RnaAdbEngine.isConnected) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "RNA ADB on TV is not connected yet. Open the ADB app on TV or switch to Direct Phone ADB.")
                        }.toString())
                    } else {
                        val res = kotlinx.coroutines.runBlocking {
                            RnaAdbEngine.executeShell(command, timeoutMs = 25_000L)
                        }
                        writer.println(JSONObject().apply {
                            put("status", if (res.success) "OK" else "ERROR")
                            put("output", res.output)
                            put("error", res.error)
                        }.toString())
                    }
                }

                "ADB_BRIDGE_LIST_APPS" -> {
                    val ctx = appContextRef?.get()
                    val arr = JSONArray()
                    if (ctx != null) {
                        runCatching {
                            val pm = ctx.packageManager
                            @Suppress("DEPRECATION")
                            val pkgs = pm.getInstalledPackages(android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
                            pkgs.forEach { pkg ->
                                val ai = pkg.applicationInfo ?: return@forEach
                                val label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pkg.packageName)
                                val isSystem = (ai.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                                val vCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                    pkg.longVersionCode
                                } else {
                                    @Suppress("DEPRECATION")
                                    pkg.versionCode.toLong()
                                }
                                arr.put(JSONObject().apply {
                                    put("packageName", pkg.packageName)
                                    put("label", label)
                                    put("versionName", pkg.versionName.orEmpty())
                                    put("versionCode", vCode)
                                    put("isSystem", isSystem)
                                    put("isEnabled", ai.enabled)
                                })
                            }
                        }
                    }
                    writer.println(JSONObject().apply {
                        put("status", "OK")
                        put("apps", arr)
                    }.toString())
                }

                "ADB_BRIDGE_APP_ACTION" -> {
                    val ctx = appContextRef?.get()
                    val pkg = req.optString("packageName").trim()
                    val action = req.optString("action").trim().lowercase(java.util.Locale.US)
                    val isSystem = req.optBoolean("isSystem", false)
                    if (action == "launch" && pkg.isNotBlank()) {
                        executeRemoteCommandOnTv("LAUNCH_APP", pkg)
                        writer.println(JSONObject().apply {
                            put("status", "OK")
                            put("output", "Launched $pkg")
                        }.toString())
                    } else if (!RnaAdbEngine.isMobileBridgeAllowed(ctx) || !RnaAdbEngine.isConnected) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "ADB required for $action. Connect ADB on the 4th tab.")
                        }.toString())
                    } else {
                        val res = kotlinx.coroutines.runBlocking {
                            when (action) {
                                "disable" -> RnaAdbEngine.disablePackage(pkg)
                                "enable" -> RnaAdbEngine.enablePackage(pkg)
                                "uninstall" -> RnaAdbEngine.uninstallPackage(pkg, isSystem)
                                "force_stop" -> RnaAdbEngine.forceStopPackage(pkg)
                                "clear_cache" -> RnaAdbEngine.clearPackageCache(pkg)
                                "launch" -> RnaAdbEngine.launchPackage(pkg)
                                else -> AdbCommandResult(false, "", "Unknown app action: $action")
                            }
                        }
                        writer.println(JSONObject().apply {
                            put("status", if (res.success) "OK" else "ERROR")
                            put("output", res.output)
                            put("error", res.error)
                        }.toString())
                    }
                }

                "ADB_BRIDGE_SCREENSHOT" -> {
                    val ctx = appContextRef?.get()
                    if (ctx == null) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "RNA. TV is not active.")
                        }.toString())
                    } else {
                        client.soTimeout = 25_000
                        val png = kotlinx.coroutines.runBlocking {
                            com.frostysys.RnaScreenRecorderManager.captureUniversalScreenshotPng(
                                context = ctx,
                                allowProjectionFallback = true
                            )
                        }
                        if (png != null && png.isNotEmpty()) {
                            val b64 = Base64.encodeToString(png, Base64.NO_WRAP)
                            writer.println(JSONObject().apply {
                                put("status", "OK")
                                put("pngBase64", b64)
                            }.toString())
                        } else {
                            writer.println(JSONObject().apply {
                                put("status", "ERROR")
                                put("error", "Could not capture TV screenshot. Approve screen capture prompt on TV if shown.")
                            }.toString())
                        }
                    }
                }

                "ADB_BRIDGE_PUSH_FILE" -> {
                    val ctx = appContextRef?.get()
                    val rawName = req.optString("fileName").ifBlank { "rna_file_${System.currentTimeMillis()}" }
                    val safeName = rawName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
                    val totalSize = req.optLong("totalSize", 0L)
                    val autoInstallApk = req.optBoolean("autoInstallApk", false)
                    if (ctx == null || totalSize <= 0L || totalSize > 512L * 1024L * 1024L) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "Invalid file transfer parameters.")
                        }.toString())
                    } else {
                        client.soTimeout = 120_000
                        writer.println(JSONObject().apply { put("status", "READY") }.toString())
                        val dlDir = if (autoInstallApk) {
                            java.io.File(ctx.cacheDir, "adb_bridge_apks").apply { mkdirs() }
                        } else {
                            (android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                ?: java.io.File(ctx.filesDir, "received_files")).apply { mkdirs() }
                        }
                        val outFile = java.io.File(dlDir, safeName)
                        var received = 0L
                        val rawIn = client.getInputStream()
                        java.io.FileOutputStream(outFile).use { fos ->
                            val buf = ByteArray(32 * 1024)
                            while (received < totalSize) {
                                val toRead = minOf(buf.size.toLong(), totalSize - received).toInt()
                                val n = rawIn.read(buf, 0, toRead)
                                if (n <= 0) break
                                fos.write(buf, 0, n)
                                received += n
                            }
                            fos.flush()
                        }
                        if (received < totalSize) {
                            runCatching { outFile.delete() }
                            writer.println(JSONObject().apply {
                                put("status", "ERROR")
                                put("error", "Incomplete file transfer ($received / $totalSize bytes).")
                            }.toString())
                        } else if (autoInstallApk) {
                            val installRes = if (RnaAdbEngine.isConnected && RnaAdbEngine.isMobileBridgeAllowed(ctx)) {
                                kotlinx.coroutines.runBlocking { RnaAdbEngine.installApkFile(outFile) }
                            } else {
                                mainHandler.post {
                                    runCatching { promptInstallApkFile(ctx, outFile) }
                                }
                                AdbCommandResult(true, "Opened TV Package Installer for $safeName")
                            }
                            writer.println(JSONObject().apply {
                                put("status", if (installRes.success) "OK" else "ERROR")
                                put("output", installRes.output.ifBlank { "Installed $safeName" })
                                put("error", installRes.error)
                            }.toString())
                        } else {
                            mainHandler.post {
                                android.widget.Toast.makeText(
                                    ctx,
                                    "Received file from phone: Downloads/$safeName",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                            writer.println(JSONObject().apply {
                                put("status", "OK")
                                put("output", "Saved to TV Downloads/$safeName")
                            }.toString())
                        }
                    }
                }

                "ADB_BRIDGE_RECORD_START" -> {
                    val ctx = appContextRef?.get()
                    if (ctx == null) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "RNA. TV is not running.")
                        }.toString())
                    } else {
                        client.soTimeout = 30_000
                        val started = kotlinx.coroutines.runBlocking {
                            com.frostysys.RnaScreenRecorderManager.startRecordingAndAwaitStart(
                                context = ctx,
                                showTimerBadge = true
                            )
                        }
                        if (started) {
                            writer.println(JSONObject().apply {
                                put("status", "OK")
                                put("pid", "media_projection")
                                put("path", "media_projection")
                            }.toString())
                        } else {
                            writer.println(JSONObject().apply {
                                put("status", "ERROR")
                                put("error", "Approve the screen capture permission prompt on TV to start recording.")
                            }.toString())
                        }
                    }
                }

                "ADB_BRIDGE_RECORD_STOP_AND_PULL" -> {
                    val ctx = appContextRef?.get()
                    if (ctx == null) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("error", "RNA. TV is not running.")
                        }.toString())
                    } else {
                        client.soTimeout = 180_000
                        val tmpMp4 = kotlinx.coroutines.runBlocking {
                            com.frostysys.RnaScreenRecorderManager.stopRecordingAndAwaitFile(ctx)
                        }
                        if (tmpMp4 == null || !tmpMp4.exists() || tmpMp4.length() <= 0L) {
                            writer.println(JSONObject().apply {
                                put("status", "ERROR")
                                put("error", "Recording file was empty or unavailable.")
                            }.toString())
                        } else {
                            val totalLen = tmpMp4.length()
                            val fileName = "RNA_TV_Record_${System.currentTimeMillis()}.mp4"
                            val rawOut = client.getOutputStream()
                            val headerLine = JSONObject().apply {
                                put("status", "READY")
                                put("totalSize", totalLen)
                                put("fileName", fileName)
                            }.toString() + "\n"
                            rawOut.write(headerLine.toByteArray(Charsets.UTF_8))
                            rawOut.flush()

                            java.io.FileInputStream(tmpMp4).use { fis ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    val n = fis.read(buf)
                                    if (n <= 0) break
                                    rawOut.write(buf, 0, n)
                                }
                            }
                            rawOut.flush()
                            runCatching { tmpMp4.delete() }
                        }
                    }
                }

                "BEAM_CLIPBOARD" -> {
                    val deviceId = req.optString("deviceId")
                    val text = req.optString("text").trim()
                    val beamMode = req.optString("mode", "CLIPBOARD").uppercase(java.util.Locale.US)
                    touchControllerActivity(deviceId, senderIp, "Beam: $beamMode")
                    val ctx = appContextRef?.get()
                    if (ctx == null || text.isBlank()) {
                        writer.println(JSONObject().apply {
                            put("status", "ERROR")
                            put("message", "Empty content")
                        }.toString())
                    } else {
                        when (beamMode) {
                            "CLIPBOARD" -> {
                                mainHandler.post {
                                    runCatching {
                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("RNA Beam", text))
                                        android.widget.Toast.makeText(ctx, "Copied to TV clipboard", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                                writer.println(JSONObject().apply {
                                    put("status", "OK")
                                    put("message", "Copied to TV clipboard")
                                }.toString())
                            }
                            "TYPE" -> {
                                mainHandler.post {
                                    runCatching {
                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("RNA Beam", text))
                                    }
                                }
                                val injected = injectRemoteTextIfTextBoxOpen(text)
                                writer.println(JSONObject().apply {
                                    put("status", "OK")
                                    put("message", if (injected) "Typed on TV & copied" else "Copied to TV clipboard")
                                }.toString())
                            }
                            "OPEN_BROWSER" -> {
                                val normalized = normalizeBeamedBrowserUrl(text)
                                mainHandler.post {
                                    val opened = onRemoteOpenBrowserUrl != null
                                    onRemoteOpenBrowserUrl?.invoke(normalized)
                                    if (!opened) {
                                        ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
                                            .edit()
                                            .putString("pending_external_browser_url", normalized)
                                            .apply()
                                        runCatching {
                                            val intent = android.content.Intent(ctx, com.frostysys.MainActivity::class.java).apply {
                                                addFlags(
                                                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                                        android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                                        android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                                )
                                                putExtra(com.frostysys.MainActivity.EXTRA_OPEN_TV_LAUNCHER, true)
                                                putExtra(com.frostysys.MainActivity.EXTRA_OPEN_TV_BROWSER_URL, normalized)
                                            }
                                            ctx.startActivity(intent)
                                        }
                                    }
                                }
                                writer.println(JSONObject().apply {
                                    put("status", "OK")
                                    put("message", "Opened on TV Browser")
                                }.toString())
                            }
                            "DOWNLOAD" -> {
                                val dlUrl = normalizeBeamedDownloadUrl(text)
                                if (dlUrl == null) {
                                    writer.println(JSONObject().apply {
                                        put("status", "ERROR")
                                        put("message", "Enter an HTTP or HTTPS URL")
                                    }.toString())
                                } else {
                                    scope.launch(Dispatchers.IO) {
                                        val savedName = downloadBeamedUrlToTv(ctx, dlUrl)
                                        mainHandler.post {
                                            val toastText = if (savedName != null) {
                                                "Downloaded $savedName"
                                            } else {
                                                "Download failed"
                                            }
                                            android.widget.Toast.makeText(ctx, toastText, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    writer.println(JSONObject().apply {
                                        put("status", "OK")
                                        put("message", "Downloading on TV...")
                                    }.toString())
                                }
                            }
                            else -> {
                                writer.println(JSONObject().apply {
                                    put("status", "ERROR")
                                    put("message", "Unsupported mode")
                                }.toString())
                            }
                        }
                    }
                }

                "FIND_TV" -> {
                    val deviceId = req.optString("deviceId")
                    touchControllerActivity(deviceId, senderIp, "Find My TV Ping")
                    val ctx = appContextRef?.get()
                    playFindMyTvAlertOnTv(ctx)
                    writer.println(JSONObject().apply { put("status", "OK") }.toString())
                }

                "POLL_STATUS" -> {
                    val now = System.currentTimeMillis()
                    val ageMs = if (pendingFindPhoneTriggeredAtMs > 0L) (now - pendingFindPhoneTriggeredAtMs).coerceAtLeast(0L) else Long.MAX_VALUE
                    writer.println(JSONObject().apply {
                        put("status", "OK")
                        put("volumePercent", getTvCurrentVolumePercent())
                        put("findPhonePingId", if (ageMs <= 25_000L) pendingFindPhonePingId else "")
                        put("findPhoneAgeMs", ageMs)
                    }.toString())
                }

                "DISCONNECT" -> {
                    val deviceId = req.optString("deviceId")
                    disconnectController(deviceId)
                    writer.println(JSONObject().apply { put("status", "OK") }.toString())
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { client.close() }
        }
    }

    internal fun validatePinAndAssignSlot(
        pin: String,
        deviceId: String,
        deviceName: String,
        ipAddress: String,
        mode: RnaPhoneControllerMode,
        requireTvApproval: Boolean = true
    ): Int? {
        if (isPairingLockedOut(ipAddress)) return null
        refreshExpiredPinsIfNeeded()

        val cleanPin = pin.trim().uppercase(java.util.Locale.US)
        if (cleanPin.length != PAIRING_CODE_LENGTH) {
            recordFailedPairingAttempt(ipAddress)
            return null
        }

        val matchesSlot1 = RnaKeystoreCrypto.constantTimeEquals(cleanPin, _pinCodeSlot1.value)
        val matchesSlot2 = RnaKeystoreCrypto.constantTimeEquals(cleanPin, _pinCodeSlot2.value)
        if (!matchesSlot1 && !matchesSlot2) {
            recordFailedPairingAttempt(ipAddress)
            return null
        }

        val current = _connectedControllers.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.deviceId == deviceId }
        val targetSlot = when {
            existingIdx >= 0 -> current[existingIdx].slot
            current.size >= MAX_CONTROLLERS -> return null
            matchesSlot2 && current.none { it.slot == 2 } -> 2
            current.none { it.slot == 1 } -> 1
            current.none { it.slot == 2 } -> 2
            else -> return null
        }

        if (requireTvApproval && !awaitInteractiveTvApproval(deviceName, ipAddress, targetSlot)) {
            return null
        }

        resetFailedPairingAttempts(ipAddress)
        // Single-use code: immediately rotate after consumption
        if (matchesSlot2) {
            _pinCodeSlot2.value = generateSecurePairingCode(avoidPin = _pinCodeSlot2.value)
            pinSlot2GeneratedAtMs = System.currentTimeMillis()
        } else {
            _pinCodeSlot1.value = generateSecurePairingCode(avoidPin = _pinCodeSlot1.value)
            pinSlot1GeneratedAtMs = System.currentTimeMillis()
        }

        if (existingIdx >= 0) {
            current[existingIdx] = current[existingIdx].copy(
                deviceName = deviceName,
                ipAddress = ipAddress,
                mode = mode,
                lastActiveAt = System.currentTimeMillis()
            )
            _connectedControllers.value = current
            return targetSlot
        }

        current.add(
            ConnectedPhoneController(
                deviceId = deviceId,
                deviceName = deviceName,
                ipAddress = ipAddress,
                slot = targetSlot,
                mode = mode
            )
        )
        _connectedControllers.value = current.sortedBy { it.slot }
        notifyWebViewGamepadConnected(targetSlot, true)
        return targetSlot
    }

    internal fun assignOrReuseSlotForTrustedDevice(
        deviceId: String,
        deviceName: String,
        ipAddress: String,
        mode: RnaPhoneControllerMode
    ): Int? {
        val current = _connectedControllers.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.deviceId == deviceId }
        if (existingIdx >= 0) {
            val existing = current[existingIdx]
            current[existingIdx] = existing.copy(
                deviceName = deviceName,
                ipAddress = ipAddress,
                mode = mode,
                lastActiveAt = System.currentTimeMillis()
            )
            _connectedControllers.value = current
            notifyWebViewGamepadConnected(existing.slot, true)
            return existing.slot
        }

        if (current.size >= MAX_CONTROLLERS) return null
        val slot = if (current.none { it.slot == 1 }) 1 else 2
        current.add(
            ConnectedPhoneController(
                deviceId = deviceId,
                deviceName = deviceName,
                ipAddress = ipAddress,
                slot = slot,
                mode = mode
            )
        )
        _connectedControllers.value = current.sortedBy { it.slot }
        notifyWebViewGamepadConnected(slot, true)
        return slot
    }

    fun updateControllerNameAndMode(
        deviceId: String,
        deviceName: String,
        mode: RnaPhoneControllerMode
    ) {
        val current = _connectedControllers.value.toMutableList()
        val idx = current.indexOfFirst { it.deviceId == deviceId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(
                deviceName = deviceName.ifBlank { current[idx].deviceName }.take(24),
                mode = mode,
                lastActiveAt = System.currentTimeMillis()
            )
            _connectedControllers.value = current
        }
    }

    fun disconnectController(deviceId: String) {
        val current = _connectedControllers.value
        val removed = current.firstOrNull { it.deviceId == deviceId }
        _connectedControllers.value = current.filterNot { it.deviceId == deviceId }
        if (removed != null) {
            notifyWebViewGamepadConnected(removed.slot, false)
        }
    }

    internal fun touchControllerActivity(deviceId: String, ipAddress: String, summary: String) {
        _lastActionStatus.value = summary
        val current = _connectedControllers.value.toMutableList()
        val idx = current.indexOfFirst { it.deviceId == deviceId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(
                ipAddress = ipAddress,
                lastActiveAt = System.currentTimeMillis(),
                lastInputSummary = summary
            )
            _connectedControllers.value = current
        }
    }

    internal fun buildSuccessHandshakeJson(assignedSlot: Int, bearerToken: String? = null): JSONObject {
        val appsArr = JSONArray()
        exportedTvAppsCache.forEach { app ->
            appsArr.put(
                JSONObject().apply {
                    put("packageName", app.packageName)
                    put("title", app.title)
                    put("iconBase64", app.iconBase64)
                    put("isRnaWebApp", app.isRnaWebApp)
                }
            )
        }
        val currentVolumePercent = getTvCurrentVolumePercent()
        return JSONObject().apply {
            put("status", "OK")
            put("slot", assignedSlot)
            put("udpPort", UDP_PORT)
            put("volumePercent", currentVolumePercent)
            put("apps", appsArr)
            if (!bearerToken.isNullOrBlank()) {
                put("token", bearerToken)
            }
        }
    }

    internal fun getTvCurrentVolumePercent(): Int {
        val ctx = appContextRef?.get() ?: return 50
        return try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            ((cur.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
        } catch (_: Exception) {
            50
        }
    }

    internal fun saveTrustedController(deviceId: String, deviceName: String) {
        val ctx = appContextRef?.get() ?: return
        val prefs = ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val map = loadTrustedControllersMap(prefs).toMutableMap()
        map[deviceId] = deviceName
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(PREF_TRUSTED_CONTROLLERS_JSON, obj.toString()).apply()
    }

    internal fun issueAndStoreBearerToken(deviceId: String): String {
        val token = RnaKeystoreCrypto.generateBearerToken()
        activeSessionLanTokens[deviceId] = token
        val ctx = appContextRef?.get() ?: return token
        val prefs = ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val hashesMap = loadEncryptedJsonMap(ctx, prefs, PREF_PAIRED_TOKEN_HASHES_ENC).toMutableMap()
        hashesMap[deviceId] = RnaKeystoreCrypto.sha256Hex(token)
        val lanKeysMap = loadEncryptedJsonMap(ctx, prefs, PREF_ACTIVE_LAN_KEYS_ENC).toMutableMap()
        lanKeysMap[deviceId] = token
        val editor = prefs.edit()
        RnaKeystoreCrypto.putEncrypted(ctx, editor, PREF_PAIRED_TOKEN_HASHES_ENC, JSONObject(hashesMap as Map<*, *>).toString())
        RnaKeystoreCrypto.putEncrypted(ctx, editor, PREF_ACTIVE_LAN_KEYS_ENC, JSONObject(lanKeysMap as Map<*, *>).toString())
        editor.apply()
        return token
    }

    internal fun verifyBearerToken(rawToken: String?, deviceId: String? = null): Boolean {
        val token = rawToken?.trim().orEmpty()
        if (token.length < 24) return false
        val ctx = appContextRef?.get() ?: return false
        val prefs = ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val hashesMap = loadEncryptedJsonMap(ctx, prefs, PREF_PAIRED_TOKEN_HASHES_ENC)
        if (hashesMap.isEmpty()) return false
        val candidateHash = RnaKeystoreCrypto.sha256Hex(token)
        return if (!deviceId.isNullOrBlank()) {
            val expected = hashesMap[deviceId] ?: return false
            RnaKeystoreCrypto.constantTimeEquals(candidateHash, expected)
        } else {
            hashesMap.values.any { expected ->
                RnaKeystoreCrypto.constantTimeEquals(candidateHash, expected)
            }
        }
    }

    private fun getSessionLanToken(deviceId: String): String? {
        activeSessionLanTokens[deviceId]?.let { return it }
        val ctx = appContextRef?.get() ?: return null
        val prefs = ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val map = loadEncryptedJsonMap(ctx, prefs, PREF_ACTIVE_LAN_KEYS_ENC)
        val found = map[deviceId]
        if (!found.isNullOrBlank()) activeSessionLanTokens[deviceId] = found
        return found
    }

    fun revokeAllPairedDevices(context: Context? = null) {
        val ctx = context ?: appContextRef?.get()
        val prev = _connectedControllers.value
        _connectedControllers.value = emptyList()
        prev.forEach { notifyWebViewGamepadConnected(it.slot, false) }
        activeSessionLanTokens.clear()
        activeSessionIds.clear()
        lastSeenTcpSeq.clear()
        udpReplayWindows.clear()
        pendingApprovalDeferreds.values.forEach { it.complete(false) }
        pendingApprovalDeferreds.clear()
        _pendingPairingApproval.value = null
        resetFailedPairingAttempts(null)
        _pinCodeSlot1.value = generateSecurePairingCode()
        pinSlot1GeneratedAtMs = System.currentTimeMillis()
        _pinCodeSlot2.value = generateSecurePairingCode()
        pinSlot2GeneratedAtMs = System.currentTimeMillis()
        if (ctx != null) {
            ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(PREF_TRUSTED_CONTROLLERS_JSON)
                .remove(PREF_PAIRED_TOKEN_HASHES_ENC)
                .remove(PREF_ACTIVE_LAN_KEYS_ENC)
                .apply()
        }
        _lastActionStatus.value = "All paired devices revoked"
    }

    internal fun isTrustedController(deviceId: String): Boolean {
        if (deviceId.isBlank()) return false
        val ctx = appContextRef?.get() ?: return false
        val prefs = ctx.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        return loadTrustedControllersMap(prefs).containsKey(deviceId)
    }

    private fun loadEncryptedJsonMap(
        context: Context,
        prefs: SharedPreferences,
        key: String
    ): Map<String, String> {
        val raw = RnaKeystoreCrypto.getDecryptedOrMigrate(context, prefs, key)
        if (raw.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = obj.optString(k, "")
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun loadTrustedControllersMap(prefs: SharedPreferences): Map<String, String> {
        val raw = prefs.getString(PREF_TRUSTED_CONTROLLERS_JSON, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                out[k] = obj.optString(k, "RNA Phone")
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // TV REMOTE COMMAND EXECUTION (D-Pad, Volume Slider, Recents, Taskbar, AI, Apps)
    // ══════════════════════════════════════════════════════════════════════════════

    fun executeRemoteCommandOnTv(cmd: String, arg: String = "") {
        mainHandler.post {
            val ctx = appContextRef?.get()
            val fgAct = activeForegroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
            val service = RnaHomeInterceptorService.instance
            when (cmd) {
                "DPAD_UP" -> dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_UP)
                "DPAD_DOWN" -> dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_DOWN)
                "DPAD_LEFT" -> dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_LEFT)
                "DPAD_RIGHT" -> dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT)
                "DPAD_OK" -> dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_CENTER)
                "BACK" -> dispatchTvKeyCode(KeyEvent.KEYCODE_BACK)
                "HOME" -> {
                    KeyRemapperBridge.notifyNavigateToHomeTabInMainActivity()
                    if (fgAct != null && fgAct.javaClass.simpleName == "MainActivity") {
                        onRemoteNavigateHome?.invoke()
                    } else if (service != null) {
                        service.launchRnaTvHomeFromService()
                    } else {
                        onRemoteNavigateHome?.invoke()
                    }
                }
                "RECENT_APPS" -> {
                    if (fgAct != null && fgAct.javaClass.simpleName == "MainActivity") {
                        onRemoteOpenRecentApps?.invoke()
                    } else if (service != null) {
                        service.launchRecentAppsOverlayFromService()
                    } else {
                        onRemoteOpenRecentApps?.invoke()
                    }
                }
                "TASKBAR" -> {
                    if (fgAct != null && fgAct.javaClass.simpleName == "MainActivity") {
                        onRemoteOpenTaskbar?.invoke()
                    } else if (service != null) {
                        service.launchTaskbarOverlayFromService()
                    } else {
                        onRemoteOpenTaskbar?.invoke()
                    }
                }
                "RNA_AI_BAR" -> {
                    if (fgAct != null && fgAct.javaClass.simpleName == "MainActivity") {
                        onRemoteOpenAiBar?.invoke()
                    } else if (service != null) {
                        service.launchAiBarOverlayFromService()
                    } else {
                        onRemoteOpenAiBar?.invoke()
                    }
                }
                "SET_VOLUME" -> {
                    val pct = arg.toIntOrNull()?.coerceIn(0, 100) ?: return@post
                    if (ctx != null) {
                        try {
                            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val targetVol = ((pct / 100f) * max).toInt().coerceIn(0, max)
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, AudioManager.FLAG_SHOW_UI)
                        } catch (_: Exception) {
                        }
                    }
                }
                "LAUNCH_APP" -> {
                    if (arg.isNotBlank()) {
                        if (fgAct != null && fgAct.javaClass.simpleName == "MainActivity") {
                            onRemoteLaunchAppByPackage?.invoke(arg)
                        } else if (service != null && service.launchAppPackageFromService(arg)) {
                            // Launched directly from privileged AccessibilityService context over external app
                        } else {
                            onRemoteLaunchAppByPackage?.invoke(arg)
                        }
                    }
                }
            }
        }
    }

    internal fun handleTouchpadPacketOnTv(dx: Float, dy: Float, action: String) {
        val service = RnaHomeInterceptorService.instance
        if (service != null) {
            service.handleRemoteTouchpadInput(dx, dy, action)
            return
        }
        val act = activeForegroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
        val webView = activeWebViewRef?.get()
        mainHandler.post {
            if (action.equals("SCROLL_Y", ignoreCase = true) && webView != null) {
                webView.scrollBy(0, (-dy).toInt())
            } else if (action.equals("TAP", ignoreCase = true) && act != null) {
                dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_CENTER)
            }
        }
    }

    fun dismissFindTvAlert() {
        _findTvAlertMessage.value = null
    }

    fun triggerFindMyPhone() {
        pendingFindPhonePingId = UUID.randomUUID().toString()
        pendingFindPhoneTriggeredAtMs = System.currentTimeMillis()
        _lastActionStatus.value = "Pinging connected phone..."
    }

    internal fun playFindMyTvAlertOnTv(ctx: Context?) {
        _findTvAlertMessage.value = "Phone is pinging this TV"
        scope.launch(Dispatchers.IO) {
            runCatching {
                val tg = android.media.ToneGenerator(AudioManager.STREAM_ALARM, 95)
                try {
                    repeat(6) {
                        if (_findTvAlertMessage.value == null) return@repeat
                        tg.startTone(android.media.ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 450)
                        kotlinx.coroutines.delay(580L)
                    }
                } finally {
                    tg.release()
                }
            }
            kotlinx.coroutines.delay(1500L)
            if (_findTvAlertMessage.value != null) {
                _findTvAlertMessage.value = null
            }
        }
        if (ctx != null) {
            mainHandler.post {
                android.widget.Toast.makeText(ctx, "Find My TV Ping!", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    internal fun normalizeBeamedBrowserUrl(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) -> clean
            clean.contains(".") && !clean.contains(" ") -> "https://$clean"
            else -> "https://www.google.com/search?q=${android.net.Uri.encode(clean)}"
        }
    }

    internal fun normalizeBeamedDownloadUrl(raw: String): String? {
        val clean = raw.trim()
        return if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            clean
        } else {
            null
        }
    }

    internal fun downloadBeamedUrlToTv(ctx: Context, urlStr: String): String? {
        return try {
            val conn = (java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            conn.connect()
            val disp = conn.getHeaderField("Content-Disposition").orEmpty()
            val rawName = Regex("filename=\"?([^\";]+)\"?").find(disp)?.groupValues?.getOrNull(1)
                ?: android.net.Uri.parse(urlStr).lastPathSegment?.takeIf { it.isNotBlank() }
                ?: "rna_beam_${System.currentTimeMillis()}"
            val safeName = rawName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
            val dlDir = (android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                ?: java.io.File(ctx.filesDir, "received_files")).apply { mkdirs() }
            val outFile = java.io.File(dlDir, safeName)
            conn.inputStream.use { inp ->
                java.io.FileOutputStream(outFile).use { fos ->
                    inp.copyTo(fos, 16 * 1024)
                }
            }
            conn.disconnect()
            safeName
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Remaps a virtual keyCode into a real physical Android button press:
     * 1. If any RNA Activity (`MainActivity`, `WebContainerActivity`, `RnaAiActivity`, `RnaQuickOverlayActivity`,
     *    `RnaAssistantOverlayActivity`) is currently RESUMED in the foreground, dispatches genuine `KeyEvent`s
     *    directly to that foreground window (plus mapping Xbox A -> DPAD_CENTER and Xbox B/Select -> BACK).
     * 2. If an external Android app (YouTube, Netflix, Settings, games, etc.) is in the foreground,
     *    attempts low-level `InputManager.injectInputEvent` + background `input keyevent <keyCode>`, AND
     *    executes the real hardware action through `RnaHomeInterceptorService` (spatial focus search,
     *    `ACTION_FOCUS`/`ACTION_CLICK`, `GLOBAL_ACTION_BACK`, media keys, and gesture fallback).
     */
    private fun dispatchTvKeyCode(
        keyCode: Int,
        source: Int = InputDevice.SOURCE_DPAD or InputDevice.SOURCE_KEYBOARD,
        deviceId: Int = -1
    ) {
        val ctx = appContextRef?.get()
        val fgAct: Activity? = activeForegroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

        // 0. If user enabled ADB Remote Input OR an external app is in front while TV ADB is connected,
        //    inject genuine system-level `input keyevent` via ADB (works in ALL apps!).
        if (RnaAdbEngine.isConnected && (fgAct == null || RnaAdbEngine.isAdbRemoteInputEnabled(ctx))) {
            RnaAdbEngine.fireAndForgetShellAsync("input keyevent $keyCode")
            return
        }

        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, 0, deviceId, 0, KeyEvent.FLAG_FROM_SYSTEM, source)
        val up = KeyEvent(now, now + 18, KeyEvent.ACTION_UP, keyCode, 0, 0, deviceId, 0, KeyEvent.FLAG_FROM_SYSTEM, source)

        if (fgAct != null) {
            dispatchKeyPairToActivityWithRemoteFallback(fgAct, down, up)
            return
        }

        // External app (YouTube, Netflix, Settings, games, etc.) is in the foreground:
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            val backHandledByService = RnaHomeInterceptorService.instance
                ?.dispatchPhysicalKeyOrGamepadActionOverExternalApp(KeyEvent.KEYCODE_BACK) == true
            if (backHandledByService) return
            val ime = com.frostysys.RnaTvInputMethodService.instance
            val imeBound = ime != null && ime.hasActiveInputConnection() &&
                (ctx == null || com.frostysys.RnaTvInputMethodService.isDefaultSystemIme(ctx))
            if (imeBound && ime.injectTvRemoteKeyTap(KeyEvent.KEYCODE_BACK)) return
            injectInputEventViaInputManager(down)
            injectInputEventViaInputManager(up)
            dispatchShellInputKeyEventAsync(KeyEvent.KEYCODE_BACK)
            return
        }

        // 1. Only trust RNA Keyboard IME when it is actually the active default IME with a live InputConnection
        //    (otherwise an unbound IME would swallow the key and prevent Accessibility/ADB fallback).
        val ime = com.frostysys.RnaTvInputMethodService.instance
        val imeBound = ime != null && ime.hasActiveInputConnection() &&
            (ctx == null || com.frostysys.RnaTvInputMethodService.isDefaultSystemIme(ctx))
        val imeHandled = imeBound && ime.injectTvRemoteKeyTap(keyCode)

        // 2. Also attempt privileged InputManager hardware injection
        val imDown = injectInputEventViaInputManager(down)
        val imUp = injectInputEventViaInputManager(up)
        if (imeHandled || (imDown && imUp)) {
            return
        }

        // 3. Fallback when IME is inactive / not bound: Accessibility focus/click + ADB shell keyevent
        val handledByService = RnaHomeInterceptorService.instance
            ?.dispatchPhysicalKeyOrGamepadActionOverExternalApp(keyCode) == true
        if (!handledByService) {
            val cmdName = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> "d-pad.up"
                KeyEvent.KEYCODE_DPAD_DOWN -> "d-pad.down"
                KeyEvent.KEYCODE_DPAD_LEFT -> "d-pad.left"
                KeyEvent.KEYCODE_DPAD_RIGHT -> "d-pad.right"
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A -> "d-pad.ok"
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_SELECT -> "d-pad.back"
                KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_BUTTON_MODE -> "d-pad.home"
                else -> ""
            }
            if (cmdName.isNotEmpty()) {
                RnaAutonomousAgentController.onPerformGlobalKeyOrAction?.invoke(cmdName)
            }
        }
        dispatchShellInputKeyEventAsync(keyCode)
    }

    private fun dispatchKeyPairToActivityWithRemoteFallback(
        act: Activity,
        down: KeyEvent,
        up: KeyEvent
    ) {
        runCatching {
            val handledDown = act.window?.superDispatchKeyEvent(down) ?: false
            if (!handledDown) {
                act.dispatchKeyEvent(down)
            }
            val handledUp = act.window?.superDispatchKeyEvent(up) ?: false
            if (!handledUp) {
                act.dispatchKeyEvent(up)
            }

            // Also remap Xbox gamepad buttons to real Android remote buttons when inside standard UI views
            val mappedRemoteKey = when (down.keyCode) {
                KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1 -> KeyEvent.KEYCODE_DPAD_CENTER
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_2, KeyEvent.KEYCODE_BUTTON_SELECT -> KeyEvent.KEYCODE_BACK
                else -> null
            }
            if (mappedRemoteKey != null && !handledDown) {
                val now = SystemClock.uptimeMillis()
                val rDown = KeyEvent(now, now, KeyEvent.ACTION_DOWN, mappedRemoteKey, 0, 0, down.deviceId, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_DPAD)
                val rUp = KeyEvent(now, now + 15, KeyEvent.ACTION_UP, mappedRemoteKey, 0, 0, up.deviceId, 0, KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_DPAD)
                val rHandledDown = act.window?.superDispatchKeyEvent(rDown) ?: false
                if (!rHandledDown) act.dispatchKeyEvent(rDown)
                val rHandledUp = act.window?.superDispatchKeyEvent(rUp) ?: false
                if (!rHandledUp) act.dispatchKeyEvent(rUp)
            }
        }
    }

    private fun injectInputEventViaInputManager(event: android.view.InputEvent): Boolean {
        return try {
            val imClass = Class.forName("android.hardware.input.InputManager")
            val getInstance = imClass.getMethod("getInstance")
            val im = getInstance.invoke(null) ?: return false
            val injectMethod = imClass.getMethod("injectInputEvent", android.view.InputEvent::class.java, Int::class.javaPrimitiveType)
            injectMethod.invoke(im, event, 0) as? Boolean ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun dispatchShellInputKeyEventAsync(keyCode: Int) {
        // Strict numeric KeyEvent range check; never interpolate arbitrary strings into shell
        if (keyCode !in 1..300) return
        val now = SystemClock.uptimeMillis()
        val down = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val up = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
        if (injectInputEventViaInputManager(down) && injectInputEventViaInputManager(up)) {
            return
        }
        scope.launch {
            if (RnaAdbEngine.isConnected) {
                RnaAdbEngine.executeShell("input keyevent $keyCode", timeoutMs = 4_000L)
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // KEYBOARD TEXT INJECTION (ONLY WHEN AN OPEN TEXT BOX IS DETECTED ON TV)
    // ══════════════════════════════════════════════════════════════════════════════

    fun injectRemoteTextIfTextBoxOpen(text: String): Boolean {
        if (text.isEmpty()) return false
        val ctx = appContextRef?.get()
        if (RnaAdbEngine.isAdbKeyboardImeEnabled(ctx) && RnaAdbEngine.isConnected) {
            scope.launch { RnaAdbEngine.sendInputText(text) }
            return true
        }
        var wasHandled = false
        mainHandler.post {
            // 0. Check if RNA Keyboard IME has an active input connection
            if (com.frostysys.RnaTvInputMethodService.instance?.commitRemoteText(text) == true) {
                wasHandled = true
                return@post
            }

            // 1. Check if a Compose text field inside RNA (e.g., Search / RNA AI) is actively focused
            val composeHandled = onRemoteInjectComposeText?.invoke(text) == true
            if (composeHandled) {
                wasHandled = true
                return@post
            }

            // 2. Check if an Android Accessibility editable node is focused
            val accTyped = RnaAutonomousAgentController.onPerformAccessibilityType?.invoke(text) == true
            if (accTyped) {
                wasHandled = true
                return@post
            }

            // 3. Check if an HTML <input>, <textarea>, or contentEditable is focused inside the active TV Browser WebView
            val webView = activeWebViewRef?.get()
            if (webView != null) {
                val escaped = JSONObject.quote(text)
                val js = """
                    (function() {
                        var el = document.activeElement;
                        if (!el) return false;
                        var tag = (el.tagName || '').toLowerCase();
                        var isInput = (tag === 'input' || tag === 'textarea' || el.isContentEditable);
                        if (!isInput) return false;
                        if (el.isContentEditable) {
                            el.textContent = $escaped;
                        } else {
                            var nativeInputValueSetter = Object.getOwnPropertyDescriptor(
                                tag === 'textarea' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype,
                                'value'
                            );
                            if (nativeInputValueSetter && nativeInputValueSetter.set) {
                                nativeInputValueSetter.set.call(el, $escaped);
                            } else {
                                el.value = $escaped;
                            }
                            el.dispatchEvent(new Event('input', { bubbles: true }));
                            el.dispatchEvent(new Event('change', { bubbles: true }));
                        }
                        return true;
                    })();
                """.trimIndent()
                webView.evaluateJavascript(js, null)
                wasHandled = true
            }
            // If no text box is detected as open on TV, text is ignored per user specification!
        }
        return true
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // ANDROID XBOX CONTROLLER SPOOFER (PLAYER 1 = DEVICE 1001, PLAYER 2 = DEVICE 1002)
    // ══════════════════════════════════════════════════════════════════════════════

    private fun dispatchPpssppKeyActionOnTv(
        keyCode: Int,
        isDown: Boolean,
        now: Long,
        ctx: Context?,
        fgAct: Activity?,
        ime: com.frostysys.RnaTvInputMethodService?
    ) {
        val action = if (isDown) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
        val downTime = if (isDown) {
            ppssppKeyDownTimes[keyCode] = now
            now
        } else {
            ppssppKeyDownTimes.remove(keyCode) ?: now
        }
        val isDpad = keyCode == KeyEvent.KEYCODE_DPAD_UP ||
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
        val source = if (isDpad) {
            InputDevice.SOURCE_DPAD or InputDevice.SOURCE_KEYBOARD
        } else {
            InputDevice.SOURCE_KEYBOARD
        }

        // Always emit with KeyCharacterMap.VIRTUAL_KEYBOARD (-1) and virtual keyboard flags
        // so PPSSPP's Control Mapping & games see authentic remappable KBD_* signals
        // (kbd.Up, kbd.Down, kbd.Left, kbd.Right, kbd.Z, kbd.X, kbd.A, kbd.S, kbd.Q, kbd.W, etc.).
        val keyEvent = KeyEvent(
            downTime,
            now,
            action,
            keyCode,
            0,
            0,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE,
            source
        )

        if (fgAct != null) {
            runCatching {
                val handled = fgAct.window?.superDispatchKeyEvent(keyEvent) ?: false
                if (!handled) {
                    fgAct.dispatchKeyEvent(keyEvent)
                }
            }
        } else {
            // Deliver a clean, holdable ACTION_DOWN / ACTION_UP virtual-keyboard KeyEvent to PPSSPP.
            // Never trigger AccessibilityService Back/Click/Scroll so Circle/Select/L/R never exit PPSSPP.
            val imeHandled = ime?.injectHardwareKeyAction(
                keyCode = keyCode,
                isDown = isDown,
                isGamepad = false,
                bypassImeToggle = true
            ) == true
            val imeBound = ime != null &&
                ime.hasActiveInputConnection() &&
                (ctx == null || com.frostysys.RnaTvInputMethodService.isDefaultSystemIme(ctx))
            injectInputEventViaInputManager(keyEvent)
            if (isDown && (!imeHandled || !imeBound)) {
                dispatchShellInputKeyEventAsync(keyCode)
            }
        }
    }

    fun dispatchSpoofedXboxGamepadFrameOnTv(rawFrame: XboxGamepadFrame) {
        val slot = rawFrame.slot.coerceIn(1, 2)
        // Ensure analog triggers LT/RT also set BIT_LT (KEYCODE_BUTTON_L2) and BIT_RT (KEYCODE_BUTTON_R2)
        var effectiveMask = rawFrame.buttonBitmask
        if (rawFrame.axisLTrigger > 0.45f) {
            effectiveMask = effectiveMask or (1 shl XboxButtonBits.BIT_LT)
        }
        if (rawFrame.axisRTrigger > 0.45f) {
            effectiveMask = effectiveMask or (1 shl XboxButtonBits.BIT_RT)
        }
        val newFrame = rawFrame.copy(slot = slot, buttonBitmask = effectiveMask)

        if (slot == 1) {
            _gamepadStateSlot1.value = newFrame
        } else {
            _gamepadStateSlot2.value = newFrame
        }

        val prevFrame = previousSlotFrames.put(slot, newFrame) ?: XboxGamepadFrame(slot = slot)
        val spoofedDeviceId = if (slot == 1) SPOOFED_XBOX_DEVICE_ID_SLOT_1 else SPOOFED_XBOX_DEVICE_ID_SLOT_2

        mainHandler.post {
            val ctx = appContextRef?.get()
            val fgAct = activeForegroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
            val service = RnaHomeInterceptorService.instance
            val ime = com.frostysys.RnaTvInputMethodService.instance
            val now = SystemClock.uptimeMillis()
            val customOverrides = if (prevFrame.isPpssppMode || newFrame.isPpssppMode) {
                RnaKeyLinksRegistry.getCustomOverrides(ctx)
            } else {
                emptyMap()
            }

            // If user just toggled PPSSPP mode OFF, cleanly stop proportional pulse and release held keys
            if (prevFrame.isPpssppMode && !newFrame.isPpssppMode) {
                stopPpssppProportionalPulse(slot)
                val oldAnalogMask = previousPpssppAnalogMask.remove(slot) ?: 0
                for (dirIdx in XboxButtonBits.ppssppAnalogDirKeyCodes.indices) {
                    if ((oldAnalogMask and (1 shl dirIdx)) != 0) {
                        dispatchPpssppKeyActionOnTv(
                            keyCode = XboxButtonBits.ppssppAnalogDirKeyCodes[dirIdx],
                            isDown = false,
                            now = now,
                            ctx = ctx,
                            fgAct = fgAct,
                            ime = ime
                        )
                    }
                }
                val oldRightAnalogMask = previousPpssppRightAnalogMask.remove(slot) ?: 0
                for (dirIdx in XboxButtonBits.ppssppRightAnalogDirKeyCodes.indices) {
                    if ((oldRightAnalogMask and (1 shl dirIdx)) != 0) {
                        dispatchPpssppKeyActionOnTv(
                            keyCode = XboxButtonBits.ppssppRightAnalogDirKeyCodes[dirIdx],
                            isDown = false,
                            now = now,
                            ctx = ctx,
                            fgAct = fgAct,
                            ime = ime
                        )
                    }
                }
                for ((bitIndex, defaultPpssppKeyCode) in XboxButtonBits.bitToPpssppKeyCode) {
                    if (bitIndex != XboxButtonBits.BIT_MODE && prevFrame.isButtonDown(bitIndex)) {
                        val keyCode = customOverrides[bitIndex] ?: defaultPpssppKeyCode
                        dispatchPpssppKeyActionOnTv(
                            keyCode = keyCode,
                            isDown = false,
                            now = now,
                            ctx = ctx,
                            fgAct = fgAct,
                            ime = ime
                        )
                    }
                }
            }

            if (newFrame.isPpssppMode) {
                // ── DEDICATED PPSSPP KBD_* PIPELINE (BOTH XBOX + PSP LAYOUTS) ──
                // 1. Diff all 17 buttons and emit a clean, holdable VIRTUAL_KEYBOARD KBD_* keycode per button
                for ((bitIndex, defaultPpssppKeyCode) in XboxButtonBits.bitToPpssppKeyCode) {
                    val wasDown = prevFrame.isPpssppMode && prevFrame.isButtonDown(bitIndex)
                    val isDown = newFrame.isButtonDown(bitIndex)
                    if (wasDown != isDown) {
                        if (bitIndex == XboxButtonBits.BIT_MODE) {
                            if (isDown) {
                                KeyRemapperBridge.notifyNavigateToHomeTabInMainActivity()
                                if (fgAct != null && fgAct.javaClass.simpleName == "MainActivity") {
                                    onRemoteNavigateHome?.invoke()
                                } else if (service != null) {
                                    service.launchRnaTvHomeFromService()
                                } else {
                                    onRemoteNavigateHome?.invoke()
                                }
                            }
                            continue
                        }
                        val keyCode = customOverrides[bitIndex] ?: defaultPpssppKeyCode
                        dispatchPpssppKeyActionOnTv(
                            keyCode = keyCode,
                            isDown = isDown,
                            now = now,
                            ctx = ctx,
                            fgAct = fgAct,
                            ime = ime
                        )
                    }
                }

                // 2. Map Left Analog Stick / PSP Nub smoothly to PPSSPP's Analog Stick KBD keys (I=Up, K=Down, J=Left, L=Right)
                if (newFrame.proportionalAnalog) {
                    updatePpssppProportionalAnalogState(slot, newFrame.axisX, newFrame.axisY)
                } else {
                    stopPpssppProportionalPulse(slot)
                    val prevAnalogMask = previousPpssppAnalogMask[slot] ?: 0
                    val upActive = if ((prevAnalogMask and 1) != 0) newFrame.axisY < -0.17f else newFrame.axisY <= -0.26f
                    val downActive = if ((prevAnalogMask and 2) != 0) newFrame.axisY > 0.17f else newFrame.axisY >= 0.26f
                    val leftActive = if ((prevAnalogMask and 4) != 0) newFrame.axisX < -0.17f else newFrame.axisX <= -0.26f
                    val rightActive = if ((prevAnalogMask and 8) != 0) newFrame.axisX > 0.17f else newFrame.axisX >= 0.26f

                    val nextAnalogMask =
                        (if (upActive) 1 else 0) or
                        (if (downActive) 2 else 0) or
                        (if (leftActive) 4 else 0) or
                        (if (rightActive) 8 else 0)

                    applyPpssppAnalogMaskDiff(slot, nextAnalogMask, now, ctx, fgAct, ime)
                }

                // 3. Map Right Analog Stick (CAM in Xbox layout) to clean remappable KBD Numpad keys (8/2/4/6)
                val prevRightMask = previousPpssppRightAnalogMask[slot] ?: 0
                val rUpActive = if ((prevRightMask and 1) != 0) newFrame.axisRZ < -0.17f else newFrame.axisRZ <= -0.26f
                val rDownActive = if ((prevRightMask and 2) != 0) newFrame.axisRZ > 0.17f else newFrame.axisRZ >= 0.26f
                val rLeftActive = if ((prevRightMask and 4) != 0) newFrame.axisZ < -0.17f else newFrame.axisZ <= -0.26f
                val rRightActive = if ((prevRightMask and 8) != 0) newFrame.axisZ > 0.17f else newFrame.axisZ >= 0.26f

                val nextRightMask =
                    (if (rUpActive) 1 else 0) or
                    (if (rDownActive) 2 else 0) or
                    (if (rLeftActive) 4 else 0) or
                    (if (rRightActive) 8 else 0)

                if (nextRightMask != prevRightMask) {
                    previousPpssppRightAnalogMask[slot] = nextRightMask
                    for (dirIdx in XboxButtonBits.ppssppRightAnalogDirKeyCodes.indices) {
                        val bit = 1 shl dirIdx
                        val wasDirDown = (prevRightMask and bit) != 0
                        val isDirDown = (nextRightMask and bit) != 0
                        if (wasDirDown != isDirDown) {
                            dispatchPpssppKeyActionOnTv(
                                keyCode = XboxButtonBits.ppssppRightAnalogDirKeyCodes[dirIdx],
                                isDown = isDirDown,
                                now = now,
                                ctx = ctx,
                                fgAct = fgAct,
                                ime = ime
                            )
                        }
                    }
                }
            } else {
                // ── STANDARD XBOX WIRELESS CONTROLLER PIPELINE ──
                // 1. Diff all 17 Xbox buttons and emit BOTH their custom/Xbox keycode AND generic BUTTON_1..16 keycode
                for ((bitIndex, defaultKeyCode) in XboxButtonBits.bitToKeyCode) {
                    val wasDown = !prevFrame.isPpssppMode && prevFrame.isButtonDown(bitIndex)
                    val isDown = newFrame.isButtonDown(bitIndex)
                    if (wasDown != isDown) {
                        val action = if (isDown) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP

                        if (defaultKeyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
                            if (isDown) {
                                KeyRemapperBridge.notifyNavigateToHomeTabInMainActivity()
                                if (fgAct != null && fgAct.javaClass.simpleName == "MainActivity") {
                                    onRemoteNavigateHome?.invoke()
                                } else if (service != null) {
                                    service.launchRnaTvHomeFromService()
                                } else {
                                    onRemoteNavigateHome?.invoke()
                                }
                            }
                            continue
                        }

                        val effectiveKeyCodes = RnaKeyLinksRegistry.getEffectiveKeyCodesForBit(ctx, bitIndex)
                        for (keyCode in effectiveKeyCodes) {
                            val source = if (keyCode in listOf(
                                    KeyEvent.KEYCODE_DPAD_UP,
                                    KeyEvent.KEYCODE_DPAD_DOWN,
                                    KeyEvent.KEYCODE_DPAD_LEFT,
                                    KeyEvent.KEYCODE_DPAD_RIGHT
                                )
                            ) {
                                InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD or InputDevice.SOURCE_JOYSTICK
                            } else {
                                InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK or InputDevice.SOURCE_KEYBOARD
                            }

                            val keyEvent = KeyEvent(
                                now,
                                now,
                                action,
                                keyCode,
                                0,
                                0,
                                spoofedDeviceId,
                                0,
                                KeyEvent.FLAG_FROM_SYSTEM,
                                source
                            )

                            if (fgAct != null) {
                                runCatching {
                                    val handled = fgAct.window?.superDispatchKeyEvent(keyEvent) ?: false
                                    if (!handled) {
                                        fgAct.dispatchKeyEvent(keyEvent)
                                    }
                                    // Also remap primary Xbox A/B buttons to Android TV remote buttons for UI navigation
                                    if (keyCode == effectiveKeyCodes.first()) {
                                        val mappedRemoteKey = when (defaultKeyCode) {
                                            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_DPAD_CENTER
                                            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_SELECT -> KeyEvent.KEYCODE_BACK
                                            else -> null
                                        }
                                        if (mappedRemoteKey != null && !handled) {
                                            val remoteEv = KeyEvent(
                                                now,
                                                now,
                                                action,
                                                mappedRemoteKey,
                                                0,
                                                0,
                                                spoofedDeviceId,
                                                0,
                                                KeyEvent.FLAG_FROM_SYSTEM,
                                                InputDevice.SOURCE_DPAD
                                            )
                                            val rHandled = fgAct.window?.superDispatchKeyEvent(remoteEv) ?: false
                                            if (!rHandled) {
                                                fgAct.dispatchKeyEvent(remoteEv)
                                            }
                                        }
                                    }
                                }
                            } else {
                                // External app (RetroArch, TV Quick Actions Pro, YouTube, etc.):
                                // 1. Optional Keyboard IME hardware KeyEvent injection (when enabled in Control Panel / Key Link Editor)
                                if (isDown) {
                                    ime?.injectHardwareKeyEvent(keyCode, isGamepad = true)
                                }
                                // 2. Low-level InputManager + shell keyevent injection
                                injectInputEventViaInputManager(keyEvent)
                                if (isDown) {
                                    dispatchShellInputKeyEventAsync(keyCode)
                                }
                                // 3. Execute universal AccessibilityService action once per button press (on the primary keycode)
                                if (isDown && keyCode == effectiveKeyCodes.first()) {
                                    service?.dispatchPhysicalKeyOrGamepadActionOverExternalApp(defaultKeyCode)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Dispatch genuine Android Joystick MotionEvent when any Analog Stick, Trigger, or Hat Axis changes
            val axesChanged = abs(newFrame.axisX - prevFrame.axisX) > 0.005f ||
                abs(newFrame.axisY - prevFrame.axisY) > 0.005f ||
                abs(newFrame.axisZ - prevFrame.axisZ) > 0.005f ||
                abs(newFrame.axisRZ - prevFrame.axisRZ) > 0.005f ||
                abs(newFrame.axisLTrigger - prevFrame.axisLTrigger) > 0.005f ||
                abs(newFrame.axisRTrigger - prevFrame.axisRTrigger) > 0.005f ||
                abs(newFrame.axisHatX - prevFrame.axisHatX) > 0.005f ||
                abs(newFrame.axisHatY - prevFrame.axisHatY) > 0.005f

            if (axesChanged) {
                val props = arrayOf(
                    MotionEvent.PointerProperties().apply {
                        id = 0
                        toolType = MotionEvent.TOOL_TYPE_UNKNOWN
                    }
                )
                val coords = arrayOf(
                    MotionEvent.PointerCoords().apply {
                        x = newFrame.axisX
                        y = newFrame.axisY
                        setAxisValue(MotionEvent.AXIS_X, newFrame.axisX)
                        setAxisValue(MotionEvent.AXIS_Y, newFrame.axisY)
                        setAxisValue(MotionEvent.AXIS_Z, newFrame.axisZ)
                        setAxisValue(MotionEvent.AXIS_RZ, newFrame.axisRZ)
                        setAxisValue(MotionEvent.AXIS_LTRIGGER, newFrame.axisLTrigger)
                        setAxisValue(MotionEvent.AXIS_RTRIGGER, newFrame.axisRTrigger)
                        setAxisValue(MotionEvent.AXIS_HAT_X, newFrame.axisHatX)
                        setAxisValue(MotionEvent.AXIS_HAT_Y, newFrame.axisHatY)
                    }
                )
                val motionEvent = MotionEvent.obtain(
                    now,
                    now,
                    MotionEvent.ACTION_MOVE,
                    1,
                    props,
                    coords,
                    0,
                    0,
                    1.0f,
                    1.0f,
                    spoofedDeviceId,
                    0,
                    InputDevice.SOURCE_JOYSTICK or InputDevice.SOURCE_GAMEPAD,
                    0
                )
                if (fgAct != null) {
                    runCatching {
                        val handled = fgAct.window?.superDispatchGenericMotionEvent(motionEvent) ?: false
                        if (!handled) {
                            fgAct.dispatchGenericMotionEvent(motionEvent)
                        }
                    }
                } else if (!newFrame.isPpssppMode) {
                    // In PPSSPP mode, keep external input purely on clean KBD_* virtual keyboard signals
                    // so PPSSPP Control Mapping never clashes with spoofed joystick device IDs.
                    injectInputEventViaInputManager(motionEvent)
                }
                motionEvent.recycle()

                // Only run Android UI D-Pad tap navigation & Accessibility scroll in standard Xbox mode
                // (never in PPSSPP mode where L-Stick maps cleanly to held PSP analog keys I/J/K/L).
                if (!newFrame.isPpssppMode) {
                    val lastNav = lastAnalogNavTimestamp[slot] ?: 0L
                    if (now - lastNav > 190L) {
                        when {
                            newFrame.axisY < -0.52f || newFrame.axisHatY < -0.5f -> {
                                lastAnalogNavTimestamp[slot] = now
                                dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_UP, InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD, spoofedDeviceId)
                            }
                            newFrame.axisY > 0.52f || newFrame.axisHatY > 0.5f -> {
                                lastAnalogNavTimestamp[slot] = now
                                dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_DOWN, InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD, spoofedDeviceId)
                            }
                            newFrame.axisX < -0.52f || newFrame.axisHatX < -0.5f -> {
                                lastAnalogNavTimestamp[slot] = now
                                dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_LEFT, InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD, spoofedDeviceId)
                            }
                            newFrame.axisX > 0.52f || newFrame.axisHatX > 0.5f -> {
                                lastAnalogNavTimestamp[slot] = now
                                dispatchTvKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT, InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_DPAD, spoofedDeviceId)
                            }
                            fgAct == null && (abs(newFrame.axisZ) > 0.45f || abs(newFrame.axisRZ) > 0.45f) -> {
                                lastAnalogNavTimestamp[slot] = now
                                service?.dispatchAnalogStickOverExternalApp(
                                    newFrame.axisX,
                                    newFrame.axisY,
                                    newFrame.axisZ,
                                    newFrame.axisRZ
                                )
                            }
                        }
                    }
                }
            }

            // 3. Sync both Xbox Controllers into the active WebView's W3C navigator.getGamepads() API
            syncXboxGamepadFrameToWebView(newFrame)
        }
    }

    private fun notifyWebViewGamepadConnected(slot: Int, connected: Boolean) {
        mainHandler.post {
            val wv = activeWebViewRef?.get() ?: return@post
            val idx = (slot - 1).coerceIn(0, 1)
            val js = """
                (function() {
                    if (window.__rnaUpdateGamepadConnection) {
                        window.__rnaUpdateGamepadConnection($idx, $connected);
                    }
                })();
            """.trimIndent()
            runCatching { wv.evaluateJavascript(js, null) }
        }
    }

    private fun syncXboxGamepadFrameToWebView(frame: XboxGamepadFrame) {
        val wv = activeWebViewRef?.get() ?: return
        val idx = (frame.slot - 1).coerceIn(0, 1)
        val js = """
            (function() {
                if (window.__rnaUpdateXboxFrame) {
                    window.__rnaUpdateXboxFrame(
                        $idx,
                        ${frame.buttonBitmask},
                        ${frame.axisX},
                        ${frame.axisY},
                        ${frame.axisZ},
                        ${frame.axisRZ},
                        ${frame.axisLTrigger},
                        ${frame.axisRTrigger},
                        ${frame.axisHatX},
                        ${frame.axisHatY}
                    );
                }
            })();
        """.trimIndent()
        runCatching { wv.evaluateJavascript(js, null) }
    }

    /**
     * JavaScript injected into TvBrowserTab & WebContainerActivity so HTML5 / Cloud Gaming / 2-Player Web Games
     * immediately recognize 1 or 2 physical Microsoft Xbox Wireless Controllers (`Vendor: 045e Product: 02fd`).
     */
    fun buildXboxGamepadSpoofJs(): String {
        return """
            (function() {
                if (window.__rnaXboxGamepadSpooferInstalled) return;
                window.__rnaXboxGamepadSpooferInstalled = true;

                function createVirtualXboxPad(index) {
                    var btns = [];
                    for (var i = 0; i < 17; i++) {
                        btns.push({ pressed: false, touched: false, value: 0.0 });
                    }
                    return {
                        id: index === 0
                            ? "Xbox Wireless Controller (STANDARD GAMEPAD Vendor: 045e Product: 02fd)"
                            : "Xbox Wireless Controller #2 (STANDARD GAMEPAD Vendor: 045e Product: 02fd)",
                        index: index,
                        connected: false,
                        timestamp: performance.now(),
                        mapping: "standard",
                        axes: [0.0, 0.0, 0.0, 0.0],
                        buttons: btns
                    };
                }

                var virtualPads = [createVirtualXboxPad(0), createVirtualXboxPad(1)];

                window.__rnaUpdateGamepadConnection = function(index, isConnected) {
                    var pad = virtualPads[index];
                    if (!pad) return;
                    var changed = (pad.connected !== isConnected);
                    pad.connected = isConnected;
                    pad.timestamp = performance.now();
                    if (changed) {
                        try {
                            var ev = new Event(isConnected ? 'gamepadconnected' : 'gamepaddisconnected');
                            ev.gamepad = pad;
                            window.dispatchEvent(ev);
                        } catch (e) {}
                    }
                };

                window.__rnaUpdateXboxFrame = function(index, mask, lx, ly, rx, ry, lt, rt, hatX, hatY) {
                    var pad = virtualPads[index];
                    if (!pad) return;
                    if (!pad.connected) {
                        window.__rnaUpdateGamepadConnection(index, true);
                    }
                    pad.timestamp = performance.now();
                    pad.axes[0] = lx;
                    pad.axes[1] = ly;
                    pad.axes[2] = rx;
                    pad.axes[3] = ry;

                    function setBtn(btnIdx, pressed, val) {
                        pad.buttons[btnIdx].pressed = pressed;
                        pad.buttons[btnIdx].touched = pressed;
                        pad.buttons[btnIdx].value = val !== undefined ? val : (pressed ? 1.0 : 0.0);
                    }

                    setBtn(0, (mask & (1 << 0)) !== 0); // A
                    setBtn(1, (mask & (1 << 1)) !== 0); // B
                    setBtn(2, (mask & (1 << 2)) !== 0); // X
                    setBtn(3, (mask & (1 << 3)) !== 0); // Y
                    setBtn(4, (mask & (1 << 4)) !== 0); // LB
                    setBtn(5, (mask & (1 << 5)) !== 0); // RB
                    setBtn(6, lt > 0.15, lt);           // LT Analog
                    setBtn(7, rt > 0.15, rt);           // RT Analog
                    setBtn(8, (mask & (1 << 9)) !== 0); // Back / View (SELECT)
                    setBtn(9, (mask & (1 << 8)) !== 0); // Start / Menu
                    setBtn(10, (mask & (1 << 6)) !== 0); // L3 (THUMBL)
                    setBtn(11, (mask & (1 << 7)) !== 0); // R3 (THUMBR)
                    setBtn(12, (mask & (1 << 11)) !== 0 || hatY < -0.5); // D-Pad Up
                    setBtn(13, (mask & (1 << 12)) !== 0 || hatY > 0.5);  // D-Pad Down
                    setBtn(14, (mask & (1 << 13)) !== 0 || hatX < -0.5); // D-Pad Left
                    setBtn(15, (mask & (1 << 14)) !== 0 || hatX > 0.5);  // D-Pad Right
                    setBtn(16, (mask & (1 << 10)) !== 0); // Guide (RNA Button)
                };

                var origGetGamepads = navigator.getGamepads ? navigator.getGamepads.bind(navigator) : null;
                navigator.getGamepads = function() {
                    var nativePads = origGetGamepads ? Array.from(origGetGamepads() || []) : [];
                    var out = [null, null, null, null];
                    if (virtualPads[0].connected) out[0] = virtualPads[0];
                    else if (nativePads[0]) out[0] = nativePads[0];

                    if (virtualPads[1].connected) out[1] = virtualPads[1];
                    else if (nativePads[1]) out[1] = nativePads[1];

                    return out;
                };
            })();
        """.trimIndent()
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // PHONE-SIDE CLIENT ENGINE (DISCOVERY, AUTO-RECONNECT, 4-DIGIT PIN & ZERO-LAG UDP)
    // ══════════════════════════════════════════════════════════════════════════════

    private var clientUdpSocket: DatagramSocket? = null
    private val udpOrderedExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "rna-udp-gamepad-sender").apply { isDaemon = true }
    }
    @Volatile
    private var cachedUdpTargetIp: String = ""
    @Volatile
    private var cachedUdpInetAddress: InetAddress? = null

    const val PREF_JOYSTICK_SENSITIVITY = "rna_joystick_sensitivity_v1"
    const val PREF_PSP_LAYOUT_ACTIVE = "rna_psp_layout_active_v1"
    const val PREF_PSP_SIMPLE_UI_DEFAULT_ON_PPSSPP = "rna_psp_simple_ui_default_v1"
    const val PREF_PSP_PROPORTIONAL_ANALOG = "rna_psp_proportional_analog_v1"

    private val ppssppPulseJobs = ConcurrentHashMap<Int, kotlinx.coroutines.Job>()
    private val ppssppPulseAxisX = ConcurrentHashMap<Int, Float>()
    private val ppssppPulseAxisY = ConcurrentHashMap<Int, Float>()

    private fun applyPpssppAnalogMaskDiff(
        slot: Int,
        nextAnalogMask: Int,
        now: Long,
        ctx: Context?,
        fgAct: Activity?,
        ime: com.frostysys.RnaTvInputMethodService?
    ) {
        val prevAnalogMask = previousPpssppAnalogMask[slot] ?: 0
        if (nextAnalogMask == prevAnalogMask) return
        previousPpssppAnalogMask[slot] = nextAnalogMask
        for (dirIdx in XboxButtonBits.ppssppAnalogDirKeyCodes.indices) {
            val bit = 1 shl dirIdx
            val wasDirDown = (prevAnalogMask and bit) != 0
            val isDirDown = (nextAnalogMask and bit) != 0
            if (wasDirDown != isDirDown) {
                dispatchPpssppKeyActionOnTv(
                    keyCode = XboxButtonBits.ppssppAnalogDirKeyCodes[dirIdx],
                    isDown = isDirDown,
                    now = now,
                    ctx = ctx,
                    fgAct = fgAct,
                    ime = ime
                )
            }
        }
    }

    private fun stopPpssppProportionalPulse(slot: Int) {
        ppssppPulseJobs.remove(slot)?.cancel()
        ppssppPulseAxisX.remove(slot)
        ppssppPulseAxisY.remove(slot)
    }

    /**
     * Optional Proportional Analog Pulsing for PPSSPP/PSP mode:
     * Because PPSSPP reads Android IME analog stick bindings (I/K/J/L) as digital keys,
     * leaning diagonally between two axes holds the dominant direction solid while
     * deterministically pulsing (Bresenham sigma-delta PWM) the secondary axis in exact
     * proportion to its lean ratio (sec / dom). Pure cardinals & near-45° diagonals stay
     * 100% solid with zero chatter.
     */
    private fun updatePpssppProportionalAnalogState(slot: Int, axisX: Float, axisY: Float) {
        ppssppPulseAxisX[slot] = axisX
        ppssppPulseAxisY[slot] = axisY

        val ax = abs(axisX)
        val ay = abs(axisY)
        if (ax < 0.14f && ay < 0.14f) {
            stopPpssppProportionalPulse(slot)
            val ctx = appContextRef?.get()
            val fgAct = activeForegroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
            val ime = com.frostysys.RnaTvInputMethodService.instance
            applyPpssppAnalogMaskDiff(slot, 0, SystemClock.uptimeMillis(), ctx, fgAct, ime)
            return
        }

        if (ppssppPulseJobs[slot]?.isActive == true) return

        ppssppPulseJobs[slot] = scope.launch {
            var accumulator = 0f
            while (true) {
                val curX = ppssppPulseAxisX[slot] ?: 0f
                val curY = ppssppPulseAxisY[slot] ?: 0f
                val absX = abs(curX)
                val absY = abs(curY)

                if (absX < 0.14f && absY < 0.14f) {
                    mainHandler.post {
                        val ctx = appContextRef?.get()
                        val fgAct = activeForegroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                        val ime = com.frostysys.RnaTvInputMethodService.instance
                        applyPpssppAnalogMaskDiff(slot, 0, SystemClock.uptimeMillis(), ctx, fgAct, ime)
                    }
                    break
                }

                val vertBit = when {
                    curY <= -0.16f -> 1 // Up (I)
                    curY >= 0.16f -> 2  // Down (K)
                    else -> 0
                }
                val horizBit = when {
                    curX <= -0.16f -> 4 // Left (J)
                    curX >= 0.16f -> 8  // Right (L)
                    else -> 0
                }

                val desiredMask = when {
                    vertBit != 0 && horizBit == 0 -> {
                        accumulator = 0f
                        vertBit
                    }
                    horizBit != 0 && vertBit == 0 -> {
                        accumulator = 0f
                        horizBit
                    }
                    vertBit != 0 && horizBit != 0 -> {
                        val dom = maxOf(absX, absY).coerceAtLeast(0.01f)
                        val sec = minOf(absX, absY)
                        val ratio = (sec / dom).coerceIn(0f, 1f)
                        val domBit = if (absY >= absX) vertBit else horizBit
                        val secBit = if (absY >= absX) horizBit else vertBit
                        if (ratio >= 0.86f) {
                            accumulator = 0f
                            domBit or secBit
                        } else {
                            accumulator += ratio
                            val pulseSec = accumulator >= 1f
                            if (pulseSec) accumulator -= 1f
                            if (pulseSec) (domBit or secBit) else domBit
                        }
                    }
                    else -> 0
                }

                mainHandler.post {
                    val ctx = appContextRef?.get()
                    val fgAct = activeForegroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                    val ime = com.frostysys.RnaTvInputMethodService.instance
                    applyPpssppAnalogMaskDiff(slot, desiredMask, SystemClock.uptimeMillis(), ctx, fgAct, ime)
                }

                kotlinx.coroutines.delay(18L)
            }
            ppssppPulseJobs.remove(slot)
        }
    }

    fun getSavedJoystickSensitivity(prefs: SharedPreferences): Float {
        return prefs.getFloat(PREF_JOYSTICK_SENSITIVITY, 1.0f).coerceIn(0.4f, 2.0f)
    }

    fun saveJoystickSensitivity(prefs: SharedPreferences, sensitivity: Float) {
        prefs.edit().putFloat(PREF_JOYSTICK_SENSITIVITY, sensitivity.coerceIn(0.4f, 2.0f)).apply()
    }

    fun getOrCreatePhoneDeviceId(prefs: SharedPreferences): String {
        val existing = prefs.getString(PREF_PHONE_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "rna_phone_" + UUID.randomUUID().toString().take(8)
        prefs.edit().putString(PREF_PHONE_DEVICE_ID, created).apply()
        return created
    }

    fun getSavedPhoneControllerName(prefs: SharedPreferences): String {
        return prefs.getString(PREF_PHONE_CONTROLLER_NAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: android.os.Build.MODEL.take(16).ifBlank { "RNA Phone" }
    }

    fun savePhoneControllerName(prefs: SharedPreferences, name: String) {
        prefs.edit().putString(PREF_PHONE_CONTROLLER_NAME, name.trim().take(24)).apply()
    }

    fun getSavedTvIp(prefs: SharedPreferences): String? {
        return prefs.getString(PREF_PHONE_LAST_TV_IP, null)?.takeIf { it.isNotBlank() }
    }

    fun saveLastTvIp(prefs: SharedPreferences, ip: String) {
        prefs.edit().putString(PREF_PHONE_LAST_TV_IP, ip).apply()
    }

    fun loadPhoneShortcutApps(prefs: SharedPreferences): List<TvExportedAppInfo> {
        val raw = prefs.getString(PREF_PHONE_SHORTCUT_APPS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<TvExportedAppInfo>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    TvExportedAppInfo(
                        packageName = o.optString("packageName"),
                        title = o.optString("title"),
                        iconBase64 = o.optString("iconBase64"),
                        isRnaWebApp = o.optBoolean("isRnaWebApp", false)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePhoneShortcutApps(prefs: SharedPreferences, apps: List<TvExportedAppInfo>) {
        val arr = JSONArray()
        apps.forEach { app ->
            arr.put(
                JSONObject().apply {
                    put("packageName", app.packageName)
                    put("title", app.title)
                    put("iconBase64", app.iconBase64)
                    put("isRnaWebApp", app.isRnaWebApp)
                }
            )
        }
        prefs.edit().putString(PREF_PHONE_SHORTCUT_APPS_JSON, arr.toString()).apply()
    }

    private data class LanNetworkTopology(
        val activeSubnets: List<String>,
        val fallbackSubnets: List<String>,
        val broadcastTargets: List<String>,
        val ownLocalIps: Set<String>
    )

    private fun inspectPhoneLanTopology(): LanNetworkTopology {
        val preferredSubnets = linkedSetOf<String>()
        val secondarySubnets = linkedSetOf<String>()
        val broadcasts = linkedSetOf<String>()
        val ownIps = linkedSetOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val ifName = nif.name.orEmpty()
                if (isIgnoredCellularOrTunnelInterface(ifName)) continue
                val isLan = isPreferredLanInterface(ifName)
                for (ifAddr in nif.interfaceAddresses) {
                    val addr = ifAddr.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        ownIps.add(host)
                        val prefix = host.substringBeforeLast(".", "")
                        if (prefix.isNotEmpty() && prefix != "127.0.0") {
                            if (isLan) preferredSubnets.add(prefix) else secondarySubnets.add(prefix)
                            broadcasts.add("$prefix.255")
                        }
                        val bcast = ifAddr.broadcast?.hostAddress
                        if (!bcast.isNullOrBlank() && bcast != "0.0.0.0") {
                            broadcasts.add(bcast)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        val activeSubnets = (preferredSubnets + secondarySubnets).toList()
        val fallbackSubnets = listOf(
            "192.168.43",
            "192.168.49",
            "192.168.1",
            "192.168.0",
            "192.168.2",
            "10.0.0",
            "172.20.10"
        ).filter { it !in activeSubnets }

        broadcasts.add("255.255.255.255")
        fallbackSubnets.forEach { broadcasts.add("$it.255") }

        return LanNetworkTopology(
            activeSubnets = activeSubnets,
            fallbackSubnets = fallbackSubnets,
            broadcastTargets = broadcasts.toList(),
            ownLocalIps = ownIps
        )
    }

    private fun discoverTvIpsViaUdpBroadcast(
        topology: LanNetworkTopology,
        pinHint: String?
    ): List<String> {
        val pinMatchedIps = linkedSetOf<String>()
        val otherIps = linkedSetOf<String>()
        try {
            DatagramSocket().use { sock ->
                sock.broadcast = true
                sock.soTimeout = 350
                val query = if (!pinHint.isNullOrBlank()) "RNA_DISCOVER|${pinHint.trim()}" else "RNA_DISCOVER"
                val payload = query.toByteArray(Charsets.UTF_8)

                fun sendBurst() {
                    for (bcast in topology.broadcastTargets) {
                        runCatching {
                            val pkt = DatagramPacket(payload, payload.size, InetAddress.getByName(bcast), UDP_PORT)
                            sock.send(pkt)
                        }
                    }
                }

                sendBurst()
                val deadline = SystemClock.elapsedRealtime() + 950L
                var sentSecondBurst = false
                val buf = ByteArray(512)
                while (SystemClock.elapsedRealtime() < deadline) {
                    val remaining = (deadline - SystemClock.elapsedRealtime()).toInt().coerceIn(50, 350)
                    sock.soTimeout = remaining
                    try {
                        val recv = DatagramPacket(buf, buf.size)
                        sock.receive(recv)
                        val text = String(recv.data, 0, recv.length, Charsets.UTF_8).trim()
                        if (text.startsWith("RNA_TV_HERE|")) {
                            val parts = text.split("|")
                            val discoveredIp = recv.address?.hostAddress?.takeIf {
                                it.isNotBlank() && it != "127.0.0.1" && it !in topology.ownLocalIps
                            } ?: parts.getOrNull(1)?.takeIf {
                                it.isNotBlank() && it != "127.0.0.1" && it !in topology.ownLocalIps
                            }
                            if (!discoveredIp.isNullOrBlank()) {
                                val isPinMatch = parts.getOrNull(4) == "1"
                                if (isPinMatch) {
                                    pinMatchedIps.add(discoveredIp)
                                    // Immediate hit for the exact TV showing this PIN!
                                    break
                                } else {
                                    otherIps.add(discoveredIp)
                                }
                            }
                        }
                    } catch (_: java.net.SocketTimeoutException) {
                        if (!sentSecondBurst) {
                            sentSecondBurst = true
                            sendBurst()
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return (pinMatchedIps + otherIps).toList()
    }

    /**
     * Discovers the RNA TV on the same Wi-Fi network or mobile hotspot.
     * Prioritizes Pin-Encoded direct IP octet -> saved TV IP -> multi-burst UDP broadcast ->
     * parallel Wi-Fi/Hotspot subnet scan, strictly avoiding phone loopback self-connection.
     */
    suspend fun discoverTvIpOnNetwork(savedIp: String?, pinHint: String? = null): String? = withContext(Dispatchers.IO) {
        val topology = inspectPhoneLanTopology()
        val allSubnets = topology.activeSubnets + topology.fallbackSubnets

        // 0. Normalize alphanumeric 6-character pairing PIN for UDP discovery hints
        val cleanPin = pinHint?.trim()?.uppercase(java.util.Locale.US).orEmpty()
        val encodedOctet: Int? = if (cleanPin.length == 4) cleanPin.takeLast(3).toIntOrNull()?.takeIf { it in 1..254 } else null
        if (encodedOctet != null) {
            val octetCandidates = allSubnets.map { "$it.$encodedOctet" }
                .filter { it !in topology.ownLocalIps }
                .distinct()
            val hitFromPin = coroutineScope {
                octetCandidates.map { ip ->
                    async {
                        if (isTvListeningAtIp(ip, timeoutMs = 850)) ip else null
                    }
                }.awaitAll().firstOrNull { it != null }
            }
            if (hitFromPin != null) return@withContext hitFromPin
        }

        // 1. Probe previously saved real TV IP (excluding loopback and own phone IP)
        if (!savedIp.isNullOrBlank() && savedIp != "127.0.0.1" && savedIp !in topology.ownLocalIps) {
            if (isTvListeningAtIp(savedIp, timeoutMs = 450)) {
                return@withContext savedIp
            }
        }

        // 2. Multi-burst UDP discovery across Wi-Fi & Hotspot broadcast addresses
        val udpHits = discoverTvIpsViaUdpBroadcast(topology, pinHint = cleanPin.ifBlank { null })
        if (udpHits.isNotEmpty()) {
            return@withContext udpHits.first()
        }

        // 3. Parallel fast TCP probe across active Wi-Fi/Hotspot /24 subnets (excluding phone's own IP)
        val scanSubnets = if (topology.activeSubnets.isNotEmpty()) topology.activeSubnets else topology.fallbackSubnets.take(3)
        for (subnetPrefix in scanSubnets) {
            val found = coroutineScope {
                (1..254).chunked(64).firstNotNullOfOrNull { batch ->
                    batch.map { host ->
                        async {
                            val candidate = "$subnetPrefix.$host"
                            if (candidate !in topology.ownLocalIps && isTvListeningAtIp(candidate, timeoutMs = 320)) {
                                candidate
                            } else {
                                null
                            }
                        }
                    }.awaitAll().firstOrNull { it != null }
                }
            }
            if (found != null) return@withContext found
        }

        // 4. Emulator / same-device fallback ONLY if nothing on LAN matched
        val localFallbacks = buildList {
            add("10.0.2.2")
            if (isServerRunning) add("127.0.0.1")
        }
        for (ip in localFallbacks) {
            if (isTvListeningAtIp(ip, timeoutMs = 350)) {
                return@withContext ip
            }
        }
        null
    }

    private fun isTvListeningAtIp(ip: String, timeoutMs: Int): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, TCP_PORT), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    data class PhoneHandshakeResult(
        val success: Boolean,
        val tvIp: String = "",
        val assignedSlot: Int = 1,
        val volumePercent: Int = 50,
        val tvApps: List<TvExportedAppInfo> = emptyList(),
        val errorMessage: String = "",
        val needsPin: Boolean = false
    )

    suspend fun attemptPhoneAutoReconnect(
        prefs: SharedPreferences,
        mode: RnaPhoneControllerMode
    ): PhoneHandshakeResult = withContext(Dispatchers.IO) {
        val savedIp = getSavedTvIp(prefs)
        val tvIp = discoverTvIpOnNetwork(savedIp, pinHint = null)
            ?: return@withContext PhoneHandshakeResult(
                success = false,
                needsPin = true,
                errorMessage = "Enter the 6-character code from TV Devices > RNA Controller."
            )

        val deviceId = getOrCreatePhoneDeviceId(prefs)
        val deviceName = getSavedPhoneControllerName(prefs)
        val savedToken = appContextRef?.get()?.let {
            RnaKeystoreCrypto.getDecryptedOrMigrate(it, prefs, PREF_PHONE_BEARER_TOKEN_ENC)
        }.orEmpty()
        if (savedToken.isBlank()) {
            return@withContext PhoneHandshakeResult(
                success = false,
                needsPin = true,
                errorMessage = "Enter the 6-character code from TV Devices > RNA Controller."
            )
        }
        activePhoneBearerToken = savedToken
        val req = JSONObject().apply {
            put("type", "AUTO_RECONNECT")
            put("deviceId", deviceId)
            put("deviceName", deviceName)
            put("mode", mode.id)
            put("token", savedToken)
        }
        sendTcpHandshakeRequest(prefs, tvIp, req)
    }

    suspend fun pairPhoneWith4DigitPin(
        prefs: SharedPreferences,
        pin: String,
        controllerName: String,
        mode: RnaPhoneControllerMode,
        explicitTargetIp: String? = null
    ): PhoneHandshakeResult = withContext(Dispatchers.IO) {
        savePhoneControllerName(prefs, controllerName)
        val cleanPin = pin.trim().uppercase(java.util.Locale.US)
        val deviceId = getOrCreatePhoneDeviceId(prefs)
        val ecdhKp = RnaKeystoreCrypto.generateEcdhKeyPair()
        pendingPhoneEcdhKeyPair = ecdhKp
        val req = JSONObject().apply {
            put("type", "PAIR_WITH_PIN")
            put("pin", cleanPin)
            put("deviceId", deviceId)
            put("deviceName", controllerName.trim().ifBlank { "RNA Phone" })
            put("mode", mode.id)
            if (ecdhKp != null) {
                put("clientPubKey", RnaKeystoreCrypto.encodePublicKeyB64(ecdhKp.public))
            }
        }

        // Stage 0: If user manually entered an explicit TV IP, try it directly first
        val manualIp = explicitTargetIp?.trim().orEmpty()
        if (manualIp.isNotBlank()) {
            val manualRes = sendTcpHandshakeRequest(prefs, manualIp, req)
            if (manualRes.success) return@withContext manualRes
            return@withContext manualRes
        }

        val topology = inspectPhoneLanTopology()
        val triedIps = mutableSetOf<String>()
        var lastTvError: PhoneHandshakeResult? = null

        suspend fun tryCandidateIps(candidates: List<String>, probeTimeoutMs: Int): PhoneHandshakeResult? {
            val fresh = candidates.distinct().filter {
                it.isNotBlank() && it !in triedIps && it !in topology.ownLocalIps
            }
            if (fresh.isEmpty()) return null
            fresh.forEach { triedIps.add(it) }

            val reachable = coroutineScope {
                fresh.map { ip ->
                    async {
                        if (isTvListeningAtIp(ip, timeoutMs = probeTimeoutMs)) ip else null
                    }
                }.awaitAll().filterNotNull()
            }
            for (ip in reachable) {
                val res = sendTcpHandshakeRequest(prefs, ip, req)
                if (res.success) return res
                if (res.tvIp.isNotBlank()) lastTvError = res
            }
            return null
        }

        // Stage 1: Instant Pin-Encoded Direct IP Probe (<50ms, works even when routers block UDP broadcasts!)
        val encodedOctet = if (cleanPin.length == 4) cleanPin.takeLast(3).toIntOrNull()?.takeIf { it in 1..254 } else null
        val savedIp = getSavedTvIp(prefs)?.takeIf { it != "127.0.0.1" }
        val stage1Candidates = buildList {
            if (encodedOctet != null) {
                topology.activeSubnets.forEach { add("$it.$encodedOctet") }
                topology.fallbackSubnets.forEach { add("$it.$encodedOctet") }
            }
            if (!savedIp.isNullOrBlank()) add(savedIp)
        }
        tryCandidateIps(stage1Candidates, probeTimeoutMs = 900)?.let { return@withContext it }

        // Stage 2: Multi-burst UDP broadcast discovery (prioritizes TV matching this exact PIN)
        val udpCandidates = discoverTvIpsViaUdpBroadcast(topology, pinHint = cleanPin)
        tryCandidateIps(udpCandidates, probeTimeoutMs = 900)?.let { return@withContext it }

        // Stage 3: Fast parallel TCP scan of active Wi-Fi / Hotspot /24 subnets
        val scanSubnets = if (topology.activeSubnets.isNotEmpty()) topology.activeSubnets else topology.fallbackSubnets.take(3)
        for (subnetPrefix in scanSubnets) {
            val batches = (1..254).map { "$subnetPrefix.$it" }.chunked(64)
            for (batch in batches) {
                tryCandidateIps(batch, probeTimeoutMs = 340)?.let { return@withContext it }
            }
        }

        // Stage 4: Emulator / same-device local fallback only if no LAN TV accepted the PIN
        val localFallbacks = buildList {
            add("10.0.2.2")
            if (isServerRunning) add("127.0.0.1")
        }
        for (ip in localFallbacks) {
            if (ip !in triedIps && isTvListeningAtIp(ip, timeoutMs = 400)) {
                val res = sendTcpHandshakeRequest(prefs, ip, req)
                if (res.success) return@withContext res
                if (lastTvError == null && res.tvIp.isNotBlank()) lastTvError = res
            }
        }

        lastTvError ?: PhoneHandshakeResult(
            success = false,
            errorMessage = "Could not find RNA TV on Wi-Fi / Hotspot. Make sure both devices are on the same network and check the 6-character code."
        )
    }

    private fun sendTcpHandshakeRequest(
        prefs: SharedPreferences,
        tvIp: String,
        req: JSONObject
    ): PhoneHandshakeResult {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(tvIp, TCP_PORT), 2500)
                socket.soTimeout = 50000
                val writer = PrintWriter(socket.getOutputStream(), true)
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                writer.println(req.toString())
                val rawResp = reader.readLine() ?: return PhoneHandshakeResult(
                    success = false,
                    errorMessage = "Empty response from TV."
                )
                val json = JSONObject(rawResp)
                when (json.optString("status")) {
                    "OK" -> {
                        saveLastTvIp(prefs, tvIp)
                        var issuedToken = json.optString("token").trim()
                        var sessionId = json.optString("sessionId").trim()
                        val serverPubB64 = json.optString("serverPubKey").trim()
                        val saltB64 = json.optString("salt").trim()
                        val encPayload = json.optString("encPayload").trim()
                        if (encPayload.isNotEmpty() && serverPubB64.isNotEmpty() && saltB64.isNotEmpty()) {
                            val localKp = pendingPhoneEcdhKeyPair
                            val serverPub = RnaKeystoreCrypto.decodeEcdhPublicKey(serverPubB64)
                            val pinUsed = req.optString("pin").trim()
                            val devIdUsed = req.optString("deviceId").trim()
                            if (localKp != null && serverPub != null) {
                                val derived = RnaKeystoreCrypto.derivePinAuthenticatedKey(localKp.private, serverPub, pinUsed, saltB64)
                                val plain = if (derived != null) {
                                    RnaKeystoreCrypto.decryptWithKeyBytes(derived, encPayload, "RNA-PAIR-V2|$devIdUsed")
                                } else null
                                if (!plain.isNullOrBlank()) {
                                    val secretJson = JSONObject(plain)
                                    issuedToken = secretJson.optString("token").trim()
                                    sessionId = secretJson.optString("sessionId").trim()
                                }
                            }
                            pendingPhoneEcdhKeyPair = null
                        }
                        if (issuedToken.isNotBlank()) {
                            activePhoneBearerToken = issuedToken
                            appContextRef?.get()?.let { ctx ->
                                val ed = prefs.edit()
                                RnaKeystoreCrypto.putEncrypted(ctx, ed, PREF_PHONE_BEARER_TOKEN_ENC, issuedToken)
                                ed.apply()
                            }
                        }
                        if (sessionId.isNotBlank()) {
                            activePhoneUdpSessionId = sessionId
                            activePhoneTcpSessionId = sessionId
                            phoneUdpSeq.set(0L)
                            phoneTcpSeq.set(0L)
                        }
                        val slot = json.optInt("slot", 1)
                        val vol = json.optInt("volumePercent", 50)
                        val appsArr = json.optJSONArray("apps") ?: JSONArray()
                        val parsedApps = mutableListOf<TvExportedAppInfo>()
                        for (i in 0 until appsArr.length()) {
                            val o = appsArr.optJSONObject(i) ?: continue
                            parsedApps.add(
                                TvExportedAppInfo(
                                    packageName = o.optString("packageName"),
                                    title = o.optString("title"),
                                    iconBase64 = o.optString("iconBase64"),
                                    isRnaWebApp = o.optBoolean("isRnaWebApp", false)
                                )
                            )
                        }
                        PhoneHandshakeResult(
                            success = true,
                            tvIp = tvIp,
                            assignedSlot = slot,
                            volumePercent = vol,
                            tvApps = parsedApps
                        )
                    }
                    "NEEDS_PIN" -> PhoneHandshakeResult(
                        success = false,
                        tvIp = tvIp,
                        needsPin = true,
                        errorMessage = json.optString("message", "Enter 6-character code.")
                    )
                    else -> PhoneHandshakeResult(
                        success = false,
                        tvIp = tvIp,
                        errorMessage = json.optString("message", "Connection refused.")
                    )
                }
            }
        } catch (e: Exception) {
            PhoneHandshakeResult(
                success = false,
                errorMessage = "Could not connect to TV (${e.localizedMessage ?: "Network error"})."
            )
        }
    }

    /**
     * Streams a strictly ordered, zero-lag UDP Xbox/PSP Gamepad frame from Phone to TV.
     * Uses a single-threaded executor + cached InetAddress so rapid analog joystick drags
     * NEVER arrive out of order or rubber-band.
     */
    fun sendPhoneGamepadFrameUdp(
        tvIp: String,
        deviceId: String,
        frame: XboxGamepadFrame
    ) {
        if (tvIp.isBlank()) return
        udpOrderedExecutor.execute {
            try {
                val sock = clientUdpSocket ?: DatagramSocket().also { clientUdpSocket = it }
                val targetAddr = if (cachedUdpTargetIp == tvIp && cachedUdpInetAddress != null) {
                    cachedUdpInetAddress!!
                } else {
                    InetAddress.getByName(tvIp).also {
                        cachedUdpTargetIp = tvIp
                        cachedUdpInetAddress = it
                    }
                }
                val msg = buildString(96) {
                    append("GP|")
                    append(deviceId).append("|")
                    append(frame.slot).append("|")
                    append(frame.buttonBitmask).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisX)).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisY)).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisZ)).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisRZ)).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisLTrigger)).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisRTrigger)).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisHatX)).append("|")
                    append(String.format(java.util.Locale.US, "%.3f", frame.axisHatY)).append("|")
                    append(if (frame.isPpssppMode) "1" else "0").append("|")
                    append(if (frame.proportionalAnalog) "1" else "0")
                }
                val isSelfLoopback = tvIp == "127.0.0.1" && activePhoneBearerToken.isBlank()
                val key = if (isSelfLoopback) localProcessToken else activePhoneBearerToken
                if (key.isBlank()) return@execute
                val sessId = if (isSelfLoopback) {
                    activePhoneUdpSessionId.ifBlank { "self_sess_1".also { activePhoneUdpSessionId = it } }
                } else activePhoneUdpSessionId.ifBlank { return@execute }
                val encrypted = RnaKeystoreCrypto.encryptUdpFrame(
                    token = key,
                    deviceId = deviceId,
                    sessionId = sessId,
                    seq = phoneUdpSeq.incrementAndGet(),
                    plaintext = msg
                ) ?: return@execute
                val bytes = encrypted.toByteArray(Charsets.UTF_8)
                val pkt = DatagramPacket(bytes, bytes.size, targetAddr, UDP_PORT)
                sock.send(pkt)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Sends a fast remote command (D-Pad, Home, Back, Volume, Recents, Taskbar, AI Bar) from Phone to TV.
     */
    fun sendPhoneRemoteCommand(
        tvIp: String,
        deviceId: String,
        cmd: String,
        arg: String = ""
    ) {
        if (tvIp.isBlank()) return
        scope.launch {
            try {
                val sock = clientUdpSocket ?: DatagramSocket().also { clientUdpSocket = it }
                val msg = "RM|$deviceId|$cmd|$arg"
                val isSelfLoopback = tvIp == "127.0.0.1" && activePhoneBearerToken.isBlank()
                val key = if (isSelfLoopback) localProcessToken else activePhoneBearerToken
                if (key.isBlank()) return@launch
                val sessId = if (isSelfLoopback) {
                    activePhoneUdpSessionId.ifBlank { "self_sess_1".also { activePhoneUdpSessionId = it } }
                } else activePhoneUdpSessionId.ifBlank { return@launch }
                val encrypted = RnaKeystoreCrypto.encryptUdpFrame(
                    token = key,
                    deviceId = deviceId,
                    sessionId = sessId,
                    seq = phoneUdpSeq.incrementAndGet(),
                    plaintext = msg
                ) ?: return@launch
                val bytes = encrypted.toByteArray(Charsets.UTF_8)
                val pkt = DatagramPacket(bytes, bytes.size, InetAddress.getByName(tvIp), UDP_PORT)
                sock.send(pkt)
            } catch (_: Exception) {
            }
        }
    }

    fun sendPhoneTcpControlPacket(
        tvIp: String,
        payload: JSONObject,
        onResult: ((JSONObject?) -> Unit)? = null
    ) {
        if (tvIp.isBlank()) return
        scope.launch {
            val resp = try {
                val isSelfLoopback = tvIp == "127.0.0.1" && activePhoneBearerToken.isBlank()
                val authToken = if (isSelfLoopback) localProcessToken else activePhoneBearerToken
                val devId = payload.optString("deviceId").ifBlank { activePhoneDeviceId.ifBlank { localProcessDeviceId } }
                val pType = payload.optString("type")
                val sensitiveType = pType == "SUBMIT_AI_API_CONFIG" || pType == "SUBMIT_GEMINI_API_KEY" || pType == "SEND_TEXT"
                val wirePayload = if (sensitiveType && authToken.isNotBlank()) {
                    val sessionId = if (isSelfLoopback) "loopback" else activePhoneTcpSessionId
                    val seq = phoneTcpSeq.incrementAndGet()
                    if (sessionId.isNotBlank()) {
                        val tcpKey = RnaKeystoreCrypto.deriveSessionKeyBytes(authToken, "RNA-TCP-V2")
                        val aad = "$devId|$sessionId|$seq|RNA-TCP-V2"
                        val enc = RnaKeystoreCrypto.encryptWithKeyBytes(tcpKey, payload.toString(), aad)
                        if (enc != null) {
                            JSONObject().apply {
                                put("type", "ENC2_ENVELOPE")
                                put("deviceId", devId)
                                put("token", authToken)
                                put("sessionId", sessionId)
                                put("seq", seq)
                                put("payload", enc)
                            }
                        } else payload.apply { if (authToken.isNotBlank() && !has("token")) put("token", authToken) }
                    } else {
                        payload.apply { if (authToken.isNotBlank() && !has("token")) put("token", authToken) }
                    }
                } else {
                    payload.apply { if (authToken.isNotBlank() && !has("token")) put("token", authToken) }
                }
                Socket().use { s ->
                    s.connect(InetSocketAddress(tvIp, TCP_PORT), 2000)
                    s.soTimeout = 2500
                    val writer = PrintWriter(s.getOutputStream(), true)
                    val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                    writer.println(wirePayload.toString())
                    val line = reader.readLine()
                    if (!line.isNullOrBlank()) JSONObject(line) else null
                }
            } catch (_: Exception) {
                null
            }
            if (onResult != null) {
                mainHandler.post { onResult(resp) }
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // PHONE UI CONVENIENCE HELPERS (USED BY RnaPhoneControllerScreen.kt)
    // ══════════════════════════════════════════════════════════════════════════════

    private fun getPhonePrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences("rna_controller_prefs", Context.MODE_PRIVATE)
    }

    fun getSavedPhoneControllerName(context: Context): String {
        return getSavedPhoneControllerName(getPhonePrefs(context))
    }

    fun attemptPhoneAutoReconnect(context: Context) {
        val prefs = getPhonePrefs(context)
        activePhoneDeviceId = getOrCreatePhoneDeviceId(prefs)
        scope.launch {
            val res = attemptPhoneAutoReconnect(prefs, RnaPhoneControllerMode.REMOTE)
            if (res.success) {
                activePhoneTvIp = res.tvIp
                _phoneAssignedSlot.value = res.assignedSlot
                _phoneTvVolumePercent.value = res.volumePercent
                if (res.tvApps.isNotEmpty()) {
                    _phoneAvailableTvApps.value = res.tvApps
                } else if (exportedTvAppsCache.isNotEmpty()) {
                    _phoneAvailableTvApps.value = exportedTvAppsCache
                }
                _phoneConnectedState.value = true
                _phoneConnectionStatusMessage.value = "Auto-connected to RNA TV (${res.tvIp})"
            }
        }
    }

    fun pairPhoneWithPin(
        context: Context,
        pinCode: String,
        controllerName: String,
        mode: String,
        optionalTargetIp: String? = null,
        onComplete: (Boolean, String) -> Unit
    ) {
        val prefs = getPhonePrefs(context)
        activePhoneDeviceId = getOrCreatePhoneDeviceId(prefs)
        savePhoneControllerName(prefs, controllerName)
        val cleanManualIp = optionalTargetIp?.trim()?.takeIf { it.isNotBlank() }
        if (cleanManualIp != null) {
            saveLastTvIp(prefs, cleanManualIp)
        }
        val resolvedMode = if (mode == "CONTROLLER") RnaPhoneControllerMode.XBOX_GAMEPAD else RnaPhoneControllerMode.REMOTE
        scope.launch {
            val res = pairPhoneWith4DigitPin(
                prefs = prefs,
                pin = pinCode,
                controllerName = controllerName,
                mode = resolvedMode,
                explicitTargetIp = cleanManualIp
            )
            if (res.success) {
                activePhoneTvIp = res.tvIp
                _phoneAssignedSlot.value = res.assignedSlot
                _phoneTvVolumePercent.value = res.volumePercent
                if (res.tvApps.isNotEmpty()) {
                    _phoneAvailableTvApps.value = res.tvApps
                } else if (exportedTvAppsCache.isNotEmpty()) {
                    _phoneAvailableTvApps.value = exportedTvAppsCache
                }
                _phoneConnectedState.value = true
                _phoneConnectionStatusMessage.value = "Connected as Player ${res.assignedSlot}"
                mainHandler.post { onComplete(true, "Connected") }
            } else {
                _phoneConnectionStatusMessage.value = res.errorMessage
                mainHandler.post { onComplete(false, res.errorMessage) }
            }
        }
    }

    fun getActivePhoneTvIp(context: Context): String {
        return activePhoneTvIp.ifBlank { getSavedTvIp(getPhonePrefs(context)).orEmpty() }
    }

    fun updatePhoneModeAndName(
        context: Context,
        controllerName: String,
        mode: String
    ) {
        val prefs = getPhonePrefs(context)
        savePhoneControllerName(prefs, controllerName)
        val devId = activePhoneDeviceId.ifBlank { getOrCreatePhoneDeviceId(prefs) }
        val resolvedMode = if (mode == "CONTROLLER") RnaPhoneControllerMode.XBOX_GAMEPAD else RnaPhoneControllerMode.REMOTE
        val tvIp = activePhoneTvIp.ifBlank { getSavedTvIp(prefs).orEmpty() }
        if (tvIp.isNotBlank()) {
            sendPhoneTcpControlPacket(
                tvIp = tvIp,
                payload = JSONObject().apply {
                    put("type", "UPDATE_CONTROLLER_INFO")
                    put("deviceId", devId)
                    put("deviceName", controllerName)
                    put("mode", resolvedMode.id)
                }
            )
        }
    }

    fun disconnectPhoneFromTv() {
        val tvIp = activePhoneTvIp
        val devId = activePhoneDeviceId
        if (tvIp.isNotBlank() && devId.isNotBlank()) {
            sendPhoneTcpControlPacket(
                tvIp = tvIp,
                payload = JSONObject().apply {
                    put("type", "DISCONNECT")
                    put("deviceId", devId)
                }
            )
        }
        _phoneConnectedState.value = false
        _phoneConnectionStatusMessage.value = "Disconnected from TV"
    }

    fun sendRemoteCommandFromPhone(cmd: String, arg: String = "") {
        // If Phone has Direct ADB connected and user prefers ADB Remote input, execute authentic ADB keyevents directly!
        val ctx = appContextRef?.get()
        if (RnaAdbEngine.isConnected && !RnaAdbEngine.connectionState.value.isLocalTvSession &&
            (ctx == null || RnaAdbEngine.isMobileRemoteUsingAdb(ctx))
        ) {
            val mappedKey = when (cmd) {
                "DPAD_UP" -> KeyEvent.KEYCODE_DPAD_UP
                "DPAD_DOWN" -> KeyEvent.KEYCODE_DPAD_DOWN
                "DPAD_LEFT" -> KeyEvent.KEYCODE_DPAD_LEFT
                "DPAD_RIGHT" -> KeyEvent.KEYCODE_DPAD_RIGHT
                "DPAD_OK" -> KeyEvent.KEYCODE_DPAD_CENTER
                "BACK" -> KeyEvent.KEYCODE_BACK
                "HOME" -> KeyEvent.KEYCODE_HOME
                else -> null
            }
            if (mappedKey != null) {
                RnaAdbEngine.fireAndForgetShellAsync("input keyevent $mappedKey")
                return
            }
        }
        val tvIp = activePhoneTvIp.ifBlank { "127.0.0.1" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        sendPhoneRemoteCommand(tvIp, devId, cmd, arg)
    }

    // ══════════════════════════════════════════════════════════════════════════════
    // PHONE-SIDE RNA TV ADB BRIDGE CLIENT METHODS
    // ══════════════════════════════════════════════════════════════════════════════

    private suspend fun sendPhoneBridgeRequest(
        tvIp: String,
        payload: JSONObject,
        timeoutMs: Int = 25_000
    ): JSONObject? = withContext(Dispatchers.IO) {
        if (tvIp.isBlank()) return@withContext null
        var sock: Socket? = null
        try {
            if (activePhoneBearerToken.isNotBlank() && !payload.has("token")) {
                payload.put("token", activePhoneBearerToken)
            }
            if (activePhoneDeviceId.isNotBlank() && !payload.has("deviceId")) {
                payload.put("deviceId", activePhoneDeviceId)
            }
            sock = Socket()
            sock.connect(InetSocketAddress(tvIp.trim(), TCP_PORT), 4_000)
            sock.soTimeout = timeoutMs
            val writer = PrintWriter(sock.getOutputStream(), true)
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            writer.println(payload.toString())
            val respLine = reader.readLine()?.trim() ?: return@withContext null
            JSONObject(respLine)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { sock?.close() }
        }
    }

    suspend fun queryTvAdbBridgeStatus(tvIp: String): TvAdbBridgeStatus {
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().put("type", "ADB_BRIDGE_STATUS"),
            timeoutMs = 5_000
        ) ?: return TvAdbBridgeStatus(reachable = false, message = "TV RNA app not reachable on $tvIp")
        return TvAdbBridgeStatus(
            reachable = resp.optString("status") == "OK",
            bridgeAllowed = resp.optBoolean("bridgeAllowed", false),
            tvAdbConnected = resp.optBoolean("tvAdbConnected", false),
            tvAdbHost = resp.optString("tvAdbHost"),
            tvAdbPort = resp.optInt("tvAdbPort", 5555),
            tvModel = resp.optString("tvModel"),
            tvAndroidVersion = resp.optString("tvAndroidVersion"),
            message = resp.optString("message")
        )
    }

    suspend fun executeTvAdbBridgeShell(tvIp: String, command: String): AdbCommandResult {
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().apply {
                put("type", "ADB_BRIDGE_EXEC")
                put("command", command)
            },
            timeoutMs = 30_000
        ) ?: return AdbCommandResult(false, "", "Could not reach RNA TV Bridge on $tvIp")
        val ok = resp.optString("status") == "OK"
        return AdbCommandResult(
            success = ok,
            output = resp.optString("output"),
            error = resp.optString("error")
        )
    }

    suspend fun fetchTvAppsViaBridge(tvIp: String): List<BridgeTvAppInfo> {
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().put("type", "ADB_BRIDGE_LIST_APPS"),
            timeoutMs = 15_000
        ) ?: return emptyList()
        val arr = resp.optJSONArray("apps") ?: return emptyList()
        val list = ArrayList<BridgeTvAppInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                BridgeTvAppInfo(
                    packageName = obj.optString("packageName"),
                    label = obj.optString("label").ifBlank { obj.optString("packageName") },
                    versionName = obj.optString("versionName"),
                    versionCode = obj.optLong("versionCode", 0L),
                    isSystem = obj.optBoolean("isSystem", false),
                    isEnabled = obj.optBoolean("isEnabled", true)
                )
            )
        }
        return list.sortedBy { it.label.lowercase() }
    }

    suspend fun performTvAppActionViaBridge(
        tvIp: String,
        packageName: String,
        action: String,
        isSystem: Boolean
    ): AdbCommandResult {
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().apply {
                put("type", "ADB_BRIDGE_APP_ACTION")
                put("packageName", packageName)
                put("action", action)
                put("isSystem", isSystem)
            },
            timeoutMs = 20_000
        ) ?: return AdbCommandResult(false, "", "Could not reach RNA TV Bridge on $tvIp")
        val ok = resp.optString("status") == "OK"
        return AdbCommandResult(ok, resp.optString("output"), resp.optString("error"))
    }

    suspend fun captureTvScreenshotViaBridge(tvIp: String): ByteArray? {
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().put("type", "ADB_BRIDGE_SCREENSHOT"),
            timeoutMs = 25_000
        ) ?: return null
        if (resp.optString("status") != "OK") return null
        val b64 = resp.optString("pngBase64")
        if (b64.isBlank()) return null
        return runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
    }

    suspend fun pushFileToTvViaBridge(
        tvIp: String,
        fileName: String,
        inputStream: java.io.InputStream,
        totalBytes: Long,
        autoInstallApk: Boolean,
        onProgress: ((Float) -> Unit)? = null
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        if (tvIp.isBlank() || totalBytes <= 0L) {
            return@withContext AdbCommandResult(false, "", "Invalid TV IP or empty file")
        }
        var sock: Socket? = null
        try {
            sock = Socket()
            sock.connect(InetSocketAddress(tvIp.trim(), TCP_PORT), 5_000)
            sock.soTimeout = 120_000
            val out = sock.getOutputStream()
            val header = JSONObject().apply {
                put("type", "ADB_BRIDGE_PUSH_FILE")
                put("fileName", fileName)
                put("totalSize", totalBytes)
                put("autoInstallApk", autoInstallApk)
            }.toString() + "\n"
            out.write(header.toByteArray(Charsets.UTF_8))
            out.flush()

            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val readyLine = reader.readLine()?.trim() ?: return@withContext AdbCommandResult(false, "", "TV did not accept file transfer")
            val readyJson = JSONObject(readyLine)
            if (readyJson.optString("status") != "READY") {
                return@withContext AdbCommandResult(false, "", readyJson.optString("error", "TV rejected file transfer"))
            }

            val buf = ByteArray(32 * 1024)
            var sent = 0L
            while (sent < totalBytes) {
                val n = inputStream.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                sent += n
                onProgress?.invoke((sent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.95f))
            }
            out.flush()

            val finalLine = reader.readLine()?.trim() ?: return@withContext AdbCommandResult(false, "", "No completion response from TV")
            val finalJson = JSONObject(finalLine)
            onProgress?.invoke(1f)
            val ok = finalJson.optString("status") == "OK"
            AdbCommandResult(ok, finalJson.optString("output"), finalJson.optString("error"))
        } catch (e: Exception) {
            AdbCommandResult(false, "", e.message ?: "Bridge file transfer failed")
        } finally {
            runCatching { sock?.close() }
        }
    }

    suspend fun startTvScreenRecordingViaBridge(tvIp: String): AdbCommandResult {
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().put("type", "ADB_BRIDGE_RECORD_START"),
            timeoutMs = 12_000
        ) ?: return AdbCommandResult(false, "", "Could not reach TV ADB Bridge")
        val ok = resp.optString("status") == "OK"
        return AdbCommandResult(ok, resp.optString("pid"), resp.optString("error"))
    }

    suspend fun stopAndDownloadTvScreenRecordingViaBridge(
        tvIp: String,
        destFile: java.io.File,
        onProgress: ((Float) -> Unit)? = null
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        if (tvIp.isBlank()) return@withContext AdbCommandResult(false, "", "Invalid TV IP")
        var sock: Socket? = null
        try {
            sock = Socket()
            sock.connect(InetSocketAddress(tvIp.trim(), TCP_PORT), 5_000)
            sock.soTimeout = 180_000
            val out = sock.getOutputStream()
            val reqJson = JSONObject().put("type", "ADB_BRIDGE_RECORD_STOP_AND_PULL").apply {
                if (activePhoneBearerToken.isNotBlank()) put("token", activePhoneBearerToken)
                if (activePhoneDeviceId.isNotBlank()) put("deviceId", activePhoneDeviceId)
            }
            val header = reqJson.toString() + "\n"
            out.write(header.toByteArray(Charsets.UTF_8))
            out.flush()

            val rawIn = sock.getInputStream()
            val lineBytes = java.io.ByteArrayOutputStream()
            while (true) {
                val b = rawIn.read()
                if (b < 0 || b == '\n'.code) break
                if (b != '\r'.code) lineBytes.write(b)
            }
            val headerLine = lineBytes.toString(Charsets.UTF_8.name()).trim()
            if (headerLine.isBlank()) {
                return@withContext AdbCommandResult(false, "", "TV did not respond with recording data")
            }
            val respJson = JSONObject(headerLine)
            if (respJson.optString("status") != "READY") {
                val errMsg = respJson.optString("error")
                    .ifBlank { respJson.optString("message") }
                    .ifBlank { "Screen recording failed on TV" }
                return@withContext AdbCommandResult(false, "", errMsg)
            }
            val totalSize = respJson.optLong("totalSize", 0L)
            if (totalSize <= 0L) {
                return@withContext AdbCommandResult(false, "", "TV recording was empty")
            }

            var received = 0L
            java.io.FileOutputStream(destFile).use { fos ->
                val buf = ByteArray(32 * 1024)
                while (received < totalSize) {
                    val toRead = minOf(buf.size.toLong(), totalSize - received).toInt()
                    val n = rawIn.read(buf, 0, toRead)
                    if (n <= 0) break
                    fos.write(buf, 0, n)
                    received += n
                    onProgress?.invoke((received.toFloat() / totalSize.toFloat()).coerceIn(0f, 1f))
                }
                fos.flush()
            }
            if (received < totalSize) {
                runCatching { destFile.delete() }
                return@withContext AdbCommandResult(false, "", "Incomplete recording transfer ($received / $totalSize bytes)")
            }
            onProgress?.invoke(1f)
            AdbCommandResult(true, respJson.optString("fileName", destFile.name))
        } catch (e: Exception) {
            runCatching { destFile.delete() }
            AdbCommandResult(false, "", e.message ?: "Failed to pull TV recording")
        } finally {
            runCatching { sock?.close() }
        }
    }

    fun sendVolumeSliderFromPhone(volumePercent: Int) {
        _phoneTvVolumePercent.value = volumePercent.coerceIn(0, 100)
        sendRemoteCommandFromPhone("SET_VOLUME", volumePercent.coerceIn(0, 100).toString())
    }

    fun sendLaunchTvAppFromPhone(packageName: String) {
        if (packageName.isBlank()) return
        sendRemoteCommandFromPhone("LAUNCH_APP", packageName)
    }

    fun sendTextToTvOpenTextBox(text: String) {
        if (text.isEmpty()) return
        val ctx = appContextRef?.get()
        if (RnaAdbEngine.isConnected && !RnaAdbEngine.connectionState.value.isLocalTvSession &&
            (ctx == null || RnaAdbEngine.isMobileRemoteUsingAdb(ctx))
        ) {
            scope.launch { RnaAdbEngine.sendInputText(text) }
            return
        }
        val tvIp = activePhoneTvIp.ifBlank { "127.0.0.1" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        sendPhoneTcpControlPacket(
            tvIp = tvIp,
            payload = JSONObject().apply {
                put("type", "SEND_TEXT")
                put("deviceId", devId)
                put("text", text)
            }
        )
    }

    fun sendGeminiApiKeyFromPhone(apiKey: String, modelId: String = "gemini-3.5-flash-lite") {
        val tvIp = activePhoneTvIp.ifBlank { "127.0.0.1" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        sendPhoneTcpControlPacket(
            tvIp = tvIp,
            payload = JSONObject().apply {
                put("type", "SUBMIT_GEMINI_API_KEY")
                put("deviceId", devId)
                put("apiKey", apiKey.trim())
                put("modelId", modelId.trim())
            }
        )
    }

    internal fun applyAiApiConfigFromJson(context: Context, body: JSONObject): JSONObject {
        val provider = body.optString("provider").trim().lowercase(java.util.Locale.US)
        val apiKey = body.optString("apiKey").trim()
        fun parseSpecs(arr: JSONArray?, fallbackProvider: String): List<FreeAiModelSpec> {
            if (arr == null || arr.length() == 0) return emptyList()
            val out = mutableListOf<FreeAiModelSpec>()
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                when (item) {
                    is JSONObject -> {
                        val id = item.optString("id").trim()
                        val openId = item.optString("openAiModelId", id).trim().ifBlank { id }
                        val name = item.optString("displayName", openId).trim().ifBlank { openId }
                        val prov = item.optString("provider", fallbackProvider).trim().ifBlank { fallbackProvider }
                        if (id.isNotBlank()) {
                            out.add(
                                FreeAiModelSpec(
                                    id = id,
                                    displayName = name,
                                    provider = prov,
                                    rateLimitBadge = item.optString("rateLimitBadge", "User Key"),
                                    contextBadge = item.optString("contextBadge", ""),
                                    hasVision = item.optBoolean("hasVision", false),
                                    hasTools = item.optBoolean("hasTools", true),
                                    baseReliability = item.optInt("baseReliability", 84),
                                    openAiModelId = openId
                                )
                            )
                        }
                    }
                    is String -> {
                        val mid = item.trim()
                        if (mid.isNotBlank()) {
                            out.add(
                                FreeAiModelSpec(
                                    id = if (fallbackProvider == "gemini") mid else "$fallbackProvider:$mid",
                                    displayName = mid,
                                    provider = fallbackProvider,
                                    rateLimitBadge = "User Key",
                                    contextBadge = "",
                                    openAiModelId = mid
                                )
                            )
                        }
                    }
                }
            }
            return out
        }

        return when (provider) {
            "google", "gemini" -> {
                if (apiKey.isBlank()) {
                    RnaFreeAiRouter.saveUserGeminiApiKey(context, "", autoActivate = false)
                    JSONObject().put("status", "OK").put("label", "Google").put("removed", true)
                } else {
                    val provided = parseSpecs(body.optJSONArray("models"), "gemini")
                    val finalModels = if (provided.isNotEmpty()) {
                        provided
                    } else {
                        kotlinx.coroutines.runBlocking {
                            RnaFreeAiRouter.fetchGoogleModels(apiKey).getOrDefault(emptyList())
                        }
                    }
                    RnaFreeAiRouter.saveUserGeminiApiKey(context, apiKey, autoActivate = true)
                    if (finalModels.isNotEmpty()) {
                        RnaFreeAiRouter.saveGoogleFetchedModels(context, finalModels)
                    }
                    val selModel = body.optString("modelId").trim()
                    if (selModel.isNotBlank()) {
                        RnaFreeAiRouter.setSelectedGeminiModel(context, selModel)
                    }
                    JSONObject().put("status", "OK").put("label", "Google").put("removed", false).put("modelCount", finalModels.size)
                }
            }
            "sandbase" -> {
                if (apiKey.isBlank()) {
                    RnaFreeAiRouter.saveSandBaseApiKey(context, "")
                    JSONObject().put("status", "OK").put("label", "SandBase").put("removed", true)
                } else {
                    val provided = parseSpecs(body.optJSONArray("models"), "sandbase")
                    val finalModels = if (provided.isNotEmpty()) {
                        provided
                    } else {
                        kotlinx.coroutines.runBlocking {
                            RnaFreeAiRouter.fetchSandBaseModels(apiKey).getOrDefault(emptyList())
                        }
                    }
                    RnaFreeAiRouter.saveSandBaseApiKey(context, apiKey, finalModels)
                    JSONObject().put("status", "OK").put("label", "SandBase").put("removed", false).put("modelCount", finalModels.size)
                }
            }
            "custom_openai", "custom" -> {
                val rawUrl = body.optString("endpointUrl").trim()
                val normalized = RnaFreeAiRouter.normalizeOpenAiBaseUrl(rawUrl)
                val idsArr = body.optJSONArray("modelIds") ?: body.optJSONArray("models")
                val modelIds = mutableListOf<String>()
                if (idsArr != null) {
                    for (i in 0 until idsArr.length()) {
                        val el = idsArr.opt(i)
                        val mid = when (el) {
                            is JSONObject -> el.optString("openAiModelId").ifBlank { el.optString("id") }.trim()
                            is String -> el.trim()
                            else -> ""
                        }
                        if (mid.isNotBlank() && mid !in modelIds) modelIds.add(mid)
                    }
                }
                if (normalized.isBlank() || modelIds.isEmpty()) {
                    RnaFreeAiRouter.saveCustomOpenAiConfig(context, "", "", emptyList())
                    JSONObject().put("status", "OK").put("label", "Custom OpenAI").put("removed", true)
                } else {
                    if (!normalized.startsWith("http://", true) && !normalized.startsWith("https://", true)) {
                        return JSONObject().put("status", "ERROR").put("message", "Invalid endpoint URL.")
                    }
                    RnaFreeAiRouter.saveCustomOpenAiConfig(context, normalized, apiKey, modelIds)
                    JSONObject().put("status", "OK").put("label", "Custom OpenAI").put("removed", false).put("modelCount", modelIds.size)
                }
            }
            else -> JSONObject().put("status", "ERROR").put("message", "Unknown provider.")
        }
    }

    fun sendAiApiConfigFromPhone(config: JSONObject, onResult: ((JSONObject?) -> Unit)? = null) {
        val tvIp = activePhoneTvIp.ifBlank { "127.0.0.1" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        val payload = JSONObject(config.toString()).apply {
            put("type", "SUBMIT_AI_API_CONFIG")
            put("deviceId", devId)
        }
        sendPhoneTcpControlPacket(tvIp = tvIp, payload = payload, onResult = onResult)
    }

    fun fetchAiStateFromTv(onResult: (JSONObject?) -> Unit) {
        val tvIp = activePhoneTvIp.ifBlank { "127.0.0.1" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        sendPhoneTcpControlPacket(
            tvIp = tvIp,
            payload = JSONObject().apply {
                put("type", "GET_AI_STATE")
                put("deviceId", devId)
            },
            onResult = onResult
        )
    }

    fun sendManageAiActionFromPhone(action: JSONObject, onResult: (JSONObject?) -> Unit) {
        val tvIp = activePhoneTvIp.ifBlank { "127.0.0.1" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        val payload = JSONObject(action.toString()).apply {
            put("type", "MANAGE_AI_ACTION")
            put("deviceId", devId)
        }
        sendPhoneTcpControlPacket(tvIp = tvIp, payload = payload, onResult = onResult)
    }

    fun sendXboxButtonEventImmediate(keyCode: Int, isDown: Boolean) {
        val bitIndex = XboxButtonBits.bitToKeyCode.entries.firstOrNull { it.value == keyCode }?.key ?: return
        activePhoneButtonBitmask = if (isDown) {
            activePhoneButtonBitmask or (1 shl bitIndex)
        } else {
            activePhoneButtonBitmask and (1 shl bitIndex).inv()
        }
    }

    fun clearActivePhoneGamepadState(isPpssppMode: Boolean = false) {
        activePhoneButtonBitmask = 0
        sendXboxGamepadFrameUdp(
            lx = 0f,
            ly = 0f,
            rx = 0f,
            ry = 0f,
            lt = 0f,
            rt = 0f,
            hatX = 0f,
            hatY = 0f,
            buttonsMask = 0,
            isPpssppMode = isPpssppMode,
            proportionalAnalog = false
        )
    }

    fun sendXboxGamepadFrameUdp(
        lx: Float,
        ly: Float,
        rx: Float,
        ry: Float,
        lt: Float,
        rt: Float,
        hatX: Float,
        hatY: Float,
        buttonsMask: Int,
        isPpssppMode: Boolean = false,
        proportionalAnalog: Boolean = false
    ) {
        val tvIp = activePhoneTvIp.ifBlank { "127.0.0.1" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        val slot = _phoneAssignedSlot.value.coerceIn(1, 2)
        activePhoneButtonBitmask = buttonsMask
        sendPhoneGamepadFrameUdp(
            tvIp = tvIp,
            deviceId = devId,
            frame = XboxGamepadFrame(
                slot = slot,
                buttonBitmask = buttonsMask,
                axisX = lx,
                axisY = ly,
                axisZ = rx,
                axisRZ = ry,
                axisLTrigger = lt,
                axisRTrigger = rt,
                axisHatX = hatX,
                axisHatY = hatY,
                isPpssppMode = isPpssppMode,
                proportionalAnalog = proportionalAnalog
            )
        )
    }

    fun sendPhoneTouchpadPacketUdp(dx: Float, dy: Float, action: String) {
        val tvIp = activePhoneTvIp.ifBlank { return }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        udpOrderedExecutor.execute {
            try {
                val sock = clientUdpSocket ?: DatagramSocket().also { clientUdpSocket = it }
                val targetAddr = if (cachedUdpTargetIp == tvIp && cachedUdpInetAddress != null) {
                    cachedUdpInetAddress!!
                } else {
                    InetAddress.getByName(tvIp).also {
                        cachedUdpTargetIp = tvIp
                        cachedUdpInetAddress = it
                    }
                }
                val msg = String.format(
                    java.util.Locale.US,
                    "TP|%s|%.2f|%.2f|%s",
                    devId,
                    dx,
                    dy,
                    action
                )
                val isSelfLoopback = tvIp == "127.0.0.1" && activePhoneBearerToken.isBlank()
                val key = if (isSelfLoopback) localProcessToken else activePhoneBearerToken
                if (key.isBlank()) return@execute
                val sessId = if (isSelfLoopback) {
                    activePhoneUdpSessionId.ifBlank { "self_sess_1".also { activePhoneUdpSessionId = it } }
                } else activePhoneUdpSessionId.ifBlank { return@execute }
                val encrypted = RnaKeystoreCrypto.encryptUdpFrame(
                    token = key,
                    deviceId = devId,
                    sessionId = sessId,
                    seq = phoneUdpSeq.incrementAndGet(),
                    plaintext = msg
                ) ?: return@execute
                val bytes = encrypted.toByteArray(Charsets.UTF_8)
                sock.send(DatagramPacket(bytes, bytes.size, targetAddr, UDP_PORT))
            } catch (_: Exception) {
            }
        }
    }

    suspend fun beamClipboardOrLinkToTv(text: String, mode: String): Pair<Boolean, String> {
        val tvIp = activePhoneTvIp.ifBlank { return false to "Not connected to TV" }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().apply {
                put("type", "BEAM_CLIPBOARD")
                put("deviceId", devId)
                put("text", text)
                put("mode", mode)
            },
            timeoutMs = 10_000
        ) ?: return false to "Could not reach TV"
        val ok = resp.optString("status") == "OK"
        return ok to resp.optString("message", if (ok) "Sent" else "Failed")
    }

    suspend fun pingFindMyTv(): Boolean {
        val tvIp = activePhoneTvIp.ifBlank { return false }
        val devId = activePhoneDeviceId.ifBlank { localProcessDeviceId }
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().apply {
                put("type", "FIND_TV")
                put("deviceId", devId)
            },
            timeoutMs = 5_000
        )
        return resp?.optString("status") == "OK"
    }

    data class TvCompanionPollStatus(
        val volumePercent: Int = 50,
        val findPhonePingId: String = "",
        val findPhoneAgeMs: Long = Long.MAX_VALUE
    )

    suspend fun pollTvCompanionStatus(): TvCompanionPollStatus? {
        val tvIp = activePhoneTvIp.ifBlank { return null }
        val resp = sendPhoneBridgeRequest(
            tvIp = tvIp,
            payload = JSONObject().put("type", "POLL_STATUS"),
            timeoutMs = 3_500
        ) ?: return null
        if (resp.optString("status") != "OK") return null
        val vol = resp.optInt("volumePercent", 50).coerceIn(0, 100)
        _phoneTvVolumePercent.value = vol
        return TvCompanionPollStatus(
            volumePercent = vol,
            findPhonePingId = resp.optString("findPhonePingId"),
            findPhoneAgeMs = resp.optLong("findPhoneAgeMs", Long.MAX_VALUE)
        )
    }
}
