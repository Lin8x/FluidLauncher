package io.github.lin8x.fluidlauncher.ui

import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val L = Launcher

// ---------- a background that moves ----------
/** Shows what a [Film] paints or a [Reel] plays. See-through until there is something to see. */
@SuppressLint("ViewConstructor") private class MovingView(c: Context, private val shots: List<Walls.Shot>, private val mix: Float, private val own: IntArray, private val time: FilmTime, private val fade: Boolean) : TextureView(c), TextureView.SurfaceTextureListener {
    private var film: Film? = null; private var reel: Reel? = null; private val sat = Store.int("wallSat"); private var here = false
    var go = true; set(v) { if (field != v) { field = v; film?.go = v; reel?.go = v } }
    var wait = false; set(v) { if (field != v) { field = v; film?.wait = v } }
    var fit: Placing? = null; set(v) { field = v; if (reel != null) place(width, height) }
    var part: IntRange? = null; set(v) { val was = field; field = v; val r = reel; if (r != null && v != null && v != was) { r.from = v.first; r.till = v.last; r.to(if (was != null && was.last != v.last && was.first == v.first) max(v.first, v.last - 1200) else v.first) } }
    init { isOpaque = false; alpha = .01f; surfaceTextureListener = this; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    private fun come() { if (!here) { here = true; if (fade) animate().alpha(1f).setDuration(500).start() else alpha = 1f } }
    /** Landscapes are soft anyway, so a big screen doesn't need every pixel of them painted 30 times a second. */
    private fun size(st: SurfaceTexture, w: Int, h: Int): Pair<Int, Int> { val s = min(1f, 900f / min(w, h)); val a = max(1, (w * s).roundToInt()); val b = max(1, (h * s).roundToInt()); st.setDefaultBufferSize(a, b); return a to b }
    /** A video fills its view, so the view is told where the video belongs. */
    private fun place(w: Int, h: Int) { val m = shots[0].m ?: return; val b = Backs.box(m.w.toFloat(), m.h.toFloat(), w.toFloat(), h.toFloat(), fit ?: m.fit(L.W, L.H)); setTransform(Matrix().apply { setScale(b[2] / w, b[3] / h); postTranslate(b[0], b[1]) }) }
    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        val m = shots[0].m
        if (m != null) { place(w, h); Walls.tone(shots[0])?.let { setLayerPaint(android.graphics.Paint().apply { colorFilter = ColorMatrixColorFilter(it) }) }; reel = Reel(Surface(st), m, time) { come() }.also { it.go = go; part?.let { p -> it.from = p.first; it.till = p.last } } }
        else { val (a, b) = size(st, w, h); film = Film(Surface(st), a, b, time, { c, x, y, t -> Walls.frame(c, shots, mix, sat, own, x, y, t) }, { come() }).also { it.go = go; it.speed = Store.int("wallSpeed") / 100f } }
    }
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { if (film != null) size(st, w, h) else place(w, h) }
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { reel?.stop(); reel = null; val f = film ?: return true; film = null; f.stop { st.release() }; return false }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
}

/** Where each background stopped moving, so it goes on from there. */
private val times = HashMap<String, FilmTime>()
@Composable private fun MovingPicture(l: List<Walls.Shot>, m: Modifier, mix: Float = 1f, own: IntArray = Walls.own(), time: FilmTime = remember(l[0].b.id) { times.getOrPut(l[0].b.id) { FilmTime(0.0) } }, fade: Boolean = true, fit: Placing? = null, part: IntRange? = null, wait: () -> Boolean = { false }, go: () -> Boolean = { true }) {
    val k = listOf(l, mix, Store.int("wallSat"), Store.int("wallSpeed"), own.toList()).joinToString()
    key(k) { var v by remember { mutableStateOf<MovingView?>(null) }
        AndroidView({ MovingView(it, l, mix, own, time, fade).also { x -> x.go = go(); v = x } }, m) { it.fit = fit; it.part = part }
        LaunchedEffect(v) { val x = v ?: return@LaunchedEffect; while (true) { x.go = go(); x.wait = wait(); delay(if (x.go) 40 else 200) } } }
}

/** On top of the still wallpaper of the home screen. It rests whenever something covers it, and gives way while pages turn. */
@Composable fun HomeMovement() {
    val s = Walls.shows ?: return; val l = Walls.shots(s); if (!L.front || Walls.pic == null || !Walls.moving(l)) return
    MovingPicture(l, Modifier.fillMaxSize().graphicsLayer { alpha = if (Behind.blur() > .999f) 0f else 1f }, s.mix, wait = { L.pos.busy || Touch.down }) { Walls.awake() && L.wins.none { !it.closing } && Behind.blur() < .6f && L.setup == null && L.pad == null }
}

