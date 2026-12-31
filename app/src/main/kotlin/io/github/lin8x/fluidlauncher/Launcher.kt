package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.SearchManager
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lin8x.fluidlauncher.core.*
import io.github.lin8x.fluidlauncher.ui.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class Toast(val text: String, val undo: (() -> Unit)?)
class Btn(val label: String, val red: Boolean = false, val f: () -> Unit = {})
class Ask(val title: String, val text: String, val buttons: List<Btn>)
/** A long-press menu: what it is for, where its picture is. [list] is true in All apps and search, where the item isn't on the home screen. */
class MenuAt(val item: Item, val at: Box4, val list: Boolean)
class Sheet(val kind: String, val item: Item? = null)
class Leaving(val item: Item, val at: Box4, val cellH: Float) { val p = UiSpring(0f) }

/** What an icon on the home screen is doing: sliding to its cell, or arriving after the phone was unlocked. */
class Node(val item: Item, x: Float, y: Float) { val x = UiSpring(x, .05f); val y = UiSpring(y, .05f); val hop = UiSpring(1f); val arr = UiSpring(1f); val pop = UiSpring(1f); val press = UiSpring(0f); var at = 0; var page = 0; var kind = "join"; var cw = 0f; var owner: Any? = null; var face = Box4(0f, 0f, 1f, 1f); var box = Box4(0f, 0f, 1f, 1f) }

/** The home screen: what is open, what is where, and everything you can do to it. The screens in ui/ only draw it. */
@SuppressLint("StaticFieldLeak")
object Launcher {
    var act: MainActivity? = null
    /** True while the launcher is what you see. */
    var front by mutableStateOf(false)
    val main = Handler(Looper.getMainLooper())

    // ---------- the window ----------
    var W by mutableFloatStateOf(0f); var H by mutableFloatStateOf(0f); var den = 1f
    var inT by mutableFloatStateOf(0f); var inB by mutableFloatStateOf(0f); var inL by mutableFloatStateOf(0f); var inR by mutableFloatStateOf(0f)
    val geo: Geo by derivedStateOf { Store.rev; Geo(max(W, 160f), max(H, 160f), inT, inB, inL, inR, home.dock.size, edit, Ts.all) }
    val home get() = Store.world.home

    // ---------- what is on screen ----------
    var edit by mutableStateOf(false); private set
    val pages: List<PageV> by derivedStateOf {
        Store.rev; val g = geo; val free = Store.on("free"); val out = ArrayList<PageV>()
        home.pages.forEachIndexed { i, p -> if (!p.hide || edit) g.grid.pack(p.items, free).forEachIndexed { o, c -> out += PageV(i, o, c) } }
        out.ifEmpty { listOf(PageV(0, 0, emptyList())) }
    }
    val dock: List<Item> get() { Store.rev; return home.dock.take(Store.int("dockMax")) }
    val pos = UiSpring(0f, .0006f)
    val n get() = pages.size
    val lo get() = if (Store.on("today")) -1 else 0
    val hasLib get() = Store.str("library").let { it == "Both" || it == "Last page" }
    val hi get() = n - 1 + if (hasLib) 1 else 0
    fun near(): Int { val c = hi - lo + 1; var i = pos.to.roundToInt(); if (Store.on("loop")) i = (((i - lo) % c) + c) % c + lo; return i.coerceIn(lo, hi) }
    /** The home page you are on, or the closest one. */
    fun page() = near().coerceIn(0, n - 1)
    private fun srcOf(i: Int) = home.pages[pages[i.coerceIn(0, n - 1)].src]
    /** How far a page is from the middle of the screen, in pages. */
    fun dist(i: Int): Float { val d = i - pos.x; if (!Store.on("loop")) return d; val c = hi - lo + 1; return d - (d / c).roundToInt() * c }
    /** How many pages lie between two pages, the short way round when they go in a circle. */
    fun apart(i: Int, from: Int): Int { val d = i - from; if (!Store.on("loop")) return d; val c = hi - lo + 1; return d - (d / c.toFloat()).roundToInt() * c }
    /** How many pages on each side are built ahead. Only tests change it. */
    var ahead = 3
    /** Waits until no page moves and no finger is down. */
    suspend fun still() { var calm = 0; while (calm < 6) { androidx.compose.runtime.withFrameNanos { }; calm = if (pos.busy || Touch.down) 0 else calm + 1 } }
    /** How much the widgets page or the last page with all apps shows. */
    fun sideOff(): Float { var o = 0f; if (lo < 0) o = max(o, 1 - min(1f, abs(dist(-1)))); if (hasLib) o = max(o, 1 - min(1f, abs(dist(n)))); return o }

    var dotsOn by mutableStateOf(false); private set
    private val hideDots = Runnable { dotsOn = false }
    fun showDots() { dotsOn = true; main.removeCallbacks(hideDots); main.postDelayed(hideDots, 1100) }
    fun goPage(i0: Int, v: Float = 0f) { val i = if (Store.on("loop")) i0 else i0.coerceIn(lo, hi); if (pos.to.roundToInt() != i && Store.on("hapticPage")) Buzz.tick(4); pos.go(i.toFloat(), "page", v); showDots() }

    val nodes = HashMap<String, Node>()
    /** Where an icon is on screen right now, or null when its page isn't showing. */
    fun rectOf(id: String): Box4? { val k = nodes[id] ?: return sideRect(id); val g = geo; return if (k.page == -2) folderRects[id] else if (k.page < 0) k.face.move(g.dockBox.x + k.x.x, g.dockBox.y + k.y.x) else if (k.page == page()) k.face.move(g.mx + k.x.to, g.top + k.y.to) else null }
    val leaving = mutableStateListOf<Leaving>()

    // ---------- names and lists ----------
    fun custom(k: String): Map<String, Any> { Store.rev; return Store.world.custom[k].orEmpty() }
    fun nameOf(k: String): String { Apps.all; val a = Apps.by[k]; return custom(k)["name"] as? String ?: a?.label ?: if (Apps.ready) t("Not installed") else Apps.nameBefore(k) }
    fun visible(): List<App> { Store.rev; Locks.version; val w = Store.world; return Apps.all.filter { it.key !in w.hidden && Locks.sees(it.key) } }
    fun isSelf(k: String) = act != null && Apps.by[k]?.pkg == act!!.packageName
    fun sorted(l: List<App>): List<App> { val u = Store.world.used; return when (Store.str("libSort")) { "Most used" -> l.sortedByDescending { u[it.key] ?: 0 }; "Newest" -> l.sortedByDescending { it.added }; "Color" -> l.sortedBy { Icons.hue(it) }; else -> l.sortedBy { nameOf(it.key).lowercase() } } }
    fun used(l: List<App>) = Store.world.used.let { u -> l.sortedByDescending { u[it.key] ?: 0 } }
    /** What an app is for: the group someone gave it, or the one that was worked out. "" is none. */
    fun groupOf(a: App): String { Store.rev; return Store.world.groups[a.key] ?: a.cat }
    /** Every group an app can be in, with the ones someone made at the end. */
    fun groupNames(): List<String> { Store.rev; return CATEGORIES.drop(2) - Kinds.OTHER + Store.world.groups.values.filter { it.isNotEmpty() && it !in CATEGORIES }.distinct().sorted() }
    fun putInGroup(a: App, g: String) { if (groupOf(a) == g) return; snap(); val m = Store.world.groups; if (g == a.cat) m.remove(a.key) else m[a.key] = g; Store.changed(); toastUndo(if (g.isEmpty()) t("%s is in no group now", nameOf(a.key)) else t("%s is in %s now", nameOf(a.key), t(g))) }
    fun change(k: String, what: String, v: Any?) { val w = Store.world; val m = HashMap(w.custom[k].orEmpty()); if (v == null) m.remove(what) else m[what] = v; if (m.isEmpty()) w.custom.remove(k) else w.custom[k] = m; Store.changed() }

