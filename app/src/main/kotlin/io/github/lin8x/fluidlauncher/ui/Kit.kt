package io.github.lin8x.fluidlauncher.ui

import android.graphics.Typeface
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Choreographer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.R
import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.roundToInt

// ---------- movement ----------
/** Moves every spring that isn't at rest, once a frame. Nothing runs while nothing moves. */
object Ticker : Choreographer.FrameCallback {
    private val live = LinkedHashSet<UiSpring>(); private val loops = LinkedHashMap<String, (Double) -> Unit>(); private var last = 0L; private var on = false
    fun add(s: UiSpring) { live += s; start() }
    /** Runs something every frame until it's taken away again. */
    fun loop(id: String, f: ((Double) -> Unit)?) { if (f == null) loops.remove(id) else { loops[id] = f; start() } }
    private fun start() { if (!on) { on = true; last = 0; Choreographer.getInstance().postFrameCallback(this) } }
    override fun doFrame(now: Long) {
        val dt = if (last == 0L) 1 / 120.0 else ((now - last) / 1e9).coerceIn(0.0, .034); last = now
        for (s in live.toList()) if (!s.frame(dt) && !s.busy) live -= s
        for (l in loops.values.toList()) l(dt)
        Snapshot.sendApplyNotifications()
        on = live.isNotEmpty() || loops.isNotEmpty(); if (on) Choreographer.getInstance().postFrameCallback(this)
    }
}

/** A spring whose value draws the screen again when it changes. */
class UiSpring(start: Float, eps: Float = .001f) : Spring(start, eps) {
    private val s = mutableFloatStateOf(start)
    override var x: Float get() = s.floatValue; set(v) { s.floatValue = v }
    override fun wake() = Ticker.add(this)
    fun go(to: Float, cat: String, v: Float? = null, end: (() -> Unit)? = null) = go(to, mv(cat), v, end)
}

fun mv(cat: String) = Motion.move(cat, Store.get, Store.anim, Theme.still)
fun st(cat: String) = Motion.style(cat, Store.anim, Theme.still)
fun sz(cat: String) = Motion.size(cat, Store.get, Store.anim)
/** Makes waits longer when everything is set to be slow. */
val slow get() = (100f / Store.int("speed")).coerceIn(.5f, 2.5f)

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** A one-time movement from 0 to 1 that starts when it first comes on screen. */
@Composable fun rememberIn(cat: String, delay: Int = 0): UiSpring { val s = remember { UiSpring(0f) }; LaunchedEffect(Unit) { val m = mv(cat); s.go(1f, Move(m.off, m.r, m.z, m.delay + delay / 1000.0 / m.speed, m.curve, m.speed)) }; return s }

object Buzz {
    var v: Vibrator? = null
    fun tick(ms: Int) { if (!Store.on("haptics")) return; runCatching { v?.takeIf { it.hasVibrator() }?.vibrate(VibrationEffect.createOneShot(ms.toLong(), (Store.int("hapticStrength") * 1.1f).roundToInt().coerceIn(1, 255))) } }
}

// ---------- colors ----------
object Pal {
    private fun c(l: Long, d: Long) = Color(if (Theme.dark) d else l)
    val p get() = c(0xffffffff, 0xff1c1c1f)
    val g get() = if (Theme.black) Color.Black else c(0xfff2f2f6, 0xff0b0b0d)
    val t get() = c(0xff0c0c0e, 0xffffffff)
    val t2 get() = if (Store.on("contrast")) t else c(0xff67676e, 0xff9a9aa2)
    val ln get() = if (Store.on("contrast")) Color(0x99808080) else c(0x243c3c43, 0x1fffffff)
    val fill get() = c(0x24767680, 0x4d767680)
    val acc get() = Color(Theme.accent)
    /** Writing on the accent color. */
    val onAcc get() = if (lum(Theme.accent) > .68f) Color(0xff101014) else Color.White
    val red get() = c(0xffd3302a, 0xffff6f66)
    val good get() = c(0xff1c7a3e, 0xff5fd08a)
    val frost: Color get() = if (Theme.solid) p else pane(maxOf(if (Walls.soft == null) .92f else 0f, Store.int("uiAlpha") / 100f), tint = c(0xfff6f6fa, 0xff26262a)).fill
    /** Bright wallpapers need dark writing. */
    val lightWall get() = Walls.lum * (1 - Store.int("wallDim") / 100f) > .62f
    val onWall get() = if (lightWall) Color(0xff111111) else Color.White

