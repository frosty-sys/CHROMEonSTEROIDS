package com.frostysys.chrome.util

import android.net.Uri
import android.webkit.WebView
import com.frostysys.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class VideoResolveResult(
    val ok: Boolean,
    val downloadUrl: String = "",
    val suggestedFileName: String = "",
    val mimeType: String = "video/mp4",
    val pickerOptions: List<Pair<String, String>> = emptyList(),
    val errorMessage: String = ""
)

/**
 * Universal video download helper:
 *  - Detects long-press & context-menu events on `<video>` elements (and YouTube/social players) in WebView.
 *  - Resolves direct media links immediately for DownloadManager.
 *  - Resolves YouTube / Shorts / social platform links through dynamic public Cobalt-compatible API instances.
 */
object VideoDownloadHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var cachedInstances: List<String> = emptyList()

    @Volatile
    private var cacheTimestampMs: Long = 0L

    private val FALLBACK_COBALT_INSTANCES = listOf(
        "https://cobalt-backend.canine.tools",
        "https://cobalt-api.kwiatekmiki.com",
        "https://cobalt.alpha.wolfy.love",
        "https://api.cobalt.tools"
    )

    private val PLATFORM_HOSTS = listOf(
        "youtube.com", "m.youtube.com", "www.youtube.com", "youtu.be", "music.youtube.com",
        "tiktok.com", "vm.tiktok.com", "instagram.com", "x.com", "twitter.com",
        "reddit.com", "v.redd.it", "vimeo.com", "twitch.tv", "dailymotion.com",
        "facebook.com", "fb.watch", "soundcloud.com", "bilibili.com", "streamable.com"
    )

    fun normalizeYouTubeDotIfPresent(url: String): String {
        return AdBlocker.stripYouTubeDot(url) ?: url
    }

    fun isPlatformVideoUrl(rawUrl: String): Boolean {
        val clean = normalizeYouTubeDotIfPresent(rawUrl.trim())
        val uri = runCatching { Uri.parse(clean) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return false
        return PLATFORM_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    fun isDirectVideoUrl(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        if (lower.startsWith("blob:") || lower.startsWith("data:")) return false
        val path = runCatching { Uri.parse(lower).encodedPath.orEmpty() }.getOrDefault(lower)
        return path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mov") ||
            path.endsWith(".mkv") || path.endsWith(".m4v") || path.endsWith(".3gp") ||
            lower.contains(".mp4?") || lower.contains(".webm?") || lower.contains("mime=video") ||
            lower.contains("videoplayback")
    }

    fun sanitizeFileName(rawTitle: String, fallbackExt: String = "mp4"): String {
        val base = rawTitle
            .replace(" - YouTube", "", ignoreCase = true)
            .replace(" | YouTube", "", ignoreCase = true)
            .replace(Regex("[^a-zA-Z0-9._ -]+"), "_")
            .trim(' ', '_', '.')
            .take(64)
            .ifBlank { "video_${System.currentTimeMillis()}" }
        return if (base.lowercase(Locale.US).endsWith(".$fallbackExt")) base else "$base.$fallbackExt"
    }

    suspend fun resolveWithCobalt(
        rawUrl: String,
        title: String,
        audioOnly: Boolean = false
    ): VideoResolveResult = withContext(Dispatchers.IO) {
        val targetUrl = normalizeYouTubeDotIfPresent(rawUrl.trim())
        if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
            return@withContext VideoResolveResult(false, errorMessage = "Invalid video URL")
        }

        val ext = if (audioOnly) "mp3" else "mp4"
        val mime = if (audioOnly) "audio/mpeg" else "video/mp4"
        val defaultName = sanitizeFileName(title, ext)

        val instances = fetchWorkingInstances()
        var lastError = "No public download server responded."

        for (base in instances.take(6)) {
            val endpoint = base.trimEnd('/') + "/"
            val res = runCatching {
                val payload = JSONObject().apply {
                    put("url", targetUrl)
                    put("videoQuality", "720")
                    put("filenameStyle", "basic")
                    if (audioOnly) {
                        put("downloadMode", "audio")
                        put("audioFormat", "mp3")
                    } else {
                        put("downloadMode", "auto")
                        put("youtubeVideoCodec", "h264")
                    }
                }
                val req = Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "ChromeOnSteroids/${BuildConfig.VERSION_NAME}")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful || bodyStr.isBlank()) {
                        return@runCatching VideoResolveResult(
                            false,
                            errorMessage = "HTTP ${resp.code} from ${Uri.parse(base).host}"
                        )
                    }
                    val json = JSONObject(bodyStr)
                    val status = json.optString("status").lowercase(Locale.US)
                    when (status) {
                        "tunnel", "redirect", "stream", "local-processing" -> {
                            val dlUrl = json.optString("url")
                            val fn = json.optString("filename").ifBlank { defaultName }
                            if (dlUrl.startsWith("http")) {
                                VideoResolveResult(true, dlUrl, sanitizeFileName(fn, ext), mime)
                            } else {
                                VideoResolveResult(false, errorMessage = "Server returned empty URL")
                            }
                        }
                        "picker" -> {
                            val arr = json.optJSONArray("picker") ?: JSONArray()
                            val opts = mutableListOf<Pair<String, String>>()
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val pu = obj.optString("url")
                                val kind = obj.optString("type", "video").replaceFirstChar { it.uppercase() }
                                if (pu.startsWith("http")) opts.add("$kind ${i + 1}" to pu)
                            }
                            if (opts.size == 1) {
                                VideoResolveResult(true, opts[0].second, defaultName, mime)
                            } else if (opts.isNotEmpty()) {
                                VideoResolveResult(true, opts[0].second, defaultName, mime, pickerOptions = opts)
                            } else {
                                VideoResolveResult(false, errorMessage = "No downloadable streams found")
                            }
                        }
                        "error" -> {
                            val code = json.optJSONObject("error")?.optString("code").orEmpty()
                            VideoResolveResult(false, errorMessage = if (code.isNotBlank()) code else "Extraction blocked")
                        }
                        else -> {
                            val dlUrl = json.optString("url")
                            if (dlUrl.startsWith("http")) {
                                VideoResolveResult(true, dlUrl, defaultName, mime)
                            } else {
                                VideoResolveResult(false, errorMessage = "Unsupported API response")
                            }
                        }
                    }
                }
            }.getOrElse {
                VideoResolveResult(false, errorMessage = it.message ?: "Network error")
            }

            if (res.ok && res.downloadUrl.isNotBlank()) {
                return@withContext res
            }
            lastError = res.errorMessage
        }

        VideoResolveResult(false, errorMessage = lastError)
    }

    private fun fetchWorkingInstances(): List<String> {
        val now = System.currentTimeMillis()
        if (cachedInstances.isNotEmpty() && now - cacheTimestampMs < 10 * 60_000L) {
            return cachedInstances
        }
        val discovered = linkedSetOf<String>()

        // Source 1: cobalt.directory working API list
        runCatching {
            val req = Request.Builder()
                .url("https://cobalt.directory/api/working?type=api")
                .header("Accept", "application/json")
                .header("User-Agent", "ChromeOnSteroids/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    if (raw.startsWith("{")) {
                        val obj = JSONObject(raw)
                        val data = obj.optJSONObject("data") ?: obj
                        val arr = data.optJSONArray("youtube") ?: data.optJSONArray("all")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val u = arr.optString(i).trim()
                                if (u.startsWith("https://")) discovered.add(u)
                            }
                        }
                    } else if (raw.startsWith("[")) {
                        val arr = JSONArray(raw)
                        for (i in 0 until arr.length()) {
                            val item = arr.opt(i)
                            val u = when (item) {
                                is String -> item.trim()
                                is JSONObject -> item.optString("api").ifBlank { item.optString("url") }.trim()
                                else -> ""
                            }
                            if (u.startsWith("https://")) discovered.add(u)
                        }
                    }
                }
            }
        }

        // Source 2: instances.cobalt.best
        if (discovered.size < 3) {
            runCatching {
                val req = Request.Builder()
                    .url("https://instances.cobalt.best/api/instances.json")
                    .header("Accept", "application/json")
                    .header("User-Agent", "ChromeOnSteroids/${BuildConfig.VERSION_NAME}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONArray(resp.body?.string().orEmpty())
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val api = obj.optString("api").trim()
                            val online = obj.optBoolean("online", true)
                            if (online && api.startsWith("http")) {
                                val full = if (api.startsWith("https://")) api else "https://$api"
                                discovered.add(full)
                            }
                        }
                    }
                }
            }
        }

        discovered.addAll(FALLBACK_COBALT_INSTANCES)
        cachedInstances = discovered.toList()
        cacheTimestampMs = now
        return cachedInstances
    }

    /**
     * Injects:
     *  1) Real-time SPA URL navigation observer (`pushState`, `replaceState`, `popstate`, `hashchange`, `yt-navigate-finish`)
     *  2) Universal long-press / contextmenu detector on `<video>` elements & YouTube/social players
     */
    fun injectPageObservers(webView: WebView?) {
        webView ?: return
        webView.evaluateJavascript(JS_OBSERVERS, null)
    }

    private const val JS_OBSERVERS = """
        (function(){
          try {
            // 1. Real-time SPA URL tracking (fixes YouTube & other SPAs not updating omnibox until reload)
            if (!window.__cosUrlHookInstalled) {
              window.__cosUrlHookInstalled = true;
              var lastHref = window.location.href;
              function notifyUrl() {
                try {
                  var cur = window.location.href;
                  if (cur && cur !== lastHref) {
                    lastHref = cur;
                    if (window.CosPageBridge && window.CosPageBridge.onUrlChanged) {
                      window.CosPageBridge.onUrlChanged(cur);
                    }
                  }
                } catch(e){}
              }
              var _ps = history.pushState;
              history.pushState = function() {
                var r = _ps.apply(this, arguments);
                setTimeout(notifyUrl, 0);
                return r;
              };
              var _rs = history.replaceState;
              history.replaceState = function() {
                var r = _rs.apply(this, arguments);
                setTimeout(notifyUrl, 0);
                return r;
              };
              window.addEventListener('popstate', function(){ setTimeout(notifyUrl, 0); });
              window.addEventListener('hashchange', function(){ setTimeout(notifyUrl, 0); });
              window.addEventListener('yt-navigate-finish', function(){ setTimeout(notifyUrl, 20); });
              window.addEventListener('yt-page-data-updated', function(){ setTimeout(notifyUrl, 20); });
              // Lightweight fallback poll for frameworks that swap location internally
              setInterval(notifyUrl, 750);
            }

            // 2. Universal long-press / contextmenu detector for ANY <video> on the internet
            if (!window.__cosVideoHoldInstalled) {
              window.__cosVideoHoldInstalled = true;

              function findVideoAt(x, y) {
                if (document.elementsFromPoint) {
                  var els = document.elementsFromPoint(x, y);
                  for (var i = 0; i < els.length; i++) {
                    var el = els[i];
                    if (!el || !el.tagName) continue;
                    var tag = el.tagName.toLowerCase();
                    if (tag === 'video') return el;
                    if (el.closest) {
                      var v = el.closest('video');
                      if (v) return v;
                      var player = el.closest('ytm-player, #movie_player, #player-container-id, .html5-video-player, ytd-player, [data-testid="videoPlayer"]');
                      if (player) {
                        var innerV = player.querySelector('video');
                        if (innerV) return innerV;
                      }
                    }
                  }
                }
                // Hit-test visible <video> bounding rects in case overlays intercept touches
                var vids = document.getElementsByTagName('video');
                for (var j = 0; j < vids.length; j++) {
                  var r = vids[j].getBoundingClientRect();
                  if (r.width >= 80 && r.height >= 60 && x >= r.left && x <= r.right && y >= r.top && y <= r.bottom) {
                    return vids[j];
                  }
                }
                return null;
              }

              function extractVideoSrc(video) {
                if (!video) return '';
                var s = video.currentSrc || video.src || '';
                if (!s && video.querySelector) {
                  var srcEl = video.querySelector('source[src]');
                  if (srcEl) s = srcEl.src || '';
                }
                return s || '';
              }

              function triggerVideoMenu(video) {
                var src = extractVideoSrc(video);
                var pageUrl = window.location.href || '';
                var title = document.title || 'video';
                if (window.CosPageBridge && window.CosPageBridge.onVideoLongPressed) {
                  window.CosPageBridge.onVideoLongPressed(src, pageUrl, title);
                }
              }

              var holdTimer = null;
              var startX = 0, startY = 0;
              var firedByTouch = false;

              document.addEventListener('touchstart', function(e) {
                if (!e.touches || e.touches.length !== 1) return;
                var t = e.touches[0];
                var v = findVideoAt(t.clientX, t.clientY);
                if (!v) return;
                startX = t.clientX;
                startY = t.clientY;
                firedByTouch = false;
                clearTimeout(holdTimer);
                holdTimer = setTimeout(function() {
                  firedByTouch = true;
                  triggerVideoMenu(v);
                }, 560);
              }, { passive: true, capture: true });

              document.addEventListener('touchmove', function(e) {
                if (!holdTimer || !e.touches || !e.touches.length) return;
                var t = e.touches[0];
                if (Math.abs(t.clientX - startX) > 14 || Math.abs(t.clientY - startY) > 14) {
                  clearTimeout(holdTimer);
                  holdTimer = null;
                }
              }, { passive: true, capture: true });

              document.addEventListener('touchend', function() {
                clearTimeout(holdTimer);
                holdTimer = null;
              }, { passive: true, capture: true });

              document.addEventListener('touchcancel', function() {
                clearTimeout(holdTimer);
                holdTimer = null;
              }, { passive: true, capture: true });

              document.addEventListener('contextmenu', function(e) {
                var v = findVideoAt(e.clientX, e.clientY);
                if (v) {
                  e.preventDefault();
                  if (!firedByTouch) {
                    triggerVideoMenu(v);
                  }
                  firedByTouch = false;
                }
              }, { capture: true });
            }
          } catch(e){}
        })();
    """
}
