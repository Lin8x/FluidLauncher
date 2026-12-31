package io.github.lin8x.fluidlauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private const val LIST = "" // The page with all sections.
private class Layer(val page: String) { val p = UiSpring(1f); var out by mutableStateOf(false) }

val splitSettings get() = Launcher.W >= 700 && Launcher.H >= 420
private val L = Launcher

@Composable fun SettingsScreen() {
    val split = splitSettings; val layers = remember { mutableStateListOf<Layer>() }; val keep = rememberSaveableStateHolder()
    val want = if (split) L.nav.toList().ifEmpty { listOf("animations") } else listOf(LIST) + L.nav
    LaunchedEffect(want, split) {
        val live = layers.filter { !it.out }.map { it.page }
        when {
            live == want -> {}
            live.isNotEmpty() && want.size > live.size && want.take(live.size) == live -> { layers.removeAll { it.out }; want.drop(live.size).forEachIndexed { i, s -> val x = Layer(s); if (i == want.size - live.size - 1) { x.p.set(0f); x.p.go(1f, "nav") }; layers += x } }
            want.size < live.size && live.take(want.size) == want -> { layers.removeAll { it.out }; val top = layers.last(); while (layers.size > want.size + 1) layers.removeAt(want.size); top.out = true; keep.removeState(top.page); top.p.go(0f, "nav") { layers.remove(top) } }
            else -> { layers.clear(); layers += want.map { Layer(it) } }
        }
    }
    DisposableEffect(Unit) { onDispose { Chooser.now = null } }
    Box(Modifier.fillMaxSize().background(Pal.g)) {
        Row(Modifier.fillMaxSize().padding(start = L.inL.dp, end = L.inR.dp)) {
            if (split) { Box(Modifier.width(min(340f, L.W * .4f).dp).fillMaxHeight()) { ListPane() }; Box(Modifier.width(.7.dp).fillMaxHeight().background(Pal.ln)) }
            Box(Modifier.weight(1f).fillMaxHeight().clip(RectangleShape)) {
                val style = st("nav"); val all = layers.toList()
                all.forEachIndexed { i, x ->
                    val hidden by remember(x, all) { derivedStateOf { all.getOrNull(i + 1)?.let { !it.out && it.p.x > .999f && !it.p.busy } == true } }
                    if (!hidden) key(x) { Box(Modifier.fillMaxSize().graphicsLayer {
                        val q = 1 - x.p.x; if (q != 0f) when (style) { "Push" -> translationX = q * size.width; "Slide up" -> translationY = q * size.height; "Zoom" -> { scaleX = 1 - .14f * q; scaleY = scaleX; alpha = (1 - q).coerceIn(0f, 1f) }; else -> alpha = (1 - q).coerceIn(0f, 1f) }
                        val o = all.getOrNull(i + 1)?.p?.x ?: 0f; if (o != 0f && style == "Push") translationX -= o * .28f * size.width
                    }.background(Pal.g)) {
                        keep.SaveableStateProvider(x.page) { if (x.page == LIST) ListPane() else SetPage(x.page, i == 0 && split) }
                        val shade = all.getOrNull(i + 1); if (shade != null) Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = .2f * shade.p.x.coerceIn(0f, 1f)) })
                    } }
                }
            }
        }
        ChooserView()
    }
}

// ---------- the list ----------
@Composable private fun ListPane() {
    var q by remember(L.navRev) { mutableStateOf("") }; val short = L.geo.short; val cur = L.nav.firstOrNull() ?: if (splitSettings) "animations" else null
    fun go(page: String, row: String? = null) { if (splitSettings) { L.nav.clear(); var p: String? = page; val l = ArrayList<String>(); while (p != null) { l.add(0, p); p = parentOf(p) }; L.nav.addAll(l); L.navRow = row } else L.go(page, row) }
    Column(Modifier.fillMaxSize().padding(top = (L.geo.top - 6).coerceAtLeast(6f).dp).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(18.dp, 0.dp, 10.dp, if (short) 4.dp else 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(t("Settings"), if (short) 20f else 32f, Modifier.semantics { heading() }, 700); IconBtn("x", t("Close settings"), c = Pal.t2) { L.topWin?.close() } }
        Field(q, { q = it }, t("Search settings"), Modifier.fillMaxWidth().padding(18.dp, 0.dp, 18.dp, 10.dp), "search", h = 44.dp)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, (L.inB + 34).dp), Arrangement.spacedBy(14.dp)) {
            if (q.isBlank()) for (g in GROUPS) Grp { g.forEachIndexed { i, id -> if (i > 0) Line(57.dp); val s = section(id); NavRow(t(s.name), sum(id), s.icon, on = splitSettings && cur == id, one = true) { go(id) } } }
            else { val l = remember(q) { findSettings(q).filter { f -> ROWS[f.row]?.let { there(it) } != false }.take(30) }; if (l.isEmpty()) Tx(t("No setting matches “%s”.", q), 16f, Modifier.padding(8.dp, 20.dp), c = Pal.t2) else Grp { l.forEachIndexed { i, f -> if (i > 0) Line(57.dp); NavRow(t(f.label), t(f.where), f.icon, one = true) { go(f.page, f.row.ifEmpty { null }) } } } }
        }
    }
}

