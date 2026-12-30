package io.github.lin8x.fluidlauncher.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** How far the wallpaper and the home screen step back for whatever is open in front of them. Read while drawing. */
object Behind {
    private val L = Launcher
    private fun app(): Float { var a = 0f; for (w in L.wins) a = max(a, w.amt); return a }
    private fun fold() = if (L.folder != null && L.folderStyle != "Popup window") L.fP.x else 0f
    private fun lib() = max(L.dP.x, L.sideOff()).coerceIn(0f, 1f)
    private fun most() = maxOf(app(), fold(), max(L.sP.x, lib())).coerceIn(0f, 1f)
    fun blur(): Float { val m = most(); val l = lib(); val see = Store.str("libBg") == "See-through"; val w = Store.int("wallBlur") / 100f; return if (l > 0 && l == m && see) w else maxOf(m * Store.int("bhBlur") / 100f, w, if (see) 0f else l).coerceIn(0f, 1f) }
    fun dim(): Float { val m = most(); val l = lib(); return (m * .32f * Store.int("bhDim") / 100f + Store.int("wallDim") / 100f + l * (if (Store.str("libBg") == "Solid") .9f else (Store.int("libDim") - 28) / 100f) + if (Walls.soft == null) m * .25f else 0f).coerceIn(0f, .95f) }
    /** How much of the wallpaper's light is left once something is open all the way. */
    fun left(lib: Boolean = false) = 1 - (.32f * Store.int("bhDim") / 100f + Store.int("wallDim") / 100f + (if (lib) if (Store.str("libBg") == "Solid") .9f else (Store.int("libDim") - 28) / 100f else 0f) + if (Walls.soft == null) .25f else 0f).coerceIn(0f, .95f)
    fun zoom(): Float { val z = Store.int("bhZoom") / 100f; val f = L.dP.x; return (1 - app() * .12f * sz("open") * z) * (1 - fold() * .1f * sz("folder") * z) * (1 - L.sP.x.coerceIn(0f, 1.2f) * .06f * sz("search") * z) * (1 - f * .08f * z) }
    fun show(): Float = ((1 - smooth(fold() * 1.8f)) * (1 - smooth(L.sP.x * 1.5f)) * (1 - smooth(L.dP.x * 1.6f))).coerceIn(0f, 1f)
    fun wall() = maxOf(app(), fold().coerceIn(0f, 1f) * .5f, L.wz.x)
}

@Composable fun Screen() {
    val d = LocalDensity.current; val L = Launcher
    CompositionLocalProvider(LocalDensity provides Density(d.density, 1f), androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().then(Touch.root)) {
            if (L.W <= 0f) return@Box
            Box(Modifier.fillMaxSize().graphicsLayer { val b = L.mP.x; renderEffect = if (Build.VERSION.SDK_INT >= 31 && b > .02f && L.menu != null && !Theme.solid) BlurEffect(22 * b * density, 22 * b * density, TileMode.Clamp) else null }) {
                Wallpaper(); HomeLayer(); FolderView(); DrawerView(); SearchView()
            }
            EditBar(); Leavers()
            for (w in L.wins) key(w) { WinView(w) }
            MenuView(); SheetView(); DragView(); HintBar(); ToastView()
            L.pad?.let { q -> PadPage(q) }
            SetupView(); AskView()
        }
    }
}

// ---------- wallpaper ----------
@Composable private fun Wallpaper() {
    val L = Launcher; val w = L.W; val h = L.H; val dark = Theme.dark; Store.rev
    val name = Store.str("wallpaper"); LaunchedEffect(w, h, name, dark, Store.on("wallDark"), Store.int("wallSat") to Store.int("uiBlur"), Store.str("wA"), Store.str("wB"), Store.memo["photoN"]) { Walls.update((w * L.den).roundToInt(), (h * L.den).roundToInt()) }
    val style = st("wall"); var dx by remember { mutableFloatStateOf(0f) }; var dy by remember { mutableFloatStateOf(0f) }; val ctx = LocalContext.current; val busy = L.wins.any { !it.closing }
    DisposableEffect(style, L.front, busy) {
        if (style == "Drift" && L.front && !busy) { var t = 0.0; Ticker.loop("drift") { t += it * .17 * Store.int("speed") / 100; dx = sin(t).toFloat(); dy = cos(t * .7).toFloat() } }
        val sm = ctx.getSystemService(SensorManager::class.java); val s = if (style == "Tilt with phone" && L.front && !busy) sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) else null
        val got = object : SensorEventListener { override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
            override fun onSensorChanged(e: SensorEvent) { val x = lerp(dx, (e.values[0] / 5f).coerceIn(-1f, 1f), .12f); val y = lerp(dy, ((e.values[1] - 6) / 5f).coerceIn(-1f, 1f), .12f); if (abs(x - dx) > .002f || abs(y - dy) > .002f) { dx = x; dy = y } } }
        if (s != null) sm.registerListener(got, s, SensorManager.SENSOR_DELAY_GAME)
        onDispose { Ticker.loop("drift", null); if (s != null) sm.unregisterListener(got) }
    }
    val pic = Walls.pic; val soft = Walls.soft
    Box(Modifier.fillMaxSize().graphicsLayer {
        val k = sz("wall"); val d = density
        when (style) { "Zoom" -> { scaleX = 1.02f + Behind.wall().coerceAtLeast(-.1f) * .16f * k; scaleY = scaleX }; "Slide with pages" -> { scaleX = 1.18f; scaleY = 1.18f; val c = max(1, L.hi - L.lo); translationX = -((L.pos.x - L.lo) / c - .5f) * w * .16f * min(1.1f, k) * d }
            "Drift" -> { scaleX = 1.16f; scaleY = 1.16f; translationX = dx * w * .06f * min(k, 1.3f) * d; translationY = dy * h * .04f * min(k, 1.6f) * d }; "Tilt with phone" -> { scaleX = 1.12f; scaleY = 1.12f; translationX = dx * 22 * min(k, 1f) * d; translationY = dy * 22 * min(k, 1f) * d } }
    }.drawBehind { val s = IntSize(size.width.roundToInt(), size.height.roundToInt()); if (pic != null && (soft == null || Behind.blur() < .999f)) drawImage(pic, dstSize = s, filterQuality = FilterQuality.Low) else if (pic == null && name != "Phone's own") drawRect(Color(0xff404858)) })
    Box(Modifier.fillMaxSize().drawBehind { val a = Behind.blur(); if (soft != null && a > .004f) drawImage(soft, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = a, filterQuality = FilterQuality.Low); val b = Behind.dim(); if (b > .004f) drawRect(Color.Black, alpha = b) })
}

