/* Built-in Chrome on Steroids DOM Agent for GeckoView tabs */
(function () {
  if (window.__cosGeckoAgentInstalled) return;
  window.__cosGeckoAgentInstalled = true;

  const INTERACTIVE_SELECTOR =
    'a,button,[role="button"],[role="link"],[role="tab"],[role="menuitem"],[role="option"],[role="checkbox"],[role="radio"],[role="switch"],summary,label,input[type="submit"],input[type="button"],input[type="search"],input[type="text"],input[type="image"],textarea,[onclick],[tabindex="0"]';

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
      for (let i = 0; i < old.length; i++) {
        old[i].removeAttribute("data-cos-agent-id");
      }
    } catch (e) {}
  }

  function labelForElement(el) {
    const tag = el.tagName.toLowerCase();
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
    if (!label && tag === "input") {
      label = el.getAttribute("name") || el.getAttribute("type") || "input";
    }
    return label;
  }

  function isVisibleElement(el) {
    try {
      const r = el.getBoundingClientRect();
      if (r.width < 6 || r.height < 6) return false;
      const st = window.getComputedStyle(el);
      if (st.visibility === "hidden" || st.display === "none" || parseFloat(st.opacity) === 0) return false;
      if (st.pointerEvents === "none") return false;
      return true;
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
        const clipped = label.slice(0, 64);
        el.setAttribute("data-cos-agent-id", String(idx));
        const typeHint = tag === "input" || tag === "textarea" ? "[input]" : "[" + tag + "]";
        out.push(idx + ': ' + typeHint + ' "' + clipped + '"');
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
    const clickable =
      (el.closest && el.closest('a,button,[role="button"],[role="link"],[role="tab"],[role="menuitem"]')) || el;
    try {
      clickable.scrollIntoView({ behavior: "instant", block: "center", inline: "center" });
    } catch (e) {
      try {
        clickable.scrollIntoView(true);
      } catch (_) {}
    }

    const r = clickable.getBoundingClientRect();
    const cx = Math.max(1, r.left + r.width / 2);
    const cy = Math.max(1, r.top + r.height / 2);
    const common = {
      bubbles: true,
      cancelable: true,
      composed: true,
      view: window,
      clientX: cx,
      clientY: cy,
      button: 0
    };

    try {
      clickable.focus({ preventScroll: true });
    } catch (e) {
      try {
        clickable.focus();
      } catch (_) {}
    }

    const target = el;
    try {
      target.dispatchEvent(new PointerEvent("pointerover", common));
      target.dispatchEvent(new MouseEvent("mouseover", common));
      target.dispatchEvent(new PointerEvent("pointerdown", Object.assign({ pointerId: 1, pointerType: "touch", isPrimary: true }, common)));
      target.dispatchEvent(new MouseEvent("mousedown", common));
      target.dispatchEvent(new PointerEvent("pointerup", Object.assign({ pointerId: 1, pointerType: "touch", isPrimary: true }, common)));
      target.dispatchEvent(new MouseEvent("mouseup", common));
    } catch (e) {}

    let clicked = false;
    try {
      if (typeof clickable.click === "function") {
        clickable.click();
        clicked = true;
      }
    } catch (e) {}
    if (!clicked) {
      try {
        clickable.dispatchEvent(new MouseEvent("click", common));
      } catch (e) {}
    }

    // If element is a real link inside an anchor and didn't navigate via JS handler, trigger native link navigation cleanly
    try {
      const anchor = clickable.tagName && clickable.tagName.toLowerCase() === "a" ? clickable : null;
      if (anchor && anchor.href && /^https?:\/\//i.test(anchor.href)) {
        const before = window.location.href;
        const href = anchor.href;
        setTimeout(function () {
          if (window.location.href === before && !anchor.target) {
            window.location.assign(href);
          }
        }, 250);
      }
    } catch (e) {}

    return clickable;
  }

  function clickElement(targetRaw) {
    try {
      const el = findAgentTarget(targetRaw);
      if (!el) return { ok: false, label: "" };
      const clickedEl = dispatchRealClick(el);
      const lbl = labelForElement(clickedEl).slice(0, 50);
      return { ok: true, label: lbl };
    } catch (e) {
      return { ok: false, label: "" };
    }
  }

  function typeText(targetRaw, val, doSubmit) {
    try {
      const target = String(targetRaw || "").trim();
      const text = String(val || "");
      let el = null;
      if (/^\d+$/.test(target)) {
        const stamped = queryAllDeep(document, '[data-cos-agent-id="' + target + '"]', []);
        if (stamped.length > 0) el = stamped[0];
      }
      if (!el) {
        const inputs = queryAllDeep(
          document,
          'input[type="search"],input[type="text"],input:not([type]),textarea',
          []
        );
        const q = target.toLowerCase();
        for (let i = 0; i < inputs.length; i++) {
          const n = inputs[i];
          if (!isVisibleElement(n)) continue;
          const hint = (
            (n.getAttribute("placeholder") || "") +
            " " +
            (n.getAttribute("aria-label") || "") +
            " " +
            (n.getAttribute("name") || "")
          ).toLowerCase();
          if (!q || hint.indexOf(q) >= 0) {
            el = n;
            break;
          }
        }
        if (!el && inputs.length > 0) el = inputs[0];
      }
      if (!el) return { ok: false, result: "not_found" };
      try {
        el.scrollIntoView({ behavior: "instant", block: "center" });
      } catch (e) {}
      el.focus();
      const proto =
        el.tagName.toLowerCase() === "textarea"
          ? window.HTMLTextAreaElement.prototype
          : window.HTMLInputElement.prototype;
      const setter = Object.getOwnPropertyDescriptor(proto, "value");
      if (setter && setter.set) setter.set.call(el, text);
      else el.value = text;
      el.dispatchEvent(new Event("input", { bubbles: true, composed: true }));
      el.dispatchEvent(new Event("change", { bubbles: true, composed: true }));
      if (doSubmit) {
        if (el.form && el.form.requestSubmit) {
          try {
            el.form.requestSubmit();
          } catch (e) {
            el.form.submit();
          }
        } else if (el.form && el.form.submit) {
          el.form.submit();
        } else {
          el.dispatchEvent(
            new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, composed: true })
          );
          el.dispatchEvent(
            new KeyboardEvent("keypress", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, composed: true })
          );
          el.dispatchEvent(
            new KeyboardEvent("keyup", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, composed: true })
          );
        }
      }
      return { ok: true, result: "ok" };
    } catch (e) {
      return { ok: false, result: "err" };
    }
  }

  browser.runtime.onMessage.addListener(function (msg) {
    if (!msg || typeof msg !== "object") return undefined;
    switch (msg.cmd) {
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
