package com.frostysys.ui.tv

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.frostysys.WebContainerActivity
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Built-in EasyList-style Ad, Tracker & Cookie-Banner Blocker shared across Standard Browser,
 * Ultra Performance Browser, and standalone WebContainers.
 */
object TvBrowserAdBlocker {

    private const val KEY_GLOBAL_ADBLOCK = "browser_adblock_enabled"
    private const val KEY_COOKIE_AUTODISMISS = "browser_cookie_autodismiss_v1"
    private const val KEY_SITE_OVERRIDES_JSON = "browser_adblock_site_overrides_v1"

    private val BUNDLED_BLOCK_DOMAINS: HashSet<String> = hashSetOf(
        // Major ad networks & exchanges
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "pagead2.googlesyndication.com", "tpc.googlesyndication.com", "adtrafficquality.google",
        "adnxs.com", "adsrvr.org", "rubiconproject.com", "pubmatic.com", "openx.net",
        "criteo.com", "criteo.net", "casalemedia.com", "contextweb.com", "indexexchange.com",
        "spotxchange.com", "smartadserver.com", "sharethrough.com", "triplelift.com",
        "media.net", "yieldmo.com", "bidswitch.net", "lijit.com", "sovrn.com",
        "33across.com", "undertone.com", "gumgum.com", "teads.tv", "kargo.com",
        "amazon-adsystem.com", "aaxads.com", "advertising.com", "adtech.de", "adform.net",
        "adroll.com", "rlcdn.com", "revcontent.com", "taboola.com", "outbrain.com",
        "mgid.com", "zergnet.com", "nativo.com", "adblade.com", "buysellads.com",
        "carbonads.net", "propellerads.com", "propellerclick.com", "popads.net", "popcash.net",
        "adsterra.com", "highperformanceformat.com", "exoclick.com", "juicyads.com", "trafficjunky.com",
        "hilltopads.net", "clickadu.com", "adcash.com", "zeroredirect.com", "monetag.com",
        "unityads.unity3d.com", "applovin.com", "ironsrc.com", "vungle.com", "chartboost.com",
        "inmobi.com", "mopub.com", "fyber.com", "tapjoy.com", "startappservice.com",
        // Trackers, telemetry, analytics & attribution
        "google-analytics.com", "analytics.google.com", "googletagmanager.com", "googletagservices.com",
        "hotjar.com", "mouseflow.com", "fullstory.com", "crazyegg.com", "clarity.ms",
        "mixpanel.com", "amplitude.com", "segment.io", "segment.com", "heap.io",
        "heapanalytics.com", "kissmetrics.com", "chartbeat.com", "quantserve.com", "scorecardresearch.com",
        "omtrdc.net", "demdex.net", "2o7.net", "everesttech.net", "krxd.net",
        "bluekai.com", "exelator.com", "eyeota.net", "tapad.com", "drawbridge.com",
        "adsafeprotected.com", "moatads.com", "doubleverify.com", "integralads.com",
        "branch.io", "app.link", "appsflyer.com", "adjust.com", "kochava.com", "singular.net",
        "newrelic.com", "nr-data.net", "bugsnag.com", "sentry.io", "loggly.com",
        "connect.facebook.net", "an.facebook.com", "ads.tiktok.com", "analytics.tiktok.com",
        "ads-twitter.com", "analytics.twitter.com", "ads.linkedin.com", "snapads.com", "sc-static.net",
        "ads.pinterest.com", "log.pinterest.com", "trk.pinterest.com", "ads.yahoo.com", "analytics.yahoo.com",
        "bat.bing.com", "c.bing.com", "yandexadexchange.net", "mc.yandex.ru",
        // Cookie & consent nag CDNs (never core site assets)
        "cookiebot.com", "consent.cookiebot.com", "cookielaw.org", "cdn.cookielaw.org",
        "onetrust.com", "optanon.blob.core.windows.net", "trustarc.com", "consent.trustarc.com",
        "quantcast.mgr.consensu.org", "fundingchoicesmessages.google.com", "didomi.io",
        "usercentrics.eu", "osano.com", "iubenda.com", "termly.io", "privacymanager.io"
    )

    private val BLOCK_PATH_FRAGMENTS = listOf(
        "/pagead/", "/doubleclick/", "/adsense/", "/adserver/", "/popunder", "/prebid",
        "/openrtb", "googlesyndication.com", "googleadservices.com"
    )

