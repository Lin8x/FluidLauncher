package io.github.lin8x.fluidlauncher.ui

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.os.BatteryManager
import android.text.format.DateFormat
import android.widget.FrameLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The time and the battery. Both only change when the phone says so, so nothing has to keep checking. */
object Clock {
    var now by mutableStateOf(LocalDateTime.now()); private set
    var level by mutableIntStateOf(-1); private set
    var charging by mutableStateOf(false); private set
    private var on = false
    private val got = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_BATTERY_CHANGED) power(i) else now = LocalDateTime.now() } }
    private fun power(i: Intent) { val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1); level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / s; charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 }
    fun listen(ctx: Context, yes: Boolean) {
        if (yes == on) return; on = yes; val c = ctx.applicationContext
        if (yes) { now = LocalDateTime.now(); c.registerReceiver(got, IntentFilter().apply { for (a in listOf(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED, Intent.ACTION_BATTERY_CHANGED)) addAction(a) }) } else c.unregisterReceiver(got)
    }
    val loc: Locale get() = Locale.getDefault()
    fun time(d: LocalDateTime = now): String = d.format(DateTimeFormatter.ofPattern(if (Store.on("clock24")) "H:mm" else "h:mm", Locale.getDefault()))
    fun day(skeleton: String): String = now.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton), Locale.getDefault()))
}

/** The music widget's background: the colors of the cover, which flow into the next one when the song changes. */
@Composable private fun cover(): Brush {
    val c = Music.tones?.takeIf { Store.on("musicArt") && Music.title.isNotEmpty() } ?: (0xffb3305c.toInt() to 0xff5a1b52.toInt()); val ms = if (Theme.still) 0 else 90_000 / Store.int("speed").coerceAtLeast(10)
    val a by animateColorAsState(Color(c.first), tween(ms), label = "cover 1"); val b by animateColorAsState(Color(c.second), tween(ms), label = "cover 2")
    return Brush.linearGradient(listOf(a, b), Offset.Zero, Offset.Infinite)
}

/** The colors a widget is drawn with: its own, see-through, or tinted. */
class Coat(val bg: Brush, val t: Color, val t2: Color, val red: Color, val line: Boolean)
@Composable private fun coat(w: String): Coat {
    val glass = Store.int("widgetGlass") / 100f; val look = Store.str("look").let { if (it == "Automatic") "Default" else it }
    if (look == "Tinted") { val c = Color(hsl(Store.int("tintHue"), Store.int("tintSat"), 70)); return Coat(Brush.verticalGradient(listOf(Color(0xff2a2c31), Color(0xff101114))), c, c.copy(alpha = .75f), c, true) }
    if (glass > 0 || look == "Clear") { val p = Pal.pane(.36f - glass * .22f, want = 4.5f); val c = p.ink; return Coat(Brush.verticalGradient(listOf(p.fill.copy(alpha = min(1f, p.fill.alpha + .08f)), p.fill)), c, c.copy(alpha = .8f), c, true) }
    val dark = Theme.dark; fun lin(vararg l: Long) = Brush.linearGradient(l.map { Color(it) }, Offset.Zero, Offset.Infinite)
    val wt = Color.White
    return when (w) {
        "weather" -> Coat(if (dark) lin(0xff27306e, 0xff5b478f) else lin(0xff5468d8, 0xff8c7be0, 0xffe0a3b4), wt, wt.copy(alpha = .85f), wt, false)
        "clock" -> Coat(lin(0xff5b62d8, 0xff2b2a78), wt, wt, wt, false); "music" -> Coat(cover(), wt, wt.copy(alpha = .8f), wt, false)
        "photos" -> Coat(lin(0xffff9d76, 0xffffd9a0, 0xff9cc3bf), wt, wt.copy(alpha = .9f), wt, false)
        else -> Coat(SolidColor(Pal.p), Pal.t, Pal.t2, if (dark) Color(0xffff8a70) else Color(0xffc9472f), false)
    }
}

