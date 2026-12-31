package io.github.lin8x.fluidlauncher.ui

import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.ColorMatrixColorFilter
import android.graphics.SurfaceTexture
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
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
    private var film: Film? = null; private var reel: Reel? = null; private var here = false
    var go = true; set(v) { if (field != v) { field = v; film?.go = v; reel?.go = v } }
    var wait = false; set(v) { if (field != v) { field = v; film?.wait = v } }
    var fit: Placing? = null; set(v) { field = v; if (reel != null) place(width, height) }
    var part: IntRange? = null; set(v) { val was = field; field = v; val r = reel; if (r != null && v != null && v != was) { r.from = v.first; r.till = v.last; r.to(if (was != null && was.last != v.last && was.first == v.first) max(v.first, v.last - 1200) else v.first) } }
    init { isOpaque = false; alpha = .01f; surfaceTextureListener = this; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    private fun come() { if (!here) { here = true; if (fade) animate().alpha(1f).setDuration(500).start() else alpha = 1f } }
    /** Landscapes are soft anyway, so a big screen doesn't need every pixel of them painted 30 times a second. */
    private fun size(st: SurfaceTexture, w: Int, h: Int): Pair<Int, Int> { val s = min(1f, 900f / min(w, h)); val a = max(1, (w * s).roundToInt()); val b = max(1, (h * s).roundToInt()); st.setDefaultBufferSize(a, b); return a to b }
    /** A video fills its view, so the view is told where the video belongs, and which part of it is kept. */
    private fun place(w: Int, h: Int) { val m = shots[0].m ?: return; if (w <= 0 || h <= 0) return; val f = fit ?: m.fit(L.W, L.H); val a = w.toFloat(); val b = h.toFloat(); val iw = m.w.toFloat(); val ih = m.h.toFloat()
        setTransform(Media.matrix(Backs.lay(iw, ih, a, b, f), a, b)); val r = Media.around(Backs.spot(iw, ih, a, b, f), a, b); clipBounds = android.graphics.Rect(max(0f, r.left).roundToInt(), max(0f, r.top).roundToInt(), min(a, r.right).roundToInt(), min(b, r.bottom).roundToInt()); invalidate()
        val far = shots[0].shade.blur; if (Build.VERSION.SDK_INT >= 31 && far > 0) { val k = Walls.effect(far, a, b); setRenderEffect(android.graphics.RenderEffect.createBlurEffect(k, k, android.graphics.Shader.TileMode.CLAMP)) } }
    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        val m = shots[0].m?.takeIf { it.video }
        if (m != null) { place(w, h); Walls.tone(shots[0])?.let { setLayerPaint(android.graphics.Paint().apply { colorFilter = ColorMatrixColorFilter(it) }) }; reel = Reel(Surface(st), m, time) { come() }.also { it.go = go; part?.let { p -> it.from = p.first; it.till = p.last } } }
        else { val (a, b) = size(st, w, h); film = Film(Surface(st), a, b, time, { c, x, y, t -> Walls.frame(c, shots, mix, own, x, y, t) }, { come() }).also { it.go = go; it.speed = Store.int("wallSpeed") / 100f } }
    }
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { if (film != null) size(st, w, h) else place(w, h) }
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { reel?.stop(); reel = null; val f = film ?: return true; film = null; f.stop { st.release() }; return false }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
}