private fun n(c: Int, one: String, many: String) = if (c == 1) t(one, c) else t(many, c)
/** The line under a section: what it is set to now. */
private fun sum(id: String): String { val s = Store::str; val g = L.geo; return when (id) {
    "styles" -> styleName()?.let { t(it) } ?: t("Your own mix"); "home" -> t("%s by %s grid", g.cols, g.rows) + ", " + n(L.n, "%s page", "%s pages")
    "labels" -> if (Store.on("labels")) t(s("labelFont")) + ", ${s("labelSize")}%" else t("Hidden")
    "icons" -> (if (s("shape") == "Custom corners") if (Store.on("eachCorner")) t("Four corners") else t("%s%% corners", s("radius")) else t(s("shape"))) + ", " + if (s("look") == "Default") t("original colors") else t(s("look")).lowercase()
    "dock" -> if (Store.on("dock")) t("%s, up to %s apps", t(s("dockStyle")), s("dockMax")) else t("Off"); "folders" -> if (s("folderGrid") == "Fits its apps") t("%s, fits its apps", t(s("folderLook"))) else t("%s, %s x %s", t(s("folderLook")), s("folderCols"), s("folderRows"))
    "library" -> when (s("library")) { "Off" -> t("Off"); "Both" -> t("Last page and swipe up"); else -> t(s("libLook")) + ", " + t(s("library")).lowercase() }
    "search" -> listOf("sApps" to "Apps", "sPeople" to "People", "sSettings" to "Settings", "sCalc" to "Calculator", "sWeb" to "Web").filter { Store.on(it.first) }.joinToString(", ") { t(it.second) }.ifEmpty { t("Nothing turned on") }
    "widgets" -> { val c = L.home.pages.sumOf { p -> p.items.count { it.isWidget } }; if (c == 0) t("None yet") else t("%s on your home screen", c) }
    "gestures" -> t("Up: %s, down: %s", optName(s("gUp")).lowercase(), optName(s("gDown")).lowercase()); "animations" -> t("%s, %s%% speed", t(presetName() ?: "Your own mix"), s("speed"))
    "walls" -> Walls.names(); "appearance" -> t("%s theme, %s font", t(s("theme")), t(s("font")).lowercase()); "badges" -> t(s("badges")); "access" -> t("Text %s%%, %s motion", s("textSize"), t(s("motion")).lowercase())
    "locks" -> if (!Locks.hasPin) t("Off") else if (Locks.asks("locks")) t("On") else t("On") + ", " + n(Locks.locked.size, "%s app locked", "%s apps locked"); "decoy" -> if (!Locks.hasDecoy) t("Off") else if (Locks.asks("decoy")) t("Locked") else t("Set up")
    "privacy" -> if (Store.world.hidden.isEmpty() || Locks.asks("privacy")) t("No tracking") else n(Store.world.hidden.size, "%s hidden app", "%s hidden apps") + ", " + t("no tracking")
    "perms" -> L.act?.let { a -> t("%s allowed", Perms.ALL.count { Perms.has(a, it.id) }) }.orEmpty(); "backup" -> t("Save, restore or bring over a setup"); "changed" -> { val c = Store.set.size + Store.anim.size; if (c == 0) t("Nothing yet") else n(c, "%s setting", "%s settings") }
    "about" -> t("Version %s", BuildConfig.VERSION_NAME); else -> ""
} }

/** The ready-made or saved style everything matches right now. */
private val LOOSE = listOf("theme", "motion", "textSize", "newApps", "newWhere", "tidyLevel", "tidyRows", "tidyGather", "tidyFirst", "tidyDock", "tidyWidgets", "tidyFolders") + TIDY_DO.map { it.id } + WALL_KEYS
fun styleName(): String? { val now = Store.set.filterKeys { it !in LOOSE }; fun same(m: Map<String, Any>, a: Map<String, Anim>) = m.filter { it.key !in LOOSE && DEFAULTS[it.key] != it.value } == now && a == Store.anim
    return Store.styles.firstOrNull { same(it.set, it.anim) }?.name ?: STYLES.firstOrNull { same(it.set, it.anim) }?.name }
fun presetName(): String? = PRESETS.firstOrNull { it.speed == Store.int("speed") && it.bounce == Store.int("bounce") && it.size == Store.int("size") && it.anim == Store.anim }?.name

/** Changes many settings at once and offers to put them back. */
fun swapAll(set: Map<String, Any>, anim: Map<String, Anim>, say: String) { val a = Store.set.toMap(); val b = Store.anim; L.assign(set, anim); L.toast(say) { L.assign(a, b) } }

// ---------- a page ----------
@Composable private fun SetPage(page: String, base: Boolean) {
    val cat = if (page.startsWith("anim:")) CAT[page.drop(5)] else null; val app = if (page.startsWith("app:")) page.drop(4) else null; val fold = if (page.startsWith("fold:")) "f:" + page.drop(5) else null; val s = if (cat == null && app == null && fold == null) section(page) else null; val asks = Locks.asks(page)
    val title = cat?.let { t(it.name) } ?: app?.let { L.nameOf(it) } ?: fold?.let { k -> Store.rev; L.home.where(k.drop(2))?.let { it.list[it.i].name } ?: t("Folder") } ?: if (page == "wallpick") pickTitle() else t(s!!.name); val at = remember(page) { L.navRow.takeIf { L.nav.lastOrNull() == page } }
    val can = !asks && when { app != null || fold != null -> (app ?: fold) in Store.world.custom.also { Store.rev }; cat != null -> cat.id in Store.anim; page == "animations" -> Store.anim.isNotEmpty() || s!!.rows.any { All.own(it) }; else -> s!!.rows.any { All.own(it) } }
    Column(Modifier.fillMaxSize().padding(top = (L.geo.top - 14).coerceAtLeast(4f).dp).imePadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = if (base) 18.dp else 6.dp, end = 14.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            if (!base) IconBtn("chevron-left", t("Back"), gl = 24.dp) { if (!L.backInSettings()) L.topWin?.close() }
            Tx(title, 23f, Modifier.weight(1f).semantics { heading() }, 700, lines = 2)
            if (can) Quiet(t("Reset")) { resetPage(page, title) }
        }
        val showPv = !asks && !L.geo.short && Ts.all < 1.4f && (app != null || fold != null || s != null && s.preview.isNotEmpty())
        if (showPv) Preview(app, fold ?: s?.preview.orEmpty())
        if (asks) { AskPin(title); return@Column }
        if (page == "oneapp" || page == "lockapps" || page == "decoyapps") { AppList(page); return@Column }
        if (page == "tidy") { TidyPage(); return@Column }
        if (page == "groups") { GroupsPage(); return@Column }
        if (!L.geo.short) { if (page == "wallmore") WallPeek(); if (page == "tidymore") TidyPeek() }
        val sc = rememberScrollState()
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(sc), Alignment.TopCenter) { Column(Modifier.widthIn(max = 712.dp).fillMaxWidth().padding(16.dp, 0.dp, 16.dp, (L.inB + 40).dp)) {
            when { app != null -> AppPage(app); fold != null -> { Note(t("Starts with the look of all your folders. What you change here is only for this one.")); Cards(FOLD_ROWS, remember(fold) { One(fold) }) }; cat != null -> AnimPage(cat); page == "styles" -> StylesPage(); page == "animations" -> { Studio(); Spacer(Modifier.height(14.dp)); Cards(s!!.rows, All, at); Gh(t("Each part on its own")); Grp { CATS.forEachIndexed { i, c -> if (i > 0) Line(57.dp); NavRow(t(c.name), catSum(c), c.icon, one = true) { L.go("anim:" + c.id) } } } }
                page == "walls" -> WallsPage(); page == "wallpick" -> PickPage(); page == "wallset" -> DuoPage()
                page == "packs" -> PacksPage(); page == "perms" -> PermsPage(); page == "changed" -> ChangedPage(); page == "locks" -> { LocksPage(); if (Locks.hasPin) Cards(s!!.rows, All, at, false) }
                page == "decoy" -> { DecoyPage(); if (Locks.hasDecoy) { Cards(s!!.rows, All, at, false); Note(t("The phone's own Settings app still lists every installed app. No launcher can change that."), Modifier.padding(6.dp, 14.dp)) } }
                else -> Cards(s!!.rows, All, at) }
        } }
    }
}