/** One widget, or a stack of them with the one that shows. Turning goes through the Widgets animation. */
@Composable fun WidgetStack(it: Item, w: Float, h: Float, live: Boolean) {
    Store.rev; val now = it.now; var old by remember { mutableStateOf<String?>(null) }; var last by remember { mutableStateOf(now) }; val p = remember { UiSpring(1f) }; var dir by remember { mutableIntStateOf(1) }
    if (last != now) { old = last; last = now; dir = if (Launcher.turned.first == it.id) Launcher.turned.second else 1; p.set(0f); SideEffect { p.go(1f, "widget") { old = null } } }
    val gap = Store.int("widgetGap"); val r = Store.int("widgetRadius"); val line = Store.int("widgetBorder"); val shade = if (Theme.plain) 0 else Store.int("widgetShadow"); val bare = now == "glance" && !Widgets.isSys(now)
    Box(Modifier.size(w.dp, h.dp)) {
        Box(Modifier.padding(gap.dp).fillMaxSize().graphicsLayer { shadowElevation = if (bare) 0f else shade * .16f * density; shape = round(r); clip = !bare }.clipToBoundsIf(old != null)) {
            val iw = w - gap * 2; val ih = h - gap * 2
            old?.let { o -> Box(Modifier.graphicsLayer { turn(p.x, false, dir) }) { Face(o, iw, ih, false) } }
            Box(Modifier.graphicsLayer { if (old != null) turn(p.x, true, dir) }) { Face(now, iw, ih, live && old == null) }
            if (line > 0 && !bare) Box(Modifier.fillMaxSize().border(line.dp, Color.White.copy(alpha = .9f), round(r)))
        }
        if (it.w.size > 1 && !bare) Column(Modifier.align(Alignment.CenterEnd).offset(9.dp), Arrangement.spacedBy(4.dp)) { it.w.forEachIndexed { i, _ -> val on = i == it.at; Box(Modifier.size(5.dp, if (on) 10.dp else 5.dp).clip(round(5)).background(Pal.onWall.copy(alpha = if (on) 1f else .45f))) } }
    }
}
private fun Modifier.clipToBoundsIf(on: Boolean) = if (on) this.graphicsLayer { clip = true } else this
private fun GraphicsLayerScope.turn(p: Float, new: Boolean, d: Int) {
    val q = if (new) 1 - p else p; val s = if (new) 1f else -1f; val k = sz("widget")
    when (st("widget")) { "Slide" -> translationY = s * d * q * size.height; "Flip" -> { rotationX = -s * 180 * q; cameraDistance = 600 * density / 72; alpha = if (q < .5f) 1f else 0f }; "Zoom" -> { scaleX = 1 + (if (new) .4f else -.3f) * k * q; scaleY = scaleX; alpha = (1 - q).coerceIn(0f, 1f) }
        "Cube" -> { translationY = s * d * q * size.height; rotationX = -s * d * 80 * q; cameraDistance = 600 * density / 72; transformOrigin = TransformOrigin(.5f, if ((d > 0) == new) 0f else 1f) }; else -> alpha = (1 - q).coerceIn(0f, 1f) }
}

