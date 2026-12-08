/*
 * OpenHamClock TV remote helper — added to the page by the Android app on TVs only.
 *
 * On a TV, the remote's arrows move between items on the page. Some items (the map, sliders)
 * keep the arrows for themselves, so the remote used to get stuck on them. Here:
 *   - Arrows pass over those items instead of being kept by them.
 *   - OK on the map (or a slider) "enters" it: arrows then move the map / the slider.
 *     BACK leaves again. (BACK is sent here by the app: window.__ohcTv.back()).
 *   - OK again on the entered map starts DX mode: a crosshair the arrows move; OK or BACK
 *     sets the DX target there (like clicking the map) and goes back to moving the map.
 *   - BACK also closes OpenHamClock's own windows (Settings etc.) by sending Escape.
 *   - A bright outline shows which item the remote is on.
 */
(function () {
  if (window.__ohcTv) return;

  var ARROWS = { ArrowUp: 1, ArrowDown: 1, ArrowLeft: 1, ArrowRight: 1 };
  var active = null; // the map/slider currently "entered", or null

  // Items that keep the arrow keys for themselves.
  function trapOf(el) {
    if (!el || !el.closest) return null;
    var map = el.closest('.leaflet-container');
    if (map && (el === map || el.closest('.leaflet-pane'))) return map;
    if (el.matches && el.matches('input[type=range]')) return el;
    return null;
  }

  // ---- Outline + hint banner --------------------------------------------------------------
  var style = document.createElement('style');
  style.textContent =
    ':focus { outline: 3px solid #f2a900 !important; outline-offset: 2px !important; }' +
    '#ohc-tv-frame { position: fixed; z-index: 2147483646; pointer-events: none; display: none;' +
    ' box-sizing: border-box; border: 4px solid #f2a900; border-radius: 4px; }' +
    '#ohc-tv-frame.on { border-color: #00e5ff; box-shadow: 0 0 0 3px rgba(0,229,255,0.35); }' +
    '#ohc-tv-hint { position: fixed; left: 50%; bottom: 24px; transform: translateX(-50%);' +
    ' z-index: 2147483647; background: rgba(10,14,20,0.92); color: #e8edf3; border: 2px solid #00e5ff;' +
    ' border-radius: 10px; padding: 10px 18px; font: 600 16px/1.3 system-ui, sans-serif;' +
    ' pointer-events: none; display: none; white-space: nowrap; }' +
    '#ohc-tv-tip { position: fixed; z-index: 2147483647; background: rgba(10,14,20,0.92); color: #f2a900;' +
    ' border: 1px solid #f2a900; border-radius: 8px; padding: 4px 10px; font: 600 13px/1.3 system-ui, sans-serif;' +
    ' pointer-events: none; display: none; white-space: nowrap; }' +
    '#ohc-tv-cross { position: fixed; z-index: 2147483647; width: 36px; height: 36px; margin: -18px 0 0 -18px;' +
    ' border: 3px solid #ff3b30; border-radius: 50%; box-shadow: 0 0 0 2px rgba(0,0,0,0.6), 0 0 12px #ff3b30;' +
    ' pointer-events: none; display: none; box-sizing: border-box; }' +
    '#ohc-tv-cross::before, #ohc-tv-cross::after { content: ""; position: absolute; background: #ff3b30; }' +
    '#ohc-tv-cross::before { left: 50%; top: -12px; bottom: -12px; width: 2px; margin-left: -1px; }' +
    '#ohc-tv-cross::after { top: 50%; left: -12px; right: -12px; height: 2px; margin-top: -1px; }' +
    '#ohc-tv-cross span { position: absolute; left: 50%; top: -34px; transform: translateX(-50%);' +
    ' background: #ff3b30; color: #fff; font: 700 12px/1 system-ui, sans-serif; padding: 3px 6px; border-radius: 4px; }';
  document.head.appendChild(style);

  var hint = document.createElement('div');
  hint.id = 'ohc-tv-hint';
  var tip = document.createElement('div');
  tip.id = 'ohc-tv-tip';
  // The map's own layers cover a normal outline, so the map gets a frame drawn on top.
  var frame = document.createElement('div');
  frame.id = 'ohc-tv-frame';
  var framed = null;
  var cross = document.createElement('div');
  cross.id = 'ohc-tv-cross';
  cross.innerHTML = '<span>DX</span>';
  function placeFrame() {
    if (!framed || !document.contains(framed)) { frame.style.display = 'none'; framed = null; return; }
    var r = framed.getBoundingClientRect();
    frame.style.left = r.left + 'px';
    frame.style.top = r.top + 'px';
    frame.style.width = r.width + 'px';
    frame.style.height = r.height + 'px';
    frame.style.display = 'block';
    frame.classList.toggle('on', framed === active);
  }
  function setFrame(el) { framed = el; placeFrame(); }
  window.addEventListener('resize', placeFrame);
  function addBanners() {
    if (document.body && !hint.parentNode) {
      document.body.appendChild(hint);
      document.body.appendChild(tip);
      document.body.appendChild(frame);
      document.body.appendChild(cross);
    }
  }
  addBanners();

  function showTip(el) {
    // Small "Press OK to move the map" label on a map/slider the remote is resting on.
    if (!el || active) { tip.style.display = 'none'; return; }
    var r = el.getBoundingClientRect();
    tip.textContent = el.classList.contains('leaflet-container')
      ? 'Press OK to move the map' : 'Press OK to change';
    tip.style.left = Math.max(4, r.left + 8) + 'px';
    tip.style.top = Math.max(4, r.top + 8) + 'px';
    tip.style.display = 'block';
  }

  function enter(el) {
    active = el;
    el.classList.add('ohc-tv-active');
    tip.style.display = 'none';
    hint.textContent = el.classList.contains('leaflet-container')
      ? 'Map: arrows move the map  ·  OK = move the DX marker  ·  BACK to leave'
      : 'Arrows change the value  ·  OK or BACK to leave';
    addBanners();
    hint.style.display = 'block';
    setFrame(el);
  }

  function leave() {
    if (!active) return false;
    dx = null;
    cross.style.display = 'none';
    var el = active;
    active = null;
    el.classList.remove('ohc-tv-active');
    hint.style.display = 'none';
    if (el.focus) el.focus({ preventScroll: true });
    showTip(el);
    setFrame(el);
    return true;
  }



  // ---- DX mode: move a crosshair and set the DX target there ------------------------------
  var dx = null; // {x, y} while DX mode is on

  function dxLocked() {
    var b = document.querySelector('button[title*="DX position" i], button[aria-label*="DX position" i]');
    var t = b ? (b.title || b.getAttribute('aria-label') || '') : '';
    return /unlock/i.test(t);
  }

  function dxMarkerPoint(map) {
    var m = map.getBoundingClientRect();
    var icons = map.querySelectorAll('.leaflet-marker-icon');
    for (var i = 0; i < icons.length; i++) {
      if (icons[i].textContent.trim() !== 'DX') continue;
      var r = icons[i].getBoundingClientRect();
      var x = r.left + r.width / 2, y = r.top + r.height / 2;
      if (x > m.left + 10 && x < m.right - 10 && y > m.top + 10 && y < m.bottom - 10) return { x: x, y: y };
    }
    return { x: m.left + m.width / 2, y: m.top + m.height / 2 };
  }

  function placeCross() {
    cross.style.left = dx.x + 'px';
    cross.style.top = dx.y + 'px';
    cross.style.display = 'block';
  }

  function startDx() {
    dx = dxMarkerPoint(active);
    addBanners();
    placeCross();
    hint.textContent = dxLocked()
      ? 'DX is locked (lock button in the DX panel) — unlock it to move DX  ·  BACK to cancel'
      : 'DX: arrows move the marker  ·  OK or BACK to set DX here';
  }

  // Sends an arrow key to the map itself so Leaflet scrolls it (the crosshair stays put).
  function panMap(key) {
    var codes = { ArrowLeft: 37, ArrowUp: 38, ArrowRight: 39, ArrowDown: 40 };
    var ev = new KeyboardEvent('keydown', { key: key, code: key, keyCode: codes[key], which: codes[key], bubbles: true, cancelable: true });
    ev.__ohcTv = true;
    document.dispatchEvent(ev);
  }

  function moveDx(key, fast) {
    var step = fast ? 16 : 5, edge = 24;
    var m = active.getBoundingClientRect();
    var x = dx.x, y = dx.y;
    if (key === 'ArrowLeft') x -= step; else if (key === 'ArrowRight') x += step;
    else if (key === 'ArrowUp') y -= step; else y += step;
    if (x < m.left + edge || x > m.right - edge || y < m.top + edge || y > m.bottom - edge) {
      panMap(key); // at the edge: scroll the map instead
      return;
    }
    dx.x = x; dx.y = y;
    placeCross();
  }

  // Sets DX at the crosshair, the same way a click on the map does, then back to map mode.
  function setDx() {
    var map = active, p = dx;
    dx = null;
    cross.style.display = 'none';
    if (map && p && !dxLocked()) {
      var o = { bubbles: true, cancelable: true, clientX: p.x, clientY: p.y, button: 0, view: window };
      map.dispatchEvent(new MouseEvent('mousedown', o));
      map.dispatchEvent(new MouseEvent('mouseup', o));
      map.dispatchEvent(new MouseEvent('click', o));
    }
    if (map) enter(map);
  }

  // ---- OpenHamClock's own windows (Settings and the like) ----------------------------------
  // A window is a large fixed box drawn above the page, found under the middle of the screen.
  function openWindow() {
    var pts = [[0.5, 0.5], [0.5, 0.25]];
    for (var i = 0; i < pts.length; i++) {
      var el = document.elementFromPoint(innerWidth * pts[i][0], innerHeight * pts[i][1]);
      while (el && el !== document.body && el !== document.documentElement) {
        var cs = getComputedStyle(el);
        if (cs.position === 'fixed' && parseInt(cs.zIndex, 10) >= 100) {
          var r = el.getBoundingClientRect();
          if (r.width * r.height > innerWidth * innerHeight * 0.2) return el;
        }
        el = el.parentElement;
      }
    }
    return null;
  }

  var lastWindow = null, windowTries = 0;
  function closeWindow(w) {
    windowTries = (w === lastWindow) ? windowTries + 1 : 1;
    lastWindow = w;
    if (windowTries === 1) {
      // Escape, as on a PC keyboard.
      var t = document.activeElement || document.body;
      ['keydown', 'keyup'].forEach(function (type) {
        var ev = new KeyboardEvent(type, { key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true, cancelable: true });
        ev.__ohcTv = true;
        t.dispatchEvent(ev);
      });
      return true;
    }
    if (windowTries === 2) {
      // Escape didn't close it: press its close / cancel button.
      var bs = w.querySelectorAll('button, [role="button"]');
      for (var i = 0; i < bs.length; i++) {
        var label = (bs[i].getAttribute('aria-label') || bs[i].title || bs[i].innerText || '').trim();
        if (/^(×|✕|✖|x|close|cancel|done)$/i.test(label) || /close/i.test(bs[i].getAttribute('aria-label') || '')) {
          bs[i].click();
          return true;
        }
      }
    }
    return false; // give up: the app shows its own menu
  }

  // Hide the map frame / tip when a window covers the map or the remote moved elsewhere.
  setInterval(function () {
    if (!framed) return;
    var covered = !!openWindow();
    if (covered || (!active && document.activeElement !== framed)) {
      frame.style.display = 'none';
      tip.style.display = 'none';
    } else {
      placeFrame();
    }
  }, 300);

  // ---- Moving around the map ourselves ----------------------------------------------------
  // The browser's own arrow navigation steps through every spot marker on the map and skips
  // the buttons drawn on top of it, so around the map we pick the next item ourselves:
  //   from the map itself  -> the nearest button on/around the map in that direction
  //   from a map button    -> the next button, the map itself, or on out to the next panel
  var FOCUSABLE = 'a[href], button, input, select, textarea, summary, [role="button"], [tabindex]:not([tabindex="-1"])';

  function mapOf(el) { return el && el.closest ? el.closest('.leaflet-container') : null; }
  function inPane(el) { return !!(el && el.closest && el.closest('.leaflet-pane')); } // markers, lines
  function maps() { return document.querySelectorAll('.leaflet-container'); }

  // A button drawn on top of a map without being part of it (zoom, Flat/3D, Legend...).
  function overMap(el) {
    if (!el || !el.getBoundingClientRect || mapOf(el)) return null;
    var r = el.getBoundingClientRect(), cx = r.left + r.width / 2, cy = r.top + r.height / 2;
    var ms = maps();
    for (var i = 0; i < ms.length; i++) {
      var m = ms[i].getBoundingClientRect();
      if (cx > m.left && cx < m.right && cy > m.top && cy < m.bottom) return ms[i];
    }
    return null;
  }

  function usable(el) {
    if (el.disabled) return false;
    var r = el.getBoundingClientRect();
    if (r.width < 2 || r.height < 2) return false;
    if (r.right < 0 || r.bottom < 0 || r.left > innerWidth || r.top > innerHeight) return false;
    var cs = getComputedStyle(el);
    return cs.visibility !== 'hidden' && cs.display !== 'none';
  }

  function centerRect(el) {
    var c = el.getBoundingClientRect();
    var x = c.left + c.width / 2, y = c.top + c.height / 2;
    return { left: x - 1, right: x + 1, top: y - 1, bottom: y + 1, width: 2, height: 2 };
  }

  function pick(o, dir, skip, only) {
    var ocx = o.left + o.width / 2, ocy = o.top + o.height / 2;
    var best = null, bestScore = Infinity;
    function consider(el, r) {
      var cx = r.left + r.width / 2, cy = r.top + r.height / 2, gap, off;
      // Judged by the item's middle, so buttons that overlap a little (as some on the map do)
      // can still be reached.
      if (dir === 'ArrowRight') { if (cx <= ocx + 4 || r.right <= o.right) return; gap = r.left - o.right; off = Math.abs(cy - ocy); }
      else if (dir === 'ArrowLeft') { if (cx >= ocx - 4 || r.left >= o.left) return; gap = o.left - r.right; off = Math.abs(cy - ocy); }
      else if (dir === 'ArrowDown') { if (cy <= ocy + 4 || r.bottom <= o.bottom) return; gap = r.top - o.bottom; off = Math.abs(cx - ocx); }
      else { if (cy >= ocy - 4 || r.top >= o.top) return; gap = o.top - r.bottom; off = Math.abs(cx - ocx); }
      var score = Math.max(0, gap) + off * 2;
      if (score < bestScore) { bestScore = score; best = el; }
    }
    var list = document.querySelectorAll(FOCUSABLE);
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      if (el === skip || el.classList.contains('leaflet-container') || inPane(el) || !usable(el)) continue;
      if (only && mapOf(el) !== only && overMap(el) !== only) continue;
      consider(el, el.getBoundingClientRect());
    }
    // The map itself counts as one item, placed at its middle.
    var ms = maps();
    for (var j = 0; j < ms.length; j++) {
      if (ms[j] !== skip && usable(ms[j]) && (!only || ms[j] === only)) consider(ms[j], centerRect(ms[j]));
    }
    return best;
  }

  function moveFrom(el, dir) {
    var map = mapOf(el);
    var home = map || overMap(el);          // the map this item belongs to, if any
    var from, skip;
    if (map && (el === map || inPane(el))) {
      from = centerRect(map); skip = map;   // from the map itself: start at its middle
    } else {
      from = el.getBoundingClientRect(); skip = el;
    }
    // First the map's own buttons (and the map); only if none that way, on to the next panel.
    var next = (home && pick(from, dir, skip, home)) || pick(from, dir, skip, null);
    if (next) next.focus();
  }

  function aroundMap(el) { return !!(mapOf(el) || overMap(el)); }
  window.addEventListener('keydown', function (ev) {
    if (ev.__ohcTv) return; // our own key events (map scrolling, Escape)
    var target = ev.target;
    var trap = trapOf(target);

    if (dx) {
      if (ARROWS[ev.key]) { ev.preventDefault(); ev.stopImmediatePropagation(); moveDx(ev.key, ev.repeat); return; }
      if (ev.key === 'Enter' || ev.key === 'Escape') { ev.preventDefault(); ev.stopImmediatePropagation(); setDx(); return; }
    }

    // Left the entered item some other way (e.g. by touch): forget it.
    if (active && (!document.contains(active) || !active.contains(document.activeElement) && document.activeElement !== active)) {
      leave();
    }

    if (ev.key === 'Enter') {
      if (active) {
        ev.preventDefault();
        ev.stopImmediatePropagation();
        if (active.classList.contains('leaflet-container')) startDx(); // OK on the entered map: DX mode
        else leave();
        return;
      }
      if (target && target.matches && target.matches('input[type=checkbox], input[type=radio]')) {
        ev.preventDefault();
        ev.stopImmediatePropagation();
        target.click();
        return;
      }
      // OK on the map itself (not a marker/button inside it) or on a slider: enter it.
      if (trap && (target === trap)) {
        ev.preventDefault();
        ev.stopImmediatePropagation();
        enter(trap);
      }
      return;
    }

    if (ev.key === 'Escape' && active) {
      ev.preventDefault();
      ev.stopImmediatePropagation();
      leave();
      return;
    }

    if (ARROWS[ev.key] && !active && !openWindow() && (trap || aroundMap(target))) {
      // Don't let the map/slider keep the arrow, and don't step through the map's markers:
      // move to the next item in that direction ourselves.
      ev.preventDefault();
      ev.stopImmediatePropagation();
      moveFrom(target, ev.key);
    }
  }, true);

  document.addEventListener('focusin', function (ev) {
    var m = mapOf(ev.target);
    if (m && inPane(ev.target) && !active) {
      m.focus({ preventScroll: true }); // treat the map as one item, not its many markers
      return;
    }
    var trap = trapOf(ev.target);
    var onTrap = trap && ev.target === trap ? trap : null;
    showTip(onTrap);
    setFrame(onTrap && onTrap.classList.contains('leaflet-container') ? onTrap : null);
  }, true);
  document.addEventListener('focusout', function () {
    tip.style.display = 'none';
    if (!active) setFrame(null);
  }, true);

  window.__ohcTv = {
    // Called by the app when BACK is pressed. True = handled here, false = app shows its menu.
    back: function () {
      if (dx) { setDx(); return true; }        // DX mode: set DX here, back to moving the map
      if (active) return leave();               // leave the map / slider
      var w = openWindow();
      if (w) return closeWindow(w);             // close OpenHamClock's Settings etc.
      lastWindow = null;
      return false;
    }
  };
})();
