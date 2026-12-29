package io.github.lin8x.fluidlauncher.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Something seen on another launcher's home screen: where it is in pixels, and what it is.
 * [target] is "package/class" for an app or a widget, and empty for an icon that isn't an installed app.
 */
class Seen(val label: String, val target: String, val x: Float, val y: Float, val w: Float, val h: Float, val dock: Boolean = false, val widget: Boolean = false, val inside: List<Seen>? = null) {
    val cx get() = x + w / 2; val cy get() = y + h / 2
    val sign get() = "$label|$target|${(cx / 12).roundToInt()}|${(cy / 12).roundToInt()}"
}

/** Works out pages, a grid and a dock from what was seen, as the same rows a backup file has. */
object SeenPages {
    private fun plain(s: String) = s.trim().lowercase()

    /** The app a name belongs to. A screen reader's text may go on after the name: "Mail, 3 notifications". */
    fun match(text: String, desc: String, apps: List<Pair<String, String>>, used: Set<String> = emptySet()): String? {
        fun pick(l: List<Pair<String, String>>) = (l.firstOrNull { it.second !in used } ?: l.firstOrNull())?.second
        for (s in listOf(text, desc)) if (s.isNotBlank()) pick(apps.filter { plain(it.first) == plain(s) })?.let { return it }
        val d = plain(desc); val best = apps.filter { val n = plain(it.first); n.isNotEmpty() && d.startsWith(n) && d.getOrNull(n.length)?.let { c -> c == ',' || c == '.' || c == ':' } == true }.maxOfOrNull { it.first.length } ?: return null
        return pick(apps.filter { it.first.length == best && d.startsWith(plain(it.first)) })
    }

    /** Distance between neighbors: the smallest step between centers, divided when it is so wide that places in between must be empty. */
    private fun step(l: List<Float>, least: Float, size: Float): Float? { val s = l.sorted(); var m = Float.MAX_VALUE; for (i in 1 until s.size) { val d = s[i] - s[i - 1]; if (d > least) m = minOf(m, d) }; return if (m == Float.MAX_VALUE) null else m / (m / (max(size, least) * 1.2f)).roundToInt().coerceAtLeast(1) }

    /** [W] and [H] are the size of the screen. Things at the same place on every page are the dock. With a single page, it's the row at the very bottom. */
    fun rows(pages: List<List<Seen>>, W: Float, H: Float): Pair<List<OldRow>, OldLook> {
        val every = if (pages.size > 1) pages.map { p -> p.map { it.sign }.toSet() }.reduce { a, b -> a intersect b } else emptySet()
        val lone = pages.size == 1 && pages[0].none { it.dock }
        fun docked(s: Seen) = !s.widget && (s.dock || s.sign in every && s.cy > H * .6f || lone && s.cy > H * .86f)
        val dock = pages.flatten().filter(::docked).distinctBy { it.sign }.sortedWith(compareBy({ (it.cy / (H * .06f)).roundToInt() }, { it.cx })); val left = pages.map { p -> p.filter { !docked(it) } }
        val icons = left.flatten().filter { !it.widget }; val small = minOf(W, H) * .1f
        val iw = icons.maxOfOrNull { it.w } ?: 0f; val ih = icons.maxOfOrNull { it.h } ?: 0f
        val pw = step(icons.map { it.cx }, small, iw) ?: step(dock.map { it.cx }, small, iw) ?: (W / 4); val ph = step(icons.map { it.cy }, small, ih) ?: (pw * 1.25f)
        // The grid is centered, so an icon in the middle means an odd number of columns.
        fun off(odd: Boolean) = icons.sumOf { i -> val k = (i.cx - W / 2) / pw + if (odd) 0f else .5f; abs(k - k.roundToInt()).toDouble() }
        val odd = icons.isNotEmpty() && off(true) < off(false); var cols = floor(W / pw + .1f).toInt().coerceIn(2, 12); if ((cols % 2 == 1) != odd) cols = max(2, cols - 1)
        val end = dock.minOfOrNull { it.y } ?: (H * .95f); var top = (icons.minOfOrNull { it.cy } ?: (H * .15f)) - ph / 2; while (top - ph >= H * .03f) top -= ph
        val rows = max(floor((end - top) / ph + .15f).toInt(), icons.maxOfOrNull { ((it.cy - top) / ph).toInt() + 1 } ?: 1).coerceIn(2, 14); val start = W / 2 - cols * pw / 2
        val out = ArrayList<OldRow>(); var id = 0L
        fun go(t: String) = "#Intent;action=android.intent.action.MAIN;component=${t.ifEmpty { "?/?" }};end"
        fun put(s: Seen, box: Long, page: Long, x: Double, y: Double, w: Double = 1.0, h: Double = 1.0) {
            val me = ++id; val l = s.inside; if (l != null) { out += OldRow(me, s.label, "", box, page, x, y, w, h, 2, ""); l.forEachIndexed { i, k -> out += OldRow(++id, k.label, go(k.target), me, 0, i.toDouble(), 0.0, 1.0, 1.0, 0, "") } }
            else if (s.widget) out += OldRow(me, s.label, "", box, page, x, y, w, h, 4, s.target) else out += OldRow(me, s.label, go(s.target), box, page, x, y, w, h, 0, "")
        }
        dock.forEachIndexed { i, s -> put(s, -101, i.toLong(), i.toDouble(), 0.0) }
        left.forEachIndexed { p, l -> for (s in l) if (s.widget) { val w = (s.w / pw).roundToInt().coerceIn(1, cols); val h = (s.h / ph).roundToInt().coerceIn(1, rows); put(s, -100, p.toLong(), ((s.x - start) / pw).roundToInt().coerceIn(0, cols - w).toDouble(), ((s.y - top) / ph).roundToInt().coerceIn(0, rows - h).toDouble(), w.toDouble(), h.toDouble()) }
            else put(s, -100, p.toLong(), floor((s.cx - start) / pw).coerceIn(0f, cols - 1f).toDouble(), floor((s.cy - top) / ph).coerceIn(0f, rows - 1f).toDouble()) }
        return out to OldLook(cols, rows, dock.size.coerceAtMost(14))
    }
}
