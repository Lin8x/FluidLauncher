package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.asCoroutineDispatcher
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Everything that decides how one icon looks. [key] is the same for icons that come out the same. */
class Look(val app: String, val v: Map<String, Any>, val look: String, val pack: String, val glyph: String?, val photo: String?, val dark: Boolean, val accent: Int, val tint: Int, val themeBg: Int, val lock: Boolean) {
    val g: Get = { v.getValue(it) }
    val base = "$app|${v.values.joinToString(",")}|$look|$pack|$glyph|$photo|$dark|$accent|$tint|$themeBg|$lock"
    val key = "$base|${IconPacks.version}"
}

/** Draws app icons with the icon settings. Pictures that weren't made for them are taken apart first (core/Fit.kt). */
@SuppressLint("StaticFieldLeak")
object Icons {
    private lateinit var c: Context
    private var dpi = 480
    val pool = Executors.newFixedThreadPool(3) { Thread(it, "icons").apply { priority = Thread.NORM_PRIORITY - 1 } }.asCoroutineDispatcher()
    private val cache = object : LruCache<String, ImageBitmap>(28 shl 20) { override fun sizeOf(k: String, v: ImageBitmap) = v.width * v.height * 4 }

    fun open(ctx: Context) { c = ctx; dpi = max(320, (c.resources.displayMetrics.densityDpi * 1.4f).roundToInt()).coerceAtMost(640); dir = File(c.cacheDir, "icons").apply { mkdirs() }; dir.list()?.forEach { n -> kept[n.substringBeforeLast('_').substringBeforeLast('_')] = n } }
    fun cached(k: String) = cache.get(k)
    fun trim(all: Boolean) { if (all) cache.evictAll() else cache.trimToSize(cache.maxSize() / 3) }
    fun forget(pkg: String) { for (k in cache.snapshot().keys) if (k.startsWith("$pkg/") || k.startsWith("s:$pkg|")) cache.remove(k) }

    /** Reads the settings, so it belongs in a composable or a snapshot. */
    fun look(app: String, own: Map<String, Any>? = Store.world.custom[app], g: Get = Store.get, plain: Boolean = false): Look {
        val v = LinkedHashMap<String, Any>(); for (k in ICON_KEYS) v[k] = own?.get(k) ?: g(k)
        val dark = Theme.dark; var l = (own?.get("look") ?: g("look")) as String; if (l == "Automatic") l = if (dark) "Dark" else "Default"
        val hue = Theme.hue
        return Look(app, v, l, (own?.get("pack") ?: g("pack")) as String, own?.get("glyph") as String?, own?.get("photo") as String?, dark, Theme.accent,
            if (l == "Themed") (if (dark) hsl(hue, 80, 82) else hsl(hue, 65, 32)) else hsl((own?.get("tintHue") ?: g("tintHue")) as Int, (own?.get("tintSat") ?: g("tintSat")) as Int, 68),
            if (dark) hsl(hue, 25, 20) else hsl(hue, 70, 91), !plain && Locks.marked(app))
    }

