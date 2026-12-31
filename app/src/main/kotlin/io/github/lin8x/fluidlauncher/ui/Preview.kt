package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private val L = Launcher

/** What a settings page changes, shown above its rows. */
@Composable fun Preview(app: String?, kind: String) = BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 14.dp).clearAndSetSemantics { }, Alignment.Center) {
    val W = maxWidth.value; val cap = min(L.H * .27f, 250f)
    when {
        app != null -> Plate(150f) { Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            val o = L.dock.filter { it.isApp && it.app != app }.map { it.app }.take(2); o.getOrNull(0)?.let { AppIcon(it, 52f) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { AppIcon(app, 86f); if (L.custom(app)["noLabel"] != true) Label(L.nameOf(app), 14f, 130f, Modifier.padding(top = 6.dp)) }; o.getOrNull(1)?.let { AppIcon(it, 52f) } } }
        // Real icons and names, whatever is on the page you were on.
        kind == "icons" -> { val g = L.geo; val ic = min(g.icon, 64f); val n = (W / (ic * 1.45f)).toInt().coerceIn(3, 6); val cell = W / n; val l = sampleApps().take(n * 2); Plate((ic + 34) * 2 + 26) { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for (q in l.chunked(n)) Row { for (a in q) key(a.key) { Column(Modifier.width(cell.dp), horizontalAlignment = Alignment.CenterHorizontally) { AppIcon(a.key, ic); if (g.labels && L.custom(a.key)["noLabel"] != true) Label(L.nameOf(a.key), g.labelSize, cell - 4, Modifier.padding(top = g.labelGap.dp), pill = Store.on("labelPill")) else Spacer(Modifier.height(18.dp)) } } } } } }
        kind.startsWith("f:") -> { val g = L.geo; val ic = min(g.icon, 72f); Store.rev; val f = L.home.where(kind.drop(2))?.let { it.list[it.i] }; val a = sampleApps(); Plate(150f) { Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) { if (f != null) FolderTile(f, ic, ic); a.firstOrNull()?.let { AppIcon(it.key, ic) } } } }
        kind == "folders" -> { val a = sampleApps(); val g = L.geo; val ic = min(g.icon, 72f); val l = remember(a) { listOf(a.take(9), a.drop(9).take(4)).filter { it.isNotEmpty() }.map { q -> Item.folder("", q.map { Item.app(it.key) }) } }; Plate(150f) { Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) { for (f in l) FolderTile(f, ic, ic); a.firstOrNull()?.let { AppIcon(it.key, ic) } } } }
        kind == "badges" -> Plate(132f) { Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) { for ((i, a) in L.dock.filter { it.isApp }.take(if (W > 330) 4 else 3).withIndex()) Box(Modifier.size(58.dp)) { AppIcon(a.app, 58f); if (i != 1) Badge(listOf(3, 0, 12, 128)[i], 58f) } } }
        kind == "drawer" -> { val s = Store.str("library"); val h = min(cap, 210f); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s == "Both") { val w = (min(W, 460f) - 12) / 2; Drawer(Store.str("libLook"), w, h, t("Last page")); Drawer(Store.str("upLook"), w, h, t("Swipe up")) } else Drawer(Store.str("libLook"), min(W, 460f), h, if (s == "Off") t("Off") else "") } }
        else -> { val (a, b) = kind.split(' ').map { it.toFloat() }; val g = L.geo; val from = if (g.side) 0f else a; val to = if (g.side) 1f else b; val s = min(W / g.W, cap / (g.H * (to - from))); val whole = from == 0f && to == 1f
            Box(Modifier.size((g.W * s).dp, (g.H * (to - from) * s).dp).clip(round(if (whole) 22 else 20))) { Box(Modifier.wrapContentSize(Alignment.TopStart, true).size(g.W.dp, g.H.dp).graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = s; scaleY = s; translationY = -g.H * from * s * density }) { HomePic(g) } } }
    }
}

@Composable private fun Plate(h: Float, f: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().height(h.dp).clip(round(22)), Alignment.Center) { Back(); f() }
@Composable private fun Back() { val p = Walls.pic; if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Box(Modifier.fillMaxSize().background(Color(0xff404858))); val soft = Walls.soft; val far = Store.int("wallBlur") / 100f; if (soft != null && far > 0) Image(soft, null, Modifier.fillMaxSize(), alpha = far, contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (Store.int("wallDim") / 100f).coerceIn(0f, 1f)))) }

