/* Rebrand addons.mozilla.org in GeckoView mode & route installs natively */
(function () {
  if (window.__cosAmoRebrandInstalled) return;
  window.__cosAmoRebrandInstalled = true;

  const LOGO_URL = (function () {
    try {
      return browser.runtime.getURL("cos_logo.png");
    } catch (e) {
      return "";
    }
  })();

  function injectStyles() {
    if (document.getElementById("cos-amo-rebrand-style")) return;
    const style = document.createElement("style");
    style.id = "cos-amo-rebrand-style";
    style.textContent = `
      .Header-title::before,
      .Header-title-wrapper::before,
      .Header-title .Icon-firefox,
      .Header-title svg.Icon-firefox,
      .Header-title svg,
      .Header-logo svg {
        background-image: none !important;
      }
      .cos-amo-logo {
        width: 36px !important;
        height: 36px !important;
        border-radius: 9px !important;
        object-fit: cover !important;
        display: inline-block !important;
        vertical-align: middle !important;
        margin-right: 10px !important;
        flex-shrink: 0 !important;
        box-shadow: 0 2px 10px rgba(0, 0, 0, 0.35) !important;
      }
      .cos-amo-hidden-fox {
        display: none !important;
      }
      .cos-amo-brand-wrap {
        display: inline-flex !important;
        align-items: center !important;
        gap: 4px !important;
        text-decoration: none !important;
      }
      .cos-amo-brand-stack {
        display: inline-flex !important;
        flex-direction: column !important;
        line-height: 1.05 !important;
        text-align: left !important;
      }
      .cos-amo-brand-top {
        font-size: 12.5px !important;
        font-weight: 700 !important;
        letter-spacing: 0.02em !important;
        color: #ffffff !important;
        opacity: 0.95 !important;
      }
      .cos-amo-brand-bottom {
        font-size: 20px !important;
        font-weight: 800 !important;
        letter-spacing: 0.03em !important;
        color: #ffffff !important;
      }
      /* Hide Firefox-specific compatibility warning banners in GeckoView */
      .AddonCompatibilityError-message,
      .GetFirefoxButton,
      a.GetFirefoxButton {
        display: none !important;
      }
    `;
    (document.head || document.documentElement).appendChild(style);
  }

  function replaceHeaderBranding() {
    const headerLinks = document.querySelectorAll(
      "a.Header-title, .Header-title, .Header-title-wrapper a, header a[href*='/firefox/'], header a[href*='/android/']"
    );
    headerLinks.forEach(function (el) {
      if (el.getAttribute("data-cos-rebranded") === "1") return;
      const text = (el.textContent || "").replace(/\s+/g, " ").trim();
      if (!/add-?ons/i.test(text) && !/firefox/i.test(text)) return;
      // Avoid replacing unrelated nav items like "Extensions" or "Themes"
      if (text.length > 48) return;
      if (!/add-?ons/i.test(text)) return;

      el.setAttribute("data-cos-rebranded", "1");
      el.classList.add("cos-amo-brand-wrap");
      el.innerHTML = "";
      if (LOGO_URL) {
        const img = document.createElement("img");
        img.src = LOGO_URL;
        img.alt = "Chrome on Steroids";
        img.className = "cos-amo-logo";
        el.appendChild(img);
      }
      const stack = document.createElement("span");
      stack.className = "cos-amo-brand-stack";
      const top = document.createElement("span");
      top.className = "cos-amo-brand-top";
      top.textContent = "Chrome on Steroids";
      const bottom = document.createElement("span");
      bottom.className = "cos-amo-brand-bottom";
      bottom.textContent = "ADD-ONS";
      stack.appendChild(top);
      stack.appendChild(bottom);
      el.appendChild(stack);
    });

    // Fallback for any standalone "Firefox Browser" text node inside header
    const header = document.querySelector("header");
    if (header) {
      const walker = document.createTreeWalker(header, NodeFilter.SHOW_TEXT, null);
      let node;
      while ((node = walker.nextNode())) {
        if (node.nodeValue && /Firefox\s*Browser/i.test(node.nodeValue)) {
          node.nodeValue = node.nodeValue.replace(/Firefox\s*Browser/gi, "Chrome on Steroids");
        }
      }
      // Hide any leftover Firefox fox icon/svg inside header logo link
      header.querySelectorAll("img[src*='firefox'], img[alt*='Firefox' i], svg[class*='firefox' i], .Icon-firefox").forEach(function (fox) {
        if (!fox.classList.contains("cos-amo-logo")) {
          fox.classList.add("cos-amo-hidden-fox");
        }
      });
    }
  }

  function rewriteInstallButtons() {
    const candidates = document.querySelectorAll(
      "a.AMInstallButton-button, button.AMInstallButton-button, .InstallButtonWrapper a, .InstallButtonWrapper button, a.Button--action, button.Button--action, a[href*='.xpi']"
    );
    candidates.forEach(function (btn) {
      if (btn.getAttribute("data-cos-state") === "installing" || btn.getAttribute("data-cos-state") === "added") {
        return;
      }
      const raw = (btn.textContent || "").replace(/\s+/g, " ").trim();
      const low = raw.toLowerCase();
      if (
        low === "add to firefox" ||
        low.indexOf("add to firefox") >= 0 ||
        low === "download firefox and get the extension" ||
        low === "download firefox and get the theme" ||
        low === "get the extension"
      ) {
        replaceButtonLabel(btn, "Add to Steroids");
        btn.setAttribute("data-cos-install-btn", "1");
        btn.classList.remove("AMInstallButton-button--disabled", "disabled");
        if (btn.tagName === "BUTTON") btn.disabled = false;
      } else if (low === "install theme") {
        replaceButtonLabel(btn, "Add to Steroids");
        btn.setAttribute("data-cos-install-btn", "1");
      }
    });

    // Also rewrite inline marketing/banner text referring to "Firefox" inside install area
    document.querySelectorAll(".AddonDescription-more, .Notice-warning, .InstallButtonWrapper").forEach(function (wrap) {
      const w = document.createTreeWalker(wrap, NodeFilter.SHOW_TEXT, null);
      let n;
      while ((n = w.nextNode())) {
        if (n.nodeValue && /Add to Firefox/i.test(n.nodeValue)) {
          n.nodeValue = n.nodeValue.replace(/Add to Firefox/gi, "Add to Steroids");
        }
      }
    });
  }

  function replaceButtonLabel(el, newText) {
    // Preserve icon elements inside the button if any, update text cleanly
    let replaced = false;
    for (let i = 0; i < el.childNodes.length; i++) {
      const ch = el.childNodes[i];
      if (ch.nodeType === Node.TEXT_NODE && ch.nodeValue && ch.nodeValue.trim().length > 0) {
        ch.nodeValue = newText;
        replaced = true;
      }
    }
    if (!replaced) el.textContent = newText;
  }

  function applyAll() {
    injectStyles();
    replaceHeaderBranding();
    rewriteInstallButtons();
  }

  // Capture-phase click interceptor: route "Add to Steroids" & .xpi installs natively to GeckoView
  document.addEventListener(
    "click",
    function (ev) {
      const target = ev.target;
      if (!target || !target.closest) return;
      const btn = target.closest(
        'a.AMInstallButton-button, button.AMInstallButton-button, [data-cos-install-btn="1"], a[href*=".xpi"]'
      );
      if (!btn) return;
      const href = btn.getAttribute("href") || btn.href || "";
      const txt = (btn.textContent || "").toLowerCase();
      if (
        !btn.hasAttribute("data-cos-install-btn") &&
        href.toLowerCase().indexOf(".xpi") === -1 &&
        txt.indexOf("add to steroids") === -1 &&
        txt.indexOf("add to firefox") === -1 &&
        txt.indexOf("install theme") === -1
      ) {
        return;
      }
      ev.preventDefault();
      ev.stopPropagation();
      ev.stopImmediatePropagation();
      btn.setAttribute("data-cos-state", "installing");
      replaceButtonLabel(btn, "Installing…");
      try {
        browser.runtime.sendMessage({
          type: "amo_install",
          url: href && /^https?:\/\//i.test(href) ? href : "",
          pageUrl: window.location.href,
          title: document.title || ""
        });
      } catch (e) {
        btn.setAttribute("data-cos-state", "");
        replaceButtonLabel(btn, "Retry");
      }
    },
    true
  );

  // Receive install status from native host
  browser.runtime.onMessage.addListener(function (msg) {
    if (!msg || msg.cmd !== "amo_install_result") return;
    document.querySelectorAll('[data-cos-state="installing"], [data-cos-install-btn="1"]').forEach(function (btn) {
      if (msg.ok) {
        btn.setAttribute("data-cos-state", "added");
        replaceButtonLabel(btn, "Added ✓");
      } else {
        btn.setAttribute("data-cos-state", "");
        replaceButtonLabel(btn, "Retry");
      }
    });
  });

  applyAll();
  const observer = new MutationObserver(function () {
    applyAll();
  });
  observer.observe(document.documentElement || document.body, {
    childList: true,
    subtree: true
  });
  setTimeout(applyAll, 600);
  setTimeout(applyAll, 1600);
})();
