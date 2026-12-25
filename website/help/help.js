(function () {
  "use strict";

  var THEME_KEY = "cos_site_theme";
  var THEMES = ["auto", "light", "dark"];

  function getSavedTheme() {
    try {
      var t = localStorage.getItem(THEME_KEY);
      return THEMES.indexOf(t) >= 0 ? t : "auto";
    } catch (e) {
      return "auto";
    }
  }

  function applyTheme(mode) {
    var root = document.documentElement;
    if (mode === "light" || mode === "dark") {
      root.setAttribute("data-theme", mode);
    } else {
      root.removeAttribute("data-theme");
    }
    var lbl = document.getElementById("help-theme-label");
    if (lbl) lbl.textContent = mode.charAt(0).toUpperCase() + mode.slice(1);
    var btn = document.getElementById("help-theme-btn");
    if (btn) btn.title = "Theme: " + mode.charAt(0).toUpperCase() + mode.slice(1);
  }

  function initTheme() {
    var mode = getSavedTheme();
    applyTheme(mode);
    var btn = document.getElementById("help-theme-btn");
    if (!btn) return;
    btn.addEventListener("click", function () {
      var idx = THEMES.indexOf(getSavedTheme());
      var next = THEMES[(idx + 1) % THEMES.length];
      try { localStorage.setItem(THEME_KEY, next); } catch (e) {}
      applyTheme(next);
    });
  }

  function initSidebar() {
    var btn = document.getElementById("help-menu-btn");
    var sidebar = document.getElementById("help-sidebar");
    var backdrop = document.getElementById("sidebar-backdrop");
    if (!btn || !sidebar) return;

    function setOpen(open) {
      sidebar.classList.toggle("open", open);
      if (backdrop) backdrop.classList.toggle("open", open);
      btn.setAttribute("aria-expanded", open ? "true" : "false");
    }

    btn.addEventListener("click", function () {
      setOpen(!sidebar.classList.contains("open"));
    });
    if (backdrop) {
      backdrop.addEventListener("click", function () { setOpen(false); });
    }
    document.addEventListener("keydown", function (e) {
      if (e.key === "Escape") setOpen(false);
    });
  }

  function showToast(msg) {
    var el = document.getElementById("copy-toast");
    if (!el) {
      el = document.createElement("div");
      el.id = "copy-toast";
      el.className = "copy-toast";
      document.body.appendChild(el);
    }
    el.textContent = msg;
    el.classList.add("show");
    clearTimeout(showToast._t);
    showToast._t = setTimeout(function () { el.classList.remove("show"); }, 2400);
  }

  function escapeHtml(s) {
    return String(s || "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function bindSearch(inputId, resultsId) {
    var input = document.getElementById(inputId);
    var box = document.getElementById(resultsId);
    if (!input || !box) return;

    function render(query) {
      var q = String(query || "").trim().toLowerCase();
      var index = Array.isArray(window.COS_HELP_INDEX) ? window.COS_HELP_INDEX : [];
      if (!q) {
        box.classList.remove("open");
        box.innerHTML = "";
        return;
      }
      var terms = q.split(/\s+/).filter(Boolean);
      var hits = index.map(function (item) {
        var hay = (item.title + " " + item.section + " " + item.keywords + " " + item.summary).toLowerCase();
        var score = 0;
        for (var i = 0; i < terms.length; i++) {
          var t = terms[i];
          if (item.title.toLowerCase().indexOf(t) >= 0) score += 6;
          else if ((item.keywords || "").toLowerCase().indexOf(t) >= 0) score += 3;
          else if (hay.indexOf(t) >= 0) score += 1;
          else return null;
        }
        return { item: item, score: score };
      }).filter(Boolean).sort(function (a, b) { return b.score - a.score; }).slice(0, 14);

      if (!hits.length) {
        box.innerHTML = '<div class="search-empty">No guides found for "' + escapeHtml(query) + '". Try another term or open an issue on GitHub.</div>';
      } else {
        box.innerHTML = hits.map(function (h) {
          return '<a class="search-hit" href="' + escapeHtml(h.item.file) + '">' +
            '<div class="search-hit-title">' + escapeHtml(h.item.title) + '</div>' +
            '<div class="search-hit-meta">' + escapeHtml(h.item.section) + ' — ' + escapeHtml(h.item.summary) + '</div>' +
            '</a>';
        }).join("");
      }
      box.classList.add("open");
    }

    input.addEventListener("input", function () { render(input.value); });
    input.addEventListener("focus", function () { if (input.value.trim()) render(input.value); });
    document.addEventListener("click", function (e) {
      if (!box.contains(e.target) && e.target !== input) box.classList.remove("open");
    });
  }

  function initSearch() {
    bindSearch("help-search-input", "help-search-results");
    bindSearch("help-mobile-search-input", "help-mobile-search-results");
    bindSearch("help-hero-search-input", "help-hero-search-results");
    document.addEventListener("keydown", function (e) {
      if (e.key === "/" && !/INPUT|TEXTAREA/.test((document.activeElement || {}).tagName || "")) {
        var target = document.getElementById("help-search-input") || document.getElementById("help-hero-search-input");
        if (target && target.offsetParent !== null) {
          e.preventDefault();
          target.focus();
        }
      }
    });
  }

  function initDocMarkdownActions() {
    var copyBtns = document.querySelectorAll("[data-copy-docs-md]");
    var dlBtns = document.querySelectorAll("[data-download-docs-md]");

    function fetchDocs() {
      return fetch("./documentation.md", { cache: "no-store" })
        .then(function (r) {
          if (!r.ok) throw new Error("local fetch failed");
          return r.text();
        })
        .catch(function () {
          return fetch("https://raw.githubusercontent.com/frosty-sys/CHROMEonSTEROIDS/main/documentation.md", { cache: "no-store" })
            .then(function (r) {
              if (!r.ok) throw new Error("raw fetch failed");
              return r.text();
            });
        });
    }

    copyBtns.forEach(function (btn) {
      btn.addEventListener("click", function () {
        fetchDocs().then(function (md) {
          if (navigator.clipboard && navigator.clipboard.writeText) {
            return navigator.clipboard.writeText(md).then(function () {
              showToast("Copied documentation.md (" + Math.round(md.length / 1024) + " KB)");
            });
          }
          var ta = document.createElement("textarea");
          ta.value = md;
          ta.style.position = "fixed";
          ta.style.opacity = "0";
          document.body.appendChild(ta);
          ta.select();
          document.execCommand("copy");
          ta.remove();
          showToast("Copied documentation.md");
        }).catch(function () {
          showToast("Could not load documentation.md — use the raw GitHub link");
        });
      });
    });

    dlBtns.forEach(function (btn) {
      btn.addEventListener("click", function (e) {
        e.preventDefault();
        fetchDocs().then(function (md) {
          var blob = new Blob([md], { type: "text/markdown;charset=utf-8" });
          var url = URL.createObjectURL(blob);
          var a = document.createElement("a");
          a.href = url;
          a.download = "documentation.md";
          document.body.appendChild(a);
          a.click();
          a.remove();
          setTimeout(function () { URL.revokeObjectURL(url); }, 2000);
          showToast("Downloaded documentation.md");
        }).catch(function () {
          window.open("./documentation.md", "_blank", "noopener");
        });
      });
    });
  }

  document.addEventListener("DOMContentLoaded", function () {
    initTheme();
    initSidebar();
    initSearch();
    initDocMarkdownActions();
  });
})();
