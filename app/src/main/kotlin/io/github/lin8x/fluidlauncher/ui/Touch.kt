package io.github.lin8x.fluidlauncher.ui

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Every gesture on the home screen. It sees fingers before anything else does, and only takes over once it is clear what a finger wants,
 * so lists, buttons and widgets of other apps keep working.
 */
object Touch {
    private val L = Launcher
    private class Finger(val id: Long, var kind: String, val x0: Float, val y0: Float, val t0: Long) {
        var x = x0; var y = y0; var t = t0; var vx = 0f; var vy = 0f; var it: Item? = null; var node: Node? = null; var side = false; var dock = false; var start = 0f; var sx = 0f; var sy = 0f; var sgn = 1f; var g = "Nothing"
        var hold: Runnable? = null; var w0 = 1 to 1; var top = false; var app: Item? = null; var rect: Box4? = null; var full = false; var mouse = false; var mine = false; var spot = ""
        var a0 = 0f; var d0 = 1f; var mid = 0f
    }
    private val at = LinkedHashMap<Long, FloatArray>(); private var T: Finger? = null; private var lastTap = 0L; private var wheel = 0L
    val down get() = at.isNotEmpty()
    /** Parts of the screen that handle touches themselves. */
    val skip = HashMap<String, Box4>()
    /** Where a finger or pointer is along the dock. */
    var dockAt by mutableStateOf<Float?>(null); private set

    fun preview(at: Float?) { dockAt = at }

    /** A swipe up or down counts from here. The same everywhere, so no part of the screen feels harder than another. */
    private const val FAR = 50

