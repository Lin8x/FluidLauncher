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

    fun start(again: Boolean = false) { if (again) L.closeAll(); feel = presetName() ?: ""; city = ""; busy = false; dir = 1; end.set(1f); L.setup = "hi" }
    fun to(at: String, d: Int) { dir = d; busy = false; L.act?.hideKeys(); L.setup = at }
    fun go(d: Int) { val at = L.setup ?: return; if (at == "bring") return to(if (d > 0) "0" else "hi", d); to(ORDER[(ORDER.indexOf(at) + d).coerceIn(0, ORDER.lastIndex)], d) }
    fun finish(then: (() -> Unit)? = null) {
        if (L.setup == null || end.to == 0f) return; Store.remember("setup", "1"); L.act?.hideKeys(); L.goPage(0); if (then != null) { L.setup = null; return then() }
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
    Box(Modifier.fillMaxSize().block().graphicsLayer { val e = Setup.end.x; alpha = e.coerceIn(0f, 1f); scaleX = 1.08f - .08f * e; scaleY = scaleX }.background(Pal.g).semantics { paneTitle = t("Setup") }) {
        val top = pages.lastOrNull()?.second
        for ((id, p) in pages.toList()) key(id) { Box(Modifier.fillMaxSize().graphicsLayer { val d = Setup.dir; val q = if (p === top) (1 - p.x) * d else -(top?.x ?: 0f) * d; if (q != 0f) when (st("nav")) { "Push" -> translationX = q * size.width; "Slide up" -> { translationY = if (q > 0) q * 60 * density else 0f; alpha = (1 - kotlin.math.abs(q)).coerceIn(0f, 1f) }; "Zoom" -> { scaleX = 1 - q * .08f; scaleY = scaleX; alpha = (1 - kotlin.math.abs(q)).coerceIn(0f, 1f) }; else -> alpha = (1 - kotlin.math.abs(q)).coerceIn(0f, 1f) } }) { Step(id) } }
    }
}