    fun isGlobalEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_GLOBAL_ADBLOCK, true)
    }

    fun setGlobalEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_GLOBAL_ADBLOCK, enabled).apply()
    }

    fun isCookieAutoDismissEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_COOKIE_AUTODISMISS, true)
    }

    fun setCookieAutoDismissEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_COOKIE_AUTODISMISS, enabled).apply()
    }

    fun normalizeSiteHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
        return host.lowercase(Locale.US).removePrefix("www.")
    }

    private fun loadSiteOverrides(context: Context): MutableMap<String, Boolean> {
        val prefs = context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SITE_OVERRIDES_JSON, null) ?: return linkedMapOf()
        val out = linkedMapOf<String, Boolean>()
        runCatching {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val host = keys.next()
                out[host] = obj.optBoolean(host, true)
            }
        }
        return out
    }

    fun getSiteOverride(context: Context, pageUrl: String?): Boolean? {
        val host = normalizeSiteHost(pageUrl)
        if (host.isBlank()) return null
        return loadSiteOverrides(context)[host]
    }

    fun isActiveForSite(context: Context, pageUrl: String?): Boolean {
        val override = getSiteOverride(context, pageUrl)
        return override ?: isGlobalEnabled(context)
    }

    fun setSiteOverride(context: Context, pageUrl: String?, enabled: Boolean?) {
        val host = normalizeSiteHost(pageUrl)
        if (host.isBlank()) return
        val map = loadSiteOverrides(context)
        if (enabled == null) map.remove(host) else map[host] = enabled
        val obj = JSONObject()
        map.entries.toList().takeLast(200).forEach { (k, v) -> obj.put(k, v) }
        context.getSharedPreferences(WebContainerActivity.PREFS_WEB_CONTROLS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SITE_OVERRIDES_JSON, obj.toString()).apply()
    }

    fun toggleForCurrentSite(context: Context, pageUrl: String?): Boolean {
        val cur = isActiveForSite(context, pageUrl)
        val next = !cur
        val host = normalizeSiteHost(pageUrl)
        if (host.isNotBlank()) {
            setSiteOverride(context, pageUrl, next)
        } else {
            setGlobalEnabled(context, next)
        }
        return next
    }

    fun isAdOrTrackerUrl(requestUrl: String): Boolean {
        val lower = requestUrl.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val host = normalizeSiteHost(lower)
        if (host.isNotBlank()) {
            if (host in BUNDLED_BLOCK_DOMAINS) return true
            // Check parent domains cleanly (e.g. s0.2mdn.net / metrics.example.com / ads.foo.com)
            var dotIdx = host.indexOf('.')
            while (dotIdx >= 0 && dotIdx + 1 < host.length) {
                val suffix = host.substring(dotIdx + 1)
                if (suffix in BUNDLED_BLOCK_DOMAINS) return true
                dotIdx = host.indexOf('.', dotIdx + 1)
            }
            if (host.startsWith("ads.") || host.startsWith("ad.") || host.startsWith("adservice.") ||
                host.startsWith("track.") || host.startsWith("pixel.") || host.startsWith("telemetry.")
            ) {
                return true
            }
        }
        return BLOCK_PATH_FRAGMENTS.any { lower.contains(it) }
    }

    fun emptyBlockedResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    fun injectCookieAndNagAutoDismissIfEnabled(
        context: Context,
        webView: WebView?,
        pageUrl: String?
    ) {
        if (webView == null) return
        if (!isCookieAutoDismissEnabled(context)) return
        if (!isActiveForSite(context, pageUrl)) return
        webView.evaluateJavascript(JS_AUTO_DISMISS_COOKIE_AND_APP_NAGS, null)
    }

    private const val JS_AUTO_DISMISS_COOKIE_AND_APP_NAGS = """
        (function() {
            try {
                if (window.__rnaCookieCleanerInstalled) return;
                window.__rnaCookieCleanerInstalled = true;
                var rejectTexts = [
                    'reject all', 'decline all', 'deny all', 'only necessary', 'essential only',
                    'necessary cookies only', 'continue without accepting', 'disagree', 'refuse',
                    'no thanks', 'not now', 'continue in browser', 'stay in browser', 'dismiss'
                ];
                function tryDismissOnce() {
                    var btns = document.querySelectorAll('button, a[role="button"], input[type="button"], [role="button"]');
                    for (var i = 0; i < btns.length; i++) {
                        var el = btns[i];
                        var txt = (el.innerText || el.value || el.getAttribute('aria-label') || '').trim().toLowerCase();
                        if (!txt || txt.length > 42) continue;
                        for (var j = 0; j < rejectTexts.length; j++) {
                            if (txt === rejectTexts[j] || txt.indexOf(rejectTexts[j]) === 0) {
                                var style = window.getComputedStyle(el);
                                if (style && style.display !== 'none' && style.visibility !== 'hidden') {
                                    el.click();
                                }
                                break;
                            }
                        }
                    }
                    var hideSelectors = [
                        '#onetrust-banner-sdk', '.onetrust-pc-dark-filter',
                        '#CybotCookiebotDialog', '.fc-consent-root', '.qc-cmp2-container',
                        '.cc-window', '.cc-banner', '[id*="cookie-banner" i]',
                        '[class*="cookie-banner" i]', '[class*="consent-banner" i]',
                        '.smartbanner', '#smartbanner', '[data-testid="app-upsell"]',
                        '.open-in-app-banner', '[class*="openInApp" i]', '[id*="open-in-app" i]'
                    ];
                    for (var k = 0; k < hideSelectors.length; k++) {
                        var nodes = document.querySelectorAll(hideSelectors[k]);
                        for (var n = 0; n < nodes.length; n++) {
                            nodes[n].style.setProperty('display', 'none', 'important');
                        }
                    }
                    if (document.body && window.getComputedStyle(document.body).overflow === 'hidden') {
                        document.body.style.overflow = 'auto';
                    }
                    if (document.documentElement && window.getComputedStyle(document.documentElement).overflow === 'hidden') {
                        document.documentElement.style.overflow = 'auto';
                    }
                }
                tryDismissOnce();
                setTimeout(tryDismissOnce, 800);
                setTimeout(tryDismissOnce, 2200);
            } catch (e) {}
        })();
    """
}