    // ---------- messages ----------
    var toast by mutableStateOf<Toast?>(null); private set
    private val hideToast = Runnable { toast = null }
    fun hideToast() { main.removeCallbacks(hideToast); toast = null }
    fun toast(s: String, undo: (() -> Unit)? = null) { toast = Toast(s, undo); main.removeCallbacks(hideToast); main.postDelayed(hideToast, if (undo != null) 6000 else 2600) }
    fun toastUndo(s: String) = toast(s) { undo() }
    var ask by mutableStateOf<Ask?>(null)
    fun ask(title: String, text: String, vararg b: Btn) { ask = Ask(title, text, b.toList()) }
    var pad by mutableStateOf<PadReq?>(null)

    // ---------- undo ----------
    private val undos = ArrayDeque<String>()
    fun snap() { undos += Store.world.json().toString(); if (undos.size > 40) undos.removeFirst() }
    fun unsnap() { undos.removeLastOrNull() }
    fun undo() {
        val o = World.of(JSONObject(undos.removeLastOrNull() ?: return toast(t("Nothing to undo")))); val w = Store.world
        w.home = o.home; w.hidden.clear(); w.hidden += o.hidden; w.custom.clear(); w.custom.putAll(o.custom); w.groups.clear(); w.groups.putAll(o.groups); if (edit) w.home.pages += Page(); closeFolder(); Store.changed(); clampPage(); toast(t("Undone"))
    }
    private fun clampPage() { if (pos.to > hi || pos.to < lo) pos.set(pos.to.coerceIn(lo.toFloat(), hi.toFloat())) }

    // ---------- first home screen ----------
    private var late = false
    /** The window has a new size. The first home screen waits for this, because it has to know how much fits. */
    fun sized() { if (late && W > 0f) { late = false; appsChanged(true) }; clampPage(); wins.forEach { it.refit() } }
    fun appsChanged(first: Boolean) {
        if (first && W <= 0f) { late = true; Store.rev++; return }
        if (first) { Badges.sift(); if (Store.memo["home"] == null) { if (Store.mine.home.apps().isEmpty()) Store.mine.home = firstHome(Apps.all, false); Store.remember("home", "1"); Store.changed(); pos.set(0f) } }
        newcomers(Apps.all); Store.rev++
    }
    /** Icons, locks and gestures follow an app whose entry got a new name. Gives back how many did. */
    fun heal(have: Set<String>): Int {
        val open = Store.set.filterValues { it is String && it.startsWith("Open ") && '/' in it }; val both = listOf(Store.mine, Store.decoy)
        val m = Heal.moves(both.flatMap { it.keys() } + Locks.keys() + open.values.map { it.toString().drop(5) }, have); if (m.isEmpty()) return 0
        for (w in both) w.rename(m); Locks.rename(m); for ((k, v) in open) m[v.toString().drop(5)]?.let { Store.put(k, "Open $it") }
        Store.replace(Store.mine, Store.decoy); return m.size
    }
    /** The button for when something looks wrong. */
    fun repair() { toast(t("Checking your apps…")); Apps.repair { n ->
        val gone = home.apps().map { it.app }.distinct().count { it !in Apps.by }
        toast(t("%s apps checked, icons drawn again.", Apps.all.size) + (if (n == 1) " " + t("1 was repaired.") else if (n > 1) " " + t("%s were repaired.", n) else "") + (if (gone == 1) " " + t("1 on your home screen isn't installed.") else if (gone > 1) " " + t("%s on your home screen aren't installed.", gone) else ""))
    } }
    fun uninstalled(pkg: String, u: UserHandle) {
        val end = if (u == Apps.me) "" else "@"; fun its(k: String) = k.startsWith("$pkg/") && ('@' in k) == end.isNotEmpty() || k.startsWith("s:$pkg|") && end.isEmpty()
        for (w in listOf(Store.mine, Store.decoy)) { w.home.keep { !its(it.app) }; w.hidden.removeAll { its(it) }; w.recent.removeAll { its(it) } }
        Store.replace(Store.mine, Store.decoy); clampPage()
    }

    fun firstHome(l: List<App>, plain: Boolean): Home {
        val ok = l.associateBy { it.key }; val got = HashSet<String>(); fun use(vararg u: String) = u.mapNotNull { Apps.forUse(it) }.filter { it.key in ok && got.add(it.key) }.map { Item.app(it.key) }
        val dock = if (plain) use("phone", "browser", "camera", "music") else use("phone", "browser", "messages", "music")
        val h = Home(ArrayList(), dock.toMutableList()); val g = geo.grid; val all = ArrayList<Item>()
        all += Item.widget("weather", "S"); all += if (plain) Item.widget("clock", "S") else Item.widget("calendar", "S").also { it.w += listOf("clock", "battery") }
        all += use("calendar", "photos", "camera", "files", "mail", "clock", "maps", "contacts", "calculator", "store", "settings")
        l.firstOrNull { it.pkg == act?.packageName }?.let { if (!plain && got.add(it.key)) all += Item.app(it.key) }
        for (p in g.pack(all, false)) h.pages += Page(p.map { it.item }.toMutableList())
        val rest = l.filter { it.key !in got && it.user == Apps.me && (plain || !it.system) }.sortedBy { it.label.lowercase() }.take(96).map { Item.app(it.key) }
        if (rest.isNotEmpty()) for (p in g.pack(rest, false)) h.pages += Page(p.map { it.item }.toMutableList())
        if (h.pages.isEmpty()) h.pages += Page()
        return h
    }

    // ---------- windows: an app growing out of its icon, or the launcher's settings ----------
    val wins = mutableStateListOf<Win>()
    val topWin get() = wins.lastOrNull { !it.closing }
    val inSettings get() = wins.any { it.id == SELF && !it.closing }

    fun openApp(k: String, from: Box4?, id: String? = null) {
        // Before saying an app is gone, it is looked for again: it may have changed its entry, or Android didn't tell that it's back.
        val a = Apps.by[k] ?: return Apps.seek(k) { x -> if (x != null) openApp(x.key, from, id) else toast(t("This app isn't installed any more")) }
        if (a.pkg == act?.packageName) return openSettings(null, null, from, id)
        if (a.away) { toast(t("Work apps are paused. Turn them on in the phone's settings.")); return }
        if (topWin?.id == k) return; Buzz.tick(5); wins.toList().forEach { it.end() }
        // A shortcut into a locked app is locked too.
        val lock = if (a.shortcut != null) Locks.locked.firstOrNull { it.startsWith(a.pkg + "/") } ?: k else k
        if (Locks.needs(lock)) { val w = Win(k, from, id); wins += w; w.open(); if (Store.str("lockFace") == "Fake error") w.stage = "error" else w.askPin(); return }
        launch(a, from, id)
    }
    fun launch(a: App, from: Box4?, id: String?, old: Win? = null) {
        val w = Store.world; w.used[a.key] = (w.used[a.key] ?: 0) + 1; w.recent.remove(a.key); w.recent.add(0, a.key); while (w.recent.size > 12) w.recent.removeAt(12); Store.counted()
        val c = act ?: return; val split = c.isInMultiWindowMode; val r = from?.let { Rect((it.x * den).toInt(), (it.y * den).toInt(), (it.right * den).toInt(), (it.bottom * den).toInt()) }
        val o = if (split) null else (if (Theme.still) ActivityOptions.makeCustomAnimation(c, android.R.anim.fade_in, R.anim.hold) else ActivityOptions.makeCustomAnimation(c, R.anim.app_in, R.anim.hold)).toBundle()
        Watch.opened(a.pkg); if (!Apps.start(a, r, o)) { old?.close(); toast(t("%s couldn't be opened", nameOf(a.key))); return }
        if (split) { old?.end(); return }
        val win = old ?: Win(a.key, from, id).also { wins += it; it.open() }; win.stage = "app"; win.sent = true
        main.postDelayed({ if (win in wins && !win.closing && !c.covered) win.close() }, 4000)
    }
    /** The launcher is in front again. */
    fun returned() { for (w in wins.toList()) if (w.sent) { if (w.closing) w.end() else { w.p.set(.55f); w.x.set(W / 2); w.y.set(H * .46f); w.close() } }; for (w in wins) if (w.id != SELF) Locks.left(w.id) }

