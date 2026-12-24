package com.frostysys.ui.tv

import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import java.security.cert.X509Certificate

const val RNA_ADB_PACKAGE_NAME = "com.rna.adb"
const val RNA_ADB_UNIQUE_KEY = "rna_builtin_adb"
const val KEY_ADB_APP_ENABLED = "rna_adb_app_enabled"
const val KEY_ADB_FORCE_REPLACE_LAUNCHER = "rna_adb_force_replace_launcher"

enum class AdbConnectionStatus {
    DISCONNECTED,
    DISCOVERING,
    AWAITING_AUTHORIZATION,
    CONNECTED,
    ERROR
}

enum class MobileAdbInteractionMode(val id: String, val label: String) {
    TV_BRIDGE("TV_BRIDGE", "RNA TV Bridge"),
    DIRECT_PHONE("DIRECT_PHONE", "Direct Phone ADB");

    companion object {
        fun fromId(id: String?): MobileAdbInteractionMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: TV_BRIDGE
    }
}

data class AdbConnectionSnapshot(
    val status: AdbConnectionStatus = AdbConnectionStatus.DISCONNECTED,
    val host: String = "",
    val port: Int = 5555,
    val deviceBanner: String = "",
    val statusMessage: String = "Not connected",
    val isTlsSession: Boolean = false,
    val isLocalTvSession: Boolean = false,
    val rsaFingerprint: String = ""
)

data class AdbCommandResult(
    val success: Boolean,
    val output: String,
    val error: String = ""
)

data class AdbDeviceDebugState(
    val apiLevel: Int,
    val supportsWirelessDebugging: Boolean,
    val developerOptionsEnabled: Boolean,
    val usbDebuggingEnabled: Boolean,
    val wirelessDebuggingEnabled: Boolean
)

data class DiscoveredAdbService(
    val serviceName: String,
    val host: String,
    val port: Int,
    val isPairingService: Boolean
)

/**
 * Pure-Kotlin Android Debug Bridge (ADB) TCP/TLS wire protocol client, RSA-2048 authenticator,
 * Android 11+ mDNS wireless debugging discoverer, and shell/sync/screenshot/install engine.
 *
 * Works identically on:
 * - Android TV (local loopback ADB self-connection via Wireless Debugging or TCP 5555)
 * - Mobile Companion (Direct Phone-to-TV ADB over Wi-Fi, OR bridged through RNA TV's live ADB session)
 */
object RnaAdbEngine {

    private const val PREFS_NAME = "rna_adb_engine_prefs"
    const val KEY_USE_ADB_REMOTE_INPUT = "use_adb_remote_input"
    const val KEY_USE_ADB_KEYBOARD_IME = "use_adb_keyboard_ime"
    const val KEY_ALLOW_MOBILE_ADB_BRIDGE = "allow_mobile_adb_bridge"
    const val KEY_LAST_ADB_HOST = "last_adb_host"
    const val KEY_LAST_ADB_PORT = "last_adb_port"
    const val KEY_MOBILE_ADB_MODE = "mobile_adb_interaction_mode"
    const val KEY_MOBILE_REMOTE_USE_ADB = "mobile_remote_use_adb"

    // ADB Wire Protocol Command Magic Constants (little-endian ASCII)
    private const val A_SYNC = 0x434E5953 // "SYNC"
    private const val A_CNXN = 0x4E584E43 // "CNXN"
    private const val A_OPEN = 0x4E45504F // "OPEN"
    private const val A_OKAY = 0x59414B4F // "OKAY"
    private const val A_CLSE = 0x45534C43 // "CLSE"
    private const val A_WRTE = 0x45545257 // "WRTE"
    private const val A_AUTH = 0x48545541 // "AUTH"
    private const val A_STLS = 0x534C5453 // "STLS"

    private const val AUTH_TOKEN = 1
    private const val AUTH_SIGNATURE = 2
    private const val AUTH_RSAPUBLICKEY = 3

    private const val ADB_PROTOCOL_VERSION = 0x01000001
    private const val ADB_MAX_DATA = 256 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ioMutex = Mutex()
    private val nextLocalStreamId = AtomicInteger(1)

    @Volatile
    private var activeSocket: Socket? = null

    @Volatile
    private var activeInput: DataInputStream? = null

    @Volatile
    private var activeOutput: OutputStream? = null

    @Volatile
    private var cachedKeyPair: KeyPair? = null

    @Volatile
    private var useAdbRemoteInputCached: Boolean = false

    @Volatile
    private var useAdbKeyboardImeCached: Boolean = false

    @Volatile
    private var allowMobileBridgeCached: Boolean = true

    private val _connectionState = MutableStateFlow(AdbConnectionSnapshot())
    val connectionState: StateFlow<AdbConnectionSnapshot> = _connectionState.asStateFlow()

    val isConnected: Boolean
        get() = _connectionState.value.status == AdbConnectionStatus.CONNECTED &&
            activeSocket?.isConnected == true &&
            activeSocket?.isClosed == false

    // ══════════════════════════════════════════════════════════════════════════
    // SETTINGS & DEVELOPER OPTIONS INSPECTION
    // ══════════════════════════════════════════════════════════════════════════

    fun syncPreferences(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        useAdbRemoteInputCached = prefs.getBoolean(KEY_USE_ADB_REMOTE_INPUT, false)
        useAdbKeyboardImeCached = prefs.getBoolean(KEY_USE_ADB_KEYBOARD_IME, false)
        allowMobileBridgeCached = prefs.getBoolean(KEY_ALLOW_MOBILE_ADB_BRIDGE, true)
    }

    fun isAdbRemoteInputEnabled(context: Context? = null): Boolean {
        if (context != null) syncPreferences(context)
        return useAdbRemoteInputCached
    }

