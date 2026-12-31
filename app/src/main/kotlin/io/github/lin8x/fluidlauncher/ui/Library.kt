package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private val inkOf: Color get() = Pal.over(Behind.left(true))
/** What groups of apps and the search field lie on. */
private fun plate(a: Float = if (Theme.dark) .5f else .76f) = Pal.pane(a, left = Behind.left(true), open = true)
private val light get() = inkOf != Color.White
private var catFrom = Box4(0f, 0f, 100f, 100f)

/** All apps on a swipe up. */
@Composable fun DrawerView() {
    val L = Launcher; val on by remember { derivedStateOf { L.drawer || L.dP.x > .004f } }; if (!on) return; val style = st("library"); val g = L.geo; val bg = if (light) Color.Transparent else Color(20, 22, 32).copy(alpha = .28f)
    Column(Modifier.fillMaxSize().graphicsLayer { val p = L.dP.x; val q = 1 - p; val k = sz("library"); if (style == "Zoom") { scaleX = 1 - q * .3f * k; scaleY = scaleX } else if (style != "Fade") translationY = q * (if (style == "Blur in") .35f else 1f) * L.H * density; alpha = if (style == "Slide up") (p * 6).coerceIn(0f, 1f) else smooth(p * 1.3f) }
        .background(bg).padding(top = max(4f, g.top - 8).dp)) {
        Box(Modifier.fillMaxWidth().height(26.dp).semantics { contentDescription = t("Close") }.tap { L.closeDrawer() }.drawBehind { drawRoundRect(inkOf.copy(alpha = .6f), Offset(size.width / 2 - 20.dp.toPx(), 6.dp.toPx()), Size(40.dp.toPx(), 5.dp.toPx()), CornerRadius(9.dp.toPx())) })
        key(L.drawerRev) { LibBody(true) }
    }
}
/** All apps as the last page. */
@Composable fun LibView(drawer: Boolean) = Box(Modifier.fillMaxSize().padding(top = max(4f, Launcher.geo.top - 6).dp)) { LibBody(drawer) }

private class Group(val name: String, val apps: List<App>)
private fun groups(apps: List<App>, forShelves: Boolean, cols: Int): List<Group> {
    val L = Launcher; val used = L.used(apps); val sug = Store.on("sSuggest")
    return (CATEGORIES.dropLast(1) + (L.groupNames() - CATEGORIES.toSet()) + Kinds.OTHER).mapNotNull { c -> val l = when (c) { "Suggestions" -> if (sug) used.take(if (forShelves) cols else 4) else emptyList(); "Recently added" -> if (forShelves) emptyList() else apps.sortedByDescending { it.added }.take(12); else -> (if (forShelves) L.sorted(apps) else used).filter { L.groupOf(it).ifEmpty { Kinds.OTHER } == c } }; if (l.isEmpty()) null else Group(c, l) }
}

