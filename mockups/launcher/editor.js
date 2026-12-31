// FluidLauncher mockup: one wallpaper on the whole screen, and placing a photo, video or GIF on it.
(function () {
  "use strict";
  const clamp = (v, a, b) => Math.min(b, Math.max(a, v)), canvas = (w, h) => { const c = document.createElement("canvas"); c.width = Math.max(1, w | 0); c.height = Math.max(1, h | 0); return c; };
  /** z is the size: 1 shows all of it and 0 always fills the screen. x and y are how far it is from the middle, in screens. crop is what is kept, after turning. */
  const FIT = () => ({ z: 0, x: 0, y: 0, turn: 0, flip: false, tilt: 0, crop: [0, 0, 1, 1], back: "Blur", soft: 60, color: "#101820", g: ["#2b3a67", "#e8a87c"], dir: 180, said: "" });
  const PATH = { crop: "M6 2v14a2 2 0 0 0 2 2h14M2 6h14a2 2 0 0 1 2 2v14", cut: "M6 3a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM6 15a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM20 4 8.2 15.8M14.5 14.5 20 20M8.2 8.2 12 12", turn: "M21 12a9 9 0 1 1-3-6.7L21 8M21 3v5h-5", flip: "M12 3v18M8 7l-5 10h5zM16 7l5 10h-5z", fit: "M8 3H5a2 2 0 0 0-2 2v3M16 3h3a2 2 0 0 1 2 2v3M8 21H5a2 2 0 0 1-2-2v-3M16 21h3a2 2 0 0 0 2-2v-3M9 9h6v6H9z", back: "M12 3s6 6.4 6 11a6 6 0 0 1-12 0c0-4.600 6-11 6-11z", full: "M15 3h6v6M9 21H3v-6M21 3l-7 7M3 21l7-7", dir: "M12 4v16M6 14l6 6 6-6" };
  const ic = (n) => `<svg viewBox="0 0 24 24" class="gl" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="${PATH[n]}"/></svg>`;

  // ---------- where it goes ----------
  function box(m, W, H, f) {
    const q = f.turn % 180 !== 0, ow = q ? m.h : m.w, oh = q ? m.w : m.h, [cx, cy, cw, ch] = f.crop, iw = ow * cw, ih = oh * ch, one = Math.min(W / iw, H / ih), cov = Math.max(W / iw, H / ih) / one, z = f.z || cov, w = iw * one * z, h = ih * one * z, lx = Math.abs(w - W) / 2, ly = Math.abs(h - H) / 2;
    return { x: clamp(f.x * W, -lx, lx), y: clamp(f.y * H, -ly, ly), w, h, z, cov, full: z >= cov - .002, ow, oh, cx, cy, cw, ch };
  }
  /** With an angle the picture turns around the middle of the crop, and grows just enough that no empty corner gets in. */
  function grow(f, FW, FH) { const a = Math.abs(f.tilt) * Math.PI / 180, [x, y, w, h] = f.crop, co = Math.cos(a), si = Math.sin(a), hw = w * FW / 2, hh = h * FH / 2, dx = Math.min(x + w / 2, 1 - x - w / 2) * FW, dy = Math.min(y + h / 2, 1 - y - h / 2) * FH; return Math.max(1, (hw * co + hh * si) / dx, (hw * si + hh * co) / dy); }
  /** All of the picture, FW by FH, with the middle of the crop at 0, 0. */
  function whole(c, im, f, FW, FH) { const [cx, cy, cw, ch] = f.crop, q = f.turn % 180 !== 0, g = f.tilt ? grow(f, FW, FH) : 1; c.rotate(f.tilt * Math.PI / 180); c.scale(g, g); c.translate((.5 - cx - cw / 2) * FW, (.5 - cy - ch / 2) * FH); c.scale(f.flip ? -1 : 1, 1); c.rotate(f.turn * Math.PI / 180); c.drawImage(im, -(q ? FH : FW) / 2, -(q ? FW : FH) / 2, q ? FH : FW, q ? FW : FH); }
  /** The picture turned, flipped and cut, w by h with its middle at 0, 0. */
  function cut(c, im, f, w, h) {
    c.save(); c.beginPath(); c.rect(-w / 2, -h / 2, w, h); c.clip(); whole(c, im, f, w / f.crop[2], h / f.crop[3]); c.restore();
  }
  function ramp(c, W, H, f) { const a = f.dir * Math.PI / 180, l = (Math.abs(W * Math.sin(a)) + Math.abs(H * Math.cos(a))) / 2, x = Math.sin(a) * l, y = -Math.cos(a) * l, g = c.createLinearGradient(W / 2 - x, H / 2 - y, W / 2 + x, H / 2 + y); g.addColorStop(0, f.g[0]); g.addColorStop(1, f.g[1]); return g; }
  const tiny = canvas(1, 1);
  function draw(c, W, H, im, m, f) {
    const b = box(m, W, H, f); if (m.el && !m.el.videoWidth) return;
    if (!b.full) {
      if (f.back === "Color") { c.fillStyle = f.color; c.fillRect(0, 0, W, H); } else if (f.back === "Gradient") { c.fillStyle = ramp(c, W, H, f); c.fillRect(0, 0, W, H); }
      else { const n = 96, k = Math.round(n * H / W); if (tiny.width !== n || tiny.height !== k) { tiny.width = n; tiny.height = k; } const s = tiny.getContext("2d"), z = Math.max(n / (b.ow * b.cw), k / (b.oh * b.ch)) * 1.25; s.filter = `blur(${1 + f.soft * .11}px)`; s.save(); s.translate(n / 2, k / 2); cut(s, im, f, b.ow * b.cw * z, b.oh * b.ch * z); s.restore(); s.filter = "none"; c.imageSmoothingQuality = "high"; c.drawImage(tiny, n * .04, k * .04, n * .92, k * .92, 0, 0, W, H); }
    }
    c.save(); c.translate(W / 2 + b.x, H / 2 + b.y); cut(c, im, f, b.w, b.h); c.restore();
  }

  // ---------- auto fit ----------
  /** Cuts off black bars, then fills the screen around the part with the most detail. When that would lose too much, all of it shows. */
  function auto(m, W, H, f) {
    const N = 64, K = 64, c = canvas(N, K), g = c.getContext("2d", { willReadFrequently: true }), lum = new Float32Array(N * K), hi = new Float32Array(N * K), at = m.kind === "video" ? [m.from, (m.from + m.to) / 2] : [0], what = kind(m);
    try { for (const t of at) { g.drawImage(m.at(t), 0, 0, N, K); const d = g.getImageData(0, 0, N, K).data; for (let i = 0; i < N * K; i++) { const v = d[i * 4] * .3 + d[i * 4 + 1] * .59 + d[i * 4 + 2] * .11; lum[i] = v; hi[i] = Math.max(hi[i], v); } } } catch (e) { Object.assign(f, { z: 0, x: 0, y: 0 }); return; }
    const row = (y) => { for (let x = 0; x < N; x++) if (hi[y * N + x] > 18) return false; return true; }, col = (x) => { for (let y = 0; y < K; y++) if (hi[y * N + x] > 18) return false; return true; };
    let t = 0, b = 0, l = 0, r = 0; while (t < K * .4 && row(t)) t++; while (b < K * .4 && row(K - 1 - b)) b++; while (l < N * .4 && col(l)) l++; while (r < N * .4 && col(N - 1 - r)) r++; // Bars come in pairs of the same size. Dark ground or a night sky is only on one side.
    if (Math.abs(t - b) > 2 || !t || !b || t + b > K * .75) t = b = 0; if (Math.abs(l - r) > 2 || !l || !r || l + r > N * .75) l = r = 0; const bars = t + b + l + r > 1;
    // One more line than needed goes, because the edge of a bar is soft.
    const e = (n) => n ? n + 1 : 0; [t, b, l, r] = [t, b, l, r].map(e); Object.assign(f, { turn: 0, flip: false, tilt: 0, crop: [l / N, t / K, (N - l - r) / N, (K - t - b) / K], x: 0, y: 0, z: 0 });
    const q = box(m, W, H, f), wide = q.w > W + 1, n = wide ? N - l - r : K - t - b, keep = Math.min(1, wide ? W / q.w : H / q.h), sum = new Float32Array(n); let all = 0;
    for (let y = t + 1; y < K - b - 1; y++) for (let x = l + 1; x < N - r - 1; x++) { const i = y * N + x, v = Math.abs(lum[i + 1] - lum[i - 1]) + Math.abs(lum[i + N] - lum[i - N]); sum[wide ? x - l : y - t] += v; all += v; }
    const len = Math.max(1, Math.round(n * keep)); let best = -1, from = 0; for (let i = 0; i + len <= n; i++) { let s = 0; for (let j = 0; j < len; j++) s += sum[i + j]; s -= Math.abs(i - (n - len) / 2) / n * all * .25; if (s > best) { best = s; from = i; } }
    let inn = 0; for (let j = 0; j < len; j++) inn += sum[from + j]; const share = all ? inn / all : 1, cutOff = bars ? "Black edges are cut off. " : "";
    if (keep >= .7 || share >= .6) { const d = (.5 - (from + len / 2) / n) * (wide ? q.w / W : q.h / H); if (keep < .98) f[wide ? "x" : "y"] = d; f.said = cutOff + (keep < .98 ? "Fills the screen, around the part with the most in it." : "Fills the screen."); }
    else { Object.assign(f, { z: 1, back: "Blur", soft: 60 }); f.said = cutOff + `Shows all of it, because filling the screen would cut off ${Math.round((1 - keep) * 100)}% of ${what}.`; }
  }
  const kind = (m) => m.gif ? "the GIF" : m.kind === "video" ? "the video" : "the photo";
  /** Colors that are in the picture, the ones it has most of first. */
  function colors(m) {
    const c = canvas(24, 24), g = c.getContext("2d", { willReadFrequently: true }), n = {}, hex = (a) => "#" + a.map((v) => Math.round(v).toString(16).padStart(2, "0")).join(""); let d; try { g.drawImage(m.at(m.from || 0), 0, 0, 24, 24); d = g.getImageData(0, 0, 24, 24).data; } catch (e) { return { soft: "", list: ["#101820", "#ffffff"], pairs: [["#2b3a67", "#e8a87c"]] }; }
    const sf = canvas(60, 60), sg = sf.getContext("2d"); sg.filter = "blur(6px)"; sg.drawImage(c, -8, -8, 76, 76);
    for (let i = 0; i < d.length; i += 4) { const k = (d[i] >> 5) + "," + (d[i + 1] >> 5) + "," + (d[i + 2] >> 5), o = n[k] = n[k] || [0, 0, 0, 0]; o[0] += d[i]; o[1] += d[i + 1]; o[2] += d[i + 2]; o[3]++; }
    const l = []; for (const o of Object.values(n).sort((a, b) => b[3] - a[3])) { const v = [o[0] / o[3], o[1] / o[3], o[2] / o[3]]; if (l.length < 5 && l.every((q) => Math.hypot(q[0] - v[0], q[1] - v[1], q[2] - v[2]) > 48)) l.push(v); }
    const line = (y) => { const s = [0, 0, 0]; for (let x = 0; x < 24; x++) for (let k = 0; k < 3; k++) s[k] += d[(y * 24 + x) * 4 + k] / 24; return hex(s); }, h = l.map(hex), pairs = [[line(0), line(23)]]; for (let i = 0; i + 1 < h.length; i++) pairs.push([h[i], h[i + 1]]); return { soft: sf.toDataURL(), list: [...h.slice(0, 3), "#000000", "#ffffff"], pairs: [...pairs.slice(0, 2), ["#4b3f72", "#e59a86"]] };
  }

  // ---------- one wallpaper on the whole screen ----------
  const SHAPES = [["Free", 0], ["Screen", -2], ["Square", 1], ["4:3", 4 / 3], ["16:9", 16 / 9]], FX = [["blur", "Blur", 100], ["dim", "Darken", 80], ["sat", "Color", 200]];
  /** The wallpaper fills the screen behind the real icons. At rest there is one small bar. A tool takes the place of the bar until it's done.
   *  x is what shows (name, dark, move), m and f are for a photo, video or GIF, look is its blur, darkness and color, tint has the two colors of "Your colors". */
  function open(o) {
    const { x, m, W, H, look, tint } = o, f = o.f || {}, vid = m && m.kind === "video", pal = m && colors(m), sec = (t) => m.dur < 10 ? t.toFixed(1) + " s" : `${Math.floor(t / 60)}:${String(Math.floor(t % 60)).padStart(2, "0")}`;
    let tool = "", fx = "blur", shape = "Free", T = 0, was = "", over = null, area = null; const state = () => JSON.stringify([f, m && m.from, m && m.to, look, tint, x.dark, x.move]);
    const back = (s) => { const q = JSON.parse(s); Object.assign(f, q[0]); if (m) { m.from = q[1]; m.to = q[2]; } Object.assign(look, q[3]); if (tint) { Object.assign(tint, q[4]); o.tinted(); } x.dark = q[5]; x.move = q[6]; };
    if (m && o.fresh) auto(m, W, H, f);
    const el = L.h(`<div class="edt ${W > H * 1.05 && H < 600 ? "wide" : ""}" tabindex="-1" role="dialog" aria-label="${L.esc(x.name)}"><div class="efr"><canvas tabindex="0" role="img" aria-label="${m ? "Drag to move, pinch to zoom" : L.esc(x.name)}"></canvas><i class="egx"></i><i class="egy"></i></div><div class="ecr"><canvas tabindex="0" role="img" aria-label="Drag the corners to crop"></canvas></div>
      <header><button class="rnd" data-a="x" aria-label="Close">${L.gl("x")}</button><span>${m ? "Drag and pinch<br>to place it" : ""}</span>${o.remove ? `<button class="rnd" data-a="del" aria-label="Remove this wallpaper">${L.gl("trash-2")}</button>` : ""}<button class="go" data-a="ok">${o.save ? "Save" : "Set"}</button></header>
      <div class="ebt"></div></div>`);
    L.dev.append(el); const $ = (s) => L.$(s, el), fr = $(".efr"), cv = $(".efr canvas"), cr = $(".ecr"), cc = $(".ecr canvas"), bt = $(".ebt"), z2 = Math.min(2, devicePixelRatio || 1), k = () => (L.R.scale || 1) * sc; let sc = 1; cv.width = W * z2; cv.height = H * z2; const face = (lock) => { if (over) over.remove(); over = lock ? o.lockOver(el, W) : L.homeOver(el, W); fr.insertBefore(over, $(".egx")); }; face(o.lock);
    /** The screen gets as large as the room between the buttons, and fills everything after a tap. */
    function fit() {
      const full = el.classList.contains("bare"), wide = el.classList.contains("wide"), top = $("header").offsetTop + $("header").offsetHeight + 12, low = bt.offsetHeight + 36, w = wide ? W - 344 : W - 28, h = wide ? H - 28 : H - top - low; sc = full ? 1 : Math.min(w / W, h / H);
      const x0 = full ? 0 : ((wide ? w + 28 : W) - W * sc) / 2, y0 = full ? 0 : wide ? (H - H * sc) / 2 : top + (h - H * sc) / 2; fr.style.transform = `translate(${x0}px,${y0}px) scale(${sc})`; fr.style.borderRadius = full ? 0 : 30 / sc + "px"; cr.style.cssText = wide ? "right:330px;bottom:0;top:0" : `bottom:${low - 10}px`;
    }
    const dr = (t) => { if (t != null) T = t; if (tool === "crop") drCrop(); else o.final(cv.getContext("2d"), cv.width, cv.height, T); }, bx = () => box(m, W, H, f), settle = () => { const b = bx(); f.x = b.x / W; f.y = b.y / H; };
    function drCrop() {
      const w = cr.clientWidth, h = cr.clientHeight; if (!w) return; if (cc.width !== (w * z2 | 0) || cc.height !== (h * z2 | 0)) { cc.width = w * z2; cc.height = h * z2; } const g = cc.getContext("2d"), q = f.turn % 180 !== 0, ow = q ? m.h : m.w, oh = q ? m.w : m.h, s = Math.min((w - 44) / ow, (h - 30) / oh), pw = ow * s, ph = oh * s, x0 = (w - pw) / 2, y0 = (h - ph) / 2; area = { x0, y0, pw, ph, ow, oh };
      g.setTransform(z2, 0, 0, z2, 0, 0); g.clearRect(0, 0, w, h); const im = o.frame(T); const [a, b, c, d] = f.crop, x = x0 + a * pw, y = y0 + b * ph, cw = c * pw, ch = d * ph; g.save(); g.translate(x + cw / 2, y + ch / 2); whole(g, im, f, pw, ph); g.restore();
      g.fillStyle = "rgba(10,11,14,.66)"; g.beginPath(); g.rect(0, 0, w, h); g.rect(x, y, cw, ch); g.fill("evenodd");
      g.strokeStyle = "rgba(255,255,255,.4)"; g.lineWidth = 1; g.beginPath(); for (const i of [1, 2]) { g.moveTo(x + cw * i / 3, y); g.lineTo(x + cw * i / 3, y + ch); g.moveTo(x, y + ch * i / 3); g.lineTo(x + cw, y + ch * i / 3); } g.stroke(); g.strokeStyle = "#fff"; g.lineWidth = 1.5; g.strokeRect(x, y, cw, ch);
      g.lineWidth = 4; g.lineCap = "round"; const n = Math.min(22, cw / 3, ch / 3); g.beginPath(); for (const [u, v, i, j] of [[x, y, 1, 1], [x + cw, y, -1, 1], [x, y + ch, 1, -1], [x + cw, y + ch, -1, -1]]) { g.moveTo(u + n * i, v); g.lineTo(u, v); g.lineTo(u, v + n * j); } g.stroke();
    }

    // ---------- the bar, and the tool that takes its place ----------
    const chip = (a, v, label, on, i = "") => `<button data-${a}="${v}" class="${on ? "on" : ""}" aria-pressed="${!!on}">${i}${label}</button>`, tab = (attr, i, label, on) => `<button ${attr} ${on == null ? "" : `aria-pressed="${on}"`} class="${on ? "on" : ""}">${i}<span>${label}</span></button>`, slide = (id, min, max, v, say, label) => `<label class="erg"><input type="range" data-r="${id}" min="${min}" max="${max}" step="1" value="${v}" aria-label="${label}"><output>${say}</output></label>`;
    const say = (id) => id === "tilt" ? f.tilt + "°" : look[id] + "%";
    function bar() {
      if (m) return tab('data-t="fit"', ic("fit"), "Fit") + tab('data-t="crop"', ic("crop"), "Crop") + (vid ? tab('data-t="cut"', ic("cut"), "Trim") : "") + tab('data-t="look"', L.gl("sparkles"), "Effects");
      return tab('data-a="dark"', L.gl(x.dark ? "moon" : "sun"), x.dark ? "Dark" : "Light") + (o.moves ? tab('data-a="move"', L.gl(x.move ? "pause" : "play"), x.move ? "Stop" : "Move") : "") + (tint ? tab('data-t="tint"', L.gl("palette"), "Colors") : "") + tab('data-t="look"', L.gl("sparkles"), "Effects");
    }
    function body() {
      const dot = (attr, on, css, name) => `<button ${attr} class="${on ? "on" : ""}" aria-pressed="${!!on}" aria-label="${name}" style="background:${css}"></button>`;
      if (tool === "fit") { const b = bx(), own = f.back === "Color" && !pal.list.includes(f.color); return `<div class="ech">${chip("f", "auto", "Automatic", f.said)}${chip("f", "fill", "Fill", !f.said && b.full)}${chip("f", "all", "Whole", !f.said && !b.full && Math.abs(b.z - 1) < .01)}</div>` + (b.full ? "" : `<div class="esw">${dot(`data-b="Blur"`, f.back === "Blur", `url(${pal.soft}) center/cover`, "Blurred picture behind it")}${pal.pairs.slice(0, 2).map((g, i) => dot(`data-gr="${i}"`, f.back === "Gradient" && g.join() === f.g.join(), `linear-gradient(${g})`, `Gradient ${i + 1} behind it`)).join("")}${pal.list.filter((c) => c !== "#ffffff").slice(0, 3).map((c) => dot(`data-col="${c}"`, f.back === "Color" && c === f.color, c, `Color ${c} behind it`)).join("")}<label class="ecp ${own ? "on" : ""}"><input type="color" data-k="c" value="${f.color}" aria-label="Any color behind it"></label></div>`); }
      if (tool === "crop") return `<div class="ech">${SHAPES.map(([n]) => chip("c", n, n, n === shape)).join("")}</div><div class="erw"><button class="rnd" data-u="turn" aria-label="Turn">${ic("turn")}</button><button class="rnd" data-u="flip" aria-label="Flip">${ic("flip")}</button>${slide("tilt", -45, 45, f.tilt, say("tilt"), "Straighten")}</div>`;
      if (tool === "look") return `<div class="ech">${FX.map(([i, n]) => chip("x", i, n, i === fx)).join("")}</div>${slide(fx, 0, FX.find((q) => q[0] === fx)[2], look[fx], say(fx), FX.find((q) => q[0] === fx)[1])}`;
      if (tool === "tint") return `<div class="esw">${(x.dark ? ["wC", "wD"] : ["wA", "wB"]).map((c, i) => `<label class="ecp own" style="--c:${tint[c]}"><input type="color" data-k="${c}" value="${tint[c]}" aria-label="${i ? "Bottom" : "Top"} color"></label>`).join("")}</div>`;
      return `<div class="wtr"><div class="wst"></div><i></i><input type="range" min="0" max="${m.dur}" step=".05" value="${m.from}" data-e="from" aria-label="Start"><input type="range" min="0" max="${m.dur}" step=".05" value="${m.to}" data-e="to" aria-label="End"></div><p class="wln"></p>`;
    }
    const NAME = { fit: "Fit", crop: "Crop", cut: "Trim", look: "Effects", tint: "Colors" };
    function ui() {
      el.classList.toggle("tool", !!tool); el.classList.toggle("crops", tool === "crop"); el.classList.remove("ask");
      bt.innerHTML = tool ? `<div class="etr"><div class="etb">${body()}</div><div class="etf"><button data-a="no">Cancel</button><b>${NAME[tool]}</b><button data-a="yes">Done</button></div></div>` : `<nav class="ebr">${bar()}</nav>`;
      if (tool === "cut") { const s = $(".wst"); for (let i = 0; i < 7; i++) { const q = canvas(96, 72); q.getContext("2d").drawImage(m.el || m.at(m.dur * i / 7), 0, 0, 96, 72); s.append(q); } trim(); }
      fit();
    }
    const trim = () => { $(".wtr>i").style.cssText = `left:${m.from / m.dur * 100}%;right:${100 - m.to / m.dur * 100}%`; $(".wln").textContent = `${sec(m.from)} to ${sec(m.to)}`; }, upd = () => { ui(); dr(); }, rise = () => { const t = bt.firstElementChild; if (t) Motion.play(t, [{ opacity: 0, transform: "translateY(18px)" }, { opacity: 1, transform: "none" }], "nav"); };
    const go = (t) => { was = state(); tool = t; upd(); rise(); };
    /** First where it shows, then when. Every answer is a picture of what you get, and the last tap sets it. */
    let place = ""; const HEAD = { home: "When should the home screen show it?", lock: "When should the lock screen show it?", both: "When should both show it?" };
    function ask() {
      place = ""; face(false); el.classList.add("ask"); const w = 74, h = w * H / W, stands = typeof o.still === "function" ? o.still() : o.still;
      bt.innerHTML = `<div class="etr eas"><h3>Where should it show?</h3><div class="ean ewh">${[["home", "Home screen"], ["lock", "Lock screen"], ["both", "Both"]].map(([k, n]) => `<button data-wh="${k}"><i style="height:${h}px"></i><span>${n}</span></button>`).join("")}</div>${stands ? `<p class="ent">It stands still on the lock screen.</p>` : ""}</div>`;
      L.$$(".ean i", bt).forEach((i, n) => { const one = (lock, w, css) => { const b = L.h(`<div class="whm" style="width:${w}px;height:${w * H / W}px;${css}"></div>`); b.append(o.where()); (lock ? o.lockOver : L.homeOver)(b, w); i.append(b); }; if (n < 2) one(n === 1, w, "margin:auto"); else { one(true, w * .8, "position:absolute;left:0;top:0"); one(false, w * .8, "position:absolute;right:0;bottom:0;box-shadow:0 0 0 3px #1f2027"); } }); fit(); rise();
    }
    function when(k) { place = k; face(k === "lock"); const l = o.choices(k); bt.innerHTML = `<div class="etr eas"><h3><button class="rnd" data-a="ok" aria-label="Back">${L.gl("chevron-left")}</button>${HEAD[k]}</h3><div class="ean">${l.map((c) => `<button data-at="${c.k}"><i></i><span>${c.label}</span></button>`).join("")}</div></div>`; L.$$(".ean i", bt).forEach((i, n) => i.append(l[n].pic)); fit(); rise(); }

    bt.oninput = (e) => { const i = e.target, d = i.dataset;
      if (d.r) { const v = +i.value; if (d.r === "tilt") { f.tilt = Math.abs(v) < 2 ? 0 : v; f.said = ""; } else look[d.r] = v; i.nextElementSibling.textContent = say(d.r); dr(); }
      if (d.k) { if (d.k === "c") { f.color = i.value; f.back = "Color"; L.$$(".esw .on", bt).forEach((q) => q.classList.remove("on")); i.parentNode.classList.add("on"); } else { tint[d.k] = i.value; o.tinted(); } i.parentNode.style.setProperty("--c", i.value); dr(); }
      if (d.e) { const len = Math.min(m.gif ? .2 : 1, m.dur / 2); if (d.e === "from") m.from = i.value = Math.min(+i.value, m.to - len); else m.to = i.value = Math.max(+i.value, m.from + len); trim(); } };
    const ratio = () => { const r = SHAPES.find((q) => q[0] === shape)[1]; return r === -2 ? W / H : r; };
    function cropTo(n) { shape = n; const r = ratio(), q = f.turn % 180 !== 0, ow = q ? m.h : m.w, oh = q ? m.w : m.h; if (!r) return; let w = 1, h = ow / r / oh; if (h > 1) { h = 1; w = oh * r / ow; } const [a, b, c, d] = f.crop; f.crop = [clamp(a + c / 2 - w / 2, 0, 1 - w), clamp(b + d / 2 - h / 2, 0, 1 - h), w, h]; }
    function turn() { const [a, b, c, d] = f.crop; f.turn = (f.turn + (f.flip ? 270 : 90)) % 360; f.crop = [1 - b - d, a, d, c]; f.x = f.y = 0; shape = "Free"; }
    el.addEventListener("click", (e) => {
      const b = e.target.closest("button"); if (!b) { if (el.classList.contains("ask") && !bt.contains(e.target)) { face(o.lock); ui(); rise(); } return; } const d = b.dataset;
      if (d.at) return o.done(d.at, place); if (d.wh) return when(d.wh); if (d.t) return go(d.t);
      if (d.a === "x") return o.cancel(); if (d.a === "del") return o.remove(); if (d.a === "ok") { return o.save ? o.done("save") : ask(); } if (d.a === "no") back(was); if (d.a === "yes" || d.a === "no") { tool = ""; upd(); return rise(); }
      if (d.a === "dark") x.dark = !x.dark; if (d.a === "move") x.move = !x.move;
      if (d.f === "auto") auto(m, W, H, f); else if (d.f) { f.said = ""; f.z = d.f === "fill" ? 0 : 1; f.x = f.y = 0; }
      if (d.c) { cropTo(d.c); f.said = ""; settle(); } if (d.u) f.said = ""; if (d.u === "turn") turn(); if (d.u === "flip") { const [a, y, c, h] = f.crop; f.flip = !f.flip; f.crop = [1 - a - c, y, c, h]; f.x = -f.x; f.tilt = -f.tilt; }
      if (d.b) f.back = d.b; if (d.col) { f.back = "Color"; f.color = d.col; } if (d.gr) { f.back = "Gradient"; f.g = pal.pairs[+d.gr].slice(); } if (d.x) fx = d.x; upd();
    });

    // ---------- fingers ----------
    const P = new Map(); let d0 = 0, z0 = 1, raw = null, tapAt = 0, moved = false; const dist = () => { const [p, q] = [...P.values()]; return Math.hypot(p.x - q.x, p.y - q.y) || 1; }, guides = (a, b) => { fr.classList.toggle("gx", a); fr.classList.toggle("gy", b); };
    const snapZ = (z) => { const c = bx().cov; f.z = Math.abs(z / c - 1) < .03 ? 0 : Math.abs(z - 1) < .03 ? 1 : clamp(z, .3, Math.max(3, c * 3)); }, changed = () => { f.said = ""; };
    const pan = (dx, dy) => { raw.x += dx; raw.y += dy; f.x = raw.x / W; f.y = raw.y / H; const b = bx(), sx = Math.abs(raw.x) < 9 && Math.abs(b.w - W) > 2, sy = Math.abs(raw.y) < 9 && Math.abs(b.h - H) > 2; if (sx) f.x = 0; if (sy) f.y = 0; guides(sx, sy); };
    const idle = () => { if (!el.classList.contains("ask")) { ui(); } dr(); };
    fr.onpointerdown = (e) => { if (el.classList.contains("ask")) return; e.preventDefault(); fr.setPointerCapture(e.pointerId); P.set(e.pointerId, { x: e.clientX, y: e.clientY }); if (P.size === 1) { moved = false; if (m) { const b = bx(); raw = { x: b.x, y: b.y }; } } if (P.size === 2 && m) { d0 = dist(); z0 = bx().z; } };
    fr.onpointermove = (e) => {
      const p = P.get(e.pointerId); if (!p) return; const dx = (e.clientX - p.x) / k(), dy = (e.clientY - p.y) / k(); if (!moved && P.size === 1 && Math.hypot(dx, dy) < 4) return; if (!moved) { moved = true; if (m) { changed(); el.classList.add("drag"); } } p.x = e.clientX; p.y = e.clientY; if (!m) return;
      if (P.size === 2) { snapZ(z0 * dist() / d0); settle(); const b = bx(); raw = { x: b.x, y: b.y }; } else pan(dx, dy); dr();
    };
    // One tap hides everything but the wallpaper, two taps switch between filling the screen and the whole picture.
    fr.onpointerup = fr.onpointercancel = (e) => { if (!P.delete(e.pointerId) || P.size) return; guides(false, false); el.classList.remove("drag"); if (moved) { if (m) { settle(); idle(); } return; } const n = performance.now(); if (m && n - tapAt < 320) { tapAt = 0; changed(); f.z = bx().full ? 1 : 0; f.x = f.y = 0; return idle(); } tapAt = n; setTimeout(() => { if (tapAt === n && !tool) { el.classList.toggle("bare"); fit(); } }, m ? 330 : 0); };
    fr.onwheel = (e) => { e.preventDefault(); if (!m) return; changed(); snapZ(bx().z * (e.deltaY < 0 ? 1.06 : .94)); settle(); idle(); };
    cv.onkeydown = (e) => { if (!m) return; const q = { ArrowLeft: [-20, 0], ArrowRight: [20, 0], ArrowUp: [0, -20], ArrowDown: [0, 20] }[e.key], u = { "+": 1.1, "=": 1.1, "-": .9 }[e.key]; if (!q && !u) return; e.preventDefault(); changed(); if (u) snapZ(bx().z * u); else { const b = bx(); f.x = (b.x + q[0]) / W; f.y = (b.y + q[1]) / H; } settle(); idle(); };
    // Cropping: a corner, an edge, or all of it.
    let hold = null; const grab = (x, y) => { const [a, b, c, d] = f.crop, A = area, l = A.x0 + a * A.pw, t = A.y0 + b * A.ph, r = l + c * A.pw, u = t + d * A.ph, N = 28, nx = Math.abs(x - l) < Math.abs(x - r) ? -1 : 1, ny = Math.abs(y - t) < Math.abs(y - u) ? -1 : 1, hx = Math.abs(x - (nx < 0 ? l : r)) < N && y > t - N && y < u + N, hy = Math.abs(y - (ny < 0 ? t : u)) < N && x > l - N && x < r + N; return hx || hy ? [hx ? nx : 0, hy ? ny : 0] : x > l && x < r && y > t && y < u ? [0, 0] : null; };
    function pull(c0, [gx, gy], dx, dy) {
      const A = area, r = ratio(), lim = 40 / Math.max(A.pw, A.ph); let [a, b, c, d] = c0; if (!gx && !gy) return [clamp(a + dx, 0, 1 - c), clamp(b + dy, 0, 1 - d), c, d]; let l = a, t = b, R = a + c, B = b + d;
      if (gx < 0) l = clamp(l + dx, 0, R - lim); if (gx > 0) R = clamp(R + dx, l + lim, 1); if (gy < 0) t = clamp(t + dy, 0, B - lim); if (gy > 0) B = clamp(B + dy, t + lim, 1);
      // With a shape, the side that moved leads and the opposite one stays.
      if (r) { const q = r * A.oh / A.ow; let w = gx ? R - l : (B - t) * q; const mx = (gx < 0 ? R : gx > 0 ? 1 - l : 1), my = (gy < 0 ? B : gy > 0 ? 1 - t : 1); w = Math.min(w, mx, my * q); const h = w / q; if (gx < 0) l = R - w; else if (!gx) l = clamp(a + c / 2 - w / 2, 0, 1 - w); if (gy < 0) t = B - h; else if (!gy) t = clamp(b + d / 2 - h / 2, 0, 1 - h); return [l, t, w, h]; }
      return [l, t, R - l, B - t];
    }
    const at = (e) => { const r = cc.getBoundingClientRect(); return [(e.clientX - r.left) / k(), (e.clientY - r.top) / k()]; };
    cc.onpointerdown = (e) => { e.preventDefault(); if (!area) return; const [x, y] = at(e), g = grab(x, y); if (!g) return; cc.setPointerCapture(e.pointerId); hold = { x, y, g, c: f.crop.slice() }; }; cc.onpointermove = (e) => { if (!hold) return; const [x, y] = at(e); f.crop = pull(hold.c, hold.g, (x - hold.x) / area.pw, (y - hold.y) / area.ph); f.said = ""; dr(); }; cc.onpointerup = cc.onpointercancel = () => { if (hold) { hold = null; settle(); } };
    cc.onkeydown = (e) => { const q = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key]; if (!q || !area) return; e.preventDefault(); f.said = ""; f.crop = pull(f.crop, e.shiftKey ? [q[0] ? 1 : 0, q[1] ? 1 : 0] : [0, 0], q[0] * .03, q[1] * .03); settle(); dr(); };

    ["pointerdown", "pointermove", "pointerup", "wheel", "contextmenu"].forEach((n) => el.addEventListener(n, (e) => e.stopPropagation())); el.addEventListener("keydown", (e) => { e.stopPropagation(); if (e.key === "Escape") { if (tool) { back(was); tool = ""; upd(); } else if (place) ask(); else if (el.classList.contains("ask")) { face(o.lock); ui(); } else o.cancel(); } });
    upd(); if (vid || o.moves || x.move) o.live(cv, dr); el.focus({ preventScroll: true }); requestAnimationFrame(() => fr.classList.add("go")); return { el };
  }
  window.Editor = { FIT, box, draw, auto, colors, open, kind };
})();
