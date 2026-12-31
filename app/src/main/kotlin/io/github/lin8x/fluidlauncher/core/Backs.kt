package io.github.lin8x.fluidlauncher.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** The backgrounds that come with the launcher. Each has a light and a dark version. */
val PAINTED = listOf("Alpenglow", "Paper folds", "City", "Desert", "Color wash", "Forest", "Grey", "Plain", "Aurora", "Waves", "Snowfall")
const val OWN_COLORS = "Your colors"
/** The one photo older versions knew. Photos and videos added since then have names of their own files. */
const val OWN_PHOTO = "Your photo"
/** Nothing is painted, and the phone's wallpaper shows through. */
const val PHONES = "Phone's own"
val SETS = PAINTED + OWN_COLORS
val WALLS = SETS + listOf(OWN_PHOTO, PHONES)
/** These always move, and these never do. All others come both ways. */
val ALWAYS_MOVES = listOf("Aurora", "Waves", "Snowfall")
val NEVER_MOVES = listOf("Grey", "Plain", OWN_COLORS)
val WALL_WHEN = listOf("With theme", "At sunset", "My times")
val WALL_FADE = linkedMapOf("At once" to 0, "Over 10 minutes" to 10, "Over 30 minutes" to 30, "Over 2 hours" to 120)
val WALL_REST = linkedMapOf("Never" to Long.MAX_VALUE, "After 10 seconds" to 10_000L, "After 30 seconds" to 30_000L, "After 2 minutes" to 120_000L)
private val OLD_NAMES = mapOf("Night city" to "City", "Black" to "Plain", "Desert noon" to "Desert", "Light grey" to "Grey")
/** The lock screen has its own. Both of the last two are empty while it is left alone. */
val LOCK_KEYS get() = listOf("lockOne", "lockL", "lockD")
/** What decides about the background. A look you pick changes these together. */
val WALL_KEYS = listOf("wallpaper", "wallOne", "wallL", "wallD", "wallWhen", "wallFrom", "wallTo") + LOCK_KEYS

/** The two colors for light and for dark of [OWN_COLORS]. */
val OWN_KEYS = listOf("wA", "wB", "wC", "wD")

/** One of the two backgrounds, or the only one. [night] is its place, [dark] its version, and [from] and [to] are minutes of the day. */
class Back(val key: String, val name: String, val dark: Boolean, val move: Boolean, val night: Boolean, val from: Int?, val to: Int?, val lock: Boolean = false) {
    val id get() = "$name|$dark|$move"
    fun at(m: Double) = from == null || to == null || from == to || if (from < to) m >= from && m < to else m >= from || m < to
}
/** What shows: one of [all], and how much of it is there already (1 is all of it) while it takes over from [was]. */
class Showing(val all: List<Back>, val i: Int, val mix: Float = 1f) { val now get() = all[i]; val was get() = all[(i + all.size - 1) % all.size]; val both get() = if (mix < 1f) listOf(now, was) else listOf(now) }

/** What is kept of a picture once it is turned, in parts of its width and height. */
data class Crop(val x: Float = 0f, val y: Float = 0f, val w: Float = 1f, val h: Float = 1f) { val cx get() = x + w / 2; val cy get() = y + h / 2 }
/** What fills the room next to a picture that is smaller than the screen. */
val FILLS = listOf("Blur", "Color", "Gradient")
/**
 * How a photo, video or GIF sits on the screen. [zoom] is in percent of filling the screen, or of showing all of it when [whole]. [x] and [y] go from
 * edge to edge, -1 to 1. First it is turned by [turn], then flipped, then cut to [crop] with the picture tilted by [tilt] degrees behind it.
 * [auto] tells that nobody changed what was picked by itself.
 */
data class Placing(val whole: Boolean = false, val zoom: Float = 100f, val x: Float = 0f, val y: Float = 0f, val turn: Int = 0, val flip: Boolean = false, val tilt: Int = 0, val crop: Crop = Crop(), val fill: String = FILLS[0], val top: String = "#101820", val low: String = "#2b3a67", val auto: Boolean = false) {
    /** The same part of the picture, filling whatever it is drawn on. */
    val plain get() = Placing(turn = turn, flip = flip, tilt = tilt, crop = crop)
}
/** Where a picture goes: how far its middle is from the middle of the screen, and its size. [z] is 1 when all of it shows, and from [cov] on it covers the screen. */
class Spot(val x: Float, val y: Float, val w: Float, val h: Float, val z: Float, val cov: Float) { val full get() = z >= cov * .9999f }
/** Colors that are in a picture, and pairs of them that look good as a gradient. */
class Tones(val list: List<String>, val pairs: List<Pair<String, String>>)
/** What is done to one background: how soft and how dark it is, and how strong its colors are, all in percent. */
data class Shade(val blur: Int = 0, val dim: Int = 0, val sat: Int = 100)