private fun resetPage(page: String, title: String) {
    when {
        page.startsWith("app:") || page.startsWith("fold:") -> { val app = page.startsWith("app:"); val k = if (app) page.drop(4) else "f:" + page.drop(5); val was = Store.world.custom[k]; Store.world.custom.remove(k); Store.changed(); L.toast(if (app) t("Back to the look of your other icons") else t("Back to the look of your other folders")) { if (was != null) { Store.world.custom[k] = was; Store.changed() } } }
        page.startsWith("anim:") -> { val was = Store.anim; Store.setAnims(was - page.drop(5)); L.toast(t("%s reset", title)) { Store.setAnims(was) } }
        else -> { val ids = section(page).rows.map { it.id }; swapAll(Store.set.filterKeys { it !in ids }, if (page == "animations") emptyMap() else Store.anim, t("%s reset", title)) }
    }
}

/** The PIN pad inside a page that shows what is locked or hidden. */
@Composable private fun AskPin(title: String) { val q = remember { PadReq(title, t("Type your PIN to open it"), bio = { Locks.allowed = true }) { v, q -> Pins2.check(v, q) { Locks.allowed = true } } }; Pad(q, false, top = 6f) }

// ---------- what the bigger rows show ----------
@Composable fun OwnRow(id: String) {
    val ctx = LocalContext.current
    @Composable fun Two(vararg b: Pair<String, () -> Unit>) = Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(9.dp)) { for ((s, f) in b) Soft(s, Modifier.weight(1f), f = f) }
    when (id) {
        "place" -> { Tx(Weather.city ?: Store.memo["here"] ?: t("Not set yet"), 16f, Modifier.padding(top = 8.dp), 600); Two(t("Use my area") to { L.act?.need(listOf(Perms.LOCATION), t("Show the weather where you are?")) { Weather.use(null, ctx) } }, t("Type a city") to { L.openSheet("city") }) }
        "appicon" -> { val now = remember { mutableStateOf(LauncherIcon.current(ctx)) }; Tiles(LauncherIcon.ALL, 80f, Modifier.padding(top = 8.dp)) { x, _ -> val on = x.alias == now.value
            Column(Modifier.fillMaxWidth().clip(round(16)).background(if (on) Pal.fill else Color.Transparent).semantics(true) { selected = on }.tap(role = Role.RadioButton) { LauncherIcon.use(ctx, x.alias); now.value = x.alias }.padding(2.dp, 9.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Image(remember(x) { LauncherIcon.pic(ctx, x) }, null, Modifier.size(62.dp).clip(round(15))); Tx(t(x.name), 12f, w = if (on) 600 else 400) } } }
        "hidden" -> { Store.rev; val l = Store.world.hidden.filter { it in Apps.by }; if (l.isEmpty()) Tx(t("No hidden apps."), 14.5f, Modifier.padding(top = 8.dp), c = Pal.t2); for (k in l) Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { AppIcon(k, 36f, plain = true, shadow = false); Tx(L.nameOf(k), 16f, Modifier.weight(1f)); Quiet(t("Show")) { L.show(k) } } }
        "files" -> BackupRows()
        "backup" -> { val now = Backup.code(); var v by remember(now) { mutableStateOf(now) }; Field(v, { v = it }, t("Settings code"), Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(max = 170.dp), bg = Pal.fill, lines = 4, size = 13f, clear = false)
            Two(t("Copy") to { copy(ctx, v, t("Settings code copied")) }, t("Use this code") to { val o = Backup.readCode(v); if (o == null) L.toast(t("That code couldn't be read. Copy the whole thing and try again.")) else swapAll(o.first, o.second, t("Your setup is in place")) }) }
        "about" -> AboutRow()
    }
}
fun copy(c: android.content.Context, s: String, say: String) { runCatching { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("FluidLauncher", s)) }.onSuccess { L.toast(say) }.onFailure { L.toast(t("That's too long to copy. Save a backup file instead.")) } }
fun web(c: android.content.Context, u: String) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { L.toast(t("No browser found")) } }

@Composable private fun BackupRows() = Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(9.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { Soft(t("Save a backup"), Modifier.weight(1f)) { L.openSheet("save") }; Soft(t("Open a backup"), Modifier.weight(1f)) { L.act?.openBackup() } }
    Tx(t("Copy another home screen"), 16f, Modifier.padding(top = 6.dp)); Tx(t("Copies the pages, folders, dock and widget places of the home app you used before, by looking at it. Works with any launcher on this phone."), 13.5f, c = Pal.t2)
    Soft(t("Copy it"), Modifier.fillMaxWidth()) { L.act?.let { Copier.start(it) {} } }
    Tx(t("Backup from another launcher"), 16f, Modifier.padding(top = 6.dp)); Tx(t("Brings over pages, folders, the dock and the grid. Works with .novabackup and .lawnchairbackup files."), 13.5f, c = Pal.t2)
    Soft(t("Choose the file"), Modifier.fillMaxWidth()) { L.act?.openBackup() }
    val old = remember { Backup.copies() }; if (old.isNotEmpty()) { Tx(t("Automatic copies"), 16f, Modifier.padding(top = 6.dp)); Tx(t("Made before an update or an import. The last three are kept."), 13.5f, c = Pal.t2)
        for (f in old) Soft(java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(f.lastModified())), Modifier.fillMaxWidth()) { L.act?.restoreCopy(f) } }
}

