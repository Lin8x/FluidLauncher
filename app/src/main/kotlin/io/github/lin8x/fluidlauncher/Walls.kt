package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lin8x.fluidlauncher.core.*
import io.github.lin8x.fluidlauncher.ui.Clock
import io.github.lin8x.fluidlauncher.ui.UiSpring
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.util.TimeZone
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The background: which one shows, its picture, and a small blurred copy behind every frosted layer. What moves on top of it is in [Film] and [Reel]. */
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

    fun open(ctx: Context) { c = ctx; Media.load(); shades = shades(Store.memo["wallShades"]); tick(); plan(); runCatching { WallpaperManager.getInstance(c).addOnColorsChangedListener({ _, _ -> if (Store.str("wallpaper") == PHONES) { key = ""; update(lastW, lastH) } }, main) } }

    private var lastW = 0; private var lastH = 0

    // ---------- what shows ----------
    /** Sunrise and sunset where you are, in minutes of the day. Without a place it is seven in the morning and in the evening. */
    var sun by mutableStateOf(420 to 1140); private set
    val knowsSun get() = Weather.spot() != null
    /** Whether the times you set say it's dark, when the theme goes along with them. */
    var night by mutableStateOf<Boolean?>(null); private set
    /** What is on the screen now. */
    var shows by mutableStateOf<Showing?>(null); private set

    fun minute(): Double { val n = LocalTime.now(); return n.toSecondOfDay() / 60.0 }
    fun slots(g: Get = Store.get) = Backs.slots(g, sun) { Media[it] != null }
    fun showing(dark: Boolean = Theme.dark) = Backs.showing(slots(), minute(), dark, WALL_FADE[Store.str("wallFade")] ?: 0)
    /** The same for the lock screen, which can be left alone. */
    fun lock(g: Get = Store.get) = Backs.lock(g, sun) { Media[it] != null }
    fun lockShows(): Showing? = lock().takeIf { it.isNotEmpty() }?.let { Backs.showing(it, minute(), Theme.dark, 0) }
    /** What is done to each background, by [key]. */
    var shades by mutableStateOf<Map<String, Shade>>(emptyMap()); private set
    /** Your own look the same in light and dark, the built-in ones have two versions. */
    fun key(n: String, dark: Boolean, lock: Boolean = false) = (if (Media[n] != null) n else if (dark) "$n|D" else "$n|L") + if (lock) "@lock" else ""
    /** The lock screen looks like the home screen until it was changed there. */
    fun shade(n: String, dark: Boolean, lock: Boolean) = (if (lock) shades[key(n, dark, true)] else null) ?: shades[key(n, dark)] ?: Shade()
    fun shade(b: Back) = if (b.name == PHONES) Shade() else shade(b.name, b.dark, b.lock)
    fun shade(k: String, v: Shade) = shades(if (v == Shade() && !k.endsWith("@lock")) shades - k else shades + (k to v))
    fun shades(m: Map<String, Shade>) { shades = m; Store.remember("wallShades", if (m.isEmpty()) null else shadesJson(m)) }
    fun shadesJson(m: Map<String, Shade> = shades): String = JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, JSONArray(listOf(v.blur, v.dim, v.sat))) } }.toString()
    fun shades(s: String?): Map<String, Shade> { val o = runCatching { JSONObject(s ?: "{}") }.getOrNull() ?: return emptyMap(); return o.keys().asSequence().mapNotNull { k -> o.optJSONArray(k)?.let { k to Shade(it.optInt(0).coerceIn(0, 100), it.optInt(1).coerceIn(0, 80), it.optInt(2, 100).coerceIn(0, 200)) } }.toMap() }
    /** The phone's own wallpaper can only be made darker, by painting over it. The others have that in their picture. */
    val dim get() = if (Store.str("wallpaper") == PHONES) Store.int("phoneDim") / 100f else 0f
    /** Older versions had one blur, darkness and color for everything. What is on the screen keeps them. */
    private fun adopt() { val p = Store.str("phoneWall")
        // It used to be one switch: the home screen, that and the lock screen, or nothing.
        if (p != "Home screen") { Store.put("phoneWall", null); if (p == "No") Store.put("wallPhone", false) else if (Store.str("wallpaper") != PHONES && lock().isEmpty()) { val l = slots(); Store.put("lockOne", l.size == 1); Store.put("lockL", Backs.code(l[0].name, l[0].dark, l[0].move)); if (l.size > 1) Store.put("lockD", Backs.code(l[1].name, l[1].dark, l[1].move)) } }
        val s = Shade(Store.int("wallBlur"), Store.int("wallDim"), Store.int("wallSat")); if (s == Shade()) return; for (k in listOf("wallBlur", "wallDim", "wallSat")) Store.put(k, null); if (Store.str("wallpaper") == PHONES) Store.put("phoneDim", s.dim) else shades(shades + slots().associate { key(it.name, it.dark) to s }) }
    /** Looks at the clock. Called every minute, and after a setting changed. */
    fun tick() { adopt()
        val d = LocalDate.now(); val at = Weather.spot(); sun = at?.let { Backs.sun(it.first, it.second, d.dayOfYear, TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000) } ?: (420 to 1140)
        night = if (Backs.timed(Store.get) && Store.on("wallTheme") && Store.str("wallpaper") != PHONES) { val m = minute(); slots().firstOrNull { it.at(m) }?.night } else null
    }

    /** One background ready to be painted on any thread. */
    class Shot(val b: Back, val m: Medium?, val tone: ColorMatrix?, val shade: Shade = Shade()) {
        /** Something that moves can only be softened as it is painted, and Android can do that since version 12. */
        val moves get() = (if (m != null) m.moves else b.move) && (shade.blur == 0 || Build.VERSION.SDK_INT >= 31)
        /** For whoever paints it over and over, on one thread. */
        val gif by lazy(LazyThreadSafetyMode.NONE) { m?.takeIf { it.gif }?.let { x -> runCatching { Gif(x) }.getOrNull() } }
        private var soft: Bitmap? = null; private var fit: Placing? = null
        fun soft(b: Bitmap, w: Float, h: Float, f: Placing): Bitmap = soft?.takeIf { fit == f } ?: Media.edges(b, m!!, w, h, f).also { soft = it; fit = f }
        override fun toString() = "${b.id}, $m, ${tone?.array?.contentToString()}, $shade"
    }
    /** One photo for both light and dark gets darker at night. */
    private fun shot(b: Back, all: List<Back>): Shot { val m = Media[b.name]?.on(b.lock); return Shot(b, m, if (m != null && b.night && Store.on("wallDark") && all[0].name == b.name) NIGHT else null, shade(b)) }
    fun shots(s: Showing) = s.both.map { shot(it, s.all) }
    private val NIGHT = ColorMatrix(floatArrayOf(.55f, 0f, 0f, 0f, 2.25f, 0f, .55f, 0f, 0f, 3.6f, 0f, 0f, .55f, 0f, 12.6f, 0f, 0f, 0f, 1f, 0f))
    fun own() = IntArray(4) { hex(Store.str(listOf("wA", "wB", "wC", "wD")[it])) }
    /** The color strength, the darkness and the darker night in one. Null when nothing changes. */
    fun tone(s: Shot): ColorMatrix? { val q = s.shade; if (q.sat == 100 && q.dim == 0) return s.tone; return ColorMatrix().apply { setSaturation(q.sat / 100f); s.tone?.let { postConcat(it) }; if (q.dim > 0) { val l = 1 - q.dim / 100f; postConcat(ColorMatrix().apply { setScale(l, l, l, 1f) }) } } }
    /** How far a blur reaches, for a picture of [w] by [h]. */
    fun reach(blur: Int, w: Float, h: Float) = blur / 100f * .05f * min(w, h)
    /** The same for Android's own blur. */
    fun effect(blur: Int, w: Float, h: Float): Float = ((reach(blur, w, h) - .5f) / .57735f).coerceAtLeast(.1f)
    /** A copy that is as soft as [blur] says. */
    fun soften(b: Bitmap, blur: Int): Bitmap { if (blur <= 0) return b; val s = reach(blur, b.width.toFloat(), b.height.toFloat()); val k = max(1f, s / 5); val w = max(8, (b.width / k).roundToInt()); val h = max(8, (b.height / k).roundToInt()); var x = b; while (x.width > w * 2) x = Bitmap.createScaledBitmap(x, max(w, x.width / 2), max(h, x.height / 2), true); return blur(Bitmap.createScaledBitmap(x, w, h, true), max(1, (s / k).roundToInt()), false) }

    /** What they are called, for a line under the setting. */
    fun names(): String = if (Store.str("wallpaper") == PHONES) t(PHONES) else slots().map { Media.name(it.name) }.distinct().let { if (it.size == 2) t("%s and %s", it[0], it[1]) else it[0] }

    /** Remembers which backgrounds are chosen. Running it puts them back. */
    fun hold(): () -> Unit { val was = (WALL_KEYS + OWN_KEYS).associateWith { Store.set[it] }; val moves = Store.on("wallMove"); val look = shades; return { was.forEach { (k, v) -> Store.put(k, v) }; Store.put("wallMove", moves); shades(look); changed(false) } }
    /** [home] says that the home screen has a new one, so the phone is told even if it was never told before. */
    fun changed(home: Boolean = true) { tick(); Launcher.act?.applied("wallpaper"); chosen(home) }
    /** Uses [n] as [at] says: "pair" for both of its versions, "always", "light" or "dark". What the other half of the day had stays. Gives back a way to undo it. */
    fun choose(n: String, at: String, dark: Boolean, move: Boolean, home: Boolean = true, lock: Boolean = false): () -> Unit {
        val back = hold(); if (lock) locked(n, at, dark, move); if (!home) { changed(false); return back }; val code = Backs.code(n, dark, move); val one = Store.on("wallOne"); if (Store.str("wallpaper") == PHONES) Store.put("wallpaper", PAINTED[0])
        when (at) {
            "pair" -> { Store.put("wallOne", false); Store.put("wallpaper", n); Store.put("wallL", if (move) Backs.code(n, false, true) else ""); Store.put("wallD", if (move) Backs.code(n, true, true) else "") }
            "always" -> { Store.put("wallOne", true); Store.put("wallL", code) }
            else -> { if (one) { val old = Store.str("wallL").ifEmpty { Backs.code(Store.str("wallpaper"), false, false) }; Store.put("wallL", old); Store.put("wallD", old) }; Store.put("wallOne", false); Store.put(if (at == "dark") "wallD" else "wallL", code) }
        }
        // A moving one that stands still would look broken.
        if (move || Media[n]?.moves == true) Store.put("wallMove", true); changed(); return back
    }
    private fun locked(n: String, at: String, dark: Boolean, move: Boolean) { val code = Backs.code(n, dark, move); val one = Store.on("lockOne"); val old = Store.str("lockL"); Store.remember("lockSent", null); Store.put("lockOne", at == "always")
        when (at) { "pair" -> { Store.put("lockL", Backs.code(n, false, move)); Store.put("lockD", Backs.code(n, true, move)) }; "always" -> { Store.put("lockL", code); Store.put("lockD", "") }; else -> { if (one) Store.put("lockD", old); Store.put(if (at == "dark") "lockD" else "lockL", code) } } }
    /** From now on the lock screen keeps the picture it has. */
    fun freeLock(): () -> Unit { val back = hold(); for (k in LOCK_KEYS) Store.put(k, null); Store.remember("lockSent", null); changed(false); return back }
    /** After a photo or video was deleted. */
    fun gone(m: Medium) { for (k in listOf("wallL", "wallD", "lockL", "lockD")) if (Store.str(k).substringBefore('|') == m.id) Store.put(k, ""); if (m.id == Store.str("wallpaper")) Store.put("wallpaper", PAINTED[0]); changed(false) }
    /** The gesture: the next one, light and dark. */
    fun next() { val now = if (Store.str("wallpaper") == PHONES) "" else showing().now.name; choose(PAINTED[(PAINTED.indexOf(now) + 1) % PAINTED.size], if (Store.on("wallOne")) "always" else "pair", Theme.dark, false) }

    /** Moving pictures need something that moves, and a reason not to save power. */
    fun moving(l: List<Shot>) = Store.on("wallMove") && !Theme.still && !Theme.lowRam && l.any { it.moves } && (l.size == 1 || l.none { it.m?.video == true })
    /** When the screen was touched last. */
    private var touched = SystemClock.uptimeMillis()
    fun poke() { touched = SystemClock.uptimeMillis() }
    fun awake(): Boolean = SystemClock.uptimeMillis() - touched < (WALL_REST[Store.str("wallRest")] ?: 30_000L) && !(Store.on("wallSave") && low())
    private fun low() = Clock.level in 0..19 && !Clock.charging || c.getSystemService(PowerManager::class.java).isPowerSaveMode

    /** Paints again if anything that matters changed. */
    fun update(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return; lastW = w; lastH = h; tick(); follow()
        val own = own(); val much = Store.int("uiBlur"); val phone = Store.str("wallpaper") == PHONES; val s = showing(); val l = shots(s); val step = if (s.mix < 1) floor(s.mix * 24) / 24 else 1f
        val k = listOf(phone, l, step, w, h, own.toList(), much, Store.memo["photoN"]).joinToString(); if (k == key) return; key = k
        if (phone) {
            val cl = runCatching { WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull(); val p = cl?.primaryColor?.toArgb() ?: 0xff404858.toInt()
            shows = null; before = null; pic = null; soft = null; map = null; val all = listOfNotNull(cl?.primaryColor, cl?.primaryColor, cl?.secondaryColor, cl?.tertiaryColor).map { lum(it.toArgb()) }; val usual = if (all.isEmpty()) lum(p) else all.average().toFloat()
            // Android looked at the picture itself and says when dark writing suits it.
            lum = if (android.os.Build.VERSION.SDK_INT >= 31 && cl != null && cl.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0) max(usual, .75f) else usual; top = lum; val f = FloatArray(3); android.graphics.Color.colorToHSV(p, f); hue = f[0].roundToInt(); return
        }
        val swap = shows?.now?.let { it.id != s.now.id || it.key != s.now.key } == true
        work.execute {
            try {
                val bmp = picture(l, step, w, h, own)
                val sm = small(bmp); val m = measure(sm); val bl = blur(sm, sm.width * much / 510); val mp = map(bl); bmp.prepareToDraw()
                main.post { if (key == k) { val old = pic; val now = bmp.asImageBitmap(); if (swap && old != null && old.width == now.width && old.height == now.height) { before = old; turn.set(0f); turn.go(1f, "wall") { before = null } } else before = null; shows = s; pic = now; soft = bl.asImageBitmap(); map = mp; lum = m[0]; top = m[1]; hue = m[2].roundToInt() } }
            } catch (e: Throwable) { Log.w(TAG, "can't paint the wallpaper", e) }
        }
    }
    /** The picture that was there before, while the new one comes in. */
    var before by mutableStateOf<ImageBitmap?>(null); private set
    val turn = UiSpring(1f)

    private fun saturate(k: Float) = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(k) })
    /** The same picture as soft as the wallpaper gets behind glass. */
    fun softOf(b: Bitmap): Bitmap { val s = small(b); return blur(s, s.width * Store.int("uiBlur") / 510) }
    private fun small(b: Bitmap): Bitmap { var x = b; while (x.width > b.width / 8 * 1.9f) x = Bitmap.createScaledBitmap(x, max(8, x.width / 2), max(8, x.height / 2), true); return x }
    private fun measure(b: Bitmap): FloatArray {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height); var sum = 0f; var n = 0; var tp = 0f; var tn = 0; var hx = 0.0; var hy = 0.0
        for (i in p.indices step 7) { val q = p[i]; val l = lum(q); sum += l; n++; if (i < p.size * .05f) { tp += l; tn++ }; val r = q shr 16 and 255; val g = q shr 8 and 255; val u = q and 255; if (maxOf(r, g, u) - minOf(r, g, u) > 40) { hx += r - (g + u) / 2.0; hy += .866 * (g - u) } }
        return floatArrayOf(sum / n, if (tn == 0) sum / n else tp / tn, ((atan2(hy, hx) * 180 / PI + 360) % 360).toFloat())
    }

    private fun map(b: Bitmap): Clear.Map { val c = 12; val r = 24; val s = Bitmap.createScaledBitmap(b, c, r, true); val p = IntArray(c * r); s.getPixels(p, 0, c, 0, 0, c, r); return Clear.Map(c, r, FloatArray(c * r) { lum(p[it]) }) }

    /** Three passes of averaging along rows and columns look like a real blur, and on an eighth of the size cost next to nothing. */
    fun blur(src: Bitmap, r: Int = max(3, src.width / 15), rich: Boolean = true): Bitmap {
        val w = src.width; val h = src.height; var a = IntArray(w * h); src.getPixels(a, 0, w, 0, 0, w, h); var b = IntArray(w * h)
        fun pass(n: Int, m: Int, at: (Int, Int) -> Int) { for (j in 0 until m) { var sr = 0; var sg = 0; var sb = 0; val d = 2 * r + 1
            for (i in -r..r) { val q = a[at(i.coerceIn(0, n - 1), j)]; sr += q shr 16 and 255; sg += q shr 8 and 255; sb += q and 255 }
            for (i in 0 until n) { b[at(i, j)] = (255 shl 24) or (sr / d shl 16) or (sg / d shl 8) or sb / d; val o = a[at((i - r).coerceAtLeast(0), j)]; val e = a[at((i + r + 1).coerceAtMost(n - 1), j)]; sr += (e shr 16 and 255) - (o shr 16 and 255); sg += (e shr 8 and 255) - (o shr 8 and 255); sb += (e and 255) - (o and 255) } }
            val x = a; a = b; b = x }
        repeat(3) { pass(w, h) { i, j -> j * w + i }; pass(h, w) { i, j -> i * w + j } }
        val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas(o).drawBitmap(Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888), 0f, 0f, Paint().apply { if (rich) colorFilter = saturate(1.45f) }); return o
    }

    private val thumbs = LruCache<String, ImageBitmap>(110)
    private fun thumbKey(name: String, how: Int) = "$name|$how|" + if (name == OWN_COLORS) own().toList() else if (name == OWN_PHOTO) "${Store.memo["photoN"]}, ${Media[name]?.up?.plain}" else Media[name]?.up?.plain
    fun cached(name: String, how: Int): ImageBitmap? = thumbs.get(thumbKey(name, how))
    /** A small picture of one: light (0), dark (1), or both with a slanted cut (2). Better not on the main thread for many at once. */
    fun thumb(name: String, how: Int = 0): ImageBitmap = cached(name, how) ?: run {
        val k = thumbKey(name, how); val w = 100f; val h = 182f; val b = Bitmap.createBitmap(100, 182, Bitmap.Config.ARGB_8888); val c = Canvas(b); val own = own(); val m = Media[name]
        if (m != null) Media.still(m, 400)?.let { Media.draw(c, it, m, w, h, m.up.plain) } else { Paints.draw(c, name, w, h, how == 1, Paints.start(name), own)
            if (how == 2) { c.save(); c.clipPath(Path().apply { moveTo(w * .72f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * .28f, h); close() }); Paints.draw(c, name, w, h, true, Paints.start(name), own); c.restore() } }
        b.asImageBitmap().also { thumbs.put(k, it) }
    }
    /** What is behind the home screen now, small. */
    fun thumbNow(): ImageBitmap = showing().now.let { thumb(it.name, if (it.dark) 1 else 0) }

    // ---------- the phone's own wallpaper ----------
    /** Someone chose a picture, so the phone gets it too. Waits a moment, because colors change with every move of a finger. */
    fun chosen(home: Boolean = true) { main.removeCallbacks(send); plan(); if (Locks.decoy || Launcher.setup != null) return; val l = wanted(); if (home && "wallSent" in l) Store.remember("wallSent", ""); if (l.isNotEmpty()) main.postDelayed(send, 900) }
    /** What the phone should have now, by the name it is remembered under: the home screen's and the lock screen's. */
    private fun wanted(): Map<String, Shot> = buildMap { if (Store.on("wallPhone") && Store.str("wallpaper") != PHONES) put("wallSent", shots(showing())[0]); lockShows()?.let { put("lockSent", shots(it)[0]) } }
    private fun sent(s: Shot) = listOf(s, if (s.b.name == OWN_COLORS) own().toList() else "").joinToString()
    /** Light and dark took turns. The phone only follows once something was set from here. */
    private fun late() = wanted().any { (k, s) -> Store.memo[k].let { it != null && it != sent(s) } }
    private fun follow() { if (late()) chosen(false) }
    /** The next time light and dark change, the phone's wallpaper has to change as well, even while another app is open. */
    fun plan() { val a = c.getSystemService(AlarmManager::class.java) ?: return; val p = PendingIntent.getBroadcast(c, 7, Intent(c, WallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val end = (if (Store.on("wallPhone") && Store.str("wallpaper") != PHONES) showing().now.to else null) ?: lockShows()?.now?.to ?: return a.cancel(p)
        val wait = ((end - minute() + Backs.DAY) % Backs.DAY).let { if (it < .5) Backs.DAY.toDouble() else it }; a.setWindow(AlarmManager.RTC, System.currentTimeMillis() + (wait * 60_000).toLong() + 20_000, 600_000, p) }
    /** Runs when that time has come. [done] has to be called when nothing is left to do. */
    fun due(done: () -> Unit) { tick(); plan(); main.removeCallbacks(send); if (Locks.decoy || !late()) return done(); send(done) }

    /** Whether the phone uses the moving version, which Android has to be asked for. */
    fun live(): Boolean = runCatching { val m = WallpaperManager.getInstance(c); m.wallpaperInfo?.packageName == c.packageName || Build.VERSION.SDK_INT >= 34 && m.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.packageName == c.packageName }.getOrDefault(false)
    fun askLive() { if (live()) return; val a = Launcher.act ?: return; runCatching { a.startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(a, LiveWall::class.java))) }.onFailure { Store.put("wallLive", false); Launcher.toast(t("This phone doesn't let apps set a moving wallpaper")) } }
    /** Back from Android's question: the switch says what is really the case. */
    fun checkLive() { if (Store.on("wallLive") && !live()) Store.put("wallLive", false) }

    private val send = Runnable { send {} }
    private fun send(done: () -> Unit) {
        val own = own(); val size = Store.memo["wallSize"]?.split('x')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }; val w = if (lastW > 0) lastW else size?.get(0) ?: 0; val h = if (lastH > 0) lastH else size?.get(1) ?: 0
        val l = wanted().filter { (k, s) -> val was = Store.memo[k]; was != sent(s) && (was != null || k == "lockSent") }; if (l.isEmpty() || w <= 0 || h <= 0) return done(); Store.remember("wallSize", "${w}x$h")
        if (Store.on("wallLive") && live()) { l.forEach { (k, s) -> Store.remember(k, sent(s)) }; LiveWall.again(); return done() }
        work.execute {
            // The home screen goes first: Android gives the lock screen the same one while it has none of its own.
            val ok = l.mapValues { (k, s) -> try {
                val m = WallpaperManager.getInstance(c); m.isWallpaperSupported && m.isSetWallpaperAllowed && m.setBitmap(picture(listOf(s), 1f, w, h, own), null, true, if (k == "lockSent") WallpaperManager.FLAG_LOCK else WallpaperManager.FLAG_SYSTEM) != 0
            } catch (e: Throwable) { Log.w(TAG, "can't set the phone's wallpaper", e); false } }
            main.post { ok.forEach { (k, y) -> if (y) Store.remember(k, sent(l.getValue(k))) }; if (ok.containsValue(false)) { if (Launcher.front) Launcher.toast(t("The phone didn't accept the wallpaper")) } else if ("wallSent" in ok && Store.memo["phoneWall"] == null) { Store.remember("phoneWall", "1"); if ("lockSent" !in ok) Launcher.toast(t("Your phone's home screen has it too")) }; done() }
        }
    }
    /** One of them as it looks in the end: placed, softened and colored. */
    private fun one(c: Canvas, s: Shot, w: Float, h: Float, own: IntArray) {
        val tone = tone(s); if (tone != null) c.saveLayer(null, Paint().apply { colorFilter = ColorMatrixColorFilter(tone) })
        fun put(o: Canvas) { val b = s.m?.let { Media.still(it, if (max(w, h) < 700) (max(w, h) * 2).toInt() else 2600) }; if (s.m != null && b != null) Media.draw(o, b, s.m, w, h, s.m.fit(w, h)) else Paints.draw(o, s.b.name, w, h, s.b.dark, Paints.start(s.b.name), own) }
        if (s.shade.blur == 0) put(c) else { val b = Bitmap.createBitmap(max(1, w.roundToInt()), max(1, h.roundToInt()), Bitmap.Config.ARGB_8888); put(Canvas(b)); c.drawBitmap(soften(b, s.shade.blur), null, RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG)) }
        if (tone != null) c.restore()
    }
    /** The still picture: the first of [l], or a part of it over the second while light and dark take turns. */
    private fun picture(l: List<Shot>, mix: Float, w: Int, h: Int, own: IntArray): Bitmap {
        val s = min(1f, 1440f / min(w, h)); val bmp = Bitmap.createBitmap((w * s).roundToInt(), (h * s).roundToInt(), Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val bw = bmp.width.toFloat(); val bh = bmp.height.toFloat()
        if (l.size > 1) { one(c, l[1], bw, bh, own); c.saveLayerAlpha(null, (mix * 255).roundToInt()); one(c, l[0], bw, bh, own); c.restore() } else one(c, l[0], bw, bh, own); return bmp
    }
    /** The still picture, painted when it's needed first, on whatever thread that is. */
    fun still(l: List<Shot>, mix: Float, w: Int, h: Int, own: IntArray = own()): Lazy<Bitmap> = lazy { picture(l, mix, w, h, own) }
    /** Paints one frame of a moving background, on a canvas of the graphics chip. */
    fun frame(c: Canvas, l: List<Shot>, mix: Float, own: IntArray, w: Float, h: Float, t: Double) {
        fun put(o: Canvas, s: Shot) { val g = s.gif
            if (g != null) { val m = s.m!!; val len = max(1, m.to - m.from); val b = g.at(m.from + ((t * 1000).toLong() % len).toInt()); val f = m.fit(w, h); Media.draw(o, b, m, w, h, f, if (f.fill == FILLS[0] && !Backs.spot(m.w.toFloat(), m.h.toFloat(), w, h, f).full) s.soft(b, w, h, f) else null) }
            else Paints.draw(o, s.b.name, w, h, s.b.dark, if (s.b.move) t + Paints.start(s.b.name) else Paints.start(s.b.name), own) }
        fun set(s: Shot) { val tone = tone(s); if (tone != null) c.saveLayer(null, Paint().apply { colorFilter = ColorMatrixColorFilter(tone) }); val r = effect(s.shade.blur, w, h)
            if (s.shade.blur > 0 && Build.VERSION.SDK_INT >= 31 && c.isHardwareAccelerated) { val n = RenderNode("soft"); n.setPosition(0, 0, w.roundToInt(), h.roundToInt()); n.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)); val o = n.beginRecording(); try { put(o, s) } finally { n.endRecording() }; c.drawRenderNode(n) } else put(c, s)
            if (tone != null) c.restore() }
        if (l.size > 1) { set(l[1]); c.saveLayerAlpha(null, (mix * 255).roundToInt()); set(l[0]); c.restore() } else set(l[0])
    }
}

/** Light and dark change on the phone's own wallpaper too. */
class WallReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val r = goAsync(); Walls.due { r.finish() } } }
