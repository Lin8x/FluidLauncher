package io.github.lin8x.fluidlauncher

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import io.github.lin8x.fluidlauncher.core.ALWAYS_MOVES
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The backgrounds the launcher paints itself. Each has a light and a dark version, and time in seconds moves it; 0 is the still picture. Safe on any thread. */
object Paints {
    /** Where the ones that always move start, so a still picture of them looks like something. */
    fun start(name: String) = if (name in ALWAYS_MOVES) 4.0 else 0.0

    private class Hill(a: String, b: String, val base: Float, val amp: Float, val seed: Double) { val a = hex(a); val b = hex(b) }
    private class Sun(val x: Float, val y: Float, val r: Float, color: String, val halo: Int) { val color = hex(color) }
    private class Blob(val x: Float, val y: Float, val r: Float, color: String) { val color = hex(color) }
    private class Fold(color: String, val y: Float, val tilt: Float) { val color = hex(color) }
    private class Sky(vararg s: Pair<Float, String>) { val at = FloatArray(s.size) { s[it].first }; val colors = IntArray(s.size) { hex(s[it].second) } }
    private class Rnd(private var s: Long) { fun next(): Float { s = s * 16807 % 2147483647; return s / 2147483647f } }
    private fun s(x: Double) = sin(x).toFloat()
    private fun white(a: Float) = fade(-1, a)

    fun draw(c: Canvas, name: String, w: Float, h: Float, dark: Boolean, t: Double, own: IntArray) { when (name) {
        "Paper folds" -> folds(c, w, h, if (dark) FOLDS_D else FOLDS_L, t)
        "City" -> city(c, w, h, dark, t)
        "Desert" -> if (dark) hills(c, w, h, DESERT_D, Sun(.28f, .2f, .05f, "#f6f0e2", 0x59e6d7be), DUNES_D, t, true) else hills(c, w, h, DESERT_L, Sun(.28f, .22f, .06f, "#fffbe8", 0xb3fffadc.toInt()), DUNES_L, t)
        "Color wash" -> if (dark) blobs(c, w, h, hex("#0d1440"), WASH_D, t) else blobs(c, w, h, hex("#3b57e0"), WASH_L, t)
        "Forest" -> if (!dark) hills(c, w, h, FOREST_L, null, TREES_L, t, mist = .4f) else { hills(c, w, h, FOREST_D, Sun(.3f, .16f, .04f, "#eaf3ec", 0x4dbee1cd), TREES_D, t, true, .07f); flies(c, w, h, t) }
        "Grey" -> if (dark) slope(c, w, h, hex("#2b2d33"), hex("#121317"), 1f) else slope(c, w, h, hex("#f4f5f8"), hex("#c9ced8"), 1f)
        "Plain" -> c.drawColor(if (dark) 0xff000000.toInt() else -1)
        "Your colors" -> slope(c, w, h, own[if (dark) 2 else 0], own[if (dark) 3 else 1], .3f)
        "Aurora" -> aurora(c, w, h, dark, t)
        "Waves" -> waves(c, w, h, dark, t)
        "Snowfall" -> snow(c, w, h, dark, t)
        else -> if (dark) hills(c, w, h, GLOW_D, Sun(.68f, .26f, .045f, "#eef0ff", 0x59bec8ff), PEAKS_D, t, true, .1f) else hills(c, w, h, GLOW_L, Sun(.68f, .50f, .055f, "#fff3dc", 0xbfffecc8.toInt()), PEAKS_L, t, mist = .28f)
    } }