// ---------- pages ----------
@Composable private fun HomeLayer() {
    val L = Launcher; val g = L.geo; val n = L.n
    // Building a page takes longer than a frame, so the pages next to this one are built while nothing moves, and then stay.
    var kept by remember { mutableStateOf(emptySet<Int>()) }; val at by remember { derivedStateOf { (0 until L.n).minByOrNull { abs(L.dist(it)) } ?: 0 } }; val reach = if (L.edit || Theme.lowRam) min(1, L.ahead) else L.ahead
    val need by remember { derivedStateOf { (0 until L.n).filter { abs(L.dist(it)) < 1.02f || it == L.page() } } }; val shown = (0 until n).filter { it in need || it in kept && abs(L.apart(it, at)) <= reach + 1 }
    LaunchedEffect(at, n, reach, Apps.ready) { if (!Apps.ready) return@LaunchedEffect; for (r in 1..reach) for (i in (0 until n).filter { abs(L.apart(it, at)) == r }) if (i !in kept) { L.still(); kept = kept + i; withFrameNanos { } }
        L.still(); kept = kept.filter { it < n && abs(L.apart(it, at)) <= reach + 1 }.toSet() }
    val gone by remember { derivedStateOf { Behind.show() < .01f } }; val covered by remember { derivedStateOf { L.wins.any { !it.closing && it.p.x > .999f && it.m.x > .999f } } }
    EditPulse()
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (gone || covered || L.bare && false) 0f else Behind.show(); compositingStrategy = CompositingStrategy.ModulateAlpha }.then(if (gone || covered) Modifier.clearAndSetSemantics { } else Modifier)) {
        val bare = follow(L.bare, "menu")
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1 - bare.x).coerceIn(0f, 1f); compositingStrategy = CompositingStrategy.ModulateAlpha }) {
            Box(Modifier.fillMaxSize().graphicsLayer { val z = Behind.zoom(); scaleX = z; scaleY = z }) {
                for (i in shown) if (i < n) key(L.pages[i].src, L.pages[i].over) { PageView(i, g) }
                Side(-1, L.lo < 0) { TodayPage() }; Side(n, L.hasLib) { LibView(false) }
            }
            Dots(g); if (g.hasDock) DockView(g)
        }
    }
}

/** The page left of the first one, or right of the last. It only exists while some of it shows. */
@Composable private fun Side(i: Int, on: Boolean, f: @Composable () -> Unit) {
    val L = Launcher; val near by remember(i, on) { derivedStateOf { on && abs(L.dist(i)) < .999f } }; var ready by remember(on) { mutableStateOf(false) }; if (near) ready = true
    LaunchedEffect(on, Apps.ready) { if (on && Apps.ready && !Theme.lowRam) { delay(1500); L.still(); ready = true } }
    if (ready && on) Box(Modifier.fillMaxSize().graphicsLayer { val d = L.dist(i); translationX = d * size.width; alpha = if (abs(d) < 1.01f) 1f else 0f; compositingStrategy = CompositingStrategy.ModulateAlpha }.then(if (near) Modifier else Modifier.clearAndSetSemantics { })) { f() }
}

@Composable private fun PageView(i: Int, g: Geo) {
    val L = Launcher; val up = follow(L.edit, "menu"); val v = L.pages.getOrNull(i) ?: return; val style = st("page"); val W = g.W
    Box(Modifier.offset(g.mx.dp, g.top.dp).size((if (g.side) g.aw else W - g.mx * 2).dp, max(1f, g.H - g.top).dp).graphicsLayer {
        val d = L.dist(i); val a = abs(d); val k = sz("page"); val p = density; compositingStrategy = CompositingStrategy.ModulateAlpha
        if (a >= 1.02f) { alpha = 0f; translationX = d * W * p; return@graphicsLayer }
        var x = d * W; fun cam(px: Float) { cameraDistance = px * p / 72 }
        when (style) {
            "Cube" -> { transformOrigin = TransformOrigin(if (d < 0) 1f else 0f, .5f); cam(1100f); rotationY = d.coerceIn(-1f, 1f) * 88 * min(1f, k) }
            "Stack" -> if (d < 0) { x = 0f; scaleX = 1 + d * .25f * k; scaleY = scaleX; alpha = (1 + d).coerceIn(0f, 1f) }
            "Carousel" -> { x -= d * W * .12f * k; cam(900f); rotationY = -d * 42 * k; scaleX = 1 - min(1f, a) * .12f * k; scaleY = scaleX }
            "Flip" -> { x = 0f; cam(1200f); rotationY = d * 180; alpha = if (a < .5f) 1f else 0f }
            "Zoom" -> { x -= d * W * .55f; scaleX = max(.01f, 1 - min(1f, a) * .55f * k); scaleY = scaleX; alpha = (1 - a).coerceIn(0f, 1f) }
            "Windmill" -> { x = 0f; transformOrigin = TransformOrigin(.5f, 1.5f); rotationZ = d * 62 * max(.6f, k) }
            "Tilt" -> { rotationZ = d * 14 * k; translationY = a * 40 * k * p }
            "Accordion" -> { transformOrigin = TransformOrigin(if (d < 0) 1f else 0f, .5f); scaleX = max(.001f, 1 - a) }
            "Fade" -> { x = 0f; alpha = (1 - a).coerceIn(0f, 1f) }
            "Tornado" -> { x -= d * W * .8f; alpha = (1 - a * .9f).coerceIn(0f, 1f) }
        }
        translationX = x * p; translationY += (lerp(g.rest, g.raised, up.x) - g.top) * p
    }.then(if (L.place != null) Modifier.drawBehind { drawRoundRect(Color.White.copy(alpha = .55f), size = Size(g.aw.dp.toPx(), g.ah.dp.toPx()), cornerRadius = CornerRadius(24.dp.toPx()), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f)))) } else Modifier)) {
        // While pages move, each one is drawn once and then only its picture moves. Painting every icon, shadow and name again on each frame is too slow.
        // The picture is a little larger than the page, so nothing at its edges is cut off.
        val pw = if (g.side) g.aw else W - g.mx * 2; val ph = max(1f, g.H - g.top); val out = 24f
        Box(Modifier.requiredSize((pw + out * 2).dp, (ph + out * 2).dp).graphicsLayer { compositingStrategy = if (L.asPicture && L.between() && abs(L.dist(i)) < 1.02f && !L.edit) CompositingStrategy.Offscreen else CompositingStrategy.ModulateAlpha }) { Box(Modifier.offset(out.dp, out.dp).size(pw.dp, ph.dp)) {
        for (c in v.cells) key(c.item.id) { HomeItem(c.item, i, c.c * g.cw, c.r * g.ch, c.w * g.cw, c.h * g.ch, g.face(c.item, c.w, c.h), g, c, style) }
        if (v.cells.isEmpty() && L.n == 1 && Apps.ready && !L.edit) Column(Modifier.width(g.aw.dp).padding(top = (g.ah * .36f).dp, start = 24.dp, end = 24.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Tx(t("No apps on this page yet"), 19f, w = 700, c = labelColor(), align = TextAlign.Center, shadow = labelShade()); Tx(t("Touch and hold anywhere to add widgets, or swipe up for All apps."), 15f, c = labelColor(), align = TextAlign.Center, shadow = labelShade()) }
        } }
    }
}

