package com.frostysys.chrome.util

import android.content.Context
import android.util.LruCache
import com.frostysys.chrome.data.ChromePrefs
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DnsTestResult(
    val ok: Boolean,
    val resolverName: String,
    val latencyMs: Long,
    val detail: String
)

/**
 * Active DNS-over-HTTPS (DoH) resolver & domain-block checker.
 * Actually queries the user's selected DoH endpoint (via RFC 8484 JSON or Google/Cloudflare/AdGuard
 * JSON DoH APIs) to enforce ad/tracker/malware/family DNS blocking inside WebView request
 * interception AND power the live "Test DNS" action in Settings.
 */
object SecureDnsResolver {

    private val client = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    // Cache host -> true (blocked by active DoH resolver) / false (allowed)
    private val blockCache = object : LruCache<String, Boolean>(512) {}
    @Volatile private var lastResolverKey: String = ""

    fun getActiveDohUrl(ctx: Context): String {
        val mode = ChromePrefs.getSecureDnsMode(ctx)
        if (mode.equals("Custom", ignoreCase = true)) {
            return ChromePrefs.getCustomDnsUrl(ctx).trim()
        }
        return DnsCatalog.find(mode).dohUrl
    }

    private fun jsonQueryUrl(dohUrl: String, host: String): String {
        val encoded = URLEncoder.encode(host, "UTF-8")
        return when {
            dohUrl.contains("cloudflare-dns.com", true) -> "$dohUrl?name=$encoded&type=A"
            dohUrl.contains("dns.google", true) -> "https://dns.google/resolve?name=$encoded&type=A"
            dohUrl.contains("adguard-dns.com", true) -> {
                val base = dohUrl.replace("/dns-query", "/resolve")
                "$base?name=$encoded&type=A"
            }
            dohUrl.contains("quad9.net", true) -> "https://dns.quad9.net:5053/dns-query?name=$encoded&type=A"
            else -> "$dohUrl?name=$encoded&type=A"
        }
    }

    /**
     * Checks whether the active DoH resolver blocks `host` (e.g., returns 0.0.0.0, ::, or NXDOMAIN
     * for ad/malware/adult filtering providers). Runs synchronously and should ONLY be called on
     * background threads such as WebView `shouldInterceptRequest`.
     */
    fun isBlockedByActiveDns(ctx: Context, hostRaw: String): Boolean {
        val dohUrl = getActiveDohUrl(ctx)
        if (dohUrl.isBlank()) return false
        val opt = DnsCatalog.find(ChromePrefs.getSecureDnsMode(ctx))
        // Only perform inline block checks for filtering resolvers or Custom DoH to keep browsing fast.
        if (opt.badge !in setOf("AdBlock", "Malware", "Family", "Privacy", "Custom")) return false

        val host = hostRaw.trim().lowercase(Locale.US).trimEnd('.')
        if (host.isBlank() || host == "localhost" || host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) return false

        if (lastResolverKey != dohUrl) {
            blockCache.evictAll()
            lastResolverKey = dohUrl
        }
        blockCache.get(host)?.let { return it }

        val blocked = runCatching {
            val req = Request.Builder()
                .url(jsonQueryUrl(dohUrl, host))
                .header("Accept", "application/dns-json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body?.string().orEmpty()
                if (!body.trimStart().startsWith("{")) return@use false
                val json = JSONObject(body)
                val status = json.optInt("Status", 0)
                if (status == 3) return@use true // NXDOMAIN
                val answers = json.optJSONArray("Answer") ?: return@use false
                for (i in 0 until answers.length()) {
                    val data = answers.optJSONObject(i)?.optString("data").orEmpty().trim()
                    if (data == "0.0.0.0" || data == "::" || data == "127.0.0.1") {
                        return@use true
                    }
                }
                false
            }
        }.getOrDefault(false)

        blockCache.put(host, blocked)
        return blocked
    }

    fun clearCache() {
        blockCache.evictAll()
    }

    /** Sends a real live DoH lookup for `example.com` and measures latency. */
    fun testResolver(ctx: Context): DnsTestResult {
        val mode = ChromePrefs.getSecureDnsMode(ctx)
        val opt = DnsCatalog.find(mode)
        val dohUrl = getActiveDohUrl(ctx)
        if (dohUrl.isBlank()) {
            return DnsTestResult(true, opt.name, 0L, "Using device system DNS resolver.")
        }
        val start = System.currentTimeMillis()
        return runCatching {
            val req = Request.Builder()
                .url(jsonQueryUrl(dohUrl, "example.com"))
                .header("Accept", "application/dns-json")
                .build()
            client.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    DnsTestResult(true, opt.name, ms, "DoH connected (${resp.code}) · ${ms}ms")
                } else {
                    // Some strict wire-format DoH servers return 400/415 on JSON GET — still reachable over TLS.
                    val reachable = resp.code in listOf(400, 405, 415)
                    DnsTestResult(
                        reachable,
                        opt.name,
                        ms,
                        if (reachable) "DoH server reachable (wire-format DNS, ${ms}ms)" else "HTTP ${resp.code} from resolver"
                    )
                }
            }
        }.getOrElse { exc ->
            DnsTestResult(false, opt.name, System.currentTimeMillis() - start, exc.message ?: "Connection failed")
        }
    }
}
