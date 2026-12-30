package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.max
import kotlin.math.min

/** Where an open folder and the icons in it go. */
private class FoldGeo(n: Int, val pop: Boolean, r: Box4, g: Geo, own: Get) {
    private val inT = Launcher.inT; private val size = own("folderSize") as Int / 100f; private val side = if (size > 1) 36 else 60
    private val grid = Folds.of(n, own("folderGrid") == "Fits its apps", own("folderCols") as Int, own("folderRows") as Int, ((g.W - side) / (g.icon * 1.3f)).toInt().coerceIn(3, 6), g.short); val c = grid.cols; val per = grid.per; val pages = grid.pages; val names = own("folderNames") as Boolean
    val cell = min(g.icon * 1.55f * size, min((g.W - side) / c, g.H * (if (g.short) .62f else .6f) / max(grid.rows, 2))); val ic = min(g.icon * size, cell * if (names) .66f else .8f)
    val w = cell * c + 26; val h = cell * grid.rows + 30
    val x = if (pop) (r.cx - w / 2).coerceIn(10f, max(10f, g.W - w - 10)) else (g.W - w) / 2; val y = if (pop) (r.cy - h / 2).coerceIn(inT + 60, max(inT + 60, g.H - h - 30)) else max(if (g.short) inT + 40 else 110f, (g.H - h) / 2)
    val gap = g.labelGap; val label = g.labelSize * ic / g.icon; private val lh = if (names) gap + label * 1.28f else 0f
    fun face(i: Int): Box4 { val k = i % per; return Box4(13 + (k % c) * cell + (cell - ic) / 2, 15 + (k / c) * cell + (cell - ic - lh) / 2, ic, ic) }
    val nameY = if (pop) y - 44 else if (g.short) inT + 2 else max(max(54f, g.top - 6), y - 66)
}

@Composable fun FolderView() {
    val L = Launcher; val it = L.folder ?: return; val g = L.geo; Store.rev; val style = L.folderStyle; val pop = style == "Popup window"; val from = L.folderFrom; val items = it.items.toList(); val own = L.ofFolder(it); val f = remember(items.size, pop, g, from.takeIf { pop }, FOLD_KEYS.map(own)) { FoldGeo(items.size, pop, from, g, own) }
    val pager = rememberPagerState { f.pages }; val kind = own("folderTone").toString(); val a = (own("panelAlpha") as Int) / 100f; val shape = round((own("panelRadius") as Int)); val pane = if (pop) Pal.Pane(Pal.frost, Pal.t) else if (kind == "Light" && Theme.dark) Pal.pane(min(1f, a + .2f), Box4(f.x, f.y, f.w, f.h), Behind.left(), Color(44, 47, 58), true) else Pal.pane(a, Box4(f.x, f.y, f.w, f.h), Behind.left(), tone(kind, own("folderC").toString()), true, null, 9f); val bg = pane.fill; val ink = if (pop || Store.str("labelColor") == "Automatic") pane.ink else labelColor()
    L.folderBox = Box4(f.x, f.y, f.w, f.h)
    val rects = HashMap<String, Box4>(); items.forEachIndexed { i, x -> if (i / f.per == pager.currentPage) rects[x.id] = f.face(i).move(f.x, f.y) }; SideEffect { L.folderRects.clear(); L.folderRects.putAll(rects) }; DisposableEffect(Unit) { onDispose { L.folderRects.clear() } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.offset(f.x.dp, f.y.dp).size(f.w.dp, f.h.dp).graphicsLayer {
            val p = L.fP.x; val q = 1 - p; val d = density; val k = sz("folder"); compositingStrategy = CompositingStrategy.ModulateAlpha
            when (style) {
                "Grow from folder", "Popup window" -> { translationX = (from.cx - f.x - f.w / 2) * q * d; translationY = (from.cy - f.y - f.h / 2) * q * d; scaleX = max(.01f, lerp(from.w / f.w, 1f, p)); scaleY = max(.01f, lerp(from.h / f.h, 1f, p)); alpha = smooth(p * 4) }
                "Slide up" -> translationY = q * g.H * d; "Unfold" -> { cameraDistance = 900 * d / 72; rotationX = q * -100 * min(1f, k); alpha = smooth(p * 2) }
                else -> { alpha = p.coerceIn(0f, 1f); scaleX = 1 - q * .08f * k; scaleY = scaleX }
            }
        }.then(if (pop) Modifier.halo(.3f, (own("panelRadius") as Int).toFloat(), 40f, 16f).frost(shape, bg) else Modifier.clip(shape).background(bg).border(.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .4f), Color.White.copy(alpha = .06f))), shape))) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = f.pages > 1 && L.D == null) { pg ->
                Box(Modifier.fillMaxSize()) { for (i in pg * f.per until min(items.size, (pg + 1) * f.per)) items.getOrNull(i)?.let { x -> key(x.id) { FoldItem(x, i, pg, f, from, style, pop, ink) } } }
            }
            if (f.pages > 1) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp), Arrangement.spacedBy(7.dp)) { repeat(f.pages) { i -> Box(Modifier.size(6.dp).clip(round(6)).background(ink.copy(alpha = if (i == pager.currentPage) 1f else .45f))) } }
        }
        if (own("folderTitle") as Boolean) NameField(it, f.nameY, pop)
    }
}

