package io.github.lin8x.fluidlauncher

import android.app.UiAutomation
import android.content.ComponentName
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.graphics.toArgb
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.graphics.asAndroidBitmap
import io.github.lin8x.fluidlauncher.core.*
import io.github.lin8x.fluidlauncher.ui.*
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The whole launcher on a device, at many window sizes. Pictures go to /sdcard/fl, where scripts/test.sh collects them. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    private val ins = InstrumentationRegistry.getInstrumentation(); private val L = Launcher; private val ui get() = ins.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); private lateinit var act: MainActivity
    private fun sh(c: String) = ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(c)).use { String(it.readBytes()) }
    private fun <T> main(f: () -> T): T { var r: Result<T>? = null; ins.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }
    private fun nap(ms: Long) = SystemClock.sleep(ms)
    private fun until(what: String, ms: Long = 15_000, f: () -> Boolean) { val end = SystemClock.elapsedRealtime() + ms; while (!main(f)) { if (SystemClock.elapsedRealtime() > end) fail("waited too long: $what"); nap(50) } }
    /** Touches the words [s] on the screen, like a finger would. */
    /** Taps what says [s], or is called that for a screen reader. Android keeps a copy of the screen that can be out of date, so it is read anew each time. */
    private fun tap(s: String) {
        val seen = LinkedHashSet<String>()
        fun find(n: android.view.accessibility.AccessibilityNodeInfo?): android.graphics.Rect? {
            if (n == null) return null
            val words = listOfNotNull(n.text?.toString(), n.contentDescription?.toString()); seen += words
            if (s in words) return android.graphics.Rect().also { n.getBoundsInScreen(it) }
            for (i in 0 until n.childCount) find(n.getChild(i))?.let { return it }
            return null
        }
        fun look(): android.graphics.Rect? { if (android.os.Build.VERSION.SDK_INT >= 34) ui.clearCache(); seen.clear(); return find(ui.rootInActiveWindow) }
        val end = SystemClock.elapsedRealtime() + 15_000; var r = look()
        while (r == null) { if (SystemClock.elapsedRealtime() > end) { shot("not-found"); fail("not on the screen: $s, only $seen") }; nap(200); r = look() }
        sh("input tap ${r.centerX()} ${r.centerY()}")
    }
    private fun shot(n: String) { nap(900); sh("screencap -p /sdcard/fl/$n.png") }

    @Before fun open() {
        sh("mkdir -p /sdcard/fl"); sh("input keyevent KEYCODE_WAKEUP"); sh("wm dismiss-keyguard")
        act = ins.startActivitySync(Intent(ins.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        if (!main { Apps.ready }) main { Apps.refresh(null) }; until("apps") { Apps.ready && L.W > 0 && Store.memo["home"] != null }
    }
    @After fun close() { main { L.closeAll(); if (Locks.decoy) Locks.leave(); Locks.off(); Store.assign(emptyMap(), emptyMap()); act.finish() }; sh("wm size reset"); sh("wm density reset"); nap(500) }
    private fun fresh() = main { L.closeAll(); Store.put("wallPhone", false); L.setup = null; Store.remember("setup", "1"); Store.remember("seen", BuildConfig.VERSION_NAME); Store.remember("homeAsk", java.time.LocalDate.now().toString()); L.goPage(0) }

    private class Size(val name: String, val w: Int, val h: Int, val dpi: Int)
    @Test fun a_everyScreenAtEverySize() {
        val sizes = listOf(Size("phone", 1080, 2400, 420), Size("small", 720, 1280, 320), Size("sideways", 2400, 1080, 420), Size("fold", 1812, 2176, 420), Size("tablet", 1600, 2560, 320), Size("tabletwide", 2560, 1600, 320), Size("pc", 1920, 1080, 160))
        for (z in sizes) {
            sh("wm density ${z.dpi}"); sh("wm size ${z.w}x${z.h}"); val w = z.w * 160f / z.dpi; until("size ${z.name}") { kotlin.math.abs(L.W - w) < 2 }; nap(700); fun s(n: String) = shot("${z.name}-$n")
            main { L.closeAll(); Setup.start() }; s("00-setup"); main { Setup.to("0", 1) }; s("01-look"); main { Setup.to("4", 1) }; s("02-weather"); fresh(); s("03-home")
            main { val g = L.geo; assertTrue(z.name, g.icon >= 30 && g.cols >= 3 && g.rows >= 2 && g.cw >= g.icon && g.ch >= g.icon); val d = g.dockBox; assertTrue("dock ${z.name}", d.x >= 0 && d.y >= 0 && d.right <= g.W + 1 && d.bottom <= g.H + 1)
                for (p in L.pages) for (c in p.cells) assertTrue("cell ${z.name}", c.c + c.w <= g.cols && c.r + c.h <= g.rows) }
            main { L.openDrawer() }; s("04-drawer"); main { L.closeAll(); L.goPage(L.hi) }; s("05-lastpage"); main { L.closeAll(); L.goPage(-1) }; s("06-widgets"); fresh(); main { L.openSearch(q = "s") }; s("07-search")
            fresh(); main { L.editMode(true) }; s("08-edit"); main { L.openSheet("gallery") }; s("09-gallery"); fresh(); main { val i = L.dock.first(); L.openMenu(i, L.rectOf(i.id)!!) }; s("10-menu")
            fresh(); main { L.openSettings() }; s("11-settings"); main { L.openSettings("icons") }; s("12-icons"); main { L.openSettings("anim:folder") }; s("13-animation"); fresh(); main { L.openSheet("quick") }; s("14-quick")
            fresh(); main { Pins2.choose(false) }; nap(900); main { assertNotNull(L.pad); L.pad = null }
            main { val h = L.home; val a = h.apps().take(5); if (a.size >= 3) { val f = Item.folder("Folder", a.map { Item.app(it.app) }); h.pages[0].items.add(0, f); Store.changed() } }; nap(600)
            main { L.home.pages[0].items.firstOrNull { it.isFolder }?.let { L.openFolder(it) } }; s("15-folder"); main { L.closeAll(); L.home.pages[0].items.removeAll { it.isFolder }; Store.changed() }
        }
    }

    @Test fun b_everySettingsPageOpens() { fresh()
        for (p in SECTIONS.map { it.id }.filter { it != "oneapp" } + "oneapp" + ("app:" + main { Apps.all.first().key }) + CATS.map { "anim:" + it.id }) { main { L.openSettings(p) }; nap(260) }
        main { L.openSettings() }; nap(300); for (s in STYLES) { main { L.assign(s.set, s.anim) }; nap(250) }; main { L.closeAll(); L.assign(STYLES[1].set, STYLES[1].anim) }; shot("style-thumb"); main { L.assign(STYLES[2].set, STYLES[2].anim) }; shot("style-round")
        main { L.assign(mapOf("theme" to "Dark"), emptyMap()); L.openSettings("folders") }; shot("dark-settings")
    }
    @Test fun c_everyMovementRuns() { fresh(); for (c in CATS) { main { Demo.run(c.id) }; nap(900) }; nap(2500) }

    @Test fun d_editingAndUndo() { fresh(); val n = main { L.home.apps().size }; val k = main { Apps.all.first().key }
        main { L.add(k) }; assertEquals(n + 1, main { L.home.apps().size }); main { L.undo() }; assertEquals(n, main { L.home.apps().size })
        val i = main { L.home.pages[0].items.first { it.isApp } }; nap(500); main { L.startDrag(i, 200f, 300f) }; nap(300); main { val g = L.geo; L.moveDrag(g.mx + g.cw * 1.5f, g.top + g.ch * (g.rows - .5f), 10f) }; nap(500); main { L.endDrag() }; until("drop") { L.D == null }; main { L.editMode(false) }; assertEquals(n, main { L.home.apps().size })
    }

    @Test fun e_pinsAndDecoy() { fresh(); val mine = main { L.home.json().toString() }
        var done = 0; main { Locks.choose(false, "4826") { done++ } }; until("pin") { done == 1 }; main { Locks.choose(true, "9173") { done++ } }; until("decoy pin") { done == 2 }
        var r: Locks.Try? = null; fun check(p: String): Locks.Try { r = null; main { Locks.check(p) { r = it } }; until("check") { r != null }; return r!! }
        assertEquals(Locks.Try.OK, check("4826")); assertEquals(Locks.Try.NO, check("1111")); assertEquals(Locks.Try.DECOY, check("9173"))
        val app = main { L.home.apps().map { it.app }.first { !L.isSelf(it) } }; main { Locks.setLocked(setOf(app)); L.openApp(app, null) }; nap(700); main { assertNotNull("asks for the PIN", L.topWin?.pad); L.closeAll() }
        main { Locks.enter() }; shot("decoy"); main { assertTrue(Locks.decoy); assertFalse(Locks.hasDecoy); assertNotEquals(mine, L.home.json().toString()) }; assertEquals(Locks.Try.EXIT, check("4826")); main { Locks.leave() }; nap(500); assertEquals(mine, main { L.home.json().toString() })
    }

    @Test fun f_backupThereAndBack() { fresh(); val f = File(act.cacheDir, "t.flbackup"); main { L.set("cols", 5) }; val was = main { L.home.apps().map { it.app } }
        var ok: Boolean? = null; main { Backup.save(act, Uri.fromFile(f), "long enough".toCharArray()) { ok = it } }; until("save", 30_000) { ok != null }; assertTrue(ok!!)
        main { L.home.pages.clear(); L.home.pages += Page(); L.home.dock.clear(); Store.changed(); L.set("cols", 7); Backup.open(act, Uri.fromFile(f)) {} }; until("password") { Backup.locked != null }
        var bad = false; main { Backup.unlock(act, "nope nope".toCharArray()) { bad = true } }; until("wrong password", 30_000) { bad }; main { Backup.unlock(act, "long enough".toCharArray()) { fail() } }; until("question", 30_000) { L.ask != null }
        main { val a = L.ask!!; L.ask = null; a.buttons[0].f() }; assertEquals(was, main { L.home.apps().map { it.app } }); assertEquals(5, main { Store.int("cols") }); assertTrue(main { Backup.copies().isNotEmpty() })
    }

    /** A made-up backup in the layout of another launcher. */
    @Test fun g_importFromAnotherLauncher() { fresh(); val db = File(act.cacheDir, "made.db").also { it.delete() }; val apps = main { Apps.all.filter { it.user == Apps.me }.take(6) }
        SQLiteDatabase.openOrCreateDatabase(db, null).use { d ->
            d.execSQL("CREATE TABLE favorites (_id INTEGER PRIMARY KEY, title TEXT, intent TEXT, container INTEGER, screen INTEGER, cellX REAL, cellY REAL, spanX REAL, spanY REAL, itemType INTEGER, appWidgetProvider TEXT)")
            fun go(a: App) = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(a.pkg, a.cls).toUri(Intent.URI_INTENT_SCHEME)
            fun row(id: Int, t: String, i: String?, c: Int, x: Int, y: Int, ty: Int) = d.execSQL("INSERT INTO favorites VALUES (?,?,?,?,0,?,?,1,1,?,NULL)", arrayOf<Any?>(id, t, i, c, x, y, ty))
            row(1, "", go(apps[0]), -101, 0, 0, 0); row(2, "", go(apps[1]), -100, 1, 2, 0); row(3, "Mine", null, -100, 0, 0, 2); row(4, "", go(apps[2]), 3, 0, 0, 0); row(5, "", go(apps[3]), 3, 1, 0, 0)
        }
        val zip = File(act.cacheDir, "made.novabackup"); ZipOutputStream(zip.outputStream()).use { z -> z.putNextEntry(ZipEntry("nova.db")); db.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        main { Backup.open(act, Uri.fromFile(zip)) {} }; until("question") { L.ask != null }; shot("import"); main { val a = L.ask!!; L.ask = null; a.buttons[0].f() }
        main { assertEquals(listOf(apps[0].key), L.home.dock.map { it.app }); val f = L.home.pages[0].items.first { it.isFolder }; assertEquals("Mine", f.name); assertEquals(listOf(apps[2].key, apps[3].key), f.items.map { it.app }); assertTrue(L.home.pages[0].items.any { it.app == apps[1].key }) }
    }

    /** The emulator's own home screen, read the way a person's would be. */
    @Test fun h_copyTheOtherHomeScreen() { fresh(); val me = act.packageName
        val r = main { Copier.launchers(act) }; assertTrue("no other launcher here", r.isNotEmpty()); val cn = ComponentName(r[0].activityInfo.packageName, r[0].activityInfo.name)
        sh("am force-stop ${cn.packageName}"); nap(800); sh("am start -n ${cn.flattenToShortString()}"); nap(4000); shot("copy-1-before"); main { L.ask = null; Copier.wait(cn) {} }
        sh("settings put secure enabled_accessibility_services $me/io.github.lin8x.fluidlauncher.CopyService"); sh("settings put secure accessibility_enabled 1"); nap(1500); shot("copy-2-during")
        until("the copy", 90_000) { L.ask != null }; shot("copy-3-question"); assertFalse("still switched on", sh("settings get secure enabled_accessibility_services").contains("CopyService"))
        main { val a = L.ask!!; L.ask = null; a.buttons[0].f() }; shot("copy-4-after"); main { assertTrue("no apps came over", L.home.apps().isNotEmpty()); assertTrue("no dock came over", L.home.dock.isNotEmpty()) }
    }

    /** A folder in the dock and one on the page: editing, opening and closing them, slowly enough to take pictures. */
    @Test fun i_foldersStayInTheirPlace() { fresh(); val a = main { Apps.all.filter { it.user == Apps.me }.take(9).map { it.key } }
        val f = main { L.home.dock.removeAt(0); val x = Item.folder("Dock", a.take(5).map { Item.app(it) }); L.home.dock.add(0, x); L.home.pages[0].items.add(2, Item.folder("Page", a.drop(4).map { Item.app(it) })); Store.changed(); x }; nap(900); shot("folder-1-home")
        main { L.editMode(true) }; nap(600); shot("folder-2-edit"); main { val g = L.geo; assertTrue("pages start below the buttons", g.top >= L.inT + 50); L.openMenu(f, L.rectOf(f.id)!!) }; shot("folder-3-menu"); main { L.closeMenu(true) }
        val r = main { L.rectOf(f.id)!!.also { L.startDrag(f, it.cx, it.cy) } }; shot("folder-4-held"); main { L.moveDrag(r.cx + 1, r.cy, 0f); L.endDrag() }; until("drop") { L.D == null }; main { val q = L.rectOf(f.id)!!; assertEquals(r.x, q.x, 1f); assertEquals(r.y, q.y, 1f) }
        main { L.openFolder(f) }; nap(700); shot("folder-5-open-editing"); val i = f.items[0]; main { val q = L.folderRects[i.id]!!; L.startDrag(i, q.cx, q.cy) }; shot("folder-6-held-inside"); main { L.endDrag() }; until("drop") { L.D == null }
        main { L.closeFolder() }; until("closed") { L.folder == null }; main { L.editMode(false) }; nap(600); main { L.set("speed", 20); L.openFolder(f) }; nap(4000); main { L.closeFolder() }; for (n in 0..7) sh("screencap -p /sdcard/fl/folder-7-closing-$n.png"); until("closed") { L.folder == null }; shot("folder-8-closed"); main { L.set("speed", 100) }
    }
    /** Folders: a fixed grid or one that fits, their size, and one folder that has its own. */
    @Test fun x_foldersYourWay() { fresh(); val a = main { Apps.all.filter { it.user == Apps.me }.map { it.key } }; val (x, y) = main { L.home.pages[0].items.clear(); val l = listOf(a.take(2), a.take(10)).mapIndexed { i, q -> Item.folder("Folder ${i + 1}", q.map { Item.app(it) }) }; L.home.pages[0].items += l; Store.changed(); l }; nap(900)
        fun open(f: Item, name: String): Pair<Float, Float> { main { L.openFolder(f) }; nap(900); shot(name); val b = main { L.folderBox.w to L.folderBox.h }; main { L.closeFolder() }; until("closed") { L.folder == null }; return b }
        val two = open(x, "own-folder-1-two"); val ten = open(y, "own-folder-2-ten"); assertEquals("the same, however many apps", two, ten); assertEquals("as wide as high", two.first, two.second, 6f)
        main { L.set("folderGrid", "Fits its apps") }; val less = open(x, "own-folder-3-fits-two"); val more = open(y, "own-folder-4-fits-ten"); assertTrue("smaller for two", less.second < two.second && less.first < two.first); assertTrue(more.first > less.first && more.second > less.second)
        main { L.set("folderGrid", "Always the same"); val k = "f:" + y.id; L.change(k, "folderCols", 4); L.change(k, "folderRows", 2); L.change(k, "folderIcon", 125); L.change(k, "folderTone", "Accent"); L.change(k, "folderSize", 120) }; nap(700); shot("own-folder-5-home"); val own = open(y, "own-folder-6-own"); assertTrue("four across, two down", own.first > own.second * 1.7f); assertEquals("the other stays", two, open(x, "own-folder-7-other"))
        val back = main { World.of(org.json.JSONObject(Store.world.json().toString())).custom["f:" + y.id] }; assertEquals("kept after a restart", 4, back?.get("folderCols")); assertEquals("Accent", back?.get("folderTone"))
        main { L.openMenu(y, L.rectOf(y.id)!!) }; shot("own-folder-8-menu"); main { L.closeMenu(true); L.openSettings("fold:" + y.id) }; nap(1200); shot("own-folder-9-page"); main { L.closeAll(); L.openSettings("folders") }; nap(1200); shot("own-folder-10-all"); main { L.closeAll(); L.set("folderIcon", 80) }; shot("own-folder-11-small"); main { L.home.take(y.id); assertFalse("gone with its folder", "f:" + y.id in Store.world.json().getJSONObject("custom").keys().asSequence()) } }
    /** Every detail of every effect changes the icon, and the ones of another effect don't. */
    @Test fun y_effectsInDetail() { fresh(); val app = main { Apps.all.first { it.user == Apps.me && !L.isSelf(it.key) }.key }; main { L.home.pages.clear(); L.home.pages += Page(Apps.all.filter { it.user == Apps.me }.take(12).map { Item.app(it.key) }.toMutableList()); Store.changed() }
        fun draw(m: Map<String, Any>): IntArray { val b = Icons.make(main { Icons.look(app, mapOf("glyph" to "heart"), { k -> m[k] ?: DEFAULTS.getValue(k) }) }, 144).asAndroidBitmap(); return IntArray(144 * 144).also { b.getPixels(it, 0, 144, 0, 0, 144, 144) } }
        val from = ICON.indexOfFirst { it.id == "fxC" } + 1; val rows = ICON.drop(from).filter { it.stored }; assertTrue(rows.size > 25); val seen = HashSet<String>()
        for (fx in FX.drop(1)) { val base = mapOf<String, Any>("fx" to fx); val plain = draw(base); assertTrue(fx, plain.any { it != 0 })
            for (r in rows) { val get: Get = { k -> base[k] ?: DEFAULTS.getValue(k) }; val picks = rows.filter { it.kind == Kind.CHOICE && "Your color" in it.opts }.associate { it.id to "Your color" as Any }
                val v: Any = when (r.kind) { Kind.SLIDER -> if (r.def == r.max) r.min + 5 else r.max.let { if (it == 360) 45 else it }; Kind.TOGGLE -> true; Kind.COLOR -> "#13f08a"; else -> r.opts.last() }
                if (r.on!!(get)) { assertFalse("${r.label} does nothing", plain.contentEquals(draw(base + (r.id to v)))); seen += r.id } else if (r.kind == Kind.COLOR && r.on!!.invoke { k -> base[k] ?: picks[k] ?: DEFAULTS.getValue(k) }) { val all = base + picks; assertFalse("${r.label} does nothing", draw(all).contentEquals(draw(all + (r.id to v)))); seen += r.id } else assertTrue("${r.label} belongs to another effect", plain.contentEquals(draw(base + (r.id to v)))) } }
        assertEquals("every detail was tried", rows.map { it.id }.toSet(), seen)
        val looks = listOf(mapOf("fx" to "3D", "deepTone" to "Your color", "deepC" to "#7a2be0", "deepSize" to 160), mapOf("fx" to "3D", "deepTone" to "From the icon", "deepTurn" to 135, "deepEdge" to 0), mapOf("fx" to "Neon", "neonGlow" to 200, "neonEdge" to 0, "neonBack" to "Your color"), mapOf("fx" to "Bubble", "bubTone" to "Your color", "bubTurn" to -40),
            mapOf("fx" to "Long shadow", "longTone" to "Your color", "longFade" to true, "longTurn" to 225), mapOf("fx" to "Sticker", "stickTone" to "Your color", "stickSize" to 180), mapOf("fx" to "Two tones", "duoDark" to "Your color", "duoLight" to "Your color", "fxAmt" to 100), mapOf("fx" to "Pixels", "dotColors" to "27", "dotGap" to 15, "dotRound" to 50))
        looks.forEachIndexed { i, m -> main { Store.assign(m, emptyMap()); Store.put("wallPhone", false) }; nap(1100); shot("effect-${i + 1}") }; main { Store.assign(looks[0], emptyMap()); Store.put("wallPhone", false); L.openSettings("icons", "deepSize") }; nap(1600); shot("effect-9-page"); main { L.closeAll() } }
    /** A web app's icon is one flat picture. With any style it comes out like the same icon in proper layers. */
    @Test fun z_webAppsFollowTheStyle() { fresh(); val l = main { Apps.all.filter { it.user == Apps.me && !L.isSelf(it.key) }.take(3) }; val res = main { L.act!!.resources }; val n = 432; val blue = 0xff2563c9.toInt()
        fun pic(f: (android.graphics.Canvas) -> Unit) = android.graphics.drawable.BitmapDrawable(res, android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888).also { f(android.graphics.Canvas(it)) })
        val white = android.graphics.Paint(1).apply { color = -1 }; fun art(c: android.graphics.Canvas) { c.drawCircle(n * .5f, n * .44f, n * .1f, white); c.drawRoundRect(n * .36f, n * .5f, n * .64f, n * .66f, 24f, 24f, white) }
        fun ad(b: android.graphics.drawable.Drawable?, f: android.graphics.drawable.Drawable) = android.graphics.drawable.AdaptiveIconDrawable(b, f)
        Icons.stand = mapOf(l[0].key to ad(android.graphics.drawable.ColorDrawable(blue), pic { art(it) }), l[1].key to ad(null, pic { it.drawColor(blue); art(it) }), l[2].key to ad(android.graphics.drawable.ColorDrawable(-1), pic { it.drawColor(blue); art(it) }))
        try { fun draw(a: App, m: Map<String, Any>): IntArray { val b = Icons.make(main { Icons.look(a.key, emptyMap(), { k -> m[k] ?: DEFAULTS.getValue(k) }) }, 144).asAndroidBitmap(); return IntArray(144 * 144).also { b.getPixels(it, 0, 144, 0, 0, 144, 144) } }
            fun same(x: IntArray, y: IntArray) = x.indices.count { i -> listOf(16, 8, 0).all { s -> kotlin.math.abs((x[i] shr s and 255) - (y[i] shr s and 255)) < 40 } } / x.size.toFloat()
            val all = FX.map { mapOf<String, Any>("fx" to it) } + (LOOKS - "Automatic" - "Default").map { mapOf<String, Any>("look" to it) } + listOf(mapOf("iconBg" to "One color"), mapOf("pack" to "Line"), mapOf("pack" to "Ink"), mapOf("artColor" to "Black"))
            val bad = all.flatMap { m -> l.drop(1).mapIndexedNotNull { i, a -> val s = same(draw(l[0], m), draw(a, m)); if (s > .9f) null else "$m, icon ${i + 2}: $s" } }
            assertTrue("these come out differently: $bad", bad.isEmpty())
            main { L.home.pages.clear(); L.home.pages += Page(l.map { Item.app(it.key) }.toMutableList()); Store.changed() }
            for ((i, m) in listOf(mapOf("fx" to "3D"), mapOf("fx" to "Neon"), mapOf("fx" to "Sticker"), mapOf("look" to "Themed")).withIndex()) { main { Store.assign(m, emptyMap()); Store.put("wallPhone", false) }; nap(1200); shot("web-${i + 1}") }
        } finally { Icons.stand = emptyMap(); Thread { Icons.wipe() }.start() } }
    /** Tidying up shows what it would do, does it, and can be taken back. New apps get an icon by themselves. */
    @Test fun za_tidyUp() { fresh(); val was = main { L.home.json().toString() }
        try {
            main { val a = Apps.all.filter { !L.isSelf(it.key) }.map { it.key }; val c = L.geo.grid.cols; val r = L.geo.grid.rows; L.home.pages.clear()
                L.home.pages += Page(mutableListOf(Item.widget("clock", "S").also { it.cell = 0 })); L.home.pages += Page(mutableListOf(Item.widget("weather", "M").also { it.cell = 100 })); L.home.pages += Page()
                a.forEachIndexed { i, k -> L.home.pages[i % 3].items += Item.app(k).also { it.cell = (r - 1 - i / 3 % 3) * 100 + i * 2 % c } }; L.geo.grid.freeze(L.home); Store.changed(); L.goPage(0) }
            shot("tidy-1-before"); val mess = main { L.home.json().toString() }; val apps = main { L.home.apps().map { it.app }.sorted() }
            main { L.act("Tidy up") }; shot("tidy-2-page"); main { Store.put("tidyLevel", 5); Store.put("tidyInto", true); Store.put("tidyType", true) }; shot("tidy-3-folders"); main { Store.put("tidyRows", 3); Store.put("tidyWids", 1); Store.put("tidyGather", "Bottom") }; nap(1200); shot("tidy-3-rows"); sh("input swipe 500 1500 500 700 400"); nap(1500); shot("tidy-3-each"); main { for (k in listOf("tidyRows", "tidyWids", "tidyGather")) Store.put(k, null) }; main { L.go("tidymore") }; shot("tidy-3-more"); main { L.go("groups") }; shot("tidy-3-groups"); main { val a = L.visible().first(); val was = L.groupOf(a); L.putInGroup(a, "Cats and dogs"); assertEquals("Cats and dogs", L.groupOf(a)); assertTrue("Cats and dogs" in L.groupNames()); assertEquals("it is kept", "Cats and dogs", World.of(Store.world.json()).groups[a.key]); L.undo(); assertEquals(was, L.groupOf(a)) }; main { L.backInSettings(); L.backInSettings() }; nap(1200); assertEquals("only looking changes nothing", mess, main { L.home.json().toString() })
            main { L.tidyUp() }; until("it is tidied up") { L.tidied != null }; nap(200); assertTrue("settings are out of sight", main { L.wins.all { it.lost && it.p.x < .1f } }); shot("tidy-4-after"); assertEquals(apps, main { L.home.apps().map { it.app }.sorted() }); assertNotEquals(mess, main { L.home.json().toString() })
            main { L.openSettings("tidy") }; shot("tidy-5-again"); main { L.tidyBack() }; until("it is back") { L.tidied == null && !L.inSettings }; nap(600); assertEquals(JSONObject(mess).getJSONArray("pages").toString(), main { L.home.json().getJSONArray("pages").toString() })
            main { L.openSettings("home", "newApps") }; shot("tidy-6-setting"); main { L.closeAll(); Store.put("lockLayout", true); L.openSettings("tidy") }; shot("tidy-7-locked"); main { L.closeAll(); Store.put("lockLayout", null) }
            // As if a store had just installed these.
            fun new(n: String, at: Long) = App("new.$n/new.$n.Main", "New $n", "new.$n", "new.$n.Main", Apps.me, "Games", at, false)
            val t = System.currentTimeMillis() + 60_000; fun on(n: String) = main { L.home.apps().any { it.app.startsWith("new.$n/") } }
            main { L.newcomers(Apps.all + new("one", t)) }; assertTrue("a new app gets an icon", on("one")); shot("tidy-8-new"); main { L.home.keep { !it.app.startsWith("new.one") }; L.newcomers(Apps.all + new("one", t)) }; assertFalse("a removed one doesn't come back", on("one"))
            main { Store.put("newApps", false); L.newcomers(Apps.all + new("two", t + 1)); Store.put("newApps", null); L.newcomers(Apps.all + new("two", t + 1)) }; assertFalse("not while it is off, and not later", on("two"))
            main { L.editMode(true); L.newcomers(Apps.all + new("three", t + 2)) }; assertFalse("it waits while editing", on("three")); main { L.editMode(false); L.newcomers(Apps.all + new("three", t + 2)) }; assertTrue(on("three"))
        } finally { main { L.closeAll(); for (d in TIDY_DO) Store.put(d.id, null); Store.put("tidyLevel", null); Store.put("tidyRows", null); Store.remember("newSeen", null); Store.world.home = Home.of(JSONObject(was)); Store.changed() } } }
    /** A small GIF that changes its color [n] times, a quarter of a second each. Its codes never get longer than they start, so it needs no real packing. */
    private fun gif(w: Int, h: Int, n: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); fun put(vararg b: Int) { b.forEach { o.write(it) } }; fun two(v: Int) { put(v and 255, v shr 8) }
        o.write("GIF89a".toByteArray()); two(w); two(h); put(0xf1, 0, 0, 220, 40, 60, 40, 160, 220, 250, 200, 40, 20, 20, 30); put(0x21, 0xff, 11); o.write("NETSCAPE2.0".toByteArray()); put(3, 1, 0, 0, 0)
        for (k in 0 until n) { put(0x21, 0xf9, 4, 0); two(25); put(0, 0, 0x2c); two(0); two(0); two(w); two(h); put(0, 2); val bits = java.io.ByteArrayOutputStream(); var acc = 0; var len = 0; fun code(v: Int) { acc = acc or (v shl len); len += 3; while (len >= 8) { bits.write(acc and 255); acc = acc ushr 8; len -= 8 } }
            // Starting over after every two pixels keeps each code three bits long.
            for (i in 0 until w * h) { if (i % 2 == 0) code(4); code(if (i % w < w / 2) k % 4 else (k + 1) % 4) }; code(5); if (len > 0) bits.write(acc and 255); for (q in bits.toByteArray().toList().chunked(255)) { put(q.size); o.write(q.toByteArray()) }; put(0) }
        put(0x3b); return o.toByteArray() }
    /** Light and dark, the times for them, moving ones, and photos and videos of your own. */
    @Test fun zb_backgrounds() { fresh(); val c = ins.targetContext; fun ready(n: String) { until("the background $n") { Walls.shows?.now?.name == n && Walls.pic != null }; nap(700) }
        fun moves(what: String, yes: Boolean) { main { Walls.poke() }; nap(1500); val a = Film.frames; nap(1500); val n = Film.frames - a; android.util.Log.i("TestRunner", "finished: $what: ${n / 1.5} pictures a second"); assertEquals("$what moves", yes, n > 3) }
        try {
            for (n in PAINTED) { for (d in listOf("Light", "Dark")) { main { Store.put("theme", d); L.set("wallpaper", n) }; until("$n $d") { Walls.shows?.now?.let { it.name == n && it.dark == (d == "Dark") } == true }; shot("back-1-${n.lowercase().replace(' ', '-')}-${d.lowercase()}") } }
            main { Store.put("theme", "Light"); L.set("wallpaper", "Alpenglow") }; ready("Alpenglow"); moves("a still one", false)
            main { Walls.choose("Alpenglow", "pair", false, true) }; nap(900); moves("a moving one", true); shot("back-2-moving"); main { L.openSettings("icons") }; nap(1500); moves("one behind the settings", false)
            main { L.closeAll(); Store.put("wallRest", "After 10 seconds"); Walls.poke() }; nap(14_000); val rest = Film.frames; nap(1500); assertTrue("it rests when nobody touches the phone", Film.frames - rest <= 1); main { Store.put("wallRest", null); Store.put("wallMove", false) }; nap(900); moves("one that may not", false); main { Store.put("wallMove", null) }
            // The pages.
            main { L.openSettings("appearance") }; shot("back-3-colors"); main { L.openSettings() }; shot("back-3-settings"); main { L.openSettings("walls") }; nap(1500); shot("back-3-page"); main { L.go("wallmore"); L.set("wallWhen", "At sunset") }; shot("back-3-sunset"); main { L.set("wallWhen", "My times") }; shot("back-3-times"); main { L.set("wallOne", true) }; shot("back-3-one"); main { L.set("wallOne", false); L.backInSettings(); L.set("wallWhen", "With theme") }
            // One of the built-in ones, large: its versions, its effects and the one question.
            main { TryOut.show("City") }; nap(2500); shot("back-3-large"); tap("Light"); nap(1500); main { assertTrue(TryOut.now!!.dark) }; tap("Move"); nap(1500); main { assertTrue(TryOut.now!!.move) }; shot("back-3-dark"); tap("Effects"); nap(900); main { TryOut.now!!.shade = Shade(60, 30, 40) }; nap(1500); shot("back-3-effects"); main { L.back(); assertEquals("back takes the changes away", Shade(), TryOut.now!!.shade); TryOut.now!!.open("look"); TryOut.now!!.shade = Shade(40, 20, 150) }; nap(500); tap("Done"); nap(900); main { TryOut.now!!.bare = true }; nap(1200); shot("back-3-bare"); main { L.back(); assertTrue(TryOut.open) }; nap(900)
            tap("Set"); nap(2500); shot("back-3-where"); tap("Home screen"); until("the pictures of the question") { TryOut.now!!.answers.isNotEmpty() }; nap(300); shot("back-3-question"); tap("Only dark"); nap(900); main { assertFalse(TryOut.open); assertEquals("City|D|M", Store.str("wallD")); assertEquals("City", Walls.slots()[1].name); assertEquals("Alpenglow", Walls.slots()[0].name); assertEquals(Shade(40, 20, 150), Walls.shades["City|D"]); assertEquals("walls", L.nav.last()) }; nap(1500); shot("back-3-mixed"); main { L.closeAll(); Store.put("theme", "Dark") }; until("the dark one") { Walls.shows?.now?.name == "City" }; nap(1500); moves("a soft moving one", android.os.Build.VERSION.SDK_INT >= 31); shot("back-3-soft-home"); main { Store.put("theme", "Light"); L.openSettings("walls") }
            main { TryOut.show("Forest"); TryOut.done("always"); assertTrue(Store.on("wallOne")); L.toast!!.undo!!(); assertFalse(Store.on("wallOne")); assertEquals("City", Walls.slots()[1].name); TryOut.show("Forest"); TryOut.remove(); assertEquals(setOf("Forest"), Media.gone); Media.load(); assertEquals("it is kept", 1, Media.gone.size); L.toast!!.undo!!(); assertTrue(Media.gone.isEmpty()); Walls.choose("Alpenglow", "pair", false, false); Walls.shades(emptyMap()) }
            // What older versions set for everything stays on what is on the screen.
            main { Store.put("wallBlur", 50); Store.put("wallSat", 20); Walls.tick(); assertEquals(Shade(50, 0, 20), Walls.shades["Alpenglow|L"]); assertEquals(0, Store.int("wallBlur")); Walls.shades(emptyMap()); L.openSettings("wallmore") }; nap(1500); shot("back-3-more")
            // Older versions had one switch for the phone's home and lock screen.
            main { Store.put("phoneWall", "Home and lock screen"); Walls.tick(); assertEquals(Walls.slots().map { it.id }, Walls.lock().map { it.id }); assertEquals("Home screen", Store.str("phoneWall")); for (k in LOCK_KEYS) Store.put(k, null) }
            // Every minute of the day has the right one.
            main { Store.put("theme", "System"); val m = Walls.minute().toInt(); Store.put("wallFade", "At once"); Store.put("wallFrom", (m + 600) % 1440); Store.put("wallTo", (m + 1200) % 1440); L.set("wallWhen", "My times"); assertTrue("dark now", Walls.showing().now.night); Store.put("wallTheme", true); Walls.tick(); assertTrue("the theme goes along", Theme.dark); L.closeAll() }; nap(1500); shot("back-4-night"); main { val m = Walls.minute().toInt(); Store.put("wallFrom", (m + 1430) % 1440); L.set("wallTo", (m + 600) % 1440); assertFalse(Walls.showing().now.night); Walls.tick(); assertFalse(Theme.dark); for (k in WALL_KEYS + listOf("wallFade", "wallTheme")) Store.put(k, null); Walls.tick() }
            // A photo of our own, placed and used.
            val b = android.graphics.Bitmap.createBitmap(900, 600, android.graphics.Bitmap.Config.ARGB_8888); Paints.draw(android.graphics.Canvas(b), "Waves", 900f, 600f, false, 4.0, Walls.own()); val f = File(c.cacheDir, "By the sea.png"); f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            var got: Medium? = null; Media.add(c, Uri.fromFile(f)) { m, _ -> got = m }; until("the photo") { got != null }; val photo = got!!; assertEquals(900, photo.w); assertFalse(photo.video)
            assertTrue("it was fitted by itself", photo.up.auto && photo.side.auto); main { L.openSettings("walls"); TryOut.show(photo.id) }; until("the picture") { TryOut.now?.tones != null }; nap(1500); assertEquals("By the sea", Media.name(photo.id)); shot("back-5-photo")
            tap("Fit"); nap(900); tap("Whole"); nap(900); shot("back-5-whole"); main { TryOut.now!!.let { a -> val (x, y) = a.tones!!.pairs[0]; a.fit = a.fit.copy(fill = "Gradient", top = x, low = y) } }; nap(900); shot("back-5-gradient"); tap("Any color behind it"); nap(1200); shot("back-5-color"); tap("Done"); nap(900)
            tap("Crop"); nap(1200); tap("Turn"); tap("Flip"); tap("Square"); nap(500); main { TryOut.now!!.let { it.fit = it.fit.copy(tilt = 12) } }; nap(900); shot("back-5-crop"); tap("Done"); nap(1200); shot("back-5-cropped"); main { TryOut.now!!.let { assertEquals(90, it.fit.turn); assertTrue(it.fit.flip); assertEquals("a square", it.ratio, it.fit.crop.h / it.fit.crop.w, .01f) } }
            tap("Set"); nap(2500); tap("Both"); until("the pictures of the question") { TryOut.now!!.answers.isNotEmpty() }; nap(300); shot("back-5-question"); tap("Always"); nap(500); main { assertEquals(photo.id, Walls.lock()[0].name); assertEquals(1, Walls.lock().size) }; nap(1500); shot("back-5-used"); main { assertEquals("walls", L.nav.last()); L.closeAll() }; ready(photo.id); shot("back-5-home"); main { val f = Media[photo.id]!!.up; assertEquals(12, f.tilt); Media.load(); assertEquals("it is kept", f, Media[photo.id]!!.up); Walls.choose(photo.id, "light", false, false); Walls.choose(photo.id, "dark", false, false); assertEquals(photo.id, Walls.slots()[1].name); Store.put("theme", "Dark") }; until("the same photo, darker") { Walls.shows?.now?.night == true }; nap(900); shot("back-5-night"); main { Store.put("theme", "Light") }
            // The lock screen keeps its own: another picture, other placing and other effects.
            main { L.openSettings("walls") }; nap(2500); shot("back-5-both"); main { TryOut.show(photo.id, Walls.lock()[0]); val a = TryOut.now!!; assertTrue(a.lock); a.fit = a.fit.copy(tilt = -8); a.shade = Shade(50, 10, 100) }; nap(2500); shot("back-5-lock"); main { TryOut.done("save"); assertEquals(-8, Media[photo.id]!!.on(true).up.tilt); assertEquals("the home screen is left alone", 12, Media[photo.id]!!.on(false).up.tilt); assertEquals(Shade(), Walls.shade(photo.id, false, false)); assertEquals(Shade(50, 10, 100), Walls.shade(photo.id, false, true)); Media.load(); assertEquals("it is kept", -8, Media[photo.id]!!.on(true).up.tilt) }
            main { TryOut.show("Aurora") }; nap(2000); tap("Set"); nap(2000); shot("back-5-where"); tap("Lock screen"); until("the pictures of the question") { TryOut.now!!.answers.isNotEmpty() }; nap(300); shot("back-5-when"); main { L.back(); assertEquals("back goes to the first question", "", TryOut.now!!.place); assertTrue(TryOut.now!!.ask) }; nap(900); tap("Lock screen"); nap(1500); tap("Only dark"); nap(900); main { assertEquals(listOf(photo.id, "Aurora"), Walls.lock().map { it.name }); assertEquals(photo.id, Walls.slots()[0].name); val back = Walls.freeLock(); assertTrue(Walls.lock().isEmpty()); back(); assertEquals(2, Walls.lock().size) }; nap(1500); shot("back-5-lock-pair"); main { L.go("wallmore") }; nap(900); shot("back-5-options"); main { Walls.freeLock(); L.closeAll() }
            // A finger moves it, two taps switch between all of it and the whole screen.
            main { L.openSettings("walls"); TryOut.show(photo.id) }; until("the picture") { TryOut.now?.tones != null }; nap(1500); main { TryOut.now!!.fit = Placing() }; val sw = c.resources.displayMetrics.widthPixels; val sh = c.resources.displayMetrics.heightPixels; sh("input swipe ${sw / 2} ${sh / 2} ${sw / 2 + sw / 5} ${sh / 2} 400"); nap(900); main { assertTrue("it moved: ${TryOut.now!!.fit}", TryOut.now!!.fit.x > .05f); L.back(); L.closeAll() }
            main { L.openSettings("walls"); TryOut.show(OWN_COLORS); TryOut.now!!.open("tint") }; nap(3500); shot("back-6-colors"); main { L.back(); assertTrue("back closes the tool first", TryOut.open); L.back(); assertFalse("and then only the preview", TryOut.open); assertTrue(L.inSettings); L.closeAll() }
            // A video: this screen, filmed while a background moves on it.
            main { Walls.choose("Snowfall", "pair", false, true); Walls.poke() }; ready("Snowfall"); sh("screenrecord --size 540x1200 --bit-rate 2000000 --time-limit 5 /sdcard/fl/film.mp4"); val v = File(c.cacheDir, "Snow at home.mp4"); ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand("cat /sdcard/fl/film.mp4")).use { i -> v.outputStream().use { i.copyTo(it) } }; assertTrue("nothing was filmed", v.length() > 10_000)
            got = null; var why = ""; Media.add(c, Uri.fromFile(v)) { m, w -> got = m; why = w }; until("the video $why", 40_000) { got != null }; val film = got!!; assertTrue(film.video); assertTrue(film.long > 2000)
            main { L.openSettings("walls"); TryOut.show(film.id) }; nap(4000); shot("back-7-video"); tap("Trim"); nap(2500); shot("back-7-trim"); main { TryOut.now!!.from = 1000; TryOut.now!!.close(true); TryOut.now!!.shade = Shade(0, 0, 0); TryOut.now!!.let { it.fit = Backs.turn(it.fit).copy(whole = true, zoom = 80f, tilt = 10, fill = "Color", top = "#803060") } }; nap(2500); shot("back-7-placed"); main { TryOut.done("always"); L.closeAll(); Walls.poke() }; ready(film.id); nap(2500); shot("back-7-home-a"); nap(1200); shot("back-7-home-b"); main { L.act!!.moveTaskToBack(true) }; nap(1500); sh("am start -n ${c.packageName}/${MainActivity::class.java.name}"); nap(2500); shot("back-7-again")
            // A GIF: four frames, made right here.
            val g = File(c.cacheDir, "Blink.gif"); g.outputStream().use { it.write(gif(40, 30, 4)) }; got = null; Media.add(c, Uri.fromFile(g)) { m, w -> got = m; why = w }; until("the GIF $why") { got != null }; val blink = got!!; assertTrue(blink.gif); assertFalse(blink.video); assertEquals(40 to 30, blink.w to blink.h); assertEquals(1000f, blink.long.toFloat(), 250f)
            main { L.openSettings("walls"); TryOut.show(blink.id) }; nap(2500); shot("back-9-gif"); main { TryOut.now!!.fit = TryOut.now!!.fit.copy(whole = true, zoom = 100f, fill = "Blur"); TryOut.done("always"); L.closeAll() }; ready(blink.id); moves("a GIF", true); shot("back-9-home"); main { L.openSettings("walls") }; nap(2500); shot("back-9-page")
            // The moving wallpaper for the lock screen.
            val live = android.content.ComponentName(c, LiveWall::class.java); assertNotNull("Android can't find it", c.packageManager.resolveService(Intent("android.service.wallpaper.WallpaperService").setComponent(live), 0))
            main { L.closeAll(); Walls.choose("Aurora", "pair", false, true); L.set("theme", "Dark") }; ready("Aurora"); var on = false; sh("settings put global hidden_api_policy 1")
            runCatching { ui.adoptShellPermissionIdentity("android.permission.SET_WALLPAPER_COMPONENT"); val m = android.app.WallpaperManager.getInstance(c); on = m.javaClass.getMethod("setWallpaperComponent", android.content.ComponentName::class.java).invoke(m, live) == true }.onFailure { android.util.Log.i("TestRunner", "finished: no live wallpaper here: $it, ${it.cause}") }; ui.dropShellPermissionIdentity()
            if (on) { until("it is the phone's wallpaper") { Walls.live() }; main { L.act!!.moveTaskToBack(true) }; sh("input keyevent KEYCODE_SLEEP"); nap(1500); sh("input keyevent KEYCODE_WAKEUP"); nap(2500); shot("back-8-lock-a"); val a = Film.frames; nap(2000); android.util.Log.i("TestRunner", "finished: the lock screen: ${(Film.frames - a) / 2.0} pictures a second"); shot("back-8-lock-b"); sh("wm dismiss-keyguard"); main { Walls.choose(film.id, "always", false, false); LiveWall.again() }; nap(4500); assertTrue("the video plays on the phone's wallpaper", main { LiveWall.playing() }); shot("back-8-live-video"); main { Walls.choose("Waves", "pair", false, true); LiveWall.again() }; nap(3000); shot("back-8-live-waves"); sh("am start -n ${c.packageName}/${MainActivity::class.java.name}"); nap(1500) }
            // Deleting takes it out of use, and undo brings it back.
            main { Walls.choose("Waves", "pair", false, true); Walls.choose(photo.id, "light", false, false); TryOut.show(photo.id); TryOut.remove(); assertNull(Media[photo.id]); assertEquals("Waves", Walls.slots()[0].name); L.toast!!.undo!!(); assertEquals(photo.id, Walls.slots()[0].name) }
        } finally { main { L.closeAll(); for (k in WALL_KEYS + listOf("wallFade", "wallTheme", "wallMove", "wallRest", "theme", "phoneWall")) Store.put(k, null); TryOut.cancel(); Media.allBack(); Walls.shades(emptyMap()); Media.all.forEach { Media.remove(it) }; Walls.tick() } } }
    /** An app that is being installed, as a store would do it. */
    @Test fun j_installing() { fresh(); val a = main { L.home.pages[0].items.first { it.isApp && !L.isSelf(it.app) }.app }; val b = main { L.home.dock.last { it.isApp }.app }; val f = main { Item.folder("Apps", listOf(a, b).map { Item.app(it) }).also { L.home.pages[0].items.add(it); Store.changed() } }; assertTrue(f.isFolder)
        main { Installs.show(a.substringBefore('/'), .3f, true); Installs.show(b.substringBefore('/'), .3f) }; nap(300); main { assertNull("an app that can be opened has no sign", Installs.of(a.substringBefore('/'))); assertNull(Installs.of(b.substringBefore('/'))); assertNull(Installs.word(a.substringBefore('/'))) }
        main { Installs.show("not.here", .3f); assertEquals("a new app shows", .3f, Installs.of("not.here")); Installs.show("not.here", null); Store.put("updateSign", true) }
        main { Installs.show(a.substringBefore('/'), 0f); Installs.show(b.substringBefore('/'), .35f) }; shot("install-1"); main { Installs.show(a.substringBefore('/'), .85f); Installs.show(b.substringBefore('/'), .5f, true) }; shot("install-2"); main { Installs.show(a.substringBefore('/'), null); Installs.show(b.substringBefore('/'), null) }; shot("install-3")
        val p = a.substringBefore('/'); val id = Regex("\\[(\\d+)]").find(sh("pm install-create -r -S 50000000 -p $p"))?.groupValues?.get(1)
        assertNotNull("no install session", id); val (o, w) = ui.executeShellCommandRw("pm install-write -S 50000000 $id base -"); val to = ParcelFileDescriptor.AutoCloseOutputStream(w)
        try { nap(2500); assertNull("an update that only waits shows nothing", Installs.of(p)); val part = ByteArray(1_000_000); Thread { runCatching { repeat(25) { to.write(part) }; to.flush() } }.start(); until("a real install shows") { Installs.of(p) != null }; until("a real install moves on") { (Installs.of(p) ?: 0f) > .1f }; assertEquals("Updating…", main { Installs.word(p) }); shot("install-4-real") } finally { runCatching { to.close() }; o.close(); sh("pm install-abandon $id") }
        until("it stops showing") { Installs.of(p) == null }; assertTrue("the app is still there", main { a in Apps.by })
        main { Store.put("updateSign", null) }
    }
    /** An app that changed its entry is found again, by itself, by a tap and with the button, and a missing one stays where it is. */
    @Test fun w_appsAreFoundAgain() { fresh(); val k = main { L.home.dock.last { it.isApp }.app }; val old = k.substringBefore('/') + "/old.Entry"
        val was = main { L.home.pages.map { p -> p.items.toList() } }; 
        fun lose(): Item = main { val i = L.home.dock.last { it.isApp }; i.app = old; Store.world.used.put(old, 3); Store.changed(); i }
        fun back() { sh("am start -f 0x10020000 -n ${act.packageName}/${MainActivity::class.java.name}"); until("the launcher is in front again") { L.front }; nap(1500); sh("dumpsys window | grep -E mCurrentFocus > /sdcard/fl/focus.txt"); shot("repair-0-back") }
        val x = lose()
        main { L.openApp(old, null) }; until("a tap finds it") { x.app == k }; nap(2500); back(); nap(1500); lose(); sh("am start -a android.settings.SETTINGS"); nap(11_000); back(); until("coming back finds it") { x.app == k }; assertTrue(main { old !in Store.world.used })
        val gone = main { Item.app("not.here/not.here.Main").also { L.home.pages[0].items.add(it); Installs.show("not.here", 0f); Store.changed() } }; nap(900); shot("repair-1-before"); lose()
        main { L.openSettings("about") }; nap(1200); shot("repair-2-button"); main { L.closeAll(); L.repair() }; until("the button finds it") { x.app == k }; nap(1500); shot("repair-3-after")
        main { assertNull("no sign stays", Installs.of("not.here")); assertEquals("nothing is taken away", gone, L.home.pages[0].items.last()); L.home.pages[0].items.remove(gone); assertEquals(was, L.home.pages.map { it.items.toList() }); Store.changed() } }
    @Test fun k_findingTheCity() { main { L.closeAll(); Store.remember("setup", null); Setup.start(); Setup.to("4", 1) }; sh("pm grant ${act.packageName} android.permission.ACCESS_COARSE_LOCATION"); main { Perms.rev++; Setup.here = Weather.Place("Springfield", 39.8, -89.6) }; nap(700); main { Setup.seeking = false; Setup.lost = false; Setup.here = Weather.Place("Springfield", 39.8, -89.6) }; shot("city-1-found")
        main { Setup.typed = true; Setup.city = "Springfield"; Setup.found = listOf("Springfield, Missouri, US", "Springfield, Illinois, US", "Springfield, Massachusetts, US").map { Weather.Place(it, 39.8, -89.6) } }; shot("city-2-list"); main { Setup.typed = false; Setup.here = null; Setup.lost = true }; shot("city-3-lost"); main { Setup.to("bring", -1) }; shot("city-4-bring") }
    /** Picking a look during setup leaves the grid of a home screen that was brought over alone. */
    @Test fun l_looksKeepWhatWasBrought() { fresh(); main { Store.put("cols", 5); Store.put("rows", 7); Store.put("free", true); Store.put("wallpaper", "Phone's own"); useStyle(STYLES[2].set, STYLES[2].anim, null, false); assertEquals(5, Store.int("cols")); assertEquals(7, Store.int("rows")); assertTrue(Store.on("free")); assertEquals("Phone's own", Store.str("wallpaper")) }; shot("keep-look") }
    /** Dragging: icons make room once and then stay, the middle of a folder takes the icon in, and the side brings the next page. */
    @Test fun m_draggingIsCalm() { for (free in listOf(false, true)) { fresh(); val a = main { Apps.all.filter { it.user == Apps.me }.map { it.key }.take(5) }
        val x = main { Item.app(a[0]) }; val f = main { Item.folder("Folder", a.drop(2).map { Item.app(it) }) }; val mode = if (free) "free" else "packed"
        main { Store.put("free", free); L.home.pages.clear(); L.home.pages += Page(mutableListOf(x, Item.app(a[1]), f, Item.app(a[3]), Item.app(a[4]))); Store.changed(); L.editMode(true) }; nap(900)
        fun rest(px: Float, py: Float, ms: Long): Int { var n = 0; var was = main { L.home.json().toString() }; val end = SystemClock.elapsedRealtime() + ms; var i = 0; while (SystemClock.elapsedRealtime() < end) { val now = main { L.moveDrag(px + (i % 3 - 1) * 3, py + (i % 2) * 3, 0f); L.home.json().toString() }; i++; if (now != was) n++; was = now; nap(40) }; return n }
        fun lift() = main { L.rectOf(x.id)!!.let { L.startDrag(x, it.cx, it.cy) } }
        fun drop() { main { L.endDrag() }; until("drop") { L.D == null }; nap(400) }
        val r = main { L.rectOf(f.id)!! }; val side = main { L.geo.icon * .55f }
        lift(); assertEquals("$mode: makes room once", 1, rest(r.cx - side, r.cy, 2500)); shot("drag-$mode-1-room"); drop(); main { assertEquals("$mode: where the folder was", r.cx, L.rectOf(x.id)!!.cx, 2f); assertEquals(3, f.items.size); assertNotNull(L.home.where(f.id)) }
        lift(); val q = main { L.rectOf(f.id)!! }; assertEquals("$mode: the middle moves nothing", 0, rest(q.cx, q.cy, 1500)); main { assertSame(f, L.D?.target) }; shot("drag-$mode-2-into"); drop(); main { assertEquals("$mode: in the folder", 4, f.items.size); f.items.remove(x); x.cell = null; L.home.pages[0].items.add(0, x); Store.changed() }; nap(700)
        // Let go at once: it lands there anyway.
        lift(); val b = main { val o = L.home.pages[0].items.last { it.isApp }; L.rectOf(o.id)!! }; main { L.moveDrag(b.cx, b.cy, 0f) }; drop(); main { assertEquals("$mode: a quick drop lands", b.cx, L.rectOf(x.id)!!.cx, 2f) }
        // The next page, without touching the side of the screen.
        lift(); val e = main { L.geo.W - L.geo.mx - L.geo.cw * .2f }; main { L.moveDrag(e, 400f, 0f) }; nap(150); rest(e, 400f, 250); shot("drag-$mode-3-side"); until("$mode: the next page") { L.near() == 1 }; nap(100); main { L.moveDrag(L.W / 2, 400f, 0f) }; nap(500); drop()
        main { assertEquals("$mode: moved to the next page", 1, L.home.where(x.id)!!.page); assertTrue("$mode: another empty page", L.home.pages.last().items.isEmpty()); L.editMode(false) }; nap(300) } }
    /** Swiping down: the right side opens the phone's quick settings, the middle still searches. */
    @Test fun n_swipingDown() { fresh(); nap(700); main { L.home.pages[0].items.removeAll { it.isWidget }; Store.changed() }; nap(500); fun down(at: Double) { val (w, h) = main { L.W * L.den to L.H * L.den }; sh("input swipe ${(w * at).toInt()} ${(h * .45).toInt()} ${(w * at).toInt()} ${(h * .8).toInt()} 250"); nap(1500) }; fun shade() = "NotificationShade" in sh("dumpsys window").lines().filter { "mCurrentFocus" in it }.joinToString()
        for ((at, name) in listOf(.15 to "left", .5 to "middle", .85 to "right")) { down(at); shot("down-1-$name"); val open = shade(); sh("cmd statusbar collapse"); nap(900); assertTrue("the $name opens the phone's panel", open) }
        // A short swipe is enough, and as short on every part of the screen.
        for (at in listOf(.15, .85)) { val (w, h) = main { L.W * L.den to L.H * L.den }; val d = main { L.den }; sh("input swipe ${(w * at).toInt()} ${(h * .45).toInt()} ${(w * at).toInt()} ${(h * .45 + 75 * d).toInt()} 200"); nap(1500); val open = shade(); sh("cmd statusbar collapse"); nap(900); assertTrue("a short swipe at $at", open) }
        main { Store.put("gSplit", true) }; nap(300); down(.5); val mid = shade(); sh("cmd statusbar collapse"); nap(700); assertTrue(mid); main { Store.put("gDown", "Search"); Store.put("gDownR", "Notifications") }; down(.15); shot("down-2-search"); main { assertTrue("the left searches, like the middle", L.search); L.closeSearch() }; nap(700); down(.85); val right = shade(); sh("cmd statusbar collapse"); nap(700); assertTrue("the right has its own", right)
        main { Store.put("gSplit", false); Store.put("gDown", "Notifications"); L.openSettings("gestures") }; shot("down-4-settings"); main { L.closeAll(); L.openSettings("home") }; shot("down-5-home-settings") }
    /** Icons drawn before the launcher knows the apps, as right after an update, must not stay stand-ins. */
    @Test fun o_iconsAfterASlowStart() { fresh(); val a = main { Apps.all.filter { it.user == Apps.me }.map { it.key }.take(6) }
        fun lay() = main { L.home.pages.clear(); L.home.pages += Page(mutableListOf(Item.folder("Folder", a.map { Item.app(it) })).also { l -> l += a.take(4).map { Item.app(it) } }); Store.changed(); L.home.pages[0].items.map { it.id } }
        fun faces(ids: List<String>): List<IntArray> { nap(1500); val b = ui.takeScreenshot().copy(android.graphics.Bitmap.Config.ARGB_8888, false); return ids.map { id -> val r = main { L.rectOf(id)!! }; val d = L.den; val w = (r.w * d).toInt(); val h = (r.h * d).toInt(); IntArray(w * h).also { b.getPixels(it, 0, w, (r.x * d).toInt(), (r.y * d).toInt(), w, h) } } }
        fun same(x: IntArray, y: IntArray) = x.indices.count { i -> listOf(16, 8, 0).all { s -> kotlin.math.abs((x[i] shr s and 255) - (y[i] shr s and 255)) < 24 } } / x.size.toFloat()
        val name = main { L.nameOf(a[0]) }; // What the test before this one changed may still be fading, so the picture to compare with is the first of two that are the same.
        val at = lay(); var want = faces(at); repeat(6) { val next = faces(at); if (want.zip(next).all { (x, y) -> same(x, y) > .99f }) return@repeat; want = next }; shot("icons-1-right"); nap(3000); main { Apps.lose() }; val ids = lay(); val soon = faces(ids); main { assertEquals("its name is there from last time", name, L.nameOf(a[0])) }; shot("icons-2-not-read-yet")
        want.zip(soon).forEachIndexed { i, (x, y) -> assertTrue("icon $i is there before the apps are read: ${same(x, y)}", same(x, y) > .97f) }; main { Apps.refresh(null) }; until("the apps") { Apps.ready }; val got = faces(ids); shot("icons-3-after")
        want.zip(got).forEachIndexed { i, (x, y) -> assertTrue("icon $i is right again: ${same(x, y)}", same(x, y) > .97f) }
    }
    /** Widgets go where you put them, over icons that make room, and onto each other as a stack. */
    @Test fun p_widgetsGoAnywhere() { fresh(); assertTrue("anywhere by default", main { Store.on("free") }); val a = main { Apps.all.filter { it.user == Apps.me }.map { it.key }.take(5) }
        val w = main { Item.widget("clock", "S") }; val v = main { Item.widget("calendar", "M") }; val apps = a.map { Item.app(it) }
        main { L.home.pages.clear(); L.home.pages += Page((listOf(w) + apps + v).toMutableList()); Store.changed() }; nap(700); shot("widgets-1-order"); main { L.editMode(true) }; nap(700)
        fun rest(px: Float, py: Float) { repeat(35) { i -> main { L.moveDrag(px + i % 3 - 1, py + i % 2, 0f) }; nap(40) } }
        fun drop() { main { L.endDrag() }; until("drop") { L.D == null }; nap(500) }
        fun whole() = main { val c = L.pages[0].cells; assertEquals("nothing got lost", L.home.pages[0].items.size, c.size); val on = HashSet<Int>(); for (x in c) for (i in 0 until x.w) for (j in 0 until x.h) assertTrue("nothing overlaps", on.add((x.r + j) * 100 + x.c + i)) }
        // An app into the lowest corner, with a gap above it.
        main { L.rectOf(apps[0].id)!!.let { L.startDrag(apps[0], it.cx, it.cy) } }; main { L.geo.let { g -> g.mx + g.cw * (g.cols - .5f) to g.top + g.ch * (g.rows - .5f) } }.let { (x, y) -> rest(x, y) }; drop(); main { assertEquals("the app stays in the corner", (L.geo.rows - 1) * 100 + L.geo.cols - 1, apps[0].cell) }; whole()
        // The small widget one cell to the right and down, over whatever is there.
        val was = main { w.cell!! }; main { L.rectOf(w.id)!!.let { L.startDrag(w, it.cx, it.cy) } }; main { L.rectOf(w.id)!!.let { it.cx + L.geo.cw to it.cy + L.geo.ch } }.let { (x, y) -> rest(x, y) }; drop(); main { assertEquals("the widget moved by a cell", was + 101, w.cell) }; whole(); shot("widgets-2-moved")
        // Not quite in the middle of the other one, which has another size.
        val q = main { L.rectOf(v.id)!! }; main { L.rectOf(w.id)!!.let { L.startDrag(w, it.cx, it.cy) } }; rest(q.cx + 20, q.cy - 15); shot("widgets-3-over"); main { assertSame(v, L.D?.target) }; drop(); main { assertEquals("a stack", listOf("calendar", "clock"), v.w.toList()); assertEquals("the new one shows", "clock", v.now); assertNull(L.home.where(w.id)) }; whole()
        main { L.editMode(false) }; shot("widgets-4-stack"); main { L.turn(v, 1) }; shot("widgets-5-turned"); main { val x = L.home.pages[0].items.first { it.isApp }; val at = L.home.pages[0].items.filter { it !== x }.associate { it.id to it.cell }; L.home.take(x.id); Store.changed(); assertEquals("the rest stays", at, L.home.pages[0].items.associate { it.id to it.cell }) }
    }
    /** Everything made of glass, in light and dark, over a dark, a bright and a loud wallpaper and over the phone's own. */
    @Test fun q_glassIsReadable() { fresh(); val apps = main { L.home.apps().take(6).map { Item.app(it.app) } }; val f = main { Item.folder("Folder", apps).also { L.home.pages[0].items.add(0, it); Store.changed() } }
        fun ok(what: String, p: Pal.Pane, left: Float) { val b = Walls.behind(null, left < 1f); val white = p.ink == androidx.compose.ui.graphics.Color.White; val back = lum(p.fill.toArgb()) * p.fill.alpha + b[if (white) 1 else 0] * left * (1 - p.fill.alpha); assertTrue("$what can't be read", Clear.contrast(if (white) 1f else Clear.INK, back) > 4.4f) }
        for (wall in listOf("Alpenglow", "Grey", "Color wash", "Phone's own")) for (dark in listOf("Light", "Dark")) {
            val n = wall.lowercase().filter { it.isLetter() } + "-" + dark.lowercase(); main { L.closeAll(); Store.put("theme", dark); /* Bright in the dark theme too. */ Store.put("wallOne", wall == "Grey"); Store.put("wallL", if (wall == "Grey") "Grey|L" else ""); L.set("wallpaper", wall) }; until("the wallpaper") { (Walls.pic == null) == (wall == "Phone's own") }; nap(900)
            main { assertEquals(dark == "Dark", Theme.dark); ok("glass on $n", Pal.pane(.5f), 1f); ok("search on $n", Pal.pane(.5f, left = Behind.left()), Behind.left()); L.editMode(true) }; shot("glass-$n-1-edit"); main { L.editMode(false); L.openFolder(f) }; shot("glass-$n-2-folder"); main { L.closeAll() }; nap(700)
            main { L.openSearch() }; shot("glass-$n-3-search"); main { L.closeAll() }; nap(700); main { L.openDrawer() }; shot("glass-$n-4-apps"); main { L.closeAll() }; nap(700); val i = main { L.dock.first() }; main { L.openMenu(i, L.rectOf(i.id)!!) }; shot("glass-$n-5-menu"); main { L.closeAll() }; nap(500)
        }
        sh("cmd uimode night yes"); main { Store.put("theme", "System"); L.set("wallpaper", "Alpenglow") }; until("the phone's dark mode") { Theme.dark }; sh("cmd uimode night no"); until("the phone's light mode") { !Theme.dark }
        android.util.Log.i("TestRunner", "finished: blur behind the window: " + main { Walls.mist })
    }
    /** A picture chosen in the launcher becomes the phone's own too, and the page you are on stays open. */
    @Test fun r_wallpaperGoesToThePhone() { fresh(); val m = android.app.WallpaperManager.getInstance(ins.targetContext); val home = android.app.WallpaperManager.FLAG_SYSTEM; val lock = android.app.WallpaperManager.FLAG_LOCK; fun id(w: Int) = m.getWallpaperId(w)
        val was = id(home); main { L.set("wallpaper", "Forest") }; nap(3000); assertEquals("turned off, the phone keeps its own", was, id(home))
        main { L.openSettings("appearance"); L.set("wallPhone", true); L.set("wallpaper", "Desert") }; until("the phone's wallpaper", 20_000) { id(home) != was }; nap(4000); val now = id(home); val locked = id(lock)
        main { assertNotNull("the settings stay open", L.topWin); assertNotNull(L.act); assertEquals("Desert", Store.str("wallpaper")) }; shot("wall-1-settings"); assertNotEquals("the lock screen keeps the old one", now, locked)
        main { L.closeAll() }; shot("wall-2-launcher"); main { L.set("wallpaper", "Phone's own") }; nap(2500); assertEquals(now, id(home)); shot("wall-3-phone")
        main { Walls.choose("Forest", "always", false, false, true, true) }; until("both", 20_000) { id(home) != now && id(lock) != locked && Store.memo["lockSent"] != null }; nap(2000); val h2 = id(home); val l2 = id(lock)
        main { Walls.choose("City", "always", true, false, false, true) }; until("only the lock screen", 20_000) { id(lock) != l2 }; nap(2000); assertEquals("the home screen keeps its own", h2, id(home)); main { assertEquals("Forest", Walls.slots()[0].name); assertEquals("City", Walls.lock()[0].name); for (k in WALL_KEYS) Store.put(k, null); Store.put("wallPhone", false) }
    }
    /** The widgets page: hold to edit, add, move, resize and remove, with real fingers where it matters. Leaving the settings ends editing. */
    @Test fun s_widgetsPageCanBeEdited() { fresh(); main { L.home.side = null; Store.changed(); L.goPage(-1) }; nap(1500); shot("side-1-page"); val l = main { L.sideItems().toList() }; assertEquals(5, l.size)
        fun touch(x: Float, y: Float, x2: Float, y2: Float, ms: Int) { val d = L.den; sh("input swipe ${(x * d).toInt()} ${(y * d).toInt()} ${(x2 * d).toInt()} ${(y2 * d).toInt()} $ms"); nap(900) }
        val r = main { L.rectOf(l[1].id)!! }; touch(r.cx, r.cy, r.cx, r.cy, 900); main { assertSame("holding opens its menu", l[1], L.menu?.item) }; shot("side-2-menu"); main { L.closeMenu(true); L.editMode(true) }; nap(900); shot("side-3-edit")
        val a = main { L.rectOf(l[0].id)!! }; val b = main { L.rectOf(l[2].id)!! }; main { L.startDrag(l[0], a.cx, a.cy) }; repeat(25) { i -> main { L.moveSide(b.cx + i % 3 - 1, b.cy + i % 2) }; nap(40) }; shot("side-4-drag"); main { L.endSide() }; until("drop") { L.D == null }; main { assertEquals("it moved", 2, L.home.side!!.indexOf(l[0])) }
        val x = main { val q = L.rectOf(l[1].id)!!; crossBox(l[1], q, L.geo.icon) }; sh("input tap ${(x.cx * L.den).toInt()} ${(x.cy * L.den).toInt()}"); nap(900); main { assertNull("the cross removes it", L.home.where(l[1].id)); L.undo(); assertNotNull("undo brings it back", L.home.where(l[1].id)) }
        main { L.openSheet("gallery") }; shot("side-5-picker"); main { L.addSide(Item.widget("clock", "L")) }; nap(1500); main { assertEquals(6, L.home.side!!.size); assertTrue("still on the page", L.onSide); val again = core().home; assertEquals("it is kept", L.home.side!!.map { it.id }, again.side!!.map { it.id }) }; shot("side-6-added")
        main { L.openSettings("icons") }; nap(1200); main { assertTrue(L.edit); while (L.topWin != null) L.back() }; nap(900); main { assertFalse("leaving the settings ends editing", L.edit); assertTrue(L.onSide) }; shot("side-7-done")
        touch(L.W / 2, L.H * .8f, L.W / 2, L.H * .3f, 250); shot("side-8-scrolled"); main { L.goPage(0) }
    }
    private fun core() = io.github.lin8x.fluidlauncher.World.of(org.json.JSONObject(Store.world.json().toString()))
    /** Every style and effect on real icons and on an icon pack, and the page that shows what fitting does. */
    @Test fun t_iconLooks() { fresh(); main { Store.put("cols", 4); L.home.pages.clear(); L.home.pages += Page(Apps.all.filter { it.user == Apps.me }.take(16).map { Item.app(it.key) }.toMutableList()); Store.changed() }; nap(1200)
        for (f in FX) { main { L.set("fx", f) }; nap(1200); shot("fx-${f.lowercase().replace(' ', '-')}") }
        main { L.set("fx", "Neon"); L.set("pack", "Line") }; nap(900); shot("fx-neon-line"); main { L.set("fx", "3D"); L.set("look", "Themed"); L.set("pack", "Built-in") }; nap(900); shot("fx-3d-themed"); main { L.set("fx", "None") }
        for (k in LOOKS - "Automatic") { main { L.set("look", k) }; nap(1100); shot("style-${k.lowercase()}") }
        main { L.set("look", "Default"); val a = L.home.pages[0].items; L.change(a[0].app, "look", "Tinted"); L.change(a[1].app, "fx", "Neon"); L.change(a[2].app, "size", 130); L.change(a[3].app, "size", 70); L.change(a[4].app, "look", "Dark") }; nap(1100); shot("own-looks"); main { L.openSettings("app:" + L.home.pages[0].items[0].app) }; nap(1500); shot("own-page"); main { L.closeAll(); Store.world.custom.clear(); Store.changed() }
        main { L.set("fx", "None"); L.set("look", "Default"); L.openSettings("icons") }; nap(1500); shot("looks-1-settings"); main { L.openSettings("icons", "fx") }; nap(1500); shot("looks-2-effects"); main { L.openSettings("folders") }; shot("looks-3-folders")
        // A made-up pack: it has a round picture for the first three apps only.
        val dir = java.io.File(act.cacheDir, "made").apply { mkdirs() }; val us = main { Apps.all.filter { it.user == Apps.me }.take(3) }.mapIndexed { i, a -> val b = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val p = android.graphics.Paint(1); p.color = listOf(0xffd64545, 0xff3f8f5f, 0xff4a63c8)[i].toInt(); c.drawCircle(96f, 96f, 80f, p); p.color = -1; c.drawCircle(96f, 96f, 34f, p); java.io.File(dir, a.label + ".png").also { f -> f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }.let { android.net.Uri.fromFile(it) } }
        val pack = IconPacks.add("Made up", us)!!; main { L.set("pack", pack.id); L.openSettings("packs") }; nap(2000); shot("looks-4-packs"); main { L.closeAll() }; for (o in TUNE) { main { L.set("tune", o) }; nap(900); shot("tune-${o.lowercase().replace(' ', '-')}") }
        main { L.set("tune", "Only missing"); L.set("look", "Tinted") }; nap(900); shot("tune-tinted"); main { L.set("look", "Default"); L.set("fx", "Sticker") }; nap(900); shot("tune-sticker"); main { Store.assign(emptyMap(), emptyMap()); IconPacks.remove(pack.id) }
    }
    /** The music widget with songs of our own: its colors follow the cover, and it can be turned off. */
    @Test fun u_musicTakesTheCoversColors() { fresh(); val me = "${act.packageName}/${BadgeService::class.java.name}"; sh("cmd notification allow_listener $me")
        main { L.home.pages.clear(); L.home.pages += Page(mutableListOf(Item.widget("music", "M"), Item.widget("music", "S"))); Store.changed() }
        val s = main { android.media.session.MediaSession(act, "test") }
        fun play(name: String, vararg c: Long) { val b = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888); val k = android.graphics.Canvas(b); val p = android.graphics.Paint(1); k.drawColor(c[0].toInt()); c.drop(1).forEachIndexed { i, x -> p.color = x.toInt(); k.drawCircle(150f, 150f, 110f - i * 50, p) }
            main { s.setMetadata(android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE, name).putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "Made up").putBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART, b).build()); s.setPlaybackState(android.media.session.PlaybackState.Builder().setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 1f).build()); s.isActive = true }; until(name) { Music.title == name && Music.tones != null }; nap(1200); shot("music-${name.lowercase()}") }
        try {
            play("Ocean", 0xff0d5fb8, 0xff35c2c9); val sea = main { Music.tones!! }; assertTrue((sea.first and 255) > (sea.first shr 16 and 255)); play("Ember", 0xffd8352a, 0xffffb020); val fire = main { Music.tones!! }; assertTrue((fire.first shr 16 and 255) > (fire.first and 255))
            play("Lemon", 0xfffff27a, 0xffffffff); play("Paper", 0xffffffff, 0xff111111); main { Store.put("musicArt", false) }; nap(1200); shot("music-off")
        } finally { main { s.release() }; sh("cmd notification disallow_listener $me") }
    }
    /** Six full pages, turned with a finger. Writes down how long the app itself worked on each frame. */
    @Test fun v_pagesTurnSmoothly() { fresh()
        main { val apps = Apps.all.map { it.key }; var n = 0; L.home.pages.clear(); repeat(6) { p -> L.home.pages += Page(((if (p == 2) listOf(Item.widget("weather", "M"), Item.widget("calendar", "S"), Item.widget("clock", "S")) else emptyList()) + List(if (p == 2) 8 else 20) { Item.app(apps[n++ % apps.size]) }).toMutableList()) }; Store.changed(); L.goPage(0) }; nap(4000)
        val all = java.util.Collections.synchronizedList(ArrayList<Double>()); val t = android.os.HandlerThread("frames").apply { start() }
        val see = android.view.Window.OnFrameMetricsAvailableListener { _, m, _ -> if (L.pos.busy || Touch.down) all += listOf(android.view.FrameMetrics.INPUT_HANDLING_DURATION, android.view.FrameMetrics.ANIMATION_DURATION, android.view.FrameMetrics.LAYOUT_MEASURE_DURATION, android.view.FrameMetrics.DRAW_DURATION).sumOf { m.getMetric(it) } / 1e6 }
        val (w, h) = main { L.W * L.den to L.H * L.den }; val out = StringBuilder(); fun turn(to: Int) { val a = (w * if (to > 0) .85 else .15).toInt(); sh("input swipe $a ${(h * .5).toInt()} ${w.toInt() - a} ${(h * .5).toInt()} 160"); nap(1100) }
        fun next() = main { val p = L.page(); listOf(p - 1, p + 1).filter { it in 0 until L.n }.forEach { q -> assertTrue("page $q is there before the finger moves", L.nodes.values.any { it.page == q }) } }
        // An emulator paints with the processor, so times on the clock say little about a phone. What each thread worked is what counts.
        fun paint() = java.io.File("/proc/self/task").listFiles().orEmpty().filter { runCatching { java.io.File(it, "comm").readText().trim() }.getOrNull() == "RenderThread" }.sumOf { runCatching { java.io.File(it, "schedstat").readText().substringBefore(' ').toLong() }.getOrDefault(0) } / 1e6
        val work = java.util.Collections.synchronizedList(ArrayList<Double>()); var was = 0L; var watch = false
        val tick = object : android.view.Choreographer.FrameCallback { override fun doFrame(t: Long) { val now = android.os.Debug.threadCpuTimeNanos(); if (was != 0L && (L.pos.busy || Touch.down)) work += (now - was) / 1e6; was = now; if (watch) android.view.Choreographer.getInstance().postFrameCallback(this) } }
        val heavy = ArrayList<Double>()
        fun round(name: String) { all.clear(); work.clear(); val p0 = paint(); main { was = 0; watch = true; android.view.Choreographer.getInstance().postFrameCallback(tick) }; main { act.window.addOnFrameMetricsAvailableListener(see, android.os.Handler(t.looper)) }; val on = ArrayList<Int>(); repeat(5) { if (L.ahead > 0) next(); turn(1); on += main { L.page() } }; repeat(5) { turn(-1); on += main { L.page() } }; main { act.window.removeOnFrameMetricsAvailableListener(see) }
            main { watch = false }; val c = work.toList().sorted(); out.append("$name: main thread %.0f ms in ${c.size} frames, half under %.1f, 95%% under %.1f, slowest %.1f; painting thread %.0f ms\n".format(c.sum(), c[c.size / 2], c[c.size * 95 / 100], c.last(), paint() - p0)); heavy += c[c.size * 95 / 100]; val l = all.toList().sorted(); out.append("$name: ${l.size} frames, half under %.1f ms, 95%% under %.1f ms, slowest %.1f ms, over 8 ms: %d, over 16 ms: %d\n".format(l[l.size / 2], l[l.size * 95 / 100], l.last(), l.count { it > 8 }, l.count { it > 16 })); android.util.Log.i("FluidLauncher", "pages: $out"); assertEquals("every swipe turns one page", listOf(1, 2, 3, 4, 5, 4, 3, 2, 1, 0), on) }
        round("warming up"); for (far in listOf(3, 0, 3, 0)) { main { L.ahead = far; Store.changed() }; nap(3000); round(if (far > 0) "built ahead" else "built on the way") }; assertTrue("building ahead helps: $heavy", heavy[1] < heavy[2] && heavy[3] < heavy[4]); main { L.ahead = 3; Store.changed() }; nap(2500); val q = (h * .4).toInt(); val half = Thread { sh("input swipe ${(w * .8).toInt()} $q ${(w * .35).toInt()} $q 1500") }.apply { start() }; nap(1100); sh("screencap -p /sdcard/fl/pages-between.png"); half.join(); nap(900); main { L.goPage(0) }; nap(1200)
        main { L.ahead = 3; Store.changed() }; nap(3000); repeat(3) { val y = (h * .5).toInt(); sh("input swipe ${(w * .85).toInt()} $y ${(w * .15).toInt()} $y 60") }; nap(1200); assertEquals("three quick swipes turn three pages", 3, main { L.page() }); t.quitSafely(); android.util.Log.i("FluidLauncher", "pages: $out"); java.io.File(act.getExternalFilesDir(null), "pages.txt").writeText(out.toString()); sh("cp ${act.getExternalFilesDir(null)}/pages.txt /sdcard/fl/pages.txt")
    }
}