    // ---------- landscapes ----------
    private fun ridge(x: Float, w: Float, h: Float, base: Float, amp: Float, seed: Double): Float { var s = 0.0; for (i in 1 until 6) s += sin(x / w * i * 2.3 * seed + seed * i * 1.7) / i; return h * base + s.toFloat() * h * amp }
    private inline fun land(c: Canvas, w: Float, h: Float, p: Paint, y: (Float) -> Float) { val o = Path(); o.moveTo(0f, h); val step = max(3f, w / 270); var x = 0f; while (x < w) { o.lineTo(x, y(x)); x += step }; o.lineTo(w, y(w)); o.lineTo(w, h); o.close(); c.drawPath(o, p) }
    private fun smooth() = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    private fun stars(c: Canvas, w: Float, h: Float, t: Double, many: Int = 80) { val r = Rnd(11); val p = Paint()
        repeat(many) { val x = r.next() * w; val y = r.next() * h * .5f; val a = .25f + r.next() * .65f; val z = w * (.002f + r.next() * .003f); val f = .6 + r.next() * 1.8; p.color = white(a * if (t > 0) .65f + .35f * cos(t * f).toFloat() else 1f); c.drawRect(x, y, x + z, y + z, p) } }

    private fun hills(c: Canvas, w: Float, h: Float, sky: Sky, sun: Sun?, l: List<Hill>, t: Double, stars: Boolean = false, mist: Float = 0f) {
        val p = smooth(); p.shader = LinearGradient(0f, 0f, 0f, h, sky.colors, sky.at, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p); if (stars) stars(c, w, h, t)
        if (sun != null) { val y = h * (sun.y + s(t * .16) * .025f); p.shader = RadialGradient(w * sun.x, y, w * sun.r * 5, sun.halo, sun.halo and 0xffffff, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p); p.shader = null; p.color = sun.color; c.drawCircle(w * sun.x, y, w * sun.r, p) }
        p.color = -1
        l.forEachIndexed { i, q -> val go = s(t * .14) * w * .035f * (i + 1); p.shader = LinearGradient(0f, h * (q.base - .08f), 0f, h * (q.base + .3f), q.a, q.b, Shader.TileMode.CLAMP); land(c, w, h, p) { ridge(it + go, w, h, q.base, q.amp, q.seed) }
            if (t > 0 && mist > 0) { val x = (((t * .012 * (i + 1) + i * .37) % 1.8 - .4) * w).toFloat(); val a = min(1f, (t / 3).toFloat()) * mist; p.shader = RadialGradient(0f, 0f, w * .6f, white(a), white(0f), Shader.TileMode.CLAMP); c.save(); c.translate(x, h * (q.base + .05f)); c.scale(1f, .16f); c.drawRect(-w, -w, w, w, p); c.restore() } }
    }
    private fun flies(c: Canvas, w: Float, h: Float, t: Double) { val r = Rnd(5); val p = smooth(); val z = w * .02f
        for (i in 0 until 22) { val x = (r.next() + s(t * .2 + i) * .05f) * w; val y = (.6f + r.next() * .36f + cos(t * .27 + i * 2).toFloat() * .02f) * h; val a = .35f + .5f * abs(s(t * .8 + i * 1.7)); p.shader = RadialGradient(x, y, z, fade(0xf0ff96, a), 0xf0ff96, Shader.TileMode.CLAMP); c.drawRect(x - z, y - z, x + z, y + z, p) } }