    /** A piece of glass and the writing on it. */
    class Pane(val fill: Color, val ink: Color)
    /**
     * Glass that follows the light or dark theme. It is as see-through as [alpha] says, or less if the writing on it would be hard to read
     * over what is behind [at]. [left] is how much light still comes through what darkens the wallpaper. Another [tint] picks its own writing.
     */
    fun pane(alpha: Float, at: Box4? = null, left: Float = 1 - Store.int("wallDim") / 100f, tint: Color? = null, open: Boolean = left < .99f, white: Boolean? = Theme.dark, want: Float = 6f): Pane {
        val t = tint ?: c(0xffffffff, 0xff1e2027); val b = Walls.behind(at, open)
        val r = Clear.pane(lum(t.toArgb()), if (Theme.solid) maxOf(alpha, .92f) else alpha, b[0] * left, b[1] * left, if (Store.on("contrast")) maxOf(want, 9f) else want, white)
        return Pane(t.copy(alpha = r.alpha), if (r.white) Color.White else Color(0xff111111))
    }
    /** Writing straight on the blurred and darkened wallpaper. */
    fun over(left: Float) = if (Walls.lum * left > .55f) Color(0xff111111) else Color.White
}
val String.col get() = Color(hex(this))
/** The color chosen for the dock or folders. */
fun tone(kind: String, own: String) = when (kind) { "Dark" -> Color(0xff0e1018); "Accent" -> Pal.acc; "Your color" -> own.col; else -> Color.White }

// ---------- text ----------
private val inter = FontFamily(Font(R.font.inter_400, FontWeight.W400), Font(R.font.inter_500, FontWeight.W500), Font(R.font.inter_600, FontWeight.W600), Font(R.font.inter_700, FontWeight.W700))
private val nunito = FontFamily(Font(R.font.nunito_400, FontWeight.W400), Font(R.font.nunito_700, FontWeight.W700))
private val atkinson = FontFamily(Font(R.font.atkinson_400, FontWeight.W400), Font(R.font.atkinson_700, FontWeight.W700))
private val narrow = FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
fun family(name: String): FontFamily = if (Store.on("dysFont")) atkinson else when (name) { "Round" -> nunito; "Bookish" -> FontFamily.Serif; "Typewriter" -> FontFamily.Monospace; "Narrow" -> narrow; else -> inter }

/** Text sizes are in dp: the phone's own text size and the one in Settings are both in here. */
object Ts { var phone by mutableFloatStateOf(1f); val all get() = (Store.int("textSize") / 100f * phone).coerceAtMost(2.2f) }

@Composable fun style(size: Float, w: Int = 400, c: Color = Pal.t, font: String = Store.str("font"), align: TextAlign = TextAlign.Start, scale: Boolean = true, shadow: Shadow? = null, height: TextUnit = 1.32.em) =
    TextStyle(color = c, fontSize = (size * if (scale) Ts.all else 1f).sp, fontWeight = FontWeight((if (Store.on("bold")) w + 200 else w).coerceIn(100, 800)), fontFamily = family(font), textAlign = align, shadow = shadow, lineHeight = height,
        letterSpacing = if (Store.on("dysFont")) .03.em else if (size >= 22) (-.028).em else (-.01).em)

@Composable fun Tx(s: String, size: Float, m: Modifier = Modifier, w: Int = 400, c: Color = Pal.t, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE, font: String = Store.str("font"), scale: Boolean = true, shadow: Shadow? = null) =
    BasicText(s, m, style(size, w, c, font, align, scale, shadow), overflow = TextOverflow.Ellipsis, maxLines = lines)

@Composable fun Gl(name: String, size: Dp = 22.dp, c: Color = Pal.t, m: Modifier = Modifier, w: Float = 2f) {
    val p = remember(name) { Glyphs.path(name).asComposePath() }
    Box(m.size(size).drawBehind { scale(this.size.width / 24f, Offset.Zero) { drawPath(p, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) } })
}