@Composable private fun LibBody(drawer: Boolean) {
    val L = Launcher; val g = L.geo; val fm = LocalFocusManager.current; Store.rev; val apps = L.visible(); val c = inkOf; val q = if (drawer) L.drawerQ else L.libQ; var focus by remember { mutableStateOf(false) }; val fr = remember { FocusRequester() }
    val look = if (drawer && Store.str("library") == "Both") Store.str("upLook") else Store.str("libLook"); val where = Store.str("libSearch"); val names = Store.on("libNames"); val W = min(L.W - L.inL - L.inR, 1100f)
    val got = remember(q, apps, Store.rev) { val z = Store.on("sFuzzy"); if (q.isBlank()) apps else apps.filter { score(q, L.nameOf(it.key), z) > 0 } }; val state = rememberLazyListState(); LaunchedEffect(q) { state.scrollToItem(0) }
    if (drawer) { val top by remember { derivedStateOf { !state.canScrollBackward } }; SideEffect { L.drawerTop = top }; LaunchedEffect(Unit) { if (Store.on("libKeyboard")) { withFrameNanos { }; runCatching { fr.requestFocus() } } } }
    val field: @Composable () -> Unit = { Box(Modifier.fillMaxWidth().padding(18.dp, if (where == "Bottom") 10.dp else 0.dp, 18.dp, if (where == "Bottom") 24.dp else 12.dp), Alignment.Center) {
        Field(q, { if (drawer) L.drawerQ = it else L.libQ = it }, if (drawer) t("Search apps") else t("All apps"), Modifier.widthIn(max = 604.dp).fillMaxWidth().focusRequester(fr).onFocusChanged { focus = it.hasFocus }, "search", plate().fill, plate().ink, ime = ImeAction.Go, h = 44.dp) { if (q.isNotBlank()) L.sorted(got).firstOrNull()?.let { L.openApp(it.key, null) } } } }
    Box(Modifier.fillMaxSize().padding(start = L.inL.dp, end = L.inR.dp)) {
        Column(Modifier.fillMaxSize().then(if (where == "Hidden" && !drawer) Modifier else Modifier.imePadding())) {
            if (where == "Top") field()
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
                val typing = q.isNotBlank() || focus
                when {
                    apps.isEmpty() -> Tx(t("No apps installed yet. Install one and it shows up here."), 16f, Modifier.padding(24.dp), c = c, align = TextAlign.Center)
                    got.isEmpty() -> Column(Modifier.padding(24.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) { Tx(t("No app matches “%s”.", q), 16f, c = c, align = TextAlign.Center); Row(Modifier.heightIn(min = 46.dp).clip(round(23)).background(plate().fill).tap { fm.clearFocus(); L.closeDrawer(); L.openSearch(0f, q) }.padding(18.dp, 10.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Gl("search", 18.dp, plate().ink); Tx(t("Search everything"), 15.5f, w = 600, c = plate().ink) } }
                    typing || look == "A to Z list" -> AzList(got, q.isBlank(), state, c)
                    look == "Grid" -> AppGrid(got, W, state, c, names, drawer)
                    look == "Shelves" -> Shelves(got, W, state, c, names, drawer)
                    else -> Groups(got, W, state, c, drawer)
                }
            }
            if (where == "Bottom") field()
        }
        CatView(drawer, W, names)
    }
}

/** With Cascade, the first icons come in one after another. */
@Composable private fun Modifier.cascade(i: Int, drawer: Boolean): Modifier { if (!drawer || i > 40 || st("library") != "Cascade") return this; val a = rememberIn("library", i * 14); return this.graphicsLayer { translationY = 60 * (1 - a.x) * density; alpha = a.x.coerceIn(0f, 1f) } }

@Composable private fun AppGrid(l: List<App>, W: Float, state: LazyListState, c: Color, names: Boolean, drawer: Boolean) {
    val L = Launcher; val g = L.geo; val cols = g.libCols; val cw = (W - 24) / cols; val ic = min(g.icon * Store.int("libIcon") / 100f, cw * .82f); val rh = ic * (if (names) 1.62f else 1.35f) * Store.int("libRow") / 100f; val rows = remember(l, cols, Store.str("libSort"), Store.rev) { L.sorted(l).chunked(cols) }
    LazyColumn(Modifier.width(W.dp).fillMaxHeight(), state, PaddingValues(12.dp, 4.dp, 12.dp, (24 + L.inB).dp)) { itemsIndexed(rows, key = { _, r -> r[0].key }) { i, r -> Row(Modifier.heightIn(min = rh.dp)) { r.forEachIndexed { j, a -> key(a.key) { AppCell(a.key, ic, cw, Modifier.cascade(i * cols + j, drawer), names, c) } } } } }
}

@Composable private fun Shelves(l: List<App>, W: Float, state: LazyListState, c: Color, names: Boolean, drawer: Boolean) {
    val L = Launcher; val g = L.geo; val cols = g.libCols; val gs = remember(l, cols, Store.str("libSort"), Store.rev) { groups(l, true, cols) }; val cw = (W - 36) / cols; val ic = min(g.icon * Store.int("libIcon") / 100f, cw * .82f); val d = LocalDensity.current.density
    LazyColumn(Modifier.width(W.dp).fillMaxHeight(), state, PaddingValues(14.dp, 0.dp, 14.dp, (24 + L.inB).dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { itemsIndexed(gs, key = { _, x -> x.name }) { i, s ->
        val more = s.apps.size > cols * 2; var at = Box4(0f, 0f, 1f, 1f)
        Column(Modifier.cascade(i * 6, drawer).onGloballyPositioned { val p = it.positionInRoot(); at = Box4(p.x / d, p.y / d, it.size.width / d, it.size.height / d) }) {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { heading() }.tap(on = more) { catFrom = at; L.cat = s.name to drawer }.padding(horizontal = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(t(s.name), 17f, w = 650, c = c); if (more) Row(verticalAlignment = Alignment.CenterVertically) { Tx(t("All %s", s.apps.size), 14f, c = c.copy(alpha = .85f)); Gl("chevron-right", 16.dp, c.copy(alpha = .85f)) } }
            Column(Modifier.fillMaxWidth().clip(round((panel * .8f).toInt())).background(plate().fill).padding(4.dp, 14.dp), Arrangement.spacedBy(12.dp)) { for (r in s.apps.take(cols * 2).chunked(cols)) Row { for (a in r) key(a.key) { AppCell(a.key, ic, cw, names = names, c = plate().ink) } } }
        } } }
}

@Composable private fun Groups(l: List<App>, W: Float, state: LazyListState, c: Color, drawer: Boolean) {
    val L = Launcher; val g = L.geo; val n = max(1, ((W - 40 + 18) / (150 * g.unit + 18)).toInt()); val w = (W - 40 - 18 * (n - 1)) / n; val gs = remember(l, Store.rev) { groups(l, false, 4) }; val s = w * .351f; val plate = if (Theme.dark) Color(0xff1e2027).copy(alpha = .46f) else Color.White.copy(alpha = .38f); val d = LocalDensity.current.density
    LazyColumn(Modifier.width(W.dp).fillMaxHeight(), state, PaddingValues(20.dp, 4.dp, 20.dp, (60 + L.inB).dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { itemsIndexed(gs.chunked(n), key = { _, r -> r[0].name }) { i, r -> Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        r.forEachIndexed { j, x -> key(x.name) {
            val four = x.name == "Suggestions" || x.apps.size <= 4; var at = Box4(0f, 0f, 1f, 1f); val open = { catFrom = at; L.cat = x.name to drawer }
            Column(Modifier.width(w.dp).cascade((i * n + j) * 3, drawer), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(w.dp).onGloballyPositioned { val p = it.positionInRoot(); at = Box4(p.x / d, p.y / d, it.size.width / d, it.size.height / d) }.clip(round(30)).background(plate)) {
                    val o = w * .11f; val step = w * .429f
                    x.apps.take(if (four) 4 else 3).forEachIndexed { k, a -> key(a.key) { AppCell(a.key, s, s, Modifier.offset((o + (k % 2) * step).dp, (o + (k / 2) * step).dp), false, c) } }
                    if (!four) Box(Modifier.offset((o + step).dp, (o + step).dp).size(s.dp).semantics { contentDescription = t("All %s in %s", x.apps.size, t(x.name)) }.tap(fill = Color.Transparent, f = open)) { x.apps.drop(3).take(4).forEachIndexed { k, a -> AppIcon(a.key, s * .45f, Modifier.offset((k % 2 * s * .55f).dp, (k / 2 * s * .55f).dp), plain = true, shadow = false) } }
                }
                Tx(t(x.name) + if (x.apps.size > 7) "  ${x.apps.size}" else "", 13f, Modifier.fillMaxWidth().tap(fill = Color.Transparent, f = open).padding(top = 6.dp), 500, c, TextAlign.Center, 1, shadow = if (light) null else labelShade(dark = false))
            }
        } } } } }
}

@Composable private fun AzList(l: List<App>, letters: Boolean, state: LazyListState, c: Color) {
    val L = Launcher; val g = L.geo; val scope = rememberCoroutineScope(); val byName = Store.str("libSort") == "Name" && letters; val at = remember { LinkedHashMap<String, Int>() }
    val rows = remember(l, byName, Store.str("libSort"), Store.rev) { at.clear(); val out = ArrayList<Any>(); var last = ""; for (a in L.sorted(l)) { val k = plain(L.nameOf(a.key)).take(1).uppercase().let { if (it.isNotEmpty() && it[0].isLetter()) it else "#" }; if (byName && k != last) { at[k] = out.size; out += k; last = k }; out += a }; out }
    val rh = 58f * Store.int("libRow") / 100f * Ts.all.coerceIn(1f, 1.4f)
    Box(Modifier.widthIn(max = 1100.dp).fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = (24 + L.inB).dp)) { itemsIndexed(rows, key = { i, r -> if (r is App) r.key else "$i$r" }, contentType = { _, r -> r is App }) { _, r ->
            if (r is App) AppCell(r.key, min(40f, rh * .78f), 0f, Modifier.height(rh.dp), c = c, line = true) else Box(Modifier.fillMaxWidth().height(rh.dp).padding(start = 24.dp, bottom = 4.dp).semantics { heading() }, Alignment.BottomStart) { Tx(r as String, 16f, w = 700, c = c) } } }
        if (byName && Store.on("libLetters") && at.size > 6 && !g.short) { val marks = remember(rows) { at.keys.toList() }
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight(.68f).width(30.dp).clearAndSetSemantics { }.pointerInput(marks) {
                awaitEachGesture { val d = awaitFirstDown(); d.consume(); var last = -1; fun go(y: Float) { val i = (y / size.height * marks.size).toInt().coerceIn(0, marks.lastIndex); if (i != last) { last = i; Buzz.tick(3); at[marks[i]]?.let { scope.launch { state.scrollToItem(it) } } } }; go(d.position.y)
                    while (true) { val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == d.id } ?: break; ch.consume(); if (!ch.pressed) break; go(ch.position.y) } }
            }, Arrangement.SpaceBetween, Alignment.CenterHorizontally) { for (m in marks) Tx(m, 11f, w = 650, c = c, scale = false) } }
    }
}

