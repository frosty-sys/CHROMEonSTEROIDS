/* Built-in Chrome on Steroids DOM Agent for GeckoView tabs */
(function () {
  if (window.__cosGeckoAgentInstalled) return;
  window.__cosGeckoAgentInstalled = true;

  const INTERACTIVE_SELECTOR =
    'a,button,[role="button"],[role="link"],[role="tab"],[role="menuitem"],[role="option"],[role="checkbox"],[role="radio"],[role="switch"],summary,label,input[type="submit"],input[type="button"],input[type="search"],input[type="text"],input[type="image"],textarea,[onclick],[tabindex="0"]';

  let cosFeatureConfig = { adBlock: true, youtubeAdBlock: true, sponsorBlock: true, darkMode: false };
  let ytAdTimer = null;
  let recordingActive = false;
  let recorderClickHandler = null;

  function applyCosmeticAdFilter() {
    const id = "__cos_adblock_css__";
    const old = document.getElementById(id);
    if (!cosFeatureConfig.adBlock) {
      if (old) old.remove();
      return;
    }
    if (!old) {
      const style = document.createElement("style");
      style.id = id;
      style.textContent =
        'ins.adsbygoogle,[id^="google_ads_"],[class*="ad-banner"],[class*="ad-container"],' +
        'ytm-promoted-sparkles-web-renderer,ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,' +
        '.video-ads,.ytp-ad-module,.ytp-ad-overlay-container{display:none!important;visibility:hidden!important;}';
      (document.head || document.documentElement).appendChild(style);
    }
    if (cosFeatureConfig.youtubeAdBlock && /youtube\.com\.?$/i.test(location.hostname) && !ytAdTimer) {
      ytAdTimer = setInterval(function () {
        try {
          const skip = document.querySelector(".ytp-ad-skip-button,.ytp-skip-ad-button,.ytp-ad-skip-button-modern");
          if (skip && skip.click) skip.click();
          const player = document.querySelector(".html5-video-player");
          const vid = document.querySelector("video");
          if (player && player.classList.contains("ad-showing") && vid && isFinite(vid.duration) && vid.duration > 0) {
            vid.muted = true;
            vid.playbackRate = 16;
            vid.currentTime = Math.max(vid.currentTime, vid.duration - 0.1);
          }
        } catch (e) {}
      }, 600);
    }
  }

  function applyForceDark(enabled) {
    const id = "__cos_force_dark__";
    const old = document.getElementById(id);
    if (!enabled) {
      if (old) old.remove();
      return;
    }
    if (!old) {
      const s = document.createElement("style");
      s.id = id;
      s.textContent =
        "html{filter:invert(0.92) hue-rotate(180deg)!important;background:#121212!important;}" +
        "img,video,picture,canvas,svg{filter:invert(1) hue-rotate(180deg)!important;}";
      (document.head || document.documentElement).appendChild(s);
    }
  }

  function applyZoom(percent) {
    const z = Math.max(50, Math.min(250, Number(percent) || 100));
    try {
      document.documentElement.style.zoom = z + "%";
    } catch (e) {}
  }

  function buildUniqueSelector(el) {
    if (!el || !el.tagName) return "";
    if (el.id) return "#" + CSS.escape(el.id);
    const parts = [];
    let cur = el;
    while (cur && cur.nodeType === 1 && parts.length < 5) {
      let part = cur.tagName.toLowerCase();
      if (cur.id) {
        parts.unshift("#" + CSS.escape(cur.id));
        break;
      }
      const aria = cur.getAttribute("aria-label");
      if (aria && aria.length < 40) {
        parts.unshift(part + '[aria-label="' + aria.replace(/"/g, '\\"') + '"]');
        break;
      }
      const parent = cur.parentElement;
      if (parent) {
        const siblings = Array.from(parent.children).filter((c) => c.tagName === cur.tagName);
        if (siblings.length > 1) {
          part += ":nth-of-type(" + (siblings.indexOf(cur) + 1) + ")";
        }
      }
      parts.unshift(part);
      cur = parent;
    }
    return parts.join(" > ");
  }

  function startRecorder() {
    if (recordingActive) return;
    recordingActive = true;
    recorderClickHandler = function (ev) {
      if (!recordingActive) return;
      const el = ev.target && ev.target.closest ? ev.target.closest(INTERACTIVE_SELECTOR) || ev.target : ev.target;
      if (!el) return;
      ev.preventDefault();
      ev.stopPropagation();
      const sel = buildUniqueSelector(el);
      const lbl = labelForElement(el).slice(0, 60);
      const tag = (el.tagName || "").toLowerCase();
      const isInput = tag === "input" || tag === "textarea" || el.isContentEditable;
      try {
        browser.runtime.sendMessage({
          type: "automation_recorded",
          selector: sel,
          label: lbl,
          isInput: isInput
        });
      } catch (e) {}
    };
    document.addEventListener("click", recorderClickHandler, true);
  }

  function stopRecorder() {
    recordingActive = false;
    if (recorderClickHandler) {
      document.removeEventListener("click", recorderClickHandler, true);
      recorderClickHandler = null;
    }
  }

  function scanDomVideos() {
    const out = [];
    const seen = new Set();
    try {
      const vids = document.querySelectorAll("video, video source");
      for (const el of vids) {
        const src = el.currentSrc || el.src || el.getAttribute("src") || "";
        if (src && /^https?:\/\//i.test(src) && !seen.has(src)) {
          seen.add(src);
          out.push({ url: src, type: "video", title: document.title || "" });
        }
      }
    } catch (e) {}
    return out;
  }

  function queryAllDeep(root, selector, out) {
    try {
      const nodes = root.querySelectorAll(selector);
      for (let i = 0; i < nodes.length; i++) out.push(nodes[i]);
      const all = root.querySelectorAll("*");
      for (let i = 0; i < all.length; i++) {
        const sr = all[i].shadowRoot;
        if (sr) queryAllDeep(sr, selector, out);
      }
    } catch (e) {}
    return out;
  }

  function clearOldAgentIds() {
    try {
      const old = queryAllDeep(document, "[data-cos-agent-id]", []);
      for (let i = 0; i < old.length; i++) old[i].removeAttribute("data-cos-agent-id");
    } catch (e) {}
  }

  function labelForElement(el) {
    const tag = (el.tagName || "").toLowerCase();
    let label = (
      el.getAttribute("aria-label") ||
      el.innerText ||
      el.value ||
      el.getAttribute("placeholder") ||
      el.getAttribute("title") ||
      el.getAttribute("alt") ||
      ""
    )
      .replace(/\s+/g, " ")
      .trim();
    if (!label && tag === "input") label = el.getAttribute("name") || el.getAttribute("type") || "input";
    return label;
  }

  function isVisibleElement(el) {
    try {
      const r = el.getBoundingClientRect();
      if (r.width < 6 || r.height < 6) return false;
      const st = window.getComputedStyle(el);
      return !(st.visibility === "hidden" || st.display === "none" || parseFloat(st.opacity) === 0 || st.pointerEvents === "none");
    } catch (e) {
      return false;
    }
  }

  function extractPageText() {
    try {
      const t = (document.body && document.body.innerText) || "";
      return t.replace(/\s+/g, " ").slice(0, 5500);
    } catch (e) {
      return "";
    }
  }

  function extractElements() {
    try {
      clearOldAgentIds();
      const nodes = queryAllDeep(document, INTERACTIVE_SELECTOR, []);
      const out = [];
      let idx = 1;
      for (let i = 0; i < nodes.length && idx <= 70; i++) {
        const el = nodes[i];
        if (!isVisibleElement(el)) continue;
        const tag = el.tagName.toLowerCase();
        const label = labelForElement(el);
        if (!label) continue;
        el.setAttribute("data-cos-agent-id", String(idx));
        const typeHint = tag === "input" || tag === "textarea" ? "[input]" : "[" + tag + "]";
        out.push(idx + ": " + typeHint + ' "' + label.slice(0, 64) + '"');
        idx++;
      }
      return out.join("\n");
    } catch (e) {
      return "";
    }
  }

  function findAgentTarget(targetRaw) {
    const target = String(targetRaw || "").trim();
    if (!target) return null;
    if (/^\d+$/.test(target)) {
      const stamped = queryAllDeep(document, '[data-cos-agent-id="' + target + '"]', []);
      if (stamped.length > 0) return stamped[0];
    }
    try {
      const bySel = document.querySelector(target);
      if (bySel) return bySel;
    } catch (e) {}
    const q = target.toLowerCase();
    const nodes = queryAllDeep(document, INTERACTIVE_SELECTOR, []);
    let best = null;
    for (let i = 0; i < nodes.length; i++) {
      const n = nodes[i];
      if (!isVisibleElement(n)) continue;
      const txt = labelForElement(n).toLowerCase();
      if (!txt) continue;
      if (txt === q) return n;
      if (!best && txt.indexOf(q) >= 0) best = n;
    }
    return best;
  }

  function dispatchRealClick(el) {
    const clickable = (el.closest && el.closest('a,button,[role="button"],[role="link"],[role="tab"],[role="menuitem"]')) || el;
    try { clickable.scrollIntoView({ behavior: "instant", block: "center", inline: "center" }); } catch (e) {}
    const r = clickable.getBoundingClientRect();
    const common = {
      bubbles: true, cancelable: true, composed: true, view: window,
      clientX: Math.max(1, r.left + r.width / 2), clientY: Math.max(1, r.top + r.height / 2), button: 0
    };
    try { clickable.focus({ preventScroll: true }); } catch (e) {}
    try {
      el.dispatchEvent(new MouseEvent("mouseover", common));
      el.dispatchEvent(new MouseEvent("mousedown", common));
      el.dispatchEvent(new MouseEvent("mouseup", common));
    } catch (e) {}
    try { if (typeof clickable.click === "function") clickable.click(); } catch (e) {}
    return clickable;
  }

  function clickElement(targetRaw) {
    try {
      const el = findAgentTarget(targetRaw);
      if (!el) return { ok: false, label: "" };
      const clickedEl = dispatchRealClick(el);
      return { ok: true, label: labelForElement(clickedEl).slice(0, 50) };
    } catch (e) {
      return { ok: false, label: "" };
    }
  }

  function typeText(targetRaw, val, doSubmit) {
    try {
      let el = findAgentTarget(targetRaw);
      if (!el) {
        const inputs = queryAllDeep(document, 'input[type="search"],input[type="text"],input:not([type]),textarea', []);
        el = inputs.find(isVisibleElement) || inputs[0] || null;
      }
      if (!el) return { ok: false, result: "not_found" };
      el.focus();
      const proto = el.tagName.toLowerCase() === "textarea" ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
      const setter = Object.getOwnPropertyDescriptor(proto, "value");
      if (setter && setter.set) setter.set.call(el, String(val || ""));
      else el.value = String(val || "");
      el.dispatchEvent(new Event("input", { bubbles: true, composed: true }));
      el.dispatchEvent(new Event("change", { bubbles: true, composed: true }));
      if (doSubmit && el.form) {
        try { el.form.requestSubmit ? el.form.requestSubmit() : el.form.submit(); } catch (e) {}
      }
      return { ok: true, result: "ok" };
    } catch (e) {
      return { ok: false, result: "err" };
    }
  }

  async function replaySteps(steps) {
    let done = 0;
    for (const s of (Array.isArray(steps) ? steps : [])) {
      if (!s) continue;
      if (s.type === "wait") {
        await new Promise((r) => setTimeout(r, Math.min(8000, Math.max(100, Number(s.delayMs) || 600))));
        done++;
      } else if (s.type === "type" || s.type === "input") {
        if (typeText(s.selector || s.label, s.text || "", false).ok) done++;
      } else {
        if (clickElement(s.selector || s.label).ok) done++;
      }
      await new Promise((r) => setTimeout(r, 350));
    }
    return done;
  }

  browser.runtime.onMessage.addListener(function (msg) {
    if (!msg || typeof msg !== "object") return undefined;
    switch (msg.cmd) {
      case "apply_feature_config":
        cosFeatureConfig = Object.assign({}, cosFeatureConfig, msg.config || {});
        applyCosmeticAdFilter();
        applyForceDark(Boolean(cosFeatureConfig.darkMode));
        return Promise.resolve({ ok: true, result: "applied" });
      case "apply_force_dark":
        cosFeatureConfig.darkMode = Boolean(msg.enabled);
        applyForceDark(cosFeatureConfig.darkMode);
        return Promise.resolve({ ok: true, result: "ok" });
      case "set_zoom":
        applyZoom(msg.percent);
        return Promise.resolve({ ok: true, result: "ok" });
      case "translate_page": {
        const lang = encodeURIComponent(msg.lang || "en");
        const dest = "https://translate.google.com/translate?sl=auto&tl=" + lang + "&u=" + encodeURIComponent(location.href);
        location.assign(dest);
        return Promise.resolve({ ok: true, result: dest });
      }
      case "get_outer_html":
        try {
          const html = document.documentElement ? document.documentElement.outerHTML : "";
          return Promise.resolve({ ok: true, result: html.slice(0, 600000) });
        } catch (e) {
          return Promise.resolve({ ok: false, result: "" });
        }
      case "scan_videos":
        return Promise.resolve({ ok: true, videos: scanDomVideos() });
      case "automation_record_start":
        startRecorder();
        return Promise.resolve({ ok: true, result: "recording" });
      case "automation_record_stop":
        stopRecorder();
        return Promise.resolve({ ok: true, result: "stopped" });
      case "automation_replay":
        return replaySteps(msg.steps || []).then((n) => ({ ok: true, result: String(n) }));
      case "extract_page_text":
        return Promise.resolve({ ok: true, result: extractPageText() });
      case "extract_elements":
        return Promise.resolve({ ok: true, result: extractElements() });
      case "click_element":
        return Promise.resolve(clickElement(msg.target));
      case "type_text":
        return Promise.resolve(typeText(msg.target, msg.text, msg.submit !== false));
      case "scroll_down":
        window.scrollBy({ top: Math.round(window.innerHeight * 0.8), behavior: "smooth" });
        return Promise.resolve({ ok: true, result: "scrolled_down" });
      case "scroll_up":
        window.scrollBy({ top: -Math.round(window.innerHeight * 0.8), behavior: "smooth" });
        return Promise.resolve({ ok: true, result: "scrolled_up" });
      default:
        return undefined;
    }
  });
})();