// ---------- surfaces ----------
fun round(r: Int) = RoundedCornerShape(r.dp)
val panel get() = Store.int("uiRadius")

/** Frosted glass: the blurred wallpaper behind it, with a color over it. */
@Composable fun Modifier.frost(shape: Shape, color: Color = Pal.frost, edge: Boolean = true): Modifier {
    var at by remember { mutableStateOf(Offset.Zero) }; val soft = Walls.soft; val solid = Theme.solid
    val w = Launcher.W; val h = Launcher.H
    return this.onGloballyPositioned { at = it.positionInRoot() }.clip(shape).drawBehind {
        if (soft != null && !solid && color.alpha < 1) drawImage(soft, dstOffset = IntOffset(-at.x.roundToInt(), -at.y.roundToInt()), dstSize = IntSize(w.dp.roundToPx(), h.dp.roundToPx()), filterQuality = FilterQuality.Low)
        drawRect(color)
    }.then(if (edge && !solid) Modifier.border(.7.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (Theme.dark) .2f else .55f), Color.White.copy(alpha = .08f))), shape) else Modifier)
}

@Composable fun Modifier.tap(label: String? = null, on: Boolean = true, role: Role? = Role.Button, fill: Color = Color.Unspecified, f: () -> Unit): Modifier {
    val s = remember { MutableInteractionSource() }; val down by s.collectIsPressedAsState(); val focus by s.collectIsFocusedAsState(); val keys = LocalInputModeManager.current.inputMode == InputMode.Keyboard; val acc = Pal.acc; val c = if (fill == Color.Unspecified) Pal.fill else fill
    return this.drawBehind { if (down) drawRect(c) }.then(if (focus && keys) Modifier.border(2.5.dp, acc, round(10)) else Modifier).clickable(s, null, on, label, role, f)
}

@Composable fun IconBtn(glyph: String, label: String, m: Modifier = Modifier, c: Color = Pal.t, bg: Color = Color.Transparent, size: Dp = 44.dp, gl: Dp = 22.dp, f: () -> Unit) =
    Box(m.size(size).clip(RoundedCornerShape(50)).background(bg).semantics { contentDescription = label }.tap(f = f), Alignment.Center) { Gl(glyph, gl, c) }

/** The main button of a page. */
@Composable fun Big(text: String, m: Modifier = Modifier, glyph: String? = null, on: Boolean = true, f: () -> Unit) =
    Row(m.fillMaxWidth().heightIn(min = 50.dp).clip(round(25)).background(if (on) Pal.acc else Pal.fill).tap(on = on, fill = Color.Black.copy(alpha = .14f), f = f).padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.Center, Alignment.CenterVertically) {
        val c = if (on) Pal.onAcc else Pal.t2; if (glyph != null) { Gl(glyph, 17.dp, c); Spacer(Modifier.width(9.dp)) }; Tx(text, 16f, w = 600, c = c, align = TextAlign.Center)
    }
@Composable fun Quiet(text: String, m: Modifier = Modifier, c: Color = Pal.acc, f: () -> Unit) =
    Box(m.heightIn(min = 46.dp).clip(round(16)).tap(f = f).padding(horizontal = 12.dp, vertical = 8.dp), Alignment.Center) { Tx(text, 15.5f, w = 600, c = c, align = TextAlign.Center) }
@Composable fun Soft(text: String, m: Modifier = Modifier, c: Color = Pal.acc, f: () -> Unit) =
    Box(m.heightIn(min = 46.dp).clip(round(15)).background(Pal.fill).tap(f = f).padding(horizontal = 14.dp, vertical = 8.dp), Alignment.Center) { Tx(text, 15f, w = 600, c = c, align = TextAlign.Center) }

