package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val L = Launcher

/** What was changed about one part, in a few words. */
fun catSum(c: Cat): String {
    val a = Store.anim[c.id] ?: Anim(); if (!a.on) return t("Off")
    return listOf(t(a.style ?: c.styles[0]), if (a.speed != 100) t("%s%% speed", a.speed) else "", if (a.bounce > 0) t("more bounce") else if (a.bounce < 0) t("less bounce") else "", if (a.curve != null) t("own curve") else "").filter { it.isNotEmpty() }.joinToString(" · ")
}

private fun Move.at(t: Double): Double = if (off) 1.0 else if (t <= 0) 0.0 else curve?.let { if (t >= r * 1.15) 1.0 else Motion.bez(it, t / (r * 1.15)) } ?: Motion.step(t, r, z)
private fun Move.length() = if (off) 0.0 else if (curve != null) r * 1.15 else Motion.settle(r, z)

/** The movement as a line being drawn, and three icons that follow it. Tap to see it again. */
@Composable fun Stage(cat: String) {
    val c = CAT.getValue(cat); val m = mv(cat); val style = st(cat); val k = sz(cat); val len = remember(m.off, m.r, m.z, m.curve) { m.length() }; val gap = if (cat == "arrive") (Store.anim[cat]?.stagger ?: c.stagger) * .003 else .05
    var now by remember { mutableFloatStateOf(99f) }; var again by remember { mutableIntStateOf(0) }; val sample = remember(Apps.all) { listOf("messages", "camera", "music").mapNotNull { Apps.forUse(it)?.key }.distinct() }
    LaunchedEffect(m.off, m.r, m.z, m.delay, m.curve, style, k, again) {
        if (m.off) { now = 99f; return@LaunchedEffect }; now = 0f; delay(90); val start = withFrameNanos { it }; val end = if (c.loop) 9.0 else m.delay + len + gap * 2 + .05
        while (true) { val s = withFrameNanos { (it - start) / 1e9 }; now = s.toFloat(); if (s > end) break }; now = 99f
    }
    val acc = Pal.acc; val faint = Pal.ln; val line = remember(m.off, m.r, m.z, m.curve) { FloatArray(91) { m.at(it / 90.0 * max(.06, len)).toFloat() } }
    Column(Modifier.fillMaxWidth().clip(round((panel * .75f).roundToInt())).background(Pal.p).semantics(true) { contentDescription = t("Preview of %s", t(c.name)) }.tap(t("Play again"), fill = Color.Transparent) { again++ }.padding(16.dp, 14.dp, 16.dp, 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height((L.H * .1f).coerceIn(54f, 92f).dp).drawBehind {
            fun y(v: Float) = size.height * (.91f - v * .63f)
                drawLine(faint, Offset(0f, y(1f)), Offset(size.width, y(1f)), 1.dp.toPx()); val p = Path(); val upTo = if (now > 90 || c.loop) 90 else ((now - m.delay) / max(.06, len) * 90).toInt().coerceIn(0, 90)
            for (i in 0..upTo) { val x = size.width * i / 90; if (i == 0) p.moveTo(x, y(line[i])) else p.lineTo(x, y(line[i])) }; drawPath(p, acc, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        })
        Row(Modifier.padding(top = 10.dp).heightIn(min = 62.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            for ((i, a) in sample.withIndex()) Box(Modifier.graphicsLayer {
                if (m.off || now > 90) return@graphicsLayer
                if (c.loop) { val q = if (style == "Raise" || style == "Tilt back") min(1f, now * 2.5f) else (1 - cos((now / 1.08f * (.26f / m.r.toFloat()) + i * .15f) * PI.toFloat())) / 2
                    when (style) { "Breathe" -> { scaleX = 1 - .08f * k * q; scaleY = scaleX }; "Float" -> translationY = (4 - 8 * q) * k * density; "Glow" -> { scaleX = 1 + .05f * k * q; scaleY = scaleX }; "Raise" -> { translationY = -4 * k * q * density; scaleX = 1 + .07f * k * q; scaleY = scaleX }; "Tilt back" -> { cameraDistance = 420 * density / 72; rotationX = 20 * k * q } }
                } else { val q = 1 - m.at(now - m.delay - i * gap).toFloat(); translationX = -150 * max(.3f, k) * q * density; scaleX = max(0f, 1 - .4f * q); scaleY = scaleX }
            }) { AppIcon(a, 52f, plain = true) }
        }
        val sec = { v: Double -> String.format(Locale.getDefault(), "%.2f", v) }
        Tx(if (m.off) t("Off") else if (c.loop) t("%s s each way", sec(1.08 * m.r / .26)) else t("%s s to settle", sec(len)), 13.5f, Modifier.padding(top = 6.dp), c = Pal.t2)
    }
}

/** The part of the Animations page above its rows: a stage, whole sets of movements, and a random mix. */
@Composable fun Studio() {
    val cur = presetName(); val list = PRESETS.map { it.name }; val mix = t("Surprise me")
    Stage("folder"); Spacer(Modifier.height(12.dp))
    Chips(list + mix, cur, bg = Pal.p, name = { if (it == mix) it else t(it) }) { n -> val p = PRESETS.firstOrNull { it.name == n }
        if (p != null) usePreset(p) else { val r = kotlin.random.Random; Store.setAnims(CATS.associate { it.id to Anim(style = it.styles.random(r)) }); L.set("speed", 70 + r.nextInt(14) * 5); L.set("bounce", r.nextInt(50) - 15); L.toast(t("A new mix. Tap again for another.")) } }
}
fun usePreset(p: Preset) { Store.setAnims(p.anim); L.set("speed", p.speed); L.set("bounce", p.bounce); L.set("size", p.size) }

@Composable private fun Sl(label: String, v: Int, min: Int, max: Int, unit: String, help: String = "", step: Int = 1, set: (Int) -> Unit) = Column(Modifier.padding(16.dp, 11.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Column(Modifier.weight(1f)) { Tx(label, 16f); if (help.isNotEmpty()) Tx(help, 13.5f, c = Pal.t2) }; Tx("$v$unit", 16f, c = Pal.t2) }
    Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        IconBtn("minus", t("%s, less", label), Modifier.offset((-8).dp), Pal.acc, size = 40.dp, gl = 19.dp) { set((v - step).coerceAtLeast(min)) }; Slide(v, min, max, step, label, Modifier.weight(1f), set = set)
        IconBtn("plus", t("%s, more", label), Modifier.offset(8.dp), Pal.acc, size = 40.dp, gl = 19.dp) { set((v + step).coerceAtMost(max)) }
    }
}

@Composable fun AnimPage(c: Cat) {
    val a = Store.anim[c.id] ?: Anim(); fun put(f: (Anim) -> Anim) = Store.setAnim(c.id, f(Store.anim[c.id] ?: Anim()))
    Stage(c.id); Spacer(Modifier.height(12.dp)); Big(t("Try it on the home screen"), glyph = "play") { Demo.run(c.id) }; Spacer(Modifier.height(14.dp))
    Grp { ToggleRow(t(c.name), t(c.note), a.on) { on -> put { it.copy(on = on) } } }; if (!a.on) return
    Gh(t("Style")); Chips(c.styles, a.style ?: c.styles[0], bg = Pal.p) { s -> put { it.copy(style = s.takeIf { it != c.styles[0] }) } }
    Spacer(Modifier.height(14.dp)); Grp {
        Sl(t("Speed"), a.speed, 25, 300, "%", t("On top of the overall speed."), 5) { v -> put { it.copy(speed = v) } }
        if (!c.loop) { Line(); Sl(t("Bounce"), a.bounce, -100, 100, "") { v -> put { it.copy(bounce = v) } } }
        Line(); Sl(t("Size of movement"), a.size, 0, 200, "%", step = 5) { v -> put { it.copy(size = v) } }
        if (!c.loop) { Line(); Sl(t("Wait before it starts"), a.delay, 0, 500, " ms", step = 10) { v -> put { it.copy(delay = v) } } }
        if (c.stagger >= 0) { Line(); Sl(t("Gap between icons"), a.stagger ?: c.stagger, 0, 90, " ms") { v -> put { it.copy(stagger = v.takeIf { it != c.stagger }) } }; Line()
            NavRow(t("Order"), t(a.order ?: ORDERS[0]), end = "chevrons-up-down") { Chooser.now = Choices(t("Order"), ORDERS, a.order ?: ORDERS[0]) { v -> put { it.copy(order = v.toString().takeIf { it != ORDERS[0] }) } } } }
    }
    if (c.loop) return
    Spacer(Modifier.height(14.dp)); Grp {
        val spring = t("Spring"); val exact = t("Exact spring"); val curve = t("Curve")
        Column(Modifier.padding(16.dp, 12.dp)) {
            Tx(t("Feel"), 16f); Tx(t("A spring reacts to how hard you throw it. A curve always takes the same time."), 13.5f, c = Pal.t2); Spacer(Modifier.height(10.dp))
            Seg(listOf(spring, exact, curve), if (a.curve != null) curve else if (a.exact) exact else spring, name = { it }) { s -> put { it.copy(curve = if (s == curve) it.curve ?: CURVES.getValue("Smooth") else null, exact = s == exact) } }
            a.curve?.let { cv -> Chips(CURVES.keys.toList(), CURVES.entries.firstOrNull { it.value == cv }?.key, Modifier.padding(top = 12.dp)) { n -> put { it.copy(curve = CURVES.getValue(n)) } }; CurveEdit(cv) { v -> put { it.copy(curve = v) } } }
        }
        if (a.exact) { Line(); Sl(t("One swing takes"), a.ms ?: (c.r * 1000).roundToInt(), 80, 2000, " ms", step = 10) { v -> put { it.copy(ms = v) } }; Line(); Sl(t("Damping"), a.damp ?: (c.z * 100).roundToInt(), 15, 150, "%", t("Under 100 it overshoots, over 100 it eases in slowly.")) { v -> put { it.copy(damp = v) } } }
    }
}

/** A curve with two handles to drag. Its box is 120 by 140, with room above and below for overshoot. */
@Composable private fun ColumnScope.CurveEdit(v: List<Double>, set: (List<Double>) -> Unit) {
    val now by rememberUpdatedState(v); val put by rememberUpdatedState(set); val acc = Pal.acc; val grey = Pal.t2; val ln = Pal.ln; val knob = Pal.p; var on by remember { mutableIntStateOf(-1) }
    fun move(n: Int, x: Double, y: Double) { val o = now.toMutableList(); o[n * 2] = (x.coerceIn(0.0, 1.0) * 100).roundToInt() / 100.0; o[n * 2 + 1] = (y.coerceIn(-.5, 1.5) * 100).roundToInt() / 100.0; put(o) }
    Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp).widthIn(max = 260.dp).fillMaxWidth().aspectRatio(120f / 240f * 1.6f)
        .pointerInput(Unit) { awaitEachGesture {
            val d = awaitFirstDown(); fun px(n: Int) = Offset(size.width * (10 + now[n * 2].toFloat() * 100) / 120, size.height * (160 - now[n * 2 + 1].toFloat() * 100) / 220)
                val a = (d.position - px(0)).getDistance(); val b = (d.position - px(1)).getDistance(); if (min(a, b) > 44.dp.toPx()) return@awaitEachGesture
            val n = if (a <= b) 0 else 1; on = n; d.consume(); while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; c.consume(); move(n, (c.position.x / size.width * 120 - 10) / 100.0, (160 - c.position.y / size.height * 220) / 100.0) }; on = -1
        } }.drawBehind {
            fun p(x: Double, y: Double) = Offset(size.width * (10 + x.toFloat() * 100) / 120, size.height * (160 - y.toFloat() * 100) / 220)
                val o = p(0.0, 1.0); val e = p(1.0, 0.0); drawRect(ln, o, Size(e.x - o.x, e.y - o.y), style = Stroke(1.dp.toPx()))
            val s = p(0.0, 0.0); val t = p(1.0, 1.0); val a = p(v[0], v[1]); val b = p(v[2], v[3]); drawLine(grey, s, a, 1.5.dp.toPx()); drawLine(grey, t, b, 1.5.dp.toPx())
            drawPath(Path().apply { moveTo(s.x, s.y); cubicTo(a.x, a.y, b.x, b.y, t.x, t.y) }, acc, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
            for ((i, h) in listOf(a, b).withIndex()) { drawCircle(acc, (if (on == i) 13 else 10).dp.toPx(), h); drawCircle(knob, 5.dp.toPx(), h) }
        }) {
        // The handles again, for keyboards and screen readers.
        for (n in 0..1) Box(Modifier.align(if (n == 0) Alignment.BottomStart else Alignment.TopEnd).size(44.dp).semantics { contentDescription = if (n == 0) t("First handle") else t("Second handle"); stateDescription = "${v[n * 2]}, ${v[n * 2 + 1]}"
            customActions = listOf(CustomAccessibilityAction(t("Left")) { move(n, now[n * 2] - .05, now[n * 2 + 1]); true }, CustomAccessibilityAction(t("Right")) { move(n, now[n * 2] + .05, now[n * 2 + 1]); true }, CustomAccessibilityAction(t("Up")) { move(n, now[n * 2], now[n * 2 + 1] + .05); true }, CustomAccessibilityAction(t("Down")) { move(n, now[n * 2], now[n * 2 + 1] - .05); true }) }
            .onKeyEvent { e -> val s = when (e.key) { Key.DirectionLeft -> -.02 to .0; Key.DirectionRight -> .02 to .0; Key.DirectionUp -> .0 to .02; Key.DirectionDown -> .0 to -.02; else -> null }; if (s == null) false else { if (e.type == KeyEventType.KeyDown) { on = n; move(n, now[n * 2] + s.first, now[n * 2 + 1] + s.second) }; true } }.focusable())
    }
    Tx(v.joinToString(", "), 13.5f, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), c = Pal.t2)
}

