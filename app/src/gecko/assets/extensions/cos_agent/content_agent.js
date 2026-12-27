/* Built-in Chrome on Steroids DOM Agent for GeckoView tabs */
(function () {
  if (window.__cosGeckoAgentInstalled) return;
  window.__cosGeckoAgentInstalled = true;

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
      const nodes = document.querySelectorAll(
        'a,button,[role="button"],[role="tab"],[role="menuitem"],input[type="submit"],input[type="button"],input[type="search"],input[type="text"],textarea,[onclick]'
      );
      const out = [];
      let idx = 1;
      for (let i = 0; i < nodes.length && idx <= 60; i++) {
        const el = nodes[i];
        const r = el.getBoundingClientRect();
        if (r.width < 8 || r.height < 8) continue;
        const st = window.getComputedStyle(el);
        if (st.visibility === "hidden" || st.display === "none" || parseFloat(st.opacity) === 0) continue;
        const tag = el.tagName.toLowerCase();
        let label = (
          el.getAttribute("aria-label") ||
          el.innerText ||
          el.value ||
          el.getAttribute("placeholder") ||
          el.getAttribute("title") ||
          ""
        )
          .replace(/\s+/g, " ")
          .trim();
        if (!label && tag === "input") label = el.getAttribute("name") || el.getAttribute("type") || "input";
        if (!label) continue;
        label = label.slice(0, 64);
        el.setAttribute("data-cos-agent-id", String(idx));
        const typeHint = tag === "input" || tag === "textarea" ? "[input]" : "[" + tag + "]";
        out.push(idx + ': ' + typeHint + ' "' + label + '"');
        idx++;
      }
      return out.join("\n");
    } catch (e) {
      return "";
    }
  }

  function clickElement(targetRaw) {
    try {
      const target = String(targetRaw || "").trim();
      if (!target) return { ok: false, label: "" };
      let el = null;
      if (/^\d+$/.test(target)) {
        el = document.querySelector('[data-cos-agent-id="' + target + '"]');
      }
      if (!el) {
        const q = target.toLowerCase();
        const nodes = document.querySelectorAll(
          '[data-cos-agent-id],a,button,[role="button"],[role="tab"],input[type="submit"],input[type="button"]'
        );
        for (let i = 0; i < nodes.length; i++) {
          const n = nodes[i];
          const txt = (
            n.getAttribute("aria-label") ||
            n.innerText ||
            n.value ||
            n.getAttribute("title") ||
            ""
          )
            .replace(/\s+/g, " ")
            .trim()
            .toLowerCase();
          if (txt && (txt === q || txt.indexOf(q) >= 0)) {
            el = n;
            break;
          }
        }
      }
      if (!el) return { ok: false, label: "" };
      el.scrollIntoView({ behavior: "smooth", block: "center" });
      try {
        el.focus();
      } catch (e) {}
      try {
        el.dispatchEvent(new PointerEvent("pointerdown", { bubbles: true, cancelable: true }));
        el.dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true }));
        el.dispatchEvent(new PointerEvent("pointerup", { bubbles: true, cancelable: true }));
        el.dispatchEvent(new MouseEvent("mouseup", { bubbles: true, cancelable: true }));
      } catch (e) {}
      el.click();
      const lbl = (el.getAttribute("aria-label") || el.innerText || el.value || "")
        .replace(/\s+/g, " ")
        .trim()
        .slice(0, 50);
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
        el = document.querySelector('[data-cos-agent-id="' + target + '"]');
      }
      if (!el) {
        const inputs = document.querySelectorAll(
          'input[type="search"],input[type="text"],input:not([type]),textarea'
        );
        const q = target.toLowerCase();
        for (let i = 0; i < inputs.length; i++) {
          const n = inputs[i];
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
      el.scrollIntoView({ behavior: "smooth", block: "center" });
      el.focus();
      const proto =
        el.tagName.toLowerCase() === "textarea"
          ? window.HTMLTextAreaElement.prototype
          : window.HTMLInputElement.prototype;
      const setter = Object.getOwnPropertyDescriptor(proto, "value");
      if (setter && setter.set) setter.set.call(el, text);
      else el.value = text;
      el.dispatchEvent(new Event("input", { bubbles: true }));
      el.dispatchEvent(new Event("change", { bubbles: true }));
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
            new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true })
          );
          el.dispatchEvent(
            new KeyboardEvent("keyup", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true })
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