@Composable fun Switch(on: Boolean, m: Modifier = Modifier) {
    val s = remember { UiSpring(if (on) 1f else 0f) }; LaunchedEffect(on) { s.go(if (on) 1f else 0f, if (Theme.still) Move(true, .01, 1.0) else Move(false, .34, .8)) }; val acc = Pal.acc; val off = Pal.fill
    Box(m.size(58.dp, 29.dp).drawBehind {
        val r = CornerRadius(size.height / 2); drawRoundRect(off, cornerRadius = r); drawRoundRect(acc, cornerRadius = r, alpha = s.x.coerceIn(0f, 1f))
        drawRoundRect(Color.White, Offset(2.5.dp.toPx() + 17.dp.toPx() * s.x, 2.5.dp.toPx()), Size(36.dp.toPx(), 24.dp.toPx()), CornerRadius(12.dp.toPx()))
    })
}

/** Every hue from left to right, as a picture: a gradient with this many colors made the graphics driver of the Android 14 emulator crash. */
private val rainbow by lazy { val n = 360; android.graphics.Bitmap.createBitmap(IntArray(n) { Color.hsl(it.toFloat(), .9f, .55f).toArgb() }, n, 1, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap() }

/** Drag anywhere along it, tap to jump, or use the keys of a screen reader. */
@Composable fun Slide(value: Int, min: Int, max: Int, step: Int, label: String, m: Modifier = Modifier, hue: Boolean = false, set: (Int) -> Unit) {
    val acc = Pal.acc; val fill = Pal.fill; val now by rememberUpdatedState(set); val cur by rememberUpdatedState(value)
    fun at(x: Float, w: Float, th: Float): Int { val k = ((x - th / 2) / (w - th)).coerceIn(0f, 1f); return (min + ((max - min) * k / step).roundToInt() * step).coerceIn(min, max) }
    Box(m.fillMaxWidth().height(40.dp).semantics { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), min.toFloat()..max.toFloat()); setProgress { now(it.roundToInt().coerceIn(min, max)); true } }
        .pointerInput(min, max, step) {
            val th = 34.dp.toPx()
            awaitEachGesture {
                val d = awaitFirstDown(); var last = cur; fun put(x: Float) { val v = at(x, size.width.toFloat(), th); if (v != last) { last = v; now(v) } }
                val c = awaitHorizontalTouchSlopOrCancellation(d.id) { ch, _ -> ch.consume() }
                if (c == null) { val up = currentEvent.changes.firstOrNull { it.id == d.id }; if (up != null && !up.isConsumed && !up.pressed) put(up.position.x) } else { put(c.position.x); horizontalDrag(c.id) { put(it.position.x); if (it.positionChange() != Offset.Zero) it.consume() } }
            }
        }.drawWithCache {
            val strip = if (hue) Path().apply { val y = size.height / 2; val k = 3.dp.toPx(); addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, y - k, size.width, y + k, CornerRadius(k))) } else null
            onDrawBehind {
                val th = 34.dp.toPx(); val y = size.height / 2; val tk = 6.dp.toPx(); val r = CornerRadius(tk / 2); val k = if (max == min) 0f else ((value - min).toFloat() / (max - min)).coerceIn(0f, 1f); val x = th / 2 + (size.width - th) * k
                if (strip != null) clipPath(strip) { drawImage(rainbow, dstOffset = IntOffset(0, (y - tk / 2).toInt()), dstSize = IntSize(size.width.toInt() + 1, tk.toInt() + 2)) } else { drawRoundRect(fill, Offset(0f, y - tk / 2), Size(size.width, tk), r); val z = if (min < 0 && max > 0) th / 2 + (size.width - th) * (-min.toFloat() / (max - min)) else 0f; drawRoundRect(acc, Offset(minOf(x, z), y - tk / 2), Size(kotlin.math.abs(x - z), tk), r) }
                val h = 24.dp.toPx(); drawRoundRect(Color.Black.copy(alpha = .16f), Offset(x - th / 2 - 1, y - h / 2 + 1.5.dp.toPx()), Size(th + 2, h), CornerRadius(h / 2)); drawRoundRect(Color.White, Offset(x - th / 2, y - h / 2), Size(th, h), CornerRadius(h / 2))
            }
        })
}