// ---------- small pictures ----------
@Composable fun WallThumb(name: String, how: Int, m: Modifier = Modifier) {
    val k = listOf(name, how, Store.memo["photoN"], if (name == OWN_COLORS) Walls.own().toList() else 0).joinToString(); var b by remember(k) { mutableStateOf(Walls.cached(name, how)) }
    LaunchedEffect(k) { if (b == null) b = withContext(Icons.pool) { Walls.thumb(name, how) } }
    val x = b; if (x == null) Box(m.background(Pal.fill)) else Image(x, null, m, contentScale = ContentScale.Crop)
}
/** One background with everything that is set for it, behind your own icons. It moves if it does on the home screen. */
@Composable private fun OnScreen(s: Walls.Shot, w: Float, h: Float) {
    val d = L.den; val k = listOf(s, w, h, Store.int("wallSat"), Store.int("uiBlur"), Walls.own().toList()).joinToString(); var b by remember { mutableStateOf<Pair<ImageBitmap, ImageBitmap>?>(null) }
    LaunchedEffect(k) { val p = Walls.still(listOf(s), 1f, (w * d).roundToInt(), (h * d).roundToInt()); b = withContext(Icons.pool) { runCatching { p.value.let { it.asImageBitmap() to Walls.softOf(it).asImageBitmap() } }.getOrNull() } }
    Box(Modifier.fillMaxSize().background(Pal.fill)) { b?.let { Image(it.first, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }; if (Walls.moving(listOf(s))) MovingPicture(listOf(s), Modifier.fillMaxSize(), go = { L.front && !TryOut.open }); Over(b?.second); SmallHome(w) }
}
/** What lies between a wallpaper and the icons: the blur and the darkness you set. */
@Composable private fun Over(soft: ImageBitmap?) { val far = Store.int("wallBlur") / 100f; if (soft != null && far > 0) Image(soft, null, Modifier.fillMaxSize(), alpha = far, contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = Store.int("wallDim") / 100f))) }
/** Stays above the settings that change it, so every step shows at once. */
@Composable fun WallPeek() {
    if (Store.str("wallpaper") == PHONES) return; val l = Walls.slots()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 12.dp), Alignment.Center) { val ar = L.W / L.H; val h = min(min(L.H * .38f, 340f), (maxWidth.value - 12) / 2 / ar); val w = h * ar
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { l.forEachIndexed { i, x -> Box(Modifier.size(w.dp, h.dp).clip(round(20)).semantics(true) { contentDescription = if (l.size == 1) t("Preview") else if (i == 0) t("Light wallpaper") else t("Dark wallpaper") }) { OnScreen(Walls.shots(Showing(l, i))[0], w, h); if (l.size > 1) Badge(i) } } } }
}
@Composable private fun Tile(name: String, label: String, how: Int, on: Boolean, sign: String?, w: Float, f: () -> Unit) = Column(Modifier.fillMaxWidth().semantics(true) { selected = on }.tap(role = Role.RadioButton, fill = Color.Transparent, f = f), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
    Box(Modifier.size(w.dp, (w / .55f).dp).then(if (on) Modifier.border(3.dp, Pal.acc, round(19)).padding(5.dp) else Modifier).clip(round(16))) { WallThumb(name, how, Modifier.fillMaxSize())
        if (sign != null) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f)), Alignment.Center) { Gl(sign, 13.dp, Color.White) } }
    Tx(label, 12f, align = TextAlign.Center, w = if (on) 600 else 400, lines = 2)
}
/** The way to add something of your own. */
@Composable private fun Plus(label: String, w: Float, f: () -> Unit) = Column(Modifier.fillMaxWidth().tap(fill = Color.Transparent, f = f), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Box(Modifier.size(w.dp, (w / .55f).dp).clip(round(16)).background(Pal.fill), Alignment.Center) { Gl("plus", 26.dp, Pal.t2) }; Tx(label, 12f, align = TextAlign.Center, lines = 2) }
/** A set of your own, light on the left and dark on the right of a slanted cut. */
@Composable private fun DuoTile(d: Duo, on: Boolean, w: Float, f: () -> Unit) = Column(Modifier.fillMaxWidth().semantics(true) { selected = on }.tap(role = Role.RadioButton, fill = Color.Transparent, f = f), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
    Box(Modifier.size(w.dp, (w / .55f).dp).then(if (on) Modifier.border(3.dp, Pal.acc, round(19)).padding(5.dp) else Modifier).clip(round(16))) { WallThumb(d.light, 0, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().clip(SLANT)) { WallThumb(d.dark, 0, Modifier.fillMaxSize()); if (d.light == d.dark && Store.on("wallDark")) Box(Modifier.fillMaxSize().background(NIGHT)) }
        if (d.moves) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f)), Alignment.Center) { Gl("video", 13.dp, Color.White) } }
    Tx(Media.name(d.light), 12f, align = TextAlign.Center, w = if (on) 600 else 400, lines = 2)
}
private val SLANT = GenericShape { s, _ -> moveTo(s.width * .72f, 0f); lineTo(s.width, 0f); lineTo(s.width, s.height); lineTo(s.width * .28f, s.height); close() }
private val NIGHT = Color(0x73050818)