/** The slow in-and-out that shows icons are ready to move. One clock for all of them, and only while editing. */
object Pulse { var t by mutableFloatStateOf(0f) }
@Composable private fun EditPulse() {
    val s = st("editfx"); val run = Launcher.edit && Launcher.front && s in listOf("Breathe", "Float", "Glow")
    DisposableEffect(run) { if (run) Ticker.loop("edit") { Pulse.t += it.toFloat() * (.26 / mv("editfx").r).toFloat() }; onDispose { Ticker.loop("edit", null) } }
}
/** From 0 to 1 and back, a little different for every icon. */
fun pulse(j: Float) = (1 - cos((Pulse.t / 1.08f + j * 1.85f) * PI.toFloat())) / 2

/** Where the remove button of an item is, next to its picture. */
fun crossBox(it: Item, f: Box4, ic: Float) = if (it.isWidget || it.big) Box4(f.x - 7, f.y - 7, ic * .4f, ic * .4f) else Box4(f.x - ic * .1f, f.y - ic * .09f, ic * .4f, ic * .4f)

@Composable fun Cross(it: Item, f: Box4, ic: Float) { val b = crossBox(it, f, ic); val p = follow(Launcher.edit && Store.on("removeX"), "menu"); val on by remember { derivedStateOf { p.x > .01f } }
    if (on) Box(Modifier.offset(b.x.dp, b.y.dp).size(b.w.dp).graphicsLayer { scaleX = max(0f, p.x); scaleY = scaleX }.drawBehind { drawCircle(Color.Black.copy(alpha = .2f), size.width / 2 + 1.dp.toPx(), center + Offset(0f, 1.dp.toPx())); drawCircle(Color(0xffe1e1e6)) }, Alignment.Center) { Gl("x", (b.w * .58f).dp, Color(0xff222222), w = 3f) } }

/** The outline under an icon while editing, and where a dragged one will land. */
@Composable private fun Slot(it: Item, f: Box4, ghost: Boolean) {
    val e = follow(Launcher.edit, "menu"); val on by remember { derivedStateOf { e.x > .01f } }; if (!on || (it.isWidget || it.big) && !ghost) return; val c = if (Pal.lightWall) Color.Black.copy(alpha = .35f) else Color.White.copy(alpha = .5f); val r = Store.int("widgetRadius")
    val wide = it.isWidget || it.big; val d = if (wide) 2f else f.w * .08f
    // requiredSize keeps it centered on the icon. In the dock it is larger than its place, and plain size would squeeze it to one side.
    Box(Modifier.offset(f.x.dp, f.y.dp).size(f.w.dp, f.h.dp).requiredSize((f.w + d * 2).dp, (f.h + d * 2).dp).graphicsLayer { val s = 1.25f - .25f * e.x; scaleX = s; scaleY = s; alpha = (e.x * if (ghost) 1f else .75f).coerceIn(0f, 1f) }.drawBehind { val cr = CornerRadius(if (wide) r.dp.toPx() else size.width * .28f); if (ghost) drawRoundRect(Color.White.copy(alpha = .2f), cornerRadius = cr); drawRoundRect(c, cornerRadius = cr, style = Stroke(1.5.dp.toPx())) })
}

/** Changes how an icon looks and sits under a finger. */
fun GraphicsLayerScope.pressed(p: Float, style: String) { if (p == 0f) return; val k = sz("press"); when (style) { "Shrink", "Bounce" -> { scaleX *= 1 - .16f * k * p; scaleY *= 1 - .16f * k * p }; "Grow" -> { scaleX *= 1 + .16f * k * p; scaleY *= 1 + .16f * k * p }; "Tilt" -> { cameraDistance = 300 * density / 72; rotationX = 22 * k * p; rotationY = -14 * p } } }
fun shine(p: Float, style: String) = when (style) { "Dim" -> 1 - .38f * p.coerceIn(0f, 1f); "Glow" -> 1 + .28f * p.coerceIn(0f, 1f); else -> 1f }

