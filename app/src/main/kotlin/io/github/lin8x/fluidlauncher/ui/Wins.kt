package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** An app growing out of its icon and going back into it. What it shows: a picture of the app, the PIN pad in front of a locked one, or the launcher's settings. */
class Win(val id: String, private val from: Box4?, val item: String?) {
    val p = UiSpring(0f); val x = UiSpring(0f, .05f); val y = UiSpring(0f, .05f); val m = UiSpring(1f)
    var mod by mutableStateOf(""); private set
    var closing by mutableStateOf(false); private set
    var stage by mutableStateOf("app"); var pad by mutableStateOf<PadReq?>(null)
    /** The real app has been started and will cover this. */
    var sent = false; private var live = false
    /** There is no icon on this page to go back into, so it fades on the way instead of sitting there until it has settled. */
    var lost = false; private set
    var r = rect(); private set
    val zoom get() = mod.isEmpty()
    /** The pad on its way out after the right PIN. */
    var old by mutableStateOf<PadReq?>(null); val lift = UiSpring(1f)
    fun unlock() { old = pad; pad = null; if (old == null) return; lift.set(0f); lift.go(1f, mv("applock").calm(1.0)) { old = null } }

    private fun rect(): Box4 {
        val i = item?.let { k -> Launcher.rectOf(k) ?: Launcher.home.where(k)?.folder?.let { f -> Launcher.rectOf(f.id) } } ?: if (item == null) from else null
        val at = i?.takeIf { it.x > -it.w && it.x < Launcher.W }; lost = at == null; return at ?: Box4(Launcher.W / 2 - 30, Launcher.H * .45f, 60f, 60f)
    }
    /** 0 is gone, 1 fills the screen. */
    val amt get() = min(p.x, m.x).coerceIn(0f, 1f)

    fun open() {
        closing = false; r = from ?: rect(); val s = (Launcher.custom(id)["anim"] as? String)?.takeIf { it in CAT.getValue("open").styles && !Theme.still } ?: st("open"); val W = Launcher.W; val H = Launcher.H
        if (s == "Zoom from icon") { if (!live) { mod = ""; m.set(1f); p.set(0f); x.set(r.cx); y.set(r.cy) } } else if (!live) { mod = s; p.set(1f); x.set(W / 2); y.set(H / 2); m.set(0f) }
        live = true; p.go(1f, "open"); x.go(W / 2, "open"); y.go(H / 2, "open"); m.go(1f, "open")
    }
    fun close() {
        if (closing) return; closing = true; pad = null; Launcher.act?.hideKeys(); if (id == SELF) Launcher.editMode(false); if (stage != "app" || !sent) Locks.left(id); val s = st("close")
        if (s == "Back into icon") { r = rect(); p.go(0f, "close") { end() }; x.go(r.cx, "close"); y.go(r.cy, "close"); m.go(1f, "close") } else { p.set(1f); x.set(Launcher.W / 2); y.set(Launcher.H / 2); mod = "c:$s"; m.set(1f); m.go(0f, mv("close").calm(1.0)) { end() } }
    }
    fun end() { if (!closing) Locks.left(id); closing = true; for (s in listOf(p, x, y, m)) s.set(s.x); Launcher.wins.remove(this) }

    fun askPin() {
        val free: () -> Unit = { Locks.opened(id); if (id == SELF) { stage = "settings"; unlock() } else { unlock(); Apps.by[id]?.let { Launcher.launch(it, from, item, this) } } }
        stage = if (id == SELF) "settings" else "pad"
        pad = PadReq(if (id == SELF) t("Launcher settings") else Launcher.nameOf(id), t("Type your PIN to open it"), id.takeIf { it != SELF }, cancel = { close() }, bio = free) { v, q -> Pins2.check(v, q) { free() } }
    }
    /** Fits the launcher again after the window changed its size. */
    fun refit() { if (!closing) { p.set(1f); x.set(Launcher.W / 2); y.set(Launcher.H / 2); m.set(1f) } }
}

/** A question for a PIN. [done] gets what was typed and answers through [wrong] or by taking the pad away. */
class PadReq(title: String, sub: String, val app: String? = null, val fresh: Boolean = false, val cancel: (() -> Unit)? = null, val bio: (() -> Unit)? = null, val done: (String, PadReq) -> Unit) {
    var title by mutableStateOf(title); var sub by mutableStateOf(sub); var bad by mutableStateOf(false); var busy by mutableStateOf(false); var shakes by mutableIntStateOf(0); var clears by mutableIntStateOf(0); val first = sub
    fun wrong(s: String) { busy = false; bad = true; sub = s; shakes++; clears++ }
    fun next(a: String, b: String) { busy = false; bad = false; title = a; sub = b; clears++ }
}

