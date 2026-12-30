package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

private val CORNERS = listOf("radius", "smooth", "rTL", "rTR", "rBR", "rBL", "eachCorner")
const val SAME = "Same as others"
const val ADD_PACK = "Add your own"

/** Where a row reads and writes: the whole launcher, or one app that falls back to it. */
abstract class Src {
    abstract fun get(k: String): Any
    abstract fun write(k: String, v: Any)
    abstract fun own(r: Row): Boolean
    abstract fun reset(r: Row)
    val g: Get = { get(it) }
    /** Moving a corner slider means you want your own corners. */
    fun put(k: String, v: Any) { if (k in CORNERS && get("shape") != "Custom corners") write("shape", "Custom corners"); write(k, v) }
}

object All : Src() {
    override fun get(k: String) = Store.get(k)
    override fun write(k: String, v: Any) { val was = get(k); if (was == v) return; Launcher.set(k, v); wants(k, v, was) }
    override fun own(r: Row) = r.stored && r.id in Store.set
    override fun reset(r: Row) = Launcher.set(r.id, r.def!!)

    /** Turning something on that can't work yet asks there and then. A refusal puts it back. */
    private fun wants(k: String, v: Any, was: Any) {
        val (l, title) = when {
            k == "badges" && v != "Off" -> listOf(Perms.NOTIF) to t("Show badges?")
            k == "decoyNotif" && v == true -> listOf(Perms.NOTIF) to t("Hide notifications in decoy mode?")
            k == "sPeople" && v == true -> listOf(Perms.CONTACTS) to t("Find people in search?")
            k == "lockReach" && v == "Anywhere" -> listOf(Perms.USAGE, Perms.OVERLAY) to t("Lock apps everywhere?")
            v == "Lock the phone" -> listOf(Perms.ACCESS) to t("Lock the phone with a gesture?")
            else -> return
        }
        Launcher.act?.need(l, title, no = { Launcher.set(k, was); Launcher.toast(t("Not allowed, so it stays as it was")) }) { if (k == "sPeople") People.load() }
    }
}

class One(val app: String) : Src() {
    private val mine get() = Launcher.custom(app)
    override fun get(k: String): Any = mine[k] ?: when (k) { "pack", "up", "anim" -> SAME; "noLabel", "noBadge" -> false; "size" -> 100; else -> Store.get(k) }
    override fun write(k: String, v: Any) = Launcher.change(app, k, v.takeIf { it != SAME && it != false || k !in listOf("pack", "up", "anim", "noLabel", "noBadge") })
    override fun own(r: Row) = r.id in mine
    override fun reset(r: Row) = Launcher.change(app, r.id, null)
}

// ---------- groups and plain rows ----------
@Composable fun Gh(s: String, first: Boolean = false) = Tx(s, 14.5f, Modifier.padding(start = 16.dp, top = if (first) 2.dp else 20.dp, bottom = 8.dp).semantics { heading() }, 600, Pal.t2)
@Composable fun Note(s: String, m: Modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp), align: TextAlign = TextAlign.Start) = Tx(s, 13.5f, m, c = Pal.t2, align = align)
@Composable fun Grp(m: Modifier = Modifier, f: @Composable ColumnScope.() -> Unit) = Column(m.fillMaxWidth().clip(round((panel * .75f).roundToInt())).background(Pal.p), content = f)
@Composable fun Line(start: Dp = 16.dp) { val c = Pal.ln; Box(Modifier.fillMaxWidth().padding(start = start).height(.7.dp).background(c)) }