/** One icon, folder or widget, on a page ([page] 0 and up) or in the dock (-1). */
@Composable fun HomeItem(it: Item, page: Int, x: Float, y: Float, w: Float, h: Float, f: Box4, g: Geo, c: Cell? = null, pageStyle: String = "") {
    val L = Launcher; val me = remember { Any() }; val dock = page < 0
    val k = remember(it.id) { L.nodes.getOrPut(it.id) { Node(it, x, y).also { k -> k.page = Int.MIN_VALUE } } }; k.owner = me; L.nodes[it.id] = k
    if (k.page != page || k.cw != g.cw) { k.x.set(x); k.y.set(y); k.page = page; k.cw = g.cw } else if (k.x.to != x || k.y.to != y) {
        k.x.go(x, "reorder"); k.y.go(y, "reorder"); val s = st("reorder"); if (s != "Slide") { k.kind = s; k.hop.set(0f); val m = mv("reorder"); k.hop.go(1f, Move(m.off, m.r, m.z, m.delay + if (s == "Ripple" && c != null) (c.c + c.r) * .025 else .0, m.curve, m.speed)) }
    }
    k.face = f; k.box = Box4(x, y, w, h)
    DisposableEffect(it.id) { onDispose { if (k.owner === me && L.nodes[it.id] === k) L.nodes.remove(it.id) } }
    val ghost = L.D?.item?.id == it.id && L.D?.end == null || L.D?.let { d -> d.item.id == it.id && d.target == null } == true; val target = L.D?.target === it && L.D?.end == null
    val away = ghost || L.wins.any { v -> v.item == it.id && v.zoom } || L.menu?.let { m -> !m.list && m.item.id == it.id } == true
    val j = remember(it.id) { (it.id.hashCode() and 0xff) / 255f }; val name = titleOf(it); val edit = L.edit; val fx = st("editfx"); val press = st("press"); val tg = follow(target, "drag"); val eff = follow(edit, "menu")
    val bright = remember(k, press, fx) { { shine(k.press.x, press) * if (L.edit && fx == "Glow") 1 + .18f * pulse(j) * min(1.5f, sz("editfx")) else 1f } }; var focus by remember { mutableStateOf(false) }; val acc = Pal.acc; val inputs = androidx.compose.ui.platform.LocalInputModeManager.current
    val sys = it.isWidget && Widgets.isSys(it.now)
    Box(Modifier.offset { IntOffset((k.x.x * density).roundToInt(), (k.y.x * density).roundToInt()) }.size(w.dp, h.dp)
        .onFocusChanged { s -> focus = s.isFocused && inputs.inputMode == androidx.compose.ui.input.InputMode.Keyboard; if (focus && !dock && L.near() != page) L.goPage(page) }
        .onKeyEvent { e -> if (e.type != KeyEventType.KeyUp) false else when (e.key) { Key.Enter, Key.Spacebar, Key.DirectionCenter, Key.NumPadEnter -> { Touch.tap(it); true }; Key.Menu -> { L.rectOf(it.id)?.let { r -> L.openMenu(it, r) }; true }; else -> false } }.focusable()
        .semantics(!sys) { contentDescription = name + badgeCount(it).let { n -> if (n > 0) ", " + t("%s notifications", n) else "" }; role = Role.Button; if (!sys) onClick { Touch.tap(it); true }; onLongClick(t("Menu")) { L.rectOf(it.id)?.let { r -> L.openMenu(it, r) }; true }; if (edit) customActions = listOf(CustomAccessibilityAction(t("Remove")) { L.remove(it); true }) }
        .drawWithContent { drawContent(); if (focus) drawRoundRect(acc, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(3.dp.toPx())) }) {
        Slot(it, f, ghost)
        Box(Modifier.fillMaxSize().graphicsLayer {
            compositingStrategy = CompositingStrategy.ModulateAlpha; val d = density; transformOrigin = TransformOrigin((f.cx / w).coerceIn(0f, 1f), (f.cy / h).coerceIn(0f, 1f)); if (away) { alpha = 0f; return@graphicsLayer }
            // An open folder fades into its icon, so it is never gone in between.
            if (L.folder === it && L.folderStyle != "Popup window") alpha = 1 - smooth(L.fP.x * 4)
            val q = 1 - k.arr.x; if (q != 0f) { val s = sz("arrive"); val ax = (if (dock) g.dockBox.x else g.mx) + k.x.to + f.cx - g.W / 2; val ay = (if (dock) g.dockBox.y else g.top) + k.y.to + f.cy - g.H / 2; val a = (k.arr.x * 1.4f).coerceIn(0f, 1f)
                when (st("arrive")) { "Fly in" -> { translationX = ax * .9f * s * q * d; translationY = ay * .9f * s * q * d; scaleX = 1 + .9f * s * q; scaleY = scaleX; alpha = a }; "Rise" -> { translationY = 120 * s * q * d; alpha = a }; "Wave" -> { translationY = -70 * s * q * d; rotationZ = -12 * s * q; alpha = a }; "Rain" -> translationY = -g.H * .8f * q * d
                    "Spin in" -> { rotationZ = -200 * s * q; scaleX = max(0f, 1 - q); scaleY = scaleX; alpha = a }; "Zoom out" -> { scaleX = 1 + 2 * s * q; scaleY = scaleX; alpha = a }; "Shuffle" -> { translationX = -ax * q * d; translationY = -ay * q * d; rotationZ = (if (k.at % 2 == 1) 40 else -40) * s * q; scaleX = 1 - .4f * q; scaleY = scaleX; alpha = a }; else -> alpha = a } }
            val u = 1 - k.hop.x; if (u != 0f) when (k.kind) { "Hop" -> translationY -= 16 * sz("reorder") * 4 * u * (1 - u) * d; "Ripple" -> { scaleX *= 1 - .22f * sz("reorder") * u; scaleY *= 1 - .22f * sz("reorder") * u }; "Fade" -> alpha *= (1 - u).coerceIn(0f, 1f); "Dock" -> translationY -= 26 * sz("dock") * 4 * u * (1 - u) * d; else -> { scaleX *= 1 + .18f * u; scaleY *= 1 + .18f * u } }
            val o = k.pop.x; if (o != 1f) { scaleX *= max(0f, o); scaleY *= max(0f, o); alpha *= o.coerceIn(0f, 1f) }
            if (L.edit) { val s = sz("editfx"); when (fx) { "Breathe" -> { val b = 1 - (if (it.isWidget) .018f else .08f) * min(3f, s) * pulse(j) * eff.x; scaleX *= b; scaleY *= b }; "Float" -> translationY += (pulse(j) * 8 - 4) * s * eff.x * d } }
            if (eff.x != 0f) { val s = sz("editfx") * eff.x; when (fx) { "Raise" -> { scaleX *= 1 + .07f * s; scaleY *= 1 + .07f * s; translationY -= 4 * s * d }; "Tilt back" -> { cameraDistance = 420 * d / 72; rotationX = 20 * s } } }
            if (!dock && c != null && (pageStyle == "Wave" || pageStyle == "Tornado")) { val e = L.dist(page); if (e != 0f) { val s = e * sz("page"); val ae = min(1f, abs(e)); val cc = (c.c + .5f) / g.cols - .5f; val rr = (c.r + .5f) / g.rows - .5f; if (pageStyle == "Wave") translationY += sin((cc + s * 1.4f) * 4) * ae * 90 * d else { rotationZ += s * 300; scaleX *= 1 - ae * .75f; scaleY = scaleX; translationX += rr * s * 260 * d; translationY += cc * s * -420 * d } } }
            if (dock) { val at = Touch.dockAt; val ds = st("dock"); if (at != null && !L.edit) { if (ds == "Magnify") { val z = ((if (g.side) g.dockBox.y + y + f.cy else g.dockBox.x + x + f.cx) - at) / (g.dockIcon * 1.1f); val s = 1 + .45f * sz("dock") * exp(-z * z); scaleX *= s; scaleY *= s; val off = (s - 1) * g.dockIcon / 2 * d; if (g.side) translationX -= off else translationY -= off } else if (ds == "Lift") { if (g.side) translationX -= 12 * k.press.x * d else translationY -= 12 * k.press.x * d } } }
        }) {
            CompositionLocalProvider(LocalShine provides bright) {
                Box(Modifier.offset(f.x.dp, f.y.dp).graphicsLayer { pressed(k.press.x, press); val s = 1 + .14f * tg.x; scaleX *= s; scaleY *= s }.then(if (target && it.isApp) Modifier.drawBehind { val o = size.width * .09f; drawRoundRect(Color.White.copy(alpha = .4f * tg.x.coerceIn(0f, 1f)), Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(size.width * .3f)) } else Modifier)) { ItemFace(it, f.w, f.h) }
            }
            val lab = if (dock) Store.on("dockLabels") else g.labels && (!it.isWidget || Store.on("widgetLabels") && it.now != "glance"); if (lab && !(it.isApp && L.custom(it.app)["noLabel"] == true)) {
                val lw = if (dock) g.step.coerceAtMost(g.dockIcon * 1.5f) else if (it.isWidget || it.big) f.w else g.cw - 4; Label(name, if (dock) min(12f, g.dockIcon * .19f) * Ts.all.coerceAtMost(1.3f) else g.labelSize, lw, Modifier.offset((f.cx - lw / 2).dp, (f.bottom + if (dock) 2f else g.labelGap).dp), lines = if (dock) 1 else Store.int("labelLines"), pill = !dock && Store.on("labelPill"), shade = labelShade(if (dock) Walls.lum else Walls.behind(Box4(x + f.cx - lw / 2, y + f.bottom, lw, 22f))[2])) }
            if (!it.isWidget && !it.big && !edit) Box(Modifier.offset(f.x.dp, f.y.dp)) { Badge(badgeCount(it), f.w, it.isApp && Locks.quiet(it.app)) }
            Cross(it, f, if (dock) g.dockIcon else g.icon)
            if (edit && it.isWidget) Box(Modifier.offset((f.right - 9).dp, (f.bottom - 9).dp).size(18.dp).drawBehind { drawCircle(Color.Black.copy(alpha = .3f), size.width / 2 + 1.dp.toPx()); drawCircle(Color.White) })
        }
    }
}

