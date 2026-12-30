package io.github.lin8x.fluidlauncher.core

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Looks at a picture and splits it into a background and a drawing, so shape, size, color and background options
 * work on it like on an icon that was made for them. It finds one of three kinds:
 *  PLATE   a drawing on its own plain tile. The tile is stretched to fill any shape, the drawing is centered and resized.
 *  CUTOUT  a see-through picture. It is centered, resized and given a background it stands out from.
 *  PICTURE a photo or full painting. It fills the shape.
 */
class Fit(
    val kind: Kind,
    /** The drawing on its own, and the same in white where shades became strength (for one-color looks). [N] by [N] pixels. */
    val art: IntArray, val mono: IntArray,
    /** Where the drawing goes: scaled by [scale] so that ([ox], [oy]) lands in the middle. For a picture, the part of it that is solid. */
    val scale: Float, val ox: Float, val oy: Float, val box: IntArray,
    /** The tile's color: three planes (value, change across, change down) or one flat color. */
    private val plane: Array<DoubleArray>?, val flat: Int,
    /** True when the drawing should show in white on its own color. */
    val useMono: Boolean,
    /** A lighter version of a dark drawing, for dark backgrounds. 0 when it's bright enough. */
    val onDark: Int, val main: Int,
) {
    enum class Kind { PLATE, CUTOUT, PICTURE }

    /** The tile's color at a spot, from 0 to 1 both ways. */
    fun tile(x: Float, y: Float): Int {
        val p = plane ?: return flat
        val a = (x - .5).coerceIn(-.42, .42); val b = (y - .5).coerceIn(-.42, .42)
        return rgb(p[0].at(a, b), p[1].at(a, b), p[2].at(a, b))
    }

    /** The same with the drawing left where it was and as large as it was, so a style never makes an icon smaller. */
    private fun kept() = Fit(kind, art, mono, 1f, N / 2f, N / 2f, box, plane, flat, useMono, onDark, main)
    /** How much of the icon the drawing takes up, from 0 to 1. */
    fun span() = span(art) * scale

    companion object {
        const val N = 192
        /** The longer side of what can be seen in a picture, from 0 to 1. */
        fun span(p: IntArray): Float { var x0 = N; var y0 = N; var x1 = -1; var y1 = -1; for (y in 0 until N) for (x in 0 until N) if (p[y * N + x] ushr 24 > 127) { x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }; return if (x1 < 0) 0f else max(x1 - x0 + 1, y1 - y0 + 1) / N.toFloat() }

        private fun DoubleArray.at(x: Double, y: Double) = this[0] + this[1] * x + this[2] * y
        private fun rgb(r: Double, g: Double, b: Double) = (255 shl 24) or (r.roundToInt().coerceIn(0, 255) shl 16) or (g.roundToInt().coerceIn(0, 255) shl 8) or b.roundToInt().coerceIn(0, 255)
        private fun lum(c: Int) = ((c shr 16 and 255) * .3 + (c shr 8 and 255) * .59 + (c and 255) * .11) / 255
        private fun white(a: Double) = ((a * 255).roundToInt().coerceIn(0, 255) shl 24) or 0xffffff
        fun mix(a: Int, b: Int, k: Double) = rgb((a shr 16 and 255) + ((b shr 16 and 255) - (a shr 16 and 255)) * k, (a shr 8 and 255) + ((b shr 8 and 255) - (a shr 8 and 255)) * k, (a and 255) + ((b and 255) - (a and 255)) * k)

        private class Dot(val x: Double, val y: Double, val v: DoubleArray)

        private fun plane(s: List<Dot>): Array<DoubleArray> = Array(3) { q ->
            val n = s.size; val sx = s.sumOf { it.x } / n; val sy = s.sumOf { it.y } / n; val sv = s.sumOf { it.v[q] } / n
            var xx = 0.0; var yy = 0.0; var xy = 0.0; var xv = 0.0; var yv = 0.0
            for (t in s) { val a = t.x - sx; val b = t.y - sy; val v = t.v[q] - sv; xx += a * a; yy += b * b; xy += a * b; xv += a * v; yv += b * v }
            val d = (xx * yy - xy * xy).let { if (it == 0.0) 1.0 else it }; val a = (xv * yy - yv * xy) / d; val b = (yv * xx - xv * xy) / d
            doubleArrayOf(sv - a * sx - b * sy, a, b)
        }
        private fun off(p: Array<DoubleArray>, t: Dot): Double { val a = p[0].at(t.x, t.y) - t.v[0]; val b = p[1].at(t.x, t.y) - t.v[1]; val c = p[2].at(t.x, t.y) - t.v[2]; return kotlin.math.sqrt(a * a + b * b + c * c) }

        /** Reads the drawing of an icon that was made for Android: only what is see-through is left out, unless it fills everything. */
        fun layer(src: IntArray): Fit? { val f = of(src, cut = true) ?: return null; val b = f.box; return if (b[2] < N * .97 || b[3] < N * .97 || (0 until N * N).count { src[it] ushr 24 > 200 } < N * N * .95) f.kept() else of(src) }

        /** [src] is [N] by [N] pixels (ARGB) with the picture centered in it. Null when it's empty. */
        fun of(src: IntArray, behind: String = "Automatic", cut: Boolean = false): Fit? {
            require(src.size == N * N)
            val p = src.copyOf(); fun al(x: Int, y: Int) = p[y * N + x] ushr 24
            var x0 = N; var y0 = N; var x1 = -1; var y1 = -1; var full = 0
            for (y in 0 until N) for (x in 0 until N) if (al(x, y) > 200) { full++; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
            if (x1 < x0 || full < 40) return null
            val w = x1 - x0 + 1; val h = y1 - y0 + 1; val cx = x0 + w / 2.0; val cy = y0 + h / 2.0; val solid = full.toDouble() / (w * h)
            val tiled = !cut && (solid > .95 || solid > .7 && w.toDouble() / h > .85 && w.toDouble() / h < 1.18)
            // How far the solid part reaches in each direction, and the colors just inside its edge.
            val n = 180
            val reach = IntArray(n) { i -> val a = i.toDouble() / n * 2 * PI; val ux = cos(a); val uy = sin(a); var r = (N * .75).toInt(); while (r > 0) { val x = (cx + ux * r).roundToInt(); val y = (cy + uy * r).roundToInt(); if (x in 0 until N && y in 0 until N && al(x, y) > 200) break; r-- }; r }
            val ring = ArrayList<Dot>()
            for (i in 0 until n step 2) { val a = i.toDouble() / n * 2 * PI; val r = reach[i] * .93; val x = (cx + cos(a) * r).roundToInt(); val y = (cy + sin(a) * r).roundToInt(); if (x !in 0 until N || y !in 0 until N) continue; val c = p[y * N + x]; if (c ushr 24 > 200) ring += Dot(x.toDouble() / N - .5, y.toDouble() / N - .5, doubleArrayOf((c shr 16 and 255).toDouble(), (c shr 8 and 255).toDouble(), (c and 255).toDouble())) }
            // The tile's color as a flat color or an even gradient. Samples far from it (drawing that touches the edge) are dropped once.
            var pl: Array<DoubleArray>? = null; var plate = false
            if (tiled && ring.size > 30) {
                val mid = DoubleArray(3) { q -> ring.map { it.v[q] }.sorted()[ring.size / 2] }
                val near = ring.filter { t -> kotlin.math.sqrt((0..2).sumOf { (t.v[it] - mid[it]).pow(2) }) < 110 }
                var q = plane(if (near.size > 24) near else ring); val good = ring.filter { off(q, it) < 30 }
                if (good.size > ring.size * .6) { q = plane(good); plate = ring.count { off(q, it) < 20 } > ring.size * .82 }
                pl = q
            }
            val box = intArrayOf(x0, y0, w, h)
            fun picture(): Fit {
                var lo = 1.0; var hi = 0.0; for (c in src) if (c ushr 24 > 200) { val l = lum(c); lo = min(lo, l); hi = max(hi, l) }
                val m = IntArray(N * N) { i -> val c = src[i]; white((lum(c) - lo) / (hi - lo).let { if (it == 0.0) 1.0 else it } * (c ushr 24) / 255) }
                return Fit(Kind.PICTURE, src.copyOf(), m, N.toFloat() / min(w, h) * if (solid > .95) 1f else 1.12f, cx.toFloat(), cy.toFloat(), box, null, 0, false, 0, src[(cy.toInt()) * N + cx.toInt()] or (255 shl 24))
            }
            if (!plate && tiled) return picture()
            // The drawing: everything that differs from the tile, or everything that isn't see-through.
            var mx = 0.0; var my = 0.0; var sum = 0.0; var gx0 = N; var gy0 = N; var gx1 = -1; var gy1 = -1; val tone = DoubleArray(3); var lo = 1.0; var hi = 0.0; var l1 = 0.0; var l2 = 0.0
            for (y in 0 until N) for (x in 0 until N) {
                val i = y * N + x; val c = p[i]; val r = (c shr 16 and 255).toDouble(); val g = (c shr 8 and 255).toDouble(); val b = (c and 255).toDouble(); var a = (c ushr 24) / 255.0
                if (plate && a > 0) {
                    val dx = x - cx; val dy = y - cy; val rr = reach[(((atan2(dy, dx) / (2 * PI) + 1) * n).roundToInt()) % n]; val t = pl!!; val u = x.toDouble() / N - .5; val v = y.toDouble() / N - .5
                    a *= if (hypot(dx, dy) < rr * .92) ((kotlin.math.sqrt((r - t[0].at(u, v)).pow(2) + (g - t[1].at(u, v)).pow(2) + (b - t[2].at(u, v)).pow(2)) - 22) / 50).coerceIn(0.0, 1.0) else 0.0
                }
                p[i] = ((a * 255).roundToInt() shl 24) or (c and 0xffffff)
                if (a > .5) { sum += a; mx += x * a; my += y * a; gx0 = min(gx0, x); gx1 = max(gx1, x); gy0 = min(gy0, y); gy1 = max(gy1, y); val l = lum(c); lo = min(lo, l); hi = max(hi, l); l1 += l * a; l2 += l * l * a; tone[0] += r * a; tone[1] += g * a; tone[2] += b * a }
            }
            // Nothing on the tile: a plain dot or bar is the drawing itself, only a plain square is a full picture.
            if (sum < N * N * .003) return if (!cut && (solid < .95 || w.toDouble() / h !in .85..1.18)) of(src, behind, true) else picture()
            val main = rgb(tone[0] / sum, tone[1] / sum, tone[2] / sum); val ml = lum(main)
            // Solid drawings look bigger than thin ones, so they get a little less room, as much as icons made for Android have.
            // A drawing on its own tile keeps the size it has there. The middle sits between the box and the visual weight.
            val gw = gx1 - gx0 + 1; val gh = gy1 - gy0 + 1; val dense = sum / (gw * gh); val room = if (dense > .88) .58 else if (dense > .45) .66 else .7; val want = N * if (plate) (max(gw, gh).toDouble() / max(w, h)).coerceIn(.5, .8) else room
            val s = (want / max(gw, gh)).coerceIn(.4, 3.0); val ox = (gx0 + gw / 2.0) * .7 + mx / sum * .3; val oy = (gy0 + gh / 2.0) * .7 + my / sum * .3
            val flat = l2 / sum - (l1 / sum).pow(2) < .012; val dark = ml < .5
            val mono = IntArray(N * N) { i -> val c = p[i]; var a = (c ushr 24) / 255.0; if (a > 0 && !flat) { val l = ((lum(c) - lo) / (hi - lo).let { if (it == 0.0) 1.0 else it }).coerceIn(0.0, 1.0); a *= .4 + .6 * if (dark) 1 - l else l }; white(a) }
            val bg = when { plate -> 0; behind == "White" -> 0xffffffff.toInt(); behind == "Dark" -> 0xff1b1d22.toInt(); behind == "From the icon" -> if (ml > .72) mix(main, 0xff000000.toInt(), .72) else main; ml > .68 -> mix(main, 0xff10121a.toInt(), .84); else -> mix(main, 0xffffffff.toInt(), .87) }
            return Fit(if (plate) Kind.PLATE else Kind.CUTOUT, p, mono, s.toFloat(), ox.toFloat(), oy.toFloat(), box, if (plate) pl else null, bg, !plate && behind == "From the icon" && ml <= .72, if (ml < .45) mix(main, 0xffffffff.toInt(), .5) else 0, main)
        }
    }
}