private val SIDES = listOf("Light", "Dark")
@Composable private fun BoxScope.Badge(i: Int) = Row(Modifier.align(Alignment.TopStart).padding(9.dp).clip(round(13)).background(Color.Black.copy(alpha = .5f)).padding(9.dp, 5.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Gl(if (i == 0) "sun" else "moon", 14.dp, Color.White); Tx(t(SIDES[i]), 13f, w = 600, c = Color.White) }
private fun clock(m: Int): String = LocalDate.now().atTime(m / 60 % 24, m % 60).format(java.time.format.DateTimeFormatter.ofPattern(if (Store.on("clock24")) "H:mm" else "h:mm a", Clock.loc))
private fun canMove() = SETS.filter { it !in NEVER_MOVES }.sortedByDescending { it in ALWAYS_MOVES }
private fun canStay() = SETS.filter { it !in ALWAYS_MOVES }

// ---------- the page ----------
@Composable fun WallsPage() {
    val ctx = LocalContext.current
    if (Store.str("wallpaper") == PHONES) { Grp { Column(Modifier.fillMaxWidth().padding(20.dp, 24.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { Gl("smartphone", 36.dp, Pal.acc); Tx(t("Your phone's own wallpaper is showing"), 18f, w = 700, align = TextAlign.Center); Tx(t("Choose one here instead to have it move, or change between light and dark."), 14.5f, c = Pal.t2, align = TextAlign.Center); Big(t("Choose a wallpaper")) { L.set("wallpaper", PAINTED[0]) } } }; return More() }
    val one = Store.on("wallOne"); val l = Walls.slots()
    Seg(listOf(true, false), one, name = { if (it) t("Always the same") else t("Light and dark") }) { L.set("wallOne", it) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 16.dp), Alignment.Center) {
        val ar = L.W / L.H; val h = min(min(if (ar > 1) 230f else 160f, (maxWidth.value - 14) / 2) / ar, 300f); val w = h * ar
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { l.forEachIndexed { i, x ->
            val on = !one && TryOut.slot == i
            Box(Modifier.size(w.dp, h.dp).then(if (on) Modifier.border(3.dp, Pal.acc, round(25)).padding(5.dp) else Modifier).clip(round(22)).then(if (one) Modifier.semantics(true) { contentDescription = t("Now %s", Media.name(x.name)) } else Modifier.semantics(true) { selected = on; contentDescription = if (i == 0) t("Light wallpaper, now %s", Media.name(x.name)) else t("Dark wallpaper, now %s", Media.name(x.name)) }.tap(fill = Color.Transparent) { TryOut.slot = if (on) 2 else i })) {
                val less = if (on) 10f else 0f; OnScreen(Walls.shots(Showing(l, i))[0], w - less, h - less); if (!one) Badge(i) } } }
    }
    Choose(l, one)
    if (!one) {
        Gh(t("Switch to dark")); Grp { Column(Modifier.fillMaxWidth().padding(16.dp, 14.dp), Arrangement.spacedBy(12.dp)) {
            val own = Store.str("wallWhen"); Seg(WALL_WHEN, own) { L.set("wallWhen", it); Walls.tick() }
            when (own) {
                "My times" -> { DayBar(l); Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for ((k, s) in listOf("wallFrom" to "Light from %s", "wallTo" to "Dark from %s")) Soft(t(s, clock(Store.int(k))), Modifier.weight(1f)) {
                    val v = Store.int(k); TimePickerDialog(L.act ?: ctx, if (Theme.dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert, { _, h, m -> if (!setTime(k, h * 60 + m)) L.toast(t("Light and dark need at least half an hour each")) }, v / 60, v % 60, Store.on("clock24")).show() } } }
                "At sunset" -> { val (up, down) = Walls.sun; if (Walls.knowsSun) Tx(t("Dark from sunset to sunrise. Today that is %s to %s.", clock(down), clock(up)), 14f, c = Pal.t2)
                    else { Tx(t("Dark from %s to %s, until FluidLauncher knows roughly where you are.", clock(down), clock(up)), 14f, c = Pal.t2); Soft(t("Use my area"), Modifier.fillMaxWidth()) { L.act?.need(listOf(Perms.LOCATION), t("Find out when the sun sets?")) { Weather.locate(ctx) { p -> Walls.tick(); if (p == null) L.toast(t("Your area couldn't be found")) } } } } }
                else -> Tx(t("Together with the dark theme."), 14f, c = Pal.t2)
            }
        } }
    }
    More()
}
@Composable private fun More() { Spacer(Modifier.height(14.dp)); Grp { NavRow(t("Look and movement"), t("Blur, colors, speed and lock screen. You see each change on your home screen."), "sliders-horizontal") { L.go("wallmore") } } }

private fun setTime(k: String, at: Int): Boolean { val from = if (k == "wallFrom") at else Store.int("wallFrom"); val to = if (k == "wallTo") at else Store.int("wallTo"); if (!Backs.fits(from, to)) return false; L.set(k, at); Walls.tick(); return true }

/** The whole day with both backgrounds in it. Either end can be dragged. */
@Composable private fun DayBar(l: List<Back>) = BoxWithConstraints(Modifier.fillMaxWidth().height(60.dp)) {
    val w = maxWidth.value; val a = Store.int("wallFrom"); val b = Store.int("wallTo"); val day = Backs.DAY; val knob = 26f
    fun x(m: Int) = knob / 2 + (w - knob) * m / day
    val parts = if (a < b) listOf(Triple(1, 0, a), Triple(0, a, b), Triple(1, b, day)) else listOf(Triple(0, 0, b), Triple(1, b, a), Triple(0, a, day))
    Box(Modifier.fillMaxSize().padding(horizontal = (knob / 2).dp, vertical = 6.dp).clip(round(14)))  { for ((i, from, to) in parts) if (to > from) Box(Modifier.offset((x(from) - knob / 2).dp).size(((w - knob) * (to - from) / day).dp, 48.dp)) { WallThumb(l[i].name, if (l[i].dark) 1 else 0, Modifier.fillMaxSize()); if (to - from > 150) Box(Modifier.align(Alignment.Center).size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = .45f)), Alignment.Center) { Gl(if (i == 0) "sun" else "moon", 16.dp, Color.White) } } }
    Box(Modifier.fillMaxSize().pointerInput(w) { awaitEachGesture {
        val d = awaitFirstDown(); fun at(px: Float) = ((((px / density - knob / 2) / (w - knob)).coerceIn(0f, 1f) * day / 15).roundToInt() * 15).coerceIn(0, day - 15)
        val k = if (abs(d.position.x / density - x(Store.int("wallFrom"))) <= abs(d.position.x / density - x(Store.int("wallTo")))) "wallFrom" else "wallTo"
        val c = awaitHorizontalTouchSlopOrCancellation(d.id) { ch, _ -> ch.consume() } ?: return@awaitEachGesture; setTime(k, at(c.position.x)); horizontalDrag(c.id) { setTime(k, at(it.position.x)); if (it.positionChange() != Offset.Zero) it.consume() }
    } })
    for ((k, name) in listOf("wallFrom" to "Light starts", "wallTo" to "Dark starts")) { val v = Store.int(k); Box(Modifier.offset((x(v) - knob / 2).dp).size(knob.dp, 60.dp).semantics { contentDescription = t(name); stateDescription = clock(v); progressBarRangeInfo = ProgressBarRangeInfo(v.toFloat(), 0f..1439f, 95); setProgress { setTime(k, it.roundToInt().coerceIn(0, 1439)) } }, Alignment.Center) { Box(Modifier.size(15.dp, 58.dp).clip(round(8)).background(Color.White).border(1.dp, Color.Black.copy(alpha = .25f), round(8)), Alignment.Center) { Box(Modifier.size(3.dp, 20.dp).background(Color(0xffb0b0b8))) } } }
}