@Composable fun Face(w: String, iw: Float, ih: Float, live: Boolean = true, size: String = if (iw > ih * 1.5f) "M" else if (iw > 230 && ih > 230) "L" else "S") {
    if (Widgets.isSys(w)) return SysFace(w, iw, ih, live)
    val c = coat(w); val k = min(iw, ih); val u = (k * .086f).coerceIn(9f, 15f) * Store.int("widgetText") / 100f * Ts.all.coerceIn(.85f, 1.35f); val pad = if (w == "glance" || w == "photos") 0f else (k * .085f).coerceIn(9f, 16f)
    Box(Modifier.size(iw.dp, ih.dp).then(if (w == "glance") Modifier else Modifier.background(c.bg)).then(if (c.line && w != "glance") Modifier.border(1.dp, Color.White.copy(alpha = .25f), round(Store.int("widgetRadius"))) else Modifier).padding(pad.dp)) {
        when (w) { "weather" -> WeatherFace(c, u, size, iw); "calendar" -> CalendarFace(c, u, size); "clock" -> ClockFace(c, live); "battery" -> BatteryFace(c, u); "photos" -> PhotoFace(c, u); "music" -> MusicFace(c, u, size, ih - pad * 2, live); "notes" -> NotesFace(c, u, size); "glance" -> GlanceFace(ih) }
    }
}
@Composable private fun W(s: String, z: Float, c: Color, w: Int = 400, m: Modifier = Modifier, lines: Int = 1, align: TextAlign = TextAlign.Start) = Tx(s, z, m, w, c, align, lines, scale = false)

@Composable private fun WeatherFace(c: Coat, u: Float, size: String, w: Float) {
    val ctx = LocalContext.current; val n = Weather.now; LaunchedEffect(Clock.now.hour, Perms.rev) { Weather.wanted(ctx) }
    Column(Modifier.fillMaxSize()) {
        W(Weather.shownPlace, u, c.t, 600); if (n == null) { Spacer(Modifier.weight(1f)); Gl("cloud", (u * 1.8f).dp, c.t); W(if (Weather.failed) t("No connection") else if (Weather.city == null && !Perms.has(ctx, Perms.LOCATION)) t("Tap to choose a city") else t("Getting the weather"), u, c.t, 500, lines = 2); return@Column }
        W(Weather.deg(n.temp), u * if (size == "M") 2.3f else 2.9f, c.t); Spacer(Modifier.weight(1f))
        if (size == "S") { Gl(n.icon, (u * 1.5f).dp, if (n.icon == "sun" && !c.line) Color(0xffffd84a) else c.t); W(Weather.words(n.code), u, c.t, 500); W(t("%s to %s today", Weather.deg(n.low), Weather.deg(n.high)), u, c.t, 500) }
        else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { n.hours.take(if (w > 220) 6 else 4).forEachIndexed { i, h -> Column(horizontalAlignment = Alignment.CenterHorizontally) { W(if (i == 0) t("Now") else if (Store.on("clock24")) "${h.hour}" else "${(h.hour + 11) % 12 + 1}", u * .9f, c.t2); Gl(h.icon, (u * 1.4f).dp, if (h.icon == "sun" && !c.line) Color(0xffffd84a) else c.t); W(Weather.deg(h.temp), u, c.t, 600) } } }
        if (size == "L") { Spacer(Modifier.weight(1f)); val lo = n.days.minOfOrNull { it.low } ?: 0.0; val hi = n.days.maxOfOrNull { it.high } ?: 1.0
            for (d in n.days.take(4)) Row(Modifier.fillMaxWidth().padding(vertical = (u * .35f).dp), verticalAlignment = Alignment.CenterVertically) {
                W(runCatching { LocalDate.parse(d.date).dayOfWeek.getDisplayName(DayStyle.SHORT, Clock.loc) }.getOrDefault(""), u * 1.1f, c.t, m = Modifier.weight(.24f)); W(Weather.deg(d.low), u * 1.1f, c.t2, m = Modifier.weight(.16f), align = TextAlign.End); Spacer(Modifier.width(8.dp))
                val a = ((d.low - lo) / max(1.0, hi - lo)).toFloat(); val b = ((d.high - lo) / max(1.0, hi - lo)).toFloat(); Box(Modifier.weight(.44f).height(5.dp).drawBehind { val r = CornerRadius(size0.height); drawRoundRect(Color.Black.copy(alpha = .18f), cornerRadius = r); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xff9be15d), Color(0xffffd84a))), Offset(this.size.width * a, 0f), Size(max(this.size.height, this.size.width * (b - a)), this.size.height), r) }); W(Weather.deg(d.high), u * 1.1f, c.t, 600, Modifier.weight(.16f), align = TextAlign.End)
            } }
    }
}
private val DrawScope.size0 get() = size

