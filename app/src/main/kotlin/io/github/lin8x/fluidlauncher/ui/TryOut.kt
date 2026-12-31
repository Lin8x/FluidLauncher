package io.github.lin8x.fluidlauncher.ui

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val L = Launcher
private val DARK = Color(0xff0d0e12)
private val PLATE = Color(0xff1f2027)
private val FAINT = Color.White.copy(alpha = .75f)
/** Width by height of the part that is kept. 0 is free, and -1 is the shape of the screen. */
private val SHAPES = listOf("Free" to 0f, "Screen" to -1f, "Square" to 1f, "4:3" to 4 / 3f, "16:9" to 16 / 9f)
private val EFFECTS = listOf("Blur" to 100, "Darken" to 80, "Color" to 200)
private val TOOLS = mapOf("fit" to "Fit", "crop" to "Crop", "trim" to "Trim", "look" to "Effects", "tint" to "Colors")

/** One wallpaper seen large, with everything that can be changed about it. Nothing is kept until it's set. */
object TryOut {
    /** [cur] is the place it has already, when it was opened from there. Then it is only saved. */
    class At(val name: String, dark: Boolean, move: Boolean, val m: Medium?, val cur: Back?) {
        var dark by mutableStateOf(dark); var move by mutableStateOf(move); var fit by mutableStateOf(m?.fit(L.W, L.H) ?: Placing()); var from by mutableIntStateOf(m?.from ?: 0); var to by mutableIntStateOf(m?.to ?: 0)
        var shade by mutableStateOf(Walls.shade(name, dark, cur?.lock == true)); val first = shade; val colors = mutableStateListOf<String>().also { l -> l += OWN_KEYS.map { Store.str(it) } }
        /** The tool that took the place of the bar, or nothing. */
        var tool by mutableStateOf("")
        /** Asking when it should show. */
        var ask by mutableStateOf(false)
        /** The first answer: "home", "lock" or "both". Nothing while that is asked. */
        var place by mutableStateOf("")
        /** The pictures of the second question. */
        var answers by mutableStateOf<List<ImageBitmap>>(emptyList())
        /** The date and time are on it instead of your icons. */
        val lock get() = cur?.lock == true || place == "lock"
        /** Only the wallpaper, on the whole screen. */
        var bare by mutableStateOf(false)
        var held by mutableStateOf(false); var guideX by mutableStateOf(false); var guideY by mutableStateOf(false)
        var fx by mutableIntStateOf(0); var shape by mutableIntStateOf(0); var pick by mutableIntStateOf(-1)
        /** The picture as it is now, a still of a video, and what was found out about it. */
        var pic by mutableStateOf<Bitmap?>(null); var still by mutableStateOf<Bitmap?>(null); var tones by mutableStateOf<Tones?>(null); var eyes = emptyList<IntArray>()

        val twoWays = m == null && name !in ALWAYS_MOVES && name !in NEVER_MOVES
        val medium get() = m?.with(L.W, L.H, fit)?.copy(from = from, to = to)
        fun own() = IntArray(4) { hex(colors[it]) }
        fun shot(dark: Boolean = this.dark) = Walls.Shot(Back("", name, dark, move, false, null, null), medium, null, shade)
        fun spot() = Backs.spot(m!!.w.toFloat(), m.h.toFloat(), L.W, L.H, fit)
        /** Width by height of the picture once it is turned. */
        val ratio get() = if (fit.turn % 180 != 0) m!!.h / m.w.toFloat() else m!!.w / m.h.toFloat()
        val want get() = SHAPES[shape].second.let { if (it < 0) L.W / L.H else it }

        private var was: () -> Unit = {}
        fun open(t: String) { val f = fit; val a = from; val b = to; val s = shade; val c = colors.toList(); was = { fit = f; from = a; to = b; shade = s; c.forEachIndexed { i, x -> colors[i] = x } }; pick = if (t == "tint") 0 else -1; shape = 0; bare = false; tool = t }
        fun close(keep: Boolean) { if (!keep) was(); tool = ""; pick = -1 }
    }
    var now by mutableStateOf<At?>(null); private set
    val open get() = now != null