/** The page of the home screen you were on, at its real size. */
@Composable private fun HomePic(g: Geo) = Box(Modifier.size(g.W.dp, g.H.dp)) { Back(); HomeFace(g) }
/** Your icons, widgets and dock without the wallpaper, [w] wide. */
@Composable fun SmallHome(w: Float) { val g = L.geo; val s = w / g.W; Box(Modifier.fillMaxSize().clearAndSetSemantics { }) { Box(Modifier.wrapContentSize(Alignment.TopStart, true).size(g.W.dp, g.H.dp).graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = s; scaleY = s }) { HomeFace(g) } } }
@Composable private fun HomeFace(g: Geo) = Box(Modifier.size(g.W.dp, g.H.dp)) {
    val v = L.pages[L.page()]
    for (c in v.cells) key(c.item.id) { val f = g.face(c.item, c.w, c.h); val x = g.mx + c.c * g.cw; val y = g.top + c.r * g.ch; Pic(c.item, f.move(x, y), g.labels && (!c.item.isWidget || Store.on("widgetLabels") && c.item.now != "glance"), if (c.item.isWidget || c.item.big) f.w else g.cw - 4, g.labelSize, g.labelGap) }
    if (g.hasDock) { val b = g.dockBox; val s = Store.str("dockStyle"); val shape = round(if (s == "Full width") 0 else min(Store.int("dockRadius").toFloat(), min(b.w, b.h) / 2).toInt())
        if (s != "None") Box(Modifier.offset(b.x.dp, b.y.dp).size(b.w.dp, b.h.dp).clip(shape).background(tone(Store.str("dockTone"), Store.str("dockC")).copy(alpha = Store.int("dockGlass") / 100f)))
        L.dock.forEachIndexed { i, x -> key(x.id) { Pic(x, g.dockAt(i).move(b.x, b.y), Store.on("dockLabels"), g.dockIcon * 1.5f, g.dockIcon * .19f, 2f) } }
        if (g.search != "Off") { val r = g.searchAt().move(b.x, b.y); Box(Modifier.offset(r.x.dp, r.y.dp).size(r.w.dp), Alignment.Center) { Gl("search", (r.w * .5f).dp, Color.White) } }
    }
}
@Composable private fun Pic(it: Item, f: Box4, label: Boolean, w: Float, size: Float, gap: Float) {
    Box(Modifier.offset(f.x.dp, f.y.dp)) { ItemFace(it, f.w, f.h, live = false); if (!it.isWidget && !it.big) Badge(badgeCount(it), f.w) }
    if (label && !(it.isApp && L.custom(it.app)["noLabel"] == true)) Label(titleOf(it), size, w, Modifier.offset((f.cx - w / 2).dp, (f.bottom + gap).dp), pill = Store.on("labelPill"))
}

/** All apps in one of its layouts, drawn small. */
@Composable private fun Drawer(look: String, w: Float, h: Float, title: String) = Box(Modifier.size(w.dp, h.dp).clip(round(20))) {
    val soft = Walls.soft; if (soft != null) Image(soft, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Back(); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .2f))); val apps = L.sorted(L.visible()); val c = Color.White
    Column(Modifier.fillMaxSize().padding(12.dp, 10.dp), Arrangement.spacedBy(9.dp)) {
        if (title.isNotEmpty()) Tx(title, 13.5f, w = 600, c = c, lines = 1); if (Store.str("libSearch") == "Top") Box(Modifier.fillMaxWidth().height(20.dp).clip(round(10)).background(c.copy(alpha = .24f)))
        val iw = w - 24
        when (look) {
            "A to Z list" -> for (a in apps.take(ceil(h / 30).toInt())) Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(a.key, 24f, shadow = false); Tx(L.nameOf(a.key), 13f, c = c, lines = 1) }
            "Groups" -> { val n = max(2, (iw / 84).toInt()); val s = (iw - 10 * (n - 1)) / n; val ic = (s - 24) / 2; for (r in apps.chunked(4).take(n * 3).chunked(n)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (g in r) Column(Modifier.size(s.dp).clip(round((s * .24f).toInt())).background(c.copy(alpha = .2f)).padding(8.dp), Arrangement.spacedBy(8.dp)) { for (q in g.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (a in q) AppIcon(a.key, ic, shadow = false) } } } }
            else -> { val n = max(4, (iw / 46).toInt()); val ic = (iw - 12 * (n - 1)) / n; for ((i, r) in apps.take(n * 8).chunked(n).withIndex()) { if (look == "Shelves" && i % 2 == 0) Box(Modifier.width(54.dp).height(7.dp).clip(round(4)).background(c.copy(alpha = .5f))); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { for (a in r) AppIcon(a.key, ic, shadow = false) } } }
        }
    }
}