/** Where each background stopped moving, so it goes on from there. */
private val times = HashMap<String, FilmTime>()
@Composable internal fun MovingPicture(l: List<Walls.Shot>, m: Modifier, mix: Float = 1f, own: IntArray = Walls.own(), time: FilmTime = remember(l[0].b.id) { times.getOrPut(l[0].b.id) { FilmTime(0.0) } }, fade: Boolean = true, fit: Placing? = null, part: IntRange? = null, wait: () -> Boolean = { false }, go: () -> Boolean = { true }) {
    val k = listOf(l, mix, Store.int("wallSpeed"), own.toList()).joinToString()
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
    val k = listOf(name, how, Store.memo["photoN"], if (name == OWN_COLORS) Walls.own().toList() else Media[name]?.up?.plain).joinToString(); var b by remember(k) { mutableStateOf(Walls.cached(name, how)) }
    LaunchedEffect(k) { if (b == null) b = withContext(Icons.pool) { Walls.thumb(name, how) } }
    val x = b; if (x == null) Box(m.background(Pal.fill)) else Image(x, null, m, contentScale = ContentScale.Crop)
}
/** One background with everything that is set for it, behind your own icons. It moves if it does on the home screen. */
@Composable private fun OnScreen(s: Walls.Shot, w: Float, h: Float, lock: Boolean = false) {
    val d = L.den; val k = listOf(s, w, h, Walls.own().toList()).joinToString(); var b by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(k) { val p = Walls.still(listOf(s), 1f, (w * d).roundToInt(), (h * d).roundToInt()); b = withContext(Icons.pool) { runCatching { p.value.asImageBitmap() }.getOrNull() } }
    Box(Modifier.fillMaxSize().background(Pal.fill)) { b?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }; if (!lock && Walls.moving(listOf(s))) MovingPicture(listOf(s), Modifier.fillMaxSize(), go = { L.front && !TryOut.open }); if (lock) LockFace(w) else SmallHome(w) }
}
/** The date and the time, the way a lock screen has them. */
@Composable internal fun LockFace(w: Float) { val g = L.geo; val s = w / g.W; Box(Modifier.fillMaxSize().clearAndSetSemantics { }) { Column(Modifier.wrapContentSize(Alignment.TopStart, true).size(g.W.dp, g.H.dp).graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = s; scaleY = s }.padding(top = (g.H * .09f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val d = LocalDate.now(); Tx(d.format(java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(Clock.loc, "EEEEMMMMd"), Clock.loc)), min(20f, g.H * .05f), w = 600, c = Color.White, scale = false)
    Tx(java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern(if (Store.on("clock24")) "H:mm" else "h:mm", Clock.loc)), min(g.W * .25f, g.H * .28f), w = 600, c = Color.White.copy(alpha = .93f), scale = false) } } }
/** Stays above the settings that change it, so every step shows at once. */
@Composable fun WallPeek() {
    if (Store.str("wallpaper") == PHONES) return; val l = Walls.slots()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 12.dp), Alignment.Center) { val ar = L.W / L.H; val h = min(min(L.H * .38f, 340f), (maxWidth.value - 12) / 2 / ar); val w = h * ar
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { l.forEachIndexed { i, x -> Box(Modifier.size(w.dp, h.dp).clip(round(20)).semantics(true) { contentDescription = if (l.size == 1) t("Preview") else if (i == 0) t("Light wallpaper") else t("Dark wallpaper") }) { OnScreen(Walls.shots(Showing(l, i))[0], w, h); if (l.size > 1) Badge(i) } } } }
}
@Composable private fun Tile(name: String, how: Int, on: Boolean, sign: String?, w: Float, f: () -> Unit) = Box(Modifier.size(w.dp, (w * 1.8f).dp).then(if (on) Modifier.border(3.dp, Pal.acc, round(21)).padding(6.dp) else Modifier).clip(round(if (on) 15 else 18)).semantics(true) { selected = on; contentDescription = Media.name(name) }.tap(fill = Color.Transparent, f = f)) { WallThumb(name, how, Modifier.fillMaxSize())
    if (sign != null) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).heightIn(min = 24.dp).widthIn(min = 24.dp).clip(round(12)).background(Color.Black.copy(alpha = .5f)).padding(horizontal = 6.dp), Alignment.Center) { if (sign == "GIF") Tx(sign, 11f, w = 700, c = Color.White, scale = false) else Gl(sign, 12.dp, Color.White) }
}
/** The way to add something of your own. */
@Composable private fun Plus(w: Float, f: () -> Unit) { val what = t("Add a photo, video or GIF"); Column(Modifier.size(w.dp, (w * 1.8f).dp).clip(round(18)).background(Pal.fill).semantics(true) { contentDescription = what }.tap(fill = Color.Transparent, f = f), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Gl("plus", 28.dp, Pal.acc); Tx(t("Add"), 14f, Modifier.clearAndSetSemantics { }, 600, Pal.acc) } }