    fun show(name: String, cur: Back? = null) { val m = Media[name]?.on(cur?.lock == true); now = At(name, cur?.dark ?: (m == null && Theme.dark), cur?.move ?: (name in ALWAYS_MOVES), m, cur) }
    fun cancel() { now = null }
    /** One step back. */
    fun back() { val a = now ?: return; if (a.tool.isNotEmpty()) a.close(false) else if (a.place.isNotEmpty()) a.place = "" else if (a.ask) a.ask = false else if (a.bare) a.bare = false else cancel() }
    /** [at] is one of the answers of [Walls.choose], or "save" for one that is in use already. Each screen keeps how it was placed and its effects, so changing one leaves the other alone. */
    fun done(at: String, place: String = "home") {
        val a = now ?: return; now = null; val back = Walls.hold(); val c = a.cur; val lock = if (at == "save") c?.lock == true else place != "home"; val home = if (at == "save") !lock else place != "lock"; val was = Media[a.name]; val left = Walls.lock().isEmpty(); a.medium?.let { x -> was?.let { Media.put(it.keep(x, home, lock)) } }; if (a.name == OWN_COLORS) OWN_KEYS.forEachIndexed { i, k -> Store.put(k, a.colors[i]) }
        for (k in listOfNotNull(false.takeIf { home }, true.takeIf { lock })) if (at != "pair") Walls.shade(Walls.key(a.name, a.dark, k), a.shade) else if (k || a.shade != a.first) for (d in listOf(false, true)) Walls.shade(Walls.key(a.name, d, k), a.shade)
        if (at != "save") Walls.choose(a.name, at, a.dark, a.move, home, lock) else { if (c != null && (c.lock || c.dark != a.dark || c.move != a.move)) Store.put(c.key, Backs.code(a.name, a.dark, a.move)); if (a.move && home) Store.put("wallMove", true); Walls.changed(home) }
        L.toast(if (at == "save") t("Saved") else t("Wallpaper set")) { was?.let { Media.put(it) }; val sent = Store.memo["lockSent"] != null; back(); if (lock && left && sent) L.toast(t("The lock screen keeps this picture until you set another one")) }
    }
    /** Your own ones are deleted, and built-in ones only leave the list. */
    fun remove() { val a = now ?: return; now = null; val m = Media[a.name]
        if (m == null) { Media.hide(a.name); L.toast(t("Wallpaper removed")) { Media.back(a.name) } } else { val back = Walls.hold(); Media.remove(m); Walls.gone(m); L.toast(t("Wallpaper removed")) { Media.put(m); back() } } }
}

@Composable fun LookView() {
    val a = TryOut.now ?: return; val inn = remember(a) { UiSpring(0f) }; LaunchedEffect(a) { inn.go(1f, "nav") }
    if (a.m != null) Load(a, a.m)
    val wide = L.W > L.H * 1.05f && L.H < 600; val top = max(L.inT, 8f) + 4; val end = max(L.inB, 8f) + 12; val side = 314f; var low by remember(a) { mutableFloatStateOf(72f) }
    // The screen gets as large as the room between the buttons, and fills everything after a tap.
    val w = L.W - 28 - if (wide) side + 16 + L.inL + L.inR else 0f; val h = if (wide) L.H - 28 else L.H - top - 56 - low - end - 14; val s = if (a.bare) 1f else min(w / L.W, h / L.H).coerceIn(.12f, 1f)
    val x = if (a.bare) 0f else if (wide) L.inL + 14 + (w - L.W * s) / 2 else (L.W - L.W * s) / 2; val y = if (a.bare) 0f else if (wide) (L.H - L.H * s) / 2 else top + 56 + (h - L.H * s) / 2
    val ss = remember(a) { UiSpring(s) }; val xx = remember(a) { UiSpring(x) }; val yy = remember(a) { UiSpring(y) }; LaunchedEffect(s, x, y) { ss.go(s, "nav"); xx.go(x, "nav"); yy.go(y, "nav") }
    Box(Modifier.fillMaxSize().graphicsLayer { val v = inn.x; alpha = v.coerceIn(0f, 1f); scaleX = .94f + .06f * v; scaleY = scaleX }.background(DARK).block().semantics { paneTitle = Media.name(a.name); isTraversalGroup = true }) {
        if (a.tool == "crop" && a.m != null) CropView(a, a.m, Modifier.padding(start = (L.inL + if (wide) 8f else 0f).dp, end = (if (wide) L.inR + side + 8 else L.inR).dp, top = (if (wide) 8f else top).dp, bottom = (if (wide) 8f else low + end + 6).dp))
        else { val r = 30 / s.coerceAtLeast(.1f) * if (a.bare) 0f else 1f
            Box(Modifier.size(L.W.dp, L.H.dp).graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = ss.x; scaleY = ss.x; translationX = xx.x * density; translationY = yy.x * density; shape = RoundedCornerShape(r.dp); clip = true }.hand(a)) {
                Finished(a)
                val icons = if (a.bare) 0f else if (a.held && a.m != null) .35f else 1f; val seen = remember(a) { UiSpring(1f) }; LaunchedEffect(icons) { seen.go(icons, "nav") }; Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen.x.coerceIn(0f, 1f) }) { if (a.lock) LockFace(L.W) else SmallHome(L.W) }
                if (a.guideX) Box(Modifier.align(Alignment.Center).width(1.5.dp).fillMaxHeight().background(Color(0xffffd84d))); if (a.guideY) Box(Modifier.align(Alignment.Center).height(1.5.dp).fillMaxWidth().background(Color(0xffffd84d)))
                if (!a.bare) Box(Modifier.fillMaxSize().border((1.2f / s).dp, Color.White.copy(alpha = .2f), RoundedCornerShape(r.dp)))
            } }
        if (!a.bare && !a.ask && a.tool.isEmpty()) { val p = rememberIn("nav"); Row(Modifier.align(if (wide) Alignment.TopEnd else Alignment.TopCenter).padding(start = (L.inL + 16).dp, end = (L.inR + 16).dp, top = (if (wide) max(14f, L.inT) else top).dp).then(if (wide) Modifier.width((side - 14).dp) else Modifier.fillMaxWidth()).graphicsLayer { alpha = p.x.coerceIn(0f, 1f) }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Knob("x", t("Close")) { TryOut.cancel() }; Box(Modifier.weight(1f), Alignment.Center) { if (a.m != null) Tx(t("Drag and pinch to place it"), 13f, c = Color.White.copy(alpha = .7f), align = TextAlign.Center, lines = 2) }
            if (a.cur == null) Knob("trash-2", t("Remove this wallpaper")) { TryOut.remove() }
            val go = if (a.cur != null) t("Save") else t("Set"); Box(Modifier.heightIn(min = 44.dp).clip(round(22)).background(Pal.acc).tap { if (a.cur != null) TryOut.done("save") else a.ask = true }.padding(horizontal = 24.dp, vertical = 8.dp), Alignment.Center) { Tx(go, 16f, w = 600, c = Pal.onAcc) }
        } }
        if (!a.bare) Box(Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(start = (L.inL + 14).dp, end = (L.inR + 14).dp, bottom = end.dp).then(if (wide) Modifier.width((side - 14).dp) else Modifier.widthIn(max = 430.dp)).onSizeChanged { low = it.height / L.den }, Alignment.Center) {
            key(a.tool, a.ask, a.place) { val p = rememberIn("nav"); Box(Modifier.graphicsLayer { alpha = p.x.coerceIn(0f, 1f); translationY = (1 - p.x) * 18 * density }) { if (a.ask) { if (a.place.isEmpty()) Where(a, wide) else Ask(a, wide) } else if (a.tool.isEmpty()) Bar(a) else Tray(a) } } }
    }
}
@Composable private fun Knob(glyph: String, label: String, bg: Color = Color(0xff24252d), f: () -> Unit) = IconBtn(glyph, label, c = Color.White, bg = bg, gl = 20.dp, f = f)