@Composable private fun CalendarFace(c: Coat, u: Float, size: String) {
    val d = Clock.now.toLocalDate(); val loc = Clock.loc
    @Composable fun Month(m: Modifier) { val first = d.withDayOfMonth(1); val start = WeekFields.of(loc).firstDayOfWeek; val lead = (first.dayOfWeek.value - start.value + 7) % 7; val n = d.lengthOfMonth()
        Column(m, Arrangement.SpaceEvenly) {
            Row { for (i in 0..6) W(DayOfWeek.of((start.value - 1 + i) % 7 + 1).getDisplayName(DayStyle.NARROW, loc), u * .85f, c.t2, 600, Modifier.weight(1f), align = TextAlign.Center) }
            for (row in 0..(lead + n - 1) / 7) Row { for (i in 0..6) { val k = row * 7 + i - lead + 1; Box(Modifier.weight(1f).drawBehind { if (k == d.dayOfMonth) drawCircle(if (c.line) c.t.copy(alpha = .3f) else Color(0xffe4553a), min(this.size.width, this.size.height * 1.25f) / 2) }, Alignment.Center) { if (k in 1..n) W("$k", u * if (size == "L") 1.05f else .88f, if (k == d.dayOfMonth && !c.line) Color.White else c.t, if (k == d.dayOfMonth) 700 else 400) } } }
        } }
    @Composable fun Day() { W(d.dayOfWeek.getDisplayName(DayStyle.FULL, loc), u, c.red, 700); W("${d.dayOfMonth}", u * 2.6f, c.t, 700) }
    when (size) { "S" -> Column(Modifier.fillMaxSize()) { Day(); Spacer(Modifier.weight(1f)); W(Clock.day("MMMM"), u * 1.05f, c.t, 600); W("${d.year}", u, c.t2) }
        "M" -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy((u * 1.2f).dp)) { Column(Modifier.weight(.36f).fillMaxHeight()) { Day(); Spacer(Modifier.weight(1f)); W(Clock.day("MMMM"), u, c.t2, 500) }; Month(Modifier.weight(.64f).fillMaxHeight()) }
        else -> Column(Modifier.fillMaxSize()) { Day(); Month(Modifier.fillMaxWidth().weight(1f)) } }
}

@Composable private fun ClockFace(c: Coat, live: Boolean) {
    val n = Clock.now; var sec by remember { mutableIntStateOf(LocalDateTime.now().second) }; val run = live && Launcher.front && !Theme.plain && Launcher.wins.isEmpty()
    LaunchedEffect(run) { while (run) { sec = LocalDateTime.now().second; delay(1000 - System.currentTimeMillis() % 1000) } }
    val dot = if (c.line) c.t else Color(0xffffcf5a)
    Box(Modifier.fillMaxSize().drawBehind {
        val s = min(size.width, size.height) / 100; val o = center; fun hand(deg: Float, len: Float, w: Float, col: Color, from: Float = 0f) = rotate(deg, o) { drawLine(col, Offset(o.x, o.y - from * s), Offset(o.x, o.y - len * s), w * s, StrokeCap.Round) }
        for (i in 0 until 12) hand(i * 30f, 43f, 3f, c.t.copy(alpha = if (i % 3 == 0) 1f else .5f), if (i % 3 == 0) 33f else 38f)
        hand((n.hour % 12 + n.minute / 60f) * 30, 20f, 6f, c.t); hand(n.minute * 6f, 31f, 4f, c.t); if (run) rotate(sec * 6f, o) { drawCircle(dot, 3 * s, Offset(o.x, o.y - 30 * s)) }; drawCircle(dot, 4 * s, o)
    })
}