@Composable private fun AboutRow() {
    val ctx = LocalContext.current; val u = UpdateFlow; val p = u.phase; val own = remember { SigningKey.isOfficial(SigningKey.installed(ctx)) }; val managed = remember { Updates.managed(ctx) }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
        SelfIcon(78f); Tx("FluidLauncher", 22f, Modifier.padding(top = 8.dp), 700); Tx(t("Version %s", BuildConfig.VERSION_NAME), 15f, c = Pal.t2)
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Gl(if (own) "shield-check" else "info", 17.dp, if (own) Pal.good else Pal.t2); Tx(if (own) t("Signed with the official key") else t("Not an official build"), 13.5f, c = if (own) Pal.good else Pal.t2) }
    }
    Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(9.dp)) {
        val s = when (p) { is UpdateFlow.Phase.Checking -> t("Looking for a new version"); is UpdateFlow.Phase.UpToDate -> t("You have the newest version"); is UpdateFlow.Phase.Failed -> p.why; else -> "" }
        if (s.isNotEmpty()) Tx(s, 14.5f, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, c = Pal.t2, align = TextAlign.Center)
        if (managed) Tx(t("The app you installed it with brings updates."), 14f, Modifier.fillMaxWidth(), c = Pal.t2, align = TextAlign.Center) else if (u.release != null) Big(t("Update to %s", u.release!!.version)) { u.open() } else Soft(t("Check for updates"), Modifier.fillMaxWidth()) { u.checkNow(ctx) }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { Soft(t("What's new"), Modifier.weight(1f)) { L.openSheet("news") }; Soft(t("Source code"), Modifier.weight(1f)) { web(ctx, "https://github.com/" + BuildConfig.REPO) } }
        Note(t("Free and open source, Apache License 2.0. Fonts: Inter, Nunito and Atkinson Hyperlegible (OFL). Drawings: Lucide (ISC). Weather: Open-Meteo (CC BY 4.0). Cities: GeoNames (CC BY 4.0)."), Modifier, TextAlign.Center)
    }
}

/** The buttons in the settings that do something right away. */
fun doRow(id: String) { val c = L.act ?: return
    fun home(f: () -> Unit) { L.closeAll(); L.main.postDelayed(f, 380) }
    when (id) {
        "pages" -> L.openSheet("pages"); "libraryTry" -> home { if (Store.str("library") == "Last page") L.goPage(L.hi) else if (Store.str("library") == "Off") L.toast(t("All apps is turned off")) else L.openDrawer() }; "searchTry" -> home { L.openSearch() }
        "widget" -> home { L.editMode(true); if (L.edit) L.openSheet("gallery") }; "badge" -> L.testBadge(); "setup" -> { L.closeAll(); Setup.start(again = true) }
        "repair" -> L.repair(); "diag" -> copy(c, Backup.diagnostics(c), t("Diagnostics copied")); "reset" -> L.ask(t("Reset all settings?"), t("Your pages, folders, widgets and hidden apps stay."), Btn(t("Reset"), true) { swapAll(emptyMap(), emptyMap(), t("Everything is back to how it came")) }, Btn(t("Cancel")))
    }
}

// ---------- ready-made styles ----------
@Composable fun IconOf(look: Look, size: Float) { val px = with(androidx.compose.ui.platform.LocalDensity.current) { (size * density).toInt().coerceIn(16, 256) }; var b by remember(look.key) { mutableStateOf(Icons.cached(look.key + "@" + px)) }
    LaunchedEffect(look.key, px) { if (b == null) b = withContext(Icons.pool) { Icons.make(look, px) } }; Box(Modifier.size(size.dp).drawBehind { b?.let { drawImage(it, dstSize = androidx.compose.ui.unit.IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Medium) } }) }