/** Reads the picture, and goes on with the next ones of a GIF. */
@Composable private fun Load(a: TryOut.At, m: Medium) = LaunchedEffect(a) {
    val b = withContext(Icons.pool) { Media.still(m, 2600)?.also { a.eyes = Media.eyes(m) } }; if (b == null) { L.toast(t("That picture couldn't be opened. Try another one.")); return@LaunchedEffect TryOut.cancel() }
    a.still = if (m.gif) b.copy(Bitmap.Config.ARGB_8888, false) else b; a.pic = a.still; a.tones = withContext(Icons.pool) { Media.tones(b) }
    if (m.gif && !Theme.still) { val g = withContext(Icons.pool) { runCatching { Gif(m) }.getOrNull() } ?: return@LaunchedEffect; val t0 = SystemClock.uptimeMillis(); while (true) { val at = a.from + ((SystemClock.uptimeMillis() - t0) % max(1, a.to - a.from)).toInt(); a.pic = withContext(Icons.pool) { g.at(at) }; delay(40) } }
}

/** The wallpaper the way it will look, without the icons. */
@Composable private fun Finished(a: TryOut.At) {
    val s = a.shade; val new = Build.VERSION.SDK_INT >= 31; val plain = s == Shade()
    // Phones before Android 12 can't soften what they are painting, so there it is painted once more whenever something changed.
    if (!plain && !new && !a.held) { val shot = a.shot(); val own = a.own(); var b by remember(a) { mutableStateOf<ImageBitmap?>(null) }; LaunchedEffect(shot.toString(), own.toList()) { val p = Walls.still(listOf(shot), 1f, (L.W * L.den / 2).roundToInt(), (L.H * L.den / 2).roundToInt(), own); b = withContext(Icons.pool) { runCatching { p.value.asImageBitmap() }.getOrNull() } }; val x = b; if (x != null) { Image(x, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds); return } }
    Box(Modifier.fillMaxSize().then(if (plain || !new) Modifier else Modifier.graphicsLayer { clip = true; renderEffect = if (Build.VERSION.SDK_INT >= 31) effect(s, size.width, size.height) else null })) { if (a.m != null) Own(a, a.m) else BuiltIn(a) }
}
@androidx.annotation.RequiresApi(31) private fun effect(s: Shade, w: Float, h: Float): androidx.compose.ui.graphics.RenderEffect? {
    val far = Walls.effect(s.blur, w, h); val soft = if (s.blur > 0) RenderEffect.createBlurEffect(far, far, Shader.TileMode.CLAMP) else null; val tone = Walls.tone(Walls.Shot(Back("", "", false, false, false, null, null), null, null, s))?.let { ColorMatrixColorFilter(it) }
    return (if (tone == null) soft else if (soft == null) RenderEffect.createColorFilterEffect(tone) else RenderEffect.createColorFilterEffect(tone, soft))?.asComposeRenderEffect()
}
@Composable private fun BuiltIn(a: TryOut.At) {
    val own = a.own(); val dark = a.dark; var b by remember(a) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(a, own.toList(), dark) { val w = (L.W * L.den).roundToInt(); val h = (L.H * L.den).roundToInt(); b = withContext(Icons.pool) { val s = min(1f, 1080f / min(w, h)); val x = Bitmap.createBitmap((w * s).roundToInt(), (h * s).roundToInt(), Bitmap.Config.ARGB_8888); Paints.draw(android.graphics.Canvas(x), a.name, x.width.toFloat(), x.height.toFloat(), dark, Paints.start(a.name), own); x.asImageBitmap() } }
    b?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }; if (a.move && !Theme.still) MovingPicture(listOf(Walls.Shot(Back("", a.name, dark, true, false, null, null), null, null)), Modifier.fillMaxSize(), own = own)
}
@Composable private fun Own(a: TryOut.At, m: Medium) {
    val still = a.still ?: return; val f = a.fit; val soft = remember(still, f.plain) { Media.edges(still, m, L.W, L.H, f) }
    Box(Modifier.fillMaxSize().drawBehind { val b = a.pic ?: still; drawIntoCanvas { Media.draw(it.nativeCanvas, b, m, size.width, size.height, a.fit, soft) } })
    if (m.video && !Theme.still) MovingPicture(remember(a) { listOf(Walls.Shot(Back("", m.id, false, false, false, null, null), m, null)) }, Modifier.fillMaxSize(), time = remember(a) { FilmTime(a.from / 1000.0) }, fit = f, part = a.from..a.to)
}

