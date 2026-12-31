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
import kotlin.math.tan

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
/** What decides about the background. A look you pick changes these together. */
val WALL_KEYS = listOf("wallpaper", "wallOne", "wallL", "wallD", "wallWhen", "wallFrom", "wallTo")

/** One of the two backgrounds, or the only one. [night] is its place, [dark] its version, and [from] and [to] are minutes of the day. */
class Back(val key: String, val name: String, val dark: Boolean, val move: Boolean, val night: Boolean, val from: Int?, val to: Int?) {
    val id get() = "$name|$dark|$move"
    fun at(m: Double) = from == null || to == null || from == to || if (from < to) m >= from && m < to else m >= from || m < to
}
/** What shows: one of [all], and how much of it is there already (1 is all of it) while it takes over from [was]. */
class Showing(val all: List<Back>, val i: Int, val mix: Float = 1f) { val now get() = all[i]; val was get() = all[(i + all.size - 1) % all.size]; val both get() = if (mix < 1f) listOf(now, was) else listOf(now) }

/** How a photo or video sits on the screen. [x] and [y] go from -1 to 1. */
data class Placing(val whole: Boolean = false, val zoom: Int = 100, val x: Float = 0f, val y: Float = 0f)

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

    /** Where a picture of [iw] by [ih] goes on a screen: left, top, width, height. */
    fun box(iw: Float, ih: Float, w: Float, h: Float, f: Placing): FloatArray {
        val s = (if (f.whole) min(w / iw, h / ih) else max(w / iw, h / ih)) * f.zoom / 100; val bw = iw * s; val bh = ih * s
        return floatArrayOf((w - bw) / 2 + f.x * abs(bw - w) / 2, (h - bh) / 2 + f.y * abs(bh - h) / 2, bw, bh)
    }
    /** After dragging it by [dx] and [dy]. A picture never leaves the screen's edge open that it could cover. */
    fun drag(iw: Float, ih: Float, w: Float, h: Float, f: Placing, dx: Float, dy: Float): Placing { val b = box(iw, ih, w, h, f); val sx = abs(b[2] - w) / 2; val sy = abs(b[3] - h) / 2
        return f.copy(x = if (sx > .5f) (f.x + dx / sx).coerceIn(-1f, 1f) else f.x, y = if (sy > .5f) (f.y + dy / sy).coerceIn(-1f, 1f) else f.y) }
    fun zoom(f: Placing, to: Float) = f.copy(zoom = to.roundToInt().coerceIn(if (f.whole) 50 else 100, 400))
}
