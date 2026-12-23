package com.frostysys.runtime

/**
 * Idempotent, zero-dependency Native-First + Spatial D-Pad Navigation JS engine for RNA TV WebView runtime.
 *
 * Key capabilities:
 * - Guard flag (`window.__rnaSpatialV3`) preventing double injection while keeping v2 globals compatible.
 * - Native-first dispatch: sends real cancelable `keydown`/`keyup` (`Arrow*`/`Enter`) events first so
 *   sites with native TV D-Pad navigation (YouTube TV, Jellyfin, Stremio, React carousels) work natively.
 * - Smart fallback discovery: standard controls, `[onclick]`, `[contenteditable]`, ARIA roles,
 *   media controls, open Shadow DOM trees, accessible same-origin iframes, and `cursor: pointer` tiles.
 * - Dead-zone prevention: scrolls nearest scrollable ancestor (or `window`) and focuses newly revealed
 *   elements instead of trapping focus.
 * - Returns structured status strings (`NATIVE`, `FOCUSED`, `FOCUSED_INITIAL`, `SCROLLED`, `EDGE_TOP`, `EDGE_BOTTOM`).
 * - Zero idle timers or rAF loops; clean `destroy()` teardown for low-RAM TV boxes.
 */
object RnaSpatialNavScript {

    const val ENGINE_AUTO = "AUTO"
    const val ENGINE_NATIVE = "NATIVE"
    const val ENGINE_SPATIAL = "SPATIAL"

