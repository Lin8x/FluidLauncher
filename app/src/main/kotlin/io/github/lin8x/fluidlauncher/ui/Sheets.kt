package io.github.lin8x.fluidlauncher.ui

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable fun SheetView() {
    val L = Launcher; val s = L.sheet ?: return; val g = L.geo; val style = st("sheet"); val whole = s.kind == "gallery" || s.kind == "pages"; val quick = s.kind == "quick"; var h by remember { mutableFloatStateOf(1f) }; val gone = follow(L.away, "menu")
    val title = when (s.kind) { "gallery" -> if (s.item != null) t("Add to stack") else t("Add a widget"); "pages" -> t("Pages"); "edit" -> t("Edit home screen"); "city" -> t("Place for the weather"); "notes" -> t("Notes"); "news" -> t("What's new"); "save" -> t("Save a backup"); "password" -> t("This backup has a password"); "update" -> t("Update to %s", UpdateFlow.release?.version.orEmpty()); else -> "" }
    Box(Modifier.fillMaxSize().then(if (L.away) Modifier else Modifier.pointerInput(s) { detectTapGestures { L.closeSheet() } }).drawBehind { if (!whole) drawRect(Color.Black, alpha = (if (quick) .1f else .38f) * L.shP.x.coerceIn(0f, 1f)) }.graphicsLayer { alpha = 1 - gone.x.coerceIn(0f, 1f) }, Alignment.BottomCenter) {
        val r = panel * 1.12f
        val box = if (whole) Modifier.fillMaxSize().background(Pal.g).block().padding(top = max(6f, g.top - 16).dp, start = L.inL.dp, end = L.inR.dp) else Modifier.imePadding().padding(start = (8 + L.inL).dp, end = (8 + L.inR).dp, bottom = (8 + L.inB * .6f).dp, top = (L.inT + 8).dp).widthIn(max = 640.dp).fillMaxWidth().heightIn(max = (g.H * .88f).dp).halo(if (Theme.plain) 0f else .3f, r, 50f, 8f).frost(round(r.toInt())).block()
        Column(Modifier.graphicsLayer { val p = L.shP.x; val q = 1 - p; val k = sz("sheet"); when (style) { "Slide up" -> translationY = q * h * 1.05f; "Drop" -> translationY = -q * L.H * density; "Zoom" -> { scaleX = 1 - q * .3f * k; scaleY = scaleX; alpha = p.coerceIn(0f, 1f) }; else -> alpha = p.coerceIn(0f, 1f) } }.onSizeChanged { h = it.height.toFloat() }.then(box).semantics { paneTitle = title }) {
            if (!whole) { val c = Pal.t2; Box(Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = t("Close"); onClick { L.closeSheet(); true } }.pointerInput(s) { val v = VelocityTracker(); var y = 0f; detectVerticalDragGestures({ y = 0f; v.resetTracking() }, { if (v.calculateVelocity().y > 400 * density || L.shP.x < .6f) L.closeSheet() else L.shP.go(1f, "sheet") }) { ch, dy -> ch.consume(); v.addPosition(ch.uptimeMillis, ch.position + Offset(0f, y)); y += dy; L.shP.hold(1 - (if (y > 0) y else Motion.rubber(y, 300f * density, .5f)) / h / 1.05f) } }.drawBehind { drawRoundRect(c.copy(alpha = .5f), Offset(size.width / 2 - 19.dp.toPx(), 8.dp.toPx()), Size(38.dp.toPx(), 5.dp.toPx()), CornerRadius(9.dp.toPx())) }) }
            if (title.isNotEmpty()) Row(Modifier.widthIn(max = 800.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(22.dp, 0.dp, 10.dp, 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(title, if (whole) 27f else 21f, Modifier.weight(1f).semantics { heading() }, 700); IconBtn("x", t("Close"), bg = Pal.fill) { L.closeSheet() } }
            when (s.kind) { "gallery" -> Gallery(s.item); "pages" -> PagesSheet(); "edit" -> EditSheet(); "quick" -> QuickSheet(); "city" -> CitySheet(); "notes" -> NotesSheet(); "news" -> NewsSheet(); "update" -> UpdateSheet(); "save" -> SaveSheet(); "password" -> PasswordSheet() }
        }
    }
}

@Composable private fun EditSheet() = Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp, 4.dp, 12.dp, 20.dp)) {
    val L = Launcher; @Composable fun R(s: String, g: String, f: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(round(18)).tap { L.closeSheet(true); f() }.padding(horizontal = 14.dp), Arrangement.spacedBy(15.dp), Alignment.CenterVertically) { Gl(g, 22.dp); Tx(s, 17f) }
    R(t("Add a widget"), "blocks") { L.openSheet("gallery") }; R(t("App icons"), "layout-grid") { L.openSettings("icons") }; R(t("Wallpaper and colors"), "palette") { L.openSettings("appearance") }; R(t("Ready-made styles"), "wand-sparkles") { L.openSettings("styles") }; R(t("Animations"), "sparkles") { L.openSettings("animations") }; R(t("Page overview"), "layers") { L.openSheet("pages") }; R(t("Tidy up"), "wand-sparkles") { L.openSettings("tidy") }; R(t("All settings"), "settings") { L.openSettings() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun PagesSheet() {
    val L = Launcher; val g = L.geo; Store.rev; val pages = L.home.pages; val W = min(L.W - 40, 760f); val n = max(2, ((W + 16) / 116).toInt()); val w = (W - 16 * (n - 1)) / n; val wall = remember { Walls.thumb(Store.str("wallpaper")) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp, 4.dp, 20.dp, 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FlowRow(Modifier.width(W.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(16.dp)) {
            pages.forEachIndexed { i, p -> if (p.items.isNotEmpty()) key(p) {
                val h = w / .6f; val cw = (w - 18) / g.cols; val ch = (h - 18) / g.rows; val cells = g.grid.pack(p.items, Store.on("free")).first()
                Column(Modifier.width((w - .5f).dp).semantics(true) { contentDescription = t("Page %s", i + 1) }.tap(role = Role.Checkbox, fill = Color.Transparent) { if (!p.hide && pages.count { it.items.isNotEmpty() && !it.hide } < 2) return@tap L.toast(t("At least one page has to stay on")); L.snap(); p.hide = !p.hide; Store.changed(); L.set("today", Store.on("today")) }.semantics { selected = !p.hide }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size((w - .5f).dp, h.dp).alpha(if (p.hide) .45f else 1f).clip(round(20)).background(Brush.verticalGradient(listOf(Color(0xff7f86c4), Color(0xfff3a7a0))))) {
                        if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        for (c in cells) { val ic = min(cw, ch) * .8f; val m = Modifier.offset((9 + c.c * cw + 1.5f).dp, (9 + c.r * ch + 1.5f).dp); if (c.item.isApp) AppIcon(c.item.app, ic, m, plain = true, shadow = false) else Box(m.size((c.w * cw - 3).dp, if (c.item.isWidget || c.item.big) (c.h * ch - 3).dp else ic.dp).clip(round(5)).background(Color.White.copy(alpha = if (c.item.isFolder) .45f else .75f))) }
                    }
                    Box(Modifier.padding(7.dp)) { Gl(if (p.hide) "circle-x" else "circle-check", 22.dp, if (p.hide) Pal.t2 else Pal.acc) }
                }
            } }
        }
        Tx(t("Turn a page off to hide it. Its apps stay where they are."), 14f, Modifier.width(W.dp).padding(top = 20.dp), c = Pal.t2)
    }
}

// ---------- the widget picker ----------
/** The picture another app gives of its widget. */
@Composable fun OfferPic(i: AppWidgetProviderInfo, m: Modifier) { var b by remember(i.provider) { mutableStateOf<ImageBitmap?>(null) }; LaunchedEffect(i.provider) { b = withContext(Icons.pool) { Widgets.preview(i) } }; val r = Store.int("widgetRadius"); Box(m.clip(round(r)).background(Pal.fill), Alignment.Center) { b?.let { Image(it, null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit) } } }

private class Pick(val key: String, val item: () -> Item, val name: String, val w: Float, val h: Float, val info: AppWidgetProviderInfo?, val id: String, val size: String)
private class Shelf(val title: String, val icon: String?, val app: String?, val picks: List<Pick>)

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Gallery(stack: Item?) {
    val L = Launcher; val g = L.geo; var q by remember { mutableStateOf("") }; val W = min(L.W - L.inL - L.inR - 40, 760f); val offers = remember(Widgets.rev, Apps.all) { Widgets.offers(g.cw, g.ch, g.cols, g.rows).filter { o -> Locks.sees(Apps.all.firstOrNull { it.pkg == o.info.provider.packageName }?.key ?: "") } }
    val names = mapOf("S" to t("Small"), "M" to t("Medium"), "L" to t("Large"), "W" to t("Full width"))
    val list = remember(q, offers, W) {
        val out = ArrayList<Shelf>()
        for (w in Widgets.OWN) { val nm = t(w.name); if (plain(q) !in plain(nm) || stack != null && w.only != null) continue; out += Shelf(nm, w.icon, null, (if (stack != null) listOf(stack.size) else if (w.only != null) listOf(w.only) else listOf("S", "M", "L")).map { s -> val pw = min(W, when (s) { "S" -> 128f; "W" -> 320f; else -> 274f }); Pick(w.id + s, { Item.widget(w.id, s) }, names[s] ?: "", pw, when (s) { "L" -> pw; "W" -> 84f; else -> 128f }, null, w.id, s) }) }
        for ((app, l) in offers.filter { stack == null || true }.groupBy { it.app }) { val hit = l.filter { plain(q) in plain(app) || plain(q) in plain(it.label) }; if (hit.isEmpty()) continue
            out += Shelf(app, null, Apps.all.firstOrNull { it.pkg == hit[0].info.provider.packageName }?.key, hit.map { o -> val pw = min(W, (o.w * 66f).coerceIn(100f, 300f)); Pick(o.info.provider.flattenToString() + o.info.profile.hashCode(), { Widgets.offered = o.info; Item.widget("sys:0|" + o.info.provider.flattenToString(), if (o.w > 2 && o.h > 2) "L" else if (o.w > 2) "M" else "S").also { it.wh = o.w to o.h } }, "${o.label}  ${o.w} × ${o.h}", pw, (o.h * 66f).coerceIn(70f, 300f), o.info, "", "") }) }
        out
    }
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Field(q, { q = it }, t("Search widgets"), Modifier.width(W.dp), "search", Pal.p, h = 46.dp)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = (40 + L.inB).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item { Row(Modifier.width(W.dp).padding(4.dp, 12.dp, 4.dp, 4.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { if (stack == null) Gl("hand", 20.dp, Pal.t2); Tx(if (stack != null) t("Tap one to add it to the stack.") else if (L.onSide) t("Tap one to add it to the widgets page.") else t("Hold a widget and drag it to its place, or tap it and then tap the spot."), 15f, c = Pal.t2) } }
            if (list.isEmpty()) item { Tx(t("No widget has that name."), 16f, Modifier.padding(24.dp)) }
            items(list, key = { (it.app ?: "own") + it.title }) { s -> Column(Modifier.width(W.dp)) {
                Row(Modifier.padding(top = 18.dp, bottom = 8.dp).semantics { heading() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (s.icon != null) Gl(s.icon, 18.dp) else if (s.app != null) AppIcon(s.app, 22f, plain = true, shadow = false); Tx(s.title, 15f, w = 700) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { for (p in s.picks) key(p.key) { PickTile(p, s.title, stack) } }
            } }
            item { Tx(t("While editing, drag a widget's corner to any size."), 14f, Modifier.width(W.dp).padding(top = 20.dp), c = Pal.t2) }
        }
    }
}

@Composable private fun PickTile(p: Pick, title: String, stack: Item?) {
    val L = Launcher; val d = LocalDensity.current.density; var at by remember { mutableStateOf<LayoutCoordinates?>(null) }; val press = remember { UiSpring(0f) }
    fun choose() {
        if (stack != null) { L.snap(); val x = p.item(); stack.w += x.now; stack.at = stack.w.lastIndex; L.closeSheet(); Store.changed(); L.toastUndo(t("Added to the stack. Swipe up or down on it.")); L.settle(stack) }
        else if (Store.on("lockLayout")) L.toast(t("The layout is locked. Unlock it in Settings, Home screen.")) else if (L.onSide) L.addSide(p.item()) else { val x = p.item(); L.closeSheet(); L.editMode(true); if (L.near() !in 0 until L.n) L.goPage(L.page()); L.place = x }
    }
    val now by rememberUpdatedState(::choose)
    Column(Modifier.width(p.w.dp).graphicsLayer { scaleX = 1 - .04f * press.x; scaleY = scaleX }.semantics(true) { contentDescription = "$title, ${p.name}"; role = Role.Button; onClick { now(); true } }.tapKeys { now() }.pointerInput(p.key, stack) {
        awaitEachGesture {
            val f = awaitFirstDown(); press.go(1f, "press"); val mouse = f.type == PointerType.Mouse; var last = f.position; val end = f.uptimeMillis + 260; var drag = false; var tapped = false; var time = f.uptimeMillis
            while (true) {
                val e = if (stack != null || mouse) awaitPointerEvent() else withTimeoutOrNull((end - time).coerceAtLeast(1)) { awaitPointerEvent() }; if (e == null) { drag = true; break }
                val c = e.changes.firstOrNull { it.id == f.id } ?: break; time = c.uptimeMillis; if (c.isConsumed) break; last = c.position; val far = hypot(last.x - f.position.x, last.y - f.position.y) / d
                if (!c.pressed) { c.consume(); tapped = far < 12; break }; if (mouse && stack == null && far > 6) { drag = true; break }; if (!mouse && far > 10) break; if (!mouse && time >= end && stack == null) { drag = true; break }
            }
            press.go(0f, "press"); if (tapped || drag && L.onSide) now() else if (drag) { val a = at; if (a != null && a.isAttached) { val o = a.positionInRoot(); val x = o.x / d + last.x / d; val y = o.y / d + last.y / d; val it = p.item(); if (L.bring(it, Box4(o.x / d, o.y / d, p.w, p.h), x, y)) Touch.adopt("drag", f.id.value, x, y) } }
        }
    }) {
        Box(Modifier.size(p.w.dp, p.h.dp).onGloballyPositioned { at = it }.halo(if (Theme.plain) 0f else .13f, Store.int("widgetRadius").toFloat(), 16f, 4f)) {
            if (p.info != null) OfferPic(p.info, Modifier.fillMaxSize()) else Box(Modifier.fillMaxSize().clip(round(Store.int("widgetRadius"))).then(if (p.id == "glance") Modifier.background(Brush.linearGradient(listOf(Color(0xff4a5fa8), Color(0xffa86f92)))).padding(horizontal = 12.dp) else Modifier)) { Face(p.id, if (p.id == "glance") p.w - 24 else p.w, p.h, false, p.size) }
        }
        Tx(p.name, 13f, Modifier.fillMaxWidth().padding(top = 5.dp), c = Pal.t2, align = TextAlign.Center, lines = 2)
    }
}

// ---------- the quick panel ----------
/** The flashlight needs no permission. */
object Torch {
    var on by mutableStateOf(false); private set; private var id: String? = null; private var cm: CameraManager? = null
    private val cb = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(c: String, e: Boolean) { if (c == id) on = e } }
    fun watch(c: Context, yes: Boolean) { val m = cm ?: c.getSystemService(CameraManager::class.java).also { cm = it } ?: return; runCatching { if (yes) { id = m.cameraIdList.firstOrNull { m.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }; m.registerTorchCallback(cb, null) } else m.unregisterTorchCallback(cb) } }
    val there get() = id != null
    fun flip() { runCatching { cm?.setTorchMode(id ?: return, !on) }.onFailure { Launcher.toast(t("The flashlight is in use")) } }
}

@Composable private fun QuickSheet() {
    val L = Launcher; val ctx = LocalContext.current; val g = L.geo; DisposableEffect(Unit) { Torch.watch(ctx, true); onDispose { Torch.watch(ctx, false) } }; val am = remember { ctx.getSystemService(AudioManager::class.java) }; val top = remember { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }; var vol by remember { mutableIntStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    fun open(a: String) { L.closeSheet(); L.phoneSettings(a) }
    val tiles = listOf<Triple<String, String, Pair<Boolean?, () -> Unit>>>(
        Triple("wifi", t("Internet"), null to { open(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS) }), Triple("bluetooth", t("Bluetooth"), null to { open(Settings.ACTION_BLUETOOTH_SETTINGS) }),
        Triple("flashlight", t("Flashlight"), Torch.on to { if (Torch.there) Torch.flip() else L.toast(t("This device has no flashlight")) }), Triple("moon", t("Dark theme"), Theme.dark to { L.set("theme", if (Theme.dark) "Light" else "Dark") }),
        Triple("plane", t("Airplane"), null to { open(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }), Triple("sun", t("Display"), null to { open(Settings.ACTION_DISPLAY_SETTINGS) }), Triple("battery-charging", t("Saver"), null to { open(Settings.ACTION_BATTERY_SAVER_SETTINGS) }), Triple("settings", t("Phone settings"), null to { open(Settings.ACTION_SETTINGS) }))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 4.dp, 20.dp, 22.dp)) {
        for (r in tiles.chunked(4)) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) { for ((gl, n, x) in r) { val on = x.first == true; val c = if (on) Pal.onAcc else Pal.t
            Column(Modifier.weight(1f).then(if (g.wide || g.short) Modifier.heightIn(min = 76.dp) else Modifier.aspectRatio(1f)).clip(round(26)).background(if (on) Pal.acc else Pal.fill).semantics(true) { if (x.first != null) { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) } }.tap { Buzz.tick(6); x.second() }.padding(4.dp), Arrangement.Center, Alignment.CenterHorizontally) { Gl(if (gl == "flashlight") "zap" else gl, 24.dp, c); Tx(n, 12f, Modifier.padding(top = 5.dp), c = c, align = TextAlign.Center, lines = 2) } } }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Gl("music", 22.dp); Slide(vol, 0, top, 1, t("Volume")) { vol = it; runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0) } } }
        if (Music.title.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(round(26)).background(Pal.fill).padding(12.dp, 12.dp, 8.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val a = Music.art; Box(Modifier.size(52.dp).clip(round(14)).background(Pal.acc), Alignment.Center) { if (a != null) Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Gl("music", 24.dp, Pal.onAcc) }
            Column(Modifier.weight(1f)) { Tx(Music.title, 15.5f, w = 700, lines = 1); Tx(Music.artist, 14f, c = Pal.t2, lines = 1) }; IconBtn(if (Music.playing) "pause" else "play", if (Music.playing) t("Pause") else t("Play")) { Music.toggle() }; IconBtn("skip-forward", t("Next song")) { Music.next() }
        }
    }
}

