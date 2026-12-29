package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lin8x.fluidlauncher.core.Clear
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Wallpapers, painted once, with a small blurred copy behind every frosted layer. */
@SuppressLint("StaticFieldLeak")
object Walls {
    /** Null while the phone's own wallpaper shows through. */
    var pic by mutableStateOf<ImageBitmap?>(null); private set
    var soft by mutableStateOf<ImageBitmap?>(null); private set
    /** How bright it is, all of it and along the top, from 0 to 1. */
    var lum by mutableFloatStateOf(.4f); private set
    var top by mutableFloatStateOf(.3f); private set
    var hue by mutableIntStateOf(212); private set
    /** How bright each part of the blurred picture is. Null for the phone's own wallpaper, which no app may look at. */
    private var map by mutableStateOf<Clear.Map?>(null)
    /** Whether Android can blur what is behind the window. Some phones can't, and saving battery turns it off. */
    var mist by mutableStateOf(false)

    /** The darkest, brightest and usual brightness behind a part of the screen. [open] means something covers the home screen, so all of it is blurred. */
    fun behind(b: Box4?, open: Boolean = false): FloatArray {
        val m = map; val w = Launcher.W; val h = Launcher.H
        if (m == null) { val d = if (open && mist && Store.int("uiBlur") > 8) .14f else .3f; return floatArrayOf((lum - d).coerceAtLeast(0f), (lum + d).coerceAtMost(1f), lum) }
        return if (b == null || w <= 0f || h <= 0f) m.of(0f, 0f, 1f, 1f) else m.of(b.x / w, b.y / h, b.w / w, b.h / h)
    }
    private lateinit var c: Context
    private val main = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor { Thread(it, "wallpaper") }
    private var key = ""

    fun open(ctx: Context) { c = ctx; runCatching { WallpaperManager.getInstance(c).addOnColorsChangedListener({ _, _ -> if (Store.str("wallpaper") == "Phone's own") { key = ""; update(lastW, lastH) } }, main) } }

    private var lastW = 0; private var lastH = 0
    val photo get() = File(Pics.dir, "wall.webp")