    // ---------- settings pages ----------
    val nav = mutableStateListOf<String>()
    var navRow by mutableStateOf<String?>(null)
    /** Goes up on every visit, so a page can start at the top. */
    var navRev by mutableIntStateOf(0)
    fun openSettings(page: String? = null, row: String? = null, from: Box4? = null, id: String? = null) {
        closeSearch(true); closeSheet(true); closeMenu()
        nav.clear(); var p = page; val l = ArrayList<String>(); while (p != null) { l.add(0, p); p = parentOf(p) }; nav.addAll(l); navRow = row; navRev++
        if (inSettings) return; wins.toList().forEach { it.end() }; val mine = home.pages.getOrNull(pages[page()].src)?.items?.firstOrNull { isSelf(it.app) }
        val w = Win(SELF, from ?: mine?.let { rectOf(it.id) }, id ?: mine?.id); wins += w; w.stage = "settings"; w.open(); if (Locks.needs(SELF)) w.askPin()
    }
    fun go(page: String, row: String? = null) { nav += page; navRow = row }
    fun backInSettings(): Boolean { if (nav.isEmpty()) return false; nav.removeAt(nav.lastIndex); navRow = null; return true }

    // ---------- folders, search, all apps, menus, sheets ----------
    var folder by mutableStateOf<Item?>(null); private set
    var folderFrom by mutableStateOf(Box4(0f, 0f, 60f, 60f)); var folderStyle by mutableStateOf(""); private set
    val fP = UiSpring(0f); var folderOut by mutableStateOf(false); private set
    var nameFolder by mutableStateOf(false)
    /** Settings as one folder has them. */
    fun ofFolder(it: Item): Get { val c = custom("f:" + it.id); return { k -> c[k] ?: Store.get(k) } }
    private fun closed(it: Item) = rectOf(it.id)?.let { r -> val k = if (it.big) 1f else ofFolder(it)("folderIcon") as Int / 100f; Box4(r.cx - r.w * k / 2, r.cy - r.h * k / 2, r.w * k, r.h * k) }
    fun openFolder(it: Item) { if (folder === it && !folderOut) return; closeMenu(); folderFrom = closed(it) ?: Box4(W / 2 - 30, H / 2 - 30, 60f, 60f); folderStyle = st("folder"); folder = it; folderOut = false; fP.set(0f); fP.go(1f, "folder") }
    fun closeFolder() { val f = folder ?: return; if (folderOut) return; closed(f)?.let { folderFrom = it }; folderOut = true; nameFolder = false; fP.go(0f, "folder") { if (folder === f && folderOut) { folder = null; folderOut = false } } }

    val sP = UiSpring(0f); var search by mutableStateOf(false); private set; var query by mutableStateOf("")
    /** True while the field should have the keyboard. */
    var typing by mutableStateOf(false)
    fun readySearch() { if (!search && sP.x < .01f) { query = ""; People.load() } }
    fun openSearch(v: Float = 0f, q: String = "") { if (!search) { query = q; People.load() }; search = true; typing = Store.on("sKeyboard"); sP.go(1f, "search", v) }
    fun closeSearch(now: Boolean = false) { if (!search && sP.x == 0f) return; search = false; typing = false; act?.hideKeys(); if (now) sP.set(0f) else sP.go(0f, mv("search").calm(1.05)) }

    val dP = UiSpring(0f); var drawer by mutableStateOf(false); private set; var drawerQ by mutableStateOf(""); var libQ by mutableStateOf("")
    /** A category opened in All apps: its name, and whether it is in the drawer. */
    var cat by mutableStateOf<Pair<String, Boolean>?>(null)
    var drawerTop = true; var drawerRev by mutableIntStateOf(0); private set
    fun readyDrawer() { if (!drawer && dP.x < .01f) { drawerQ = ""; drawerTop = true; drawerRev++ } }
    fun openDrawer(v: Float = 0f) { readyDrawer(); drawer = true; dP.go(1f, "library", v) }
    fun closeDrawer(now: Boolean = false) { if (!drawer && dP.x == 0f) return; drawer = false; act?.hideKeys(); if (cat?.second == true) cat = null; if (now) dP.set(0f) else dP.go(0f, mv("library").calm(1.05)) }

    var menu by mutableStateOf<MenuAt?>(null); private set
    val mP = UiSpring(0f); var menuOut by mutableStateOf(false); private set
    fun openMenu(it: Item, at: Box4, list: Boolean = false) { Buzz.tick(14); menu = MenuAt(it, at, list); menuOut = false; mP.set(0f); mP.go(1f, "menu") }
    fun closeMenu(now: Boolean = false) { val m = menu ?: return; if (now) { menu = null; menuOut = false; mP.set(0f); return }; if (menuOut) return; menuOut = true; mP.go(0f, mv("menu").calm(1.0)) { if (menu === m && menuOut) { menu = null; menuOut = false } } }

    var sheet by mutableStateOf<Sheet?>(null); private set
    val shP = UiSpring(0f); var sheetOut by mutableStateOf(false); private set; var away by mutableStateOf(false); private set
    fun openSheet(kind: String, it: Item? = null) { sheet = Sheet(kind, it); sheetOut = false; away = false; shP.set(0f); shP.go(1f, "sheet") }
    fun closeSheet(now: Boolean = false) { val s = sheet ?: return; act?.hideKeys(); if (now) { sheet = null; sheetOut = false; shP.set(0f); return }; if (sheetOut) return; sheetOut = true; shP.go(0f, mv("sheet").calm(1.05)) { if (sheet === s && sheetOut) { sheet = null; sheetOut = false } } }

    var bare by mutableStateOf(false)
    var setup by mutableStateOf<String?>(null)