object Backs {
    const val DAY = 1440
    /** Both parts of the day keep at least this many minutes. */
    const val LEAST = 30
    private val SLOT = Regex("([^|]{1,60})\\|([LD])(\\|M)?")
    fun valid(s: String) = s.isEmpty() || SLOT.matches(s)
    fun code(name: String, dark: Boolean, move: Boolean) = name + (if (dark) "|D" else "|L") + if (move) "|M" else ""

    /** Names that changed. */
    fun renamed(s: String) = OLD_NAMES[s] ?: s
    /** Two older pictures were dark all day, so they stay the only background. */
    fun moved(old: String?): Map<String, Any> = if (old == "Night city" || old == "Black") mapOf("wallOne" to true, "wallL" to code(renamed(old), true, false)) else emptyMap()

    fun timed(g: Get) = g("wallOne") != true && g("wallWhen") != WALL_WHEN[0]

    /** The light one and the dark one, or the single one. [has] tells whether a photo or video is still there. */
    fun slots(g: Get, sun: Pair<Int, Int>, has: (String) -> Boolean): List<Back> {
        val one = g("wallOne") == true; val t = if (one || !timed(g)) null else if (g("wallWhen") == "My times") g("wallFrom") as Int to g("wallTo") as Int else sun
        val base = (g("wallpaper") as String).let { if (it in SETS || it != PHONES && has(it)) it else PAINTED[0] }
        return (if (one) listOf("wallL") else listOf("wallL", "wallD")).mapIndexed { i, k ->
            val m = SLOT.matchEntire(g(k) as String)?.groupValues?.takeIf { it[1] in SETS || has(it[1]) }; val n = m?.get(1) ?: base
            Back(k, n, if (m != null) m[2] == "D" else i == 1, n in ALWAYS_MOVES || m != null && m[3].isNotEmpty() && n in SETS && n !in NEVER_MOVES, i == 1, if (i == 0) t?.first else t?.second, if (i == 0) t?.second else t?.first)
        }
    }

    /** What the lock screen has, or nothing when it is left alone. The half of the day that wasn't set has what the home screen has then. */
    fun lock(g: Get, sun: Pair<Int, Int>, has: (String) -> Boolean): List<Back> {
        fun of(k: String) = SLOT.matchEntire(g(k) as String)?.groupValues?.takeIf { it[1] in SETS || has(it[1]) }
        if (of("lockL") == null && of("lockD") == null) return emptyList(); val one = g("lockOne") == true && of("lockL") != null; val home = slots(g, sun, has); val t = if (one || g("wallWhen") == WALL_WHEN[0]) null else if (g("wallWhen") == "My times") g("wallFrom") as Int to g("wallTo") as Int else sun
        return (if (one) listOf("lockL") else listOf("lockL", "lockD")).mapIndexed { i, k -> val m = of(k); val h = home[min(i, home.size - 1)]; val n = m?.get(1) ?: h.name
            Back(k, n, if (m != null) m[2] == "D" else h.dark, if (m == null) h.move else n in ALWAYS_MOVES || m[3].isNotEmpty() && n in SETS && n !in NEVER_MOVES, i == 1, if (i == 0) t?.first else t?.second, if (i == 0) t?.second else t?.first, true) }
    }

    /** What shows at minute [m] of the day. [dark] is the theme, for backgrounds that go with it. */
    fun showing(l: List<Back>, m: Double, dark: Boolean, fade: Int): Showing {
        if (l.size < 2) return Showing(l, 0); if (l[0].from == null) return Showing(l, if (dark) 1 else 0)
        val i = l.indexOfFirst { it.at(m) }.coerceAtLeast(0); val b = l[i]; val len = Math.floorMod(b.to!! - b.from!!, DAY).let { if (it == 0) DAY else it }; val f = min(fade, len)
        return Showing(l, i, if (f <= 0) 1f else (((m - b.from + DAY) % DAY) / f).toFloat().coerceIn(0f, 1f))
    }

    /** Whether both parts of the day are long enough. */
    fun fits(from: Int, to: Int) = Math.floorMod(to - from, DAY) in LEAST..DAY - LEAST

