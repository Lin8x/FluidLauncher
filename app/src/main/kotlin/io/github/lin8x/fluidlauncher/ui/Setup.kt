package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.delay
import kotlin.math.min

/** The first run: a look, a feel, and the few permissions that are worth having. Every step can be skipped. */
object Setup {
    private val L = Launcher
    val ORDER = listOf("hi", "0", "1", "2", "3", "4", "5", "end")
    /** 1 when the last move went forward, -1 when it went back. */
    var dir = 1; private set
    var feel by mutableStateOf("Fluid"); var city by mutableStateOf(""); var busy by mutableStateOf(false)
    val end = UiSpring(1f)
    /** True once a home screen was brought over, so nothing here changes its grid. */
    val moved get() = Store.memo["moved"] != null; var look by mutableStateOf("")
    /** How far the bar at the top is, from 0 to 1. */
    val bar = UiSpring(0f)

    /** Matches for a typed city, and the place the phone found by itself. */
    var found by mutableStateOf<List<Weather.Place>>(emptyList()); var here by mutableStateOf<Weather.Place?>(null)
    /** Looking for the place now, or it couldn't be found. */
    var seeking by mutableStateOf(false); var lost by mutableStateOf(false); var typed by mutableStateOf(false)
    fun seek(c: android.content.Context) { if (seeking) return; seeking = true; lost = false; Weather.locate(c) { seeking = false; here = it; lost = it == null } }

    /** Carries on where setup was: choosing the home app opens a new window, and Android may close the launcher in between. */
    fun resume() {
        val at = L.setup?.takeIf { end.to != 0f } ?: Store.memo["setupAt"]?.takeIf { it in ORDER || it == "bring" }; if (at == null || at == "hi") return start()
        if (L.setup == null) { start(); bar.set(((at.toIntOrNull() ?: 5) + 1) / 6f) }; busy = false; to(if (at == "5" && Apps.isHome()) "end" else at, 1)
    }
    fun start(again: Boolean = false) { if (again) L.closeAll(); feel = presetName() ?: ""; city = ""; found = emptyList(); here = null; lost = false; typed = false; busy = false; dir = 1; end.set(1f); bar.set(0f); L.setup = "hi" }
    fun to(at: String, d: Int) { dir = d; busy = false; L.act?.hideKeys(); L.setup = at; Store.remember("setupAt", at) }
    fun go(d: Int) { val at = L.setup ?: return; if (at == "bring") return to(if (d > 0) "0" else "hi", d); if (at == "hi" && d > 0 && others().isNotEmpty()) return to("bring", d); to(ORDER[(ORDER.indexOf(at) + d).coerceIn(0, ORDER.lastIndex)], d) }
    /** Other home screens on this phone, the one in use first, that can be copied. */
    fun others() = L.act?.let { Copier.launchers(it) }.orEmpty()
    fun finish(then: (() -> Unit)? = null) {
        if (L.setup == null || end.to == 0f) return; Store.remember("setup", "1"); Store.remember("setupAt", null); Store.remember("moved", null); L.act?.hideKeys(); L.goPage(0); if (then != null) { L.setup = null; return then() }
        end.go(0f, mv("nav").calm(1.0)) { L.setup = null }; L.arrive(); L.act?.settled()
    }
    fun back(): Boolean { when (L.setup) { null -> return false; "end" -> finish(); "hi" -> {}; else -> go(-1) }; return true }
}

private val L = Launcher
private val LOOKS = listOf("Signature", "Thumb first", "Round and simple", "Soft squares", "Big and easy", "Quiet")
private val FEEL = listOf("Fluid", "Snappy", "Gentle", "Bouncy", "Playful", "Calm")