// ---------- dock ----------
/** A soft shadow around something see-through, without darkening what is inside it. */
fun Modifier.halo(a: Float, r: Float, blur: Float = 30f, dy: Float = 10f) = if (a <= 0f) this else this.drawBehind {
    drawIntoCanvas { c -> val n = c.nativeCanvas; val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fade(0, a); maskFilter = android.graphics.BlurMaskFilter(blur.dp.toPx() / 2, android.graphics.BlurMaskFilter.Blur.NORMAL) }; val cr = r.dp.toPx()
        n.save(); n.clipOutPath(android.graphics.Path().apply { addRoundRect(0f, 0f, size.width, size.height, cr, cr, android.graphics.Path.Direction.CW) }); n.translate(0f, dy.dp.toPx()); n.drawRoundRect(0f, 0f, size.width, size.height, cr, cr, p); n.restore() }
}
/** The blurred wallpaper behind something, as strong as [much], with a color over it. */
@Composable fun Modifier.glass(shape: Shape, color: Color, much: Float = 1f): Modifier { var at by remember { mutableStateOf(Offset.Zero) }; val soft = Walls.soft; val w = Launcher.W; val h = Launcher.H
    return this.onGloballyPositioned { val q = it.positionInRoot(); if (abs(q.x - at.x) + abs(q.y - at.y) > 1) at = q }.clip(shape).drawBehind { if (soft != null && much > 0 && !Theme.solid) drawImage(soft, dstOffset = IntOffset(-at.x.roundToInt(), -at.y.roundToInt()), dstSize = IntSize(w.dp.roundToPx(), h.dp.roundToPx()), alpha = much.coerceIn(0f, 1f), filterQuality = FilterQuality.Low); drawRect(color) } }