@Composable private fun NameField(it: Item, y: Float, pop: Boolean) {
    val L = Launcher; val fm = LocalFocusManager.current; val fr = remember { FocusRequester() }; var v by remember(it.id) { mutableStateOf(it.name) }; var focus by remember { mutableStateOf(false) }
    LaunchedEffect(L.nameFolder) { if (L.nameFolder) { runCatching { fr.requestFocus() }; L.nameFolder = false } }
    fun keep() { val n = v.trim().ifEmpty { t("Folder") }; if (n != it.name) { L.snap(); it.name = n; Store.changed() }; v = n }
    DisposableEffect(it.id) { onDispose { if (focus) keep() } }
    val c = if (pop) Pal.t else Pal.over(Behind.left())
    Box(Modifier.offset(0.dp, y.dp).fillMaxWidth().padding(horizontal = (L.W * .08f).dp).graphicsLayer { alpha = smooth((L.fP.x - .4f) * 2) }, Alignment.Center) {
        BasicTextField(v, { s -> v = s.take(24) }, Modifier.own("name").widthIn(max = 520.dp).fillMaxWidth().clip(round(14)).background(if (focus) Color.White.copy(alpha = .2f) else Color.Transparent).focusRequester(fr).onFocusChanged { s -> if (focus && !s.isFocused) keep(); focus = s.isFocused }.semantics { contentDescription = t("Folder name") }.padding(vertical = 5.dp),
            textStyle = style(if (pop) 18f else 33f, 700, c, align = TextAlign.Center).copy(shadow = if (pop || c != Color.White) null else labelShade(dark = false)), singleLine = true, cursorBrush = SolidColor(c), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { fm.clearFocus() })
    }
}

@Composable private fun FoldItem(it: Item, i: Int, pg: Int, f: FoldGeo, from: Box4, style: String, pop: Boolean, ink: Color) {
    val L = Launcher; val r = f.face(i); val me = remember { Any() }; val k = remember(it.id) { Node(it, r.x, r.y).also { k -> k.page = -2 } }; k.owner = me
    DisposableEffect(it.id) { val old = L.nodes[it.id]; if (old == null || old.page == -2) L.nodes[it.id] = k; onDispose { if (L.nodes[it.id] === k) L.nodes.remove(it.id) } }
    if (k.x.to != r.x || k.y.to != r.y) { k.x.go(r.x, "reorder"); k.y.go(r.y, "reorder") }; k.face = r
    val fan = if (style == "Fan out") rememberIn("folder", i * 28) else null; val press = st("press"); val fx = st("editfx"); val j = remember(it.id) { (it.id.hashCode() and 0xff) / 255f }; val edit = L.edit; val name = titleOf(it)
    val bright = remember(k, press, fx) { { shine(k.press.x, press) * if (L.edit && fx == "Glow") 1 + .18f * pulse(j) else 1f } }
    val away = L.D?.let { d -> d.item.id == it.id } == true || L.menu?.let { m -> !m.list && m.item.id == it.id } == true
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((k.x.x * density).toInt(), (k.y.x * density).toInt()) }.size(r.w.dp, (r.h + 26).dp)
        .onKeyEvent { e -> if (e.type == KeyEventType.KeyUp && e.key in listOf(Key.Enter, Key.Spacebar, Key.DirectionCenter)) { Touch.tap(it, true); true } else false }.focusable()
        .semantics { contentDescription = name; role = Role.Button; onClick { Touch.tap(it, true); true }; onLongClick(t("Menu")) { L.folderRects[it.id]?.let { b -> L.openMenu(it, b) }; true } }
        .graphicsLayer {
            compositingStrategy = CompositingStrategy.ModulateAlpha; clip = false; val d = density; if (away) { alpha = 0f; return@graphicsLayer }; transformOrigin = TransformOrigin(.5f, r.h / 2 / (r.h + 26))
            if (fan != null) { val q = 1 - fan.x; translationX = (from.cx - f.x - r.cx) * q * d; translationY = (from.cy - f.y - r.cy) * q * d; scaleX = max(0f, 1 - .8f * q); scaleY = scaleX; rotationZ = -60 * q }
            if (L.edit) { val s = sz("editfx"); if (fx == "Breathe") { val b = 1 - .08f * min(3f, s) * pulse(j); scaleX *= b; scaleY *= b } else if (fx == "Float") translationY += (pulse(j) * 8 - 4) * s * d }
        }) {
        CompositionLocalProvider(LocalShine provides bright) { Box(Modifier.graphicsLayer { pressed(k.press.x, press) }) { AppIcon(it.app, r.w) } }
        if (f.names && L.custom(it.app)["noLabel"] != true) Label(name, f.label, f.cell - 4, Modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true).offset(0.dp, (r.h + f.gap).dp), ink, if (pop || ink != Color.White) null else labelShade(dark = false))
        if (!edit) Badge(badgeCount(it), r.w, Locks.quiet(it.app)); Cross(it, Box4(0f, 0f, r.w, r.h), r.w)
    }
}