@Composable fun SetupView() {
    val at = L.setup ?: return; val pages = remember { mutableStateListOf<Pair<String, UiSpring>>() }
    LaunchedEffect(at) { if (pages.lastOrNull()?.first == at) return@LaunchedEffect; val p = UiSpring(0f); if (pages.isEmpty()) p.set(1f); while (pages.size > 1) pages.removeAt(0); pages += at to p; p.go(1f, mv("nav").calm(1.0)) { while (pages.size > 1 && pages[0].second !== p) pages.removeAt(0) } }
    LaunchedEffect(at) { at.toIntOrNull()?.let { Setup.bar.go((it + 1) / 6f, "nav") } }
    Box(Modifier.fillMaxSize().block().graphicsLayer { val e = Setup.end.x; alpha = e.coerceIn(0f, 1f); scaleX = 1.08f - .08f * e; scaleY = scaleX }.background(Pal.g).semantics { paneTitle = t("Setup") }) {
        val top = pages.lastOrNull()?.second
        for ((id, p) in pages.toList()) key(id) { Box(Modifier.fillMaxSize().graphicsLayer { val d = Setup.dir; val q = if (p === top) (1 - p.x) * d else -(top?.x ?: 0f) * d; if (q != 0f) when (st("nav")) { "Push" -> translationX = q * size.width; "Slide up" -> { translationY = if (q > 0) q * 60 * density else 0f; alpha = (1 - kotlin.math.abs(q)).coerceIn(0f, 1f) }; "Zoom" -> { scaleX = 1 - q * .08f; scaleY = scaleX; alpha = (1 - kotlin.math.abs(q)).coerceIn(0f, 1f) }; else -> alpha = (1 - kotlin.math.abs(q)).coerceIn(0f, 1f) } }) { Step(id) } }
    }
}

/** Rises into place and fades in, a moment after the thing before it. */
@Composable private fun Modifier.rise(i: Int): Modifier { val s = rememberIn("arrive", 90 + i * 65); return graphicsLayer { val v = s.x; alpha = (v * 1.3f).coerceIn(0f, 1f); translationY = (1 - v) * 34 * density } }
/** Grows from nothing, with a little bounce. */
@Composable private fun Modifier.pop(i: Int): Modifier { val s = rememberIn("arrive", 90 + i * 65); return graphicsLayer { val v = s.x; alpha = (v * 2).coerceIn(0f, 1f); scaleX = (.3f + .7f * v).coerceAtLeast(0f); scaleY = scaleX } }
/** Puts [i]-th on the page. */
@Composable private fun Rise(i: Int, c: @Composable () -> Unit) = Box(Modifier.rise(i), Alignment.Center) { c() }

/** The app icon: it lands, sends out a ring or a burst of dots, and then floats for a while. */
@Composable private fun Hero(size: Float, party: Boolean = false) {
    val land = rememberIn("arrive"); val out = rememberIn("arrive", 260); val acc = Pal.acc; val bob = remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) {
        // It comes to rest by itself, so a page left open costs nothing.
        var t = 0.0; if (!Theme.still) Ticker.loop("hero") { dt -> t += dt; bob.floatValue = (kotlin.math.sin(t * 2.1) * ((t - .5) / 1.2).coerceIn(0.0, 1.0) * ((16 - t) / 3).coerceIn(0.0, 1.0)).toFloat(); if (t > 16) Ticker.loop("hero", null) }
        onDispose { Ticker.loop("hero", null) }
    }
    Box(Modifier.padding(vertical = 10.dp).size(size.dp).drawBehind {
        val v = out.x.coerceIn(0f, 1f); if (v <= 0f || v >= 1f) return@drawBehind; val r = this.size.width
        if (party) for (k in 0 until 18) { val a = k * 2 * Math.PI / 18; val far = r * (.4f + (if (k % 2 == 0) .85f else .6f) * v); drawCircle(DOTS[k % DOTS.size], (if (k % 3 == 0) 5.5f else 4f) * density * (1 - v * .5f), center + androidx.compose.ui.geometry.Offset((kotlin.math.cos(a) * far).toFloat(), (kotlin.math.sin(a) * far).toFloat()), 1 - v) }
        else for (k in 0..1) { val q = (v * 1.35f - k * .35f).coerceIn(0f, 1f); if (q > 0) drawCircle(acc, r * (.45f + .5f * q), alpha = .3f * (1 - q), style = androidx.compose.ui.graphics.drawscope.Stroke(5 * density * (1 - q) + 1)) }
    }.graphicsLayer { val v = land.x; alpha = (v * 2).coerceIn(0f, 1f); scaleX = (.35f + .65f * v).coerceAtLeast(0f); scaleY = scaleX; rotationZ = (1 - v) * -28; translationY = bob.floatValue * 5 * density }) { OwnIcon(size) }
}
private val DOTS = listOf(Color(0xff2f86f6), Color(0xffff7a59), Color(0xffffc53d), Color(0xff39c98a), Color(0xffa77bf3))