/** A picture, a name with a line under it, and something at the end. */
@Composable fun NavRow(label: String, sub: String = "", glyph: String? = null, app: String? = null, on: Boolean = false, end: String? = "chevron-right", words: String? = null, good: Boolean = false, one: Boolean = false, m: Modifier = Modifier, f: () -> Unit) =
    Row(m.fillMaxWidth().background(if (on) Pal.fill else Color.Transparent).tap(f = f).heightIn(min = 54.dp).padding(16.dp, 9.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        if (glyph != null) Box(Modifier.width(28.dp), Alignment.Center) { Gl(glyph, 23.dp, Pal.acc) }; if (app != null) AppIcon(app, 38f, plain = true, shadow = false)
        Column(Modifier.weight(1f)) { Tx(label, 16f); if (sub.isNotEmpty()) Tx(sub, 13.5f, c = Pal.t2, lines = if (one) 1 else 9) }
        if (words != null) Tx(words, 14.5f, c = if (good) Pal.good else Pal.t2, w = if (good) 600 else 400) else if (end != null) Gl(end, 17.dp, if (end == "check") Pal.acc else Pal.t2.copy(alpha = .7f))
    }

@Composable fun ToggleRow(label: String, help: String, on: Boolean, app: String? = null, mark: @Composable (() -> Unit)? = null, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().semantics(true) { toggleableState = if (on) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }.tap(role = Role.Switch) { set(!on) }.heightIn(min = 54.dp).padding(16.dp, 9.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        if (app != null) AppIcon(app, 38f, plain = true, shadow = false)
        Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { Tx(label, 16f, Modifier.weight(1f, false)); mark?.invoke() }; if (help.isNotEmpty()) Tx(help, 13.5f, c = Pal.t2) }
        Switch(on)
    }

/** As many columns as fit, each at least [least] wide. */
@Composable fun <T> Tiles(l: List<T>, least: Float, m: Modifier = Modifier, gap: Float = 6f, f: @Composable (T, Float) -> Unit) = BoxWithConstraints(m.fillMaxWidth()) {
    val w = maxWidth.value; val n = max(1, floor((w + gap) / (least + gap)).toInt()); val each = (w - gap * (n - 1)) / n
    Column(verticalArrangement = Arrangement.spacedBy(gap.dp)) { for (r in l.chunked(n)) Row(horizontalArrangement = Arrangement.spacedBy(gap.dp)) { for (x in r) Box(Modifier.width((each - .01f).dp)) { f(x, each) } } }
}

fun optName(v: Any): String { val s = v.toString(); return if (s.startsWith("Open ") && ('/' in s || '|' in s)) t("Open %s", Launcher.nameOf(s.drop(5))) else if (s.startsWith("p:") || s.startsWith("o:")) IconPacks.nameOf(s) else t(s) }

// ---------- choosing from a long list ----------
class Choices(val title: String, val opts: List<Any>, val on: Any?, val apps: Boolean = false, val pick: (Any) -> Unit)
object Chooser { var now by mutableStateOf<Choices?>(null) }

@Composable fun ChooserView() {
    val c = Chooser.now ?: return; val p = rememberIn("sheet"); var q by remember(c) { mutableStateOf("") }; val L = Launcher
    val apps = remember(c, Apps.all) { if (c.apps) L.visible().sortedBy { L.nameOf(it.key).lowercase() }.map { "Open " + it.key } else emptyList() }
    val list = remember(c, q, apps) { (c.opts + apps).filter { q.isBlank() || optName(it).contains(q.trim(), true) } }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = .36f * p.x.coerceIn(0f, 1f)) }.block()) {
        Box(Modifier.fillMaxSize().semantics { contentDescription = t("Close"); role = Role.Button }.tap(fill = Color.Transparent) { Chooser.now = null })
        Column(Modifier.align(Alignment.BottomCenter).imePadding().padding(8.dp, (L.inT + 8).dp, 8.dp, (L.inB + 8).dp).graphicsLayer { translationY = (1 - p.x) * size.height * .5f; alpha = p.x.coerceIn(0f, 1f) }.widthIn(max = 480.dp).heightIn(max = (L.H * .74f).dp).clip(round(panel)).background(Pal.p).block().padding(top = 16.dp).semantics { paneTitle = c.title }) {
            Tx(c.title, 19f, Modifier.padding(22.dp, 2.dp, 22.dp, 10.dp).semantics { heading() }, 700)
            if (c.apps || c.opts.size > 24) Field(q, { q = it }, t("Find an app or action"), Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), "search", Pal.fill, h = 44.dp)
            LazyColumn(Modifier.weight(1f, false).fillMaxWidth(), contentPadding = PaddingValues(8.dp, 0.dp, 8.dp, 14.dp)) {
                itemsIndexed(list) { i, o ->
                    if (c.apps && o == apps.firstOrNull() || c.apps && i == list.indexOfFirst { it in apps }) Tx(t("Open an app"), 14f, Modifier.padding(14.dp, 14.dp, 14.dp, 6.dp).semantics { heading() }, 600, Pal.t2)
                    val on = o == c.on; val s = o.toString(); val app = if (c.apps && s.startsWith("Open ")) s.drop(5).takeIf { it in Apps.by } else null
                    Row(Modifier.fillMaxWidth().clip(round(16)).semantics { selected = on }.tap(role = Role.RadioButton) { Chooser.now = null; c.pick(o) }.heightIn(min = 50.dp).padding(14.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (app != null) AppIcon(app, 32f, plain = true, shadow = false); Tx(if (app != null) L.nameOf(app) else optName(o), 16f, Modifier.weight(1f), if (on) 600 else 400); if (on) Gl("check", 19.dp, Pal.acc) }
                }
            }
        }
    }
}