    fun setAdbRemoteInputEnabled(context: Context, enabled: Boolean) {
        useAdbRemoteInputCached = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_USE_ADB_REMOTE_INPUT, enabled).apply()
    }

    fun isAdbKeyboardImeEnabled(context: Context? = null): Boolean {
        if (context != null) syncPreferences(context)
        return useAdbKeyboardImeCached
    }

    fun setAdbKeyboardImeEnabled(context: Context, enabled: Boolean) {
        useAdbKeyboardImeCached = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_USE_ADB_KEYBOARD_IME, enabled).apply()
    }

    fun isMobileBridgeAllowed(context: Context? = null): Boolean {
        if (context != null) syncPreferences(context)
        return allowMobileBridgeCached
    }

    fun setMobileBridgeAllowed(context: Context, enabled: Boolean) {
        allowMobileBridgeCached = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ALLOW_MOBILE_ADB_BRIDGE, enabled).apply()
    }

    fun getMobileInteractionMode(context: Context): MobileAdbInteractionMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_MOBILE_ADB_MODE, MobileAdbInteractionMode.TV_BRIDGE.id)
        if (id.equals("AUTO", ignoreCase = true)) {
            prefs.edit().putString(KEY_MOBILE_ADB_MODE, MobileAdbInteractionMode.TV_BRIDGE.id).apply()
            return MobileAdbInteractionMode.TV_BRIDGE
        }
        return MobileAdbInteractionMode.fromId(id)
    }

    fun setMobileInteractionMode(context: Context, mode: MobileAdbInteractionMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MOBILE_ADB_MODE, mode.id).apply()
    }

    fun isMobileRemoteUsingAdb(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MOBILE_REMOTE_USE_ADB, false)
    }

    fun setMobileRemoteUsingAdb(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_MOBILE_REMOTE_USE_ADB, enabled).apply()
    }

    fun getLastHost(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_ADB_HOST, "").orEmpty()

    fun getLastPort(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_LAST_ADB_PORT, 5555)

    private fun saveLastEndpoint(context: Context, host: String, port: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_ADB_HOST, host)
            .putInt(KEY_LAST_ADB_PORT, port)
            .apply()
    }

    fun inspectDeviceDebugState(context: Context): AdbDeviceDebugState {
        val cr = context.contentResolver
        val devEnabled = runCatching {
            Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        }.getOrDefault(false)
        val usbEnabled = runCatching {
            Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0) == 1
        }.getOrDefault(false)
        val wifiEnabled = runCatching {
            Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1
        }.getOrDefault(false)
        return AdbDeviceDebugState(
            apiLevel = Build.VERSION.SDK_INT,
            supportsWirelessDebugging = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
            developerOptionsEnabled = devEnabled,
            usbDebuggingEnabled = usbEnabled,
            wirelessDebuggingEnabled = wifiEnabled
        )
    }

    fun openDeveloperOptions(context: Context): Boolean {
        val intents = listOf(
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: Exception) {}
        }
        return false
    }

    fun openAboutDeviceSettings(context: Context): Boolean {
        val intents = listOf(
            Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: Exception) {}
        }
        return false
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ANDROID 11+ WIRELESS DEBUGGING mDNS DISCOVERY (_adb-tls-connect._tcp.)
    // ══════════════════════════════════════════════════════════════════════════

    suspend fun discoverWirelessAdbServices(
        context: Context,
        timeoutMs: Long = 3_200L
    ): List<DiscoveredAdbService> = withContext(Dispatchers.IO) {
        val found = mutableListOf<DiscoveredAdbService>()
        val nsdManager = runCatching {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return@withContext emptyList()

        val servicesToScan = listOf(
            "_adb-tls-connect._tcp." to false,
            "_adb._tcp." to false,
            "_adb-tls-pairing._tcp." to true
        )

        val listeners = mutableListOf<NsdManager.DiscoveryListener>()

        try {
            for ((serviceType, isPairing) in servicesToScan) {
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        runCatching {
                            nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val hostAddr = info.host?.hostAddress ?: return
                                    val port = info.port
                                    if (port > 0) {
                                        synchronized(found) {
                                            if (found.none { it.host == hostAddr && it.port == port }) {
                                                found.add(
                                                    DiscoveredAdbService(
                                                        serviceName = info.serviceName.orEmpty(),
                                                        host = hostAddr,
                                                        port = port,
                                                        isPairingService = isPairing
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            })
                        }
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                runCatching {
                    nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                    listeners.add(listener)
                }
            }
            delay(timeoutMs)
        } finally {
            listeners.forEach { listener ->
                runCatching { nsdManager.stopServiceDiscovery(listener) }
            }
        }

        synchronized(found) { found.toList() }
    }

    /**
     * Automatically discovers and connects to the local TV's ADB daemon:
     * 1. On Android 11+: Discovers the active `_adb-tls-connect._tcp.` Wireless Debugging port via NsdManager.
     * 2. Also checks last known port and classic TCP/IP port 5555 (Android 6–10 & adb tcpip 5555).
     * 3. Sends RSA public key auth so the TV displays the native "Allow debugging?" prompt.
     */
    suspend fun autoConnectLocalTv(
        context: Context,
        manualPort: Int? = null
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        syncPreferences(context)
        val fp = getRsaFingerprint(context)
        _connectionState.value = AdbConnectionSnapshot(
            status = AdbConnectionStatus.DISCOVERING,
            host = "127.0.0.1",
            port = manualPort ?: 5555,
            statusMessage = "Scanning for active TV Wireless / USB Debugging port...",
            isLocalTvSession = true,
            rsaFingerprint = fp
        )

        val candidateEndpoints = linkedSetOf<Pair<String, Int>>()
        if (manualPort != null && manualPort in 1..65535) {
            candidateEndpoints.add("127.0.0.1" to manualPort)
        }

        val discovered = discoverWirelessAdbServices(context, timeoutMs = 2_400L)
        discovered.filter { !it.isPairingService }.forEach { svc ->
            candidateEndpoints.add("127.0.0.1" to svc.port)
            candidateEndpoints.add(svc.host to svc.port)
        }

        val lastPort = getLastPort(context)
        if (lastPort in 1..65535 && lastPort != 5555) {
            candidateEndpoints.add("127.0.0.1" to lastPort)
        }
        candidateEndpoints.add("127.0.0.1" to 5555)

        var lastErr = "No active ADB port responded. Make sure USB Debugging (or Wireless Debugging on Android 11+) is turned ON."
        for ((host, port) in candidateEndpoints) {
            val res = connect(context = context, host = host, port = port, isLocalTv = true)
            if (res.success) return@withContext res
            if (res.error.isNotBlank()) lastErr = res.error
        }

        _connectionState.value = AdbConnectionSnapshot(
            status = AdbConnectionStatus.ERROR,
            host = "127.0.0.1",
            port = manualPort ?: 5555,
            statusMessage = lastErr,
            isLocalTvSession = true,
            rsaFingerprint = fp
        )
        AdbCommandResult(success = false, output = "", error = lastErr)
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ANDROID 11+ / TV 13+ WIRELESS DEBUGGING PAIRING (SPAKE2 + TLSv1.3)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Pairs this device's ADB RSA key with an Android 11+ phone or Android 13+ TV using the
     * Wireless Debugging IP, Pairing Port, and 6-digit Pairing Code (`adb pair`).
     * After pairing succeeds, call [connect] with the device's separate Connection Port.
     */
    suspend fun pairWirelessDebugging(
        context: Context,
        host: String,
        pairingPort: Int,
        pairingCode: String
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val cleanCode = pairingCode.filter { it.isDigit() }
        if (cleanHost.isBlank()) {
            return@withContext AdbCommandResult(false, "", "Enter device IP address.")
        }
        if (pairingPort !in 1..65535) {
            return@withContext AdbCommandResult(false, "", "Enter a valid pairing port (1–65535).")
        }
        if (cleanCode.length != 6) {
            return@withContext AdbCommandResult(false, "", "Enter the 6-digit pairing code.")
        }

        val keyPair = getOrCreateKeyPair(context)
        val rawSocket = Socket()
        var sslSocket: SSLSocket? = null
        try {
            rawSocket.connect(InetSocketAddress(cleanHost, pairingPort), 5_000)
            rawSocket.tcpNoDelay = true
            rawSocket.soTimeout = 15_000

            val sslCtx = createAdbTlsContext(keyPair)
            val created = sslCtx.socketFactory.createSocket(
                rawSocket,
                cleanHost,
                pairingPort,
                true
            ) as SSLSocket
            sslSocket = created
            created.useClientMode = true
            if (created.supportedProtocols.contains("TLSv1.3")) {
                created.enabledProtocols = arrayOf("TLSv1.3")
            }
            created.startHandshake()

            val pubPayload = buildAdbPublicKeyPayload(keyPair.public as RSAPublicKey)
            RnaAdbSpake2.performPairingHandshake(created, cleanCode, pubPayload)
            AdbCommandResult(
                success = true,
                output = "Paired with $cleanHost:$pairingPort. Now connect using the Connection Port."
            )
        } catch (e: Exception) {
            AdbCommandResult(
                success = false,
                output = "",
                error = e.message?.takeIf { it.isNotBlank() } ?: "Pairing failed (${e.javaClass.simpleName})."
            )
        } finally {
            runCatching { sslSocket?.close() }
            runCatching { rawSocket.close() }
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // CORE ADB TCP + RSA AUTH + TLS HANDSHAKE
    // ══════════════════════════════════════════════════════════════════════════

    suspend fun connect(
        context: Context,
        host: String,
        port: Int,
        isLocalTv: Boolean = host == "127.0.0.1" || host == "localhost"
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            disconnectLocked()
            val cleanHost = host.trim()
            if (cleanHost.isBlank() || port !in 1..65535) {
                return@withLock AdbCommandResult(false, "", "Invalid host or port ($cleanHost:$port)")
            }

            val keyPair = getOrCreateKeyPair(context)
            val fingerprint = computeFingerprint(keyPair.public as RSAPublicKey)

            _connectionState.value = AdbConnectionSnapshot(
                status = AdbConnectionStatus.DISCOVERING,
                host = cleanHost,
                port = port,
                statusMessage = "Connecting to $cleanHost:$port...",
                isLocalTvSession = isLocalTv,
                rsaFingerprint = fingerprint
            )

            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(cleanHost, port), 4_500)
                socket.tcpNoDelay = true
                socket.soTimeout = 35_000 // Allow user time to click "Allow" on TV authorization prompt!

                var activeSock: Socket = socket
                var input = DataInputStream(activeSock.getInputStream())
                var output = activeSock.getOutputStream()
                var usedTls = false

                // Send CNXN handshake banner
                val bannerBytes = "host::features=shell_v2,cmd,stat_v2,ls_v2\u0000".toByteArray(StandardCharsets.UTF_8)
                writePacket(output, A_CNXN, ADB_PROTOCOL_VERSION, ADB_MAX_DATA, bannerBytes)

                var sentSignature = false
                var sentPublicKey = false
                var connectedBanner = ""

                val deadlineMs = System.currentTimeMillis() + 45_000L
                while (System.currentTimeMillis() < deadlineMs) {
                    val pkt = readPacket(input)
                        ?: throw IllegalStateException("ADB closed connection (check Wireless/USB Debugging prompt on TV)")

                    when (pkt.command) {
                        A_CNXN -> {
                            connectedBanner = String(pkt.payload, StandardCharsets.UTF_8).trimEnd('\u0000')
                            break
                        }

                        A_STLS -> {
                            // Android 11+ Wireless Debugging upgrades connection to TLS 1.3/1.2
                            writePacket(output, A_STLS, 0x01000000, 0, ByteArray(0))
                            val sslCtx = createAdbTlsContext(keyPair)
                            val sslSocket = sslCtx.socketFactory.createSocket(
                                activeSock,
                                cleanHost,
                                port,
                                true
                            ) as SSLSocket
                            sslSocket.useClientMode = true
                            sslSocket.startHandshake()
                            activeSock = sslSocket
                            input = DataInputStream(activeSock.getInputStream())
                            output = activeSock.getOutputStream()
                            usedTls = true
                        }

                        A_AUTH -> {
                            if (pkt.arg0 == AUTH_TOKEN) {
                                if (!sentSignature) {
                                    sentSignature = true
                                    val sig = signAdbToken(keyPair.private, pkt.payload)
                                    writePacket(output, A_AUTH, AUTH_SIGNATURE, 0, sig)
                                } else if (!sentPublicKey) {
                                    sentPublicKey = true
                                    _connectionState.value = AdbConnectionSnapshot(
                                        status = AdbConnectionStatus.AWAITING_AUTHORIZATION,
                                        host = cleanHost,
                                        port = port,
                                        statusMessage = "Tap 'Allow' on the TV debugging prompt to finish connecting!",
                                        isTlsSession = usedTls,
                                        isLocalTvSession = isLocalTv,
                                        rsaFingerprint = fingerprint
                                    )
                                    val pubPayload = buildAdbPublicKeyPayload(keyPair.public as RSAPublicKey)
                                    writePacket(output, A_AUTH, AUTH_RSAPUBLICKEY, 0, pubPayload)
                                } else {
                                    throw IllegalStateException("ADB authorization was declined on TV.")
                                }
                            }
                        }

                        else -> {
                            // Ignore unrelated control frames during handshake
                        }
                    }
                }

                if (connectedBanner.isEmpty()) {
                    throw IllegalStateException("Timed out waiting for TV debugging authorization.")
                }

                activeSock.soTimeout = 20_000
                activeSocket = activeSock
                activeInput = input
                activeOutput = output
                saveLastEndpoint(context, cleanHost, port)

                _connectionState.value = AdbConnectionSnapshot(
                    status = AdbConnectionStatus.CONNECTED,
                    host = cleanHost,
                    port = port,
                    deviceBanner = connectedBanner,
                    statusMessage = "Connected to $cleanHost:$port",
                    isTlsSession = usedTls,
                    isLocalTvSession = isLocalTv,
                    rsaFingerprint = fingerprint
                )

                AdbCommandResult(success = true, output = connectedBanner)
            } catch (e: Exception) {
                runCatching { socket.close() }
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "Connection refused on $cleanHost:$port"
                _connectionState.value = AdbConnectionSnapshot(
                    status = AdbConnectionStatus.ERROR,
                    host = cleanHost,
                    port = port,
                    statusMessage = msg,
                    isLocalTvSession = isLocalTv,
                    rsaFingerprint = fingerprint
                )
                AdbCommandResult(success = false, output = "", error = msg)
            }
        }
    }

    fun disconnect() {
        scope.launch {
            ioMutex.withLock {
                disconnectLocked()
                _connectionState.value = AdbConnectionSnapshot(
                    status = AdbConnectionStatus.DISCONNECTED,
                    statusMessage = "Disconnected"
                )
            }
        }
    }

    private fun disconnectLocked() {
        runCatching { activeInput?.close() }
        runCatching { activeOutput?.close() }
        runCatching { activeSocket?.close() }
        activeInput = null
        activeOutput = null
        activeSocket = null
    }

    // ══════════════════════════════════════════════════════════════════════════
    // SHELL EXECUTION, BINARY EXEC, SYNC FILE PUSH, APK INSTALL & SCREENSHOT
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Runs an ADB shell command over the active ADB connection.
     * Supports standard `pm`, `am`, `settings`, `wm`, `input`, `dumpsys`, and arbitrary `sh`/bash commands.
     */
    suspend fun executeShell(
        command: String,
        timeoutMs: Long = 20_000L
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return@withContext AdbCommandResult(false, "", "Empty command")
        val resultBytes = openAndReadStream("shell:$trimmed", timeoutMs)
            ?: return@withContext AdbCommandResult(
                success = false,
                output = "",
                error = if (isConnected) "ADB stream closed unexpectedly" else "Not connected to ADB"
            )
        val text = String(resultBytes, StandardCharsets.UTF_8)
            .replace("\r\n", "\n")
            .trimEnd()
        AdbCommandResult(success = true, output = text)
    }

    /**
     * Fires a quick non-blocking ADB shell command (used for ultra-responsive ADB Remote keyevents/text).
     */
    fun fireAndForgetShellAsync(command: String) {
        if (!isConnected) return
        scope.launch {
            runCatching { executeShell(command, timeoutMs = 4_000L) }
        }
    }

    /**
     * Captures a lossless raw PNG screenshot of the connected TV using ADB `exec:screencap -p`
     * (falls back to `shell:screencap -p /data/local/tmp/rna_cap.png && base64` if `exec:` is unsupported).
     */
    suspend fun captureScreenshotPng(): ByteArray? = withContext(Dispatchers.IO) {
        if (!isConnected) return@withContext null
        // 1. Most reliable across all Android TV versions: capture to temp file + binary ADB sync pull
        val tmpRemote = "/data/local/tmp/rna_cap_${System.currentTimeMillis()}.png"
        val capRes = executeShell("screencap -p \"$tmpRemote\"", timeoutMs = 15_000L)
        if (capRes.success) {
            val baos = java.io.ByteArrayOutputStream()
            val pullRes = pullStream(tmpRemote, baos)
            executeShell("rm -f \"$tmpRemote\"", timeoutMs = 5_000L)
            val pulled = baos.toByteArray()
            if (pullRes.success && pulled.size > 24 &&
                pulled[0] == 0x89.toByte() && pulled[1] == 0x50.toByte() &&
                pulled[2] == 0x4E.toByte() && pulled[3] == 0x47.toByte()
            ) {
                return@withContext pulled
            }
        }
        // 2. Fallback: raw exec:screencap -p stream
        val rawExec = openAndReadStream("exec:screencap -p", timeoutMs = 15_000L)
        if (rawExec != null && rawExec.size > 24 &&
            rawExec[0] == 0x89.toByte() && rawExec[1] == 0x50.toByte() &&
            rawExec[2] == 0x4E.toByte() && rawExec[3] == 0x47.toByte()
        ) {
            return@withContext rawExec
        }
        // 3. Last resort: base64 over shell
        val b64Res = executeShell(
            "screencap -p /data/local/tmp/rna_cap.png && base64 /data/local/tmp/rna_cap.png && rm -f /data/local/tmp/rna_cap.png",
            timeoutMs = 20_000L
        )
        if (b64Res.success && b64Res.output.isNotBlank()) {
            return@withContext runCatching {
                Base64.decode(b64Res.output.replace("\n", "").replace("\r", ""), Base64.DEFAULT)
            }.getOrNull()
        }
        null
    }

    /**
     * Pushes a local file directly to the connected Android TV using the authentic ADB `sync:` protocol
     * (`SEND` + 64 KB `DATA` chunks + `DONE`).
     */
    suspend fun pushFile(
        localFile: File,
        remotePath: String,
        onProgress: ((Float) -> Unit)? = null
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        if (!localFile.exists()) return@withContext AdbCommandResult(false, "", "File does not exist")
        val totalLen = localFile.length().coerceAtLeast(1L)
        FileInputStream(localFile).use { fis ->
            pushStream(
                inputStream = fis,
                totalBytes = totalLen,
                remotePath = remotePath,
                onProgress = onProgress
            )
        }
    }

    suspend fun pushStream(
        inputStream: InputStream,
        totalBytes: Long,
        remotePath: String,
        onProgress: ((Float) -> Unit)? = null
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val inp = activeInput
            val out = activeOutput
            if (inp == null || out == null || !isConnected) {
                return@withLock AdbCommandResult(false, "", "Not connected to ADB")
            }

            val localId = nextLocalStreamId.getAndIncrement()
            var remoteId = 0

            try {
                // Open "sync:" stream
                val dest = "sync:\u0000".toByteArray(StandardCharsets.UTF_8)
                writePacket(out, A_OPEN, localId, 0, dest)

                while (true) {
                    val pkt = readPacket(inp) ?: return@withLock AdbCommandResult(false, "", "ADB closed during sync open")
                    if (pkt.command == A_OKAY && pkt.arg1 == localId) {
                        remoteId = pkt.arg0
                        break
                    } else if (pkt.command == A_CLSE && pkt.arg1 == localId) {
                        return@withLock AdbCommandResult(false, "", "ADB refused sync stream")
                    }
                }

                // Send SEND header: "SEND" + le32(len) + "<remotePath>,0644"
                val pathMode = "$remotePath,33188".toByteArray(StandardCharsets.UTF_8) // 0100644
                val sendHeader = ByteBuffer.allocate(8 + pathMode.size).order(ByteOrder.LITTLE_ENDIAN)
                sendHeader.put("SEND".toByteArray(StandardCharsets.US_ASCII))
                sendHeader.putInt(pathMode.size)
                sendHeader.put(pathMode)
                writeAdbStreamChunk(inp, out, localId, remoteId, sendHeader.array())

                // Stream DATA chunks (up to 48 KB per chunk so header + chunk fits cleanly inside ADB_MAX_DATA)
                val readBuf = ByteArray(48 * 1024)
                var sentSoFar = 0L
                while (true) {
                    val read = inputStream.read(readBuf)
                    if (read <= 0) break
                    val chunkBuf = ByteBuffer.allocate(8 + read).order(ByteOrder.LITTLE_ENDIAN)
                    chunkBuf.put("DATA".toByteArray(StandardCharsets.US_ASCII))
                    chunkBuf.putInt(read)
                    chunkBuf.put(readBuf, 0, read)
                    writeAdbStreamChunk(inp, out, localId, remoteId, chunkBuf.array())
                    sentSoFar += read
                    if (totalBytes > 0L) {
                        onProgress?.invoke((sentSoFar.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                    }
                }

                // Send DONE + mtime seconds
                val mtimeSec = (System.currentTimeMillis() / 1000L).toInt()
                val doneBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                doneBuf.put("DONE".toByteArray(StandardCharsets.US_ASCII))
                doneBuf.putInt(mtimeSec)
                writeAdbStreamChunk(inp, out, localId, remoteId, doneBuf.array())

                // Read OKAY/FAIL sync reply
                var syncOk = false
                var syncErr = ""
                val replyDeadline = System.currentTimeMillis() + 12_000L
                while (System.currentTimeMillis() < replyDeadline) {
                    val pkt = readPacket(inp) ?: break
                    if (pkt.command == A_WRTE && pkt.arg1 == localId) {
                        writePacket(out, A_OKAY, localId, remoteId, ByteArray(0))
                        if (pkt.payload.size >= 4) {
                            val tag = String(pkt.payload, 0, 4, StandardCharsets.US_ASCII)
                            if (tag == "OKAY") {
                                syncOk = true
                                break
                            } else if (tag == "FAIL") {
                                syncErr = if (pkt.payload.size > 8) {
                                    String(pkt.payload, 8, pkt.payload.size - 8, StandardCharsets.UTF_8)
                                } else "ADB sync FAIL"
                                break
                            }
                        }
                    } else if (pkt.command == A_CLSE && pkt.arg1 == localId) {
                        break
                    }
                }

                // Close sync stream
                val quitBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                quitBuf.put("QUIT".toByteArray(StandardCharsets.US_ASCII))
                quitBuf.putInt(0)
                runCatching { writePacket(out, A_WRTE, localId, remoteId, quitBuf.array()) }
                runCatching { writePacket(out, A_CLSE, localId, remoteId, ByteArray(0)) }

                onProgress?.invoke(1f)
                if (syncOk) {
                    AdbCommandResult(true, "Transferred to $remotePath")
                } else {
                    AdbCommandResult(false, "", syncErr.ifBlank { "ADB file transfer failed" })
                }
            } catch (e: Exception) {
                AdbCommandResult(false, "", e.message ?: "ADB sync error")
            }
        }
    }

    /**
     * Pushes an APK to `/data/local/tmp/` and installs it cleanly on the TV via `pm install -r -g`.
     */
    suspend fun installApkStream(
        inputStream: InputStream,
        totalBytes: Long,
        fileName: String,
        onProgress: ((Float) -> Unit)? = null
    ): AdbCommandResult {
        val safeName = fileName.replace("[^a-zA-Z0-9._-]".toRegex(), "_").ifBlank { "rna_app.apk" }
        val remoteTmp = "/data/local/tmp/rna_${System.currentTimeMillis()}_$safeName"
        val pushRes = pushStream(inputStream, totalBytes, remoteTmp) { frac ->
            onProgress?.invoke(frac * 0.85f)
        }
        if (!pushRes.success) return pushRes

        val installRes = executeShell("pm install -r -g \"$remoteTmp\" ; rm -f \"$remoteTmp\"", timeoutMs = 60_000L)
        onProgress?.invoke(1f)
        val ok = installRes.success && installRes.output.contains("Success", ignoreCase = true)
        return AdbCommandResult(
            success = ok,
            output = installRes.output,
            error = if (ok) "" else installRes.output.ifBlank { installRes.error }
        )
    }

    suspend fun installApkFile(
        apkFile: File,
        onProgress: ((Float) -> Unit)? = null
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        if (!apkFile.exists()) return@withContext AdbCommandResult(false, "", "APK file not found")
        FileInputStream(apkFile).use { fis ->
            installApkStream(fis, apkFile.length().coerceAtLeast(1L), apkFile.name, onProgress)
        }
    }

    /**
     * Pulls a remote file directly from the connected Android TV using the authentic ADB `sync:RECV` protocol.
     * Handles chunk fragmentation across ADB WRTE packet boundaries cleanly.
     */
    suspend fun pullStream(
        remotePath: String,
        outputStream: OutputStream,
        expectedBytes: Long = -1L,
        onProgress: ((Float) -> Unit)? = null
    ): AdbCommandResult = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val inp = activeInput
            val out = activeOutput
            if (inp == null || out == null || !isConnected) {
                return@withLock AdbCommandResult(false, "", "Not connected to ADB")
            }

            val localId = nextLocalStreamId.getAndIncrement()
            var remoteId = 0

            try {
                val dest = "sync:\u0000".toByteArray(StandardCharsets.UTF_8)
                writePacket(out, A_OPEN, localId, 0, dest)

                while (true) {
                    val pkt = readPacket(inp) ?: return@withLock AdbCommandResult(false, "", "ADB closed during sync open")
                    if (pkt.command == A_OKAY && pkt.arg1 == localId) {
                        remoteId = pkt.arg0
                        break
                    } else if (pkt.command == A_CLSE && pkt.arg1 == localId) {
                        return@withLock AdbCommandResult(false, "", "ADB refused sync stream")
                    }
                }

                // Send RECV header: "RECV" + le32(len) + path
                val pathBytes = remotePath.toByteArray(StandardCharsets.UTF_8)
                val recvHeader = ByteBuffer.allocate(8 + pathBytes.size).order(ByteOrder.LITTLE_ENDIAN)
                recvHeader.put("RECV".toByteArray(StandardCharsets.US_ASCII))
                recvHeader.putInt(pathBytes.size)
                recvHeader.put(pathBytes)
                writeAdbStreamChunk(inp, out, localId, remoteId, recvHeader.array())

                val pending = ByteArrayOutputStream()
                var pendingOffset = 0
                var pendingData = ByteArray(0)

                fun ensureBytes(needed: Int): Boolean {
                    while (pendingData.size - pendingOffset < needed) {
                        // Compact remaining bytes before reading next WRTE packet
                        val remaining = pendingData.size - pendingOffset
                        pending.reset()
                        if (remaining > 0) {
                            pending.write(pendingData, pendingOffset, remaining)
                        }
                        pendingOffset = 0
                        var gotChunk = false
                        while (!gotChunk) {
                            val pkt = readPacket(inp) ?: return false
                            if (pkt.command == A_WRTE && pkt.arg1 == localId) {
                                writePacket(out, A_OKAY, localId, remoteId, ByteArray(0))
                                if (pkt.payload.isNotEmpty()) {
                                    pending.write(pkt.payload)
                                    gotChunk = true
                                }
                            } else if (pkt.command == A_CLSE && pkt.arg1 == localId) {
                                pendingData = pending.toByteArray()
                                return pendingData.size >= needed
                            }
                        }
                        pendingData = pending.toByteArray()
                    }
                    return true
                }

                fun readExactBytes(count: Int): ByteArray? {
                    if (count == 0) return ByteArray(0)
                    if (!ensureBytes(count)) return null
                    val slice = pendingData.copyOfRange(pendingOffset, pendingOffset + count)
                    pendingOffset += count
                    return slice
                }

                var receivedBytes = 0L
                var done = false
                var failMsg = ""

                while (!done) {
                    val hdr = readExactBytes(8) ?: run {
                        failMsg = "Unexpected end of ADB sync stream"
                        break
                    }
                    val tag = String(hdr, 0, 4, StandardCharsets.US_ASCII)
                    val len = ByteBuffer.wrap(hdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    when (tag) {
                        "DATA" -> {
                            if (len < 0 || len > 4 * 1024 * 1024) {
                                failMsg = "Invalid sync DATA chunk size: $len"
                                break
                            }
                            val chunk = readExactBytes(len) ?: run {
                                failMsg = "Truncated sync DATA chunk"
                                break
                            }
                            outputStream.write(chunk)
                            receivedBytes += len
                            if (expectedBytes > 0L) {
                                onProgress?.invoke((receivedBytes.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 0.99f))
                            }
                        }
                        "DONE" -> {
                            done = true
                        }
                        "FAIL" -> {
                            val msgBytes = if (len in 1..4096) readExactBytes(len) else null
                            failMsg = msgBytes?.toString(StandardCharsets.UTF_8) ?: "ADB sync RECV failed"
                            break
                        }
                        else -> {
                            failMsg = "Unexpected sync tag: $tag"
                            break
                        }
                    }
                }

                outputStream.flush()
                val quitBuf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                quitBuf.put("QUIT".toByteArray(StandardCharsets.US_ASCII))
                quitBuf.putInt(0)
                runCatching { writePacket(out, A_WRTE, localId, remoteId, quitBuf.array()) }
                runCatching { writePacket(out, A_CLSE, localId, remoteId, ByteArray(0)) }

                onProgress?.invoke(1f)
                if (done) {
                    AdbCommandResult(true, "Pulled $receivedBytes bytes from $remotePath")
                } else {
                    AdbCommandResult(false, "", failMsg.ifBlank { "ADB file pull failed" })
                }
            } catch (e: Exception) {
                AdbCommandResult(false, "", e.message ?: "ADB pull error")
            }
        }
    }

    suspend fun getRemoteFileSize(remotePath: String): Long {
        val res = executeShell("stat -c %s \"$remotePath\" 2>/dev/null || wc -c < \"$remotePath\" 2>/dev/null")
        return res.output.trim().lines().firstOrNull()?.trim()?.toLongOrNull() ?: -1L
    }

    suspend fun startRemoteScreenRecording(remotePath: String): AdbCommandResult {
        val safePath = remotePath.replace("\"", "")
        // Detach completely via setsid/nohup + closed stdin/stdout/stderr so closing the ADB shell stream does NOT send SIGHUP and kill screenrecord after 350ms
        val cmd = "rm -f \"$safePath\" ; " +
            "(if command -v setsid >/dev/null 2>&1; then setsid screenrecord --bit-rate 4000000 --time-limit 180 \"$safePath\" </dev/null >/dev/null 2>&1 & " +
            "else nohup screenrecord --bit-rate 4000000 --time-limit 180 \"$safePath\" </dev/null >/dev/null 2>&1 & fi) ; " +
            "sleep 0.45 ; pidof screenrecord || ps -A 2>/dev/null | grep screenrecord | head -n 1 || ps | grep screenrecord | head -n 1"
        val res = executeShell(cmd, timeoutMs = 8_000L)
        if (!res.success) return res
        val pid = Regex("\\b\\d{2,7}\\b").find(res.output)?.value.orEmpty()
        if (pid.isBlank()) {
            return AdbCommandResult(false, "", "screenrecord did not stay running on this device")
        }
        return AdbCommandResult(true, pid, "")
    }

    suspend fun stopRemoteScreenRecording(pid: String = ""): AdbCommandResult {
        val killCmd = if (pid.isNotBlank() && pid.all { it.isDigit() }) {
            "kill -2 $pid 2>/dev/null || killall -2 screenrecord 2>/dev/null || pkill -2 screenrecord 2>/dev/null"
        } else {
            "killall -2 screenrecord 2>/dev/null || pkill -2 screenrecord 2>/dev/null"
        }
        val res = executeShell("$killCmd ; sleep 1.4 ; echo STOPPED", timeoutMs = 10_000L)
        return res
    }

    // ══════════════════════════════════════════════════════════════════════════
    // HIGH-LEVEL ADB SYSTEM & APP HELPERS
    // ══════════════════════════════════════════════════════════════════════════

    private val SAFE_PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9._-]+$")

    private fun isSafePackageName(pkg: String): Boolean {
        val clean = pkg.trim()
        return clean.isNotEmpty() &&
            clean.length <= 128 &&
            SAFE_PACKAGE_NAME_REGEX.matches(clean) &&
            !clean.contains("WebContainerActivity", ignoreCase = true)
    }

    suspend fun disablePackage(packageName: String): AdbCommandResult {
        val pkg = packageName.trim()
        if (!isSafePackageName(pkg)) return AdbCommandResult(false, "", "Invalid package name")
        val res = executeShell("pm disable-user --user 0 $pkg")
        val ok = res.success && (res.output.contains("disabled", ignoreCase = true) || res.output.contains("new state", ignoreCase = true))
        return res.copy(success = ok, error = if (ok) "" else res.output.ifBlank { res.error })
    }

    suspend fun enablePackage(packageName: String): AdbCommandResult {
        val pkg = packageName.trim()
        if (!isSafePackageName(pkg)) return AdbCommandResult(false, "", "Invalid package name")
        val res = executeShell("pm enable --user 0 $pkg || pm enable $pkg")
        val ok = res.success && res.output.contains("enabled", ignoreCase = true)
        return res.copy(success = ok, error = if (ok) "" else res.output.ifBlank { res.error })
    }

    suspend fun uninstallPackage(packageName: String, isSystemApp: Boolean): AdbCommandResult {
        val pkg = packageName.trim()
        if (!isSafePackageName(pkg)) return AdbCommandResult(false, "", "Invalid package name")
        val cmd = if (isSystemApp) "pm uninstall -k --user 0 $pkg" else "pm uninstall $pkg"
        val res = executeShell(cmd)
        val ok = res.success && res.output.contains("Success", ignoreCase = true)
        return res.copy(success = ok, error = if (ok) "" else res.output.ifBlank { res.error })
    }

    suspend fun forceStopPackage(packageName: String): AdbCommandResult {
        val pkg = packageName.trim()
        if (!isSafePackageName(pkg)) return AdbCommandResult(false, "", "Invalid package name")
        return executeShell("am force-stop $pkg")
    }

    suspend fun clearPackageCache(packageName: String): AdbCommandResult {
        val pkg = packageName.trim()
        if (!isSafePackageName(pkg)) return AdbCommandResult(false, "", "Invalid package name")
        return executeShell("pm trim-caches 999999999999 && am force-stop $pkg")
    }

    suspend fun launchPackage(packageName: String): AdbCommandResult {
        val pkg = packageName.trim()
        if (!isSafePackageName(pkg)) return AdbCommandResult(false, "", "Invalid package name")
        return executeShell("monkey -p $pkg -c android.intent.category.LEANBACK_LAUNCHER 1 || monkey -p $pkg -c android.intent.category.LAUNCHER 1")
    }

    fun isForceReplaceLauncherEnabled(context: Context): Boolean =
        context.getSharedPreferences(com.frostysys.RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ADB_FORCE_REPLACE_LAUNCHER, false)

    fun setForceReplaceLauncherEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(com.frostysys.RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ADB_FORCE_REPLACE_LAUNCHER, enabled)
            .apply()
    }

    fun detectInstalledStockLauncherPackages(context: Context): List<String> {
        val pm = context.packageManager
        val known = linkedSetOf(
            "com.google.android.tvlauncher",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.leanbacklauncher",
            "com.google.android.tungsten.setupwraith",
            "com.amazon.tv.launcher",
            "com.android.tv.launcher",
            "com.miui.tv.home",
            "com.sony.dtv.osat.launcher",
            "com.tcl.cyberui",
            "com.hisense.tv.launcher"
        )
        val installed = linkedSetOf<String>()
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            pm.queryIntentActivities(homeIntent, 0).forEach { ri ->
                val pkg = ri.activityInfo?.packageName.orEmpty()
                if (pkg.isNotBlank() && pkg != context.packageName && com.frostysys.RnaHomeInterceptorService.isStockTvLauncherPackage(pkg)) {
                    installed.add(pkg)
                }
            }
        }
        known.forEach { pkg ->
            val exists = runCatching { pm.getPackageInfo(pkg, 0) != null }.getOrDefault(false)
            if (exists) installed.add(pkg)
        }
        return installed.toList()
    }

    suspend fun killStockLaunchersViaAdb(context: Context): AdbCommandResult {
        if (!isConnected) return AdbCommandResult(false, "", "ADB not connected")
        val targets = detectInstalledStockLauncherPackages(context)
        if (targets.isEmpty()) return AdbCommandResult(true, "No stock launcher installed")
        val cmd = targets.joinToString("; ") { "am force-stop $it 2>/dev/null" } + "; echo STOCK_KILLED"
        val res = executeShell(cmd, timeoutMs = 8_000L)
        return res.copy(success = res.success && res.output.contains("STOCK_KILLED"))
    }

    suspend fun forceReplaceStockLauncher(context: Context): AdbCommandResult {
        if (!isConnected) return AdbCommandResult(false, "", "Connect ADB Tools first")
        val targets = detectInstalledStockLauncherPackages(context)
        val disablePart = targets.joinToString("; ") { pkg ->
            "pm disable-user --user 0 $pkg 2>/dev/null; am force-stop $pkg 2>/dev/null"
        }
        val cmd = buildString {
            append("cmd package set-home-activity com.frostysys.rnatv/com.frostysys.MainActivity 2>/dev/null; ")
            append("cmd role add-role-holder android.app.role.HOME com.frostysys.rnatv 2>/dev/null; ")
            if (disablePart.isNotBlank()) {
                append(disablePart)
                append("; ")
            }
            append("echo FORCE_REPLACED")
        }
        val res = executeShell(cmd, timeoutMs = 12_000L)
        val ok = res.success && res.output.contains("FORCE_REPLACED")
        if (ok) {
            setForceReplaceLauncherEnabled(context, true)
        }
        return res.copy(
            success = ok,
            output = if (ok) "Replaced stock launcher (${targets.size} disabled)" else res.output,
            error = if (ok) "" else res.error.ifBlank { "Could not replace stock launcher" }
        )
    }

    suspend fun restoreStockTvHome(context: Context? = null): AdbCommandResult {
        if (!isConnected) return AdbCommandResult(false, "", "Connect ADB Tools first")
        val targets = if (context != null) {
            detectInstalledStockLauncherPackages(context).ifEmpty {
                listOf("com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx", "com.google.android.leanbacklauncher")
            }
        } else {
            listOf("com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx", "com.google.android.leanbacklauncher")
        }
        val enablePart = targets.joinToString("; ") { pkg ->
            "pm enable --user 0 $pkg 2>/dev/null || pm enable $pkg 2>/dev/null"
        }
        val cmd = "$enablePart; " +
            "cmd package set-home-activity com.google.android.tvlauncher/.MainActivity 2>/dev/null || " +
            "cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity 2>/dev/null || " +
            "cmd package set-home-activity com.google.android.leanbacklauncher/.MainActivity 2>/dev/null; " +
            "echo STOCK_RESTORED"
        val res = executeShell(cmd, timeoutMs = 12_000L)
        val ok = res.success && res.output.contains("STOCK_RESTORED")
        if (ok && context != null) {
            setForceReplaceLauncherEnabled(context, false)
        }
        return res.copy(success = ok)
    }

    suspend fun setRnaTvAsDefaultHome(): AdbCommandResult {
        val cmd = "cmd package set-home-activity com.frostysys.rnatv/com.frostysys.MainActivity && " +
            "cmd role add-role-holder android.app.role.HOME com.frostysys.rnatv 2>/dev/null; " +
            "echo HOME_UPDATED"
        val res = executeShell(cmd)
        return res.copy(success = res.success && res.output.contains("HOME_UPDATED"))
    }

    fun isRnaPluginInstalled(context: Context): Boolean = RnaUpdateManager.isPluginInstalled(context)

    suspend fun setPluginAsDefaultHome(context: Context): AdbCommandResult {
        if (!isRnaPluginInstalled(context)) {
            return AdbCommandResult(false, "", "Install RNA Plugin first")
        }
        val cmd = "cmd package set-home-activity ${RnaUpdateManager.RNA_PLUGIN_PACKAGE}/.PluginHomeActivity && " +
            "cmd role add-role-holder android.app.role.HOME ${RnaUpdateManager.RNA_PLUGIN_PACKAGE} 2>/dev/null; " +
            "echo PLUGIN_HOME_UPDATED"
        val res = executeShell(cmd)
        return res.copy(
            success = res.success && res.output.contains("PLUGIN_HOME_UPDATED"),
            output = if (res.success && res.output.contains("PLUGIN_HOME_UPDATED")) "RNA Plugin set as default Home" else res.output
        )
    }

    suspend fun disableStockLaunchersViaAdb(context: Context): AdbCommandResult {
        if (!isConnected) return AdbCommandResult(false, "", "ADB not connected")
        val targets = detectInstalledStockLauncherPackages(context)
        if (targets.isEmpty()) return AdbCommandResult(true, "No stock launcher installed")
        val cmd = targets.joinToString("; ") { "pm disable-user --user 0 $it 2>/dev/null; am force-stop $it 2>/dev/null" } + "; echo STOCK_DISABLED"
        val res = executeShell(cmd, timeoutMs = 12_000L)
        val ok = res.success && res.output.contains("STOCK_DISABLED")
        if (ok) setForceReplaceLauncherEnabled(context, true)
        return res.copy(
            success = ok,
            output = if (ok) "Disabled ${targets.size} stock launcher(s)" else res.output
        )
    }

    suspend fun uninstallStockLaunchersViaAdb(context: Context): AdbCommandResult {
        if (!isConnected) return AdbCommandResult(false, "", "ADB not connected")
        val targets = detectInstalledStockLauncherPackages(context)
        if (targets.isEmpty()) return AdbCommandResult(true, "No stock launcher installed")
        val cmd = targets.joinToString("; ") { "pm uninstall --user 0 $it 2>/dev/null" } + "; echo STOCK_UNINSTALLED"
        val res = executeShell(cmd, timeoutMs = 12_000L)
        val ok = res.success && res.output.contains("STOCK_UNINSTALLED")
        if (ok) setForceReplaceLauncherEnabled(context, true)
        return res.copy(
            success = ok,
            output = if (ok) "Uninstalled ${targets.size} stock launcher(s) for user 0" else res.output
        )
    }

    suspend fun setAnimationScales(scale: Float): AdbCommandResult {
        val s = String.format(java.util.Locale.US, "%.2f", scale)
        return executeShell(
            "settings put global window_animation_scale $s && " +
                "settings put global transition_animation_scale $s && " +
                "settings put global animator_duration_scale $s && echo OK"
        )
    }

    suspend fun sendKeyEvent(keyCode: Int) {
        fireAndForgetShellAsync("input keyevent $keyCode")
    }

    suspend fun sendInputText(rawText: String) {
        val escaped = rawText
            .replace("\\", "\\\\")
            .replace(" ", "%s")
            .replace("\"", "\\\"")
            .replace("'", "\\'")
            .replace("&", "\\&")
            .replace(";", "\\;")
            .replace("|", "\\|")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .replace("<", "\\<")
            .replace(">", "\\>")
            .replace("$", "\\$")
        fireAndForgetShellAsync("input text \"$escaped\"")
    }

    // ══════════════════════════════════════════════════════════════════════════
    // LOW-LEVEL PACKET STREAMING & RSA CRYPTOGRAPHY
    // ══════════════════════════════════════════════════════════════════════════

    private data class AdbPacket(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val payload: ByteArray
    )

    private suspend fun openAndReadStream(destination: String, timeoutMs: Long): ByteArray? = ioMutex.withLock {
        val inp = activeInput
        val out = activeOutput
        val sock = activeSocket
        if (inp == null || out == null || sock == null || !isConnected) return@withLock null

        val localId = nextLocalStreamId.getAndIncrement()
        var remoteId = 0
        val outBuffer = ByteArrayOutputStream()
        val prevTimeout = runCatching { sock.soTimeout }.getOrDefault(20_000)

        try {
            sock.soTimeout = timeoutMs.toInt().coerceIn(2_000, 65_000)
            val destBytes = "$destination\u0000".toByteArray(StandardCharsets.UTF_8)
            writePacket(out, A_OPEN, localId, 0, destBytes)

            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val pkt = readPacket(inp) ?: break
                when (pkt.command) {
                    A_OKAY -> {
                        if (pkt.arg1 == localId) {
                            remoteId = pkt.arg0
                        }
                    }
                    A_WRTE -> {
                        if (pkt.arg1 == localId) {
                            remoteId = pkt.arg0
                            if (pkt.payload.isNotEmpty()) {
                                outBuffer.write(pkt.payload)
                            }
                            writePacket(out, A_OKAY, localId, remoteId, ByteArray(0))
                        }
                    }
                    A_CLSE -> {
                        if (pkt.arg1 == localId) {
                            if (remoteId != 0) {
                                runCatching { writePacket(out, A_CLSE, localId, remoteId, ByteArray(0)) }
                            }
                            break
                        }
                    }
                }
            }
            outBuffer.toByteArray()
        } catch (_: Exception) {
            if (outBuffer.size() > 0) outBuffer.toByteArray() else {
                // Socket likely dropped
                disconnectLocked()
                _connectionState.value = _connectionState.value.copy(
                    status = AdbConnectionStatus.DISCONNECTED,
                    statusMessage = "ADB connection lost"
                )
                null
            }
        } finally {
            runCatching { sock.soTimeout = prevTimeout }
        }
    }

    private fun writeAdbStreamChunk(
        inp: DataInputStream,
        out: OutputStream,
        localId: Int,
        remoteId: Int,
        data: ByteArray
    ) {
        writePacket(out, A_WRTE, localId, remoteId, data)
        while (true) {
            val pkt = readPacket(inp) ?: throw IllegalStateException("ADB stream closed")
            if (pkt.command == A_OKAY && pkt.arg1 == localId) {
                return
            } else if (pkt.command == A_CLSE && pkt.arg1 == localId) {
                throw IllegalStateException("ADB closed sync stream")
            }
        }
    }

    private fun writePacket(
        out: OutputStream,
        command: Int,
        arg0: Int,
        arg1: Int,
        payload: ByteArray
    ) {
        var checksum = 0
        for (b in payload) {
            checksum += (b.toInt() and 0xFF)
        }
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(payload.size)
        header.putInt(checksum)
        header.putInt(command xor -1)
        out.write(header.array())
        if (payload.isNotEmpty()) {
            out.write(payload)
        }
        out.flush()
    }

    private fun readPacket(inp: DataInputStream): AdbPacket? {
        return try {
            val headerBytes = ByteArray(24)
            inp.readFully(headerBytes)
            val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
            val cmd = bb.int
            val arg0 = bb.int
            val arg1 = bb.int
            val dataLen = bb.int
            bb.int // checksum
            bb.int // magic
            if (dataLen < 0 || dataLen > 4 * 1024 * 1024) return null
            val payload = if (dataLen > 0) {
                ByteArray(dataLen).also { inp.readFully(it) }
            } else {
                ByteArray(0)
            }
            AdbPacket(cmd, arg0, arg1, payload)
        } catch (_: Exception) {
            null
        }
    }

    fun getRsaFingerprint(context: Context): String {
        return runCatching {
            val kp = getOrCreateKeyPair(context)
            computeFingerprint(kp.public as RSAPublicKey)
        }.getOrDefault("")
    }

    fun resetRsaKeys(context: Context): String {
        val dir = File(context.filesDir, "rna_adb_keys")
        File(dir, "adb_private.pk8").delete()
        File(dir, "adb_public.x509").delete()
        cachedKeyPair = null
        return getRsaFingerprint(context)
    }

    private fun getOrCreateKeyPair(context: Context): KeyPair {
        cachedKeyPair?.let { return it }
        val dir = File(context.filesDir, "rna_adb_keys").apply { mkdirs() }
        val privFile = File(dir, "adb_private.pk8")
        val pubFile = File(dir, "adb_public.x509")

        if (privFile.exists() && pubFile.exists()) {
            runCatching {
                val kf = KeyFactory.getInstance("RSA")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privFile.readBytes()))
                val pub = kf.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                return KeyPair(pub, priv).also { cachedKeyPair = it }
            }
        }

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val kp = kpg.generateKeyPair()
        runCatching {
            privFile.writeBytes(kp.private.encoded)
            privFile.setReadable(false, false)
            privFile.setReadable(true, true)
            privFile.setWritable(false, false)
            privFile.setWritable(true, true)
            pubFile.writeBytes(kp.public.encoded)
        }
        cachedKeyPair = kp
        return kp
    }

    private fun computeFingerprint(pubKey: RSAPublicKey): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pubKey.encoded)
        return digest.take(8).joinToString(":") { "%02X".format(it) }
    }

    /**
     * Signs ADB's 20-byte AUTH token using raw RSA PKCS#1 v1.5 with SHA-1 DigestInfo prefix
     * (per AOSP `adb_auth_host.cpp` / `adbd` specification).
     */
    private fun signAdbToken(privateKey: PrivateKey, token: ByteArray): ByteArray {
        val sha1Prefix = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
            0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
        )
        val cipher = javax.crypto.Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, privateKey)
        cipher.update(sha1Prefix)
        return cipher.doFinal(token)
    }

    /**
     * Encodes an RSA-2048 public key into Android ADB's exact `RSAPublicKey` binary struct:
     * uint32 len (64), uint32 n0inv, uint32 n[64], uint32 rr[64], uint32 exponent
     */
    private fun buildAdbPublicKeyPayload(pubKey: RSAPublicKey): ByteArray {
        val keySizeWords = 64 // 2048 bits / 32
        val r32 = BigInteger.ZERO.setBit(32)
        val n = pubKey.modulus
        val r = BigInteger.ZERO.setBit(keySizeWords * 32)
        val rr = r.modPow(BigInteger.valueOf(2), n)
        val rem = n.remainder(r32)
        val n0inv = rem.modInverse(r32).negate().remainder(r32).toInt()

        val buf = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(keySizeWords)
        buf.putInt(n0inv)

        var myN = n
        for (i in 0 until keySizeWords) {
            val divRem = myN.divideAndRemainder(r32)
            myN = divRem[0]
            buf.putInt(divRem[1].toInt())
        }

        var myRr = rr
        for (i in 0 until keySizeWords) {
            val divRem = myRr.divideAndRemainder(r32)
            myRr = divRem[0]
            buf.putInt(divRem[1].toInt())
        }

        buf.putInt(pubKey.publicExponent.toInt())
        val b64 = Base64.encodeToString(buf.array(), Base64.NO_WRAP)
        return "$b64 rna-tv@frostysys\u0000".toByteArray(StandardCharsets.UTF_8)
    }

    private fun createAdbTlsContext(keyPair: KeyPair): SSLContext {
        val cert = RnaX509CertGenerator.generateSelfSignedCert(keyPair, "CN=RNA-TV-ADB")
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        val keyManager = object : javax.net.ssl.X509ExtendedKeyManager() {
            override fun getClientAliases(keyType: String?, issuers: Array<out java.security.Principal>?): Array<String> = arrayOf("rna")
            override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out java.security.Principal>?, socket: Socket?): String = "rna"
            override fun getServerAliases(keyType: String?, issuers: Array<out java.security.Principal>?): Array<String> = arrayOf("rna")
            override fun chooseServerAlias(keyType: String?, issuers: Array<out java.security.Principal>?, socket: Socket?): String = "rna"
            override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(cert)
            override fun getPrivateKey(alias: String?): PrivateKey = keyPair.private
        }
        val sslContext = runCatching { SSLContext.getInstance("TLSv1.3") }
            .getOrElse { SSLContext.getInstance("TLS") }
        return sslContext.apply {
            init(arrayOf<KeyManager>(keyManager), trustAll, SecureRandom())
        }
    }
}