/** One page: its header, what is on it, and the buttons at the bottom. */
@Composable private fun Step(at: String) {
    val ctx = LocalContext.current; val n = at.toIntOrNull(); val plainPage = at == "hi" || at == "end"; val short = L.geo.short; fun has(p: String) = Perms.has(ctx, p)
    var code by remember { mutableStateOf("") }; var bad by remember { mutableStateOf("") }
    val perm = when (n) { 2 -> Perms.NOTIF; 3 -> Perms.CONTACTS; 4 -> Perms.LOCATION; 5 -> Perms.HOME; else -> null }; val ok = perm != null && has(perm)
    val here = Setup.here.takeIf { ok && !Setup.typed }; val asks = n == 4 && (!ok || Setup.typed || Setup.lost); val others = remember(at) { if (at == "hi" || at == "bring") Setup.others() else emptyList() }
    // A permission that was just given moves on by itself.
    LaunchedEffect(ok) { if (ok && n == 4) { Setup.busy = false; if (Setup.here == null) Setup.seek(ctx) } else if (ok && Setup.busy) { delay((550 * slow).toLong()); if (L.setup == at) Setup.go(1) } }
    fun main() { when {
        at == "end" -> Setup.finish(); at == "bring" && code.isBlank() -> Setup.go(1); at == "bring" -> { val o = Backup.readCode(code); if (o == null) bad = t("That isn't a FluidLauncher settings code.") else { L.assign(o.first, o.second); Setup.to("2", 1); L.toast(t("Your setup is here")) } }
        n == 4 && asks && Setup.city.isNotBlank() -> { Setup.busy = true; bad = ""; Setup.found = emptyList(); L.act?.hideKeys(); Weather.find(Setup.city) { r -> Setup.busy = false; if (!r.isNullOrEmpty()) Setup.found = r.distinctBy { it.name } else bad = if (r == null) t("No connection. Try again, or skip this for now.") else t("No place has that name.") } }
        n == 4 && ok -> if (here != null) { Weather.use(null, ctx); Setup.go(1) } else Setup.seek(ctx)
        perm != null && !ok -> { Setup.busy = true; L.act?.ask(perm) }
        else -> Setup.go(1)
    } }
    Column(Modifier.fillMaxSize().padding(start = L.inL.dp, end = L.inR.dp, top = max0(L.inT, 8f).dp, bottom = max0(L.inB, 8f).dp).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { if (!plainPage) IconBtn("chevron-left", t("Back"), gl = 24.dp) { Setup.go(-1) } }
            if (n != null) Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) { Tx(t("Step %s of %s", n + 1, 6), 13.5f, c = Pal.t2); val f = Pal.fill; val a = Pal.acc; Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(5.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(f, cornerRadius = r); drawRoundRect(a, size = Size(size.width * Setup.bar.x.coerceIn(0f, 1f), size.height), cornerRadius = r) }) }
            Box(Modifier.weight(1f), Alignment.CenterEnd) { if (at != "end") Quiet(t("Skip setup")) { Setup.finish() } }
        }
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.TopCenter) { Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(24.dp, if (short) 4.dp else if (plainPage) (L.H * .1f).dp else 18.dp, 24.dp, 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            @Composable fun Head(a: String, b: String) { Tx(a, 27f, Modifier.rise(1).semantics { heading() }, 700, align = TextAlign.Center); Tx(b, 16.5f, Modifier.rise(2).padding(bottom = 4.dp), c = Pal.t2, align = TextAlign.Center) }
            when (at) {
                "hi" -> { Hero(if (short) 64f else 104f); Head(t("Welcome to FluidLauncher"), t("A smooth home screen you can change almost completely. Setup takes about a minute.")) }
                "bring" -> { Head(t("Bring your home screen over"), if (others.isEmpty()) t("Your pages, folders, looks and gestures. PINs are never copied.") else t("Found on this phone: %s. FluidLauncher can copy the pages, folders and dock.", others.take(3).joinToString { it.loadLabel(ctx.packageManager) }))
                    if (others.isNotEmpty()) Rise(3) { Grp { others.take(4).forEachIndexed { i, r -> if (i > 0) Line(57.dp); Other(r) } } }
                    Rise(4) { Grp { NavRow(t("A backup file"), t("Choose it from this phone"), "archive") { L.act?.openBackup { Setup.to("2", 1) } }; Line(57.dp); NavRow(t("Backup from another launcher"), t("A .novabackup or .lawnchairbackup file"), "house") { L.act?.openBackup { Setup.to("0", 1) } } } }
                    Tx(t("Or paste a settings code, which has no pages or folders"), 14.5f, Modifier.rise(5).fillMaxWidth().padding(top = 8.dp), c = Pal.t2); Field(code, { code = it; bad = "" }, t("Settings code"), Modifier.rise(6).fillMaxWidth(), lines = 3, clear = false) }
                "0" -> { Head(t("Pick a look to start from"), t("You can change every part of it later.")); Looks(); Rise(9) { Pick("theme", t("Light or dark"), listOf("System", "Light", "Dark")) }; Rise(10) { val own = "Phone's own"; val now = Store.str("wallpaper"); var new by remember { mutableStateOf(if (now == own) DEFAULTS.getValue("wallpaper").toString() else now) }; if (now != own) new = now; Column(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Tx(t("Wallpaper"), 14.5f, Modifier.padding(start = 4.dp), 600, Pal.t2); Seg(listOf("Keep mine", "From the look"), if (now == own) "Keep mine" else "From the look") { L.set("wallpaper", if (it == "Keep mine") own else new) } } } }
                "1" -> { Head(t("Choose how it moves"), t("Each animation has its own speed and style in Settings.")); Rise(3) { Ball() }; Chips(FEEL, Setup.feel, Modifier.rise(4), bg = Pal.p) { f -> Setup.feel = f; usePreset(PRESETS.first { it.name == f }) }; Rise(5) { Pick("library", t("Where all your apps are"), listOf("Both", "Swipe up", "Last page")) } }
                "2" -> { Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(24.dp)) { val l = sampleApps().take(3); for ((i, a) in l.withIndex()) Box(Modifier.pop(i).size(64.dp)) { AppIcon(a.key, 64f, plain = true); Box(Modifier.pop(i * 3 + 7).size(64.dp)) { Badge(listOf(3, 12, 2)[i], 64f, mode = "Numbers") } } }; Head(t("Show what's waiting"), t("Badges need access to your notifications. The next screen is the phone's own settings. Turn on FluidLauncher there.")) }
                "3" -> { Grp { for ((i, s) in listOf(t("Maya Lindqvist"), t("Tomas Okafor")).withIndex()) { if (i > 0) Line(57.dp); Row(Modifier.rise(i * 2).padding(14.dp, 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(36.dp).clip(round(18)).background(Pal.acc), Alignment.Center) { Tx(s.take(1), 17f, w = 600, c = Pal.onAcc) }; Tx(s, 16f, Modifier.weight(1f)); Gl("phone", 20.dp, Pal.acc) } } }; Head(t("Find people in search"), t("Type a name to call or message someone.")) }
                "4" -> { Box(Modifier.pop(0).padding(vertical = 8.dp).size(150.dp).clip(round(26))) { Face("weather", 150f, 150f, false) }; when {
                    Setup.seeking && !Setup.typed -> Head(t("Finding your city"), t("This takes a few seconds."))
                    here != null && here.name.isNotEmpty() -> Head(t("Are you in %s?", here.name), t("The weather uses this place, and follows you when you travel."))
                    here != null -> Head(t("Found your area"), t("Your phone couldn't name the city. If the weather above doesn't fit, type your city."))
                    ok && Setup.lost && !Setup.typed -> Head(t("Your city couldn't be found"), t("Check that Location is on in the phone's settings and try again, or type a city."))
                    else -> Head(t("Weather where you are"), if (Setup.typed) t("Type a city and pick it from the list.") else t("Allow your rough location and FluidLauncher finds your city. Or type it."))
                }; if (asks) Field(Setup.city, { Setup.city = it.take(40); Setup.found = emptyList(); bad = "" }, t("Type a city"), Modifier.rise(3).fillMaxWidth(), "map-pin", ime = ImeAction.Go) { main() }
                    if (asks && Setup.found.isNotEmpty()) Grp { Setup.found.forEachIndexed { i, p -> if (i > 0) Line(57.dp); NavRow(p.name, "", "map-pin") { Weather.use(p, ctx); Setup.go(1) } } } }
                "5" -> { Hero(if (short) 60f else 92f); Head(t("Make it your home screen"), t("The phone asks which home app to use. Choose FluidLauncher. You can switch back in the phone's settings.")) }
                "end" -> { Hero(if (short) 60f else 92f, true); Head(t("You're ready"), if (has(Perms.HOME)) t("Hold an empty spot to edit your home screen. Swipe up for all apps and search, or down for your notifications.") else t("FluidLauncher isn't your home app yet. Open it from your apps, or choose it later in Settings, Permissions."))
                    Tx(t("If you like"), 14.5f, Modifier.rise(3).fillMaxWidth().padding(start = 16.dp, top = 8.dp).semantics { heading() }, 600, Pal.t2)
                    Grp { for ((i, x) in listOf(listOf("lock", t("Lock private apps"), t("Ask for a PIN or fingerprint"), "locks"), listOf("ghost", t("Set up decoy mode"), t("A second PIN with an ordinary home screen"), "decoy"), listOf("shield-check", t("Check permissions"), t("See or change what you allowed"), "perms")).withIndex()) { if (i > 0) Line(57.dp); Rise(4 + i) { NavRow(x[1], x[2], x[0]) { Setup.finish { L.openSettings(x[3]) } } } } } }
            }
            if (perm != null && !(n == 4 && ok)) { if (ok) Row(Modifier.pop(0), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Gl("circle-check", 20.dp, Pal.good); Tx(if (perm == Perms.HOME) t("FluidLauncher is your home app") else t("Allowed"), 16f, w = 600, c = Pal.good) } else Perms.BY[perm]?.more?.takeIf { it.isNotEmpty() }?.let { Tx(t(it), 14f, c = Pal.t2, align = TextAlign.Center) }
                if (perm == Perms.NOTIF && !ok && android.os.Build.VERSION.SDK_INT >= 33) Tx(t(Perms.GREY), 14f, c = Pal.t2, align = TextAlign.Center) }
            if (bad.isNotEmpty()) Tx(bad, 15f, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, 600, Pal.red, TextAlign.Center)
        } }
        Column(Modifier.rise(4).widthIn(max = 520.dp).fillMaxWidth().padding(24.dp, 6.dp, 24.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Big(when { at == "hi" -> t("Start"); at == "bring" -> if (code.isBlank()) t("Set up as new") else t("Use this code"); at == "end" -> t("Go to my home screen"); n == 5 -> if (ok) t("Finish") else t("Choose home app"); asks && Setup.city.isNotBlank() -> t("Find this city"); n == 4 && ok -> if (here != null) t("Yes, that's right") else t("Try again"); perm != null && !ok -> t("Allow"); else -> t("Next") }, on = !(n == 4 && (Setup.busy || Setup.seeking && !Setup.typed))) { main() }
            if (at == "hi" && others.isEmpty()) Quiet(t("Bring my home screen over"), Modifier.fillMaxWidth()) { Setup.to("bring", 1) } else if (here != null || Setup.seeking && !Setup.typed) Quiet(t("Type another city"), Modifier.fillMaxWidth()) { Setup.typed = true } else if (n == 4 && ok) Quiet(t("Not now"), Modifier.fillMaxWidth()) { Setup.go(1) } else if (perm != null && !ok) Quiet(t("Not now"), Modifier.fillMaxWidth()) { Setup.go(1) }
        }
    }
}
/** Another home app on this phone, with its own icon and name. */
@Composable private fun Other(r: android.content.pm.ResolveInfo) { val c = LocalContext.current; val name = remember(r) { r.loadLabel(c.packageManager).toString() }; val pic = remember(r) { val b = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888); r.loadIcon(c.packageManager)?.let { it.setBounds(0, 0, 120, 120); it.draw(android.graphics.Canvas(b)) }; b.asImageBitmap() }
    Row(Modifier.fillMaxWidth().tap(role = androidx.compose.ui.semantics.Role.Button) { L.act?.let { a -> Copier.start(a, r) { Setup.to("0", 1) } } }.padding(14.dp, 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Image(pic, null, Modifier.size(34.dp)); Column(Modifier.weight(1f)) { Tx(t("Copy from %s", name), 16f, w = 600); Tx(t("Pages, folders and dock"), 13.5f, c = Pal.t2) }; Gl("chevron-right", 18.dp, Pal.t2) } }