    // ---------- shapes and colors ----------
    private fun blobs(c: Canvas, w: Float, h: Float, bg: Int, l: List<Blob>, t: Double) { c.drawColor(bg); val m = max(w, h); val p = Paint(Paint.DITHER_FLAG)
        l.forEachIndexed { i, b -> val x = b.x + (s(t * .22 + i * 2) - s(i * 2.0)) * .16f; val y = b.y + (cos(t * .17 + i) - cos(i.toDouble())).toFloat() * .11f; p.shader = RadialGradient(w * x, h * y, m * b.r, intArrayOf(b.color, fade(b.color, .53f), fade(b.color, 0f)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, p) } }
    private fun slope(c: Canvas, w: Float, h: Float, a: Int, b: Int, tilt: Float) = c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, w * tilt, h, a, b, Shader.TileMode.CLAMP) })
    private fun folds(c: Canvas, w: Float, h: Float, l: List<Fold>, t: Double) { c.drawColor(l[0].color); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.setShadowLayer(h * .015f, 0f, -h * .004f, 0x73140a1e)
        for (i in 1 until l.size) { val f = l[i]; val q = f.tilt + (s(t * .3 + i - 1) - s(i - 1.0)) * .07f; p.color = f.color; c.drawPath(Path().apply { moveTo(-w * .2f, h * (f.y + q * .3f)); lineTo(w * 1.2f, h * (f.y - q * .3f)); lineTo(w * 1.2f, h * 1.3f); lineTo(-w * .2f, h * 1.3f); close() }, p) } }

    private fun city(c: Canvas, w: Float, h: Float, dark: Boolean, t: Double) {
        if (dark) { blobs(c, w, h, hex("#0b1030"), DUSK, 0.0); stars(c, w, h, t, 90) } else hills(c, w, h, NOON, Sun(.75f, .2f, .05f, "#fffbe8", 0xb3fffadc.toInt()), emptyList(), t)
        val r = Rnd(7); val p = Paint()
        (if (dark) TOWERS_D else TOWERS_L).forEachIndexed { l, (col, y) -> var x = -10f; while (x < w) { val bw = w * (.06f + r.next() * .09f); val top = h * (y + r.next() * .1f - .05f); p.color = col; c.drawRect(x, top, x + bw + 1, h, p)
            if (l > 0) { var a = top + h * .008f; while (a < h) { var b = x + w * .01f; while (b < x + bw - w * .012f) { val on = r.next(); val q = r.next(); val f = r.next()
                // Now and then someone turns a light on or off.
                if ((on > .72f) != (t > 0 && sin(t * .1 + f * 40) > .985)) { p.color = if (!dark) 0x66ffffff else if (q > .5f) 0xccffd682.toInt() else 0x8ca0cdff.toInt(); c.drawRect(b, a, b + w * .007f, a + h * .005f, p) }; b += w * .018f }; a += h * .013f } }; x += bw } }
    }

    // ---------- the ones that always move ----------
    private fun aurora(c: Canvas, w: Float, h: Float, dark: Boolean, t: Double) {
        hills(c, w, h, if (dark) POLAR_D else POLAR_L, null, emptyList(), t, dark)
        // One strip of light is stretched and faded into all the others.
        val m = Matrix(); val p = Paint(Paint.DITHER_FLAG); val step = max(5f, w / 90)
        (if (dark) VEILS_D else VEILS_L).forEachIndexed { i, (col, y, d) -> val g = LinearGradient(0f, 0f, 0f, 1f, intArrayOf(col and 0xffffff, col, col and 0xffffff), floatArrayOf(0f, .2f, 1f), Shader.TileMode.CLAMP); p.shader = g; var x = -4f
            while (x < w) { val q = x / w.toDouble(); val top = h * (y + s(q * 4 + t * .3 + i * 2) * .06f + s(q * 9 - t * .21 + i) * .025f); val len = h * d * (.7f + .3f * s(q * 13 + t * .5 + i * 3)); val a = (.34f + .22f * s(q * 21 - t * .7 + i)) * if (dark) 1f else .8f
                m.setScale(1f, len); m.postTranslate(0f, top); g.setLocalMatrix(m); p.shader = g; p.alpha = (a * 255).toInt().coerceIn(0, 255); c.drawRect(x, top, x + step, top + len, p); x += step } }
        val o = smooth(); for (q in if (dark) SHORE_D else SHORE_L) { o.shader = LinearGradient(0f, h * (q.base - .08f), 0f, h * (q.base + .2f), q.a, q.b, Shader.TileMode.CLAMP); land(c, w, h, o) { ridge(it, w, h, q.base, q.amp, q.seed) } }
    }
    private fun waves(c: Canvas, w: Float, h: Float, dark: Boolean, t: Double) {
        if (dark) hills(c, w, h, SEA_D, Sun(.3f, .2f, .05f, "#eef2ff", 0x66becdff), emptyList(), t, true) else hills(c, w, h, SEA_L, Sun(.7f, .3f, .06f, "#fff8dc", 0xccfff4cd.toInt()), emptyList(), t)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); (if (dark) WATER_D else WATER_L).forEachIndexed { i, k -> p.color = k; land(c, w, h, p) { val q = it / w.toDouble(); h * (.5f + i * .1f + s(q * (5 + i) + t * (.5 + i * .13) + i * 1.9) * .016f + s(q * 11 - t * .4 + i) * .006f) } }
    }
    private fun snow(c: Canvas, w: Float, h: Float, dark: Boolean, t: Double) {
        hills(c, w, h, if (dark) WINTER_D else WINTER_L, null, if (dark) SNOW_D else SNOW_L, 0.0); val r = Rnd(23); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(130) { val x = r.next(); val y = r.next(); val z = .4f + r.next(); val f = r.next() * 6.0; p.color = white(.45f + z * .35f); c.drawCircle(((x + s(t * .5 * z + f) * .03f + 1) % 1) * w, (((y + t * .035 * z) % 1.04 - .02) * h).toFloat(), w * .0052f * z, p) }
    }

    // ---------- what they are made of ----------
    private val GLOW_L = Sky(0f to "#2b4c8c", .35f to "#7f86c4", .58f to "#f3a7a0", .74f to "#ffd9a8"); private val GLOW_D = Sky(0f to "#060b26", .4f to "#1a2352", .62f to "#43376c", .76f to "#6b4a72")
    private val PEAKS_L = listOf(Hill("#c98aa8", "#a3719f", .60f, .035f, 1.1), Hill("#8a6a9e", "#67548c", .67f, .04f, 1.7), Hill("#4f4a80", "#34366a", .76f, .035f, 2.3), Hill("#262a55", "#13163a", .87f, .03f, 3.1))
    private val PEAKS_D = listOf(Hill("#4a3c6a", "#372f5c", .60f, .035f, 1.1), Hill("#322b56", "#252048", .67f, .04f, 1.7), Hill("#1d1b3e", "#13122e", .76f, .035f, 2.3), Hill("#0d0d24", "#060614", .87f, .03f, 3.1))
    private val FOLDS_L = listOf(Fold("#f2643d", 0f, 0f), Fold("#ffb03a", .12f, .5f), Fold("#f7e2c4", .34f, -.35f), Fold("#2f6f8f", .58f, .42f), Fold("#143c54", .82f, -.3f))
    private val FOLDS_D = listOf(Fold("#5a1f33", 0f, 0f), Fold("#8a4a22", .12f, .5f), Fold("#5b4a63", .34f, -.35f), Fold("#1c4258", .58f, .42f), Fold("#0a1f2e", .82f, -.3f))
    private val DESERT_L = Sky(0f to "#3f9fd8", .45f to "#a9dcee", .62f to "#fbe7c4"); private val DESERT_D = Sky(0f to "#0b1233", .45f to "#2b2f62", .62f to "#7a4a63")
    private val DUNES_L = listOf(Hill("#f0b77c", "#e09a5c", .62f, .02f, .8), Hill("#e08a4a", "#c66a34", .72f, .035f, 1.3), Hill("#b9552b", "#8f3a20", .84f, .03f, 2.0))
    private val DUNES_D = listOf(Hill("#6a4256", "#57344a", .62f, .02f, .8), Hill("#4d2d3e", "#3c2131", .72f, .035f, 1.3), Hill("#2c1722", "#180b12", .84f, .03f, 2.0))
    private val WASH_L = listOf(Blob(.1f, .1f, .5f, "#ff7ab0"), Blob(.95f, .28f, .45f, "#ffb347"), Blob(.15f, .62f, .5f, "#7a4df0"), Blob(.9f, .9f, .55f, "#1fc7b6"))
    private val WASH_D = listOf(Blob(.1f, .1f, .5f, "#8a2a5c"), Blob(.95f, .28f, .45f, "#80481a"), Blob(.15f, .62f, .5f, "#3b2190"), Blob(.9f, .9f, .55f, "#0b5e5c"))
    private val FOREST_L = Sky(0f to "#cfe3dc", .5f to "#eef3e4"); private val FOREST_D = Sky(0f to "#07151c", .5f to "#1d3b41")
    private val TREES_L = listOf(Hill("#a9c9b8", "#8fb7a3", .48f, .03f, 1.4), Hill("#6fa088", "#4d8069", .6f, .035f, 2.1), Hill("#2f6350", "#1d4839", .73f, .035f, 2.9), Hill("#123528", "#071c15", .86f, .03f, 3.7))
    private val TREES_D = listOf(Hill("#1f4442", "#183836", .48f, .03f, 1.4), Hill("#143230", "#0e2624", .6f, .035f, 2.1), Hill("#0a1f1c", "#061512", .73f, .035f, 2.9), Hill("#04100d", "#020806", .86f, .03f, 3.7))
    private val DUSK = listOf(Blob(.2f, .75f, .5f, "#5a2a8c"), Blob(.9f, .62f, .42f, "#c2406e"), Blob(.5f, .1f, .5f, "#142a6b")); private val NOON = Sky(0f to "#6fb4ea", .6f to "#d9ecf7", .8f to "#fdeed8")
    private val TOWERS_L = listOf(hex("#b9cfe0") to .66f, hex("#8fabc4") to .74f, hex("#5f7f9e") to .83f); private val TOWERS_D = listOf(hex("#2a2352") to .66f, hex("#171437") to .74f, hex("#0a0a1f") to .83f)
    private val POLAR_L = Sky(0f to "#bcd9f5", .55f to "#f3e4f4", 1f to "#ffe9d6"); private val POLAR_D = Sky(0f to "#050a24", .6f to "#0d2a48", 1f to "#0b1a2e")
    private val VEILS_L = listOf(Triple(hex("#6ed6be"), .2f, .5f), Triple(hex("#ffaabe"), .12f, .42f), Triple(hex("#96a0ff"), .3f, .36f)); private val VEILS_D = listOf(Triple(hex("#4af0b0"), .2f, .5f), Triple(hex("#40aaff"), .12f, .42f), Triple(hex("#b060ff"), .3f, .36f))
    private val SHORE_L = listOf(Hill("#8fa6c8", "#7088ae", .82f, .03f, 1.6), Hill("#566f96", "#3f5478", .9f, .025f, 2.7)); private val SHORE_D = listOf(Hill("#0c2036", "#071425", .82f, .03f, 1.6), Hill("#050d1a", "#03080f", .9f, .025f, 2.7))
    private val SEA_L = Sky(0f to "#8fd0f0", .45f to "#fdf0d8"); private val SEA_D = Sky(0f to "#0a1236", .5f to "#2b3a78")
    private val WATER_L = listOf("#7cc7dc", "#4fadca", "#2f8fb5", "#1e7199", "#145578").map { hex(it) }; private val WATER_D = listOf("#31489a", "#25397f", "#1a2a64", "#111d4a", "#0a1233").map { hex(it) }
    private val WINTER_L = Sky(0f to "#b7cde2", .7f to "#eef4fa"); private val WINTER_D = Sky(0f to "#141d3e", .7f to "#4a5b8c")
    private val SNOW_L = listOf(Hill("#cfdeec", "#bcd0e3", .62f, .03f, 1.2), Hill("#e2ecf5", "#cfdeed", .74f, .03f, 2.2), Hill("#ffffff", "#e4edf6", .87f, .02f, 3.1)); private val SNOW_D = listOf(Hill("#5d6fa0", "#4c5d8e", .62f, .03f, 1.2), Hill("#8090bd", "#6474a4", .74f, .03f, 2.2), Hill("#a9b6d8", "#7e8cb8", .87f, .02f, 3.1))
}