@Composable private fun CitySheet() {
    val L = Launcher; val ctx = LocalContext.current; var q by remember { mutableStateOf("") }; var l by remember { mutableStateOf<List<Weather.Place>?>(null) }; var state by remember { mutableStateOf("") }
    fun go() { if (q.isBlank()) return; state = t("Looking"); Weather.find(q) { r -> l = r; state = if (r == null) t("No connection") else if (r.isEmpty()) t("No place has that name.") else "" } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 4.dp, 20.dp, 22.dp), Arrangement.spacedBy(10.dp)) {
        Field(q, { q = it }, t("Type a city"), Modifier.fillMaxWidth(), "search", Pal.fill, ime = ImeAction.Search) { go() }
        if (state.isNotEmpty()) Tx(state, 15f, Modifier.padding(6.dp).semantics { liveRegion = LiveRegionMode.Polite }, c = Pal.t2)
        for (p in l.orEmpty()) Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(round(16)).background(Pal.fill).tap { Weather.use(p, ctx); L.closeSheet() }.padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Gl("map-pin", 20.dp, Pal.acc); Tx(p.name, 16f) }
        if (l == null) { if (q.isNotBlank()) Big(t("Find it")) { go() }; Soft(t("Use my rough area"), Modifier.fillMaxWidth()) { L.act?.need(listOf(Perms.LOCATION), t("Show the weather where you are?")) { Weather.use(null, ctx); L.closeSheet() } } }
        Tx(t("Only the place is sent, to open-meteo.com. Nothing about you."), 13.5f, Modifier.padding(horizontal = 4.dp), c = Pal.t2)
    }
}

@Composable private fun NotesSheet() { val k = Widgets.mk("note"); var v by remember { mutableStateOf(Store.memo[k].orEmpty()) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 4.dp, 20.dp, 22.dp), Arrangement.spacedBy(12.dp)) { Field(v, { v = it.take(4000); Store.remember(k, v.ifEmpty { null }) }, t("Write something. It shows in the widget."), Modifier.fillMaxWidth(), bg = Pal.fill, lines = 8, clear = false); Big(t("Done")) { Launcher.closeSheet() } } }
