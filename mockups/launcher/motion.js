// FluidLauncher mockup: the motion engine. Every movement in the mockup goes through here, so the
// Animations settings can change any of it. Two halves:
//   Motion.value(): a number driven by a real spring (or curve). Can be grabbed, thrown and redirected at any time.
//   Motion.css():   the same spring written as a CSS easing, for movements nobody needs to grab.
(function () {
  "use strict";
  // r = response in seconds (how long one swing takes), z = damping (1 = no overshoot).
  const CATS = {
    open:    { name: "Opening apps",        icon: "arrow-up",  r: .46, z: .86, styles: ["Zoom from icon", "Slide up", "Circle reveal", "Fade", "Pop", "Flip", "Drop in", "Slide from right"], note: "How an app grows out of its icon." },
    close:   { name: "Going home",          icon: "house",     r: .50, z: .78, styles: ["Back into icon", "Slide down", "Fade", "Shrink away", "Flip", "Fall"], note: "Where the app goes when you swipe up." },
    page:    { name: "Swiping pages",       icon: "layers",    r: .40, z: .96, styles: ["Slide", "Cube", "Stack", "Carousel", "Flip", "Zoom", "Windmill", "Tilt", "Accordion", "Fade", "Wave", "Tornado"], note: "How home pages move past each other." },
    folder:  { name: "Folders",             icon: "folder",    r: .42, z: .82, styles: ["Grow from folder", "Popup window", "Slide up", "Fade", "Unfold", "Fan out"], note: "Opening and closing a folder." },
    search:  { name: "Search",              icon: "search",    r: .40, z: .94, styles: ["Pull down", "Rise up", "Fade", "Zoom", "Drop"], note: "Pulling down on the home screen." },
    library: { name: "All apps",       icon: "layout-grid", r: .42, z: .94, styles: ["Blur in", "Slide up", "Fade", "Zoom", "Cascade"], note: "App groups, the app list and the drawer." },
    menu:    { name: "Long-press menus",    icon: "list",      r: .36, z: .74, styles: ["Grow from icon", "Drop down", "Fade", "Swing", "Slide"], note: "The menu when you hold an icon." },
    press:   { name: "Touching an icon",    icon: "hand",      r: .26, z: .70, styles: ["Dim", "Shrink", "Grow", "Bounce", "Glow", "Tilt", "None"], note: "What an icon does under your finger." },
    editfx:  { name: "Edit mode",           icon: "pencil",    r: .26, z: 1,   styles: ["Breathe", "Float", "Glow", "Raise", "Tilt back", "Still"], loop: true, note: "How icons show they are ready to move." },
    reorder: { name: "Moving icons",        icon: "grip-vertical", r: .40, z: .82, styles: ["Slide", "Ripple", "Hop", "Fade"], note: "Icons making room for the one you drag." },
    drag:    { name: "Picking up",          icon: "mouse-pointer-2", r: .28, z: .70, styles: ["Lift", "Lift and tilt", "Swing", "Flat"], note: "The icon you are holding." },
    arrive:  { name: "Unlocking",           icon: "lock-open", r: .62, z: .80, styles: ["Fly in", "Rise", "Fade", "Wave", "Rain", "Spin in", "Zoom out", "Shuffle"], stagger: 22, order: true, note: "Icons arriving after you unlock." },
    applock: { name: "Opening a locked app", icon: "lock",     r: .44, z: .95, styles: ["Lift away", "Fade", "Zoom through", "Iris", "Slide aside"], note: "The PIN pad leaving after the right PIN." },
    widget:  { name: "Widgets",             icon: "blocks",    r: .44, z: .84, styles: ["Slide", "Flip", "Fade", "Zoom", "Cube"], note: "Turning through a stack of widgets." },
    dock:    { name: "Dock",                icon: "smartphone", r: .30, z: .72, styles: ["Still", "Magnify", "Hop on open", "Lift"], note: "The bar at the bottom." },
    dots:    { name: "Page dots",           icon: "ellipsis",  r: .30, z: .86, styles: ["Fade", "Stretch", "Worm", "Grow", "Jump"], note: "The dots that show which page you are on." },
    badge:   { name: "Badges",              icon: "bell",      r: .34, z: .55, styles: ["Pop", "Pulse", "Drop", "Shake", "None"], note: "A new notification on an icon." },
    wall:    { name: "Wallpaper",           icon: "image",     r: .60, z: .95, styles: ["Zoom", "Slide with pages", "Drift", "Tilt with phone", "Still"], note: "How the wallpaper reacts to everything else." },
    remove:  { name: "Adding and removing", icon: "trash-2",   r: .36, z: .80, styles: ["Shrink", "Blur away", "Fall", "Spin", "Burst"], note: "Icons and widgets coming and going." },
    sheet:   { name: "Panels and sheets",   icon: "app-window", r: .44, z: .92, styles: ["Slide up", "Fade", "Zoom", "Drop"], note: "Widget picker, page overview and Quick panel." },
    nav:     { name: "Settings screens",    icon: "settings",  r: .42, z: 1,   styles: ["Push", "Fade", "Slide up", "Zoom"], note: "Moving between settings pages." },
  };
  const PRESETS = {
    "Fluid": { speed: 100, bounce: 0, size: 100 },
    "Snappy":      { speed: 155, bounce: -10, size: 90 },
    "Gentle":      { speed: 70, bounce: -15, size: 85 },
    "Bouncy":      { speed: 95, bounce: 32, size: 125 },
    "Cinematic":   { speed: 48, bounce: -8, size: 130, styles: { page: "Cube", arrive: "Fly in", wall: "Drift", folder: "Unfold" } },
    "Playful":     { speed: 100, bounce: 26, size: 130, styles: { page: "Carousel", press: "Bounce", editfx: "Float", arrive: "Wave", dock: "Hop on open", dots: "Worm", remove: "Burst", reorder: "Hop", folder: "Fan out" } },
    "Crisp": { speed: 125, bounce: -10, size: 100, styles: { open: "Zoom from icon", library: "Slide up", folder: "Popup window", press: "Shrink", dots: "Stretch", arrive: "Rise" } },
    "Calm":        { speed: 110, bounce: -30, size: 40, styles: { open: "Fade", close: "Fade", page: "Slide", folder: "Fade", search: "Fade", arrive: "Fade", editfx: "Still", wall: "Still", menu: "Fade" } },
  };
  const clamp = (n, a, b) => Math.min(b, Math.max(a, n));
  let S = null, slow = 1;                       // settings, and the reviewer's slow-motion switch
  const own = (cat) => (S && S.anim[cat]) || {};
  const reduced = () => S && (S.motion === "Off" || (S.motion === "System" && matchMedia("(prefers-reduced-motion: reduce)").matches));

  function cfg(cat) {
    const c = CATS[cat], o = own(cat);
    if (reduced() || o.on === false) return { off: true, r: .01, z: 1 };
    const quick = S.motion === "Quick" ? 1.8 : 1;
    const speed = (S.speed / 100) * ((o.speed || 100) / 100) * quick / slow;
    const z = clamp(c.z - S.bounce / 100 * .6 - (o.bounce || 0) / 100 * .6, .18, 1.4);
    if (o.exact) return { r: (o.ms || c.r * 1000) / 1000 / speed, z: (o.damp || c.z * 100) / 100, delay: (o.delay || 0) / 1000 / speed, curve: null, speed };
    return { r: c.r / speed, z, delay: (o.delay || 0) / 1000 / speed, curve: o.curve ? o.curve : null, speed };
  }
  const style = (cat) => { const o = own(cat); if (o.on === false || reduced()) return cat === "editfx" ? "Still" : cat === "press" || cat === "badge" ? "None" : cat === "wall" || cat === "dock" ? "Still" : cat === "page" ? "Slide" : cat === "drag" ? "Flat" : "Fade"; return o.style || CATS[cat].styles[0]; };
  const size = (cat) => (S.size / 100) * ((own(cat).size || 100) / 100);

  // Cubic bezier: y at time t.
  function bez([x1, y1, x2, y2]) {
    const f = (a, b, t) => 3 * a * t * (1 - t) ** 2 + 3 * b * t * t * (1 - t) + t ** 3;
    return (x) => { let lo = 0, hi = 1; for (let i = 0; i < 18; i++) { const m = (lo + hi) / 2; f(x1, x2, m) < x ? lo = m : hi = m; } return f(y1, y2, (lo + hi) / 2); };
  }
  const live = new Set(); let raf = 0, last = 0;
  function frame(t) {
    const dt = Math.min(.034, (t - last) / 1000 || .016); last = t;
    for (const v of [...live]) v._step(dt);
    raf = live.size ? requestAnimationFrame(frame) : 0;
  }
  const wake = () => { if (!raf) { last = performance.now(); raf = requestAnimationFrame(frame); } };

  class Value {
    constructor(x, draw, eps = .001) { this.x = x; this.v = 0; this.to = x; this.draw = draw; this.eps = eps; }
    get busy() { return live.has(this); }
    set(x) { live.delete(this); this.x = this.to = x; this.v = 0; this.draw(x); return this; }
    // Move under the finger: keeps the value but no speed. The gesture hands its own speed over on release.
    hold(x) { live.delete(this); this.x = x; this.draw(x); }
    go(to, cat, { v, done } = {}) {
      this.to = to; this.c = typeof cat === "string" ? cfg(cat) : cat; if (v != null) this.v = v;
      this.done = done; this.from = this.x; this.t = -(this.c.delay || 0);
      if (this.c.off) { this.set(to); done && done(); return this; }
      if (this.c.curve) { this.f = bez(this.c.curve); this.dur = this.c.r * 1.15; } else this.f = null;
      live.add(this); wake(); return this;
    }
    _step(dt) {
      this.t += dt; if (this.t < 0) return;
      if (this.f) {
        const p = Math.min(1, this.t / this.dur); this.x = this.from + (this.to - this.from) * this.f(p);
        if (p >= 1) return this._end();
      } else {
        const w = 2 * Math.PI / this.c.r, k = w * w, d = 2 * this.c.z * w, n = Math.max(1, Math.ceil(dt / .004)), h = dt / n;
        for (let i = 0; i < n; i++) { this.v += (-k * (this.x - this.to) - d * this.v) * h; this.x += this.v * h; }
        if (Math.abs(this.x - this.to) < this.eps && Math.abs(this.v) < this.eps * 12) return this._end();
      }
      this.draw(this.x);
    }
    _end() { live.delete(this); this.x = this.to; this.v = 0; this.draw(this.x); const d = this.done; this.done = null; d && d(); }
  }

  // Step response of a spring at time t (from 0 to 1).
  function step(t, r, z) {
    const w = 2 * Math.PI / r;
    if (z < 1) { const wd = w * Math.sqrt(1 - z * z); return 1 - Math.exp(-z * w * t) * (Math.cos(wd * t) + z * w / wd * Math.sin(wd * t)); }
    if (z < 1.001) return 1 - Math.exp(-w * t) * (1 + w * t);
    const s = Math.sqrt(z * z - 1), a = -w * (z - s), b = -w * (z + s); return 1 + (b * Math.exp(a * t) - a * Math.exp(b * t)) / (a - b);
  }
  function settle(r, z) { let t = 0; for (let i = 1; i < 240; i++) { const x = i * r / 24; if (Math.abs(step(x, r, z) - 1) > .003) t = x; } return t + r / 24; }
  function css(cat) {
    const c = cfg(cat); if (c.off) return { d: 1, e: "linear", delay: 0 };
    if (c.curve) return { d: c.r * 1150, e: `cubic-bezier(${c.curve.join(",")})`, delay: c.delay * 1000 };
    const T = settle(c.r, c.z), pts = []; for (let i = 0; i <= 40; i++) pts.push(i === 40 ? 1 : +step(i / 40 * T, c.r, c.z).toFixed(4));
    return { d: Math.round(T * 1000), e: `linear(${pts.join(",")})`, delay: c.delay * 1000 };
  }
  // Writes --d-folder / --e-folder and so on, for the stylesheet.
  function vars(el) { for (const k in CATS) { const c = css(k); el.style.setProperty("--d-" + k, c.d + "ms"); el.style.setProperty("--e-" + k, c.e); } }
  function play(el, frames, cat, opt = {}) {
    const c = css(cat);
    return el.animate(frames, { duration: c.d * (opt.long || 1), easing: c.e, delay: c.delay + (opt.delay || 0) * slow / (S.speed / 100), fill: opt.fill || "backwards", composite: opt.composite || "replace" });
  }
  // Resistance past an edge.
  const rubber = (x, dim, c = .55) => (1 - 1 / (Math.abs(x) * c / dim + 1)) * dim * Math.sign(x);

  window.Motion = { CATS, PRESETS, Value, cfg, css, vars, play, style, size, step, settle, bez, rubber, clamp, reduced, use(s) { S = s; }, set slow(n) { slow = n; }, get slow() { return slow; } };
})();
