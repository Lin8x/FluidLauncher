package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private val L = Launcher

/** What a tidy up would do: the pages now, and the plan. */
private class Shown(val now: List<List<Cell>>, val plan: TidyPlan)
/** Where something is in the small picture of all pages. [hide] when it isn't there yet, or went into a folder. */
private data class Spot(val page: Int, val c: Int, val r: Int, val hide: Boolean)

/** The plan for what is set right now. It is worked out again whenever that changes. */
@Composable private fun planned(): Shown? {
    val rev = Store.rev; val apps = Apps.all; val g = L.geo.grid; var cur by remember { mutableStateOf<Shown?>(null) }
    val set = (section("tidy").rows + section("tidymore").rows).filter { it.stored }.map { Store.get(it.id) }
    LaunchedEffect(rev, apps, g.cols, g.rows, set) { val (now, work) = L.tidy(); cur = Shown(now, withContext(Icons.pool) { work() }) }
    return cur
}
/** The tidied up pages above the options that change them. */
@Composable fun TidyPeek() {
    if (Store.on("lockLayout") || L.home.pages.none { !it.hide && it.items.isNotEmpty() }) return; val x = planned()
    Box(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 12.dp), Alignment.Center) { Column(Modifier.widthIn(max = 680.dp)) { Grp { Pages(x, true); Tx(x?.let { L.tidyWords(it.plan) }.orEmpty(), 13.5f, Modifier.fillMaxWidth().padding(14.dp, 9.dp), c = Pal.t2, align = TextAlign.Center) } } }
}