@Composable private fun DockView(g: Geo) {
    val L = Launcher; val b = g.dockBox; val s = Store.str("dockStyle"); val kind = Store.str("dockTone"); val a = Store.int("dockGlass") / 100f; val line = Store.int("dockBorder"); val rad = if (s == "Full width") 0f else min(Store.int("dockRadius").toFloat(), min(b.w, b.h) / 2); val shape = round(rad.roundToInt())
    val tone = if (kind == "Light" && Theme.dark) Color(70, 72, 84).copy(alpha = min(1f, a + .12f)) else tone(kind, Store.str("dockC")).copy(alpha = a); val solid = if (kind == "Light") Pal.p else tone(kind, Store.str("dockC"))
    val off by remember { derivedStateOf { L.sideOff() > .5f } }; val pane = Pal.pane(min(1f, tone.alpha + if (Walls.soft == null) .16f else 0f), b, tint = tone.copy(alpha = 1f), white = null, want = 3f)
    Box(Modifier.offset(b.x.dp, b.y.dp).size(b.w.dp, b.h.dp).graphicsLayer { val o = L.sideOff(); compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = 1 - smooth(o * 1.6f); if (g.side) translationX = o * 60 * density else translationY = o * 60 * density; val z = Behind.zoom(); scaleX = z; scaleY = z }.then(if (off) Modifier.clearAndSetSemantics { } else Modifier)) {
        if (s != "None") Box(Modifier.fillMaxSize().halo(Store.int("dockShadow") / 100f * if (Theme.plain) 0f else 1f, rad).then(when (s) {
            "Solid" -> Modifier.clip(shape).background(solid); "Outline" -> Modifier.border(2.dp, (if (kind == "Light") Color.White else solid).copy(alpha = .7f), shape)
            "Clear" -> Modifier.clip(shape).background(tone.copy(alpha = tone.alpha * .3f)).border(1.2.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .75f), Color.White.copy(alpha = .2f), Color.White.copy(alpha = .45f))), shape)
            else -> if (Theme.solid) Modifier.clip(shape).background(tone.copy(alpha = max(.55f, tone.alpha))) else Modifier.glass(shape, pane.fill, Store.int("dockBlur") / 20f).border(.7.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.White.copy(alpha = .14f))), shape)
        }).then(if (line > 0) Modifier.border(line.dp, Color.White.copy(alpha = .85f), shape) else Modifier))
        L.dock.forEachIndexed { i, it -> key(it.id) { val r = g.dockAt(i); HomeItem(it, -1, r.x, r.y, r.w, g.dCell, Box4(0f, 0f, r.w, r.h), g) } }
        if (g.search != "Off") { val r = g.searchAt(); val path = remember(Store.rev, Store.str("shape"), Store.int("radius"), Store.int("smooth")) { PathParser().parsePathString(shapePath(Store.get)).toPath() }
            Box(Modifier.offset(r.x.dp, r.y.dp).size(r.w.dp).drawBehind { scale(size.width / 100, Offset.Zero) { drawPath(path, pane.ink.copy(alpha = if (pane.ink == Color.White) .26f else .1f)) } }.semantics { contentDescription = t("Search"); role = Role.Button; onClick { L.openSearch(); true } }, Alignment.Center) { Gl("search", (r.w * .42f).dp, pane.ink, w = 2.4f) } }
    }
}

