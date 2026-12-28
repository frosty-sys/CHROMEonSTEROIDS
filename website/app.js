(function () {
  "use strict";

  var REPO = "frosty-sys/CHROMEonSTEROIDS";
  var API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
  var FEED_URL = "./update.json";
  var DEFAULT_TAG = "v0.18";
  var THEME_KEY = "cos_site_theme";
  var currentReleaseTag = DEFAULT_TAG;
  var currentReleaseAssets = [];

  var ENGINES = {
    google: {
      name: "Google",
      placeholder: "Search Google or type URL",
      wordmark: '<span style="color:#4285F4">G</span><span style="color:#EA4335">o</span><span style="color:#FBBC05">o</span><span style="color:#4285F4">g</span><span style="color:#34A853">l</span><span style="color:#EA4335">e</span>'
    },
    brave: {
      name: "Brave",
      placeholder: "Search Brave or type URL",
      wordmark: '<span style="color:#FB542B">Brave</span>'
    },
    bing: {
      name: "Bing",
      placeholder: "Search Bing or type URL",
      wordmark: '<span style="color:#008373">Bing</span>'
    },
    ddg: {
      name: "DuckDuckGo",
      placeholder: "Search DuckDuckGo or type URL",
      wordmark: '<span style="color:#DE5833">DuckDuckGo</span>'
    }
  };

  var state = {
    engine: "google",
    incognitoNtp: false,
    ctxAttached: true,
    aiMessages: [
      { role: "bot", text: "Hi! I'm Steroids on Chrome. I route prompts keyless across Kilo → OVHcloud → Pollinations → AI Horde — or your own encrypted Sandbase, Gemini, or Custom OpenAI key." }
    ],
    tabMode: "normal",
    normalTabs: [
      { id: 1, title: "New tab", url: "chrome://newtab", color: "#60a5fa" },
      { id: 2, title: "Chromium — Wikipedia", url: "en.wikipedia.org", color: "#34d399" },
      { id: 3, title: "Chrome on Steroids", url: "github.com", color: "#a5b4fc" }
    ],
    incogTabs: [
      { id: 101, title: "Private tab", url: "chrome://incognito", color: "#94a3b8" }
    ],
    groups: [
      { id: "g1", name: "Research", color: "#60a5fa", count: 2, preview: "Wikipedia · GitHub" },
      { id: "g2", name: "Reading", color: "#f59e0b", count: 3, preview: "MDN · Docs · Notes" }
    ],
    activeTabId: 2,
    nextTabId: 4,
    menuDesktop: false,
    prefs: {
      adBlock: true,
      httpsFirst: true,
      dnt: true,
      popups: true,
      darkSites: true,
      lockIncog: false
    }
  };

  function byId(id) {
    return document.getElementById(id);
  }

  function escapeHtml(str) {
    return String(str == null ? "" : str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function safeUrl(url) {
    if (!url) return "#";
    var trimmed = String(url).trim();
    if (/^https?:\/\//i.test(trimmed)) return trimmed;
    return "#";
  }

  /* ── Theme Switcher (Auto / Light / Dark) ── */
  function initTheme() {
    var btn = byId("theme-toggle-btn");
    var label = byId("theme-label");
    var icons = {
      auto: byId("theme-icon-auto"),
      light: byId("theme-icon-light"),
      dark: byId("theme-icon-dark")
    };
    var order = ["auto", "light", "dark"];

    function currentMode() {
      try {
        var saved = localStorage.getItem(THEME_KEY);
        if (saved === "light" || saved === "dark") return saved;
      } catch (e) {}
      return "auto";
    }

    function applyMode(mode) {
      if (mode === "auto") {
        document.documentElement.removeAttribute("data-theme");
        try { localStorage.removeItem(THEME_KEY); } catch (e) {}
      } else {
        document.documentElement.setAttribute("data-theme", mode);
        try { localStorage.setItem(THEME_KEY, mode); } catch (e) {}
      }
      var titleText = mode.charAt(0).toUpperCase() + mode.slice(1);
      if (label) label.textContent = titleText;
      if (btn) btn.title = "Theme: " + titleText;
      Object.keys(icons).forEach(function (k) {
        if (icons[k]) icons[k].style.display = k === mode ? "block" : "none";
      });
    }

    applyMode(currentMode());
    if (btn) {
      btn.addEventListener("click", function () {
        var idx = order.indexOf(currentMode());
        applyMode(order[(idx + 1) % order.length]);
      });
    }
  }

  /* ── Mobile Drawer ── */
  function initDrawer() {
    var btn = byId("hamburger-btn");
    var drawer = byId("mobile-drawer");
    if (!btn || !drawer) return;

    function setOpen(open) {
      drawer.classList.toggle("open", open);
      drawer.setAttribute("aria-hidden", open ? "false" : "true");
      btn.setAttribute("aria-expanded", open ? "true" : "false");
    }

    btn.addEventListener("click", function () {
      setOpen(!drawer.classList.contains("open"));
    });
    drawer.querySelectorAll("a").forEach(function (link) {
      link.addEventListener("click", function () { setOpen(false); });
    });
    document.addEventListener("keydown", function (ev) {
      if (ev.key === "Escape") setOpen(false);
    });
  }

  /* ── DEMO 1: Hero New Tab Page & Omnibox ── */
  function initNtpDemo() {
    var demo = byId("cos-ntp-demo");
    if (!demo) return;
    var wordmark = byId("cos-ntp-wordmark");
    var input = byId("cos-omnibox-input");
    var toast = byId("cos-ntp-toast");
    var modeTag = byId("cos-ntp-mode-tag");
    var incogBtn = byId("cos-incog-toggle-btn");

    function setToast(prefix, msg) {
      if (toast) toast.innerHTML = "<span>" + escapeHtml(prefix) + "</span> <strong>" + escapeHtml(msg) + "</strong>";
    }

    demo.querySelectorAll("[data-engine]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var id = btn.getAttribute("data-engine");
        var cfg = ENGINES[id];
        if (!cfg) return;
        state.engine = id;
        demo.querySelectorAll("[data-engine]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        if (wordmark && !state.incognitoNtp) wordmark.innerHTML = cfg.wordmark;
        if (input) input.placeholder = state.incognitoNtp ? "Search Incognito or type URL" : cfg.placeholder;
        setToast("Engine •", "Default search switched to " + cfg.name);
      });
    });

    if (incogBtn) {
      incogBtn.addEventListener("click", function () {
        state.incognitoNtp = !state.incognitoNtp;
        demo.classList.toggle("incognito", state.incognitoNtp);
        if (modeTag) modeTag.textContent = state.incognitoNtp ? "Incognito" : "Normal";
        if (wordmark) {
          wordmark.innerHTML = state.incognitoNtp
            ? '<span style="color:#e5e7eb">You\'ve gone Incognito</span>'
            : (ENGINES[state.engine] || ENGINES.google).wordmark;
        }
        if (input) {
          input.placeholder = state.incognitoNtp
            ? "Search Incognito or type URL"
            : (ENGINES[state.engine] || ENGINES.google).placeholder;
        }
        setToast(state.incognitoNtp ? "Private •" : "Normal •", state.incognitoNtp ? "History & cookies paused for this tab" : "Returned to standard NTP");
      });
    }

    var form = byId("cos-omnibox-form");
    if (form && input) {
      form.addEventListener("submit", function (ev) {
        ev.preventDefault();
        var q = input.value.trim();
        if (!q) return;
        var isUrl = /^https?:\/\//i.test(q) || (q.indexOf(".") > 0 && q.indexOf(" ") === -1);
        var cfg = ENGINES[state.engine] || ENGINES.google;
        setToast(isUrl ? "Navigate •" : cfg.name + " •", isUrl ? "Loading " + q : "Searching for \"" + q + "\"");
        input.value = "";
      });
    }

    demo.querySelectorAll("[data-ntp-toast]").forEach(function (el) {
      el.addEventListener("click", function () {
        setToast("Browser •", el.getAttribute("data-ntp-toast"));
      });
    });
  }

  /* ── DEMO 2: Steroids on Chrome AI Sheet ── */
  function initSteroidsAiDemo() {
    var box = byId("cos-ai-messages");
    var form = byId("cos-ai-form");
    var input = byId("cos-ai-input");
    var ctxBtn = byId("cos-ctx-toggle");
    var clearBtn = byId("cos-ai-reset-btn");
    var routeLbl = byId("cos-ai-route-label");
    if (!box) return;

    function render() {
      box.innerHTML = state.aiMessages.map(function (m) {
        return '<div class="ai-msg ' + (m.role === "user" ? "user" : "bot") + '">' + escapeHtml(m.text) + "</div>";
      }).join("");
      box.scrollTop = box.scrollHeight;
    }

    function replyFor(prompt) {
      var p = prompt.toLowerCase();
      var ctxNote = state.ctxAttached ? " (using attached tab: wikipedia.org/wiki/Chromium)" : " (no tab attached)";
      if (p.indexOf("summar") >= 0) {
        return "Summary" + ctxNote + ": Chromium is an open-source browser engine focusing on speed, sandboxing, and multi-process security. Chrome on Steroids pairs Chromium-style UX with pure Kotlin + XML Views.";
      }
      if (p.indexOf("rout") >= 0) {
        if (routeLbl) routeLbl.textContent = "Answered via Kilo Gateway (failover ready)";
        return "SteroidsAiRouter tries keyless free providers in health-ranked order: Kilo Gateway → OVHcloud AI → Pollinations.ai → AI Horde. Rate-limited or failing models enter cooldown automatically.";
      }
      if (p.indexOf("key") >= 0 || p.indexOf("gemini") >= 0 || p.indexOf("sandbase") >= 0 || p.indexOf("byok") >= 0) {
        return "Open Settings → Steroids in Chrome → AI providers and keys to add Sandbase, Google Gemini, or a Custom OpenAI endpoint. Keys are encrypted locally using Android Keystore.";
      }
      return "Routed preview" + ctxNote + ": In the real Android app, SteroidsAiRouter sends this straight to the fastest healthy provider with live latency and reliability tracking.";
    }

    function send(text) {
      var t = String(text || "").trim();
      if (!t) return;
      state.aiMessages.push({ role: "user", text: t });
      state.aiMessages.push({ role: "bot", text: replyFor(t) });
      render();
    }

    render();

    if (ctxBtn) {
      ctxBtn.addEventListener("click", function () {
        state.ctxAttached = !state.ctxAttached;
        ctxBtn.classList.toggle("active", state.ctxAttached);
        ctxBtn.setAttribute("aria-pressed", state.ctxAttached ? "true" : "false");
        ctxBtn.innerHTML = state.ctxAttached
          ? "<span>Tab attached:</span> wikipedia.org/wiki/Chromium"
          : "<span>Tab detached:</span> Click to share current tab";
      });
    }

    if (clearBtn) {
      clearBtn.addEventListener("click", function () {
        state.aiMessages = [
          { role: "bot", text: "Chat cleared. Ask anything about your attached tab or free AI routing." }
        ];
        if (routeLbl) routeLbl.textContent = "Kilo → OVHcloud → Pollinations → AI Horde";
        render();
      });
    }

    document.querySelectorAll("[data-cos-prompt]").forEach(function (chip) {
      chip.addEventListener("click", function () {
        send(chip.getAttribute("data-cos-prompt"));
      });
    });

    if (form && input) {
      form.addEventListener("submit", function (ev) {
        ev.preventDefault();
        send(input.value);
        input.value = "";
      });
    }
  }

  /* ── DEMO 3: Tab Switcher & Groups ── */
  function initTabsDemo() {
    var grid = byId("cos-tabs-grid");
    var badge = byId("cos-tabs-badge");
    var addBtn = byId("cos-tabs-add-btn");
    var ntpCount = byId("cos-ntp-tab-count");
    if (!grid) return;

    function render() {
      var total = state.normalTabs.length;
      if (badge) badge.textContent = String(state.tabMode === "incognito" ? state.incogTabs.length : state.tabMode === "groups" ? state.groups.length : total);
      if (ntpCount) ntpCount.textContent = String(total);

      if (state.tabMode === "groups") {
        grid.innerHTML = state.groups.map(function (g) {
          return (
            '<div class="cos-group-card">' +
              '<div class="cos-group-top">' +
                '<span class="cos-group-dot" style="background:' + g.color + '"></span>' +
                '<strong>' + escapeHtml(g.name) + '</strong>' +
                '<small>' + g.count + ' tabs</small>' +
              '</div>' +
              '<div class="cos-group-preview">' + escapeHtml(g.preview) + '</div>' +
            '</div>'
          );
        }).join("");
        return;
      }

      var list = state.tabMode === "incognito" ? state.incogTabs : state.normalTabs;
      grid.innerHTML = list.map(function (t) {
        var active = t.id === state.activeTabId;
        return (
          '<div class="cos-tab-card' + (active ? " active" : "") + '" data-select-tab="' + t.id + '">' +
            '<div class="cos-tab-card-hdr">' +
              '<span class="cos-group-dot" style="background:' + t.color + '"></span>' +
              '<span class="cos-tab-title">' + escapeHtml(t.title) + '</span>' +
              '<button type="button" class="cos-tab-close" data-close-tab="' + t.id + '" aria-label="Close ' + escapeHtml(t.title) + '">×</button>' +
            '</div>' +
            '<div class="cos-tab-body">' + escapeHtml(t.url) + '</div>' +
          '</div>'
        );
      }).join("");

      grid.querySelectorAll("[data-select-tab]").forEach(function (card) {
        card.addEventListener("click", function (ev) {
          if (ev.target.closest("[data-close-tab]")) return;
          state.activeTabId = Number(card.getAttribute("data-select-tab"));
          render();
        });
      });

      grid.querySelectorAll("[data-close-tab]").forEach(function (btn) {
        btn.addEventListener("click", function () {
          var id = Number(btn.getAttribute("data-close-tab"));
          if (state.tabMode === "incognito") {
            if (state.incogTabs.length > 1) state.incogTabs = state.incogTabs.filter(function (t) { return t.id !== id; });
          } else {
            if (state.normalTabs.length > 1) state.normalTabs = state.normalTabs.filter(function (t) { return t.id !== id; });
          }
          render();
        });
      });
    }

    document.querySelectorAll("[data-tab-mode]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.tabMode = btn.getAttribute("data-tab-mode");
        document.querySelectorAll("[data-tab-mode]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        render();
      });
    });

    if (addBtn) {
      addBtn.addEventListener("click", function () {
        if (state.tabMode === "groups") {
          var n = state.groups.length + 1;
          var palette = ["#60a5fa", "#f59e0b", "#34d399", "#f472b6", "#a78bfa"];
          state.groups.push({ id: "g" + n, name: "Group " + n, color: palette[n % palette.length], count: 1, preview: "New tab" });
        } else if (state.tabMode === "incognito") {
          state.incogTabs.push({ id: 100 + state.nextTabId++, title: "Private tab", url: "chrome://incognito", color: "#94a3b8" });
        } else {
          var id = state.nextTabId++;
          state.normalTabs.push({ id: id, title: "New tab #" + id, url: "chrome://newtab", color: "#38bdf8" });
          state.activeTabId = id;
        }
        render();
      });
    }

    render();
  }

  /* ── DEMO 4: Overflow Menu Replica ── */
  function initMenuDemo() {
    var menu = byId("cos-chrome-menu");
    var toast = byId("cos-menu-toast");
    var quickRow = byId("cos-menu-quickrow");
    var webOnly = byId("cos-menu-web-only");
    var desktopBtn = byId("cos-menu-desktop-btn");
    var desktopState = byId("cos-menu-desktop-state");
    if (!menu) return;

    function setToast(msg) {
      if (toast) toast.innerHTML = "<span>Menu •</span> <strong>" + escapeHtml(msg) + "</strong>";
    }

    document.querySelectorAll("[data-menu-ctx]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var isWeb = btn.getAttribute("data-menu-ctx") === "web";
        document.querySelectorAll("[data-menu-ctx]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        if (quickRow) quickRow.style.display = isWeb ? "grid" : "none";
        if (webOnly) webOnly.style.display = isWeb ? "block" : "none";
        setToast(isWeb ? "Showing Webpage overflow menu" : "Showing New Tab Page overflow menu");
      });
    });

    menu.querySelectorAll("[data-menu-action]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        setToast(btn.getAttribute("data-menu-action"));
      });
    });

    if (desktopBtn && desktopState) {
      desktopBtn.addEventListener("click", function () {
        state.menuDesktop = !state.menuDesktop;
        desktopState.textContent = state.menuDesktop ? "ON" : "OFF";
        desktopState.style.color = state.menuDesktop ? "#60a5fa" : "var(--rna-muted)";
        setToast("Desktop site turned " + (state.menuDesktop ? "ON" : "OFF"));
      });
    }
  }

  /* ── DEMO 5: Privacy & Appearance Controls ── */
  function initPrivacyDemo() {
    var win = byId("cos-privacy-demo");
    var preview = byId("cos-addr-preview");
    if (!win) return;

    win.querySelectorAll("[data-cos-pref]").forEach(function (row) {
      row.addEventListener("click", function () {
        var key = row.getAttribute("data-cos-pref");
        state.prefs[key] = !state.prefs[key];
        var on = Boolean(state.prefs[key]);
        row.setAttribute("aria-pressed", on ? "true" : "false");
        var badge = row.querySelector(".ultra-ctrl-badge");
        if (badge) {
          badge.textContent = on ? "ON" : "OFF";
          badge.classList.toggle("on", on);
        }
      });
    });

    win.querySelectorAll("[data-addr-pos]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var pos = btn.getAttribute("data-addr-pos");
        win.querySelectorAll("[data-addr-pos]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        if (preview) preview.setAttribute("data-pos", pos);
      });
    });
  }

  /* ── DEMO 6: Accessibility Zoom Preview ── */
  function initZoomDemo() {
    var slider = byId("cos-zoom-slider");
    var val = byId("cos-zoom-val");
    var pct = byId("cos-zoom-pct");
    var sample = byId("cos-zoom-sample");
    if (!slider || !sample) return;

    function updateZoom() {
      var z = Number(slider.value || 100);
      if (val) val.textContent = z + "%";
      if (pct) pct.textContent = z + "%";
      sample.style.fontSize = (z / 100) * 0.92 + "rem";
    }

    slider.addEventListener("input", updateZoom);
    updateZoom();

    [
      { id: "cos-force-zoom-btn", label: "Force Zoom", on: true },
      { id: "cos-zoom-menu-btn", label: "Show in Menu", on: false },
      { id: "cos-simple-view-btn", label: "Simplified View", on: false }
    ].forEach(function (cfg) {
      var el = byId(cfg.id);
      if (!el) return;
      var active = cfg.on;
      el.addEventListener("click", function () {
        active = !active;
        el.setAttribute("aria-pressed", active ? "true" : "false");
        el.classList.toggle("active-chip", active);
        el.textContent = cfg.label + ": " + (active ? "ON" : "OFF");
      });
    });
  }

  /* ── Floating Bottom CTA Pill ── */
  function initFloatingCta() {
    var pill = byId("floating-cta");
    var hero = document.querySelector(".hero");
    if (!pill || !hero) return;

    function checkScroll() {
      var rect = hero.getBoundingClientRect();
      var show = rect.bottom < 120;
      pill.classList.toggle("visible", show);
      pill.setAttribute("aria-hidden", show ? "false" : "true");
    }

    window.addEventListener("scroll", checkScroll, { passive: true });
    checkScroll();
  }

  /* ── Safe Markdown Renderer for Release Notes ── */
  function renderMarkdownSafe(raw) {
    var normalized = String(raw || "").replace(/\r\n/g, "\n").replace(/\r/g, "\n");
    normalized = normalized.replace(/<!--[\s\S]*?-->/g, "").trim();
    var lines = normalized.split("\n");

    function isSafeHttpLink(url) {
      return /^https?:\/\/[^\s<>"')]+$/i.test(String(url || "").trim());
    }

    function trimUrlTail(url) {
      return String(url || "").replace(/[.,;:!?)]+$/, "");
    }

    function inlineFmt(text) {
      var tokens = [];
      function stash(html) {
        var id = "\u0000T" + tokens.length + "\u0000";
        tokens.push(html);
        return id;
      }

      var s = String(text || "").replace(/`([^`]+)`/g, function (_, code) {
        return stash("<code>" + escapeHtml(code) + "</code>");
      });
      s = s.replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, function (_, label, rawUrl) {
        var cleanLabel = escapeHtml(label.replace(/[`*_]{1,2}/g, ""));
        var url = trimUrlTail(rawUrl);
        if (!isSafeHttpLink(url)) return stash("<span>" + cleanLabel + "</span>");
        return stash('<a href="' + escapeHtml(url) + '" target="_blank" rel="noopener noreferrer">' + cleanLabel + "</a>");
      });
      s = s.replace(/(https?:\/\/[^\s<>"')\]]+)/gi, function (match) {
        var url = trimUrlTail(match);
        var tail = match.slice(url.length);
        if (!isSafeHttpLink(url)) return match;
        return stash('<a href="' + escapeHtml(url) + '" target="_blank" rel="noopener noreferrer">' + escapeHtml(url) + "</a>") + tail;
      });
      s = escapeHtml(s);
      s = s.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
      s = s.replace(/__([^_]+)__/g, "<strong>$1</strong>");
      s = s.replace(/~~([^~]+)~~/g, "<del>$1</del>");
      s = s.replace(/(^|[^*])\*([^*]+)\*(?!\*)/g, "$1<em>$2</em>");
      return s.replace(/\u0000T(\d+)\u0000/g, function (_, idx) {
        return tokens[Number(idx)] || "";
      });
    }

    var html = [];
    var inList = false;
    var i = 0;
    while (i < lines.length) {
      var trimmed = lines[i].trim();
      if (!trimmed) {
        if (inList) { html.push("</ul>"); inList = false; }
        i++;
        continue;
      }
      if (/^---+$/.test(trimmed)) {
        if (inList) { html.push("</ul>"); inList = false; }
        html.push("<hr />");
        i++;
        continue;
      }
      var hMatch = trimmed.match(/^(#{1,4})\s+(.*)$/);
      if (hMatch) {
        if (inList) { html.push("</ul>"); inList = false; }
        var level = Math.min(4, Math.max(2, hMatch[1].length));
        html.push("<h" + level + ">" + inlineFmt(hMatch[2]) + "</h" + level + ">");
        i++;
        continue;
      }
      if (/^>\s*/.test(trimmed)) {
        if (inList) { html.push("</ul>"); inList = false; }
        html.push("<blockquote>" + inlineFmt(trimmed.replace(/^>\s*/, "")) + "</blockquote>");
        i++;
        continue;
      }
      var liMatch = trimmed.match(/^[-*]\s+(.*)$/);
      if (liMatch) {
        if (!inList) { html.push("<ul>"); inList = true; }
        html.push("<li>" + inlineFmt(liMatch[1]) + "</li>");
        i++;
        continue;
      }
      if (inList) { html.push("</ul>"); inList = false; }
      html.push("<p>" + inlineFmt(trimmed) + "</p>");
      i++;
    }
    if (inList) html.push("</ul>");
    return html.join("\n");
  }

  /* ── Live Release Sync (./update.json -> GitHub Releases API fallback) ── */
  function normalizeTag(raw) {
    var t = String(raw || DEFAULT_TAG).trim();
    if (!t) return DEFAULT_TAG;
    return t.charAt(0) === "v" || t.charAt(0) === "V" ? "v" + t.slice(1) : "v" + t;
  }

  function buildDirectApkUrl(tag) {
    var t = normalizeTag(tag);
    return "https://github.com/" + REPO + "/releases/download/" + t + "/ChromeOnSteroids-" + t + "-github.apk";
  }

  function pickPreferredApk(assets) {
    if (!Array.isArray(assets) || !assets.length) return "";
    var apks = assets.filter(function (a) {
      var name = String((a && a.name) || "");
      return /chromeonsteroids/i.test(name) && /\.apk$/i.test(name) && !/f-?droid/i.test(name);
    });
    var cosGithub = apks.find(function (a) { return /chromeonsteroids-v.*github/i.test(a.name || ""); });
    var githubApk = apks.find(function (a) { return /github/i.test(a.name || ""); });
    return (cosGithub || githubApk || apks[0] || {}).browser_download_url || "";
  }

  function detectDeviceAbi() {
    var ua = (navigator.userAgent || "").toLowerCase();
    if (/aarch64|arm64/.test(ua)) return "arm64-v8a";
    if (/armv7|armeabi|arm;/.test(ua)) return "armeabi-v7a";
    if (/x86_64|amd64|win64|x64/.test(ua)) return "x86_64";
    return "";
  }

  function detectBestAndroidApkUrl(tag, assets) {
    var t = normalizeTag(tag);
    var abi = detectDeviceAbi();
    var isAndroid = /android/i.test(navigator.userAgent || "");
    if (Array.isArray(assets) && assets.length) {
      if (isAndroid && abi) {
        var abiHit = assets.find(function (a) {
          return String(a.name || "").toLowerCase().indexOf("-" + abi + ".apk") >= 0;
        });
        if (abiHit && abiHit.browser_download_url) return { url: abiHit.browser_download_url, label: "Download APK (" + abi + ")" };
      }
      var univ = pickPreferredApk(assets);
      if (univ) return { url: univ, label: "Download APK" };
    }
    if (isAndroid && abi) {
      return {
        url: "https://github.com/" + REPO + "/releases/download/" + t + "/ChromeOnSteroids-" + t + "-github-" + abi + ".apk",
        label: "Download APK (" + abi + ")"
      };
    }
    return { url: buildDirectApkUrl(t), label: "Download APK" };
  }

  function buildAllDownloadEntries(tag, assets) {
    var t = normalizeTag(tag);
    var base = "https://github.com/" + REPO + "/releases/download/" + t + "/";
    function findUrl(pattern, fallbackName) {
      if (Array.isArray(assets)) {
        var hit = assets.find(function (a) { return pattern.test(String(a.name || "")); });
        if (hit && hit.browser_download_url) return safeUrl(hit.browser_download_url);
      }
      return safeUrl(base + fallbackName);
    }
    var detectedAbi = detectDeviceAbi();
    return [
      { group: "Android (GeckoView + WebView)", items: [
        { label: "ARM64-v8a", sub: "Most modern phones (~65 MB)", badge: detectedAbi === "arm64-v8a" ? "Recommended" : "APK", url: findUrl(/-github-arm64-v8a\.apk$/i, "ChromeOnSteroids-" + t + "-github-arm64-v8a.apk") },
        { label: "ARMv7 (armeabi-v7a)", sub: "Older 32-bit Android devices", badge: detectedAbi === "armeabi-v7a" ? "Recommended" : "APK", url: findUrl(/-github-armeabi-v7a\.apk$/i, "ChromeOnSteroids-" + t + "-github-armeabi-v7a.apk") },
        { label: "x86_64", sub: "Emulators & Chromebooks", badge: detectedAbi === "x86_64" ? "Recommended" : "APK", url: findUrl(/-github-x86_64\.apk$/i, "ChromeOnSteroids-" + t + "-github-x86_64.apk") },
        { label: "Universal", sub: "All ABIs combined (largest)", badge: "APK", url: findUrl(/-github\.apk$/i, "ChromeOnSteroids-" + t + "-github.apk") }
      ]},
      { group: "Android (WebView-only)", items: [
        { label: "WebView-only", sub: "Lightweight, no GeckoView", badge: "APK", url: findUrl(/-github-webview\.apk$/i, "ChromeOnSteroids-" + t + "-github-webview.apk") }
      ]},
      { group: "Windows Desktop (KMP)", items: [
        { label: "JCEF + WebView2 Setup", sub: "Switchable Chromium engine installer", badge: "EXE", url: findUrl(/windows.*jcef-webview2.*\.exe$/i, "ChromeOnSteroids-" + t + "-windows-jcef-webview2-setup.exe") },
        { label: "JCEF + WebView2 Portable", sub: "Zipped bundle with runtime", badge: "ZIP", url: findUrl(/windows.*jcef-webview2.*\.zip$/i, "ChromeOnSteroids-" + t + "-windows-jcef-webview2-portable.zip") },
        { label: "WebView2-only Setup", sub: "Uses system Evergreen WebView2", badge: "EXE", url: findUrl(/windows.*webview2(?!.*jcef).*\.exe$/i, "ChromeOnSteroids-" + t + "-windows-webview2-setup.exe") },
        { label: "WebView2-only Portable", sub: "Lightweight portable zip", badge: "ZIP", url: findUrl(/windows.*webview2(?!.*jcef).*\.zip$/i, "ChromeOnSteroids-" + t + "-windows-webview2-portable.zip") }
      ]},
      { group: "Source & Checksums", items: [
        { label: "Source Code Archive", sub: "Complete repository snapshot", badge: "ZIP", url: findUrl(/\.source-code\.zip$/i, "ChromeOnSteroids-" + t + ".source-code.zip") },
        { label: "SHA256SUMS.txt", sub: "Verify download integrity", badge: "TXT", url: findUrl(/^SHA256SUMS\.txt$/i, "SHA256SUMS.txt") }
      ]}
    ];
  }

  function closeAllDlMenus() {
    document.querySelectorAll(".dl-more-menu").forEach(function (m) { m.remove(); });
    document.querySelectorAll("[data-dl-more-toggle]").forEach(function (b) { b.setAttribute("aria-expanded", "false"); });
  }

  function initDownloadMenus() {
    document.querySelectorAll("[data-dl-more-toggle]").forEach(function (btn) {
      btn.addEventListener("click", function (ev) {
        ev.preventDefault();
        ev.stopPropagation();
        var root = btn.closest("[data-dl-menu-root]");
        if (!root) return;
        var existing = root.querySelector(".dl-more-menu");
        closeAllDlMenus();
        if (existing) return;

        var menu = document.createElement("div");
        menu.className = "dl-more-menu";
        menu.setAttribute("role", "menu");
        var groups = buildAllDownloadEntries(currentReleaseTag, currentReleaseAssets);
        menu.innerHTML = groups.map(function (g) {
          var rows = g.items.map(function (item) {
            return (
              '<a class="dl-more-item" role="menuitem" href="' + escapeHtml(item.url) + '" rel="noopener noreferrer">' +
                '<span><strong>' + escapeHtml(item.label) + '</strong><small>' + escapeHtml(item.sub) + '</small></span>' +
                '<em class="dl-more-badge">' + escapeHtml(item.badge) + '</em>' +
              '</a>'
            );
          }).join("");
          return '<div class="dl-more-group-title">' + escapeHtml(g.group) + '</div>' + rows;
        }).join("");
        root.appendChild(menu);
        btn.setAttribute("aria-expanded", "true");
      });
    });

    document.addEventListener("click", function (ev) {
      if (!ev.target.closest("[data-dl-menu-root]")) closeAllDlMenus();
    });
    document.addEventListener("keydown", function (ev) {
      if (ev.key === "Escape") closeAllDlMenus();
    });
  }

  function applyReleaseData(data) {
    var tag = normalizeTag(data.tag || data.versionName || DEFAULT_TAG);
    currentReleaseTag = tag;
    if (Array.isArray(data.assets)) currentReleaseAssets = data.assets;
    var title = data.title || ("Chrome on Steroids " + tag);
    var autoPicked = detectBestAndroidApkUrl(tag, currentReleaseAssets);
    var candidateDl = data.apkUrl || data.downloadUrl || "";
    var isValidApk = /\.apk(?:\?|$)/i.test(candidateDl);
    var dl = safeUrl(autoPicked.url || (isValidApk ? candidateDl : buildDirectApkUrl(tag)));
    var page = safeUrl(data.releaseUrl || ("https://github.com/" + REPO + "/releases/tag/" + tag));
    var notes = data.notes || data.body || "";
    var heroLabel = byId("hero-download-label");
    if (heroLabel) heroLabel.textContent = autoPicked.label;

    var heroPill = byId("hero-version-pill");
    var relTag = byId("release-tag-pill");
    var relTitle = byId("release-title");
    var relMeta = byId("release-meta");
    var relBody = byId("release-body");
    var floatText = byId("floating-version-text");
    var footerLabel = byId("footer-version-label");

    if (heroPill) heroPill.textContent = "Chrome on Steroids " + tag + " • Open Source";
    if (relTag) relTag.textContent = tag;
    if (relTitle) relTitle.textContent = title;
    if (floatText) floatText.textContent = "Chrome on Steroids " + tag;
    if (footerLabel) footerLabel.textContent = tag;

    if (relMeta) {
      var dateStr = data.publishedAt ? new Date(data.publishedAt).toLocaleDateString(undefined, { year: "numeric", month: "short", day: "numeric" }) : "";
      var source = data.sourceLabel || "GitHub Pages update.json";
      relMeta.textContent = [dateStr, source].filter(Boolean).join(" • ");
    }

    ["nav-download-btn", "drawer-download-btn", "hero-download-btn", "release-download-btn", "floating-download-btn", "footer-dl-link"].forEach(function (id) {
      var el = byId(id);
      if (el && dl !== "#") el.href = dl;
    });
    var pageBtn = byId("release-page-btn");
    if (pageBtn && page !== "#") pageBtn.href = page;

    if (relBody && notes) {
      relBody.innerHTML = renderMarkdownSafe(notes);
    }
  }

  function loadLatestRelease() {
    fetch(FEED_URL, { cache: "no-store" })
      .then(function (r) {
        if (!r.ok) throw new Error("feed unavailable");
        return r.json();
      })
      .then(function (feed) {
        var feedTag = normalizeTag(feed.tag_name || feed.version || feed.versionName || feed.tag || DEFAULT_TAG);
        var feedApkName = String(feed.apk_name || "");
        var feedApk = String(feed.apk_url || feed.downloadUrl || feed.apkUrl || "");
        if ((feedApkName && !/chromeonsteroids/i.test(feedApkName)) || (feedApk && !/chromeonsteroids/i.test(feedApk))) {
          throw new Error("ignoring non-Chrome on Steroids feed entry");
        }
        applyReleaseData({
          tag: feedTag,
          title: feed.name || feed.title || ("Chrome on Steroids " + feedTag),
          notes: feed.body || feed.description || feed.releaseNotes || "",
          apkUrl: feedApk || buildDirectApkUrl(feedTag),
          releaseUrl: feed.html_url || feed.releaseUrl || ("https://github.com/" + REPO + "/releases/tag/" + feedTag),
          publishedAt: feed.published_at || feed.publishedAt || feed.updatedAt || "",
          sourceLabel: "Synced via GitHub Pages update.json"
        });
      })
      .catch(function () {
        fetch(API_LATEST, { headers: { Accept: "application/vnd.github+json" } })
          .then(function (r) {
            if (!r.ok) throw new Error("api unavailable");
            return r.json();
          })
          .then(function (rel) {
            var matchedApk = pickPreferredApk(rel.assets);
            if (!matchedApk) throw new Error("latest release has no Chrome on Steroids APK");
            var relTag = normalizeTag(rel.tag_name || DEFAULT_TAG);
            applyReleaseData({
              tag: relTag,
              title: rel.name || ("Chrome on Steroids " + relTag),
              notes: rel.body || "",
              apkUrl: matchedApk,
              assets: rel.assets || [],
              releaseUrl: rel.html_url || ("https://github.com/" + REPO + "/releases/tag/" + relTag),
              publishedAt: rel.published_at || "",
              sourceLabel: "Synced via GitHub Releases API"
            });
          })
          .catch(function () {
            var relMeta = byId("release-meta");
            if (relMeta) relMeta.textContent = "Showing bundled " + DEFAULT_TAG + " notes • Waiting for Chrome on Steroids GitHub release";
          });
      });
  }

  document.addEventListener("DOMContentLoaded", function () {
    initTheme();
    initDrawer();
    initNtpDemo();
    initSteroidsAiDemo();
    initTabsDemo();
    initMenuDemo();
    initPrivacyDemo();
    initZoomDemo();
    initFloatingCta();
    initDownloadMenus();
    loadLatestRelease();
  });
})();