/** A tiny home screen in some style. */
@Composable fun MiniHome(set: Map<String, Any>, w: Float, h: Float, apps: List<App>, max: Int = 3) {
    val g: Get = { set[it] ?: DEFAULTS.getValue(it) }; val cols = (g("cols") as Int).let { if (it == 0) 4 else min(it, 6) }; val wall = Backs.slots(g, Walls.sun) { Media[it] != null }[0]; val s = (w - 20 - 6 * (cols - 1)) / cols
    Box(Modifier.size(w.dp, h.dp)) { WallThumb(wall.name, if (wall.dark) 1 else 0, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(10.dp, 14.dp, 10.dp, 9.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { for (r in apps.drop(5).ifEmpty { apps }.take(cols * max).chunked(cols)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (a in r) IconOf(Icons.look(a.key, null, g), s) } }
            if (g("dock") == true) Row(Modifier.then(if (g("dockStyle") == "None") Modifier else Modifier.clip(round(14)).background((if (g("dockTone") == "Dark") Color(0xff0e1018) else Color.White).copy(alpha = .4f))).padding(7.dp), Arrangement.spacedBy(7.dp)) { for (a in apps.take(min(5, g("dockMax") as Int))) IconOf(Icons.look(a.key, null, g), 20f) }
        } }
}
@Composable fun sampleApps(): List<App> = remember(Apps.all) { val l = L.visible(); val first = listOf("phone", "browser", "messages", "music", "camera", "photos", "calendar", "maps", "clock", "mail", "settings", "contacts", "calculator").mapNotNull { Apps.forUse(it) }.distinct().filter { it in l }; (first + (l - first.toSet())).take(24) }

@Composable private fun StylesPage() {
    val apps = sampleApps(); val on = styleName(); var name by remember { mutableStateOf("") }; Note(t("Pick one, then change anything. Your apps, pages and folders stay the same."))
    Spacer(Modifier.height(8.dp))
    class Card(val name: String, val note: String, val set: Map<String, Any>, val anim: Map<String, Anim>, val mine: Boolean)
    Tiles(Store.styles.map { Card(it.name, t("Saved by you"), it.set, it.anim, true) } + STYLES.map { Card(it.name, t(it.note), it.set, it.anim, false) }, 150f, gap = 12f) { c, w ->
        val sel = on == c.name; val r = round(26)
        Column(Modifier.fillMaxWidth().clip(r).background(Pal.p).then(if (sel) Modifier.border(3.dp, Pal.acc, r) else Modifier).semantics(true) { selected = sel }.tap(role = Role.RadioButton) { useStyle(c.set, c.anim, t("%s is on. Go home to see it.", t(c.name))) }.padding(10.dp, 10.dp, 10.dp, 14.dp)) {
            Box(Modifier.clip(round(19))) { MiniHome(c.set, w - 20, (w - 20) / .86f, apps) }
            Row(Modifier.padding(4.dp, 9.dp, 0.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Tx(t(c.name), 16.5f, w = 700); Tx(c.note, 13f, c = Pal.t2) }; if (c.mine) IconBtn("trash-2", t("Delete %s", c.name), c = Pal.t2, gl = 19.dp) { val was = Store.styles; Store.saveStyles(was.filter { it.name != c.name }); L.toast(t("Style deleted")) { Store.saveStyles(was) } } }
        }
    }
    Tx(t("Keep what you have now as a style of your own"), 14.5f, Modifier.padding(4.dp, 22.dp, 4.dp, 7.dp), 600, Pal.t2)
    fun save() { val n = name.trim(); if (n.isEmpty()) return L.toast(t("Give your style a name first")); if (STYLES.any { it.name.equals(n, true) } || Store.styles.any { it.name.equals(n, true) }) return L.toast(t("That name is taken")); Store.saveStyles(Store.styles + Saved(n, Store.set.toMap(), Store.anim)); name = ""; L.toast(t("%s saved", n)) }
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { Field(name, { name = it.take(24) }, t("Name"), Modifier.weight(1f)) { save() }; Box(Modifier.width(110.dp)) { Big(t("Save")) { save() } } }
}
/** What belongs to a home screen that was brought over. Picking a look during setup doesn't change it. */
private val PLACES = listOf("cols", "rows", "free", "dockMax", "dockRows", "dock", "dockSearch") + WALL_KEYS
fun useStyle(set: Map<String, Any>, anim: Map<String, Anim>, say: String?, places: Boolean = true) { val now = set.toMutableMap(); for (k in listOf("textSize", "theme", "motion")) { val v = Store.set[k]; if (v != null) now[k] = v else if (k != "textSize") now.remove(k) }; if (!places) for (k in PLACES) { val v = Store.set[k]; if (v != null) now[k] = v else now.remove(k) }; if (say == null) L.assign(now, anim) else swapAll(now, anim, say) }

// ---------- what you changed ----------
@Composable private fun ChangedPage() {
    val l = ROWS.values.filter { it.kind != Kind.KEPT && All.own(it) && there(it) }; val back = section("walls").rows.any { All.own(it) } && l.none { it.id == "wallpaper" }; val a = CATS.filter { it.id in Store.anim }
    if (l.isEmpty() && a.isEmpty() && !back) return Tx(t("Everything is how it came. What you change is listed here, so you can find it again."), 16f, Modifier.padding(8.dp, 20.dp), c = Pal.t2)
    Grp { if (back) { NavRow(t("Wallpaper"), Walls.names(), "image", one = true) { L.go("walls") }; if (l.isNotEmpty()) Line(57.dp) }
        l.forEachIndexed { i, r -> if (i > 0) Line(57.dp); val v = Store.get(r.id); NavRow(t(r.label), t(r.sec.name) + ": " + if (r.id == "wallpaper") Walls.names() else when (v) { true -> t("On"); false -> t("Off"); is Int -> shown(r, All); else -> optName(v) }, r.sec.icon, one = true) { L.go(r.sec.id, r.id) } }
        a.forEachIndexed { i, c -> if (l.isNotEmpty() || i > 0) Line(57.dp); NavRow(t(c.name), t("Animations") + ": " + catSum(c), c.icon, one = true) { L.go("anim:" + c.id) } } }
}

// ---------- permissions ----------
@Composable private fun PermsPage() {
    val ctx = LocalContext.current; Note(t("Everything works without these except the part each one is for. Tap one to change it."))
    @Composable fun Part(l: List<Perm>) = Grp { l.forEachIndexed { i, p -> if (i > 0) Line(57.dp); val ok = Perms.has(ctx, p.id); NavRow(t(p.name), t(p.why), p.icon, words = if (ok) t("Allowed") else t("Not yet"), good = ok) { L.act?.ask(p.id) } } }
    val first = listOf(Perms.HOME, Perms.NOTIF, Perms.CONTACTS, Perms.LOCATION); Gh(t("Asked during setup")); Part(Perms.ALL.filter { it.id in first }); Gh(t("Asked only when you use them")); Part(Perms.ALL.filter { it.id !in first })
    if (android.os.Build.VERSION.SDK_INT >= 33) { Gh(t("Is a switch grey?")); Grp { Column(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(6.dp)) { Tx(t("Phones do this for some apps that didn't come from a store. Tap the grey switch once and close the message. Then open the page below, tap the three dots at the top and choose Allow restricted settings."), 14.5f, c = Pal.t2); Soft(t("Open this app's page"), Modifier.fillMaxWidth()) { runCatching { ctx.startActivity(Perms.details(ctx)) } } } } }
    Note(t("FluidLauncher never asks for your photos, files, messages or microphone. When you pick a picture, the phone hands over just that one."), Modifier.padding(6.dp, 14.dp))
}

// ---------- locks and decoy mode ----------
@Composable private fun Hero(glyph: String, title: String, text: String, btn: String, f: () -> Unit) = Column(Modifier.fillMaxWidth().padding(14.dp, 26.dp, 14.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(78.dp).clip(round(24)).background(Pal.p), Alignment.Center) { Gl(glyph, 38.dp, Pal.acc) }; Tx(title, 22f, Modifier.padding(top = 18.dp), 700, align = TextAlign.Center); Tx(text, 15.5f, Modifier.widthIn(max = 420.dp).padding(top = 8.dp, bottom = 22.dp), c = Pal.t2, align = TextAlign.Center); Box(Modifier.widthIn(max = 420.dp)) { Big(btn, f = f) }
}
@Composable private fun LocksPage() {
    if (!Locks.hasPin) return Hero("lock", t("Put a PIN on any app"), t("Choose a PIN, then pick the apps that ask for it. You can also lock one by holding its icon."), t("Choose a PIN")) { Pins2.choose(false) { L.go("lockapps") } }
    val c = Locks.locked.size; Grp { NavRow(t("Locked apps"), if (c == 0) t("None yet") else n(c, "%s app", "%s apps"), "layout-grid") { L.go("lockapps") }; Line(57.dp); NavRow(t("Change the PIN"), "", "key-round") { Pins2.choose(false) { L.toast(t("PIN changed")) } }; Line(57.dp)
        NavRow(t("Turn off app locks"), if (Locks.hasDecoy) t("Also turns off decoy mode") else "", "lock-open") { L.ask(t("Turn off app locks?"), if (Locks.hasDecoy) t("Your apps open without a PIN, and decoy mode is turned off too.") else t("Your apps open without a PIN."), Btn(t("Turn off"), true) { Locks.off(); L.toast(t("App locks are off")) }, Btn(t("Cancel"))) } }
}
@Composable private fun DecoyPage() {
    if (!Locks.hasDecoy) return Hero("ghost", t("A second, ordinary home screen"), t("A decoy PIN opens a normal-looking home screen with only the apps you chose. Nothing on it says there is another one."), if (Locks.hasPin) t("Choose a decoy PIN") else t("Choose your own PIN first")) { val second = { Pins2.choose(true) { L.go("decoyapps") } }; if (Locks.hasPin) second() else Pins2.choose(false, second) }
    fun go(arrange: Boolean) = L.ask(if (arrange) t("Arrange the decoy home screen?") else t("Switch to decoy mode?"), t("To come back, open search and type your own PIN."), Btn(if (arrange) t("Arrange it") else t("Switch")) { Locks.enter(); if (arrange) L.main.postDelayed({ L.editMode(true) }, 500) }, Btn(t("Cancel")))
    Grp { NavRow(t("Apps it shows"), n(Locks.show.count { it in Apps.by }, "%s app", "%s apps"), "layout-grid") { L.go("decoyapps") }; Line(57.dp); NavRow(t("Arrange its home screen"), t("Pages, folders and widgets of its own"), "smartphone") { go(true) }; Line(57.dp); NavRow(t("Switch to it now"), "", "play") { go(false) }; Line(57.dp); NavRow(t("Change the decoy PIN"), "", "key-round") { Pins2.choose(true) { L.toast(t("Decoy PIN saved")) } }; Line(57.dp)
        NavRow(t("Turn off decoy mode"), "", "x") { L.ask(t("Turn off decoy mode?"), t("The decoy PIN stops working. The decoy home screen is kept in case you turn it on again."), Btn(t("Turn off"), true) { Locks.offDecoy(); L.toast(t("Decoy mode is off")) }, Btn(t("Cancel"))) } }
    Spacer(Modifier.height(14.dp)); Grp { for ((i, x) in listOf(t("Coming back") to t("Type your own PIN into search. It also works on the PIN pad."), t("Going there") to t("Type the decoy PIN into search, on a locked app or on the home screen lock.")).withIndex()) { if (i > 0) Line(); Column(Modifier.padding(16.dp, 11.dp)) { Tx(x.first, 16f); Tx(x.second, 13.5f, c = Pal.t2) } } }
}

// ---------- pages with every app ----------
@Composable private fun AppList(page: String) {
    var q by remember { mutableStateOf("") }; val pick = page != "oneapp"; val lock = page == "lockapps"; Store.rev; val set: Set<String> = when { lock -> Locks.locked; pick -> Locks.show; else -> Store.world.custom.keys }
    val all = L.visible().filter { !pick || !L.isSelf(it.key) }; val order = remember(page, all) { val s = set.toSet(); all.sortedWith(compareBy({ it.key !in s }, { L.nameOf(it.key).lowercase() })) }; val l = remember(order, q) { order.filter { q.isBlank() || L.nameOf(it.key).contains(q.trim(), true) } }
    fun save(s: Set<String>) { if (lock) Locks.setLocked(s) else Locks.setShow(s) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, (L.inB + 40).dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item { Column(Modifier.widthIn(max = 680.dp)) {
            if (pick) { Note(if (lock) t("Locked apps ask for your PIN or fingerprint.") else t("Only these show up in decoy mode. They open for real, so leave out anything private."))
                val quick = if (lock) t("Private ones") else t("Ordinary ones"); Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(9.dp)) {
                    fun put(s: Set<String>, say: String) { val was = set.toSet(); save(s); L.toast(say) { save(was) } }
                    Soft(quick, Modifier.weight(1f)) { val add = if (lock) all.filter { L.groupOf(it) in listOf("Social", "Photos and video", "Finance", "Health and fitness") }.map { it.key } + listOf("messages", "photos", "mail", "files").mapNotNull { Apps.forUse(it)?.key } else listOf("phone", "browser", "camera", "music", "clock", "maps", "calculator", "store").mapNotNull { Apps.forUse(it)?.key } + all.filter { L.groupOf(it) in listOf("Games", "Books and news", "Information") }.map { it.key }; put(set + add, t("%s added", quick)) }
                    Soft(t("None"), Modifier.weight(1f)) { put(emptySet(), t("None chosen")) } } }
            Field(q, { q = it }, t("Find an app"), Modifier.fillMaxWidth().padding(bottom = 12.dp), "search")
            if (l.isEmpty()) Tx(t("No app has that name."), 16f, Modifier.padding(8.dp, 20.dp), c = Pal.t2)
        } }
        itemsIndexed(l, { _, a -> a.key }) { i, a -> val r = (panel * .75f).dp; val top = if (i == 0) r else 0.dp; val end = if (i == l.lastIndex) r else 0.dp
            Column(Modifier.widthIn(max = 680.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(top, top, end, end)).background(Pal.p)) { if (i > 0) Line(67.dp)
                if (pick) ToggleRow(L.nameOf(a.key), "", a.key in set, a.key) { on -> save(if (on) set + a.key else set - a.key) } else NavRow(L.nameOf(a.key), if (a.key in set) t("Changed") else "", app = a.key) { L.go("app:" + a.key) } } }
    }
}

