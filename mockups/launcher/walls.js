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
  const vt = (m, t) => { const len = Math.max(.2, m.to - m.from); t *= m.speed / 100; return m.from + (m.once ? Math.min(t, len - .04) : t % len); };
  const side = (w, h) => w > h * 1.05 ? "side" : "up";
  const place = (c, W, H, m, t) => Editor.draw(c, W, H, m.at(m.kind === "video" ? vt(m, t) : 0), m, m.fit[side(W, H)]);

  // ---------- what shows when ----------
  const timed = () => !S().wallOne && S().wallWhen !== "With theme";
  const now = () => { const d = new Date(); return d.getHours() * 60 + d.getMinutes() + d.getSeconds() / 60; };
  /** The light one and the dark one, or a single one that never changes. Stored as "name|L or D|M when it moves", or nothing for the matching set. */
  function slots() {
    const s = S(); Art.own = [s.wA, s.wB, s.wC, s.wD]; const own = s.wallWhen === "My times", t = own ? [s.wallFrom, s.wallTo] : timed() ? SUN : [null, null];
    return (s.wallOne ? ["wallL"] : ["wallL", "wallD"]).map((k, i) => { const [n, v, mv] = String(s[k] || "").split("|"), ok = Art.WALLS[n] || media[n]; return { k, name: ok ? n : Art.WALLS[s.wallpaper] || media[s.wallpaper] ? s.wallpaper : "Alpenglow", move: !!(ok && mv) || Art.MOVING.includes(ok ? n : s.wallpaper), dark: ok && v ? v === "D" : !!i, night: !!i, from: t[i], to: t[1 - i] }; });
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
  const dims = (x) => x.night && media[x.name] && S().wallDark && slots()[0].name === x.name;
  function draw(c, W, H, x, t) {
    const m = media[x.name]; if (m) place(c, W, H, m, t); else Art.WALLS[x.name](c, W, H, x.dark, x.move || Art.MOVING.includes(x.name) ? t || (Art.MOVING.includes(x.name) ? 4 : 0) : 0);
    if (dims(x)) { c.fillStyle = "rgba(5,8,28,.45)"; c.fillRect(0, 0, W, H); }
  }

  /** The final result: the wallpaper with the blur, darkness and color strength that are set. */
  const mix = canvas(1, 1); function final(c, w, h, x, t) {
    const s = S(); if (!s.wallBlur && !s.wallDim && s.wallSat === 100) return draw(c, w, h, x, t); if (mix.width !== w || mix.height !== h) { mix.width = w; mix.height = h; } draw(mix.getContext("2d"), w, h, x, t);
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
  const stamp = () => { const a = active(), s = S(); return [a.l[a.i].k, a.l[a.i].name, a.l[a.i].dark, a.mix < 1 ? Math.floor(a.mix * 24) : 1, W, H, s.wallSat, s.wA, s.wB, s.wC, s.wD, s.wallDark, s.wallMove, a.l[a.i].move, rev].join(); };
  /** Paints again if what shows has changed. Gives back how bright it is, or null when nothing changed. */
  function update(a, b, w, h) {
    cv = a; bl = b; const size = W !== w || H !== h; W = w; H = h; const k = stamp(); if (k === key) return null; const was = key.split(",").slice(0, 3).join(), is = k.split(",").slice(0, 3).join(); key = k;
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
  // The page shows two pictures. Tap one, choose another, see it on the whole screen, done.
  let bare = false, cutting = false, slot = 2,  pageOf = "", open = null; const thumbs = {}, SIDE = ["Light", "Dark"], KEY = ["wallL", "wallD"], KEYS = ["wallpaper", "wallOne", "wallL", "wallD", "wallWhen", "wallFrom", "wallTo"];
  const thumb = (n, how) => media[n] ? (media[n]._t = media[n]._t && media[n]._tv === rev ? media[n]._t : (media[n]._tv = rev, (() => { const c = canvas(110, 200), m = media[n], f = m.fit.up; m.fit.up = { ...FIT(), turn: f.turn, flip: f.flip, crop: f.crop }; place(c.getContext("2d"), 110, 200, m, 1); m.fit.up = f; return c.toDataURL("image/jpeg", .85); })())) : n === "Your colors" ? Art.thumb(n, how) : thumbs[n + how] = thumbs[n + how] || Art.thumb(n, how);
  const put = (o) => { Object.assign(S(), o); Settings.save(); L.applyNow("wallpaper"); };
  // Most pictures come in a still and a moving version.
  const live9 = () => Object.keys(Art.WALLS).filter((n) => !Art.STILL.includes(n)).sort((a, b) => Art.MOVING.includes(b) - Art.MOVING.includes(a)), still = () => Object.keys(Art.WALLS).filter((n) => !Art.MOVING.includes(n));
  const hold = () => { const s = S(); return JSON.stringify(KEYS.map((k) => s[k])); }, back = (was) => { JSON.parse(was).forEach((v, i) => S()[KEYS[i]] = v); Settings.save(); L.applyNow("theme"); Settings.redraw(); };
  function choose(n, at, how, mv) {
    const s = S(), q = mv ? "|M" : "", v = n + (how ? "|D" : "|L") + q, was = hold(); if (at === "pair") Object.assign(s, { wallpaper: n, wallL: q && `${n}|L|M`, wallD: q && `${n}|D|M` }); else if (at === "both") Object.assign(s, { wallL: v, wallD: v }); else s[KEY[at]] = v;
    // A moving one that stands still would look broken.
    if (mv || media[n] && media[n].kind === "video") s.wallMove = true; Settings.save(); L.applyNow("wallpaper"); return was;
  }
  const sun = (d) => L.gl(d ? "moon" : "sun"), sum = () => [...new Set(slots().map((x) => x.name))].join(" and ");
  const bar = () => { const { wallFrom: a, wallTo: b } = S(), l = slots(), p = (d, x, y) => `<i class="wsg" style="left:${x / DAY * 100}%;width:${(y - x) / DAY * 100}%;background-image:url(${thumb(l[d].name, l[d].dark ? 1 : 0)})">${y - x > 100 ? sun(d) : ""}</i>`; return a < b ? p(1, 0, a) + p(0, a, b) + p(1, b, DAY) : p(0, 0, b) + p(1, b, a) + p(0, a, DAY); };
  const live = (cs, f) => { const t0 = performance.now(); f(0); let n = 0; const g = (q) => { if (!cs.isConnected) return; if (++n % 2 && !document.hidden) f((q - t0) / 1000 * S().wallSpeed / 100); requestAnimationFrame(g); }; requestAnimationFrame(g); };

  // Sets of your own: one photo or video for light and one for dark.
  let mine = [], draft = null; const has = (n) => media[n] || Art.WALLS[n], ours = () => mine.filter((x) => has(x.l) && has(x.d)), isV = (n) => media[n] && media[n].kind === "video";
  const halves = (x) => { const c = canvas(110, 200), g = c.getContext("2d"); const p = (n, k) => { const m = media[n], f = m.fit.up; place(g, 110, 200, m, m.from + 1); if (k && x.l === x.d && S().wallDark) { g.fillStyle = "rgba(5,8,28,.45)"; g.fillRect(0, 0, 110, 200); } }; p(x.l, 0); g.save(); g.beginPath(); g.moveTo(70, 0); g.lineTo(110, 0); g.lineTo(110, 200); g.lineTo(40, 200); g.clip(); p(x.d, 1); g.restore(); return c.toDataURL("image/jpeg", .85); };
  const plus = (v, label) => `<label class="wown"><i class="pho">${L.gl("plus")}</i><span>${label}</span><input type="file" accept="image/*,video/*" data-f></label>`;
  const picked = (b, f) => L.$$("[data-f]", b).forEach((i) => i.onchange = () => i.files[0] && load(i.files[0], (n) => { rev++; f(n, i); }));
  function setPage(b) {
    if (!draft) return Settings.back(); const x = draft, ar = L.G.W / L.G.H, fw = Math.min(ar > 1 ? 230 : 160, (Math.min(b.clientWidth || 340, 680) - 76) / 2), fh = Math.min(fw / ar, 300), l = [x.l, x.d];
    b.innerHTML = `<div class="wtwo">${l.map((n, i) => `<label class="wown wsl"><canvas width="${fw * 2 | 0}" height="${fh * 2 | 0}" style="width:${fw}px;height:${fh}px"></canvas><b>${sun(i)}${SIDE[i]}</b><span>Change</span><input type="file" accept="image/*,video/*" data-f data-i="${i}" aria-label="Change the ${SIDE[i].toLowerCase()} one, now ${L.esc(n)}"></label>`).join("")}</div>
      <div class="wad">${l.map((n, i) => `<button data-adj="${i}" aria-label="Adjust ${L.esc(n)}">${L.gl("sliders-horizontal")}Adjust</button>`).join("")}</div>
      ${x.l === x.d ? `<p class="wnt">${S().wallDark ? "At night it's the same one, a little darker. Tap Change to use another." : "The same one day and night. Tap Change to use another."}</p>` : ""}
      <button class="wsv" data-save>${x.old ? "Save" : "Add this set"}</button>${x.old ? `<button class="wdel" data-gone>Delete this set</button>` : ""}`;
    const cs = L.$$(".wtwo canvas", b), show = (t) => cs.forEach((c, i) => { const g = c.getContext("2d"); place(g, c.width, c.height, media[l[i]], t); if (i && x.l === x.d && S().wallDark) { g.fillStyle = "rgba(5,8,28,.45)"; g.fillRect(0, 0, c.width, c.height); } }); l.some(isV) ? live(cs[0], show) : show(0);
    picked(b, (n, i) => look(n, +i.dataset.i, false, () => { if (+i.dataset.i) x.d = n; else { if (x.l === x.d) x.d = n; x.l = n; } Settings.redraw(); }));
    L.$$("[data-adj]", b).forEach((q) => q.onclick = () => look(l[+q.dataset.adj], 0, false, () => Settings.redraw(), "Save"));
    L.$("[data-save]", b).onclick = () => { const o = { l: x.l, d: x.d }; mine = x.old ? mine.map((q) => q === x.old ? o : q) : [o, ...mine]; draft = null; const was = useSet(o); Settings.back(); Settings.redraw(); L.toast("Your set is on for light and dark", () => back(was)); };
    const g = L.$("[data-gone]", b); if (g) g.onclick = () => { const l0 = mine; mine = mine.filter((q) => q !== x.old); draft = null; Settings.back(); Settings.redraw(); L.toast("Set deleted", () => { mine = l0; Settings.redraw(); }); };
  }
  function useSet(x) { const was = hold(); Object.assign(S(), { wallL: x.l + "|L", wallD: x.d + "|D" }); if (isV(x.l) || isV(x.d)) S().wallMove = true; Settings.save(); L.applyNow("wallpaper"); return was; }

  function page(b, d, rows, rowHtml, wire) {
    const s = S(), l = slots(), on = active().i, own = s.wallWhen === "My times", ar = L.G.W / L.G.H, fw = Math.min(ar > 1 ? 230 : 160, (Math.min(b.clientWidth || 340, 680) - 32 - 44) / 2), fh = Math.min(fw / ar, 300), one = s.wallOne, same = !one && l[0].name === l[1].name && !l[0].dark && l[1].dark && l[0].move === l[1].move;
    const tk0 = one ? "one" : slot, cur = one ? l : slot === 2 ? l : [l[slot]]; tabOf[tk0] = tabOf[tk0] == null ? cur.some((x) => x.move || isV(x.name)) : tabOf[tk0]; const setTab = tabOf[tk0];
    tab = setTab; const at = one ? 0 : slot, both = at === 2, mv = setTab ? 1 : "", tk = (n) => n + (mv ? "|M" : ""), sm = (n) => mv ? `<em>${media[n] && media[n].gif ? "GIF" : L.gl(media[n] ? "video" : "play")}</em>` : "", tile = (attr, on, img, sign, name) => `<button ${attr} aria-pressed="${!!on}" class="${on ? "on" : ""}" ${cutting ? `aria-label="Remove ${L.esc(name)}"` : ""}><i style="background-image:url(${img})">${sign}${cutting ? `<u></u>` : ""}</i><span>${L.esc(name)}</span></button>`;
    const kind = ours().filter((x) => (isV(x.l) || isV(x.d)) === !!mv), inSet = (n) => both && ours().some((q) => q.l === n || q.d === n), mineOn = kind.find((q) => l[0].name === q.l && l[l.length - 1].name === q.d), names = (mv ? live9() : still()).filter((n) => !(both && n === "Your colors") && !away9.has(tk(n)));
    const list = `<div class="wch"><h4 class="gh">Choose a wallpaper</h4><button data-cut>${cutting ? "Done" : "Edit"}</button></div><div class="grp"><div class="row col">${one ? "" : `<div class="seg wtb">${[["Both", 2], ["Light", 0], ["Dark", 1]].map(([t, i]) => `<button data-s="${i}" class="${i === at ? "on" : ""}" aria-pressed="${i === at}">${t}</button>`).join("")}</div>`}${tabs()}<div class="walls wls">${plus(null, "Photo, video or GIF")}${both ? kind.map((x) => tile(`data-mine="${mine.indexOf(x)}"`, x === mineOn, halves(x), sm(x.l), x.l)).join("") : ""}${Object.keys(media).filter((n) => isV(n) === !!mv && !inSet(n)).map((n) => tile(`data-w="${L.esc(n)}" data-how="${at === 1 ? 1 : 0}" data-mv=""`, (both ? l : [l[at]]).every((x) => x.name === n), thumb(n, 0), sm(n), n)).join("")}${names.map((n) => { const x = l[both ? 0 : at], on = both ? same && x.name === n && x.move === !!mv : x.name === n && x.move === !!mv; return both ? tile(`data-p="${n}" data-mv="${mv}"`, on, thumb(n, "both"), sm(n), n) : tile(`data-w="${n}" data-how="${at}" data-mv="${mv}"`, on, thumb(n, on ? +x.dark : at), sm(n), n); }).join("")}</div>${both && mineOn && !cutting ? `<button class="wed" data-edit="${mine.indexOf(mineOn)}">Edit your set</button>` : ""}${cutting && away9.size ? `<button class="wed" data-all>Bring back removed ones</button>` : ""}</div></div>`;
    b.innerHTML = `<div class="seg wone"><button data-one="1" class="${one ? "on" : ""}" aria-pressed="${one}">Always the same</button><button data-one="0" class="${one ? "" : "on"}" aria-pressed="${!one}">Light and dark</button></div>
      <div class="wtwo">${l.map((x, i) => `<button ${one ? "disabled" : `data-s="${slot === i ? 2 : i}" aria-pressed="${slot === i}" class="${slot === i ? "on" : ""}"`} aria-label="${one ? "Now" : `${SIDE[i]} wallpaper, now`} ${L.esc(x.name)}"><div class="whm" style="width:${fw}px;height:${fh}px"><canvas width="${fw * 2 | 0}" height="${fh * 2 | 0}"></canvas></div>${one ? "" : `<b>${sun(i)}${SIDE[i]}</b>`}</button>`).join("")}</div>
      ${l.some((x) => media[x.name]) ? `<div class="wad">${l.map((x, i) => media[x.name] ? `<button data-adj="${i}" aria-label="Adjust ${L.esc(x.name)}">${L.gl("sliders-horizontal")}Adjust</button>` : "<span></span>").join("")}</div>` : ""}
      ${list}${one ? "" : `<h4 class="gh">Switch to dark</h4><div class="grp"><div class="row col"><div class="seg">${Object.keys(WHEN).map((k) => `<button data-when="${k}" class="${k === s.wallWhen ? "on" : ""}" aria-pressed="${k === s.wallWhen}">${k}</button>`).join("")}</div>
        ${own ? `<div class="wtl"><div class="wbr">${bar()}</div>${["wallFrom", "wallTo"].map((k, i) => `<i class="whd" tabindex="0" role="slider" data-h="${k}" aria-label="${i ? "Dark" : "Light"} starts" aria-valuemin="0" aria-valuemax="1439" aria-valuenow="${s[k]}" aria-valuetext="${hm(s[k])}" style="left:${s[k] / DAY * 100}%"><b>${hm(s[k])}</b></i>`).join("")}</div>
        <div class="wft2"><span>Light from</span><input type="time" step="300" data-t="wallFrom" value="${iso(s.wallFrom)}" aria-label="Light from"><span>to</span><input type="time" step="300" data-t="wallTo" value="${iso(s.wallTo)}" aria-label="Light until"></div>` : `<small>${WHEN[s.wallWhen]}</small>`}</div></div>`}
      <div class="grp"><button class="row nav" data-to="wallmore"><i class="tile">${L.gl("sliders-horizontal")}</i><div class="rl"><span>Look and movement</span><small>Blur, colors, speed and lock screen. You see each change on your home screen.</small></div>${L.gl("chevron-right")}</button></div>`;
    picked(b, (n) => { tabOf[tk0] = !!isV(n); return !both ? (Settings.redraw(), look(n, at)) : look(n, 0, false, () => { draft = { l: n, d: n }; Settings.go("wallset"); }); });
    wire(b, rows); const base = b.onclick, cs = L.$$(".wtwo canvas", b), show = (t) => cs.forEach((c, i) => final(c.getContext("2d"), c.width, c.height, slots()[i], t)); L.$$(".whm", b).forEach((e) => L.homeOver(e, fw)); if (l.some(isMoving)) live(cs[0], show); else show(0);
    b.onclick = (e) => {
      const g = (q) => { const r = e.target.closest(`[data-${q}]`); return r && b.contains(r) ? r.dataset[q] : null; }; let v; if ((v = g("mvt")) != null) { tabOf[tk0] = v === "1"; return Settings.redraw(); }
      if (g("cut") != null) { cutting = !cutting; return Settings.redraw(); } if (g("all") != null) { away9.clear(); return Settings.redraw(); } if ((v = g("s")) != null) { slot = +v; tabOf[slot] = null; return Settings.redraw(); }
      if (cutting) { if ((v = g("mine")) != null) { const x = mine[+v], l0 = mine; mine = mine.filter((q) => q !== x); Settings.redraw(); return L.toast("Set removed", () => { mine = l0; Settings.redraw(); }); } const n = g("w") || g("p"); if (n) { if (media[n]) return del(media[n]); away9.add(tk(n)); Settings.redraw(); return L.toast(`${n} removed from the list`, () => { away9.delete(tk(n)); Settings.redraw(); }); } }
      if ((v = g("adj")) != null) return look(l[+v].name, 0, false, () => { Settings.redraw(); L.applyNow("wallpaper"); L.toast("Saved"); }, "Save"); const w = e.target.closest("[data-w]"); if (w) return look(w.dataset.w, +w.dataset.how, !!w.dataset.mv);
      if ((v = g("mine")) != null) { const was = useSet(mine[+v]); Settings.redraw(); return L.toast("Your set is on for light and dark", () => back(was)); } if ((v = g("edit")) != null) { const x = mine[+v]; draft = { l: x.l, d: x.d, old: x }; return Settings.go("wallset"); }
      if ((v = g("one")) != null) { put({ wallOne: v === "1" }); L.applyNow("theme"); return Settings.redraw(); }
      if ((v = g("when")) != null) { put({ wallWhen: v }); L.applyNow("theme"); return Settings.redraw(); }
      if ((v = g("p")) != null) { const was = choose(v, "pair", 0, !!g("mv")); Settings.redraw(); return L.toast(`${v} is set for light and dark`, () => back(was)); } base(e);
    };
    // Each part of the day keeps at least half an hour.
    const move = (k, at) => { const o = S()[k === "wallFrom" ? "wallTo" : "wallFrom"], gap = (at - o + DAY) % DAY; if (gap < 30 || gap > DAY - 30) return false; put({ [k]: at }); L.$(".wbr", b).innerHTML = bar(); const h = L.$(`[data-h="${k}"]`, b); h.style.left = at / DAY * 100 + "%"; L.$("b", h).textContent = hm(at); h.setAttribute("aria-valuenow", at); h.setAttribute("aria-valuetext", hm(at)); L.$(`[data-t="${k}"]`, b).value = iso(at); return true; };
    L.$$("[data-t]", b).forEach((i) => { i.onkeydown = (e) => e.stopPropagation(); i.onchange = () => { const [h, m] = i.value.split(":").map(Number); if (isNaN(h) || !move(i.dataset.t, h * 60 + m)) { i.value = iso(S()[i.dataset.t]); L.toast("Light and dark need at least half an hour each"); } }; });
    L.$$(".whd", b).forEach((h) => { const k = h.dataset.h;
      h.onpointerdown = (e) => { e.preventDefault(); e.stopPropagation(); h.setPointerCapture(e.pointerId); h.classList.add("on"); h.onpointermove = (m) => { const r = L.$(".wtl", b).getBoundingClientRect(); move(k, clamp(Math.round((m.clientX - r.left) / r.width * DAY / 15) * 15, 0, DAY - 15)); }; h.onpointerup = h.onpointercancel = () => { h.onpointermove = null; h.classList.remove("on"); }; };
      h.onkeydown = (e) => { const q = { ArrowLeft: -15, ArrowRight: 15 }[e.key]; if (!q) return; e.preventDefault(); e.stopPropagation(); move(k, (S()[k] + q + DAY) % DAY); };
    });
  }

  // One list for light, dark or both: moving or still, your own first.
  let tab = null; const tabOf = {}; const tabs = () => `<div class="seg wtb">${["Moving", "Still"].map((t, i) => `<button data-mvt="${1 - i}" class="${!!tab === !i ? "on" : ""}" aria-pressed="${!!tab === !i}">${t}</button>`).join("")}</div>`;
  // Built-in ones that were taken out of the list.
  const away9 = new Set();

  // ---------- seeing it on the whole screen, and placing it ----------
  const placed = new Set();
  function look(n, how, mv, then, ok) {
    shut(); if (media[n]) return adjust(media[n], then, ok); const low = (SIDE[slot] || "Both").toLowerCase(), tint = n === "Your colors" ? how ? ["wC", "wD"] : ["wA", "wB"] : null, cols = tint && tint.map((k) => S()[k]);
    const el = L.h(`<div class="wpv" role="dialog" aria-label="${L.esc(n)}"><canvas></canvas>
      <header><button data-x aria-label="Cancel">${L.gl("x")}</button><button data-eye></button></header>
      <footer>
        ${tint ? `<div class="wcl">${tint.map((k, i) => `<label>${i ? "Bottom" : "Top"}<input type="color" data-k="${k}" value="${S()[k]}"></label>`).join("")}</div>` : ""}
        ${!tint ? `<div class="seg wvr">${["Light", "Dark"].map((t, i) => `<button data-v="${i}" class="${i === +!!how ? "on" : ""}" aria-pressed="${i === +!!how}">${t} version</button>`).join("")}</div>` : ""}
        <div class="wok ${S().wallOne || then || slot === 2 ? "solo" : ""}">${S().wallOne || then || slot === 2 ? "" : `<button data-both>Use for both</button>`}<button class="go" data-ok>${S().wallOne || then ? "Use this" : `Use for ${low}`}</button></div></footer></div>`);
    L.dev.append(el); const c = L.$("canvas", el), W = L.G.W, H = L.G.H, z = Math.min(2, devicePixelRatio || 1); c.width = W * z; c.height = H * z; const g = c.getContext("2d"), x = { name: n, dark: !!how, move: !!mv }; let t = 0; const dr = () => final(g, c.width, c.height, x, t); const over = L.homeOver(el, W); L.$("canvas", el).after(over); const eye = () => { const e = L.$("[data-eye]", el); e.innerHTML = L.gl(bare ? "eye" : "eye-off"); e.setAttribute("aria-label", bare ? "Show the icons" : "Hide the icons"); over.style.display = bare ? "none" : ""; }; eye();
    open = { el, undo() { if (tint) tint.forEach((k, i) => S()[k] = cols[i]); rev++; L.applyNow("wallpaper"); } }; if (mv) live(c, (q) => { t = q; dr(); }); else dr();
    Motion.play(el, [{ opacity: 0, transform: "scale(.94)" }, { opacity: 1, transform: "none" }], "nav");
    L.$$("[data-k]", el).forEach((i) => i.oninput = () => { S()[i.dataset.k] = i.value; slots(); dr(); });
    // The page underneath must not feel any of this.
    ["pointerdown", "pointermove", "pointerup", "wheel", "contextmenu"].forEach((k) => el.addEventListener(k, (e) => e.stopPropagation())); el.addEventListener("keydown", (e) => { e.stopPropagation(); if (e.key === "Escape") shut(); });
    el.onclick = (e) => { const q = e.target.closest("button"); if (!q) return; const s = q.dataset; if ("eye" in s) { bare = !bare; return eye(); } if ("v" in s) { how = +s.v; x.dark = !!how; L.$$("[data-v]", el).forEach((o) => { const on = o === q; o.classList.toggle("on", on); o.setAttribute("aria-pressed", on); }); return dr(); } if ("x" in s) return shut();
      const both = !S().wallOne && ("both" in s || slot === 2); open = null; pageOf = ""; rev++; if (then) { el.remove(); return then(); } const was = choose(n, both ? "both" : S().wallOne ? 0 : slot, how, mv), a = Motion.play(el, [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "scale(1.04)" }], "nav", { fill: "forwards" }); a.onfinish = () => el.remove(); Settings.redraw(); L.toast(S().wallOne ? "Wallpaper set" : both ? "Set for light and dark" : `Set as ${low} wallpaper`, () => back(was)); };
    L.$("[data-ok]", el).focus({ preventScroll: true });
  }
  /** A photo, video or GIF opens in the editor. A new one is fitted by itself first. */
  function adjust(m, then, ok) {
    const W = L.G.W, H = L.G.H, f = m.fit[side(W, H)], id = m.name + side(W, H), low = (SIDE[slot] || "Both").toLowerCase(), one = S().wallOne || then || slot === 2, x = { name: m.name, dark: false, move: false }, was0 = JSON.stringify([f, m.from, m.to]);
    const e = Editor.open({ m, W, H, f, live, fresh: !placed.has(id), final: (c, w, h, t) => final(c, w, h, x, t), frame: (t) => m.at(m.kind === "video" ? vt(m, t) : 0), both: one ? null : "Use for both", ok: ok || (S().wallOne || then ? "Use this" : `Use for ${low}`), cancel: () => shut(), done(b) {
      const both = !S().wallOne && (b || slot === 2), el = e.el; placed.add(id); open = null; pageOf = ""; rev++; if (then) { el.remove(); return then(); } const s0 = choose(m.name, both ? "both" : S().wallOne ? 0 : slot, 0, false), a = Motion.play(el, [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "scale(1.04)" }], "nav", { fill: "forwards" }); a.onfinish = () => el.remove(); Settings.redraw(); L.toast(S().wallOne ? "Wallpaper set" : both ? "Set for light and dark" : `Set as ${low} wallpaper`, () => { const o = JSON.parse(was0); Object.assign(f, o[0]); m.from = o[1]; m.to = o[2]; rev++; back(s0); }); } });
    open = { el: e.el, undo() { const o = JSON.parse(was0); Object.assign(f, o[0]); m.from = o[1]; m.to = o[2]; rev++; L.applyNow("wallpaper"); } }; pageOf = m.kind === "video" ? m.name : ""; Motion.play(e.el, [{ opacity: 0, transform: "scale(.96)" }, { opacity: 1, transform: "none" }], "nav");
  }
  function shut() { if (!open) return false; const o = open; open = null; pageOf = ""; o.el.remove(); o.undo(); return true; }
  function del(m) { const s = S(), was = hold(); delete media[m.name]; KEY.forEach((k) => { if (s[k].split("|")[0] === m.name) s[k] = ""; }); rev++; Settings.save(); L.applyNow("wallpaper"); Settings.redraw(); L.toast(`${m.name} deleted`, () => { media[m.name] = m; rev++; back(was); }); }

  const next = () => { const l = Object.keys(Art.WALLS).filter((n) => n !== "Your colors"), a = active(); choose(l[(l.indexOf(a.l[a.i].name) + 1) % l.length], "pair"); };
  const card = () => `<div class="wcd">${slots().map((x, i, l) => `<i style="background-image:url(${thumb(x.name, x.dark ? 1 : 0)})">${l.length > 1 ? sun(i) : ""}</i>`).join("")}</div>`;
  // Decoy mode only knows your own photos and videos that are on the screen already.
  let away = {};
  function hideOwn(on) { if (!on) { Object.assign(media, away); away = {}; return; } const used = slots().map((x) => x.name); Object.values(media).forEach((m) => { if (!m.sample && !used.includes(m.name)) { away[m.name] = m; delete media[m.name]; } }); }
  window.Walls = { peek, setPage, draft(l, d) { draft = { l, d }; Settings.go ? Settings.go("wallset") : 0; }, addSet(l, d) { mine = [{ l, d }, ...mine]; return mine[0]; }, useSet, hideOwn, WHEN, FADE, names, slots, active, dark, update, page, look, shut, next, sum, card, media, low: false, side(i) { slot = i; }, home() { poke(); } };
})();