// ---------- choosing one ----------
@Composable private fun MoveSeg(mv: Boolean, f: (Boolean) -> Unit) = Seg(listOf(true, false), mv, Modifier.padding(bottom = 14.dp), name = { if (it) t("Moving") else t("Still") }, pick = f)
/** The one list for everything: for light and dark together, or for just one of them. Things are added and removed right here. */
@Composable private fun Choose(l: List<Back>, one: Boolean) {
    val at = if (one) 0 else TryOut.slot; val both = at == 2; val now = if (both) l else listOf(l[at.coerceAtMost(l.lastIndex)]); val moves = now.any { it.move || Media[it.name]?.video == true }
    var mv by remember(at, one) { mutableStateOf(moves) }; var edit by remember { mutableStateOf(false) }
    val sets = if (both) Media.sets() else emptyList(); val mine = sets.filter { it.moves == mv }; val used = mine.firstOrNull { it.light == l[0].name && it.dark == l.last().name }
    val own = Media.shown().filter { m -> m.video == mv && sets.none { it.light == m.id || it.dark == m.id } }; val all = if (mv) canMove() else if (both) canStay() - OWN_COLORS else canStay(); val names = all.filter { Media.key(it, mv) !in Media.gone }
    val pair = l[0].name.takeIf { both && it == l[1].name && !l[0].dark && l[1].dark && l[0].move == l[1].move }; fun show(n: String) = TryOut.show(n, at == 1, mv && n in SETS)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { Gh(t("Choose a wallpaper"), true) }; Quiet(if (edit) t("Done") else t("Edit")) { edit = !edit } }
    Grp { Column(Modifier.padding(16.dp, 14.dp)) {
        if (!one) Seg(listOf(2, 0, 1), at, Modifier.padding(bottom = 9.dp), name = { listOf(t("Light"), t("Dark"), t("Both"))[it] }) { TryOut.slot = it }
        MoveSeg(mv) { mv = it }
        Tiles(listOf<Any>(Unit) + mine + own + names, 74f, gap = 12f) { n, w -> when (n) {
            is Duo -> Cut(edit, Media.name(n.light), { Media.remove(n); L.toast(t("Set removed")) { Media.put(n) } }) { DuoTile(n, n == used, w) { val was = Walls.choose(n); L.toast(t("Your set is on for light and dark")) { was() } } }
            is Medium -> Cut(edit, Media.name(n.id), { TryOut.delete(n) }) { Tile(n.id, Media.name(n.id), 0, now.all { it.name == n.id }, if (mv) "video" else null, w) { show(n.id) } }
            is String -> Cut(edit, t(n), { Media.hide(n, mv); L.toast(t("%s removed from the list", t(n))) { Media.back(n, mv) } }) {
                val on = if (both) pair == n && l[0].move == mv else now[0].name == n && now[0].move == mv
                Tile(n, t(n), if (both) 2 else if (if (on) now[0].dark else at == 1) 1 else 0, on, if (mv) "play" else null, w) { if (both) { val was = Walls.choose(n, null, false, mv); L.toast(t("%s is set for light and dark", t(n))) { was() } } else show(n) } }
            else -> Plus(if (mv) t("Your video") else t("Your photo"), w) { if (both) Draft.start(mv) else L.act?.pickMedia(mv) { show(it.id) } } } }
        if (used != null && !edit) Soft(t("Edit your set"), Modifier.fillMaxWidth().padding(top = 12.dp)) { Draft.now = Draft(used.light, used.dark, used); L.go("wallset") }
        if (edit && Media.gone.isNotEmpty()) Soft(t("Bring back removed ones"), Modifier.fillMaxWidth().padding(top = 12.dp)) { Media.allBack() }
    } }
}
/** While editing, a tap takes something out of the list. */
@Composable private fun Cut(on: Boolean, name: String, f: () -> Unit, tile: @Composable () -> Unit) = if (!on) tile() else Box {
    Box(Modifier.clearAndSetSemantics { }) { tile() }
    Box(Modifier.matchParentSize().clip(round(16)).semantics { contentDescription = t("Remove %s", name) }.tap(fill = Color.Transparent, f = f)) { Box(Modifier.padding(6.dp).size(26.dp).clip(CircleShape).background(Pal.red), Alignment.Center) { Gl("minus", 15.dp, Color.White, w = 3f) } }
}

