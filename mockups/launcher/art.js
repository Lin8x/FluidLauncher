// FluidLauncher mockup: icon shapes, app icon art, wallpapers. All original art; fluid app icons are Lin8x's own.
(function () {
  "use strict";
  const n2 = (n) => +n.toFixed(2);
  const pts = (f, n = 72) => { let d = ""; for (let i = 0; i < n; i++) { const [x, y] = f(i / n * Math.PI * 2, i, n); d += (i ? "L" : "M") + n2(x) + " " + n2(y); } return d + "Z"; };
  const polar = (r) => pts((a) => [50 + Math.cos(a) * r(a), 50 + Math.sin(a) * r(a)], 144);
  const superE = (e, k = 50) => pts((a) => [50 + k * Math.sign(Math.cos(a)) * Math.abs(Math.cos(a)) ** (2 / e), 50 + k * Math.sign(Math.sin(a)) * Math.abs(Math.sin(a)) ** (2 / e)], 144);
  const rr = (r, rs) => { const [a, b, c, d] = rs || [r, r, r, r]; return `M${a} 0H${100 - b}A${b} ${b} 0 0 1 100 ${b}V${100 - c}A${c} ${c} 0 0 1 ${100 - c} 100H${d}A${d} ${d} 0 0 1 0 ${100 - d}V${a}A${a} ${a} 0 0 1 ${a} 0Z`; };
  const poly = (n, rot, k = 50, soft = .06) => polar((a) => { const s = 2 * Math.PI / n, t = ((a - rot) % s + s) % s - s / 2; return k * (Math.cos(Math.PI / n) / Math.cos(t)) * (1 - soft) + k * soft * .9; });
  // A corner of radius r (0 to 50). Smoothing lets the straight side ease into the curve while its middle stays put.
  function path4(rs, sm) {
    const c = rs.map((r) => { const p = Math.min(50, r * (1 + sm / 100 * .6)); return r < .5 ? [0, 0] : [p, p * Math.max(0, (8 * .2929 * r / p - 1) / 3)]; }), [a, b, d, e] = c, q = n2;
    return `M${q(a[0])} 0H${q(100 - b[0])}C${q(100 - b[1])} 0 100 ${q(b[1])} 100 ${q(b[0])}V${q(100 - d[0])}C100 ${q(100 - d[1])} ${q(100 - d[1])} 100 ${q(100 - d[0])} 100H${q(e[0])}C${q(e[1])} 100 0 ${q(100 - e[1])} 0 ${q(100 - e[0])}V${q(a[0])}C0 ${q(a[1])} ${q(a[1])} 0 ${q(a[0])} 0Z`;
  }
  const corners = (g) => path4(g("eachCorner") ? [g("rTL"), g("rTR"), g("rBR"), g("rBL")] : Array(4).fill(g("radius")), g("smooth"));
  const SHAPES = {
    "Smooth": path4([22.5, 22.5, 22.5, 22.5], 60), "Squircle": superE(4), "Circle": superE(2), "Rounded": rr(16), "Square": rr(5), "Cushion": superE(3.1), "Teardrop": rr(0, [50, 50, 12, 50]), "Leaf": rr(0, [50, 12, 50, 12]),
    "Pebble": polar((a) => 47 + 2.6 * Math.cos(2 * a + .8) + 1.4 * Math.sin(3 * a)), "Scallop": polar((a) => 46.8 + 3 * Math.cos(9 * a)), "Four petals": polar((a) => 44 + 6 * Math.cos(4 * a + Math.PI)), "Six petals": polar((a) => 44.5 + 5.5 * Math.cos(6 * a)),
    "Sunburst": polar((a) => 46.5 + 3 * Math.cos(12 * a)), "Hexagon": poly(6, Math.PI / 6), "Octagon": poly(8, 0), "Pentagon": poly(5, -Math.PI / 2 + Math.PI / 5), "Shield": "M50 0C70 8 88 9 96 10C99 11 100 13 100 18V52C100 76 78 92 50 100C22 92 0 76 0 52V18C0 13 1 11 4 10C12 9 30 8 50 0Z", "Arch": rr(0, [50, 50, 14, 14]), "Ticket": "M12 0H88A12 12 0 0 1 100 12V36A14 14 0 0 0 100 64V88A12 12 0 0 1 88 100H12A12 12 0 0 1 0 88V64A14 14 0 0 0 0 36V12A12 12 0 0 1 12 0Z", "Diamond": superE(1.35),
  };
  const F = (c) => `var(--fg,${c})`;
  const lu = (name, x = 24, w = 52, c = "#fff", sw = 2) => `<g transform="translate(${x} ${x}) scale(${n2(w / 24)})" fill="none" stroke="${F(c)}" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round">${GLYPHS[name] || ""}</g>`;
  // Built-in style apps: [top color, bottom color, art]
  const calDay = () => new Date();
  const ART = {
    phone: ["#3fd6b0", "#0b8a78", () => `<path fill="${F("#fff")}" d="M31 24c3-3 7-3 9 0l7 10c2 3 1 6-1 8l-4 4c-1 1-1 3 0 4 3 5 7 9 12 12 1 1 3 1 4 0l4-4c2-2 5-3 8-1l10 7c3 2 3 6 0 9l-4 4c-4 4-9 5-14 3C44 73 28 57 21 39c-2-5-1-10 3-14z" transform="translate(1.5 0) scale(.97)"/>`],
    messages: ["#ffb06a", "#ee5f3c", () => `<path fill="${F("#fff")}" d="M29 25h42c8 0 14 6 14 14v18c0 8-6 14-14 14H52L36 84c-2 1-4 0-4-2V71h-3c-8 0-14-6-14-14V39c0-8 6-14 14-14z"/><path d="M32 42h36M32 54h22" stroke="var(--cut,#ee5f3c)" stroke-width="5.500" stroke-linecap="round"/>`],
    browser: ["#5a6cf5", "#2a2fa8", () => `<circle cx="50" cy="50" r="32" fill="${F("#fff")}"/><g fill="none" stroke="var(--cut,#3a46c8)" stroke-width="3.400"><path d="M18 50h64M50 18c-19 18-19 46 0 64M50 18c19 18 19 46 0 64M23 34c16 7 38 7 54 0M23 66c16-7 38-7 54 0"/></g>`],
    camera: ["#ffd76a", "#f0a31c", () => `<path fill="${F("#2c3036")}" d="M22 34h12l5-8c1-2 2-2 4-2h14c2 0 3 0 4 2l5 8h12c4 0 7 3 7 7v28c0 4-3 7-7 7H22c-4 0-7-3-7-7V41c0-4 3-7 7-7z"/><circle cx="50" cy="54" r="16" fill="var(--cut,#fff)"/><circle cx="50" cy="54" r="12.5" fill="${F("#20344f")}"/><circle cx="45.500" cy="49" r="4" fill="var(--cut,#8fd0ff)" opacity=".9"/><circle cx="76" cy="43" r="2.600" fill="var(--cut,#ffc93c)"/>`],
    photos: ["#ffd36b", "#ff8f3a", () => `<rect x="26" y="20" width="54" height="48" rx="9" fill="${F("#fff")}" opacity=".6" transform="rotate(9 53 44)"/><rect x="19" y="29" width="60" height="50" rx="10" fill="${F("#fff")}"/><path d="M25 35h48v38H25z" fill="var(--cut,#9adcf7)"/><circle cx="37" cy="46" r="5.500" fill="${F("#ffb52e")}"/><path d="M25 73V66l14-12 11 10 10-14 13 14v9z" fill="${F("#2f9e67")}"/>`],
    calendar: ["#ff8a5c", "#e4553a", () => { const d = calDay(); return `<rect x="18" y="24" width="64" height="58" rx="11" fill="${F("#fff")}"/><path d="M33 17v13M67 17v13" stroke="${F("#fff")}" stroke-width="7" stroke-linecap="round"/><text x="50" y="68" text-anchor="middle" font-size="37" font-weight="700" letter-spacing="-1.500" fill="var(--cut,#c9402a)">${d.getDate()}</text>`; }],
    clock: ["#7d8bff", "#4338b8", () => { const d = new Date(), m = d.getMinutes(), h = d.getHours() % 12 + m / 60; return `<circle cx="50" cy="50" r="31" fill="none" stroke="${F("#fff")}" stroke-width="6"/><g stroke="${F("#fff")}" stroke-linecap="round"><path class="ck-h" d="M50 50V37" stroke-width="6.500" transform="rotate(${h * 30} 50 50)"/><path class="ck-m" d="M50 50V29" stroke-width="5" transform="rotate(${m * 6} 50 50)"/></g><circle cx="50" cy="50" r="3.200" fill="${F("#ffd36b")}"/>`; }],
    weather: ["#6a7ff0", "#3a2f8f", () => `<circle cx="50" cy="42" r="19" fill="${F("#ffcf4a")}"/><path d="M18 62c8-6 14-6 22 0s14 6 22 0 14-6 20 0M26 77c7-5 12-5 19 0s12 5 19 0" fill="none" stroke="${F("#fff")}" stroke-width="6" stroke-linecap="round"/>`],
    maps: ["#f3f0e6", "#e6e1d2", () => `<path d="M0 62L38 40 60 100H0z" fill="${F("#9fdc8e")}" opacity=".9"/><path d="M58 0h42v40L70 52z" fill="${F("#8ecbff")}" opacity=".9"/><path d="M-4 70L104 22M30-4l36 108" stroke="${F("#fff")}" stroke-width="11"/><path d="M-4 70L104 22" stroke="${F("#ffc83c")}" stroke-width="6"/><path d="M50 78c-10-13-15-20-15-28a15 15 0 0 1 30 0c0 8-5 15-15 28z" fill="${F("#f0392f")}"/><circle cx="50" cy="50" r="5.500" fill="var(--cut,#fff)"/>`],
    notes: ["#c7a6ff", "#7a4fd6", () => `<path fill="${F("#fff")}" d="M27 18h32l18 18v38c0 5-4 9-9 9H27c-5 0-9-4-9-9V27c0-5 4-9 9-9z"/><path d="M59 18v12c0 4 2 6 6 6h12z" fill="var(--cut,#c7a6ff)"/><path d="M31 47h34M31 59h34M31 71h20" stroke="var(--cut,#8a62de)" stroke-width="4.400" stroke-linecap="round"/>`],
    reminders: ["#6fe0a0", "#129b5c", () => [30, 50, 70].map((y, i) => `<rect x="20" y="${y - 7}" width="14" height="14" rx="4.500" fill="${F("#fff")}" opacity="${i < 2 ? 1 : .5}"/>${i < 2 ? `<path d="M23.500 ${y}l3 3 5-6" fill="none" stroke="var(--cut,#129b5c)" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>` : ""}<path d="M44 ${y}h${[36, 28, 34][i]}" stroke="${F("#fff")}" stroke-width="5" stroke-linecap="round" opacity="${i < 2 ? 1 : .6}"/>`).join("")],
    calculator: ["#3c3f45", "#17181b", () => [0, 1, 2].flatMap((r) => [0, 1, 2].map((c) => `<circle cx="${26 + c * 24}" cy="${26 + r * 24}" r="9.500" fill="${F(c === 2 ? "#ff9f1f" : r === 0 ? "#a9adb5" : "#686c75")}" ${c === 2 ? "" : 'opacity=".9"'}/>`)).join("")],
    settings: ["#a9b0b8", "#6d737d", () => `<g fill="${F("#f6f7f9")}">${Array.from({ length: 12 }, (_, i) => `<rect x="45.500" y="12" width="9" height="16" rx="3" transform="rotate(${i * 30} 50 50)"/>`).join("")}<path fill-rule="evenodd" d="M50 20a30 30 0 1 0 0 60 30 30 0 0 0 0-60zm0 9a21 21 0 1 1 0 42 21 21 0 0 1 0-42z"/><path d="M47.500 29h5l1.500 17-4 4-4-4z"/><path d="M47.500 29h5l1.500 17-4 4-4-4z" transform="rotate(120 50 50)"/><path d="M47.500 29h5l1.500 17-4 4-4-4z" transform="rotate(240 50 50)"/><circle cx="50" cy="50" r="8"/></g>`],
    mail: ["#55b7ff", "#1469f0", () => `<rect x="17" y="28" width="66" height="45" rx="8" fill="${F("#fff")}"/><path d="M20 33l25 22c3 3 7 3 10 0l25-22" fill="none" stroke="var(--cut,#3b8df5)" stroke-width="3.500" stroke-linecap="round"/>`],
    store: ["#3ec6ff", "#1766f2", () => `<path fill="${F("#fff")}" d="M27 38h46l4 36c0 4-2 6-6 6H29c-4 0-6-2-6-6z"/><path d="M37 45v-9a13 13 0 0 1 26 0v9" fill="none" stroke="${F("#fff")}" stroke-width="5" stroke-linecap="round"/><path d="M37 46v1M63 46v1" stroke="var(--cut,#1766f2)" stroke-width="5" stroke-linecap="round"/>`],
    health: ["#ff8aa6", "#e3264f", () => `<path fill="${F("#fff")}" d="M64 25c-6 0-11 3-14 8-3-5-8-8-14-8-11 0-18 8-18 19 0 16 17 27 32 37 15-10 32-21 32-37 0-11-7-19-18-19z"/><path d="M18 52h17l6-13 9 24 7-15 3 4h22" fill="none" stroke="var(--cut,#e3264f)" stroke-width="4.200" stroke-linecap="round" stroke-linejoin="round"/>`],
    wallet: ["#c98a5a", "#7a4526", () => `<path d="M24 27l46-8c4-1 7 2 7 6v8H24z" fill="${F("#7fd6a0")}"/><rect x="17" y="30" width="66" height="50" rx="10" fill="${F("#f3dcc2")}"/><path d="M60 47h27v17H60a8.500 8.500 0 0 1 0-17z" fill="var(--cut,#8a5230)"/><circle cx="64" cy="55.500" r="3.600" fill="${F("#ffd36b")}"/>`],
    music: ["#ff9a5c", "#e8344e", () => `<circle cx="50" cy="50" r="33" fill="${F("#1d1a20")}"/><g fill="none" stroke="var(--cut,#4a434e)" stroke-width="1.500"><circle cx="50" cy="50" r="27"/><circle cx="50" cy="50" r="22"/></g><circle cx="50" cy="50" r="14" fill="var(--cut,#ffd36b)"/><circle cx="50" cy="50" r="3.500" fill="${F("#1d1a20")}"/><path d="M82 17L73 47l-9 7" fill="none" stroke="${F("#fff")}" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>`],
    podcasts: ["#d784ff", "#8a35e6", () => `<rect x="37" y="17" width="26" height="42" rx="13" fill="${F("#fff")}"/><path d="M40 30h9M40 38h9" stroke="var(--cut,#a552ee)" stroke-width="3" stroke-linecap="round"/><path d="M27 47a23 23 0 0 0 46 0M50 71v11M37 83h26" fill="none" stroke="${F("#fff")}" stroke-width="5.500" stroke-linecap="round"/>`],
    tv: ["#26282d", "#08090a", () => `<rect x="17" y="26" width="66" height="42" rx="6" fill="${F("#3da2ff")}"/><rect x="17" y="26" width="66" height="42" rx="6" fill="url(#gl)"/><path d="M45 38l14 9-14 9z" fill="var(--cut,#fff)"/><path d="M38 77h24" stroke="${F("#d9dce2")}" stroke-width="5" stroke-linecap="round"/>`],
    books: ["#ffb14a", "#f47a12", () => `<path fill="${F("#fff")}" d="M48 31c-8-6-19-7-30-5v45c11-2 22-1 30 5zM52 31c8-6 19-7 30-5v45c-11-2-22-1-30 5z"/>`],
    files: ["#4fb0ff", "#1a73ee", () => `<path fill="${F("#cfe7ff")}" d="M18 34c0-4 3-7 7-7h15l7 7h28c4 0 7 3 7 7v6H18z"/><path fill="${F("#fff")}" d="M18 43h64v26c0 4-3 7-7 7H25c-4 0-7-3-7-7z"/>`],
    contacts: ["#c8ccd3", "#8e949e", () => `<circle cx="50" cy="39" r="14" fill="${F("#fff")}"/><path d="M22 81c1-16 12-24 28-24s27 8 28 24z" fill="${F("#fff")}"/>`],
    translate: ["#35d0c2", "#0b8f9c", () => lu("languages")], compass: ["#24262b", "#090a0b", () => `<circle cx="50" cy="50" r="35" fill="none" stroke="${F("#e9ebef")}" stroke-width="3"/><path d="M50 21l8 29H42z" fill="${F("#ff4b3e")}"/><path d="M50 79l8-29H42z" fill="${F("#e9ebef")}"/>`],
    launcher: ["#ffffff", "#e9ecf2", () => (window.Concepts ? Concepts.mini() : "")],
  };
  // Palettes shared by every other made-up app.
  const PAL = [["#ff8a7a", "#e2382f"], ["#ffb454", "#f07c12"], ["#ffdb5c", "#eda90d"], ["#a6e35c", "#4fa81c"], ["#5fe3a1", "#0f9d62"], ["#4fe0d6", "#0b8f9c"], ["#63c8ff", "#1a73ee"], ["#8aa2ff", "#3f52e0"], ["#c39bff", "#7438e0"], ["#ff9ad2", "#d8328e"], ["#ff93a8", "#e02554"], ["#b9c0cb", "#646c79"], ["#d6a97e", "#8a5a30"], ["#50555f", "#1a1c20"], ["#fdfdfe", "#dfe3ea"], ["#3a5a86", "#14243f"]];
  const FLUID = { FluidCamera: "svg", FluidMusic: "svg", FluidGallery: "svg", FluidMessages: "png", FluidFiles: "svg", FluidLibrary: "svg", FluidNettest: "svg", FluidBudgeting: "svg" };
  const g = (id, a, b) => `<linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${a}"/><stop offset="1" stop-color="${b}"/></linearGradient>`;
  const mix = (c, d, k) => { const h = (s) => [1, 3, 5].map((i) => parseInt(s.slice(i, i + 2), 16)), a = h(c), b = h(d); return "#" + a.map((v, i) => Math.round(v + (b[i] - v) * k).toString(16).padStart(2, "0")).join(""); };
  function defs() {
    const all = Object.entries(ART).map(([k, v]) => ["i-" + k, v[0], v[1]]).concat(PAL.map((p, i) => ["p-" + i, p[0], p[1]]));
    return `<svg width="0" height="0" style="position:absolute" aria-hidden="true"><defs>${all.map(([id, a, b]) => g(id, a, b) + g(id + "-pastel", mix(a, "#ffffff", .45), mix(b, "#ffffff", .5))).join("")}${g("dk", "#33363d", "#121317")}${g("tn", "#26282d", "#0d0e10")}${g("gl", "rgba(255,255,255,.38)", "rgba(255,255,255,0)")}${g("rim", "rgba(255,255,255,.75)", "rgba(255,255,255,.04)")}<linearGradient id="rim2" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".95"/><stop offset=".35" stop-color="#fff" stop-opacity=".12"/><stop offset=".7" stop-color="#fff" stop-opacity=".1"/><stop offset="1" stop-color="#fff" stop-opacity=".75"/></linearGradient><linearGradient id="glass" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".42"/><stop offset="1" stop-color="#fff" stop-opacity=".2"/></linearGradient>${Object.entries(SHAPES).map(([k, d]) => `<clipPath id="cl-${k.replace(/\W/g, "")}"><path d="${d}"/></clipPath><clipPath id="bb-${k.replace(/\W/g, "")}" clipPathUnits="objectBoundingBox"><path transform="scale(.01)" d="${d}"/></clipPath>`).join("")}</defs></svg>`;
  }
  // Clip paths and gradients made on the fly, one for each different shape or color pair.
  const made = new Map(); let bag = null;
  function make(key, html) { let id = made.get(key); if (!id) { id = "mk" + made.size; made.set(key, id); if (!bag) { bag = document.createElementNS("http://www.w3.org/2000/svg", "svg"); bag.setAttribute("style", "position:absolute;width:0;height:0"); bag.setAttribute("aria-hidden", "true"); document.body.append(bag); } bag.insertAdjacentHTML("beforeend", html(id)); } return id; }
  function shapeOf(opt) { if (opt.shape !== "Custom corners") { const s = SHAPES[opt.shape] ? opt.shape : "Smooth", k = s.replace(/\W/g, ""); return { d: SHAPES[s], cl: "cl-" + k, bb: "bb-" + k }; } const d = corners((k) => opt[k]), id = make(d, (i) => `<clipPath id="${i}"><path d="${d}"/></clipPath><clipPath id="${i}b" clipPathUnits="objectBoundingBox"><path transform="scale(.01)" d="${d}"/></clipPath>`); return { d, cl: id, bb: id + "b" }; }
  // opt: the icon settings from settings.js, plus tint, themeBg, acc, glyph and photo
  function icon(app, opt) {
    const { d, cl } = shapeOf(opt), clip = `clip-path="url(#${cl})"`;
    let look = opt.look, body = `url(#${app.art ? "i-" + app.art : "p-" + app.pal})`, vars = "", art, light = app.art ? ["maps", "launcher"].includes(app.art) : app.pal === 14;
    const c = app.art ? ART[app.art] : PAL[app.pal];
    if (opt.photo) art = `<image href="${opt.photo}" width="100" height="100"/>`; else if (opt.glyph) art = lu(opt.glyph, 24, 52, "#fff", 2.1);
    else if (app.fluid) art = `<image href="apps/${app.fluid}.${FLUID[app.fluid]}" x="-12.140" y="-12.140" width="124.280" height="124.280"/>`;
    else if (app.art) art = ART[app.art][2]();
    else art = lu(app.glyph, 24, 52, light ? "#3a3f49" : "#fff", 2.1);
    if (opt.pack === "Pastel" && !app.fluid) { body = body.replace(")", "-pastel)"); if (!app.art) vars = `--fg:${c[1]};`; }
    if (opt.pack === "Line") { body = "url(#dk)"; vars = `--fg:${mix(c[0], "#ffffff", .15)};--cut:#1b1d22;`; }
    if (opt.pack === "Ink") { body = "#f6f3ec"; vars = "--fg:#1d1d1f;--cut:#f6f3ec;"; }
    if (look === "Dark" && opt.pack !== "Line") { body = "url(#dk)"; if (!app.art && !app.fluid) vars = `--fg:${c[0]};`; else if (light && app.art !== "maps") vars = ""; }
    if (look === "Clear") { body = "url(#glass)"; vars = "--fg:#fff;--cut:rgba(70,80,100,.75);"; }
    if (look === "Tinted") { body = "url(#tn)"; vars = `--fg:${opt.tint};--cut:#17181b;`; }
    if (look === "Themed") { body = opt.themeBg; vars = `--fg:${opt.tint};--cut:${opt.themeBg};`; }
    const mono = look === "Clear" || look === "Tinted" || look === "Themed" || opt.pack === "Ink" || opt.pack === "Line";
    const pic = opt.photo || opt.glyph, bg = opt.iconBg && opt.iconBg !== "Original" ? opt.iconBg : "", ac = opt.artColor && opt.artColor !== "Original" ? { White: "#fff", Black: "#15161a", Accent: opt.acc, "Your color": opt.artC }[opt.artColor] : "", plate = app.fluid && !pic && (bg || ac);
    if (!pic && app.fluid && (mono || plate)) { art = lu(app.glyph); }
    if (!pic && app.art === "launcher" && (mono || ac)) art = [[24, 24], [24, 53], [53, 53]].map(([x, y]) => `<rect x="${x}" y="${y}" width="24" height="24" rx="7" fill="${F("#fff")}" opacity=".75"/>`).join("") + `<rect x="55" y="19" width="26" height="26" rx="7.500" fill="${F("#fff")}" transform="rotate(12 68 32)"/>`;
    if (app.fluid && !mono && !pic && !plate) body = "none"; if (app.fluid && !mono && ac && !bg) body = "url(#dk)";
    if (bg) { body = { "One color": opt.bgA, "Two colors": "", "Accent": opt.acc, "See-through": "url(#glass)", "None": "none" }[bg] || `url(#${make(["g", opt.bgA, opt.bgB, opt.bgAngle].join(), (i) => `<linearGradient id="${i}" gradientTransform="rotate(${opt.bgAngle - 90} .5 .5)"><stop stop-color="${opt.bgA}"/><stop offset="1" stop-color="${opt.bgB}"/></linearGradient>`)})`; vars += `--cut:${bg === "None" || bg === "See-through" ? "rgba(60,66,80,.8)" : bg === "Accent" ? opt.acc : opt.bgA};`; }
    if (ac) vars += `--fg:${ac};`;
    const rim = opt.rim === false || look === "Themed" || bg === "None" ? "" : `<path d="${d}" fill="none" stroke="url(#${look === "Clear" ? "rim2" : "rim"})" stroke-width="${look === "Clear" ? 3.4 : 1.8}" ${clip}/>`;
    const bw = opt.borderW ? `<path d="${d}" fill="none" stroke="${opt.borderC}" stroke-width="${opt.borderW * 2}" ${clip}/>` : "", s = (opt.artSize || 100) / 100, mv = s !== 1 || opt.artTurn || opt.artX || opt.artY ? ` transform="translate(${50 + (opt.artX || 0)} ${50 + (opt.artY || 0)}) rotate(${opt.artTurn || 0}) scale(${s}) translate(-50 -50)"` : "";
    const fl = (opt.iconSat != null && opt.iconSat !== 100 ? `saturate(${opt.iconSat}%) ` : "") + (opt.iconBri != null && opt.iconBri !== 100 ? `brightness(${opt.iconBri}%)` : ""), st = vars + (fl ? `filter:${fl};` : "") + (opt.iconAlpha != null && opt.iconAlpha < 100 ? `opacity:${opt.iconAlpha / 100};` : "");
    return `<svg viewBox="0 0 100 100" style="${st}" aria-hidden="true"><path d="${d}" fill="${body}"/><g ${clip}><g${mv}>${art}</g></g>${rim}${bw}</svg>`;
  }

  // Wallpapers: painted once on a canvas, with a small blurred copy for every frosted layer.
  const ridge = (x, w, h, base, amp, seed) => { let s = 0; for (let i = 1; i < 6; i++) s += Math.sin(x / w * i * 2.3 * seed + seed * i * 1.7) / i; return h * base + s * h * amp; };
  function hills(c, w, h, sky, layers, sun) {
    const gr = c.createLinearGradient(0, 0, 0, h); sky.forEach(([o, k]) => gr.addColorStop(o, k)); c.fillStyle = gr; c.fillRect(0, 0, w, h);
    if (sun) { const [x, y, r, col, halo] = sun, rg = c.createRadialGradient(w * x, h * y, 0, w * x, h * y, w * r * 5); rg.addColorStop(0, halo); rg.addColorStop(1, "rgba(255,255,255,0)"); c.fillStyle = rg; c.fillRect(0, 0, w, h); c.fillStyle = col; c.beginPath(); c.arc(w * x, h * y, w * r, 0, 7); c.fill(); }
    layers.forEach(([a, b, base, amp, seed]) => { const lg = c.createLinearGradient(0, h * (base - .08), 0, h * (base + .3)); lg.addColorStop(0, a); lg.addColorStop(1, b); c.fillStyle = lg; c.beginPath(); c.moveTo(0, h); for (let x = 0; x <= w; x += 3) c.lineTo(x, ridge(x, w, h, base, amp, seed)); c.lineTo(w, h); c.fill(); });
  }
  const blobs = (c, w, h, bg, list) => { c.fillStyle = bg; c.fillRect(0, 0, w, h); const m = Math.max(w, h); list.forEach(([x, y, r, col]) => { const rg = c.createRadialGradient(w * x, h * y, 0, w * x, h * y, m * r); rg.addColorStop(0, col); rg.addColorStop(.55, col + "88"); rg.addColorStop(1, col + "00"); c.fillStyle = rg; c.fillRect(0, 0, w, h); }); };
  const WALLS = {
    "Alpenglow": (c, w, h) => hills(c, w, h, [[0, "#2b4c8c"], [.35, "#7f86c4"], [.58, "#f3a7a0"], [.74, "#ffd9a8"]], [["#c98aa8", "#a3719f", .60, .035, 1.1], ["#8a6a9e", "#67548c", .67, .04, 1.7], ["#4f4a80", "#34366a", .76, .035, 2.3], ["#262a55", "#13163a", .87, .03, 3.1]], [.68, .50, .055, "#fff3dc", "rgba(255,236,200,.75)"]),
    "Paper folds": (c, w, h) => { c.fillStyle = "#f2643d"; c.fillRect(0, 0, w, h); [["#ffb03a", .12, .5], ["#f7e2c4", .34, -.35], ["#2f6f8f", .58, .42], ["#143c54", .82, -.3]].forEach(([col, y, sl]) => { c.save(); c.shadowColor = "rgba(20,10,30,.45)"; c.shadowBlur = h * .03; c.shadowOffsetY = -h * .004; c.fillStyle = col; c.beginPath(); c.moveTo(-w * .2, h * (y + sl * .3)); c.lineTo(w * 1.2, h * (y - sl * .3)); c.lineTo(w * 1.2, h * 1.3); c.lineTo(-w * .2, h * 1.3); c.fill(); c.restore(); }); },
    "Night city": (c, w, h) => { blobs(c, w, h, "#0b1030", [[.2, .75, .5, "#5a2a8c"], [.9, .62, .42, "#c2406e"], [.5, .1, .5, "#142a6b"]]); let s = 7; const R = () => (s = (s * 16807) % 2147483647) / 2147483647; for (let i = 0; i < 90; i++) { c.fillStyle = `rgba(255,255,255,${R() * .8})`; c.fillRect(R() * w, R() * h * .5, w * .003, w * .003); } [["#2a2352", .66], ["#171437", .74], ["#0a0a1f", .83]].forEach(([col, y], l) => { let x = -10; while (x < w) { const bw = w * (.06 + R() * .09), t = h * (y + R() * .1 - .05); c.fillStyle = col; c.fillRect(x, t, bw + 1, h); if (l) for (let a = t + 8; a < h; a += h * .013) for (let b = x + 4; b < x + bw - 5; b += w * .018) if (R() > .72) { c.fillStyle = R() > .5 ? "rgba(255,214,130,.8)" : "rgba(160,205,255,.55)"; c.fillRect(b, a, w * .007, h * .005); } x += bw; } }); },
    "Desert noon": (c, w, h) => hills(c, w, h, [[0, "#3f9fd8"], [.45, "#a9dcee"], [.62, "#fbe7c4"]], [["#f0b77c", "#e09a5c", .62, .02, .8], ["#e08a4a", "#c66a34", .72, .035, 1.3], ["#b9552b", "#8f3a20", .84, .03, 2]], [.28, .22, .06, "#fffbe8", "rgba(255,250,220,.7)"]),
    "Color wash": (c, w, h) => blobs(c, w, h, "#3b57e0", [[.1, .1, .5, "#ff7ab0"], [.95, .28, .45, "#ffb347"], [.15, .62, .5, "#7a4df0"], [.9, .9, .55, "#1fc7b6"]]),
    "Forest": (c, w, h) => hills(c, w, h, [[0, "#cfe3dc"], [.5, "#eef3e4"]], [["#a9c9b8", "#8fb7a3", .48, .03, 1.4], ["#6fa088", "#4d8069", .6, .035, 2.1], ["#2f6350", "#1d4839", .73, .035, 2.9], ["#123528", "#071c15", .86, .03, 3.7]]),
    "Light grey": (c, w, h) => { const l = c.createLinearGradient(0, 0, w, h); l.addColorStop(0, "#f4f5f8"); l.addColorStop(1, "#c9ced8"); c.fillStyle = l; c.fillRect(0, 0, w, h); },
    "Black": (c, w, h) => { c.fillStyle = "#000"; c.fillRect(0, 0, w, h); },
  };
  let photo = null, WALLS_OWN, hue = 0, top = 0;
  let own = ["#f08a5d", "#2b3a67"];
  WALLS_OWN = (c, w, h) => { const l = c.createLinearGradient(0, 0, w * .3, h); l.addColorStop(0, own[0]); l.addColorStop(1, own[1]); c.fillStyle = l; c.fillRect(0, 0, w, h); };
  function paint(cv, blur, name, w, h, dark, sat = 100, two) {
    if (two) own = two;
    const k = Math.min(2, devicePixelRatio || 1); cv.width = w * k; cv.height = h * k; const c = cv.getContext("2d");
    if (name === "Your photo" && photo) { const s = Math.max(cv.width / photo.width, cv.height / photo.height), pw = photo.width * s, ph = photo.height * s; c.drawImage(photo, (cv.width - pw) / 2, (cv.height - ph) / 2, pw, ph); }
    else (name === "Your colors" ? WALLS_OWN : WALLS[name] || WALLS.Alpenglow)(c, cv.width, cv.height);
    if (sat !== 100) { const o = document.createElement("canvas"); o.width = cv.width; o.height = cv.height; const x = o.getContext("2d"); x.filter = `saturate(${sat}%)`; x.drawImage(cv, 0, 0); c.drawImage(o, 0, 0); }
    if (dark) { c.fillStyle = `rgba(0,0,0,${dark})`; c.fillRect(0, 0, cv.width, cv.height); }
    // Shrink step by step, then let the browser scale it up: a soft blur for almost nothing.
    const t = document.createElement("canvas"); t.width = Math.max(8, cv.width / 8 | 0); t.height = Math.max(8, cv.height / 8 | 0); const tc = t.getContext("2d"); tc.imageSmoothingQuality = "high"; tc.drawImage(cv, 0, 0, t.width, t.height);
    blur.width = t.width; blur.height = t.height; const b = blur.getContext("2d"); b.filter = "blur(7px) saturate(1.5)"; b.drawImage(t, -8, -8, t.width + 16, t.height + 16);
    const px = tc.getImageData(0, 0, t.width, t.height).data; let sum = 0, cnt = 0, tp = 0, tn = 0, hx = 0, hy = 0; for (let i = 0; i < px.length; i += 28) { sum += px[i] * .3 + px[i + 1] * .59 + px[i + 2] * .11; cnt++; if (i < px.length * .05) { tp += px[i] * .3 + px[i + 1] * .59 + px[i + 2] * .11; tn++; } const mx = Math.max(px[i], px[i + 1], px[i + 2]), mn = Math.min(px[i], px[i + 1], px[i + 2]), al = px[i] - (px[i + 1] + px[i + 2]) / 2, be = .866 * (px[i + 1] - px[i + 2]); if (mx - mn > 40) { hx += al; hy += be; } } hue = Math.round((Math.atan2(hy, hx) * 57.3 + 360) % 360); top = tp / tn / 255; return sum / cnt / 255;
  }
  function thumb(name) { const cv = document.createElement("canvas"); cv.width = 90; cv.height = 180; (WALLS[name] || WALLS.Black)(cv.getContext("2d"), 90, 180); return cv.toDataURL("image/jpeg", .8); }
  window.Art = { SHAPES, ART, PAL, FLUID, WALLS, icon, shapeOf, corners, get top() { return top; }, get hue() { return hue; }, defs, paint, thumb, lu, mix, setPhoto(i) { photo = i; } };
})();
