(function () {
  "use strict";

  var REPO = "frosty-sys/rnatv";
  var API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
  var FEED_URL = "./update.json";
  var DEFAULT_RELEASES_URL = "https://github.com/" + REPO + "/releases/latest";

  var state = {
    tvTab: "home",
    engine: "ultra",
    ultra: {
      ultraMode: true,
      xmlAnim: false,
      solidBackdrop: true,
      lowRamBitmaps: true,
      ultraFiles: false,
      ultraAi: false,
      continueWatching: false
    },
    aiView: "chat",
    aiChips: { Voice: false, Agent: false, Incognito: false },
    aiMessages: [
      { role: "bot", text: "Hi! I'm RNA. AI running gemini-3.5-flash-lite. Ask about Ultra Lite Mode, remote shortcuts, or TV setup." }
    ],
    aiHistory: [
      "Enable Ultra Lite Mode on 1 GB TV",
      "Connect Web Companion Remote via QR",
      "Remap MIC button to RNA. AI Voice"
    ],
    browserTabs: [
      { id: 1, title: "Quick Start", url: "https://rnatv.local/guide", desc: "Fast, remote-optimized TV browsing with D-Pad cursor snapping, 6 concurrent tabs, and native ad filtering." },
      { id: 2, title: "RNA. TV GitHub", url: "https://github.com/frosty-sys/rnatv", desc: "Browse source code, release notes, and automated GitHub Pages update feeds." }
    ],
    activeBrowserTabId: 1,
    nextTabId: 3,
    adblockOn: true,
    pipOn: false,
    blockedCount: 14,
    remapGesture: "Single Press"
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
        var saved = localStorage.getItem("rna_site_theme");
        if (saved === "light" || saved === "dark") return saved;
      } catch (e) {}
      return "auto";
    }

    function applyMode(mode) {
      if (mode === "auto") {
        document.documentElement.removeAttribute("data-theme");
        try { localStorage.removeItem("rna_site_theme"); } catch (e) {}
      } else {
        document.documentElement.setAttribute("data-theme", mode);
        try { localStorage.setItem("rna_site_theme", mode); } catch (e) {}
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

  /* ── DEMO 1: 1:1 RNA. TV Home Launcher ── */
  function updateTvClock() {
    var el = byId("tv-home-clock");
    if (!el) return;
    var now = new Date();
    var hh = String(now.getHours()).padStart(2, "0");
    var mm = String(now.getMinutes()).padStart(2, "0");
    el.textContent = hh + ":" + mm;
  }

  function setTvToast(prefix, strongText) {
    var el = byId("tv-home-toast");
    if (!el) return;
    el.innerHTML = "<span>" + escapeHtml(prefix) + "</span> <strong>" + escapeHtml(strongText) + "</strong>";
  }

  function tileHtml(code, label, bg, msg) {
    return (
      '<button class="rna-tv-tile" type="button" data-tv-action="' + escapeHtml(msg) + '">' +
        '<div class="rna-tv-banner" style="background:' + bg + '">' + escapeHtml(code) + "</div>" +
        "<span>" + escapeHtml(label) + "</span>" +
      "</button>"
    );
  }

  function renderTvHome() {
    var container = byId("tv-home-content");
    if (!container) return;

    var html = "";
    if (state.tvTab === "home") {
      html += '<div class="rna-tv-section-lbl">Inputs</div>';
      html += '<div class="rna-tv-grid">';
      html += tileHtml("HDMI 1", "Console", "linear-gradient(135deg,#1d4ed8,#0ea5e9)", "Switched to HDMI 1 · Console");
      html += tileHtml("HDMI 2", "Media Box", "linear-gradient(135deg,#334155,#475569)", "Switched to HDMI 2 · Media Box");
      html += tileHtml("AV", "Legacy Input", "linear-gradient(135deg,#312e81,#4f46e5)", "Switched to AV input");
      html += tileHtml("USB", "Local Media", "linear-gradient(135deg,#065f46,#10b981)", "Opened USB storage in File Explorer");
      html += "</div>";

      html += '<div class="rna-tv-section-lbl">Favorites</div>';
      html += '<div class="rna-tv-grid">';
      html += tileHtml("AI", state.ultra.ultraAi ? "Ultra AI" : "RNA. AI", "linear-gradient(135deg,#1e3a8a,#6366f1)", state.ultra.ultraAi ? "Launched optional Ultra Lite AI" : "Launched full RNA. AI (default)");
      html += tileHtml("FILE", state.ultra.ultraFiles ? "Ultra Files" : "File Explorer", "linear-gradient(135deg,#0f766e,#14b8a6)", state.ultra.ultraFiles ? "Launched optional Ultra Lite File Manager" : "Launched full File Explorer (default)");
      html += tileHtml("WEB", "RNA. Browser", "linear-gradient(135deg,#1d4ed8,#38bdf8)", "Launched 6-tab RNA. Browser");
      html += tileHtml("QR", "Web Remote", "linear-gradient(135deg,#6d28d9,#a855f7)", "QR ready — open local LAN URL on phone");
      html += "</div>";

      if (state.ultra.continueWatching) {
        html += '<div class="rna-tv-section-lbl">Continue Watching</div>';
        html += '<div class="rna-tv-cw-row">';
        html += '<div class="rna-cw-card"><strong>Night Orbit S02 · E04</strong><small>28m left • Resume</small></div>';
        html += '<div class="rna-cw-card"><strong>Open Source TV Docs</strong><small>12m left • Resume</small></div>';
        html += "</div>";
      }
    } else if (state.tvTab === "apps") {
      html += '<div class="rna-tv-section-lbl">All Installed Apps (' + (state.engine === "ultra" ? "Ultra Lite View" : "Standard View") + ")</div>";
      html += '<div class="rna-tv-grid">';
      html += tileHtml("YT", "SmartTube", "linear-gradient(135deg,#b91c1c,#ef4444)", "Opening SmartTube");
      html += tileHtml("KODI", "Media Player", "linear-gradient(135deg,#0369a1,#38bdf8)", "Opening Media Player");
      html += tileHtml("KEY", "Key Remapper", "linear-gradient(135deg,#4338ca,#818cf8)", "Opening Remote Key Remapper");
      html += tileHtml("MORE", "More Apps", "linear-gradient(135deg,#334155,#64748b)", "Loading apps from GitHub Pages apps/apps.txt");
      html += tileHtml("SET", "TV Settings", "linear-gradient(135deg,#1f2937,#4b5563)", "Opening system settings");
      html += tileHtml("UPD", "Updates", "linear-gradient(135deg,#047857,#34d399)", "Checking GitHub Pages update.json");
      html += tileHtml("CAST", "Local Share", "linear-gradient(135deg,#7e22ce,#c084fc)", "Ready to receive phone uploads");
      html += tileHtml("CTRL", "Ultra Controls", "linear-gradient(135deg,#1e293b,#3b82f6)", "Opened Ultra Lite Controls dialog");
      html += "</div>";
    } else {
      html += '<div class="rna-tv-section-lbl">RNA. Browser Quick Launch</div>';
      html += '<div class="rna-tv-grid">';
      html += tileHtml("DOC", "RNA. TV Guide", "linear-gradient(135deg,#1e40af,#3b82f6)", "Opening rnatv.local/guide");
      html += tileHtml("GH", "GitHub Releases", "linear-gradient(135deg,#111827,#374151)", "Opening github.com/frosty-sys/rnatv");
      html += tileHtml("AD", "Shield Active", "linear-gradient(135deg,#065f46,#10b981)", "Adblock shield active · 14 blocked");
      html += tileHtml("PiP", "Floating PiP", "linear-gradient(135deg,#7c2d12,#ea580c)", "Picture-in-Picture overlay ready");
      html += "</div>";
    }

    container.innerHTML = html;
    container.querySelectorAll("[data-tv-action]").forEach(function (el) {
      el.addEventListener("click", function () {
        setTvToast("Launcher •", el.getAttribute("data-tv-action"));
      });
    });
  }

  function initTvHome() {
    if (!byId("tv-home-content") && !byId("tv-home-clock")) return;
    updateTvClock();
    setInterval(updateTvClock, 30000);
    renderTvHome();

    document.querySelectorAll("[data-tv-tab]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.tvTab = btn.getAttribute("data-tv-tab");
        document.querySelectorAll("[data-tv-tab]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        renderTvHome();
        setTvToast("Tab switched •", btn.textContent);
      });
    });

    document.querySelectorAll(".rna-tv-topbar [data-tv-action]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        setTvToast("Action •", btn.getAttribute("data-tv-action"));
      });
    });
  }

  /* ── DEMO 2: 1:1 Ultra Lite Controls ── */
  function initUltraControls() {
    var win = byId("ultra-controls-demo");
    if (!win) return;

    function syncRows() {
      win.setAttribute("data-xml-anim", state.ultra.xmlAnim ? "on" : "off");
      win.querySelectorAll("[data-ultra-key]").forEach(function (row) {
        var key = row.getAttribute("data-ultra-key");
        var on = Boolean(state.ultra[key]);
        row.setAttribute("aria-pressed", on ? "true" : "false");
        var badge = row.querySelector(".ultra-ctrl-badge");
        if (badge) {
          badge.textContent = on ? "ON" : "OFF";
          badge.classList.toggle("on", on);
        }
      });
    }

    win.querySelectorAll("[data-engine]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.engine = btn.getAttribute("data-engine");
        state.ultra.ultraMode = state.engine === "ultra";
        win.querySelectorAll("[data-engine]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        syncRows();
        renderTvHome();
        setTvToast("Engine •", state.engine === "ultra" ? "Ultra Lite (Native Views)" : "Standard Launcher");
      });
    });

    win.querySelectorAll("[data-ultra-key]").forEach(function (row) {
      row.addEventListener("click", function () {
        var key = row.getAttribute("data-ultra-key");
        state.ultra[key] = !state.ultra[key];
        if (key === "ultraMode") {
          state.engine = state.ultra.ultraMode ? "ultra" : "standard";
          win.querySelectorAll("[data-engine]").forEach(function (b) {
            b.classList.toggle("active", b.getAttribute("data-engine") === state.engine);
          });
        }
        syncRows();
        renderTvHome();
        if (key === "continueWatching") {
          setTvToast("Synced •", state.ultra.continueWatching ? "Continue Watching shelf shown above" : "Continue Watching shelf hidden");
        }
      });
    });

    syncRows();
  }

  /* ── DEMO 3: 1:1 RNA. AI TV App ── */
  function buildAiReply(prompt) {
    var q = prompt.toLowerCase();
    var modeTags = Object.keys(state.aiChips).filter(function (k) { return state.aiChips[k]; });
    var prefix = modeTags.length ? "[" + modeTags.join(" · ") + "] " : "";
    if (q.indexOf("ultra") !== -1) {
      return prefix + "Open Quick Controls → Ultra Lite Controls → toggle Ultra Lite Mode ON. Full RNA. AI and File Explorer stay enabled unless you flip their optional toggles.";
    }
    if (q.indexOf("remote") !== -1 || q.indexOf("phone") !== -1 || q.indexOf("qr") !== -1) {
      return prefix + "Open Web Remote from the TV favorites row and scan the QR code with your phone on the same Wi-Fi. No app install required.";
    }
    if (q.indexOf("mic") !== -1 || q.indexOf("remap") !== -1 || q.indexOf("button") !== -1) {
      return prefix + "Go to Remote Key Remapper, pick Single/Double/Long press, and bind MIC to RNA. AI Voice or Universal Search.";
    }
    return prefix + "Got it! On RNA. TV v4.0.5 I can help configure Ultra Lite Mode, key mappings, adblock tabs, or your local LAN remote.";
  }

  function renderAiPane() {
    var box = byId("ai-messages");
    var title = byId("ai-pane-title");
    if (!box) return;

    if (state.aiView === "chat") {
      if (title) title.textContent = "RNA. AI";
      box.innerHTML = state.aiMessages.map(function (m) {
        return '<div class="ai-msg ' + (m.role === "user" ? "user" : "bot") + '">' + escapeHtml(m.text) + "</div>";
      }).join("");
      box.scrollTop = box.scrollHeight;
    } else if (state.aiView === "history") {
      if (title) title.textContent = "Chat History";
      box.innerHTML = state.aiHistory.map(function (h) {
        return '<div class="ai-msg bot">' + escapeHtml(h) + "</div>";
      }).join("");
    } else {
      if (title) title.textContent = "AI Settings";
      box.innerHTML =
        '<div class="ai-msg bot">Default Model: gemini-3.5-flash-lite</div>' +
        '<div class="ai-msg bot">Variant: ' + (state.ultra.ultraAi ? "Ultra Lite AI (Optional)" : "Full Split-Pane RNA. AI (Default)") + "</div>";
    }
  }

  function initAiDemo() {
    var form = byId("ai-composer-form");
    var input = byId("ai-composer-input");
    var newBtn = byId("ai-new-chat-btn");

    function sendPrompt(text) {
      var trimmed = String(text || "").trim();
      if (!trimmed) return;
      state.aiView = "chat";
      document.querySelectorAll("[data-ai-view]").forEach(function (b) {
        b.classList.toggle("active", b.getAttribute("data-ai-view") === "chat");
      });
      state.aiMessages.push({ role: "user", text: trimmed });
      if (!state.aiChips.Incognito) {
        state.aiHistory.unshift(trimmed);
        if (state.aiHistory.length > 6) state.aiHistory.pop();
      }
      state.aiMessages.push({ role: "bot", text: buildAiReply(trimmed) });
      renderAiPane();
    }

    if (form && input) {
      form.addEventListener("submit", function (ev) {
        ev.preventDefault();
        sendPrompt(input.value);
        input.value = "";
      });
    }

    if (newBtn) {
      newBtn.addEventListener("click", function () {
        state.aiView = "chat";
        state.aiMessages = [{ role: "bot", text: "Started a fresh chat session on gemini-3.5-flash-lite." }];
        document.querySelectorAll("[data-ai-view]").forEach(function (b) {
          b.classList.toggle("active", b.getAttribute("data-ai-view") === "chat");
        });
        renderAiPane();
      });
    }

    document.querySelectorAll("[data-ai-view]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        state.aiView = btn.getAttribute("data-ai-view");
        document.querySelectorAll("[data-ai-view]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        renderAiPane();
      });
    });

    document.querySelectorAll("[data-ai-chip]").forEach(function (chip) {
      chip.addEventListener("click", function () {
        var name = chip.getAttribute("data-ai-chip");
        state.aiChips[name] = !state.aiChips[name];
        chip.style.borderColor = state.aiChips[name] ? "rgba(186,195,255,0.6)" : "";
        chip.style.color = state.aiChips[name] ? "#BAC3FF" : "";
        chip.style.background = state.aiChips[name] ? "rgba(186,195,255,0.14)" : "";
      });
    });

    document.querySelectorAll("[data-prompt]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        sendPrompt(btn.getAttribute("data-prompt"));
      });
    });

    renderAiPane();
  }

  /* ── DEMO 4: 1:1 Web Companion Remote ── */
  function initRemoteDemo() {
    var status = byId("rem-status");
    function setStatus(msg) {
      if (status) status.textContent = msg;
    }

    document.querySelectorAll("[data-rem-tab]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var target = btn.getAttribute("data-rem-tab");
        document.querySelectorAll("[data-rem-tab]").forEach(function (b) {
          b.classList.toggle("active", b === btn);
        });
        ["dpad", "touchpad", "beam"].forEach(function (p) {
          var el = byId("rem-panel-" + p);
          if (el) el.classList.toggle("active", p === target);
        });
        setStatus("Switched mode → " + btn.textContent);
      });
    });

    document.querySelectorAll("[data-rem-cmd]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        setStatus("Sent: " + btn.getAttribute("data-rem-cmd"));
      });
    });

    var slider = byId("rem-vol-slider");
    var volVal = byId("rem-vol-val");
    if (slider && volVal) {
      slider.addEventListener("input", function () {
        volVal.textContent = slider.value + "%";
        setStatus("Volume set to " + slider.value + "%");
      });
    }

    var pad = byId("real-touchpad");
    var dot = byId("tp-cursor-dot");
    if (pad && dot) {
      var dragging = false;
      function moveDot(clientX, clientY) {
        var rect = pad.getBoundingClientRect();
        var x = Math.max(8, Math.min(rect.width - 8, clientX - rect.left));
        var y = Math.max(8, Math.min(rect.height - 8, clientY - rect.top));
        dot.style.left = x + "px";
        dot.style.top = y + "px";
        setStatus("Air-Mouse: " + Math.round((x / rect.width) * 100) + "%, " + Math.round((y / rect.height) * 100) + "%");
      }
      pad.addEventListener("pointerdown", function (ev) {
        dragging = true;
        pad.setPointerCapture(ev.pointerId);
        moveDot(ev.clientX, ev.clientY);
      });
      pad.addEventListener("pointermove", function (ev) {
        if (dragging) moveDot(ev.clientX, ev.clientY);
      });
      pad.addEventListener("pointerup", function () { dragging = false; });
      pad.addEventListener("pointercancel", function () { dragging = false; });
    }

    var beamBtn = byId("beam-send-btn");
    var beamClear = byId("beam-clear-btn");
    var beamInput = byId("beam-textarea");
    if (beamBtn && beamInput) {
      beamBtn.addEventListener("click", function () {
        var txt = beamInput.value.trim();
        setStatus(txt ? "Clip Beam sent: " + txt.slice(0, 32) : "Enter text to beam to TV");
      });
    }
    if (beamClear && beamInput) {
      beamClear.addEventListener("click", function () {
        beamInput.value = "";
        setStatus("Clip Beam cleared");
      });
    }
  }

  /* ── DEMO 5: 1:1 6-Tab RNA. Browser ── */
  function renderBrowser() {
    var strip = byId("br-tabs-strip");
    var urlBox = byId("br-url-box");
    var titleEl = byId("br-page-title");
    var descEl = byId("br-page-desc");
    var shieldBtn = byId("br-shield-btn");
    var adBanner = byId("br-ad-banner");
    var pipBox = byId("br-pip-box");
    var pipBtn = byId("br-pip-btn");
    if (!strip) return;

    var active = state.browserTabs.find(function (t) { return t.id === state.activeBrowserTabId; }) || state.browserTabs[0];
    if (!active) return;

    strip.innerHTML =
      state.browserTabs.map(function (tab) {
        var cls = tab.id === active.id ? "br-tab active" : "br-tab";
        var closeBtn = state.browserTabs.length > 1
          ? '<span class="br-tab-close" data-close-tab="' + tab.id + '" title="Close tab">×</span>'
          : "";
        return '<button class="' + cls + '" type="button" data-select-tab="' + tab.id + '"><span>' + escapeHtml(tab.title) + "</span>" + closeBtn + "</button>";
      }).join("") +
      (state.browserTabs.length < 6 ? '<button class="br-new-tab" type="button" id="br-new-tab-btn" aria-label="New tab">+</button>' : "");

    if (urlBox) urlBox.textContent = active.url;
    if (titleEl) titleEl.textContent = active.title;
    if (descEl) descEl.textContent = active.desc;

    if (shieldBtn) {
      shieldBtn.classList.toggle("off", !state.adblockOn);
      shieldBtn.textContent = state.adblockOn ? "Shield ON · " + state.blockedCount : "Shield OFF";
    }
    if (adBanner) adBanner.style.display = state.adblockOn ? "none" : "flex";
    if (pipBox) pipBox.classList.toggle("hidden", !state.pipOn);
    if (pipBtn) pipBtn.classList.toggle("off", !state.pipOn);

    strip.querySelectorAll("[data-select-tab]").forEach(function (el) {
      el.addEventListener("click", function (ev) {
        var closeTarget = ev.target && ev.target.getAttribute && ev.target.getAttribute("data-close-tab");
        if (closeTarget) return;
        state.activeBrowserTabId = Number(el.getAttribute("data-select-tab"));
        renderBrowser();
      });
    });

    strip.querySelectorAll("[data-close-tab]").forEach(function (el) {
      el.addEventListener("click", function (ev) {
        ev.stopPropagation();
        var id = Number(el.getAttribute("data-close-tab"));
        if (state.browserTabs.length <= 1) return;
        state.browserTabs = state.browserTabs.filter(function (t) { return t.id !== id; });
        if (state.activeBrowserTabId === id) {
          state.activeBrowserTabId = state.browserTabs[0].id;
        }
        renderBrowser();
      });
    });

    var newTabBtn = byId("br-new-tab-btn");
    if (newTabBtn) {
      newTabBtn.addEventListener("click", function () {
        if (state.browserTabs.length >= 6) return;
        var id = state.nextTabId++;
        state.browserTabs.push({
          id: id,
          title: "Tab " + id,
          url: "https://rnatv.local/tab-" + id,
          desc: "New D-Pad-ready tab (" + (state.browserTabs.length + 1) + "/6 max open tabs)."
        });
        state.activeBrowserTabId = id;
        renderBrowser();
      });
    }
  }

  function initBrowserDemo() {
    var shieldBtn = byId("br-shield-btn");
    var pipBtn = byId("br-pip-btn");

    if (shieldBtn) {
      shieldBtn.addEventListener("click", function () {
        state.adblockOn = !state.adblockOn;
        if (state.adblockOn) state.blockedCount += 1;
        renderBrowser();
      });
    }
    if (pipBtn) {
      pipBtn.addEventListener("click", function () {
        state.pipOn = !state.pipOn;
        renderBrowser();
      });
    }
    renderBrowser();
  }

  /* ── DEMO 6: Remote Key Remapper ── */
  function initRemapDemo() {
    var status = byId("remap-status");
    var pill = byId("remap-gesture-pill");
    var chipsWrap = byId("remap-gesture-chips");

    if (chipsWrap) {
      chipsWrap.querySelectorAll("[data-gesture]").forEach(function (chip) {
        chip.addEventListener("click", function () {
          state.remapGesture = chip.getAttribute("data-gesture");
          if (pill) pill.textContent = state.remapGesture;
          chipsWrap.querySelectorAll("[data-gesture]").forEach(function (c) {
            var active = c === chip;
            c.style.borderColor = active ? "rgba(186,195,255,0.5)" : "";
            c.style.color = active ? "#BAC3FF" : "";
          });
          if (status) {
            status.innerHTML = "<span>Gesture •</span> <strong>Editing " + escapeHtml(state.remapGesture) + " bindings</strong>";
          }
        });
      });
    }

    document.querySelectorAll("[data-remap-key]").forEach(function (sel) {
      sel.addEventListener("change", function () {
        var keyName = sel.getAttribute("data-remap-key");
        if (status) {
          status.innerHTML = "<span>Bound •</span> <strong>" + escapeHtml(keyName) + " (" + escapeHtml(state.remapGesture) + ") → " + escapeHtml(sel.value) + "</strong>";
        }
      });
    });
  }

  /* ── Screenshots Carousel ── */
  function initCarousel() {
    var track = byId("carousel-track");
    var prev = byId("carousel-prev");
    var next = byId("carousel-next");
    if (!track) return;

    function scrollByCard(dir) {
      var firstCard = track.querySelector(".shot-card");
      var amount = firstCard ? firstCard.getBoundingClientRect().width + 14 : 320;
      track.scrollBy({ left: dir * amount, behavior: "smooth" });
    }

    if (prev) prev.addEventListener("click", function () { scrollByCard(-1); });
    if (next) next.addEventListener("click", function () { scrollByCard(1); });
  }

  /* ── Floating Bottom CTA Pill ── */
  function initFloatingCta() {
    var bar = byId("floating-cta");
    if (!bar) return;

    function update() {
      var show = window.scrollY > 420;
      bar.classList.toggle("visible", show);
      bar.setAttribute("aria-hidden", show ? "false" : "true");
    }

    window.addEventListener("scroll", update, { passive: true });
    update();
  }

  /* ── Safe Markdown Renderer (strips duplicate Full Changelog lines) ── */
  function renderMarkdownSafe(md) {
    if (!md) return "";
    var rawLines = String(md)
      .replace(/<!--[\s\S]*?-->/g, "")
      .replace(/\r\n/g, "\n")
      .split("\n");

    var seenChangelog = false;
    var lines = [];
    for (var i = 0; i < rawLines.length; i++) {
      var line = rawLines[i];
      if (/^\s*(?:\*\*Full Changelog\*\*:|Full Changelog:)/i.test(line)) {
        if (seenChangelog) continue;
        seenChangelog = true;
      }
      lines.push(line);
    }

    function isSafeHttpLink(rawUrl) {
      var t = String(rawUrl || "").trim();
      if (!/^https?:\/\/[^\s"'<>]+$/i.test(t)) return false;
      try {
        var u = new URL(t);
        return (u.protocol === "http:" || u.protocol === "https:") && Boolean(u.hostname);
      } catch (_) {
        return false;
      }
    }

    function trimUrlTail(url) {
      return String(url || "").replace(/[.,;:!?)\]]+$/, "");
    }

    function inlineFmt(text) {
      var stripped = String(text || "").replace(/<!--[\s\S]*?-->/g, "");
      var tokens = [];
      function stash(html) {
        var id = "\u0000T" + tokens.length + "\u0000";
        tokens.push(html);
        return id;
      }

      var s = stripped.replace(/`([^`]+)`/g, function (_, code) {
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

    function splitTableRow(rawRow) {
      var s = rawRow.trim();
      if (s.charAt(0) === "|") s = s.slice(1);
      if (s.charAt(s.length - 1) === "|" && s.slice(-2) !== "\\|") s = s.slice(0, -1);
      var cells = [];
      var cur = "";
      for (var c = 0; c < s.length; c++) {
        if (s[c] === "\\" && c + 1 < s.length && s[c + 1] === "|") {
          cur += "|";
          c++;
        } else if (s[c] === "|") {
          cells.push(cur.trim());
          cur = "";
        } else {
          cur += s[c];
        }
      }
      cells.push(cur.trim());
      return cells;
    }

    function parseTableAlignments(rawSep) {
      var t = rawSep.trim();
      if (t.indexOf("|") === -1 && t.indexOf("-") === -1) return null;
      var parts = splitTableRow(t);
      if (!parts.length) return null;
      var aligns = [];
      for (var a = 0; a < parts.length; a++) {
        var cell = parts[a].trim();
        if (!/^:?-{2,}:?$/.test(cell)) return null;
        if (cell.charAt(0) === ":" && cell.charAt(cell.length - 1) === ":") aligns.push("center");
        else if (cell.charAt(cell.length - 1) === ":") aligns.push("right");
        else aligns.push("left");
      }
      return aligns;
    }

    var html = [];
    var inList = false;
    var idx = 0;
    while (idx < lines.length) {
      var trimmed = lines[idx].trim();
      if (!trimmed) {
        if (inList) { html.push("</ul>"); inList = false; }
        idx++;
        continue;
      }
      if (trimmed.indexOf("|") !== -1 && idx + 1 < lines.length) {
        var aligns = parseTableAlignments(lines[idx + 1]);
        if (aligns) {
          if (inList) { html.push("</ul>"); inList = false; }
          var headers = splitTableRow(trimmed);
          var colCount = Math.max(headers.length, aligns.length);
          var tHtml = ['<div class="md-table-wrap"><table class="md-table"><thead><tr>'];
          for (var hc = 0; hc < colCount; hc++) {
            var ha = aligns[hc] || "left";
            tHtml.push('<th style="text-align:' + ha + '">' + inlineFmt(headers[hc] || "") + "</th>");
          }
          tHtml.push("</tr></thead><tbody>");
          idx += 2;
          while (idx < lines.length) {
            var rTrim = lines[idx].trim();
            if (!rTrim || rTrim.indexOf("|") === -1 || /^#{1,4}\s+/.test(rTrim)) break;
            var rowCells = splitTableRow(rTrim);
            tHtml.push("<tr>");
            for (var rc = 0; rc < colCount; rc++) {
              var ra = aligns[rc] || "left";
              tHtml.push('<td style="text-align:' + ra + '">' + inlineFmt(rowCells[rc] || "") + "</td>");
            }
            tHtml.push("</tr>");
            idx++;
          }
          tHtml.push("</tbody></table></div>");
          html.push(tHtml.join(""));
          continue;
        }
      }
      if (/^---+$/.test(trimmed)) {
        if (inList) { html.push("</ul>"); inList = false; }
        html.push("<hr />");
        idx++;
        continue;
      }
      var hMatch = trimmed.match(/^(#{1,4})\s+(.*)$/);
      if (hMatch) {
        if (inList) { html.push("</ul>"); inList = false; }
        var level = Math.min(4, Math.max(2, hMatch[1].length));
        html.push("<h" + level + ">" + inlineFmt(hMatch[2]) + "</h" + level + ">");
        idx++;
        continue;
      }
      if (/^>\s*/.test(trimmed)) {
        if (inList) { html.push("</ul>"); inList = false; }
        html.push("<blockquote>" + inlineFmt(trimmed.replace(/^>\s*/, "")) + "</blockquote>");
        idx++;
        continue;
      }
      var liMatch = trimmed.match(/^[-*]\s+(.*)$/);
      if (liMatch) {
        if (!inList) { html.push("<ul>"); inList = true; }
        html.push("<li>" + inlineFmt(liMatch[1]) + "</li>");
        idx++;
        continue;
      }
      if (inList) { html.push("</ul>"); inList = false; }
      html.push("<p>" + inlineFmt(trimmed) + "</p>");
      idx++;
    }
    if (inList) html.push("</ul>");
    return html.join("\n");
  }

  /* ── Live Release Sync (./update.json -> GitHub Releases API fallback) ── */
  var PLUGIN_VERSION_URL = "./update/plugin.txt";

  function normalizeTag(raw) {
    var t = String(raw || "v4.1.8").trim();
    if (!t) return "v4.1.8";
    return t.charAt(0) === "v" || t.charAt(0) === "V" ? "v" + t.slice(1) : "v" + t;
  }

  function isPluginApk(s) {
    return /plugin/i.test(String(s || ""));
  }

  function buildDirectApkUrl(tag) {
    var t = normalizeTag(tag);
    return "https://github.com/" + REPO + "/releases/download/" + t + "/RNA-" + t + "-github.apk";
  }

  function buildDirectPluginUrl(tag, pluginVer) {
    var t = normalizeTag(tag);
    var pv = String(pluginVer || "0.02").trim().replace(/^v/i, "") || "0.02";
    return "https://github.com/" + REPO + "/releases/download/" + t + "/RNA-Plugin-v" + pv + "-github.apk";
  }

  function applyPluginUrl(url, pluginVer) {
    var safe = safeUrl(url);
    if (safe !== "#") {
      ["hero-plugin-btn", "release-plugin-btn", "callout-plugin-btn", "footer-plugin-link"].forEach(function (id) {
        var el = byId(id);
        if (el) el.href = safe;
      });
    }
    var pv = String(pluginVer || "").trim().replace(/^v/i, "");
    if (pv) {
      var chip = byId("plugin-version-chip");
      if (chip) chip.textContent = "v" + pv;
      ["hero-plugin-btn", "release-plugin-btn"].forEach(function (id) {
        var el = byId(id);
        if (el) el.title = "Download RNA Plugin APK (v" + pv + ")";
      });
    }
  }

  function pickPluginApk(assets) {
    if (!Array.isArray(assets) || !assets.length) return "";
    var match = assets.find(function (a) {
      if (!a) return false;
      var name = String(a.name || "");
      return /\.apk$/i.test(name) && isPluginApk(name);
    });
    return (match && match.browser_download_url) || "";
  }

  function extractPluginVerFromUrl(url) {
    var m = String(url || "").match(/RNA-Plugin-v([0-9][0-9A-Za-z.\-]*?)(?:-github)?\.apk/i);
    return m ? m[1] : "";
  }

  function applyReleaseData(data) {
    var tag = normalizeTag(data.tag || data.versionName || "v4.1.8");
    var title = data.title || ("RNA. TV " + tag);
    var candidateDl = data.apkUrl || data.downloadUrl || "";
    var isValidMainApk = /\.apk(?:\?|$)/i.test(candidateDl) && !isPluginApk(candidateDl);
    var dl = safeUrl(isValidMainApk ? candidateDl : buildDirectApkUrl(tag));
    var page = safeUrl(data.releaseUrl || ("https://github.com/" + REPO + "/releases/tag/" + tag));
    var notes = data.notes || data.body || "";

    var heroPill = byId("hero-version-pill");
    var relTag = byId("release-tag-pill");
    var relTitle = byId("release-title");
    var relMeta = byId("release-meta");
    var relBody = byId("release-body");
    var floatText = byId("floating-version-text");
    var footerLabel = byId("footer-version-label");

    if (heroPill) heroPill.textContent = "RNA. TV " + tag + " • Open Source";
    if (relTag) relTag.textContent = tag;
    if (relTitle) relTitle.textContent = title;
    if (floatText) floatText.textContent = "RNA. TV " + tag;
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
    if (data.pluginUrl) {
      applyPluginUrl(data.pluginUrl, data.pluginVersion || extractPluginVerFromUrl(data.pluginUrl));
    }
    var pageBtn = byId("release-page-btn");
    if (pageBtn && page !== "#") pageBtn.href = page;

    if (relBody && notes) {
      relBody.innerHTML = renderMarkdownSafe(notes);
    }
  }

  function pickPreferredApk(assets) {
    if (!Array.isArray(assets) || !assets.length) return "";
    var apks = assets.filter(function (a) {
      if (!a) return false;
      var name = String(a.name || "");
      var url = String(a.browser_download_url || "");
      return /\.apk$/i.test(name) && !isPluginApk(name) && !isPluginApk(url);
    });
    var rnaGithubApk = apks.find(function (a) { return /rna-v.*github/i.test(a.name || ""); });
    var githubApk = apks.find(function (a) { return /github/i.test(a.name || ""); });
    return (rnaGithubApk || githubApk || apks[0] || {}).browser_download_url || "";
  }

  function syncPluginFromMeta(tag) {
    fetch(PLUGIN_VERSION_URL, { cache: "no-store" })
      .then(function (r) {
        if (!r.ok) throw new Error("plugin meta unavailable");
        return r.text();
      })
      .then(function (txt) {
        var ver = String(txt || "").trim().replace(/^v/i, "");
        if (/^[0-9][0-9A-Za-z.\-]*$/.test(ver)) {
          applyPluginUrl(buildDirectPluginUrl(tag, ver), ver);
        }
      })
      .catch(function () {});
  }

  function loadLatestRelease() {
    fetch(FEED_URL, { cache: "no-store" })
      .then(function (r) {
        if (!r.ok) throw new Error("feed unavailable");
        return r.json();
      })
      .then(function (feed) {
        var feedTag = normalizeTag(feed.tag_name || feed.version || feed.versionName || feed.tag || "v4.1.8");
        var feedApk = feed.apk_url || feed.downloadUrl || feed.apkUrl || "";
        var safeFeedApk = (feedApk && !isPluginApk(feedApk) && !isPluginApk(feed.apk_name)) ? feedApk : buildDirectApkUrl(feedTag);
        var feedPluginUrl = feed.plugin_url || feed.pluginUrl || "";
        applyReleaseData({
          tag: feedTag,
          title: feed.name || feed.title || ("RNA. TV " + feedTag),
          notes: feed.body || feed.description || feed.releaseNotes || "",
          apkUrl: safeFeedApk,
          pluginUrl: feedPluginUrl && isPluginApk(feedPluginUrl) ? feedPluginUrl : "",
          pluginVersion: feed.plugin_version || feed.pluginVersion || "",
          releaseUrl: feed.html_url || feed.releaseUrl || ("https://github.com/" + REPO + "/releases/tag/" + feedTag),
          publishedAt: feed.published_at || feed.publishedAt || feed.updatedAt || "",
          sourceLabel: "Synced via GitHub Pages update.json"
        });
        if (!feedPluginUrl) syncPluginFromMeta(feedTag);
      })
      .catch(function () {
        fetch(API_LATEST, { headers: { Accept: "application/vnd.github+json" } })
          .then(function (r) {
            if (!r.ok) throw new Error("api unavailable");
            return r.json();
          })
          .then(function (rel) {
            var relTag = normalizeTag(rel.tag_name || "v4.1.8");
            var pluginUrl = pickPluginApk(rel.assets);
            applyReleaseData({
              tag: relTag,
              title: rel.name || ("RNA. TV " + relTag),
              notes: rel.body || "",
              apkUrl: pickPreferredApk(rel.assets) || buildDirectApkUrl(relTag),
              pluginUrl: pluginUrl,
              releaseUrl: rel.html_url || ("https://github.com/" + REPO + "/releases/tag/" + relTag),
              publishedAt: rel.published_at || "",
              sourceLabel: "Synced via GitHub Releases API"
            });
            if (!pluginUrl) syncPluginFromMeta(relTag);
          })
          .catch(function () {
            var relMeta = byId("release-meta");
            if (relMeta) relMeta.textContent = "Showing bundled v4.1.8 notes • Offline fallback active";
            syncPluginFromMeta("v4.1.7");
          });
      });
  }

  /* ── Boot ── */
  document.addEventListener("DOMContentLoaded", function () {
    initTheme();
    initDrawer();
    initTvHome();
    initUltraControls();
    initAiDemo();
    initRemoteDemo();
    initBrowserDemo();
    initRemapDemo();
    initCarousel();
    initFloatingCta();
    loadLatestRelease();
  });
})();