// ---------- one row of the settings ----------
fun shown(r: Row, x: Src): String { val v = x.get(r.id); return if (r.id in listOf("cols", "rows", "libCols") && v == 0) t("Automatic") else when (r.unit) { "ms" -> "$v ms"; "hue" -> "$v°"; else -> "$v${r.unit}" } }

@Composable private fun Head(r: Row, x: Src, m: Modifier = Modifier) = Column(m) {
    Row(verticalAlignment = Alignment.CenterVertically) { Tx(t(r.label), 16f, Modifier.weight(1f, false)); if (x.own(r)) ResetMark(r, x) }; if (r.help.isNotEmpty()) Tx(t(r.help), 13.5f, c = Pal.t2)
}
@Composable private fun ResetMark(r: Row, x: Src) = Box(Modifier.padding(start = 2.dp).size(40.dp, 28.dp).clip(round(14)).semantics { contentDescription = t("Reset %s", t(r.label)) }.tap { x.reset(r) }, Alignment.Center) { Gl("rotate-ccw", 15.dp, Pal.acc) }

private val SWATCHES = listOf("#ffffff", "#17181c", "#8b909a", "#e2453c", "#f07c22", "#f2b91f", "#3f9d4f", "#1f7a6d", "#2f7fe0", "#4a49c4", "#8b45c9", "#d8488f")
private fun hslOf(s: String): IntArray { val c = hex(s); val r = (c shr 16 and 255) / 255f; val g = (c shr 8 and 255) / 255f; val b = (c and 255) / 255f; val a = maxOf(r, g, b); val i = minOf(r, g, b); val l = (a + i) / 2; val d = a - i
    val h = if (d == 0f) 0f else when (a) { r -> ((g - b) / d + 6) % 6; g -> (b - r) / d + 2; else -> (r - g) / d + 4 }; return intArrayOf((h * 60).roundToInt() % 360, if (d == 0f) 0 else (d / (1 - kotlin.math.abs(2 * l - 1)) * 100).roundToInt().coerceIn(0, 100), (l * 100).roundToInt()) }
fun hexOf(c: Int) = "#%06x".format(c and 0xffffff)