/** Fingers on the wallpaper. One tap hides everything else, two taps switch between filling the screen and all of the picture. */
@Composable private fun Modifier.hand(a: TryOut.At): Modifier {
    val m = a.m; val iw = m?.w?.toFloat() ?: 1f; val ih = m?.h?.toFloat() ?: 1f; val scope = rememberCoroutineScope(); val name = Media.name(a.name)
    fun size(z: Float) { a.fit = Backs.size(a.fit, a.spot().cov, z) }
    fun move(x: Float, y: Float) { val s = a.spot(); a.fit = Backs.move(iw, ih, L.W, L.H, a.fit, s.x + x, s.y + y) }
    return this.semantics { contentDescription = name; fun act(s: String, f: () -> Unit) = CustomAccessibilityAction(s) { f(); true }
        customActions = listOf(act(if (a.bare) t("Show the buttons") else t("Hide the buttons")) { a.bare = !a.bare }) + if (m == null) emptyList() else listOf(act(t("Zoom in")) { size(a.spot().z * 1.15f) }, act(t("Zoom out")) { size(a.spot().z / 1.15f) }, act(t("Move left")) { move(-L.W / 10, 0f) }, act(t("Move right")) { move(L.W / 10, 0f) }, act(t("Move up")) { move(0f, -L.H / 10) }, act(t("Move down")) { move(0f, L.H / 10) }) }
        .pointerInput(a) { if (m != null) awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { size(a.spot().z * if (e.changes[0].scrollDelta.y < 0) 1.06f else .94f); e.changes.forEach { it.consume() } } } } }
        .pointerInput(a) { var tapAt = 0L; awaitEachGesture {
            awaitFirstDown(false); if (a.ask) { do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed }); a.ask = false; a.place = ""; return@awaitEachGesture }
            var moved = false; var sum = Offset.Zero; var z = 0f; var x = 0f; var y = 0f; val den = density
            do {
                val e = awaitPointerEvent(); val pan = e.calculatePan(); val by = e.calculateZoom(); sum += pan
                if (!moved && (sum.getDistance() > viewConfiguration.touchSlop / 2 || by != 1f)) { moved = true; if (m != null) { val s = a.spot(); z = s.z; x = s.x; y = s.y; a.held = true } }
                if (moved && m != null) {
                    if (by != 1f) { z *= by; size(z); val s = a.spot(); x = s.x; y = s.y }; x += pan.x / den; y += pan.y / den; val s = a.spot()
                    // The middle holds on a little.
                    val gx = abs(x) < 9 && abs(s.w - L.W) > 2; val gy = abs(y) < 9 && abs(s.h - L.H) > 2; a.guideX = gx; a.guideY = gy; a.fit = Backs.move(iw, ih, L.W, L.H, a.fit, if (gx) 0f else x, if (gy) 0f else y)
                }
                e.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
            } while (e.changes.any { it.pressed })
            a.held = false; a.guideX = false; a.guideY = false; if (moved) return@awaitEachGesture; val n = SystemClock.uptimeMillis()
            if (m == null) { if (a.tool.isEmpty()) a.bare = !a.bare } else if (n - tapAt < 320) { tapAt = 0; a.fit = a.fit.copy(whole = a.spot().full, zoom = 100f, x = 0f, y = 0f, auto = false) } else { tapAt = n; scope.launch { delay(330); if (tapAt == n && a.tool.isEmpty() && !a.ask) a.bare = !a.bare } }
        } }
}

