package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.max
import kotlin.math.min

/** An app outside the home screen: in search, All apps and lists. Tap opens it, holding brings up its menu, and moving on from there drags it out. */
@Composable fun AppCell(app: String, ic: Float, w: Float, m: Modifier = Modifier, names: Boolean = true, c: Color = Pal.onWall, line: Boolean = false, badge: Boolean = true, open: (() -> Unit)? = null) {
    val L = Launcher; val press = remember { UiSpring(0f) }; val style = st("press"); var at by remember { mutableStateOf<LayoutCoordinates?>(null) }; val d = androidx.compose.ui.platform.LocalDensity.current.density; val name = L.nameOf(app); val item = remember(app) { Item.app(app) }
    fun rect(): Box4? { val a = at?.takeIf { it.isAttached } ?: return null; val p = a.positionInRoot(); return Box4(p.x / d, p.y / d, a.size.width / d, a.size.height / d) }
    val go = { L.openApp(app, rect()); open?.invoke(); Unit }; val now by rememberUpdatedState(go); var whole by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val touch = m.onGloballyPositioned { whole = it }.semantics(true) { contentDescription = name; role = Role.Button; onClick { now(); true }; onLongClick(t("Menu")) { rect()?.let { L.openMenu(item, it, true) }; true } }.tapKeys { now() }.pointerInput(app) {
        awaitEachGesture {
            val f = awaitFirstDown(); press.go(1f, "press"); var held = false
            val up = try { withTimeout(Store.int("hold").toLong()) { waitForUpOrCancellation() } } catch (_: PointerEventTimeoutCancellationException) { held = true; null }; press.go(0f, "press")
            if (up != null) { up.consume(); now() } else if (held) { val r = rect(); val a = whole; if (r != null && a != null && a.isAttached) { val p = a.localToRoot(currentEvent.changes.firstOrNull { it.id == f.id }?.position ?: f.position); L.openMenu(item, r, true); Touch.adopt("libhold", f.id.value, p.x / d, p.y / d, item, r) } }
        }
    }
    val icon: @Composable () -> Unit = { Box(Modifier.size(ic.dp).onGloballyPositioned { at = it }.graphicsLayer { pressed(press.x, style); if (L.menu?.item === item) alpha = 0f }) { CompositionLocalProvider(LocalShine provides { shine(press.x, style) }) { AppIcon(app, ic) }; if (badge) Badge(badgeCount(item), ic, Locks.quiet(app)) } }
    if (line) Row(touch.fillMaxWidth().padding(start = 22.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { icon(); Box(Modifier.weight(1f).fillMaxHeight().drawBehind { drawRect(c.copy(alpha = .2f), Offset(0f, size.height - 1), Size(size.width, 1f)) }.padding(end = 34.dp), Alignment.CenterStart) { Tx(name, 17f, c = c, lines = 1) } }
    else Column(touch.width(w.dp), horizontalAlignment = Alignment.CenterHorizontally) { icon(); if (names) Label(name, L.geo.labelSize.coerceIn(10f, 26f), w - 6, Modifier.padding(top = 5.dp), c, if (c == Color.White) labelShade(dark = false) else null) }
}
/** Enter and space do the same as a tap. */
@Composable fun Modifier.tapKeys(f: () -> Unit): Modifier { var on by remember { mutableStateOf(false) }; val acc = Pal.acc; val keys = androidx.compose.ui.platform.LocalInputModeManager.current
    return this.then(Modifier.onFocusOf { on = it && keys.inputMode == androidx.compose.ui.input.InputMode.Keyboard }).then(Modifier.onEnter(f)).then(Modifier.focusableOnly()).drawBehind { if (on) drawRoundRect(acc, cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx())) } }

private class Short(val name: String, val icon: String, val f: () -> Unit)
private fun shorts(): List<Short> { val L = Launcher; return listOf(Short(t("Edit home screen"), "pencil") { L.editMode(true) }, Short(t("Animations"), "sparkles") { L.openSettings("animations") }, Short(t("App icons"), "palette") { L.openSettings("icons") }, Short(t("Wallpaper"), "image") { L.openSettings("appearance") }, Short(t("Add a widget"), "blocks") { L.act("Add a widget") }, Short(t("Quick panel"), "sliders-horizontal") { L.openSheet("quick") }) }

@Composable fun SearchView() {
    val L = Launcher; val on by remember { derivedStateOf { L.search || L.sP.x > .004f } }; if (!on) return; val g = L.geo; val style = st("search"); val low = Store.str("sPos") == "Bottom"; val left = Behind.left(); val c = Pal.over(left); val pane = Pal.pane(if (Theme.dark) .5f else .76f, left = left, open = true); val fr = remember { FocusRequester() }
    LaunchedEffect(L.search, L.typing) { if (L.search && L.typing) { androidx.compose.runtime.withFrameNanos { }; runCatching { fr.requestFocus() } } }
    LaunchedEffect(L.query) { Locks.typed(L.query.trim()) }
    var first by remember { mutableStateOf<(() -> Unit)?>(null) }
    val field: @Composable () -> Unit = {
        Row(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(16.dp, if (low) 10.dp else 0.dp, 16.dp, if (low) 6.dp else 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Field(L.query, { L.query = it }, t("Search"), Modifier.weight(1f).focusRequester(fr), "search", pane.fill, pane.ink, Store.int("sRadius"), ime = ImeAction.Go) { first?.invoke() }
            Quiet(t("Cancel"), c = c) { L.closeSearch() }
        }
    }
    Column(Modifier.fillMaxSize().graphicsLayer { val p = L.sP.x; val q = 1 - p; val k = sz("search"); translationY = density * when (style) { "Pull down" -> -q * 90 * k; "Rise up" -> q * 160 * k; "Drop" -> -q * L.H * .6f; else -> 0f }; if (style == "Zoom") { scaleX = 1 + q * .25f * k; scaleY = scaleX }; alpha = (p * 1.2f).coerceIn(0f, 1f) }
        .then(if (L.search) Modifier.pointerInput(Unit) { detectTapGestures { L.closeSearch() } } else Modifier).imePadding().padding(start = L.inL.dp, end = L.inR.dp, top = max(8f, g.top - 4).dp, bottom = (if (low) max(8f, L.inB) else 0f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!low) field()
        val sc = rememberScrollState(); LaunchedEffect(L.query) { sc.scrollTo(0) }
        Column(Modifier.weight(1f).widthIn(max = 680.dp).fillMaxWidth().verticalScroll(sc).padding(16.dp, 4.dp, 16.dp, 26.dp)) { Results(L.query.trim(), c, pane) { first = it } }
        if (low) field()
    }
}

@Composable private fun Results(q: String, out: Color, pane: Pal.Pane, setFirst: ((() -> Unit)?) -> Unit) {
    val L = Launcher; val ctx = LocalContext.current; Store.rev; val seen = L.visible(); val W = min(L.W - L.inL - L.inR, 680f) - 32; val cols = if (L.geo.wide) 6 else 4; val ic = min(L.geo.icon, (W - 12) / cols * .74f)
    val c = pane.ink; var firstDo: (() -> Unit)? = null; val done: () -> Unit = { L.main.postDelayed({ L.closeSearch(true) }, (420 * slow).toLong()) }
    @Composable fun Head(s: String, more: String = "") = Row(Modifier.fillMaxWidth().padding(6.dp, 12.dp, 6.dp, 8.dp).semantics { heading() }, Arrangement.SpaceBetween) { Tx(s, 15f, w = 600, c = out); if (more.isNotEmpty()) Tx(more, 15f, c = out.copy(alpha = .85f)) }
    @Composable fun Grid(l: List<String>) = Column(Modifier.fillMaxWidth().clip(round(26)).background(pane.fill).padding(6.dp, 14.dp), Arrangement.spacedBy(12.dp)) { for (r in l.chunked(cols)) Row { for (k in r) key(k) { AppCell(k, ic, (W - 12) / cols, c = c, open = done) } } }
    @Composable fun Lines(f: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(round(22)).background(pane.fill), content = f)
    @Composable fun Line(i: Int, glyph: String?, s: String, sub: String = "", end: String = "", letter: String? = null, act: (() -> Unit)? = null, f: () -> Unit) {
        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).drawBehind { if (i > 0) drawRect(c.copy(alpha = .2f), size = Size(size.width, 1f)) }.tap(f = f).padding(start = 16.dp, end = if (act != null) 6.dp else 16.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (letter != null) Box(Modifier.size(32.dp).clip(CircleShape).background(c.copy(alpha = .3f)), Alignment.Center) { Tx(letter, 16f, w = 600, c = c, scale = false) } else if (glyph != null) Gl(glyph, 22.dp, c)
            Column(Modifier.weight(1f)) { Tx(s, 16f, c = c, lines = 2); if (sub.isNotEmpty()) Tx(sub, 13f, c = c.copy(alpha = .78f), lines = 1) }; if (end.isNotEmpty()) Tx(end, 20f, w = 700, c = c); if (act != null) IconBtn("phone", t("Call %s", s), c = c) { act() }
        }
    }
    if (q.isEmpty()) {
        if (Store.on("sSuggest")) { val ok = seen.associateBy { it.key }; val sug = (Store.world.recent + L.used(seen).map { it.key }).distinct().filter { it in ok }.take(Store.int("sCount")); if (sug.isNotEmpty()) { Head(t("Suggestions")); Grid(sug) } }
        if (Store.on("sShort")) { Head(t("Shortcuts")); Lines { shorts().take(4).forEachIndexed { i, s -> Line(i, s.icon, s.name) { L.closeSearch(); s.f() } } } }
        SideEffect { setFirst(null) }; return
    }
    var any = false
    if (Store.on("sApps")) {
        val fuzzy = Store.on("sFuzzy"); val used = Store.world.used; val hid = if (Store.on("sHidden")) Apps.all.filter { it.key in Store.world.hidden && Locks.sees(it.key) && plain(L.nameOf(it.key)) == plain(q) } else emptyList()
        val l = remember(q, seen, used.size, hid) { (seen + hid).map { score(q, L.nameOf(it.key), fuzzy) to it }.filter { it.first > 0 }.sortedWith(compareBy({ -it.first }, { -(used[it.second.key] ?: 0) })).map { it.second.key } }
        if (l.isNotEmpty()) { any = true; Head(t("Apps"), if (l.size > cols * 2) t("%s found", l.size) else ""); Grid(l.take(cols * 2)); firstDo = { L.openApp(l[0], null); done() } }
    }
    if (Store.on("sCalc")) calc(q)?.let { v -> any = true; Head(t("Calculator")); val s = number(v); Lines { Line(0, "calculator", q, t("Tap to copy"), s) { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("", s)); L.toast(t("Copied")) } } }
    if (Store.on("sPeople") && !Locks.decoy) {
        if (Perms.has(ctx, Perms.CONTACTS)) { val all = People.all; val l = remember(q, all) { all.asSequence().map { score(q, it.name, false) to it }.filter { it.first > 0 }.sortedByDescending { it.first }.take(4).map { it.second }.toList() }
            if (l.isNotEmpty()) { any = true; Head(t("People")); Lines { l.forEachIndexed { i, p -> Line(i, null, p.name, letter = p.name.take(1).uppercase(), act = if (p.phone) ({ People.call(p) }) else null) { People.open(p) } } }; if (firstDo == null) firstDo = { People.open(l[0]) } } }
        else if (Store.memo["askedPeople"] == null && q.length > 1) { any = true; Head(t("People")); Lines { Line(0, "users", t("Search your contacts too"), t("They stay on this phone.")) { Store.remember("askedPeople", "1"); L.act?.need(listOf(Perms.CONTACTS), t("Find people when you search?")) { People.load() } } } }
    }
    if (Store.on("sSettings")) { val l = remember(q) { findSettings(q).take(5) }; if (l.isNotEmpty()) { any = true; Head(t("Settings")); Lines { l.forEachIndexed { i, r -> Line(i, r.icon, t(r.label), t(r.where)) { L.closeSearch(); L.openSettings(r.page, r.row.ifEmpty { null }) } } }; if (firstDo == null) firstDo = { L.closeSearch(); L.openSettings(l[0].page, l[0].row.ifEmpty { null }) } } }
    if (Store.on("sShort")) { val l = shorts().filter { score(q, it.name, false) > 0 }; if (l.isNotEmpty()) { any = true; Head(t("Shortcuts")); Lines { l.forEachIndexed { i, s -> Line(i, s.icon, s.name) { L.closeSearch(); s.f() } } } } }
    if (Store.on("sWeb")) { any = true; Head(t("Web")); Lines { Line(0, "globe", t("Search the web for “%s”", q)) { L.web(q) } }; if (firstDo == null) firstDo = { L.web(q) } }
    if (!any) Tx(t("Nothing matches “%s”. Turn on more places to look in Settings, Search.", q), 16f, Modifier.fillMaxWidth().padding(24.dp), c = out, align = TextAlign.Center)
    val f = firstDo; SideEffect { setFirst(f) }
}