// ---------- page marker ----------
@Composable private fun Dots(g: Geo) {
    val L = Launcher; val kind = Store.str("pageMark"); if (kind == "Nothing") return; val n = L.n; val c = if (Store.str("markColor") == "Accent") Pal.acc else Pal.onWall; val style = st("dots")
    val p = follow(L.dotsOn || L.edit || kind != "Search button", "dots"); val pill by remember { derivedStateOf { p.x < .99f } }; val sc = Store.int("markSize") / 100f * if (g.tiny) .8f else 1f; val lab = t("Page %s of %s", L.page() + 1, n)
    Box(Modifier.offset(0.dp, g.dotsY.dp).size(g.W.dp, 30.dp).graphicsLayer { val o = L.sideOff(); compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = 1 - smooth(o * 1.6f); translationY = o * 60 * density; val z = Behind.zoom() * sc; scaleX = z; scaleY = z }, Alignment.Center) {
        val pane = Pal.pane(if (Theme.dark) .4f else .5f, Box4(g.W / 2 - 60, g.dotsY, 120f, 30f)); if (kind == "Search button" && pill) Row(Modifier.graphicsLayer { alpha = (1 - p.x).coerceIn(0f, 1f); scaleX = 1 - .2f * p.x; scaleY = scaleX }.glass(round(20), pane.fill).semantics { role = Role.Button; onClick { L.act(Store.str("gDots")); true } }.padding(13.dp, 6.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Gl("search", 12.dp, pane.ink, w = 3f); Tx(t("Search"), 13f, w = 600, c = pane.ink, scale = false) }
        Box(Modifier.graphicsLayer { alpha = p.x.coerceIn(0f, 1f); scaleX = .8f + .2f * p.x; scaleY = scaleX }.semantics { contentDescription = lab }) {
            val at by remember { derivedStateOf { L.page() } }
            if (kind == "Numbers" || n > 12 && kind != "Line") Tx(t("%s of %s", at + 1, n), 13f, w = 600, c = c, scale = false, shadow = labelShade())
            else if (kind == "Line") Box(Modifier.size(90.dp, 4.dp).clip(round(4)).drawBehind { drawRect(c.copy(alpha = .35f)); val x = L.pos.x.coerceIn(0f, n - 1f); drawRoundRect(c, Offset(size.width / n * x, 0f), Size(size.width / n, size.height), CornerRadius(size.height)) })
            else Box(Modifier.size((n * 16 - 9 + if (style == "Stretch") 13 else 0).dp, 7.dp).drawBehind {
                val d = density; val r = 3.5f * d; val x = L.pos.x.coerceIn(0f, n - 1f); var left = 0f
                for (i in 0 until n) { val q = 1 - min(1f, abs(i - x)); val w = 7 + if (style == "Stretch") q * 13 else 0f; val a = if (style == "Worm") .4f else .4f + q * .6f; val z = if (style == "Grow") 1 + q * .5f else 1f; val y = if (style == "Jump") -sin(q * PI.toFloat()) * 6 else 0f; val ww = w * z * d; val hh = 7 * z * d
                    drawRoundRect(c.copy(alpha = a), Offset(left * d + (w * d - ww) / 2, y * d + (7 * d - hh) / 2), Size(ww, hh), CornerRadius(r * z)); left += w + 9 }
                if (style == "Worm") { val f = x - floor(x); val w = 7 + (if (f < .5f) f else 1 - f) * 2 * 16; drawRoundRect(c, Offset((floor(x) + max(0f, f - .5f) * 2) * 16 * d, 0f), Size(w * d, 7 * d), CornerRadius(r)) }
            })
        }
    }
}

// ---------- the page of widgets ----------
@Composable private fun TodayPage() {
    val L = Launcher; val g = L.geo; val c = Pal.onWall; val l = L.sideItems(); val w = min(g.W - 36 - max(L.inL, L.inR) * 2, 760f); val cols = if (g.wide) 4 else 2; val gap = 14f; val s = (w - gap * (cols - 1)) / cols; val half = (s - gap) / 2; val scroll = rememberScrollState()
    val cells = flow(l, cols); val at = cells.associate { it.item.id to Box4(it.c * (s + gap), it.r * (half + gap), it.w * (s + gap) - gap, it.h * (half + gap) - gap) }; SideEffect { L.sideCells = at }; val high = at.values.maxOfOrNull { it.bottom } ?: 0f
    LaunchedEffect(L.sideEnd) { if (L.sideEnd > 0) { delay(80); scroll.animateScrollTo(scroll.maxValue) } }
    // Holding a widget at the top or bottom scrolls.
    val held = L.D?.let { it.end == null && it.item.id in at } == true; val d = LocalDensity.current.density
    LaunchedEffect(held) { while (held) { withFrameNanos { }; val q = L.D ?: break; val top = g.top + 40; val end = g.H - 110 - L.inB; val v = if (q.y < top) (q.y - top) / 9 else if (q.y > end) (q.y - end) / 9 else 0f; if (v != 0f) { scroll.scrollBy(v.coerceIn(-12f, 12f) * d); L.moveSide(q.x, q.y) } } }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = (g.top - 6).dp, bottom = (60 + g.inB).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.width(w.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth()) { Tx(Clock.day("EEEE"), 31f, Modifier.padding(4.dp, 6.dp, 4.dp, 0.dp).semantics { heading() }, 700, c); Tx(Clock.day("MMMMd"), 17f, Modifier.padding(4.dp, 0.dp, 4.dp, 14.dp), 500, c.copy(alpha = .8f)); if (l.isEmpty()) Tx(t("No widgets here yet."), 17f, Modifier.padding(4.dp, 10.dp), c = c) }
            Box(Modifier.size(w.dp, high.dp).onGloballyPositioned { L.sideBox = it }) { for (x in l) key(x.id) { SideTile(x, at.getValue(x.id), g) } }
            val y = min(g.H - 110, g.top + 90 + high); val pane = Pal.pane(if (Theme.dark) .5f else .6f, Box4(0f, y, g.W, 60f))
            Row(Modifier.padding(top = 20.dp).heightIn(min = 44.dp).halo(if (Theme.plain) 0f else .14f, 22f, 14f, 2f).glass(round(22), pane.fill).tap { if (L.edit) L.openSheet("gallery") else L.editMode(true) }.padding(18.dp, 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Gl(if (L.edit) "plus" else "pencil", 17.dp, pane.ink); Tx(if (L.edit) t("Add a widget") else t("Edit widgets"), 15.5f, w = 600, c = pane.ink) }
        }
    }
}
/** A widget on the widgets page. [Touch] handles its presses. */
@Composable private fun SideTile(it: Item, r: Box4, g: Geo) {
    val L = Launcher; val x = remember { UiSpring(r.x, .05f) }; val y = remember { UiSpring(r.y, .05f) }; val wide = remember { mutableFloatStateOf(g.W) }; val pop = remember { UiSpring(if (L.edit) 0f else 1f) }; LaunchedEffect(Unit) { if (pop.x < 1f) pop.go(1f, "remove") }
    if (wide.floatValue != g.W) { wide.floatValue = g.W; x.set(r.x); y.set(r.y) } else if (x.to != r.x || y.to != r.y) { x.go(r.x, "reorder"); y.go(r.y, "reorder") }
    val name = Widgets.name(it.now); val edit = L.edit; val eff = follow(edit, "menu"); val j = remember(it.id) { (it.id.hashCode() and 0xff) / 255f }; val fx = st("editfx"); val away = L.D?.item?.id == it.id || L.menu?.let { m -> !m.list && m.item.id == it.id } == true; val sys = Widgets.isSys(it.now)
    Box(Modifier.offset { IntOffset((x.x * density).roundToInt(), (y.x * density).roundToInt()) }.size(r.w.dp, r.h.dp)
        .onKeyEvent { e -> if (e.type != KeyEventType.KeyUp) false else when (e.key) { Key.Enter, Key.Spacebar, Key.DirectionCenter, Key.NumPadEnter -> { Touch.tap(it); true }; Key.Menu -> { L.rectOf(it.id)?.let { b -> L.openMenu(it, b) }; true }; else -> false } }.focusable()
        .semantics(!sys) { contentDescription = name; role = Role.Button; if (!sys) onClick { Touch.tap(it); true }; onLongClick(t("Menu")) { L.rectOf(it.id)?.let { b -> L.openMenu(it, b) }; true }; if (edit) customActions = listOf(CustomAccessibilityAction(t("Remove")) { L.remove(it); true }) }) {
        Slot(it, Box4(0f, 0f, r.w, r.h), L.D?.item?.id == it.id)
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; if (away) { alpha = 0f; return@graphicsLayer }; val o = pop.x; scaleX = max(0f, .7f + .3f * o); scaleY = scaleX; alpha = o.coerceIn(0f, 1f); if (L.edit && fx == "Breathe") { val b = 1 - .018f * min(3f, sz("editfx")) * pulse(j) * eff.x; scaleX *= b; scaleY *= b } }) {
            ItemFace(it, r.w, r.h); Cross(it, Box4(0f, 0f, r.w, r.h), g.icon)
        }
    }
}

// ---------- on top while editing, and messages ----------
/** Things that answer to touches themselves tell [Touch] where they are. */
@Composable fun Modifier.own(id: String): Modifier { DisposableEffect(id) { onDispose { Touch.skip.remove(id) } }; val d = LocalDensity.current.density; return this.onGloballyPositioned { val p = it.positionInRoot(); Touch.skip[id] = Box4(p.x / d, p.y / d, it.size.width / d, it.size.height / d) } }