/** A row of choices where one is on. Wraps to more lines when they don't fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun <T> Chips(opts: List<T>, on: T?, m: Modifier = Modifier, bg: Color = Pal.fill, name: (T) -> String = { t(it.toString()) }, pick: (T) -> Unit) =
    FlowRow(m.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) {
        for (o in opts) { val sel = o == on; Box(Modifier.heightIn(min = 42.dp).clip(round(21)).background(if (sel) Pal.acc else bg).semantics { selected = sel }.tap(role = Role.RadioButton) { pick(o) }.padding(horizontal = 15.dp, vertical = 9.dp), Alignment.Center) { Tx(name(o), 14.5f, w = 500, c = if (sel) Pal.onAcc else Pal.t) } }
    }

/** Two to four short choices next to each other. */
@Composable fun <T> Seg(opts: List<T>, on: T?, m: Modifier = Modifier, name: (T) -> String = { t(it.toString()) }, pick: (T) -> Unit) =
    Row(m.fillMaxWidth().height(IntrinsicSize.Min).clip(round(15)).background(Pal.fill).padding(3.dp).selectableGroup()) {
        for (o in opts) { val sel = o == on; Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 42.dp).clip(round(12)).background(if (sel) (if (Theme.dark) Color(0xff5b5b63) else Color.White) else Color.Transparent).semantics { selected = sel }.tap(role = Role.RadioButton) { pick(o) }.padding(5.dp), Alignment.Center) { Tx(name(o), 14.5f, w = 500, align = TextAlign.Center) } }
    }

@Composable fun Field(value: String, set: (String) -> Unit, hint: String, m: Modifier = Modifier, glyph: String? = null, bg: Color = Pal.p, c: Color = Pal.t, r: Int = 15, h: Dp = 48.dp, lines: Int = 1, align: TextAlign = TextAlign.Start, size: Float = 17f, w: Int = 400,
    type: KeyboardType = KeyboardType.Text, ime: ImeAction = ImeAction.Done, clear: Boolean = glyph == "search", secret: Boolean = false, done: (() -> Unit)? = null) {
    var focus by remember { mutableStateOf(false) }; val fm = androidx.compose.ui.platform.LocalFocusManager.current
    Row(m.heightIn(min = h).clip(round(r)).background(bg).then(if (focus) Modifier.border(2.5.dp, Pal.acc, round(r)) else Modifier).padding(horizontal = 13.dp, vertical = if (lines > 1) 11.dp else 0.dp), Arrangement.spacedBy(8.dp), if (lines > 1) Alignment.Top else Alignment.CenterVertically) {
        if (glyph != null) Gl(glyph, 20.dp, c)
        BasicTextField(value, set, Modifier.weight(1f).onFocus { focus = it }.semantics { contentDescription = hint }, textStyle = style(size, w, c, align = align), singleLine = lines == 1, minLines = lines, maxLines = maxOf(lines, 1),
            cursorBrush = SolidColor(Pal.acc), visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None, keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = if (lines > 1) ImeAction.Default else ime), keyboardActions = KeyboardActions { done?.invoke(); fm.clearFocus() },
            decorationBox = { inner -> Box(Modifier.fillMaxWidth(), if (align == TextAlign.Center) Alignment.Center else Alignment.CenterStart) { if (value.isEmpty()) Tx(hint, size, c = c.copy(alpha = .62f), align = align, lines = if (lines == 1) 1 else 9); inner() } })
        if (clear && value.isNotEmpty()) IconBtn("x", t("Clear"), c = c, size = 34.dp, gl = 17.dp) { set("") }
    }
}
private fun Modifier.onFocus(f: (Boolean) -> Unit) = this.onFocusEvent { f(it.isFocused) }
fun Modifier.onFocusOf(f: (Boolean) -> Unit) = this.onFocusEvent { f(it.isFocused) }
fun Modifier.onEnter(f: () -> Unit) = this.onKeyEvent { e -> if (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.Spacebar) { if (e.type == KeyEventType.KeyUp) f(); true } else false }
fun Modifier.focusableOnly() = this.focusable()
/**
 * Keeps touches from reaching what is behind. Only the start of a touch is taken: taking the small movements every finger makes
 * during a tap would cancel the button under it.
 */
fun Modifier.block() = this.pointerInput(Unit) { awaitPointerEventScope { while (true) for (c in awaitPointerEvent().changes) if (c.changedToDown()) c.consume() } }
