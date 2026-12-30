// FluidLauncher mockup: icon packs, and fitting icons that were not made for the launcher's icon options.
(function () {
  "use strict";
  const KEY = "fluidlauncher-mockup-packs", ROUGH = "Mixed sample", SZ = 192, clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  const canvas = (w, h = w) => { const c = document.createElement("canvas"); c.width = w; c.height = h; return c; }, ctx = (c) => c.getContext("2d", { willReadFrequently: true });
  const lum = (c) => (c[0] * .3 + c[1] * .59 + c[2] * .11) / 255, hex = (c) => "#" + c.map((v) => Math.round(clamp(v, 0, 255)).toString(16).padStart(2, "0")).join(""), blend = (a, b, k) => a.map((v, i) => v + (b[i] - v) * k);
  const image = (src) => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; });

  // ---------- fitting ----------
  // Looks at a picture and splits it into a background and a drawing, so shape, size, color and background
  // options work on it like on a built-in icon. It finds one of three kinds:
  //   plate:   a drawing on its own plain tile. The tile is stretched to fill any shape, the drawing is centered and resized.
  //   cutout:  a see-through picture. It is centered, resized and given a background it stands out from.
  //   picture: a photo or full painting. It fills the shape.
  function fit(img, bgMode, cut) {
    const cv = canvas(SZ), c = ctx(cv), k = SZ / Math.max(img.width, img.height), iw = img.width * k, ih = img.height * k; c.imageSmoothingQuality = "high"; c.drawImage(img, (SZ - iw) / 2, (SZ - ih) / 2, iw, ih);
    const d = c.getImageData(0, 0, SZ, SZ), p = d.data, at = (x, y) => (y * SZ + x) * 4; let x0 = SZ, y0 = SZ, x1 = -1, y1 = -1, full = 0;
    for (let y = 0; y < SZ; y++) for (let x = 0; x < SZ; x++) { const a = p[at(x, y) + 3]; if (a > 200) { full++; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; } }
    if (x1 < x0 || full < 40) return null;
    const w = x1 - x0 + 1, h = y1 - y0 + 1, cx = x0 + w / 2, cy = y0 + h / 2, solid = full / (w * h), tiled = !cut && (solid > .95 || solid > .7 && w / h > .85 && w / h < 1.18);
    // How far the solid part reaches in each direction, and the colors just inside its edge.
    const N = 180, reach = []; for (let i = 0; i < N; i++) { const a = i / N * 2 * Math.PI, ux = Math.cos(a), uy = Math.sin(a); let r = SZ * .75; for (; r > 0; r--) { const x = Math.round(cx + ux * r), y = Math.round(cy + uy * r); if (x >= 0 && y >= 0 && x < SZ && y < SZ && p[at(x, y) + 3] > 200) break; } reach.push(r); }
    const ring = []; for (let i = 0; i < N; i += 2) { const a = i / N * 2 * Math.PI, r = reach[i] * .93, x = Math.round(cx + Math.cos(a) * r), y = Math.round(cy + Math.sin(a) * r); if (x < 0 || y < 0 || x >= SZ || y >= SZ) continue; const o = at(x, y); if (p[o + 3] > 200) ring.push([x / SZ - .5, y / SZ - .5, p[o], p[o + 1], p[o + 2]]); }
    // The tile's color as a flat color or an even gradient. Samples far from it (drawing that touches the edge) are dropped once.
    const plane = (s) => [2, 3, 4].map((q) => { const n = s.length; let sx = 0, sy = 0, sv = 0, xx = 0, yy = 0, xy = 0, xv = 0, yv = 0; for (const t of s) { sx += t[0]; sy += t[1]; sv += t[q]; } sx /= n; sy /= n; sv /= n; for (const t of s) { const X = t[0] - sx, Y = t[1] - sy, V = t[q] - sv; xx += X * X; yy += Y * Y; xy += X * Y; xv += X * V; yv += Y * V; } const D = xx * yy - xy * xy || 1, a = (xv * yy - yv * xy) / D, b = (yv * xx - xv * xy) / D; return [sv - a * sx - b * sy, a, b]; });
    const tile = (P, x, y) => P.map((q) => q[0] + q[1] * x + q[2] * y), off = (P, t) => { const e = tile(P, t[0], t[1]); return Math.hypot(e[0] - t[2], e[1] - t[3], e[2] - t[4]); };
    let P = null, plate = false; if (tiled && ring.length > 30) { const mid = [2, 3, 4].map((q) => ring.map((t) => t[q]).sort((a, b) => a - b)[ring.length >> 1]), near = ring.filter((t) => Math.hypot(t[2] - mid[0], t[3] - mid[1], t[4] - mid[2]) < 110); P = plane(near.length > 24 ? near : ring); const good = ring.filter((t) => off(P, t) < 30); if (good.length > ring.length * .6) { P = plane(good); plate = ring.filter((t) => off(P, t) < 20).length > ring.length * .82; } }
    const raw = cv.toDataURL(), out = canvas(SZ), o = ctx(out);
    const picture = () => { const z = canvas(SZ), q = ctx(z), s = SZ / Math.min(w, h) * (solid > .95 ? 1 : 1.12); q.filter = "blur(10px)"; q.drawImage(cv, x0, y0, w, h, -20, -20, SZ + 40, SZ + 40); q.filter = "none"; q.drawImage(cv, x0, y0, w, h, SZ / 2 - w * s / 2, SZ / 2 - h * s / 2, w * s, h * s); const g = q.getImageData(0, 0, SZ, SZ), m = g.data; let lo = 1, hi = 0; for (let i = 0; i < m.length; i += 16) { const l = lum([m[i], m[i + 1], m[i + 2]]); lo = Math.min(lo, l); hi = Math.max(hi, l); } const fg = z.toDataURL("image/jpeg", .9); for (let i = 0; i < m.length; i += 4) { m[i + 3] = 255 * clamp((lum([m[i], m[i + 1], m[i + 2]]) - lo) / (hi - lo || 1), 0, 1); m[i] = m[i + 1] = m[i + 2] = 255; } q.putImageData(g, 0, 0); return { kind: "picture", raw, fg, mono: z.toDataURL(), bg: "none" }; };
    if (!plate && tiled) return picture();
    // The drawing: everything that differs from the tile, or everything that isn't see-through.
    let mx = 0, my = 0, sum = 0, gx0 = SZ, gy0 = SZ, gx1 = -1, gy1 = -1; const tone = [0, 0, 0]; let lo = 1, hi = 0, l1 = 0, l2 = 0;
    for (let y = 0; y < SZ; y++) for (let x = 0; x < SZ; x++) {
      const i = at(x, y); let a = p[i + 3] / 255; if (plate && a) { const dx = x - cx, dy = y - cy, r = reach[Math.round((Math.atan2(dy, dx) / (2 * Math.PI) + 1) * N) % N], e = tile(P, x / SZ - .5, y / SZ - .5); a *= Math.hypot(dx, dy) < r * .92 ? clamp((Math.hypot(p[i] - e[0], p[i + 1] - e[1], p[i + 2] - e[2]) - 22) / 50, 0, 1) : 0; }
      p[i + 3] = a * 255; if (a > .5) { sum += a; mx += x * a; my += y * a; if (x < gx0) gx0 = x; if (x > gx1) gx1 = x; if (y < gy0) gy0 = y; if (y > gy1) gy1 = y; const l = lum([p[i], p[i + 1], p[i + 2]]); lo = Math.min(lo, l); hi = Math.max(hi, l); l1 += l * a; l2 += l * l * a; tone[0] += p[i] * a; tone[1] += p[i + 1] * a; tone[2] += p[i + 2] * a; }
    }
    if (sum < SZ * SZ * .003) return solid < .95 && !cut ? fit(img, bgMode, true) : picture(); // A plain dot is the drawing itself.
    const main = tone.map((v) => v / sum); c.putImageData(d, 0, 0);
    // Solid drawings look bigger than thin ones, so they get a little less room. The middle sits between the box and the visual weight.
    const gw = gx1 - gx0 + 1, gh = gy1 - gy0 + 1, dense = sum / (gw * gh), want = SZ * (dense > .88 ? .58 : dense > .45 ? .66 : .7), s = clamp(want / Math.max(gw, gh), .4, 3), ox = (gx0 + gw / 2) * .7 + mx / sum * .3, oy = (gy0 + gh / 2) * .7 + my / sum * .3;
    const place = () => { o.clearRect(0, 0, SZ, SZ); o.imageSmoothingQuality = "high"; o.drawImage(cv, SZ / 2 - ox * s, SZ / 2 - oy * s, SZ * s, SZ * s); return out.toDataURL(); }; const fg = place();
    // One-color version for Clear, Tinted and Themed: shades inside the drawing become lighter and stronger parts.
    const flat = l2 / sum - (l1 / sum) ** 2 < .012, dark = lum(main) < .5; for (let i = 0; i < p.length; i += 4) if (p[i + 3]) { const l = (lum([p[i], p[i + 1], p[i + 2]]) - lo) / (hi - lo || 1); if (!flat) p[i + 3] *= .4 + .6 * clamp(dark ? 1 - l : l, 0, 1); p[i] = p[i + 1] = p[i + 2] = 255; } c.putImageData(d, 0, 0); const mono = place();
    let bg, use = fg; if (plate) { const b = canvas(24), q = ctx(b), g = q.createImageData(24, 24); for (let y = 0; y < 24; y++) for (let x = 0; x < 24; x++) { const e = tile(P, clamp(x / 23 - .5, -.42, .42), clamp(y / 23 - .5, -.42, .42)), i = (y * 24 + x) * 4; g.data[i] = e[0]; g.data[i + 1] = e[1]; g.data[i + 2] = e[2]; g.data[i + 3] = 255; } q.putImageData(g, 0, 0); bg = b.toDataURL(); }
    else if (bgMode === "White") bg = "#ffffff"; else if (bgMode === "Dark") bg = "#1b1d22"; else if (bgMode === "From the icon") { bg = hex(main); use = lum(main) > .72 ? fg : mono; if (lum(main) > .72) bg = hex(blend(main, [0, 0, 0], .72)); } else bg = hex(lum(main) > .68 ? blend(main, [16, 18, 26], .84) : blend(main, [255, 255, 255], .87));
    return { kind: plate ? "plate" : "cutout", raw, fg: use, mono, bg, onDark: lum(main) < .45 ? hex(blend(main, [255, 255, 255], .5)) : "" };
  }
  // Fitted pictures are kept, so each one is worked out only once.
  const done = new Map(); let changedT = 0, version = 0;
  const tell = () => { if (changedT) return; changedT = setTimeout(() => { changedT = 0; version++; window.L && L.refit && L.refit(); }, 30); };
  function fitted(src, bgMode = "Automatic") { const key = bgMode + src; if (done.has(key)) return done.get(key); done.set(key, null); image(src).then((i) => { done.set(key, fit(i, bgMode) || { kind: "picture", raw: src, fg: src, mono: src, bg: "none" }); tell(); }, () => done.set(key, null)); return null; }

  // ---------- packs ----------
  let own = {}; try { own = JSON.parse(localStorage.getItem(KEY) || "{}"); } catch (e) {}
  const rough = {}; // The sample pack: icons drawn in clashing sizes, shapes and styles on purpose.
  const names = () => [ROUGH, ...Object.keys(own)], has = (n) => n === ROUGH || n in own;
  const SYS = { phone: "phone", messages: "message-square", browser: "globe", music: "music", camera: "camera", photos: "image", calendar: "calendar", clock: "clock", weather: "sun", maps: "map-pin", notes: "file-text", reminders: "square-check", mail: "mail", store: "store", health: "heart", wallet: "wallet", calculator: "calculator", podcasts: "podcast", tv: "tv", books: "book-open", files: "folder", contacts: "user", translate: "languages", compass: "compass", settings: "blocks" };
  function draw(a) {
    const n = [...a.id].reduce((s, c) => (s * 31 + c.charCodeAt(0)) % 9973, 7), kind = Object.keys(SYS).includes(a.id) ? Object.keys(SYS).indexOf(a.id) % 6 : n % 6, H = n * 47 % 360, gl = GLYPHS[a.glyph || SYS[a.id]] || GLYPHS.star, id = "r" + n;
    const g = (x, y, w, col, sw = 2.2, more = "") => `<g transform="translate(${x} ${y}) scale(${w / 24})" fill="none" stroke="${col}" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round" ${more}>${gl}</g>`;
    const body = [
      () => `<circle cx="96" cy="96" r="76" fill="hsl(${H} 70% 48%)"/>` + g(66, 66, 60, "#fff"),
      () => g(26, 44, 92, `hsl(${H} 75% 42%)`, 2.6),
      () => `<linearGradient id="${id}" x2="0" y2="1"><stop stop-color="hsl(${H} 80% 66%)"/><stop offset="1" stop-color="hsl(${H + 30} 80% 42%)"/></linearGradient><path fill="url(#${id})" d="M0 0h192v192H0z"/>` + g(74, 74, 44, "#fff", 2.4),
      () => `<rect x="10" y="4" width="150" height="150" rx="34" fill="#f4f1ea"/>` + g(30, 24, 110, `hsl(${H} 60% 34%)`, 2),
      () => `<path fill="#23262e" d="M8 8h176v176H8z"/>` + g(18, 18, 156, `hsl(${H} 90% 68%)`, 1.6),
      () => `<linearGradient id="${id}" x2="0" y2="1"><stop stop-color="hsl(${H} 70% 78%)"/><stop offset="1" stop-color="hsl(${H + 40} 75% 60%)"/></linearGradient><path fill="url(#${id})" d="M0 0h192v192H0z"/><circle cx="140" cy="52" r="24" fill="#fff6d8"/><path d="M0 130l50-52 38 40 34-26 70 62v38H0z" fill="hsl(${H + 150} 40% 32%)"/><path d="M0 160l60-30 60 34 72-24v52H0z" fill="hsl(${H + 160} 45% 20%)"/>`,
    ][kind]();
    return "data:image/svg+xml," + encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" width="192" height="192" viewBox="0 0 192 192">${body}</svg>`);
  }
  const get = (pack, app) => pack === ROUGH ? app.id === "settings" ? null : rough[app.id] || (rough[app.id] = draw(app)) : own[pack] ? own[pack].icons[app.id] || null : null;
  const store = () => { try { localStorage.setItem(KEY, JSON.stringify(own)); return true; } catch (e) { return false; } };

  // Reads the pictures out of a .zip or .apk without sending it anywhere.
  async function unzip(file) {
    const b = new Uint8Array(await file.arrayBuffer()), v = new DataView(b.buffer), out = []; let e = b.length - 22; while (e >= 0 && v.getUint32(e, true) !== 0x06054b50) e--; if (e < 0) throw new Error("not a zip");
    let o = v.getUint32(e + 16, true); for (let i = v.getUint16(e + 10, true); i > 0 && v.getUint32(o, true) === 0x02014b50; i--) { const how = v.getUint16(o + 10, true), size = v.getUint32(o + 20, true), nl = v.getUint16(o + 28, true), name = new TextDecoder().decode(b.subarray(o + 46, o + 46 + nl)), l = v.getUint32(o + 42, true); o += 46 + nl + v.getUint16(o + 30, true) + v.getUint16(o + 32, true); if (!/\.(png|webp|jpe?g|svg)$/i.test(name) || /\.9\.png$/i.test(name) || (how !== 0 && how !== 8)) continue; const s = l + 30 + v.getUint16(l + 26, true) + v.getUint16(l + 28, true); out.push({ name, read: async () => { const part = new Blob([b.subarray(s, s + size)]); const raw = how ? await new Response(part.stream().pipeThrough(new DecompressionStream("deflate-raw"))).blob() : part; return new Blob([raw], { type: { svg: "image/svg+xml", webp: "image/webp", png: "image/png" }[name.split(".").pop().toLowerCase()] || "image/jpeg" }); } }); }
    return out;
  }
  async function shrink(blob) { const u = URL.createObjectURL(blob); try { const i = await image(u), W = i.width || SZ, H = i.height || SZ, k = Math.min(1, SZ / Math.max(W, H)), c = canvas(Math.max(1, W * k | 0), Math.max(1, H * k | 0)); const x = c.getContext("2d"); x.imageSmoothingQuality = "high"; x.drawImage(i, 0, 0, c.width, c.height); return c.toDataURL("image/webp", .9); } finally { URL.revokeObjectURL(u); } }
  const norm = (s) => s.toLowerCase().replace(/[^a-z0-9]/g, "");
  // Pairs pictures with apps by file name. What finds no app is kept, so it can be given to one by hand.
  async function add(name, files, apps) {
    let list = []; for (const f of files) { if (/\.(zip|apk)$/i.test(f.name)) list = list.concat(await unzip(f)); else if (/^image\//.test(f.type)) list.push({ name: f.name, read: async () => f }); } if (!list.length) throw new Error("empty");
    const seen = new Set(), icons = {}, spare = []; list = list.map((f) => ({ ...f, key: norm(f.name.split("/").pop().replace(/\.\w+$/, "").replace(/^(ic|icon|app)[_-]/i, "")) })).filter((f) => f.key && !seen.has(f.key) && seen.add(f.key)); const by = {}; apps.forEach((a) => { by[norm(a.name)] = by[norm(a.id)] = a.id; }); let bad = 0;
    const hit = list.filter((f) => by[f.key]), rest = list.filter((f) => !by[f.key]).slice(0, 80); for (const f of [...hit, ...rest]) { try { const d = await shrink(await f.read()); if (by[f.key]) icons[by[f.key]] = d; else spare.push([f.key, d]); } catch (e) { bad++; } }
    if (!Object.keys(icons).length && !spare.length) throw new Error("unreadable"); own[name] = { icons, spare }; return { hit: Object.keys(icons).length, spare: spare.length, bad, kept: store() };
  }
  window.Packs = { ROUGH, names, has, get, fitted, add, SYS, shrink, info: (n) => own[n], give(n, i, app) { const p = own[n], [k, d] = p.spare[i]; if (p.icons[app]) p.spare.push([app, p.icons[app]]); p.spare.splice(i, 1); p.icons[app] = d; store(); version++; }, remove(n) { const was = own[n]; delete own[n]; store(); return () => { own[n] = was; store(); }; }, get version() { return version; } };
})();
