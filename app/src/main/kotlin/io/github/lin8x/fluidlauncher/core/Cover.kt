package io.github.lin8x.fluidlauncher.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Finds the two colors of a cover that suit the background of the music widget. White writing reads well on both. */
object Cover {
    private class Bin { var w = 0f; var r = 0f; var g = 0f; var b = 0f }
    private fun lum(r: Float, g: Float, b: Float) = (r * .3f + g * .59f + b * .11f) / 255
    /** The same color, as bright as [lo] to [hi]. */
    private fun fit(r: Float, g: Float, b: Float, lo: Float, hi: Float): Int {
        val l = max(lum(r, g, b), .004f); val k = l.coerceIn(lo, hi) / l; val add = if (l < .02f) lo * 255 else 0f
        fun q(v: Float) = (if (add > 0) add else v * k).roundToInt().coerceIn(0, 255)
        return (255 shl 24) or (q(r) shl 16) or (q(g) shl 8) or q(b)
    }

    /** Top left and bottom right, or null for a picture with nothing in it. */
    fun tones(p: IntArray): Pair<Int, Int>? {
        val bins = Array(24) { Bin() }; val all = Bin()
        for (c in p) {
            if (c ushr 24 < 128) continue
            val r = (c shr 16 and 255).toFloat(); val g = (c shr 8 and 255).toFloat(); val b = (c and 255).toFloat(); all.w++; all.r += r; all.g += g; all.b += b
            val hi = max(r, max(g, b)); val d = hi - min(r, min(g, b)); if (d < 28) continue
            val h = (if (hi == r) (g - b) / d + 6 else if (hi == g) (b - r) / d + 2 else (r - g) / d + 4) % 6
            // Bright colors count for less: they have to be darkened the most, and turn muddy.
            val w = d / hi * (d / 255) * (1 - lum(r, g, b) / 2); val x = bins[(h * 4).toInt().coerceIn(0, 23)]; x.w += w; x.r += r * w; x.g += g * w; x.b += b * w
        }
        if (all.w == 0f) return null
        // A color next to another one on the wheel counts for it a little, so one color split over two bins still wins.
        fun score(i: Int) = bins[i].w + (bins[(i + 1) % 24].w + bins[(i + 23) % 24].w) / 2
        val one = bins.indices.maxBy { score(it) }
        // Black and white covers get greys.
        if (bins.sumOf { it.w.toDouble() } < all.w * .02) { val r = all.r / all.w; val g = all.g / all.w; val b = all.b / all.w; return fit(r, g, b, .2f, .38f) to fit(r, g, b, .1f, .2f) }
        fun of(i: Int, lo: Float, hi: Float): Int { val x = if (bins[i].w > 0) bins[i] else bins.maxBy { it.w }; val r = x.r / x.w; val g = x.g / x.w; val b = x.b / x.w
            // Dark yellow looks green, so it moves towards orange.
            return fit(r, if (i in 2..4 && lum(r, g, b) > hi) g * .82f else g, b, lo, hi) }
        val two = bins.indices.filter { abs(it - one).let { d -> min(d, 24 - d) } >= 2 }.maxBy { score(it) }.takeIf { score(it) > score(one) * .3f } ?: one
        return of(one, .22f, .42f) to of(two, .1f, .24f)
    }
}
