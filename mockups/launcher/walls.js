// FluidLauncher mockup: backgrounds. What shows when (light and dark, or parts of the day), what moves, and how photos and videos fit.
(function () {
  "use strict";
  const S = () => window.L ? L.S : Settings.S, clamp = (v, a, b) => Math.min(b, Math.max(a, v)), DAY = 1440, canvas = (w, h) => { const c = document.createElement("canvas"); c.width = Math.max(1, w | 0); c.height = Math.max(1, h | 0); return c; };
  const WHEN = { "With theme": "Together with the dark theme.", "At sunset": "Dark from sunset to sunrise.", "My times": "" };
  const FADE = { "At once": 0, "Over 10 minutes": 10, "Over 30 minutes": 30, "Over 2 hours": 120 }, SUN = [432, 1018];
  const hm = (m) => { m = (m + DAY) % DAY; return `${m / 60 | 0}:${String(m % 60 | 0).padStart(2, "0")}`; }, iso = (m) => hm(m).padStart(5, "0");

  // ---------- photos and videos ----------
  const FIT = Editor.FIT, media = {};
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
  const cat = (c, w, h, t) => { const p = Math.floor(t * 10 + .01) / 10 / 1.2 * Math.PI * 2, u = Math.max(0, Math.sin(p)), y = h * (.62 - u * .2), q = w / 100; c.fillStyle = "#ffcf5c"; c.fillRect(0, 0, w, h); c.fillStyle = "#f7b733"; c.fillRect(0, h * .84, w, h); c.fillStyle = "rgba(90,50,0,.25)"; c.beginPath(); c.ellipse(w / 2, h * .87, w * (.24 - u * .08), h * .03, 0, 0, 7); c.fill(); c.fillStyle = "#3d3a50"; c.beginPath(); c.ellipse(w / 2, y + 12 * q, 17 * q, (15 + u * 3) * q, 0, 0, 7); c.fill(); c.lineWidth = 5 * q; c.lineCap = "round"; c.strokeStyle = "#3d3a50"; c.beginPath(); c.moveTo(w / 2 + 14 * q, y + 18 * q); c.quadraticCurveTo(w / 2 + 34 * q, y + (18 - u * 20) * q, w / 2 + 28 * q, y - 6 * q); c.stroke(); c.beginPath(); c.arc(w / 2, y - 10 * q, 15 * q, 0, 7); c.fill(); for (const i of [-1, 1]) { c.beginPath(); c.moveTo(w / 2 + i * 14 * q, y - 12 * q); c.lineTo(w / 2 + i * 13 * q, y - 31 * q); c.lineTo(w / 2 + i * 3 * q, y - 22 * q); c.fill(); c.fillRect(w / 2 + i * 8 * q - 3 * q, y + 20 * q, 6 * q, (8 - u * 3) * q); } c.fillStyle = "#fff"; for (const i of [-1, 1]) { c.beginPath(); c.arc(w / 2 + i * 6 * q, y - 11 * q, 3.4 * q, 0, 7); c.fill(); } c.fillStyle = "#ff9db0"; c.beginPath(); c.arc(w / 2, y - 5 * q, 1.8 * q, 0, 7); c.fill(); };
  sample("Jumping cat", 240, 240, cat, { kind: "video", gif: true, dur: 1.2 });
  let nth = 0; const free = (n) => { while (media[n] || Art.WALLS[n]) n = n.replace(/( \d+)?$/, () => " " + ++nth + ""); return n; };
  const clean = (f) => f.name.replace(/\.[^.]*$/, "").replace(/[_-]+/g, " ").slice(0, 22) || "Your photo";
  function load(f, done) {
    const u = URL.createObjectURL(f), bad = () => { URL.revokeObjectURL(u); L.toast(f.type.startsWith("video") ? "That video couldn't be opened. Try another one." : "That picture couldn't be opened. Try another one."); };
    if (f.type.startsWith("video")) { const v = document.createElement("video"); v.muted = v.playsInline = true; v.preload = "auto"; v.onerror = bad; v.onloadeddata = () => { v.onloadeddata = null; const n = free(clean(f)); add(n, { kind: "video", w: v.videoWidth, h: v.videoHeight, dur: v.duration, el: v, at: () => v }); done(n); }; v.src = u; return; }
const pic = () => { const im = new Image(); im.onload = () => { const n = free(clean(f)); add(n, { w: im.naturalWidth, h: im.naturalHeight, at: () => im }); done(n); }; im.onerror = bad; im.src = u; };
    if (!/gif|webp|png/.test(f.type) || !window.ImageDecoder) return pic(); gif(f).then((o) => { if (!o) return pic(); const n = free(clean(f)); add(n, o); done(n); }, pic);
  }
  /** All pictures of a GIF, or nothing when there is only one. */
  async function gif(f) {
    const d = new ImageDecoder({ data: await f.arrayBuffer(), type: f.type }); await d.tracks.ready; const n = Math.min(400, d.tracks.selectedTrack.frameCount); if (n < 2) return null; const l = []; let t = 0, k = 1;
    for (let i = 0; i < n; i++) { const { image: v } = await d.decode({ frameIndex: i }); k = Math.min(1, 640 / Math.max(v.displayWidth, v.displayHeight)); const c = canvas(v.displayWidth * k, v.displayHeight * k); c.getContext("2d").drawImage(v, 0, 0, c.width, c.height); l.push([t, c]); t += Math.max(.02, (v.duration || 1e5) / 1e6); v.close(); }
    return { kind: "video", gif: true, w: l[0][1].width, h: l[0][1].height, dur: t, at: (s) => { let i = l.length - 1; while (i && l[i][0] > s) i--; return l[i][1]; } };
  }
  const names = () => [...Object.keys(Art.WALLS), ...Object.keys(media)];
  // Where in the video this is, from the time the background has been moving.
  /** The lock screen has its own crop and trim for a photo, video or GIF once one was set there. */
  const at9 = (m, lock) => lock && m.lock ? { ...m, ...m.lock } : m;
  const vt = (m, t) => { const len = Math.max(.2, m.to - m.from); t *= m.speed / 100; return m.from + (m.once ? Math.min(t, len - .04) : t % len); };
  const side = (w, h) => w > h * 1.05 ? "side" : "up";
  const place = (c, W, H, m, t) => Editor.draw(c, W, H, m.at(m.kind === "video" ? vt(m, t) : 0), m, m.fit[side(W, H)]);

  // ---------- what shows when ----------
  const timed = () => !S().wallOne && S().wallWhen !== "With theme";
  const now = () => { const d = new Date(); return d.getHours() * 60 + d.getMinutes() + d.getSeconds() / 60; };
  /** The light one and the dark one, or a single one that never changes. Stored as "name|L or D|M when it moves", or nothing for the matching set. */
  function slots() {
    const s = S(); Art.own = [s.wA, s.wB, s.wC, s.wD]; const own = s.wallWhen === "My times", t = own ? [s.wallFrom, s.wallTo] : timed() ? SUN : [null, null];
    const l = (s.wallOne ? ["wallL"] : ["wallL", "wallD"]).map((k, i) => { const [n, v, mv] = String(s[k] || "").split("|"), ok = Art.WALLS[n] || media[n]; return { k, name: ok ? n : Art.WALLS[s.wallpaper] || media[s.wallpaper] ? s.wallpaper : "Alpenglow", move: !!(ok && mv) || Art.MOVING.includes(ok ? n : s.wallpaper), dark: ok && v ? v === "D" : !!i, night: !!i, from: t[i], to: t[1 - i] }; }); l.forEach((x, i) => x.same = !!i && l[0].name === x.name); return l;
  }
  /** What the lock screen has: nothing while it is still the phone's own. Half a day that wasn't set shows what the home screen has then. */
  function lockSlots() {
    const s = S(), h = slots(), ok = (v) => { const [n, d, mv] = String(v || "").split("|"); return Art.WALLS[n] || media[n] ? { name: n, dark: d === "D", move: !!mv || Art.MOVING.includes(n) } : null; }; if (!ok(s.lockL) && !ok(s.lockD)) return null;
    const l = (s.lockOne ? ["lockL"] : ["lockL", "lockD"]).map((k, i) => ({ ...h[Math.min(i, h.length - 1)], ...ok(s[k]), k, lock: true, night: !!i })); l.forEach((x, i) => x.same = !!i && l[0].name === x.name); return l;
  }
  const inn = (x, m) => x.from == null || x.from === x.to || (x.from < x.to ? m >= x.from && m < x.to : m >= x.from || m < x.to);
  /** The slot that shows, the one before it, and how far the change is (1 is done). */
  function active(m = now()) {
    const l = slots(); if (!timed()) return { i: l.length > 1 && dark() ? 1 : 0, l, mix: 1 }; const i = Math.max(0, l.findIndex((x) => inn(x, m))), len = ((l[i].to - l[i].from + DAY) % DAY) || DAY, f = Math.min(FADE[S().wallFade], len);
    return { i, l, was: (i + l.length - 1) % l.length, mix: l.length > 1 && f ? clamp(((m - l[i].from + DAY) % DAY) / f, 0, 1) : 1 };
  }
  function dark() { const s = S(); return s.theme === "Dark" || s.theme === "True black" || s.theme === "System" && (timed() && s.wallTheme ? (() => { const m = now(), x = slots().find((q) => inn(q, m)); return !!(x && x.night); })() : matchMedia("(prefers-color-scheme: dark)").matches); }
  const isMoving = (x) => S().wallMove && (media[x.name] ? media[x.name].kind === "video" : x.move);
  /** One photo for both light and dark gets darker at night. */
  const dims = (x) => x.night && media[x.name] && S().wallDark && x.same;
  function draw(c, W, H, x, t) {
    const m = media[x.name] && at9(media[x.name], x.lock); if (m) place(c, W, H, m, t); else Art.WALLS[x.name](c, W, H, x.dark, x.move || Art.MOVING.includes(x.name) ? t || (Art.MOVING.includes(x.name) ? 4 : 0) : 0);
    if (dims(x)) { c.fillStyle = "rgba(5,8,28,.45)"; c.fillRect(0, 0, W, H); }
  }

  /** The final result: the wallpaper with the blur, darkness and color strength that are set. */
  const PLAIN = { blur: 0, dim: 0, sat: 100 }, lookKey = (x) => (media[x.name] ? x.name : x.name + (x.dark ? "|D" : "|L")) + (x.lock ? "@lock" : ""), lookOf = (x) => { const l = S().wallLooks || {}, k = lookKey(x); return l[k] || l[k.replace("@lock", "")] || PLAIN; }, setLook = (k, v) => { const l = { ...S().wallLooks }; if (v && (k.endsWith("@lock") || v.blur || v.dim || v.sat !== 100)) l[k] = v; else delete l[k]; S().wallLooks = l; };
  const sync = () => { const a = active(), q = lookOf(a.l[a.i]); Object.assign(S(), { wallBlur: q.blur, wallDim: q.dim, wallSat: q.sat }); };
  const mix = canvas(1, 1); function final(c, w, h, x, t, look = lookOf(x)) {
    const s = { wallBlur: look.blur, wallDim: look.dim, wallSat: look.sat }; if (!s.wallBlur && !s.wallDim && s.wallSat === 100) return draw(c, w, h, x, t); if (mix.width !== w || mix.height !== h) { mix.width = w; mix.height = h; } draw(mix.getContext("2d"), w, h, x, t);
    c.filter = `saturate(${s.wallSat}%) blur(${s.wallBlur / 9 * w / 320}px)`; const e = s.wallBlur ? w * .06 : 0; c.drawImage(mix, -e, -e, w + 2 * e, h + 2 * e); c.filter = "none"; if (s.wallDim) { c.fillStyle = `rgba(0,0,0,${s.wallDim / 100})`; c.fillRect(0, 0, w, h); }
  }
  /** What stays above the settings that change it. */
  function peek(p) {
    const l = slots(), ar = L.G.W / L.G.H, fh = Math.min(L.R.H * .38, 340, ((p.clientWidth || 340) - 12) / 2 / ar), fw = fh * ar; p.className = "pv wpk"; p.style.height = fh + "px";
    p.innerHTML = l.map((x, i) => `<div class="whm" style="width:${fw}px;height:${fh}px"><canvas width="${fw * 2 | 0}" height="${fh * 2 | 0}"></canvas>${l.length > 1 ? `<b class="wbg">${sun(i)}</b>` : ""}</div>`).join(""); const cs = L.$$("canvas", p); L.$$(".whm", p).forEach((e) => L.homeOver(e, fw));
    const show = () => cs.forEach((c, i) => slots()[i] && final(c.getContext("2d"), c.width, c.height, slots()[i], performance.now() / 1000 * S().wallSpeed / 100)); if (l.some(isMoving)) live(cs[0], show); else show();
  }

  // ---------- on the home screen ----------
  let cv, bl, W = 0, H = 0, key = "", rev = 0, T = 0, amt = 1, seen = performance.now(), before = null, fadeAt = 0, frames = 0, tmp;
  const poke = () => { seen = performance.now(); };
  function full(c, w, h, a, t) { const x = a.l[a.i]; if (a.mix < 1) { draw(c, w, h, a.l[a.was], t); tmp = tmp && tmp.width === (w | 0) && tmp.height === (h | 0) ? tmp : canvas(w, h); const o = tmp.getContext("2d"); draw(o, w, h, x, t); c.globalAlpha = a.mix; c.drawImage(tmp, 0, 0); c.globalAlpha = 1; } else draw(c, w, h, x, t); }
  function paint(c = cv.getContext("2d"), w = cv.width, h = cv.height) { full(c, w, h, active(), T); const q = S().wallSat; if (q !== 100 && c === cv.getContext("2d")) { const o = canvas(w, h), x = o.getContext("2d"); x.filter = `saturate(${q}%)`; x.drawImage(cv, 0, 0); c.drawImage(o, 0, 0); } }
  const stamp = () => { const a = active(), s = S(); return [a.l[a.i].k, a.l[a.i].name, JSON.stringify(lookOf(a.l[a.i])).replace(/,/g, ";"), a.l[a.i].dark, a.mix < 1 ? Math.floor(a.mix * 24) : 1, W, H, s.wallSat, s.wA, s.wB, s.wC, s.wD, s.wallDark, s.wallMove, a.l[a.i].move, rev].join(); };
  /** Paints again if what shows has changed. Gives back how bright it is, or null when nothing changed. */
  function update(a, b, w, h) {
    cv = a; bl = b; const size = W !== w || H !== h; W = w; H = h; sync(); const k = stamp(); if (k === key) return null; const was = key.split(",").filter((q, i) => i < 4 && i !== 2).join(), is = k.split(",").filter((q, i) => i < 4 && i !== 2).join(); key = k;
    if (was && was !== is && !size && cv.width > 1) { before = canvas(cv.width, cv.height); before.getContext("2d").drawImage(cv, 0, 0); fadeAt = performance.now(); if (was.split(",")[1] !== is.split(",")[1]) T = 0; }
    const z = Math.min(2, devicePixelRatio || 1); cv.width = w * z; cv.height = h * z; paint(); const l = Art.soften(cv, bl); if (before) over(); return l;
  }
  function over() { const d = window.Motion ? 700 * Motion.slow : 700, p = (performance.now() - fadeAt) / d; if (p >= 1) { before = null; return; } const c = cv.getContext("2d"); c.globalAlpha = 1 - p * p * (3 - 2 * p); c.drawImage(before, 0, 0, cv.width, cv.height); c.globalAlpha = 1; }
  let last = 0; function loop(n) {
    requestAnimationFrame(loop); if (!cv || document.hidden || !window.L) return; const dt = Math.min(.1, (n - last) / 1000); if (n - last < 30) return; last = n;
    const s = S(), a = active(), l = a.mix < 1 ? [a.l[a.i], a.l[a.was]] : [a.l[a.i]], home = !L.R.apps.length && !L.R.locked, rest = { "Never": 1e9, "After 10 seconds": 1e4, "After 30 seconds": 3e4, "After 2 minutes": 12e4 }[s.wallRest], go = home && l.some(isMoving) && !(s.wallSave && Walls.low) && n - seen < rest;
    amt += ((go ? 1 : 0) - amt) * Math.min(1, dt * 2.5); const runs = amt > .02 && home && l.some(isMoving); T += runs ? dt * amt * (media[l[0].name] ? 1 : s.wallSpeed / 100) : 0;
    Object.values(media).forEach((m) => { if (!m.el) return; const on = runs && l.some((x) => x.name === m.name) || pageOf === m.name; if (on) { m.el.playbackRate = m.speed / 100; if (m.el.currentTime < m.from - .1 || m.el.currentTime >= m.to - .05) { if (m.once && pageOf !== m.name) return m.el.pause(); m.el.currentTime = m.from; } if (m.el.paused) m.el.play().catch(() => {}); } else if (!m.el.paused) m.el.pause(); });
    if (timed() && stamp() !== key) L.applyNow("wallpaper"); if (runs || before) { paint(); if (before) over(); if (++frames % 6 === 0) Art.soften(cv, bl); }
  }
  requestAnimationFrame(loop); addEventListener("pointerdown", poke, true); addEventListener("wheel", poke, true);

  // ---------- choosing one ----------
  // The page is what you have now and a grid of pictures. Tapping one fills the screen with it. When it shows is asked once, when it's set.
  let pageOf = "", open = null; const thumbs = {}, away9 = new Set(), placed = new Set(), KEY = ["wallL", "wallD"], KEYS = ["wallpaper", "wallOne", "wallL", "wallD", "wallWhen", "wallFrom", "wallTo", "lockOne", "lockL", "lockD"];
  const thumb = (n, how) => media[n] ? (media[n]._t = media[n]._t && media[n]._tv === rev ? media[n]._t : (media[n]._tv = rev, (() => { const c = canvas(150, 270), m = media[n], f = m.fit.up; m.fit.up = { ...FIT(), turn: f.turn, flip: f.flip, crop: f.crop }; place(c.getContext("2d"), 150, 270, m, 1); m.fit.up = f; return c.toDataURL("image/jpeg", .85); })())) : n === "Your colors" ? Art.thumb(n, how) : thumbs[n + how] = thumbs[n + how] || Art.thumb(n, how);
  const put = (o) => { Object.assign(S(), o); Settings.save(); L.applyNow("wallpaper"); }, isV = (n) => media[n] && media[n].kind === "video";
  const hold = () => { const s = S(); return JSON.stringify(KEYS.map((k) => s[k])); }, back = (was) => { JSON.parse(was).forEach((v, i) => S()[KEYS[i]] = v); Settings.save(); L.applyNow("theme"); Settings.redraw(); };
  /** at is "pair" (a built-in one that changes with light and dark), "always", "light" or "dark". What the other side had stays. */
  function choose(x, at, where = "home") {
    const s = S(), was = hold(), lk = lockSlots(); if (where !== "home") lockIt(x, at, lk); if (where === "lock") { Settings.save(); L.applyNow("theme"); return was; }
    const n = x.name, mv = x.move ? "|M" : "", v = n + (x.dark ? "|D" : "|L") + mv, old = s.wallOne ? s.wallL || s.wallpaper + "|L" : "";
    if (at === "pair") Object.assign(s, { wallOne: false, wallpaper: n, wallL: mv && `${n}|L|M`, wallD: mv && `${n}|D|M` }); else if (at === "always") Object.assign(s, { wallOne: true, wallL: v }); else { if (old) s.wallL = s.wallD = old; s.wallOne = false; s[KEY[+(at === "dark")]] = v; }
    // A moving one that stands still would look broken.
    if (mv || isV(n)) s.wallMove = true; Settings.save(); L.applyNow("theme"); return was;
  }
  function lockIt(x, at, l) {
    const s = S(), n = x.name, mv = x.move ? "|M" : "", v = n + (x.dark ? "|D" : "|L") + mv; if (at === "pair") return Object.assign(s, { lockOne: false, lockL: `${n}|L${mv}`, lockD: `${n}|D${mv}` }); if (at === "always") return Object.assign(s, { lockOne: true, lockL: v, lockD: "" });
    if (s.lockOne && l) s.lockD = s.lockL; s.lockOne = false; s[at === "dark" ? "lockD" : "lockL"] = v;
  }
  const sun = (d) => L.gl(d ? "moon" : "sun"), sum = () => [...new Set(slots().map((x) => x.name))].join(" and ");
  const bar = () => { const { wallFrom: a, wallTo: b } = S(), l = slots(), p = (d, x, y) => `<i class="wsg" style="left:${x / DAY * 100}%;width:${(y - x) / DAY * 100}%;background-image:url(${thumb(l[d].name, l[d].dark ? 1 : 0)})">${y - x > 100 ? sun(d) : ""}</i>`; return a < b ? p(1, 0, a) + p(0, a, b) + p(1, b, DAY) : p(0, 0, b) + p(1, b, a) + p(0, a, DAY); };
  const live = (cs, f) => { const t0 = performance.now(); f(0); let n = 0; const g = (q) => { if (!cs.isConnected) return; if (++n % 2 && !document.hidden) f((q - t0) / 1000 * S().wallSpeed / 100); requestAnimationFrame(g); }; requestAnimationFrame(g); };
  const picked = (b, f) => L.$$("[data-f]", b).forEach((i) => i.onchange = () => i.files[0] && load(i.files[0], (n) => { rev++; f(n, i); }));

  /** A lock screen has the date and the time on it. */
  let day = null; function lockOver(box, w) { const m = L.h(`<div class="pvm plk" aria-hidden="true"><p>${new Date().toLocaleDateString("en-US", { weekday: "long", month: "long", day: "numeric" })}</p><h2>${L.clock()}</h2></div>`); m.style.cssText = `width:${L.G.W}px;height:${L.G.H}px;left:0;top:0;position:absolute;transform-origin:0 0;transform:scale(${w / L.G.W});pointer-events:none;--W:${L.G.W}px;--H:${L.G.H}px`; box.append(m); return m; }
  function page(b) {
    const l = slots(), k = lockSlots(), ar = L.G.W / L.G.H, two = l.length > 1 || k && k.length > 1, d = two ? day == null ? +dark() : day : 0, one = [l[Math.min(d, l.length - 1)], k && k[Math.min(d, k.length - 1)]], used = [...l, ...(k || [])], fh = Math.min(L.R.H * .36, 300, (Math.min(b.clientWidth || 340, 680) - 60) / 2 / ar), fw = fh * ar, night = +dark(), list = [...Object.keys(media), ...Object.keys(Art.WALLS).filter((n) => !away9.has(n)).sort((a, c) => Art.MOVING.includes(c) - Art.MOVING.includes(a))];
    b.innerHTML = `${two ? `<div class="seg wsd">${["Light", "Dark"].map((n, i) => `<button data-day="${i}" class="${i === d ? "on" : ""}" aria-pressed="${i === d}">${sun(i)}${n}</button>`).join("")}</div>` : ""}<div class="wnow">${one.map((x, i) => `<button data-now="${i}" aria-label="${i ? "Lock screen" : "Home screen"}, ${x ? L.esc(x.name) : "the phone's own"}"><div class="whm ${x ? "" : "non"}" style="width:${fw}px;height:${fh}px"><canvas width="${fw * 2 | 0}" height="${fh * 2 | 0}"></canvas></div><b>${i ? "Lock screen" : "Home screen"}</b></button>`).join("")}</div>
      <div class="wgr"><label class="wad1" aria-label="Add a photo, video or GIF">${L.gl("plus")}<span>Add</span><input type="file" accept="image/*,video/*" data-f></label>${list.map((n) => `<button data-w="${L.esc(n)}" aria-label="${L.esc(n)}" aria-pressed="${used.some((x) => x.name === n)}" class="${used.some((x) => x.name === n) ? "on" : ""}" style="background-image:url(${thumb(n, night)})">${isV(n) || Art.MOVING.includes(n) ? `<em>${media[n] && media[n].gif ? "GIF" : L.gl("play")}</em>` : ""}</button>`).join("")}</div>
      <button class="row nav wop" data-to="wallmore"><div class="rl"><span>Options</span></div>${L.gl("chevron-right")}</button>`;
    const cs = L.$$(".wnow canvas", b), show = (t) => cs.forEach((c, i) => one[i] && (!i || !t) && final(c.getContext("2d"), c.width, c.height, one[i], i ? 1 : t)); if (!k) L.$$(".whm", b)[1].insertAdjacentHTML("beforeend", `<small>Your phone's own</small>`); L.$$(".whm", b).forEach((e, i) => i ? lockOver(e, fw) : L.homeOver(e, fw)); if (isMoving(one[0])) live(cs[0], show); else show(0);
    picked(b, (n) => { Settings.redraw(); look(n); });
    b.onclick = (e) => { const q = e.target.closest("[data-now],[data-w],[data-to],[data-day]"); if (!q) return; const d = q.dataset; if (d.day) { day = +d.day; return Settings.redraw(); } if (d.to) return Settings.go(d.to); if (d.w) return look(d.w); const x = one[+d.now]; if (!x) return L.toast("Pick one below, tap Set, then Lock screen."); look(x.name, x); };
  }

  // ---------- options: when light turns dark ----------
  const timing = () => { const s = S(), own = s.wallWhen === "My times"; return s.wallOne ? "" : `<h4 class="gh">Switch to dark</h4><div class="grp"><div class="row col"><div class="seg">${Object.keys(WHEN).map((k) => `<button data-when="${k}" class="${k === s.wallWhen ? "on" : ""}" aria-pressed="${k === s.wallWhen}">${k}</button>`).join("")}</div>
        ${own ? `<div class="wtl"><div class="wbr">${bar()}</div>${["wallFrom", "wallTo"].map((k, i) => `<i class="whd" tabindex="0" role="slider" data-h="${k}" aria-label="${i ? "Dark" : "Light"} starts" aria-valuemin="0" aria-valuemax="1439" aria-valuenow="${s[k]}" aria-valuetext="${hm(s[k])}" style="left:${s[k] / DAY * 100}%"><b>${hm(s[k])}</b></i>`).join("")}</div>
        <div class="wft2"><span>Light from</span><input type="time" step="300" data-t="wallFrom" value="${iso(s.wallFrom)}" aria-label="Light from"><span>to</span><input type="time" step="300" data-t="wallTo" value="${iso(s.wallTo)}" aria-label="Light until"></div>` : `<small>${WHEN[s.wallWhen]}</small>`}</div></div>`; };
  function wireOptions(b) {
    if (lockSlots()) { b.insertAdjacentHTML("beforeend", `<div class="grp"><button class="row nav" data-off><div class="rl"><span>Stop changing the lock screen</span><small>It keeps the picture it has now.</small></div></button></div>`); L.$("[data-off]", b).onclick = () => { const was = hold(); Object.assign(S(), { lockOne: false, lockL: "", lockD: "" }); Settings.save(); Settings.redraw(); L.toast("The lock screen is left alone now", () => back(was)); }; }
    if (away9.size) b.insertAdjacentHTML("beforeend", `<div class="grp"><button class="row nav" data-all><div class="rl"><span>Bring back removed wallpapers</span></div></button></div>`);
    b.addEventListener("click", (e) => { const w = e.target.closest("[data-when]"); if (w) { put({ wallWhen: w.dataset.when }); L.applyNow("theme"); Settings.redraw(); } if (e.target.closest("[data-all]")) { away9.clear(); Settings.redraw(); L.toast("They are back in the list"); } });
    // Each part of the day keeps at least half an hour.
    const move = (k, at) => { const o = S()[k === "wallFrom" ? "wallTo" : "wallFrom"], gap = (at - o + DAY) % DAY; if (gap < 30 || gap > DAY - 30) return false; put({ [k]: at }); L.$(".wbr", b).innerHTML = bar(); const h = L.$(`[data-h="${k}"]`, b); h.style.left = at / DAY * 100 + "%"; L.$("b", h).textContent = hm(at); h.setAttribute("aria-valuenow", at); h.setAttribute("aria-valuetext", hm(at)); L.$(`[data-t="${k}"]`, b).value = iso(at); return true; };
    L.$$("[data-t]", b).forEach((i) => { i.onkeydown = (e) => e.stopPropagation(); i.onchange = () => { const [h, m] = i.value.split(":").map(Number); if (isNaN(h) || !move(i.dataset.t, h * 60 + m)) { i.value = iso(S()[i.dataset.t]); L.toast("Light and dark need at least half an hour each"); } }; });
    L.$$(".whd", b).forEach((h) => { const k = h.dataset.h;
      h.onpointerdown = (e) => { e.preventDefault(); e.stopPropagation(); h.setPointerCapture(e.pointerId); h.classList.add("on"); h.onpointermove = (m) => { const r = L.$(".wtl", b).getBoundingClientRect(); move(k, clamp(Math.round((m.clientX - r.left) / r.width * DAY / 15) * 15, 0, DAY - 15)); }; h.onpointerup = h.onpointercancel = () => { h.onpointermove = null; h.classList.remove("on"); }; };
      h.onkeydown = (e) => { const q = { ArrowLeft: -15, ArrowRight: 15 }[e.key]; if (!q) return; e.preventDefault(); e.stopPropagation(); move(k, (S()[k] + q + DAY) % DAY); };
    });
  }

  // ---------- on the whole screen ----------
  /** cur is the one that is in use already: then it's only saved, not set again. Something new of your own is fitted by itself first. */
  function look(n, cur) {
    shut(); const m = media[n], s = S(), W = L.G.W, H = L.G.H, f = m && m.fit[side(W, H)], id = n + side(W, H), can = !m && !Art.STILL.includes(n) && !Art.MOVING.includes(n), x = { name: n, dark: cur ? cur.dark : !m && dark(), move: cur ? cur.move : !m && Art.MOVING.includes(n), night: false, lock: !!(cur && cur.lock) }, TK = ["wA", "wB", "wC", "wD"], tint = n === "Your colors" ? Object.fromEntries(TK.map((k) => [k, s[k]])) : null;
    const lk = { ...lookOf(x) }, lk0 = JSON.stringify(lk), looks0 = s.wallLooks, own0 = TK.map((k) => s[k]), sd = side(W, H), fit0 = m && JSON.stringify([f, m.from, m.to]), lock0 = m && m.lock, tinted = () => { Object.assign(s, tint); slots(); };
    const undo = () => { if (m) { const o = JSON.parse(fit0); m.fit[sd] = Object.assign(f, o[0]); m.from = o[1]; m.to = o[2]; m.lock = lock0; } s.wallLooks = looks0; TK.forEach((k, i) => s[k] = own0[i]); slots(); rev++; };
    const l0 = slots(), k0 = lockSlots() || l0, small = (x) => { const w = 156, h = Math.min(290, w * H / W) | 0, c = canvas(h * W / H, h); final(c.getContext("2d"), c.width, c.height, x, 1); return c; }, olds = [l0, k0].map((l) => [0, 1].map((i) => small(l[Math.min(i, l.length - 1)]))), shot = (d) => { const w = 78 * 2, h = Math.min(290, w * H / W) | 0, c = canvas(h * W / H, h); final(c.getContext("2d"), c.width, c.height, { ...x, dark: d, lock: false }, 1, lk); return c; }, split = (a0, c) => { const w = a0.width, h = a0.height, a = canvas(w, h), g = a.getContext("2d"); g.drawImage(a0, 0, 0); g.beginPath(); g.moveTo(w, 0); g.lineTo(w, h); g.lineTo(0, h); g.clip(); g.drawImage(c, 0, 0); return a; };
    // While it's being changed, the lock screen's own crop sits where the home screen's is.
    if (m && x.lock && m.lock) { Object.assign(f, JSON.parse(JSON.stringify(m.lock.fit[sd]))); m.from = m.lock.from; m.to = m.lock.to; }
    /** The home screen and the lock screen each keep how it was placed and its effects, so changing one leaves the other alone. */
    const keepLook = (at, where) => {
      for (const lock of [...(where !== "lock" ? [false] : []), ...(where !== "home" ? [true] : [])]) { const y = { ...x, lock }; if (m || at !== "pair") setLook(lookKey(y), { ...lk }); else if (lock || JSON.stringify(lk) !== lk0) for (const d of [false, true]) setLook(lookKey({ ...y, dark: d }), { ...lk }); }
      if (!m) return; const o = JSON.parse(fit0), mine = { fit: { ...JSON.parse(JSON.stringify(m.fit)) }, from: m.from, to: m.to }; if (where !== "home") m.lock = mine; if (where === "lock") { m.fit = { ...m.fit, [sd]: o[0] }; m.from = o[1]; m.to = o[2]; }
    };
    const e = Editor.open({ x, m, W, H, f, look: lk, tint, tinted, live, moves: can, save: !!cur, fresh: m && !placed.has(id), lock: x.lock, lockOver, still: m ? isV(n) : () => x.move, final: (c, w, h, t) => final(c, w, h, { ...x, lock: false }, t, lk), frame: (t) => m.at(m.kind === "video" ? vt(m, t) : 0), cancel: shut,
      where: () => shot(x.dark), choices: (w) => { const p = olds[+(w === "lock")]; return [...(m ? [] : [{ k: "pair", label: "Light and dark", pic: split(shot(false), shot(true)) }]), { k: "always", label: "Always", pic: shot(x.dark) }, { k: "light", label: "Only light", pic: split(shot(x.dark), p[1]) }, { k: "dark", label: "Only dark", pic: split(p[0], shot(x.dark)) }]; },
      remove: cur ? null : () => { shut(); if (m) return del(m); away9.add(n); Settings.redraw(); L.toast("Wallpaper removed", () => { away9.delete(n); Settings.redraw(); }); },
      done(at, where) {
        if (at === "save") where = x.lock ? "lock" : "home";
        const el = open.el, was = hold(); placed.add(id); keepLook(at, where); open = null; pageOf = ""; rev++;
        if (at === "save") { S()[cur.k] = n + (x.dark ? "|D" : "|L") + (x.move ? "|M" : ""); if (x.move) S().wallMove = true; Settings.save(); L.applyNow("theme"); } else choose(x, at, where);
        const a = Motion.play(el, [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "scale(1.04)" }], "nav", { fill: "forwards" }); a.onfinish = () => el.remove(); Settings.redraw(); L.toast(at === "save" ? "Saved" : "Wallpaper set", () => { undo(); back(was); });
      } });
    open = { el: e.el, undo() { undo(); L.applyNow("wallpaper"); } }; pageOf = isV(n) ? n : ""; Motion.play(e.el, [{ opacity: 0, transform: "scale(.94)" }, { opacity: 1, transform: "none" }], "nav");
  }
  function shut() { if (!open) return false; const o = open; open = null; pageOf = ""; o.el.remove(); o.undo(); return true; }
  function del(m) { const s = S(), was = hold(); delete media[m.name]; [...KEY, "lockL", "lockD"].forEach((k) => { if (s[k].split("|")[0] === m.name) s[k] = ""; }); rev++; Settings.save(); L.applyNow("wallpaper"); Settings.redraw(); L.toast("Wallpaper removed", () => { media[m.name] = m; rev++; back(was); }); }

  const next = () => { const l = Object.keys(Art.WALLS).filter((n) => n !== "Your colors"), a = active(); choose({ name: l[(l.indexOf(a.l[a.i].name) + 1) % l.length] }, "pair"); };
  const card = () => `<div class="wcd">${slots().map((x, i, l) => `<i style="background-image:url(${thumb(x.name, x.dark ? 1 : 0)})">${l.length > 1 ? sun(i) : ""}</i>`).join("")}</div>`;
  // Decoy mode only knows your own photos and videos that are on the screen already.
  let away = {};
  function hideOwn(on) { if (!on) { Object.assign(media, away); away = {}; return; } const used = slots().map((x) => x.name); Object.values(media).forEach((m) => { if (!m.sample && !used.includes(m.name)) { away[m.name] = m; delete media[m.name]; } }); }
  window.Walls = { lockSlots, final, peek, hideOwn, WHEN, FADE, names, slots, active, dark, update, page, timing, wireOptions, look, shut, next, sum, card, media, low: false, home() { poke(); } };
})();