    /** One step back. False when there is nothing left to close. */
    fun back(): Boolean {
        val p = pad; when {
            ask != null -> { val a = ask!!; ask = null; a.buttons.last().f() }
            io.github.lin8x.fluidlauncher.ui.TryOut.open -> io.github.lin8x.fluidlauncher.ui.TryOut.cancel()
            p != null -> p.cancel?.invoke() ?: return true
            menu != null && !menuOut -> closeMenu()
            sheet != null && !sheetOut -> closeSheet()
            topWin != null -> { val w = topWin!!; if (!(w.id == SELF && w.pad == null && backInSettings())) w.close() }
            setup != null -> Setup.back()
            search -> closeSearch(); cat != null -> cat = null; drawer -> closeDrawer(); folder != null && !folderOut -> closeFolder()
            place != null -> place = null; edit -> editMode(false); bare -> bare = false; near() != 0 -> goPage(0); else -> return false
        }
        return true
    }
    /** The home button while the launcher is already in front. */
    fun homePressed() {
        when { setup != null || pad != null -> {}; ask != null -> ask = null; io.github.lin8x.fluidlauncher.ui.TryOut.open -> io.github.lin8x.fluidlauncher.ui.TryOut.cancel(); menu != null -> closeMenu(); sheet != null -> closeSheet(); topWin != null -> topWin!!.close(); folder != null -> closeFolder(); search -> closeSearch(); drawer -> closeDrawer(); edit -> editMode(false); near() != 0 && Store.str("gHome") == "First page" -> goPage(0); else -> act(Store.str("gHome")) }
    }
    /** Home was pressed in another app: whatever was left open here goes, and an app window still closes into its icon. */
    fun homeFrom() { if (setup != null || pad != null) return; io.github.lin8x.fluidlauncher.ui.TryOut.cancel(); closeMenu(true); closeSheet(true); closeSearch(true); closeDrawer(true); cat = null; ask = null; if (inSettings) editMode(false); wins.filter { !it.sent }.forEach { it.end() } }
    fun closeAll() {
        io.github.lin8x.fluidlauncher.ui.TryOut.cancel(); closeMenu(true); closeSheet(true); closeSearch(true); closeDrawer(true); place = null; bare = false; pad = null; ask = null; cat = null; D = null; wins.toList().forEach { it.end() }; nav.clear(); folder = null; folderOut = false; fP.set(0f); if (edit) editMode(false)
    }
    /** After trading home screens. */
    fun arriveNew() { undos.clear(); tidied = null; nodes.clear(); pos.set(0f); Store.rev++; main.post { arrive() } }

    // ---------- what gestures do ----------
    /** What a swipe down does that starts at [x]: each side can have its own. */
    fun downAt(x: Float): String { val side = if (!Store.on("gSplit")) null else if (x < W / 3) "gDownL" else if (x > W * 2 / 3) "gDownR" else null; return side?.let { Store.str(it) }?.takeIf { it != MIDDLE } ?: Store.str("gDown") }
    fun act(a: String) {
        if (a == "Nothing") return; Buzz.tick(8)
        when (a) {
            "Search" -> openSearch(); "All apps" -> if (Store.str("library") == "Last page" && !Store.on("loop")) goPage(hi) else openDrawer()
            "Quick panel" -> openSheet("quick"); "Edit home screen" -> editMode(true); "Launcher settings" -> openSettings()
            "Lock the phone" -> if (!ScreenLockService.lock()) act?.need(listOf(Perms.ACCESS), t("Lock the phone with a gesture?")) { ScreenLockService.lock() }
            "Notifications" -> act?.shade(false); "Phone's quick settings" -> act?.shade(true); "First page" -> goPage(0); "Next page" -> goPage((page() + 1) % n)
            "Widgets page" -> if (Store.on("today")) goPage(-1) else toast(t("The widgets page is off. Turn it on in Settings, Home screen."))
            "Page overview" -> openSheet("pages"); "Tidy up" -> openSettings("tidy"); "Add a widget" -> { editMode(true); if (edit) openSheet("gallery") }
            "Last app" -> Store.world.recent.firstOrNull { it in Apps.by && Locks.sees(it) }?.let { openApp(it, null) }
            "Next wallpaper" -> Walls.next()
            "Light or dark theme" -> set("theme", if (Theme.dark) "Light" else "Dark"); "Hide or show all icons" -> bare = !bare; "Decoy mode" -> Locks.enter()
            else -> if (a.startsWith("Open ")) openApp(a.drop(5), null)
        }
    }

    private val WALL_SET = WALL_KEYS + listOf("wA", "wB", "wC", "wD", "wallSat", "wallDark", "phoneWall")
    /** Changes a setting. Some belong together, so changing one keeps the other working. */
    fun set(k: String, v: Any) {
        when (k) {
            "library" -> { val up = v == "Both" || v == "Swipe up"; if (up && Store.str("gUp") != "All apps") Store.put("gUp", "All apps"); if (!up && Store.str("gUp") == "All apps") Store.put("gUp", "Nothing") }
            "gUp" -> if (Store.str("library") in listOf("Both", "Last page")) Store.put("library", if (v == "All apps") "Both" else "Last page")
            "free" -> if (v == true) geo.grid.freeze(home) else home.pages.forEach { p -> p.items.forEach { it.cell = null } }
        }
        Store.put(k, v); if (k == "free") Store.changed(); clampPage(); act?.applied(k); if (k in WALL_SET) Walls.chosen(); if (k == "wallLive" && v == true) Walls.askLive()
    }

    /** Trades all settings at once: a ready-made style, a settings code, a reset. */
    fun assign(set: Map<String, Any>, anim: Map<String, Anim>) {
        val wall = WALL_KEYS.map { Store.get(it) }; val was = Store.on("free"); if (!was && set["free"] == true) geo.grid.freeze(home); Store.assign(set, anim)
        if (was && !Store.on("free")) home.pages.forEach { p -> p.items.forEach { it.cell = null } }; Store.changed(); clampPage(); act?.applied("")
        if (WALL_KEYS.any { it in set } && wall != WALL_KEYS.map { Store.get(it) }) Walls.chosen()
    }

    // ---------- arriving after unlocking ----------
    val wz = UiSpring(0f)
    fun arrive(wait: Int = 0) {
        val g = geo; val a = Store.anim["arrive"] ?: Anim(); val stag = a.stagger ?: 22; val order = a.order ?: "From the middle"; val m = mv("arrive"); val pg = page()
        nodes.values.filter { it.page == -1 || it.page == pg }.forEachIndexed { i, k ->
            val r = if (k.page < 0) Box4(g.dockBox.x + k.x.to, g.dockBox.y + k.y.to, g.dockIcon, g.dockIcon) else Box4(g.mx + k.x.to, g.top + k.y.to, k.box.w, k.box.h); val x = r.cx - W / 2; val y = r.cy - H / 2; val d = hypot(x, y) / 100
            val dl = when (order) { "From the edges" -> max(0f, 5 - d); "Top to bottom" -> (y + H / 2) / 100; "Bottom to top" -> (H / 2 - y) / 100; "All at once" -> 0f; "Random" -> (i * 37 % 11) / 1.5f; else -> d } * stag * 1.4f
            k.at = i; k.arr.set(0f); k.arr.go(1f, Move(m.off, m.r, m.z, m.delay + (wait + dl) / 1000.0 / m.speed, m.curve, m.speed))
        }
        if (st("wall") != "Still") { wz.set(1f); wz.go(0f, "arrive") }
    }

    // ---------- editing ----------
    fun editMode(on: Boolean) {
        if (edit == on) return; if (on && Store.on("lockLayout")) return toast(t("The layout is locked. Unlock it in Settings, Home screen.")); closeMenu(true); Buzz.tick(if (on) 14 else 5); place = null; bare = false
        if (on) { if (Store.on("free")) geo.grid.freeze(home); home.pages += Page(); edit = true; Store.rev++ } else {
            val cur = near(); val keep = if (cur in 0 until n) srcOf(cur) else null; home.pages.removeAll { it.items.isEmpty() }; if (home.pages.isEmpty()) home.pages += Page(); if (home.pages.all { it.hide }) home.pages[0].hide = false
            edit = false; Store.changed(); if (cur >= 0 && sideOff() < .5f) { val k = pages.indexOfFirst { home.pages[it.src] === keep }; pos.set((if (k < 0) min(cur, n - 1) else max(k, min(cur, n - 1).takeIf { i -> home.pages[pages[i].src] === keep } ?: k)).toFloat()) } else clampPage(); closeSheet(); showDots(); newcomers(Apps.all)
        }
    }