@Composable private fun BatteryFace(c: Coat, u: Float) { val p = Clock.level.coerceAtLeast(0); val col = if (c.line) c.t else if (Clock.charging) Color(0xff3fb56f) else if (p < 20) Color(0xffe4553a) else if (p < 40) Color(0xfff0a030) else Color(0xff3fb56f)
    Column(Modifier.fillMaxSize()) { Row(verticalAlignment = Alignment.CenterVertically) { Gl("smartphone", (u * 1.6f).dp, c.t); Spacer(Modifier.width((u * .4f).dp)); if (Clock.charging) Gl("zap", (u * 1.3f).dp, col) }; W("$p%", u * 2.4f, c.t, 700); Spacer(Modifier.weight(1f)); W(if (Clock.charging) t("Charging") else t("This phone"), u, c.t2, 500); Spacer(Modifier.height((u * .5f).dp)); Box(Modifier.fillMaxWidth().height((u * .75f).dp).drawBehind { val r = CornerRadius(size.height / 2); drawRoundRect(col.copy(alpha = .26f), cornerRadius = r); drawRoundRect(col, size = Size(max(size.height, size.width * p / 100f), size.height), cornerRadius = r) }) }
}

@Composable private fun PhotoFace(c: Coat, u: Float) { val f = Store.memo[Widgets.mk("photo")]; var pic by remember(f) { mutableStateOf<ImageBitmap?>(null) }; LaunchedEffect(f) { if (f != null) pic = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(File(Pics.dir, f).path)?.asImageBitmap() } }
    val p = pic; if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else if (f == null) Column(Modifier.fillMaxSize().padding((u * 1.2f).dp), Arrangement.Bottom) { Gl("image", (u * 2f).dp, c.t); W(t("Tap to choose a photo"), u * 1.05f, c.t, 600, lines = 2) }
}

@Composable private fun MusicFace(c: Coat, u: Float, size: String, h: Float, live: Boolean) {
    val ok = Perms.has(LocalContext.current, Perms.NOTIF); val on = Music.title.isNotEmpty()
    @Composable fun Art(s: Float) { val a = Music.art; if (a != null) Image(a, null, Modifier.size(s.dp).clip(round((s * .18f).toInt())), contentScale = ContentScale.Crop) else Box(Modifier.size(s.dp).clip(round((s * .18f).toInt())).background(c.t.copy(alpha = .18f)), Alignment.Center) { Gl("music", (s * .5f).dp, c.t) } }
    @Composable fun Words(m: Modifier) = Column(m) { W(if (on) Music.title else if (ok) t("Nothing is playing") else t("Tap to open your music"), u * 1.05f, c.t, 650, lines = if (on) 1 else 2); if (Music.artist.isNotEmpty()) W(Music.artist, u, c.t2) }
    @Composable fun Keys() = Row { val s = (u * 2.8f).dp; if (size != "S") IconBtn("skip-back", t("Previous"), c = c.t, size = s, gl = (u * 1.5f).dp) { Touch.eat(); Music.back() }; IconBtn(if (Music.playing) "pause" else "play", if (Music.playing) t("Pause") else t("Play"), c = c.t, size = s, gl = (u * 1.7f).dp) { Touch.eat(); Music.toggle() }; if (size != "S") IconBtn("skip-forward", t("Next"), c = c.t, size = s, gl = (u * 1.5f).dp) { Touch.eat(); Music.next() } }
    if (size == "M") Row(Modifier.fillMaxSize(), Arrangement.spacedBy((u * 1.2f).dp), Alignment.CenterVertically) { Art(h); Column(Modifier.weight(1f)) { Words(Modifier); if (on && live) Keys() } }
    else Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Art(h * .48f); if (on && live && size == "S") Keys() }; Words(Modifier.fillMaxWidth()); if (on && live && size == "L") Keys() }
}

