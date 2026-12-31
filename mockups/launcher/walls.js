// FluidLauncher mockup: backgrounds. What shows when (light and dark, or parts of the day), what moves, and how photos and videos fit.
(function () {
  "use strict";
  const S = () => window.L ? L.S : Settings.S, clamp = (v, a, b) => Math.min(b, Math.max(a, v)), DAY = 1440, canvas = (w, h) => { const c = document.createElement("canvas"); c.width = Math.max(1, w | 0); c.height = Math.max(1, h | 0); return c; };
  const WHEN = { "With the theme": "Light in the light theme, dark in the dark one", "Sunrise and sunset": "Dark from sunset to sunrise where you are", "At your times": "You set the times on a bar", "Never": "Always the same one" };
  const FADE = { "At once": 0, "Over 10 minutes": 10, "Over 30 minutes": 30, "Over 2 hours": 120 }, SUN = [432, 1018];
  const hm = (m) => { m = (m + DAY) % DAY; return `${m / 60 | 0}:${String(m % 60 | 0).padStart(2, "0")}`; }, iso = (m) => hm(m).padStart(5, "0");

  // ---------- photos and videos ----------
  const FIT = () => ({ mode: "Fill the screen", zoom: 100, x: 0, y: 0, turn: 0, flip: false, edge: "Blurred" }), media = {};
  const add = (name, o) => media[name] = Object.assign({ name, kind: "photo", fit: { up: FIT(), side: FIT() }, from: 0, to: o.dur || 0, speed: 100, once: false }, o);
  function beach(c, w, h, n, t) {
    const g = c.createLinearGradient(0, 0, 0, h); (n ? [[0, "#0c1436"], [.45, "#3a3566"], [.55, "#6a4a6e"]] : [[0, "#58b4e8"], [.45, "#cdeaf5"], [.55, "#f9ecd2"]]).forEach(([a, b]) => g.addColorStop(a, b)); c.fillStyle = g; c.fillRect(0, 0, w, h);
    c.fillStyle = n ? "#f3f0ff" : "#fff8d8"; c.beginPath(); c.arc(w * .72, h * .2, h * (n ? .045 : .06), 0, 7); c.fill();
    (n ? ["#1f2c5c", "#182349", "#111a38"] : ["#3fa9c9", "#2f93b8", "#59bfd2"]).forEach((k, i) => { c.fillStyle = k; c.beginPath(); c.moveTo(0, h); for (let x = 0; x <= w; x += 6) c.lineTo(x, h * (.52 + i * .06) + Math.sin(x / w * (14 + i * 5) + t * (1 + i * .3) + i) * h * .006); c.lineTo(w, h); c.fill(); });
    c.fillStyle = n ? "#3b3350" : "#f0d6a4"; c.beginPath(); c.moveTo(0, h); c.lineTo(0, h * .78); for (let x = 0; x <= w; x += 6) c.lineTo(x, h * (.78 - x / w * .08) + Math.sin(x / w * 9 + t * .6) * h * .008); c.lineTo(w, h); c.fill();
    c.fillStyle = n ? "#1b1830" : "#d9483b"; c.save(); c.translate(w * .3, h * .82); c.rotate(-.15); c.beginPath(); c.arc(0, -h * .16, h * .13, Math.PI, 0); c.fill(); c.fillStyle = n ? "#2b2748" : "#fff4e2"; for (const i of [-1, 1]) { c.beginPath(); c.moveTo(0, -h * .29); c.arc(0, -h * .16, h * .13, -Math.PI / 2 + i * .35, -Math.PI / 2 + i * .85, i < 0); c.fill(); } c.fillStyle = n ? "#14122a" : "#7c5a3c"; c.fillRect(-h * .005, -h * .17, h * .01, h * .2); c.restore();
  }
  function fire(c, w, h, t) {
    const g = c.createLinearGradient(0, 0, 0, h); g.addColorStop(0, "#070a1a"); g.addColorStop(.7, "#1c1730"); g.addColorStop(1, "#0c0810"); c.fillStyle = g; c.fillRect(0, 0, w, h); for (let i = 0; i < 60; i++) { c.fillStyle = `rgba(255,255,255,${.2 + (i * 37 % 60) / 90})`; c.fillRect(i * 97 % 100 / 100 * w, i * 53 % 60 / 100 * h, 2, 2); }
    const r = c.createRadialGradient(w / 2, h * .8, 0, w / 2, h * .8, h * (.75 + Math.sin(t * 7) * .03)); r.addColorStop(0, "rgba(255,150,50,.55)"); r.addColorStop(1, "rgba(255,120,40,0)"); c.fillStyle = r; c.fillRect(0, 0, w, h); c.fillStyle = "#07060c"; for (let i = 0; i < 12; i++) { const x = i / 11 * w, k = h * (.2 + i * 7 % 5 * .035); if (Math.abs(i - 5.5) < 2) continue; c.beginPath(); c.moveTo(x - k * .28, h * .78); c.lineTo(x, h * .78 - k); c.lineTo(x + k * .28, h * .78); c.fill(); } c.fillRect(0, h * .77, w, h);
    ["#e2453c", "#ff8a2a", "#ffd257", "#fff3c4"].forEach((k, i) => { c.fillStyle = k; const z = 1 - i * .22; c.beginPath(); c.moveTo(w / 2 - h * .11 * z, h * .86); for (let a = 0; a <= 10; a++) { const p = a / 10, y = h * (.86 - Math.sin(p * Math.PI) * (.36 + .05 * Math.sin(t * 9 + a * 2 + i)) * z); c.lineTo(w / 2 + (p - .5) * h * .22 * z + Math.sin(t * 6 + a + i) * h * .012, y); } c.fill(); });
    c.strokeStyle = "#4a2c1c"; c.lineWidth = h * .035; c.lineCap = "round"; c.beginPath(); c.moveTo(w / 2 - h * .14, h * .9); c.lineTo(w / 2 + h * .14, h * .85); c.moveTo(w / 2 + h * .14, h * .9); c.lineTo(w / 2 - h * .14, h * .85); c.stroke(); for (let i = 0; i < 16; i++) { const p = (t * .35 + i * .13) % 1; c.fillStyle = `rgba(255,190,90,${1 - p})`; c.fillRect(w / 2 + Math.sin(i * 5 + t) * h * .12 * (1 + p), h * (.75 - p * .6), 3, 3); }
  }
  const sample = (name, w, h, f, o = {}) => { const cv = canvas(w, h), c = cv.getContext("2d"); let last = null; add(name, Object.assign({ w, h, sample: true, at(t) { const k = Math.round(t * 30); if (k !== last) { last = k; f(c, w, h, t); } return cv; } }, o)); };
  sample("Beach by day", 900, 600, (c, w, h) => beach(c, w, h, false, 0)); sample("Beach at night", 900, 600, (c, w, h) => beach(c, w, h, true, 0));
  sample("Waves on the beach", 640, 360, (c, w, h, t) => beach(c, w, h, false, t), { kind: "video", dur: 18, dark: false }); sample("Campfire", 640, 360, fire, { kind: "video", dur: 12, dark: true });
  let nth = 0; const free = (n) => { while (media[n] || Art.WALLS[n]) n = n.replace(/( \d+)?$/, () => " " + ++nth + ""); return n; };
  const clean = (f) => f.name.replace(/\.[^.]*$/, "").replace(/[_-]+/g, " ").slice(0, 22) || "Your photo";
  function load(f, done) {
    const u = URL.createObjectURL(f), bad = () => { URL.revokeObjectURL(u); L.toast(f.type.startsWith("video") ? "That video couldn't be opened. Try another one." : "That picture couldn't be opened. Try another one."); };
    if (f.type.startsWith("video")) { const v = document.createElement("video"); v.muted = v.playsInline = true; v.preload = "auto"; v.onerror = bad; v.onloadeddata = () => { v.onloadeddata = null; const n = free(clean(f)); add(n, { kind: "video", w: v.videoWidth, h: v.videoHeight, dur: v.duration, el: v, at: () => v }); done(n); }; v.src = u; return; }
    const im = new Image(); im.onload = () => { const n = free(clean(f)); add(n, { w: im.naturalWidth, h: im.naturalHeight, at: () => im }); done(n); }; im.onerror = bad; im.src = u;
  }
  const names = () => [...Object.keys(Art.WALLS), ...Object.keys(media)];
  // Where in the video this is, from the time the background has been moving.
  const vt = (m, t) => { const len = Math.max(.2, m.to - m.from); t *= m.speed / 100; return m.from + (m.once ? Math.min(t, len - .04) : t % len); };
  const side = (w, h) => w > h * 1.05 ? "side" : "up";
  function box(m, W, H, f = m.fit[side(W, H)]) {
    const q = f.turn % 180 !== 0, iw = q ? m.h : m.w, ih = q ? m.w : m.h; let sx = W / iw, sy = H / ih; if (f.mode === "Fill the screen") sx = sy = Math.max(sx, sy); if (f.mode === "Whole picture") sx = sy = Math.min(sx, sy);
    const z = f.zoom / 100, w = iw * sx * z, h = ih * sy * z; return { w, h, x: (W - w) / 2 + f.x * Math.abs(w - W) / 2, y: (H - h) / 2 + f.y * Math.abs(h - H) / 2, q, f };
  }
  function place(c, W, H, m, t) {
    const b = box(m, W, H), im = m.at(m.kind === "video" ? vt(m, t) : 0), f = b.f; if (m.el && !m.el.videoWidth) return;
    if (b.w < W - 1 || b.h < H - 1) { if (f.edge === "Black") { c.fillStyle = "#000"; c.fillRect(0, 0, W, H); } else { const n = f.edge === "Blurred" ? 14 : 1, s = canvas(n, n), sc = s.getContext("2d"); sc.imageSmoothingQuality = "high"; sc.drawImage(im, 0, 0, n, n); c.imageSmoothingQuality = "high"; const k = f.edge === "Blurred" ? .12 : 0; c.drawImage(s, n * k, n * k, n - 2 * n * k, n - 2 * n * k, 0, 0, W, H); } }
    c.save(); c.translate(b.x + b.w / 2, b.y + b.h / 2); c.rotate(f.turn * Math.PI / 180); c.scale(f.flip ? -1 : 1, 1); const w = b.q ? b.h : b.w, h = b.q ? b.w : b.h; c.drawImage(im, -w / 2, -h / 2, w, h); c.restore();
  }

  // ---------- what shows when ----------
  const timed = () => ["Sunrise and sunset", "At your times"].includes(S().wallWhen);
  let demo = null; const now = () => { if (demo != null) return demo; const d = new Date(); return d.getHours() * 60 + d.getMinutes() + d.getSeconds() / 60; };
  function slots() {
    const s = S(); Art.own = [s.wA, s.wB, s.wC, s.wD]; const nm = (n) => n && (Art.WALLS[n] || media[n]) ? n : Art.WALLS[s.wallpaper] || media[s.wallpaper] ? s.wallpaper : "Alpenglow";
    if (s.wallWhen === "Never") return [{ k: "one", name: nm(""), dark: s.wallOne === "Dark", label: "All the time" }];
    if (s.wallWhen === "At your times") return s.wallParts.map((p, i, a) => ({ k: i, name: nm(p.w), dark: p.d, from: p.at, to: a[(i + 1) % a.length].at, label: `${hm(p.at)} to ${hm(a[(i + 1) % a.length].at)}` }));
    const at = s.wallWhen === "Sunrise and sunset"; return [{ k: "wallL", name: nm(s.wallL), dark: false, label: "Light", from: at ? SUN[0] : null, to: SUN[1] }, { k: "wallD", name: nm(s.wallD), dark: true, label: "Dark", from: at ? SUN[1] : null, to: SUN[0] }];
  }
  const inn = (x, m) => x.from == null || x.from === x.to || (x.from < x.to ? m >= x.from && m < x.to : m >= x.from || m < x.to);
  /** The slot that shows, the one before it, and how far the change is (1 is done). */
  function active(m = now()) {
    const l = slots(); if (!timed()) return { i: l.length > 1 && dark() ? 1 : 0, l, mix: 1 }; const i = Math.max(0, l.findIndex((x) => inn(x, m))), len = ((l[i].to - l[i].from + DAY) % DAY) || DAY, f = Math.min(FADE[S().wallFade], len);
    return { i, l, was: (i + l.length - 1) % l.length, mix: l.length > 1 && f ? clamp(((m - l[i].from + DAY) % DAY) / f, 0, 1) : 1 };
  }
  function dark() { const s = S(); return s.theme === "Dark" || s.theme === "True black" || s.theme === "System" && (timed() && s.wallTheme ? (() => { const m = now(), x = slots().find((q) => inn(q, m)); return !!(x && x.dark); })() : matchMedia("(prefers-color-scheme: dark)").matches); }
  const isMoving = (x) => { const w = S().wallMove, m = media[x.name]; return w === "Off" ? false : m ? m.kind === "video" : w === "All of them" ? !Art.STILL.includes(x.name) : Art.MOVING.includes(x.name); };
  /** One photo for both light and dark gets darker at night. */
  const dims = (x) => x.dark && media[x.name] && S().wallDark && (S().wallWhen === "Never" || slots().some((y) => !y.dark && y.name === x.name));
  function draw(c, W, H, x, t) {
    const m = media[x.name]; if (m) place(c, W, H, m, t); else Art.WALLS[x.name](c, W, H, x.dark, isMoving(x) || Art.MOVING.includes(x.name) ? t || (Art.MOVING.includes(x.name) ? 4 : 0) : 0);
    if (dims(x)) { c.fillStyle = "rgba(5,8,28,.45)"; c.fillRect(0, 0, W, H); }
  }

  // ---------- on the home screen ----------
  let cv, bl, W = 0, H = 0, key = "", rev = 0, T = 0, amt = 1, seen = performance.now(), before = null, fadeAt = 0, frames = 0, tmp;
  const poke = () => { seen = performance.now(); };
  function full(c, w, h, a, t) { const x = a.l[a.i]; if (a.mix < 1) { draw(c, w, h, a.l[a.was], t); tmp = tmp && tmp.width === (w | 0) && tmp.height === (h | 0) ? tmp : canvas(w, h); const o = tmp.getContext("2d"); draw(o, w, h, x, t); c.globalAlpha = a.mix; c.drawImage(tmp, 0, 0); c.globalAlpha = 1; } else draw(c, w, h, x, t); }
  function paint(c = cv.getContext("2d"), w = cv.width, h = cv.height) { full(c, w, h, active(), T); const q = S().wallSat; if (q !== 100 && c === cv.getContext("2d")) { const o = canvas(w, h), x = o.getContext("2d"); x.filter = `saturate(${q}%)`; x.drawImage(cv, 0, 0); c.drawImage(o, 0, 0); } }
  const stamp = () => { const a = active(), s = S(); return [a.l[a.i].k, a.l[a.i].name, a.l[a.i].dark, a.mix < 1 ? Math.floor(a.mix * 24) : 1, W, H, s.wallSat, s.wA, s.wB, s.wC, s.wD, s.wallDark, s.wallMove, rev].join(); };
  /** Paints again if what shows has changed. Gives back how bright it is, or null when nothing changed. */
  function update(a, b, w, h) {
    cv = a; bl = b; const size = W !== w || H !== h; W = w; H = h; const k = stamp(); if (k === key) return null; const was = key.split(",").slice(0, 3).join(), is = k.split(",").slice(0, 3).join(); key = k;
    if (was && was !== is && !size && cv.width > 1) { before = canvas(cv.width, cv.height); before.getContext("2d").drawImage(cv, 0, 0); fadeAt = performance.now(); if (was.split(",")[1] !== is.split(",")[1]) T = 0; }
    const z = Math.min(2, devicePixelRatio || 1); cv.width = w * z; cv.height = h * z; paint(); const l = Art.soften(cv, bl); if (before) over(); return l;
  }
  function over() { const d = window.Motion ? 700 * Motion.slow : 700, p = (performance.now() - fadeAt) / d; if (p >= 1) { before = null; return; } const c = cv.getContext("2d"); c.globalAlpha = 1 - p * p * (3 - 2 * p); c.drawImage(before, 0, 0, cv.width, cv.height); c.globalAlpha = 1; }
  let last = 0; function loop(n) {
    requestAnimationFrame(loop); if (!cv || document.hidden || !window.L) return; const dt = Math.min(.1, (n - last) / 1000); if (n - last < 30) return; last = n;
    const s = S(), a = active(), l = a.mix < 1 ? [a.l[a.i], a.l[a.was]] : [a.l[a.i]], home = !L.R.apps.length && !L.R.locked || demo != null, rest = { "Never": 1e9, "After 10 seconds": 1e4, "After 30 seconds": 3e4, "After 2 minutes": 12e4 }[s.wallRest], go = home && l.some(isMoving) && !(s.wallSave && Walls.low) && (demo != null || n - seen < rest);
    amt += ((go ? 1 : 0) - amt) * Math.min(1, dt * 2.5); const runs = amt > .02 && home && l.some(isMoving); T += runs ? dt * amt * (media[l[0].name] ? 1 : s.wallSpeed / 100) : 0;
    Object.values(media).forEach((m) => { if (!m.el) return; const on = runs && l.some((x) => x.name === m.name) || pageOf === m.name; if (on) { m.el.playbackRate = m.speed / 100; if (m.el.currentTime < m.from - .1 || m.el.currentTime >= m.to - .05) { if (m.once && pageOf !== m.name) return m.el.pause(); m.el.currentTime = m.from; } if (m.el.paused) m.el.play().catch(() => {}); } else if (!m.el.paused) m.el.pause(); });
    if (demo == null && timed() && stamp() !== key) L.applyNow("wallpaper"); if (runs || before || demo != null) { if (runs || before) { paint(); if (before) over(); if (++frames % 6 === 0) Art.soften(cv, bl); } }
  }
  requestAnimationFrame(loop); addEventListener("pointerdown", poke, true); addEventListener("wheel", poke, true);

  // ---------- a whole day in a few seconds ----------
  let dayT = 0; function stopDay() { cancelAnimationFrame(dayT); if (demo == null) return; demo = null; const e = L.$(".wday", L.dev); if (e) e.remove(); L.applyNow("wallpaper"); }
  function day() {
    stopDay(); L.closeAll(); const e = L.h(`<button class="wday" aria-label="Stop"><b></b><i><u></u></i><span>Tap to stop</span></button>`); L.dev.append(e); e.onclick = stopDay; const t0 = performance.now(), len = 14000 * Motion.slow; let k = "";
    const f = () => { const p = (performance.now() - t0) / len; if (p >= 1) return stopDay(); demo = (300 + p * DAY) % DAY; L.$("b", e).textContent = hm(Math.floor(demo / 5) * 5); L.$("u", e).style.width = p * 100 + "%"; const q = stamp(); if (q !== k) { k = q; const d = L.dev.classList.contains("dark"); if (dark() !== d) L.applyNow("theme"); else L.applyNow("wallpaper"); } dayT = requestAnimationFrame(f); }; f();
  }

  // ---------- the page in Settings ----------
  let sel = "all", pageOf = "", edit = "", orient = "up"; const thumbs = {};
  const thumb = (n, how) => media[n] ? (media[n]._t = media[n]._t && media[n]._tv === rev ? media[n]._t : (media[n]._tv = rev, (() => { const c = canvas(110, 200), m = media[n], f = m.fit.up; m.fit.up = FIT(); place(c.getContext("2d"), 110, 200, m, 1); m.fit.up = f; return c.toDataURL("image/jpeg", .85); })())) : n === "Your colors" ? Art.thumb(n, how) : thumbs[n + how] = thumbs[n + how] || Art.thumb(n, how);
  const put = (k, v) => { const s = S(); if (k === "at") { const p = s.wallParts.map((x) => ({ ...x })); p[v[0]] = { ...p[v[0]], ...v[1] }; s.wallParts = p; } else s[k] = v; Settings.save(); L.applyNow("wallpaper"); };
  function choose(n) {
    const s = S(), l = slots(), one = l[sel] && l.length > 1 ? l[sel] : null, was = JSON.stringify([s.wallpaper, s.wallL, s.wallD, s.wallParts]), wm = s.wallMove;
    if (!one) { s.wallpaper = n; s.wallL = s.wallD = ""; if (s.wallWhen === "At your times") s.wallParts = s.wallParts.map((p) => ({ ...p, w: "" })); } else if (typeof one.k === "number") put("at", [one.k, { w: n }]); else s[one.k] = n;
    // A moving one that stands still would look broken.
    if ((Art.MOVING.includes(n) || media[n] && media[n].kind === "video") && s.wallMove === "Off") { s.wallMove = "Only moving ones"; L.toast("Movement is on again"); } Settings.save(); L.applyNow("wallpaper"); return was !== JSON.stringify([s.wallpaper, s.wallL, s.wallD, s.wallParts]) || wm !== s.wallMove;
  }
  const sum = () => { const l = slots(), n = [...new Set(l.map((x) => x.name))]; return `${n.slice(0, 2).join(" and ")}${n.length > 2 ? ` and ${n.length - 2} more` : ""}. ${S().wallWhen === "Never" ? "Always the same" : S().wallWhen === "At your times" ? `${l.length} parts of the day` : S().wallWhen}.`; };
  const sun = (x) => L.gl(x.dark ? "moon" : "sun");
  function bar(l, own) {
    const seg = (x, i) => { const p = (a, b) => `<button class="wsg ${sel === i ? "on" : ""}" data-s="${i}" style="left:${a / DAY * 100}%;width:${(b - a) / DAY * 100}%;background-image:url(${thumb(x.name, x.dark ? 1 : 0)})" aria-label="${x.label}, ${L.esc(x.name)}">${(b - a) > 100 ? sun(x) : ""}</button>`; return x.from === x.to ? p(0, DAY) : x.from < x.to ? p(x.from, x.to) : p(x.from, DAY) + (x.to ? p(0, x.to) : ""); };
    return `<div class="wtl"><div class="wbr">${l.map(seg).join("")}</div>${own && l.length > 1 ? l.map((x, i, q) => `<i class="whd ${i && x.from - q[i - 1].from < 150 ? "sm" : ""}" tabindex="0" role="slider" data-h="${i}" aria-label="${x.dark ? "Dark" : "Light"} part starts" aria-valuemin="0" aria-valuemax="1439" aria-valuenow="${x.from}" aria-valuetext="${hm(x.from)}" style="left:${x.from / DAY * 100}%"><b>${hm(x.from)}</b></i>`).join("") : ""}<u class="wnw" style="left:${now() / DAY * 100}%" title="Now"></u></div><div class="wtk" aria-hidden="true">${["0", "6", "12", "18", "24"].map((x) => `<span>${x}</span>`).join("")}</div>`;
  }
  function page(b, d, rows, rowHtml, wire) {
    const s = S(), l = slots(), many = l.length > 1, own = s.wallWhen === "At your times"; if (!many) sel = 0; else if (sel !== "all" && !l[sel]) sel = "all"; const on = active().i, x = sel === "all" || !many ? null : l[sel], how = x ? x.dark ? 1 : 0 : many ? "both" : l[0].dark ? 1 : 0, cur = x ? [x.name] : l.map((y) => y.name), all = cur.every((n) => n === cur[0]), R = (...k) => rows.filter((r) => k.includes(r.id)).map((r) => rowHtml(r)).join("");
    const tile = (n) => { const m = media[n]; return `<button data-w="${L.esc(n)}" aria-pressed="${all && cur[0] === n}" class="${all && cur[0] === n ? "on" : ""}"><i style="background-image:url(${thumb(n, how)})">${Art.MOVING.includes(n) || m && m.kind === "video" ? `<em>${L.gl(m ? "video" : "play")}</em>` : ""}</i><span>${L.esc(n)}</span></button>`; };
    const pics = Object.keys(Art.WALLS), mine = Object.keys(media), pm = [...new Set(cur)].filter((n) => media[n]), ar = L.G.W / L.G.H, fh = ar > 1 ? 104 : 172, fw = Math.min(190, fh * ar);
    b.innerHTML = `<div class="grp wtop"><div class="wfs">${l.map((y, i) => `<button class="wf ${sel === i && many ? "on" : ""}" data-s="${i}" aria-pressed="${sel === i && many}"><canvas width="${fw * 2 | 0}" height="${fh * 2 | 0}" style="width:${fw}px;height:${fh}px"></canvas><b>${sun(y)}${y.label}</b><small>${i === on ? "Showing now" : y.from != null && !own ? `From ${hm(y.from)}` : "&nbsp;"}</small></button>`).join("")}</div>
      ${timed() ? bar(l, own) : ""}
      ${own && x ? `<div class="wpt"><label>From<input type="time" step="300" data-t="0" value="${iso(x.from)}"></label><label>To<input type="time" step="300" data-t="1" value="${iso(x.to)}"></label><div class="seg"><button data-v="0" class="${x.dark ? "" : "on"}">Light</button><button data-v="1" class="${x.dark ? "on" : ""}">Dark</button></div></div>` : ""}
      ${own ? `<div class="btns"><button data-add ${l.length >= 8 ? "disabled" : ""}>${x ? "Split this part" : "Add a part"}</button>${x && l.length > 2 ? `<button data-rm>Remove it</button>` : ""}</div>` : ""}
      ${own && !x ? `<p class="mut wnt">Drag the handles to change the times. Tap a part to give it its own background.</p>` : ""}
      ${s.wallWhen === "Never" ? `<div class="wpt"><div class="seg"><button data-one="Light" class="${s.wallOne === "Light" ? "on" : ""}">Light version</button><button data-one="Dark" class="${s.wallOne === "Dark" ? "on" : ""}">Dark version</button></div></div>` : ""}
      ${timed() ? `<button class="row act wdy" data-day><i class="tile">${L.gl("play")}</i><div class="rl"><span>See a whole day</span><small>Runs through 24 hours on your home screen</small></div></button>` : ""}
      <label class="row wwh"><div class="rl"><span>Changes</span><small>${WHEN[s.wallWhen]}</small></div><select data-when aria-label="When the background changes">${Object.keys(WHEN).map((k) => `<option ${k === s.wallWhen ? "selected" : ""}>${k}</option>`).join("")}</select></label>${timed() ? R("wallFade", "wallTheme") : ""}</div>
      ${many ? `<h4 class="gh">Choose a background for</h4><div class="grp"><div class="wpt"><div class="seg ${own ? "wrap" : ""} wfr"><button data-s="all" class="${sel === "all" ? "on" : ""}">${own ? "The whole day" : "Both"}</button>${l.map((y, i) => `<button data-s="${i}" class="${sel === i ? "on" : ""}">${own ? sun(y) + hm(y.from) : y.label}</button>`).join("")}</div></div></div>` : ""}
      <h4 class="gh">Your photos and videos</h4><div class="grp"><div class="row col"><div class="walls wls"><label><i class="pho">${L.gl("image")}</i><span>Add a photo</span><input type="file" accept="image/*" data-f></label><label><i class="pho">${L.gl("video")}</i><span>Add a video</span><input type="file" accept="video/*" data-f></label>${mine.map(tile).join("")}</div>
        ${!x && many && pm.length && all ? `<small>${s.wallDark ? "It gets darker at night. " : ""}For a different one at night, choose ${own ? "a part of the day" : "Dark"} above first.</small>` : ""}</div>${pm.map((n) => `<button class="row nav" data-fit="${L.esc(n)}"><i class="tile">${L.gl("sliders-horizontal")}</i><div class="rl"><span>Fit ${L.esc(n)}</span><small>${media[n].kind === "video" ? "Position, zoom, start and end, speed" : "Position, zoom, turn, edges"}</small></div>${L.gl("chevron-right")}</button>`).join("")}</div>
      <h4 class="gh">Light and dark in one</h4><div class="grp"><div class="row col"><div class="walls wls">${pics.filter((n) => !Art.MOVING.includes(n)).map(tile).join("")}</div></div>${cur.includes("Your colors") ? R("wA", "wB", "wC", "wD") : ""}</div>
      <h4 class="gh">Moving</h4><div class="grp"><div class="row col"><div class="walls wls">${Art.MOVING.map(tile).join("")}</div></div>${R("wallMove", "wallSpeed", "wallRest", "wallSave")}</div>
      <h4 class="gh">Look</h4><div class="grp">${R("wallDark", "wallBlur", "wallDim", "wallSat")}</div>
      <h4 class="gh">On the phone</h4><div class="grp">${R("phoneWall", "wallLive")}</div>`;
    wire(b, rows); const base = b.onclick, cs = L.$$(".wf canvas", b), re = () => Settings.redraw();
    const show = (t) => cs.forEach((c, i) => { const y = slots()[i]; if (y) draw(c.getContext("2d"), c.width, c.height, y, t); }); show(0); pageOf = "";
    if (l.some(isMoving)) { let n = 0; const t0 = performance.now(), f = (q) => { if (!cs[0].isConnected) return; if (++n % 2 === 0 && !document.hidden) show((q - t0) / 1000 * S().wallSpeed / 100); requestAnimationFrame(f); }; requestAnimationFrame(f); }
    b.onclick = (e) => {
      const g = (q) => { const r = e.target.closest(`[data-${q}]`); return r && b.contains(r) ? r.dataset[q] : null; }; let v;
      if ((v = g("w")) != null) { choose(v); return re(); } if ((v = g("fit")) != null) { edit = v; orient = side(L.G.W, L.G.H); return Settings.go("wallfit"); }
      if (g("day") != null) return day(); if ((v = g("one")) != null) { put("wallOne", v); return re(); } if ((v = g("v")) != null) { put("at", [sel, { d: v === "1" }]); L.applyNow("theme"); return re(); }
      if (g("add") != null) { const p = S().wallParts, i = x ? sel : l.map((y, j) => [((y.to - y.from + DAY) % DAY) || DAY, j]).sort((a, c) => c[0] - a[0])[0][1], len = ((l[i].to - l[i].from + DAY) % DAY) || DAY; if (len < 60) return L.toast("This part is too short to split."); const at = Math.round((l[i].from + len / 2) / 15) * 15 % DAY, w = { at, w: p[i].w, d: at >= 1140 || at < 420 }; const n = [...p, w].sort((a, c) => a.at - c.at); put("wallParts", n); sel = n.indexOf(w); return re(); }
      if (g("rm") != null) { const old = S().wallParts; put("wallParts", old.filter((_, i) => i !== sel)); sel = "all"; re(); return L.toast("Part removed", () => { put("wallParts", old); re(); }); }
      if ((v = g("s")) != null) { sel = v === "all" || !many ? "all" : +v === sel && !e.target.closest(".seg") ? "all" : +v; return re(); } base(e);
    };
    L.$("[data-when]", b).onchange = (e) => { sel = "all"; put("wallWhen", e.target.value); L.applyNow("theme"); re(); };
    L.$$("[data-f]", b).forEach((i) => i.onchange = () => i.files[0] && load(i.files[0], (n) => { rev++; choose(n); re(); }));
    L.$$("[data-t]", b).forEach((i) => { i.onkeydown = (e) => e.stopPropagation(); i.onchange = () => { const [h, m] = i.value.split(":").map(Number); if (isNaN(h)) return; const k = +i.dataset.t ? (sel + 1) % l.length : sel; if (!move(k, h * 60 + m)) L.toast("That would cover the part next to it."); re(); }; });
    // A handle stops a quarter of an hour before the next one.
    const move = (k, at) => { const p = S().wallParts, n = p.length, lo = p[(k + n - 1) % n].at, span = n === 1 ? DAY : ((p[(k + 1) % n].at - lo + DAY) % DAY) || DAY, off = (at - lo + DAY) % DAY; if (off < 15 || off > span - 15) return false; const c = p.map((q, i) => i === k ? { ...q, at: at % DAY } : q), me = c[k], was = sel === "all" ? null : c[sel]; c.sort((a, z) => a.at - z.at); put("wallParts", c); if (was) sel = c.indexOf(was); return c.indexOf(me) + 1; };
    const tl = L.$(".wtl", b); L.$$(".whd", b).forEach((h) => {
      let k = +h.dataset.h; const part = () => { const p = slots(), q = p[k]; h.style.left = q.from / DAY * 100 + "%"; L.$("b", h).textContent = hm(q.from); const z = L.h(`<div>${bar(p, false)}</div>`); L.$(".wbr", tl).innerHTML = L.$(".wbr", z).innerHTML; L.$$(".wf b", b).forEach((e2, i) => p[i] && (e2.innerHTML = sun(p[i]) + p[i].label)); };
      h.onpointerdown = (e) => { e.preventDefault(); e.stopPropagation(); h.setPointerCapture(e.pointerId); h.classList.add("on"); h.onpointermove = (m) => { const r = tl.getBoundingClientRect(), at = clamp(Math.round((m.clientX - r.left) / r.width * DAY / 15) * 15, 0, DAY - 15), i = move(k, at); if (i) { k = i - 1; part(); } }; h.onpointerup = h.onpointercancel = () => { h.onpointermove = null; re(); }; };
      h.onkeydown = (e) => { const q = { ArrowLeft: -15, ArrowRight: 15 }[e.key]; if (!q) return; e.preventDefault(); e.stopPropagation(); const i = move(k, (slots()[k].from + q + DAY) % DAY); if (i) { k = i - 1; re(); const n = L.$(`.whd[data-h="${k}"]`, L.dev); if (n) n.focus(); } };
    });
  }

  // ---------- fitting a photo or video ----------
  function fitPage(b) {
    const m = media[edit]; if (!m) return Settings.back(); pageOf = m.kind === "video" ? m.name : ""; const f = m.fit[orient], big = Math.max(L.G.W, L.G.H), small = Math.min(L.G.W, L.G.H), ow = orient === "up" ? small : big, oh = orient === "up" ? big : small, room = Math.min(L.G.W - 48, 640), z = Math.min(room / ow, Math.max(190, Math.min(360, L.G.H * .42)) / oh), w = ow * z, h = oh * z, seg = (k, l, v) => `<div class="seg">${l.map((o) => `<button data-${k}="${o}" class="${o === v ? "on" : ""}" aria-pressed="${o === v}">${o}</button>`).join("")}</div>`, sec = (t) => `${Math.floor(t / 60)}:${String(Math.floor(t % 60)).padStart(2, "0")}`;
    b.innerHTML = `<div class="wfe"><canvas width="${w * 2 | 0}" height="${h * 2 | 0}" style="width:${w}px;height:${h}px" tabindex="0" role="img" aria-label="${L.esc(m.name)}. Drag to move, pinch to zoom."></canvas><p class="mut">Drag to move it. Pinch or scroll to zoom.</p></div>
      <div class="grp"><div class="row col">${seg("o", ["Upright", "Sideways"], orient === "up" ? "Upright" : "Sideways")}<small>Each way of holding the phone keeps its own fit.</small></div></div>
      <h4 class="gh">Fit</h4><div class="grp"><div class="row col">${seg("m", ["Fill the screen", "Whole picture", "Stretch"], f.mode)}</div>
        <div class="row col"><div class="rh"><div class="rl"><span>Zoom</span></div><output>${f.zoom}%</output></div><input type="range" min="50" max="400" value="${f.zoom}" data-z aria-label="Zoom"></div>
        ${f.mode === "Whole picture" || f.zoom < 100 ? `<div class="row col"><div class="rl"><span>Around it</span></div>${seg("e", ["Blurred", "Its color", "Black"], f.edge)}</div>` : ""}
        <div class="btns wft"><button data-b="turn">Turn</button><button data-b="flip">Mirror</button><button data-b="mid">Start over</button></div></div>
      ${m.kind === "video" ? `<h4 class="gh">Video</h4><div class="grp"><div class="row col"><div class="rh"><div class="rl"><span>Part to play</span></div><output>${sec(m.from)} to ${sec(m.to)}</output></div><div class="wtr"><div class="wst"></div><i style="left:${m.from / m.dur * 100}%;right:${100 - m.to / m.dur * 100}%"></i><input type="range" min="0" max="${m.dur}" step=".1" value="${m.from}" data-a aria-label="Start"><input type="range" min="0" max="${m.dur}" step=".1" value="${m.to}" data-c aria-label="End"></div></div>
        <div class="row col"><div class="rl"><span>Plays</span></div>${seg("p", ["Over and over", "Once, then rests"], m.once ? "Once, then rests" : "Over and over")}<small>${m.once ? "It plays again each time you come back to the home screen." : "Rests by itself when you leave the phone alone. Change that under Moving."}</small></div>
        <div class="row col"><div class="rh"><div class="rl"><span>Speed</span></div><output>${m.speed}%</output></div><input type="range" min="25" max="200" step="5" value="${m.speed}" data-sp aria-label="Speed"></div>
        <div class="row"><div class="rl"><span>Sound</span><small>A background never makes sound or stops your music.</small></div></div></div>` : ""}
      ${m.sample ? "" : `<div class="btns wdl"><button data-del>Delete ${L.esc(m.name)}</button></div>`}`;
    const c = L.$("canvas", b), g = c.getContext("2d"), t0 = performance.now(); const dr = () => place(g, c.width, c.height, { ...m, fit: { up: f, side: f } }, (performance.now() - t0) / 1000), live = () => { if (!c.isConnected) { if (pageOf === m.name) pageOf = ""; return; } dr(); if (m.kind === "video") requestAnimationFrame(live); }; dr(); m.kind === "video" && requestAnimationFrame(live);
    if (m.kind === "video") { const st = L.$(".wst", b); for (let i = 0; i < 7; i++) { const q = canvas(96, 72); if (!m.el) { q.getContext("2d").drawImage(m.at(m.dur * i / 7), 0, 0, m.w, m.h, 0, 0, 96, 72); } else q.getContext("2d").drawImage(m.el, 0, 0, 96, 72); st.append(q); } }
    const ch = (redo) => { rev++; f._own = true; L.applyNow("wallpaper"); if (redo) Settings.redraw(); else dr(); }, zoom = (v) => { f.zoom = clamp(Math.round(v), 50, 400); L.$("[data-z]", b).value = f.zoom; L.$("[data-z]", b).closest(".row").querySelector("output").textContent = f.zoom + "%"; ch(); };
    const P = new Map(); let d0 = 0, z0 = 100; const dist = () => { const [p, q] = [...P.values()]; return Math.hypot(p.x - q.x, p.y - q.y); };
    c.onpointerdown = (e) => { e.preventDefault(); e.stopPropagation(); c.setPointerCapture(e.pointerId); P.set(e.pointerId, { x: e.clientX, y: e.clientY }); if (P.size === 2) { d0 = dist(); z0 = f.zoom; } };
    c.onpointermove = (e) => { const p = P.get(e.pointerId); if (!p) return; const k = L.R.scale, dx = (e.clientX - p.x) / k, dy = (e.clientY - p.y) / k; p.x = e.clientX; p.y = e.clientY; if (P.size === 2) return zoom(z0 * dist() / d0); const q = box(m, w, h, f), sx = Math.abs(q.w - w) / 2, sy = Math.abs(q.h - h) / 2; if (sx > .5) f.x = clamp(f.x + dx / sx, -1, 1); if (sy > .5) f.y = clamp(f.y + dy / sy, -1, 1); dr(); };
    c.onpointerup = c.onpointercancel = (e) => { P.delete(e.pointerId); if (!P.size) ch(); }; c.onwheel = (e) => { e.preventDefault(); e.stopPropagation(); zoom(f.zoom * (e.deltaY < 0 ? 1.06 : .94)); };
    c.onkeydown = (e) => { const q = { ArrowLeft: [-.1, 0], ArrowRight: [.1, 0], ArrowUp: [0, -.1], ArrowDown: [0, .1] }[e.key]; if (!q) return; e.preventDefault(); e.stopPropagation(); f.x = clamp(f.x + q[0], -1, 1); f.y = clamp(f.y + q[1], -1, 1); ch(); };
    L.$("[data-z]", b).oninput = (e) => zoom(+e.target.value); const on = (q, fn) => { const i = L.$(q, b); if (i) { i.oninput = () => fn(+i.value, i); i.onchange = () => ch(1); } };
    const cut = () => { const o = L.$(".wtr", b); L.$("i", o).style.cssText = `left:${m.from / m.dur * 100}%;right:${100 - m.to / m.dur * 100}%`; o.closest(".row").querySelector("output").textContent = `${sec(m.from)} to ${sec(m.to)}`; };
    on("[data-a]", (v, i) => { m.from = Math.min(v, m.to - Math.min(1, m.dur / 2)); i.value = m.from; cut(); }); on("[data-c]", (v, i) => { m.to = Math.max(v, m.from + Math.min(1, m.dur / 2)); i.value = m.to; cut(); }); on("[data-sp]", (v, i) => { m.speed = v; i.closest(".row").querySelector("output").textContent = v + "%"; });
    b.onclick = (e) => { const q = e.target.closest("button"); if (!q) return; const s = q.dataset; if (s.o) { orient = s.o === "Upright" ? "up" : "side"; return Settings.redraw(); } if (s.m) { f.mode = s.m; f.zoom = Math.max(100, f.zoom); return ch(1); } if (s.e) { f.edge = s.e; return ch(1); } if (s.p) { m.once = s.p !== "Over and over"; return ch(1); } if (s.b === "turn") f.turn = (f.turn + 90) % 360; if (s.b === "flip") f.flip = !f.flip; if (s.b === "mid") Object.assign(f, FIT()); if (s.b) return ch(1);
      if (q.hasAttribute("data-del")) L.ask ? del(m) : del(m); };
  }
  function del(m) { const s = S(), old = JSON.stringify([s.wallpaper, s.wallL, s.wallD, s.wallParts]); delete media[m.name]; if (s.wallpaper === m.name) s.wallpaper = "Alpenglow"; ["wallL", "wallD"].forEach((k) => { if (s[k] === m.name) s[k] = ""; }); s.wallParts = s.wallParts.map((p) => p.w === m.name ? { ...p, w: "" } : p); rev++; Settings.save(); L.applyNow("wallpaper"); Settings.back(); L.toast(`${m.name} deleted`, () => { media[m.name] = m; [s.wallpaper, s.wallL, s.wallD, s.wallParts] = JSON.parse(old); rev++; Settings.save(); L.applyNow("wallpaper"); }); }

  const next = () => { const s = S(), l = Object.keys(Art.WALLS).filter((n) => n !== "Your colors"), a = active(), x = a.l[a.i]; sel = "all"; choose(l[(l.indexOf(x.name) + 1) % l.length]); };
  const card = () => { const l = slots(); return `<div class="wcd">${l.slice(0, 4).map((x) => `<i style="background-image:url(${thumb(x.name, x.dark ? 1 : 0)})">${l.length > 1 ? sun(x) : ""}</i>`).join("")}</div>`; };
  // Decoy mode only knows your own photos and videos that are on the screen already.
  let away = {};
  function hideOwn(on) { if (!on) { Object.assign(media, away); away = {}; return; } const used = slots().map((x) => x.name); Object.values(media).forEach((m) => { if (!m.sample && !used.includes(m.name)) { away[m.name] = m; delete media[m.name]; } }); }
  window.Walls = { hideOwn, WHEN, FADE, names, slots, active, dark, update, page, fitPage, day, stopDay, next, sum, card, media, low: false, get playing() { return demo != null; }, get editing() { return edit; }, pick(i, n) { sel = i; choose(n); sel = "all"; }, sel(i) { sel = i; }, edit(n) { edit = n; orient = side(L.G.W, L.G.H); }, home() { if (Object.values(media).some((m) => m.once)) T = 0; poke(); } };
})();