/** The usual ways a PIN is asked for. */
object Pins2 {
    /** Runs [ok] for the right PIN. The other PIN switches homes, and that is all anyone watching sees. */
    fun check(v: String, q: PadReq, ok: () -> Unit) = Locks.check(v) { r -> q.busy = false; when (r) { Locks.Try.OK -> ok(); Locks.Try.DECOY -> { Launcher.pad = null; Locks.enter() }; Locks.Try.EXIT -> { Launcher.pad = null; Locks.leave() }; Locks.Try.NO -> q.wrong(t("Wrong PIN")) } }

    fun choose(decoy: Boolean, then: () -> Unit = {}) {
        val a = if (decoy) t("Choose a decoy PIN") else t("Choose a PIN"); val s = if (decoy) t("4 to 12 digits, different from your own") else t("4 to 12 digits"); var first: String? = null
        Launcher.pad = PadReq(a, s, fresh = true, cancel = { Launcher.pad = null }) { v, q ->
            val f = first
            if (f == null) Locks.taken(decoy, v) { bad -> if (bad) q.wrong(if (decoy) t("Pick one that is different from your own PIN") else t("That one can't be used. Pick another.")) else { first = v; q.next(t("Type it again"), if (Pins.easy(v)) t("Easy to guess. A less obvious one is safer.") else "") } }
            else if (f != v) { first = null; q.next(a, t("Those didn't match. Start again.")) } else Locks.choose(decoy, v) { Launcher.pad = null; then() }
        }
    }
    /** Undoing a lock asks for the PIN first. */
    fun confirm(title: String, then: () -> Unit) { val ok = { Launcher.pad = null; then() }; Launcher.pad = PadReq(title, t("Type your PIN"), cancel = { Launcher.pad = null }, bio = ok) { v, q -> check(v, q, ok) } }

    fun home(then: () -> Unit) {
        val ok = { Launcher.pad = null; then() }
        Launcher.pad = PadReq(t("Welcome back"), t("Type your PIN"), bio = { Launcher.pad = null; if (Locks.decoy) { if (Store.mineGet("decoyBio") != "Decoy mode") Locks.leave() } else if (Store.str("decoyBio") == "Decoy mode" && Locks.hasDecoy) Locks.enter(); then() }) { v, q ->
            Locks.homeCheck(v) { r -> q.busy = false; when (r) { Locks.Try.OK -> ok(); Locks.Try.DECOY -> { Launcher.pad = null; Locks.enter() }; Locks.Try.EXIT -> { Launcher.pad = null; Locks.leave() }; Locks.Try.NO -> q.wrong(t("Wrong PIN")) } }
        }
    }
}

/** Full size, but cut off at the bottom and with round corners. */
private class Cut(val h: Float, val r: Float) : Shape { override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(RoundRect(0f, 0f, size.width, h.coerceIn(1f, size.height), CornerRadius(r))) }
private class Hole(val at: Offset, val r: Float) : Shape { override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(Path().apply { addOval(Rect(at, r)) }) }