    val root: Modifier = Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) event(awaitPointerEvent(PointerEventPass.Initial), density) } }

    // A tap on a button inside a widget must not count as a tap on the widget.
    private var eaten = 0L
    fun eat() { eaten = SystemClock.uptimeMillis() }
    fun free(f: () -> Unit) { L.main.post { if (SystemClock.uptimeMillis() - eaten > 60) f() } }

    /** Hands over a finger that something else was following: a widget held in the picker, an app held in All apps. */
    fun adopt(kind: String, id: Long, x: Float, y: Float, item: Item? = null, rect: Box4? = null) { drop(); T = Finger(id, kind, x, y, SystemClock.uptimeMillis()).also { it.app = item; it.rect = rect; it.mine = true }; at[id] = floatArrayOf(x, y, x, y) }

    private fun event(e: PointerEvent, den: Float) {
        if (TryOut.open) { at.clear(); return drop() }
        if (e.type == PointerEventType.Scroll) return scroll(e)
        if (e.type == PointerEventType.Move && T == null && e.changes.size == 1 && e.changes[0].type == PointerType.Mouse) hover(e.changes[0].position.x / den, e.changes[0].position.y / den)
        if (e.type == PointerEventType.Exit) dockAt = null
        for (c in e.changes) {
            val x = c.position.x / den; val y = c.position.y / den
            when { c.changedToDownIgnoreConsumed() -> down(c, x, y, e.buttons.isSecondaryPressed && c.type == PointerType.Mouse); c.pressed -> move(c, x, y); c.previousPressed -> {
                // On a slow frame a quick swipe can end before its last steps were seen. Where the finger lifts still counts.
                val gone = c.isConsumed; T?.let { t -> if (!gone && t.id == c.id.value && hypot(x - t.x, y - t.y) > 1) move(c, x, y) }; up(c, x, y, gone) } }
        }
    }
    private fun hover(x: Float, y: Float) { val b = L.geo.dockBox; dockAt = if (L.geo.hasDock && plain() && b.has(x, y)) (if (L.geo.side) y else x) else null }
    private fun plain() = L.ask == null && L.pad == null && L.setup == null && L.sheet == null && L.menu == null && L.topWin == null && !L.search && !L.drawer && L.folder == null
    private fun scroll(e: PointerEvent) {
        if (!plain() || L.sideOff() > .5f && e.changes[0].scrollDelta.let { abs(it.x) < abs(it.y) }) return; val s = e.changes[0].scrollDelta; val d = if (abs(s.x) > abs(s.y)) s.x else s.y; val now = SystemClock.uptimeMillis()
        if (abs(d) < .1f || now - wheel < 420) return; wheel = now; L.goPage(L.near() + sign(d).toInt()); e.changes.forEach { it.consume() }
    }

    // ---------- what is under a finger ----------
    fun hit(x: Float, y: Float): Pair<Item, Boolean>? {
        val g = L.geo; val k = g.dockBox
        if (g.hasDock && L.sideOff() < .5f && k.has(x, y, 6f)) { L.dock.forEachIndexed { i, it -> val r = g.dockAt(i).move(k.x, k.y); val p = max(0f, (g.step - g.dockIcon) / 2); if (if (g.side) y in r.y - p..r.bottom + p && x in r.x - 30..r.right + 30 else x in r.x - p..r.right + p && y in r.y - 14..r.y + g.dCell + 14) return it to true }; return null }
        val n = L.near(); if (n !in 0 until L.n || abs(L.dist(n)) > .5f) return null; val gx = (x - g.mx) / g.cw; val gy = (y - g.top) / g.ch
        return L.pages[n].cells.firstOrNull { gx >= it.c && gx < it.c + it.w && gy >= it.r && gy < it.r + it.h }?.let { it.item to false }
    }
    private fun foldHit(x: Float, y: Float) = L.folder?.items?.firstOrNull { L.folderRects[it.id]?.has(x, y, 10f) == true }

    private fun press(t: Finger, on: Boolean) { t.node?.press?.let { if (it.to != (if (on) 1f else 0f)) it.go(if (on) 1f else 0f, "press") } }
    private fun drop() { val t = T ?: return; t.hold?.let { L.main.removeCallbacks(it) }; press(t, false); dockAt = null; T = null }
    private fun later(t: Finger, ms: Int, f: () -> Unit) { val r = Runnable { if (T === t) f() }; t.hold = r; L.main.postDelayed(r, ms.toLong()) }

    private fun down(c: PointerInputChange, x: Float, y: Float, right: Boolean) {
        at[c.id.value] = floatArrayOf(x, y, x, y); val now = T
        if (at.size == 2 && now != null && !now.mine && now.kind == "home" && !now.side) { drop(); val (a, b) = at.values.toList(); T = Finger(-1, "two", x, y, c.uptimeMillis).also { it.a0 = atan2(b[1] - a[1], b[0] - a[0]); it.d0 = max(1f, hypot(a[0] - b[0], a[1] - b[1])); it.mid = (a[1] + b[1]) / 2 }; c.consume(); return }
        if (now != null || at.size > 1) return
        if (L.ask != null || L.pad != null || L.setup != null || L.sheet != null || L.menu != null && !L.menuOut || L.topWin != null || L.search && L.sP.to > 0) return
        if (skip.values.any { it.has(x, y) }) return
        val t = Finger(c.id.value, "home", x, y, c.uptimeMillis); t.mouse = c.type == PointerType.Mouse; val g = L.geo
        if (L.drawer) { if (L.cat == null) { t.kind = "drawer"; t.top = L.drawerTop; T = t }; return }
        if (L.folder != null && !L.folderOut) {
            t.kind = "folder"; T = t; val it = foldHit(x, y) ?: return; t.it = it; t.node = L.nodes[it.id]
            if (L.edit && Store.on("removeX")) L.folderRects[it.id]?.let { r -> if (crossBox(it, r, r.w).has(x, y, 8f)) { t.kind = "cross"; c.consume(); return } }
            press(t, true); if (right) return menuNow(t); if (L.edit) c.consume()
            later(t, if (L.edit) (if (t.mouse) 90 else 160) else Store.int("hold")) { press(t, false); t.mine = true; if (L.edit) { t.kind = "drag"; L.startDrag(it, t.x, t.y) } else { t.kind = "menu"; L.folderRects[it.id]?.let { r -> L.openMenu(it, r) } } }
            return
        }
        t.start = L.pos.x; T = t; t.side = L.sideOff() > .5f; if (t.side) return if (L.onSide) downSide(t, c, x, y, right) else Unit
        if (g.hasDock && g.dockBox.has(x, y)) { t.dock = true; dockAt = if (g.side) y else x }
        val h = hit(x, y); val it = h?.first
        if (it == null) {
            if (L.pos.busy && abs(L.pos.x - L.pos.to) > .02f) { L.pos.hold(L.pos.x) }
            if (g.hasDock && g.search != "Off" && g.searchAt().move(g.dockBox.x, g.dockBox.y).has(x, y, 6f)) { t.spot = "search"; return }
            if (Store.str("pageMark") != "Nothing" && abs(x - g.W / 2) < 60 && y > g.dotsY - 4 && y < g.dotsY + 34) { t.spot = "dots"; return }
            if (right) { T = null; return L.act(Store.str("gHold")) }
            later(t, Store.int("hold") + 60) { if (!L.edit) { t.kind = "done"; t.mine = true; L.act(Store.str("gHold")) } }; return
        }
        t.it = it; val k = L.nodes[it.id]; t.node = k
        if (L.edit && k != null) {
            c.consume(); val f = L.rectOf(it.id); if (f != null) {
                if (Store.on("removeX") && crossBox(it, f, if (h.second) g.dockIcon else g.icon).has(x, y, 8f)) { t.kind = "cross"; return }
                if (it.isWidget && Box4(f.right - 21, f.bottom - 21, 34f, 34f).has(x, y)) { L.snap(); t.kind = "resize"; t.w0 = g.grid.span(it); t.mine = true; return }
            }
        }
        press(t, true); if (right) return menuNow(t)
        later(t, if (L.edit) (if (t.mouse) 90 else 160) else Store.int("hold")) {
            press(t, false); t.mine = true
            if (L.edit) { t.kind = "drag"; L.startDrag(it, t.x, t.y) } else { t.kind = "menu"; L.rectOf(it.id)?.let { r -> L.openMenu(it, r) } }
        }
    }
    /** The widgets page: the same presses as on the other pages, in a list that scrolls. */
    private fun downSide(t: Finger, c: PointerInputChange, x: Float, y: Float, right: Boolean) {
        val it = L.sideHit(x, y); if (it == null) { if (right) { T = null; return L.editMode(true) }; later(t, Store.int("hold") + 60) { if (!L.edit) { t.kind = "done"; t.mine = true; L.editMode(true) } }; return }
        t.it = it; if (L.edit) { c.consume(); val r = L.rectOf(it.id); if (r != null && Store.on("removeX") && crossBox(it, r, L.geo.icon).has(x, y, 8f)) { t.kind = "cross"; return } }
        if (right) return menuNow(t)
        later(t, if (L.edit) (if (t.mouse) 90 else 160) else Store.int("hold")) { t.mine = true; if (L.edit) { t.kind = "sdrag"; L.startDrag(it, t.x, t.y) } else { t.kind = "menu"; L.rectOf(it.id)?.let { r -> L.openMenu(it, r) } } }
    }
    private fun menuNow(t: Finger) { val it = t.it ?: return; drop(); (L.folderRects[it.id]?.takeIf { L.folder != null } ?: L.rectOf(it.id))?.let { r -> L.openMenu(it, r) } }

    private fun upOf(it: Item) = (if (it.isApp) L.custom(it.app)["up"] as? String else null) ?: Store.str("iconSwipe")

    private fun move(c: PointerInputChange, x: Float, y: Float) {
        val q = at[c.id.value] ?: return; q[0] = x; q[1] = y; val t = T ?: return; if (t.kind == "two") { c.consume(); return }; if (c.id.value != t.id) return
        val dt = max(1L, c.uptimeMillis - t.t).toFloat(); val a = min(1f, dt / 40); t.vx = lerp(t.vx, (x - t.x) / dt * 1000, a); t.vy = lerp(t.vy, (y - t.y) / dt * 1000, a); t.x = x; t.y = y; t.t = c.uptimeMillis
        val dx = x - t.x0; val dy = y - t.y0; val far = hypot(dx, dy); val g = L.geo; val H = g.H; val W = g.W
        if (dockAt != null) dockAt = if (g.side) y else x
        when (t.kind) {
            "menu" -> if (far > 14) { val it = t.it!!; L.closeMenu(true); if (Store.on("lockLayout")) t.kind = "done" else if (t.side) { t.kind = "sdrag"; L.startDrag(it, t.x0, t.y0); L.moveSide(x, y) } else { t.kind = "drag"; L.startDrag(it, t.x0, t.y0); L.moveDrag(x, y, t.vx) } }
            "libhold" -> if (far > 14) { L.closeMenu(true); val it = Item.app(t.app!!.app); t.kind = if (L.bring(it, t.rect!!, t.x0, t.y0)) "drag" else "done"; if (t.kind == "drag") L.moveDrag(x, y, t.vx) }
            "resize" -> resize(t, dx, dy)
            "drag" -> L.moveDrag(x, y, t.vx)
            "sdrag" -> L.moveSide(x, y)
            "folder" -> if (far > 9) { t.hold?.let { L.main.removeCallbacks(it) }; press(t, false); if (t.it != null && L.edit && t.mouse) { t.kind = "drag"; t.mine = true; L.startDrag(t.it!!, t.x0, t.y0); L.moveDrag(x, y, t.vx) } else t.kind = "fold2" }
            "home" -> if (far > 9) turnInto(t, dx, dy)
            "page" -> { var p = t.start - (x - t.sx) / W; val lo = L.lo.toFloat(); val hi = L.hi.toFloat(); if (!Store.on("loop")) { if (p < lo) p = lo + Motion.rubber(p - lo, 1f, .5f); if (p > hi) p = hi + Motion.rubber(p - hi, 1f, .5f) }; L.pos.hold(p) }
            // The phone's own panel opens on the way, without waiting for the finger to lift.
            "vert" -> if (abs(y - t.y0) > FAR && (t.g == "Notifications" || t.g == "Phone's quick settings")) { t.kind = "done"; L.act(t.g) }
            "pull" -> { val p = max(0f, t.sgn * (y - t.sy)) / (H * .3f); L.sP.hold(if (p > 1) 1 + Motion.rubber(p - 1, 1f, .3f) else p) }
            "lift" -> L.dP.hold((t.sgn * (y - t.sy) / (H * .75f)).coerceIn(0f, 1f))
            "drawer" -> if (far > 7) { if (t.top && dy > 6 && dy > abs(dx)) { t.kind = "drop"; t.mine = true; t.sy = y } else t.kind = "done" }
            "drop" -> L.dP.hold((1 - (y - t.sy) / (H * .8f)).coerceIn(0f, 1f))
        }
        if (T === t && t.mine) c.consume()
    }

    /** The finger moved far enough to tell what it is doing. */
    private fun turnInto(t: Finger, dx: Float, dy: Float) {
        t.hold?.let { L.main.removeCallbacks(it) }; press(t, false); val it = t.it; t.mine = true
        if (it != null && L.edit && t.mouse && t.side) { t.kind = "sdrag"; L.startDrag(it, t.x0, t.y0); L.moveSide(t.x, t.y); return }
        if (it != null && L.edit && t.mouse) { t.kind = "drag"; L.startDrag(it, t.x0, t.y0); L.moveDrag(t.x, t.y, t.vx); return }
        t.sx = t.x; t.sy = t.y; val sys = it != null && it.isWidget && Widgets.isSys(it.now) && !L.edit && Widgets.scrolls(it.now)
        if (abs(dx) > abs(dy)) { t.kind = "page"; t.start = L.pos.x; if (abs(dx) > 20) t.sx = t.x0 + sign(dx) * 9; L.showDots() } else if (t.side || sys) { t.kind = "done"; t.mine = false }
        else if (it != null && it.isWidget && it.w.size > 1) t.kind = "stack" else if (it != null && dy < 0 && (upOf(it) != "Nothing" || it.isFolder && Store.str("folderTap") == "Open first app")) t.kind = "iconup"
        else {
            val g = if (dy > 0) L.downAt(t.x0) else Store.str("gUp"); t.g = g; t.sgn = sign(dy); t.kind = if (L.edit) "done" else if (g == "Search") "pull" else if (g == "All apps" && (Store.str("library") != "Last page" || Store.on("loop"))) "lift" else "vert"
            if (t.kind == "pull") L.readySearch(); if (t.kind == "lift") L.readyDrawer()
        }
    }

    private fun resize(t: Finger, dx: Float, dy: Float) {
        val it = t.it ?: return; val g = L.geo; val (mw, mh) = Widgets.least(it.now, g.cw, g.ch); val w = (t.w0.first + dx / g.cw).roundToInt().coerceIn(min(mw, g.cols), g.cols); val h = (t.w0.second + dy / g.ch).roundToInt().coerceIn(min(mh, g.rows), g.rows); if (g.grid.span(it) == w to h) return
        val was = it.wh; val size = it.size; it.wh = w to h; if (it.size != "W") it.size = if (w > 2 && h > 2) "L" else if (w > 2) "M" else "S"
        val c = it.cell; if (Store.on("free") && c != null) { val l = L.home.where(it.id)?.list; if (l != null && (c % 100 + w > g.cols || c / 100 + h > g.rows || !g.grid.putFree(l, it, c % 100, c / 100))) { it.wh = was; it.size = size; if (!t.full) L.toast(t("No room on this page for a bigger one")); t.full = true; return } }
        Buzz.tick(4); Store.changed()
    }

    private fun up(c: PointerInputChange, x: Float, y: Float, cancel: Boolean) {
        val had = at.containsKey(c.id.value); val t = T
        if (t != null && t.kind == "two") { if (at.size == 2 && !cancel) two(t); at.clear(); T = null; c.consume(); return }
        at.remove(c.id.value); if (!had || t == null || c.id.value != t.id) return
        T = null; dockAt = null; t.hold?.let { L.main.removeCallbacks(it) }; press(t, false); if (c.uptimeMillis - t.t > 90) { t.vx = 0f; t.vy = 0f }
        val dx = t.x - t.x0; val dy = t.y - t.y0; val tap = !cancel && hypot(dx, dy) < 10; val H = L.geo.H; if (t.mine) c.consume()
        when (t.kind) {
            "page" -> { val s = Store.int("swipe") / 100f; val v = -t.vx / L.geo.W; if (cancel) L.goPage(L.pos.to.roundToInt()) /* Android took the finger for its own gesture. */ else L.goPage(Motion.turn(L.pos.to.roundToInt(), t.start, L.pos.x, v, s), v) }
            // The whole way counts, from where the finger went down: on a slow frame a quick swipe is only noticed near its end.
            "pull" -> if (!cancel && (L.sP.x > .45f || t.sgn * dy > FAR && t.sgn * t.vy > -200 || t.sgn * t.vy > 500)) { Buzz.tick(6); L.openSearch((t.sgn * t.vy / (H * .3f)).coerceIn(-4f, 8f)) } else L.closeSearch()
            "lift" -> if (!cancel && (L.dP.x > .3f || t.sgn * dy > H * .25f || t.sgn * t.vy > 450)) L.openDrawer((t.sgn * t.vy / H).coerceIn(0f, 5f)) else L.closeDrawer()
            "drop" -> if (L.dP.x < .75f || t.vy > 450) L.closeDrawer() else L.dP.go(1f, "library")
            "vert" -> if (abs(dy) > FAR && !cancel) L.act(t.g)
            "stack" -> if (abs(dy) > 24) L.turn(t.it!!, if (dy < 0) 1 else -1)
            "iconup" -> if (-dy > 30) iconUp(t.it!!)
            "resize" -> L.rectOf(t.it!!.id)
            "drag" -> L.endDrag()
            "sdrag" -> L.endSide()
            "cross" -> if (tap) L.remove(t.it!!)
            "folder" -> if (tap) { val it = t.it; if (it != null) { c.consume(); tap(it, true) } else if (!L.folderBox.has(x, y)) L.closeFolder() }
            "home" -> if (tap) {
                val it = t.it; val b = L.geo.dockBox
                if (L.place != null && !(L.geo.hasDock && b.has(x, y))) L.placeHere(x, y) else if (it != null) free { tap(it) } else if (t.spot == "search") { if (!L.edit) L.openSearch() } else if (t.spot == "dots") { if (!L.edit) L.act(Store.str("gDots")) }
                else if (!t.side) { if (L.edit) L.editMode(false) else if (L.bare) L.bare = false else { val now = c.uptimeMillis; if (now - lastTap < 330) { lastTap = 0; L.act(Store.str("gDouble")) } else lastTap = now } }
            }
        }
    }
    private fun two(t: Finger) {
        val (a, b) = at.values.toList(); val d = hypot(a[0] - b[0], a[1] - b[1]); val y = (a[1] + b[1]) / 2; if (L.folder != null || L.topWin != null) return
        val tw = (Math.toDegrees((atan2(b[1] - a[1], b[0] - a[0]) - t.a0).toDouble()) + 540) % 360 - 180
        val g = if (abs(tw) > 30) (if (tw > 0) "gTwistR" else "gTwistL") else if (d < t.d0 * .72f) "gPinch" else if (d > t.d0 * 1.4f) "gSpread" else if (abs(y - t.mid) > 60) (if (y > t.mid) "gTwoDown" else "gTwoUp") else return
        L.act(Store.str(g))
    }

    // ---------- what a tap does ----------
    fun tap(it: Item, inFolder: Boolean = false) {
        val r = (if (inFolder) L.folderRects[it.id] else L.rectOf(it.id)) ?: Box4(L.W / 2 - 30, L.H / 2 - 30, 60f, 60f)
        if (L.edit && !it.isFolder) return L.openMenu(it, r)
        if (inFolder && Store.on("folderClose")) L.main.postDelayed({ L.closeFolder() }, (420 * slow).toLong())
        when {
            it.isFolder -> if (Store.str("folderTap") == "Open first app" && !L.edit) it.items.firstOrNull()?.let { x -> L.openApp(x.app, r, it.id) } else L.openFolder(it)
            it.isWidget -> { val w = it.now; if (!Widgets.isSys(w)) Widgets.tap(w, r, it.id) else if (Widgets.waiting(w)) wake(it) }
            else -> { val k = L.nodes[it.id]; if (k != null && k.page == -1 && st("dock") == "Hop on open") { k.kind = "Dock"; k.hop.set(0f); k.hop.go(1f, "dock") }; L.openApp(it.app, r, it.id) }
        }
    }
    /** Turns on a widget that came from a backup. */
    fun wake(it: Item) { val w = it.now; val i = Widgets.find(w) ?: return L.toast(t("The app for this widget isn't installed")); val a = L.act ?: return; Widgets.connect(a, i) { new -> val n = it.w.indexOf(w); if (new != null && n >= 0) { it.w[n] = new; Store.changed() } } }
    private fun iconUp(it: Item) {
        if (it.isFolder) return L.openFolder(it); val r = L.rectOf(it.id) ?: return
        when (val a = upOf(it)) { "Open its menu" -> L.openMenu(it, r); "Edit icon" -> if (it.isApp) L.openSettings("app:" + it.app); else -> L.act(a) }
    }
}
