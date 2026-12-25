package com.frostysys.chrome.util

import android.net.Uri
import android.webkit.WebResourceResponse
import android.webkit.WebView
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

object AdBlocker {
    private val blockedCounter = AtomicInteger(0)

    fun getBlockedCount(): Int = blockedCounter.get()
    fun resetBlockedCount() = blockedCounter.set(0)

    private val BLOCK_DOMAINS: HashSet<String> = hashSetOf(
        // Google / DoubleClick / Major Ad Exchanges
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "pagead2.googlesyndication.com", "tpc.googlesyndication.com", "adnxs.com", "adsrvr.org",
        "rubiconproject.com", "pubmatic.com", "openx.net", "criteo.com", "criteo.net",
        "casalemedia.com", "indexexchange.com", "media.net", "amazon-adsystem.com", "adform.net",
        "adroll.com", "revcontent.com", "taboola.com", "outbrain.com", "mgid.com",
        "smartadserver.com", "sovrn.com", "yieldmo.com", "teads.tv", "sharethrough.com",
        "spotxchange.com", "33across.com", "gumgum.com", "triplelift.com", "kargo.com",
        "pub.network", "playwire.com", "mediavine.com", "adthrive.com", "ezoic.net",
        // Popunder / Aggressive Ads
        "propellerads.com", "popads.net", "popcash.net", "adsterra.com", "exoclick.com",
        "juicyads.com", "trafficjunky.net", "clickadu.com", "hilltopads.net", "bidvertiser.com",
        "monetag.com", "a-ads.com", "yllix.com", "zeropark.com", "pushground.com",
        // Analytics & Session Recorders
        "google-analytics.com", "analytics.google.com", "googletagmanager.com", "hotjar.com",
        "mouseflow.com", "fullstory.com", "clarity.ms", "mixpanel.com", "amplitude.com",
        "quantserve.com", "scorecardresearch.com", "moatads.com", "doubleverify.com",
        "segment.io", "segment.com", "heapanalytics.com", "newrelic.com", "nr-data.net",
        "chartbeat.com", "chartbeat.net", "omtrdc.net", "demdex.net", "krxd.net",
        // Social Ad Pixels
        "connect.facebook.net", "an.facebook.com", "pixel.facebook.com",
        "ads.tiktok.com", "analytics.tiktok.com", "ads-twitter.com", "analytics.twitter.com",
        "ads.linkedin.com", "px.ads.linkedin.com", "bat.bing.com", "yandexadexchange.net",
        "mc.yandex.ru", "ads.pinterest.com", "sc-static.net", "ads.reddit.com", "events.reddit.com",
        // Cookie Consent & CMP Overlays
        "cookiebot.com", "consent.cookiebot.com", "cookielaw.org", "cdn.cookielaw.org",
        "onetrust.com", "trustarc.com", "didomi.io", "usercentrics.eu", "quantcast.mgr.consensu.org",
        "sourcepoint.mgr.consensu.org", "sp-prod.net", "consentmanager.net",
        // Cryptominers & Malware Redirects
        "coinhive.com", "coin-hive.com", "cryptoloot.pro", "minero.cc", "jsecoin.com"
    )

    private val BLOCK_PATHS = listOf(
        "/pagead/", "/doubleclick/", "/adsense/", "/adserver/", "/popunder", "/prebid",
        "/openrtb", "/adsystem/", "/gpt/pubads", "/show_ads.js", "/adsbygoogle.js",
        "/analytics.js", "/gtm.js", "/fbevents.js"
    )

    private val BLOCK_SUBDOMAIN_PREFIXES = listOf(
        "ads.", "ad.", "adservice.", "adserver.", "adtrack.", "advertising.",
        "telemetry.", "tracker.", "tracking.", "metrics.", "pixel.", "pixels.",
        "pagead.", "pop.", "popups.", "banners.", "syndication."
    )

    fun isAdOrTracker(url: String, isMainFrame: Boolean = false): Boolean {
        if (isMainFrame) return false
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val uri = runCatching { Uri.parse(lower) }.getOrNull() ?: return false
        val host = uri.host.orEmpty().removePrefix("www.")
        val path = uri.encodedPath.orEmpty()
        if (host.isNotBlank()) {
            if (host in BLOCK_DOMAINS) return true
            var dot = host.indexOf('.')
            while (dot >= 0 && dot + 1 < host.length) {
                if (host.substring(dot + 1) in BLOCK_DOMAINS) return true
                dot = host.indexOf('.', dot + 1)
            }
            if (BLOCK_SUBDOMAIN_PREFIXES.any { host.startsWith(it) }) return true
        }
        return BLOCK_PATHS.any { path.contains(it) || lower.contains(it) }
    }

