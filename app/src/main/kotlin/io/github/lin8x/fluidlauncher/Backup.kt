package io.github.lin8x.fluidlauncher

import android.app.ActivityManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lin8x.fluidlauncher.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One file with a home screen in it: pages, folders, looks, gestures and pictures. PINs, locks and decoy mode are never part of it.
 * It is a ZIP with backup.json, pics/ and packs/, and with a password it is wrapped by [Vault].
 * The same button also reads the backups of two other launchers (see [OldBackup]).
 */
object Backup {
    private val work = Executors.newSingleThreadExecutor { Thread(it, "backup") }
    private const val ROOM = 400L shl 20
    private val SECRET = listOf("locks", "decoy")
    private fun secret(k: String) = ROWS[k]?.sec?.id in SECRET
    private val SAFE = Regex("(pics|packs/k\\d+)/[A-Za-z0-9_-][A-Za-z0-9._-]*")

    // ---------- settings as text ----------
    private fun open(): Map<String, Any> = Store.set.filter { !secret(it.key) && it.value != "Decoy mode" }
    fun code(): String = JSONObject().put("fluidlauncher", 1).put("set", JSONObject(open())).put("anim", Store.animJson(Store.anim)).toString()
    /** Settings and movements from a code. Your lock settings stay as they are. Null when it isn't one. */
    fun readCode(s: String): Pair<Map<String, Any>, Map<String, Anim>>? { val o = runCatching { JSONObject(s.trim()) }.getOrNull() ?: return null; if (o.optJSONObject("set") == null && o.optJSONObject("anim") == null) return null; return Store.settings(o.optJSONObject("set")).filter { !secret(it.key) } + Store.set.filter { secret(it.key) } to Store.anims(o.optJSONObject("anim")) }

    fun diagnostics(c: Context): String {
        val g = Launcher.geo; val m = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        return listOf("FluidLauncher ${BuildConfig.VERSION_NAME}${if (BuildConfig.STORE) " (store)" else ""}, ${if (SigningKey.isOfficial(SigningKey.installed(c))) "official" else "own build"}", "Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}", "Memory ${m.totalMem shr 20} MB",
            "Window ${g.W.toInt()} x ${g.H.toInt()} dp, density ${Launcher.den}, text ${Ts()}", "Grid ${g.cols} x ${g.rows}, ${Launcher.n} pages, ${Apps.all.size} apps, ${Launcher.home.apps().count { it.app !in Apps.by }} not found, ${Apps.all.count { it.archived }} archived", "Allowed: " + Perms.ALL.filter { Perms.has(c, it.id) }.joinToString { it.id },
            "Settings: " + open().entries.joinToString { (k, v) -> k + "=" + v.toString().let { if (it.startsWith("Open ")) "an app" else if (it.startsWith("p:") || it.startsWith("o:")) "a pack" else it } }, "Animations: " + Store.animJson(Store.anim)).joinToString("\n")
    }
    private fun Ts() = io.github.lin8x.fluidlauncher.ui.Ts.all

    // ---------- writing ----------
    private fun json(): JSONObject = JSONObject(code()).put("v", 1).put("world", Store.world.json()).put("note", Store.memo[Widgets.mk("note")]).put("photo", Store.memo[Widgets.mk("photo")]).put("media", Media.json(Media.shown())).put("wallShades", Walls.shadesJson()).put("wallGone", Media.gone.joinToString("\n"))
        .put("styles", Store.settingsJson().optJSONArray("styles"))

    fun save(c: Context, to: Uri, pass: CharArray?, then: (Boolean) -> Unit) {
        val o = json(); val text = o.toString()
        work.execute { val ok = runCatching {
            val raw = c.contentResolver.openOutputStream(to, "wt") ?: throw IOException("can't write"); ZipOutputStream((if (pass != null) Vault.seal(raw, pass) else raw).buffered()).use { z ->
                fun put(n: String, f: (ZipOutputStream) -> Unit) { z.putNextEntry(ZipEntry(n)); f(z); z.closeEntry() }
                put("backup.json") { it.write(text.toByteArray()) }
                // Pictures of decoy mode stay out, just as decoy mode itself.
                // Videos can be big, so there is a limit, and what doesn't fit just isn't there after restoring.
                var left = 300L shl 20; for (f in Pics.dir.listFiles().orEmpty().sortedBy { it.length() }) if ((f.name in text || f.name == "wall.webp" && "Your photo" in text) && f.length() <= left.also { _ -> left -= f.length() }) put("pics/" + f.name) { f.inputStream().use { i -> i.copyTo(it) } }
                for (d in File(Disk.dir, "packs").listFiles().orEmpty()) if ("o:" + d.name in text) for (f in d.listFiles().orEmpty()) put("packs/${d.name}/${f.name}") { f.inputStream().use { i -> i.copyTo(it) } }
            }
        }.onFailure { Log.w(TAG, "no backup", it) }.isSuccess; pass?.fill('0'); Launcher.main.post { then(ok) } }
    }