@Composable private fun NotesFace(c: Coat, u: Float, size: String) { val s = Store.memo[Widgets.mk("note")].orEmpty().trim(); val head = s.substringBefore('\n').trim()
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy((u * .45f).dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Gl("notebook-pen", (u * 1.3f).dp, if (c.line) c.t else Color(0xff8a62de)); Spacer(Modifier.width((u * .5f).dp)); W(head.ifEmpty { t("Notes") }, u * 1.1f, c.t, 700) }
        if (s.isEmpty()) W(t("Tap to write something down"), u, c.t2, lines = 3) else for (l in s.lines().drop(1).filter { it.isNotBlank() }.take(if (size == "L") 9 else 4)) W(l.trim(), u, c.t) } }

@Composable private fun GlanceFace(h: Float) {
    val c = labelColor(); val sh = labelShade(); val font = Store.str("glanceFont"); val k = Store.int("glanceSize") / 100f; val wt = Store.int("glanceWeight"); val al = when (Store.str("glanceAlign")) { "Center" -> TextAlign.Center; "Right" -> TextAlign.End; else -> TextAlign.Start }; val ctx = LocalContext.current; val d = Clock.now
    val date = Clock.day("EEEEMMMMd"); val n = Weather.now; if (Store.str("glance") == "Date and weather") LaunchedEffect(d.hour) { Weather.wanted(ctx) }
    val alarm = remember(d.minute) { runCatching { ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime }.getOrNull()?.takeIf { it - System.currentTimeMillis() < 86_400_000 }?.let { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it), java.time.ZoneId.systemDefault()) } }
    val (a, b) = when (Store.str("glance")) { "Greeting" -> t(if (d.hour < 12) "Good morning" else if (d.hour < 18) "Good afternoon" else "Good evening") to if (alarm != null) t("Next alarm at %s", Clock.time(alarm)) else date; "Date and weather" -> date to if (n != null) Weather.deg(n.temp) + ", " + Weather.words(n.code).lowercase() else Clock.time(); else -> Clock.time() to date }
    val big = Store.str("glance") == "Clock and date"
    Column(Modifier.fillMaxSize().padding(horizontal = 4.dp), Arrangement.Center) { Tx(a, min(if (big) 46f else 27f, h * if (big) .56f else .36f) * k, Modifier.fillMaxWidth(), wt, c, al, 1, font, false, sh); Tx(b, min(16f, h * .22f) * k, Modifier.fillMaxWidth(), 500, c, al, 1, font, false, sh) }
}

/** A widget of another app. While it is dragged or in a menu it is a picture, because a view can only be in one place. */
@Composable private fun SysFace(w: String, iw: Float, ih: Float, live: Boolean) {
    val i = remember(w, Widgets.rev) { Widgets.info(w) }
    if (i == null && !live) { val o = remember(w) { Widgets.find(w) }; if (o != null) { Box(Modifier.size(iw.dp, ih.dp)) { OfferPic(o, Modifier.fillMaxSize()) }; return } }
    if (i == null) { Column(Modifier.size(iw.dp, ih.dp).background(Pal.p).padding(12.dp), Arrangement.Center, Alignment.CenterHorizontally) { val there = remember(w, Widgets.rev) { Widgets.find(w) != null }; Gl(if (there) "plus" else "blocks", 24.dp, Pal.acc); Tx(if (there) t("Tap to turn on %s", Widgets.name(w)) else t("The app for this widget isn't installed"), 13f, w = 600, align = TextAlign.Center, lines = 3) }; return }
    if (!live) { val b = remember(w) { Widgets.shot(w) }; Box(Modifier.size(iw.dp, ih.dp).background(if (b == null) Pal.fill else Color.Transparent)) { if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }; return }
    AndroidView({ FrameLayout(it) }, Modifier.size(iw.dp, ih.dp), onRelease = { it.removeAllViews() }) { f -> if (f.tag != w || f.childCount == 0) { f.removeAllViews(); Widgets.view(w)?.let { f.addView(it, FrameLayout.LayoutParams(-1, -1)) }; f.tag = w }; Widgets.size(w, iw, ih) }
}