    fun emptyResponse(mimeType: String = "text/plain"): WebResourceResponse {
        blockedCounter.incrementAndGet()
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "no-store"
        )
        return WebResourceResponse(
            mimeType,
            "utf-8",
            200,
            "OK",
            headers,
            ByteArrayInputStream(ByteArray(0))
        )
    }

    fun emptyResponseForUrl(url: String): WebResourceResponse {
        val lower = url.lowercase(Locale.US)
        val mime = when {
            lower.contains(".js") -> "application/javascript"
            lower.contains(".css") -> "text/css"
            lower.contains(".json") -> "application/json"
            else -> "text/plain"
        }
        return emptyResponse(mime)
    }

    private val recentYtDotRewrites = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val YT_REWRITE_COOLDOWN_MS = 20_000L

    /**
     * Only injects the trailing dot after `.com` for YouTube video links (`/watch?v=...` or `/shorts/<id>`).
     * Never modifies the YouTube homepage, search results, feeds, or non-video routes, and uses a
     * per-video cooldown guard so carrier/server redirects can never cause an infinite reload loop.
     */
    fun maybeInjectYouTubeDot(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        if (host.endsWith(".")) return null
        val isYt = host == "youtube.com" || host == "m.youtube.com" || host == "www.youtube.com"
        if (!isYt) return null

        val path = uri.encodedPath.orEmpty().lowercase(Locale.US)
        val isWatchVideo = path == "/watch" && !uri.getQueryParameter("v").isNullOrBlank()
        val isShortVideo = path.startsWith("/shorts/") && path.removePrefix("/shorts/").trim('/').isNotBlank()
        if (!isWatchVideo && !isShortVideo) return null

        val guardKey = if (isWatchVideo) "v:${uri.getQueryParameter("v")}" else "s:${path.removePrefix("/shorts/").trim('/')}"
        val now = System.currentTimeMillis()
        val last = recentYtDotRewrites[guardKey]
        if (last != null && now - last < YT_REWRITE_COOLDOWN_MS) return null
        recentYtDotRewrites[guardKey] = now

        val newHost = "$host."
        return runCatching {
            val schemeEnd = trimmed.indexOf("://") + 3
            val hostIdx = trimmed.indexOf(host, startIndex = schemeEnd, ignoreCase = true)
            if (hostIdx < 0) return null
            trimmed.substring(0, hostIdx) + newHost + trimmed.substring(hostIdx + host.length)
        }.getOrNull()
    }

    /** If a trailing-dot YouTube host fails to load on a network/carrier DNS, strip it cleanly to recover. */
    fun stripYouTubeDot(rawUrl: String): String? {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        if (!host.endsWith(".")) return null
        val bare = host.dropLast(1)
        if (bare != "youtube.com" && bare != "m.youtube.com" && bare != "www.youtube.com" && bare != "music.youtube.com") return null
        val schemeEnd = rawUrl.indexOf("://") + 3
        val hostIdx = rawUrl.indexOf(host, startIndex = schemeEnd, ignoreCase = true)
        if (hostIdx < 0) return null
        return rawUrl.substring(0, hostIdx) + bare + rawUrl.substring(hostIdx + host.length)
    }

    fun injectCosmeticAndCookieDismiss(webView: WebView?) {
        webView ?: return
        webView.evaluateJavascript(JS_COSMETIC_AND_COOKIES, null)
    }

    private const val JS_COSMETIC_AND_COOKIES = """
        (function(){
          try {
            if (!document.getElementById('cos-adblock-style')) {
              var st = document.createElement('style');
              st.id = 'cos-adblock-style';
              st.textContent = [
                'ins.adsbygoogle',
                '.adsbygoogle',
                'iframe[src*="doubleclick"]',
                'iframe[src*="googlesyndication"]',
                'iframe[id^="google_ads_iframe"]',
                'div[id^="div-gpt-ad"]',
                '[data-ad-slot]',
                '[data-google-query-id]',
                '.taboola-widget',
                '.OUTBRAIN',
                '#onetrust-banner-sdk',
                '.onetrust-pc-dark-filter',
                '#CybotCookiebotDialog',
                '.fc-consent-root',
                '.qc-cmp2-container',
                '.cc-window',
                '.cc-banner',
                '[id*="cookie-banner" i]',
                '[class*="cookie-banner" i]'
              ].join(',') + '{display:none !important; visibility:hidden !important; height:0 !important; min-height:0 !important; max-height:0 !important; overflow:hidden !important;}';
              (document.head || document.documentElement).appendChild(st);
            }
          } catch(e){}
        })();
    """
}