// ---------- the bar, and the tool that takes its place ----------
@Composable private fun Bar(a: TryOut.At) = Row(Modifier.clip(round(32)).background(PLATE).padding(10.dp, 6.dp)) {
    @Composable fun one(glyph: String, label: String, f: () -> Unit) = Column(Modifier.widthIn(min = 70.dp).heightIn(min = 54.dp).clip(round(20)).tap(fill = Color.White.copy(alpha = .1f), f = f).padding(6.dp, 7.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Gl(glyph, 22.dp, Color.White); Tx(label, 12f, w = 600, c = Color.White, lines = 1) }
    if (a.m != null) { one("fullscreen", t("Fit")) { a.open("fit") }; one("crop", t("Crop")) { a.open("crop") }; if (a.m.moves) one("scissors", t("Trim")) { a.open("trim") } }
    else { one(if (a.dark) "moon" else "sun", if (a.dark) t("Dark") else t("Light")) { a.dark = !a.dark }; if (a.twoWays) one(if (a.move) "pause" else "play", if (a.move) t("Stop") else t("Move")) { a.move = !a.move }; if (a.name == OWN_COLORS) one("palette", t("Colors")) { a.open("tint") } }
    one("sparkles", t("Effects")) { a.open("look") }
}
/** Choices next to each other on the dark plate. [on] can be none of them. */
@Composable private fun Pick(l: List<String>, on: Int, f: (Int) -> Unit) = Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(round(20)).background(Color.White.copy(alpha = .1f)).padding(3.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
    l.forEachIndexed { i, n -> Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 38.dp).clip(round(17)).background(if (i == on) Color.White else Color.Transparent).semantics { selected = i == on }.tap(role = Role.RadioButton, fill = Color.White.copy(alpha = .1f)) { f(i) }.padding(2.dp, 4.dp), Alignment.Center) { Tx(n, 14f, w = 500, c = if (i == on) Color(0xff111111) else Color.White, align = TextAlign.Center, lines = 1) } }
}
@Composable private fun Dot(on: Boolean, label: String, size: Dp = 34.dp, f: () -> Unit, face: @Composable () -> Unit) = Box(Modifier.size(size + 12.dp).clip(CircleShape).then(if (on) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier).semantics(true) { contentDescription = label; selected = on }.tap(role = Role.RadioButton, fill = Color.Transparent, f = f), Alignment.Center) { Box(Modifier.size(size).clip(CircleShape).border(1.5.dp, Color.White.copy(alpha = .4f), CircleShape)) { face() } }
@Composable private fun Turner(value: Int, min: Int, max: Int, sign: String, label: String, m: Modifier = Modifier, f: (Int) -> Unit) = Row(m, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Slide(value, min, max, 1, label, Modifier.weight(1f), track = Color.White.copy(alpha = .24f), set = f); Tx("$value$sign", 14.5f, Modifier.widthIn(min = 44.dp), c = Color.White, align = TextAlign.End) }
/** Any color, on a plate in the colors of the launcher. */
@Composable private fun Hues(label: String, v: String, f: (String) -> Unit) = Box(Modifier.fillMaxWidth().clip(round(20)).background(Pal.p).padding(12.dp, 2.dp, 12.dp, 12.dp)) { ColorPick(label, v, f) }

