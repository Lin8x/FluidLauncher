// FluidLauncher mockup: app locks and decoy mode. PINs live only in this page's memory and are gone after a reload.
window.Locks = (function () {
  "use strict";
  // What the decoy shows until someone chooses: ordinary apps, nothing with messages, photos, notes, files or money in it.
  const PLAIN = ["phone", "browser", "camera", "music", "clock", "weather", "maps", "calculator", "store", "podcasts", "tv", "books", "translate", "compass", "settings", "chesshall", "dicenight", "pantry", "plantlog", "nightsky"];
  const blank = () => ({ pin: null, decoy: null, locked: new Set(), show: new Set(PLAIN), world: null, S: null });
  let sec = blank(), real = null, version = 0, auth = false, tries = 0, until = 0; const open = new Map();
  const S = () => L.S, copy = (o) => JSON.parse(JSON.stringify(o)), bump = () => { version++; L.refit(); Settings.preview(); };
  const hard = (p) => !/^(\d)\1*$/.test(p) && !"01234567890".includes(p) && !"9876543210".includes(p);

  // ---------- the PIN pad ----------
  // o: title, sub, icon (html), bio, done(pin) -> true, or a message to show; cancel
  function pad(host, o) {
    L.E.toast.classList.remove("on"); const keys = [1, 2, 3, 4, 5, 6, 7, 8, 9, 0]; if (S().padShuffle && !o.fresh) for (let i = 9; i > 0; i--) { const j = Math.random() * (i + 1) | 0; [keys[i], keys[j]] = [keys[j], keys[i]]; }
    const el = L.h(`<div class="pad" tabindex="-1" role="group" aria-label="PIN"><div class="pd-t">${o.icon ? `<span class="ico">${o.icon}</span>` : ""}<h3></h3><p></p><div class="pd-d" role="status"></div></div><div class="pd-k">${keys.map((k, i) => `${i === 9 ? `<button class="tx" data-f="bio" aria-label="Use fingerprint or face"${o.bio ? "" : " hidden"}>${L.gl("fingerprint")}</button>${o.bio ? "" : "<i></i>"}` : ""}<button data-k="${k}">${k}</button>`).join("")}<button class="tx" data-f="ok" aria-label="Done">${L.gl("check")}</button><button class="tx wide" data-f="del">Delete</button>${o.cancel ? `<button class="tx wide" data-f="no">Cancel</button>` : ""}</div></div>`);
    let v = "", tm; const say = (t, bad) => { L.$("p", el).textContent = t; el.classList.toggle("bad", !!bad); }, dots = () => { const d = L.$(".pd-d", el); d.innerHTML = Array.from({ length: Math.max(4, v.length) }, (_, i) => `<i class="${i < v.length ? "on" : ""}"></i>`).join(""); d.setAttribute("aria-label", `${v.length} digits typed`); L.$('[data-f="ok"]', el).disabled = v.length < 4; };
    const head = (t, s) => { L.$("h3", el).textContent = t; say(s || ""); v = ""; dots(); }, wait = () => { const s = Math.ceil((until - Date.now()) / 1000); clearTimeout(tm); el.classList.toggle("hold", s > 0 && !o.fresh); if (s > 0 && !o.fresh) { say(`Too many wrong tries. Wait ${s} ${s === 1 ? "second" : "seconds"}.`, true); if (el.isConnected || !el._seen) tm = setTimeout(wait, 500); el._seen = 1; } else if (tm) { tm = 0; say(o.sub || ""); } };
    const ok = () => { if (v.length < 4 || !o.fresh && until > Date.now()) return; const r = o.done(v, head); if (r === true) return; v = ""; dots(); if (typeof r === "string") { say(r, true); Motion.play(L.$(".pd-d", el), [{ transform: "translateX(-14px)" }, { transform: "translateX(12px)", offset: .3 }, { transform: "translateX(-7px)", offset: .6 }, { transform: "none" }], "applock"); } wait(); };
    const key = (k) => { if (k === "ok") return ok(); if (k === "del") v = v.slice(0, -1); else if (k === "no") return o.cancel(); else if (k === "bio") { const b = L.$('[data-f="bio"]', el); b.classList.add("scan"); return void setTimeout(() => { b.classList.remove("scan"); el.isConnected && o.bio(); }, 520 * Motion.slow); } else if (v.length < 12) v += k; dots(); };
    el.onclick = (e) => { const b = e.target.closest("button"); if (b) key(b.dataset.k || b.dataset.f); }; el.onkeydown = (e) => { const k = /^\d$/.test(e.key) ? e.key : { Backspace: "del", Enter: "ok" }[e.key]; if (k == null || k === "ok" && e.target.matches("button:not([data-k])")) return; e.preventDefault(); e.stopPropagation(); key(k); };
    el.press = key; head(o.title, o.sub); host.append(el); wait(); el.focus({ preventScroll: true }); return el;
  }
  // Same answer and same waiting time whether or not a decoy PIN exists.
  function check(p) { if (p === (real || sec).pin) { tries = 0; return real ? "exit" : "ok"; } if (real && p === sec.pin || !real && sec.decoy && p === sec.decoy) { tries = 0; return real ? "ok" : "decoy"; } tries++; if (tries >= 5) until = Date.now() + 30000 * 2 ** Math.min(7, tries - 5); return ""; }

  // ---------- locked apps ----------
  const needs = (id) => { if (!sec.pin) return false; if (id === "settings" ? !S().lockSettings : !sec.locked.has(id)) return false; const t = open.get(id); return !(t && t > Date.now()); };
  function guard(a) {
    if (!needs(a.id) || L.$(".lkc", a.el)) return; const c = L.h(`<div class="lkc"></div>`); a.c.after(c); const nm = L.nameOf(a.id);
    const free = () => { open.set(a.id, Infinity); const st = Motion.style("applock"), f = { "Lift away": { transform: "translateY(-100%)" }, "Fade": { opacity: 0 }, "Zoom through": { transform: "scale(1.5)", opacity: 0 }, "Iris": { clipPath: "circle(0% at 50% 60%)" }, "Slide aside": { transform: "translateX(-100%)" } }[st]; c.style.pointerEvents = "none"; Motion.play(c, [st === "Iris" ? { clipPath: "circle(120% at 50% 60%)" } : { transform: "none", opacity: 1 }, f], "applock", { fill: "forwards" }).onfinish = () => c.remove(); };
    const keypad = () => { c.innerHTML = ""; c.className = "lkc"; pad(c, { title: nm, sub: "Type your PIN to open it", icon: L.iconSvg(a.id, true), bio: S().lockBio && free, done: (p) => { const r = check(p); if (r === "ok") { free(); return true; } if (r === "decoy") { enter(); return true; } if (r === "exit") { leave(); return true; } return "Wrong PIN"; } }); };
    if (S().lockFace !== "Fake error" || a.id === "settings") return keypad();
    c.className = "lkc err"; c.innerHTML = `<div class="er"><button class="ert">${L.esc(nm)} isn't responding</button><button data-x>Close app</button><button data-w>Wait</button></div>`; const t = L.$(".ert", c); let h; t.onpointerdown = () => h = setTimeout(keypad, 550); t.onpointerup = t.onpointerleave = () => clearTimeout(h); t.onkeydown = (e) => e.key === "Enter" && e.shiftKey && keypad(); L.$("[data-x]", c).onclick = () => a.close(); L.$("[data-w]", c).onclick = () => { const e = L.$(".er", c); e.style.visibility = "hidden"; setTimeout(() => e.style.visibility = "", 1600); };
  }
  function left(id) { if (id === "settings") auth = false; if (!open.has(id)) return; const r = S().relock; if (r === "Every time") open.delete(id); else if (r !== "When the screen turns off") open.set(id, Date.now() + (r === "After 5 minutes" ? 300000 : 60000)); }
  function screenOff() { open.clear(); auth = false; }
  const mark = (id) => sec.pin && S().lockMark && sec.locked.has(id) ? `<g transform="translate(66 66)"><circle cx="13" cy="13" r="13" fill="rgba(18,20,28,.82)"/><g transform="translate(5.500 5) scale(.63)" fill="none" stroke="#fff" stroke-width="2.600" stroke-linecap="round" stroke-linejoin="round">${GLYPHS.lock}</g></g>` : "";
  const quiet = (id) => !!sec.pin && S().lockCount && sec.locked.has(id);
  function toggle(id) { if (sec.locked.has(id)) sec.locked.delete(id); else sec.locked.add(id); open.delete(id); bump(); }

  // ---------- PINs ----------
  const over = () => L.$(".padl", L.dev), hide = () => { const p = over(); p.classList.remove("on"); p.innerHTML = ""; };
  function full(o) { const p = over(); p.innerHTML = ""; L.wallInto(p); p.classList.add("on"); return pad(p, o); }
  function choose(kind, then) {
    let first = null; const t = kind === "decoy" ? "Choose a decoy PIN" : "Choose a PIN", s = kind === "decoy" ? "4 to 12 digits, different from your own" : "4 to 12 digits";
    full({ fresh: true, title: t, sub: s, cancel: hide, done: (p, head) => { if (first == null) { if (kind === "decoy" && p === sec.pin) return "Pick one that is different from your own PIN"; if (kind !== "decoy" && p === sec.decoy) return "That one can't be used. Pick another."; first = p; head("Type it again", hard(p) ? "" : "Easy to guess. A less obvious one is safer."); return; } if (p !== first) { first = null; head(t, "Those didn't match. Start again."); return; } sec[kind] = p; auth = true; hide(); bump(); Settings.redraw(); then && then(); return true; } });
  }
  function off() { sec.pin = sec.decoy = null; sec.locked.clear(); bump(); Settings.redraw(); }

  // ---------- decoy mode ----------
  function home() {
    const app = (id) => ({ id: "y-" + id, k: "app", app: id }), list = [...sec.show].filter((id) => Data.by[id] && !L.R.hidden.has(id) && !L.R.gone.has(id)), dock = ["phone", "browser", "camera", "music"].filter((x) => list.includes(x)), rest = list.filter((x) => !dock.includes(x));
    const w = (id, k) => ({ id: "y-w" + id, k: "widget", w: [k], size: "S", at: 0 }), pages = [[w("a", "weather"), w("b", "clock"), ...rest.slice(0, 12).map(app)]]; for (let i = 12; i < rest.length; i += 24) pages.push(rest.slice(i, i + 24).map(app)); return { pages, dock: dock.map(app) };
  }
  function tidy(H) { const has = new Set(), keep = (l) => l.filter((x) => { if (x.k === "folder") x.items = keep(x.items); if (x.k === "app") { if (!sec.show.has(x.app)) return false; has.add(x.app); } return x.k !== "folder" || x.items.length; }); H.pages = H.pages.map((p) => { const q = keep(p); q.hide = p.hide; return q; }); H.dock = keep(H.dock); const last = H.pages[H.pages.length - 1]; sec.show.forEach((id) => { if (!has.has(id) && Data.by[id] && !L.R.hidden.has(id)) last.push({ id: "y-" + id, k: "app", app: id }); }); return H; }
  function useS(o) { const s = S(); for (const k in Settings.DEF) s[k] = copy(k in o ? o[k] : Settings.DEF[k]); }
  function enter(edit) {
    if (real) return; if (!sec.decoy) { L.openSettings("decoy"); return L.toast("Set a decoy PIN first"); } hide();
    const now = copy(S()), mine = sec, d = mine.S ? copy(mine.S) : copy(now), R = L.R; if (!mine.S) { d.free = false; d.styleId = "Signature"; } else for (const k in now) if (!["wallpaper"].includes(k) && !(k in d)) d[k] = now[k];
    // Nothing in here may hint at the other home screen: locks, decoy settings and gestures read as never set up.
    Settings.ROWS.forEach((r) => { if (["locks", "decoy"].includes(r.sec.id)) d[r.id] = r.def; if (r.sec.id === "gestures" && (d[r.id] === "Decoy mode" || String(d[r.id]).startsWith("Open ") && !mine.show.has((Data.all.find((a) => "Open " + a.name === d[r.id]) || {}).id))) d[r.id] = r.def; }); if (now.decoyWall !== "Same as now") { d.wallpaper = now.decoyWall; ["wallOne", "wallWhen", "wallL", "wallD", "wallFrom", "wallTo"].forEach((k) => d[k] = copy(Settings.DEF[k])); }
    const H = mine.world ? tidy(mine.world) : home(), custom = Object.fromEntries(Object.entries(R.custom).filter(([k]) => mine.show.has(k))), badges = Object.fromEntries(Object.entries(R.badges).filter(([k]) => !now.decoyNotif || mine.show.has(k)));
    screenOff(); L.closeAll(); real = Object.assign(mine, { S: d }); real.back = { S: now, world: L.world({ H, hidden: new Set(), gone: new Set(), custom, badges, recent: R.recent.filter((x) => mine.show.has(x)), undo: [] }) }; sec = blank(); sec.show = new Set(PLAIN); useS(d); Walls.hideOwn(true); L.applyNow("all"); L.render({ still: true, force: true }); L.goPage(0); L.arrive(0); if (edit) L.setEdit(true);
  }
  function leave(still) {
    if (!real) return; hide(); screenOff(); L.closeAll(); const m = real, b = m.back; m.S = copy(S()); m.world = L.H; real = null; sec = m; delete m.back; L.world(b.world); useS(b.S); Walls.hideOwn(false); Settings.save(); L.applyNow("all"); L.render({ still: true, force: true }); if (!still) { L.goPage(0); L.arrive(0); }
  }
  // Typing a PIN into search switches between the two.
  function typed(q) { if (q.length < 4 || until > Date.now()) return false; if (real && q === real.pin) { leave(); return true; } if (!real && sec.decoy && q === sec.decoy) { enter(); return true; } return false; }
  const src = () => real || sec, conf = (k) => real ? real.back.S[k] : S()[k];
  const home_ = () => !!src().pin && conf("homeLock");
  function askHome(then) { full({ title: "Welcome back", sub: "Type your PIN", bio: conf("lockBio") && (() => { const d = conf("decoyBio") === "Decoy mode" && src().decoy; hide(); if (d) real ? then() : enter(); else real ? leave() : then(); }), done: (p) => { const r = !real ? check(p) : p === real.decoy ? "stay" : check(p); if (r === "ok" || r === "stay") { hide(); then(); return true; } if (r === "decoy") { enter(); return true; } if (r === "exit") { leave(); return true; } return "Wrong PIN"; } }); }
  // Pages that show what is locked or hidden ask first.
  const asks = (id) => !!sec.pin && !auth && (["locks", "lockapps", "decoy", "decoyapps"].includes(id) || id === "privacy" && S().lockHidden && L.R.hidden.size > 0);
  function askPage(host) { host.innerHTML = ""; const yes = () => { auth = true; Settings.redraw(); }; pad(host, { title: "Only for you", sub: "Type your PIN to see this page", bio: S().lockBio && yes, done: (p) => { const r = check(p); if (r === "ok") { yes(); return true; } if (r === "decoy") { enter(); return true; } if (r === "exit") { leave(); return true; } return "Wrong PIN"; } }); }
  // Undoing a lock asks for the PIN first.
  function confirm(then) { full({ title: "Remove the lock", sub: "Type your PIN", cancel: hide, bio: S().lockBio && (() => { hide(); then(); }), done: (p) => { const r = check(p); if (r === "ok") { hide(); then(); return true; } if (r === "decoy") { enter(); return true; } if (r === "exit") { leave(); return true; } return "Wrong PIN"; } }); }
  function sample() { if (real) leave(true); if (!sec.pin) sec.pin = "1234"; if (!sec.decoy) sec.decoy = "9999"; version++; }
  return { confirm, pad, guard, left, screenOff, mark, quiet, toggle, choose, off, enter, leave, typed, asks, askPage, askHome, sample, hide, bump, drop() { if (real) leave(true); }, get home() { return home_(); }, get decoy() { return !!real; }, get sec() { return sec; }, get version() { return version; }, sees: (id) => !real || real.show.has(id) };
})();