// ---------- one app ----------
private val LIKED = "heart star house music camera phone mail map-pin book-open gamepad-2 rocket leaf sun moon zap flame cat dog bird car plane bike utensils palette briefcase".split(" ")
private val SKIP = Regex("^(chevron|arrow|circle-|x$|check$|git-|shield-|star-half|ellipsis|copy|trash|minus$|plus$)")
private val FX_AT = ICON.indexOfFirst { it.id == "fx" } - 1
private val APP_ROWS: List<Row> = listOf(Row(Kind.HEAD, "", "Style"), Row(Kind.FACES, "look", "Style", "Default", LOOKS - "Automatic", help = "Starts with the look of all your icons. What you change here is only for this app."),
    Row(Kind.SLIDER, "tintHue", "Tint color", 38, min = 0, max = 360, unit = "hue") { g -> g("look") == "Tinted" }, Row(Kind.SLIDER, "tintSat", "Tint strength", 85, min = 0, max = 100, unit = "%") { g -> g("look") == "Tinted" },
    Row(Kind.CHOICE, "pack", "Icon pack", SAME, listOf(SAME) + PACKS, help = "Take just this icon from another pack.", menu = true)) + ICON.drop(FX_AT) + listOf(
    Row(Kind.HEAD, "", "Size"), Row(Kind.SLIDER, "size", "Icon size", 100, min = 50, max = 150, unit = "%", help = "Only this app, on top of the size of all icons."), Row(Kind.SLIDER, "iconShadow", "Shadow", 20, min = 0, max = 100, unit = "%")) + ICON.take(FX_AT) + listOf(
    Row(Kind.HEAD, "", "Name and badge"), Row(Kind.TOGGLE, "noLabel", "Hide its name", false), Row(Kind.TOGGLE, "noBadge", "No badge", false),
    Row(Kind.HEAD, "", "Gestures"), Row(Kind.CHOICE, "up", "Swipe up on it", SAME, listOf(SAME, "Nothing", "Open its menu", "Edit icon", "Search") + ACTS.drop(2), menu = true), Row(Kind.CHOICE, "anim", "Opens with", SAME, listOf(SAME) + CAT.getValue("open").styles, menu = true))

