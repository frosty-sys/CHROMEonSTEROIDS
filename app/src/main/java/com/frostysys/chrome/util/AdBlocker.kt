package com.frostysys.chrome.util

import android.net.Uri
import android.webkit.WebResourceResponse
import android.webkit.WebView
import java.io.ByteArrayInputStream
import java.util.Locale

object AdBlocker {
    private val BLOCK_DOMAINS: HashSet<String> = hashSetOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
        "pagead2.googlesyndication.com", "tpc.googlesyndication.com", "adnxs.com", "adsrvr.org",
        "rubiconproject.com", "pubmatic.com", "openx.net", "criteo.com", "criteo.net",
        "casalemedia.com", "indexexchange.com", "media.net", "amazon-adsystem.com", "adform.net",
        "adroll.com", "revcontent.com", "taboola.com", "outbrain.com", "mgid.com",
        "propellerads.com", "popads.net", "popcash.net", "adsterra.com", "exoclick.com",
        "google-analytics.com", "analytics.google.com", "googletagmanager.com", "hotjar.com",
        "mouseflow.com", "fullstory.com", "clarity.ms", "mixpanel.com", "amplitude.com",
        "quantserve.com", "scorecardresearch.com", "moatads.com", "doubleverify.com",
        "connect.facebook.net", "an.facebook.com", "ads.tiktok.com", "analytics.tiktok.com",
        "ads-twitter.com", "ads.linkedin.com", "bat.bing.com", "yandexadexchange.net",
        "cookiebot.com", "consent.cookiebot.com", "cookielaw.org", "cdn.cookielaw.org",
        "onetrust.com", "trustarc.com", "didomi.io", "usercentrics.eu"
    )

    private val BLOCK_PATHS = listOf(
        "/pagead/", "/doubleclick/", "/adsense/", "/adserver/", "/popunder", "/prebid", "/openrtb"
    )

    fun isAdOrTracker(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        val host = runCatching { Uri.parse(lower).host.orEmpty().removePrefix("www.") }.getOrDefault("")
        if (host.isNotBlank()) {
            if (host in BLOCK_DOMAINS) return true
            var dot = host.indexOf('.')
            while (dot >= 0 && dot + 1 < host.length) {
                if (host.substring(dot + 1) in BLOCK_DOMAINS) return true
                dot = host.indexOf('.', dot + 1)
            }
            if (host.startsWith("ads.") || host.startsWith("adservice.") || host.startsWith("telemetry.")) return true
        }
        return BLOCK_PATHS.any { lower.contains(it) }
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    fun injectCookieDismiss(webView: WebView?) {
        webView ?: return
        webView.evaluateJavascript(JS_DISMISS_COOKIES, null)
    }

    private const val JS_DISMISS_COOKIES = """
        (function(){
          try {
            if (window.__cosCookieCleaned) return;
            window.__cosCookieCleaned = true;
            var sels = ['#onetrust-banner-sdk','.onetrust-pc-dark-filter','#CybotCookiebotDialog','.fc-consent-root','.qc-cmp2-container','.cc-window','.cc-banner','[id*="cookie-banner" i]','[class*="cookie-banner" i]'];
            function clean(){
              for (var i=0;i<sels.length;i++){
                var ns = document.querySelectorAll(sels[i]);
                for (var j=0;j<ns.length;j++) ns[j].style.setProperty('display','none','important');
              }
            }
            clean(); setTimeout(clean, 900);
          } catch(e){}
        })();
    """
}
