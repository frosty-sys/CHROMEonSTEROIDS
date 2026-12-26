package com.frostysys.chrome.util

import android.webkit.WebView
import java.util.Locale

/**
 * Ensures true Desktop Mode behavior across Android System WebView:
 *  - Authentic modern desktop User-Agent & navigator/userAgentData overrides
 *  - Viewport width injection (1280px) so responsive sites render desktop layouts
 *  - Automatic Desktop Mode lock for Chrome Web Store (`chromewebstore.google.com`)
 *  - Mobile-Reflow mode when a user toggles Desktop Mode OFF on Chrome Web Store:
 *    keeps the desktop site loaded (so extensions & "Add to Chrome" remain functional)
 *    while cleanly rearranging elements into a phone-friendly single-column UI.
 */
object DesktopModeHelper {

    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    fun isChromeWebStoreUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val low = url.lowercase(Locale.US)
        return low.contains("chromewebstore.google.com") || low.contains("chrome.google.com/webstore")
    }

    fun isEdgeAddonsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.lowercase(Locale.US).contains("microsoftedge.microsoft.com/addons")
    }

    /** Chrome Web Store & Edge Add-ons always request the desktop site to stay install-capable. */
    fun shouldUseDesktopUa(url: String?, userDesktopEnabled: Boolean): Boolean =
        userDesktopEnabled || isChromeWebStoreUrl(url) || isEdgeAddonsUrl(url)

    /** True when the user toggled Desktop Mode OFF on Chrome Web Store (desktop site + mobile reflow UI). */
    fun shouldUseCwsMobileReflow(url: String?, userDesktopEnabled: Boolean): Boolean =
        isChromeWebStoreUrl(url) && !userDesktopEnabled

    /** Injects desktop viewport + navigator hints so sites actually deliver desktop layouts. */
    fun injectDesktopEmulation(webView: WebView?) {
        if (webView == null) return
        val js = """
            (function(){
              try {
                // Force desktop viewport width (1280px) so CSS media queries trigger desktop layout
                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                  meta = document.createElement('meta');
                  meta.name = 'viewport';
                  (document.head || document.documentElement).appendChild(meta);
                }
                if (!window.__cosOrigViewport) window.__cosOrigViewport = meta.content || '';
                meta.setAttribute('content', 'width=1280, initial-scale=0.35, maximum-scale=5.0, user-scalable=yes');

                // Spoof navigator.platform & userAgentData for sites checking client hints in JS
                try { Object.defineProperty(navigator, 'platform', { get: () => 'Win32', configurable: true }); } catch(e){}
                try {
                  Object.defineProperty(navigator, 'maxTouchPoints', { get: () => 0, configurable: true });
                } catch(e){}
                try {
                  var uaData = {
                    brands: [
                      { brand: 'Google Chrome', version: '134' },
                      { brand: 'Chromium', version: '134' },
                      { brand: 'Not:A-Brand', version: '24' }
                    ],
                    mobile: false,
                    platform: 'Windows',
                    getHighEntropyValues: function(hints) {
                      return Promise.resolve({
                        brands: this.brands,
                        mobile: false,
                        platform: 'Windows',
                        platformVersion: '15.0.0',
                        architecture: 'x86',
                        bitness: '64',
                        uaFullVersion: '134.0.6998.89'
                      });
                    }
                  };
                  Object.defineProperty(navigator, 'userAgentData', { get: () => uaData, configurable: true });
                } catch(e){}
              } catch(e){}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    /**
     * Keeps Chrome Web Store running as the desktop site while rearranging grids, headers,
     * cards, and buttons into a crisp mobile-friendly single-column UI.
     */
    fun injectCwsMobileReflow(webView: WebView?) {
        if (webView == null) return
        val js = """
            (function(){
              try {
                // Keep mobile viewport width so text & cards are large and readable
                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                  meta = document.createElement('meta');
                  meta.name = 'viewport';
                  (document.head || document.documentElement).appendChild(meta);
                }
                meta.setAttribute('content', 'width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes');

                var id = 'cos-cws-mobile-reflow';
                if (document.getElementById(id)) return;
                var st = document.createElement('style');
                st.id = id;
                st.textContent = `
                  html, body {
                    max-width: 100vw !important;
                    overflow-x: hidden !important;
                  }
                  header, nav, [role="banner"], [role="navigation"] {
                    max-width: 100vw !important;
                    flex-wrap: wrap !important;
                  }
                  main, section, article, [role="main"] {
                    width: 100% !important;
                    max-width: 100% !important;
                    min-width: 0 !important;
                    box-sizing: border-box !important;
                    padding-left: 12px !important;
                    padding-right: 12px !important;
                  }
                  /* Collapse desktop multi-column extension grids into crisp mobile stack */
                  main div[style*="grid"],
                  section div[style*="grid"],
                  [class*="grid"],
                  [class*="Grid"] {
                    grid-template-columns: minmax(0, 1fr) !important;
                    gap: 12px !important;
                  }
                  /* Prevent wide fixed containers from causing horizontal scrolling */
                  div, section, aside, table, img, video, iframe {
                    max-width: 100% !important;
                    box-sizing: border-box !important;
                  }
                  /* Make search bar & extension header stack vertically on phone screens */
                  form, [role="search"] {
                    width: 100% !important;
                    max-width: 100% !important;
                  }
                  /* Keep Add to Chrome / Install button prominently full-width and tappable */
                  button {
                    max-width: 100% !important;
                    white-space: normal !important;
                  }
                  h1 {
                    font-size: 22px !important;
                    line-height: 1.25 !important;
                    word-break: break-word !important;
                  }
                  /* Extra bottom padding so floating Steroids bar never covers content */
                  body {
                    padding-bottom: 92px !important;
                  }
                `;
                (document.head || document.documentElement).appendChild(st);
              } catch(e){}
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    fun removeCwsMobileReflow(webView: WebView?) {
        webView?.evaluateJavascript(
            "(function(){try{var el=document.getElementById('cos-cws-mobile-reflow');if(el)el.remove();}catch(e){}})();",
            null
        )
    }
}