@Composable fun WinView(w: Win) {
    val W = Launcher.W; val H = Launcher.H; val r = w.r
    Box(Modifier.size(W.dp, H.dp).graphicsLayer {
        val d = density; val p = w.p.x; val m = w.m.x; val ww = max(4f, lerp(r.w, W, p)); val hh = max(4f, lerp(r.h, H, p)); val s = ww / W; val rad = lerp(r.w * .24f, 28f, p.coerceIn(0f, 1f)); val q = 1 - m; val k = sz(if (w.closing) "close" else "open")
        transformOrigin = TransformOrigin(0f, 0f); var tx = w.x.x - ww / 2; var ty = w.y.x - hh / 2; var sc = s; clip = true; shape = if (p > .995f) RectangleShape else Cut(hh / s * d, rad / s * d); var a = if (w.closing && w.lost && w.zoom) smooth((p - .03f) / .3f) else 1f
        fun about(f: Float) { tx = W / 2 + (tx - W / 2) * f; ty = H / 2 + (ty - H / 2) * f; sc *= f }
        when (w.mod) {
            "Slide up", "c:Slide down" -> ty += q * H; "Drop in" -> ty -= q * H; "Slide from right" -> tx += q * W
            "Fade" -> { about(1 - q * .07f * k); a = m.coerceIn(0f, 1f) }; "c:Fade" -> a = m.coerceIn(0f, 1f)
            "Pop" -> { about(max(.01f, 1 - q * .5f * k)); a = (m * 1.6f).coerceIn(0f, 1f) }; "c:Shrink away" -> { about(max(.01f, m)); a = (m * 2).coerceIn(0f, 1f) }
            "Flip", "c:Flip" -> { transformOrigin = TransformOrigin.Center; rotationY = q * 90; cameraDistance = 1100 * d / 72; tx = 0f; ty = 0f; sc = 1 - q * .3f; a = if (m > .02f) 1f else 0f }
            "c:Fall" -> { ty += q * q * H * 1.3f; rotationZ = q * 16 * k }
            "Circle reveal" -> shape = Hole(Offset(r.cx * d, r.cy * d), max(0f, m) * hypot(W, H) * d)
        }
        translationX = tx * d; translationY = ty * d; scaleX = sc; scaleY = sc; alpha = a
    }.background(Pal.g)) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (w.zoom) smooth(w.p.x / .1f) else 1f }) {
            when (w.stage) { "settings" -> if (w.pad == null) SettingsScreen(); "error" -> Frozen(w.id, { w.close() }) { w.askPin() }; else -> Box(Modifier.fillMaxSize().background(Pal.p)) }
            w.pad?.let { Pad(it, false) }
            w.old?.let { q -> val style = st("applock"); Box(Modifier.fillMaxSize().graphicsLayer { val p = w.lift.x.coerceIn(0f, 1f); val k = sz("applock").coerceAtLeast(.3f); when (style) { "Lift away" -> { translationY = -p * size.height; alpha = 1 - p * .3f }; "Zoom through" -> { scaleX = 1 + p * k; scaleY = scaleX; alpha = 1 - p }; "Slide aside" -> translationX = -p * size.width; "Iris" -> { clip = true; shape = Hole(Offset(size.width / 2, size.height / 2), (1 - p) * hypot(size.width, size.height) / 2) }; else -> alpha = 1 - p } }.background(Pal.g).block()) { Pad(q, false) } }
        }
        if (w.stage != "settings" && w.id != SELF || w.zoom) Box(Modifier.size(W.dp).graphicsLayer { alpha = if (w.zoom) 1 - smooth((w.p.x - .04f) / .34f) else 0f }) { if (w.id != SELF) AppIcon(w.id, W, shadow = false) else Launcher.wins.firstOrNull { it === w }?.let { SelfIcon(W) } }
    }
}

/** Looks like an app that hangs. Holding its title brings up the PIN pad. */
@Composable fun Frozen(app: String, shut: () -> Unit, ask: () -> Unit) {
    var wait by remember { mutableStateOf(false) }; LaunchedEffect(wait) { if (wait) { delay(1600); wait = false } }
    Box(Modifier.fillMaxSize().background(Pal.p), Alignment.Center) {
        if (!wait) Column(Modifier.width(min(300f, Launcher.W * .84f).dp).clip(round(26)).background(Pal.g).padding(10.dp, 14.dp, 10.dp, 10.dp)) {
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { onLongClick { ask(); true } }.pointerInput(app) { detectTapGestures(onLongPress = { ask() }) }.padding(16.dp, 10.dp)) { Tx(t("%s isn't responding", Launcher.nameOf(app)), 18f, w = 600) }
            for ((s, f) in listOf<Pair<String, () -> Unit>>(t("Close app") to shut, t("Wait") to { wait = true })) Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(round(14)).tap(f = f).padding(16.dp, 12.dp)) { Tx(s, 16f) }
        }
    }
}