private fun max0(a: Float, b: Float) = if (a > b) a else b

@Composable private fun Looks() { val apps = sampleApps(); val on = styleName()
    Tiles(LOOKS, 104f, gap = 10f) { n, w -> val s = STYLES.first { it.name == n }; val sel = if (Setup.moved) n == Setup.look else n == on; val h = min(w * 1.25f, 170f)
        Column(Modifier.pop(3 + LOOKS.indexOf(n)).fillMaxWidth().clip(round(22)).semantics(true) { selected = sel }.tap(role = androidx.compose.ui.semantics.Role.RadioButton) { useStyle(s.set, s.anim, null, !Setup.moved); Setup.look = n; Setup.feel = presetName() ?: "" }.padding(3.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Box(Modifier.then(if (sel) Modifier.border(3.dp, Pal.acc, round(22)) else Modifier).padding(5.dp).clip(round(17))) { MiniHome(s.set, w - 16, h, apps, 2) }; Tx(t(n), 13.5f, w = if (sel) 700 else 500, align = TextAlign.Center) } } }

@Composable private fun Pick(id: String, label: String, opts: List<String>) = Column(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Tx(label, 14.5f, Modifier.padding(start = 4.dp), 600, Pal.t2); Seg(opts, Store.str(id)) { L.set(id, it) } }

/** An icon that crosses the page with the movement you picked. */
@Composable private fun Ball() { val x = remember { UiSpring(0f, .1f) }; val app = remember(Apps.all) { (Apps.forUse("music") ?: Apps.all.firstOrNull())?.key }
    LaunchedEffect(Setup.feel) { delay(120); x.go(-90f, "page"); delay((620 * slow).toLong()); x.go(90f, "page"); delay((720 * slow).toLong()); x.go(0f, "page") }
    Box(Modifier.fillMaxWidth().height(96.dp).clip(round(24)).background(Pal.p), Alignment.Center) { if (app != null) Box(Modifier.graphicsLayer { translationX = x.x * sz("page").coerceIn(.4f, 1.4f) * density }) { AppIcon(app, 58f, plain = true) } } }