@Composable private fun AppPage(app: String) {
    val x = remember(app) { One(app) }; val c = L.custom(app); val all = remember { val n = Glyphs.names; LIKED.filter { it in n } + n.filter { it !in LIKED && !SKIP.containsMatchIn(it) } }; var more by remember { mutableStateOf(false) }; var from by remember { mutableStateOf<String?>(null) }; var find by remember { mutableStateOf("") }
    Tx(t("Name"), 14.5f, Modifier.padding(start = 4.dp, bottom = 7.dp), 600, Pal.t2); var name by remember(app) { mutableStateOf(L.nameOf(app)) }
    Field(name, { name = it.take(24); L.change(app, "name", name.trim().takeIf { s -> s.isNotEmpty() && s != Apps.by[app]?.label }) }, Apps.by[app]?.label ?: t("Name"), Modifier.fillMaxWidth(), h = 50.dp)
    Gh(t("Picture")); Grp { Column(Modifier.padding(16.dp, 12.dp)) {
        Tx(t("Choose a picture"), 16f); Tx(t("The app's own, any of these, one from an icon pack, or a photo of yours."), 13.5f, c = Pal.t2)
        fun pic(glyph: String?, photo: String?) { L.change(app, "photo", photo); L.change(app, "glyph", glyph) }
        Tiles(listOf("", "photo") + if (more) all else all.take(26), 44f, Modifier.padding(top = 10.dp)) { g, _ ->
            val on = when (g) { "" -> c["glyph"] == null && c["photo"] == null; "photo" -> c["photo"] != null; else -> c["glyph"] == g }
            Box(Modifier.fillMaxWidth().height(46.dp).clip(round(13)).background(Pal.fill).then(if (on) Modifier.border(2.5.dp, Pal.acc, round(13)) else Modifier).semantics { contentDescription = when (g) { "" -> t("The app's own picture"); "photo" -> t("Your photo"); else -> g.replace('-', ' ') }; selected = on }.tap(role = Role.RadioButton) { when (g) { "" -> pic(null, null); "photo" -> L.act?.pickPhoto(null, 512) { pic(null, it) }; else -> pic(g, null) } }, Alignment.Center) {
                if (g.isEmpty()) IconOf(remember(app, Store.rev) { Icons.look(app, null, { k -> DEFAULTS.getValue(k) }) }, 32f) else Gl(if (g == "photo") "image" else g, 23.dp, if (on) Pal.acc else Pal.t) } }
        if (!more) Quiet(t("Show all %s", all.size), Modifier.fillMaxWidth()) { more = true }
        if (IconPacks.list.isNotEmpty()) { Tx(t("From an icon pack"), 14.5f, Modifier.padding(top = 10.dp, bottom = 8.dp), 600, Pal.t2); Chips(IconPacks.list.map { it.id }, from, name = { IconPacks.nameOf(it) }) { from = if (from == it) null else it; find = "" }
            from?.let { p -> var l by remember(p) { mutableStateOf<List<String>>(emptyList()) }; LaunchedEffect(p) { l = withContext(Icons.pool) { IconPacks.pictures(p) } }; Field(find, { find = it }, t("Find a picture"), Modifier.fillMaxWidth().padding(top = 9.dp), "search", Pal.fill)
                Tiles(l.filter { find.isBlank() || it.contains(find.trim().replace(' ', '_'), true) }.take(60), 44f, Modifier.padding(top = 9.dp)) { n, _ -> val id = "$p|$n"; PackPic(p, n, c["photo"] == id) { pic(null, id) } } } }
    } }
    Cards(APP_ROWS, x, first = false)
    if (!L.isSelf(app)) { Gh(t("Privacy")); Grp { val on = Locks.hasPin && Locks.isLocked(app); ToggleRow(t("Lock this app"), t("Asks for your PIN or fingerprint."), on) { val flip = { Locks.toggle(app) }; if (!Locks.hasPin) Pins2.choose(false) { if (!Locks.isLocked(app)) flip() } else if (on) Pins2.confirm(t("Unlock %s", L.nameOf(app))) { flip() } else flip() } } }
    Quiet(t("Use this look for all icons"), Modifier.fillMaxWidth().padding(top = 14.dp)) { val m = Store.set.toMutableMap(); for (k in ICON_KEYS) c[k]?.let { m[k] = it }; swapAll(m, Store.anim, t("All icons use this look")) }
}

@Composable private fun PackPic(pack: String, n: String, on: Boolean, f: () -> Unit) { var b by remember(pack, n) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(pack, n) { b = withContext(Icons.pool) { IconPacks.picture(pack, n)?.let { d -> android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, 96, 96); d.draw(android.graphics.Canvas(it)) }.asImageBitmap() } } }
    Box(Modifier.fillMaxWidth().height(46.dp).clip(round(13)).background(Pal.fill).then(if (on) Modifier.border(2.5.dp, Pal.acc, round(13)) else Modifier).semantics { contentDescription = n.substringBeforeLast('.').replace('_', ' '); selected = on }.tap(role = Role.RadioButton, f = f), Alignment.Center) { b?.let { Image(it, null, Modifier.size(34.dp)) } } }

