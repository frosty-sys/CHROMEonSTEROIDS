/* ═══════════════════════════════════════════════════════════════════════════
   RNA. TV Showcase Website — Vanilla JS (Zero Dependencies / No Build Step)
   ═══════════════════════════════════════════════════════════════════════════ */
(function () {
  "use strict";

  var REPO = "frosty-sys/rnatv";
  var API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
  var FALLBACK_TAG = "v4.0.4";
  var FALLBACK_PAGE = "https://github.com/" + REPO + "/releases/latest";
  var THEME_KEY = "rna_site_theme";

  var yearEl = document.getElementById("year");
  if (yearEl) yearEl.textContent = String(new Date().getFullYear());

  // ── 1. Theme Management (Auto follows device + Light / Dark override) ──
  var themeBtn = document.getElementById("theme-toggle");
  var themeIcon = document.getElementById("theme-icon");
  var themeLabel = document.getElementById("theme-label");
  var footerThemeStatus = document.getElementById("footer-theme-status");
  var mediaDark = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;
  var themeOrder = ["auto", "light", "dark"];

  function getSavedTheme() {
    try {
      var val = localStorage.getItem(THEME_KEY);
      if (val === "light" || val === "dark" || val === "auto") return val;
    } catch (e) {}
    return "auto";
  }

  function applyTheme(mode) {
    if (mode === "light" || mode === "dark") {
      document.documentElement.setAttribute("data-theme", mode);
    } else {
      document.documentElement.removeAttribute("data-theme");
    }
    try {
      localStorage.setItem(THEME_KEY, mode);
    } catch (e) {}

    var effectiveDark = mode === "dark" || (mode === "auto" && mediaDark && mediaDark.matches);
    if (themeLabel) {
      themeLabel.textContent = mode === "auto" ? "Auto" : mode === "light" ? "Light" : "Dark";
    }
    if (themeBtn) {
      themeBtn.title = "Theme: " + (mode.charAt(0).toUpperCase() + mode.slice(1));
      themeBtn.setAttribute("aria-label", "Theme " + mode + ". Click to switch between Auto, Light, and Dark.");
    }
    if (footerThemeStatus) {
      footerThemeStatus.textContent =
        mode === "auto"
          ? "Theme: Auto (" + (effectiveDark ? "Dark" : "Light") + " from device)"
          : "Theme: " + (mode === "dark" ? "Dark" : "Light");
    }
    if (themeIcon) {
      if (mode === "auto") {
        themeIcon.innerHTML =
          '<circle cx="12" cy="12" r="9"></circle>' +
          '<path d="M12 3a9 9 0 0 1 0 18z" fill="currentColor" stroke="none"></path>';
      } else if (effectiveDark) {
        themeIcon.innerHTML =
          '<path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path>';
      } else {
        themeIcon.innerHTML =
          '<circle cx="12" cy="12" r="4"></circle>' +
          '<path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"></path>';
      }
    }
  }

  var currentTheme = getSavedTheme();
  applyTheme(currentTheme);

  if (themeBtn) {
    themeBtn.addEventListener("click", function () {
      var idx = themeOrder.indexOf(currentTheme);
      currentTheme = themeOrder[(idx + 1) % themeOrder.length];
      applyTheme(currentTheme);
    });
  }

  if (mediaDark) {
    var onSchemeChange = function () {
      if (currentTheme === "auto") applyTheme("auto");
    };
    if (mediaDark.addEventListener) mediaDark.addEventListener("change", onSchemeChange);
    else if (mediaDark.addListener) mediaDark.addListener(onSchemeChange);
  }

  // ── 2. Mobile Navigation Drawer ──
  var menuToggle = document.getElementById("menu-toggle");
  var mobileDrawer = document.getElementById("mobile-drawer");

  function setDrawerOpen(open) {
    if (!mobileDrawer || !menuToggle) return;
    mobileDrawer.classList.toggle("open", open);
    menuToggle.setAttribute("aria-expanded", String(open));
    menuToggle.setAttribute("aria-label", open ? "Close menu" : "Open menu");
  }

  if (menuToggle && mobileDrawer) {
    menuToggle.addEventListener("click", function () {
      setDrawerOpen(!mobileDrawer.classList.contains("open"));
    });
    mobileDrawer.querySelectorAll("a").forEach(function (link) {
      link.addEventListener("click", function () {
        setDrawerOpen(false);
      });
    });
    document.addEventListener("keydown", function (e) {
      if (e.key === "Escape") setDrawerOpen(false);
    });
  }

  // ── 3. Motion Play/Pause Toggle ──
  var motionBtn = document.getElementById("motion-toggle");
  var motionIcon = document.getElementById("motion-icon");
  var prefersReduced = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  var motionPaused = Boolean(prefersReduced);

  function syncMotionState() {
    document.body.classList.toggle("motion-paused", motionPaused);
    if (motionBtn) {
      motionBtn.setAttribute("aria-label", motionPaused ? "Resume animations" : "Pause animations");
      motionBtn.title = motionPaused ? "Resume animations" : "Pause animations";
    }
    if (motionIcon) {
      motionIcon.innerHTML = motionPaused
        ? '<polygon points="7 5 19 12 7 19 7 5"></polygon>'
        : '<rect x="6" y="5" width="4" height="14" rx="1"></rect><rect x="14" y="5" width="4" height="14" rx="1"></rect>';
    }
  }
  syncMotionState();

  if (motionBtn) {
    motionBtn.addEventListener("click", function () {
      motionPaused = !motionPaused;
      syncMotionState();
    });
  }

  // ── 4. Hero Focus Sweep & Prompt Cycle ──
  var heroTiles = Array.prototype.slice.call(document.querySelectorAll(".tv-tile"));
  var heroPromptEl = document.getElementById("hero-prompt-text");
  var heroPrompts = [
    "Ask RNA AI to launch apps, search, or optimize TV…",
    "\"Switch to HDMI 2 and turn on Game Mode\"",
    "\"Open SmartTube and search space documentaries\"",
    "\"Trim background RAM for smoother playback\""
  ];
  var aiPromptEl = document.getElementById("ai-typed-prompt");
  var aiReplyEl = document.getElementById("ai-typed-reply");
  var aiSamples = [
    {
      q: '"Open SmartTube and trim TV RAM"',
      a: "Cleared background cache, freed 284 MB, and launched SmartTube on your living room TV."
    },
    {
      q: '"Switch input to HDMI 2"',
      a: "Switched TV source to HDMI 2. Use Hold + Home anytime to jump right back to RNA. TV."
    },
    {
      q: '"Find sci-fi shows to watch tonight"',
      a: "Here are 5 top-rated sci-fi picks ready to open in Stremio or search inside RNA. Browser."
    }
  ];
  var tick = 0;

  window.setInterval(function () {
    if (motionPaused) return;
    tick++;
    if (heroTiles.length) {
      var activeIdx = tick % heroTiles.length;
      heroTiles.forEach(function (t, i) {
        t.classList.toggle("focused", i === activeIdx);
      });
    }
    if (heroPromptEl) {
      heroPromptEl.textContent = heroPrompts[tick % heroPrompts.length];
    }
    if (aiPromptEl && aiReplyEl && tick % 2 === 0) {
      var item = aiSamples[(tick / 2) % aiSamples.length];
      aiPromptEl.textContent = item.q;
      aiReplyEl.textContent = item.a;
    }
  }, 3000);

  // ── 5. Interactive Ultra Lite Switcher ──
  var ultraMockup = document.getElementById("ultra-mockup");
  var engineUi = document.getElementById("engine-ui");
  var engineAnim = document.getElementById("engine-anim");
  var engineMem = document.getElementById("engine-mem");

  if (ultraMockup) {
    ultraMockup.querySelectorAll("[data-engine]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var mode = btn.getAttribute("data-engine") === "ultra" ? "ultra" : "standard";
        ultraMockup.setAttribute("data-mode", mode);
        ultraMockup.querySelectorAll("[data-engine]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        if (engineUi) engineUi.textContent = mode === "ultra" ? "Pure View" : "Compose";
        if (engineAnim) engineAnim.textContent = mode === "ultra" ? "0ms / XML" : "Spring";
        if (engineMem) engineMem.textContent = mode === "ultra" ? "Ultra Low" : "Rich";
      });
    });
  }

  // ── 6. Interactive Web Companion Pad Switcher ──
  var padCenter = document.getElementById("pad-center-label");
  document.querySelectorAll("[data-pad]").forEach(function (btn) {
    btn.addEventListener("click", function () {
      var pad = btn.getAttribute("data-pad") || "Remote";
      document.querySelectorAll("[data-pad]").forEach(function (b) {
        b.classList.toggle("active", b === btn);
      });
      if (padCenter) {
        padCenter.textContent = pad === "Xbox" ? "A / X" : pad === "PSP" ? "CROSS" : "OK";
      }
    });
  });

  // ── 7. Screenshots Carousel Arrows ──
  var track = document.getElementById("carousel-track");
  var prevBtn = document.getElementById("carousel-prev");
  var nextBtn = document.getElementById("carousel-next");

  function scrollCarousel(dir) {
    if (!track) return;
    var step = Math.max(280, Math.round(track.clientWidth * 0.72));
    track.scrollBy({ left: dir * step, behavior: "smooth" });
  }
  if (prevBtn) prevBtn.addEventListener("click", function () { scrollCarousel(-1); });
  if (nextBtn) nextBtn.addEventListener("click", function () { scrollCarousel(1); });

  // ── 8. Floating Bottom CTA Pill on Scroll ──
  var floatingCta = document.getElementById("floating-cta");
  if (floatingCta) {
    var onScroll = function () {
      floatingCta.classList.toggle("visible", window.scrollY > 560);
    };
    window.addEventListener("scroll", onScroll, { passive: true });
    onScroll();
  }

  // ── 9. Safe HTML Escaping & Minimal Markdown Renderer for Release Notes ──
  function escapeHtml(str) {
    return String(str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function safeUrl(url) {
    var trimmed = String(url || "").trim();
    if (/^https?:\/\//i.test(trimmed)) return trimmed;
    return "#";
  }

  function formatInline(raw) {
    var s = escapeHtml(raw);
    s = s.replace(/`([^`]+)`/g, "<code>$1</code>");
    s = s.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
    s = s.replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, function (_, label, url) {
      return '<a href="' + escapeHtml(safeUrl(url)) + '" target="_blank" rel="noopener noreferrer">' + label + "</a>";
    });
    return s;
  }

  function renderMarkdownSafe(md) {
    var clean = String(md || "")
      .replace(/<!--[\s\S]*?-->/g, "")
      .replace(/\r\n/g, "\n")
      .trim();
    if (!clean) return "<p>See full release notes on GitHub Releases.</p>";

    var lines = clean.split("\n");
    var html = [];
    var inList = false;

    function closeList() {
      if (inList) {
        html.push("</ul>");
        inList = false;
      }
    }

    for (var i = 0; i < lines.length; i++) {
      var line = lines[i].trim();
      if (!line) {
        closeList();
        continue;
      }
      if (/^---+$/.test(line) || /^\*\*\*+$/.test(line)) {
        closeList();
        html.push("<hr />");
        continue;
      }
      if (/^\|/.test(line)) {
        // Skip raw markdown table rows in compact summary view
        closeList();
        continue;
      }
      var heading = line.match(/^(#{1,4})\s+(.*)$/);
      if (heading) {
        closeList();
        var level = Math.min(4, Math.max(2, heading[1].length));
        html.push("<h" + level + ">" + formatInline(heading[2]) + "</h" + level + ">");
        continue;
      }
      if (line.indexOf("> ") === 0) {
        closeList();
        html.push("<blockquote>" + formatInline(line.slice(2)) + "</blockquote>");
        continue;
      }
      var bullet = line.match(/^[-*+]\s+(.*)$/);
      if (bullet) {
        if (!inList) {
          html.push("<ul>");
          inList = true;
        }
        html.push("<li>" + formatInline(bullet[1]) + "</li>");
        continue;
      }
      closeList();
      html.push("<p>" + formatInline(line) + "</p>");
    }
    closeList();
    return html.join("\n");
  }

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "";
    var mb = bytes / (1024 * 1024);
    return mb.toFixed(1) + " MB";
  }

  // ── 10. Live GitHub Releases Integration (Seamless Fallback) ──
  function setDownloadLinks(url, tag, sizeBytes) {
    var safeHref = safeUrl(url);
    var sizeText = formatBytes(sizeBytes);
    [
      "nav-download-btn",
      "drawer-download-btn",
      "hero-download-btn",
      "release-download-btn",
      "floating-download-btn",
      "footer-dl-link"
    ].forEach(function (id) {
      var el = document.getElementById(id);
      if (el && safeHref !== "#") el.href = safeHref;
    });

    var heroLabel = document.getElementById("hero-download-label");
    if (heroLabel) {
      heroLabel.textContent = "Download APK (" + tag + (sizeText ? " · " + sizeText : "") + ")";
    }
    var relLabel = document.getElementById("release-download-label");
    if (relLabel) {
      relLabel.textContent = sizeText ? "Download " + sizeText : "Download APK";
    }
    var heroBadge = document.getElementById("hero-version-badge");
    if (heroBadge) {
      heroBadge.innerHTML = '<span class="badge-dot" aria-hidden="true"></span><span>' + escapeHtml(tag) + " · Free &amp; Open Source</span>";
    }
    var floatingVersion = document.getElementById("floating-version-text");
    if (floatingVersion) {
      floatingVersion.textContent = "RNA. TV " + tag;
    }
  }

  function applyReleaseData(data) {
    var tag = (data.tag_name || FALLBACK_TAG).trim();
    var title = (data.name || "RNA. TV " + tag).trim();
    var pageUrl = safeUrl(data.html_url || FALLBACK_PAGE);
    var downloadUrl = data.apk_url ? safeUrl(data.apk_url) : "";
    var sizeBytes = Number(data.apk_size || 0);
    var bestAssetName = data.apk_name || "";

    if (!downloadUrl) {
      var assets = Array.isArray(data.assets) ? data.assets : [];
      var bestAsset = null;
      var bestScore = -1;
      assets.forEach(function (a) {
        var name = String(a && a.name || "");
        var dl = String(a && a.browser_download_url || "");
        if (!/\.apk$/i.test(name) || !dl) return;
        var lower = name.toLowerCase();
        var score = lower.indexOf("-github.apk") >= 0 || lower.indexOf("_github.apk") >= 0
          ? 3
          : lower.indexOf("fdroid") < 0 && lower.indexOf("f-droid") < 0
            ? 2
            : 0;
        if (score > bestScore) {
          bestScore = score;
          bestAsset = a;
        }
      });
      downloadUrl = bestAsset ? bestAsset.browser_download_url : pageUrl;
      sizeBytes = bestAsset ? Number(bestAsset.size || 0) : 0;
      bestAssetName = bestAsset ? String(bestAsset.name || "") : "";
    }

    setDownloadLinks(downloadUrl, tag, sizeBytes);

    var sourcePill = document.getElementById("release-source-pill");
    if (sourcePill) sourcePill.textContent = "Latest Release · " + tag;

    var headingEl = document.getElementById("release-heading");
    if (headingEl) headingEl.textContent = title;

    var pageBtn = document.getElementById("release-page-btn");
    if (pageBtn && pageUrl !== "#") pageBtn.href = pageUrl;

    var published = "";
    if (data.published_at) {
      var d = new Date(data.published_at);
      if (!isNaN(d.getTime())) {
        published = d.toLocaleDateString(undefined, {
          year: "numeric",
          month: "short",
          day: "numeric"
        });
      }
    }
    var metaEl = document.getElementById("release-meta");
    if (metaEl) {
      var parts = [data.source || "GitHub Pages"];
      if (published) parts.push("Published " + published);
      if (bestAssetName) parts.push(bestAssetName);
      metaEl.textContent = parts.join(" · ");
    }

    var bodyEl = document.getElementById("release-body");
    if (bodyEl && data.body) {
      bodyEl.innerHTML = renderMarkdownSafe(data.body);
    }
  }

  function fetchLatestRelease() {
    var metaEl = document.getElementById("release-meta");
    if (!window.fetch) {
      if (metaEl) metaEl.textContent = "Showing bundled " + FALLBACK_TAG + " release highlights.";
      return;
    }

    fetch("./update.json", { cache: "no-cache" })
      .then(function (res) {
        if (!res.ok) throw new Error("Pages feed status " + res.status);
        return res.json();
      })
      .then(function (data) {
        applyReleaseData(data);
      })
      .catch(function () {
        return fetch(API_LATEST, {
          headers: { Accept: "application/vnd.github+json" }
        })
          .then(function (res) {
            if (!res.ok) throw new Error("GitHub API status " + res.status);
            return res.json();
          })
          .then(function (data) {
            applyReleaseData(data);
          })
          .catch(function () {
            if (metaEl) {
              metaEl.textContent = "Showing bundled " + FALLBACK_TAG + " notes (live feed unavailable right now).";
            }
          });
      });
  }

  fetchLatestRelease();
})();
