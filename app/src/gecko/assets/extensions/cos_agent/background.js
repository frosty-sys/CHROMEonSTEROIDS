/* Built-in Chrome on Steroids GeckoView bridge (background script) */
(function () {
  const PORT_NAME = "cosAgent";
  let port = null;
  let lastActiveTabId = null;

  // Live feature config pushed from Android ChromePrefs
  let featureConfig = {
    adBlock: true,
    youtubeAdBlock: true,
    sponsorBlock: true,
    darkMode: false
  };

  // Fallback dynamic content scripts registered by Chrome MV2/MV3 extensions
  const dynamicScripts = [];

  // Passive media URL sniffer per tab (powers Video Downloader in GeckoView)
  const sniffedVideosByTab = new Map();
  const MEDIA_RE = /\.(m3u8|mpd|mp4|webm|mov)(\?|$)/i;

  if (browser.webRequest && browser.webRequest.onHeadersReceived) {
    try {
      browser.webRequest.onHeadersReceived.addListener(
        function (details) {
          if (!details || details.tabId < 0 || !details.url) return;
          const url = details.url;
          let isMedia = MEDIA_RE.test(url);
          if (!isMedia && details.responseHeaders) {
            for (const h of details.responseHeaders) {
              if (h.name && h.name.toLowerCase() === "content-type") {
                const v = (h.value || "").toLowerCase();
                if (v.startsWith("video/") || v.includes("mpegurl") || v.includes("dash+xml")) {
                  isMedia = true;
                  break;
                }
              }
            }
          }
          if (isMedia) {
            let list = sniffedVideosByTab.get(details.tabId);
            if (!list) {
              list = [];
              sniffedVideosByTab.set(details.tabId, list);
            }
            if (!list.some((x) => x.url === url)) {
              list.unshift({ url: url, type: details.type || "media", ts: Date.now() });
              if (list.length > 20) list.pop();
            }
          }
        },
        { urls: ["<all_urls>"] },
        ["responseHeaders"]
      );
    } catch (e) {}
  }

  function ensurePort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative(PORT_NAME);
      port.onMessage.addListener(handleHostMessage);
      port.onDisconnect.addListener(function () {
        port = null;
        setTimeout(ensurePort, 400);
      });
    } catch (e) {
      port = null;
    }
    return port;
  }

  function postToHost(payload) {
    const p = ensurePort();
    if (!p) return;
    try {
      p.postMessage(payload);
    } catch (e) {
      port = null;
    }
  }

  function urlMatchesPattern(url, pattern) {
    if (!pattern || pattern === "<all_urls>") return true;
    try {
      const escaped = pattern
        .replace(/[.+?^${}()|[\]\\]/g, "\\$&")
        .replace(/\*/g, ".*");
      return new RegExp("^" + escaped + "$", "i").test(url);
    } catch (e) {
      return false;
    }
  }

  async function injectFeaturesIntoTab(tabId, url) {
    if (typeof tabId !== "number" || !url || !/^https?:\/\//i.test(url)) return;
    try {
      await browser.tabs.sendMessage(tabId, { cmd: "apply_feature_config", config: featureConfig });
    } catch (e) {
      try {
        await browser.tabs.executeScript(tabId, {
          file: "content_agent.js",
          runAt: "document_start",
          allFrames: false
        });
        await browser.tabs.sendMessage(tabId, { cmd: "apply_feature_config", config: featureConfig }).catch(function () {});
      } catch (_) {}
    }

    // Inject registered fallback dynamic content scripts from Chrome extensions
    for (const spec of dynamicScripts) {
      const matches = Array.isArray(spec.matches) ? spec.matches : ["<all_urls>"];
      if (!matches.some((m) => urlMatchesPattern(url, m))) continue;
      if (Array.isArray(spec.css)) {
        for (const cssCode of spec.css) {
          if (cssCode) {
            browser.tabs.insertCSS(tabId, { code: cssCode, runAt: "document_start" }).catch(function () {});
          }
        }
      }
      if (Array.isArray(spec.js)) {
        for (const jsCode of spec.js) {
          if (jsCode) {
            browser.tabs.executeScript(tabId, { code: jsCode, runAt: spec.runAt || "document_end" }).catch(function () {});
          }
        }
      }
    }
  }

  if (browser.tabs && browser.tabs.onActivated) {
    browser.tabs.onActivated.addListener(function (info) {
      if (info && typeof info.tabId === "number") {
        lastActiveTabId = info.tabId;
      }
    });
  }

  if (browser.tabs && browser.tabs.onUpdated) {
    browser.tabs.onUpdated.addListener(function (tabId, changeInfo, tab) {
      if (changeInfo.status === "loading" && tab && tab.url) {
        sniffedVideosByTab.delete(tabId);
        injectFeaturesIntoTab(tabId, tab.url);
      } else if (changeInfo.status === "complete" && tab && tab.url) {
        injectFeaturesIntoTab(tabId, tab.url);
      }
    });
  }

  if (browser.tabs && browser.tabs.onRemoved) {
    browser.tabs.onRemoved.addListener(function (tabId) {
      sniffedVideosByTab.delete(tabId);
    });
  }

  async function findActiveTab() {
    try {
      const activeTabs = await browser.tabs.query({ active: true, currentWindow: true });
      if (activeTabs && activeTabs.length > 0) return activeTabs[0];
    } catch (e) {}
    try {
      const anyActive = await browser.tabs.query({ active: true });
      if (anyActive && anyActive.length > 0) return anyActive[0];
    } catch (e) {}
    if (lastActiveTabId !== null) {
      try {
        const t = await browser.tabs.get(lastActiveTabId);
        if (t) return t;
      } catch (e) {}
    }
    try {
      const all = await browser.tabs.query({});
      if (all && all.length > 0) return all[all.length - 1];
    } catch (e) {}
    return null;
  }

  async function sendToTabWithInjectFallback(tabId, msg) {
    try {
      return await browser.tabs.sendMessage(tabId, msg);
    } catch (firstErr) {
      try {
        await browser.tabs.executeScript(tabId, {
          file: "content_agent.js",
          runAt: "document_end",
          allFrames: false
        });
        return await browser.tabs.sendMessage(tabId, msg);
      } catch (injectErr) {
        throw firstErr;
      }
    }
  }

  async function handleHostMessage(msg) {
    if (!msg || typeof msg !== "object") return;
    const reqId = msg.reqId || "";
    const cmd = msg.cmd || "";

    if (cmd === "ping") {
      postToHost({ type: "response", reqId: reqId, ok: true, result: "pong" });
      return;
    }

    if (cmd === "update_feature_config") {
      featureConfig = Object.assign({}, featureConfig, msg.config || {});
      try {
        const allTabs = await browser.tabs.query({});
        for (const t of allTabs) {
          if (t && typeof t.id === "number" && t.url) {
            injectFeaturesIntoTab(t.id, t.url);
          }
        }
      } catch (e) {}
      postToHost({ type: "response", reqId: reqId, ok: true, result: "updated" });
      return;
    }

    if (cmd === "register_dynamic_content_script") {
      const spec = msg.spec;
      if (spec && spec.id) {
        const idx = dynamicScripts.findIndex((s) => s.id === spec.id);
        if (idx >= 0) dynamicScripts.splice(idx, 1);
        dynamicScripts.push(spec);
        const tab = await findActiveTab();
        if (tab && typeof tab.id === "number" && tab.url) {
          injectFeaturesIntoTab(tab.id, tab.url);
        }
      }
      postToHost({ type: "response", reqId: reqId, ok: true, result: "registered" });
      return;
    }

    if (cmd === "amo_install_result") {
      try {
        const amoTabs = await browser.tabs.query({ url: "*://addons.mozilla.org/*" });
        for (const t of amoTabs) {
          browser.tabs.sendMessage(t.id, msg).catch(function () {});
        }
      } catch (e) {}
      return;
    }

    const tab = await findActiveTab();
    if (!tab || typeof tab.id !== "number") {
      postToHost({ type: "response", reqId: reqId, ok: false, error: "no_active_tab", result: "" });
      return;
    }

    if (cmd === "scan_videos") {
      const sniffed = sniffedVideosByTab.get(tab.id) || [];
      let domVideos = [];
      try {
        const r = await sendToTabWithInjectFallback(tab.id, msg);
        if (r && Array.isArray(r.videos)) domVideos = r.videos;
      } catch (e) {}
      const merged = [];
      const seen = new Set();
      for (const v of sniffed.concat(domVideos)) {
        if (v && v.url && !seen.has(v.url)) {
          seen.add(v.url);
          merged.push(v);
        }
      }
      postToHost({ type: "response", reqId: reqId, ok: true, result: JSON.stringify(merged), label: String(merged.length) });
      return;
    }

    try {
      const resp = await sendToTabWithInjectFallback(tab.id, msg);
      postToHost({
        type: "response",
        reqId: reqId,
        ok: !(resp && resp.ok === false),
        result: resp && typeof resp.result === "string" ? resp.result : "",
        label: resp && typeof resp.label === "string" ? resp.label : "",
        data: resp || {}
      });
    } catch (e) {
      postToHost({
        type: "response",
        reqId: reqId,
        ok: false,
        error: String(e && e.message ? e.message : e),
        result: ""
      });
    }
  }

  browser.runtime.onMessage.addListener(function (msg, sender) {
    if (!msg || typeof msg !== "object") return;
    if (msg.type === "amo_install") {
      postToHost({
        type: "amo_install",
        url: msg.url || "",
        pageUrl: msg.pageUrl || (sender && sender.url ? sender.url : ""),
        title: msg.title || ""
      });
      return Promise.resolve({ ok: true });
    }
    if (msg.type === "automation_recorded") {
      postToHost({
        type: "automation_recorded",
        selector: msg.selector || "",
        label: msg.label || "",
        isInput: Boolean(msg.isInput)
      });
      return Promise.resolve({ ok: true });
    }
    return undefined;
  });

  ensurePort();
})();