    /** Sunrise and sunset in minutes of the day, to within a few minutes. Null where the sun stays up or down. [offset] is the time zone in minutes. */
    fun sun(lat: Double, lon: Double, day: Int, offset: Int): Pair<Int, Int>? {
        val r = PI / 180; val g = 2 * PI / 365 * (day - 1); val eq = 229.18 * (.000075 + .001868 * cos(g) - .032077 * sin(g) - .014615 * cos(2 * g) - .040849 * sin(2 * g))
        val d = asin(sin(23.44 * r) * sin((day - 81) * 360 / 365.0 * r + 1.915 * r * sin((day - 3) * 360 / 365.0 * r)))
        val c = (cos(90.833 * r) - sin(lat * r) * sin(d)) / (cos(lat * r) * cos(d)); if (abs(c) >= 1 || c.isNaN()) return null; val h = acos(c) / r * 4; val noon = 720 - 4 * lon - eq + offset
        return Math.floorMod((noon - h).roundToInt(), DAY) to Math.floorMod((noon + h).roundToInt(), DAY)
    }

    /** Where a picture of [iw] by [ih] goes on a screen of [w] by [h]. */
    fun spot(iw: Float, ih: Float, w: Float, h: Float, f: Placing): Spot {
        val q = f.turn % 180 != 0; val pw = (if (q) ih else iw) * f.crop.w; val ph = (if (q) iw else ih) * f.crop.h
        val one = min(w / pw, h / ph); val cov = max(w / pw, h / ph) / one; val z = (if (f.whole) 1f else cov) * f.zoom / 100; val bw = pw * one * z; val bh = ph * one * z
        return Spot(f.x * abs(bw - w) / 2, f.y * abs(bh - h) / 2, bw, bh, z, cov)
    }
    /** Tilted, a picture grows just enough that no empty corner gets into the part that is kept. */
    fun grow(f: Placing, fw: Float, fh: Float): Float {
        if (f.tilt == 0) return 1f; val a = abs(f.tilt) * PI / 180; val co = cos(a); val si = sin(a); val hw = f.crop.w * fw / 2; val hh = f.crop.h * fh / 2; val dx = min(f.crop.cx, 1 - f.crop.cx) * fw; val dy = min(f.crop.cy, 1 - f.crop.cy) * fh
        return max(1.0, max((hw * co + hh * si) / dx, (hw * si + hh * co) / dy)).toFloat()
    }
    /**
     * How all of a picture is laid down so that it is [fw] by [fh] once turned, with the middle of the kept part at [mx], [my].
     * Takes a point u, v of the picture (0 to 1) to a * u + c * v + e, b * u + d * v + f.
     */
    fun lay(f: Placing, fw: Float, fh: Float, mx: Float, my: Float): FloatArray {
        val q = f.turn % 180 != 0; val dw = if (q) fh else fw; val dh = if (q) fw else fh; val g = grow(f, fw, fh); val s = if (f.flip) -1f else 1f
        val ct = when (f.turn) { 0 -> 1f; 180 -> -1f; else -> 0f }; val st = when (f.turn) { 90 -> 1f; 270 -> -1f; else -> 0f }; val r = f.tilt * PI / 180; val co = cos(r).toFloat() * g; val si = sin(r).toFloat() * g
        fun out(x: Float, y: Float) = floatArrayOf(co * x - si * y, si * x + co * y)
        val u = out(s * ct * dw, st * dw); val v = out(-s * st * dh, ct * dh); val o = out((.5f - f.crop.cx) * fw, (.5f - f.crop.cy) * fh)
        return floatArrayOf(u[0], u[1], v[0], v[1], mx + o[0] - (u[0] + v[0]) / 2, my + o[1] - (u[1] + v[1]) / 2)
    }
    /** The same for a picture that sits on the screen. Only what is inside its [spot] may be painted. */
    fun lay(iw: Float, ih: Float, w: Float, h: Float, f: Placing): FloatArray { val s = spot(iw, ih, w, h, f); return lay(f, s.w / f.crop.w, s.h / f.crop.h, w / 2 + s.x, h / 2 + s.y) }

