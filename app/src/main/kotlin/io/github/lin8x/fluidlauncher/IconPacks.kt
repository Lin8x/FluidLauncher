package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.math.max

/** Pictures the launcher keeps for itself: app pictures, the wallpaper, photo widgets. */
object Pics {
    val dir get() = File(Disk.dir, "pics").apply { mkdirs() }

    /** Copies a picture in, no larger than [side] pixels. Returns its file name, or null when it can't be read. Not on the main thread. */
    @SuppressLint("ExifInterface") fun keep(c: Context, u: Uri, side: Int, name: String = "p${System.currentTimeMillis()}.webp"): String? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
        o.inJustDecodeBounds = false; o.inSampleSize = 1; while (max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= side) o.inSampleSize *= 2
        val turn = c.contentResolver.openInputStream(u)!!.use { runCatching { android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1) }
        val b = c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }!!
        val s = minOf(1f, side.toFloat() / max(b.width, b.height)); val m = android.graphics.Matrix().apply { postScale(s, s); when (turn) { 3 -> postRotate(180f); 6 -> postRotate(90f); 8 -> postRotate(270f) } }
        val r = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true); if (Disk.put(File(dir, name), webp(r))) name else null
    } catch (e: Exception) { Log.w(TAG, "can't read a picture", e); null }

    @Suppress("DEPRECATION") fun webp(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.WEBP, 90, it) }.toByteArray()

    /** Deletes pictures nothing uses any more. */
    fun sweep(used: Set<String>) { dir.listFiles()?.forEach { if (it.name !in used && System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() } }
}

/** An icon pack. Ids: a built-in name, "p:package" for an installed pack, "o:folder" for one you added yourself. */
class Pack(val id: String, val name: String)

@SuppressLint("StaticFieldLeak", "DiscouragedApi")
object IconPacks {
    private lateinit var c: Context
    var list by mutableStateOf<List<Pack>>(emptyList()); private set
    /** Goes up when a pack changed, so icons are drawn again. */
    @Volatile var version = 0; private set
    var shown by mutableIntStateOf(0); private set
    private val filters = ConcurrentHashMap<String, Map<String, String>>()
    private val owns = ConcurrentHashMap<String, Own>()
    private val THEME = listOf("org.adw.launcher.THEMES", "com.gau.go.launcherex.theme")

    private class Own(val name: String, val names: MutableMap<String, String>, val given: MutableMap<String, String>)
    private val root get() = File(Disk.dir, "packs").apply { mkdirs() }

    fun open(ctx: Context) { c = ctx; Thread({ scan() }, "packs").start() }
    fun nameOf(id: String) = list.firstOrNull { it.id == id }?.name ?: if (id.startsWith("p:") || id.startsWith("o:")) t("Missing pack") else t(id)
    /** The first look at the packs changes nothing about the icons, so it doesn't draw them again. */
    private var scanned = false
    private val stamps = ConcurrentHashMap<String, String>()
    /** Changes when the pack does. */
    fun stamp(id: String) = if (id.startsWith("p:") || id.startsWith("o:")) stamps.getOrPut(id) { runCatching { if (id.startsWith("p:")) c.packageManager.getApplicationInfo(id.drop(2), 0).sourceDir else File(File(root, id.drop(2)), "pack.json").lastModified().toString() }.getOrNull() ?: "gone" } else id
    private fun bump() { stamps.clear(); version++; shown = version }

