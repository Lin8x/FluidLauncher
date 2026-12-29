package io.github.lin8x.fluidlauncher.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Keeps writing readable on see-through things. Brightness goes from 0 (black) to 1 (white). */
object Clear {
    const val INK = .067f
    private fun light(l: Float) = l.coerceIn(0f, 1f).pow(2.2f) + .05f
    /** From 1, the same, to 21, black on white. 4.5 is easy to read. */
    fun contrast(a: Float, b: Float) = max(light(a), light(b)) / min(light(a), light(b))

    class Pane(val alpha: Float, val white: Boolean)
    /**
     * How strong a tint has to be, at least [alpha], so that white or dark writing on it reads well everywhere,
     * with anything from [lo] to [hi] behind it. Leaving [white] out picks the writing that needs less tint.
     */
    fun pane(tint: Float, alpha: Float, lo: Float, hi: Float, want: Float = 6f, white: Boolean? = null): Pane {
        fun worst(a: Float, w: Boolean) = contrast(if (w) 1f else INK, tint * a + (if (w) hi else lo) * (1 - a))
        fun need(w: Boolean): Float { var a = alpha; while (a < 1f && worst(a, w) < want) a += .02f; return min(a, 1f) }
        if (white != null) return Pane(need(white), white)
        val a = need(true); val b = need(false); val w = if (a == b) worst(a, true) >= worst(b, false) else a < b
        return Pane(if (w) a else b, w)
    }

    /** A picture's brightness in [cols] by [rows] fields. */
    class Map(val cols: Int, val rows: Int, val v: FloatArray) {
        /** The darkest, brightest and usual brightness in a part of the picture. The numbers go from 0 to 1 across it. */
        fun of(x: Float, y: Float, w: Float, h: Float): FloatArray {
            val x0 = (x * cols).toInt().coerceIn(0, cols - 1); val x1 = ((x + w) * cols).toInt().coerceIn(x0, cols - 1); val y0 = (y * rows).toInt().coerceIn(0, rows - 1); val y1 = ((y + h) * rows).toInt().coerceIn(y0, rows - 1)
            var lo = 1f; var hi = 0f; var sum = 0f; var n = 0
            for (j in y0..y1) for (i in x0..x1) { val l = v[j * cols + i]; lo = min(lo, l); hi = max(hi, l); sum += l; n++ }
            return floatArrayOf(lo, hi, sum / n)
        }
    }
}
