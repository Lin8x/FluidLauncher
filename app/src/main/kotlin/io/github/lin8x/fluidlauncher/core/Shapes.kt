package io.github.lin8x.fluidlauncher.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** Icon outlines, as paths in a box of 100 by 100. */
private fun n2(v: Double): String { val r = (v * 100).roundToInt() / 100.0; return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString() }

private fun pts(n: Int, f: (Double) -> Pair<Double, Double>) = buildString {
    for (i in 0 until n) { val (x, y) = f(i.toDouble() / n * PI * 2); append(if (i == 0) 'M' else 'L').append(n2(x)).append(' ').append(n2(y)) }
    append('Z')
}
private fun polar(r: (Double) -> Double) = pts(144) { a -> 50 + cos(a) * r(a) to 50 + sin(a) * r(a) }
private fun superE(e: Double) = pts(144) { a -> 50 + 50 * sign(cos(a)) * abs(cos(a)).pow(2 / e) to 50 + 50 * sign(sin(a)) * abs(sin(a)).pow(2 / e) }
private fun rr(a: Int, b: Int = a, c: Int = a, d: Int = a) =
    "M$a 0H${100 - b}A$b $b 0 0 1 100 ${b}V${100 - c}A$c $c 0 0 1 ${100 - c} 100H${d}A$d $d 0 0 1 0 ${100 - d}V${a}A$a $a 0 0 1 $a 0Z"
private fun poly(n: Int, rot: Double, soft: Double = .06) = polar { a ->
    val s = 2 * PI / n; val t = ((a - rot) % s + s) % s - s / 2
    50 * (cos(PI / n) / cos(t)) * (1 - soft) + 50 * soft * .9
}

/** Four corners with their own radius (0 to 50). Smoothing lets the straight side ease into the curve while its middle stays put. */
fun corners(rs: List<Int>, smooth: Int): String {
    val (a, b, d, e) = rs.map { r ->
        val p = min(50.0, r * (1 + smooth / 100.0 * .6))
        if (r < .5) 0.0 to 0.0 else p to p * max(0.0, (8 * .2929 * r / p - 1) / 3)
    }
    fun q(v: Double) = n2(v)
    return "M${q(a.first)} 0H${q(100 - b.first)}C${q(100 - b.second)} 0 100 ${q(b.second)} 100 ${q(b.first)}V${q(100 - d.first)}C100 ${q(100 - d.second)} ${q(100 - d.second)} 100 ${q(100 - d.first)} 100" +
        "H${q(e.first)}C${q(e.second)} 100 0 ${q(100 - e.second)} 0 ${q(100 - e.first)}V${q(a.first)}C0 ${q(a.second)} ${q(a.second)} 0 ${q(a.first)} 0Z"
}

val SHAPES: Map<String, String> = linkedMapOf(
    "Smooth" to corners(listOf(23, 23, 23, 23), 60), "Squircle" to superE(4.0), "Circle" to superE(2.0), "Rounded" to rr(16), "Square" to rr(5), "Cushion" to superE(3.1),
    "Teardrop" to rr(50, 50, 12, 50), "Leaf" to rr(50, 12, 50, 12),
    "Pebble" to polar { 47 + 2.6 * cos(2 * it + .8) + 1.4 * sin(3 * it) }, "Scallop" to polar { 46.8 + 3 * cos(9 * it) },
    "Four petals" to polar { 44 + 6 * cos(4 * it + PI) }, "Six petals" to polar { 44.5 + 5.5 * cos(6 * it) }, "Sunburst" to polar { 46.5 + 3 * cos(12 * it) },
    "Hexagon" to poly(6, PI / 6), "Octagon" to poly(8, 0.0), "Pentagon" to poly(5, -PI / 2 + PI / 5),
    "Shield" to "M50 0C70 8 88 9 96 10C99 11 100 13 100 18V52C100 76 78 92 50 100C22 92 0 76 0 52V18C0 13 1 11 4 10C12 9 30 8 50 0Z",
    "Arch" to rr(50, 50, 14, 14),
    "Ticket" to "M12 0H88A12 12 0 0 1 100 12V36A14 14 0 0 0 100 64V88A12 12 0 0 1 88 100H12A12 12 0 0 1 0 88V64A14 14 0 0 0 0 36V12A12 12 0 0 1 12 0Z",
    "Diamond" to superE(1.35),
)

/** The outline the icon settings ask for. */
fun shapePath(g: Get): String {
    val s = g("shape") as String
    if (s != "Custom corners") return SHAPES[s] ?: SHAPES.getValue("Smooth")
    val rs = if (g("eachCorner") == true) listOf("rTL", "rTR", "rBR", "rBL").map { g(it) as Int } else List(4) { g("radius") as Int }
    return corners(rs, g("smooth") as Int)
}