/** One page: its header, what is on it, and the buttons at the bottom. */
@Composable private fun Step(at: String) {
    val ctx = LocalContext.current; val n = at.toIntOrNull(); val plainPage = at == "hi" || at == "end"; val short = L.geo.short; fun has(p: String) = Perms.has(ctx, p)
    var code by remember { mutableStateOf("") }; var bad by remember { mutableStateOf("") }
    val perm = when (n) { 2 -> Perms.NOTIF; 3 -> Perms.CONTACTS; 4 -> Perms.LOCATION; 5 -> Perms.HOME; else -> null }; val ok = perm != null && has(perm)
    // A permission that was just given moves on by itself.
    LaunchedEffect(ok) { if (ok && Setup.busy) { delay((550 * slow).toLong()); if (L.setup == at) Setup.go(1) } }
    fun main() { when {
        at == "end" -> Setup.finish(); at == "bring" -> { val o = Backup.readCode(code); if (o == null) bad = t("That isn't a FluidLauncher settings code.") else { L.assign(o.first, o.second); Setup.to("2", 1); L.toast(t("Your setup is here")) } }
        n == 4 && !ok && Setup.city.isNotBlank() -> { Setup.busy = true; bad = ""; Weather.find(Setup.city) { r -> Setup.busy = false; val p = r?.firstOrNull(); if (p != null) { Weather.use(p, ctx); Setup.go(1) } else bad = if (r == null) t("No connection. Try again, or skip this for now.") else t("No place has that name.") } }
        perm != null && !ok -> { Setup.busy = true; L.act?.ask(perm) }
        else -> Setup.go(1)
    } }
    Column(Modifier.fillMaxSize().padding(start = L.inL.dp, end = L.inR.dp, top = max0(L.inT, 8f).dp, bottom = max0(L.inB, 8f).dp).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { if (!plainPage) IconBtn("chevron-left", t("Back"), gl = 24.dp) { Setup.go(-1) } }
            if (n != null) Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally) { Tx(t("Step %s of %s", n + 1, 6), 13.5f, c = Pal.t2); val f = Pal.fill; val a = Pal.acc; Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(5.dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(f, cornerRadius = r); drawRoundRect(a, size = Size(size.width * (n + 1) / 6, size.height), cornerRadius = r) }) }
            Box(Modifier.weight(1f), Alignment.CenterEnd) { if (at != "end") Quiet(t("Skip setup")) { Setup.finish() } }
        }
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.TopCenter) { Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(24.dp, if (short) 4.dp else if (plainPage) (L.H * .1f).dp else 18.dp, 24.dp, 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            @Composable fun Head(a: String, b: String) { Tx(a, 27f, Modifier.semantics { heading() }, 700, align = TextAlign.Center); Tx(b, 16.5f, Modifier.padding(bottom = 4.dp), c = Pal.t2, align = TextAlign.Center) }
            when (at) {
                "hi" -> { SelfIcon(if (short) 64f else 104f); Head(t("Welcome to FluidLauncher"), t("A smooth home screen you can change almost completely. Setup takes about a minute.")) }
                "bring" -> { Head(t("Bring your setup over"), t("Your pages, folders, looks and gestures. PINs are never copied.")); Grp { NavRow(t("Copy your current home screen"), t("From the home app you use now"), "copy") { L.act?.let { a -> Copier.start(a) { Setup.to("0", 1) } } }; Line(57.dp); NavRow(t("A backup file"), t("Choose it from this phone"), "archive") { L.act?.openBackup { Setup.to("2", 1) } }; Line(57.dp); NavRow(t("Backup from another launcher"), t("A .novabackup or .lawnchairbackup file"), "house") { L.act?.openBackup { Setup.to("0", 1) } } }
                    Tx(t("Or paste a settings code, which has no pages or folders"), 14.5f, Modifier.fillMaxWidth().padding(top = 8.dp), c = Pal.t2); Field(code, { code = it; bad = "" }, t("Settings code"), Modifier.fillMaxWidth(), lines = 3, clear = false) }
                "0" -> { Head(t("Pick a look to start from"), t("You can change every part of it later.")); Looks(); Pick("theme", t("Light or dark"), listOf("System", "Light", "Dark")) }
                "1" -> { Head(t("Choose how it moves"), t("Each animation has its own speed and style in Settings.")); Ball(); Chips(FEEL, Setup.feel, bg = Pal.p) { f -> Setup.feel = f; usePreset(PRESETS.first { it.name == f }) }; Pick("library", t("Where all your apps are"), listOf("Both", "Swipe up", "Last page")) }
                "2" -> { Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(24.dp)) { val l = sampleApps().take(3); for ((i, a) in l.withIndex()) Box(Modifier.size(64.dp)) { AppIcon(a.key, 64f, plain = true); Badge(listOf(3, 12, 2)[i], 64f, mode = "Numbers") } }; Head(t("Show what's waiting"), t("Badges need access to your notifications. The next screen is the phone's own settings. Turn on FluidLauncher there.")) }
                "3" -> { Grp { for ((i, s) in listOf(t("Maya Lindqvist"), t("Tomas Okafor")).withIndex()) { if (i > 0) Line(57.dp); Row(Modifier.padding(14.dp, 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(36.dp).clip(round(18)).background(Pal.acc), Alignment.Center) { Tx(s.take(1), 17f, w = 600, c = Pal.onAcc) }; Tx(s, 16f, Modifier.weight(1f)); Gl("phone", 20.dp, Pal.acc) } } }; Head(t("Find people in search"), t("Type a name to call or message someone.")) }
                "4" -> { Box(Modifier.padding(vertical = 8.dp).size(150.dp).clip(round(26))) { Face("weather", 150f, 150f, false) }; Head(t("Weather where you are"), t("Allow your rough location, or type a city instead.")); if (!ok) Field(Setup.city, { Setup.city = it.take(40); bad = "" }, t("Type a city"), Modifier.fillMaxWidth(), "map-pin", ime = ImeAction.Go) { main() } }
                "5" -> { SelfIcon(if (short) 60f else 92f); Head(t("Make it your home screen"), t("The phone asks which home app to use. Choose FluidLauncher. You can switch back in the phone's settings.")) }
                "end" -> { SelfIcon(if (short) 60f else 92f); Head(t("You're ready"), if (has(Perms.HOME)) t("Hold an empty spot to edit your home screen. Swipe up for all apps, or down to search.") else t("FluidLauncher isn't your home app yet. Open it from your apps, or choose it later in Settings, Permissions."))
                    Tx(t("If you like"), 14.5f, Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp).semantics { heading() }, 600, Pal.t2)
                    Grp { for ((i, x) in listOf(listOf("lock", t("Lock private apps"), t("Ask for a PIN or fingerprint"), "locks"), listOf("ghost", t("Set up decoy mode"), t("A second PIN with an ordinary home screen"), "decoy"), listOf("shield-check", t("Check permissions"), t("See or change what you allowed"), "perms")).withIndex()) { if (i > 0) Line(57.dp); NavRow(x[1], x[2], x[0]) { Setup.finish { L.openSettings(x[3]) } } } } }
            }
            if (perm != null) { if (ok) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Gl("circle-check", 20.dp, Pal.good); Tx(if (perm == Perms.HOME) t("FluidLauncher is your home app") else t("Allowed"), 16f, w = 600, c = Pal.good) } else Perms.BY[perm]?.more?.takeIf { it.isNotEmpty() }?.let { Tx(t(it), 14f, c = Pal.t2, align = TextAlign.Center) }
                if (perm == Perms.NOTIF && !ok && android.os.Build.VERSION.SDK_INT >= 33) Tx(t("If the switch is grey, tap it once. Then open the phone's settings, Apps, FluidLauncher, the three dots, and choose Allow restricted settings."), 14f, c = Pal.t2, align = TextAlign.Center) }
            if (bad.isNotEmpty()) Tx(bad, 15f, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, 600, Pal.red, TextAlign.Center)
        } }
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(24.dp, 6.dp, 24.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Big(when { at == "hi" -> t("Start"); at == "bring" -> t("Use this code"); at == "end" -> t("Go to my home screen"); n == 5 -> if (ok) t("Finish") else t("Choose home app"); n == 4 && !ok && Setup.city.isNotBlank() -> t("Use this city"); perm != null && !ok -> t("Allow"); else -> t("Next") }, on = at != "bring" || code.isNotBlank()) { main() }
            if (at == "hi") Quiet(t("Bring my home screen over"), Modifier.fillMaxWidth()) { Setup.to("bring", 1) } else if (at == "bring") Quiet(t("Set up as new"), Modifier.fillMaxWidth()) { Setup.go(1) } else if (perm != null && !ok) Quiet(t("Not now"), Modifier.fillMaxWidth()) { Setup.go(1) }
        }
    }
}
private fun max0(a: Float, b: Float) = if (a > b) a else b