// ---------- a set of your own ----------
/** A set being made or changed. [old] is what it was. */
class Draft(light: String, dark: String, val old: Duo?) { var light by mutableStateOf(light); var dark by mutableStateOf(dark)
    companion object { var now: Draft? = null
        /** Asks for the light one, a video or a photo. The dark one starts as the same. */
        fun start(video: Boolean?) { L.act?.pickMedia(video) { m -> TryOut.show(m.id, false, false) { now = Draft(m.id, m.id, null); if (L.nav.lastOrNull() != "wallset") L.go("wallset") } } } } }
@Composable fun DuoPage() {
    val x = Draft.now?.takeIf { Media[it.light] != null && Media[it.dark] != null } ?: return Big(t("Choose a photo or video")) { Draft.start(null) }
    val same = x.light == x.dark; val l = listOf(Back("", x.light, false, false, false, null, null), Back("", x.dark, true, false, true, null, null))
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 16.dp), Alignment.Center) {
        val ar = L.W / L.H; val h = min(min(if (ar > 1) 230f else 160f, (maxWidth.value - 14) / 2) / ar, 300f); val w = h * ar
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { l.forEachIndexed { i, b ->
            Column(Modifier.width(w.dp).clip(round(22)).semantics(true) { contentDescription = if (i == 0) t("Change the light one, now %s", Media.name(b.name)) else t("Change the dark one, now %s", Media.name(b.name)) }.tap(fill = Color.Transparent) { L.act?.pickMedia { n -> TryOut.show(n.id, i == 1, false) { if (i == 1) x.dark = n.id else { if (x.light == x.dark) x.dark = n.id; x.light = n.id } } } }, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(w.dp, h.dp).clip(round(22))) { OnScreen(Walls.shots(Showing(l, i))[0], w, h); Badge(i) }
                Box(Modifier.fillMaxWidth().heightIn(min = 38.dp).clip(round(19)).background(Pal.fill), Alignment.Center) { Tx(t("Change"), 15f, w = 600, c = Pal.acc) } } } }
    }
    if (same) Tx(if (Store.on("wallDark")) t("At night it's the same one, a little darker. Tap Change to use another.") else t("The same one day and night. Tap Change to use another."), 14.5f, Modifier.fillMaxWidth().padding(12.dp, 0.dp, 12.dp, 14.dp), c = Pal.t2, align = TextAlign.Center)
    Big(if (x.old == null) t("Add this set") else t("Save"), Modifier.fillMaxWidth()) { val d = Duo(x.old?.id ?: "set${System.currentTimeMillis()}", x.light, x.dark); Media.put(d); val was = Walls.choose(d); L.backInSettings(); L.toast(t("Your set is on for light and dark")) { x.old?.let { Media.put(it) }; was() } }
    if (x.old != null) { Spacer(Modifier.height(10.dp)); Soft(t("Delete this set"), Modifier.fillMaxWidth(), Pal.red) { Media.remove(x.old); L.backInSettings(); L.toast(t("Set deleted")) { Media.put(x.old) } } }
}