@Composable private fun Tray(a: TryOut.At) = Column(Modifier.fillMaxWidth().clip(round(30)).background(PLATE)) {
    Column(Modifier.fillMaxWidth().heightIn(max = (L.H * .52f).dp).verticalScroll(rememberScrollState()).padding(18.dp, 18.dp, 18.dp, 6.dp), Arrangement.spacedBy(14.dp)) { when (a.tool) {
        "fit" -> FitTool(a, a.m!!); "crop" -> CropTool(a)
        "trim" -> { Trim(a, a.m!!); Tx(t("%s to %s", secs(a.from, a.m.long), secs(a.to, a.m.long)), 14f, Modifier.fillMaxWidth(), c = FAINT, align = TextAlign.Center) }
        "look" -> { val s = a.shade; val i = a.fx; Pick(EFFECTS.map { t(it.first) }, i) { a.fx = it }; key(i) { Turner(listOf(s.blur, s.dim, s.sat)[i], 0, EFFECTS[i].second, "%", t(EFFECTS[i].first)) { a.shade = when (i) { 0 -> a.shade.copy(blur = it); 1 -> a.shade.copy(dim = it); else -> a.shade.copy(sat = it) } } } }
        "tint" -> { val from = if (a.dark) 2 else 0; val i = a.pick.coerceIn(0, 1); val names = listOf(t("Top color"), t("Bottom color")); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) { for (k in 0..1) Dot(i == k, names[k], 42.dp, { a.pick = k }) { Box(Modifier.fillMaxSize().background(a.colors[from + k].col)) } }; key(i, from) { Hues(names[i], a.colors[from + i]) { a.colors[from + i] = it } } }
    } }
    Row(Modifier.fillMaxWidth().padding(8.dp, 0.dp, 8.dp, 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Quiet(t("Cancel"), c = FAINT) { a.close(false) }; Tx(t(TOOLS.getValue(a.tool)), 15f, w = 600, c = Color.White); Quiet(t("Done"), c = Color.White) { a.close(true) } }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FitTool(a: TryOut.At, m: Medium) {
    val s = a.spot(); val f = a.fit
    Pick(listOf(t("Automatic"), t("Fill"), t("Whole")), if (f.auto) 0 else if (s.full) 1 else if (abs(s.z - 1) < .01f) 2 else -1) { a.pick = -1; a.fit = if (it == 0) Backs.auto(a.eyes, m.w.toFloat(), m.h.toFloat(), L.W, L.H) else f.copy(whole = it == 2, zoom = 100f, x = 0f, y = 0f, auto = false) }
    if (s.full) return; val still = a.still ?: return; val tones = a.tones ?: return; val soft = remember(still, f.plain) { Media.edges(still, m, L.W, L.H, f).asImageBitmap() }; val own = f.fill == "Color" && f.top !in tones.list
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)) {
        Dot(f.fill == "Blur", t("Blurred picture behind it"), f = { a.pick = -1; a.fit = f.copy(fill = "Blur") }) { Image(soft, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        tones.pairs.forEachIndexed { i, (x, y) -> Dot(f.fill == "Gradient" && f.top == x && f.low == y, t("Gradient %s behind it", i + 1), f = { a.pick = -1; a.fit = f.copy(fill = "Gradient", top = x, low = y) }) { Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(x.col, y.col)))) } }
        for (c in tones.list) Dot(f.fill == "Color" && f.top == c, t("Color %s behind it", c), f = { a.pick = -1; a.fit = f.copy(fill = "Color", top = c) }) { Box(Modifier.fillMaxSize().background(c.col)) }
        Dot(own || a.pick == 0, t("Any color behind it"), f = { a.pick = if (a.pick == 0) -1 else 0 }) { Box(Modifier.fillMaxSize().background(Brush.sweepGradient(listOf(Color(0xffff5555), Color(0xffffdd55), Color(0xff55ee66), Color(0xff55ddff), Color(0xff6666ff), Color(0xffff55ee), Color(0xffff5555))))) }
    }
    if (a.pick == 0) Hues(t("Background"), f.top) { a.fit = a.fit.copy(fill = "Color", top = it) }
}
@Composable private fun CropTool(a: TryOut.At) {
    Pick(SHAPES.map { t(it.first) }, a.shape) { a.shape = it; val r = a.want; if (r > 0) a.fit = a.fit.copy(crop = Backs.cropTo(a.fit.crop, r, a.ratio), auto = false) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val bg = Color.White.copy(alpha = .12f); Knob("rotate-cw", t("Turn"), bg) { a.shape = 0; a.fit = Backs.turn(a.fit) }; Knob("flip-horizontal-2", t("Flip"), bg) { a.fit = Backs.flip(a.fit) }
        Turner(a.fit.tilt, -45, 45, "°", t("Straighten"), Modifier.weight(1f)) { a.fit = a.fit.copy(tilt = if (abs(it) < 2) 0 else it, auto = false) }
    }
}
/** All of the picture with a frame around the part that is kept. Its corners, edges and all of it can be dragged. */
@Composable private fun CropView(a: TryOut.At, m: Medium, mod: Modifier) {
    /** Left, top, width and height of the picture in a room of [w] by [h]. */
    fun area(w: Float, h: Float, den: Float): FloatArray { val r = a.ratio; val pw = min(w - 44 * den, (h - 30 * den) * r).coerceAtLeast(1f); val ph = pw / r; return floatArrayOf((w - pw) / 2, (h - ph) / 2, pw, ph) }
    fun pull(on: Pair<Int, Int>, x: Float, y: Float) { a.fit = a.fit.copy(crop = Backs.pull(a.fit.crop, on, x, y, a.want, a.ratio, .1f), auto = false) }
    Box(mod.fillMaxSize().clipToBounds().semantics { contentDescription = t("Drag the corners to crop"); fun act(s: String, f: () -> Unit) = CustomAccessibilityAction(s) { f(); true }
        customActions = listOf(act(t("Smaller")) { pull(1 to 1, -.05f, -.05f) }, act(t("Bigger")) { pull(1 to 1, .05f, .05f) }, act(t("Move left")) { pull(0 to 0, -.05f, 0f) }, act(t("Move right")) { pull(0 to 0, .05f, 0f) }, act(t("Move up")) { pull(0 to 0, 0f, -.05f) }, act(t("Move down")) { pull(0 to 0, 0f, .05f) }) }
        .pointerInput(a) { awaitEachGesture {
            val d = awaitFirstDown(); val q = area(size.width.toFloat(), size.height.toFloat(), density); val c = a.fit.crop; val on = Backs.grab(c, d.position.x - q[0], d.position.y - q[1], q[2], q[3], 28 * density) ?: return@awaitEachGesture
            drag(d.id) { it.consume(); val p = it.position - d.position; a.fit = a.fit.copy(crop = Backs.pull(c, on, p.x / q[2], p.y / q[3], a.want, a.ratio, 40 * density / max(q[2], q[3])), auto = false) }
        } }.drawBehind {
            val b = a.pic ?: return@drawBehind; val q = area(size.width, size.height, density); val f = a.fit; val x = q[0] + f.crop.x * q[2]; val y = q[1] + f.crop.y * q[3]; val w = f.crop.w * q[2]; val h = f.crop.h * q[3]; val dp = density
            drawIntoCanvas { val c = it.nativeCanvas; c.save(); c.concat(Media.matrix(Backs.lay(f, q[2], q[3], x + w / 2, y + h / 2), b.width.toFloat(), b.height.toFloat())); c.drawBitmap(b, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); c.restore() }
            val dim = DARK.copy(alpha = .66f); drawRect(dim, size = Size(size.width, y)); drawRect(dim, Offset(0f, y + h), Size(size.width, max(0f, size.height - y - h))); drawRect(dim, Offset(0f, y), Size(x, h)); drawRect(dim, Offset(x + w, y), Size(max(0f, size.width - x - w), h))
            for (i in 1..2) { val l = Color.White.copy(alpha = .4f); drawLine(l, Offset(x + w * i / 3, y), Offset(x + w * i / 3, y + h), dp); drawLine(l, Offset(x, y + h * i / 3), Offset(x + w, y + h * i / 3), dp) }; drawRect(Color.White, Offset(x, y), Size(w, h), style = Stroke(1.5f * dp))
            val n = minOf(22 * dp, w / 3, h / 3); for (i in listOf(0, 1)) for (j in listOf(0, 1)) { val u = x + w * i; val v = y + h * j; drawLine(Color.White, Offset(u, v), Offset(u + if (i == 0) n else -n, v), 4 * dp, StrokeCap.Round); drawLine(Color.White, Offset(u, v), Offset(u, v + if (j == 0) n else -n), 4 * dp, StrokeCap.Round) }
        })
}

