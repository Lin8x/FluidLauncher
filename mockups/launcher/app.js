// FluidLauncher mockup: the launcher itself. Home pages, dock, folders, search, All apps, edit mode, gestures.
// Settings live in settings.js, the reviewer's controls around the phone in shell.js.
(function () {
  "use strict";
  const { Value, clamp, rubber } = Motion;
  const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const h = (html) => { const t = document.createElement("template"); t.innerHTML = html.trim(); return t.content.firstElementChild; };
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
  const gl = (n, c = "") => `<svg viewBox="0 0 24 24" class="gl ${c}" aria-hidden="true">${GLYPHS[n] || ""}</svg>`;
  const lerp = (a, b, t) => a + (b - a) * t, smooth = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };

  // ---------- state ----------
  const S = Settings.load(); Motion.use(S);
  let H = Data.home("A few");
  const R = { size: "A few", edit: false, W: 390, H: 844, scale: 1, folder: null, apps: [], menu: null, sheet: null, locked: false, badges: { messages: 3, mail: 12, store: 5, phone: 1, reminders: 2 }, custom: {}, hidden: new Set(), recent: ["maps", "music", "notes"], undo: [], gone: new Set() };
  const dev = $("#dev");
  dev.innerHTML = `<div class="wall"><canvas></canvas><canvas class="bl"></canvas><div class="dim"></div></div>
    <div class="home"><div class="pager"></div><button class="dots" aria-label="Page marker"></button><div class="dock"><div class="dk-bg"></div><div class="dk-in"></div></div></div>
    <div class="drawer lay"></div><div class="fold lay"></div><div class="spot lay"></div>
    <div class="ebar"><button data-e="menu">Edit</button><button data-e="done">Done</button><b class="nope">Drop here to cancel</b></div>
    <div class="appl"></div><div class="menul lay"></div><div class="sheetl lay"></div><div class="dragl"></div><div class="lock"></div><div class="setl lay"></div><div class="padl lay"></div><div class="alert lay"></div><div class="sysl lay"></div>
    <div class="status"><span class="tm"></span><i class="cam"></i><span class="si">${gl("wifi")}<b class="bat"><i></i></b></span></div>
    <div class="hint-b" role="status"></div><div class="ind" role="button" aria-label="Go home" tabindex="-1"><i></i></div><div class="toast" role="status"></div><div class="finger"></div>`;
  const E = Object.fromEntries(["wall", "home", "pager", "dots", "dock", "drawer", "fold", "spot", "ebar", "appl", "menul", "sheetl", "dragl", "lock", "alert", "status", "ind", "toast", "finger"].map((k) => [k, $("." + k, dev)])); E.hint = $(".hint-b", dev);
  const [cv, bl] = $$("canvas", E.wall);
  // Focusing something that is still sliding in must never scroll the whole screen sideways.
  dev.addEventListener("scroll", (e) => { if (e.target === dev || e.target.matches?.(".appl,.set,.sl-d,.home,.pager,.lay")) e.target.scrollLeft = e.target.scrollTop = 0; }, true);
  const appOf = (id) => Data.by[id];
  const nameOf = (id) => (R.custom[id] && R.custom[id].name) || appOf(id).name;
  const visible = () => Data.apps(R.size).filter((a) => !R.hidden.has(a.id) && !R.gone.has(a.id) && Locks.sees(a.id));
  const haptic = (ms) => { if (S.haptics && navigator.vibrate) try { navigator.vibrate(ms * S.hapticStrength / 100); } catch (e) {} };
  const accent = () => `hsl(${S.accentAuto ? Art.hue : S.accentHue} ${S.accentSat}% ${isDark() ? 62 : 46}%)`;
  const isDark = () => Walls.dark();

  const iconWith = (id, over) => appSvg(id, over);
  function iconSvg(id, plain) { const s = appSvg(id), m = plain ? "" : Locks.mark(id); return m ? s.replace(/<\/svg>$/, m + "</svg>") : s; }
  function appSvg(id, over) {
    const c = { ...R.custom[id], ...over }, a = appOf(id), g = {}; Settings.IKEYS.forEach((k) => g[k] = c[k] != null ? c[k] : S[k]); let look = c.look || S.look; if (look === "Automatic") look = isDark() ? "Dark" : "Default"; const hue = S.accentAuto ? Art.hue : S.accentHue;
    const tint = look === "Themed" ? (isDark() ? `hsl(${hue} 80% 82%)` : `hsl(${hue} 65% 32%)`) : `hsl(${S.tintHue} ${S.tintSat}% 68%)`;
    const pk = c.pack || S.pack, own = c.glyph || c.photo;
    return Art.icon(a, { ...g, look, pack: pk, tint, acc: accent(), glyph: c.glyph, photo: c.photo || (own ? null : Packs.get(pk, a)), themeBg: isDark() ? `hsl(${hue} 25% 20%)` : `hsl(${hue} 70% 91%)` });
  }
  // Changes one app: a value, nothing (falls back to all icons), or no key at all to forget every change.
  function setApp(id, k, v) { if (k === undefined) { snap(); delete R.custom[id]; } else { const c = { ...R.custom[id] }; if (v == null) delete c[k]; else c[k] = v; if (Object.keys(c).length) R.custom[id] = c; else delete R.custom[id]; } side.lib._built = false; render({ still: true }); Settings.preview(); }

  // ---------- geometry ----------
  let G = {};
  function geom() {
    const { W, H: HH } = R, short = HH < 480, side = S.dockPos === "Side" || S.dockPos === "Automatic" && short && W > HH, tiny = HH < 340;
    const big = Math.min(W, HH) >= 600, unit = clamp(Math.min(W, HH * (short ? 1.15 : 1)) / 390, .78, big ? 1.22 : 1.1);
    let icon = 60 * unit * S.iconSize / 100 * (S.labels ? 1 : 1.12);
    const top = tiny ? 26 : short ? 32 : 58 * clamp(HH / 844, .72, 1) + S.padTop, base = icon * S.dockIconSize / 100;
    const wide = S.dockStyle === "Full width", dGap = wide ? 0 : S.dockLift * unit, inset = wide ? 0 : S.dockInset * unit, dRows = side || H.dock.length + (R.edit ? 1 : 0) <= Math.ceil(S.dockMax / S.dockRows) ? 1 : S.dockRows, slots = Math.max(1, Math.ceil(S.dockMax / dRows)) + (S.dockSearch !== "Off" ? 1 : 0), dLab = S.dockLabels ? 15 : 0;
    const dockIcon = Math.min(base, side ? HH / (slots * 1.25) - dLab : (W - inset * 2 - 6) / (slots * 1.18)), dCell = dockIcon + dLab, dockT = dCell * dRows + S.dockPad * unit * (1 + (dRows - 1) * .4);
    const dock = S.dock ? dockT + dGap : 10, dots = S.pageMark === "Nothing" || S.markPos === "Top" ? 6 : tiny ? 18 : 34 * unit;
    const mx = (big ? W * .06 : W * .04) * S.margin / 100, aw = W - mx * 2 - (side ? dock + 8 : 0), ah = HH - top - (side ? dots : dock + dots) - (E.ind.offsetHeight ? 8 : 0) - S.padBottom;
    const cols = S.cols || (big || side || W > 560 ? clamp(Math.floor(aw / (icon * 1.62)), 4, 9) : 4);
    const rows = S.rows || clamp(Math.floor(ah / (icon * (S.labels ? 1.56 : 1.4))), 2, big ? 6 : 7);
    const cw = aw / cols, ch = ah / rows; icon = Math.min(icon, cw * .86, ch * (S.labels ? S.labelLines === 2 ? .6 : .7 : .86));
    G = { W, H: HH, side, short, tiny, big, unit, icon, top, dock, dockT, dGap, dots, mx, aw, ah, cols, rows, cw, ch, dockIcon, dCell, dRows, slots, inset };
    const st = dev.style; st.setProperty("--ic", icon + "px"); st.setProperty("--dic", G.dockIcon + "px"); st.setProperty("--cw", cw + "px"); st.setProperty("--ch", ch + "px"); st.setProperty("--u", unit); st.setProperty("--W", W + "px"); st.setProperty("--H", HH + "px"); st.setProperty("--top", top + "px"); st.setProperty("--mx", mx + "px"); st.setProperty("--dkh", dockT + "px"); st.setProperty("--dkb", dGap + "px");
    dev.classList.toggle("side", side); dev.classList.toggle("short", short); dev.classList.toggle("big", big); dev.classList.toggle("wide", W >= 700);
  }
  const span = (it) => { let s = it.k === "widget" ? it.wh || { S: [2, 2], M: [4, 2], L: [4, 4], W: [99, 1] }[it.size] : it.big ? [2, 2] : [1, 1]; return [Math.min(s[0], G.cols), Math.min(s[1], G.rows)]; };
  // Packs items into cells in reading order. What does not fit goes on to another page, so nothing is ever cut off.
  function pack(items) {
    const pages = []; let left = items;
    do {
      const used = new Set(), out = [], rest = [], free = (c, r, w, hh) => { if (c + w > G.cols || r + hh > G.rows) return false; for (let y = r; y < r + hh; y++) for (let x = c; x < c + w; x++) if (used.has(y * G.cols + x)) return false; return true; };
      const put = (it, c, r, w, hh) => { for (let y = r; y < r + hh; y++) for (let x = c; x < c + w; x++) used.add(y * G.cols + x); out.push({ it, c, r, w, h: hh }); };
      const later = []; let block = false;
      left.forEach((it) => { if (S.free && it.cell != null && !pages.length) { const [w, hh] = span(it), c = it.cell % 100, r = it.cell / 100 | 0; if (free(c, r, w, hh)) return put(it, c, r, w, hh); } later.push(it); });
      later.forEach((it) => { if (block) return rest.push(it); const [w, hh] = span(it); for (let r = 0; r < G.rows; r++) for (let c = 0; c < G.cols; c++) if (free(c, r, w, hh)) return put(it, c, r, w, hh); block = true; rest.push(it); });
      pages.push(out); left = rest;
    } while (left.length && pages.length < 60);
    return pages;
  }

  // ---------- rendering the home screen ----------
  const els = new Map(); let V = [], pagesEl = [], n = 1;
  const artKey = () => [...Settings.IKEYS.map((k) => S[k]), S.look, S.pack, S.tintHue, S.tintSat, accent(), isDark(), S.badges, S.badgeFolders, S.folderLook, S.folderShape, S.glance, S.glanceAlign, S.clock24, Concepts.chosen, Concepts.variant, S.badgeMax, Packs.version, Locks.version, Setup.has("notif"), S.lockMark, S.lockCount].join();
  function build(it) {
    const el = h(`<div class="it ${it.k}" role="button" tabindex="0" data-id="${esc(it.id)}"><div class="in"><div class="ico"></div><span class="lb"></span><i class="bd"></i><button class="rm" aria-label="Remove" tabindex="-1">${gl("x")}</button>${it.k === "widget" ? `<i class="rs" title="Drag to resize"></i>` : ""}</div></div>`); el._it = it; return el;
  }
  function dress(el, it, force) {
    const key = artKey() + (it.k === "app" ? it.app + (R.badges[it.app] || 0) + JSON.stringify(R.custom[it.app] || "") : it.k === "folder" ? it.items.map((x) => x.app + (R.badges[x.app] || "") + JSON.stringify(R.custom[x.app] || "")) + it.name + !!it.big : it.w + it.size + it.at + it.wh);
    el._it = it; if (el._k === key && !force) return; el._k = key; const ico = $(".ico", el), lb = $(".lb", el); let label;
    el.className = `it ${it.k}` + (it.k === "widget" ? " s" + it.size + (it.w[it.at] === "glance" ? " glance" : "") : "") + (it.big ? " bigf" : "");
    if (it.k === "app") { ico.innerHTML = iconSvg(it.app); label = nameOf(it.app); lb.classList.toggle("off", !!(R.custom[it.app] || {}).noLabel); }
    else if (it.k === "folder") { ico.innerHTML = folderArt(it); label = it.name; }
    else { ico.innerHTML = widgetHtml(it); label = Data.WID[it.w[it.at]].name; }
    lb.textContent = label; el.setAttribute("aria-label", label + (it.k === "folder" ? `, folder, ${it.items.length} apps` : it.k === "widget" ? ", widget" : ""));
    const b = !Setup.has("notif") ? 0 : it.k === "app" ? (R.custom[it.app] || {}).noBadge ? 0 : R.badges[it.app] || 0 : it.k === "folder" && S.badgeFolders ? it.items.reduce((a, x) => a + (R.badges[x.app] || 0), 0) : 0, bd = $(".bd", el);
    bd.textContent = b && S.badges === "Numbers" ? (b > +S.badgeMax ? S.badgeMax + "+" : b) : ""; const dot = S.badges === "Dots" || it.k === "app" && Locks.quiet(it.app); if (dot) bd.textContent = ""; bd.className = "bd " + (b && S.badges !== "Off" ? (dot ? "dot" : "num") : "no");
  }
  // Sample badges for the settings page, so they show even when nothing is waiting.
  function badgeHtml(mode) { const it = (id, n, ico) => `<div class="it app"><div class="in"><div class="ico">${ico || iconSvg(id)}</div><i class="bd ${mode === "Off" ? "no" : mode === "Dots" ? "dot" : "num"}">${mode === "Numbers" ? n > +S.badgeMax ? S.badgeMax + "+" : n : ""}</i></div></div>`; const f = { items: ["FluidCamera", "FluidMusic", "FluidGallery", "FluidMessages"].map((app) => ({ app })) }; return it("messages", 3) + it("mail", 12) + it("store", 128) + (S.badgeFolders ? it("", 7, folderArt(f)) : it("", 7, folderArt(f)).replace(/bd (num|dot)/, "bd no")); }
  function folderArt(it) {
    const look = S.folderLook, max = it.big ? 9 : { "Grid of 9": 9, "Grid of 4": 4, "Stack": 3, "Fan": 3, "Row": 3, "First app": 1 }[look], cls = it.big ? "g9" : { "Grid of 9": "g9", "Grid of 4": "g4", "Stack": "stk", "Fan": "fan", "Row": "row", "First app": "fst" }[look];
    const sh = Art.shapeOf(S.folderShape === "Same as icons" ? S : { shape: S.folderShape });
    return `<div class="fb" style="clip-path:${it.big ? "none" : `url(#${sh.bb})`}"></div>${S.folderBorder && !it.big ? `<svg class="fbo" viewBox="0 0 100 100"><path d="${sh.d}" fill="none" stroke="#fff" stroke-width="${S.folderBorder * 2}" clip-path="url(#${sh.cl})"/></svg>` : ""}<div class="fm ${cls}">${it.items.slice(0, max).map((x) => iconSvg(x.app)).join("")}</div>`;
  }
  function widgetHtml(it) {
    const one = (w, i) => { const d = Data.WID[w]; return `<div class="wg ${d.cls}" data-i="${i}">${d.html(d.only || it.size)}</div>`; };
    return `<div class="wclip">${one(it.w[it.at], it.at)}</div>` + (it.w.length > 1 ? `<div class="wd">${it.w.map((_, i) => `<i class="${i === it.at ? "on" : ""}"></i>`).join("")}</div>` : "");
  }
  function render(opt = {}) {
    V = []; H.pages.forEach((items, src) => { if (items.hide && !R.edit) return; pack(items).forEach((cells, over) => V.push({ src, over, cells })); });
    if (!V.length) V.push({ src: 0, over: 0, cells: [] });
    n = V.length; const seen = new Set();
    while (pagesEl.length < n) { const p = h(`<div class="page"></div>`); E.pager.append(p); pagesEl.push(p); }
    while (pagesEl.length > n) pagesEl.pop().remove();
    V.forEach((pg, i) => pg.cells.forEach((c) => {
      const it = c.it; seen.add(it.id); let el = els.get(it.id), fresh = !el;
      if (!el) { el = build(it); els.set(it.id, el); }
      dress(el, it, opt.force); const p = pagesEl[i], moved = el.parentNode !== p; if (moved) { el.style.transition = "none"; p.append(el); }
      const x = c.c * G.cw, y = c.r * G.ch, tr = `translate(${x}px,${y}px)`;
      if (el._tr !== tr) { if (Motion.style("reorder") !== "Slide" && el._tr && !moved && !opt.still) hop(el, c); el.style.transform = tr; el._tr = tr; }
      el.style.width = c.w * G.cw + "px"; el.style.height = c.h * G.ch + "px"; el.style.setProperty("--c", (c.c + .5) / G.cols - .5); el.style.setProperty("--r", (c.r + .5) / G.rows - .5); el.style.setProperty("--j", (c.c * 7 + c.r * 13) % 10 / 10);
      el._pg = i; if (moved || opt.still) { el.style.transition = "none"; el.offsetWidth; el.style.transition = ""; }
    }));
    // dock
    const din = $(".dk-in", E.dock), dl = H.dock.slice(0, S.dockMax), sr = S.dockSearch !== "Off", per = G.dRows > 1 ? Math.ceil(S.dockMax / G.dRows) : dl.length, sl = Math.max(1, Math.min(per, dl.length)) + (sr ? 1 : 0), full = G.side ? G.H - 24 : G.W - G.inset * 2;
    const len = G.side ? full : S.dockFit || G.big ? Math.min(full, sl * G.dockIcon * 1.45 + 24) : full, stp = (len - 16) / Math.max(sl, S.dockFit || G.big ? 1 : Math.min(4, G.slots)), off = (len - stp * sl) / 2, rg = (G.dockT - G.dCell * G.dRows) / (G.dRows + 1), at = (i, row) => { const a = off + stp * i + (stp - G.dockIcon) / 2, b = rg + row * (G.dCell + rg); return G.side ? `translate(${b}px,${a}px)` : `translate(${a}px,${b}px)`; }, sh = S.dockSearch === "Left" ? 1 : 0;
    dl.forEach((it, i) => { seen.add(it.id); let el = els.get(it.id); if (!el) { el = build(it); els.set(it.id, el); } dress(el, it, opt.force); if (el.parentNode !== din) { el.style.transition = "none"; din.append(el); } const tr = at(i % per + sh, i / per | 0); el.style.transform = tr; el._tr = tr; el.style.width = G.dockIcon + "px"; el.style.height = G.dCell + "px"; el._pg = -9; el.offsetWidth; el.style.transition = ""; });
    G.dk = { len, sl, per, sh, stp, off }; E.dock.style.setProperty("--len", len + "px"); let sb = $(".dsr", din); if (!sr) sb && sb.remove(); else { if (!sb) { sb = h(`<button class="dsr" aria-label="Search">${gl("search")}</button>`); din.append(sb); } const so = Art.shapeOf(S); sb.style.transform = at(sh ? 0 : sl - 1, 0); sb.style.clipPath = `url(#${so.bb})`; }
    for (const [id, el] of els) if (!seen.has(id)) { els.delete(id); if (!opt.still && el.isConnected && !el._quiet) leave(el); else el.remove(); }
    dots(); drawPager(pos.x);
    $$(".empty", E.pager).forEach((x) => x.remove());
    if (R.size === "None") pagesEl[0].append(h(`<div class="empty"><b>No apps on this page yet</b><span>Touch and hold anywhere to add widgets, or swipe left for All apps.</span></div>`));
  }
  function hop(el, c) {
    const st = Motion.style("reorder"), i = $(".in", el), k = Motion.size("reorder");
    if (st === "Hop") Motion.play(i, [{ translate: "0 0" }, { translate: `0 ${-16 * k}px`, offset: .35 }, { translate: "0 0" }], "reorder");
    if (st === "Ripple") Motion.play(i, [{ scale: 1 - .22 * k }, { scale: 1 }], "reorder", { delay: (c.c + c.r) * 25 });
    if (st === "Fade") Motion.play(i, [{ opacity: 0 }, { opacity: 1 }], "reorder");
  }
  function leave(el) {
    const st = Motion.style("remove"), i = $(".in", el), k = Motion.size("remove"); el.style.pointerEvents = "none";
    const F = { "Shrink": { scale: 0, opacity: 0 }, "Blur away": { filter: "blur(14px)", scale: 1.3 * k, opacity: 0 }, "Fall": { translate: `0 ${260 * k}px`, rotate: "24deg", opacity: 0 }, "Spin": { rotate: `${270 * k}deg`, scale: 0 }, "Burst": { scale: 1.7 * k, opacity: 0 }, "Fade": { opacity: 0 } }[st] || { opacity: 0 };
    if (st === "Burst") burst(el); Motion.play(i, [{}, F], "remove", { fill: "forwards" }).onfinish = () => el.remove();
  }
  function burst(el) { const r = rectOf($(".ico", el)); for (let a = 0; a < 10; a++) { const b = h(`<i class="bit"></i>`); b.style.cssText = `left:${r.x + r.w / 2}px;top:${r.y + r.h / 2}px;background:hsl(${a * 36} 85% 62%)`; E.dragl.append(b); Motion.play(b, [{ transform: "none" }, { transform: `translate(${Math.cos(a * .63) * 80}px,${Math.sin(a * .63) * 80}px) scale(0)` }], "remove").onfinish = () => b.remove(); } }
  function enter(id) { const el = els.get(id); if (el) Motion.play($(".in", el), [{ scale: 0, opacity: 0 }, { scale: 1, opacity: 1 }], "remove"); }

  // ---------- pager ----------
  const lo = () => S.today ? -1 : 0, hi = () => n - 1 + (S.library !== "Swipe up" && S.library !== "Off" ? 1 : 0);
  const side = { today: h(`<div class="sidep today sc"></div>`), lib: h(`<div class="sidep lib"></div>`) }; E.home.append(side.today, side.lib);
  const pos = new Value(0, (x) => drawPager(x), .0006);
  const near = () => { const N = hi() - lo() + 1; let i = Math.round(pos.to); if (S.loop) i = ((i - lo()) % N + N) % N + lo(); return clamp(i, lo(), hi()); };
  const FX = {
    "Slide": () => "", "Cube": (d, k) => ({ o: d < 0 ? "100% 50%" : "0% 50%", t: `perspective(${1100}px) rotateY(${clamp(d, -1, 1) * 88 * Math.min(1, k)}deg)` }),
    "Stack": (d, k) => d < 0 ? { x: -d * G.W, t: `scale(${1 + d * .25 * k})`, a: 1 + d, z: 0 } : { z: 2 }, "Carousel": (d, k) => ({ x: -d * G.W * .12 * k, t: `perspective(900px) rotateY(${-d * 42 * k}deg) scale(${1 - Math.min(1, Math.abs(d)) * .12 * k})` }),
    "Flip": (d) => ({ x: -d * G.W, t: `perspective(1200px) rotateY(${d * 180}deg)`, a: Math.abs(d) < .5 ? 1 : 0 }), "Zoom": (d, k) => ({ x: -d * G.W * .55, t: `scale(${1 - Math.min(1, Math.abs(d)) * .55 * k})`, a: 1 - Math.abs(d) }),
    "Windmill": (d, k) => ({ x: -d * G.W, o: "50% 150%", t: `rotate(${d * 62 * Math.max(.6, k)}deg)` }), "Tilt": (d, k) => ({ t: `rotate(${d * 14 * k}deg) translateY(${Math.abs(d) * 40 * k}px)` }), "Accordion": (d) => ({ x: d < 0 ? -d * 0 : 0, o: d < 0 ? "100% 50%" : "0% 50%", t: `scaleX(${Math.max(.001, 1 - Math.abs(d))})` }),
    "Fade": (d) => ({ x: -d * G.W, a: 1 - Math.abs(d) }), "Wave": () => ({ c: "wave" }), "Tornado": (d) => ({ x: -d * G.W * .8, c: "tornado", a: 1 - Math.abs(d) * .9 }),
  };
  function drawPager(x) {
    const st = Motion.style("page"), k = Motion.size("page"), a = lo(), b = hi(), N = b - a + 1, W = G.W; if (!W) return;
    const wrap = (d) => S.loop ? d - Math.round(d / N) * N : d;
    pagesEl.forEach((p, i) => {
      const d = wrap(i - x); if (Math.abs(d) >= 1.02) { if (p._on !== false) { p._on = false; p.style.visibility = "hidden"; } return; }
      if (p._on === false || p._on == null) { p._on = true; p.style.visibility = ""; }
      const f = FX[st](d, k) || {}; p.style.transform = `translate3d(${d * W + (f.x || 0)}px,0,0) ${f.t || ""}`; p.style.transformOrigin = f.o || "50% 50%"; p.style.opacity = f.a == null ? 1 : clamp(f.a, 0, 1); p.style.zIndex = f.z || (Math.abs(d) < .5 ? 1 : 0);
      if (p._c !== (f.c || "")) { p.classList.remove("wave", "tornado"); if (f.c) p.classList.add(f.c); p._c = f.c || ""; } if (f.c) { p.style.setProperty("--d", d * k); p.style.setProperty("--ad", Math.min(1, Math.abs(d))); }
    });
    let off = 0; [[side.today, -1, S.today], [side.lib, n, b >= n]].forEach(([el, i, on]) => { const d = on ? wrap(i - x) : 9; el.style.visibility = Math.abs(d) < 1.02 ? "visible" : "hidden"; el.style.transform = `translate3d(${d * W}px,0,0)`; if (on) off = Math.max(off, 1 - Math.min(1, Math.abs(d))); });
    if (off && !side.lib._built) buildSides();
    blur("side", off); const ds = E.dock.style, o = 1 - smooth(off * 1.6); ds.opacity = E.dots.style.opacity = o; ds.transform = G.side ? `translateX(${off * 60}px)` : `translateY(${off * 60}px)`; ds.pointerEvents = E.dots.style.pointerEvents = o < .5 ? "none" : "";
    R.off = off; moveDots(x); wallMove();
  }
  function goPage(i, v = 0) { i = S.loop ? i : clamp(i, lo(), hi()); if (Math.round(pos.to) !== i && S.hapticPage) haptic(4); pos.go(i, "page", { v }); showDots(); }

  // ---------- page dots and search button ----------
  let dotT;
  function dots() {
    const m = S.pageMark, few = n <= 12; E.dots.className = "dots" + (S.markPos === "Top" ? " top" : "") + (S.markColor === "Accent" ? " acc" : "") + " m-" + { "Search button": "pill", "Dots": "dot", "Line": "line", "Numbers": "numb", "Nothing": "none" }[m] + (R.edit ? " on" : "") + " d-" + Motion.style("dots").toLowerCase();
    E.dots.innerHTML = `<span class="pl">${gl("search")}Search</span><span class="ds">${m === "Numbers" || !few ? `<b class="nm"></b>` : m === "Line" ? `<i class="ln"><i></i></i>` : Array.from({ length: n }, () => "<i></i>").join("") + `<u></u>`}</span>`;
  }
  function moveDots(x) {
    const ds = E.dots.lastElementChild; if (!ds) return; const nm = $(".nm", ds), ln = $(".ln i", ds), st = Motion.style("dots"); x = clamp(x, 0, n - 1);
    if (nm) return void (nm.textContent = `${Math.round(x) + 1} of ${n}`); if (ln) return void (ln.style.cssText = `width:${100 / n}%;transform:translateX(${x * 100}%)`);
    const l = ds.children, u = ds.lastElementChild; for (let i = 0; i < l.length - 1; i++) { const c = 1 - Math.min(1, Math.abs(i - x)); l[i].style.opacity = st === "Worm" ? .4 : .4 + c * .6; l[i].style.transform = st === "Grow" ? `scale(${1 + c * .5})` : st === "Jump" ? `translateY(${-Math.sin(c * Math.PI) * 6}px)` : ""; l[i].style.width = st === "Stretch" ? 7 + c * 13 + "px" : ""; }
    if (st === "Worm") { const fr = x - Math.floor(x), w = 7 + (fr < .5 ? fr : 1 - fr) * 2 * 16; u.style.cssText = `display:block;width:${w}px;left:${(Math.floor(x) + Math.max(0, fr - .5) * 2) * 16}px`; } else u.style.cssText = "";
  }
  function showDots() { E.dots.classList.add("on"); clearTimeout(dotT); dotT = setTimeout(() => { if (!R.edit) E.dots.classList.remove("on"); }, 1100); }

  // ---------- shared look of what is behind: wallpaper, blur, home scale ----------
  const blurs = {}, fx = {};
  function blur(k, v) { blurs[k] = v; let m = 0; for (const x in blurs) m = Math.max(m, blurs[x]); m = clamp(m, 0, 1); const dr = blurs.drawer || 0, sd = blurs.side || 0, lib = Math.max(dr, sd); bl.style.opacity = Math.max(m * S.bhBlur / 100, S.wallBlur / 100, lib && S.libBg !== "See-through" ? lib : 0) * (lib === m && lib && S.libBg === "See-through" ? S.wallBlur / 100 : 1); $(".dim", E.wall).style.opacity = Math.min(.95, m * .32 * S.bhDim / 100 + S.wallDim / 100 + lib * (S.libBg === "Solid" ? .9 : (S.libDim - 28) / 100)); }
  function behind(k, s = 1, o = 1) { fx[k] = [s, o]; let a = 1, b = 1; for (const x in fx) { a *= 1 - (1 - fx[x][0]) * S.bhZoom / 100; b *= fx[x][1]; } for (const el of [E.pager, E.dock.parentNode === E.home ? E.dots : E.dots]) { el.style.scale = a; } E.home.style.opacity = clamp(b, 0, 1); E.dock.style.scale = a; side.lib.style.scale = side.today.style.scale = a; E.home.style.visibility = b < .01 ? "hidden" : ""; }
  let wz = 0, tiltX = 0, tiltY = 0, drift = 0;
  function wallMove() {
    const st = Motion.style("wall"), k = Motion.size("wall"); let s = 1, x = 0, y = 0;
    if (st === "Zoom") s = 1.02 + wz * .16 * k; if (st === "Slide with pages") { s = 1.18; const c = hi() - lo() || 1; x = -((pos.x - lo()) / c - .5) * G.W * .16 * Math.min(1.1, k); }
    if (st === "Drift") { s = 1.16; x = Math.sin(drift) * G.W * .06 * k; y = Math.cos(drift * .7) * G.H * .04 * k; } if (st === "Tilt with phone") { s = 1.12; x = tiltX * 22 * k; y = tiltY * 22 * k; }
    E.wall.style.transform = `translate(${x}px,${y}px) scale(${s})`;
  }
  let driftT = 0; function driftLoop() { cancelAnimationFrame(driftT); if (Motion.style("wall") !== "Drift") return wallMove(); const f = () => { if (!document.hidden && !R.apps.length) { drift += .0028 * S.speed / 100 / Motion.slow; wallMove(); } driftT = requestAnimationFrame(f); }; f(); }
  dev.addEventListener("pointermove", (e) => { if (Motion.style("wall") !== "Tilt with phone") return; const p = pt(e); tiltX = p.x / G.W * 2 - 1; tiltY = p.y / G.H * 2 - 1; wallMove(); });

  // ---------- opening and closing apps ----------
  const pt = (e) => { const r = dev.getBoundingClientRect(); return { x: (e.clientX - r.left) / R.scale, y: (e.clientY - r.top) / R.scale }; };
  const rectOf = (el) => { const r = el.getBoundingClientRect(), d = dev.getBoundingClientRect(); return { x: (r.left - d.left) / R.scale, y: (r.top - d.top) / R.scale, w: r.width / R.scale, h: r.height / R.scale }; };
  // Where the icon really sits once the home screen behind it is back at full size.
  function restRect(el) { const k = [E.pager, E.dock, side.lib, side.today], o = k.map((x) => x.style.scale); k.forEach((x) => x.style.scale = 1); const r = rectOf(el); k.forEach((x, i) => x.style.scale = o[i]); return r; }
  class App {
    constructor(id, src) {
      this.id = id; this.src = src; const full = id === "settings";
      this.el = h(`<div class="ap"><div class="apc"></div><div class="api"></div></div>`); this.c = this.el.firstElementChild; this.i = this.el.lastElementChild; E.appl.append(this.el);
      if (full) Settings.mount(this.c); else this.c.innerHTML = AppScreens(id);
      this.i.innerHTML = src && src.closest && src.closest(".widget") ? "" : iconSvg(id);
      this.q = 1; this.mod = ""; const dr = (k) => (x) => { this[k + "x"] = x; this.draw(); };
      this.p = new Value(0, dr("p")); this.x = new Value(0, dr("x"), .05); this.y = new Value(0, dr("y"), .05); this.m = new Value(1, dr("m"));
    }
    rect() { const e = this.src && this.src.isConnected ? this.src : null; if (!e) return { x: G.W / 2 - 30, y: G.H * .45, w: 60, h: 60 }; const r = restRect(e); return r.w && r.x > -r.w && r.x < G.W ? r : { x: G.W / 2 - 30, y: G.H * .45, w: 60, h: 60 }; }
    open(v = 0) {
      this.closing = false; const st = this.style = Motion.style("open"), o = R.custom[this.id] && R.custom[this.id].anim, s = o || st; this.r = this.rect(); if (this.src && this.src.isConnected && s === "Zoom from icon") this.src.style.visibility = "hidden";
      if (s === "Zoom from icon") { if (!this.live) { this.mod = ""; this.mx = 1; this.p.set(0); this.x.set(this.r.x + this.r.w / 2); this.y.set(this.r.y + this.r.h / 2); } this.p.go(1, "open", { v }); this.x.go(G.W / 2, "open"); this.y.go(G.H / 2, "open"); if (this.mod) this.m.go(1, "open"); }
      else { if (!this.live) { this.mod = s; this.p.set(1); this.x.set(G.W / 2); this.y.set(G.H / 2); this.m.set(0); } else { this.p.go(1, "open"); this.x.go(G.W / 2, "open"); this.y.go(G.H / 2, "open"); } this.m.go(1, "open"); }
      this.live = true; this.el.classList.remove("out"); dev.classList.add("in-app"); dev.classList.toggle("app-light", !isDark());
    }
    close(vx = 0, vy = 0) {
      this.closing = true; Locks.left(this.id); const st = Motion.style("close"); this.el.classList.add("out"); const top = R.apps.every((a) => a.closing); if (top) dev.classList.remove("in-app"); this.r = this.rect();
      const end = () => this.end();
      if (st === "Back into icon") { if (this.src && this.src.isConnected) this.src.style.visibility = "hidden"; this.p.go(0, "close", { v: Math.min(0, vy / G.H * .5), done: end }); this.x.go(this.r.x + this.r.w / 2, "close", { v: vx }); this.y.go(this.r.y + this.r.h / 2, "close", { v: vy }); if (this.mod && this.mx < 1) this.m.go(1, "close"); }
      else { this.show(); this.mod = "c:" + st; this.m.set(1); this.m.go(0, Object.assign(Motion.cfg("close"), { z: Math.max(1, Motion.cfg("close").z) }), { done: end }); }
    }
    show() { if (this.src) this.src.style.visibility = ""; }
    end() { if (!this.closing) Locks.left(this.id); this.show(); this.el.remove(); R.apps = R.apps.filter((a) => a !== this); [this.p, this.x, this.y, this.m].forEach((v) => v.set(v.x)); this.dead = true; look(); }
    draw() {
      if (this.dead || this.xx == null || this.yx == null || !this.r) return; const { W, H: HH } = G, r = this.r, p = this.px, m = this.mx == null ? 1 : this.mx, S0 = this.el.style;
      const w = Math.max(4, lerp(r.w, W, p)), hh = Math.max(4, lerp(r.h, HH, p)), s = w / W, rad = lerp(r.w * .24, R.radius, clamp(p, 0, 1));
      let t = `translate3d(${this.xx - w / 2}px,${this.yx - hh / 2}px,0) scale(${s})`, op = 1, clip = `inset(0 0 ${Math.max(0, HH - hh / s)}px 0 round ${p > .995 && !this.held ? 0 : rad / s}px)`, k = Motion.size(this.closing ? "close" : "open");
      const q = 1 - m; switch (this.mod) {
        case "Slide up": case "c:Slide down": t = `translateY(${q * HH}px) ` + t; break; case "Drop in": t = `translateY(${-q * HH}px) ` + t; break; case "Slide from right": t = `translateX(${q * W}px) ` + t; break;
        case "Fade": t = this.about(1 - q * .07 * k) + t; op = clamp(m, 0, 1); break; case "c:Fade": op = clamp(m, 0, 1); break; case "Pop": t = this.about(1 - q * .5 * k) + t; op = clamp(m * 1.6, 0, 1); break; case "c:Shrink away": t = this.about(Math.max(0, 1 - q)) + t; op = clamp(m * 2, 0, 1); break;
        case "Flip": case "c:Flip": t = `translate(${W / 2}px,${HH / 2}px) perspective(1100px) rotateY(${q * 90}deg) scale(${1 - q * .3}) translate(${-W / 2}px,${-HH / 2}px) ` + t; op = m > .02 ? 1 : 0; break;
        case "c:Fall": t = `translateY(${q * q * HH * 1.3}px) rotate(${q * 16 * k}deg) ` + t; break;
        case "Circle reveal": clip = `circle(${Math.max(0, m) * Math.hypot(W, HH)}px at ${r.x + r.w / 2}px ${r.y + r.h / 2}px)`; break;
      }
      S0.transform = t; S0.clipPath = clip; S0.opacity = op; const zoom = !this.mod || (this.closing && !this.mod.startsWith("c:")); this.i.style.opacity = zoom ? 1 - smooth((p - .04) / .34) : 0; this.c.style.opacity = zoom ? smooth(p / .1) : 1;
      this.amt = clamp(Math.min(p, m), 0, 1); look();
    }
    about(s) { const { W, H: HH } = G; return `translate(${W / 2}px,${HH / 2}px) scale(${s}) translate(${-W / 2}px,${-HH / 2}px) `; }
  }
  function look() { let a = 0; R.apps.forEach((x) => a = Math.max(a, x.amt || 0)); wz = a; blur("app", a); behind("app", 1 - a * .12 * Motion.size("open"), 1); wallMove(); E.home.style.pointerEvents = R.apps.some((x) => !x.closing) ? "none" : ""; }
  const topApp = () => [...R.apps].reverse().find((a) => !a.closing);
  function openApp(id, src) {
    if (id === "settings" && R.apps.some((a) => a.id === "settings" && !a.closing)) return;
    const old = R.apps.find((a) => a.id === id); R.recent = [id, ...R.recent.filter((x) => x !== id)].slice(0, 12); appOf(id).used += 1;
    if (R.badges[id]) { delete R.badges[id]; setTimeout(() => render(), 500); } haptic(5);
    if (Motion.style("dock") === "Hop on open" && src && src.closest(".dock")) { Motion.play(src.closest(".in"), [{ translate: "0 0" }, { translate: `0 ${-26 * Motion.size("dock")}px`, offset: .4 }, { translate: "0 0" }], "dock"); }
    if (old) { if (src) { old.show(); old.src = src; } Locks.guard(old); return old.open(); } const a = new App(id, src); R.apps.push(a); Locks.guard(a); a.open(); return a;
  }
  function goHome(vx, vy) { if (Walls.shut()) return true; const a = topApp(); if (a) { if (a.id === "settings" && R.edit) setEdit(false); a.close(vx, vy); Walls.home(); return true; } }

  // ---------- folders ----------
  const fP = new Value(0, drawFolder);
  function openFolder(it) {
    E.fold.classList.toggle("nonm", !S.folderNames); E.fold.classList.toggle("nott", !S.folderTitle);
    if (R.folder && R.folder.it === it) return; closeMenu(); const el = els.get(it.id), src = $(".ico", el), r = restRect(src), pop = Motion.style("folder") === "Popup window";
    const n = it.items.length, fit = S.folderGrid === "Fits its apps", k = S.folderSize / 100, side = k > 1 ? 36 : 60, most = Math.max(3, Math.min(6, Math.floor((G.W - side) / (G.icon * 1.3)))), top = G.short ? 2 : 5; let c = S.folderCols, rows = G.short ? Math.min(2, S.folderRows) : S.folderRows;
    if (fit) { c = Math.min(most, Math.max(2, Math.ceil(Math.sqrt(n)))); while (c < most && c * top < n) c++; rows = Math.min(top, Math.max(1, Math.ceil(n / c))); }
    const per = c * rows, cell = Math.min(G.icon * 1.55 * k, (G.W - side) / c, (G.H * (G.short ? .62 : .6)) / Math.max(rows, 2)), w = cell * c + 26, hh = cell * rows + 30;
    const pages = Math.ceil(it.items.length / per); E.fold.innerHTML = `<div class="fscrim"></div><input class="fname" value="${esc(it.name)}" aria-label="Folder name" maxlength="24"><div class="fpan" style="width:${w}px;height:${hh}px;--cell:${cell}px;--fc:${c}"><div class="fgrid">${Array.from({ length: pages }, () => `<div class="fpg"></div>`).join("")}</div>${pages > 1 ? `<div class="fdots">${"<i></i>".repeat(pages)}</div>` : ""}</div>`;
    const pan = $(".fpan", E.fold); let x = (G.W - w) / 2, y = Math.max(G.short ? 44 : 110, (G.H - hh) / 2); if (pop) { x = clamp(r.x + r.w / 2 - w / 2, 10, G.W - w - 10); y = clamp(r.y + r.h / 2 - hh / 2, 60, G.H - hh - 30); } pan.style.left = x + "px"; pan.style.top = y + "px";
    const nm = $(".fname", E.fold); nm.style.top = (pop ? y - 44 : G.short ? 6 : Math.max(54, y - 66)) + "px"; nm.onchange = () => { it.name = nm.value.trim() || "Folder"; render(); }; nm.onkeydown = (e) => { if (e.key === "Enter") nm.blur(); e.stopPropagation(); };
    R.folder = { it, el, src, r, box: { x, y, w, h: hh }, per, pop, items: new Map() }; fillFolder(); const gr = $(".fgrid", E.fold); gr.onscroll = () => $$(".fdots i", E.fold).forEach((d, i) => d.classList.toggle("on", i === Math.round(gr.scrollLeft / gr.clientWidth))); gr.onscroll();
    E.fold.classList.add("on"); E.fold.dataset.st = Motion.style("folder"); if (!pop) src.style.visibility = "hidden"; if (Motion.style("folder") === "Fan out") $$(".fpan .it", E.fold).forEach((e, i) => Motion.play($(".in", e), [{ translate: `${r.x + r.w / 2 - (x + w / 2)}px ${r.y + r.h / 2 - (y + hh / 2)}px`, scale: .2, rotate: "-60deg" }, { translate: "0 0", scale: 1, rotate: "0deg" }], "folder", { delay: i * 28 }));
    fP.go(1, "folder");
  }
  function fillFolder() { const F = R.folder; if (!F) return; const pg = $$(".fpg", E.fold); const seen = new Set(); F.it.items.forEach((it, i) => { let el = F.items.get(it.id); if (!el) { el = build(it); el._f = true; F.items.set(it.id, el); } dress(el, it); el.style.cssText = `width:var(--cell);height:var(--cell);--j:${i * 3 % 10 / 10}`; const p = pg[Math.min(pg.length - 1, i / F.per | 0)]; p.append(el); seen.add(it.id); }); for (const [k, e] of F.items) if (!seen.has(k)) { e.remove(); F.items.delete(k); } }
  function drawFolder(p) {
    const F = R.folder; if (!F) return; const st = E.fold.dataset.st, pan = $(".fpan", E.fold), b = F.box, r = F.r, q = 1 - p, k = Motion.size("folder"), o = smooth(p * 1.8); let t = "", op = 1;
    if (st === "Grow from folder" || F.pop) { t = `translate(${(r.x + r.w / 2 - b.x - b.w / 2) * q}px,${(r.y + r.h / 2 - b.y - b.h / 2) * q}px) scale(${lerp(r.w / b.w, 1, p)},${lerp(r.h / b.h, 1, p)})`; op = smooth(p * 4); }
    else if (st === "Slide up") t = `translateY(${q * G.H}px)`; else if (st === "Unfold") { t = `perspective(900px) rotateX(${q * -100 * Math.min(1, k)}deg)`; op = smooth(p * 2); } else { op = clamp(p, 0, 1); t = `scale(${1 - q * .08 * k})`; }
    pan.style.transform = t; pan.style.opacity = op; $(".fname", E.fold).style.opacity = smooth((p - .4) * 2); if (!F.pop) { blur("folder", p); behind("folder", 1 - p * .1 * k, 1 - o); wz = clamp(p, 0, 1) * .5; wallMove(); }
  }
  function closeFolder() { const F = R.folder; if (!F || F.closing) return; F.closing = true; document.activeElement === $(".fname", E.fold) && document.activeElement.blur(); E.fold.classList.add("out"); fP.go(0, Object.assign(Motion.cfg("folder"), {}), { done: () => { F.src.style.visibility = ""; const e = els.get(F.it.id); if (e) $(".ico", e).style.visibility = ""; E.fold.className = "fold lay"; E.fold.innerHTML = ""; R.folder = null; blur("folder", 0); behind("folder"); wz = 0; } }); }

  // ---------- search ----------
  const sP = new Value(0, drawSpot);
  const CONTACTS = Data.people, SHORT = [["Edit home screen", "pencil", () => setEdit(true)], ["Animations", "sparkles", () => openSettings("animations")], ["App icons", "palette", () => openSettings("icons")], ["Wallpaper", "image", () => openSettings("walls")], ["Add a widget", "blocks", () => { setEdit(true); gallery(); }], ["Quick panel", "sliders-horizontal", () => quickPanel()]];
  function buildSpot() {
    if (E.spot.firstChild) return; E.spot.innerHTML = `<div class="sbox"><label class="sfield">${gl("search")}<input type="search" id="spot-in" placeholder="Search" autocomplete="off" aria-label="Search apps, people and settings"></label><button class="scancel">Cancel</button></div><div class="sres sc"></div>`;
    const i = $("input", E.spot); i.oninput = () => results(i.value); i.onkeydown = (e) => { if (e.key === "Enter") { const b = $(".sres [data-go]", E.spot); b && b.click(); } if (e.key === "Escape") closeSearch(); e.stopPropagation(); }; $(".scancel", E.spot).onclick = closeSearch;
    E.spot.onclick = (e) => { if (e.target === E.spot || e.target.classList.contains("sres")) closeSearch(); };
  }
  function score(q, s) { s = s.toLowerCase(); if (s.startsWith(q)) return 5; if (s.split(/\s/).some((w) => w.startsWith(q))) return 4; if (s.includes(q)) return 3; if (q.length > 2 && S.sFuzzy) { const w = s.slice(0, q.length + 1); let d = Array.from({ length: q.length + 1 }, (_, i) => i); for (let i = 1; i <= w.length; i++) { let p = d.slice(); d[0] = i; for (let j = 1; j <= q.length; j++) d[j] = Math.min(p[j] + 1, d[j - 1] + 1, p[j - 1] + (w[i - 1] === q[j - 1] ? 0 : 1)); } if (d[q.length] <= (q.length > 5 ? 2 : 1)) return 1; } return 0; }
  const iconBtn = (id) => `<button class="sa" data-go="${id}"><span class="ico">${iconSvg(id)}</span><span class="lb">${esc(nameOf(id))}</span></button>`;
  function results(q = "") {
    if (Locks.typed(q.trim())) return; const out = $(".sres", E.spot), ql = q.trim().toLowerCase(); let html = "";
    if (!ql) { const sug = [...new Set([...R.recent, ...visible().slice().sort((a, b) => b.used - a.used).map((a) => a.id)])].filter((i) => visible().some((a) => a.id === i)).slice(0, S.sCount); html = (S.sSuggest && sug.length ? `<section><h3>Suggestions</h3><div class="sg">${sug.map(iconBtn).join("")}</div></section>` : "") + (S.sShort ? `<section><h3>Shortcuts</h3><div class="sl">${SHORT.slice(0, 4).map((s, i) => `<button data-sh="${i}">${gl(s[1])}<span>${s[0]}</span></button>`).join("")}</div></section>` : ""); }
    else {
      if (S.sApps) { const l = visible().concat(S.sHidden ? [...R.hidden].map(appOf).filter((a) => nameOf(a.id).toLowerCase() === ql) : []).map((a) => [score(ql, nameOf(a.id)), a]).filter((x) => x[0]).sort((a, b) => b[0] - a[0] || b[1].used - a[1].used); if (l.length) html += `<section><h3>Apps${l.length > 8 ? ` <small>${l.length} found</small>` : ""}</h3><div class="sg">${l.slice(0, G.W > 600 ? 12 : 8).map((x) => iconBtn(x[1].id)).join("")}</div></section>`; }
      if (S.sCalc && /^[\d\s+\-*/().,%x×÷]+$/.test(q) && /\d\s*[+\-*/x×÷]\s*\d/.test(q)) { const v = calc(q.replace(/[x×]/g, "*").replace(/÷/g, "/").replace(/,/g, ".")); if (v != null) html += `<section><h3>Calculator</h3><div class="sl"><button data-go="calculator">${gl("calculator")}<span>${esc(q)}</span><b>${+v.toFixed(6)}</b></button></div></section>`; }
      const list = (t, a) => a.length ? `<section><h3>${t}</h3><div class="sl">${a.join("")}</div></section>` : "";
      if (S.sPeople && Setup.has("contacts") && !Locks.decoy) html += list("People", CONTACTS.map((c, i) => [score(ql, c), c, i]).filter((x) => x[0]).map(([, c]) => `<button data-go="contacts"><em>${c[0]}</em><span>${c}</span>${gl("phone")}</button>`));
      if (S.sSettings) html += list("Settings", Settings.find(ql).slice(0, 5).map((r) => `<button data-set="${r.sec}" data-row="${r.id || ""}">${gl(r.icon)}<span>${esc(r.label)}<small>${esc(r.where)}</small></span></button>`));
      html += list("Shortcuts", SHORT.map((s, i) => [score(ql, s[0]), s, i]).filter((x) => x[0]).map(([, s, i]) => `<button data-sh="${i}">${gl(s[1])}<span>${s[0]}</span></button>`));
      if (S.sWeb) html += list("Web", [`<button data-go="browser">${gl("globe")}<span>Search the web for “${esc(q)}”</span></button>`]);
      if (!html) html = `<p class="none">Nothing matches “${esc(q)}”. Turn on more places to look in Settings, Search.</p>`;
    }
    out.innerHTML = html;
    $$("[data-go]", out).forEach((b) => b.onclick = () => { openApp(b.dataset.go, $(".ico", b)); setTimeout(() => closeSearch(true), 420 * Motion.slow); }); $$("[data-sh]", out).forEach((b) => b.onclick = () => { closeSearch(); SHORT[b.dataset.sh][2](); }); $$("[data-set]", out).forEach((b) => b.onclick = () => { closeSearch(); openSettings(b.dataset.set, b.dataset.row); });
  }
  // Small and safe: numbers and + - * / ( ) only, no eval.
  function calc(s) { let i = 0; s = s.replace(/\s/g, ""); const num = () => { if (s[i] === "(") { i++; const v = sum(); i++; return v; } if (s[i] === "-") { i++; return -num(); } const m = /^\d*\.?\d+/.exec(s.slice(i)); if (!m) throw 0; i += m[0].length; let v = +m[0]; if (s[i] === "%") { i++; v /= 100; } return v; }, mul = () => { let v = num(); while (s[i] === "*" || s[i] === "/") v = s[i++] === "*" ? v * num() : v / num(); return v; }, sum = () => { let v = mul(); while (s[i] === "+" || s[i] === "-") v = s[i++] === "+" ? v + mul() : v - mul(); return v; }; try { const v = sum(); return i >= s.length && isFinite(v) ? v : null; } catch (e) { return null; } }
  function drawSpot(p) { const st = Motion.style("search"), q = 1 - p, k = Motion.size("search"), y = { "Pull down": -q * 90 * k, "Rise up": q * 160 * k, "Drop": -q * G.H * .6 }[st] || 0; E.spot.style.transform = `translateY(${y}px) scale(${st === "Zoom" ? 1 + q * .25 * k : 1})`; E.spot.style.opacity = clamp(p * 1.2, 0, 1); E.spot.style.visibility = p < .005 ? "hidden" : "visible"; blur("spot", p); behind("spot", 1 - clamp(p, 0, 1.2) * .06 * k, 1 - smooth(p * 1.5)); }
  function openSearch(v = 0, q = "") { buildSpot(); if (!R.search) { results(q); $("input", E.spot).value = q; } R.search = true; E.spot.classList.add("on"); sP.go(1, "search", { v }); if (S.sKeyboard && !coarse()) setTimeout(() => R.search && $("input", E.spot).focus({ preventScroll: true }), 60); }
  function closeSearch(now) { if (!R.search && !sP.x) return; R.search = false; const i = $("input", E.spot); i && i.blur(); E.spot.classList.remove("on"); if (now === true) sP.set(0); else sP.go(0, Object.assign(Motion.cfg("search"), { z: 1.05 })); }
  const coarse = () => matchMedia("(pointer: coarse)").matches;

  // ---------- All apps ----------
  function libHtml(root, inDrawer) {
    const look = inDrawer && S.library === "Both" ? S.upLook : S.libLook, apps = visible(); root.classList.toggle("sbot", S.libSearch === "Bottom"); root.classList.toggle("snone", S.libSearch === "Hidden"); root.classList.toggle("nonm", !S.libNames); root.innerHTML = `<div class="lbar"><label class="sfield">${gl("search")}<input type="search" id="${inDrawer ? "dr" : "lb"}-in" placeholder="${inDrawer ? "Search apps" : "All apps"}" autocomplete="off" aria-label="Search all apps"></label></div><div class="lbody sc"></div>`;
    const body = $(".lbody", root), inp = $("input", root); const show = (q, focus) => { body.className = "lbody sc"; body.onscroll = null; body.scrollTop = 0; if (!apps.length) return void (body.innerHTML = `<p class="none">No apps installed yet. Install one and it shows up here.</p>`); const l = q ? apps.filter((a) => score(q, nameOf(a.id))) : apps; if (q || focus || look === "A to Z list") list(body, l, q); else if (look === "Grid") grid(body, l); else if (look === "Shelves") shelves(body, l); else groups(body, l); };
    inp.oninput = () => show(inp.value.trim().toLowerCase(), true); inp.onfocus = () => { root.classList.add("srch"); show(inp.value.trim().toLowerCase(), true); }; inp.onblur = () => setTimeout(() => { if (!inp.value) { root.classList.remove("srch"); show(""); } }, 160); inp.onkeydown = (e) => { e.stopPropagation(); if (e.key === "Escape") { inp.value = ""; inp.blur(); } if (e.key === "Enter") ($(".la", body) || $(".every", body))?.click(); };
    show("");
  }
  const sorted = (l) => { l = l.slice(); return S.libSort === "Most used" ? l.sort((a, b) => b.used - a.used) : S.libSort === "Newest" ? l.sort((a, b) => b.added - a.added) : S.libSort === "Color" ? l.sort((a, b) => hueOf(a) - hueOf(b)) : l.sort((a, b) => nameOf(a.id).localeCompare(nameOf(b.id))); };
  const hueOf = (a) => { if (a._h == null) { const c = (a.art ? Art.ART[a.art] : Art.PAL[a.pal])[1], [x, y, z] = [1, 3, 5].map((i) => parseInt(c.slice(i, i + 2), 16)), mx = Math.max(x, y, z), d = mx - Math.min(x, y, z); a._h = d < 30 ? 400 + mx : ((mx === x ? (y - z) / d : mx === y ? 2 + (z - x) / d : 4 + (x - y) / d) * 60 + 360) % 360; } return a._h; };
  const libCols = () => S.libCols || Math.max(4, Math.floor((Math.min(G.W, 1100) - 24) / (G.icon * 1.6)));
  function shelves(body, apps) {
    const c = libCols(), used = apps.slice().sort((a, b) => b.used - a.used), l = Data.categories.filter((x) => x !== "Recently added").map((x) => [x, x === "Suggestions" ? used.slice(0, c) : sorted(apps.filter((a) => a.cat === x))]).filter(([x, y]) => y.length && (S.sSuggest || x !== "Suggestions")); body.style.setProperty("--lc", c);
    body.innerHTML = l.map(([x, y], i) => `<section class="shf"><button class="shfh" data-c="${i}"><b>${x || "Other"}</b>${y.length > c * 2 ? `<span>All ${y.length.toLocaleString("en-US")}${gl("chevron-right")}</span>` : ""}</button><div>${y.slice(0, c * 2).map(laBtn).join("")}</div></section>`).join(""); $$("[data-c]", body).forEach((b) => b.onclick = () => category(...l[b.dataset.c], b.parentNode)); wire(body);
  }
  const laBtn = (a) => `<button class="la" data-go="${a.id}"><span class="ico">${iconSvg(a.id)}</span><span class="lb">${esc(nameOf(a.id))}</span></button>`;
  function groups(body, apps) {
    const used = apps.slice().sort((a, b) => b.used - a.used), new_ = apps.slice().sort((a, b) => b.added - a.added);
    const cats = Data.categories.map((c) => [c, c === "Suggestions" ? used.slice(0, 4) : c === "Recently added" ? new_.slice(0, 12) : used.filter((a) => a.cat === c)]).filter(([c, l]) => l.length && (S.sSuggest || c !== "Suggestions"));
    body.innerHTML = `<div class="lgrid">${cats.map(([c, l], i) => { const four = c === "Suggestions" || l.length <= 4; return `<div class="lc"><div class="lt">${l.slice(0, four ? 4 : 3).map((a) => `<button class="la" data-go="${a.id}" aria-label="${esc(nameOf(a.id))}"><span class="ico">${iconSvg(a.id)}</span></button>`).join("")}${four ? "" : `<button class="lm" data-c="${i}" aria-label="All ${l.length} in ${c || "Other"}">${l.slice(3, 7).map((a) => iconSvg(a.id)).join("")}</button>`}</div><button class="ln2" data-c="${i}">${c || "Other"}${l.length > 7 ? ` <small>${l.length.toLocaleString("en-US")}</small>` : ""}</button></div>`; }).join("")}</div>`;
    $$("[data-c]", body).forEach((b) => b.onclick = () => { const [c, l] = cats[b.dataset.c]; category(c, l, b.closest(".lc").firstElementChild); }); wire(body);
  }
  function wire(b) { $$("[data-go]", b).forEach((x) => { if (x._w) return; x._w = 1; x.onclick = () => { if (x._held) return void (x._held = 0); openApp(x.dataset.go, $(".ico", x)); }; let t; x.onpointerdown = (e) => { x.classList.add("down"); t = setTimeout(() => { x._held = 1; x.classList.remove("down"); openMenu({ id: "lib", k: "app", app: x.dataset.go }, $(".ico", x)); if (T) { T.kind = "libhold"; T.src = $(".ico", x); T.app = x.dataset.go; } }, S.hold); }; x.onpointerup = x.onpointerleave = x.onpointercancel = () => { clearTimeout(t); x.classList.remove("down"); }; }); }
  function category(name, l, from) { const el = h(`<div class="lcat"><div class="lch"><button aria-label="Back">${gl("chevron-left")}</button><h3>${name || "Other"}</h3><span>${l.length.toLocaleString("en-US")} apps</span></div><div class="lbody sc"></div></div>`), root = from.closest(".lib,.drawer"); root.append(el); grid($(".lbody", el), l); const r = rectOf(from), b = rectOf(root), st = Motion.style("library"), o = `${(r.x + r.w / 2 - b.x)}px ${(r.y + r.h / 2 - b.y)}px`; el.style.transformOrigin = o; const fr = st === "Slide up" ? { transform: "translateY(60%)", opacity: 0 } : st === "Fade" ? { opacity: 0 } : { transform: `scale(${Math.max(.3, r.w / b.w)})`, opacity: 0 }; Motion.play(el, [fr, { transform: "none", opacity: 1 }], "library"); const close = () => { const a = Motion.play(el, [{ transform: "none", opacity: 1 }, fr], "library", { fill: "forwards", long: .7 }); a.onfinish = () => el.remove(); R.cat = null; }; $("button", el).onclick = close; R.cat = close; }
  // Only the rows on screen exist, so 1,000 apps cost the same as 20.
  function virtual(body, rows, rh, draw) { const box = h(`<div class="vbox" style="height:${rows * rh + 24}px"></div>`); body.innerHTML = ""; body.append(box); let a = -1, b = -1; const f = () => { const s = Math.max(0, (body.scrollTop / rh | 0) - 2), e = Math.min(rows, s + Math.ceil((body.clientHeight || G.H) / rh) + 5); if (s === a && e === b) return; a = s; b = e; box.innerHTML = ""; for (let i = s; i < e; i++) { const r = h(`<div class="vr" style="transform:translateY(${i * rh}px);height:${rh}px">${draw(i)}</div>`); box.append(r); } wire(box); }; body.onscroll = f; f(); return f; }
  function grid(body, l) { l = sorted(l); const w = Math.min(G.W, 1100) - 24, c = libCols(), rh = Math.min(G.icon * S.libIcon / 100, w / c * .86) * (S.libNames ? 1.62 : 1.35) * S.libRow / 100; body.classList.add("gridv"); body.style.setProperty("--lc", c); virtual(body, Math.ceil(l.length / c), rh, (i) => l.slice(i * c, i * c + c).map(laBtn).join("")); }
  function list(body, l, q) {
    if (!l.length) return void (body.innerHTML = `<p class="none">No app matches “${esc(q)}”.</p><button class="every">${gl("search")}Search everything</button>`, $(".every", body).onclick = () => { closeDrawer(); openSearch(); const i = $("input", E.spot); i.value = q; results(q); }); const rowsA = []; let last = ""; const at = {}; sorted(l).forEach((a) => { const c = nameOf(a.id)[0].toUpperCase(); if (c !== last && S.libSort === "Name" && !q) { at[c] = rowsA.length; rowsA.push(c); last = c; } rowsA.push(a); }); const rh = 58 * S.libRow / 100;
    virtual(body, rowsA.length, rh, (i) => typeof rowsA[i] === "string" ? `<h4>${rowsA[i]}</h4>` : `<button class="la lrow" data-go="${rowsA[i].id}"><span class="ico">${iconSvg(rowsA[i].id)}</span><span>${esc(nameOf(rowsA[i].id))}</span></button>`);
    const root = body.parentNode; $(".az", root)?.remove(); if (S.libLetters && Object.keys(at).length > 6) { const az = h(`<div class="az" aria-hidden="true">${"ABCDEFGHIJKLMNOPQRSTUVWXYZ".split("").map((c) => `<i>${c}</i>`).join("")}</div>`); root.append(az); const go = (e) => { const r = az.getBoundingClientRect(), c = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"[clamp((e.clientY - r.top) / r.height * 26 | 0, 0, 25)]; const k = Object.keys(at).find((x) => x >= c); if (k) { body.scrollTop = at[k] * rh; haptic(3); } }; az.onpointerdown = (e) => { e.preventDefault(); e.stopPropagation(); az.setPointerCapture(e.pointerId); go(e); az.onpointermove = go; }; az.onpointerup = () => az.onpointermove = null; }
  }
  function buildSides() {
    side.lib._built = true; libHtml(side.lib);
    const t = new Date(); side.today.innerHTML = R.size === "None" ? `<div class="td"><h2>Today</h2><p class="none">No widgets here yet. Touch and hold the home screen, then Edit, Add a widget.</p></div>` : `<div class="td"><h2>${t.toLocaleDateString("en-US", { weekday: "long" })}<small>${t.toLocaleDateString("en-US", { month: "long", day: "numeric" })}</small></h2><div class="tg">${(Locks.decoy ? [["weather", "M"], ["clock", "S"], ["battery", "S"], ["music", "M"]] : [["calendar", "M"], ["weather", "S"], ["rings", "S"], ["battery", "M"], ["notes", "M"], ["music", "M"]]).map(([w, s]) => `<div class="tw s${s}"><div class="wg ${Data.WID[w].cls}">${Data.WID[w].html(s)}</div></div>`).join("")}</div></div>`;
  }
  const dP = new Value(0, (p) => { const st = Motion.style("library"), q = 1 - p, k = Motion.size("library"); E.drawer.style.transform = st === "Fade" ? "" : st === "Zoom" ? `scale(${1 - q * .3 * k})` : `translateY(${q * (st === "Blur in" ? .35 : 1) * G.H}px)`; E.drawer.style.opacity = st === "Slide up" ? clamp(p * 6, 0, 1) : smooth(p * 1.3); E.drawer.style.visibility = p < .005 ? "hidden" : "visible"; blur("drawer", p); behind("drawer", 1 - p * .08, 1 - smooth(p * 1.6)); });
  function openDrawer(v = 0) { if (!R.drawer) { libHtml(E.drawer, true); const c = h(`<button class="grab" aria-label="Close"></button>`); E.drawer.prepend(c); c.onclick = closeDrawer; if (Motion.style("library") === "Cascade") $$(".la", E.drawer).slice(0, 40).forEach((e, i) => Motion.play(e, [{ translate: "0 60px", opacity: 0 }, { translate: "0 0", opacity: 1 }], "library", { delay: i * 14 })); } R.drawer = true; E.drawer.classList.add("on"); dP.go(1, "library", { v }); if (S.libKeyboard) setTimeout(() => $(".lbar input", E.drawer)?.focus({ preventScroll: true }), 80); }
  function closeDrawer() { if (!R.drawer) return; R.drawer = false; E.drawer.classList.remove("on"); dP.go(0, Object.assign(Motion.cfg("library"), { z: 1.05 })); }

  // ---------- long-press menu ----------
  function openMenu(it, src, held) {
    closeMenu(true); haptic(14); const r = rectOf(src), isF = it.k === "folder", isW = it.k === "widget", lib = it.id === "lib"; const A = [];
    if (it.k === "app") { const q = { messages: ["New message", "pencil"], camera: ["Take a photo", "camera"], ...(Locks.decoy ? {} : { phone: ["Call Maya", "phone"] }), notes: ["New note", "notebook-pen"], maps: ["Directions home", "map-pin"], calendar: ["New event", "plus"], settings: ["Animations", "sparkles", () => openSettings("animations")] }[it.app] || ["Open", "external-link"]; A.push([q[0], q[1], q[2] || (() => openApp(it.app, src))]); A.push(["App info", "info", () => toast("Opens the phone's own App info page")]); }
    if (isF) A.push(["Rename", "pencil", () => { openFolder(it); setTimeout(() => $(".fname", E.fold)?.focus(), 420); }], [it.big ? "Normal size" : "Large folder", "layout-grid", () => { snap(); it.big = !it.big; render(); }]);
    if (isW) { if (!Data.WID[it.w[it.at]].only) A.push(["sizes"]); if (it.w.length > 1) A.push(["Next in stack", "layers", () => turn(it, 1)]); A.push(["Add to stack", "plus", () => gallery(it)]); }
    A.push(0); if (!lib) A.push(["Edit home screen", "smartphone", () => setEdit(true)]); if (it.k === "app") { A.push(["Customize app", "palette", () => openSettings("app:" + it.app)]); if (lib) A.push(["Add to home screen", "plus", () => { snap(); const x = { id: "h-" + it.app + Date.now(), k: "app", app: it.app }; H.pages[H.pages.length - 1].push(x); render(); enter(x.id); toast(`${nameOf(it.app)} added to the last page`, true); }]); if (it.app !== "settings") { const on = Locks.sec.pin && Locks.sec.locked.has(it.app), nm = nameOf(it.app); A.push([on ? "Remove lock" : "Lock app", on ? "lock-open" : "lock", () => { if (!Locks.sec.pin) return Locks.choose("pin", () => { Locks.toggle(it.app); toast(`${nm} is locked`); }); const go = () => { Locks.toggle(it.app); toast(on ? `${nm} opens without a PIN` : `${nm} is locked`); }; on ? Locks.confirm(go) : go(); }]); }
      A.push(["Hide app", "eye-off", () => { snap(); R.hidden.add(it.app); each((l) => l.filter((x) => !(x.k === "app" && x.app === it.app))); render(); buildSides(); toast(`${nameOf(it.app)} is hidden. Find it in Settings, Privacy and hidden apps.`, true); }]); }
    if (!lib) A.push([isW ? "Remove widget" : isF ? "Remove folder" : "Remove app", "trash-2", () => remove(it), "red"]);
    const el = h(`<div class="mn" role="menu">${A.map((a, i) => a === 0 ? "<hr>" : a[0] === "sizes" ? `<div class="szs">${["S", "M", "L"].map((s) => `<button class="${it.size === s ? "on" : ""}" data-s="${s}" aria-label="${{ S: "Small", M: "Medium", L: "Large" }[s]}"><i class="z${s}"></i></button>`).join("")}</div>` : `<button role="menuitem" data-i="${i}" class="${a[3] || ""}"><span>${a[0]}</span>${gl(a[1])}</button>`).join("")}</div>`);
    const cl = h(`<div class="mi"></div>`); cl.style.cssText = `left:${r.x}px;top:${r.y}px;width:${r.w}px;height:${r.h}px`; cl.append(src.cloneNode(true)); E.menul.innerHTML = `<div class="mscrim"></div>`; E.menul.append(cl, el); E.menul.classList.add("on"); src.style.visibility = "hidden";
    const mw = el.offsetWidth, mh = el.offsetHeight, below = r.y + r.h + 12 + mh < G.H - 14; let x = clamp(r.x + r.w / 2 > G.W / 2 ? r.x + r.w - mw : r.x, 12, G.W - mw - 12), y = below ? r.y + r.h + 12 : r.y - mh - 12; if (y < 14) { y = clamp(r.y, 14, G.H - mh - 14); x = r.x > G.W / 2 ? Math.max(8, r.x - mw - 12) : Math.min(G.W - mw - 8, r.x + r.w + 12); } el.style.left = x + "px"; el.style.top = y + "px"; el.style.transformOrigin = `${clamp(r.x + r.w / 2 - x, 0, mw)}px ${below ? -6 : mh + 6}px`;
    const st = Motion.style("menu"), k = Motion.size("menu"), fr = { "Grow from icon": { transform: "scale(.2)", opacity: 0 }, "Drop down": { transform: `translateY(${(below ? -30 : 30) * k}px) scaleY(.6)`, opacity: 0 }, "Fade": { opacity: 0 }, "Swing": { transform: `perspective(600px) rotateX(${below ? -80 : 80}deg)`, opacity: 0 }, "Slide": { transform: `translateX(${r.x > G.W / 2 ? 80 : -80}px)`, opacity: 0 } }[st];
    Motion.play(el, [fr, { transform: "none", opacity: 1 }], "menu"); Motion.play(cl, [{ scale: .9 }, { scale: isW ? 1.02 : 1.12 }], "menu", { fill: "both" }); $(".mscrim", E.menul).animate([{ opacity: 0 }, { opacity: 1 }], { duration: 220 * Motion.slow, fill: "both" });
    $$("button[data-i]", el).forEach((b) => b.onclick = () => { const f = A[b.dataset.i][2]; closeMenu(); f(); }); $$("[data-s]", el).forEach((b) => b.onclick = () => { closeMenu(); snap(); it.size = b.dataset.s; delete it.wh; render(); }); $(".mscrim", E.menul).onpointerdown = (e) => { e.stopPropagation(); closeMenu(); };
    R.menu = { el, src, fr, cl, it };
  }
  function closeMenu(now) { const m = R.menu; if (!m) return; R.menu = null; m.src.style.visibility = ""; if (now) { E.menul.className = "menul lay"; E.menul.innerHTML = ""; return; } m.cl.remove(); Motion.play(m.src, [{ scale: 1.12 }, { scale: 1 }], "menu"); m.el.animate([{ transform: "none", opacity: 1 }, m.fr], { duration: 170 * Motion.slow, easing: "ease-in", fill: "forwards" }); const s = $(".mscrim", E.menul); s.style.pointerEvents = "none"; s.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 200 * Motion.slow, fill: "forwards" }).onfinish = () => { if (!R.menu) { E.menul.className = "menul lay"; E.menul.innerHTML = ""; } }; }

  // ---------- changing things, with undo ----------
  const snap = () => { R.undo.push(JSON.stringify({ H, hidden: [...R.hidden], gone: [...R.gone], custom: R.custom, hide: H.pages.map((p) => !!p.hide) })); if (R.undo.length > 40) R.undo.shift(); };
  function undo() { const s = R.undo.pop(); if (!s) return toast("Nothing to undo"); const o = JSON.parse(s); H = o.H; H.pages.forEach((p, i) => p.hide = o.hide[i]); R.hidden = new Set(o.hidden); R.gone = new Set(o.gone); R.custom = o.custom; closeFolder(); render(); side.lib._built = false; if (R.off) buildSides(); toast("Undone"); }
  function each(f) { H.dock = f(H.dock); H.pages = H.pages.map((p) => { const q = f(p); q.hide = p.hide; q.forEach((x) => { if (x.k === "folder") x.items = f(x.items); }); return q.hide !== undefined ? q : q; }); tidy(); }
  function tidy() { H.pages.forEach((p, i) => { const q = p.filter((x) => x.k !== "folder" || x.items.length); if (q.length !== p.length) { q.hide = p.hide; H.pages[i] = q; } }); }
  function where(id) { let r = null; H.dock.forEach((x, i) => x.id === id && (r = { list: H.dock, i, dock: true })); H.pages.forEach((p, k) => p.forEach((x, i) => { if (x.id === id) r = { list: p, i, page: k }; if (x.k === "folder") x.items.forEach((y, j) => y.id === id && (r = { list: x.items, i: j, folder: x })); })); return r; }
  function take(id) { const w = where(id); return w ? w.list.splice(w.i, 1)[0] : null; }
  function remove(it) {
    const go = () => { snap(); take(it.id); tidy(); if (R.folder) { fillFolder(); if (!R.folder.it.items.length) closeFolder(); } render(); haptic(8); toast(`${it.k === "app" ? nameOf(it.app) : it.k === "folder" ? it.name : "Widget"} removed`, true); };
    if (it.k !== "app") return it.k === "folder" ? ask(`Remove “${esc(it.name)}”?`, `Its ${it.items.length} apps stay in All apps.`, [["Remove folder", go, "red"], ["Cancel"]]) : go();
    ask(`Remove “${esc(nameOf(it.app))}”?`, "Taking it off the home screen keeps it in All apps.", [["Uninstall app", () => { snap(); R.gone.add(it.app); each((l) => l.filter((x) => x.app !== it.app)); if (R.folder) closeFolder(); render(); side.lib._built = false; toast(`${nameOf(it.app)} uninstalled`, true); }, "red"], ["Remove from home screen", go], ["Cancel"]]);
  }
  function ask(t, d, btns) { E.alert.innerHTML = `<div class="ab" role="alertdialog"><h3>${t}</h3><p>${d}</p>${btns.map((b, i) => `<button data-i="${i}" class="${b[2] || ""}">${b[0]}</button>`).join("")}</div>`; E.alert.classList.add("on"); const b = $(".ab", E.alert); Motion.play(b, [{ scale: 1.16, opacity: 0 }, { scale: 1, opacity: 1 }], "sheet"); $$("button", b).forEach((x) => x.onclick = () => { E.alert.classList.remove("on"); E.alert.innerHTML = ""; const f = btns[x.dataset.i][1]; f && f(); }); $("button:last-child", b).focus(); }
  let toastT; function toast(t, un) { E.toast.innerHTML = `<span>${esc(t)}</span>${un ? "<button>Undo</button>" : ""}`; E.toast.classList.add("on"); clearTimeout(toastT); toastT = setTimeout(() => E.toast.classList.remove("on"), un ? 6000 : 2600); if (un) $("button", E.toast).onclick = () => { E.toast.classList.remove("on"); typeof un === "function" ? un() : undo(); Settings.redraw(); }; }

  // ---------- tidying up (tidy.js works it out) and new apps ----------
  const cells = () => { const l = V.filter((v) => !H.pages[v.src].hide && v.cells.length).map((v) => v.cells); return l.length ? l : [[]]; };
  function tidyUp(p) {
    const doIt = () => { snap(); R.tidied = R.undo[R.undo.length - 1]; const hid = H.pages.filter((q) => q.hide); H.pages = p.pages.map((l) => l.slice().sort((a, b) => a.r - b.r || a.c - b.c).map((c) => { c.it.cell = c.r * 100 + c.c; return c.it; })).concat(hid); H.dock = p.dock; dev.classList.add("tidying"); render(); pos.set(clamp(near(), 0, n - 1)); setTimeout(() => dev.classList.remove("tidying"), 900 * Motion.slow); haptic(10); const w = Tidy.words(p); toast("Tidied up. " + w[0].toUpperCase() + w.slice(1).replace(/things? moves?/, (x) => x.replace(/moves?/, "moved")) + ".", true); };
    if (topApp()) { goHome(); setTimeout(doIt, 520 * Motion.slow); } else doIt();
  }
  function tidyBack() { const s = R.tidied; if (!s) return; R.tidied = null; const go = () => { R.undo.push(s); undo(); }; if (topApp()) { goHome(); setTimeout(go, 520 * Motion.slow); } else go(); }
  // Mixes up the sample home screen, so there is something to tidy up.
  function mess() { load("A few"); const P = H.pages, sw = (p, i, q, j) => { const t = P[p][i]; P[p][i] = P[q][j]; P[q][j] = t; }; sw(0, 4, 1, 6); sw(0, 7, 1, 9); sw(0, 9, 2, 3); sw(0, 11, 1, 12); sw(0, 14, 1, 3); P[2].push(...P[0].splice(12, 2), ...P[1].splice(10, 2)); P.push(P[1].splice(8, 3)); P.forEach((l, p) => { const c = pack(l.map((x) => (delete x.cell, x)))[0]; let gap = 0; c.forEach((x, i) => { if (x.w * x.h > 1) { x.it.cell = x.r * 100 + x.c; return; } if ((i * 5 + p * 3) % 7 === 0) gap++; const k = Math.min(G.cols * G.rows - 1, x.r * G.cols + x.c + gap); x.it.cell = (k / G.cols | 0) * 100 + k % G.cols; }); }); S.free = true; render({ still: true }); }
  // A store has installed an app. Where its icon goes is a setting.
  function install() {
    const a = Data.fresh(R.size); if (!a) return toast("That was the last sample app"); side.lib._built = false; if (R.off) buildSides(); if (!S.newApps) return toast(`${a.name} is installed. Find it in All apps.`);
    snap(); const it = { id: "h-" + a.id + Date.now(), k: "app", app: a.id }; let where_ = "";
    const f = S.newWhere === "A folder that fits" ? H.pages.flat().filter((x) => x.k === "folder" && x.items.filter((y) => a.cat && appOf(y.app).cat === a.cat).length * 2 > x.items.length)[0] : null;
    if (f) { f.items.push(it); where_ = `in “${f.name}”`; } else {
      const open = H.pages.map((p, i) => i).filter((i) => !H.pages[i].hide); let at = -1, cell = 0; const spot = (i, end) => { const c = pack(H.pages[i]); if (c.length > 1) return -1; const used = new Set(); let lastC = -1; c[0].forEach((x) => { for (let y = x.r; y < x.r + x.h; y++) for (let k = x.c; k < x.c + x.w; k++) { used.add(y * G.cols + k); lastC = Math.max(lastC, y * G.cols + k); } }); for (let k = end ? lastC + 1 : 0; k < G.cols * G.rows; k++) if (!used.has(k)) return k; return -1; };
      for (const i of S.newWhere === "First free spot" ? open : open.slice(-1)) { const k = spot(i, S.newWhere !== "First free spot"); if (k >= 0) { at = i; cell = k; break; } } if (at < 0) { H.pages.push([]); at = H.pages.length - 1; cell = 0; } it.cell = (cell / G.cols | 0) * 100 + cell % G.cols; H.pages[at].push(it); where_ = `on page ${open.indexOf(at) < 0 ? open.length + 1 : open.indexOf(at) + 1}`; }
    render(); if (!f) { enter(it.id); const v = V.findIndex((q) => q.cells.some((c) => c.it === it)); if (v >= 0) goPage(v); } toast(`${a.name} is installed and ${where_}`, true);
  }

  // ---------- edit mode and dragging ----------
  function setEdit(on) {
    if (R.edit === on) return; if (on && S.lockLayout) return toast("The layout is locked. Unlock it in Settings, Home screen."); R.edit = on; dev.classList.toggle("editing", on); dev.dataset.jig = Motion.style("editfx"); haptic(on ? 14 : 5); closeMenu();
    if (R.place) unplace(); if (on) { if (S.free) freeze(); H.pages.push([]); } else { const cur = near(), keep = V[cur] && H.pages[V[cur].src]; const l = H.pages.filter((p) => p.length); H.pages = l.length ? l : [[]]; render(); const k = V.findIndex((v) => H.pages[v.src] === keep); if (cur >= 0 && cur < 99 && R.off < .5) pos.set(clamp(k < 0 ? n - 1 : k, 0, n - 1)); if (R.sheet) closeSheet(); return showDots(); }
    render(); E.dots.classList.add("on");
  }
  // Fixes every icon to its cell. A page that overflows on this screen becomes real pages first, so nothing jumps.
  function freeze() { if (V.some((v) => v.over)) { const l = []; V.forEach((v, i) => { const p = v.cells.map((c) => c.it); p.hide = H.pages[v.src].hide; l.push(p); v.src = i; v.over = 0; }); H.pages = l; } V.forEach((v) => v.cells.forEach((c) => c.it.cell = c.r * 100 + c.c)); }
  let D = null;
  function startDrag(el, p) { const it = el._it; if (!R.edit) setEdit(true); if (!where(it.id)) return; snap(); closeMenu(true); grab(it, $(".ico", el), p); el.classList.add("ghost"); D.ghost = el; }
  // Drags something that is not on the home screen yet: a widget from the picker, an app from All apps.
  function bring(it, src, p) { if (S.lockLayout) return toast("The layout is locked. Unlock it in Settings, Home screen."); const r = rectOf(src); if (!R.edit) setEdit(true); snap(); grab(it, src, p); D.fresh = true; if (near() < 0 || near() >= n) goPage(clamp(near(), 0, n - 1)); const w = it.k === "widget" ? it.size === "W" ? G.aw : span(it)[0] * G.cw - (G.cw - G.icon) : G.icon; D.k0 = Math.min(1, w / r.w); D.place(); }
  function grab(it, src, p) {
    const r = rectOf(src), st = Motion.style("drag"), k = Motion.size("drag"), c = h(`<div class="dg"></div>`), cl = src.cloneNode(true); c.append(cl); cl.style.visibility = ""; c.style.cssText = `width:${r.w}px;height:${r.h}px;--ic:${r.w}px`; E.dragl.append(c);
    D = { it, c, ox: p.x - r.x, oy: p.y - r.y, x: p.x, y: p.y, w: r.w, h: r.h, tilt: 0, k0: 1, lift: new Value(0, () => place()), t: 0, base: H.pages.map((q) => q.map((x) => [x.id, x.cell])) }; D.lift.go(1, "drag"); dev.classList.add("dragging"); haptic(10);
    function place() { if (!D) return; const l = D.lift.x, s = (1 + (st === "Flat" ? 0 : (it.k === "widget" ? .04 : .14) * k) * l) * lerp(1, D.k0, clamp(l, 0, 1)); c.style.transform = `translate3d(${D.x - D.ox}px,${D.y - D.oy}px,0) scale(${s}) rotate(${st === "Lift and tilt" ? 5 * l * k : st === "Swing" ? D.tilt : 0}deg)`; } D.place = place; place();
  }
  // Puts an item on a cell and moves whatever was there to the nearest free spot. Returns false when the page is full.
  function putFree(list, it, col, row, base, spill) {
    if (base) list.forEach((x) => { const b = base.find((y) => y[0] === x.id); if (b && x !== it) x.cell = b[1]; }); const [w, hh] = span(it); col = clamp(col, 0, G.cols - w); row = clamp(row, 0, G.rows - hh); const used = new Set(), key = (c, r) => r * 100 + c;
    const cells = (x, c, r) => { const [a, b] = span(x), o = []; for (let i = 0; i < a; i++) for (let j = 0; j < b; j++) o.push(key(c + i, r + j)); return o; }; const mine = cells(it, col, row); mine.forEach((k) => used.add(k)); const out = [];
    list.forEach((x) => { if (x === it || x.cell == null) return; const l = cells(x, x.cell % 100, x.cell / 100 | 0); if (l.some((k) => mine.includes(k))) out.push(x); else l.forEach((k) => used.add(k)); }); const to = [];
    for (const x of out) { const [a, b] = span(x), c0 = x.cell % 100, r0 = x.cell / 100 | 0; let best = null, bd = 1e9; for (let r = 0; r + b <= G.rows; r++) for (let c = 0; c + a <= G.cols; c++) { const d = Math.hypot(c - c0, (r - r0) * 1.1); if (d < bd && !cells(x, c, r).some((k) => used.has(k))) { bd = d; best = [c, r]; } } if (!best) { if (!spill) return false; spill.push(x); continue; } cells(x, ...best).forEach((k) => used.add(k)); to.push([x, key(...best)]); }
    to.forEach(([x, k]) => x.cell = k); it.cell = key(col, row); return true;
  }
  function dropAt(it, cx, cy) { const v = V[clamp(near(), 0, n - 1)], list = H.pages[v.src]; if (S.free) { const [w, hh] = span(it), old = list.slice(); take(it.id); list.push(it); if (!putFree(list, it, Math.round((cx - G.mx) / G.cw - w / 2), Math.round((cy - G.top) / G.ch - hh / 2))) {
      // The page is full: what had to make room moves on to the next page with a gap, or to a new page.
      const sp = []; putFree(list, it, Math.round((cx - G.mx) / G.cw - w / 2), Math.round((cy - G.top) / G.ch - hh / 2), null, sp);
      for (const x of sp) { list.splice(list.indexOf(x), 1); const [a, b] = span(x); let done = false; for (let p = H.pages.indexOf(list) + 1; !done; p++) { if (!H.pages[p]) H.pages.push([]); const q = H.pages[p], used = new Set(); if (q.hide) continue; q.forEach((y) => { if (y.cell == null) return; const [c, d] = span(y); for (let i = 0; i < c; i++) for (let j = 0; j < d; j++) used.add(y.cell + i + j * 100); }); for (let rr = 0; rr + b <= G.rows && !done; rr++) for (let c = 0; c + a <= G.cols && !done; c++) { let ok = true; for (let i = 0; i < a; i++) for (let j = 0; j < b; j++) if (used.has((rr + j) * 100 + c + i)) ok = false; if (ok) { x.cell = rr * 100 + c; q.push(x); done = true; } } } }
    } return true; } const gx = (cx - G.mx) / G.cw, gy = (cy - G.top) / G.ch, at = v.cells.find((c) => c.it !== it && gx >= c.c && gx < c.c + c.w && gy >= c.r && gy < c.r + c.h); take(it.id); const i = at ? list.indexOf(at.it) + (gx - at.c > at.w / 2 ? 1 : 0) : list.length; list.splice(i, 0, it); return true; }
  // The same without dragging: tap a widget, then tap where it should go.
  function placeMode(it) { closeSheet(); if (!R.edit) setEdit(true); R.place = it; dev.classList.add("placing"); E.hint.innerHTML = `<span>Tap where it should go</span><button>Cancel</button>`; $("button", E.hint).onclick = () => unplace(); }
  function unplace() { R.place = null; dev.classList.remove("placing"); }
  function moveDrag(p, vx) {
    if (!D) return; D.x = p.x; D.y = p.y; D.tilt = lerp(D.tilt, clamp(vx / 60, -26, 26) * Motion.size("drag"), .25); D.place();
    const cx = p.x - D.ox + D.w / 2, cy = p.y - D.oy + D.h / 2; if (p.y < G.top * .9 && D.fresh) { wait(null); D.off = true; return dev.classList.add("dropoff"); } if (D.off) { D.off = false; dev.classList.remove("dropoff"); }
    if (R.folder && !R.folder.closing) { const b = R.folder.box, inside = p.x > b.x - 10 && p.x < b.x + b.w + 10 && p.y > b.y - 30 && p.y < b.y + b.h + 20; if (!inside) return wait("out", 260, () => { const f = R.folder.it; take(D.it.id); (H.pages[V[clamp(near(), 0, n - 1)].src]).push(D.it); closeFolder(); tidy(); render(); mark(); if (!f.items.length) render(); }); const over = [...R.folder.items.values()].find((e) => { const r = rectOf(e); return e._it !== D.it && Math.abs(r.x + r.w / 2 - cx) < r.w * .42 && Math.abs(r.y + r.h / 2 - cy) < r.h * .42; }); return over ? wait("f" + over._it.id, 170, () => { const w = where(over._it.id); if (!w) return; const i = w.i; take(D.it.id); w.list.splice(i, 0, D.it); fillFolder(); mark(); }) : wait(null); }
    const still = D.put && Math.hypot(D.put[0] - cx, D.put[1] - cy) < Math.min(G.cw, G.ch) * .3, did = () => { D.put = [cx, cy]; render(); mark(); }, wide = D.it.k === "widget" || D.it.big, z = Math.min(Math.max(30, G.mx + G.cw * .28) * S.dragEdge / 100, G.mx + G.cw * .42), sd = wide ? 14 : z;
    const L_ = near() > 0 && (Math.min(p.x, wide ? p.x : cx) < sd), R_ = near() < n - 1 && (Math.max(p.x, wide ? p.x : cx) > G.W - sd); if (L_ || R_) return wait(L_ ? "L" : "R", D.turns ? 650 : 380, () => { goPage(near() + (L_ ? -1 : 1)); D.turns = 1; D.key = D.put = D.spot = null; }); D.turns = 0;
    // over the dock
    const dk = rectOf(E.dock); if (S.dock && D.it.k !== "widget" && cx > dk.x - 10 && cx < dk.x + dk.w + 10 && cy > dk.y - 8 && cy < dk.y + dk.h + 20) { const w = where(D.it.id) || {}, cnt = H.dock.length + (w.dock ? 0 : 1); if (cnt > S.dockMax) { return wait(null); } const f = G.side ? cy - dk.y : cx - dk.x, per = G.dRows > 1 ? G.dk.per : cnt, a = Math.min(per, cnt), i = clamp(clamp(Math.floor((f / G.dk.len) * (a + (S.dockSearch !== "Off" ? 1 : 0)) - G.dk.sh), 0, a - 1) + (G.dRows > 1 && cy - dk.y > dk.h / 2 ? per : 0), 0, cnt - 1); if (w.dock && (w.i === i || still)) return wait(null); return wait("d" + i, 120, () => { take(D.it.id); H.dock.splice(i, 0, D.it); D.spot = null; did(); }); }
    const v = V[clamp(near(), 0, n - 1)], gx = (cx - G.mx) / G.cw, gy = (cy - G.top) / G.ch, col = clamp(Math.floor(gx), 0, G.cols - 1), row = clamp(Math.floor(gy), 0, G.rows - 1); const list = H.pages[v.src]; const at = v.cells.find((c) => c.it !== D.it && col >= c.c && col < c.c + c.w && row >= c.r && row < c.r + c.h);
    if (at) { const ax = G.mx + (at.c + at.w / 2) * G.cw, ay = G.top + (at.r + at.h / 2) * G.ch - (S.labels ? 9 : 0), held = D.key === "m" + at.it.id, near_ = Math.hypot(ax - cx, ay - cy) < (at.it.k === "widget" || at.it.big ? Math.min(at.w * G.cw, at.h * G.ch) * (held ? .42 : .3) : G.icon * (held ? .66 : .4)); if (near_ && D.it.k === "app" && (at.it.k === "folder" && S.dragJoin !== "Never" || at.it.k === "app" && S.dragJoin === "Folders and apps")) return wait("m" + at.it.id, at.it.k === "folder" ? 260 : 420, () => { target(at.it); }, true); if (near_ && at.it.k === "widget" && D.it.k === "widget" && (D.it.size === "W") === (at.it.size === "W")) return wait("m" + at.it.id, 330, () => target(at.it), true); }
    target(null);
    if (S.free) { const [w, hh] = span(D.it), rc = gx - w / 2, rr = gy - hh / 2, o_ = D.spot && D.spot[0] === v.src && Math.abs(rc - D.spot[1]) < .62 && Math.abs(rr - D.spot[2]) < .62 ? D.spot : null, c0 = o_ ? o_[1] : clamp(Math.round(rc), 0, G.cols - w), r0 = o_ ? o_[2] : clamp(Math.round(rr), 0, G.rows - hh); if (D.it.cell === r0 * 100 + c0 && list.includes(D.it)) { D.spot = [v.src, c0, r0]; return wait(null); } return wait("e" + v.src + "," + c0 + "," + r0, at ? 240 : 90, () => { const o = where(D.it.id), old = list.slice(), cells = old.map((x) => x.cell); take(D.it.id); list.push(D.it); if (!putFree(list, D.it, c0, r0, D.base[v.src])) { list.splice(0, list.length, ...old); old.forEach((x, k) => x.cell = cells[k]); if (o && !where(D.it.id)) o.list.splice(o.i, 0, D.it); return; } D.spot = [v.src, c0, r0]; did(); }); }
    if (still || v.cells.some((c) => c.it === D.it && col >= c.c && col < c.c + c.w && row >= c.r && row < c.r + c.h)) return wait(null); // over the gap made for it
    const key = at ? "c" + at.it.id : "e" + v.src;
    wait(key, at ? 240 : 120, () => { const w = where(D.it.id) || {}, i = at ? list.indexOf(at.it) : list.length; if (w.list === list && !at && w.i === list.length - 1) return; take(D.it.id); list.splice(Math.min(i, list.length), 0, D.it); did(); });
  }
  function wait(key, ms, f) { if (D.key === key) return; D.key = key; clearTimeout(D.t); if (key && key[0] !== "m") target(null); if (key) D.t = setTimeout(() => D && f(), ms * Math.min(1.6, Motion.slow)); }
  function target(it) { if (D.tg === it) return; if (D.tg) els.get(D.tg.id)?.classList.remove("mk"); D.tg = it; if (it) { els.get(it.id)?.classList.add("mk"); haptic(8); } }
  function mark() { if (!D) return; D.ghost && D.ghost.classList.remove("ghost"); const e = (R.folder && !R.folder.closing && R.folder.items.get(D.it.id)) || els.get(D.it.id); if (e) { e.classList.add("ghost"); D.ghost = e; } haptic(3); }
  function endDrag() {
    if (!D) return; const d = D, tg = d.tg; clearTimeout(d.t); D = null; dev.classList.remove("dragging", "dropoff"); if (d.fresh) closeSheet(true); const gone = (m) => { R.undo.pop(); take(d.it.id); render(); Motion.play(d.c, [{}, { opacity: 0, scale: .6 }], "remove", { fill: "forwards" }).onfinish = () => d.c.remove(); if (m) toast(m); }; if (d.off) return gone("Nothing was added");
    if (!tg && !where(d.it.id)) { if (!dropAt(d.it, d.x - d.ox + d.w / 2, d.y - d.oy + d.h / 2)) return gone("This page is full. Try another page."); render(); d.ghost = els.get(d.it.id); if (!d.ghost) return gone(); d.ghost.classList.add("ghost"); }
    let el, made; if (tg) { els.get(tg.id)?.classList.remove("mk"); d.ghost && d.ghost.classList.remove("ghost"); const g = els.get(d.it.id); if (g) g._quiet = true; take(d.it.id); if (tg.k === "folder") tg.items.push(d.it); else if (tg.k === "widget") { tg.at = tg.w.length; tg.w.push(...d.it.w); toast("Stacked. Swipe up or down on it.", true); } else { const w = where(tg.id), nf = { id: "f-" + Date.now(), k: "folder", name: appOf(tg.app).cat.split(" ")[0], items: [w.list[w.i], d.it], cell: tg.cell }; w.list[w.i] = nf; els.get(tg.id)._quiet = true; made = nf; } render(); el = els.get((made || tg).id); } else el = d.ghost;
    const r = rectOf($(".ico", el)), done = () => { d.c.remove(); el.classList.remove("ghost"); if (tg) Motion.play($(".ico", el), [{ scale: 1.18 }, { scale: 1 }], "drag"); }; haptic(6);
    const sc = tg ? .3 : 1, x = r.x + (tg ? r.w / 2 - d.w / 2 : 0), y = r.y + (tg ? r.h / 2 - d.h / 2 : 0); Motion.play(d.c, [{ transform: d.c.style.transform }, { transform: `translate3d(${x}px,${y}px,0) scale(${sc * r.w / d.w})`, opacity: tg ? .3 : 1 }], "drag", { fill: "forwards" }).onfinish = done; if (d.fresh) toast(d.it.k === "app" ? `${nameOf(d.it.app)} added` : "Widget added", true);
  }
  function turn(it, d) { if (it.w.length < 2) return; const el = els.get(it.id), clip = $(".wclip", el), old = clip.firstElementChild; it.at = (it.at + d + it.w.length) % it.w.length; const w = Data.WID[it.w[it.at]], nw = h(`<div class="wg ${w.cls}">${w.html(w.only || it.size)}</div>`); clip.append(nw); const st = Motion.style("widget"), k = Motion.size("widget"), y = d * 100; if (S.hapticPage) haptic(4);
    const F = { "Slide": [{ transform: `translateY(${y}%)` }, { transform: `translateY(${-y}%)` }], "Flip": [{ transform: "perspective(600px) rotateX(-180deg)", backfaceVisibility: "hidden" }, { transform: "perspective(600px) rotateX(180deg)", backfaceVisibility: "hidden" }], "Fade": [{ opacity: 0 }, { opacity: 0 }], "Zoom": [{ transform: `scale(${1 + .4 * k})`, opacity: 0 }, { transform: `scale(${1 - .3 * k})`, opacity: 0 }], "Cube": [{ transform: `perspective(600px) translateY(${y}%) rotateX(${-d * 80}deg)`, transformOrigin: d > 0 ? "50% 0" : "50% 100%" }, { transform: `perspective(600px) translateY(${-y}%) rotateX(${d * 80}deg)`, transformOrigin: d > 0 ? "50% 100%" : "50% 0" }] }[st];
    Motion.play(nw, [F[0], { transform: "none", opacity: 1 }], "widget"); Motion.play(old, [{ transform: "none", opacity: 1 }, F[1]], "widget", { fill: "forwards" }).onfinish = () => { old.remove(); dress(el, it, true); }; $$(".wd i", el).forEach((x, i) => x.classList.toggle("on", i === it.at)); $(".lb", el).textContent = w.name; }

  // ---------- sheets: widget gallery, customize, pages, icon editor, quick panel ----------
  const shP = new Value(0, (p) => { const s = E.sheetl.lastElementChild; if (!s) return; const st = Motion.style("sheet"), q = 1 - p, k = Motion.size("sheet"); s.style.transform = st === "Slide up" ? `translateY(${q * 105}%)` : st === "Drop" ? `translateY(${-q * G.H}px)` : st === "Zoom" ? `scale(${1 - q * .3 * k})` : ""; s.style.opacity = st === "Slide up" || st === "Drop" ? 1 : clamp(p, 0, 1); E.sheetl.firstElementChild.style.opacity = clamp(p, 0, 1); });
  function sheet(title, body, cls = "") {
    if (R.sheet) { closeSheet(true); } E.sheetl.innerHTML = `<div class="scrim ${cls.includes("clear") ? "cl" : ""}"></div><div class="sh ${cls}" role="dialog" aria-label="${title}"><div class="shg"><i></i></div>${title ? `<header><h3>${title}</h3><button class="shx" aria-label="Close">${gl("x")}</button></header>` : ""}<div class="shb sc"></div></div>`; $(".shb", E.sheetl).append(body); E.sheetl.classList.add("on"); R.sheet = cls || "sheet"; shP.set(0); shP.go(1, "sheet"); $(".scrim", E.sheetl).onclick = () => closeSheet(); $(".shx", E.sheetl) && ($(".shx", E.sheetl).onclick = () => closeSheet());
    const g = $(".shg", E.sheetl), s = $(".sh", E.sheetl); g.onpointerdown = (e) => { e.stopPropagation(); const y0 = e.clientY; let y = y0, t = e.timeStamp, v = 0; try { g.setPointerCapture(e.pointerId); } catch (x) {} g.onpointermove = (m) => { v = (m.clientY - y) / Math.max(1, m.timeStamp - t); y = m.clientY; t = m.timeStamp; const d = (y - y0) / R.scale; shP.hold(1 - (d > 0 ? d : rubber(d, 300)) / s.offsetHeight / 1.05); }; g.onpointerup = () => { g.onpointermove = null; if (v > .4 || shP.x < .6) closeSheet(); else shP.go(1, "sheet"); }; };
  }
  function closeSheet(now) { if (!R.sheet) return; R.sheet = null; const end = () => { if (!R.sheet) { E.sheetl.classList.remove("away"); E.sheetl.className = "sheetl lay"; E.sheetl.innerHTML = ""; } }; if (now) { shP.set(0); return end(); } shP.go(0, Object.assign(Motion.cfg("sheet"), { z: 1.05 }), { done: end }); }
  function gallery(stack) {
    const SZ = { S: "Small", M: "Medium", L: "Large", W: "Full width" }, b = h(`<div class="gal"><label class="sfield">${gl("search")}<input type="search" id="gal-in" placeholder="Search widgets" aria-label="Search widgets"></label><p class="how">${stack ? "Tap one to add it to the stack." : `${gl("hand")}Hold a widget and drag it to its place, or tap it and then tap the spot.`}</p><div class="gl-l"></div></div>`), l = $(".gl-l", b);
    const mk = (x) => ({ id: "w-" + Date.now(), k: "widget", w: [x.dataset.w], size: x.dataset.s, at: 0 });
    const draw = (q = "") => { const f = Object.entries(Data.WID).filter(([, w]) => w.name.toLowerCase().includes(q) && !(stack && w.only)); l.innerHTML = (f.map(([k, w]) => `<section><h4>${gl(w.icon)}${w.name}</h4><div class="gr">${(stack ? [stack.size] : w.only ? [w.only] : ["S", "M", "L"]).map((s) => `<button class="gw" data-w="${k}" data-s="${s}" aria-label="${w.name}, ${SZ[s]}"><div class="gp s${s}"><div class="wg ${w.cls}">${w.html(s)}</div></div><span>${SZ[s]}</span></button>`).join("")}</div></section>`).join("") || `<p class="none">No widget has that name.</p>`) + `<p class="hint">Widgets from your other apps show up here too. While editing, drag a widget's corner to any size.</p>`;
      $$(".gw", l).forEach((x) => { let t; x.onclick = () => { if (x._held) return void (x._held = 0); if (stack) { snap(); stack.w.push(x.dataset.w); stack.at = stack.w.length - 1; closeSheet(); render(); return toast("Added to the stack. Swipe up or down on it.", true); } placeMode(mk(x)); };
        if (stack) return; x.onpointerdown = (e) => { if (e.button > 0) return; const p0 = pt(e), go = (p) => { clearTimeout(t); x.onpointermove = null; if (D) return; x._held = 1; setTimeout(() => x._held = 0, 1200); const it = mk(x); P.set(e.pointerId, { ...p, x0: p.x, y0: p.y }); T = { id: e.pointerId, kind: "drag", x0: p.x, y0: p.y, x: p.x, y: p.y, t: e.timeStamp, t0: e.timeStamp, vx: 0, vy: 0, target: x }; x.classList.remove("down"); bring(it, $(".gp", x), p); if (!D) { T = null; P.clear(); return; } E.sheetl.classList.add("away"); }; x.classList.add("down"); t = setTimeout(() => go(p0), 260); x.onpointermove = (m) => { const p = pt(m), d = Math.hypot(p.x - p0.x, p.y - p0.y); if (e.pointerType === "mouse" ? d > 6 : false) go(p); else if (d > 10) { clearTimeout(t); x.classList.remove("down"); } }; };
        x.onpointerup = x.onpointercancel = () => { clearTimeout(t); x.onpointermove = null; x.classList.remove("down"); }; }); };
    $("input", b).oninput = (e) => draw(e.target.value.toLowerCase()); $("input", b).onkeydown = (e) => e.stopPropagation(); draw(); sheet(stack ? "Add to stack" : "Add a widget", b, "whole");
  }
  function pagesSheet() { const b = h(`<div class="pgs"></div>`), draw = () => { b.innerHTML = H.pages.map((p, i) => p.length ? `<button class="${p.hide ? "" : "on"}" data-p="${i}" aria-pressed="${!p.hide}"><div class="pt">${pack(p)[0].map((c) => `<i style="grid-column:${c.c + 1}/span ${c.w};grid-row:${c.r + 1}/span ${c.h}">${c.it.k === "app" ? iconSvg(c.it.app) : `<b class="${c.it.k}"></b>`}</i>`).join("")}</div><span>${gl(p.hide ? "circle-x" : "circle-check")}</span></button>` : "").join("") + `<p class="hint">Turn a page off to hide it. Its apps stay where they are.</p>`; b.style.setProperty("--pc", G.cols); b.style.setProperty("--pr", G.rows); $$("[data-p]", b).forEach((x) => x.onclick = () => { const p = H.pages[x.dataset.p]; if (!p.hide && H.pages.filter((q) => q.length && !q.hide).length < 2) return toast("At least one page has to stay on"); p.hide = !p.hide; draw(); render(); }); }; draw(); sheet("Pages", b, "whole"); }
  function quickPanel() {
    const T = [["wifi", "Wi-Fi", 1], ["bluetooth", "Bluetooth", 1], ["plane", "Airplane", 0], ["moon", "Focus", 0], ["zap", "Flashlight", 0], ["lock", "Rotation lock", 1], ["battery-charging", "Saver", 0], ["qr-code", "Scan code", 0]]; const b = h(`<div class="qp"><div class="qt">${T.map(([g, l, o]) => `<button class="${o ? "on" : ""}" aria-pressed="${!!o}">${gl(g)}<span>${l}</span></button>`).join("")}</div><div class="qs"><label>${gl("sun")}<input type="range" id="qp-b" value="70" aria-label="Brightness"></label><label>${gl("music")}<input type="range" id="qp-v" value="45" aria-label="Volume"></label></div><div class="qm"><div class="art"></div><div><b>Paper Lanterns</b><span>The Quiet Hours</span></div>${gl("pause")}</div></div>`); $$(".qt button", b).forEach((x) => x.onclick = () => { x.classList.toggle("on"); haptic(6); Motion.play(x, [{ scale: .86 }, { scale: 1 }], "press"); }); sheet("", b, "clear quick");
  }
  function editMenu() { const b = h(`<div class="em">${[["Add a widget", "blocks"], ["App icons", "layout-grid"], ["Wallpaper", "image"], ["Ready-made styles", "wand-sparkles"], ["Animations", "sparkles"], ["Page overview", "layers"], ["Tidy up", "wand-sparkles"], ["All settings", "settings"]].map(([t, g], i) => `<button data-i="${i}">${gl(g)}<span>${t}</span></button>`).join("")}</div>`); $$("button", b).forEach((x, i) => x.onclick = () => { closeSheet(true); [() => gallery(), () => openSettings("icons"), () => openSettings("walls"), () => openSettings("styles"), () => openSettings("animations"), pagesSheet, () => openSettings("tidy"), () => openSettings()][i](); }); sheet("Edit home screen", b); }
  E.ebar.onclick = (e) => { const k = e.target.dataset.e; if (k === "done") setEdit(false); if (k === "menu") editMenu(); };

  // ---------- lock and icon arrival ----------
  const lP = new Value(0, (p) => { E.lock.style.transform = `translateY(${-(1 - p) * 104}%)`; E.lock.style.visibility = p < .01 ? "hidden" : "visible"; });
  function lock() { closeAll(); Locks.hide(); Locks.screenOff(); R.locked = true; const d = new Date(); E.lock.innerHTML = `<div class="lkw"></div><p>${d.toLocaleDateString("en-US", { weekday: "long", month: "long", day: "numeric" })}</p><h2>${clockText()}</h2><span>Swipe up to unlock</span>`; const w = $(".lkw", E.lock); const lk = Walls.lockSlots(); if (lk) { const c = document.createElement("canvas"); c.width = G.W; c.height = G.H; Walls.final(c.getContext("2d"), G.W, G.H, lk[Math.min(Walls.dark() ? 1 : 0, lk.length - 1)], 1); w.style.backgroundImage = `url(${c.toDataURL("image/jpeg", .85)})`; } else w.style.background = "linear-gradient(#4b5563,#1f2937)"; lP.go(1, Object.assign(Motion.cfg("sheet"), {})); dev.classList.add("locked"); }
  function unlock(v = 0) { if (!R.locked) return; R.locked = false; dev.classList.remove("locked"); lP.go(0, Object.assign(Motion.cfg("arrive"), { z: 1 }), { v }); haptic(10); Walls.home(); if (Locks.home) Locks.askHome(() => arrive(0)); else arrive(120); }
  function arrive(wait0 = 0) {
    const st = Motion.style("arrive"), k = Motion.size("arrive"), o = S.anim.arrive || {}, stag = o.stagger == null ? 22 : o.stagger, order = o.order || "From the middle"; const l = [...$$(".it", pagesEl[clamp(near(), 0, n - 1)] || E.pager), ...$$(".it", E.dock)];
    l.forEach((el, i) => { const r = rectOf(el), x = r.x + r.w / 2 - G.W / 2, y = r.y + r.h / 2 - G.H / 2, D0 = Math.hypot(x, y) / 100; const dl = { "From the middle": D0, "From the edges": Math.max(0, 5 - D0), "Top to bottom": (y + G.H / 2) / 100, "Bottom to top": (G.H / 2 - y) / 100, "All at once": 0, "Random": (i * 37 % 11) / 1.5 }[order] * stag * 1.4;
      const F = { "Fly in": { transform: `translate(${x * .9 * k}px,${y * .9 * k}px) scale(${1 + .9 * k})`, opacity: 0 }, "Rise": { transform: `translateY(${120 * k}px)`, opacity: 0 }, "Fade": { opacity: 0 }, "Wave": { transform: `translateY(${-70 * k}px) rotate(${-12 * k}deg)`, opacity: 0 }, "Rain": { transform: `translateY(${-G.H * .8}px)` }, "Spin in": { transform: `rotate(${-200 * k}deg) scale(0)`, opacity: 0 }, "Zoom out": { transform: `scale(${1 + 2 * k})`, opacity: 0 }, "Shuffle": { transform: `translate(${-x}px,${-y}px) rotate(${(i % 2 ? 40 : -40) * k}deg) scale(.6)`, opacity: 0 } }[st]; Motion.play($(".in", el), [F, { transform: "none", opacity: 1 }], "arrive", { delay: wait0 + dl }); });
    if (Motion.style("wall") !== "Still") { const v = new Value(1, (x) => { wz = x; wallMove(); }); v.set(1); v.go(0, "arrive"); }
  }
  function badge(id = "messages") { R.badges[id] = (R.badges[id] || 0) + 1; render(); const st = Motion.style("badge"), k = Motion.size("badge"), F = { "Pop": [{ scale: 0 }, { scale: 1 }], "Pulse": [{ scale: 1 + .7 * k }, { scale: 1 }], "Drop": [{ translate: `0 ${-50 * k}px`, opacity: 0 }, { translate: "0 0", opacity: 1 }], "Fade": [{ opacity: 0 }, { opacity: 1 }] }[st]; els.forEach((el) => { if (el._it.app !== id) return; if (F) Motion.play($(".bd", el), F, "badge"); if (st === "Shake") Motion.play($(".in", el), [{ rotate: `${18 * k}deg` }, { rotate: "0deg" }], Object.assign("badge")); }); }

  // ---------- gestures ----------
  const ACTIONS = { "Nothing": () => {}, "Search": () => openSearch(), "All apps": () => S.library === "Last page" && !S.loop ? goPage(hi()) : openDrawer(), "Quick panel": () => quickPanel(), "Edit home screen": () => setEdit(true), "Launcher settings": () => openSettings(), "Lock the phone": () => Setup.need(["access"], "Lock the phone with a gesture?").then((y) => y && lock()), "First page": () => goPage(0), "Next page": () => goPage((near() + 1) % n), "Widgets page": () => S.today ? goPage(-1) : toast("The widgets page is off. Turn it on in Settings, Home screen."), "Page overview": () => pagesSheet(), "Tidy up": () => openSettings("tidy"), "Add a widget": () => { setEdit(true); gallery(); }, "Last app": () => openApp(R.recent[0]), "Next wallpaper": () => Walls.next(), "Light or dark theme": () => set("theme", isDark() ? "Light" : "Dark"), "Hide or show all icons": () => dev.classList.toggle("bare"), "Decoy mode": () => Locks.enter(), "Notifications": () => toast("Opens the phone's notification panel"), "Phone's quick settings": () => toast("Opens the phone's quick settings") };
  const act = (a) => { const f = ACTIONS[a] || (a.startsWith("Open ") && (() => { const x = Data.all.find((y) => "Open " + y.name === a); x && openApp(x.id); })); if (f) { if (a !== "Nothing") haptic(8); f(); } };
  const P = new Map(); let T = null, lastTap = 0;
  const pressOn = (el) => { const i = $(".in", el); el.classList.add("down"); el.dataset.p = Motion.style("press"); i.style.setProperty("--pk", Motion.size("press")); }, pressOff = (el) => { if (!el) return; el.classList.remove("down"); if (Motion.style("press") === "Bounce") Motion.play($(".in", el), [{ scale: .8 }, { scale: 1 }], "press"); };
  dev.addEventListener("pointerdown", (e) => {
    if (e.button > 0 || R.sheet || E.alert.classList.contains("on") || e.target.closest(".padl,.setl,.sysl")) return; const p = pt(e); P.set(e.pointerId, { ...p, x0: p.x, y0: p.y }); const t = e.target;
    if (P.size === 2 && T && !T.app) { cancelT(); const [a, b] = [...P.values()]; T = { kind: "two", a0: Math.atan2(b.y - a.y, b.x - a.x), d0: Math.hypot(a.x - b.x, a.y - b.y), y0: (a.y + b.y) / 2 }; return; } if (P.size > 1) return;
    const base = { id: e.pointerId, x0: p.x, y0: p.y, x: p.x, y: p.y, t: e.timeStamp, t0: e.timeStamp, vx: 0, vy: 0, target: t, mouse: e.pointerType === "mouse" };
    if (R.locked) { T = { ...base, kind: "lock" }; return; }
    if (t.closest(".ind")) { const a = topApp(); if (a) { T = { ...base, kind: "homeg", app: a }; [a.x, a.y].forEach((v) => v.hold(v.x)); a.held = true; } else T = { ...base, kind: "indhome" }; e.preventDefault(); return; }
    if (t.closest(".ap") && !t.closest(".out")) return void P.delete(e.pointerId); if (t.closest(".menul,input,.ebar,.toast,.hint-b")) return void P.delete(e.pointerId);
    if (t.closest(".rs")) { const el = t.closest(".it"); snap(); T = { ...base, kind: "resize", el, w0: span(el._it) }; return; }
    if (t.closest(".rm")) { P.delete(e.pointerId); return; }
    if (R.search) { T = { ...base, kind: "spot" }; return; } if (R.drawer) { T = { ...base, kind: "drawer", top: ($(".lbody", E.drawer) || {}).scrollTop <= 0 }; return; }
    const it = t.closest(".it"); T = { ...base, kind: R.folder ? "folder" : "home", it, side: !!t.closest(".sidep"), start: pos.x };
    if (T.side && t.closest("input,.az")) return; if (pos.busy && Math.abs(pos.x - pos.to) > .02 && T.kind === "home" && !it) { pos.hold(pos.x); }
    if (it) { pressOn(it); T.hold = setTimeout(() => { if (!T || T.it !== it) return; pressOff(it); if (R.edit) { T.kind = "drag"; startDrag(it, T); } else if (S.lockLayout && it.dataset.id == null) {} else { T.kind = "menu"; openMenu(it._it, $(".ico", it), true); } }, R.edit ? (T.mouse ? 90 : 160) : S.hold); }
    else if (!T.side && T.kind === "home" && !t.closest(".dots")) T.hold = setTimeout(() => { if (T && !R.edit) { T.kind = "done"; act(S.gHold); } }, S.hold + 60);
  });
  function cancelT() { if (!T) return; clearTimeout(T.hold); T.it && T.it.isConnected && pressOff(T.it); }
  window.addEventListener("pointermove", (e) => {
    const q = P.get(e.pointerId); if (!q || !T) return; const p = pt(e); q.x = p.x; q.y = p.y; if (T.kind === "two") return; if (e.pointerId !== T.id) return;
    const dt = Math.max(1, e.timeStamp - T.t), a = Math.min(1, dt / 40); T.vx = lerp(T.vx, (p.x - T.x) / dt * 1000, a); T.vy = lerp(T.vy, (p.y - T.y) / dt * 1000, a); T.x = p.x; T.y = p.y; T.t = e.timeStamp; const dx = p.x - T.x0, dy = p.y - T.y0, far = Math.hypot(dx, dy);
    switch (T.kind) {
      case "lock": lP.hold(1 - clamp(-dy, 0, G.H) / G.H); break;
      case "homeg": { const A = T.app, up = Math.max(0, -dy), f = up / G.H, sc = 1 - Math.min(.72, f * .95); if (far > 4) T.moved = true; A.px = sc; A.p.hold(sc); A.x.hold(G.W / 2 + dx * .85); A.y.hold(G.H / 2 - up * .52 + (dy > 0 ? rubber(dy, 200) : 0)); break; }
      case "menu": if (far > 14) { const it = T.it; closeMenu(true); if (S.lockLayout) { T.kind = "done"; break; } T.kind = "drag"; startDrag(it, { x: T.x0, y: T.y0 }); moveDrag(p, T.vx); } break;
      case "libhold": if (far > 14) { const it = { id: "h-" + T.app + Date.now(), k: "app", app: T.app }, src = T.src; closeMenu(true); T.kind = "drag"; bring(it, src, { x: T.x0, y: T.y0 }); if (!D) { T.kind = "done"; break; } if (R.drawer) closeDrawer(); moveDrag(p, T.vx); } break;
      case "resize": { const it = T.el._it, w = clamp(Math.round(T.w0[0] + dx / G.cw), 2, G.cols), hh = clamp(Math.round(T.w0[1] + dy / G.ch), it.size === "W" ? 1 : 2, G.rows); if (span(it).join() !== w + "," + hh) { const was = it.wh, wasS = it.size; it.wh = [w, hh]; if (it.size !== "W") it.size = w > 2 && hh > 2 ? "L" : w > 2 ? "M" : "S"; if (S.free) { const wr = where(it.id); if (!putFree(wr.list, it, it.cell % 100, it.cell / 100 | 0)) { if (was) it.wh = was; else delete it.wh; it.size = wasS; if (!T.full) toast("No room on this page for a bigger one"); T.full = true; } } haptic(4); render(); } break; }
      case "drag": moveDrag(p, T.vx); break;
      case "folder": case "home": if (far > 9) { cancelT(); if (T.it && R.edit && T.mouse) { T.kind = "drag"; startDrag(T.it, { x: T.x0, y: T.y0 }); moveDrag(p, T.vx); break; } if (T.kind === "folder") { T.kind = "fold2"; break; } const hz = Math.abs(dx) > Math.abs(dy); T.sx = p.x; T.sy = p.y; if (hz) { T.kind = "page"; T.start = pos.x; showDots(); dev.classList.add("swiping"); } else if (T.side) T.kind = "done"; else if (T.it && T.it._it.k === "widget" && T.it._it.w.length > 1) { T.kind = "stack"; } else if (T.it && dy < 0 && upOf(T.it) !== "Nothing") T.kind = "iconup"; else { const sd = !S.gSplit ? "" : T.x0 < G.W / 3 ? S.gDownL : T.x0 > G.W * 2 / 3 ? S.gDownR : "", g = dy > 0 ? (sd && sd !== "Same as the middle" ? sd : S.gDown) : S.gUp; T.g = g; T.kind = R.edit ? "done" : g === "Search" ? "pull" : g === "All apps" && (S.library !== "Last page" || S.loop) ? "lift" : "vert"; T.sgn = Math.sign(dy); if (T.kind === "pull") { buildSpot(); if (!R.search) { results(""); $("input", E.spot).value = ""; } } if (T.kind === "lift") { if (!R.drawer) { libHtml(E.drawer, true); E.drawer.prepend(h(`<button class="grab" aria-label="Close" onclick=""></button>`)); $(".grab", E.drawer).onclick = closeDrawer; } } } } break;
      case "page": { let x = T.start - (p.x - T.sx) / G.W; const a = lo(), b = hi(); if (!S.loop) { if (x < a) x = a + rubber(x - a, 1, .5); if (x > b) x = b + rubber(x - b, 1, .5); } pos.hold(x); break; }
      case "pull": sP.hold(Math.max(0, T.sgn * (p.y - T.sy)) / (G.H * .3) > 1 ? 1 + rubber(T.sgn * (p.y - T.sy) / (G.H * .3) - 1, 1, .3) : Math.max(0, T.sgn * (p.y - T.sy)) / (G.H * .3)); break;
      case "lift": dP.hold(clamp(T.sgn * (p.y - T.sy) / (G.H * .75), 0, 1)); break;
      case "drawer": if (T.top && dy > 8 && dy > Math.abs(dx)) { T.kind = "drop"; T.sy = p.y; } break; case "drop": dP.hold(clamp(1 - (p.y - T.sy) / (G.H * .8), 0, 1)); break;
    }
  });
  const up = (e) => {
    const had = P.has(e.pointerId); if (!had || !T) { P.delete(e.pointerId); return; } if (T.kind === "two") { if (P.size === 2) { const [a, b] = [...P.values()], d = Math.hypot(a.x - b.x, a.y - b.y), y = (a.y + b.y) / 2; if (!R.folder && !topApp()) { const tw = ((Math.atan2(b.y - a.y, b.x - a.x) - T.a0) * 57.3 + 540) % 360 - 180; if (Math.abs(tw) > 30) act(tw > 0 ? S.gTwistR : S.gTwistL); else if (d < T.d0 * .72) act(S.gPinch); else if (d > T.d0 * 1.4) act(S.gSpread); else if (Math.abs(y - T.y0) > 60) act(y > T.y0 ? S.gTwoDown : S.gTwoUp); } } P.clear(); T = null; return; }
    if (e.pointerId !== T.id) { P.delete(e.pointerId); return; } P.delete(e.pointerId); const t = T; T = null; clearTimeout(t.hold); if (e.timeStamp - t.t > 90) t.vx = t.vy = 0; const cancel = e.type === "pointercancel"; dev.classList.remove("swiping"); const dx = t.x - t.x0, dy = t.y - t.y0, tap = !cancel && Math.hypot(dx, dy) < 10;
    if (t.it && t.it.isConnected) pressOff(t.it);
    switch (t.kind) {
      case "lock": if (tap || -dy > G.H * .18 || t.vy < -400) unlock(t.vy / G.H); else lP.go(1, "sheet"); break;
      case "homeg": t.app.held = false; if ((!t.moved && tap) || t.vy < -250 || -dy > G.H * .2) t.app.close(t.vx * .8, t.vy * .6); else t.app.open(); break;
      case "indhome": if (R.folder) closeFolder(); else if (R.search) closeSearch(); else if (R.drawer) closeDrawer(); else if (R.edit) setEdit(false); else if (near() !== 0) goPage(0); else act(S.gHome); break;
      case "page": { const sens = S.swipe / 100, v = -t.vx / G.W, from = Math.round(t.start); let to = Math.round(pos.x + v * .22 * sens); if (Math.abs(v) > .55 / sens) to = v > 0 ? Math.floor(pos.x) + 1 : Math.ceil(pos.x) - 1; to = clamp(to, from - 1, from + 1); goPage(to, v); break; }
      case "pull": if (sP.x > .45 || t.sgn * t.vy > 500) { haptic(6); openSearch(clamp(t.sgn * t.vy / (G.H * .3), -4, 8)); } else { R.search = true; closeSearch(); } break;
      case "lift": if (dP.x > .3 || t.sgn * t.vy > 450) { R.drawer = true; openDrawer(clamp(t.sgn * t.vy / G.H, 0, 5)); } else { R.drawer = true; closeDrawer(); } break;
      case "drop": if (dP.x < .75 || t.vy > 450) closeDrawer(); else dP.go(1, "library"); break;
      case "vert": if (Math.abs(dy) > 50) act(t.g); break; case "stack": if (Math.abs(dy) > 24) turn(t.it._it, dy < 0 ? 1 : -1); break; case "iconup": if (-dy > 30) iconUp(t.it); break;
      case "drag": endDrag(); break; case "spot": if (tap && (t.target === E.spot || t.target.classList.contains("sres"))) closeSearch(); break;
      case "folder": if (!tap) break; if (t.it) tapItem(t.it); else if (!t.target.closest(".fpan,.fname")) closeFolder(); break;
      case "home": if (!tap) break; if (R.place && !t.target.closest(".dock")) { const it = R.place, p = t; unplace(); snap(); if (near() < 0 || near() >= n) goPage(clamp(near(), 0, n - 1)); if (!dropAt(it, p.x, p.y)) { R.undo.pop(); toast("This page is full. Try another page."); break; } render(); enter(it.id); toast("Widget added", true); break; } if (t.target.closest(".dsr")) { if (!R.edit) openSearch(); break; } if (t.it) tapItem(t.it); else if (t.target.closest(".dots")) { if (!R.edit) act(S.gDots); } else if (!t.side) { const nw = e.timeStamp; if (R.edit) { setEdit(false); break; } if (nw - lastTap < 330) { act(S.gDouble); lastTap = 0; } else lastTap = nw; } break;
    }
  };
  window.addEventListener("pointerup", up); window.addEventListener("pointercancel", up);
  const upOf = (el) => (el._it.k === "app" && (R.custom[el._it.app] || {}).up) || S.iconSwipe;
  function iconUp(el) { const it = el._it, a = upOf(el); if (it.k === "folder") return openFolder(it); if (a === "Open its menu") openMenu(it, $(".ico", el)); else if (a === "Edit icon") it.app && openSettings("app:" + it.app); else act(a); }
  function tapItem(el) { const it = el._it; if (R.edit && it.k !== "folder") return openMenu(it, $(".ico", el)); if (R.folder && S.folderClose && el._f) setTimeout(closeFolder, 420 * Motion.slow); if (it.k === "folder") return S.folderTap === "Open first app" && !R.edit ? openApp(it.items[0].app, $(".ico", el)) : openFolder(it); if (it.k === "widget") { const m = { rings: "health", battery: "settings" }[it.w[it.at]] || it.w[it.at]; return openApp(m, $(".ico", el)); } openApp(it.app, $(".ico", el)); }
  dev.addEventListener("click", (e) => { const r = e.target.closest(".rm"); if (r) remove(r.closest(".it")._it); if (e.detail === 0) { const i = e.target.closest(".it"); if (i && !r) tapItem(i); } });
  dev.addEventListener("contextmenu", (e) => { e.preventDefault(); const i = e.target.closest(".it"); if (i && !R.menu && !R.edit) { cancelT(); T = null; P.clear(); openMenu(i._it, $(".ico", i)); } });
  // Once something is held, the page under the finger must not start to scroll.
  dev.addEventListener("touchmove", (e) => { if (D || T && ["libhold", "menu", "resize"].includes(T.kind)) e.preventDefault(); }, { passive: false });
  dev.addEventListener("dragstart", (e) => e.preventDefault());
  let wheelT = 0; E.home.addEventListener("wheel", (e) => { const d = Math.abs(e.deltaX) > Math.abs(e.deltaY) ? e.deltaX : e.target.closest(".sidep") ? 0 : e.deltaY; if (!d) return; e.preventDefault(); const t = performance.now(); if (Math.abs(d) < 8 || t - wheelT < 420) return; wheelT = t; goPage(near() + Math.sign(d)); }, { passive: false });
  // The dock swells under the pointer
  E.dock.addEventListener("pointermove", (e) => { if (Motion.style("dock") !== "Magnify" || R.edit) return; const p = pt(e), k = Motion.size("dock"); $$(".it", E.dock).forEach((el) => { const m = /translate\(([-\d.]+)px, ?([-\d.]+)px\)/.exec(el.style.transform); if (!m) return; const d = rectOf(E.dock), c = G.side ? d.y + +m[2] + G.dockIcon / 2 - p.y : d.x + +m[1] + G.dockIcon / 2 - p.x, s = 1 + .45 * k * Math.exp(-((c / (G.dockIcon * 1.1)) ** 2)); $(".in", el).style.scale = s; $(".in", el).style.translate = G.side ? `${-(s - 1) * G.dockIcon / 2}px 0` : `0 ${-(s - 1) * G.dockIcon / 2}px`; }); });
  E.dock.addEventListener("pointerleave", () => $$(".in", E.dock).forEach((i) => { i.style.scale = ""; i.style.translate = ""; }));

  // ---------- keyboard ----------
  function back() { if (Setup.back()) return; if ($(".padl.on", dev)) { const c = $(".padl [data-f=no]", dev); return c && c.click(); } if (E.alert.classList.contains("on")) { $(".ab button:last-child", E.alert).click(); return; } if (R.menu) return closeMenu(); if (R.sheet) return closeSheet(); const a = topApp(); if (a) { if (a.id === "settings") { if (Settings.back()) return; if (R.edit) setEdit(false); } return a.close(); } if (R.search) return closeSearch(); if (R.cat) return R.cat(); if (R.drawer) return closeDrawer(); if (R.folder) return closeFolder(); if (R.place) return unplace(); if (R.edit) return setEdit(false); if (near() !== 0) goPage(0); }
  window.addEventListener("keydown", (e) => {
    if (document.body.dataset.tab !== "launcher") return; const typing = /INPUT|SELECT|TEXTAREA/.test(document.activeElement.tagName), cmd = e.ctrlKey || e.metaKey; if (cmd && e.key.toLowerCase() === "k") { e.preventDefault(); goHome(); openSearch(); setTimeout(() => $("#spot-in").focus(), 80); return; } if (cmd && e.key === ",") { e.preventDefault(); return openSettings(); } if (typing && document.activeElement.type !== "range") return; if (cmd && e.key.toLowerCase() === "z") { e.preventDefault(); return undo(); }
    if (e.key === "Escape") { e.preventDefault(); return back(); } if (topApp() || document.activeElement.type === "range") return; const it = document.activeElement.closest && document.activeElement.closest(".it");
    if ((e.key === "Enter" || e.key === " ") && it) { e.preventDefault(); return tapItem(it); } if (e.key === "ContextMenu" && it) return openMenu(it._it, $(".ico", it));
    if (e.key.startsWith("Arrow") && !R.menu && !R.sheet) { e.preventDefault(); if (!it) { if (e.key === "ArrowRight") goPage(near() + 1); if (e.key === "ArrowLeft") goPage(near() - 1); if (e.key === "ArrowDown") $(".it", pagesEl[clamp(near(), 0, n - 1)])?.focus({ preventScroll: true }); return; } const r = rectOf(it), v = { ArrowRight: [1, 0], ArrowLeft: [-1, 0], ArrowDown: [0, 1], ArrowUp: [0, -1] }[e.key]; let best, bd = 1e9; [...$$(".it", R.folder ? E.fold : pagesEl[clamp(near(), 0, n - 1)]), ...(R.folder ? [] : $$(".it", E.dock))].forEach((x) => { if (x === it) return; const q = rectOf(x), dx = q.x + q.w / 2 - r.x - r.w / 2, dy = q.y + q.h / 2 - r.y - r.h / 2, a = dx * v[0] + dy * v[1], b = Math.abs(dx * v[1]) + Math.abs(dy * v[0]); if (a > 8 && a + b * 2.2 < bd) { bd = a + b * 2.2; best = x; } }); if (best) best.focus({ preventScroll: true }); else if (v[0] && !R.folder) { goPage(near() + v[0]); setTimeout(() => $(".it", pagesEl[clamp(near(), 0, n - 1)])?.focus({ preventScroll: true }), 60); } }
  });

  // ---------- applying settings ----------
  function openSettings(sec, row) { closeSearch(true); closeSheet(true); const a = topApp(); if (a && a.id !== "settings") a.end(); if (!topApp()) { const e = [...els.values()].find((x) => x._it.app === "settings" && x._pg === near()); openApp("settings", e ? $(".ico", e) : null); } if (sec) Settings.go(sec, row); else Settings.go(null); }
  // Where All apps lives and what a swipe up does belong together, so changing one keeps the other working.
  function set(k, v, quiet) { if (k === "library") { const up = v === "Both" || v === "Swipe up"; if (up && S.gUp !== "All apps") S.gUp = "All apps"; if (!up && S.gUp === "All apps") S.gUp = "Nothing"; } if (k === "gUp" && ["Both", "Last page"].includes(S.library)) S.library = v === "All apps" ? "Both" : "Last page"; if (k.startsWith("anim.")) { const [, c, p] = k.split("."); S.anim[c] = Object.assign({}, S.anim[c], { [p]: v }); } else { if (k === "free") { if (v) { S.free = true; freeze(); } else H.pages.forEach((p) => p.forEach((i) => delete i.cell)); } S[k] = v; } Settings.save(); if (!quiet) apply(k); }
  const FF = { Standard: "Inter,system-ui,sans-serif", Round: "Nunito,Inter,sans-serif", Bookish: "'Source Serif 4',Georgia,serif", Typewriter: "'JetBrains Mono',ui-monospace,monospace", Narrow: "'Barlow Condensed',Inter,sans-serif" };
  const tone = (t, c) => t === "Dark" ? "14,16,24" : t === "Light" ? "255,255,255" : t === "Accent" ? null : [1, 3, 5].map((i) => parseInt(c.slice(i, i + 2), 16)).join();
  let applyT = 0; function apply(k) { cancelAnimationFrame(applyT); applyT = requestAnimationFrame(() => applyNow(k)); }
  function applyNow(k) { document.body.classList.toggle("plainmusic", !S.musicArt);
    geom(); const st = dev.style; Motion.vars(dev); const dark = isDark(); dev.classList.toggle("dark", dark); dev.classList.toggle("oled", S.theme === "True black"); dev.classList.toggle("nolabels", !S.labels); dev.classList.toggle("solid", S.lessGlass); dev.classList.toggle("perf", S.perf); dev.classList.toggle("contrast", S.contrast); dev.classList.toggle("dys", S.dysFont);
    dev.dataset.dock = S.dockStyle; dev.dataset.jig = Motion.style("editfx"); dev.dataset.nav = Motion.style("nav"); dev.dataset.spot = coarse() && !R.framed ? "Top" : S.sPos; dev.dataset.lift = Motion.style("dock"); st.setProperty("--acc", accent());
    const V1 = { "--lf": FF[S.labelFont], "--lw": S.labelWeight, "--lt": S.labelCase === "UPPERCASE" ? "uppercase" : S.labelCase === "lowercase" ? "lowercase" : "none", "--lg": S.labelGap + "px", "--ff": FF[S.font], "--isd": S.shadowDist / 100, "--isb": S.shadowBlur / 100, "--dkblur": S.dockBlur + "px", "--dkbo": S.dockBorder + "px", "--dksh": S.dockShadow / 100, "--fsc": S.folderFill / 100, "--bdrn": S.badgeRadius / 100, "--fpr": S.panelRadius + "px", "--fpa": S.panelAlpha / 100, "--mks": S.markSize / 100, "--wgap": S.widgetGap + "px", "--wbo": S.widgetBorder + "px", "--wsh": S.widgetShadow / 100, "--wts": S.widgetText / 100, "--gf": FF[S.glanceFont], "--gs": S.glanceSize / 100, "--gw": S.glanceWeight, "--ur": S.uiRadius + "px", "--ub": S.uiBlur + "px", "--ua": S.uiAlpha + "%", "--bdr": S.badgeRadius + "%", "--bdw": S.badgeRing + "px", "--sfr": S.sRadius + "px", "--lic": S.libIcon / 100, "--dktone": tone(S.dockTone, S.dockC) || "0,0,0", "--ftone": tone(S.folderTone, S.folderC) || "0,0,0" }; for (const x in V1) st.setProperty(x, V1[x]);
    const cls = { twoline: S.labelLines === 2, pill: S.labelPill, dklab: S.dockLabels, dkacc: S.dockTone === "Accent", dkown: S.dockTone !== "Light", facc: S.folderTone === "Accent", fown: S.folderTone !== "Light", rmx: S.removeX, nowl: !S.widgetLabels, noclk: !S.statusClock, bold: S.bold, nodraw: S.library !== "Off" }; for (const x in cls) dev.classList.toggle(x, cls[x]); dev.dataset.bp = S.badgePos;
 st.setProperty("--ts", S.textSize / 100); st.setProperty("--ls", S.labelSize / 100); st.setProperty("--dkr", S.dockRadius + "px"); st.setProperty("--dka", S.dockGlass / 100); st.setProperty("--fga", S.folderGlass / 100); st.setProperty("--wr", S.widgetRadius + "px"); st.setProperty("--bdc", { Accent: "var(--acc)", Black: "#111", White: "#fff", "Your color": S.badgeC }[S.badgeColor] || "#e5352b"); st.setProperty("--bds", S.badgeSize / 100); st.setProperty("--ish", S.iconShadow / 100); st.setProperty("--jd", .27 / (Motion.cfg("editfx").speed || 1) + "s"); st.setProperty("--jk", Motion.size("editfx")); st.setProperty("--gls", S.widgetGlass / 100); dev.classList.toggle("wglass", S.widgetGlass > 0 || S.look === "Clear" || S.look === "Tinted"); dev.classList.toggle("tinted", S.look === "Tinted"); st.setProperty("--tint", `hsl(${S.tintHue} ${S.tintSat}% 70%)`);
    { const l = Walls.update(cv, bl, G.W, G.H); if (l != null) { lum = l; st.setProperty("--acc", accent()); } }
    const blk = S.labelColor === "Black" || S.labelColor === "Automatic" && lum * (1 - S.wallDim / 100) > .62; dev.classList.toggle("lightwall", blk); if (topApp()) dev.classList.toggle("app-light", !isDark()); dev.classList.toggle("lighttop", Art.top * (1 - S.wallDim / 100) > .68); st.setProperty("--lc", S.labelColor === "Accent" ? "var(--acc)" : S.labelColor === "Your color" ? S.labelC : blk ? "#111" : "#fff"); st.setProperty("--lsh", S.labelShadow ? (blk ? `0 0 6px rgba(255,255,255,${S.labelShadow / 80})` : `0 1px 3px rgba(0,0,0,${S.labelShadow / 100})${lum > .42 ? `,0 0 ${Math.round(4 + lum * 8)}px rgba(0,0,0,${S.labelShadow / 100})` : ""}`) : "none"); dev.classList.toggle("bigtext", S.textSize >= 140);
    const a = topApp(); render({ still: !!a || k !== "dockMax" }); E.home.style.setProperty("--pc", G.cols); E.status.style.display = S.statusBar ? "" : "none"; E.dock.style.display = S.dock ? "" : "none"; blur("app", blurs.app || 0); driftLoop(); side.lib._built = false; if (R.off > 0) buildSides(); if (pos.to > hi() || pos.to < lo()) pos.set(clamp(pos.to, lo(), hi())); showDots(); Settings.preview();
  }
  // A small live copy of the home screen for the settings pages: part is [top, bottom] as shares of the height, or the drawer.
  function wallInto(p) { const c = document.createElement("canvas"); c.width = 320; c.height = Math.round(320 * G.H / G.W); const x = c.getContext("2d"); x.filter = S.wallBlur ? `blur(${S.wallBlur / 9}px)` : "none"; x.drawImage(cv, 0, 0, c.width, c.height); if (S.wallDim) { x.filter = "none"; x.fillStyle = `rgba(0,0,0,${S.wallDim / 100})`; x.fillRect(0, 0, c.width, c.height); } p.prepend(c); return c; }
  function preview(box, part) {
    const drawer = part === "drawer", [a, b] = drawer ? [0, .5] : part, bw = box.clientWidth || G.W, mh = Math.min(R.H * .27, 250), s = Math.min(bw / G.W, a === 0 && b === 1 ? mh / G.H : 1), hh = Math.min(mh, (b - a) * G.H * s); box.style.height = hh + "px"; box.innerHTML = "";
    const m = h(`<div class="pvm"></div>`); m.style.cssText = `width:${G.W}px;height:${G.H}px;transform:translate(-50%,0) scale(${s}) translateY(${-a * G.H}px);border-radius:${a === 0 && b === 1 ? 40 : 0}px`; box.append(m); const c = wallInto(m); c.className = "pvw"; if (a !== 0 || b !== 1) { const w = wallInto(box); w.className = "pvb"; }
    if (drawer) { m.remove(); $$(".pvb", box).forEach((x) => x.remove()); const both = S.library === "Both", l = both ? [["Last page", false], ["Swipe up", true]] : [["", S.library === "Swipe up"]], w = both ? bw / 2 : bw, z = both ? Math.max(w / G.W, .42) : s, H2 = Math.min(mh, G.H * z * (both ? .8 : .5)); box.style.height = H2 + "px"; wallInto(box).className = "pvb";
      l.forEach(([t, up], i) => { const pn = h(`<div class="pvh" style="left:${i * w}px;width:${w}px"></div>`), x = h(`<div class="pvm"></div>`); x.style.cssText = `width:${G.W}px;height:${G.H}px;transform:translate(-50%,0) scale(${z})`; pn.append(x); box.append(pn); const d = h(`<div class="drawer pvd"></div>`); x.append(d); const c = wallInto(x); c.className = "pvw"; c.style.filter = S.libBg === "Blurred wallpaper" ? "blur(26px) saturate(1.4)" : ""; if (S.libBg === "Solid") c.style.opacity = .08; libHtml(d, up); if (t) pn.append(h(`<b>${t}</b>`)); }); return; }
    m.append(homeCopy());
  }
  /** The icons, widgets and dock of the page you were on. */
  function homeCopy() {
    const hm = h(`<div class="home"></div>`), pg = pagesEl[clamp(near(), 0, n - 1)].cloneNode(true); pg.style.cssText += ";visibility:visible;transform:none;opacity:1"; const dk = E.dock.cloneNode(true); dk.style.opacity = 1; dk.style.transform = dk.style.scale = ""; hm.append(pg, dk); $$(".ico,.it", hm).forEach((x) => x.style.visibility = ""); $$(".in", hm).forEach((x) => x.style.opacity = ""); return hm;
  }
  function homeOver(box, w) { const m = h(`<div class="pvm" aria-hidden="true"></div>`); m.style.cssText = `width:${G.W}px;height:${G.H}px;left:0;transform-origin:0 0;transform:scale(${w / G.W});pointer-events:none`; m.append(homeCopy()); m.inert = true; box.append(m); return m; }
  let lum = 0;
  const clockText = () => new Date().toLocaleTimeString("en-US", { hour: "numeric", minute: "2-digit", hour12: !S.clock24 }).replace(/ [AP]M/, "");
  // Called when a picture has been fitted, so icons that were waiting for it are drawn again.
  function refit() { side.lib._built = false; render({ still: true }); if (R.off) buildSides(); if (R.drawer) libHtml(E.drawer, true); Settings.fresh(); }
  function tick() { const d = new Date(); $$(".gl-t", dev).forEach((e) => e.textContent = clockText()); $(".tm", E.status).textContent = clockText(); const m = d.getMinutes() + d.getSeconds() / 60, hr = d.getHours() % 12 + m / 60; $$(".ck-h", dev).forEach((e) => e.setAttribute("transform", `rotate(${hr * 30} 50 50)`)); $$(".ck-m", dev).forEach((e) => e.setAttribute("transform", `rotate(${m * 6} 50 50)`)); dev.style.setProperty("--sec", -(d.getSeconds() + d.getMilliseconds() / 1000) + "s"); }
  setInterval(() => { if (!document.hidden) tick(); }, 10000);
  function closeAll() { Setup.stop(); Walls.shut(); closeMenu(true); closeSheet(true); closeSearch(true); if (R.place) unplace(); dev.classList.remove("bare"); if (R.drawer) { R.drawer = false; dP.set(0); E.drawer.classList.remove("on"); } R.apps.slice().forEach((a) => a.end()); dev.classList.remove("in-app"); if (R.folder) { fP.set(0); R.folder = null; E.fold.className = "fold lay"; E.fold.innerHTML = ""; blur("folder", 0); behind("folder"); } if (R.edit) setEdit(false); E.alert.classList.remove("on"); $$(".ico", dev).forEach((i) => i.style.visibility = ""); }
  // Resizing keeps everything open: pages, folder, app, typed text.
  function resize(W, HH, scale, radius, framed) { const ch = W !== R.W || HH !== R.H; Object.assign(R, { W, H: HH, scale, radius, framed }); dev.style.width = W + "px"; dev.style.height = HH + "px"; if (!ch && G.W) return; const f = R.folder && R.folder.it, a = near(); applyNow(); pos.set(clamp(a, lo(), hi())); if (f) { R.folder = null; E.fold.innerHTML = ""; openFolder(f); fP.set(1); } R.apps.forEach((x) => { if (x.closing) return x.end(); x.r = x.rect(); x.p.set(1); x.x.set(W / 2); x.y.set(HH / 2); x.m.set(1); }); Settings.resize && Settings.resize(); }
  // Trades the whole home screen (pages, hidden apps, badges, history) for another one and hands back the old one.
  function world(w) { const old = { H, hidden: R.hidden, gone: R.gone, custom: R.custom, badges: R.badges, recent: R.recent, undo: R.undo }; H = w.H; ["hidden", "gone", "custom", "badges", "recent", "undo"].forEach((k) => R[k] = w[k]); els.forEach((e) => e.remove()); els.clear(); side.lib._built = false; pos.set(0); if (R.off) buildSides(); return old; }
  function load(size) { Locks.drop(); Locks.hide(); closeAll(); R.size = size; H = Data.home(size); R.undo = []; R.tidied = null; R.hidden.clear(); R.gone.clear(); R.custom = {}; els.forEach((e) => e.remove()); els.clear(); side.lib._built = false; render({ still: true }); pos.set(0); if (R.off) buildSides(); }

  document.body.append(h(`<div style="position:absolute;width:0;height:0;overflow:hidden">${Art.defs()}</div>`));
  window.L = { mess, cells, tidyUp, tidyBack, install, folderArt, world, refit, badgeHtml, S, R, E, dev, $, $$, h, esc, gl, set, applyNow, resize, load, lock, unlock, arrive, badge, openApp, goHome, openFolder, closeFolder, openSearch, closeSearch, openDrawer, closeDrawer, goPage, near, setEdit, gallery, setApp, preview, homeOver, wallInto, clock: clockText, putFree, pagesSheet, quickPanel, openSettings, toast, undo, turn, tick, back, closeAll, iconWith, iconSvg, ACTIONS, els, visible, nameOf, rectOf, ask, topApp, closeSheet, render, get H() { return H; }, get G() { return G; }, get n() { return n; }, unhide(id) { R.hidden.delete(id); side.lib._built = false; } };
})();