    /** Puts its middle [x] and [y] away from the middle of the screen. A picture never leaves an edge open that it could cover. */
    fun move(iw: Float, ih: Float, w: Float, h: Float, f: Placing, x: Float, y: Float): Placing { val b = spot(iw, ih, w, h, f); val sx = abs(b.w - w) / 2; val sy = abs(b.h - h) / 2
        return f.copy(x = if (sx > .5f) (x / sx).coerceIn(-1f, 1f) else f.x, y = if (sy > .5f) (y / sy).coerceIn(-1f, 1f) else f.y, auto = false) }
    /** Makes it as big as [z] says, see [Spot]. Filling the screen and showing all of it are easy to hit. */
    fun size(f: Placing, cov: Float, z: Float): Placing { val n = z.coerceIn(.3f, max(3f, cov * 3)); val (whole, zoom) = when { abs(n / cov - 1) < .03f -> false to 100f; abs(n - 1) < .03f -> true to 100f; n > cov -> false to n / cov * 100; else -> true to n * 100 }; return f.copy(whole = whole, zoom = zoom, auto = false) }

    fun turn(f: Placing): Placing { val c = f.crop; return f.copy(turn = (f.turn + if (f.flip) 270 else 90) % 360, crop = Crop((1 - c.y - c.h).coerceAtLeast(0f), c.x, c.h, c.w), x = 0f, y = 0f, auto = false) }
    fun flip(f: Placing): Placing { val c = f.crop; return f.copy(flip = !f.flip, crop = c.copy(x = (1 - c.x - c.w).coerceAtLeast(0f)), x = 0f - f.x, tilt = -f.tilt, auto = false) }

    // ---------- cropping ----------
    /** The biggest part with [r] times the height as its width, around the middle of what is kept now. [ar] is width by height of the turned picture. */
    fun cropTo(c: Crop, r: Float, ar: Float): Crop { var w = 1f; var h = ar / r; if (h > 1) { h = 1f; w = r / ar }; return Crop((c.cx - w / 2).coerceIn(0f, 1 - w), (c.cy - h / 2).coerceIn(0f, 1 - h), w, h) }
    /** What a finger at [x], [y] holds: an edge or corner as -1, 0 or 1 for each direction, 0 and 0 for all of it, or nothing. [aw] and [ah] are the size of the picture, [near] is how close is enough. */
    fun grab(c: Crop, x: Float, y: Float, aw: Float, ah: Float, near: Float): Pair<Int, Int>? {
        val l = c.x * aw; val t = c.y * ah; val r = l + c.w * aw; val b = t + c.h * ah; val nx = if (abs(x - l) < abs(x - r)) -1 else 1; val ny = if (abs(y - t) < abs(y - b)) -1 else 1
        val hx = abs(x - if (nx < 0) l else r) < near && y > t - near && y < b + near; val hy = abs(y - if (ny < 0) t else b) < near && x > l - near && x < r + near
        return if (hx || hy) (if (hx) nx else 0) to (if (hy) ny else 0) else if (x > l && x < r && y > t && y < b) 0 to 0 else null
    }
    /** Pulls what [grab] found by [dx] and [dy], in parts of the picture. With a shape [r] the side that moved leads, and the opposite one stays. */
    fun pull(c: Crop, on: Pair<Int, Int>, dx: Float, dy: Float, r: Float, ar: Float, least: Float): Crop {
        val (gx, gy) = on; if (gx == 0 && gy == 0) return c.copy(x = (c.x + dx).coerceIn(0f, 1 - c.w), y = (c.y + dy).coerceIn(0f, 1 - c.h)); var l = c.x; var t = c.y; var e = min(1f, c.x + c.w); var b = min(1f, c.y + c.h)
        if (gx < 0) l = (l + dx).coerceIn(0f, max(0f, e - least)); if (gx > 0) e = (e + dx).coerceIn(min(1f, l + least), 1f); if (gy < 0) t = (t + dy).coerceIn(0f, max(0f, b - least)); if (gy > 0) b = (b + dy).coerceIn(min(1f, t + least), 1f)
        if (r <= 0f) return Crop(l, t, e - l, b - t)
        val q = r / ar; var w = if (gx != 0) e - l else (b - t) * q; w = min(w, min(if (gx < 0) e else if (gx > 0) 1 - l else 1f, (if (gy < 0) b else if (gy > 0) 1 - t else 1f) * q)); val h = w / q
        if (gx < 0) l = e - w else if (gx == 0) l = (c.cx - w / 2).coerceIn(0f, 1 - w); if (gy < 0) t = b - h else if (gy == 0) t = (c.cy - h / 2).coerceIn(0f, 1 - h); return Crop(l, t, w, h)
    }