/**
 * Pure-Kotlin DER X.509 v3 self-signed certificate builder (zero external libraries).
 * Used for both Android 11+ Wireless ADB TLS handshakes and APK v1 JAR signing (`CERT.RSA`).
 */
internal object RnaX509CertGenerator {

    fun generateSelfSignedCert(keyPair: KeyPair, cn: String = "RNA-TV"): X509Certificate {
        val now = System.currentTimeMillis()
        val notBefore = now - 86_400_000L
        val notAfter = now + (25L * 365L * 86_400_000L)

        val version = derContextSpecific(0, derInteger(BigInteger.valueOf(2))) // v3
        val serial = derInteger(BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE))
        val sigAlg = derSha256WithRsaAlgId()
        val issuer = derName(cn.removePrefix("CN="))
        val validity = derSequence(derUtcTime(notBefore) + derUtcTime(notAfter))
        val subject = issuer
        val subjectPubKeyInfo = keyPair.public.encoded

        val tbsCert = derSequence(version + serial + sigAlg + issuer + validity + subject + subjectPubKeyInfo)

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(keyPair.private)
        signer.update(tbsCert)
        val sigBytes = signer.sign()

        val fullCertDer = derSequence(tbsCert + sigAlg + derBitString(sigBytes))
        val cf = java.security.cert.CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(fullCertDer.inputStream()) as X509Certificate
    }

    /**
     * Builds a valid PKCS#7 / CMS SignedData DER block (`META-INF/CERT.RSA`) for APK v1 JAR signing.
     */
    fun buildPkcs7SignedData(
        cert: X509Certificate,
        privateKey: PrivateKey,
        sfContent: ByteArray
    ): ByteArray {
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(privateKey)
        signer.update(sfContent)
        val signatureBytes = signer.sign()

        val oidSignedData = derOid(intArrayOf(1, 2, 840, 113549, 1, 7, 2))
        val oidData = derOid(intArrayOf(1, 2, 840, 113549, 1, 7, 1))
        val sha256AlgId = derSequence(derOid(intArrayOf(2, 16, 840, 1, 101, 3, 4, 2, 1)) + derNull())
        val rsaEncAlgId = derSequence(derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 1)) + derNull())

        val version = derInteger(BigInteger.ONE)
        val digestAlgorithms = derSet(sha256AlgId)
        val contentInfo = derSequence(oidData)
        val certificates = derContextSpecific(0, cert.encoded)

        val issuerAndSerial = derSequence(cert.issuerX500Principal.encoded + derInteger(cert.serialNumber))
        val signerInfo = derSequence(
            derInteger(BigInteger.ONE) +
                issuerAndSerial +
                sha256AlgId +
                rsaEncAlgId +
                derOctetString(signatureBytes)
        )
        val signerInfos = derSet(signerInfo)

        val signedData = derSequence(version + digestAlgorithms + contentInfo + certificates + signerInfos)
        return derSequence(oidSignedData + derContextSpecific(0, signedData))
    }

    private fun derSha256WithRsaAlgId(): ByteArray =
        derSequence(derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)) + derNull())

    private fun derName(cnValue: String): ByteArray {
        val cnOid = derOid(intArrayOf(2, 5, 4, 3))
        val utf8Str = derWrap(0x0C, cnValue.toByteArray(StandardCharsets.UTF_8))
        return derSequence(derSet(derSequence(cnOid + utf8Str)))
    }

    private fun derUtcTime(epochMs: Long): ByteArray {
        val sdf = java.text.SimpleDateFormat("yyMMddHHmmss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        return derWrap(0x17, sdf.format(java.util.Date(epochMs)).toByteArray(StandardCharsets.US_ASCII))
    }

    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derInteger(v: BigInteger): ByteArray = derWrap(0x02, v.toByteArray())
    private fun derOctetString(b: ByteArray): ByteArray = derWrap(0x04, b)
    private fun derBitString(b: ByteArray): ByteArray = derWrap(0x03, byteArrayOf(0x00) + b)
    private fun derSequence(b: ByteArray): ByteArray = derWrap(0x30, b)
    private fun derSet(b: ByteArray): ByteArray = derWrap(0x31, b)
    private fun derContextSpecific(tagNum: Int, b: ByteArray): ByteArray = derWrap(0xA0 or tagNum, b)

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val tmp = ByteArrayOutputStream()
            tmp.write(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                tmp.write((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            val bytes = tmp.toByteArray()
            for (j in bytes.indices.reversed()) {
                out.write(bytes[j].toInt())
            }
        }
        return derWrap(0x06, out.toByteArray())
    }

    private fun derWrap(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len < 256 -> {
                out.write(0x81)
                out.write(len)
            }
            len < 65536 -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len ushr 16) and 0xFF)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }
}
