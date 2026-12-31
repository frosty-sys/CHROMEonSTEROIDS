/* Ask Steroids Background Controller
 * Manages quiet/pinned AI site background tabs, sequential request queue,
 * active tab context capture, right-click context menu triggers, Alt+S toggle,
 * custom triggers (/gpt, /gem, /claude, /perp, user .str/.stra macros), and
 * optional BYOK OpenAI-compatible routing. Zero hardcoded API keys.
 */

const DRIVER_TAB_IDS = new Map(); // driverId -> tabId
const pendingStreams = new Map(); // requestId -> { port, driverId, tabId }
let requestQueue = Promise.resolve();
let activeSidebarPort = null;

function createContextMenus() {
  try {
    browser.contextMenus.removeAll(() => {
      browser.contextMenus.create({
        id: "cos-ask-selection",
        title: "Ask Steroids about \"%s\"",
        contexts: ["selection"]
      });
      browser.contextMenus.create({
        id: "cos-summarize-page",
        title: "Summarize this page with Ask Steroids",
        contexts: ["page"]
      });
      browser.contextMenus.create({
        id: "cos-sep-1",
        type: "separator",
        contexts: ["selection", "page"]
      });
      for (const drv of Object.values(globalThis.COS_SITE_DRIVERS || {})) {
        browser.contextMenus.create({
          id: `cos-route-${drv.id}`,
          title: `Send selection to ${drv.name} (${drv.prefix})`,
          contexts: ["selection"]
        });
      }
    });
  } catch (e) {
    console.warn("contextMenus setup:", e);
  }
}

browser.runtime.onInstalled.addListener(createContextMenus);
browser.runtime.onStartup.addListener(createContextMenus);

// Toolbar button opens/toggles the Ask Steroids sidebar immediately
browser.browserAction.onClicked.addListener(async () => {
  try {
    await browser.sidebarAction.toggle();
  } catch {
    try { await browser.sidebarAction.open(); } catch {}
  }
});

// Right-click trigger routing
browser.contextMenus.onClicked.addListener(async (info, tab) => {
  try { await browser.sidebarAction.open(); } catch {}
  let prompt = "";
  let forceDriver = null;
  if (info.menuItemId === "cos-summarize-page") {
    prompt = `Summarize this page cleanly in bullet points: ${tab?.title || ""} (${tab?.url || ""})`;
  } else if (info.menuItemId === "cos-ask-selection") {
    prompt = info.selectionText || "";
  } else if (String(info.menuItemId).startsWith("cos-route-")) {
    forceDriver = String(info.menuItemId).replace("cos-route-", "");
    prompt = info.selectionText || "";
  }
  if (!prompt.trim()) return;
  const payload = { type: "external_prompt", prompt, driverId: forceDriver, autoSubmit: true };
  if (activeSidebarPort) {
    activeSidebarPort.postMessage(payload);
  } else {
    await browser.storage.local.set({ cos_pending_external_prompt: payload });
  }
});

// Persistent port to sidebar UI for real-time streaming chunks
browser.runtime.onConnect.addListener((port) => {
  if (port.name !== "cos-sidebar") return;
  activeSidebarPort = port;
  port.onDisconnect.addListener(() => {
    if (activeSidebarPort === port) activeSidebarPort = null;
  });
  port.onMessage.addListener((msg) => {
    if (msg.type === "run_prompt") {
      enqueuePrompt(msg, port);
    } else if (msg.type === "open_auth_tab") {
      openOrFocusDriverTab(msg.driverId, msg.customUrl);
    } else if (msg.type === "get_tab_context") {
      captureActiveTabContext().then((ctx) => port.postMessage({ type: "tab_context", ctx, reqId: msg.reqId }));
    }
  });
});

// Forward streaming events from content/site-driver.js back to sidebar port
browser.runtime.onMessage.addListener((msg, sender) => {
  if (!msg || !msg.type) return;
  if (msg.type === "driver_chunk" || msg.type === "driver_done" || msg.type === "driver_auth_needed" || msg.type === "driver_error") {
    const entry = pendingStreams.get(msg.requestId);
    if (entry && entry.port) {
      try { entry.port.postMessage(msg); } catch {}
    }
    if (msg.type !== "driver_chunk") {
      pendingStreams.delete(msg.requestId);
    }
  }
  return false;
});

async function captureActiveTabContext() {
  try {
    const tabs = await browser.tabs.query({ active: true, currentWindow: true });
    const tab = tabs[0];
    if (!tab || !tab.id || !/^https?:/i.test(tab.url || "")) {
      return { url: tab?.url || "", title: tab?.title || "", selection: "", text: "" };
    }
    const [res] = await browser.tabs.executeScript(tab.id, {
      code: `(() => ({
        selection: (window.getSelection ? String(window.getSelection()) : '').slice(0, 2500),
        text: ((document.body && document.body.innerText) || '').replace(/\\s+/g, ' ').trim().slice(0, 6000)
      }))();`
    }).catch(() => [{}]);
    return {
      url: tab.url || "",
      title: tab.title || "",
      selection: res?.selection || "",
      text: res?.text || ""
    };
  } catch {
    return { url: "", title: "", selection: "", text: "" };
  }
}

async function getOrCreateBackgroundTab(driverId, targetUrl) {
  const existingId = DRIVER_TAB_IDS.get(driverId);
  if (existingId != null) {
    try {
      const t = await browser.tabs.get(existingId);
      if (t && t.id != null) return t;
    } catch {
      DRIVER_TAB_IDS.delete(driverId);
    }
  }
  // Open quiet pinned tab in background without stealing active focus
  const tab = await browser.tabs.create({
    url: targetUrl,
    active: false,
    pinned: true
  });
  DRIVER_TAB_IDS.set(driverId, tab.id);
  await waitForTabComplete(tab.id, 25000);
  return tab;
}

