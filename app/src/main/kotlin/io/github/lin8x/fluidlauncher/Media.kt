package io.github.lin8x.fluidlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.RectF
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

/** One of your own photos or videos. Its [id] is the name of its file. Videos play from [from] to [to], in milliseconds. */
data class Medium(val id: String, val name: String, val video: Boolean, val w: Int, val h: Int, val long: Int = 0, val from: Int = 0, val to: Int = long, val up: Placing = Placing(), val side: Placing = Placing()) {
    val file get() = File(Pics.dir, if (id == OWN_PHOTO) "wall.webp" else id)
    /** It can sit differently on an upright and on a wide screen. */
    fun fit(w: Float, h: Float) = if (w > h * 1.05f) side else up
    fun with(w: Float, h: Float, f: Placing) = if (w > h * 1.05f) copy(side = f) else copy(up = f)

    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("video", video).put("w", w).put("h", h).put("long", long).put("from", from).put("to", to).put("up", json(up)).put("side", json(side))
    companion object {
        private fun json(f: Placing) = JSONObject().put("whole", f.whole).put("zoom", f.zoom).put("x", f.x.toDouble()).put("y", f.y.toDouble())
        private fun fit(o: JSONObject?) = if (o == null) Placing() else o.optBoolean("whole").let { all -> Backs.zoom(Placing(all, 100, o.optDouble("x", 0.0).toFloat().coerceIn(-1f, 1f), o.optDouble("y", 0.0).toFloat().coerceIn(-1f, 1f)), o.optInt("zoom", 100).toFloat()) }
        private val FILE = Regex("bg[0-9]{1,20}\\.(webp|vid)")
        fun of(o: JSONObject): Medium? {
            val id = o.optString("id"); val w = o.optInt("w"); val h = o.optInt("h"); if (id != OWN_PHOTO && !FILE.matches(id) || w <= 0 || h <= 0) return null; val long = o.optInt("long").coerceAtLeast(0); val from = o.optInt("from").coerceIn(0, long)
            return Medium(id, o.optString("name").take(30), id.endsWith(".vid"), w, h, long, from, o.optInt("to", long).coerceIn(from, long), fit(o.optJSONObject("up")), fit(o.optJSONObject("side")))
        }
    }
}

/** A set of your own: one photo or video for light and one for dark. They can be the same. */
data class Duo(val id: String, val light: String, val dark: String) { val moves get() = Media[light]?.video == true || Media[dark]?.video == true }

/** Your own photos and videos for the background, copied into the launcher so they stay when the original goes. */
object Media {
    /** Also what a backup can hold, see [Backup]. */
    const val MOST = 200L shl 20
    var all by mutableStateOf<List<Medium>>(emptyList()); private set
    /** Added while decoy mode is on. */
    private var fresh = setOf<String>()
    private val work = Executors.newSingleThreadExecutor { Thread(it, "media") }

