/* Built-in Chrome on Steroids GeckoView bridge (background script) */
(function () {
  const PORT_NAME = "cosAgent";
  let port = null;
  let lastActiveTabId = null;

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

  if (browser.tabs && browser.tabs.onActivated) {
    browser.tabs.onActivated.addListener(function (info) {
      if (info && typeof info.tabId === "number") {
        lastActiveTabId = info.tabId;
      }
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
      if (all && all.length > 0) {
        return all[all.length - 1];
      }
    } catch (e) {}
    return null;
  }

  async function sendToTabWithInjectFallback(tabId, msg) {
    try {
      return await browser.tabs.sendMessage(tabId, msg);
    } catch (firstErr) {
      // Inject content_agent.js on demand if the tab was opened before the extension initialized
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
    return undefined;
  });

  ensurePort();
})();