@Composable private fun EditBar() {
    val L = Launcher; val p = follow(L.edit && L.place == null && L.folder == null && L.topWin == null, "menu"); val on by remember { derivedStateOf { p.x > .01f } }; val drop = L.D?.let { it.off && it.end == null } == true
    if (!on && !drop) return; val y = L.inT + 4; val m = Modifier.fillMaxWidth().padding(start = (14 + L.inL).dp, end = (14 + L.inR).dp, top = y.dp)
    if (drop) Box(m.height(44.dp).clip(round(22)).background(Color(0xb8141418)), Alignment.Center) { Tx(t("Drop here to cancel"), 15f, w = 600, c = Color.White) }
    else Row(m.graphicsLayer { alpha = p.x.coerceIn(0f, 1f); translationY = -30 * (1 - p.x) * density }, Arrangement.SpaceBetween) {
        val pane = Pal.pane(if (Theme.dark) .55f else .66f, Box4(0f, y, L.W, 44f)); @Composable fun B(s: String, id: String, f: () -> Unit) = Box(Modifier.own(id).heightIn(min = 38.dp).halo(if (Theme.plain) 0f else .16f, 20f, 14f, 2f).glass(round(20), pane.fill).tap(f = f).padding(17.dp, 8.dp), Alignment.Center) { Tx(s, 15f, w = 600, c = pane.ink) }
        B(t("Edit"), "edit") { L.openSheet("edit") }; B(t("Done"), "done") { L.editMode(false) }
    }
}
@Composable private fun HintBar() { val L = Launcher; if (L.place == null) return; val p = rememberIn("menu")
    Row(Modifier.fillMaxWidth().padding(14.dp, (L.inT + 4).dp, 14.dp, 0.dp).graphicsLayer { alpha = p.x.coerceIn(0f, 1f) }.own("hint").heightIn(min = 50.dp).clip(round(25)).background(Color(0xdb141418)).padding(start = 20.dp, end = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(t("Tap where it should go"), 16f, w = 500, c = Color.White); Quiet(t("Cancel"), c = Color(0xffffd08a)) { L.place = null } } }

@Composable private fun ToastView() {
    val L = Launcher; val now = L.toast; var last by remember { mutableStateOf(now) }; if (now != null) last = now; val p = follow(now != null, "sheet"); val on by remember { derivedStateOf { p.x > .01f } }; val m = last; if (!on || m == null) return; val g = L.geo
    Box(Modifier.fillMaxSize().padding(bottom = (if (g.short) 20f + g.inB else g.dock + 34).dp), Alignment.BottomCenter) {
        Row(Modifier.graphicsLayer { alpha = p.x.coerceIn(0f, 1f); translationY = 30 * (1 - p.x) * density; scaleX = .94f + .06f * p.x; scaleY = scaleX }.own("toast").widthIn(max = min(L.W * .88f, 520f).dp).heightIn(min = 44.dp).clip(round(24)).background(if (Theme.dark) Color(0xff3b3c44) else Color(0xeb1c1c20)).semantics { liveRegion = LiveRegionMode.Polite }.padding(18.dp, 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Tx(m.text, 15f, Modifier.weight(1f, false), c = Color.White); m.undo?.let { u -> Box(Modifier.heightIn(min = 40.dp).clip(round(12)).tap { L.hideToast(); u() }.padding(6.dp), Alignment.Center) { Tx(t("Undo"), 15f, w = 700, c = Color(0xff7db8ff)) } }
        }
    }
}

// ---------- the drag layer ----------
@Composable private fun DragView() {
    val L = Launcher; val d = L.D ?: return; val w = d.face.w; val h = d.face.h; val style = st("drag"); val it = d.item
    // The side lights up while its page is about to come.
    val el = follow(d.edge < 0, "drag"); val er = follow(d.edge > 0, "drag"); Box(Modifier.fillMaxSize().drawBehind { val z = 56.dp.toPx(); fun side(a: Float, x: Float, from: Float, to: Float) { if (a > .01f) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.White.copy(alpha = .38f * a.coerceIn(0f, 1f)), Color.Transparent), from, to), Offset(x, 0f), androidx.compose.ui.geometry.Size(z, size.height)) }; side(el.x, 0f, 0f, z); side(er.x, size.width - z, size.width, size.width - z) })
    Box(Modifier.size(w.dp, h.dp).graphicsLayer {
        val p = density; val l = d.lift.x; val k = sz("drag"); val s = (1 + (if (style == "Flat") 0f else (if (it.isWidget) .04f else .14f) * k) * l) * lerp(1f, d.k0, l.coerceIn(0f, 1f)); val r = when (style) { "Lift and tilt" -> 5 * l * k; "Swing" -> d.tilt; else -> 0f }; val x = d.x - d.ox; val y = d.y - d.oy; val e = d.end
        if (e == null) { translationX = x * p; translationY = y * p; scaleX = s; scaleY = s; rotationZ = r; alpha = if (d.off) .6f else 1f } else { val f = d.fly.x; translationX = lerp(x, e.cx - w / 2, f) * p; translationY = lerp(y, e.cy - h / 2, f) * p; val to = if (d.gone) s * .6f else e.w / w; scaleX = max(0f, lerp(s, to, f)); scaleY = scaleX; rotationZ = r * (1 - f); alpha = if (d.gone) (1 - f).coerceIn(0f, 1f) else 1f }
    }) { ItemFace(it, w, h, Modifier.halo(.35f * if (Theme.plain) 0f else 1f, if (it.isWidget) Store.int("widgetRadius").toFloat() else w * .24f, 26f, 12f), live = false) }
}

/** Things that were just taken away. */
@Composable private fun Leavers() {
    for (l in Launcher.leaving) key(l) { val r = l.at; val s = st("remove")
        Box(Modifier.offset(r.x.dp, r.y.dp).size(r.w.dp, r.h.dp)) {
            if (s == "Burst") Box(Modifier.fillMaxSize().drawBehind { val p = l.p.x; if (p > 0) for (i in 0 until 10) drawCircle(Color.hsl(i * 36f, .85f, .62f), 5.dp.toPx() * (1 - p).coerceAtLeast(0f), center + Offset(cos(i * .63f) * 80 * p * density, sin(i * .63f) * 80 * p * density)) })
            Box(Modifier.graphicsLayer { val p = l.p.x; val k = sz("remove"); val a = (1 - p).coerceIn(0f, 1f); fun z(f: Float) { scaleX = max(0f, 1 + (f - 1) * p); scaleY = scaleX }
                when (s) { "Shrink" -> { z(0f); alpha = a }; "Blur away" -> { z(1.3f * k); alpha = a; if (Build.VERSION.SDK_INT >= 31 && p > .02f) renderEffect = BlurEffect(14 * p * density, 14 * p * density) }; "Fall" -> { translationY = 260 * k * p * density; rotationZ = 24 * p; alpha = a }; "Spin" -> { rotationZ = 270 * k * p; z(0f) }; "Burst" -> { z(1.7f * k); alpha = a }; else -> alpha = a } }) { ItemFace(l.item, r.w, r.h, live = false) }
        } }
}