    // ---------- by itself ----------
    /** The size of the small pictures [auto] looks at, and of the one for [tones]. */
    const val EYE = 64
    const val TASTE = 24
    /**
     * Cuts off black bars, then fills the screen around the part with the most in it. When that would lose too much, all of it shows.
     * [px] are small copies of the picture, [EYE] by [EYE]: more than one for something that moves, so a dark moment isn't taken for a bar.
     */
    fun auto(px: List<IntArray>, iw: Float, ih: Float, w: Float, h: Float): Placing {
        val n = EYE; if (px.isEmpty()) return Placing(auto = true); val lum = FloatArray(n * n); val hi = FloatArray(n * n); for (p in px) for (i in lum.indices) { val c = p[i]; lum[i] = (c shr 16 and 255) * .3f + (c shr 8 and 255) * .59f + (c and 255) * .11f; hi[i] = max(hi[i], lum[i]) }
        fun row(y: Int): Boolean { return (0 until n).all { hi[y * n + it] <= 18 } }; fun col(x: Int): Boolean { return (0 until n).all { hi[it * n + x] <= 18 } }; val most = (n * .4f).toInt()
        // Bars come in pairs of the same size. Dark ground or a night sky is only on one side. One more line than needed goes, because the edge of a bar is soft.
        fun pair(a: Int, b: Int) = if (a == 0 || b == 0 || abs(a - b) > 2 || a + b > n * .75f) 0 to 0 else a + 1 to b + 1
        val (t, b) = pair((0..most).first { it == most || !row(it) }, (0..most).first { it == most || !row(n - 1 - it) }); val (l, r) = pair((0..most).first { it == most || !col(it) }, (0..most).first { it == most || !col(n - 1 - it) })
        val f = Placing(crop = Crop(l / n.toFloat(), t / n.toFloat(), (n - l - r) / n.toFloat(), (n - t - b) / n.toFloat()), auto = true); val s = spot(iw, ih, w, h, f); val wide = s.w > w + 1; val many = if (wide) n - l - r else n - t - b; val keep = min(1f, if (wide) w / s.w else h / s.h); if (keep >= .98f) return f
        val sum = FloatArray(many); for (y in t + 1 until n - b - 1) for (x in l + 1 until n - r - 1) { val i = y * n + x; sum[if (wide) x - l else y - t] += abs(lum[i + 1] - lum[i - 1]) + abs(lum[i + n] - lum[i - n]) }
        val all = sum.sum(); val len = (many * keep).roundToInt().coerceIn(1, many); fun inn(from: Int): Float { var q = 0f; for (j in 0 until len) q += sum[from + j]; return q }
        val from = (0..many - len).maxBy { inn(it) - abs(it - (many - len) / 2f) / many * all * .25f }; if (keep < .7f && all > 0 && inn(from) / all < .6f) return f.copy(whole = true)
        val off = .5f - (from + len / 2f) / many; return if (wide) f.copy(x = (off * s.w / ((s.w - w) / 2)).coerceIn(-1f, 1f)) else f.copy(y = (off * s.h / ((s.h - h) / 2)).coerceIn(-1f, 1f))
    }
    /** What a picture is mostly made of, from a small copy of it, [TASTE] by [TASTE]. */
    fun tones(px: IntArray): Tones {
        val m = HashMap<Int, IntArray>(); for (c in px) { val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; val o = m.getOrPut((r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)) { IntArray(4) }; o[0] += r; o[1] += g; o[2] += b; o[3]++ }
        fun hex(r: Int, g: Int, b: Int) = "#%06x".format(r shl 16 or (g shl 8) or b)
        val l = ArrayList<IntArray>(); for (o in m.values.sortedByDescending { it[3] }) { val v = intArrayOf(o[0] / o[3], o[1] / o[3], o[2] / o[3]); if (l.size < 5 && l.all { q -> (0..2).sumOf { (q[it] - v[it]) * (q[it] - v[it]) } > 48 * 48 }) l += v }
        fun line(y: Int): String { val s = IntArray(3); for (x in 0 until TASTE) { val c = px[y * TASTE + x]; s[0] += c shr 16 and 255; s[1] += c shr 8 and 255; s[2] += c and 255 }; return hex(s[0] / TASTE, s[1] / TASTE, s[2] / TASTE) }
        val h = l.map { hex(it[0], it[1], it[2]) }; return Tones((h.take(3) + "#000000").distinct().take(3), (listOf(line(0) to line(TASTE - 1)) + h.zipWithNext() + ("#4b3f72" to "#e59a86")).filter { it.first != it.second }.distinct().take(2))
    }
}