    /** Apps that were installed since the last look get an icon. It waits while someone is moving things around. */
    fun newcomers(all: List<App>) {
        val l = all.filter { it.user == Apps.me }; val top = l.maxOfOrNull { it.added } ?: return
        // The first look only notes what is there, also during setup, so an app installed right after it isn't missed.
        val seen = Store.memo["newSeen"]?.toLongOrNull() ?: return Store.remember("newSeen", top.toString())
        if (top <= seen || Store.memo["home"] == null || W <= 0f || edit || D != null || setup != null) return
        Store.remember("newSeen", top.toString()); if (Store.mineGet("newApps") != true) return
        val w = Store.mine; val have = w.home.apps().mapTo(HashSet()) { it.app }; val cats = all.associate { it.key to (w.groups[it.key] ?: it.cat) }
        val got = l.filter { it.added > seen && !it.system && !isSelf(it.key) && it.key !in have && it.key !in w.hidden }.sortedBy { it.added }.map { Item.app(it.key) }; if (got.isEmpty()) return
        val say = front && !Locks.decoy; if (say) snap(); val free = Store.mineGet("free") == true; var into: Item? = null
        for (x in got) into = geo.grid.addNew(w.home, x, Store.mineGet("newWhere").toString(), free) { cats[it].orEmpty() }
        Store.replace(w, null); if (!say) return
        got.forEach { appear(it.id) }; val name = all.first { it.key == got[0].app }.label
        toastUndo(if (got.size > 1) t("%s new apps are on your home screen", got.size) else into?.let { t("%s is in the folder “%s”", name, it.name) } ?: t("%s is on your home screen", name))
    }

    // ---------- tidying up ----------
    /** The home screen from before the last tidy up. */
    var tidied by mutableStateOf<String?>(null); private set
    /** The pages as they are now, and what works out the new ones. That can run in the background. */
    fun tidy(): Pair<List<List<Cell>>, () -> TidyPlan> {
        val g = geo.grid; val free = Store.on("free"); val now = home.pages.filter { !it.hide && it.items.isNotEmpty() }.flatMap { g.pack(it.items, free) }; val dock = home.dock.toList()
        val u = Store.world.used; val by = u.filterValues { it > 0 }.entries.sortedBy { it.value }.map { it.key }; val use = by.withIndex().associate { (i, k) -> k to (i + 1f) / by.size }
        val apps = Apps.by; val own = HashMap(Store.world.groups); val names = (home.apps().map { it.app }).associateWith { nameOf(it) }
        val facts = TidyFacts({ own[it] ?: apps[it]?.cat.orEmpty() }, { use[it] ?: 0f }, { if (it.isApp) names[it.app].orEmpty() else it.name }, { k -> apps[k]?.let { Icons.hue(it) } ?: 999f }, { if (it in CATEGORIES) t(Kinds.short(it)) else it })
        val o = TidyWish(Store.int("tidyLevel"), TIDY_DO.filter { Store.on(it.id) }.map { it.way }, Store.str("tidyGather"), Store.on("tidyWidgets"), Store.on("tidyDock"), Store.on("tidyFirst"), Store.on("tidyFolders"), free, Store.int("tidyRows"), Store.int("tidyWids"))
        return now to { Tidy(g, facts, o).plan(now, dock) }
    }
    fun tidyWords(p: TidyPlan): String {
        if (!p.any) return t("Already tidy at this step. Nothing would move."); val l = ArrayList<String>(); val d = p.after - p.before
        if (p.moved > 0) l += if (p.moved == 1) t("1 thing moves") else t("%s things move", p.moved)
        if (p.made.size == 1) l += t("new folder %s", p.made[0]) else if (p.made.size > 1) l += t("%s new folders", p.made.size)
        if (d < 0) l += if (d == -1) t("1 page less") else t("%s pages less", -d) else if (d > 0) l += if (d == 1) t("1 page more") else t("%s pages more", d)
        return l.joinToString(", ").replaceFirstChar { it.uppercase() }
    }
    /** Goes home first, so you see everything glide to its new place. */
    private fun atHome(f: () -> Unit) { closeMenu(true); closeSheet(true); if (edit) editMode(false); val w = topWin; w?.close(); main.postDelayed(f, if (w == null) 0 else (520 * min(2f, slow)).toLong()) }
    fun tidyUp() = atHome {
        val p = tidy().second(); if (!p.any || edit) return@atHome
        snap(); tidied = home.json().toString(); val h = home; val hidden = h.pages.filter { it.hide }; val free = Store.on("free")
        h.pages.clear(); h.pages += p.pages.map { l -> Page(l.sortedBy { it.r * 100 + it.c }.map { c -> c.item.also { it.cell = if (free) c.r * 100 + c.c else null } }.toMutableList()) } + hidden
        h.dock.clear(); h.dock += p.dock; Store.changed(); clampPage(); showDots(); toast(t("Tidied up")) { undo(); tidied = null }
    }
    /** Back to before the last tidy up. Apps that came or went since then stay as they are. */
    fun tidyBack() = atHome {
        val old = Home.of(JSONObject(tidied ?: return@atHome)); tidied = null; snap(); val now = home; val had = now.apps().mapTo(HashSet()) { it.app }
        old.keep { !it.isApp || it.app in had || it.app in Apps.by }; old.side = now.side; val have = old.apps().mapTo(HashSet()) { it.app }
        for (k in had - have) geo.grid.addNew(old, Item.app(k), "After the last icon", Store.on("free")) { "" }
        Store.world.home = old; Store.changed(); clampPage(); toastUndo(t("Back to how it was"))
    }

    fun add(k: String) { snap(); val x = Item.app(k); val l = home.pages.last { !it.hide }; if (Store.on("free")) geo.grid.putNext(home, x, home.pages.indexOf(l)) else l.items += x; Store.changed(); appear(x.id); toastUndo(t("%s added to the last page", nameOf(k))) }
    /** Lets something new grow in once it is on screen. */
    fun appear(id: String) = main.post { nodes[id]?.pop?.let { it.set(0f); it.go(1f, "remove") } }
    fun leave(it: Item) { val r = rectOf(it.id) ?: return; val l = Leaving(it, r, r.h); leaving += l; l.p.go(1f, mv("remove").calm(1.0)) { leaving -= l } }