    // ---------- automatic copies ----------
    private val copies get() = File(Disk.dir, "copies").apply { mkdirs() }
    fun copies(): List<File> = if (Locks.decoy) emptyList() else copies.listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.lastModified() }.orEmpty()
    /** Keeps what you have now, before something bigger changes it. */
    fun keep() { if (Locks.decoy) return; if (Disk.put(File(copies, "${System.currentTimeMillis()}.json"), json().toString().toByteArray())) copies().drop(3).forEach { it.delete() } }
    fun restoreCopy(f: File) { val o = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return Launcher.toast(t("That copy couldn't be read")); offer(o, null) {} }

    /** Throws away pictures nothing uses any more. */
    fun sweep() { if (Store.memo["home"] == null) return; val now = listOf(Store.mine.json(), Store.decoy.json(), JSONObject(Store.memo.toMap())).joinToString(); work.execute { val all = now + copies.listFiles().orEmpty().joinToString { runCatching { it.readText() }.getOrDefault("") }; Pics.sweep(Pics.dir.list().orEmpty().filter { it in all || it == "wall.webp" }.toSet()) } }

    // ---------- reading ----------
    /** A backup that is waiting for its password. */
    var locked by mutableStateOf<Uri?>(null); private set
    private var after: () -> Unit = {}

    fun open(c: Context, u: Uri, then: () -> Unit) {
        Launcher.toast(t("Reading the backup")); after = then
        work.execute {
            val head = runCatching { c.contentResolver.openInputStream(u)!!.use { i -> ByteArray(4).also { var n = 0; while (n < 4) { val k = i.read(it, n, 4 - n); if (k < 0) break; n += k } } } }.getOrNull()
            when { head == null -> say(t("The file couldn't be opened")); head.contentEquals(Vault.MAGIC) -> Launcher.main.post { Launcher.hideToast(); locked = u; Launcher.openSheet("password") }
                head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() -> read(c, then) { c.contentResolver.openInputStream(u)!! }
                else -> { val s = runCatching { c.contentResolver.openInputStream(u)!!.use { it.reader().buffered().let { r -> val b = CharArray(2_000_000); val n = r.read(b); String(b, 0, maxOf(0, n)) } } }.getOrDefault(""); Launcher.main.post { val o = readCode(s); if (o == null) Launcher.toast(t("That isn't a backup this app can read")) else { keep(); Launcher.assign(o.first, o.second); Launcher.toast(t("Your setup is in place")); then() } } } }
        }
    }
    /** Tries a password. [wrong] runs when it doesn't fit. */
    fun unlock(c: Context, pass: CharArray, wrong: () -> Unit) { val u = locked ?: return; val then = after; work.execute { try { val i = Vault.open(c.contentResolver.openInputStream(u)!!, pass); Launcher.main.post { locked = null; Launcher.closeSheet() }; read(c, then) { i } } catch (e: Vault.WrongPassword) { Launcher.main.post(wrong) } catch (e: Exception) { Log.w(TAG, "can't open the backup", e); Launcher.main.post(wrong) } finally { pass.fill('0') } } }

    private fun say(s: String) = Launcher.main.post { Launcher.toast(s) }.let { }

    private fun read(c: Context, then: () -> Unit, source: () -> InputStream) {
        val dir = File(c.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            var room = ROOM; val dbs = ArrayList<File>(); val prefs = HashMap<String, String>(); var info: OldLook? = null; var own: JSONObject? = null; var wall: File? = null; var n = 0
            fun InputStream.take(max: Long, to: java.io.OutputStream) { val b = ByteArray(1 shl 16); var left = minOf(max, room); while (true) { val k = read(b); if (k < 0) break; left -= k; room -= k; if (left < 0) throw IOException("too big"); to.write(b, 0, k) } }
            fun InputStream.bytes(max: Long) = java.io.ByteArrayOutputStream().also { take(max, it) }.toByteArray()
            ZipInputStream(source().buffered()).use { z -> while (n++ < 20_000) { val e = z.nextEntry ?: break; val name = e.name; if (e.isDirectory) continue; val last = name.substringAfterLast('/')
                when {
                    name == "backup.json" -> own = JSONObject(String(z.bytes(20L shl 20)))
                    own != null -> if (SAFE.matches(name)) { val f = File(dir, name); f.parentFile!!.mkdirs(); f.outputStream().use { o -> z.take(Media.MOST + 1, o) } }
                    last.endsWith(".db") -> dbs += File(dir, "old${dbs.size}.db").also { f -> f.outputStream().use { o -> z.take(100L shl 20, o) } }
                    last == "wallpaper.png" -> wall = File(dir, last).also { f -> f.outputStream().use { o -> z.take(60L shl 20, o) } }
                    last == "info.pb" -> info = OldBackup.info(z.bytes(1L shl 20))
                    last.endsWith(".xml") -> runCatching { prefs.putAll(OldBackup.prefs(z.bytes(8L shl 20))) }
                }
            } }
            own?.let { o -> Launcher.main.post { offer(o, dir, then) }; return }
            val rows = dbs.firstNotNullOfOrNull { rows(it) }; if (rows == null) return say(t("That isn't a backup this app can read"))
            val look = OldBackup.look(prefs).let { p -> info?.let { i -> OldLook(i.cols, i.rows, i.dock, p.pack) } ?: p }; val byCell = info == null
            Launcher.main.post { offer(OldBackup.convert(rows, look, byCell, ::find), look.pack, wall, then) }
        } catch (e: Exception) { Log.w(TAG, "can't read the backup", e); say(t("The backup is damaged or not complete")) }
    }

    private fun rows(f: File): List<OldRow>? = try {
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { d -> d.rawQuery("SELECT * FROM favorites LIMIT 20000", null).use { q ->
            fun at(k: String) = q.getColumnIndex(k)
            val id = at("_id"); val ti = at("title"); val i = at("intent"); val c = at("container"); val s = at("screen"); val x = at("cellX"); val y = at("cellY"); val w = at("spanX"); val h = at("spanY"); val ty = at("itemType"); val p = at("appWidgetProvider")
            if (id < 0 || c < 0 || ty < 0) return null
            fun str(n: Int) = if (n < 0 || q.isNull(n)) "" else q.getString(n)
            fun long(n: Int) = if (n < 0 || q.isNull(n)) 0L else q.getLong(n)
            fun num(n: Int, d: Double) = if (n < 0 || q.isNull(n)) d else q.getDouble(n)
            ArrayList<OldRow>().apply { while (q.moveToNext()) add(OldRow(long(id), str(ti), str(i), long(c), long(s), num(x, 0.0), num(y, 0.0), num(w, 1.0), num(h, 1.0), long(ty).toInt(), str(p))) }
        } }
    } catch (e: Exception) { Log.w(TAG, "can't read a table", e); null }

    /** The installed app an entry of another launcher stands for. */
    private fun find(k: String): String? { if (k in Apps.by) return k; if (k.startsWith("s:")) return null; val p = k.substringBefore('/'); return Apps.all.firstOrNull { it.pkg == p && it.shortcut == null && it.user == Apps.me }?.key }

    private fun count(h: Home) = h.pages.size.let { p -> val a = h.apps().size; val f = (h.dock + h.pages.flatMap { it.items }).count { it.isFolder }; listOfNotNull(if (p == 1) t("1 page") else t("%s pages", p), if (a == 1) t("1 app") else t("%s apps", a), if (f == 0) null else if (f == 1) t("1 folder") else t("%s folders", f)).joinToString() + "." }

    private fun offer(o: JSONObject, dir: File?, then: () -> Unit) {
        val w = o.optJSONObject("world")?.let { World.of(it) }; val code = readCode(o.toString()); if (w == null || code == null) return Launcher.toast(t("That isn't a backup this app can read"))
        val gone = w.home.apps().map { it.app }.distinct().filter { it !in Apps.by }; Launcher.hideToast()
        Launcher.ask(t("Use this backup?"), count(w.home) + (if (gone.isNotEmpty()) " " + t("%s apps aren't installed here and are left out.", gone.size) else "") + " " + t("It replaces your home screen and settings. A copy of what you have now is kept."), Btn(t("Use it")) {
            keep(); for (f in dir?.walkTopDown()?.filter { it.isFile }.orEmpty()) { val to = File(Disk.dir, f.relativeTo(dir!!).path); to.parentFile!!.mkdirs(); f.copyTo(to, true) }; dir?.deleteRecursively()
            w.home.keep { !it.isApp || it.app in Apps.by }; if (w.home.pages.isEmpty()) w.home.pages += Page()
            // Another phone numbers its widgets differently, so those have to be connected again.
            for (i in w.home.widgets()) for (n in i.w.indices) { val x = i.w[n]; if (Widgets.isSys(x) && Widgets.info(x)?.provider != Widgets.provider(x)) i.w[n] = "sys:0|" + x.substringAfter('|') }
            if (Launcher.edit) Launcher.editMode(false); if (Locks.decoy) Store.replace(null, w) else Store.replace(w, null); Store.remember("home", "1"); o.optString("note").takeIf { it.isNotEmpty() }?.let { Store.remember(Widgets.mk("note"), it) }; o.optString("photo").takeIf { it.isNotEmpty() }?.let { Store.remember(Widgets.mk("photo"), it) }
            val had = Store.styles.map { it.name }; Store.saveStyles(Store.styles + o.optJSONArray("styles").list().map { s -> Saved(s.optString("name").take(40), Store.settings(s.optJSONObject("set")), Store.anims(s.optJSONObject("anim"))) }.filter { it.name.isNotEmpty() && it.name !in had })
            Media.bring(runCatching { JSONArray(o.optString("media", "[]")) }.getOrNull().list().mapNotNull { Medium.of(it) }); Walls.shades(Walls.shades + Walls.shades(o.optString("wallShades", "{}"))); Media.bringGone(o.optString("wallGone")); Store.remember("photoN", System.currentTimeMillis().toString()); if (Media[OWN_PHOTO] == null) Media.photoChanged(); Launcher.assign(code.first, code.second); Thread({ IconPacks.scan() }, "packs").start(); Launcher.arriveNew(); Launcher.toast(t("Your setup is in place")); then()
        }, Btn(t("Cancel")) { dir?.deleteRecursively() })
    }

    /** What [Copier] saw on another home screen. */
    fun moved(rows: List<OldRow>, look: OldLook, then: () -> Unit) = offer(OldBackup.convert(rows, look, false, ::find), "", null, then)

    private fun offer(m: Moved, pack: String, wall: File?, then: () -> Unit) {
        Launcher.hideToast(); if (m.apps + m.widgets == 0) return Launcher.toast(t("Nothing in that backup fits this phone")); val old = Launcher.act?.cacheDir?.let { File(it, "restore") }
        val more = (if (m.widgets > 0) " " + if (m.widgets == 1) t("1 widget keeps its place. Tap it to turn it on.") else t("%s widgets keep their place. Tap each one to turn it on.", m.widgets) else "") + if (m.missing.isNotEmpty()) " " + t("Not on this phone, so left out: %s.", m.missing.take(5).joinToString() + if (m.missing.size > 5) " " + t("and %s more", m.missing.size - 5) else "") else ""
        Launcher.ask(t("Bring this over?"), count(m.home) + more + " " + t("It replaces your pages and dock. Your wallpaper comes too. The rest of your look and your gestures stay, and a copy of what you have now is kept."), Btn(t("Bring it over")) {
            // The wallpaper in the backup, or else the one the phone has now, which is what was behind the old home screen.
            val c = Launcher.act?.applicationContext; for (k in WALL_KEYS) Store.put(k, null); Store.put("wallpaper", PHONES); Store.remember("moved", if (Launcher.setup != null) "1" else null)
            work.execute { val got = wall != null && c != null && Pics.keep(c, Uri.fromFile(wall), 2600, "wall.webp") != null; old?.deleteRecursively(); if (got) Launcher.main.post { Store.remember("photoN", System.currentTimeMillis().toString()); Media.photoChanged(); Launcher.set("wallpaper", OWN_PHOTO) } }
            keep(); Launcher.act?.applied("wallpaper"); if (Launcher.edit) Launcher.editMode(false); Store.world.home = m.home; Store.remember("home", "1")
            Store.put("cols", m.cols); Store.put("rows", m.rows); Store.put("dockMax", m.dock); Store.put("dock", m.home.dock.isNotEmpty())
            // A grid bigger than this launcher allows can't keep the exact places, so icons start out in order.
            val same = Store.int("cols") == m.cols && Store.int("rows") == m.rows; Store.put("free", true); if (!same) m.home.pages.forEach { p -> p.items.forEach { it.cell = null } }
            if (pack.isNotEmpty() && IconPacks.list.any { it.id == "p:$pack" }) Store.put("pack", "p:$pack")
            Store.changed(); Launcher.arriveNew(); Launcher.toast(t("Your pages are here")); then()
        }, Btn(t("Cancel")) { old?.deleteRecursively() })
    }
}
