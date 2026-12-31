// FluidLauncher mockup: tidying up the home screen. plan() works out a new layout and changes nothing; the page shows it.
(function () {
  "use strict";
  const LEVELS = [["Only gaps", "Closes gaps. Everything stays on its page, in the order it has now."], ["Light", "Things also move around on their own page, and an app may join a folder there that suits it."], ["Balanced", "Things may also go to a page close by. Apps that belong together find each other, and nearly empty pages are joined."], ["Thorough", "Every page after the first is put in order from front to back. Your folders stay, and apps you rarely use may go into them."], ["Fresh start", "Everything is placed again, as if you began today. Your folders stay, and so does what you keep under More options."]];
  const STYLES = { "Like now": "Follows the way you already sort things", "By type": "Similar apps side by side, no new folders", "Folders": "Similar apps go into folders", "Most used": "What you open most comes first", "Calm first page": "A few favorites at the bottom, the rest behind", "By color": "A rainbow of icons", "A to Z": "Sorted by name" };
  // What one page of distance costs. A move has to be worth more than that.
  const PRICE = [9, 9, .3, .1, 0], HABIT = [9, .6, .5, .25, 0];
  const TOP = (r) => r.sort((a, b) => a.p - b.p || a.o - b.o);

  /**
   * pages: for each page the cells {it, c, r, w, h} as they are now. x: cols, rows, cat(app), use(app) from 0 to 1, name(it), hue(app).
   * o: level 1 to 5, ways (what was picked, first counts most), gather (Automatic, Top, Bottom), keepWidgets, keepDock, keepFirst, folders (may make new ones).
   */
  function plan(pages, dock, x, o) {
    const L = o.level, price = PRICE[L - 1], habit = HABIT[L - 1], cap = x.cols * x.rows, few = o.rows > 0 && o.rows < x.rows, wide = o.widgets > 0 && !o.keepWidgets, bot = o.gather === "Bottom", up = bot && L >= 4 && !["By color", "A to Z"].includes(o.ways.find((k) => ["By type", "Most used", "By color", "A to Z"].includes(k))), much = few ? x.cols * o.rows : cap, log = { joined: [], made: [] };
    const cats = (f) => { const n = {}; f.items.forEach((a) => { const c = x.cat(a.app); n[c] = (n[c] || 0) + 1; }); return n; }, mainCat = (f) => { const n = Object.entries(cats(f)).sort((a, b) => b[1] - a[1])[0]; return n ? [n[0], n[1] / f.items.length] : ["", 0]; };
    let U = pages.flatMap((l, p) => l.slice().sort((a, b) => (up ? b.r - a.r : a.r - b.r) || a.c - b.c).map((c, o) => { const it = c.it.k === "folder" ? { ...c.it, items: c.it.items.slice() } : { ...c.it }; return { it, p, home: p, o, w: c.w, h: c.h, c0: c.c, r0: c.r, k: it.k }; }));
    const D = dock.map((it) => ({ ...it })), group = (u) => u.k === "app" ? x.cat(u.it.app) : mainCat(u.it)[0], use = (u) => u.k === "app" ? x.use(u.it.app) : u.k === "folder" ? Math.max(0, ...u.it.items.map((a) => x.use(a.app))) * .9 : 0;
    const loose = () => U.filter((u) => u.k === "app"), fold = () => U.filter((u) => u.k === "folder"), W0 = o.ways, has = (k) => W0.includes(k), keys = W0.filter((k) => ["By type", "Most used", "By color", "A to Z"].includes(k)), sorts = !keys.length || keys[0] === "By type", only = W0.length === 1;
    const folders = has("Folders") || only && has("Calm first page") || has("Like now") && fold().length > 0;
    const fits = (app, f) => { const c = x.cat(app); if (!c) return 0; const n = f.items.length, s = (cats(f)[c] || 0) / n; return Math.min(1, (s + (c && f.name.toLowerCase().includes(c.toLowerCase().split(" ")[0]) ? .35 : 0)) * (c === "Utilities" ? .7 : 1)); };

    // 1. Folders. An app joins one when it suits it well, isn't used much, and the folder isn't far.
    if (folders && L >= 2) {
      loose().filter((u) => !(o.keepFirst && u.p === 0 && L > 2)).forEach((u) => { const best = fold().map((f) => ({ f, s: fits(u.it.app, f.it) - Math.abs(f.p - u.p) * price - use(u) ** 3 * habit * 1.4 })).sort((a, b) => b.s - a.s)[0]; if (best && best.s > .55) { best.f.it.items.push({ ...u.it, cell: undefined }); log.joined.push([u.it.id, best.f.it.id]); U = U.filter((v) => v !== u); } });
      if (L === 5) { const seen = {}; TOP(fold()).forEach((f) => { const [c, s] = mainCat(f.it); if (s < .75) return; const g = seen[c]; if (g && c !== "Utilities") { f.it.items.forEach((a) => { g.it.items.push(a); log.joined.push([a.id, g.it.id]); }); log.joined.push([f.it.id, g.it.id]); U = U.filter((v) => v !== f); } else seen[c] = f; }); }
      const most = new Set(loose().sort((a, b) => use(b) - use(a)).slice(0, has("Folders") && L > 3 ? 4 : 8)), min = [99, 4, 4, 3, 3][L - 1];
      if (o.folders && (!has("Like now") || L > 2)) {
        const by = {}; loose().forEach((u) => { if (most.has(u) || o.keepFirst && u.p === 0 && L > 2 || L === 3 && u.p === 0 && has("Like now") || !x.cat(u.it.app)) return; const c = group(u) + (L === 2 ? "|" + u.p : ""); (by[c] = by[c] || []).push(u); });
        Object.entries(by).forEach(([c, l]) => { TOP(l); const mid = l[l.length >> 1].p; l = l.filter((u) => Math.abs(u.p - mid) * price < .5); if (l.length < min) return; const at = l.find((u) => u.p === mid), it = { id: "f-t" + c.replace(/\W/g, "") + mid, k: "folder", name: c.split("|")[0], items: l.sort((a, b) => use(b) - use(a)).map((u) => ({ ...u.it, cell: undefined })) }; U = U.filter((u) => !l.includes(u)); U.push({ it, p: at.p, o: at.o, w: 1, h: 1, c0: at.c0, r0: at.r0, k: "folder", fresh: 1 }); l.forEach((u) => log.joined.push([u.it.id, it.id])); log.made.push(it.name); });
      }
    }

    // 2. The dock only changes when it may.
    if (!o.keepDock && L >= 4 && D.length) {
      const apps = D.filter((i) => i.k === "app"), pool = [...apps.map((it) => ({ it, k: "app", d: 1 })), ...loose()].sort((a, b) => use(b) - use(a) + ((b.d || 0) - (a.d || 0)) * habit * .3).slice(0, apps.length), out = apps.filter((it) => !pool.some((u) => u.it === it)), inn = pool.filter((u) => !u.d);
      out.forEach((it, i) => { const u = inn[i]; U = U.filter((v) => v !== u); D[D.indexOf(it)] = { ...u.it, cell: undefined }; U.push({ ...u, it: { ...it }, k: "app" }); });
    }

    // 3. Which page. Near before far, and an app you use all the time needs a better reason to move.
    let n = Math.max(1, pages.length); const size = (u) => u.w * u.h, room = (p) => cap - U.filter((u) => u.p === p).reduce((a, u) => a + size(u), 0);
    // The most rows of icons on a page. What is too much goes on to a page right after it.
    const crowded = (l) => wide && !(o.keepFirst && l.some((u) => u.p === 0)) && l.filter((u) => u.k === "widget").length > o.widgets;
    const lastOf = (l) => crowded(l) ? l.splice(l.indexOf(l.filter((u) => u.k === "widget").sort((a, b) => b.o - a.o)[0]), 1)[0] : l.sort((a, b) => size(b) - size(a) || a.o - b.o).pop();
    if ((few || wide) && L < 4) for (let p = 0; p < n; p++) { const l = U.filter((u) => u.p === p), more = []; while (!place(l, true)) more.unshift(lastOf(l)); if (more.length) { U.forEach((u) => { if (u.p > p) { u.p++; u.home++; } }); more.forEach((u) => { u.p = p + 1; }); n++; } }
    if (L === 3) {
      if (sorts) { const share = {}, G = {}; loose().forEach((u) => { const g = group(u); (share[g] = share[g] || {})[u.p] = (share[g][u.p] || 0) + 1; G[g] = (G[g] || 0) + 1; });
        const go = loose().filter((u) => u.p > 0 || !o.keepFirst).map((u) => { const g = group(u), s = (p) => (share[g][p] || 0) / G[g]; let b = null; for (let q = 0; q < n; q++) if (q !== u.p) { const v = s(q) - s(u.p) - Math.abs(q - u.p) * price - use(u) * habit * (u.p ? .2 : 1); if (v > 0 && (!b || v > b.v)) b = { u, q, v }; } return b; }).filter(Boolean).sort((a, b) => b.v - a.v); go.forEach(({ u, q }) => { if (room(q) >= 1 && (!few || place(U.filter((v) => v.p === q).concat(u), true))) { u.p = q; u.o += 500; } }); }
    }
    function sorted(l) {
      const base = (u) => u.p * 5000 + u.o, by = (f) => l.slice().sort((a, b) => f(a) - f(b) || base(a) - base(b)); l = l.slice().sort((a, b) => base(a) - base(b));
      if (L === 1) return l; const out = [], G = {}; l.forEach((u) => (G[group(u)] = G[group(u)] || []).push(u)); let gs = Object.values(G); if (L === 5 || up) gs.sort((a, b) => b.reduce((s, u) => s + use(u), 0) / b.length - a.reduce((s, u) => s + use(u), 0) / a.length);
      if (!keys.length || only && keys[0] === "By type") gs.forEach((g) => { if (L > 3) g.sort((a, b) => use(b) - use(a)); out.push(...g); });
      else {
        // The first way sorts roughly, and the next ones sort inside of that. The last one is exact.
        const no = new Map(gs.flatMap((g, i) => g.map((u) => [u, i]))), rough = { "By type": (u) => no.get(u), "Most used": (u) => -Math.min(3, Math.floor(use(u) * 4)), "By color": (u) => u.k === "app" ? Math.min(9, x.hue(u.it.app) / 60 | 0) : 99, "A to Z": (u) => x.name(u.it).toLowerCase()[0] || "" }, fine = { "By type": rough["By type"], "Most used": (u) => -use(u), "By color": (u) => u.k === "app" ? x.hue(u.it.app) : 999, "A to Z": (u) => x.name(u.it).toLowerCase() };
        const f = keys.map((k, i) => (i < keys.length - 1 ? rough : fine)[k]); out.push(...l.sort((a, b) => { for (const g of f) { const p = g(a), q = g(b), d = typeof p === "string" ? p.localeCompare(q) : p - q; if (d) return d; } return base(a) - base(b); }));
      }
      if (has("Folders") || has("Calm first page")) out.sort((a, b) => ((a.k === "folder") !== up ? 0 : 1) - ((b.k === "folder") !== up ? 0 : 1)); return out;
    }
    if (L >= 4) {
      const first = o.keepFirst || L === 4 && !has("Calm first page") ? 1 : 0; if (wide) for (let q = 0; q < n; q++) { const l = U.filter((u) => u.p === q); while (crowded(l)) { const u = lastOf(l); u.p = q + 1; u.o -= 1000; n = Math.max(n, q + 2); } } if (few && first) { const l = U.filter((u) => u.p === 0); while (!place(l, true)) { const u = lastOf(l); u.p = 1; u.o -= 1000; } } let W = U.filter((u) => u.k === "widget" || u.p < first), rest = sorted(U.filter((u) => !W.includes(u)));
      if (has("Calm first page") && !first) { const k = x.cols, top = rest.filter((u) => u.k === "app").sort((a, b) => use(b) - use(a)).slice(0, k); top.forEach((u) => { u.p = 0; u.o = 0; }); W = W.concat(top); rest = rest.filter((u) => !top.includes(u)); }
      let p = has("Calm first page") ? 1 : first; const at = (q) => W.filter((u) => u.p === q); W.forEach((u) => { if (u.p >= first && u.k === "widget" && !o.keepWidgets && !has("Calm first page")) return; }); let left = cap - at(p).reduce((a, u) => a + size(u), 0);
      let here = []; rest.forEach((u, i) => { u.o = 10 + i; while (left < size(u) || few && !place(at(p).concat(here, u), true)) { p++; here = []; left = cap - at(p).reduce((a, v) => a + size(v), 0); } u.p = p; here.push(u); left -= size(u); }); n = Math.max(n, p + 1);
    }

    // Nearly empty pages are joined with the one before.
    if (L >= 3) for (let p = n - 1; p > 0; p--) { const l = U.filter((u) => u.p === p), s = l.reduce((a, u) => a + size(u), 0); if (!s || s > much * .5 || o.keepWidgets && l.some((u) => u.k === "widget")) continue; for (let q = p - 1; q >= (o.keepFirst || has("Calm first page") || L === 4 ? 1 : 0); q--) if (room(q) >= s && place(U.filter((u) => u.p === q).concat(l), true)) { l.forEach((u) => { u.p = q; u.o += 1000; }); break; } }

    // 4. Where on the page. At a light touch icons only trade places, and only when that brings similar ones together by more than the way costs.
    function settle(l, at) {
      if (L < 2 || L > 3 || !(sorts || keys[0] === "Most used")) return sorted(l);
      const a = l.slice().sort((u, v) => u.p * 5000 + u.o - v.p * 5000 - v.o), home = new Map(a.map((u, i) => [u, i])), cost = L === 2 ? .5 : .24, far = (u, i) => { const h = at[home.get(u)]; return Math.hypot(at[i][0] - h[0], at[i][1] - h[1]) * cost * (.7 + use(u) * .6); };
      const like = a.map((_, i) => a.map((_, j) => { const dc = Math.abs(at[i][0] - at[j][0]), dr = Math.abs(at[i][1] - at[j][1]); return dc + dr === 1 ? (dr ? .7 : 1) : 0; })), near = (i, u, v, j) => { let s = 0; for (let k = 0; k < a.length; k++) if (like[i][k]) { const w = k === j ? v : a[k]; if (w !== u && group(w) === group(u)) s += like[i][k]; } return s; };
      const worth = (u, i, v, j) => keys[0] === "Most used" ? use(u) * (bot ? i + 1 : a.length - i) * .35 : near(i, u, v, j);
      for (let t = 0; t < 60; t++) { let b = null; for (let i = 0; i < a.length; i++) for (let j = i + 1; j < a.length; j++) { const u = a[i], v = a[j], g = worth(u, j, v, i) + worth(v, i, u, j) - worth(u, i, v, j) - worth(v, j, u, i) - (far(u, j) + far(v, i) - far(u, i) - far(v, j)); if (g > .05 && (!b || g > b.g)) b = { i, j, g }; } if (!b) break; [a[b.i], a[b.j]] = [a[b.j], a[b.i]]; }
      return a;
    }
    function place(l, test) {
      if (crowded(l)) return null;
      const used = new Set(), out = [], free = (c, r, w, h) => { if (c < 0 || r < 0 || c + w > x.cols || r + h > x.rows) return false; for (let j = r; j < r + h; j++) for (let i = c; i < c + w; i++) if (used.has(j * 100 + i)) return false; return true; }, put = (u, c, r) => { for (let j = r; j < r + u.h; j++) for (let i = c; i < c + u.w; i++) used.add(j * 100 + i); out.push({ it: u.it, c, r, w: u.w, h: u.h, fresh: u.fresh }); };
      const big = l.filter((u) => size(u) > 1), low = o.gather === "Bottom" || o.gather === "Automatic" && has("Calm first page"), later = []; big.filter((u) => u.k === "widget").sort((a, b) => a.o - b.o).forEach((u) => { if ((o.keepWidgets || L < 3) && u.r0 != null && u.p === u.home && free(u.c0, u.r0, u.w, u.h)) put(u, u.c0, u.r0); else later.push(u); });
      for (const u of later.concat(big.filter((u) => u.k !== "widget"))) { let ok = false; for (let r = 0; r < x.rows && !ok; r++) for (let c = 0; c < x.cols && !ok; c++) if (free(c, r, u.w, u.h)) { put(u, c, r); ok = true; } if (!ok) return null; }
      const small = l.filter((u) => size(u) === 1); let cells = []; for (let r = 0; r < x.rows; r++) for (let c = 0; c < x.cols; c++) if (free(c, r, 1, 1)) cells.push([c, r]); if (few && !(o.keepFirst && l.some((u) => u.p === 0))) { const rs = [...new Set(cells.map((c) => c[1]))], ok = low ? rs.slice(-o.rows) : rs.slice(0, o.rows); cells = cells.filter((c) => ok.includes(c[1])); } if (cells.length < small.length) return null; if (test) return out;
      let from = 0; if (low) { let r = x.rows - 1; while (r > 0 && cells.filter((c) => c[1] >= r).length < small.length) r--; from = cells.findIndex((c) => c[1] >= r); }
      const at = up ? cells.slice(from).sort((a, b) => b[1] - a[1] || a[0] - b[0]).slice(0, small.length) : !low || !small.length ? cells.slice(from, from + small.length) : (() => { const pool = cells.slice(from), top = pool.filter((c) => c[1] === pool[0][1]).length; return pool.slice(0, top - (pool.length - small.length)).concat(pool.slice(top)); })(); settle(small, at).forEach((u, i) => put(u, at[i][0], at[i][1])); return out;
    }
    const out = []; for (let p = 0; p < n; p++) { const l = U.filter((u) => u.p === p); let r = place(l); if (r) { out.push(r); continue; }
      // Doesn't fit in that shape: what is last goes on to a page of its own, so nothing is ever cut off.
      const more = []; while (!r && l.length) { more.unshift(lastOf(l)); r = place(l); } out.push(r || []); more.forEach((u) => { u.p = n; }); n++; }
    const done = out.filter((l) => l.length), was = {}; pages.forEach((l, p) => l.forEach((c) => was[c.it.id] = `${p}.${c.c}.${c.r}`)); let moved = 0; done.forEach((l, p) => l.forEach((c) => { if (!c.fresh && was[c.it.id] !== `${p}.${c.c}.${c.r}`) moved++; }));
    const swapped = D.filter((it, i) => it.id !== dock[i].id).length; return { pages: done.length ? done : [[]], dock: D, moved: moved + log.joined.filter((j) => was[j[0]]).length, swapped, joined: log.joined, made: log.made, before: pages.filter((l) => l.length).length, after: done.length };
  }

  // ---------- the page in Settings ----------
  const S = () => L.S; let last = null;
  const opts = () => ({ level: S().tidyLevel, ways: S().tidyWays, gather: S().tidyGather, keepWidgets: S().tidyWidgets, keepDock: S().tidyDock, keepFirst: S().tidyFirst, folders: S().tidyFolders, rows: S().tidyRows, widgets: S().tidyWids });
  const hues = {}, hue = (id) => { if (hues[id] != null) return hues[id]; const c = ((a) => (a.art ? Art.ART[a.art] : Art.PAL[a.pal])[0])(Data.by[id]), v = parseInt(c.slice(1), 16), r = v >> 16, g = v >> 8 & 255, b = v & 255, mx = Math.max(r, g, b), d = mx - Math.min(r, g, b); return hues[id] = d < 30 ? 400 + mx : ((mx === r ? (g - b) / d + 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4) * 60) % 360; };
  function make() { const now = L.cells(), ids = L.visible().slice().sort((a, b) => a.used - b.used).map((a) => a.id), rank = Object.fromEntries(ids.map((id, i) => [id, i / Math.max(1, ids.length - 1)])); return { now, plan: plan(now, L.H.dock, { cols: L.G.cols, rows: L.G.rows, cat: (id) => Data.by[id].cat, use: (id) => rank[id] || 0, name: (it) => it.k === "folder" ? it.name : L.nameOf(it.app), hue }, opts()) }; }
  const few = (n, one, more) => `${n} ${n === 1 ? one : more}`;
  function words(p) { const l = []; if (p.moved + p.swapped) l.push(few(p.moved + p.swapped, "thing moves", "things move")); if (p.made.length) l.push(p.made.length < 3 ? `new ${p.made.length > 1 ? "folders" : "folder"} ${p.made.join(" and ")}` : `${p.made.length} new folders`); if (p.after < p.before) l.push(`${few(p.before - p.after, "page", "pages")} less`); if (p.after > p.before) l.push(`${few(p.after - p.before, "page", "pages")} more`); return l.length ? l.join(", ") : "Already tidy at this step. Nothing would move."; }
  // A plain list to tick. The order in which they count is fixed. Nothing ticked means "Like now".
  const DO = [["By type", "Group similar apps together", "Games next to games, music next to music"], ["Folders", "Put similar apps in folders", ""], ["Calm first page", "Only favorites on the first page", ""], ["Most used", "Most used apps first", ""], ["By color", "Sort by color", ""], ["A to Z", "Sort by name", ""]];
  const pick = (k) => { const l = S().tidyWays, n = DO.map((x) => x[0]).filter((x) => (x === k) !== l.includes(x)); L.set("tidyWays", n.length ? n : ["Like now"], true); };

  // ---------- what apps are for ----------
  let held = null; const ICON = { Social: "message-circle", Productivity: "briefcase", Entertainment: "music", "Photos and video": "image", Games: "gamepad-2", Utilities: "wrench", "IT tools": "server", Travel: "map", "Health and fitness": "activity", "Books and news": "book-open", Information: "info", Finance: "wallet", Shopping: "tag", "": "circle-help" };
  function groups(b) {
    const cats = Data.categories.filter((c) => c !== "Suggestions" && c !== "Recently added"), apps = L.visible(), e = L.esc, open = held && Data.by[held], sec = (c) => { const l = apps.filter((a) => a.cat === c); return !l.length && (!c || ICON[c] || Locks.decoy) ? "" : `<h4 class="gh">${L.gl(ICON[c] || "tag")} ${c || "Not in a group"} <span>${l.length}</span></h4><div class="grp"><div class="gpa">${l.slice(0, 60).map((a) => `<button data-a="${a.id}" class="${held === a.id ? "on" : ""}" aria-pressed="${held === a.id}"><span class="ico">${L.iconSvg(a.id)}</span><small>${e(L.nameOf(a.id))}</small></button>`).join("") || `<p class="mut">Empty. Tap an app, then this group.</p>`}</div></div>`; };
    b.innerHTML = `<p class="mut">Tap an app to move it to another group.</p>${["", ...cats.filter(Boolean)].map(sec).join("")}
      ${open ? `<div class="tdg gpm"><p>Move ${e(L.nameOf(held))} to</p><div class="seg wrap">${cats.filter((c) => !Locks.decoy || ICON[c] || apps.some((a) => a.cat === c)).map((c) => `<button data-c="${e(c)}" class="${open.cat === c ? "on" : ""}">${c || "No group"}</button>`).join("")}<button data-new>${L.gl("plus")} New group</button></div></div>` : ""}`;
    b.onclick = (x) => { const q = (k) => { const r = x.target.closest(`[data-${k}]`); return r ? r.dataset[k] : null; }; let v; const y = b.scrollTop; if ((v = q("a")) != null) { held = held === v ? null : v; Settings.redraw(); return; }
      const put = (c) => { const a = Data.by[held], was = a.cat, n = L.nameOf(held); a.cat = c; held = null; L.applyNow("all"); Settings.redraw(); L.toast(c ? `${n} is in ${c} now` : `${n} belongs to no group now`, () => { a.cat = was; L.applyNow("all"); Settings.redraw(); }); };
      if ((v = q("c")) != null) return put(v); if (q("new") != null) { const s = L.$(".gpm", b); s.innerHTML = `<p>Name the new group</p><div class="btns"><input maxlength="24" aria-label="Name of the new group" autocomplete="off"><button data-ok>Add</button></div>`; const i = L.$("input", s), ok = () => { const n = i.value.trim(); if (!n) return i.focus(); if (!Data.categories.includes(n)) Data.categories.splice(-1, 0, n); put(n); }; i.focus(); i.onkeydown = (k) => { k.stopPropagation(); if (k.key === "Enter") ok(); }; L.$("[data-ok]", s).onclick = (k) => { k.stopPropagation(); ok(); }; } };
  }

  function page(b, d, rows, rowHtml, wire) {
    if (L.S.lockLayout) { b.innerHTML = `<div class="hero"><i class="tile">${L.gl("lock")}</i><h3>The layout is locked</h3><p>Unlock it in Home screen to tidy up.</p></div>`; return; }
    if (!L.H.pages.some((p) => p.length)) { b.innerHTML = `<div class="hero"><i class="tile">${L.gl("wand-sparkles")}</i><h3>Nothing to tidy up yet</h3><p>Put some apps on your home screen first.</p></div>`; return; }
    const lv = () => S().tidyLevel; b.classList.add("tdb");
    b.innerHTML = `<div class="tdv"><div class="tds sc"><div class="tdc"></div></div><div class="seg tdw"><button data-w="0">Now</button><button data-w="1" class="on">Tidied up</button></div></div>
      <div class="grp"><div class="row col"><div class="rh"><div class="rl"><span>How much to change</span></div><output></output></div><div class="tdl"><input type="range" id="td-l" min="1" max="5" step="1" value="${lv()}" aria-label="How much to change"><p aria-hidden="true"><span>A little</span><span>A lot</span></p></div><small class="tdh"></small></div></div>
      <h4 class="gh">Each page</h4><div class="grp"><div class="row col"><div class="rh"><div class="rl"><span>Most icon rows</span></div><output class="tdr"></output></div><div class="tdl"><input type="range" id="td-r" min="1" max="${L.G.rows}" step="1" value="${S().tidyRows || L.G.rows}" aria-label="Most icon rows"></div><small class="tdrh">The rest goes on to another page. Widgets and large folders don't count.</small></div>
        <div class="row col"><div class="rh"><div class="rl"><span>Most widgets</span></div><output class="tdw2"></output></div><div class="tdl"><input type="range" id="td-w" min="1" max="5" step="1" aria-label="Most widgets"></div><small class="tdwh">The others go on to another page.</small></div>
        <div class="row col"><div class="rh"><div class="rl"><span>Icons gather</span></div></div><div class="seg">${["Automatic", "Top", "Bottom"].map((k) => `<button data-ga="${k}">${k}</button>`).join("")}</div><small class="tdgh"></small></div></div>
      <h4 class="gh">What to do</h4><div class="grp">${DO.map(([k, t, h]) => `<label class="row"><div class="rl"><span>${t}</span>${h ? `<small>${h}</small>` : ""}</div><input type="checkbox" class="tck" data-y="${k}"></label>`).join("")}</div>
      <div class="grp"><button class="row nav" data-to="tidymore"><i class="tile">${L.gl("sliders-horizontal")}</i><div class="rl"><span>More options</span><small>App groups, and what stays where it is</small></div>${L.gl("chevron-right")}</button></div>
      <div class="tdg"><p role="status"></p><div class="btns">${L.R.tidied ? `<button data-back>Undo last tidy up</button>` : ""}<button class="go" data-go>Tidy up</button></div></div>`;
    wire(b, rows); const base = b.onclick; let after = true, cur = make(), first = true; const box = L.$(".tdc", b), els = new Map();
    const M = { w: 0, cw: 0, ch: 0 };
    function show() {
      const { now, plan: p } = cur, P = after ? p.pages : now, W = L.$(".tds", b).clientWidth || 340, cw = Math.min(30, (W * .4) / L.G.cols), ch = cw * 1.12; Object.assign(M, { w: cw * L.G.cols + 14, cw, ch }); const hh = ch * L.G.rows + 14, many = Math.max(now.length, p.pages.length); box.style.width = many * (M.w + 10) + "px"; box.style.height = hh + "px";
      while (box.querySelectorAll(".tdp").length < many) box.insertAdjacentHTML("afterbegin", `<div class="tdp"></div>`); L.$$(".tdp", box).forEach((e, i) => { e.style.cssText = `width:${M.w}px;height:${hh}px;transform:translateX(${i * (M.w + 10)}px)`; e.classList.toggle("off", i >= P.length); });
      const on = new Set(), into = Object.fromEntries(p.joined), pos = {}; P.forEach((l, i) => l.forEach((c) => pos[c.it.id] = [i, c]));
      const put = (id, it, i, c, r, w, h, hide) => { let e = els.get(id); const key = it.k === "folder" ? it.items.map((a) => a.app).join() : ""; if (!e) { e = document.createElement("i"); e.className = "tdi " + it.k; box.append(e); els.set(id, e); e.style.transition = "none"; } if (e._k !== key) { e._k = key; e.innerHTML = it.k === "app" ? L.iconSvg(it.app, true) : it.k === "folder" ? `<span class="tff">${L.folderArt(it)}</span>` : `<span class="wg ${Data.WID[it.w[it.at]].cls}">${L.gl(Data.WID[it.w[it.at]].icon)}</span>`; }
        e.style.width = w * cw + "px"; e.style.height = h * (it.k === "widget" ? ch : cw) + "px"; e.style.setProperty("--ic", cw * .82 + "px"); e.style.transform = `translate(${i * (M.w + 10) + 7 + c * cw}px,${7 + r * ch}px) scale(${hide ? .2 : 1})`; e.style.opacity = hide ? 0 : 1; if (e.style.transition === "none") { e.offsetWidth; e.style.transition = ""; } on.add(id); };
      now.forEach((l, i) => l.forEach((c) => { const q = pos[c.it.id]; if (q) return put(c.it.id, q[1].it, q[0], q[1].c, q[1].r, q[1].w, q[1].h); const f = pos[into[c.it.id]]; if (f) put(c.it.id, c.it, f[0], f[1].c, f[1].r, c.w, c.h, true); else put(c.it.id, c.it, i, c.c, c.r, c.w, c.h, true); }));
      p.pages.forEach((l, i) => l.forEach((c) => { if (!on.has(c.it.id)) put(c.it.id, c.it, i, c.c, c.r, c.w, c.h, !after); })); els.forEach((e, id) => { if (!on.has(id)) e.style.opacity = 0; });
      const rn = S().tidyRows, rt = rn > 0 && rn < L.G.rows ? String(rn) : "As many as fit"; L.$(".tdr", b).textContent = rt; L.$("#td-r", b).setAttribute("aria-valuetext", rt); L.$(".tdrh", b).style.display = rt.length > 2 ? "none" : ""; const wn = S().tidyWidgets ? 0 : S().tidyWids, wt = wn > 0 ? String(wn) : "No limit"; L.$(".tdw2", b).textContent = wt; L.$("#td-w", b).value = wn || 5; L.$("#td-w", b).setAttribute("aria-valuetext", wt); L.$(".tdwh", b).style.display = wn ? "" : "none"; const ga = S().tidyGather; L.$$("[data-ga]", b).forEach((q) => { q.classList.toggle("on", q.dataset.ga === ga); q.setAttribute("aria-pressed", q.dataset.ga === ga); }); L.$(".tdgh", b).textContent = ga !== "Bottom" ? "" : lv() < 4 ? "Icons move down where a page has room. From Thorough on, the ones you use most also go lowest." : "The apps you use most go lowest, close to your thumb. Sorting by color or name keeps its own order.";
      const x = LEVELS[lv() - 1]; L.$("output", b).textContent = x[0]; L.$(".tdh", b).textContent = x[1]; L.$("#td-l", b).setAttribute("aria-valuetext", x[0]); L.$$("[data-y]", b).forEach((e) => e.checked = S().tidyWays.includes(e.dataset.y)); L.$$("[data-w]", b).forEach((e) => { e.classList.toggle("on", !!+e.dataset.w === after); e.setAttribute("aria-pressed", !!+e.dataset.w === after); });
      const t = words(p); L.$(".tdg p", b).textContent = t[0].toUpperCase() + t.slice(1); L.$("[data-go]", b).disabled = !(p.moved + p.swapped + p.made.length); first = false;
    }
    const again = () => { cur = make(); after = true; show(); }; b._again = again;
    L.$("#td-l", b).oninput = (e) => { L.set("tidyLevel", +e.target.value, true); again(); };
    L.$("#td-w", b).oninput = (e) => { const v = +e.target.value; L.set("tidyWids", v < 5 ? v : 0, true); if (v < 5) L.set("tidyWidgets", false, true); again(); };
    L.$$("[data-ga]", b).forEach((x) => x.onclick = (e) => { e.stopPropagation(); L.set("tidyGather", x.dataset.ga, true); again(); });
    L.$("#td-r", b).oninput = (e) => { const v = +e.target.value; L.set("tidyRows", v < L.G.rows ? v : 0, true); again(); };
    b.onchange = (e) => { if (e.target.dataset.y) { pick(e.target.dataset.y); again(); } };
    b.onclick = (e) => { const q = (s) => e.target.closest(s), w = q("[data-w]"); if (w) { after = !!+w.dataset.w; return show(); } if (q("[data-go]")) return L.tidyUp(cur.plan); if (q("[data-back]")) return L.tidyBack(); base(e); };
    show(); requestAnimationFrame(show);
  }
  /** The tidied up pages, above the options that change them. */
  function peek(p) {
    if (L.S.lockLayout || !L.H.pages.some((q) => q.length)) { p.style.display = "none"; return; } const { plan: q } = make(), cw = Math.min(24, (p.clientWidth || 340) * .34 / L.G.cols), ch = cw * 1.12, w = cw * L.G.cols + 14, hh = ch * L.G.rows + 14; p.className = "pv tpk"; const t = words(q);
    p.innerHTML = `<div class="tds sc"><div class="tdc" style="width:${q.pages.length * (w + 10) - 10}px;height:${hh}px">${q.pages.map((l, i) => `<div class="tdp" style="width:${w}px;height:${hh}px;transform:translateX(${i * (w + 10)}px)"></div>` + l.map(({ it, c, r, w: a, h: b }) => `<i class="tdi ${it.k}" style="width:${a * cw}px;height:${b * (it.k === "widget" ? ch : cw)}px;--ic:${cw * .82}px;transform:translate(${i * (w + 10) + 7 + c * cw}px,${7 + r * ch}px)">${it.k === "app" ? L.iconSvg(it.app, true) : it.k === "folder" ? `<span class="tff">${L.folderArt(it)}</span>` : `<span class="wg ${Data.WID[it.w[it.at]].cls}">${L.gl(Data.WID[it.w[it.at]].icon)}</span>`}</i>`).join("")).join("")}</div></div><p>${t[0].toUpperCase() + t.slice(1)}</p>`;
  }
  window.Tidy = { peek, plan, LEVELS, STYLES, page, groups, make, words };
})();