// ---------- icon packs ----------
@Composable private fun Icons6(l: List<Look>) = Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (k in l) key(k.app) { IconOf(k, 40f) } }
@Composable private fun PacksPage() {
    val cur = Store.str("pack"); val apps = remember(Apps.all, Store.rev, Locks.version) { val f = listOf("phone", "camera", "browser", "messages", "calendar", "photos").mapNotNull { Apps.forUse(it) }; (f + L.visible()).distinctBy { it.key }.filter { Locks.sees(it.key) } }; val list = PACKS + IconPacks.list.map { it.id }; var spare by remember(cur) { mutableStateOf<String?>(null) }; var name by remember { mutableStateOf("") }; val ctx = LocalContext.current
    fun look(k: String, pack: String, tune: String = Store.str("tune")) = Icons.look(k, null, { id -> when (id) { "pack" -> pack; "look" -> "Default"; "tune" -> tune; else -> Store.get(id) } })
    Grp { list.forEachIndexed { i, p -> if (i > 0) Line(); val mine = p.startsWith("o:"); val sub = if (p in PACKS) t("Comes with the launcher") else { val c = remember(p, IconPacks.shown, Apps.all) { Apps.all.count { IconPacks.has(p, it) } }; if (mine) n(c, "Added by you, %s app covered", "Added by you, %s apps covered") else n(c, "Installed, %s app covered", "Installed, %s apps covered") }
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).semantics(true) { selected = p == cur }.tap(role = Role.RadioButton) { All.put("pack", p) }.padding(16.dp, 11.dp), Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Tx(IconPacks.nameOf(p), 16f); Tx(sub, 13.5f, c = Pal.t2) }; if (p == cur) Gl("check", 19.dp, Pal.acc) }
            // Your own apps in this pack, the ones it covers first.
            val row = remember(p, IconPacks.shown, apps) { (if (p in PACKS) apps else apps.sortedByDescending { IconPacks.has(p, it) }).take(6) }; key(IconPacks.shown) { Icons6(row.map { look(it.key, p) }) } }
            if (mine) IconBtn("trash-2", t("Delete %s", IconPacks.nameOf(p)), c = Pal.t2, gl = 19.dp, size = 48.dp) { L.ask(t("Delete %s?", IconPacks.nameOf(p)), t("Its pictures are removed from the launcher. This can't be undone."), Btn(t("Delete"), true) { if (cur == p) L.set("pack", "Built-in"); IconPacks.remove(p) }, Btn(t("Cancel"))) } } } }
    // Each choice shows what it does to your own apps: some the pack covers, and some it doesn't.
    val own = cur in PACKS; val covered = remember(cur, IconPacks.shown, apps) { if (own) emptyList() else apps.filter { IconPacks.has(cur, it) }.take(3) }
    val others by produceState(emptyList<App>(), cur, IconPacks.shown, apps) { value = withContext(Icons.pool) { val l = apps.filter { own || !IconPacks.has(cur, it) }; (l.asSequence().filter { Icons.loose(it) }.take(6).toList() + l).distinctBy { it.key } } }
    val row = covered + others.take(6 - covered.size); val how = Store.str("tune")
    Gh(t("Fit icons automatically")); Grp {
        for ((i, o) in (if (own) listOf("Only missing", "Off") else TUNE).withIndex()) { if (i > 0) Line(); val on = how == o || own && i == 0 && how != "Off"
            Column(Modifier.fillMaxWidth().semantics(true) { selected = on }.tap(role = Role.RadioButton) { All.put("tune", o) }.padding(16.dp, 11.dp), Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Tx(if (own && i == 0) t("On") else t(o), 16f); Tx(if (own && i == 0) t("Plain icons are centered, resized and get a background") else t(when (o) { "Only missing" -> "Only apps this pack doesn't cover are fitted"; "Every icon" -> "The pack's own icons are fitted too"; else -> "Every icon stays as it was made" }), 13.5f, c = Pal.t2) }; if (on) Gl("check", 19.dp, Pal.acc) }
                key(IconPacks.shown) { Icons6(row.map { look(it.key, cur, o) }) } } }
        val r = ROWS.getValue("tuneBg"); if (r.on?.invoke(Store.get) != false) { Line(); RowView(r, All) } }
    if (!own) Note(if (covered.isEmpty()) t("This pack covers none of your apps.") else t("The first %s are in this pack, the others aren't.", covered.size), Modifier.padding(horizontal = 16.dp))
    if (cur.startsWith("o:")) { val left = remember(cur, IconPacks.shown, Apps.all) { IconPacks.spare(cur) }; if (left.isNotEmpty()) { Gh(t("Not matched to an app")); Grp { Column(Modifier.padding(16.dp, 12.dp)) { Tx(t("Tap a picture, then choose its app."), 13.5f, c = Pal.t2)
        Tiles(left.take(120), 44f, Modifier.padding(top = 10.dp)) { p, _ -> PackPic(cur, p, spare == p) { spare = p; Chooser.now = Choices(t("Use it for"), L.visible().sortedBy { L.nameOf(it.key).lowercase() }.map { "Open " + it.key }, null) { o -> val k = o.toString().drop(5); IconPacks.give(cur, p, k); spare = null; L.toast(t("%s has its new icon", L.nameOf(k))) } } } } } } }
    Gh(t("Add your own")); Grp { Column(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp)) { Field(name, { name = it.take(24) }, t("Name, like My icons"), Modifier.fillMaxWidth(), bg = Pal.fill)
        Big(t("Choose pictures, a .zip or a pack file"), glyph = "plus") { L.act?.openMany { us -> if (us.isEmpty()) return@openMany; L.toast(t("Reading your icons")); val base = name.trim().ifEmpty { t("My icons") }; var nm = base; var k = 2; while (IconPacks.list.any { it.name == nm } || nm in PACKS) nm = "$base ${k++}"
            Icons.pool.executor.execute { val r = runCatching { IconPacks.add(nm, us) }.getOrNull(); L.main.post { if (r == null) L.toast(t("No pictures in there. Choose images, a .zip or a pack file.")) else { name = ""; L.set("pack", r.id); L.toast(n(r.found, "%s app matched", "%s apps matched") + (if (r.spare > 0) ", " + t("%s left to place", r.spare) else "") + if (r.bad > 0) ", " + t("%s couldn't be read", r.bad) else "") } } } } }
        Note(t("Pictures go to the app with the same name as the file, like camera.png. Files stay on your phone. Icon packs you install show up in the list by themselves."), Modifier) } }
}
