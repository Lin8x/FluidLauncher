package io.github.lin8x.fluidlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lin8x.fluidlauncher.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/** One of your own photos, videos or GIFs. Its [id] is the name of its file. Videos and GIFs play from [from] to [to], in milliseconds. */
data class Medium(val id: String, val name: String, val video: Boolean, val w: Int, val h: Int, val long: Int = 0, val from: Int = 0, val to: Int = long, val up: Placing = Placing(), val side: Placing = Placing(), val lock: Held? = null) {
    /** How it is on the lock screen, once it was set there. */
    data class Held(val from: Int, val to: Int, val up: Placing, val side: Placing)
    /** The way it is on the home screen or on the lock screen. */
    fun on(lock: Boolean): Medium { val k = if (lock) this.lock else null; return if (k == null) copy(lock = null) else copy(from = k.from, to = k.to, up = k.up, side = k.side, lock = null) }
    /** Keeps what was changed in [x], for one of the two or for both. */
    fun keep(x: Medium, home: Boolean, lock: Boolean): Medium { val m = if (lock) copy(lock = Held(x.from, x.to, x.up, x.side)) else this; return if (home) m.copy(from = x.from, to = x.to, up = x.up, side = x.side) else m }
    val file get() = File(Pics.dir, if (id == OWN_PHOTO) "wall.webp" else id)
    val gif get() = id.endsWith(".gif")
    val moves get() = video || gif
    /** It can sit differently on an upright and on a wide screen. */
    fun fit(w: Float, h: Float) = if (w > h * 1.05f) side else up
    fun with(w: Float, h: Float, f: Placing) = if (w > h * 1.05f) copy(side = f) else copy(up = f)

    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("video", video).put("w", w).put("h", h).put("long", long).put("from", from).put("to", to).put("up", json(up)).put("side", json(side)).also { o -> lock?.let { k -> o.put("lock", JSONObject().put("from", k.from).put("to", k.to).put("up", json(k.up)).put("side", json(k.side))) } }
    companion object {
        private fun json(f: Placing) = JSONObject().put("whole", f.whole).put("zoom", f.zoom.toDouble()).put("x", f.x.toDouble()).put("y", f.y.toDouble()).put("turn", f.turn).put("flip", f.flip).put("tilt", f.tilt).put("crop", JSONArray(listOf(f.crop.x, f.crop.y, f.crop.w, f.crop.h).map { it.toDouble() })).put("fill", f.fill).put("top", f.top).put("low", f.low).put("auto", f.auto)
        private val COLOR = Regex("#[0-9a-fA-F]{6}")
        /** Older versions only knew the first four. */
        private fun fit(o: JSONObject?): Placing { if (o == null) return Placing(); fun n(k: String, or: Double, a: Double, b: Double): Float { val v = o.optDouble(k, or); return (if (v.isNaN()) or else v.coerceIn(a, b)).toFloat() }; val d = Placing()
            val c = o.optJSONArray("crop")?.let { l -> List(4) { l.optDouble(it, -1.0).toFloat() } }?.takeIf { it[0] >= 0 && it[1] >= 0 && it[2] >= .01f && it[3] >= .01f && it[0] + it[2] <= 1.001f && it[1] + it[3] <= 1.001f }
            return Placing(o.optBoolean("whole"), n("zoom", 100.0, 1.0, 5000.0), n("x", 0.0, -1.0, 1.0), n("y", 0.0, -1.0, 1.0), Math.floorMod(o.optInt("turn") / 90 * 90, 360), o.optBoolean("flip"), o.optInt("tilt").coerceIn(-45, 45), if (c == null) d.crop else Crop(c[0], c[1], c[2], c[3]), o.optString("fill").takeIf { it in FILLS } ?: d.fill, o.optString("top").takeIf { COLOR.matches(it) } ?: d.top, o.optString("low").takeIf { COLOR.matches(it) } ?: d.low, o.optBoolean("auto")) }
        private val FILE = Regex("bg[0-9]{1,20}\\.(webp|vid|gif)")
        fun of(o: JSONObject): Medium? {
            val id = o.optString("id"); val w = o.optInt("w"); val h = o.optInt("h"); if (id != OWN_PHOTO && !FILE.matches(id) || w <= 0 || h <= 0) return null; val long = o.optInt("long").coerceAtLeast(0); val from = o.optInt("from").coerceIn(0, long)
            return Medium(id, o.optString("name").take(30), id.endsWith(".vid"), w, h, long, from, o.optInt("to", long).coerceIn(from, long), fit(o.optJSONObject("up")), fit(o.optJSONObject("side")), o.optJSONObject("lock")?.let { k -> val a = k.optInt("from").coerceIn(0, long); Held(a, k.optInt("to", long).coerceIn(a, long), fit(k.optJSONObject("up")), fit(k.optJSONObject("side"))) })
        }
    }
}

