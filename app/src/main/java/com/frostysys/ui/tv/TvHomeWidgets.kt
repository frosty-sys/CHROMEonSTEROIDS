package com.frostysys.ui.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostysys.RnaHomeInterceptorService
import com.frostysys.ui.theme.AmberAccent
import com.frostysys.ui.theme.CyanPrimary
import com.frostysys.ui.theme.EmeraldSuccess
import com.frostysys.ui.theme.VioletSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val KEY_HOME_WIDGETS_ENABLED = "home_widgets_strip_enabled"
const val KEY_HOME_WIDGET_WEATHER = "home_widget_weather"
const val KEY_HOME_WIDGET_NETWORK = "home_widget_network"
const val KEY_HOME_WIDGET_STORAGE = "home_widget_storage"
const val KEY_HOME_WIDGET_CLOCK = "home_widget_clock"

data class TvWeatherSnapshot(
    val tempC: Int,
    val highC: Int,
    val lowC: Int,
    val label: String,
    val isClear: Boolean
)

object TvHomeWidgetsEngine {
    private const val KEY_WEATHER_CACHE_JSON = "home_widget_weather_cache_v1"
    private const val KEY_WEATHER_CACHE_TS = "home_widget_weather_cache_ts"
    private const val CACHE_TTL_MS = 30L * 60_000L

    fun readNetworkStatus(context: Context): Pair<String, Boolean> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(active)
        val ip = getLocalIpv4()
        return when {
            caps == null -> Pair("Offline", false)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                Pair(if (ip.isNotBlank()) "LAN • $ip" else "Ethernet", true)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ->
                Pair(if (ip.isNotBlank()) "Wi-Fi • $ip" else "Wi-Fi", true)
            else -> Pair("Online", true)
        }
    }

    private fun getLocalIpv4(): String = runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces() ?: return ""
        for (iface in ifaces) {
            if (!iface.isUp || iface.isLoopback) continue
            for (addr in iface.inetAddresses) {
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    val host = addr.hostAddress.orEmpty()
                    if (host.isNotBlank()) return host
                }
            }
        }
        ""
    }.getOrDefault("")

    fun readStorageStatus(): String = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        String.format(Locale.US, "%.1f / %.0f GB free", freeGb, totalGb)
    }.getOrDefault("Storage")

    suspend fun fetchWeatherCached(context: Context): TvWeatherSnapshot? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(RnaHomeInterceptorService.PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val cachedTs = prefs.getLong(KEY_WEATHER_CACHE_TS, 0L)
        val cachedRaw = prefs.getString(KEY_WEATHER_CACHE_JSON, null)
        if (!cachedRaw.isNullOrBlank() && now - cachedTs < CACHE_TTL_MS) {
            parseWeatherCache(cachedRaw)?.let { return@withContext it }
        }

        // Keyless IP approximate lat/lon + Open-Meteo current & daily forecast
        val (lat, lon) = fetchApproxLatLon() ?: return@withContext cachedRaw?.let { parseWeatherCache(it) }
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        val body = httpGet(url) ?: return@withContext cachedRaw?.let { parseWeatherCache(it) }

        runCatching {
            val json = JSONObject(body)
            val cw = json.getJSONObject("current_weather")
            val temp = Math.round(cw.optDouble("temperature", 20.0)).toInt()
            val code = cw.optInt("weathercode", 0)
            val daily = json.optJSONObject("daily")
            val high = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temp.toDouble())?.let { Math.round(it).toInt() } ?: temp
            val low = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temp.toDouble())?.let { Math.round(it).toInt() } ?: temp
            val (label, isClear) = wmoCodeLabel(code)
            val snap = TvWeatherSnapshot(temp, high, low, label, isClear)
            val cacheJson = JSONObject().apply {
                put("temp", snap.tempC)
                put("high", snap.highC)
                put("low", snap.lowC)
                put("label", snap.label)
                put("clear", snap.isClear)
            }.toString()
            prefs.edit()
                .putString(KEY_WEATHER_CACHE_JSON, cacheJson)
                .putLong(KEY_WEATHER_CACHE_TS, now)
                .apply()
            snap
        }.getOrNull()
    }

    private fun parseWeatherCache(raw: String): TvWeatherSnapshot? = runCatching {
        val o = JSONObject(raw)
        TvWeatherSnapshot(
            tempC = o.optInt("temp", 20),
            highC = o.optInt("high", 24),
            lowC = o.optInt("low", 16),
            label = o.optString("label", "Clear"),
            isClear = o.optBoolean("clear", true)
        )
    }.getOrNull()

    private fun fetchApproxLatLon(): Pair<Double, Double>? {
        val body = httpGet("https://get.geojs.io/v1/ip/geo.json") ?: return null
        return runCatching {
            val o = JSONObject(body)
            val lat = o.optString("latitude").toDouble()
            val lon = o.optString("longitude").toDouble()
            Pair(lat, lon)
        }.getOrNull()
    }

    private fun httpGet(urlStr: String): String? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun wmoCodeLabel(code: Int): Pair<String, Boolean> = when (code) {
        0 -> Pair("Clear", true)
        1, 2 -> Pair("Partly Cloudy", true)
        3 -> Pair("Cloudy", false)
        45, 48 -> Pair("Fog", false)
        in 51..67 -> Pair("Rain", false)
        in 71..77 -> Pair("Snow", false)
        in 80..82 -> Pair("Showers", false)
        in 95..99 -> Pair("Storm", false)
        else -> Pair("Fair", true)
    }
}