/** One color out of a dozen, or any other with three sliders. */
@Composable fun ColorPick(label: String, v: String, set: (String) -> Unit) {
    var any by remember { mutableStateOf(false) }; var hsl by remember { mutableStateOf(hslOf(v)) }; LaunchedEffect(v) { if (hexOf(hsl(hsl[0], hsl[1], hsl[2])) != v.lowercase()) hsl = hslOf(v) }; val now = v.lowercase()
    Tiles(SWATCHES + "", 40f, Modifier.padding(top = 10.dp)) { c, _ ->
        val on = if (c.isEmpty()) now !in SWATCHES || any else c == now && !any
        Box(Modifier.fillMaxWidth().height(40.dp).then(if (on) Modifier.border(2.5.dp, Pal.acc, round(14)).padding(4.5.dp) else Modifier).clip(round(12)).background(if (c.isEmpty()) v.col else c.col).border(1.dp, Pal.ln, round(12)).semantics { contentDescription = if (c.isEmpty()) t("%s, any color", label) else c; selected = on }.tap(role = Role.RadioButton) { if (c.isEmpty()) any = !any else { any = false; set(c) } }, Alignment.Center) {
            if (c.isEmpty()) Gl("pipette", 19.dp, if (lum(hex(v)) > .6f) Color.Black else Color.White)
        }
    }
    if (any) Column(Modifier.padding(top = 8.dp)) {
        fun put(i: Int, n: Int) { hsl = hsl.copyOf().also { it[i] = n }; set(hexOf(hsl(hsl[0], hsl[1], hsl[2]))) }
        Slide(hsl[0], 0, 359, 1, t("Hue"), hue = true) { put(0, it) }; Tx(t("Strength"), 13.5f, c = Pal.t2); Slide(hsl[1], 0, 100, 1, t("Strength")) { put(1, it) }; Tx(t("Lightness"), 13.5f, c = Pal.t2); Slide(hsl[2], 0, 100, 1, t("Lightness")) { put(2, it) }
        Tx(now, 13.5f, Modifier.align(Alignment.CenterHorizontally), c = Pal.t2)
    }
}

@Composable fun PathPic(d: String, size: Dp, c: Color, m: Modifier = Modifier) { val p = remember(d) { PathParser().parsePathString(d).toPath() }; Box(m.size(size).drawBehind { scale(this.size.width / 100, Offset.Zero) { drawPath(p, c) } }) }