    fun remove(it: Item) {
        val go = { snap(); if (Store.on("free") && !edit) { val p = page(); geo.grid.freeze(home); Store.rev++; if (p >= n) clampPage() }; if (folder == null) leave(it); home.take(it.id); home.keep { true }; if (folder?.items?.isEmpty() == true) closeFolder(); Store.changed(); if (it.isWidget) it.w.forEach { w -> Widgets.dropLater(w) }; if (it.app.startsWith("s:")) main.postDelayed({ if (Store.mine.home.apps().none { x -> x.app == it.app } && Store.decoy.home.apps().none { x -> x.app == it.app }) Apps.unpin(it.app) }, 60_000); Buzz.tick(8); toastUndo(t("%s removed", if (it.isApp) nameOf(it.app) else if (it.isFolder) it.name else t("Widget"))) }
        val a = Apps.by[it.app]
        when { it.isWidget -> go(); it.isFolder -> ask(t("Remove “%s”?", it.name), t("Its %s apps stay in All apps.", it.items.size), Btn(t("Remove folder"), true, go), Btn(t("Cancel")))
            else -> { val b = ArrayList<Btn>(); if (a != null && !a.system && a.shortcut == null && !isSelf(a.key)) b += Btn(t("Uninstall app"), true) { Apps.uninstall(a) }; b += Btn(t("Remove from home screen"), f = go); b += Btn(t("Cancel")); ask(t("Remove “%s”?", nameOf(it.app)), t("Taking it off the home screen keeps it in All apps."), *b.toTypedArray()) } }
    }
    fun hide(k: String) { snap(); Store.world.hidden += k; home.keep { it.app != k }; if (folder?.items?.isEmpty() == true) closeFolder(); Store.changed(); toastUndo(t("%s is hidden. Find it in Settings, Privacy and hidden apps.", nameOf(k))) }
    fun show(k: String) { Store.world.hidden -= k; Store.changed() }
    /** Finds room for something that got bigger, when icons may be placed anywhere. */
    fun fit(it: Item) { val p = home.pages.firstOrNull { p -> p.items.any { x -> x.id == it.id } } ?: return; val c = it.cell ?: return; val g = geo.grid; if (g.putFree(p.items, it, c % 100, c / 100)) return; val spill = ArrayList<Item>(); g.putFree(p.items, it, c % 100, c / 100, null, spill); for (x in spill) { p.items.remove(x); g.putNext(home, x, home.pages.indexOf(p) + 1) } }
    /** Turns a stack of widgets. */
    fun turn(it: Item, d: Int) { if (it.w.size < 2) return; it.at = (it.at + d + it.w.size) % it.w.size; turned = it.id to d; if (Store.on("hapticPage")) Buzz.tick(4); Store.changed() }
    var turned: Pair<String, Int> = "" to 1

    // ---------- dragging ----------
    class Drag(val item: Item, val face: Box4, val ox: Float, val oy: Float, x: Float, y: Float) {
        var x by mutableFloatStateOf(x); var y by mutableFloatStateOf(y); var tilt by mutableFloatStateOf(0f); val lift = UiSpring(0f); var k0 = 1f; var fresh = false; var off by mutableStateOf(false); var key: String? = null; var wait: Runnable? = null
        /** What happens once the finger rests here, until it has happened. */
        var go: (() -> Unit)? = null
        /** When the finger last moved fast, and where it was. */
        var fast = 0L; var seen = 0L; var lx = x; var ly = y
        /** Where the last change was made. Nothing moves again until the finger has really gone somewhere else. */
        var put: Pair<Float, Float>? = null; var full = false; var spot: Triple<Int, Int, Int>? = null
        /** The side whose next page is about to come, and how many pages were turned in a row. */
        var edge by mutableIntStateOf(0); var turns = 0
        var target by mutableStateOf<Item?>(null); val base = home.pages.associate { p -> p to p.items.associate { it.id to it.cell } }
        /** Flying to its place after you let go. */
        var end by mutableStateOf<Box4?>(null); val fly = UiSpring(0f); var gone = false
    }
    var D by mutableStateOf<Drag?>(null)
    /** Placing by tapping: a widget waiting for a spot. */
    var place by mutableStateOf<Item?>(null)

    fun startDrag(it: Item, x: Float, y: Float) { if (!edit) editMode(true); if (!edit || home.where(it.id) == null) return; val r = (if (folder != null && !folderOut) folderRects[it.id] else null) ?: rectOf(it.id) ?: Box4(x - 30, y - 30, 60f, 60f); snap(); closeMenu(true); grab(it, r, x, y) }
    private fun grab(it: Item, r: Box4, x: Float, y: Float) { D = Drag(it, r, x - r.x, y - r.y, x, y).also { it.lift.go(1f, "drag") }; Buzz.tick(10) }
    /** Drags in something that isn't on the home screen yet: a widget from the picker, an app from All apps. */
    fun bring(it: Item, r: Box4, x: Float, y: Float): Boolean {
        if (Store.on("lockLayout")) { toast(t("The layout is locked. Unlock it in Settings, Home screen.")); return false }
        editMode(true); snap(); grab(it, r, x, y); val d = D!!; d.fresh = true; if (near() !in 0 until n) goPage(page()); val g = geo; val w = if (it.isWidget) g.grid.span(it).first * g.cw - (g.cw - g.icon) else g.icon; d.k0 = min(1f, w / r.w); if (sheet != null) away = true; if (drawer) closeDrawer(); if (search) closeSearch(); return true
    }

    /** Where the icons of the open folder are. */
    val folderRects = HashMap<String, Box4>(); var folderBox = Box4(0f, 0f, 0f, 0f)

    fun moveDrag(x: Float, y: Float, vx: Float) {
        val d = D ?: return; if (d.end != null) return; d.x = x; d.y = y; d.tilt = lerp(d.tilt, (vx / 60).coerceIn(-26f, 26f) * sz("drag"), .25f)
        val now = SystemClock.uptimeMillis(); if (now > d.seen) { if (hypot(x - d.lx, y - d.ly) / (now - d.seen) > .45f) d.fast = now; d.seen = now; d.lx = x; d.ly = y }
        if (d.fresh && y < geo.top * .9f) { wait(d, null); d.edge = 0; d.off = true; return }; d.off = false; aim(d)
    }

    /** Which side's next page the finger asks for: -1, 0 or 1. An icon only has to reach the side, the finger doesn't have to touch it. */
    private fun side(d: Drag): Int {
        val g = geo; val it = d.item; val cx = d.x - d.ox + d.face.w / 2; val cy = d.y - d.oy + d.face.h / 2; val k = g.dockBox
        val z = if (g.hasDock && g.side && k.has(cx, cy)) 14f else min(max(30f, g.mx + g.cw * .28f) * Store.int("dragEdge") / 100f, g.mx + g.cw * .42f)
        val half = d.face.w * d.k0 / 2; val wide = it.isWidget || it.big
        val l = d.x < 14 || if (wide) cx - half < -g.cw * .3f else min(d.x, cx) < z; val r = d.x > W - 14 || if (wide) cx + half > W + g.cw * .3f else max(d.x, cx) > W - z
        return if (l && near() > 0) -1 else if (r && near() < n - 1) 1 else 0
    }