    /** Paints again if anything that matters changed. */
    fun update(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return; lastW = w; lastH = h
        val name = Store.str("wallpaper"); val dark = Theme.dark && Store.on("wallDark"); val sat = Store.int("wallSat"); val a = hex(Store.str("wA")); val b = hex(Store.str("wB")); val much = Store.int("uiBlur")
        val k = listOf(name, w, h, dark, sat, a, b, much, if (name == "Your photo") photo.lastModified() else 0).joinToString(); if (k == key) return; key = k
        if (name == "Phone's own") {
            val cl = runCatching { WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull(); val p = cl?.primaryColor?.toArgb() ?: 0xff404858.toInt()
            pic = null; soft = null; map = null; val all = listOfNotNull(cl?.primaryColor, cl?.primaryColor, cl?.secondaryColor, cl?.tertiaryColor).map { lum(it.toArgb()) }; val usual = if (all.isEmpty()) lum(p) else all.average().toFloat()
            // Android looked at the picture itself and says when dark writing suits it.
            lum = if (android.os.Build.VERSION.SDK_INT >= 31 && cl != null && cl.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0) max(usual, .75f) else usual; top = lum; val f = FloatArray(3); android.graphics.Color.colorToHSV(p, f); hue = f[0].roundToInt(); return
        }
        work.execute {
            try {
                val bmp = picture(name, w, h, sat, a, b)
                if (dark) Canvas(bmp).drawColor(0x47000000)
                val sm = small(bmp); val m = measure(sm); val bl = blur(sm, sm.width * much / 510); val mp = map(bl); bmp.prepareToDraw()
                main.post { if (key == k) { pic = bmp.asImageBitmap(); soft = bl.asImageBitmap(); map = mp; lum = m[0]; top = m[1]; hue = m[2].roundToInt() } }
            } catch (e: Throwable) { Log.w(TAG, "can't paint the wallpaper", e) }
        }
    }

    private fun saturate(k: Float) = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(k) })
    private fun small(b: Bitmap): Bitmap { var x = b; while (x.width > b.width / 8 * 1.9f) x = Bitmap.createScaledBitmap(x, max(8, x.width / 2), max(8, x.height / 2), true); return x }
    private fun measure(b: Bitmap): FloatArray {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); var sum = 0f; var n = 0; var tp = 0f; var tn = 0; var hx = 0.0; var hy = 0.0
        for (i in p.indices step 7) { val q = p[i]; val l = lum(q); sum += l; n++; if (i < p.size * .05f) { tp += l; tn++ }; val r = q shr 16 and 255; val g = q shr 8 and 255; val u = q and 255; if (maxOf(r, g, u) - minOf(r, g, u) > 40) { hx += r - (g + u) / 2.0; hy += .866 * (g - u) } }
        return floatArrayOf(sum / n, if (tn == 0) sum / n else tp / tn, ((atan2(hy, hx) * 180 / PI + 360) % 360).toFloat())
    }

    private fun map(b: Bitmap): Clear.Map { val c = 12; val r = 24; val s = Bitmap.createScaledBitmap(b, c, r, true); val p = IntArray(c * r); s.getPixels(p, 0, c, 0, 0, c, r); return Clear.Map(c, r, FloatArray(c * r) { lum(p[it]) }) }

    /** Three passes of averaging along rows and columns look like a real blur, and on an eighth of the size cost next to nothing. */
    fun blur(src: Bitmap, r: Int = max(3, src.width / 15)): Bitmap {
        val w = src.width; val h = src.height; var a = IntArray(w * h); src.getPixels(a, 0, w, 0, 0, w, h); var b = IntArray(w * h)
        fun pass(n: Int, m: Int, at: (Int, Int) -> Int) { for (j in 0 until m) { var sr = 0; var sg = 0; var sb = 0; val d = 2 * r + 1
            for (i in -r..r) { val q = a[at(i.coerceIn(0, n - 1), j)]; sr += q shr 16 and 255; sg += q shr 8 and 255; sb += q and 255 }
            for (i in 0 until n) { b[at(i, j)] = (255 shl 24) or (sr / d shl 16) or (sg / d shl 8) or sb / d; val o = a[at((i - r).coerceAtLeast(0), j)]; val e = a[at((i + r + 1).coerceAtMost(n - 1), j)]; sr += (e shr 16 and 255) - (o shr 16 and 255); sg += (e shr 8 and 255) - (o shr 8 and 255); sb += (e and 255) - (o and 255) } }
            val x = a; a = b; b = x }
        repeat(3) { pass(w, h) { i, j -> j * w + i }; pass(h, w) { i, j -> i * w + j } }
        val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(o).drawBitmap(Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888), 0f, 0f, Paint().apply { colorFilter = saturate(1.45f) }); return o
    }

    private val thumbs = LruCache<String, ImageBitmap>(16)
    fun thumb(name: String): ImageBitmap { val k = name + if (name == "Your colors") Store.str("wA") + Store.str("wB") else if (name == "Your photo") photo.lastModified().toString() else ""; return thumbs.get(k) ?: Bitmap.createBitmap(120, 218, Bitmap.Config.ARGB_8888).also { paint(Canvas(it), name, 120f, 218f, hex(Store.str("wA")), hex(Store.str("wB"))) }.asImageBitmap().also { thumbs.put(k, it) } }

    /** Someone chose a picture, so the phone gets it too. Waits a moment, because colors change with every move of a finger. */
    fun chosen() { main.removeCallbacks(send); if (Store.str("phoneWall") != "No" && Store.str("wallpaper") != "Phone's own" && !Locks.decoy && Launcher.setup == null) main.postDelayed(send, 900) }
    private val send = Runnable {
        val name = Store.str("wallpaper"); val lock = Store.str("phoneWall") == "Home and lock screen"; val sat = Store.int("wallSat"); val a = hex(Store.str("wA")); val b = hex(Store.str("wB")); val w = lastW; val h = lastH
        if (name != "Phone's own" && w > 0 && h > 0) work.execute {
            val ok = try {
                val m = WallpaperManager.getInstance(c); val bmp = picture(name, w, h, sat, a, b)
                m.isWallpaperSupported && m.isSetWallpaperAllowed && m.setBitmap(bmp, null, true, if (lock) WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK else WallpaperManager.FLAG_SYSTEM) != 0
            } catch (e: Throwable) { Log.w(TAG, "can't set the phone's wallpaper", e); false }
            main.post { if (!ok) Launcher.toast(t("The phone didn't accept the wallpaper")) else if (Store.memo["phoneWall"] == null) { Store.remember("phoneWall", "1"); Launcher.toast(if (lock) t("Your phone's home and lock screen have it too") else t("Your phone's home screen has it too")) } }
        }
    }
    private fun picture(name: String, w: Int, h: Int, sat: Int, a: Int, b: Int): Bitmap {
        val s = min(1f, 1440f / min(w, h)); val bmp = Bitmap.createBitmap((w * s).roundToInt(), (h * s).roundToInt(), Bitmap.Config.ARGB_8888); paint(Canvas(bmp), name, bmp.width.toFloat(), bmp.height.toFloat(), a, b)
        if (sat != 100) { val o = bmp.copy(Bitmap.Config.ARGB_8888, false); Canvas(bmp).drawBitmap(o, 0f, 0f, Paint().apply { colorFilter = saturate(sat / 100f) }); o.recycle() }
        return bmp
    }

    // ---------- the paintings ----------
    private class Hill(val a: String, val b: String, val base: Float, val amp: Float, val seed: Double)
    private fun ridge(x: Float, w: Float, h: Float, l: Hill): Float { var s = 0.0; for (i in 1 until 6) s += sin(x / w * i * 2.3 * l.seed + l.seed * i * 1.7) / i; return h * l.base + s.toFloat() * h * l.amp }
    private fun hills(c: Canvas, w: Float, h: Float, sky: List<Pair<Float, String>>, sun: List<Float>?, sunC: String, haloC: Int, hills: List<Hill>) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG); p.shader = LinearGradient(0f, 0f, 0f, h, IntArray(sky.size) { hex(sky[it].second) }, FloatArray(sky.size) { sky[it].first }, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p)
        if (sun != null) { val (x, y, r) = sun; p.shader = RadialGradient(w * x, h * y, w * r * 5, haloC, haloC and 0xffffff, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p); p.shader = null; p.color = hex(sunC); c.drawCircle(w * x, h * y, w * r, p) }
        for (l in hills) { p.shader = LinearGradient(0f, h * (l.base - .08f), 0f, h * (l.base + .3f), hex(l.a), hex(l.b), Shader.TileMode.CLAMP); val o = Path(); o.moveTo(0f, h); var x = 0f; while (x <= w) { o.lineTo(x, ridge(x, w, h, l)); x += 3 }; o.lineTo(w, ridge(w, w, h, l)); o.lineTo(w, h); o.close(); c.drawPath(o, p) }
    }
    private fun blobs(c: Canvas, w: Float, h: Float, bg: String, l: List<Pair<List<Float>, String>>) {
        c.drawColor(hex(bg)); val m = max(w, h)
        for ((b, col) in l) { val q = hex(col); c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = RadialGradient(w * b[0], h * b[1], m * b[2], intArrayOf(q, fade(q, .53f), fade(q, 0f)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP) }) }
    }

    fun paint(c: Canvas, name: String, w: Float, h: Float, own1: Int, own2: Int) {
        when (name) {
            "Paper folds" -> { c.drawColor(hex("#f2643d")); for ((col, y, sl) in listOf(Triple("#ffb03a", .12f, .5f), Triple("#f7e2c4", .34f, -.35f), Triple("#2f6f8f", .58f, .42f), Triple("#143c54", .82f, -.3f))) c.drawPath(Path().apply { moveTo(-w * .2f, h * (y + sl * .3f)); lineTo(w * 1.2f, h * (y - sl * .3f)); lineTo(w * 1.2f, h * 1.3f); lineTo(-w * .2f, h * 1.3f); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hex(col); setShadowLayer(h * .015f, 0f, -h * .004f, 0x73140a1e) }) }
            "Night city" -> {
                blobs(c, w, h, "#0b1030", listOf(listOf(.2f, .75f, .5f) to "#5a2a8c", listOf(.9f, .62f, .42f) to "#c2406e", listOf(.5f, .1f, .5f) to "#142a6b")); var s = 7L; fun r(): Float { s = s * 16807 % 2147483647; return s / 2147483647f }
                val p = Paint(); repeat(90) { p.color = fade(-1, r() * .8f); val x = r() * w; val y = r() * h * .5f; c.drawRect(x, y, x + w * .003f, y + w * .003f, p) }
                listOf("#2a2352" to .66f, "#171437" to .74f, "#0a0a1f" to .83f).forEachIndexed { l, (col, y) -> var x = -10f; while (x < w) { val bw = w * (.06f + r() * .09f); val top = h * (y + r() * .1f - .05f); p.color = hex(col); c.drawRect(x, top, x + bw + 1, h, p)
                    if (l > 0) { var a = top + h * .008f; while (a < h) { var b = x + w * .01f; while (b < x + bw - w * .012f) { if (r() > .72f) { p.color = if (r() > .5f) 0xccffd682.toInt() else 0x8ca0cdff.toInt(); c.drawRect(b, a, b + w * .007f, a + h * .005f, p) }; b += w * .018f }; a += h * .013f } }; x += bw } }
            }
            "Desert noon" -> hills(c, w, h, listOf(0f to "#3f9fd8", .45f to "#a9dcee", .62f to "#fbe7c4"), listOf(.28f, .22f, .06f), "#fffbe8", 0xb3fffadc.toInt(), listOf(Hill("#f0b77c", "#e09a5c", .62f, .02f, .8), Hill("#e08a4a", "#c66a34", .72f, .035f, 1.3), Hill("#b9552b", "#8f3a20", .84f, .03f, 2.0)))
            "Color wash" -> blobs(c, w, h, "#3b57e0", listOf(listOf(.1f, .1f, .5f) to "#ff7ab0", listOf(.95f, .28f, .45f) to "#ffb347", listOf(.15f, .62f, .5f) to "#7a4df0", listOf(.9f, .9f, .55f) to "#1fc7b6"))
            "Forest" -> hills(c, w, h, listOf(0f to "#cfe3dc", .5f to "#eef3e4"), null, "", 0, listOf(Hill("#a9c9b8", "#8fb7a3", .48f, .03f, 1.4), Hill("#6fa088", "#4d8069", .6f, .035f, 2.1), Hill("#2f6350", "#1d4839", .73f, .035f, 2.9), Hill("#123528", "#071c15", .86f, .03f, 3.7)))
            "Light grey" -> c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, w, h, hex("#f4f5f8"), hex("#c9ced8"), Shader.TileMode.CLAMP) })
            "Black" -> c.drawColor(0xff000000.toInt())
            "Your colors" -> c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, w * .3f, h, own1, own2, Shader.TileMode.CLAMP) })
            "Your photo" -> { val b = if (photo.exists()) BitmapFactory.decodeFile(photo.path) else null; if (b == null) paint(c, "Alpenglow", w, h, own1, own2) else { val s = max(w / b.width, h / b.height); val pw = b.width * s; val ph = b.height * s; c.drawBitmap(b, null, Rect(((w - pw) / 2).roundToInt(), ((h - ph) / 2).roundToInt(), ((w + pw) / 2).roundToInt(), ((h + ph) / 2).roundToInt()), Paint(Paint.FILTER_BITMAP_FLAG)) } }
            else -> hills(c, w, h, listOf(0f to "#2b4c8c", .35f to "#7f86c4", .58f to "#f3a7a0", .74f to "#ffd9a8"), listOf(.68f, .50f, .055f), "#fff3dc", 0xbfffecc8.toInt(), listOf(Hill("#c98aa8", "#a3719f", .60f, .035f, 1.1), Hill("#8a6a9e", "#67548c", .67f, .04f, 1.7), Hill("#4f4a80", "#34366a", .76f, .035f, 2.3), Hill("#262a55", "#13163a", .87f, .03f, 3.1)))
        }
    }
}
