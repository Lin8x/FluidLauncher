// FluidLauncher mockup: first-run setup and permissions. The phone's own prompts are only imitated; nothing is really asked for.
window.Setup = (function () {
  "use strict";
  // how: "ask" is a prompt over the app, "page" is a switch in the phone's own settings, "home" is the default home app prompt.
  const PERMS = {
    home:     { name: "Default home app", icon: "house", how: "home", why: "Shows FluidLauncher when you press home." },
    notif:    { name: "Notification access", icon: "bell", how: "page", why: "Counts unread notifications for badges.", more: "The phone lets an app with this access read your notifications. FluidLauncher only counts them. It doesn't save or send them." },
    contacts: { name: "Contacts", icon: "users", how: "ask", q: "access your contacts", why: "Finds people when you search.", more: "They stay on this phone." },
    location: { name: "Approximate location", icon: "map-pin", how: "ask", q: "access this device's approximate location", yes: ["While using the app", "Only this time"], why: "Shows the weather where you are.", more: "Only your rough area is used, never your exact spot." },
    access:   { name: "Accessibility", icon: "accessibility", how: "page", why: "Locks the phone with a gesture.", more: "It is only used to turn the screen off, not to read what is on it." },
    usage:    { name: "Usage access", icon: "activity", how: "page", why: "Notices when a locked app opens from somewhere else.", more: "Needed for app locks that work anywhere." },
    overlay:  { name: "Display over other apps", icon: "layers", how: "page", why: "Shows the PIN pad over a locked app.", more: "Needed for app locks that work anywhere." },
    post:     { name: "Send notifications", icon: "refresh-cw", how: "ask", q: "send you notifications", why: "Tells you when an update is ready." },
    install:  { name: "Install updates", icon: "download", how: "page", why: "Installs new versions of FluidLauncher.", more: "Not needed if a store installs your updates." },
    camera:   { name: "Camera", icon: "camera", how: "ask", q: "take pictures", yes: ["While using the app", "Only this time"], why: "Scans the code on your other phone." },
  };
  // The sample phone has been through setup already. Starting setup from the beginning clears this.
  let ok = { home: 1, notif: 1, contacts: 1, location: 1 }, no = {}, city = "";
  const has = (k) => !!ok[k], cat = "nav", el = () => L.$(".setl", L.dev), sys = () => L.$(".sysl", L.dev), pic = () => `<span class="ico me">${Concepts.svg(Concepts.chosen, { variant: Concepts.variant })}</span>`;
  const changed = () => { L.refit(); L.$$(".w-top span:first-child", L.dev).forEach((x) => { if (x.closest(".w-sky")) x.textContent = api.city; }); Settings.redraw(); };

  // ---------- imitations of the phone's own prompts ----------
  let settle = null;
  const done = (v) => { const f = settle, s = sys(); settle = null; s.classList.remove("on"); s.innerHTML = ""; f && f(v); };
  const show = (html, cls) => { const s = sys(); s.className = "sysl lay on " + cls; s.innerHTML = html; const c = s.firstElementChild; Motion.play(c, [cls === "pg" ? { transform: "translateX(100%)" } : { opacity: 0, transform: "translateY(30px)" }, { opacity: 1, transform: "none" }], cls === "pg" ? cat : "sheet"); return new Promise((r) => { settle = r; }); };
  function prompt(k) {
    const p = PERMS[k], y = p.yes || ["Allow"]; const r = show(`<div class="sy" role="alertdialog" aria-label="Phone prompt">${L.gl(p.icon)}<h3>Allow <b>FluidLauncher</b> to ${p.q}?</h3>${y.map((t) => `<button data-y>${t}</button>`).join("")}<button data-n>Don't allow</button></div>`, "dl");
    sys().onclick = (e) => { if (e.target.closest("[data-y]")) done(true); if (e.target.closest("[data-n]")) { no[k] = (no[k] || 0) + 1; done(false); } }; L.$("button", sys()).focus({ preventScroll: true }); return r;
  }
  function page(k) {
    const p = PERMS[k], r = show(`<div class="sp"><header><button data-b class="bk" aria-label="Back">${L.gl("chevron-left")}</button><small>The phone's own settings</small></header><h2>${p.name}</h2><div class="grp"><label class="row"><span class="ico">${pic()}</span><div class="rl"><span>FluidLauncher</span><small>${has(k) ? "Allowed" : "Not allowed"}</small></div><input type="checkbox" role="switch" class="sw-i" ${has(k) ? "checked" : ""}></label></div>${p.how === "page" ? `<details><summary>Is the switch grey?</summary><ol><li>Tap the grey switch once, then close the message.</li><li>Open the phone's settings, Apps, FluidLauncher.</li><li>Tap the three dots at the top and choose <b>Allow restricted settings</b>.</li><li>Come back here and turn the switch on.</li></ol><p>Phones do this for some apps that didn't come from a store.</p></details>` : ""}<button class="try" data-b>Go back to FluidLauncher</button></div>`, "pg"), i = L.$("input", sys());
    i.onchange = () => { L.$("label small", sys()).textContent = i.checked ? "Allowed" : "Not allowed"; }; sys().onclick = (e) => { if (e.target.closest("[data-b]")) { if (i.checked) no[k] = 0; done(i.checked); } }; return r;
  }
  function home() {
    const r = show(`<div class="sy" role="alertdialog" aria-label="Phone prompt">${L.gl("house")}<h3>Set <b>FluidLauncher</b> as your default home app?</h3><label class="hm"><input type="radio" name="hm" value="1"><span class="ico">${pic()}</span>FluidLauncher</label><label class="hm"><input type="radio" name="hm" value="" checked><i>${L.gl("smartphone")}</i>The one you use now</label><div class="two"><button data-n>Cancel</button><button data-y>Set as default</button></div></div>`, "dl");
    sys().onclick = (e) => { if (e.target.closest("[data-y]")) done(!!L.$("input:checked", sys()).value); if (e.target.closest("[data-n]")) done(false); }; return r;
  }
  // After two refusals the phone stops showing its prompt, so the way left is its settings page.
  async function ask(k) { const p = PERMS[k], v = await (p.how === "home" ? home() : p.how === "page" || has(k) || no[k] >= 2 ? page(k) : prompt(k)); if (v) ok[k] = 1; else delete ok[k]; changed(); return v; }
  // Asked in context: says why first, then hands over to the phone. False when anything was refused.
  function need(keys, title) { keys = keys.filter((k) => !has(k)); if (!keys.length) return Promise.resolve(true); return new Promise((r) => L.ask(title, keys.map((k) => `<b>${PERMS[k].name}.</b> ${PERMS[k].why} ${PERMS[k].more || ""}`).join("<br><br>"), [["Continue", async () => { for (const k of keys) if (!await ask(k)) return r(false); r(true); }], ["Not now", () => r(false)]])); }
  // Turning something on in Settings that can't work yet asks there and then. A refusal puts the setting back.
  function wants(k, v, was) {
    const w = k === "badges" && v !== "Off" ? [["notif"], "Show badges?"] : k === "decoyNotif" && v ? [["notif"], "Hide notifications in decoy mode?"] : k === "sPeople" && v ? [["contacts"], "Find people in search?"] : k === "lockReach" && v === "Anywhere" ? [["usage", "overlay"], "Lock apps everywhere?"] : v === "Lock the phone" ? [["access"], "Lock the phone with a gesture?"] : null;
    if (w && w[0].some((x) => !has(x))) need(...w).then((y) => { if (!y) { L.set(k, was); L.toast("Not allowed, so it stays as it was"); } Settings.redraw(); });
  }

  // ---------- the setup ----------
  const LOOKS = ["Signature", "Thumb first", "Round and simple", "Soft squares", "Big and easy", "Quiet"], FEEL = ["Fluid", "Snappy", "Gentle", "Bouncy", "Playful", "Calm"], thumbs = {};
  const permStep = (k, title, text, art, extra) => ({ k, title, text, art, extra, main: () => has(k) ? "Next" : "Allow", go: async () => has(k) || await ask(k), note: () => has(k) ? `<p class="yes">${L.gl("circle-check")}Allowed</p>` : `<p class="mut">${PERMS[k].more}</p>` });
  const badges = () => `<div class="sart bd3">${[["messages", 3], ["mail", 12], ["reminders", 2]].map(([a, n], i) => `<span class="ico" style="--i:${i}">${L.iconSvg(a, true)}<b>${n}</b></span>`).join("")}</div>`;
  const STEPS = [
    { title: "Pick a look to start from", text: "You can change every part of it later.", body: () => `<div class="lks">${LOOKS.map((k) => { const o = { ...Settings.DEF, ...Settings.STYLES[k].set }; return `<button data-look="${k}" aria-pressed="${L.S.styleId === k}"><span style="background-image:url(${thumbs[k] || (thumbs[k] = Art.thumb(o.wallpaper))})">${["photos", "maps", "clock", "notes"].map((a) => Art.icon(Data.by[a], { ...o, tint: "#1d3d66", themeBg: "#dce8f7", acc: `hsl(${o.accentHue} 80% 45%)` })).join("")}</span>${k}</button>`; }).join("")}</div>${seg("theme", "Light or dark", ["System", "Light", "Dark"])}` },
    { title: "Choose how it moves", text: "Each animation has its own speed and style in Settings.", body: () => `<div class="sart mv"><i>${L.iconSvg("music", true)}</i></div><div class="pre">${FEEL.map((k) => `<button data-feel="${k}" class="${feel === k ? "on" : ""}" aria-pressed="${feel === k}">${k}</button>`).join("")}</div>${seg("library", "Where all your apps are", ["Both", "Swipe up", "Last page"])}` },
    permStep("notif", "Show what's waiting", "Badges need access to your notifications. The next screen is the phone's own settings. Turn on FluidLauncher there.", badges),
    permStep("contacts", "Find people in search", "Type a name to call or message someone.", () => `<div class="sart ppl">${["Maya Lindqvist", "Tomas Okafor"].map((n) => `<p><em>${n[0]}</em>${n}${L.gl("phone")}</p>`).join("")}</div>`),
    permStep("location", "Weather where you are", "Allow your rough location, or type a city instead.", () => `<div class="sart wt widget"><div class="w w-sky wS">${Data.WID.weather.html("S")}</div></div>`, () => has("location") ? "" : `<label class="nmf">City<input data-city value="${L.esc(city)}" maxlength="40" autocomplete="off" placeholder="Type a city"></label>`),
    { title: "Make it your home screen", text: "The phone asks which home app to use. Choose FluidLauncher. You can switch back in the phone's settings.", art: () => `<div class="sart hs">${pic()}</div>`, main: () => has("home") ? "Finish" : "Choose home app", go: async () => has("home") || await ask("home"), note: () => has("home") ? `<p class="yes">${L.gl("circle-check")}FluidLauncher is your home app</p>` : "" },
  ];
  const seg = (k, label, opts) => `<div class="sgx"><b id="sx-${k}">${label}</b><div role="group" aria-labelledby="sx-${k}">${opts.map((o) => `<button data-set="${k}" data-v="${o}" aria-pressed="${L.S[k] === o}">${o}</button>`).join("")}</div></div>`;
  let at = null, feel = "Fluid", busy = false;   // at: "hi", "bring", 0..5, "end"
  const NEXT = [["lock", "Lock private apps", "Ask for a PIN or fingerprint", "locks"], ["ghost", "Set up decoy mode", "A second PIN with an ordinary home screen", "decoy"], ["shield-check", "Check permissions", "See or change what you allowed", "perms"]];
  function view() {
    if (at === "hi") return { cls: "hi", html: `<div class="sart hs">${pic()}</div><h2>Welcome to FluidLauncher</h2><p>A smooth home screen you can change almost completely. Setup takes about a minute.</p>`, main: "Start", more: [["bring", "Bring my setup from another phone or a backup"]] };
    if (at === "bring") return { html: `<h2>Bring your setup over</h2><p>Your pages, folders, looks and gestures. PINs are never copied.</p><div class="grp"><button class="row nav" data-a="scan">${L.gl("qr-code")}<div class="rl"><span>My other phone</span><small>Scan the code it shows in Backup and import</small></div></button><label class="row nav">${L.gl("archive")}<div class="rl"><span>A backup file</span><small>Choose it from this phone</small></div><input type="file" accept=".json,.txt" data-file aria-label="Choose a backup file"></label></div><label class="nmf">Or paste a settings code, which has no pages or folders<textarea rows="3" spellcheck="false" data-code></textarea></label><p class="bad" role="alert"></p>`, main: "Use this code", skip: "Set up as new" };
    if (at === "end") return { cls: "hi", html: `<div class="sart hs">${pic()}</div><h2>You're ready</h2><p>${has("home") ? "Hold an empty spot to edit your home screen. Swipe up for all apps, or down to search." : "FluidLauncher isn't your home app yet. Open it from your apps, or choose it later in Settings, Permissions."}</p><h4>If you like</h4><div class="grp">${NEXT.map(([i, t, s, to]) => `<button class="row nav" data-open="${to}">${L.gl(i)}<div class="rl"><span>${t}</span><small>${s}</small></div>${L.gl("chevron-right")}</button>`).join("")}</div>`, main: "Go to my home screen" };
    const s = STEPS[at]; return { html: `${s.art ? s.art() : ""}<h2>${s.title}</h2><p>${s.text}</p>${s.body ? s.body() : ""}${s.extra ? s.extra() : ""}${s.note ? s.note() : ""}`, main: s.main ? s.main() : "Next", skip: s.go && !(at === 5 ? has("home") : has(s.k)) ? "Not now" : "" };
  }
  function draw(dir) {
    const e = el(), v = view(), n = typeof at === "number", old = L.$(".su", e), keep = !dir && old ? L.$(".sub", old).scrollTop : 0;
    const x = L.h(`<div class="su ${v.cls || ""}" role="dialog" aria-label="Setup"><header>${at === "hi" || at === "end" ? "<i></i>" : `<button class="bk" data-a="back" aria-label="Back">${L.gl("chevron-left")}</button>`}<div class="stp">${n ? `<span>Step ${at + 1} of ${STEPS.length}</span><div><i style="width:${(at + 1) / STEPS.length * 100}%"></i></div>` : ""}</div>${at === "end" ? "<i></i>" : `<button data-a="quit">Skip setup</button>`}</header><div class="sub sc"><div>${v.html}</div></div><footer><button class="try" data-a="main">${v.main}</button>${v.skip ? `<button class="ls" data-a="skip">${v.skip}</button>` : ""}${(v.more || []).map(([a, t]) => `<button class="ls" data-a="${a}">${t}</button>`).join("")}</footer></div>`);
    if (!dir || !old) { e.innerHTML = ""; e.append(x); L.$(".sub", x).scrollTop = keep; } else { L.$$(".su", e).slice(0, -1).forEach((o) => o.remove()); const st = Motion.style(cat), off = (d) => st === "Push" ? { transform: `translateX(${d * 100}%)` } : st === "Slide up" ? { transform: `translateY(${d > 0 ? 60 : 0}px)`, opacity: 0 } : st === "Zoom" ? { transform: `scale(${1 - d * .08})`, opacity: 0 } : { opacity: 0 }; e.append(x); old.style.pointerEvents = "none"; Motion.play(old, [{ transform: "none", opacity: 1 }, off(-dir)], cat, { fill: "forwards" }).onfinish = () => old.remove(); Motion.play(x, [off(dir), { transform: "none", opacity: 1 }], cat); }
    if (dir) L.$$(".sub>div>*", x).forEach((c, i) => Motion.play(c, [{ transform: "translateY(18px)", opacity: 0 }, { transform: "none", opacity: 1 }], "arrive", { delay: i * 45 * Motion.slow, fill: "backwards" }));
    x.onclick = click; x.onkeydown = (k) => { if (k.target.matches("input,textarea")) k.stopPropagation(); if (k.key === "Enter" && k.target.matches("[data-city]")) go(1); };
    const c = L.$("[data-city]", x), f = L.$("[data-file]", x); if (c) c.oninput = () => { city = c.value.trim(); L.$$(".w-sky .w-top span", x).forEach((y) => y.textContent = api.city); L.$('[data-a="main"]', x).textContent = city ? "Use this city" : "Allow"; }; if (f) f.onchange = async () => f.files[0] && take(await f.files[0].text());
    if (dir) L.$('[data-a="main"]', x).focus({ preventScroll: true });
  }
  const go = (d) => { const o = ["hi", 0, 1, 2, 3, 4, 5, "end"]; at = at === "bring" ? d > 0 ? 0 : "hi" : o[Math.max(0, o.indexOf(at) + d)]; draw(d); };
  function take(t) { let o; try { o = JSON.parse(t); } catch (e) {} const good = o && typeof o === "object" ? Object.fromEntries(Object.entries(o).filter(([k, v]) => k in Settings.DEF && typeof v === typeof Settings.DEF[k])) : {}; if (!Object.keys(good).length) { L.$(".bad", el()).textContent = "That isn't a FluidLauncher backup or settings code."; return; } Settings.assign(good); L.applyNow("all"); at = 2; draw(1); L.toast("Your setup is here"); }
  async function scan() { if (!has("camera") && !await ask("camera")) { L.$(".bad", el()).textContent = "Scanning needs the camera. You can use a file or a code instead."; return; } const b = L.h(`<div class="scn"><i></i><p>Point at the code on your other phone</p><button data-x>Cancel</button></div>`); el().append(b); let t = setTimeout(() => { b.remove(); if (at === "bring") take(JSON.stringify({ ...Settings.STYLES["Thumb first"].set, styleId: "Thumb first" })); }, 2400 * Motion.slow); L.$("[data-x]", b).onclick = () => { clearTimeout(t); b.remove(); }; }
  async function click(e) {
    const t = e.target.closest("button"); if (!t || busy) return; const d = t.dataset;
    if (d.look) { const S = L.S; Settings.assign({ textSize: S.textSize, ...Settings.STYLES[d.look].set, theme: S.theme, motion: S.motion, styleId: d.look }); feel = "Fluid"; L.applyNow("all"); bar(); return draw(); }
    if (d.set) { L.set(d.set, d.v); bar(); return draw(); }
    if (d.feel) { feel = d.feel; const p = Motion.PRESETS[feel]; L.S.anim = Object.fromEntries(Object.entries(p.styles || {}).map(([k, style]) => [k, { style }])); ["speed", "bounce", "size"].forEach((k) => L.set(k, p[k], true)); L.applyNow("all"); draw(); const b = L.$(".mv i", el()), w = b.parentNode.clientWidth / 2 - 50; Motion.play(b, [{ transform: `translateX(${-w}px)` }, { transform: `translateX(${w}px)` }], "page", { fill: "forwards" }).onfinish = () => b.isConnected && Motion.play(b, [{ transform: `translateX(${w}px)` }, { transform: "none" }], "page", { fill: "forwards" }); return; }
    if (d.open) { const to = d.open; end(true); return L.openSettings(to); }
    if (d.a === "back") return go(-1); if (d.a === "quit") return end(); if (d.a === "bring") { at = "bring"; return draw(1); } if (d.a === "skip") return go(1); if (d.a === "scan") return scan();
    if (d.a !== "main") return; if (at === "end") return end(); if (at === "bring") return take(L.$("[data-code]", el()).value); const s = STEPS[at];
    if (!s || !s.go || at === 4 && city && !has("location")) { if (at === 4) changed(); return go(1); } busy = true; const y = await s.go().valueOf(); busy = false; if (at == null) return; if (y) { draw(); const here = at; setTimeout(() => at === here && go(1), 550 * Motion.slow); } else draw();
  }
  // The clock and battery row stays readable on top, as over an app.
  const bar = () => { const d = L.dev.classList; d.toggle("in-app", at != null || !!L.topApp()); d.toggle("app-light", !d.contains("dark")); };
  function start(keep) { L.closeAll(); if (!keep) { ok = {}; no = {}; city = ""; changed(); } feel = "Fluid"; at = "hi"; busy = false; el().innerHTML = ""; el().classList.add("on"); bar(); draw(1); }
  function end(quiet) { const e = el(); if (at == null) return; at = null; bar(); const o = e.lastElementChild; e.classList.remove("on"); e.innerHTML = ""; if (quiet) return; e.classList.add("on"); e.append(o); o.style.pointerEvents = "none"; Motion.play(o, [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "scale(1.08)" }], cat, { fill: "forwards" }).onfinish = () => { if (at == null) { e.classList.remove("on"); e.innerHTML = ""; } }; L.goPage(0); L.arrive(0); }
  function stop() { if (settle) done(false); if (at != null) end(true); }
  function back() { if (settle) { const b = L.$("[data-n],[data-b]", sys()); b.click(); return true; } if (at == null) return false; const x = L.$(".scn [data-x]", el()); if (x) x.click(); else if (at === "end") end(); else if (at !== "hi") go(-1); return true; }

  // ---------- Settings, Permissions ----------
  function list(b) {
    const row = (k) => { const p = PERMS[k]; return `<button class="row nav" data-p="${k}"><i class="tile">${L.gl(p.icon)}</i><div class="rl"><span>${p.name}</span><small>${p.why}</small></div><em class="${has(k) ? "ok" : ""}">${has(k) ? "Allowed" : "Not yet"}</em></button>`; };
    b.innerHTML = `<p class="mut">Everything works without these except the part each one is for. Tap one to change it.</p><h4 class="gh">Asked during setup</h4><div class="grp">${["home", "notif", "contacts", "location"].map(row).join("")}</div><h4 class="gh">Asked only when you use them</h4><div class="grp">${["access", "usage", "overlay", "camera", "post", "install"].map(row).join("")}</div><p class="mut foot">FluidLauncher never asks for your photos, files, messages or microphone. When you pick a picture, the phone hands over just that one.</p>`;
    b.onclick = (e) => { const x = e.target.closest("[data-p]"); if (x) ask(x.dataset.p); };
  }
  const api = { has, ask, need, wants, start, stop, back, list, PERMS, get on() { return at != null; }, get at() { return at; }, get count() { return Object.keys(ok).length; }, get city() { return has("location") || !city ? "Harbor Point" : city; } };
  return api;
})();
