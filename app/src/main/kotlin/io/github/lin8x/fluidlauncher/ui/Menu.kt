package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One line of a menu. Without a name it is a gap. */
private class Entry(val name: String, val icon: String = "", val red: Boolean = false, val f: () -> Unit = {})

private fun entries(m: MenuAt): List<Entry> {
    val L = Launcher; val it = m.item; val side = L.home.side?.contains(it) == true; val a = ArrayList<Entry>(); val app = Apps.by[it.app]; val k = it.app; val name = if (it.isApp) L.nameOf(k) else ""
    if (it.isApp && app != null) {
        val open = Entry(t("Open"), "external-link") { L.openApp(k, m.at, it.id.takeIf { !m.list }) }; val s = if (Locks.needs(k) || Locks.decoy || app.away) emptyList() else Apps.shortcuts(app)
        if (L.isSelf(k)) a += Entry(t("Animations"), "sparkles") { L.openSettings("animations") } else if (s.isEmpty()) a += open else for (x in s) a += Entry((x.shortLabel ?: x.longLabel ?: "").toString(), "zap") { if (!Apps.open(x, null, null)) L.toast(t("%s couldn't be opened", name)) }
        a += Entry(t("App info"), "info") { Apps.info(app) }
    }
    if (it.isFolder) { a += Entry(t("Customize folder"), "palette") { L.closeFolder(); L.openSettings("fold:" + it.id) }; a += Entry(t("Rename"), "pencil") { L.openFolder(it); L.main.postDelayed({ L.nameFolder = true }, (420 * slow).toLong()) }; a += Entry(if (it.big) t("Normal size") else t("Large folder"), "layout-grid") { L.snap(); it.big = !it.big; if (it.big && Store.on("free")) L.fit(it); Store.changed() } }
    if (it.isWidget) {
        val w = it.now; if (Widgets.waiting(w)) a += Entry(t("Turn on"), "plug") { Touch.wake(it) } else if (Widgets.canChange(w)) a += Entry(t("Widget settings"), "settings") { L.act?.let { x -> Widgets.change(x, w) } }
        if (w == "photos") a += Entry(t("Choose a photo"), "image") { L.act?.pickPhoto { f -> Store.remember(Widgets.mk("photo"), f) } }; if (w == "weather") a += Entry(t("Change the place"), "map-pin") { L.openSheet("city") }; if (w == "glance") a += Entry(t("Change what it shows"), "type") { L.openSettings("widgets", "glance") }
        if (it.w.size > 1) { a += Entry(t("Next in stack"), "layers") { L.turn(it, 1) }; a += Entry(t("Take this one out"), "circle-x") { L.snap(); it.w.remove(w); it.at = it.at.coerceAtMost(it.w.size - 1); Store.changed(); Widgets.dropLater(w); L.toastUndo(t("%s removed", Widgets.name(w))) } }
        if (w != "glance") a += Entry(t("Add to stack"), "plus") { L.openSheet("gallery", it) }
    }
    a += Entry(""); if (!m.list && !L.edit) a += Entry(if (side) t("Edit widgets") else t("Edit home screen"), if (side) "pencil" else "smartphone") { L.editMode(true) }
    if (it.isApp && app != null) {
        a += Entry(t("Customize app"), "palette") { L.openSettings("app:$k") }; if (m.list) a += Entry(t("Add to home screen"), "plus") { L.add(k) }
        if (!L.isSelf(k) && app.shortcut == null) {
            val on = Locks.hasPin && Locks.isLocked(k)
            a += Entry(if (on) t("Remove lock") else t("Lock app"), if (on) "lock-open" else "lock") { if (!Locks.hasPin) Pins2.choose(false) { Locks.toggle(k); L.toast(t("%s is locked", name)) } else if (on) Pins2.confirm(t("Remove the lock?")) { Locks.toggle(k); L.toast(t("%s opens without a PIN", name)) } else { Locks.toggle(k); L.toast(t("%s is locked", name)) } }
            a += Entry(t("Hide app"), "eye-off") { L.hide(k) }
        }
        if (m.list && !app.system && app.shortcut == null && !L.isSelf(k)) a += Entry(t("Uninstall app"), "trash-2", true) { Apps.uninstall(app) }
    }
    if (!m.list) a += Entry(if (it.isWidget) t("Remove widget") else if (it.isFolder) t("Remove folder") else t("Remove app"), "trash-2", true) { L.remove(it) }
    return a
}