    const val INJECT_SPATIAL_NAV_JS: String = """
        (function() {
            if (window.__rnaSpatialV3 && window.__rnaSpatialV3.active) {
                if (window.__rnaSpatialV3.syncRing) window.__rnaSpatialV3.syncRing();
                return 'ALREADY_INIT';
            }

            if (window.__rnaSpatialV2 && typeof window.__rnaSpatialV2.destroy === 'function') {
                try { window.__rnaSpatialV2.destroy(); } catch (e) {}
            }

            var RING_ID = '__rna_spatial_ring__';
            var STYLE_ID = '__rna_spatial_v3_style__';
            var BASE_SELECTOR = [
                'a[href]',
                'button:not([disabled])',
                'input:not([type="hidden"]):not([disabled])',
                'select:not([disabled])',
                'textarea:not([disabled])',
                'summary',
                'video[controls]',
                'audio[controls]',
                '[onclick]',
                '[contenteditable="true"]',
                '[contenteditable=""]',
                '[tabindex]:not([tabindex="-1"])',
                '[role="button"]',
                '[role="link"]',
                '[role="tab"]',
                '[role="menuitem"]',
                '[role="menuitemcheckbox"]',
                '[role="menuitemradio"]',
                '[role="checkbox"]',
                '[role="radio"]',
                '[role="switch"]',
                '[role="option"]',
                '[role="listitem"]',
                '[role="gridcell"]',
                '[role="slider"]',
                '[role="combobox"]',
                '[role="textbox"]',
                '[role="searchbox"]',
                '[role="treeitem"]',
                '[data-rna-focusable="true"]'
            ].join(',');

            var KEY_MAP = {
                UP: { key: 'ArrowUp', code: 'ArrowUp', keyCode: 38 },
                DOWN: { key: 'ArrowDown', code: 'ArrowDown', keyCode: 40 },
                LEFT: { key: 'ArrowLeft', code: 'ArrowLeft', keyCode: 37 },
                RIGHT: { key: 'ArrowRight', code: 'ArrowRight', keyCode: 39 }
            };

            var state = {
                active: true,
                engineMode: window.__rnaPreferredDpadEngine || 'AUTO',
                focusedEl: null,
                ringEl: null,
                observer: null,
                mutationTimer: null,
                usingNativeFocus: false
            };

            function ensureStyle() {
                if (document.getElementById(STYLE_ID)) return;
                var st = document.createElement('style');
                st.id = STYLE_ID;
                st.textContent = '#' + RING_ID + ' {' +
                    'position: fixed; pointer-events: none; z-index: 2147483646;' +
                    'border: 3px solid #38BDF8; border-radius: 10px;' +
                    'box-shadow: 0 0 0 2px rgba(10,14,23,0.78), 0 0 20px rgba(56,189,248,0.78);' +
                    'box-sizing: border-box; display: none; transition: none;' +
                    '}';
                (document.head || document.documentElement).appendChild(st);
            }

            function ensureRing() {
                if (state.ringEl && document.documentElement.contains(state.ringEl)) return state.ringEl;
                ensureStyle();
                var ring = document.createElement('div');
                ring.id = RING_ID;
                ring.setAttribute('aria-hidden', 'true');
                (document.body || document.documentElement).appendChild(ring);
                state.ringEl = ring;
                return ring;
            }

            function hideRing() {
                if (state.ringEl) state.ringEl.style.display = 'none';
            }

            function setFocusedEl(el) {
                state.focusedEl = el;
                window.__rnaFocusedEl = el;
            }

            function updateRing() {
                if (state.usingNativeFocus) {
                    hideRing();
                    return;
                }
                var el = state.focusedEl;
                if (!el || !document.documentElement.contains(el)) {
                    hideRing();
                    return;
                }
                var r = el.getBoundingClientRect();
                if (r.width < 2 || r.height < 2 || r.bottom < -4 || r.top > window.innerHeight + 4 || r.right < -4 || r.left > window.innerWidth + 4) {
                    hideRing();
                    return;
                }
                var ring = ensureRing();
                var pad = 4;
                ring.style.display = 'block';
                ring.style.left = Math.max(0, r.left - pad) + 'px';
                ring.style.top = Math.max(0, r.top - pad) + 'px';
                ring.style.width = Math.min(window.innerWidth, r.width + pad * 2) + 'px';
                ring.style.height = Math.min(window.innerHeight, r.height + pad * 2) + 'px';
            }

            function isTextInput(el) {
                if (!el) return false;
                var tag = (el.tagName || '').toUpperCase();
                if (tag === 'TEXTAREA') return true;
                if (tag === 'INPUT') {
                    var type = (el.getAttribute('type') || 'text').toLowerCase();
                    return ['button','submit','reset','checkbox','radio','file','image','range','color','hidden'].indexOf(type) === -1;
                }
                return !!el.isContentEditable;
            }

            function isVisibleInteractable(el, win) {
                if (!el || el.nodeType !== 1) return false;
                if (el.id === RING_ID) return false;
                if (el.disabled || el.getAttribute('aria-hidden') === 'true') return false;
                if (el.hasAttribute('inert')) return false;
                var r = el.getBoundingClientRect();
                if (r.width < 8 || r.height < 8) return false;
                var w = win || window;
                var st = w.getComputedStyle(el);
                if (!st) return false;
                if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0) return false;
                if (st.pointerEvents === 'none') return false;
                return true;
            }

            function findTopOverlayRoot() {
                var modals = document.querySelectorAll('dialog[open], [role="dialog"][aria-modal="true"], [role="alertdialog"], .modal.show, .modal[aria-hidden="false"]');
                var top = null;
                var topZ = -1;
                for (var i = 0; i < modals.length; i++) {
                    var m = modals[i];
                    var r = m.getBoundingClientRect();
                    if (r.width < 40 || r.height < 40) continue;
                    var st = window.getComputedStyle(m);
                    if (st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0) continue;
                    var z = parseInt(st.zIndex, 10);
                    if (isNaN(z)) z = 0;
                    if (z >= topZ) {
                        topZ = z;
                        top = m;
                    }
                }
                return top;
            }

            function collectFromRoot(root, win, out, seen, budget) {
                if (!root || budget.left <= 0) return;
                var raw;
                try {
                    raw = root.querySelectorAll(BASE_SELECTOR);
                } catch (e) {
                    return;
                }
                for (var i = 0; i < raw.length && budget.left > 0; i++) {
                    var el = raw[i];
                    if (seen.has(el)) continue;
                    if (isVisibleInteractable(el, win)) {
                        seen.add(el);
                        out.push(el);
                        budget.left--;
                    }
                }

                // Walk open shadow roots and discover pointer-cursor custom cards (bounded for low-RAM TVs)
                var all;
                try {
                    all = root.querySelectorAll('*');
                } catch (e2) {
                    return;
                }
                var maxScan = Math.min(all.length, 2200);
                var vw = win.innerWidth || 1280;
                var vh = win.innerHeight || 720;
                for (var j = 0; j < maxScan && budget.left > 0; j++) {
                    var node = all[j];
                    if (node.shadowRoot) {
                        collectFromRoot(node.shadowRoot, win, out, seen, budget);
                    }
                    var tag = (node.tagName || '').toUpperCase();
                    if (tag === 'IFRAME' || tag === 'FRAME') {
                        try {
                            var fd = node.contentDocument;
                            if (fd && fd.body) {
                                collectFromRoot(fd, node.contentWindow || win, out, seen, budget);
                            }
                        } catch (crossOriginErr) {}
                        continue;
                    }
                    if (!seen.has(node) && (tag === 'DIV' || tag === 'SPAN' || tag === 'LI' || tag === 'ARTICLE' || tag === 'SECTION' || tag === 'IMG')) {
                        var rect = node.getBoundingClientRect();
                        if (rect.width >= 24 && rect.height >= 20 && rect.width * rect.height < vw * vh * 0.72) {
                            var st = win.getComputedStyle(node);
                            if (st && st.cursor === 'pointer' && st.display !== 'none' && st.visibility !== 'hidden' && st.pointerEvents !== 'none' && parseFloat(st.opacity) !== 0) {
                                var parentHit = node.parentElement && seen.has(node.parentElement);
                                if (!parentHit) {
                                    seen.add(node);
                                    out.push(node);
                                    budget.left--;
                                }
                            }
                        }
                    }
                }
            }

            function getCandidates() {
                var scope = findTopOverlayRoot() || document;
                var out = [];
                var seen = new Set();
                collectFromRoot(scope, window, out, seen, { left: 600 });
                return out;
            }

            function getEffectiveRect(el) {
                var r = el.getBoundingClientRect();
                var doc = el.ownerDocument;
                if (doc && doc !== document) {
                    var iframes = document.querySelectorAll('iframe, frame');
                    for (var i = 0; i < iframes.length; i++) {
                        try {
                            if (iframes[i].contentDocument === doc) {
                                var fr = iframes[i].getBoundingClientRect();
                                return {
                                    left: r.left + fr.left,
                                    top: r.top + fr.top,
                                    right: r.right + fr.left,
                                    bottom: r.bottom + fr.top,
                                    width: r.width,
                                    height: r.height
                                };
                            }
                        } catch (e) {}
                    }
                }
                return r;
            }

            function focusElement(el, shouldScroll) {
                if (!el) return;
                state.usingNativeFocus = false;
                setFocusedEl(el);
                try {
                    if (typeof el.focus === 'function') el.focus({ preventScroll: true });
                } catch (e) {
                    try { if (typeof el.focus === 'function') el.focus(); } catch (e2) {}
                }
                if (shouldScroll && typeof el.scrollIntoView === 'function') {
                    try {
                        el.scrollIntoView({ behavior: 'auto', block: 'center', inline: 'center' });
                    } catch (e) {
                        try { el.scrollIntoView(false); } catch (e2) {}
                    }
                }
                updateRing();
            }

            function dispatchNativeArrow(dir) {
                var spec = KEY_MAP[dir];
                if (!spec) return false;
                var target = state.focusedEl || document.activeElement || document.body || document.documentElement;
                if (!target) return false;
                var prevActive = document.activeElement;
                var scroller = document.scrollingElement || document.documentElement || document.body;
                var prevTop = scroller ? scroller.scrollTop : window.scrollY;
                var prevLeft = scroller ? scroller.scrollLeft : window.scrollX;

                var evInit = {
                    key: spec.key,
                    code: spec.code,
                    keyCode: spec.keyCode,
                    which: spec.keyCode,
                    bubbles: true,
                    cancelable: true,
                    composed: true
                };
                var downEv;
                var upEv;
                try {
                    downEv = new KeyboardEvent('keydown', evInit);
                    upEv = new KeyboardEvent('keyup', evInit);
                    Object.defineProperty(downEv, 'keyCode', { get: function() { return spec.keyCode; } });
                    Object.defineProperty(downEv, 'which', { get: function() { return spec.keyCode; } });
                    Object.defineProperty(upEv, 'keyCode', { get: function() { return spec.keyCode; } });
                    Object.defineProperty(upEv, 'which', { get: function() { return spec.keyCode; } });
                } catch (e) {
                    return false;
                }

                var notCancelled = target.dispatchEvent(downEv);
                try { target.dispatchEvent(upEv); } catch (e2) {}

                var newActive = document.activeElement;
                var newTop = scroller ? scroller.scrollTop : window.scrollY;
                var newLeft = scroller ? scroller.scrollLeft : window.scrollX;

                var siteMovedFocus = (newActive && newActive !== prevActive && newActive !== document.body && newActive !== document.documentElement);
                var siteScrolled = (Math.abs(newTop - prevTop) > 2 || Math.abs(newLeft - prevLeft) > 2);
                if (!notCancelled || siteMovedFocus || siteScrolled) {
                    if (siteMovedFocus) {
                        setFocusedEl(newActive);
                    }
                    state.usingNativeFocus = true;
                    hideRing();
                    return true;
                }
                return false;
            }

            function canScrollEl(el, dir) {
                if (!el || el === document || el.nodeType !== 1) return false;
                var st = window.getComputedStyle(el);
                if (!st) return false;
                if (dir === 'DOWN') {
                    return (st.overflowY === 'auto' || st.overflowY === 'scroll' || st.overflowY === 'overlay') &&
                           (el.scrollTop + el.clientHeight < el.scrollHeight - 4);
                }
                if (dir === 'UP') {
                    return (st.overflowY === 'auto' || st.overflowY === 'scroll' || st.overflowY === 'overlay') &&
                           (el.scrollTop > 4);
                }
                if (dir === 'RIGHT') {
                    return (st.overflowX === 'auto' || st.overflowX === 'scroll' || st.overflowX === 'overlay') &&
                           (el.scrollLeft + el.clientWidth < el.scrollWidth - 4);
                }
                if (dir === 'LEFT') {
                    return (st.overflowX === 'auto' || st.overflowX === 'scroll' || st.overflowX === 'overlay') &&
                           (el.scrollLeft > 4);
                }
                return false;
            }

            function scrollNearestContainer(dir) {
                var node = state.focusedEl || document.activeElement;
                while (node && node !== document.body && node !== document.documentElement) {
                    if (canScrollEl(node, dir)) {
                        var amtY = Math.max(180, Math.round(node.clientHeight * 0.48));
                        var amtX = Math.max(180, Math.round(node.clientWidth * 0.48));
                        if (dir === 'DOWN') node.scrollTop += amtY;
                        else if (dir === 'UP') node.scrollTop -= amtY;
                        else if (dir === 'RIGHT') node.scrollLeft += amtX;
                        else if (dir === 'LEFT') node.scrollLeft -= amtX;
                        return 'CONTAINER';
                    }
                    node = node.parentElement;
                }

                var root = document.scrollingElement || document.documentElement || document.body;
                var stepY = Math.max(220, Math.round(window.innerHeight * 0.45));
                var stepX = Math.max(200, Math.round(window.innerWidth * 0.40));
                if (dir === 'DOWN') {
                    if (root && root.scrollTop + window.innerHeight >= root.scrollHeight - 4) return 'EDGE_BOTTOM';
                    window.scrollBy(0, stepY);
                    return 'WINDOW';
                }
                if (dir === 'UP') {
                    if (window.scrollY <= 4 && (!root || root.scrollTop <= 4)) return 'EDGE_TOP';
                    window.scrollBy(0, -stepY);
                    return 'WINDOW';
                }
                if (dir === 'RIGHT') {
                    if (root && root.scrollLeft + window.innerWidth >= root.scrollWidth - 4) return 'EDGE_RIGHT';
                    window.scrollBy(stepX, 0);
                    return 'WINDOW';
                }
                if (dir === 'LEFT') {
                    if (window.scrollX <= 4 && (!root || root.scrollLeft <= 4)) return 'EDGE_LEFT';
                    window.scrollBy(-stepX, 0);
                    return 'WINDOW';
                }
                return 'NONE';
            }

            function pickBestCandidate(dir, items, cur) {
                var cx = cur.left + cur.width / 2;
                var cy = cur.top + cur.height / 2;
                var best = null;
                var bestScore = Infinity;

                for (var j = 0; j < items.length; j++) {
                    var cand = items[j];
                    if (cand === state.focusedEl) continue;
                    var r = getEffectiveRect(cand);
                    var ex = r.left + r.width / 2;
                    var ey = r.top + r.height / 2;
                    var dx = ex - cx;
                    var dy = ey - cy;

                    var valid = false;
                    var primary = 0;
                    var secondary = 0;
                    var overlapBonus = 0;

                    if (dir === 'RIGHT' && dx > 4) {
                        valid = true;
                        primary = dx;
                        secondary = Math.abs(dy);
                        if (r.top < cur.bottom && r.bottom > cur.top) overlapBonus = 80;
                    } else if (dir === 'LEFT' && dx < -4) {
                        valid = true;
                        primary = -dx;
                        secondary = Math.abs(dy);
                        if (r.top < cur.bottom && r.bottom > cur.top) overlapBonus = 80;
                    } else if (dir === 'DOWN' && dy > 4) {
                        valid = true;
                        primary = dy;
                        secondary = Math.abs(dx);
                        if (r.left < cur.right && r.right > cur.left) overlapBonus = 80;
                    } else if (dir === 'UP' && dy < -4) {
                        valid = true;
                        primary = -dy;
                        secondary = Math.abs(dx);
                        if (r.left < cur.right && r.right > cur.left) overlapBonus = 80;
                    }

                    if (valid) {
                        var score = primary + secondary * 2.0 - overlapBonus;
                        if (score < bestScore) {
                            bestScore = score;
                            best = cand;
                        }
                    }
                }
                return { el: best, score: bestScore };
            }

            function move(dir) {
                var active = document.activeElement;
                if (isTextInput(active) && (dir === 'LEFT' || dir === 'RIGHT')) {
                    return 'NATIVE';
                }

                // 1. Native-first dispatch for AUTO and NATIVE engine modes
                if (state.engineMode === 'NATIVE' || state.engineMode === 'AUTO') {
                    var handled = dispatchNativeArrow(dir);
                    if (handled || state.engineMode === 'NATIVE') {
                        return 'NATIVE';
                    }
                }

                // 2. Enhanced Spatial Navigation fallback
                var items = getCandidates();
                if (!items.length) {
                    var sOnly = scrollNearestContainer(dir);
                    return (sOnly.indexOf('EDGE_') === 0) ? sOnly : 'SCROLLED';
                }

                if (!state.focusedEl || items.indexOf(state.focusedEl) === -1) {
                    var firstVisible = null;
                    for (var i = 0; i < items.length; i++) {
                        var r0 = getEffectiveRect(items[i]);
                        if (r0.top >= -4 && r0.bottom <= window.innerHeight + 4 && r0.left >= -4 && r0.right <= window.innerWidth + 4) {
                            firstVisible = items[i];
                            break;
                        }
                    }
                    focusElement(firstVisible || items[0], true);
                    return 'FOCUSED_INITIAL';
                }

                var cur = getEffectiveRect(state.focusedEl);
                var result = pickBestCandidate(dir, items, cur);

                // If candidate is far off-screen vertically/horizontally, scroll first so viewport tracks smoothly
                if (result.el) {
                    var br = getEffectiveRect(result.el);
                    var farDown = dir === 'DOWN' && br.top > window.innerHeight * 1.4;
                    var farUp = dir === 'UP' && br.bottom < -window.innerHeight * 0.4;
                    if (farDown || farUp) {
                        var sc = scrollNearestContainer(dir);
                        if (sc === 'WINDOW' || sc === 'CONTAINER') {
                            updateRing();
                            return 'SCROLLED';
                        }
                    }
                    focusElement(result.el, true);
                    return 'FOCUSED';
                }

                // No candidate found in this direction -> scroll nearest container or window
                var scrollOutcome = scrollNearestContainer(dir);
                if (scrollOutcome.indexOf('EDGE_') === 0) {
                    return scrollOutcome;
                }
                // After scrolling, focus a newly revealed element in that direction if available
                var afterItems = getCandidates();
                var afterBest = pickBestCandidate(dir, afterItems, getEffectiveRect(state.focusedEl));
                if (afterBest.el) {
                    var ar = getEffectiveRect(afterBest.el);
                    if (ar.bottom > 0 && ar.top < window.innerHeight && ar.right > 0 && ar.left < window.innerWidth) {
                        focusElement(afterBest.el, false);
                        return 'FOCUSED';
                    }
                }
                updateRing();
                return 'SCROLLED';
            }

            function activate() {
                var el = state.focusedEl || document.activeElement;
                if (!el || el === document.body || el === document.documentElement) return 'NONE';
                try {
                    if (typeof el.focus === 'function') el.focus({ preventScroll: true });
                } catch (e) {
                    try { if (typeof el.focus === 'function') el.focus(); } catch (e2) {}
                }
                if (isTextInput(el)) {
                    updateRing();
                    return 'INPUT';
                }

                // Let native Enter listeners run first in AUTO/NATIVE modes
                if (state.engineMode === 'NATIVE' || state.engineMode === 'AUTO') {
                    try {
                        var enterInit = { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true, composed: true };
                        var enterDown = new KeyboardEvent('keydown', enterInit);
                        Object.defineProperty(enterDown, 'keyCode', { get: function() { return 13; } });
                        Object.defineProperty(enterDown, 'which', { get: function() { return 13; } });
                        var notCancelled = el.dispatchEvent(enterDown);
                        if (!notCancelled) {
                            el.dispatchEvent(new KeyboardEvent('keyup', enterInit));
                            return 'CLICKED';
                        }
                    } catch (e) {}
                }

                try {
                    if (typeof el.click === 'function') {
                        el.click();
                    } else {
                        el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
                    }
                } catch (e) {
                    console.warn('[RNA SpatialNav] activate failed:', e && e.message);
                }
                updateRing();
                return 'CLICKED';
            }

            function setEngineMode(mode) {
                var m = String(mode || 'AUTO').toUpperCase();
                if (m !== 'AUTO' && m !== 'NATIVE' && m !== 'SPATIAL') m = 'AUTO';
                state.engineMode = m;
                window.__rnaPreferredDpadEngine = m;
                if (m === 'NATIVE') {
                    state.usingNativeFocus = true;
                    hideRing();
                } else {
                    state.usingNativeFocus = false;
                    updateRing();
                }
                return m;
            }

            function clearFocus() {
                hideRing();
                state.usingNativeFocus = false;
                setFocusedEl(null);
            }

            function blurActiveInput() {
                var active = document.activeElement;
                if (isTextInput(active)) {
                    if (typeof active.blur === 'function') {
                        active.blur();
                    }
                    return true;
                }
                return false;
            }

            function isInputFocused() {
                return isTextInput(document.activeElement);
            }

            function handleScrollOrResize() {
                if (state.focusedEl && !state.usingNativeFocus) updateRing();
            }

            function onMutation() {
                if (state.mutationTimer) return;
                state.mutationTimer = window.setTimeout(function() {
                    state.mutationTimer = null;
                    if (state.focusedEl && !document.documentElement.contains(state.focusedEl)) {
                        setFocusedEl(null);
                        hideRing();
                    } else if (state.focusedEl && !state.usingNativeFocus) {
                        updateRing();
                    }
                }, 250);
            }

            window.addEventListener('scroll', handleScrollOrResize, { passive: true, capture: true });
            window.addEventListener('resize', handleScrollOrResize, { passive: true });

            if (typeof MutationObserver !== 'undefined' && document.body) {
                state.observer = new MutationObserver(onMutation);
                state.observer.observe(document.body, { childList: true, subtree: true, attributes: false });
            }

            function destroy() {
                state.active = false;
                if (state.observer) { state.observer.disconnect(); state.observer = null; }
                if (state.mutationTimer) { clearTimeout(state.mutationTimer); state.mutationTimer = null; }
                window.removeEventListener('scroll', handleScrollOrResize, { capture: true });
                window.removeEventListener('resize', handleScrollOrResize);
                if (state.ringEl && state.ringEl.parentNode) state.ringEl.parentNode.removeChild(state.ringEl);
                state.ringEl = null;
                setFocusedEl(null);
            }

            var api = {
                active: true,
                move: move,
                activate: activate,
                setEngineMode: setEngineMode,
                clearFocus: clearFocus,
                syncRing: updateRing,
                blurInput: blurActiveInput,
                isInputFocused: isInputFocused,
                destroy: destroy
            };

            window.__rnaSpatialV3 = api;
            window.__rnaSpatialV2 = api;
            window.__rnaMoveDpad = move;
            window.__rnaActivateFocused = activate;
            window.__rnaClearFocus = clearFocus;

            return 'INIT_OK';
        })();
    """