    fun scan() {
        val pm = c.packageManager; val out = ArrayList<Pack>()
        THEME.flatMap { runCatching { pm.queryIntentActivities(Intent(it), 0) }.getOrDefault(emptyList()) }.distinctBy { it.activityInfo.packageName }.forEach { out += Pack("p:" + it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        root.listFiles()?.filter { File(it, "pack.json").exists() }?.forEach { d -> own(d.name)?.let { out += Pack("o:" + d.name, it.name) } }
        val l = out.sortedBy { it.name.lowercase() }; android.os.Handler(android.os.Looper.getMainLooper()).post { list = l; if (scanned) bump(); scanned = true }
    }
    fun changed(pkg: String) { if (filters.remove(pkg) != null || list.any { it.id == "p:$pkg" } || THEME.any { runCatching { c.packageManager.queryIntentActivities(Intent(it).setPackage(pkg), 0).isNotEmpty() }.getOrDefault(false) }) Thread({ scan() }, "packs").start() }

    /** The picture a pack has for an app, or null. */
    fun drawable(pack: String, a: App): Drawable? = when {
        // A web app has no entry of its own, so its name decides.
        a.shortcut != null || a.pkg.startsWith("org.chromium.webapk") -> named(pack, a)?.let { picture(pack, it) }
        pack.startsWith("p:") -> filter(pack.drop(2))[a.pkg + "/" + a.cls]?.let { picture(pack, it) }
        pack.startsWith("o:") -> own(pack.drop(2))?.let { o -> (o.given[a.key] ?: o.names[norm(a.label)] ?: o.names[norm(a.pkg)] ?: o.names[norm(a.pkg.substringAfterLast('.'))])?.let { picture(pack, it) } }
        else -> null
    }
    private fun named(pack: String, a: App): String? { val n = norm(a.label); return if (n.length < 3) null else if (pack.startsWith("p:")) filter(pack.drop(2)).values.firstOrNull { norm(it) == n } else if (pack.startsWith("o:")) own(pack.drop(2))?.let { it.given[a.key] ?: it.names[n] } else null }
    fun has(pack: String, a: App): Boolean = if (a.shortcut != null || a.pkg.startsWith("org.chromium.webapk")) named(pack, a) != null else if (pack.startsWith("p:")) a.pkg + "/" + a.cls in filter(pack.drop(2)) else own(pack.drop(2))?.let { o -> a.key in o.given || norm(a.label) in o.names || norm(a.pkg) in o.names || norm(a.pkg.substringAfterLast('.')) in o.names } == true

    fun picture(pack: String, name: String): Drawable? = try {
        if (pack.startsWith("p:")) { val r = c.packageManager.getResourcesForApplication(pack.drop(2)); val id = r.getIdentifier(name, "drawable", pack.drop(2)).takeIf { it != 0 } ?: r.getIdentifier(name, "mipmap", pack.drop(2)); if (id == 0) null else r.getDrawableForDensity(id, 640, null) }
        else BitmapFactory.decodeFile(File(File(root, pack.drop(2)), name).path)?.let { BitmapDrawable(c.resources, it) }
    } catch (e: Exception) { null }

    /** Every picture in a pack, by name. Not on the main thread. */
    fun pictures(pack: String): List<String> = if (pack.startsWith("p:")) filter(pack.drop(2)).values.distinct().sorted() else own(pack.drop(2))?.names?.values?.distinct()?.sorted().orEmpty()

    private fun filter(pkg: String): Map<String, String> = filters.getOrPut(pkg) {
        val m = HashMap<String, String>()
        try {
            val r = c.packageManager.getResourcesForApplication(pkg); val id = r.getIdentifier("appfilter", "xml", pkg)
            val x: XmlPullParser = if (id != 0) r.getXml(id) else XmlPullParserFactory.newInstance().newPullParser().apply { setInput(r.assets.open("appfilter.xml"), null) }
            while (x.next() != XmlPullParser.END_DOCUMENT) if (x.eventType == XmlPullParser.START_TAG && x.name == "item") {
                val comp = x.getAttributeValue(null, "component") ?: continue; val d = x.getAttributeValue(null, "drawable") ?: continue
                val s = comp.substringAfter('{', "").substringBefore('}'); val pk = s.substringBefore('/'); var cl = s.substringAfter('/', ""); if (cl.startsWith(".")) cl = pk + cl
                if (pk.isNotEmpty() && cl.isNotEmpty()) m.putIfAbsent("$pk/$cl", d)
            }
        } catch (e: Exception) { Log.w(TAG, "an icon pack has no readable list", e) }
        m
    }

    // ---------- your own packs ----------
    fun norm(s: String) = s.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
    private fun own(id: String): Own? = owns[id] ?: runCatching {
        val o = JSONObject(File(File(root, id), "pack.json").readText()); fun map(k: String) = o.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } }.orEmpty().toMutableMap()
        Own(o.getString("name"), map("names"), map("given"))
    }.getOrNull()?.also { owns[id] = it }
    private fun save(id: String, o: Own) { Disk.put(File(File(root, id), "pack.json"), JSONObject().put("name", o.name).put("names", JSONObject(o.names as Map<*, *>)).put("given", JSONObject(o.given as Map<*, *>)).toString().toByteArray()) }

