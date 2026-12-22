package com.frostysys.runtime

/**
 * Idempotent, zero-dependency Spatial D-Pad Navigation JS engine for RNA TV WebView runtime.
 *
 * Features:
 * - Window guard flag (`window.__rnaSpatialV2`) preventing double injection.
 * - Modal / topmost overlay scoping (`[role="dialog"]`, `[aria-modal="true"]`, `<dialog open>`).
 * - Weighted directional bounding-box scoring with overlap bonus.
 * - Floating `pointer-events: none` focus ring overlay (`position: fixed`, zero layout shift).
 * - Throttled `MutationObserver` (250ms debounce) — zero idle polling or rAF loops.
 * - Clean IME `<input>` / `<textarea>` activation and blur (`__rnaBlurInput()`).
 * - Full `destroy()` cleanup for WebView teardown.
 */
object RnaSpatialNavScript {

    const val INJECT_SPATIAL_NAV_JS: String = """
        (function() {
            if (window.__rnaSpatialV2 && window.__rnaSpatialV2.active) {
                if (window.__rnaSpatialV2.syncRing) window.__rnaSpatialV2.syncRing();
                return 'ALREADY_INIT';
            }

            var RING_ID = '__rna_spatial_ring__';
            var STYLE_ID = '__rna_spatial_v2_style__';
            var SELECTOR = 'a[href], button:not([disabled]), input:not([type="hidden"]):not([disabled]), select:not([disabled]), textarea:not([disabled]), summary, [role="button"], [role="link"], [role="tab"], [role="menuitem"], [role="checkbox"], [role="switch"], [tabindex]:not([tabindex="-1"]), [data-rna-focusable="true"]';

            var state = {
                active: true,
                focusedEl: null,
                ringEl: null,
                observer: null,
                mutationTimer: null
            };

            function ensureStyle() {
                if (document.getElementById(STYLE_ID)) return;
                var st = document.createElement('style');
                st.id = STYLE_ID;
                st.textContent = '#' + RING_ID + ' {' +
                    'position: fixed; pointer-events: none; z-index: 2147483646;' +
                    'border: 3px solid #38BDF8; border-radius: 10px;' +
                    'box-shadow: 0 0 0 2px rgba(10,14,23,0.75), 0 0 22px rgba(56,189,248,0.8);' +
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

            function updateRing() {
                var el = state.focusedEl;
                if (!el || !document.documentElement.contains(el)) {
                    hideRing();
                    return;
                }
                var r = el.getBoundingClientRect();
                if (r.width < 2 || r.height < 2 || r.bottom < 0 || r.top > window.innerHeight || r.right < 0 || r.left > window.innerWidth) {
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

            function isVisibleInteractable(el) {
                if (!el || el.nodeType !== 1) return false;
                if (el.disabled || el.getAttribute('aria-hidden') === 'true') return false;
                var r = el.getBoundingClientRect();
                if (r.width < 8 || r.height < 8) return false;
                var st = window.getComputedStyle(el);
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

            function getCandidates() {
                var scope = findTopOverlayRoot() || document;
                var raw = scope.querySelectorAll(SELECTOR);
                var out = [];
                for (var i = 0; i < raw.length; i++) {
                    var el = raw[i];
                    if (el.id === RING_ID) continue;
                    if (isVisibleInteractable(el)) out.push(el);
                }
                return out;
            }

            function isTextInput(el) {
                if (!el) return false;
                var tag = (el.tagName || '').toUpperCase();
                if (tag === 'TEXTAREA') return true;
                if (tag === 'INPUT') {
                    var type = (el.getAttribute('type') || 'text').toLowerCase();
                    return type !== 'button' && type !== 'submit' && type !== 'checkbox' && type !== 'radio' && type !== 'range' && type !== 'color';
                }
                return !!el.isContentEditable;
            }

            function focusElement(el, shouldScroll) {
                if (!el) return;
                state.focusedEl = el;
                try {
                    if (typeof el.focus === 'function') el.focus({ preventScroll: true });
                } catch (e) {
                    if (typeof el.focus === 'function') el.focus();
                }
                if (shouldScroll && typeof el.scrollIntoView === 'function') {
                    try {
                        el.scrollIntoView({ behavior: 'auto', block: 'nearest', inline: 'nearest' });
                    } catch (e) {
                        el.scrollIntoView(false);
                    }
                }
                updateRing();
            }

            function move(dir) {
                var items = getCandidates();
                if (!items.length) {
                    if (dir === 'DOWN') window.scrollBy(0, 180);
                    else if (dir === 'UP') window.scrollBy(0, -180);
                    else if (dir === 'RIGHT') window.scrollBy(160, 0);
                    else if (dir === 'LEFT') window.scrollBy(-160, 0);
                    return 'SCROLLED';
                }

                if (!state.focusedEl || items.indexOf(state.focusedEl) === -1) {
                    var firstVisible = null;
                    for (var i = 0; i < items.length; i++) {
                        var r0 = items[i].getBoundingClientRect();
                        if (r0.top >= -4 && r0.bottom <= window.innerHeight + 4 && r0.left >= -4 && r0.right <= window.innerWidth + 4) {
                            firstVisible = items[i];
                            break;
                        }
                    }
                    focusElement(firstVisible || items[0], true);
                    return 'FOCUSED_INITIAL';
                }

                var cur = state.focusedEl.getBoundingClientRect();
                var cx = cur.left + cur.width / 2;
                var cy = cur.top + cur.height / 2;
                var best = null;
                var bestScore = Infinity;

                for (var j = 0; j < items.length; j++) {
                    var cand = items[j];
                    if (cand === state.focusedEl) continue;
                    var r = cand.getBoundingClientRect();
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
                        if (r.top < cur.bottom && r.bottom > cur.top) overlapBonus = 60;
                    } else if (dir === 'LEFT' && dx < -4) {
                        valid = true;
                        primary = -dx;
                        secondary = Math.abs(dy);
                        if (r.top < cur.bottom && r.bottom > cur.top) overlapBonus = 60;
                    } else if (dir === 'DOWN' && dy > 4) {
                        valid = true;
                        primary = dy;
                        secondary = Math.abs(dx);
                        if (r.left < cur.right && r.right > cur.left) overlapBonus = 60;
                    } else if (dir === 'UP' && dy < -4) {
                        valid = true;
                        primary = -dy;
                        secondary = Math.abs(dx);
                        if (r.left < cur.right && r.right > cur.left) overlapBonus = 60;
                    }

                    if (valid) {
                        var score = primary + secondary * 2.1 - overlapBonus;
                        if (score < bestScore) {
                            bestScore = score;
                            best = cand;
                        }
                    }
                }

                if (best) {
                    focusElement(best, true);
                    return 'FOCUSED';
                }

                if (dir === 'DOWN') window.scrollBy(0, 200);
                else if (dir === 'UP') window.scrollBy(0, -200);
                else if (dir === 'RIGHT') window.scrollBy(160, 0);
                else if (dir === 'LEFT') window.scrollBy(-160, 0);
                updateRing();
                return 'SCROLLED';
            }

            function activate() {
                var el = state.focusedEl || document.activeElement;
                if (!el || el === document.body) return 'NONE';
                try {
                    if (typeof el.focus === 'function') el.focus({ preventScroll: true });
                } catch (e) {
                    if (typeof el.focus === 'function') el.focus();
                }
                if (isTextInput(el)) {
                    updateRing();
                    return 'INPUT';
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

            function clearFocus() {
                hideRing();
                state.focusedEl = null;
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
                if (state.focusedEl) updateRing();
            }

            function onMutation() {
                if (state.mutationTimer) return;
                state.mutationTimer = window.setTimeout(function() {
                    state.mutationTimer = null;
                    if (state.focusedEl && !document.documentElement.contains(state.focusedEl)) {
                        state.focusedEl = null;
                        hideRing();
                    } else if (state.focusedEl) {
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
                state.focusedEl = null;
            }

            window.__rnaSpatialV2 = {
                active: true,
                move: move,
                activate: activate,
                clearFocus: clearFocus,
                syncRing: updateRing,
                blurInput: blurActiveInput,
                isInputFocused: isInputFocused,
                destroy: destroy
            };

            // Keep backward compatibility with legacy calls from browser/bridge helpers
            window.__rnaMoveDpad = move;
            window.__rnaActivateFocused = activate;
            window.__rnaClearFocus = clearFocus;

            return 'INIT_OK';
        })();
    """

    const val CLEAR_FOCUS_JS = "if(window.__rnaSpatialV2){window.__rnaSpatialV2.clearFocus();}else if(window.__rnaClearFocus){window.__rnaClearFocus();}"
    const val BLUR_INPUT_JS = "window.__rnaSpatialV2 ? window.__rnaSpatialV2.blurInput() : false;"
    const val DESTROY_JS = "if(window.__rnaSpatialV2){window.__rnaSpatialV2.destroy();}"

    fun moveDirJs(direction: String): String {
        val safeDir = when (direction.uppercase()) {
            "UP", "DOWN", "LEFT", "RIGHT" -> direction.uppercase()
            else -> "DOWN"
        }
        return "if(window.__rnaSpatialV2){window.__rnaSpatialV2.move('$safeDir');}else if(window.__rnaMoveDpad){window.__rnaMoveDpad('$safeDir');}"
    }

    const val ACTIVATE_FOCUSED_JS =
        "window.__rnaSpatialV2 ? window.__rnaSpatialV2.activate() : (window.__rnaActivateFocused ? window.__rnaActivateFocused() : 'NONE');"
}