    fun load() {
        val l = runCatching { JSONArray(Store.memo["media"] ?: "[]") }.getOrNull().list().mapNotNull { Medium.of(it) }.filter { it.file.exists() }.distinctBy { it.id }
        all = if (l.none { it.id == OWN_PHOTO }) l + listOfNotNull(old()) else l
        duos = duos(Store.memo["wallSets"]); gone = Store.memo["wallGone"].orEmpty().split('\n').filter { it.isNotEmpty() }.toSet()
    }
    /** Built-in ones that were taken out of the list, see [key]. */
    var gone by mutableStateOf(setOf<String>()); private set
    fun key(n: String, move: Boolean) = if (move) "$n|M" else n
    private fun gone(l: Set<String>) { gone = l; Store.remember("wallGone", l.joinToString("\n").ifEmpty { null }) }
    fun hide(n: String, move: Boolean) = gone(gone + key(n, move))
    fun back(n: String, move: Boolean) = gone(gone - key(n, move))
    fun allBack() = gone(emptySet())
    fun bringGone(s: String) { if (s.isNotEmpty()) gone(gone + s.split('\n').filter { it.substringBefore('|') in PAINTED || it.substringBefore('|') in SETS }) }
    /** The photo of older versions, and of a home screen that was brought over. */
    private fun old(): Medium? { val f = File(Pics.dir, "wall.webp"); if (!f.exists()) return null; val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); return if (o.outWidth > 0) Medium(OWN_PHOTO, OWN_PHOTO, false, o.outWidth, o.outHeight) else null }
    /** Call after another file took the place of the old photo. */
    fun photoChanged() { all = all.filter { it.id != OWN_PHOTO } + listOfNotNull(old()); save() }

    operator fun get(id: String) = all.firstOrNull { it.id == id }
    fun name(id: String) = t(get(id)?.name?.ifEmpty { null } ?: id)
    /** What can be picked. Decoy mode only knows what is on its screen already, so it doesn't give away your pictures. */
    fun shown(): List<Medium> { if (!Locks.decoy) return all; val used = Walls.slots().map { it.name }; return all.filter { it.id in used || it.id in fresh } }
    private fun save() = Store.remember("media", json(all))
    var duos by mutableStateOf(listOf<Duo>()); private set
    /** Sets whose pictures are both there, and may be seen in decoy mode. */
    fun sets(): List<Duo> { val l = shown().map { it.id }; return duos.filter { it.light in l && it.dark in l } }
    private fun duos(s: String?) = runCatching { JSONArray(s ?: "[]") }.getOrNull().list().map { Duo(it.optString("id"), it.optString("light"), it.optString("dark")) }.filter { it.id.isNotEmpty() }.distinctBy { it.id }
    fun duosJson(l: List<Duo>) = JSONArray(l.map { JSONObject().put("id", it.id).put("light", it.light).put("dark", it.dark) }).toString()
    private fun keep(l: List<Duo>) { duos = l; Store.remember("wallSets", duosJson(l)) }
    fun put(d: Duo) = keep(if (duos.any { it.id == d.id }) duos.map { if (it.id == d.id) d else it } else listOf(d) + duos)
    fun remove(d: Duo) = keep(duos.filter { it.id != d.id })
    fun bringSets(s: String?) { val l = duos(s).filter { get(it.light) != null && get(it.dark) != null }; if (l.isNotEmpty()) keep(l + duos.filter { d -> l.none { it.id == d.id } }) }
    fun json(l: List<Medium>) = JSONArray(l.map { it.json() }).toString()
    fun put(m: Medium) { all = if (get(m.id) == null) all + m else all.map { if (it.id == m.id) m else it }; save() }
    /** The file goes away later, when nothing needs it any more, so this can be undone. */
    fun remove(m: Medium) { all = all.filter { it.id != m.id }; save() }
    fun bring(l: List<Medium>) { all = all.filter { a -> l.none { it.id == a.id } } + l.filter { it.file.exists() }; save() }

    private fun named(c: Context, u: Uri) = runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { q -> if (q.moveToFirst()) q.getString(0) else null } }.getOrNull().orEmpty().substringBeforeLast('.').replace(Regex("[_|\\s-]+"), " ").trim().take(22).takeIf { n -> n.any { it.isLetter() } }
    private fun free(n: String): String { var k = 1; var x = n; while (all.any { it.name == x }) x = "$n ${++k}"; return x }

    /** Copies a photo or video in. [then] gets nothing when it can't be used, and why. */
    fun add(c: Context, u: Uri, then: (Medium?, String) -> Unit) = work.execute {
        val type = c.contentResolver.getType(u) ?: java.net.URLConnection.guessContentTypeFromName(u.path.orEmpty()).orEmpty(); val at = System.currentTimeMillis(); var why = if (type.startsWith("video")) t("That video couldn't be opened. Try another one.") else t("That picture couldn't be opened. Try another one.")
        val m = if (type.startsWith("video")) { val f = File(Pics.dir, "bg$at.vid"); try {
            c.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { o -> val b = ByteArray(1 shl 16); var left = MOST; while (true) { val n = i.read(b); if (n < 0) break; left -= n; if (left < 0) { why = t("That video is too big. It can have up to %s MB.", MOST shr 20); throw IOException("too big") }; o.write(b, 0, n) } } }
            look(f) { r -> fun n(k: Int): Int { return r.extractMetadata(k)?.toIntOrNull() ?: 0 }; val turned = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0; val w = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val h = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT); val long = n(MediaMetadataRetriever.METADATA_KEY_DURATION)
                if (w <= 0 || h <= 0 || long < 300 || r.getFrameAtTime(0) == null) throw IOException("no picture in it"); Medium(f.name, "", true, if (turned) h else w, if (turned) w else h, long) }
        } catch (e: Exception) { Log.w(TAG, "can't read a video", e); f.delete(); null } } else Pics.keep(c, u, 2600, "bg$at.webp")?.let { n -> val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(File(Pics.dir, n).path, o); Medium(n, "", false, o.outWidth, o.outHeight).takeIf { it.w > 0 && it.h > 0 } }
        val n = named(c, u); Launcher.main.post { val x = m?.copy(name = free(n ?: if (m.video) t("Your video") else t("Your photo"))); if (x != null) { if (Locks.decoy) fresh = fresh + x.id; put(x) }; then(x, why) }
    }
    private fun <T> look(f: File, get: (MediaMetadataRetriever) -> T): T { val r = MediaMetadataRetriever(); try { r.setDataSource(f.path); return get(r) } finally { r.release() } }

    /** The photo, or a still of the video, at most [side] pixels wide and high. Not on the main thread. */
    fun still(m: Medium, side: Int, at: Int = m.from): Bitmap? = try {
        if (m.video) look(m.file) { r -> val k = minOf(1f, side.toFloat() / maxOf(m.w, m.h)); if (k < 1) r.getScaledFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, (m.w * k).toInt().coerceAtLeast(1), (m.h * k).toInt().coerceAtLeast(1)) else r.getFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST) }
        else { val o = BitmapFactory.Options(); o.inSampleSize = 1; while (maxOf(m.w, m.h) / (o.inSampleSize * 2) >= side) o.inSampleSize *= 2; BitmapFactory.decodeFile(m.file.path, o) }
    } catch (e: Exception) { Log.w(TAG, "can't show ${if (m.video) "a video" else "a photo"}", e); null }
    /** Several stills along a video, for the strip under it. Each goes to [each] as soon as it's there. */
    fun strip(m: Medium, many: Int, each: (Int, Bitmap) -> Unit) { try { look(m.file) { r -> for (i in 0 until many) r.getScaledFrameAtTime(m.long * 1000L * i / many, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, (160L * m.h / m.w).toInt().coerceIn(16, 400))?.let { each(i, it) } } } catch (e: Exception) { Log.w(TAG, "no strip", e) } }

    /** What fills the gaps next to a picture that is smaller than the screen: the same picture, very soft. */
    fun edges(b: Bitmap): Bitmap { val s = Bitmap.createScaledBitmap(b, 48, 48, true).let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }; return Walls.blur(s, 6) }
    fun draw(c: Canvas, b: Bitmap, m: Medium, w: Float, h: Float, f: Placing, tone: ColorFilter?) {
        val q = Backs.box(m.w.toFloat(), m.h.toFloat(), w, h, f); val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply { colorFilter = tone }
        if (q[2] < w - 1 || q[3] < h - 1) c.drawBitmap(edges(b), null, RectF(-w * .1f, -h * .1f, w * 1.1f, h * 1.1f), p)
        c.drawBitmap(b, null, RectF(q[0], q[1], q[0] + q[2], q[1] + q[3]), p)
    }
}