@Composable
fun TvHomeWidgetsStrip(
    showClock: Boolean,
    showWeather: Boolean,
    showNetwork: Boolean,
    showStorage: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var clockText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var weather by remember { mutableStateOf<TvWeatherSnapshot?>(null) }
    var networkState by remember { mutableStateOf(TvHomeWidgetsEngine.readNetworkStatus(context)) }
    var storageText by remember { mutableStateOf(TvHomeWidgetsEngine.readStorageStatus()) }

    LaunchedEffect(showClock, showNetwork, showStorage) {
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        while (true) {
            val now = Date()
            if (showClock) {
                clockText = timeFmt.format(now)
                dateText = dateFmt.format(now)
            }
            if (showNetwork) {
                networkState = TvHomeWidgetsEngine.readNetworkStatus(context)
            }
            if (showStorage) {
                storageText = TvHomeWidgetsEngine.readStorageStatus()
            }
            delay(15_000L)
        }
    }

    LaunchedEffect(showWeather) {
        if (showWeather) {
            weather = TvHomeWidgetsEngine.fetchWeatherCached(context)
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.testTag("tv_home_widgets_strip")
    ) {
        if (showClock && clockText.isNotBlank()) {
            HomeWidgetPill(
                icon = Icons.Default.Schedule,
                accent = CyanPrimary,
                title = clockText,
                detail = dateText
            )
        }
        if (showWeather) {
            val w = weather
            HomeWidgetPill(
                icon = if (w?.isClear != false) Icons.Default.WbSunny else Icons.Default.Cloud,
                accent = AmberAccent,
                title = if (w != null) "${w.tempC}°C ${w.label}" else "Weather",
                detail = if (w != null) "H:${w.highC}° L:${w.lowC}°" else "—"
            )
        }
        if (showNetwork) {
            val (netLabel, online) = networkState
            val icon = when {
                !online -> Icons.Default.WifiOff
                netLabel.startsWith("LAN") || netLabel.startsWith("Ethernet") -> Icons.Default.Lan
                else -> Icons.Default.Wifi
            }
            HomeWidgetPill(
                icon = icon,
                accent = if (online) EmeraldSuccess else Color(0xFFFF6B81),
                title = netLabel,
                detail = ""
            )
        }
        if (showStorage) {
            HomeWidgetPill(
                icon = Icons.Default.Storage,
                accent = VioletSecondary,
                title = storageText,
                detail = ""
            )
        }
    }
}

@Composable
private fun HomeWidgetPill(
    icon: ImageVector,
    accent: Color,
    title: String,
    detail: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xB8111625),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        color = Color(0xFFA2ABC8),
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}