/** Shows one movement on the real home screen. */
object Demo {
    private var run = 0
    fun run(cat: String) {
        val id = ++run; fun at(ms: Int, f: () -> Unit) { L.main.postDelayed({ if (id == run && L.front) f() }, (ms * slow).toLong()) }
        if (cat == "nav") { L.go("home"); return at(1100) { L.backInSettings() } }
        L.closeAll(); fun first(f: (Item) -> Boolean) = (L.pages[L.page()].cells.map { it.item } + L.dock).firstOrNull(f)
            fun node(i: Item?) = i?.let { L.nodes[it.id] }
        at(420) { when (cat) {
            "open", "close" -> { L.openSettings("anim:$cat"); at(1300) { L.topWin?.close() } }
            "page", "dots" -> { val a = L.near(); L.goPage(if (a < L.hi) a + 1 else a - 1); at(1000) { L.goPage(a) } }
            "folder" -> { val f = first { it.isFolder }; if (f == null) L.toast(t("Drop one app on another to make a folder first")) else { L.openFolder(f); at(1300) { L.closeFolder() } } }
            "search" -> { L.openSearch(); at(1400) { L.closeSearch() } }; "library" -> { L.openDrawer(); at(1500) { L.closeDrawer() } }
            "menu" -> first { it.isApp }?.let { i -> L.rectOf(i.id)?.let { r -> L.openMenu(i, r); at(1300) { L.closeMenu() } } }
            "press" -> for ((i, x) in L.dock.withIndex()) { at(260 * i) { node(x)?.press?.go(1f, "press") }; at(260 * i + 300) { node(x)?.press?.go(0f, "press") } }
            "editfx" -> { L.editMode(true); at(3200) { L.editMode(false) } }
            "reorder", "drag" -> { val i = first { it.isApp }; val r = i?.let { L.rectOf(it.id) }; if (i != null && r != null) { L.startDrag(i, r.cx, r.cy); at(500) { L.D?.let { d -> d.x += 26; d.y -= 30; d.tilt = 12f * sz("drag") } }; at(1100) { L.D?.let { d -> d.x -= 26; d.y += 30; d.tilt = 0f }; L.endDrag() }; at(1900) { L.editMode(false) } } }
            "arrive" -> L.arrive(); "badge" -> L.testBadge(); "wall" -> { L.openSearch(); at(1100) { L.closeSearch() }; at(1700) { L.goPage(L.near() + 1) }; at(2600) { L.goPage(0) } }
            "applock" -> { val w = Win(SELF, null, null); L.nav.clear(); L.wins += w; w.stage = "settings"; w.open(); w.pad = PadReq(t("Launcher settings"), t("Only a preview"), cancel = { w.close() }) { _, _ -> }; at(1100) { w.unlock() }; at(2300) { w.close() } }
            "widget" -> { val w = first { it.isWidget && it.w.size > 1 }; if (w == null) L.toast(t("Drop one widget on another to make a stack first")) else { L.turn(w, 1); at(1000) { L.turn(w, -1) } } }
            "dock" -> { if (st("dock") == "Magnify") { val b = L.geo.dockBox; for (i in 0..40) at(i * 34) { Touch.preview(if (i == 40) null else if (L.geo.side) b.y + b.h * i / 40 else b.x + b.w * i / 40) } } else for ((i, x) in L.dock.withIndex()) at(260 * i) { node(x)?.let { k -> if (st("dock") == "Hop on open") { k.kind = "Dock"; k.hop.set(0f); k.hop.go(1f, "dock") } else { k.press.go(1f, "press"); at(240) { k.press.go(0f, "press") } } } } }
            "remove" -> for ((i, x) in L.dock.withIndex()) at(180 * i) { node(x)?.pop?.let { it.set(0f); it.go(1f, "remove") } }
            "sheet" -> { L.openSheet("quick"); at(1400) { L.closeSheet() } }
        } }
    }
}