private val SIDES = listOf("Light", "Dark")
@Composable private fun BoxScope.Badge(i: Int) = Row(Modifier.align(Alignment.TopStart).padding(9.dp).clip(round(13)).background(Color.Black.copy(alpha = .5f)).padding(9.dp, 5.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Gl(if (i == 0) "sun" else "moon", 14.dp, Color.White); Tx(t(SIDES[i]), 13f, w = 600, c = Color.White) }
private fun clock(m: Int): String = LocalDate.now().atTime(m / 60 % 24, m % 60).format(java.time.format.DateTimeFormatter.ofPattern(if (Store.on("clock24")) "H:mm" else "h:mm a", Clock.loc))

// ---------- the page ----------
/** What you have now, and one grid with everything there is. A tap shows one of them large. */
@Composable fun WallsPage() {
    val phone = Store.str("wallpaper") == PHONES; val l = if (phone) emptyList() else Walls.slots(); val k = Walls.lock(); val two = l.size > 1 || k.size > 1; val night = if (Theme.dark) 1 else 0; var day by remember { mutableIntStateOf(night) }
    if (two) Box(Modifier.fillMaxWidth().padding(top = 8.dp), Alignment.Center) { Box(Modifier.widthIn(max = 280.dp)) { Seg(SIDES, SIDES[day]) { day = SIDES.indexOf(it) } } }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 22.dp), Alignment.Center) {
        val ar = L.W / L.H; val h = min(min(L.H * .36f, 300f), (min(maxWidth.value, 680f) - 28) / 2 / ar); val w = h * ar
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { listOf(l to t("Home screen"), k to t("Lock screen")).forEachIndexed { i, (all, name) -> val at = min(day, all.size - 1); val x = all.getOrNull(at); val says = if (x == null) t("%s, your phone's own", name) else t("%s, now %s", name, Media.name(x.name))
            Column(Modifier.clip(round(24)).semantics(true) { contentDescription = says }.tap(fill = Color.Transparent) { if (x != null) TryOut.show(x.name, x) else L.toast(if (i == 0) t("Pick one below, tap Set, then Home screen") else t("Pick one below, tap Set, then Lock screen")) }, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(w.dp, h.dp).clip(round(24))) { if (x != null) OnScreen(Walls.shots(Showing(all, at))[0], w, h, i == 1) else Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xff4b5563), Color(0xff1f2937))))) { if (i == 0) SmallHome(w) else LockFace(w); if (i == 1) Tx(t("Your phone's own"), 12.5f, Modifier.align(Alignment.BottomCenter).padding(8.dp, 18.dp).clearAndSetSemantics { }, c = Color.White.copy(alpha = .8f)) } }
                Tx(name, 14f, Modifier.padding(bottom = 4.dp).clearAndSetSemantics { }, 600, Pal.t2) } } }
    }
    val used = (l + k).map { it.name }; val all = Media.shown().map { it.id } + SETS.filter { it !in Media.gone }.sortedByDescending { it in ALWAYS_MOVES }
    Tiles(listOf("") + all, 92f, gap = 10f) { n, w -> if (n.isEmpty()) Plus(w) { L.act?.pickMedia { TryOut.show(it.id) } } else { val m = Media[n]; Tile(n, night, n in used, if (m?.gif == true) "GIF" else if (m?.video == true || n in ALWAYS_MOVES) "play" else null, w) { TryOut.show(n) } } }
    Spacer(Modifier.height(20.dp)); Grp { NavRow(t("Options")) { L.go("wallmore") } }
}

// ---------- options ----------
/** When light turns dark. Nothing to choose while one wallpaper is always on. */
@Composable fun WallTimes() {
    val ctx = LocalContext.current; val l = (if (Store.str("wallpaper") == PHONES) emptyList() else Walls.slots()).takeIf { it.size > 1 } ?: Walls.lock().takeIf { it.size > 1 } ?: return
    Gh(t("Switch to dark"), true); Grp { Column(Modifier.fillMaxWidth().padding(16.dp, 14.dp), Arrangement.spacedBy(12.dp)) {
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
@Composable fun WallsBack() {
    if (Walls.lock().isNotEmpty()) { Spacer(Modifier.height(14.dp)); Grp { NavRow(t("Stop changing the lock screen"), t("It keeps the picture it has now."), end = null) { val back = Walls.freeLock(); L.toast(t("The lock screen is left alone now"), back) } } }
    if (Media.gone.isEmpty()) return; Spacer(Modifier.height(14.dp)); Grp { NavRow(t("Bring back removed wallpapers"), end = null) { Media.allBack(); L.toast(t("They are back in the list")) } } }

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