// ---------- seeing it on the whole screen, and placing it ----------
/** A background tried out on the whole screen. Nothing is kept until it's used. */
object TryOut {
    /** Which one is being changed: light (0), dark (1) or both (2). */
    var slot by mutableIntStateOf(2)
    class At(val name: String, dark: Boolean, val move: Boolean, val m: Medium?, val then: (() -> Unit)? = null) {
        var dark by mutableStateOf(dark); var fit by mutableStateOf(m?.fit(L.W, L.H) ?: Placing()); var from by mutableIntStateOf(m?.from ?: 0); var to by mutableIntStateOf(m?.to ?: 0)
        val keys = if (name != OWN_COLORS) emptyList() else if (dark) listOf("wC", "wD") else listOf("wA", "wB"); val colors = mutableStateListOf<String>().also { l -> l += keys.map { Store.str(it) } }
        fun own() = Walls.own().also { o -> keys.forEachIndexed { i, _ -> o[(if (dark) 2 else 0) + i] = hex(colors[i]) } }
        val shot get() = Walls.Shot(Back("", name, dark, move, false, null, null), m, null)
    }
    var now by mutableStateOf<At?>(null); private set
    /** Whether your icons are in front of it. */
    var icons by mutableStateOf(true)
    val open get() = now != null
    fun show(name: String, dark: Boolean, move: Boolean, then: (() -> Unit)? = null) { now = At(name, dark, move, Media[name], then) }
    fun cancel() { now = null }
    fun use(two: Boolean) {
        val a = now ?: return; now = null; val old = a.m; val was = a.keys.associateWith { Store.set[it] }; val one = Store.on("wallOne"); val both = !one && (two || slot == 2)
        if (a.m != null) Media.put(a.m.with(L.W, L.H, a.fit).copy(from = a.from, to = a.to)); a.keys.forEachIndexed { i, k -> Store.put(k, a.colors[i]) }; if (a.then != null) return a.then.invoke()
        val back = Walls.choose(a.name, if (both) 2 else if (one) 0 else slot, a.dark, a.move)
        L.toast(if (one) t("Wallpaper set") else if (both) t("Set for light and dark") else if (slot == 0) t("Set as light wallpaper") else t("Set as dark wallpaper")) { if (old != null) Media.put(old); was.forEach { (k, v) -> Store.put(k, v) }; back() }
    }
    fun delete() { val m = now?.m ?: return; now = null; delete(m) }
    fun delete(m: Medium) { val back = Walls.hold(); Media.remove(m); Walls.gone(m); L.toast(t("%s deleted", Media.name(m.id).let { m.name.ifEmpty { it } })) { Media.put(m); back() } }
}