    // ---------- finished icons, kept on the phone ----------
    // After a restart the home screen shows them at once. One file for each app and size, named after the app, its look and its version.
    private lateinit var dir: File
    private val kept = ConcurrentHashMap<String, String>()
    private val waiting = ConcurrentHashMap<String, Pair<String, Bitmap>>()
    private val writer = Executors.newSingleThreadScheduledExecutor { Thread(it, "kept icons").apply { priority = Thread.MIN_PRIORITY } }
    private fun h(s: String) = UUID.nameUUIDFromBytes(s.toByteArray()).toString().replace("-", "").take(16)
    private fun slot(k: Look, px: Int) = h(k.app) + "_" + px
    private fun looks(k: Look) = h(k.base + "|" + BuildConfig.VERSION_CODE)
    private fun read(n: String): Bitmap? = runCatching { BitmapFactory.decodeFile(File(dir, n).path) }.getOrNull()
    /** The icon from last time, for while the apps are being read. Not on the main thread. */
    fun saved(k: Look, px: Int): ImageBitmap? = kept[slot(k, px)]?.takeIf { it.startsWith(slot(k, px) + "_" + looks(k)) }?.let { read(it) }?.asImageBitmap()?.also { if (!told) { told = true; Log.i(TAG, "first icon from last time ${since()} ms after the start") } }
    private var told = false
    fun since() = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
    private fun keep(slot: String, name: String, b: Bitmap) {
        // Waits a moment, so moving a slider doesn't write every step.
        waiting[slot] = name to b
        writer.schedule({
            if (waiting[slot]?.first == name) { waiting.remove(slot)
                try { val t = File(dir, "$slot.new"); t.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; if (t.renameTo(File(dir, name))) { val was = kept.put(slot, name); if (was != null && was != name) File(dir, was).delete() } } catch (e: Exception) { Log.w(TAG, "can't keep an icon", e) }
            }
        }, 1500, TimeUnit.MILLISECONDS)
    }
    /** Every finished icon goes, so all of them are drawn again. Not on the main thread. */
    fun wipe() { waiting.clear(); kept.clear(); dir.listFiles()?.forEach { it.delete() }; blank.clear(); cache.evictAll() }
    /** Android hands out its own robot for an app it can't read, like in the middle of an update. That must not stay. */
    private val blank: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private fun robot(d: Drawable) = runCatching { d.constantState != null && d.constantState == c.packageManager.defaultActivityIcon.constantState || tiny(d).sameAs(tiny(c.packageManager.defaultActivityIcon)) }.getOrDefault(false)
    private fun tiny(d: Drawable) = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 24, 24); d.draw(Canvas(b)) }
    /** Forgets apps that are gone, and the oldest when there are too many. */
    fun sweep(apps: Set<String>) {
        val on = apps.mapTo(HashSet()) { h(it) }; val l = dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }
        l.forEachIndexed { i, f -> if (i >= 1200 || f.name.substringBefore('_') !in on) { kept.values.remove(f.name); f.delete() } }
    }

    private fun name(k: Look, slot: String) = Apps.by[k.app]?.let { slot + "_" + looks(k) + "_" + h(it.stamp + "|" + IconPacks.stamp(k.pack) + "|" + Build.FINGERPRINT) }
    /** Keeps an icon that was already drawn for something else, like a preview in the settings. Not on the main thread. */
    fun keep(k: Look, px: Int, pic: ImageBitmap) { val slot = slot(k, px); val name = name(k, slot) ?: return; if (there(slot, name)) return; if (waiting[slot]?.first != name) keep(slot, name, pic.asAndroidBitmap()) }
    /** True when this look is on the phone already. Another one that still waits to be written was only tried out, and must not take its place. */
    private fun there(slot: String, name: String) = (kept[slot] == name).also { if (it) waiting.remove(slot) }

    /** [home] is for icons as they are on the home screen, which are worth keeping. */
    fun make(k: Look, px: Int, home: Boolean = false): ImageBitmap {
        val id = k.key + "@" + px; cache.get(id)?.let { return it }
        val slot = slot(k, px); val name = if (home) name(k, slot) else null
        if (name != null && there(slot, name)) read(name)?.let { b -> b.prepareToDraw(); return b.asImageBitmap().also { cache.put(id, it) } }
        // A stand-in is never kept: it would stay after the app is known, because the name it is kept under is the same.
        val p = parts(k)
        val b = try { draw(k, px, p) } catch (e: Exception) { Log.w(TAG, "can't draw an icon", e); Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888) }
        b.prepareToDraw(); return b.asImageBitmap().also { if (p.real) { cache.put(id, it); if (name != null && !p.robot) keep(slot, name, b) } }
    }

    // ---------- where a picture comes from ----------
    /** An icon in parts: the layers of an adaptive icon, or a picture and what [Fit] made of it. */
    private class Parts(val icon: AdaptiveIconDrawable? = null, val pic: Drawable? = null, val fit: Fit? = null, val real: Boolean = true, val robot: Boolean = false)

    private fun parts(k: Look): Parts {
        var packed = false; val its = try { k.photo?.let { picture(it) } ?: Apps.by[k.app]?.let { a -> IconPacks.drawable(k.pack, a)?.also { packed = true } ?: own(a) } } catch (e: Exception) { Log.w(TAG, "can't read an icon", e); null }
        val real = its != null; val d = its ?: c.packageManager.defaultActivityIcon
        val a = Apps.by[k.app]; val robot = its != null && !packed && k.photo == null && a != null && a.shortcut == null && robot(d)
        if (robot && blank.add(a!!.key + a.stamp)) Handler(Looper.getMainLooper()).postDelayed({ Apps.refresh(a.pkg) }, 3000)
        val how = k.g("tune"); val styled = k.look != "Default" || k.pack in DRAWN || !packed && STYLE.any { k.g(it) != DEFAULTS[it] }
        if (d is AdaptiveIconDrawable) {
            val web = a != null && (a.shortcut != null || a.pkg.startsWith("org.chromium.webapk"))
            val one = k.look in ONE || k.g("fx") == "Neon" || k.pack in DRAWN
            if (!packed && (styled || web && how != "Off") && !(one && Build.VERSION.SDK_INT >= 33 && d.monochrome != null)) whole(d, web)?.let { return Parts(null, d, it, real, robot) }
            return Parts(d, real = real, robot = robot)
        }
        // A style goes for every icon, so it needs the drawing on its own, also when a pack made it.
        val fits = how == "Every icon" || how == "Only missing" && !packed || styled || k.g("fx") == "Neon"
        return Parts(null, d, if (fits) Fit.of(pixels(d), k.g("tuneBg") as String) else null, real, robot)
    }
    private val DRAWN = listOf("Pastel", "Line", "Ink"); private val ONE = listOf("Clear", "Tinted", "Themed"); private val STYLE = listOf("fx", "iconBg", "artColor", "artSize", "artX", "artY", "artTurn")
    /**
     * Web apps, and some other apps, hand over one finished picture as the top layer, with nothing behind it that shows. A style has
     * nothing to work on then, so the picture is taken apart like any other. Null for an icon that comes in real layers.
     */
    private fun whole(d: AdaptiveIconDrawable, web: Boolean): Fit? {
        val n = Fit.N; val top = d.foreground ?: return null; val p = grab(n) { layer(it, top, n) }
        if (p.count { it ushr 24 > 200 } > n * n * .985) return Fit.of(grab(n) { cv -> d.background?.let { layer(cv, it, n) }; layer(cv, top, n) })
        // A web app's own tile, put small on a white one.
        return if (web) Fit.of(p)?.takeIf { it.kind != Fit.Kind.CUTOUT && minOf(it.box[2], it.box[3]) > n * .5 } else null
    }
    /** Other icons for the tests, because an emulator has no web apps. */
    @androidx.annotation.VisibleForTesting @Volatile var stand: Map<String, Drawable> = emptyMap()

    /** True for an app whose own icon is a plain picture, the kind that has to be fitted. Not on the main thread. */
    fun loose(a: App) = runCatching { own(a).let { it != null && it !is AdaptiveIconDrawable } }.getOrDefault(false)
    private fun own(a: App): Drawable? = stand[a.key] ?: if (a.shortcut != null) Apps.shortcutIcon(a.shortcut, dpi) else a.info?.getIcon(dpi)

    /** A picture someone gave to an app: a file of their own, or "pack id|name" out of an icon pack. */
    fun picture(s: String): Drawable? = if ('|' in s) IconPacks.picture(s.substringBefore('|'), s.substringAfter('|')) else File(Pics.dir, s).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.let { BitmapDrawable(c.resources, it) }

    /** The picture in the middle of a square, [Fit.N] pixels wide. */
    private fun pixels(d: Drawable): IntArray {
        val n = Fit.N; val w = d.intrinsicWidth.takeIf { it > 0 } ?: n; val h = d.intrinsicHeight.takeIf { it > 0 } ?: n; val s = n.toFloat() / max(w, h); val dw = (w * s).roundToInt(); val dh = (h * s).roundToInt()
        return grab(n) { d.setBounds((n - dw) / 2, (n - dh) / 2, (n + dw) / 2, (n + dh) / 2); d.draw(it) }
    }
    private fun grab(n: Int, f: (Canvas) -> Unit): IntArray { val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); f(Canvas(b)); val p = IntArray(n * n); b.getPixels(p, 0, n, 0, 0, n, n); b.recycle(); return p }
    private fun bitmap(p: IntArray, n: Int) = Bitmap.createBitmap(p, n, n, Bitmap.Config.ARGB_8888)
    /** Draws a layer of an adaptive icon: 108 units of which 72 show. */
    private fun layer(cv: Canvas, d: Drawable, size: Int) { val o = (size / 4f).roundToInt(); d.setBounds(-o, -o, size + o, size + o); d.draw(cv) }

    /** The usual color of a picture, leaving out what is grey if there is any color. */
    private fun tone(p: IntArray): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L; var r2 = 0L; var g2 = 0L; var b2 = 0L; var n2 = 0L
        for (i in p.indices step 7) { val q = p[i]; if (q ushr 24 < 128) continue; val x = q shr 16 and 255; val y = q shr 8 and 255; val z = q and 255; r += x; g += y; b += z; n++; if (maxOf(x, y, z) - minOf(x, y, z) > 40) { r2 += x; g2 += y; b2 += z; n2++ } }
        if (n == 0L) return 0
        return if (n2 * 8 > n) (255 shl 24) or ((r2 / n2).toInt() shl 16) or ((g2 / n2).toInt() shl 8) or (b2 / n2).toInt() else (255 shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }
    private fun grey(p: Int) = maxOf(p shr 16 and 255, p shr 8 and 255, p and 255) - minOf(p shr 16 and 255, p shr 8 and 255, p and 255) < 36

    private fun vertical(a: Int, b: Int) = LinearGradient(0f, 0f, 0f, 100f, a, b, Shader.TileMode.CLAMP)
    private val paper = 0xfff6f3ec.toInt()

    private fun draw(k: Look, px: Int, p: Parts): Bitmap {
        val g = k.g; val shape = pathOf(shapePath(g)); val n = Fit.N
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val bg = (g("iconBg") as String).takeIf { it != "Original" }; val ac = when (g("artColor")) { "White" -> -1; "Black" -> 0xff15161a.toInt(); "Accent" -> k.accent; "Your color" -> hex(g("artC") as String); else -> 0 }

        // The colors the icon came with.
        val fgPix = p.icon?.foreground?.let { f -> grab(n) { layer(it, f, n) } }; val bgTone = p.icon?.background?.let { f -> tone(grab(48) { layer(it, f, 48) }) } ?: 0
        val fgFit = fgPix?.let { Fit.layer(it) }; val fit = p.fit ?: fgFit
        val main = when { p.icon != null && (fgFit == null || grey(fgFit.main)) && bgTone != 0 && !grey(bgTone) -> bgTone; fit != null -> if (p.fit?.kind == Fit.Kind.PLATE && grey(fit.main)) fit.tile(.5f, .5f) else fit.main; else -> bgTone }

        val fx = g("fx") as String; val amt = (g("fxAmt") as Int) / 100f
        val vivid = when (g("fxTone")) { "Accent" -> k.accent; "Your color" -> hex(g("fxC") as String); else -> { val h = FloatArray(3); android.graphics.Color.colorToHSV(main, h); if (main == 0 || h[1] < .15f) 0xff62dcff.toInt() else { h[1] = max(h[1], .72f); h[2] = 1f; android.graphics.Color.HSVToColor(h) } } }

        /** A color someone chose for a part of an effect. */
        fun pick(tone: String, own: String, main: Int = vivid): Int = when (g(tone)) { "Accent" -> k.accent; "White" -> -1; "Black" -> 0xff000000.toInt(); "Your color" -> hex(g(own) as String); else -> main }
        /** How much of something there is, 1 being the usual. */
        fun of(id: String) = g(id) as Int / 100f
        /** Where a direction points: 0 is up, 90 is right. */
        fun way(id: String): Pair<Float, Float> = Math.toRadians((g(id) as Int).toDouble()).let { kotlin.math.sin(it).toFloat() to -cos(it).toFloat() }

        // One color for the drawing, or 0 to keep its own.
        val one = when {
            ac != 0 -> ac
            fx == "Neon" && g("neonArt") != "Its own colors" -> when (g("neonArt")) { "White" -> -1; "Same as the light" -> vivid; else -> mix(vivid, -1, .5f) }
            k.look == "Tinted" || k.look == "Themed" -> k.tint
            k.look == "Clear" -> -1
            k.pack == "Ink" -> 0xff1d1d1f.toInt()
            k.pack == "Line" -> mix(if (lum(main) < .4f) mix(main, -1, .4f) else main, -1, .15f)
            k.look == "Dark" && bg == null -> if (p.fit != null && !(p.fit.kind == Fit.Kind.PLATE && grey(p.fit.main))) p.fit.onDark else if (fit != null && grey(fit.main)) (if (grey(main)) 0xffe9ebef.toInt() else if (lum(main) < .45f) mix(main, -1, .4f) else main) else 0
            k.glyph != null -> if (p.icon != null && lum(bgTone) > .8f || p.fit != null && p.fit.kind != Fit.Kind.PLATE) 0xff3a3f49.toInt() else -1
            else -> 0
        }

        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val cv = Canvas(out); cv.scale(px / 100f, px / 100f)
        val sat = g("iconSat") as Int; val bri = g("iconBri") as Int; val alpha = g("iconAlpha") as Int
        val whole = Paint().apply { this.alpha = alpha * 255 / 100; if (sat != 100 || bri != 100) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(sat / 100f); postConcat(ColorMatrix().apply { setScale(bri / 100f, bri / 100f, bri / 100f, 1f) }) }) }
        if (fx == "Two tones") { // Dark parts get one color and light parts the other.
            var lo = pick("duoDark", "duoDarkC", mix(vivid, 0xff120a2e.toInt(), .8f)); var hi = pick("duoLight", "duoLightC", mix(vivid, -1, .55f)); if (g("duoFlip") == true) { val x = lo; lo = hi; hi = x }; val m = FloatArray(20); val keep = 1 - amt
            for ((i, sh) in listOf(16, 8, 0).withIndex()) { val a = (lo shr sh and 255).toFloat(); val b = (hi shr sh and 255).toFloat(); val w = floatArrayOf(.3f, .59f, .11f); for (j in 0..2) m[i * 5 + j] = (b - a) / 255 * w[j] * amt + if (i == j) keep else 0f; m[i * 5 + 4] = a * amt }
            m[18] = 1f; whole.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(sat / 100f); postConcat(ColorMatrix().apply { setScale(bri / 100f, bri / 100f, bri / 100f, 1f) }); postConcat(ColorMatrix(m)) })
        }
        cv.saveLayer(null, whole)

        // Background and drawing go in one layer that is then cut to the shape, so the edge stays smooth.
        cv.saveLayer(null, null)
        fun flat(c: Int) { fill.shader = null; fill.color = c; cv.drawPaint(fill) }
        fun shade(a: Int, b: Int) { fill.color = -1; fill.shader = vertical(a, b); cv.drawPaint(fill); fill.shader = null }
        val glass = { shade(0x6bffffff, 0x33ffffff) }
        when {
            bg == "One color" -> flat(hex(g("bgA") as String))
            bg == "Accent" -> flat(k.accent)
            bg == "See-through" -> glass()
            bg == "None" -> {}
            bg == "Two colors" -> { val a = Math.toRadians((g("bgAngle") as Int) - 90.0); val x = (cos(a) * 50).toFloat(); val y = (sin(a) * 50).toFloat(); fill.color = -1; fill.shader = LinearGradient(50 - x, 50 - y, 50 + x, 50 + y, hex(g("bgA") as String), hex(g("bgB") as String), Shader.TileMode.CLAMP); cv.drawPaint(fill); fill.shader = null }
            fx == "Neon" && g("neonBack") == "Your color" -> flat(hex(g("neonBackC") as String))
            fx == "Neon" && k.look != "Clear" && g("neonBack") == "Dark" -> shade(0xff191a26.toInt(), 0xff06060b.toInt())
            k.look == "Clear" -> glass()
            k.look == "Tinted" -> shade(0xff26282d.toInt(), 0xff0d0e10.toInt())
            k.look == "Themed" -> flat(k.themeBg)
            k.pack == "Ink" -> flat(paper)
            k.look == "Dark" || k.pack == "Line" -> shade(0xff33363d.toInt(), 0xff121317.toInt())
            else -> {
                if (p.icon != null) p.icon.background?.let { b -> cv.save(); cv.scale(100f / px, 100f / px); layer(cv, b, px); cv.restore() } ?: flat(-1)
                else if (p.fit?.kind == Fit.Kind.PLATE) { val m = 24; val b = bitmap(IntArray(m * m) { i -> p.fit.tile((i % m + .5f) / m, (i / m + .5f) / m) }, m); cv.drawBitmap(b, null, android.graphics.RectF(0f, 0f, 100f, 100f), fill) }
                else if (p.fit != null && p.fit.kind == Fit.Kind.CUTOUT) flat(p.fit.flat)
                if (k.pack == "Pastel") flat(0x78ffffff)
            }
        }
        fun art(cv: Canvas) {
        cv.save(); val s = (g("artSize") as Int) / 100f
        cv.translate(50f + g("artX") as Int, 50f + g("artY") as Int); cv.rotate((g("artTurn") as Int).toFloat()); cv.scale(s, s); cv.translate(-50f, -50f)
        val tinted = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { if (one != 0) colorFilter = PorterDuffColorFilter(one, PorterDuff.Mode.SRC_IN) }
        fun fitted(f: Fit, px: IntArray, paint: Paint) { val m = Matrix(); m.postTranslate(-f.ox, -f.oy); m.postScale(f.scale, f.scale); m.postTranslate(n / 2f, n / 2f); m.postScale(100f / n, 100f / n); cv.drawBitmap(bitmap(px, n), m, paint) }
        val themed = if (Build.VERSION.SDK_INT >= 33) p.icon?.monochrome else null
        when {
            k.glyph != null -> Glyphs.draw(cv, k.glyph, 24f, 24f, 52f, if (one != 0) one else -1, 2.1f)
            one != 0 && themed != null -> { cv.saveLayer(null, tinted); val z = if (fgFit == null) 1f else (fgFit.span().let { if (it > .97f) .66f else it } / Fit.span(grab(n) { layer(it, themed, n) }).coerceAtLeast(.1f)).coerceIn(.6f, 2f); cv.scale(z, z, 50f, 50f); cv.scale(100f / px, 100f / px); layer(cv, themed, px); cv.restore() }
            one != 0 && fit != null && !(ac != 0 && p.fit?.kind == Fit.Kind.PICTURE) -> fitted(fit, fit.mono, tinted)
            one != 0 && p.icon != null && fgFit == null -> { val all = Fit.of(grab(n) { cc -> p.icon.background?.let { layer(cc, it, n) } }); if (all != null) fitted(all, all.mono, tinted) }
            p.icon != null -> p.icon.foreground?.let { f -> cv.scale(100f / px, 100f / px); layer(cv, f, px) }
            p.fit != null -> if (p.fit.useMono) fitted(p.fit, p.fit.mono, Paint(Paint.FILTER_BITMAP_FLAG)) else fitted(p.fit, p.fit.art, Paint(Paint.FILTER_BITMAP_FLAG))
            p.pic != null -> { cv.scale(100f / px, 100f / px); p.pic.setBounds(0, 0, px, px); p.pic.draw(cv) }
        }
        cv.restore()
        }
        when (fx) {
            "Neon", "3D", "Long shadow", "Sticker" -> {
                // The drawing on its own, so light and shadow can follow its outline.
                val solo = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); art(Canvas(solo).apply { scale(px / 100f, px / 100f) }); val q = Paint(Paint.FILTER_BITMAP_FLAG)
                fun put(x: Float, y: Float) = cv.drawBitmap(solo, null, android.graphics.RectF(x, y, 100 + x, 100 + y), q)
                fun ink(c: Int) { q.colorFilter = PorterDuffColorFilter(c, PorterDuff.Mode.SRC_IN) }
                fun blurred(c: Int, r: Float, dy: Float = 0f, dx: Float = 0f) { val at = IntArray(2); val b = solo.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(max(.5f, r * px / 100), BlurMaskFilter.Blur.NORMAL) }, at); val u = 100f / px; cv.drawBitmap(b, null, android.graphics.RectF(at[0] * u + dx, at[1] * u + dy, (at[0] + b.width) * u + dx, (at[1] + b.height) * u + dy), Paint(Paint.FILTER_BITMAP_FLAG).apply { color = c }); b.recycle() }
                when (fx) {
                    "Neon" -> { val w = of("neonGlow"); if (w > 0) { blurred(fade(vivid, .35f + .5f * amt), (6 + 10 * amt) * w); blurred(fade(vivid, .9f), (1.5f + 3 * amt) * w) } }
                    "3D" -> {
                        val (dx, dy) = way("deepTurn"); val far = (2 + 7 * amt) * of("deepSize"); val sh = of("deepShadow"); if (sh > 0) blurred(fade(0, (.5f * sh).coerceAtMost(1f)), 3f, dy * (far + 1), dx * (far + 1))
                        if (g("deepTone") == "From the icon") q.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(.55f, .55f, .55f, 1f) }) else ink(pick("deepTone", "deepC"))
                        var y = far; while (y > 0) { put(dx * y, dy * y); y -= .5f }; q.colorFilter = null
                    }
                    "Long shadow" -> {
                        val c = pick("longTone", "longC"); val (dx, dy) = way("longTurn"); val end = 141 * of("longSize"); cv.saveLayer(null, Paint().apply { this.alpha = (255 * (.12f + .3f * amt) * (if (lum(c) > .12f) 1.8f else 1f)).toInt().coerceAtMost(255) }); ink(c); var i = 1.4f; while (i < end) { put(dx * i, dy * i); i += 1.7f }; q.colorFilter = null
                        if (g("longFade") == true) cv.drawPaint(Paint().apply { shader = LinearGradient(50f, 50f, 50 + dx * (end + 20).coerceAtMost(75f), 50 + dy * (end + 20).coerceAtMost(75f), 0xff000000.toInt(), 0, Shader.TileMode.CLAMP); xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }); cv.restore()
                    }
                    else -> { val r = (1.5f + 4.5f * amt) * of("stickSize"); val sh = of("stickShadow"); if (sh > 0) blurred(fade(0, (.4f * sh).coerceAtMost(1f)), r + 2, 2f * sh.coerceAtLeast(1f)); ink(pick("stickTone", "stickC")); for (i in 0 until 24) { val a = i * Math.PI / 12; put((cos(a) * r).toFloat(), (sin(a) * r).toFloat()) }; q.colorFilter = null }
                }
                put(0f, 0f); solo.recycle()
            }
            else -> art(cv)
        }
        if (fx == "3D" && bg != "None") { // Light on one side of a plate with a thick edge, and shade on the other.
            val (dx, dy) = way("deepTurn"); val li = of("deepLight"); val side = if (g("deepTone") == "From the icon") 0 else pick("deepTone", "deepC")
            fun across(a: Int, b: Int) = LinearGradient(50 - dx * 50, 50 - dy * 50, 50 + dx * 50, 50 + dy * 50, intArrayOf(a, 0x00ffffff, b), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            fun part(c: Int, a: Float) = fade(c, (a * amt * li).coerceAtMost(1f))
            fill.color = -1; fill.shader = across(part(-1, .4f), part(side, .38f)); cv.drawPaint(fill); fill.shader = null
            val e = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (6 + 8 * amt) * of("deepEdge"); shader = across(part(-1, .75f), part(side, if (side == 0) .6f else 1.1f)) }; if (e.strokeWidth > 0) cv.drawPath(shape, e)
        }
        if (fx == "Bubble") { // A shine on top, a dark rim and light coming back from below.
            val c = pick("bubTone", "bubC"); val z = of("bubSize")
            fun part(c: Int, a: Float, id: String) = fade(c, (a * of(id)).coerceAtMost(1f))
            fill.color = -1; cv.save(); cv.rotate((g("bubTurn") as Int).toFloat(), 50f, 50f)
            fill.shader = RadialGradient(50f, 42f, 72f, intArrayOf(0, 0, part(0, .55f * amt, "bubRim")), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP); cv.drawPaint(fill)
            fill.shader = RadialGradient(50f, 104f, 46f, part(c, .55f * amt, "bubBack"), fade(c, 0f), Shader.TileMode.CLAMP); cv.drawPaint(fill)
            fill.shader = LinearGradient(0f, 3f, 0f, 3 + 45 * z, part(c, .35f + .6f * amt, "bubShine"), part(c, .06f, "bubShine"), Shader.TileMode.CLAMP); cv.drawOval(android.graphics.RectF(50 - 41 * z, 3f, 50 + 41 * z, 3 + 46 * z), fill); fill.shader = null; cv.restore()
        }
        cv.drawPath(Path(shape).apply { toggleInverseFillType() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        cv.restore()

        // Edges, drawn double width with the outer half cut away.
        val bw = g("borderW") as Int; val rim = g("rim") == true && k.look != "Themed" && bg != "None" && !Theme.plain
        if (bw > 0 || rim || fx == "Neon" && bg != "None") {
            cv.saveLayer(null, null); val e = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            if (rim) { e.strokeWidth = if (k.look == "Clear") 3.4f else 1.8f; e.shader = if (k.look == "Clear") LinearGradient(0f, 0f, 100f, 100f, intArrayOf(0xf2ffffff.toInt(), 0x1fffffff, 0x1affffff, 0xbfffffff.toInt()), floatArrayOf(0f, .35f, .7f, 1f), Shader.TileMode.CLAMP) else vertical(0x99ffffff.toInt(), 0x0affffff); cv.drawPath(shape, e); e.shader = null }
            if (fx == "Neon") { e.color = -1; val z = of("neonEdge"); if (z > 0) for ((w, a) in listOf(13f to .14f, 8f to .28f, 4f to .95f)) { e.strokeWidth = w * z; e.color = fade(vivid, a * (.4f + .6f * amt)); cv.drawPath(shape, e) } }
            if (bw > 0) { e.strokeWidth = bw * 2f; e.color = hex(g("borderC") as String); cv.drawPath(shape, e) }
            cv.drawPath(Path(shape).apply { toggleInverseFillType() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }); cv.restore()
        }
        cv.restore()
        if (fx == "Pixels") {
            val m = (34 - 22 * amt).roundToInt(); val small = Bitmap.createScaledBitmap(out, m, m, true).copy(Bitmap.Config.ARGB_8888, true); val dots = IntArray(m * m); small.getPixels(dots, 0, m, 0, 0, m, m)
            val steps = when (g("dotColors")) { "8" -> 1; "27" -> 2; "64" -> 3; else -> 0 }; fun near(v: Int) = ((v and 255) * steps / 255f).roundToInt() * 255 / steps
            if (steps > 0) { for (i in dots.indices) { val d = dots[i]; dots[i] = (d and (255 shl 24)) or (near(d shr 16) shl 16) or (near(d shr 8) shl 8) or near(d) }; small.setPixels(dots, 0, m, 0, 0, m, m) }
            val gap = of("dotGap"); val round = of("dotRound"); cv.drawColor(0, PorterDuff.Mode.CLEAR)
            if (gap == 0f && round == 0f) cv.drawBitmap(small, null, android.graphics.RectF(0f, 0f, 100f, 100f), Paint().apply { isFilterBitmap = false; isAntiAlias = false })
            else { val u = 100f / m; val w = u * (1 - gap); val o = (u - w) / 2; val dot = Paint(Paint.ANTI_ALIAS_FLAG); for (i in dots.indices) if (dots[i] ushr 24 > 0) { dot.color = dots[i]; val x = i % m * u + o; val y = i / m * u + o; cv.drawRoundRect(x, y, x + w, y + w, w * round, w * round, dot) } }
        }
        if (k.lock) mark(cv, "lock", 0xf0202228.toInt()) else if ('@' in k.app && !k.app.startsWith("s:")) mark(cv, "briefcase", 0xff2f6fe0.toInt())
        return out
    }
    /** A small sign in the corner: locked, or from a work profile. */
    private fun mark(cv: Canvas, glyph: String, color: Int) { cv.drawCircle(83f, 83f, 15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }); Glyphs.draw(cv, glyph, 74f, 74f, 18f, -1, 2.6f) }

    /** One soft shadow for a shape, shared by all icons that have it. It is half again as large as the icon. */
    fun shadow(shape: String, soft: Int, strength: Int, px: Int): ImageBitmap {
        val id = "shadow|${shape.hashCode()}|$soft|$strength|$px"; cache.get(id)?.let { return it }
        val n = (px / 2).coerceAtLeast(24); val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val cv = Canvas(b); cv.scale(n / 150f, n / 150f); cv.translate(25f, 25f)
        cv.drawPath(pathOf(shape), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fade(0, strength / 100f); if (soft > 0) maskFilter = BlurMaskFilter(soft * .9f * n / 150f, BlurMaskFilter.Blur.NORMAL) })
        return b.asImageBitmap().also { cache.put(id, it) }
    }

    /** The main color of an app's icon, for sorting by color. */
    private val hues = HashMap<String, Float>()
    fun hue(a: App): Float = synchronized(hues) { hues[a.key] } ?: run {
        val d = own(a); val t = if (d == null) 0 else tone(grab(32) { d.setBounds(0, 0, 32, 32); d.draw(it) }); val h = FloatArray(3); android.graphics.Color.colorToHSV(t, h)
        val v = if (h[1] < .15f) 400f + h[2] else h[0]; synchronized(hues) { hues[a.key] = v }; v
    }
}