/** One group with all of its apps. */
@Composable private fun CatView(drawer: Boolean, W: Float, names: Boolean) { val pane = Pal.pane(.7f, open = true); val c = pane.ink
    val L = Launcher; val now = L.cat?.takeIf { it.second == drawer }?.first; var last by remember { mutableStateOf(now) }; if (now != null) last = now; val p = remember { UiSpring(0f) }; LaunchedEffect(now) { p.go(if (now != null) 1f else 0f, "library") }; val on by remember { derivedStateOf { p.x > .005f } }; val name = last; if (now == null && !on || name == null) return
    val apps = L.visible(); val l = remember(name, apps) { when (name) { "Suggestions" -> L.used(apps).take(12); "Recently added" -> apps.sortedByDescending { it.added }.take(12); else -> apps.filter { L.groupOf(it).ifEmpty { Kinds.OTHER } == name } } }; val style = st("library"); val from = remember(name) { catFrom }; val d = LocalDensity.current.density; var at by remember { mutableStateOf(Offset.Zero) }
    Column(Modifier.fillMaxSize().onGloballyPositioned { if (p.x > .99f) at = it.positionInRoot() }.graphicsLayer {
        val x = p.x; alpha = x.coerceIn(0f, 1f); if (style == "Slide up") translationY = (1 - x) * size.height * .6f else if (style != "Fade") { val s0 = max(.3f, from.w * d / size.width); transformOrigin = TransformOrigin(((from.cx * d - at.x) / size.width).coerceIn(0f, 1f), ((from.cy * d - at.y) / size.height).coerceIn(0f, 1f)); scaleX = s0 + (1 - s0) * x; scaleY = scaleX }
    }.clip(round(28)).frost(round(28), pane.fill, false).block()) {
        Row(Modifier.fillMaxWidth().padding(8.dp, 6.dp, 18.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { IconBtn("chevron-left", t("Back"), c = c) { L.cat = null }; Tx(t(name), 24f, Modifier.weight(1f).semantics { heading() }, 700, c); Tx(t("%s apps", l.size), 14f, c = c.copy(alpha = .8f)) }
        AppGrid(l, W, rememberLazyListState(), c, names, false)
    }
}