async function openOrFocusDriverTab(driverId, customUrl) {
  const drv = (globalThis.COS_SITE_DRIVERS || {})[driverId];
  const url = customUrl || (drv ? drv.url : "");
  const existingId = DRIVER_TAB_IDS.get(driverId);
  if (existingId != null) {
    try {
      await browser.tabs.update(existingId, { active: true });
      return;
    } catch {
      DRIVER_TAB_IDS.delete(driverId);
    }
  }
  if (url) {
    const t = await browser.tabs.create({ url, active: true });
    DRIVER_TAB_IDS.set(driverId, t.id);
  }
}

function waitForTabComplete(tabId, timeoutMs) {
  return new Promise((resolve) => {
    let settled = false;
    const finish = () => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      browser.tabs.onUpdated.removeListener(listener);
      setTimeout(resolve, 750);
    };
    const timer = setTimeout(finish, timeoutMs);
    function listener(id, changeInfo) {
      if (id === tabId && changeInfo.status === "complete") finish();
    }
    browser.tabs.onUpdated.addListener(listener);
    browser.tabs.get(tabId).then((t) => {
      if (t.status === "complete") finish();
    }).catch(finish);
  });
}

async function runByokCompletion(settings, fullPrompt, requestId, port) {
  const baseUrl = (settings.byokBaseUrl || "https://api.openai.com/v1").replace(/\/+$/, "");
  const apiKey = (settings.byokApiKey || "").trim();
  const model = (settings.byokModel || "gpt-4o-mini").trim();
  if (!apiKey) throw new Error("No BYOK API key configured in Agent Settings.");

  const resp = await fetch(`${baseUrl}/chat/completions`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "Authorization": `Bearer ${apiKey}`
    },
    body: JSON.stringify({
      model,
      stream: false,
      messages: [{ role: "user", content: fullPrompt }]
    })
  });
  if (!resp.ok) {
    throw new Error(`BYOK endpoint returned HTTP ${resp.status}`);
  }
  const json = await resp.json();
  const text = json?.choices?.[0]?.message?.content || "";
  port.postMessage({ type: "driver_chunk", requestId, text });
  port.postMessage({ type: "driver_done", requestId, text, providerLabel: model });
}

function enqueuePrompt(msg, port) {
  requestQueue = requestQueue.then(() => handlePromptRequest(msg, port)).catch((err) => {
    try {
      port.postMessage({ type: "driver_error", requestId: msg.requestId, error: String(err?.message || err) });
    } catch {}
  });
}

async function handlePromptRequest(msg, port) {
  const { requestId, prompt, driverId, includeContext, settings, customTrigger } = msg;
  let fullPrompt = prompt;

  if (includeContext) {
    const ctx = await captureActiveTabContext();
    const parts = [];
    if (ctx.title || ctx.url) parts.push(`Active tab: ${ctx.title} (${ctx.url})`);
    if (ctx.selection) parts.push(`Selected text:\n${ctx.selection}`);
    else if (ctx.text) parts.push(`Page content excerpt:\n${ctx.text}`);
    if (parts.length > 0) {
      fullPrompt = `${parts.join("\n\n")}\n\nUser request:\n${prompt}`;
    }
  }

  // Optional strictly user-supplied BYOK OpenAI-compatible route
  if (driverId === "byok") {
    await runByokCompletion(settings || {}, fullPrompt, requestId, port);
    return;
  }

  const drivers = globalThis.COS_SITE_DRIVERS || {};
  const driver = customTrigger
    ? {
        id: customTrigger.id || "custom",
        name: customTrigger.name || "Custom Site",
        url: customTrigger.siteUrl,
        inputSelectors: customTrigger.inputSelector ? [customTrigger.inputSelector] : drivers.chatgpt.inputSelectors,
        sendSelectors: customTrigger.sendSelector ? [customTrigger.sendSelector] : drivers.chatgpt.sendSelectors,
        stopSelectors: customTrigger.stopSelector ? [customTrigger.stopSelector] : drivers.chatgpt.stopSelectors,
        responseSelectors: drivers.chatgpt.responseSelectors,
        doneIndicators: drivers.chatgpt.doneIndicators,
        authMarkers: []
      }
    : (drivers[driverId] || drivers.chatgpt);

  const tab = await getOrCreateBackgroundTab(driver.id, driver.url);
  pendingStreams.set(requestId, { port, driverId: driver.id, tabId: tab.id });

  // Ensure content script is ready (inject dynamically for custom trigger domains)
  if (customTrigger) {
    try {
      await browser.tabs.executeScript(tab.id, { file: "drivers/selectors.js" });
      await browser.tabs.executeScript(tab.id, { file: "content/site-driver.js" });
    } catch {}
  }

  try {
    await browser.tabs.sendMessage(tab.id, {
      type: "cos_send_prompt",
      requestId,
      prompt: fullPrompt,
      driver
    });
  } catch {
    // Re-inject once if tab was still booting when message fired
    await browser.tabs.executeScript(tab.id, { file: "drivers/selectors.js" });
    await browser.tabs.executeScript(tab.id, { file: "content/site-driver.js" });
    await browser.tabs.sendMessage(tab.id, {
      type: "cos_send_prompt",
      requestId,
      prompt: fullPrompt,
      driver
    });
  }
}