    const val CLEAR_FOCUS_JS =
        "if(window.__rnaSpatialV3){window.__rnaSpatialV3.clearFocus();}else if(window.__rnaClearFocus){window.__rnaClearFocus();}"
    const val BLUR_INPUT_JS =
        "window.__rnaSpatialV3 ? window.__rnaSpatialV3.blurInput() : false;"
    const val DESTROY_JS =
        "if(window.__rnaSpatialV3){window.__rnaSpatialV3.destroy();}else if(window.__rnaSpatialV2){window.__rnaSpatialV2.destroy();}"

    fun setEngineModeJs(engineMode: String): String {
        val safe = when (engineMode.uppercase()) {
            ENGINE_NATIVE, ENGINE_SPATIAL, ENGINE_AUTO -> engineMode.uppercase()
            else -> ENGINE_AUTO
        }
        return "window.__rnaPreferredDpadEngine='$safe';if(window.__rnaSpatialV3){window.__rnaSpatialV3.setEngineMode('$safe');}"
    }

    fun moveDirJs(direction: String): String {
        val safeDir = when (direction.uppercase()) {
            "UP", "DOWN", "LEFT", "RIGHT" -> direction.uppercase()
            else -> "DOWN"
        }
        return "if(window.__rnaSpatialV3){window.__rnaSpatialV3.move('$safeDir');}else if(window.__rnaMoveDpad){window.__rnaMoveDpad('$safeDir');}else{'EDGE_TOP';}"
    }

    const val ACTIVATE_FOCUSED_JS =
        "window.__rnaSpatialV3 ? window.__rnaSpatialV3.activate() : (window.__rnaActivateFocused ? window.__rnaActivateFocused() : 'NONE');"
}