private fun secs(ms: Int, long: Int) = if (long < 10_000) "%.1f s".format(java.util.Locale.getDefault(), ms / 1000f) else "%d:%02d".format(java.util.Locale.getDefault(), ms / 60000, ms / 1000 % 60)
/** Stills along a video with a handle at each end of the part that plays. */
@Composable private fun Trim(a: TryOut.At, m: Medium) = BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp)) {
    val w = maxWidth.value; val knob = 22f; val pics = remember(m.id) { mutableStateMapOf<Int, ImageBitmap>() }; LaunchedEffect(m.id) { withContext(Icons.pool) { Media.strip(m, 7) { i, b -> pics[i] = b.asImageBitmap() } } }; val least = min(if (m.gif) 200 else 1000, m.long / 2)
    fun x(ms: Int) = knob / 2 + (w - knob) * ms / m.long
    fun set(first: Boolean, ms: Int) { if (first) a.from = ms.coerceIn(0, a.to - least) else a.to = ms.coerceIn(a.from + least, m.long) }
    Row(Modifier.fillMaxSize().padding(horizontal = (knob / 2).dp, vertical = 4.dp).clip(round(12)).background(Color(0xff2a2a30)).drawWithContent { drawContent(); val p = density; fun q(ms: Int): Float { return (x(ms) - knob / 2) * p }; drawRect(Color.Black.copy(alpha = .62f), size = Size(q(a.from), size.height)); drawRect(Color.Black.copy(alpha = .62f), Offset(q(a.to), 0f), Size(size.width - q(a.to), size.height)) }) { for (i in 0 until 7) Box(Modifier.weight(1f).fillMaxHeight()) { pics[i]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }
    Box(Modifier.fillMaxSize().pointerInput(a, w) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); val px = d.position.x / density; val first = abs(px - x(a.from)) <= abs(px - x(a.to)); fun at(p: Float): Int { return ((p / density - knob / 2) / (w - knob) * m.long).toInt() }; drag(d.id) { set(first, at(it.position.x)); it.consume() } } })
    for (first in listOf(true, false)) { val v = if (first) a.from else a.to; Box(Modifier.offset((x(v) - knob / 2).dp).size(knob.dp, 56.dp).semantics { contentDescription = if (first) t("Start") else t("End"); stateDescription = secs(v, m.long); progressBarRangeInfo = ProgressBarRangeInfo(v.toFloat(), 0f..m.long.toFloat()); setProgress { set(first, it.toInt()); true } }, Alignment.Center) { Box(Modifier.size(12.dp, 54.dp).clip(round(6)).background(Color.White), Alignment.Center) { Box(Modifier.size(2.5.dp, 18.dp).background(Color(0xffb0b0b8))) } } }
}