@Composable fun MenuView() {
    val L = Launcher; val m = L.menu ?: return; val g = L.geo; val it = m.item; val r = m.at; val list = remember(m) { entries(m) }; val style = st("menu"); val shape = round((panel * .88f).roundToInt()); val glass = android.os.Build.VERSION.SDK_INT >= 31 && !Theme.solid
    var below by remember(m) { mutableStateOf(true) }; var org by remember(m) { mutableStateOf(TransformOrigin.Center) }; val shade = if (glass) .14f else .6f
    Box(Modifier.fillMaxSize().then(if (L.menuOut) Modifier else Modifier.pointerInput(m) { detectTapGestures(onPress = { L.closeMenu() }) }.semantics { onClick(t("Close")) { L.closeMenu(); true } }).drawBehind { drawRect(Color.Black, alpha = shade * L.mP.x.coerceIn(0f, 1f)) }) {
        Box(Modifier.offset(r.x.dp, r.y.dp).graphicsLayer { val s = 1 + (if (it.isWidget || it.big) .02f else .12f) * L.mP.x; scaleX = s; scaleY = s }) { ItemFace(it, r.w, r.h, live = false) }
        Layout({
            Column(Modifier.graphicsLayer {
                val p = L.mP.x; val q = 1 - p; val k = sz("menu"); val d = density; transformOrigin = org
                when (style) { "Grow from icon" -> { scaleX = max(0f, .2f + .8f * p); scaleY = scaleX; alpha = (p * 1.3f).coerceIn(0f, 1f) }; "Drop down" -> { translationY = (if (below) -30 else 30) * k * q * d; scaleY = .6f + .4f * p; alpha = p.coerceIn(0f, 1f) }; "Swing" -> { cameraDistance = 600 * d / 72; rotationX = (if (below) -80 else 80) * q; alpha = p.coerceIn(0f, 1f) }; "Slide" -> { translationX = (if (r.x > L.W / 2) 80 else -80) * q * d; alpha = p.coerceIn(0f, 1f) }; else -> alpha = p.coerceIn(0f, 1f) }
            }.halo(if (Theme.plain) 0f else .3f, panel * .88f, 40f, 12f).frost(shape).block().verticalScroll(rememberScrollState()).padding(7.dp)) {
                if (it.isWidget && (!Widgets.isSys(it.now) || L.home.side?.contains(it) == true) && Widgets.BY[it.now]?.only == null) Row(Modifier.fillMaxWidth().padding(6.dp), Arrangement.spacedBy(8.dp)) { for ((s, n) in listOf("S" to t("Small"), "M" to t("Medium"), "L" to t("Large"))) { val on = it.size == s && it.wh == null; val c = if (on) Pal.onAcc else Pal.t
                    Box(Modifier.weight(1f).height(52.dp).clip(round(16)).background(if (on) Pal.acc else Pal.fill).semantics { contentDescription = n; selected = on }.tap { L.closeMenu(); L.snap(); it.size = s; it.wh = null; if (Store.on("free")) L.fit(it); Store.changed() }, Alignment.Center) { Box(Modifier.size(if (s == "S") 18.dp else 34.dp, if (s == "L") 34.dp else 18.dp).border(2.dp, c, round(5))) } } }
                val ln = Pal.ln; val body = list.dropWhile { e -> e.name.isEmpty() }
                for (e in body) if (e.name.isEmpty()) Box(Modifier.fillMaxWidth().padding(14.dp, 5.dp).height(1.dp).background(ln)) else Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(round(20)).tap { L.closeMenu(); e.f() }.padding(14.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { val c = if (e.red) Pal.red else Pal.t; Tx(e.name, 16f, Modifier.weight(1f), c = c, lines = 2); Gl(e.icon, 20.dp, c) }
            }
        }, Modifier.fillMaxSize()) { ms, cs ->
            val d = density; val w = min(260f * Ts.all.coerceIn(1f, 1.3f), g.W * .72f); val p = ms[0].measure(Constraints((w * d).toInt(), (w * d).toInt(), 0, ((g.H - 28) * d).toInt())); val mw = p.width / d; val mh = p.height / d; val top = max(14f, L.inT); val end = g.H - 14 - L.inB
            var x = (if (r.cx > g.W / 2) r.right - mw else r.x).coerceIn(12f, max(12f, g.W - mw - 12)); val b = r.bottom + 12 + mh < end; var y = if (b) r.bottom + 12 else r.y - mh - 12
            if (y < top) { y = r.y.coerceIn(14f, max(14f, end - mh)); x = if (r.x > g.W / 2) max(8f, r.x - mw - 12) else min(g.W - mw - 8, r.right + 12) }
            below = b; org = TransformOrigin(((r.cx - x) / mw).coerceIn(0f, 1f), if (b) 0f else 1f); layout(cs.maxWidth, cs.maxHeight) { p.place(IntOffset((x * d).roundToInt(), (y * d).roundToInt())) }
        }
    }
}

/** A question in the middle of the screen. */
@Composable fun AskView() {
    val L = Launcher; val a = L.ask ?: return; val p = remember(a) { UiSpring(0f) }; LaunchedEffect(a) { p.go(1f, "sheet") }; LocalContext.current
    Box(Modifier.fillMaxSize().block().drawBehind { drawRect(Color.Black, alpha = .34f * p.x.coerceIn(0f, 1f)) }.padding(12.dp), Alignment.Center) {
        Column(Modifier.graphicsLayer { scaleX = 1.16f - .16f * p.x; scaleY = scaleX; alpha = p.x.coerceIn(0f, 1f) }.width(min(290f * Ts.all.coerceIn(1f, 1.3f), L.W * .86f).dp).halo(if (Theme.plain) 0f else .3f, 32f, 40f, 12f).frost(round(32)).verticalScroll(rememberScrollState()).padding(16.dp, 20.dp, 16.dp, 14.dp).semantics { paneTitle = a.title }) {
            Tx(a.title, 18f, Modifier.padding(horizontal = 6.dp).semantics { heading() }, 700); if (a.text.isNotEmpty()) Tx(a.text, 15f, Modifier.padding(6.dp, 5.dp, 6.dp, 0.dp), c = Pal.t2); Spacer(Modifier.height(8.dp))
            for (b in a.buttons) Soft(b.label, Modifier.fillMaxWidth().padding(top = 7.dp), if (b.red) Pal.red else Pal.t) { L.ask = null; b.f() }
        }
    }
}

/** A PIN pad in front of everything. */
@Composable fun PadPage(q: PadReq) {
    val p = rememberIn("sheet"); val soft = Walls.soft; val none = Walls.pic == null
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (q.cancel == null) 1f else p.x.coerceIn(0f, 1f) }.block().drawBehind { if (soft != null) drawImage(soft, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt())) else drawRect(Color(0xff23262e)); drawRect(Color.Black, alpha = if (none) .3f else .42f) }) { Pad(q, true) }
}
