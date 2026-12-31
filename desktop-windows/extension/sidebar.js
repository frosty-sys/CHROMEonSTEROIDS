/* Ask Steroids Sidebar Controller (Persistent Stacked Card History + Offline Voice + Web-to-API) */
(function () {
  const HISTORY_KEY = "cos_agent_history_v1";
  const SETTINGS_KEY = "cos_agent_settings_v1";

  const DEFAULT_SETTINGS = {
    voiceEngine: "", // "" => show First-Run Voice Choice Card on first mic/voice tap
    whisperModel: "onnx-community/whisper-tiny.en",
    whisperAutoFallback: false,
    ttsEngine: "windows",
    ttsVoiceName: "",
    ttsRate: 1.0,
    autoSpeak: true,
    autoListenOnOpen: false,
    defaultDriver: "chatgpt",
    includeContext: false,
    groqApiKey: "", // STRICTLY optional user BYOK — empty by default
    byokBaseUrl: "https://api.openai.com/v1",
    byokModel: "gpt-4o-mini",
    byokApiKey: "", // STRICTLY optional user BYOK — empty by default
    customTriggers: []
  };

  let settings = { ...DEFAULT_SETTINGS };
  let history = [];
  let pendingRequests = new Map(); // requestId -> { aiCardEl, bodyEl, metaLabelEl, rawText }
  let port = null;
  let speakingCardId = null;

  const $ = (id) => document.getElementById(id);

  // Build 10 animated waveform bars matching Comet pill aesthetic
  const waveDots = $("waveDots");
  const dotEls = [];
  for (let i = 0; i < 10; i++) {
    const s = document.createElement("span");
    waveDots.appendChild(s);
    dotEls.push(s);
  }

  function animateWave(level) {
    dotEls.forEach((d, idx) => {
      const wave = 0.45 + 0.55 * Math.sin(Date.now() / 110 + idx * 0.9);
      const px = Math.max(4, Math.min(20, Math.round(5 + level * 15 * wave)));
      d.style.height = `${px}px`;
    });
  }

  const voice = new CosVoiceEngine({
    getSettings: () => settings,
    onListeningState: (on) => {
      $("btnMic").classList.toggle("listening", on);
      $("wavePill").classList.toggle("hidden", !on && !voice.isSpeaking);
      $("wavePill").classList.remove("speaking");
      $("waveStatus").textContent = on ? "Listening…" : "Ready";
      $("statusLabel").textContent = on ? "Listening…" : "Ready";
    },
    onSpeakingState: (on) => {
      $("wavePill").classList.toggle("hidden", !on && !voice.isListening);
      $("wavePill").classList.toggle("speaking", on);
      $("waveStatus").textContent = on ? "Speaking…" : "Listening…";
      $("statusLabel").textContent = on ? "Speaking…" : "Ready";
      if (!on) speakingCardId = null;
    },
    onAudioLevel: (lvl) => animateWave(lvl),
    onInterimTranscript: (txt) => {
      $("waveStatus").textContent = txt;
    },
    onTranscript: (text) => {
      $("promptInput").value = text;
      submitPrompt(text);
    },
    onDownloadProgress: (kind, pct, statusText) => {
      $("voiceChoiceCard").classList.remove("hidden");
      $("voiceDownloadWrap").classList.remove("hidden");
      $("voiceDownloadText").textContent = `[${kind.toUpperCase()}] ${statusText}`;
      $("voiceDownloadBar").style.width = `${Math.max(4, Math.min(100, pct))}%`;
      if (pct >= 100 && kind === "tts") {
        setTimeout(() => $("voiceChoiceCard").classList.add("hidden"), 900);
      }
    },
    onRequestWhisperUpgrade: () => {
      showVoiceChoiceCard();
    },
    onVoiceError: (err) => {
      $("statusLabel").textContent = err.slice(0, 48);
    }
  });

  function connectBackgroundPort() {
    port = browser.runtime.connect({ name: "cos-sidebar" });
    port.onDisconnect.addListener(() => {
      setTimeout(connectBackgroundPort, 500);
    });
    port.onMessage.addListener((msg) => {
      if (!msg || !msg.type) return;
      if (msg.type === "external_prompt") {
        submitPrompt(msg.prompt, msg.driverId || null);
      } else if (msg.type === "driver_chunk") {
        updateAiCard(msg.requestId, msg.text, msg.providerLabel, false);
      } else if (msg.type === "driver_done") {
        updateAiCard(msg.requestId, msg.text, msg.providerLabel, true);
      } else if (msg.type === "driver_auth_needed") {
        renderAuthRecoveryCard(msg);
      } else if (msg.type === "driver_error") {
        updateAiCard(msg.requestId, `Error: ${msg.error}`, "Error", true);
      }
    });
  }

  /* ── Safe Markdown-lite Renderer (no raw HTML injection!) ── */
  function escapeHtml(s) {
    return String(s || "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function renderMarkdownSafe(raw) {
    const blocks = String(raw || "").split(/```/);
    const htmlParts = [];
    for (let i = 0; i < blocks.length; i++) {
      if (i % 2 === 1) {
        const lines = blocks[i].split("\n");
        const first = lines[0]?.trim() || "";
        const code = first && /^[a-z0-9_+-]+$/i.test(first) ? lines.slice(1).join("\n") : blocks[i];
        htmlParts.push(`<pre><code>${escapeHtml(code.trim())}</code></pre>`);
      } else {
        let seg = escapeHtml(blocks[i]);
        seg = seg.replace(/`([^`]+)`/g, "<code>$1</code>");
        seg = seg.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
        seg = seg.replace(/\*([^*]+)\*/g, "<em>$1</em>");
        const paras = seg.split(/\n{2,}/).map((p) => `<p>${p.replace(/\n/g, "<br/>")}</p>`);
        htmlParts.push(paras.join(""));
      }
    }
    return htmlParts.join("");
  }

  function formatTime(ts) {
    try {
      return new Date(ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
    } catch {
      return "";
    }
  }

  function renderCard(entry) {
    $("emptyState").classList.add("hidden");
    const card = document.createElement("article");
    card.className = `cos-card ${entry.role === "user" ? "cos-card-user" : "cos-card-ai"}`;
    card.dataset.id = entry.id;

    const meta = document.createElement("div");
    meta.className = "cos-card-meta";
    const metaLabel = document.createElement("span");
    metaLabel.textContent = entry.role === "user" ? "You" : (entry.provider || "Ask Steroids");
    const metaTime = document.createElement("span");
    metaTime.textContent = formatTime(entry.ts);
    meta.append(metaLabel, metaTime);

    const body = document.createElement("div");
    body.className = "cos-card-body";
    body.innerHTML = entry.role === "user" ? `<p>${escapeHtml(entry.text).replace(/\n/g, "<br/>")}</p>` : renderMarkdownSafe(entry.text);

    card.append(meta, body);

    if (entry.role === "assistant") {
      const actions = document.createElement("div");
      actions.className = "cos-card-actions";

      const btnSpeak = document.createElement("button");
      btnSpeak.className = "cos-card-btn";
      btnSpeak.textContent = "Speak";
      btnSpeak.onclick = () => {
        if (speakingCardId === entry.id && voice.isSpeaking) {
          voice.stopSpeaking();
          btnSpeak.textContent = "Speak";
        } else {
          speakingCardId = entry.id;
          btnSpeak.textContent = "Stop";
          voice.speakFullText(entry.text);
        }
      };

      const btnCopy = document.createElement("button");
      btnCopy.className = "cos-card-btn";
      btnCopy.textContent = "Copy";
      btnCopy.onclick = async () => {
        await navigator.clipboard.writeText(entry.text).catch(() => {});
        btnCopy.textContent = "Copied";
        setTimeout(() => (btnCopy.textContent = "Copy"), 1200);
      };

      const btnRerun = document.createElement("button");
      btnRerun.className = "cos-card-btn";
      btnRerun.textContent = "Re-run";
      btnRerun.onclick = () => {
        if (entry.promptRef) submitPrompt(entry.promptRef, entry.driverId || null);
      };

      actions.append(btnSpeak, btnCopy, btnRerun);
      card.appendChild(actions);
    }

    $("messageList").appendChild(card);
    scrollToBottom();
    return { card, body, metaLabel };
  }

  function scrollToBottom() {
    const el = $("chatScroll");
    el.scrollTop = el.scrollHeight;
  }

  function persistHistory() {
    browser.storage.local.set({ [HISTORY_KEY]: history.slice(-120) }).catch(() => {});
  }

  function resolvePrefixDriver(rawText, explicitDriver) {
    const text = rawText.trim();
    if (explicitDriver) return { driverId: explicitDriver, prompt: text, customTrigger: null };

    // Built-in prefixes (/gpt, /gem, /claude, /perp)
    for (const drv of Object.values(globalThis.COS_SITE_DRIVERS || {})) {
      if (text.toLowerCase().startsWith(drv.prefix + " ")) {
        return { driverId: drv.id, prompt: text.slice(drv.prefix.length).trim(), customTrigger: null };
      }
    }
    // User-defined custom triggers
    for (const trg of settings.customTriggers || []) {
      const pfx = (trg.prefix || "").trim().toLowerCase();
      if (pfx && text.toLowerCase().startsWith(pfx + " ")) {
        return { driverId: trg.id, prompt: text.slice(pfx.length).trim(), customTrigger: trg };
      }
    }
    return { driverId: $("driverSelect").value || settings.defaultDriver || "chatgpt", prompt: text, customTrigger: null };
  }

  function submitPrompt(rawText, explicitDriver = null) {
    const trimmed = String(rawText || "").trim();
    if (!trimmed) return;
    $("promptInput").value = "";
    $("promptInput").style.height = "auto";

    const { driverId, prompt, customTrigger } = resolvePrefixDriver(trimmed, explicitDriver);
    if (!prompt) return;

    const userEntry = { id: "u_" + Date.now(), role: "user", text: trimmed, ts: Date.now() };
    history.push(userEntry);
    renderCard(userEntry);

    const requestId = "req_" + Date.now() + "_" + Math.random().toString(36).slice(2, 7);
    const label = customTrigger ? customTrigger.name : (globalThis.COS_SITE_DRIVERS?.[driverId]?.name || (driverId === "byok" ? "BYOK API" : driverId));
    const aiEntry = {
      id: requestId,
      role: "assistant",
      text: "Thinking…",
      provider: label,
      driverId,
      promptRef: trimmed,
      ts: Date.now()
    };
    history.push(aiEntry);
    const refs = renderCard(aiEntry);
    pendingRequests.set(requestId, { entry: aiEntry, ...refs });
    persistHistory();

    $("statusLabel").textContent = `Sending to ${label}…`;
    port?.postMessage({
      type: "run_prompt",
      requestId,
      prompt,
      driverId,
      customTrigger,
      includeContext: Boolean(settings.includeContext),
      settings
    });
  }

  function updateAiCard(requestId, text, providerLabel, isFinal) {
    const req = pendingRequests.get(requestId);
    if (!req) return;
    req.entry.text = text || "(empty reply)";
    if (providerLabel) {
      req.entry.provider = providerLabel;
      req.metaLabel.textContent = providerLabel;
    }
    req.body.innerHTML = renderMarkdownSafe(req.entry.text);
    scrollToBottom();

    if (settings.autoSpeak && !text.startsWith("Error:")) {
      voice.feedStreamingText(req.entry.text, isFinal);
    }

    if (isFinal) {
      pendingRequests.delete(requestId);
      $("statusLabel").textContent = "Ready";
      persistHistory();
    }
  }

  function renderAuthRecoveryCard(msg) {
    const req = pendingRequests.get(msg.requestId);
    if (!req) return;
    req.entry.text = msg.reason || `Session needed on ${msg.driverName}`;
    req.body.innerHTML = `<p>${escapeHtml(req.entry.text)}</p>`;
    const btn = document.createElement("button");
    btn.className = "cos-auth-btn";
    btn.textContent = `Session needed on ${msg.driverName} — Click to open & sign in`;
    btn.onclick = () => port?.postMessage({ type: "open_auth_tab", driverId: msg.driverId, customUrl: msg.customUrl });
    req.body.appendChild(btn);
    pendingRequests.delete(msg.requestId);
    $("statusLabel").textContent = "Sign-in needed";
    persistHistory();
  }

  function showVoiceChoiceCard() {
    $("voiceChoiceCard").classList.remove("hidden");
    scrollToBottom();
  }

  function populateVoices() {
    const sel = $("setTtsVoice");
    if (!sel || !("speechSynthesis" in window)) return;
    const voices = window.speechSynthesis.getVoices() || [];
    sel.innerHTML = '<option value="">System Default</option>';
    for (const v of voices) {
      const opt = document.createElement("option");
      opt.value = v.name;
      opt.textContent = `${v.name} (${v.lang})`;
      if (v.name === settings.ttsVoiceName) opt.selected = true;
      sel.appendChild(opt);
    }
  }

  function saveSettings() {
    browser.storage.local.set({ [SETTINGS_KEY]: settings }).catch(() => {});
  }

  function renderCustomTriggers() {
    const wrap = $("customTriggersList");
    wrap.innerHTML = "";
    for (const trg of settings.customTriggers || []) {
      const row = document.createElement("div");
      row.className = "cos-trigger-item";
      row.innerHTML = `<span><strong>${escapeHtml(trg.prefix)}</strong> &middot; ${escapeHtml(trg.name)}</span>`;
      const del = document.createElement("button");
      del.className = "cos-card-btn";
      del.textContent = "Remove";
      del.onclick = () => {
        settings.customTriggers = settings.customTriggers.filter((t) => t.id !== trg.id);
        saveSettings();
        renderCustomTriggers();
      };
      row.appendChild(del);
      wrap.appendChild(row);
    }
  }

  function syncSettingsUi() {
    $("setVoiceEngine").value = settings.voiceEngine || "";
    $("setWhisperModel").value = settings.whisperModel || "onnx-community/whisper-tiny.en";
    $("setTtsEngine").value = settings.ttsEngine || "windows";
    $("setTtsRate").value = settings.ttsRate || 1.0;
    $("rateVal").textContent = `${Number(settings.ttsRate || 1.0).toFixed(1)}×`;
    $("setAutoSpeak").checked = settings.autoSpeak !== false;
    $("setAutoListen").checked = Boolean(settings.autoListenOnOpen);
    $("setGroqKey").value = settings.groqApiKey || "";
    $("setByokBaseUrl").value = settings.byokBaseUrl || "https://api.openai.com/v1";
    $("setByokModel").value = settings.byokModel || "gpt-4o-mini";
    $("setByokKey").value = settings.byokApiKey || "";
    $("driverSelect").value = settings.defaultDriver || "chatgpt";
    $("btnContextChip").classList.toggle("active", Boolean(settings.includeContext));
    populateVoices();
    renderCustomTriggers();
  }

  function bindEvents() {
    $("btnSend").onclick = () => submitPrompt($("promptInput").value);
    $("promptInput").addEventListener("keydown", (e) => {
      if (e.key === "Enter" && !e.shiftKey) {
        e.preventDefault();
        submitPrompt($("promptInput").value);
      }
    });
    $("promptInput").addEventListener("input", () => {
      const el = $("promptInput");
      el.style.height = "auto";
      el.style.height = Math.min(110, el.scrollHeight) + "px";
    });

    $("btnMic").onclick = () => {
      if (!settings.voiceEngine) {
        showVoiceChoiceCard();
        return;
      }
      voice.startListening();
    };

    $("btnWaveStop").onclick = () => {
      voice.stopListening();
      voice.stopSpeaking();
    };

    $("btnPickWindows").onclick = () => {
      settings.voiceEngine = "windows";
      settings.ttsEngine = "windows";
      saveSettings();
      syncSettingsUi();
      $("voiceChoiceCard").classList.add("hidden");
      voice.startListening();
    };

    $("btnPickLocalAi").onclick = () => {
      settings.voiceEngine = "local_ai";
      settings.ttsEngine = "local_neural";
      settings.whisperAutoFallback = true;
      saveSettings();
      syncSettingsUi();
      $("voiceDownloadWrap").classList.remove("hidden");
      voice.preloadLocalPack(settings.whisperModel);
    };

    $("btnContextChip").onclick = () => {
      settings.includeContext = !settings.includeContext;
      $("btnContextChip").classList.toggle("active", settings.includeContext);
      saveSettings();
    };

    $("driverSelect").onchange = (e) => {
      settings.defaultDriver = e.target.value;
      saveSettings();
    };

    $("btnClear").onclick = () => {
      history = [];
      pendingRequests.clear();
      $("messageList").innerHTML = "";
      $("emptyState").classList.remove("hidden");
      persistHistory();
    };

    $("btnSettings").onclick = () => { syncSettingsUi(); $("settingsPanel").classList.remove("hidden"); };
    $("btnCloseSettings").onclick = () => $("settingsPanel").classList.add("hidden");

    document.querySelectorAll(".cos-chip").forEach((btn) => {
      btn.onclick = () => {
        if (btn.dataset.ctx === "1") {
          settings.includeContext = true;
          $("btnContextChip").classList.add("active");
        }
        submitPrompt(btn.dataset.quick);
      };
    });

    // Settings bindings
    $("setVoiceEngine").onchange = (e) => { settings.voiceEngine = e.target.value; saveSettings(); };
    $("setWhisperModel").onchange = (e) => { settings.whisperModel = e.target.value; saveSettings(); };
    $("setTtsEngine").onchange = (e) => { settings.ttsEngine = e.target.value; saveSettings(); };
    $("setTtsVoice").onchange = (e) => { settings.ttsVoiceName = e.target.value; saveSettings(); };
    $("setTtsRate").oninput = (e) => {
      settings.ttsRate = Number(e.target.value);
      $("rateVal").textContent = `${settings.ttsRate.toFixed(1)}×`;
      saveSettings();
    };
    $("setAutoSpeak").onchange = (e) => { settings.autoSpeak = e.target.checked; saveSettings(); };
    $("setAutoListen").onchange = (e) => { settings.autoListenOnOpen = e.target.checked; saveSettings(); };
    $("setGroqKey").onchange = (e) => { settings.groqApiKey = e.target.value.trim(); saveSettings(); };
    $("setByokBaseUrl").onchange = (e) => { settings.byokBaseUrl = e.target.value.trim(); saveSettings(); };
    $("setByokModel").onchange = (e) => { settings.byokModel = e.target.value.trim(); saveSettings(); };
    $("setByokKey").onchange = (e) => { settings.byokApiKey = e.target.value.trim(); saveSettings(); };
    $("btnDownloadLocalNow").onclick = () => {
      $("settingsPanel").classList.add("hidden");
      showVoiceChoiceCard();
      $("voiceDownloadWrap").classList.remove("hidden");
      voice.preloadLocalPack(settings.whisperModel);
    };
    $("btnAddTrigger").onclick = () => {
      const prefix = $("trgPrefix").value.trim();
      const name = $("trgName").value.trim();
      const siteUrl = $("trgUrl").value.trim();
      if (!prefix || !name || !siteUrl) return;
      settings.customTriggers = settings.customTriggers || [];
      settings.customTriggers.push({
        id: "trg_" + Date.now(),
        prefix: prefix.startsWith("/") ? prefix : "/" + prefix,
        name,
        siteUrl
      });
      $("trgPrefix").value = "";
      $("trgName").value = "";
      $("trgUrl").value = "";
      saveSettings();
      renderCustomTriggers();
    };
  }

  async function init() {
    if ("speechSynthesis" in window) {
      window.speechSynthesis.onvoiceschanged = populateVoices;
    }
    const stored = await browser.storage.local.get([SETTINGS_KEY, HISTORY_KEY, "cos_pending_external_prompt"]).catch(() => ({}));
    settings = { ...DEFAULT_SETTINGS, ...(stored[SETTINGS_KEY] || {}) };
    history = Array.isArray(stored[HISTORY_KEY]) ? stored[HISTORY_KEY] : [];

    bindEvents();
    syncSettingsUi();
    connectBackgroundPort();

    if (history.length > 0) {
      history.forEach(renderCard);
    }

    if (stored.cos_pending_external_prompt) {
      const p = stored.cos_pending_external_prompt;
      await browser.storage.local.remove("cos_pending_external_prompt").catch(() => {});
      submitPrompt(p.prompt, p.driverId || null);
    } else if (settings.autoListenOnOpen && settings.voiceEngine) {
      voice.startListening();
    }
  }

  init();
})();