@Composable fun LookView() {
    val a = TryOut.now ?: return; val inn = remember(a) { UiSpring(0f) }; LaunchedEffect(a) { inn.go(1f, "nav") }; val m = a.m; val moves = a.move && !Theme.still
    Box(Modifier.fillMaxSize().graphicsLayer { val v = inn.x; alpha = v.coerceIn(0f, 1f); scaleX = .94f + .06f * v; scaleY = scaleX }.background(Color.Black).pointerInput(a) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }) {
        if (m != null) MediaLook(a, m) else {
            val own = a.own(); val k = own.toList(); var b by remember(a) { mutableStateOf<Pair<ImageBitmap, ImageBitmap>?>(null) }
            val dark = a.dark; LaunchedEffect(a, k, dark) { val w = (L.W * L.den).roundToInt(); val h = (L.H * L.den).roundToInt(); b = withContext(Icons.pool) { val s = min(1f, 1080f / min(w, h)); val x = Bitmap.createBitmap((w * s).roundToInt(), (h * s).roundToInt(), Bitmap.Config.ARGB_8888); Paints.draw(android.graphics.Canvas(x), a.name, x.width.toFloat(), x.height.toFloat(), dark, Paints.start(a.name), own); x.asImageBitmap() to Walls.softOf(x).asImageBitmap() } }
            val sat = rich(); b?.let { Image(it.first, Media.name(a.name), Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = sat) }; if (moves) MovingPicture(listOf(a.shot), Modifier.fillMaxSize(), own = own, time = remember(a) { FilmTime(0.0) })
            val far = Store.int("wallBlur") / 100f; if (far > 0) b?.let { Image(it.second, null, Modifier.fillMaxSize(), alpha = far, contentScale = ContentScale.Crop, colorFilter = sat) }
        }
        Over(null); if (TryOut.icons) SmallHome(L.W)
        val dim = Color.Black.copy(alpha = .5f)
        Row(Modifier.fillMaxWidth().padding(start = (L.inL + 14).dp, end = (L.inR + 14).dp, top = (max(L.inT, 8f) + 6).dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconBtn("x", t("Cancel"), c = Color.White, bg = dim) { TryOut.cancel() }
            IconBtn(if (TryOut.icons) "eye-off" else "eye", if (TryOut.icons) t("Hide the icons") else t("Show the icons"), c = Color.White, bg = dim) { TryOut.icons = !TryOut.icons }
            if (m != null) { Box(Modifier.heightIn(min = 44.dp).clip(round(22)).background(dim).tap { a.fit = Placing(whole = !a.fit.whole) }.padding(18.dp, 8.dp), Alignment.Center) { Tx(if (a.fit.whole) t("Fill the screen") else t("Show all of it"), 15f, w = 600, c = Color.White) }; IconBtn("trash-2", t("Delete %s", Media.name(m.id)), c = Color.White, bg = dim) { TryOut.delete() } }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .6f)))).padding(start = (L.inL + 16).dp, end = (L.inR + 16).dp, top = 26.dp, bottom = (max(L.inB, 8f) + 12).dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                if (m != null) Tx(t("Drag to move, pinch to zoom"), 14f, c = Color.White)
                if (m?.video == true) { Trim(a, m); Tx(t("Plays %s to %s, without sound", secs(a.from), secs(a.to)), 14f, c = Color.White) }
                if (m == null && a.keys.isEmpty()) Seg(listOf(false, true), a.dark, Modifier.clip(round(15)).background(Pal.p), name = { if (it) t("Dark version") else t("Light version") }) { a.dark = it }
                if (a.keys.isNotEmpty()) { var i by remember(a) { mutableIntStateOf(0) }; Column(Modifier.fillMaxWidth().clip(round(24)).background(Pal.p).padding(14.dp)) { Seg(listOf(0, 1), i, name = { if (it == 0) t("Top color") else t("Bottom color") }) { i = it }; key(i) { ColorPick(if (i == 0) t("Top color") else t("Bottom color"), a.colors[i]) { a.colors[i] = it } } } }
                val one = Store.on("wallOne") || a.then != null || TryOut.slot == 2; Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (!one) Box(Modifier.weight(1f).heightIn(min = 50.dp).clip(round(25)).background(dim).border(1.dp, Color.White.copy(alpha = .4f), round(25)).tap { TryOut.use(true) }.padding(12.dp, 8.dp), Alignment.Center) { Tx(t("Use for both"), 16f, w = 600, c = Color.White, align = TextAlign.Center) }
                    Big(if (one && !Store.on("wallOne") && a.then == null) t("Use for both") else if (one) t("Use this") else if (TryOut.slot == 0) t("Use for light") else t("Use for dark"), Modifier.weight(1f)) { TryOut.use(false) } }
            }
        }
    }
}
/** The color strength that is set. */
private fun rich(): ColorFilter? = Store.int("wallSat").let { if (it == 100) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(it / 100f) }) }
private fun secs(ms: Int) = "%d:%02d".format(java.util.Locale.getDefault(), ms / 60000, ms / 1000 % 60)