/** The PIN pad. [over] is true when it lies on the wallpaper instead of a page. */
@Composable fun Pad(q: PadReq, over: Boolean, m: Modifier = Modifier.fillMaxSize(), top: Float = Launcher.geo.top, own: Boolean = false) {
    val c = if (over) Color.White else Pal.t; val key = if (over) Color.White.copy(alpha = .2f) else Pal.fill; val ctx = LocalContext.current; val W = Launcher.W; val H = Launcher.H
    var v by remember(q) { mutableStateOf("") }; var wait by remember(q) { mutableIntStateOf(if (q.fresh) 0 else Locks.wait()) }; val shake = remember(q) { UiSpring(0f) }
    val order = remember(q) { (1..9).toList().plus(0).let { if (Store.on("padShuffle") && !q.fresh) it.shuffled() else it } }; val bio = !q.fresh && q.bio != null && Store.on("lockBio") && remember { Locks.canBio(ctx) }
    fun ask() { if (bio) Locks.bio(ctx, q.title) { if (Launcher.pad === q || Launcher.wins.any { it.pad === q } || own) q.bio?.invoke() } }
    LaunchedEffect(q) { if (bio && wait == 0) ask() }
    LaunchedEffect(q.clears) { v = ""; if (!q.fresh) { wait = Locks.wait(); while (wait > 0) { delay(400); wait = Locks.wait(); if (wait == 0) { q.sub = q.first; q.bad = false } } } }
    LaunchedEffect(q.shakes) { if (q.shakes > 0) { Buzz.tick(30); shake.set(14f); shake.go(0f, if (Theme.still) Move(true, .01, 1.0) else Move(false, .16, .22)) } }
    val f = remember { FocusRequester() }; LaunchedEffect(q) { runCatching { f.requestFocus() } }
    fun ok() { if (v.length < 4 || wait > 0 || q.busy) return; q.busy = true; q.done(v, q) }
    fun type(d: Int) { if (wait > 0 || q.busy) return; if (v.length < 12) { v += d; Buzz.tick(4) } }
    val sideways = W > 480 && H < 560; val low = H < 640
    val key1 = if (sideways) (H * .15f).coerceIn(38f, 60f) else if (low) (H * .095f).coerceIn(42f, 60f) else min(W * .2f, 76f).coerceAtLeast(48f)
    Box(m.focusRequester(f).focusable().onKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) false else { val n = e.utf16CodePoint - 48; if (n in 0..9) { type(n); true } else when (e.key) { Key.Backspace -> { v = v.dropLast(1); true }; Key.Enter, Key.NumPadEnter -> if (v.length >= 4) { ok(); true } else false; else -> false } }
    }) {
        val head: @Composable () -> Unit = {
            Column(Modifier.widthIn(max = if (sideways) 240.dp else 340.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (q.app != null) { AppIcon(q.app, if (low) 46f else 62f, plain = true); Spacer(Modifier.height(if (low) 6.dp else 12.dp)) }
                Tx(q.title, 24f, w = 700, c = c, align = TextAlign.Center)
                val s = if (wait > 0) t(if (wait == 1) "Too many wrong tries. Wait %s second." else "Too many wrong tries. Wait %s seconds.", wait) else q.sub
                Box(Modifier.padding(top = 6.dp, bottom = if (low) 8.dp else 18.dp).heightIn(min = 42.dp).semantics { liveRegion = LiveRegionMode.Polite }) { Tx(s, 15.5f, w = if (q.bad || wait > 0) 600 else 400, c = if (q.bad || wait > 0) (if (over) c else Pal.red) else c.copy(alpha = .8f), align = TextAlign.Center) }
                Row(Modifier.offset { IntOffset((shake.x * density).roundToInt(), 0) }.semantics { contentDescription = t("%s digits typed", v.length) }, Arrangement.spacedBy(if (v.length > 8) 8.dp else 13.dp)) { repeat(max(4, v.length)) { i -> val on = i < v.length; Box(Modifier.size(13.dp).drawBehind { if (on) drawCircle(c) else drawCircle(c.copy(alpha = .55f), size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.8.dp.toPx())) }) } }
            }
        }
        val keys: @Composable () -> Unit = {
            Column(Modifier.alpha(if (wait > 0) .35f else 1f), Arrangement.spacedBy(if (low) 8.dp else 12.dp)) {
                @Composable fun num(d: Int) = Box(Modifier.size(key1.dp).clip(CircleShape).background(key).tap(on = wait == 0, fill = c.copy(alpha = .3f)) { type(d) }, Alignment.Center) { Tx("$d", if (low) 24f else 29f, w = 500, c = c, scale = false) }
                for (row in 0..2) Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) { for (i in 0..2) num(order[row * 3 + i]) }
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    if (bio) IconBtn("fingerprint", t("Use fingerprint or face"), c = c, size = key1.dp, gl = 32.dp) { ask() } else Spacer(Modifier.size(key1.dp)); num(order[9])
                    val on = v.length >= 4; IconBtn("check", t("Done"), Modifier.alpha(if (on) 1f else .3f), if (on) Pal.onAcc else c, if (on) Pal.acc else Color.Transparent, key1.dp, 30.dp) { ok() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    @Composable fun word(s: String, g: () -> Unit) = Box(Modifier.width(key1.dp).heightIn(min = if (low) 38.dp else 44.dp).clip(round(22)).tap(f = g), Alignment.Center) { Tx(s, 16f, w = 600, c = c, scale = false, lines = 1, align = TextAlign.Center) }
                    word(t("Delete")) { v = v.dropLast(1) }; Spacer(Modifier.width(key1.dp)); if (q.cancel != null) word(t("Cancel")) { q.cancel.invoke() } else Spacer(Modifier.width(key1.dp))
                }
            }
        }
        val pad = Modifier.fillMaxSize().padding(20.dp, (top + 4).dp, 20.dp, (Launcher.inB + 14).dp)
        if (sideways) Row(pad, Arrangement.spacedBy(40.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { head(); keys() } else Column(pad, Arrangement.spacedBy((H * .04f).coerceIn(12f, 38f).dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { head(); keys() }
    }
}