@Composable fun ColumnScope.TidyPage() {
    val g = L.geo.grid; var after by remember { mutableStateOf(true) }
    if (Store.on("lockLayout")) return Empty("lock", t("The layout is locked"), t("Unlock it in Home screen to tidy up."))
    if (L.home.pages.none { !it.hide && it.items.isNotEmpty() }) return Empty("wand-sparkles", t("Nothing to tidy up yet"), t("Put some apps on your home screen first."))
    val x = planned(); val words = x?.let { L.tidyWords(it.plan) }.orEmpty(); val level = Store.int("tidyLevel"); val (name, help) = TIDY_LEVELS[level - 1]
    fun put(k: String, v: Any) { after = true; All.put(k, v) }
    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.TopCenter) { Column(Modifier.widthIn(max = 712.dp).fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 18.dp)) {
        Grp { Pages(x, after); Seg(listOf(false, true), after, Modifier.padding(14.dp, 10.dp, 14.dp, 12.dp), { if (it) t("Tidied up") else t("Now") }) { after = it } }
        Spacer(Modifier.height(14.dp))
        Grp { Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tx(t("How much to change"), 16f, Modifier.weight(1f)); Tx(t(name), 16f, c = Pal.t2) }
            Slide(level, 1, TIDY_LEVELS.size, 1, t("How much to change"), Modifier.padding(top = 2.dp).semantics { stateDescription = t(name) }) { put("tidyLevel", it) }
            // The slider says all of this to a screen reader already.
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) { Tx(t("A little"), 13f, Modifier.weight(1f), c = Pal.t2); Tx(t("A lot"), 13f, c = Pal.t2) }
            Tx(t(help), 13.5f, Modifier.padding(top = 6.dp).heightIn(min = 54.dp), c = Pal.t2)
        } }
        Gh(t("Each page")); Grp {
            val top = g.rows; Limit(t("Most icon rows"), Store.int("tidyRows"), top, t("As many as fit"), t("The rest goes on to another page. Widgets and large folders don't count.")) { put("tidyRows", it) }
            Line(); Limit(t("Most widgets"), if (Store.on("tidyWidgets")) 0 else Store.int("tidyWids"), 5, t("No limit"), t("The others go on to another page.")) { if (it > 0) put("tidyWidgets", false); put("tidyWids", it) }
            if (Store.on("free")) { Line(); val at = Store.str("tidyGather"); Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) { Tx(t("Icons gather"), 16f, Modifier.padding(bottom = 9.dp)); Seg(listOf("Automatic", "Top", "Bottom"), at) { put("tidyGather", it) }
                if (at == "Bottom") Tx(if (level < 4) t("Icons move down where a page has room. From Thorough on, the ones you use most also go lowest.") else t("The apps you use most go lowest, close to your thumb. Sorting by color or name keeps its own order."), 13.5f, Modifier.padding(top = 8.dp), c = Pal.t2) } }
        }
        Gh(t("What to do")); Grp { TIDY_DO.forEachIndexed { i, d -> if (i > 0) Line(); Tick(t(d.label), if (d.help.isEmpty()) "" else t(d.help), Store.on(d.id)) { put(d.id, it) } } }
        Spacer(Modifier.height(14.dp)); Grp { NavRow(t("More options"), t("App groups, and what stays where it is"), "sliders-horizontal") { L.go("tidymore") } }
    } }
    Column(Modifier.widthIn(max = 712.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(16.dp, 8.dp, 16.dp, (L.inB + 12).dp), Arrangement.spacedBy(8.dp)) {
        Tx(words, 14f, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, c = Pal.t2, align = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { if (L.tidied != null) Soft(t("Undo last tidy up"), Modifier.weight(1f).heightIn(min = 50.dp)) { L.tidyBack() }; Big(t("Tidy up"), Modifier.weight(1f), on = x?.plan?.any == true) { L.tidyUp() } }
    }
}

@Composable private fun Empty(glyph: String, title: String, text: String) = Column(Modifier.fillMaxWidth().padding(30.dp, 60.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { Gl(glyph, 38.dp, Pal.acc); Tx(title, 20f, w = 700, align = TextAlign.Center); Tx(text, 15f, c = Pal.t2, align = TextAlign.Center) }

/** Every page, drawn small. Things glide between where they are and where they would go. */
@Composable private fun Pages(x: Shown?, after: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val g = L.geo.grid; val W = maxWidth.value; val cw = min(30f, W * .4f / g.cols); val ch = cw * 1.12f; val pw = cw * g.cols + 14; val ph = ch * g.rows + 14; val sc = rememberScrollState(); val den = L.den
    if (x == null) return@BoxWithConstraints Spacer(Modifier.height((ph + 12).dp))
    val many = maxOf(x.now.size, x.plan.pages.size); val now = x.now.size; val then = x.plan.pages.size; val wall = remember(Walls.names()) { Walls.thumbNow() }
    val (a, b) = remember(x) {
        fun spots(l: List<List<Cell>>) = HashMap<String, Pair<Cell, Spot>>().also { m -> l.forEachIndexed { p, q -> for (c in q) m[c.item.id] = c to Spot(p, c.c, c.r, false) } }
        val a = spots(x.now); val b = spots(x.plan.pages)
        for ((id, v) in a.toMap()) if (id !in b) b[id] = v.first to (x.plan.joined[id]?.let { b[it] }?.second ?: v.second).copy(hide = true)
        for ((id, v) in b.toMap()) if (id !in a) a[id] = v.first to v.second.copy(hide = true); a to b
    }
    // Only what is close to the part you see is there at all, because a full phone has hundreds of icons.
    val from by remember(pw) { derivedStateOf { (sc.value / den / (pw + 10)).toInt() } }; val see = from - 1..from + (W / (pw + 10)).toInt() + 2
    val say = t("%s pages now, %s after", x.plan.before, x.plan.after)
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = say }.horizontalScroll(sc).padding(14.dp, 12.dp, 14.dp, 0.dp)) { Box(Modifier.size((many * (pw + 10) - 10).dp, ph.dp)) {
        for (i in 0 until many) if (i in see) key(i) { Box(Modifier.offset((i * (pw + 10)).dp).size(pw.dp, ph.dp).alpha(if (i < if (after) then else now) 1f else .2f).clip(round(16)).background(Brush.verticalGradient(listOf(Color(0xff7f86c4), Color(0xfff3a7a0))))) { if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        for ((id, v) in if (after) b else a) { if (a.getValue(id).second.page !in see && b.getValue(id).second.page !in see) continue
            key(id) { val (c, s) = v; Mini(c, s.page * (pw + 10) + 7 + s.c * cw, 7 + s.r * ch, s.hide, cw, ch) } }
    } }
}

@Composable private fun Mini(c: Cell, x: Float, y: Float, hide: Boolean, cw: Float, ch: Float) {
    val sx = remember { UiSpring(x, .05f) }; val sy = remember { UiSpring(y, .05f) }; val a = remember { UiSpring(if (hide) 0f else 1f) }; val it = c.item
    LaunchedEffect(x, y, hide) { if (sx.to != x) sx.go(x, "reorder"); if (sy.to != y) sy.go(y, "reorder"); val k = if (hide) 0f else 1f; if (a.to != k) a.go(k, "reorder") }
    Box(Modifier.graphicsLayer { translationX = sx.x * density; translationY = sy.x * density; val k = a.x.coerceIn(0f, 1f); alpha = k; scaleX = .2f + .8f * k; scaleY = scaleX }.size((c.w * cw).dp, (if (it.isWidget || it.big) c.h * ch else cw).dp), Alignment.Center) {
        when {
            it.isApp -> AppIcon(it.app, cw * .82f, plain = true, shadow = false)
            it.isFolder -> FolderTile(it, if (it.big) c.w * cw - 4 else cw * .82f, if (it.big) c.h * ch - 4 else cw * .82f)
            else -> Box(Modifier.fillMaxSize().padding(2.dp).clip(round(7)).background(Color(0xff2b3150)), Alignment.Center) { val w = Widgets.BY[it.now]; val app = if (w == null) Widgets.provider(it.now)?.packageName?.let { p -> Apps.all.firstOrNull { a -> a.pkg == p }?.key } else null
                if (app != null) AppIcon(app, cw * .8f, plain = true, shadow = false) else Gl(w?.icon ?: "blocks", 16.dp, Color.White) }
        }
    }
}

/** A slider for the most there may be. All the way to the right is no limit, kept as 0. */
@Composable private fun Limit(name: String, now: Int, top: Int, none: String, help: String, set: (Int) -> Unit) = Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
    val v = if (now in 1 until top) now else top; val said = if (v == top) none else "$v"
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tx(name, 16f, Modifier.weight(1f)); Tx(said, 16f, c = Pal.t2) }
    Slide(v, 1, top, 1, name, Modifier.padding(top = 2.dp).semantics { stateDescription = said }) { set(if (it == top) 0 else it) }
    if (v < top) Tx(help, 13.5f, Modifier.padding(top = 6.dp), c = Pal.t2)
}

@Composable private fun Tick(label: String, help: String, on: Boolean, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().semantics(true) { toggleableState = if (on) ToggleableState.On else ToggleableState.Off }.tap(role = Role.Checkbox) { set(!on) }.heightIn(min = 54.dp).padding(16.dp, 9.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Tx(label, 16f); if (help.isNotEmpty()) Tx(help, 13.5f, c = Pal.t2) }
        Box(Modifier.size(26.dp).clip(round(8)).then(if (on) Modifier.background(Pal.acc) else Modifier.border(2.dp, Pal.t2.copy(alpha = .55f), round(8))), Alignment.Center) { if (on) Gl("check", 18.dp, Pal.onAcc, w = 3f) }
    }

// ---------- what apps are for ----------
private val SIGNS = mapOf("Social" to "message-circle", "Productivity" to "briefcase", "Entertainment" to "music", "Photos and video" to "image", "Games" to "gamepad-2", "Utilities" to "wrench", "IT tools" to "server", "Travel" to "map",
    "Health and fitness" to "activity", "Books and news" to "book-open", "Information" to "info", "Finance" to "wallet", "Shopping" to "tag", "Work" to "briefcase", "" to "circle-help")

/** Every app in its group. Tap one, then where it belongs. */
@Composable fun ColumnScope.GroupsPage() {
    val apps = L.visible(); val names = L.groupNames(); var held by remember { mutableStateOf<String?>(null) }; val app = apps.firstOrNull { it.key == held }; val fm = LocalFocusManager.current
    val by = apps.sortedBy { L.nameOf(it.key).lowercase() }.groupBy { L.groupOf(it) }; val shown = (listOf("") + names).filter { it in by }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
        val W = min(maxWidth.value, 712f) - 32; val cols = max(3, ((W - 12) / 82f).toInt()); val r = (panel * .75f).dp
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, (L.inB + 30).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item { Note(t("Tap an app to move it to another group."), Modifier.width(W.dp).padding(6.dp, 4.dp)) }
            for (g in shown) { val l = by.getValue(g); val rows = l.chunked(cols)
                item("g:$g") { Row(Modifier.width(W.dp).padding(start = 14.dp, top = 18.dp, bottom = 8.dp).semantics(true) { heading() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Gl(SIGNS[g] ?: "tag", 17.dp, Pal.t2); Tx(if (g.isEmpty()) t("Not in a group") else t(g), 14.5f, w = 600, c = Pal.t2); Tx("${l.size}", 14.5f, c = Pal.t2) } }
                itemsIndexed(rows, { i, _ -> "$g:$i" }) { i, row -> val top = if (i == 0) r else 0.dp; val end = if (i == rows.lastIndex) r else 0.dp
                    Row(Modifier.width(W.dp).clip(RoundedCornerShape(top, top, end, end)).background(Pal.p).padding(6.dp, if (i == 0) 8.dp else 0.dp, 6.dp, if (i == rows.lastIndex) 8.dp else 0.dp)) {
                        for (a in row) key(a.key) { val on = a.key == held
                            Column(Modifier.weight(1f).clip(round(16)).background(if (on) Pal.acc.copy(alpha = .22f) else Color.Transparent).semantics(true) { selected = on }.tap { held = if (on) null else a.key }.padding(3.dp, 8.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { AppIcon(a.key, 48f, plain = true, shadow = false); Tx(L.nameOf(a.key), 12f, align = TextAlign.Center, lines = 1) } }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } }
        }
    }
    if (app != null) { var new by remember(app.key) { mutableStateOf<String?>(null) }; val now = L.groupOf(app); fun put(g: String) { fm.clearFocus(); held = null; L.putInGroup(app, g) }
        // A name that is there already means that group. The first two and "Other" sort themselves.
        fun named(s: String) { val n = s.trim(); val k = names.firstOrNull { it.equals(n, true) || t(it).equals(n, true) }; when { n.isEmpty() -> {}; k != null -> put(k); CATEGORIES.any { it.equals(n, true) || t(it).equals(n, true) } -> L.toast(t("That name is taken. Choose another one.")); else -> put(n) } }
        Column(Modifier.widthIn(max = 712.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(16.dp, 10.dp, 16.dp, (L.inB + 12).dp), Arrangement.spacedBy(9.dp)) {
            Tx(if (new == null) t("Move %s to", L.nameOf(app.key)) else t("Name the new group"), 15.5f, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 600)
            val typed = new; if (typed != null) Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { val fr = remember { FocusRequester() }; LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                Field(typed, { new = it.take(24) }, t("Name of the new group"), Modifier.weight(1f).focusRequester(fr), done = { named(typed) }); Soft(t("Add")) { named(typed) } }
            else Box(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) { Chips(names + "" + "+", now, bg = Pal.p, name = { if (it.isEmpty()) t("No group") else if (it == "+") t("New group") else t(it) }) { if (it == "+") new = "" else put(it) } }
        }
    }
}