/** The pictures of a GIF. Belongs to one thread. */
@Suppress("DEPRECATION") class Gif(m: Medium) {
    private val film = Movie.decodeFile(m.file.path) ?: throw IOException("no GIF"); val long = film.duration(); val w = film.width(); val h = film.height()
    // Two that take turns: the one before may still be on its way to the screen.
    private val two = List(2) { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }; private var i = 0
    fun at(ms: Int): Bitmap { i = 1 - i; val b = two[i]; b.eraseColor(0xff000000.toInt()); film.setTime(ms.coerceIn(0, maxOf(0, long - 1))); film.draw(Canvas(b), 0f, 0f); return b }
}

/** Your own photos and videos for the background, copied into the launcher so they stay when the original goes. */
object Media {
    /** Also what a backup can hold, see [Backup]. */
    const val MOST = 200L shl 20
    private const val MOST_GIF = 50L shl 20
    var all by mutableStateOf<List<Medium>>(emptyList()); private set
    /** Added while decoy mode is on. */
    private var fresh = setOf<String>()
    private val work = Executors.newSingleThreadExecutor { Thread(it, "media") }

    fun load() {
        val l = runCatching { JSONArray(Store.memo["media"] ?: "[]") }.getOrNull().list().mapNotNull { Medium.of(it) }.filter { it.file.exists() }.distinctBy { it.id }
        all = if (l.none { it.id == OWN_PHOTO }) l + listOfNotNull(old()) else l
        gone = known(Store.memo["wallGone"].orEmpty())
    }
    /** Built-in ones that were taken out of the list. */
    var gone by mutableStateOf(setOf<String>()); private set
    /** Older versions listed a still and a moving one of each, and wrote the moving one with "|M". */
    private fun known(s: String) = s.split('\n').mapNotNull { x -> val n = x.substringBefore('|'); n.takeIf { it in SETS && ('|' !in x || it in ALWAYS_MOVES) } }.toSet()
    private fun gone(l: Set<String>) { gone = l; Store.remember("wallGone", l.joinToString("\n").ifEmpty { null }) }
    fun hide(n: String) = gone(gone + n)
    fun back(n: String) = gone(gone - n)
    fun allBack() = gone(emptySet())
    fun bringGone(s: String) { if (s.isNotEmpty()) gone(gone + known(s)) }
    /** The photo of older versions, and of a home screen that was brought over. */
    private fun old(): Medium? { val f = File(Pics.dir, "wall.webp"); if (!f.exists()) return null; val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); return if (o.outWidth > 0) Medium(OWN_PHOTO, OWN_PHOTO, false, o.outWidth, o.outHeight) else null }
    /** Call after another file took the place of the old photo. */
    fun photoChanged() { all = all.filter { it.id != OWN_PHOTO } + listOfNotNull(old()); save() }

    operator fun get(id: String) = all.firstOrNull { it.id == id }
    fun name(id: String) = t(get(id)?.name?.ifEmpty { null } ?: id)
    /** What can be picked. Decoy mode only knows what is on its screen already, so it doesn't give away your pictures. */
    fun shown(): List<Medium> { if (!Locks.decoy) return all; val used = (Walls.slots() + Walls.lock()).map { it.name }; return all.filter { it.id in used || it.id in fresh } }
    private fun save() = Store.remember("media", json(all))
    fun json(l: List<Medium>) = JSONArray(l.map { it.json() }).toString()
    fun put(m: Medium) { all = if (get(m.id) == null) all + m else all.map { if (it.id == m.id) m else it }; save() }
    /** The file goes away later, when nothing needs it any more, so this can be undone. */
    fun remove(m: Medium) { all = all.filter { it.id != m.id }; save() }
    fun bring(l: List<Medium>) { all = all.filter { a -> l.none { it.id == a.id } } + l.filter { it.file.exists() }; save() }

    private fun named(c: Context, u: Uri) = runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q -> if (q.moveToFirst()) q.getString(0) else null } }.getOrNull().let { it ?: if (u.scheme == "file") u.lastPathSegment else null }.orEmpty().substringBeforeLast('.').replace(Regex("[_|\\s-]+"), " ").trim().take(22).takeIf { n -> n.any { it.isLetter() } }
    private fun free(n: String): String { var k = 1; var x = n; while (all.any { it.name == x }) x = "$n ${++k}"; return x }

    /** Copies a photo, video or GIF in, and fits it to the screen by itself. [then] gets nothing when it can't be used, and why. */
    fun add(c: Context, u: Uri, then: (Medium?, String) -> Unit) = work.execute {
        val type = c.contentResolver.getType(u) ?: java.net.URLConnection.guessContentTypeFromName(u.path.orEmpty()).orEmpty(); val at = System.currentTimeMillis(); val gif = type == "image/gif"; var why = if (type.startsWith("video")) t("That video couldn't be opened. Try another one.") else t("That picture couldn't be opened. Try another one.")
        fun copy(f: File, most: Long) = c.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { o -> val b = ByteArray(1 shl 16); var left = most; while (true) { val n = i.read(b); if (n < 0) break; left -= n; if (left < 0) { why = if (gif) t("That GIF is too big. It can have up to %s MB.", most shr 20) else t("That video is too big. It can have up to %s MB.", most shr 20); throw IOException("too big") }; o.write(b, 0, n) } } }
        fun photo() = Pics.keep(c, u, 2600, "bg$at.webp")?.let { n -> val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(File(Pics.dir, n).path, o); Medium(n, "", false, o.outWidth, o.outHeight).takeIf { it.w > 0 && it.h > 0 } }
        val m = if (type.startsWith("video")) { val f = File(Pics.dir, "bg$at.vid"); try { copy(f, MOST)
            look(f) { r -> fun n(k: Int): Int { return r.extractMetadata(k)?.toIntOrNull() ?: 0 }; val turned = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0; val w = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val h = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT); val long = n(MediaMetadataRetriever.METADATA_KEY_DURATION)
                if (w <= 0 || h <= 0 || long < 300 || r.getFrameAtTime(0) == null) throw IOException("no picture in it"); Medium(f.name, "", true, if (turned) h else w, if (turned) w else h, long) }
        } catch (e: Exception) { Log.w(TAG, "can't read a video", e); f.delete(); null } }
            // A GIF with only one picture is a photo.
            else if (gif) { val f = File(Pics.dir, "bg$at.gif"); var big = true; val x = try { copy(f, MOST_GIF); big = false; Gif(Medium(f.name, "", false, 1, 1)).let { g -> if (g.long > 0 && g.w > 0 && g.h > 0) Medium(f.name, "", false, g.w, g.h, g.long) else null } } catch (e: Exception) { Log.w(TAG, "can't read a GIF", e); null }; if (x == null) f.delete(); x ?: if (big) null else photo() } else photo()
        val n = named(c, u); val done = m?.let { x -> val a = maxOf(1f, Launcher.W); val b = maxOf(1f, Launcher.H); val l = eyes(x); x.copy(up = Backs.auto(l, x.w.toFloat(), x.h.toFloat(), minOf(a, b), maxOf(a, b)), side = Backs.auto(l, x.w.toFloat(), x.h.toFloat(), maxOf(a, b), minOf(a, b))) }
        Launcher.main.post { val x = done?.copy(name = free(n ?: if (done.video) t("Your video") else if (done.gif) t("Your GIF") else t("Your photo"))); if (x != null) { if (Locks.decoy) fresh = fresh + x.id; put(x) }; then(x, why) }
    }
    private fun <T> look(f: File, get: (MediaMetadataRetriever) -> T): T { val r = MediaMetadataRetriever(); try { r.setDataSource(f.path); return get(r) } finally { r.release() } }

    private fun small(b: Bitmap, n: Int): IntArray { var x = b; while (x.width > n * 2 && x.height > n * 2) x = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true); x = Bitmap.createScaledBitmap(x, n, n, true); return IntArray(n * n).also { x.getPixels(it, 0, n, 0, 0, n, n) } }
    /** What [Backs.auto] looks at. Not on the main thread. */
    fun eyes(m: Medium): List<IntArray> = (if (m.moves) listOf(m.from, (m.from + m.to) / 2) else listOf(0)).mapNotNull { still(m, 512, it) }.map { small(it, Backs.EYE) }
    fun tones(b: Bitmap): Tones = Backs.tones(small(b, Backs.TASTE))

    /** The photo, or a still of the video or GIF, at most [side] pixels wide and high. Not on the main thread. */
    fun still(m: Medium, side: Int, at: Int = m.from): Bitmap? = try {
        if (m.video) look(m.file) { r -> val k = minOf(1f, side.toFloat() / maxOf(m.w, m.h)); if (k < 1) r.getScaledFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, (m.w * k).toInt().coerceAtLeast(1), (m.h * k).toInt().coerceAtLeast(1)) else r.getFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST) }
        else if (m.gif) Gif(m).at(at)
        else { val o = BitmapFactory.Options(); o.inSampleSize = 1; while (maxOf(m.w, m.h) / (o.inSampleSize * 2) >= side) o.inSampleSize *= 2; BitmapFactory.decodeFile(m.file.path, o) }
    } catch (e: Exception) { Log.w(TAG, "can't show ${if (m.video) "a video" else "a photo"}", e); null }
    /** Several stills along a video, for the strip under it. Each goes to [each] as soon as it's there. */
    fun strip(m: Medium, many: Int, each: (Int, Bitmap) -> Unit) { try { if (m.gif) { val g = Gif(m); for (i in 0 until many) { val b = g.at(m.long * i / many).copy(Bitmap.Config.ARGB_8888, false); each(i, Bitmap.createScaledBitmap(b, 160, (160L * m.h / m.w).toInt().coerceIn(16, 400), true)) } } else look(m.file) { r -> for (i in 0 until many) r.getScaledFrameAtTime(m.long * 1000L * i / many, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, (160L * m.h / m.w).toInt().coerceIn(16, 400))?.let { each(i, it) } } } catch (e: Exception) { Log.w(TAG, "no strip", e) } }

    /** The part of a picture that is kept, very soft: it fills the room next to a picture that is smaller than the screen. */
    fun edges(b: Bitmap, m: Medium, w: Float, h: Float, f: Placing): Bitmap { val k = 64 / minOf(w, h); val s = Bitmap.createBitmap((w * k).toInt().coerceIn(16, 256), (h * k).toInt().coerceIn(16, 256), Bitmap.Config.ARGB_8888); draw(Canvas(s), b, m, s.width.toFloat(), s.height.toFloat(), f.plain.copy(zoom = 125f)); return Walls.blur(s, 6, false) }
    /** Paints it the way it sits on a screen of [w] by [h]. [soft] is what [edges] gave, for something that is painted many times. */
    fun draw(c: Canvas, b: Bitmap, m: Medium, w: Float, h: Float, f: Placing, soft: Bitmap? = null) {
        val iw = m.w.toFloat(); val ih = m.h.toFloat(); val s = Backs.spot(iw, ih, w, h, f); val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (!s.full) when (f.fill) { "Color" -> c.drawRect(0f, 0f, w, h, Paint().apply { color = hex(f.top) }); "Gradient" -> c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, 0f, h, hex(f.top), hex(f.low), Shader.TileMode.CLAMP) }); else -> c.drawBitmap(soft ?: edges(b, m, w, h, f), null, RectF(0f, 0f, w, h), p) }
        val q = around(s, w, h); c.save(); c.clipRect(q); c.concat(matrix(Backs.lay(iw, ih, w, h, f), b.width.toFloat(), b.height.toFloat())); c.drawBitmap(b, 0f, 0f, p); c.restore()
    }
    /** The part of the screen a picture is on. */
    fun around(s: Spot, w: Float, h: Float) = RectF((w - s.w) / 2 + s.x, (h - s.h) / 2 + s.y, (w + s.w) / 2 + s.x, (h + s.h) / 2 + s.y)
    /** What [Backs.lay] says, for something that is [w] by [h] large. */
    fun matrix(l: FloatArray, w: Float, h: Float) = Matrix().apply { setValues(floatArrayOf(l[0] / w, l[2] / h, l[4], l[1] / w, l[3] / h, l[5], 0f, 0f, 1f)) }
}