// ---------- where, and then when ----------
/** Where it shows, as pictures of both screens. */
@Composable private fun Where(a: TryOut.At, wide: Boolean) = Column(Modifier.fillMaxWidth().clip(round(30)).background(PLATE).padding(12.dp, if (wide) 14.dp else 20.dp, 12.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    val ar = L.W / L.H; val h = min(if (wide) 66f else 150f, 74 / ar); val w = h * ar; var pic by remember(a) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(a) { val p = Walls.still(listOf(a.shot()), 1f, max(1, (w * L.den).roundToInt()), max(1, (h * L.den).roundToInt()), a.own()); pic = withContext(Icons.pool) { runCatching { p.value.asImageBitmap() }.getOrNull() } }
    @Composable fun one(lock: Boolean, k: Float, m: Modifier) = Box(m.size((w * k).dp, (h * k).dp).clip(round(14)).background(Color(0xff3a3b44)).border(1.dp, Color.White.copy(alpha = .25f), round(14))) { pic?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }; if (lock) LockFace(w * k) else SmallHome(w * k) }
    Tx(t("Where should it show?"), 18f, Modifier.semantics { heading() }, 700, Color.White, TextAlign.Center)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) { for ((k, n) in listOf("home" to t("Home screen"), "lock" to t("Lock screen"), "both" to t("Both"))) Column(Modifier.weight(1f, false).widthIn(min = 90.dp).clip(round(16)).tap(fill = Color.White.copy(alpha = .1f)) { a.place = k }.padding(3.dp, 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(w.dp, h.dp)) { if (k == "both") { one(true, .8f, Modifier.align(Alignment.TopStart)); one(false, .8f, Modifier.align(Alignment.BottomEnd)) } else one(k == "lock", 1f, Modifier) }; Tx(n, 13f, w = 500, c = Color.White, align = TextAlign.Center, lines = 2) } }
    if ((a.m?.moves ?: a.move) && !Store.on("wallLive")) Tx(t("It stands still on the lock screen."), 13f, c = FAINT, align = TextAlign.Center)
}
/** When it shows. Every answer is a picture of what you get: what the other half of the day keeps is in it too. */
@Composable private fun Ask(a: TryOut.At, wide: Boolean) = Column(Modifier.fillMaxWidth().clip(round(30)).background(PLATE).padding(12.dp, if (wide) 14.dp else 20.dp, 12.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    val l = (if (a.m == null) listOf("pair" to t("Light and dark")) else emptyList()) + listOf("always" to t("Always"), "light" to t("Only light"), "dark" to t("Only dark")); val ar = L.W / L.H; val h = min(if (wide) 66f else 134f, 66 / ar); val w = h * ar
    LaunchedEffect(a) { a.answers = emptyList(); val now = if (a.place == "lock") Walls.lock().ifEmpty { Walls.slots() } else Walls.slots(); val pw = max(1, (w * L.den).roundToInt()); val ph = max(1, (h * L.den).roundToInt()); val own = a.own()
        val it = Walls.still(listOf(a.shot()), 1f, pw, ph, own); val light = Walls.still(listOf(a.shot(false)), 1f, pw, ph, own); val dark = Walls.still(listOf(a.shot(true)), 1f, pw, ph, own); val old = List(2) { i -> Walls.still(Walls.shots(Showing(now, min(i, now.size - 1))), 1f, pw, ph) }
        a.answers = withContext(Icons.pool) { runCatching { l.map { (k, _) -> when (k) { "pair" -> split(light.value, dark.value); "light" -> split(it.value, old[1].value); "dark" -> split(old[0].value, it.value); else -> it.value.asImageBitmap() } } }.onFailure { android.util.Log.w(TAG, "no pictures for the question", it) }.getOrDefault(emptyList()) } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Knob("chevron-left", t("Back"), Color.Transparent) { a.place = "" }; Tx(when (a.place) { "home" -> t("When should the home screen show it?"); "lock" -> t("When should the lock screen show it?"); else -> t("When should both show it?") }, 18f, Modifier.weight(1f).semantics { heading() }, 700, Color.White, TextAlign.Center, lines = 2); Spacer(Modifier.width(44.dp)) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) { l.forEachIndexed { i, (k, n) -> Column(Modifier.weight(1f, false).widthIn(min = 76.dp).clip(round(16)).tap(fill = Color.White.copy(alpha = .1f)) { TryOut.done(k, a.place) }.padding(3.dp, 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(w.dp, h.dp).clip(round(14)).background(Color.White.copy(alpha = .1f)).border(1.dp, Color.White.copy(alpha = .25f), round(14))) { a.answers.getOrNull(i)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) } }; Tx(n, 13f, w = 500, c = Color.White, align = TextAlign.Center, lines = 2) } } }
}
/** Light on the upper left, and dark on the lower right. */
private fun split(a: Bitmap, b: Bitmap): ImageBitmap { val o = a.copy(Bitmap.Config.ARGB_8888, true); val w = o.width.toFloat(); val h = o.height.toFloat(); val c = android.graphics.Canvas(o); c.clipPath(android.graphics.Path().apply { moveTo(w, 0f); lineTo(w, h); lineTo(0f, h); close() }); c.drawBitmap(b, 0f, 0f, null); return o.asImageBitmap() }