    /** Decides what the finger is over, and what should happen when it rests there. */
    private fun aim(d: Drag, turn: Boolean = true, join: Boolean = true) {
        val g = geo; val it = d.item; val x = d.x; val y = d.y; val cx = x - d.ox + d.face.w / 2; val cy = y - d.oy + d.face.h / 2; val still = d.put?.let { (a, b) -> hypot(a - cx, b - cy) < min(g.cw, g.ch) * .3f } == true
        fun did() { d.put = cx to cy; changed() }
        val f = folder
        if (f != null && !folderOut) {
            val b = folderBox; val inside = x > b.x - 10 && x < b.right + 10 && y > b.y - 30 && y < b.bottom + 20; d.edge = 0
            if (!inside) return wait(d, "out", 260) { home.take(it.id); srcOf(page()).items += it; closeFolder(); home.keep { true }; d.put = null; changed() }
            val over = f.items.firstOrNull { o -> o !== it && folderRects[o.id]?.let { r -> abs(r.cx - cx) < r.w * .6f && abs(r.cy - cy) < r.h * .6f } == true }; if (over == null || still) return wait(d, null)
            return wait(d, "f" + over.id, 170) { val i = f.items.indexOf(over); home.take(it.id); f.items.add(i.coerceIn(0, f.items.size), it); did() }
        }
        if (turn) {
            d.edge = side(d); if (d.edge == 0) d.turns = 0
            else return wait(d, if (d.edge < 0) "L" else "R", if (d.turns == 0) 380 else 650) { goPage(page() + d.edge); d.turns++; d.key = null; d.put = null; d.spot = null; main.postDelayed({ if (D === d && d.end == null) aim(d) }, 300) }
        }
        val k = g.dockBox
        if (g.hasDock && !it.isWidget && cx > k.x - 10 && cx < k.right + 10 && cy > k.y - 8 && cy < k.bottom + 20) {
            val w = home.where(it.id); val cnt = home.dock.size + if (w?.dock == true) 0 else 1; if (cnt > Store.int("dockMax")) return wait(d, null)
            val p = if (g.side) cy - k.y else cx - k.x; val per = if (g.dRows > 1) g.per else cnt; val a = min(per, cnt); val i = ((p / g.len * (a + if (g.search != "Off") 1 else 0) - g.shift).toInt().coerceIn(0, a - 1) + if (g.dRows > 1 && cy - k.y > k.h / 2) per else 0).coerceIn(0, cnt - 1)
            if (w?.dock == true && (w.i == i || still)) return wait(d, null)
            return wait(d, "d$i", 120) { home.take(it.id); home.dock.add(i.coerceAtMost(home.dock.size), it); it.cell = null; d.spot = null; did() }
        }
        val v = pages[page()]; val list = home.pages[v.src].items; val gx = (cx - g.mx) / g.cw; val gy = (cy - g.top) / g.ch; val col = gx.toInt().coerceIn(0, g.cols - 1); val row = gy.toInt().coerceIn(0, g.rows - 1); val free = Store.on("free")
        fun on(c: Cell) = col >= c.c && col < c.c + c.w && row >= c.r && row < c.r + c.h
        val at = v.cells.firstOrNull { it.item !== d.item && on(it) }
        if (at != null && join) {
            // The middle of an icon adds to it, everything around it makes room. Once chosen, the middle holds on a little.
            val ax = g.mx + (at.c + at.w / 2f) * g.cw; val ay = g.top + (at.r + at.h / 2f) * g.ch - if (g.labels) 9 else 0; val key = "m" + at.item.id; val held = d.key == key; val far = hypot(ax - cx, ay - cy); val close = if (at.item.isWidget || at.item.big) far < min(at.w * g.cw, at.h * g.ch) * (if (held) .42f else .3f) else far < g.icon * if (held) .66f else .4f; val how = Store.str("dragJoin")
            if (close && (it.isApp && (at.item.isFolder && how != "Never" || at.item.isApp && how == "Folders and apps") || stacks(it, at))) return wait(d, key, if (at.item.isFolder) 260 else 420) { d.target = at.item; Buzz.tick(8) }
        }
        if (free) {
            val (w, h) = g.grid.span(it); val rc = gx - w / 2f; val rr = gy - h / 2f; val o = d.spot?.takeIf { (p, c, r) -> p == v.src && abs(rc - c) < .62f && abs(rr - r) < .62f }
            val c0 = o?.second ?: rc.roundToInt().coerceIn(0, g.cols - w); val r0 = o?.third ?: rr.roundToInt().coerceIn(0, g.rows - h)
            if (it.cell == r0 * 100 + c0 && home.where(it.id)?.list === list) { d.spot = Triple(v.src, c0, r0); return wait(d, null) }
            return wait(d, "e${v.src},$c0,$r0", if (at != null) 240 else 90) { val was = home.where(it.id); val same = was?.list === list; if (!same) { home.take(it.id); list += it }; if (g.grid.putFree(list, it, c0, r0, d.base[home.pages[v.src]])) d.spot = Triple(v.src, c0, r0) else { d.full = true; if (!same) { list.remove(it); was?.list?.add(was.i.coerceAtMost(was.list.size), it) } }; did() }
        }
        // Over the gap that was made for it: it is already where it should be.
        if (still || v.cells.any { it.item === d.item && on(it) }) return wait(d, null)
        wait(d, if (at != null) "c${at.item.id}" else "e${v.src}", if (at != null) 240 else 120) { val w = home.where(it.id); if (w?.list === list && at == null && w.i == list.size - 1) return@wait; val i = if (at != null) list.indexOf(at.item) else list.size; home.take(it.id); list.add(i.coerceIn(0, list.size), it); did() }
    }
    /** Whether one widget can go on another: it takes that one's size, so it has to fit. */
    private fun stacks(it: Item, at: Cell) = it.isWidget && at.item.isWidget && (it.size == "W") == (at.item.size == "W") && it.w.all { w -> val (a, b) = Widgets.least(w, geo.cw, geo.ch); a <= at.w && b <= at.h }
    private fun changed() { Store.changed(); Buzz.tick(3) }
    private fun wait(d: Drag, key: String?, ms: Int = 0, f: () -> Unit = {}) { if (d.key == key) return; d.key = key; d.full = false; d.wait?.let { main.removeCallbacks(it) }; d.target = null; d.go = if (key == null) null else f; if (key != null) arm(d, (ms * min(1.6f, slow)).toLong()) }
    /** Waits for the finger to rest: nothing moves out of the way of something that is only passing by. */
    private fun arm(d: Drag, ms: Long) { d.wait = Runnable { if (D === d && d.end == null) { if (SystemClock.uptimeMillis() - d.fast < 80) arm(d, 80) else act(d) } }.also { main.postDelayed(it, ms) } }
    private fun act(d: Drag) { val f = d.go ?: return; d.go = null; f() }

    /** Puts something where you let go. False when the page has no room. */
    private fun dropAt(it: Item, cx: Float, cy: Float): Boolean {
        val g = geo; val v = pages[page()]; val pg = home.pages[v.src]; val list = pg.items
        if (Store.on("free")) {
            val (w, h) = g.grid.span(it); val c = ((cx - g.mx) / g.cw - w / 2f).roundToInt(); val r = ((cy - g.top) / g.ch - h / 2f).roundToInt(); home.take(it.id); list += it
            if (!g.grid.putFree(list, it, c, r)) { val spill = ArrayList<Item>(); g.grid.putFree(list, it, c, r, null, spill); for (x in spill) { list.remove(x); g.grid.putNext(home, x, home.pages.indexOf(pg) + 1) } }
            return true
        }
        val gx = (cx - g.mx) / g.cw; val gy = (cy - g.top) / g.ch; val at = v.cells.firstOrNull { c -> c.item !== it && gx >= c.c && gx < c.c + c.w && gy >= c.r && gy < c.r + c.h }; home.take(it.id)
        list.add(if (at != null) (list.indexOf(at.item) + if (gx - at.c > at.w / 2f) 1 else 0).coerceIn(0, list.size) else list.size, it); return true
    }
    fun placeHere(x: Float, y: Float) { val it = place ?: return; place = null; snap(); if (near() !in 0 until n) goPage(page()); dropAt(it, x, y); Store.changed(); appear(it.id); toastUndo(t("Widget added")); settle(it) }
    /** Connects a new widget of another app once it has its place. The phone may ask first. */
    fun settle(it: Item) {
        val w = it.now; if (!it.isWidget || !Widgets.waiting(w)) return; val i = Widgets.offered?.takeIf { o -> o.provider == Widgets.provider(w) } ?: Widgets.find(w) ?: return; val a = act ?: return
        main.postDelayed({ Widgets.connect(a, i) { new -> val n = it.w.indexOf(w); if (new != null && n >= 0) it.w[n] = new else { if (it.w.size > 1) { it.w.remove(w); it.at = 0 } else home.take(it.id); toast(t("The widget wasn't added")) }; Store.changed() } }, 350)
    }