@Composable private fun Looks() { val apps = sampleApps(); val on = styleName()
    Tiles(LOOKS, 104f, gap = 10f) { n, w -> val s = STYLES.first { it.name == n }; val sel = n == on; val h = min(w * 1.25f, 170f)
        Column(Modifier.fillMaxWidth().clip(round(22)).semantics(true) { selected = sel }.tap(role = androidx.compose.ui.semantics.Role.RadioButton) { useStyle(s.set, s.anim, null); Setup.feel = presetName() ?: "" }.padding(3.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Box(Modifier.then(if (sel) Modifier.border(3.dp, Pal.acc, round(22)) else Modifier).padding(5.dp).clip(round(17))) { MiniHome(s.set, w - 16, h, apps, 2) }; Tx(t(n), 13.5f, w = if (sel) 700 else 500, align = TextAlign.Center) } } }

@Composable private fun Pick(id: String, label: String, opts: List<String>) = Column(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Tx(label, 14.5f, Modifier.padding(start = 4.dp), 600, Pal.t2); Seg(opts, Store.str(id)) { L.set(id, it) } }

/** An icon that crosses the page with the movement you picked. */
@Composable private fun Ball() { val x = remember { UiSpring(0f, .1f) }; val app = remember(Apps.all) { (Apps.forUse("music") ?: Apps.all.firstOrNull())?.key }
    LaunchedEffect(Setup.feel) { delay(120); x.go(-90f, "page"); delay((620 * slow).toLong()); x.go(90f, "page"); delay((720 * slow).toLong()); x.go(0f, "page") }
    Box(Modifier.fillMaxWidth().height(96.dp).clip(round(24)).background(Pal.p), Alignment.Center) { if (app != null) Box(Modifier.graphicsLayer { translationX = x.x * sz("page").coerceIn(.4f, 1.4f) * density }) { AppIcon(app, 58f, plain = true) } } }