@Composable fun RowView(r: Row, x: Src, at: Boolean = false) {
    val bring = remember { BringIntoViewRequester() }; var lit by remember { mutableStateOf(at) }; LaunchedEffect(at) { if (at) { delay(260); runCatching { bring.bringIntoView() }; delay(1500); lit = false } }
    val col = Modifier.fillMaxWidth().padding(16.dp, 12.dp); val glow = Pal.acc.copy(alpha = .2f)
    Box(Modifier.fillMaxWidth().bringIntoViewRequester(bring).background(if (lit) glow else Color.Transparent)) {
        when (r.kind) {
            Kind.TOGGLE -> ToggleRow(t(r.label), t(r.help), x.get(r.id) == true, mark = if (x.own(r)) ({ ResetMark(r, x) }) else null) { x.put(r.id, it) }
            Kind.SLIDER -> Column(col) {
                val v = x.get(r.id) as Int; fun set(n: Int) = x.put(r.id, n.coerceIn(r.min, r.max))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Head(r, x, Modifier.weight(1f)); if (r.unit == "hue") Box(Modifier.size(22.dp).clip(round(11)).background(Color(hsl(v, 85, 50)))) else Tx(shown(r, x), 16f, c = Pal.t2) }
                Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    IconBtn("minus", t("%s, less", t(r.label)), Modifier.offset((-8).dp), Pal.acc, size = 40.dp, gl = 19.dp) { set(v - r.step) }
                    Slide(v, r.min, r.max, r.step, t(r.label), Modifier.weight(1f), r.unit == "hue") { set(it) }
                    IconBtn("plus", t("%s, more", t(r.label)), Modifier.offset(8.dp), Pal.acc, size = 40.dp, gl = 19.dp) { set(v + r.step) }
                }
            }
            Kind.CHOICE -> {
                val v = x.get(r.id); val opts = if (r.id == "pack") r.opts + IconPacks.list.map { it.id } + if (x === All) listOf(ADD_PACK) else emptyList() else r.opts
                if (opts.size <= 4 && !r.menu && opts.sumOf { t(it.toString()).length } < 27) Column(col) { Head(r, x); Spacer(Modifier.height(10.dp)); Seg(opts, v) { x.put(r.id, it) } }
                else {
                    val open = { Chooser.now = Choices(t(r.label), opts, v, r.opts === ACTS || r.opts === SIDE_ACTS || r.id == "up") { if (it == ADD_PACK) Launcher.go("packs") else x.put(r.id, it) } }
                    Row(Modifier.fillMaxWidth().tap(role = Role.DropdownList, f = open).heightIn(min = 54.dp).padding(16.dp, 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Head(r, x, Modifier.weight(1f)); Row(Modifier.widthIn(max = (Launcher.W * .46f).coerceAtMost(260f).dp).heightIn(min = 40.dp).clip(round(12)).background(Pal.fill).padding(11.dp, 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Tx(optName(v), 15f, Modifier.weight(1f, false), lines = 2); Gl("chevrons-up-down", 14.dp, Pal.t2) }
                    }
                }
            }
            Kind.COLOR -> Column(col) { Head(r, x); ColorPick(t(r.label), x.get(r.id) as String) { x.put(r.id, it) } }
            // Each choice is shown on real icons, over your wallpaper, because some of them let it through.
            Kind.FACES -> Column(col) { val v = x.get(r.id); Head(r, x); val one = (x as? One)?.app; val apps = sampleApps().take(4); val wall = Walls.pic
                Tiles(r.opts.map { it as String }, 88f, Modifier.padding(top = 10.dp), 10f) { o, w -> val on = o == v; val ic = if (one != null) w * .56f else w * .33f
                    fun look(k: String) = Icons.look(k, if (one != null) Launcher.custom(one) + (r.id to o) else null, { id -> if (id == r.id) o else Store.get(id) })
                    Column(Modifier.semantics(true) { selected = on }.tap(role = Role.RadioButton, fill = Color.Transparent) { x.put(r.id, o) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.size(w.dp).then(if (on) Modifier.border(3.dp, Pal.acc, round(22)).padding(5.dp) else Modifier).clip(round(18)).background(Color(0xff404858)), Alignment.Center) { if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            if (one != null) IconOf(look(one), ic) else Column(verticalArrangement = Arrangement.spacedBy((w * .07f).dp)) { for (q in apps.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy((w * .07f).dp)) { for (a in q) key(a.key) { IconOf(look(a.key), ic) } } } }
                        Tx(t(o), 13f, w = if (on) 600 else 400, align = TextAlign.Center, lines = 2) } } }
            Kind.SHAPES -> Column(col) { val v = x.get(r.id); Tiles(r.opts.map { it as String }, 66f, gap = 4f) { o, _ -> val on = o == v
                Column(Modifier.fillMaxWidth().clip(round(16)).background(if (on) Pal.fill else Color.Transparent).semantics(true) { selected = on }.tap(role = Role.RadioButton) { x.put(r.id, o) }.padding(2.dp, 9.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                    PathPic(if (o == "Custom corners") shapePath { k -> if (k == "shape") "Custom corners" else x.get(k) } else SHAPES.getValue(o), 40.dp, if (on) Pal.acc else Pal.t2); Tx(if (o == "Custom corners") t("Your corners") else t(o), 12f, w = if (on) 600 else 400, lines = 1) } } }
            Kind.WALLS -> Column(col) { val v = x.get(r.id); Head(r, x); Tiles(r.opts.map { it as String }, 74f, Modifier.padding(top = 10.dp), 12f) { o, w -> val on = o == v; val h = w / .55f
                val pick = { if (o == "Your photo") Launcher.act?.pickPhoto("wall.webp", 2600) { Store.remember("photoN", System.currentTimeMillis().toString()); Launcher.set("wallpaper", o) } else x.put(r.id, o); Unit }
                Column(Modifier.semantics(true) { selected = on }.tap(role = Role.RadioButton, fill = Color.Transparent, f = pick), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                    Box(Modifier.size(w.dp, h.dp).then(if (on) Modifier.border(3.dp, Pal.acc, round(19)).padding(5.dp) else Modifier).clip(round(16)).background(Pal.fill), Alignment.Center) {
                        when { o == "Phone's own" -> Gl("smartphone", 26.dp, Pal.t2); o == "Your photo" && !Walls.photo.exists() -> Gl("plus", 26.dp, Pal.t2); else -> Image(remember(o, Store.str("wA"), Store.str("wB"), Store.memo["photoN"]) { Walls.thumb(o) }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
                    Tx(t(o), 12f, align = TextAlign.Center, w = if (on) 600 else 400) } } }
            Kind.BADGES -> Column(col) { val v = x.get(r.id); Head(r, x); val app = Launcher.dock.firstOrNull { it.isApp }?.app ?: Apps.all.firstOrNull()?.key ?: ""
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { for (o in r.opts) { val on = o == v
                    Column(Modifier.weight(1f).clip(round(16)).background(Pal.fill).then(if (on) Modifier.border(2.5.dp, Pal.acc, round(16)) else Modifier).semantics(true) { selected = on }.tap(role = Role.RadioButton) { x.put(r.id, o) }.padding(4.dp, 16.dp, 4.dp, 10.dp), Arrangement.spacedBy(9.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.size(46.dp)) { AppIcon(app, 46f, plain = true); Badge(3, 46f, mode = o as String) }; Tx(t(o as String), 14f, w = 600) } } } }
            Kind.LINK -> NavRow(t(r.label), t(r.help), r.icon) { Launcher.go(r.id) }
            Kind.DO -> NavRow(t(r.label), t(r.help), r.icon, end = null) { doRow(r.id) }
            Kind.NOTE -> Column(col) { Tx(t(r.label), 16f); Tx(t(r.help), 13.5f, c = Pal.t2) }
            Kind.OWN -> Column(col) { if (r.label.isNotEmpty() && r.id != "about") { Tx(t(r.label), 16f); if (r.help.isNotEmpty()) Tx(t(r.help), 13.5f, c = Pal.t2) }; OwnRow(r.id) }
            Kind.HEAD -> {}
        }
    }
}

/** Rows in cards, one card for each heading. Rows that make no sense right now are left out. */
@Composable fun Cards(rows: List<Row>, x: Src, at: String? = null, first: Boolean = true) {
    val groups = ArrayList<Pair<String, ArrayList<Row>>>(); for (r in rows) { if (r.kind == Kind.HEAD) groups += r.label to ArrayList() else { if (groups.isEmpty()) groups += "" to ArrayList(); if (r.on?.invoke(x.g) != false && there(r)) groups.last().second += r } }
    groups.filter { it.second.isNotEmpty() }.forEachIndexed { i, (h, l) -> if (h.isNotEmpty()) Gh(t(h), i == 0 && first) else if (i > 0 || !first) Spacer(Modifier.height(14.dp)); Grp { l.forEachIndexed { j, r -> key(r.id.ifEmpty { r.label }) { if (j > 0) Line(); RowView(r, x, at != null && at == r.id) } } } }
}
/** Copies that a store keeps up to date have no update settings. */
fun there(r: Row) = r.id !in listOf("autoUpdate", "beta") || !(BuildConfig.STORE || Launcher.act?.let { Updates.managed(it) } == true)