    fun endDrag() {
        val d = D ?: return; if (d.end != null) return; d.wait?.let { main.removeCallbacks(it) }; val it = d.item; d.edge = 0; if (d.fresh) closeSheet(true)
        if (d.off) { unsnap(); home.take(it.id); Store.changed(); if (it.isWidget) it.w.forEach { w -> Widgets.drop(w) }; d.gone = true; d.end = d.face.move(d.x - d.ox - d.face.x, d.y - d.oy - d.face.y); d.fly.go(1f, "remove") { D = null }; toast(t("Nothing was added")); return }
        // Let go before resting: it still lands where the finger is, also on a page that has only just come.
        if (d.target == null && (folder == null || folderOut)) { aim(d, false); val m = d.key?.takeIf { d.go != null && it[0] == 'm' }?.drop(1); val o = m?.let { id -> home.where(id) }?.let { w -> w.list[w.i] }; if (o?.isFolder == true) d.target = o else { if (m != null) aim(d, false, false); act(d) } }
        // No room on that page: it still goes there, and what is in the way moves on to the next page.
        if (d.target == null && d.full && (folder == null || folderOut)) { dropAt(it, d.x - d.ox + d.face.w / 2, d.y - d.oy + d.face.h / 2); Store.changed() }
        val tg = d.target
        if (tg == null && home.where(it.id) == null) { dropAt(it, d.x - d.ox + d.face.w / 2, d.y - d.oy + d.face.h / 2); Store.changed() }
        var to = it
        if (tg != null) {
            home.take(it.id); it.cell = null
            if (tg.isFolder) { tg.items += it; to = tg } else if (tg.isWidget) { tg.at = tg.w.size + it.at; tg.w += it.w; to = tg; if (!d.fresh) toastUndo(t("Stacked. Swipe up or down on it.")) } else { val w = home.where(tg.id); if (w != null) { val f = Item.folder(t(Apps.by[tg.app]?.cat?.substringBefore(' ')?.ifEmpty { null } ?: "Folder"), listOf(tg, it)); f.cell = tg.cell; tg.cell = null; w.list[w.i] = f; to = f } }
            home.keep { true }; Store.changed()
        }
        if (edit && home.pages.last().items.isNotEmpty()) { home.pages += Page(); Store.changed() } // There is always an empty page to drag to.
        if (d.fresh) settle(to)
        Buzz.tick(6); if (d.fresh) toastUndo(if (tg?.isWidget == true) t("Added to the stack. Swipe up or down on it.") else if (it.isApp) t("%s added", nameOf(it.app)) else t("Widget added"))
        main.post { // Once the new place has been laid out.
            val r = (if (folder != null && !folderOut) folderRects[to.id] else null) ?: rectOf(to.id) ?: Box4(d.x - d.ox, d.y - d.oy, d.face.w, d.face.h)
            d.end = if (tg != null) Box4(r.cx - r.w * .15f, r.cy - r.h * .15f, r.w * .3f, r.h * .3f) else r; d.fly.go(1f, mv("drag").calm(.9)) { if (D === d) D = null; if (tg != null) nodes[to.id]?.let { k -> k.kind = "join"; k.hop.set(0f); k.hop.go(1f, "drag") } }
        }
    }

    // ---------- the widgets page ----------
    /** True while the widgets page is the one you are on. */
    val onSide get() = lo < 0 && near() == -1
    fun sideItems(): List<Item> { Store.rev; return home.sideOr(if (Locks.decoy) listOf("weather" to "M", "clock" to "S", "battery" to "S", "music" to "M") else listOf("calendar" to "M", "weather" to "S", "battery" to "S", "notes" to "M", "music" to "M")) }
    /** Where the list of widgets is on the screen, and where each one is in it. */
    var sideBox: LayoutCoordinates? = null; var sideCells: Map<String, Box4> = emptyMap()
    /** Goes up when a widget was added at the end, so the page can show it. */
    var sideEnd by mutableIntStateOf(0); private set
    private fun sideRect(id: String): Box4? { val r = sideCells[id] ?: return null; val o = sideBox?.takeIf { it.isAttached }?.positionInRoot() ?: return null; return r.move(o.x / den, o.y / den) }
    fun sideHit(x: Float, y: Float): Item? = sideItems().firstOrNull { sideRect(it.id)?.has(x, y) == true }

    fun addSide(it: Item) { editMode(true); if (!edit) return; closeSheet(); snap(); it.wh = null; sideItems(); home.side?.add(it); Store.changed(); sideEnd++; toastUndo(t("Widget added")); settle(it) }
    /** Moves a held widget. The others make room once the finger rests on one of them. */
    fun moveSide(x: Float, y: Float) {
        val d = D ?: return; if (d.end != null) return; d.x = x; d.y = y; val it = d.item; val l = home.side ?: return; val cx = x - d.ox + d.face.w / 2; val cy = y - d.oy + d.face.h / 2
        val over = l.firstOrNull { o -> o !== it && sideRect(o.id)?.let { r -> abs(r.cx - cx) < r.w * .4f && abs(r.cy - cy) < r.h * .4f } == true }; val end = over == null && l.last() !== it && sideRect(l.last().id)?.let { r -> cy > r.bottom } == true
        if (over == null && !end || d.put?.let { (a, b) -> hypot(a - cx, b - cy) < 30 } == true) return wait(d, null)
        wait(d, "s" + over?.id, 170) { val i = if (over != null) l.indexOf(over) else l.size; l.remove(it); l.add(i.coerceIn(0, l.size), it); d.put = cx to cy; changed() }
    }
    fun endSide() {
        val d = D ?: return; if (d.end != null) return; d.wait?.let { main.removeCallbacks(it) }; act(d); Buzz.tick(6)
        main.post { d.end = sideRect(d.item.id) ?: d.face; d.fly.go(1f, mv("drag").calm(.9)) { if (D === d) D = null } } // Once the new place has been laid out.
    }

    // ---------- small things ----------
    fun web(q: String) { val c = act ?: return; val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q); val b = Apps.forUse("browser"); if (b != null) i.setPackage(b.pkg)
        runCatching { c.startActivity(i) }.recoverCatching { i.setPackage(null); c.startActivity(i) }.recoverCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=" + Uri.encode(q)))) }.onFailure { toast(t("No browser found")) } }
    fun phoneSettings(a: String) { runCatching { act?.startActivity(Intent(a)) }.onFailure { runCatching { act?.startActivity(Intent(Settings.ACTION_SETTINGS)) } } }

    /** Shows a badge arriving, so you can see how it looks and moves. */
    fun testBadge() { closeAll(); goPage(0); val a = (home.dock + pages[0].cells.map { it.item }).firstOrNull { it.isApp && it.app in Apps.by } ?: return; main.postDelayed({ Badges.test[a.app] = 3; main.postDelayed({ Badges.test.remove(a.app) }, 6000) }, 900) }
}
