// FluidLauncher mockup: simple made-up screens, so opening an app looks like opening an app.
(function () {
  "use strict";
  const people = Data.people, row = (t, s, r, c) => `<li><i style="background:${c}"></i><div><b>${t}</b><span>${s}</span></div><em>${r}</em></li>`;
  const V = {
    list: (a, c) => `<ul>${[["Maya Lindqvist", "The cabin is booked for Friday", "9:12"], ["Tomas Okafor", "Bringing the drill back tonight", "8:40"], ["Priya Nair", "Loved the ridge photos!", "Yesterday"], ["Leo Marchetti", "New recipe, you have to try it", "Yesterday"], ["Sana Haddad", "See you at the station", "Friday"], ["Jonas Weber", "Game night at ours?", "Thursday"], ["Trail group", "Weather looks good for Sunday", "Wednesday"]].map((p, i) => row(...p, Art.PAL[(i * 3 + 1) % 13][0])).join("")}</ul>`,
    grid: () => `<div class="apg">${Array.from({ length: 24 }, (_, i) => `<i style="background:linear-gradient(${i * 47 % 360}deg,${Art.PAL[i * 5 % 13][0]},${Art.PAL[(i * 3 + 4) % 13][1]})"></i>`).join("")}</div>`,
    cards: (a, c) => `<div class="apk">${["Today", "This week", "Saved", "For later"].map((t, i) => `<div style="background:linear-gradient(150deg,${Art.PAL[(i * 4 + 2) % 13][0]},${Art.PAL[(i * 4 + 2) % 13][1]})"><b>${t}</b><span>${[12, 5, 31, 8][i]} items</span></div>`).join("")}</div>`,
    text: () => `<div class="apx">${[92, 98, 85, 95, 60, 0, 97, 90, 94, 72, 0, 96, 88, 40].map((w) => w ? `<i style="width:${w}%"></i>` : "<br>").join("")}</div>`,
    dark: () => `<div class="apd">${["Ridge walk", "Harbor lights", "Paper Lanterns", "Slow morning", "Long way home"].map((t, i) => `<div><i style="background:linear-gradient(140deg,${Art.PAL[(i * 3 + 7) % 13][0]},${Art.PAL[(i * 5 + 2) % 13][1]})"></i><b>${t}</b><span>${3 + i} min</span></div>`).join("")}</div>`,
  };
  window.AppScreens = (id) => { const a = Data.by[id], k = { messages: "list", mail: "list", phone: "list", contacts: "list", photos: "grid", camera: "grid", notes: "text", books: "text", browser: "text", music: "dark", podcasts: "dark", tv: "dark", clock: "dark", compass: "dark" }[id] || (a.cat === "Social" ? "list" : a.cat === "Photos and video" ? "grid" : a.cat === "Entertainment" ? "dark" : a.cat === "Information" ? "text" : "cards"); return `<div class="aps ${k === "dark" ? "dk" : ""}"><h1>${L.esc(L.nameOf(id))}</h1>${V[k](a)}<p class="apn">Sample screen. Swipe up from the bottom edge to go home.</p></div>`; };
})();