@Composable private fun MediaLook(a: TryOut.At, m: Medium) {
    var b by remember(a) { mutableStateOf<Pair<ImageBitmap, ImageBitmap>?>(null) }; LaunchedEffect(a) { b = withContext(Icons.pool) { Media.still(m, 2600)?.let { it.asImageBitmap() to Media.edges(it).asImageBitmap() } }; if (b == null) { L.toast(t("That picture couldn't be opened. Try another one.")); TryOut.cancel() } }
    val sat = rich(); val far = Store.int("wallBlur") / 100f * L.W * Store.int("uiBlur") / 510f
    fun go(w: Float, h: Float, dx: Float, dy: Float, z: Float) { val f = if (z != 1f) Backs.zoom(a.fit, a.fit.zoom * z) else a.fit; a.fit = Backs.drag(m.w.toFloat(), m.h.toFloat(), w, h, f, dx, dy) }
    Box(Modifier.fillMaxSize().semantics { contentDescription = Media.name(m.id); val w = L.W * L.den; val h = L.H * L.den; fun act(s: String, f: () -> Unit) = CustomAccessibilityAction(s) { f(); true }
        customActions = listOf(act(t("Zoom in")) { go(w, h, 0f, 0f, 1.15f) }, act(t("Zoom out")) { go(w, h, 0f, 0f, 1 / 1.15f) }, act(t("Move left")) { go(w, h, -w / 10, 0f, 1f) }, act(t("Move right")) { go(w, h, w / 10, 0f, 1f) }, act(t("Move up")) { go(w, h, 0f, -h / 10, 1f) }, act(t("Move down")) { go(w, h, 0f, h / 10, 1f) }) }
        // A pinch in small steps would round to nothing, so the zoom is kept with its fraction meanwhile.
        .pointerInput(a) { var z = a.fit.zoom.toFloat(); awaitEachGesture { awaitFirstDown(false); z = a.fit.zoom.toFloat(); do { val e = awaitPointerEvent(); if (e.changes.any { it.isConsumed }) break; val by = e.calculateZoom(); val p = e.calculatePan(); if (by != 1f) { z = (z * by).coerceIn(if (a.fit.whole) 50f else 100f, 400f); a.fit = Backs.zoom(a.fit, z) }; if (p != Offset.Zero) go(size.width.toFloat(), size.height.toFloat(), p.x, p.y, 1f); e.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() } } while (e.changes.any { it.pressed }) } }
        .pointerInput(a) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { val d = e.changes[0].scrollDelta.y; a.fit = Backs.zoom(a.fit, a.fit.zoom * if (d < 0) 1.08f else .92f); e.changes.forEach { it.consume() } } } } }
        // Follows your fingers, so it is softened as it is drawn. Phones before Android 12 can't do that and show it sharp here.
        .then(if (far > .5f) Modifier.blur(far.dp) else Modifier).drawBehind { val (x, soft) = b ?: return@drawBehind; val q = Backs.box(m.w.toFloat(), m.h.toFloat(), size.width, size.height, a.fit)
            if (q[2] < size.width - 1 || q[3] < size.height - 1) drawImage(soft, dstOffset = IntOffset((-size.width * .1f).toInt(), (-size.height * .1f).toInt()), dstSize = IntSize((size.width * 1.2f).toInt(), (size.height * 1.2f).toInt()), filterQuality = FilterQuality.Medium, colorFilter = sat)
            drawImage(x, dstOffset = IntOffset(q[0].roundToInt(), q[1].roundToInt()), dstSize = IntSize(q[2].roundToInt(), q[3].roundToInt()), filterQuality = FilterQuality.Medium, colorFilter = sat) }) {
        if (m.video) MovingPicture(listOf(a.shot), Modifier.fillMaxSize(), time = remember(a) { FilmTime(a.from / 1000.0) }, fit = a.fit, part = a.from..a.to)
    }
}

/** Stills along a video with a handle at each end of the part that plays. */
@Composable private fun Trim(a: TryOut.At, m: Medium) = BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp)) {
    val w = maxWidth.value; val knob = 22f; val pics = remember(m.id) { mutableStateMapOf<Int, ImageBitmap>() }; LaunchedEffect(m.id) { withContext(Icons.pool) { Media.strip(m, 7) { i, b -> pics[i] = b.asImageBitmap() } } }; val least = min(1000, m.long / 2)
    fun x(ms: Int) = knob / 2 + (w - knob) * ms / m.long
    fun set(first: Boolean, ms: Int) { if (first) a.from = ms.coerceIn(0, a.to - least) else a.to = ms.coerceIn(a.from + least, m.long) }
    Row(Modifier.fillMaxSize().padding(horizontal = (knob / 2).dp, vertical = 4.dp).clip(round(12)).background(Color(0xff2a2a30)).drawWithContent { drawContent(); val p = density; fun q(ms: Int): Float { return (x(ms) - knob / 2) * p }; drawRect(Color.Black.copy(alpha = .62f), size = Size(q(a.from), size.height)); drawRect(Color.Black.copy(alpha = .62f), Offset(q(a.to), 0f), Size(size.width - q(a.to), size.height)) }) { for (i in 0 until 7) Box(Modifier.weight(1f).fillMaxHeight()) { pics[i]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }
    Box(Modifier.fillMaxSize().pointerInput(a, w) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); val px = d.position.x / density; val first = abs(px - x(a.from)) <= abs(px - x(a.to)); fun at(p: Float): Int { return ((p / density - knob / 2) / (w - knob) * m.long).toInt() }; drag(d.id) { set(first, at(it.position.x)); it.consume() } } })
    for (first in listOf(true, false)) { val v = if (first) a.from else a.to; Box(Modifier.offset((x(v) - knob / 2).dp).size(knob.dp, 56.dp).semantics { contentDescription = if (first) t("Start") else t("End"); stateDescription = secs(v); progressBarRangeInfo = ProgressBarRangeInfo(v.toFloat(), 0f..m.long.toFloat()); setProgress { set(first, it.toInt()); true } }, Alignment.Center) { Box(Modifier.size(12.dp, 54.dp).clip(round(6)).background(Color.White), Alignment.Center) { Box(Modifier.size(2.5.dp, 18.dp).background(Color(0xffb0b0b8))) } } }
}
