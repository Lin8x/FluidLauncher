// FluidLauncher mockup: placing a photo, video or GIF on the screen. The result stays in view on top, and one tool at a time is open below it.
(function () {
  "use strict";
  const clamp = (v, a, b) => Math.min(b, Math.max(a, v)), canvas = (w, h) => { const c = document.createElement("canvas"); c.width = Math.max(1, w | 0); c.height = Math.max(1, h | 0); return c; };
  /** z is the size: 1 shows all of it and 0 always fills the screen. x and y are how far it is from the middle, in screens. crop is what is kept, after turning. */
  const FIT = () => ({ z: 0, x: 0, y: 0, turn: 0, flip: false, tilt: 0, crop: [0, 0, 1, 1], back: "Blur", soft: 60, color: "#101820", g: ["#2b3a67", "#e8a87c"], dir: 180, said: "" });
  const PATH = { crop: "M6 2v14a2 2 0 0 0 2 2h14M2 6h14a2 2 0 0 1 2 2v14", cut: "M6 3a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM6 15a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM20 4 8.2 15.8M14.5 14.5 20 20M8.2 8.2 12 12", turn: "M21 12a9 9 0 1 1-3-6.7L21 8M21 3v5h-5", flip: "M12 3v18M8 7l-5 10h5zM16 7l5 10h-5z", fit: "M8 3H5a2 2 0 0 0-2 2v3M16 3h3a2 2 0 0 1 2 2v3M8 21H5a2 2 0 0 1-2-2v-3M16 21h3a2 2 0 0 0 2-2v-3M9 9h6v6H9z", back: "M12 3s6 6.4 6 11a6 6 0 0 1-12 0c0-4.600 6-11 6-11z", full: "M15 3h6v6M9 21H3v-6M21 3l-7 7M3 21l7-7", dir: "M12 4v16M6 14l6 6 6-6" };
  const ic = (n) => `<svg viewBox="0 0 24 24" class="gl" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="${PATH[n]}"/></svg>`;

  // ---------- where it goes ----------
  function box(m, W, H, f) {
    const q = f.turn % 180 !== 0, ow = q ? m.h : m.w, oh = q ? m.w : m.h, [cx, cy, cw, ch] = f.crop, iw = ow * cw, ih = oh * ch, a = f.tilt * Math.PI / 180, co = Math.cos(a), si = Math.abs(Math.sin(a)), one = Math.min(W / iw, H / ih), nw = W * co + H * si, nh = W * si + H * co;
    const cov = Math.max(nw / iw, nh / ih) / one, z = f.z || cov, w = iw * one * z, h = ih * one * z, full = z >= cov - .002; let x = f.x * W, y = f.y * H;
    if (full) { const c = Math.cos(-a), s = Math.sin(-a), lx = Math.max(0, (w - nw) / 2), ly = Math.max(0, (h - nh) / 2), u = clamp(x * c - y * s, -lx, lx), v = clamp(x * s + y * c, -ly, ly); x = u * c + v * s; y = -u * s + v * c; }
    else { const lx = Math.abs(w * co + h * si - W) / 2, ly = Math.abs(w * si + h * co - H) / 2; x = clamp(x, -lx, lx); y = clamp(y, -ly, ly); }
    return { x, y, w, h, z, cov, full, a, ow, oh, cx, cy, cw, ch };
  }
  /** The picture turned, flipped and cut, w by h with its middle at 0, 0. */
  function cut(c, im, f, w, h) {
    const [cx, cy, cw, ch] = f.crop, FW = w / cw, FH = h / ch, q = f.turn % 180 !== 0; c.save(); c.beginPath(); c.rect(-w / 2, -h / 2, w, h); c.clip(); c.translate((.5 - cx - cw / 2) * FW, (.5 - cy - ch / 2) * FH); c.scale(f.flip ? -1 : 1, 1); c.rotate(f.turn * Math.PI / 180); c.drawImage(im, -(q ? FH : FW) / 2, -(q ? FW : FH) / 2, q ? FH : FW, q ? FW : FH); c.restore();
  }
  function ramp(c, W, H, f) { const a = f.dir * Math.PI / 180, l = (Math.abs(W * Math.sin(a)) + Math.abs(H * Math.cos(a))) / 2, x = Math.sin(a) * l, y = -Math.cos(a) * l, g = c.createLinearGradient(W / 2 - x, H / 2 - y, W / 2 + x, H / 2 + y); g.addColorStop(0, f.g[0]); g.addColorStop(1, f.g[1]); return g; }
  const tiny = canvas(1, 1);
  function draw(c, W, H, im, m, f) {
    const b = box(m, W, H, f); if (m.el && !m.el.videoWidth) return;
    if (!b.full) {
      if (f.back === "Color") { c.fillStyle = f.color; c.fillRect(0, 0, W, H); } else if (f.back === "Gradient") { c.fillStyle = ramp(c, W, H, f); c.fillRect(0, 0, W, H); }
      else { const n = 96, k = Math.round(n * H / W); if (tiny.width !== n || tiny.height !== k) { tiny.width = n; tiny.height = k; } const s = tiny.getContext("2d"), z = Math.max(n / (b.ow * b.cw), k / (b.oh * b.ch)) * 1.25; s.filter = `blur(${1 + f.soft * .11}px)`; s.save(); s.translate(n / 2, k / 2); cut(s, im, f, b.ow * b.cw * z, b.oh * b.ch * z); s.restore(); s.filter = "none"; c.imageSmoothingQuality = "high"; c.drawImage(tiny, n * .04, k * .04, n * .92, k * .92, 0, 0, W, H); }
    }
    c.save(); c.translate(W / 2 + b.x, H / 2 + b.y); c.rotate(b.a); cut(c, im, f, b.w, b.h); c.restore();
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

  // ---------- the editor ----------
  const SHAPES = [["Free", 0], ["Original", -1], ["Screen", -2], ["Square", 1], ["4:3", 4 / 3], ["3:4", 3 / 4], ["16:9", 16 / 9], ["9:16", 9 / 16]];
  
  /** For every wallpaper. m and f are for a photo, video or GIF. Built-in ones have pick (light or dark version) or tint (two colors). look is the blur, darkness and color of this one. */
  function open(o) {
    const { m, W, H, look } = o, f = o.f || {}, vid = m && m.kind === "video", TOOLS = m ? [["fit", "Fit", "fit"], ["crop", "Crop", "crop"], ["look", "Look", "back"], ...(vid ? [["cut", "Length", "cut"]] : [])] : [o.tint ? ["tint", "Colors", "back"] : ["ver", o.pair ? "Light and dark" : "Version", "fit"], ["look", "Look", "back"]], pal = m && colors(m), sec = (t) => m.dur < 10 ? t.toFixed(1) + " s" : `${Math.floor(t / 60)}:${String(Math.floor(t % 60)).padStart(2, "0")}`;
    let tool = TOOLS[0][0], shape = "Free", bare = false, T = 0; const steps = [], state = () => JSON.stringify([f, m && m.from, m && m.to, look, o.pick, o.tint]), first = state(), keep = () => { const s = state(); if (steps[steps.length - 1] !== s) steps.push(s); };
    const back = (s) => { const q = JSON.parse(s); Object.assign(f, q[0]); if (m) { m.from = q[1]; m.to = q[2]; } Object.assign(look, q[3]); if (o.pick) Object.assign(o.pick, q[4]); if (o.tint) { Object.assign(o.tint, q[5]); o.tinted(); } };
    const el = L.h(`<div class="edt ${W > H ? "wide" : ""}" role="dialog" aria-label="Edit ${L.esc(o.name)}">
      <header><button data-a="x" aria-label="Cancel">${L.gl("x")}</button><span></span><button data-a="undo" aria-label="Undo">${L.gl("undo-2")}</button><button data-a="eye"></button><button data-a="full" aria-label="Full screen">${ic("full")}</button></header>
      <div class="est"><div class="efr"><canvas tabindex="0" role="img" aria-label="${m ? "Drag to move, pinch to zoom" : L.esc(o.name)}"></canvas><i class="egx"></i><i class="egy"></i></div><div class="ecr"><canvas tabindex="0" role="img" aria-label="Drag the corners to crop"></canvas></div></div>
      <div class="etl"><div class="epn"></div><nav role="tablist">${TOOLS.map(([k, n, i]) => `<button role="tab" data-t="${k}">${ic(i)}<span>${n}</span></button>`).join("")}</nav>
      <footer>${o.both ? `<button data-a="both">${o.both}</button>` : ""}<button class="go" data-a="ok">${o.ok}</button></footer></div></div>`);
    L.dev.append(el); const $ = (s) => L.$(s, el), st = $(".est"), fr = $(".efr"), cv = $(".efr canvas"), cr = $(".ecr"), cc = $(".ecr canvas"), pn = $(".epn"), z2 = Math.min(2, devicePixelRatio || 1); let over = null, sig = "", area = null;
    const k = () => L.R.scale || 1;
    /** The screen as large as it fits above the tools, or small in the corner while cropping. */
    function size() {
      const full = el.classList.contains("full"), c = tool === "crop" && !full, bw = full ? W : c ? 92 : st.clientWidth - 24, bh = full ? H : c ? 200 : st.clientHeight - 8, w = Math.min(bw, bh * W / H), h = w * H / W, s = [w | 0, h | 0, bare, c].join(); el.classList.toggle("crops", c);
      if (s !== sig) { sig = s; fr.style.width = w + "px"; fr.style.height = h + "px"; cv.width = w * z2; cv.height = h * z2; if (over) over.remove(); over = L.homeOver(el, w); fr.insertBefore(over, $(".egx")); over.style.display = bare ? "none" : ""; }
    }
    function dr(t) { if (t != null) T = t; if (o.final) o.final(cv.getContext("2d"), cv.width, cv.height, T); if (tool === "crop" && !el.classList.contains("full")) drCrop(); }
    function drCrop() {
      const w = cr.clientWidth, h = cr.clientHeight; if (!w) return; if (cc.width !== (w * z2 | 0) || cc.height !== (h * z2 | 0)) { cc.width = w * z2; cc.height = h * z2; } const g = cc.getContext("2d"), q = f.turn % 180 !== 0, ow = q ? m.h : m.w, oh = q ? m.w : m.h, s = Math.min((w - 28) / ow, (h - 28) / oh), pw = ow * s, ph = oh * s, x0 = (w - pw) / 2, y0 = (h - ph) / 2; area = { x0, y0, pw, ph, ow, oh };
      g.setTransform(z2, 0, 0, z2, 0, 0); g.clearRect(0, 0, w, h); const im = o.frame(T); g.save(); g.translate(w / 2, h / 2); cut(g, im, { ...f, crop: [0, 0, 1, 1] }, pw, ph); g.restore();
      const [a, b, c, d] = f.crop, x = x0 + a * pw, y = y0 + b * ph, cw = c * pw, ch = d * ph; g.fillStyle = "rgba(10,11,14,.66)"; g.beginPath(); g.rect(x0 - 1, y0 - 1, pw + 2, ph + 2); g.rect(x, y, cw, ch); g.fill("evenodd");
      g.strokeStyle = "rgba(255,255,255,.4)"; g.lineWidth = 1; g.beginPath(); for (const i of [1, 2]) { g.moveTo(x + cw * i / 3, y); g.lineTo(x + cw * i / 3, y + ch); g.moveTo(x, y + ch * i / 3); g.lineTo(x + cw, y + ch * i / 3); } g.stroke(); g.strokeStyle = "#fff"; g.lineWidth = 1.5; g.strokeRect(x, y, cw, ch);
      g.lineWidth = 4; g.lineCap = "round"; const n = Math.min(18, cw / 3, ch / 3); g.beginPath(); for (const [u, v, i, j] of [[x, y, 1, 1], [x + cw, y, -1, 1], [x, y + ch, 1, -1], [x + cw, y + ch, -1, -1]]) { g.moveTo(u + n * i, v); g.lineTo(u, v); g.lineTo(u, v + n * j); } for (const [u, v, i, j] of [[x + cw / 2, y, 1, 0], [x + cw / 2, y + ch, 1, 0], [x, y + ch / 2, 0, 1], [x + cw, y + ch / 2, 0, 1]]) { g.moveTo(u - i * n / 2, v - j * n / 2); g.lineTo(u + i * n / 2, v + j * n / 2); } g.stroke();
    }
    const upd = () => { ui(); if (o.tint) o.tinted(); dr(); }, act = (g) => { keep(); g(); upd(); }, bx = () => box(m, W, H, f);

    // ---------- the tools ----------
    const chip = (a, v, label, on, x = "") => `<button data-${a}="${v}" class="${on ? "on" : ""}" aria-pressed="${!!on}">${x}${label}</button>`, range = (id, label, min, max, step, v, say) => `<label class="erg"><span>${label}</span><input type="range" data-r="${id}" min="${min}" max="${max}" step="${step}" value="${v}" aria-label="${label}"><output>${say}</output></label>`;
    const say = { tilt: () => f.tilt + "°", blur: () => look.blur + "%", dim: () => look.dim + "%", sat: () => look.sat + "%" };
    function panel() {
      let h = "";
      if (tool === "fit") { const b = bx(), dot = (attr, on, css, name) => `<button ${attr} class="${on ? "on" : ""}" aria-pressed="${!!on}" aria-label="${name}" style="background:${css}"></button>`;
        h = `<div class="ech">${chip("f", "auto", "Auto fit", f.said, L.gl("sparkles"))}${chip("f", "fill", "Fill screen", !f.said && b.full)}${chip("f", "all", "Show all", !f.said && !b.full && Math.abs(b.z - 1) < .01)}</div>` + (b.full ? `<p>${f.said || "Drag to move, pinch to zoom."}</p>` : `<h6>Around it</h6><div class="esw">${dot(`data-b="Blur"`, f.back === "Blur", `url(${pal.soft}) center/cover`, "The same picture, soft")}${pal.list.map((c) => dot(`data-col="${c}"`, f.back === "Color" && c === f.color, c, `Color ${c}`)).join("")}${pal.pairs.map((g, i) => dot(`data-gr="${i}"`, f.back === "Gradient" && g.join() === f.g.join(), `linear-gradient(${g})`, `Gradient ${i + 1}`)).join("")}<label class="ecp" title="Any color"><input type="color" data-k="c" value="${f.color}" aria-label="Any color"></label></div>`); }
      if (tool === "crop") h = `<div class="ech">${chip("u", "turn", "Turn", false, ic("turn"))}${chip("u", "flip", "Flip", f.flip, ic("flip"))}<i></i>${SHAPES.map(([n]) => chip("c", n, n, n === shape)).join("")}</div>${range("tilt", "Straighten", -45, 45, 1, f.tilt, say.tilt())}`;
      if (tool === "look") h = range("blur", "Blur", 0, 100, 1, look.blur, say.blur()) + range("dim", "Darken", 0, 80, 1, look.dim, say.dim()) + range("sat", "Color", 0, 200, 1, look.sat, say.sat());
      if (tool === "ver") h = `<div class="ech">${["Light", "Dark"].map((n, i) => chip("v", i, n + (o.pair ? "" : " version"), +o.pick.dark === i)).join("")}</div>${o.pair ? "<p>You get both. Tap one to see it.</p>" : ""}`;
      if (tool === "tint") h = `<div class="esw">${["a", "b"].map((k, i) => `<label class="ecp own" style="--c:${o.tint[k]}"><input type="color" data-k="${k}" value="${o.tint[k]}" aria-label="${i ? "Bottom" : "Top"} color"></label>`).join("")}</div><p>The color on top and the one at the bottom.</p>`;
      if (tool === "cut") h = `<div class="wtr"><div class="wst"></div><i></i><input type="range" min="0" max="${m.dur}" step=".05" value="${m.from}" data-e="from" aria-label="Start"><input type="range" min="0" max="${m.dur}" step=".05" value="${m.to}" data-e="to" aria-label="End"></div><p class="wln"></p>`;
      pn.innerHTML = h; pn.scrollTop = 0; if (tool === "cut") { const s = $(".wst"); for (let i = 0; i < 7; i++) { const q = canvas(96, 72); q.getContext("2d").drawImage(m.el || m.at(m.dur * i / 7), 0, 0, 96, 72); s.append(q); } trim(); }
      const on = pn.querySelector(".ech .on"); if (on && tool === "crop") on.scrollIntoView({ inline: "nearest", block: "nearest" });
    }
    const trim = () => { $(".wtr>i").style.cssText = `left:${m.from / m.dur * 100}%;right:${100 - m.to / m.dur * 100}%`; $(".wln").textContent = `Plays ${sec(m.from)} to ${sec(m.to)}${m.gif ? "" : ", without sound"}, over and over`; };
    function ui(only) {
      size(); if (!only) panel(); L.$$("[data-t]", el).forEach((b) => { const on = b.dataset.t === tool; b.classList.toggle("on", on); b.setAttribute("aria-selected", on); }); const e = $('[data-a="eye"]'); e.innerHTML = L.gl(bare ? "eye" : "eye-off"); e.setAttribute("aria-label", bare ? "Show the icons" : "Hide the icons"); $('[data-a="undo"]').disabled = !steps.length || state() === steps[0] && steps.length === 1;
      if (only) for (const i of L.$$("[data-r]", pn)) i.nextElementSibling.textContent = say[i.dataset.r]();
    }
    function snapZ(z) { const c = bx().cov; f.z = Math.abs(z / c - 1) < .03 ? 0 : Math.abs(z - 1) < .03 ? 1 : clamp(z, .3, Math.max(3, c * 3)); }
    const settle = () => { const b = bx(); f.x = b.x / W; f.y = b.y / H; };
    pn.addEventListener("pointerdown", (e) => { if (e.target.matches("input")) keep(); }); pn.addEventListener("keydown", (e) => { if (e.target.matches("input[type=range]")) keep(); });
    pn.oninput = (e) => { const i = e.target, d = i.dataset; if (d.r === "tilt") { f.tilt = Math.abs(+i.value) < 2 ? 0 : +i.value; f.said = ""; settle(); ui(i); dr(); } else if (d.r) { look[d.r] = +i.value; ui(i); dr(); }
      if (d.k) { if (d.k === "c") { f.color = i.value; f.back = "Color"; L.$$(".esw .on", pn).forEach((q) => q.classList.remove("on")); } else { o.tint[d.k] = i.value; o.tinted(); } i.parentNode.style.setProperty("--c", i.value); dr(); }
      if (d.e) { const len = Math.min(m.gif ? .2 : 1, m.dur / 2); if (d.e === "from") m.from = i.value = Math.min(+i.value, m.to - len); else m.to = i.value = Math.max(+i.value, m.from + len); trim(); ui(i); } };
    const ratio = () => { const r = (SHAPES.find((x) => x[0] === shape) || [0, 0])[1]; return r === -2 ? W / H : r === -1 ? (f.turn % 180 ? m.h / m.w : m.w / m.h) : r; };
    function cropTo(n) { shape = n; const r = ratio(), q = f.turn % 180 !== 0, ow = q ? m.h : m.w, oh = q ? m.w : m.h; if (n === "Free") return; if (n === "Original") { f.crop = [0, 0, 1, 1]; return; } let w = 1, h = ow / r / oh; if (h > 1) { h = 1; w = oh * r / ow; } const [a, b, c, d] = f.crop; f.crop = [clamp(a + c / 2 - w / 2, 0, 1 - w), clamp(b + d / 2 - h / 2, 0, 1 - h), w, h]; }
    function turn() { const [a, b, c, d] = f.crop; f.turn = (f.turn + (f.flip ? 270 : 90)) % 360; f.crop = [1 - b - d, a, d, c]; f.x = f.y = 0; f.said = ""; shape = "Free"; }
    pn.onclick = (e) => {
      const b = e.target.closest("button"); if (!b) return; const d = b.dataset;
      if (d.f) act(() => { if (d.f === "auto") auto(m, W, H, f); else { f.said = ""; f.z = d.f === "fill" ? 0 : 1; f.x = f.y = 0; } });
      if (d.c) act(() => { cropTo(d.c); if (d.c !== "Free") f.said = ""; settle(); }); if (d.u === "turn") act(turn); if (d.u === "flip") act(() => { const [a, y, c, h] = f.crop; f.flip = !f.flip; f.crop = [1 - a - c, y, c, h]; f.x = -f.x; f.tilt = -f.tilt; });
      if (d.b) act(() => { f.back = d.b; }); if (d.v) act(() => { o.pick.dark = d.v === "1"; });
      if (d.col) act(() => { f.back = "Color"; f.color = d.col; }); if (d.gr) act(() => { f.back = "Gradient"; f.g = pal.pairs[+d.gr].slice(); });
    };

    // ---------- fingers ----------
    const P = new Map(); let d0 = 0, z0 = 1, raw = null, tapAt = 0, moved = false, home = null; const dist = () => { const [p, q] = [...P.values()]; return Math.hypot(p.x - q.x, p.y - q.y) || 1; }, guides = (x, y) => { fr.classList.toggle("gx", x); fr.classList.toggle("gy", y); };
    const pan = (dx, dy) => { const s = W / fr.clientWidth; raw.x += dx * s; raw.y += dy * s; f.x = raw.x / W; f.y = raw.y / H; const b = bx(), sx = Math.abs(raw.x) < 9 && Math.abs(b.w - W) > 2, sy = Math.abs(raw.y) < 9 && Math.abs(b.h - H) > 2; if (sx) f.x = 0; if (sy) f.y = 0; guides(sx, sy); }, twice = () => act(() => { f.said = ""; f.z = bx().full ? 1 : 0; f.x = f.y = 0; });
    st.onpointerdown = (e) => {
      if (!m && !el.classList.contains("full") || cr.contains(e.target)) return; e.preventDefault(); st.setPointerCapture(e.pointerId); P.set(e.pointerId, { x: e.clientX, y: e.clientY }); if (tool === "crop" && !el.classList.contains("full")) return; if (!m) { moved = false; return; } if (P.size === 1) { home = state(); moved = false; const b = bx(); raw = { x: b.x, y: b.y }; } if (P.size === 2) { d0 = dist(); z0 = bx().z; }
    };
    st.onpointermove = (e) => {
      const p = P.get(e.pointerId); if (!p || !raw || tool === "crop" && !el.classList.contains("full")) return; const dx = (e.clientX - p.x) / k(), dy = (e.clientY - p.y) / k(); if (!moved && P.size === 1 && Math.hypot(dx, dy) < 4) return; if (!moved) { moved = true; if (steps[steps.length - 1] !== home) steps.push(home); f.said = ""; } p.x = e.clientX; p.y = e.clientY;
      if (P.size === 2) { snapZ(z0 * dist() / d0); settle(); const b = bx(); raw = { x: b.x, y: b.y }; } else pan(dx, dy); dr();
    };
    st.onpointerup = st.onpointercancel = (e) => { if (!P.delete(e.pointerId) || P.size) return; guides(false, false); if (moved) { settle(); raw = null; return upd(); } raw = null; const n = performance.now(); if (tool === "crop" && !el.classList.contains("full")) return; if (m && n - tapAt < 320) { tapAt = 0; return twice(); } tapAt = n; if (el.classList.contains("full")) setTimeout(() => { if (tapAt === n) { el.classList.remove("full"); upd(); } }, 330); };
    let wh = 0; st.onwheel = (e) => { e.preventDefault(); if (!m || tool === "crop") return; if (performance.now() - wh > 600) keep(); wh = performance.now(); f.said = ""; snapZ(bx().z * (e.deltaY < 0 ? 1.06 : .94) || 1); settle(); upd(); };
    cv.onkeydown = (e) => { if (!m) return; const q = { ArrowLeft: [-20, 0], ArrowRight: [20, 0], ArrowUp: [0, -20], ArrowDown: [0, 20] }[e.key], u = { "+": 1.1, "=": 1.1, "-": .9 }[e.key]; if (!q && !u) return; e.preventDefault(); act(() => { f.said = ""; if (u) snapZ(bx().z * u); else { const b = bx(); f.x = (b.x + q[0]) / W; f.y = (b.y + q[1]) / H; } settle(); }); };
    // Cropping: a corner, an edge, or all of it.
    let hold = null; const grab = (x, y) => { const [a, b, c, d] = f.crop, A = area, l = A.x0 + a * A.pw, t = A.y0 + b * A.ph, r = l + c * A.pw, u = t + d * A.ph, N = 26, nx = Math.abs(x - l) < Math.abs(x - r) ? -1 : 1, ny = Math.abs(y - t) < Math.abs(y - u) ? -1 : 1, hx = Math.abs(x - (nx < 0 ? l : r)) < N && y > t - N && y < u + N, hy = Math.abs(y - (ny < 0 ? t : u)) < N && x > l - N && x < r + N; return hx || hy ? [hx ? nx : 0, hy ? ny : 0] : x > l && x < r && y > t && y < u ? [0, 0] : null; };
    function pull(c0, [gx, gy], dx, dy) {
      const A = area, r = ratio(), lim = 40 / Math.max(A.pw, A.ph); let [a, b, c, d] = c0; if (!gx && !gy) return [clamp(a + dx, 0, 1 - c), clamp(b + dy, 0, 1 - d), c, d]; let l = a, t = b, R = a + c, B = b + d;
      if (gx < 0) l = clamp(l + dx, 0, R - lim); if (gx > 0) R = clamp(R + dx, l + lim, 1); if (gy < 0) t = clamp(t + dy, 0, B - lim); if (gy > 0) B = clamp(B + dy, t + lim, 1);
      // With a shape, the side that moved leads and the opposite one stays.
      if (r) { const q = r * A.oh / A.ow; let w = gx ? R - l : (B - t) * q; const mx = (gx < 0 ? R : gx > 0 ? 1 - l : 1), my = (gy < 0 ? B : gy > 0 ? 1 - t : 1); w = Math.min(w, mx, my * q); const h = w / q; if (gx < 0) l = R - w; else if (!gx) l = clamp(a + c / 2 - w / 2, 0, 1 - w); if (gy < 0) t = B - h; else if (!gy) t = clamp(b + d / 2 - h / 2, 0, 1 - h); return [l, t, w, h]; }
      return [l, t, R - l, B - t];
    }
    const at = (e) => { const r = cc.getBoundingClientRect(); return [(e.clientX - r.left) / k(), (e.clientY - r.top) / k()]; };
    cc.onpointerdown = (e) => { e.preventDefault(); e.stopPropagation(); if (!area) return; const [x, y] = at(e), g = grab(x, y); if (!g) return; cc.setPointerCapture(e.pointerId); keep(); hold = { x, y, g, c: f.crop.slice() }; }; cc.onpointermove = (e) => { if (!hold) return; const [x, y] = at(e); f.crop = pull(hold.c, hold.g, (x - hold.x) / area.pw, (y - hold.y) / area.ph); f.said = ""; dr(); }; cc.onpointerup = cc.onpointercancel = () => { if (hold) { hold = null; settle(); ui(); } };
    cc.onkeydown = (e) => { const q = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[e.key]; if (!q || !area) return; e.preventDefault(); act(() => { f.crop = pull(f.crop, e.shiftKey ? [q[0] ? 1 : 0, q[1] ? 1 : 0] : [0, 0], q[0] * .03, q[1] * .03); }); };

    ["pointerdown", "pointermove", "pointerup", "wheel", "contextmenu"].forEach((n) => el.addEventListener(n, (e) => e.stopPropagation())); el.addEventListener("keydown", (e) => { e.stopPropagation(); if (e.key === "Escape") o.cancel(); });
    el.addEventListener("click", (e) => {
      const b = e.target.closest("button"); if (!b) return; const d = b.dataset; if (d.t) { tool = d.t; return upd(); } if (!d.a) return;
      if (d.a === "x") return o.cancel(); if (d.a === "undo") { let s = steps.pop(); if (s === state() && steps.length) s = steps.pop(); if (s) back(s); return upd(); }
      if (d.a === "eye") { bare = !bare; return upd(); } if (d.a === "full") { el.classList.add("full"); upd(); return L.toast("Tap to go back"); } o.done(d.a === "both");
    });
    if (m && o.fresh) auto(m, W, H, f); upd(); if (vid || o.moves) o.live(cv, dr); $('[data-a="ok"]').focus({ preventScroll: true }); return { el, undo: () => back(first) };
  }
  window.Editor = { FIT, box, draw, auto, colors, open, kind };
})();
