/* Framework-safe Web-to-API site driver injected into AI web apps.
 * Implements:
 *   - Semantic/ARIA selector fallback lookup
 *   - typeAndSubmit() using native value setter + execCommand('insertText') + InputEvent + pointer/mouse + Enter fallback
 *   - MutationObserver real-time streaming capture with 1200ms stability + Stop/Copy button detection
 *   - Auth screen & Cloudflare challenge detection with actionable recovery callback
 */
(function () {
  if (window.__cosSiteDriverInstalled) return;
  window.__cosSiteDriverInstalled = true;

  function findFirstVisible(selectors) {
    for (const sel of selectors || []) {
      try {
        const list = document.querySelectorAll(sel);
        for (const el of list) {
          const st = window.getComputedStyle(el);
          if (st.display === "none" || st.visibility === "hidden" || parseFloat(st.opacity) === 0) continue;
          const r = el.getBoundingClientRect();
          if (r.width > 1 && r.height > 1) return el;
        }
      } catch {}
    }
    return null;
  }

  function findLastVisible(selectors) {
    for (const sel of selectors || []) {
      try {
        const list = document.querySelectorAll(sel);
        for (let i = list.length - 1; i >= 0; i--) {
          const el = list[i];
          const text = (el.innerText || el.textContent || "").trim();
          if (text.length > 0) return el;
        }
      } catch {}
    }
    return null;
  }

  function countMatches(selectors) {
    let best = 0;
    for (const sel of selectors || []) {
      try {
        const n = document.querySelectorAll(sel).length;
        if (n > best) best = n;
      } catch {}
    }
    return best;
  }

  function isChallengePresent() {
    const markers = globalThis.COS_CHALLENGE_MARKERS || [];
    return Boolean(findFirstVisible(markers));
  }

  function isAuthNeeded(driver) {
    if (isChallengePresent()) return "challenge";
    if (driver.authMarkers && driver.authMarkers.length > 0 && findFirstVisible(driver.authMarkers)) {
      return "login";
    }
    return null;
  }

  function waitForCondition(checkFn, timeoutMs) {
    return new Promise((resolve) => {
      const initial = checkFn();
      if (initial) return resolve(initial);

      let settled = false;
      const done = (val) => {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        observer.disconnect();
        resolve(val);
      };

      const observer = new MutationObserver(() => {
        const res = checkFn();
        if (res) done(res);
      });
      observer.observe(document.documentElement || document.body, {
        childList: true,
        subtree: true,
        attributes: true
      });
      const timer = setTimeout(() => done(null), timeoutMs);
    });
  }

  function dispatchPointerClick(el) {
    try { el.scrollIntoView({ behavior: "auto", block: "center" }); } catch {}
    try { el.focus(); } catch {}
    for (const type of ["pointerdown", "mousedown", "pointerup", "mouseup", "click"]) {
      try {
        const Ctor = type.startsWith("pointer") && window.PointerEvent ? PointerEvent : MouseEvent;
        el.dispatchEvent(new Ctor(type, { bubbles: true, cancelable: true, view: window }));
      } catch {}
    }
    try { if (typeof el.click === "function") el.click(); } catch {}
  }

  function dispatchEnterSubmit(el) {
    for (const type of ["keydown", "keypress", "keyup"]) {
      try {
        el.dispatchEvent(
          new KeyboardEvent(type, {
            key: "Enter",
            code: "Enter",
            keyCode: 13,
            which: 13,
            bubbles: true,
            cancelable: true,
            composed: true
          })
        );
      } catch {}
    }
  }

  async function typeAndSubmit(driver, prompt) {
    const inputEl = await waitForCondition(() => findFirstVisible(driver.inputSelectors), 10000);
    if (!inputEl) {
      throw new Error(`Could not locate input box on ${driver.name}. You may need to sign in first.`);
    }

    inputEl.scrollIntoView({ behavior: "auto", block: "center" });
    inputEl.focus();
    const tag = (inputEl.tagName || "").toLowerCase();

    if (tag === "textarea") {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, "value")?.set;
      if (setter) setter.call(inputEl, prompt);
      else inputEl.value = prompt;
      inputEl.dispatchEvent(new InputEvent("input", { bubbles: true, composed: true, inputType: "insertText", data: prompt }));
      inputEl.dispatchEvent(new Event("change", { bubbles: true }));
    } else if (tag === "input") {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value")?.set;
      if (setter) setter.call(inputEl, prompt);
      else inputEl.value = prompt;
      inputEl.dispatchEvent(new InputEvent("input", { bubbles: true, composed: true, inputType: "insertText", data: prompt }));
      inputEl.dispatchEvent(new Event("change", { bubbles: true }));
    } else {
      // React / ProseMirror / Lexical / Quill contenteditable editor
      try { document.execCommand("selectAll", false, null); } catch {}
      let inserted = false;
      try { inserted = document.execCommand("insertText", false, prompt); } catch {}
      if (!inserted || !(inputEl.innerText || "").trim()) {
        inputEl.innerText = prompt;
        inputEl.dispatchEvent(new InputEvent("input", { bubbles: true, composed: true, inputType: "insertText", data: prompt }));
      }
    }

    // Wait via MutationObserver for Send button to become enabled
    const sendBtn = await waitForCondition(() => {
      const btn = findFirstVisible(driver.sendSelectors);
      if (!btn) return null;
      const disabled = btn.disabled || btn.getAttribute("aria-disabled") === "true";
      return disabled ? null : btn;
    }, 3500);

    if (sendBtn) {
      dispatchPointerClick(sendBtn);
    } else {
      dispatchEnterSubmit(inputEl);
    }
  }

  function observeStreamingResponse(driver, requestId, prevCount, prevText) {
    return new Promise((resolve) => {
      let latestText = "";
      let sawNewContent = false;
      let sawGenerating = false;
      let lastChangeAt = Date.now();
      let lastEmitted = "";
      let settled = false;

      const emit = (text) => {
        if (text && text !== lastEmitted) {
          lastEmitted = text;
          browser.runtime.sendMessage({
            type: "driver_chunk",
            requestId,
            text,
            providerLabel: driver.name
          }).catch(() => {});
        }
      };

      const finish = (finalText) => {
        if (settled) return;
        settled = true;
        observer.disconnect();
        clearInterval(stabilityTimer);
        clearTimeout(hardTimeout);
        resolve(finalText);
      };

      const checkState = () => {
        const curCount = countMatches(driver.responseSelectors);
        const node = findLastVisible(driver.responseSelectors);
        const text = node ? (node.innerText || node.textContent || "").trim() : "";
        const stopVisible = Boolean(findFirstVisible(driver.stopSelectors));
        const doneVisible = Boolean(findFirstVisible(driver.doneIndicators));

        if (stopVisible) sawGenerating = true;

        if (text && (curCount > prevCount || text !== prevText)) {
          sawNewContent = true;
          if (text !== latestText) {
            latestText = text;
            lastChangeAt = Date.now();
            emit(latestText);
          }
        }

        // Complete ONLY when:
        // (a) Stop control disappeared (or Copy/Regenerate visible) AND
        // (b) output text unchanged for >= 1200ms
        const stableMs = Date.now() - lastChangeAt;
        if (sawNewContent && !stopVisible && (doneVisible || sawGenerating || stableMs >= 1600) && stableMs >= 1200) {
          finish(latestText);
        }
      };

      const observer = new MutationObserver(checkState);
      observer.observe(document.documentElement || document.body, {
        childList: true,
        subtree: true,
        characterData: true,
        attributes: true
      });
      const stabilityTimer = setInterval(checkState, 300);
      const hardTimeout = setTimeout(() => finish(latestText || "Timed out waiting for response."), 120000);
    });
  }

  browser.runtime.onMessage.addListener((msg) => {
    if (!msg || msg.type !== "cos_send_prompt") return false;
    const { requestId, prompt, driver } = msg;

    (async () => {
      const authState = isAuthNeeded(driver);
      if (authState) {
        browser.runtime.sendMessage({
          type: "driver_auth_needed",
          requestId,
          driverId: driver.id,
          driverName: driver.name,
          customUrl: driver.url,
          reason: authState === "challenge"
            ? `Verification required on ${driver.name}`
            : `Session needed on ${driver.name}`
        }).catch(() => {});
        return;
      }

      const prevCount = countMatches(driver.responseSelectors);
      const prevNode = findLastVisible(driver.responseSelectors);
      const prevText = prevNode ? (prevNode.innerText || prevNode.textContent || "").trim() : "";

      await typeAndSubmit(driver, prompt);
      const finalText = await observeStreamingResponse(driver, requestId, prevCount, prevText);

      browser.runtime.sendMessage({
        type: "driver_done",
        requestId,
        text: finalText,
        providerLabel: driver.name
      }).catch(() => {});
    })().catch((err) => {
      browser.runtime.sendMessage({
        type: "driver_error",
        requestId,
        error: String(err?.message || err)
      }).catch(() => {});
    });

    return false;
  });
})();