    class Added(val id: String, val found: Int, val spare: Int, val bad: Int)

    /** Reads the pictures out of .zip or .apk files or picks up single pictures. Nothing leaves the phone. Not on the main thread. */
    fun add(name: String, uris: List<Uri>): Added? {
        val id = "k" + System.currentTimeMillis(); val dir = File(root, id).apply { mkdirs() }; val o = Own(name, HashMap(), HashMap()); var bad = 0; var room = 200L shl 20
        fun one(file: String, s: InputStream) {
            val base = file.substringAfterLast('/').substringBeforeLast('.').replace(Regex("^(ic|icon|app)[_-]", RegexOption.IGNORE_CASE), ""); val key = norm(base); if (key.isEmpty() || key in o.names) return
            val b = s.readNBytesMax(8 shl 20); room -= b?.size ?: 0; val pic = b?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
            if (pic == null) { bad++; return }
            val k = minOf(1f, 192f / max(pic.width, pic.height)); val r = if (k < 1) Bitmap.createScaledBitmap(pic, (pic.width * k).toInt().coerceAtLeast(1), (pic.height * k).toInt().coerceAtLeast(1), true) else pic
            val f = "$key.webp"; File(dir, f).writeBytes(Pics.webp(r)); o.names[key] = f
        }
        val ok = Regex("\\.(png|webp|jpe?g)$", RegexOption.IGNORE_CASE)
        for (u in uris) try {
            val shown = c.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: u.lastPathSegment ?: "picture.png"
            c.contentResolver.openInputStream(u)?.use { s ->
                if (Regex("\\.(zip|apk)$", RegexOption.IGNORE_CASE).containsMatchIn(shown)) ZipInputStream(s.buffered()).use { z ->
                    var n = 0; while (n < 6000 && room > 0) { val e = z.nextEntry ?: break; if (!e.isDirectory && ok.containsMatchIn(e.name) && !e.name.endsWith(".9.png")) { n++; one(e.name, z) } }
                } else one(if (ok.containsMatchIn(shown)) shown else "$shown.png", s)
            }
        } catch (e: Exception) { Log.w(TAG, "can't read a pack file", e); bad++ }
        if (o.names.isEmpty()) { dir.deleteRecursively(); return null }
        save(id, o); owns[id] = o; val hit = Apps.all.count { has("o:$id", it) }; scan(); return Added("o:$id", hit, (o.names.size - hit).coerceAtLeast(0), bad)
    }
    private fun InputStream.readNBytesMax(max: Int): ByteArray? { val out = ByteArrayOutputStream(); val b = ByteArray(16384); while (true) { val n = read(b); if (n < 0) return out.toByteArray(); out.write(b, 0, n); if (out.size() > max) return null } }

    /** Gives one of a pack's pictures to an app the names didn't match. */
    fun give(pack: String, picture: String, app: String) { val id = pack.drop(2); val o = own(id) ?: return; o.given[app] = picture; save(id, o); bump() }
    fun spare(pack: String): List<String> { val o = own(pack.drop(2)) ?: return emptyList(); val used = o.given.values.toHashSet(); for (a in Apps.all) (o.names[norm(a.label)] ?: o.names[norm(a.pkg)] ?: o.names[norm(a.pkg.substringAfterLast('.'))])?.let { used += it }; return o.names.values.filter { it !in used }.sorted() }
    fun remove(pack: String) { val id = pack.drop(2); owns.remove(id); File(root, id).deleteRecursively(); list = list.filter { it.id != pack }; bump() }
    fun all(): JSONArray = JSONArray(list.filter { it.id.startsWith("o:") }.map { it.id })
}
