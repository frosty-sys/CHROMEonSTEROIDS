package com.frostysys.chrome.util

import android.webkit.WebView

/**
 * Tracks whether the currently touched element inside a WebView (including SPAs with
 * inner overflow-y:auto/scroll containers) can still scroll upward so SwipeRefreshLayout
 * only triggers when the user is truly at the very top and cannot scroll up anymore.
 */
object ScrollGuard {
    fun buildScrollObserverJs(): String = """
        (function(){
          if (window.__cosScrollGuardInstalled) return;
          window.__cosScrollGuardInstalled = true;
          function report(v){
            try {
              if (window.CosScrollBridge && CosScrollBridge.setCanScrollUp) {
                CosScrollBridge.setCanScrollUp(!!v);
              }
            } catch(e){}
          }
          function canScrollUpFrom(target){
            try {
              if ((window.scrollY || window.pageYOffset || 0) > 1) return true;
              var se = document.scrollingElement || document.documentElement || document.body;
              if (se && se.scrollTop > 1) return true;
              if (document.body && document.body.scrollTop > 1) return true;
              var el = target && target.nodeType === 1 ? target : (target && target.parentElement);
              while (el && el !== document.documentElement) {
                if (el.scrollTop > 1) {
                  var st = window.getComputedStyle(el);
                  var oy = st && st.overflowY;
                  if (oy === 'auto' || oy === 'scroll' || oy === 'overlay') return true;
                }
                el = el.parentElement;
              }
            } catch(e){}
            return false;
          }
          var lastTarget = null;
          document.addEventListener('touchstart', function(ev){
            lastTarget = ev.target || null;
            report(canScrollUpFrom(lastTarget));
          }, { passive: true, capture: true });
          document.addEventListener('touchmove', function(ev){
            report(canScrollUpFrom(ev.target || lastTarget));
          }, { passive: true, capture: true });
          document.addEventListener('scroll', function(ev){
            report(canScrollUpFrom(ev.target || lastTarget));
          }, { passive: true, capture: true });
        })();
    """.trimIndent()

    fun inject(webView: WebView?) {
        webView?.evaluateJavascript(buildScrollObserverJs(), null)
    }
}
