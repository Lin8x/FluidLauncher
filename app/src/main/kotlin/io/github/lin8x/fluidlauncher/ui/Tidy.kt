package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.withContext
import kotlin.math.min

private val L = Launcher

/** What a tidy up would do: the pages now, and the plan. */
private class Shown(val now: List<List<Cell>>, val plan: TidyPlan)
/** Where something is in the small picture of all pages. [hide] when it isn't there yet, or went into a folder. */
private data class Spot(val page: Int, val c: Int, val r: Int, val hide: Boolean)

@Composable fun ColumnScope.TidyPage(at: String?) {
    val rev = Store.rev; val apps = Apps.all; val g = L.geo.grid; var after by remember { mutableStateOf(true) }; var cur by remember { mutableStateOf<Shown?>(null) }
    if (Store.on("lockLayout")) return Empty("lock", t("The layout is locked"), t("Unlock it in Home screen to tidy up."))
    if (L.home.pages.none { !it.hide && it.items.isNotEmpty() }) return Empty("wand-sparkles", t("Nothing to tidy up yet"), t("Put some apps on your home screen first."))
    val rows = section("tidy").rows; val set = rows.map { Store.get(it.id) }
    LaunchedEffect(rev, apps, g.cols, g.rows, set) { val (now, work) = L.tidy(); cur = Shown(now, withContext(Icons.pool) { work() }) }
    val x = cur; val words = x?.let { L.tidyWords(it.plan) }.orEmpty(); val level = Store.int("tidyLevel"); val (name, help) = TIDY_LEVELS[level - 1]
    fun put(k: String, v: Any) { after = true; All.put(k, v) }
    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.TopCenter) { Column(Modifier.widthIn(max = 712.dp).fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 18.dp)) {
        Grp { Pages(x, after); Seg(listOf(false, true), after, Modifier.padding(14.dp, 10.dp, 14.dp, 12.dp), { if (it) t("Tidied up") else t("Now") }) { after = it } }
        Spacer(Modifier.height(14.dp))
        Grp { Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tx(t("How much may change"), 16f, Modifier.weight(1f)); Tx(t(name), 16f, c = Pal.t2) }
            Slide(level, 1, TIDY_LEVELS.size, 1, t("How much may change"), Modifier.padding(top = 2.dp).semantics { stateDescription = t(name) }) { put("tidyLevel", it) }
            // The slider says all of this to a screen reader already.
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { }) { TIDY_LEVELS.forEachIndexed { i, (s, _) -> val on = i + 1 == level
                Box(Modifier.weight(1f).heightIn(min = 36.dp).clip(round(10)).tap { put("tidyLevel", i + 1) }.padding(1.dp, 5.dp), Alignment.TopCenter) { Tx(t(s), 12f, w = if (on) 700 else 500, c = if (on) Pal.acc else Pal.t2, align = TextAlign.Center, lines = 2) } } }
            Tx(t(help), 13.5f, Modifier.padding(top = 4.dp).heightIn(min = 54.dp), c = Pal.t2)
        } }
        Gh(t("Style")); val style = Store.str("tidyStyle")
        Tiles(TIDY_STYLES.entries.toList(), 138f, gap = 10f) { (k, s), _ -> val on = k == style
            Column(Modifier.fillMaxWidth().heightIn(min = 176.dp).clip(round(22)).background(Pal.p).then(if (on) Modifier.border(3.dp, Pal.acc, round(22)) else Modifier).semantics(true) { selected = on }.tap(role = Role.RadioButton) { put("tidyStyle", k) }.padding(12.dp), Arrangement.spacedBy(2.dp)) {
                Face(k); Tx(t(k), 15f, Modifier.padding(top = 5.dp), 600); Tx(t(s), 12.5f, c = Pal.t2) } }
        Gh(t("Details")); Cards(rows.drop(2), All, at)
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
    val many = maxOf(x.now.size, x.plan.pages.size); val now = x.now.size; val then = x.plan.pages.size; val wall = remember(Store.str("wallpaper")) { Walls.thumb(Store.str("wallpaper")) }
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

// ---------- the small drawings on the styles ----------
private val FACE = mapOf("Like now" to "aaba faab bb..", "By type" to "aaaa bbbc cc..", "Folders" to "ffff abc. ....", "Most used" to "5544 3322 11..", "Calm first page" to ".... .... abca", "By color" to "royg tuvp ....", "A to Z" to "ABCD EFGH IJ..")
private val DOTS = mapOf('a' to 0xff2f86f6, 'b' to 0xff35c26b, 'c' to 0xffff9f2e, 'r' to 0xffe2453c, 'o' to 0xfff07c22, 'y' to 0xfff2b91f, 'g' to 0xff3f9d4f, 't' to 0xff1f9a8d, 'u' to 0xff2f7fe0, 'v' to 0xff4a49c4, 'p' to 0xffa645c9)
@Composable private fun Face(k: String) = Column(Modifier.fillMaxWidth().clip(round(14)).background(Pal.fill).padding(9.dp).clearAndSetSemantics { }, Arrangement.spacedBy(5.dp)) {
    for (r in FACE.getValue(k).split(' ')) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { for (c in r) {
        val m = Modifier.weight(1f).aspectRatio(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(32))
        when { c == '.' -> Spacer(m); c == 'f' -> Column(m.background(Pal.t2.copy(alpha = .35f)).padding(3.dp), Arrangement.spacedBy(2.dp)) { repeat(2) { Row(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { repeat(2) { Box(Modifier.weight(1f).fillMaxHeight().clip(round(2)).background(Pal.acc)) } } } }
            c.isDigit() -> Box(m.background(Pal.acc.copy(alpha = .1f + .18f * (c - '0')))); c.isUpperCase() -> Box(m.background(Pal.t2), Alignment.Center) { Tx(c.toString(), 10f, w = 700, c = Pal.p, scale = false) }
            else -> Box(m.background(Color(DOTS.getValue(c)))) }
    } }
}
