package io.github.lin8x.fluidlauncher.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot

/**
 * Something on the home screen: an app, a folder or a widget (or a stack of widgets).
 * [app] is an app's key (see Apps), [w] the widgets of a stack, [cell] is row * 100 + column when icons may be placed anywhere.
 */
class Item(
    val id: String, val k: K, var app: String = "", var name: String = "", val items: MutableList<Item> = ArrayList(), var big: Boolean = false,
    val w: MutableList<String> = ArrayList(), var at: Int = 0, var size: String = "S", var wh: Pair<Int, Int>? = null, var cell: Int? = null,
) {
    enum class K { APP, FOLDER, WIDGET }

    val isApp get() = k == K.APP
    val isFolder get() = k == K.FOLDER
    val isWidget get() = k == K.WIDGET
    /** The widget of a stack that shows. */
    val now get() = w.getOrElse(at) { w.firstOrNull() ?: "" }

    fun json(): JSONObject = JSONObject().put("id", id).put("k", k.name.lowercase()).apply {
        when (k) {
            K.APP -> put("app", app)
            K.FOLDER -> { put("name", name); put("items", JSONArray(items.map { it.json() })); if (big) put("big", true) }
            K.WIDGET -> { put("w", JSONArray(w)); put("at", at); put("size", size); wh?.let { put("wh", JSONArray(listOf(it.first, it.second))) } }
        }
        cell?.let { put("cell", it) }
    }

    companion object {
        private var last = 0L
        /** A new id that isn't used yet. */
        fun newId(prefix: String): String { last = maxOf(last + 1, System.currentTimeMillis()); return "$prefix-$last" }
        fun app(key: String) = Item(newId("h"), K.APP, app = key)
        fun folder(name: String, items: List<Item>) = Item(newId("f"), K.FOLDER, name = name, items = items.toMutableList())
        fun widget(w: String, size: String) = Item(newId("w"), K.WIDGET, w = mutableListOf(w), size = size)

        fun of(o: JSONObject, deep: Boolean = false): Item? {
            val id = o.optString("id").take(80).ifEmpty { newId("x") }
            val cell = if (o.has("cell")) o.optInt("cell", -1).takeIf { it in 0..9999 } else null
            return when (o.optString("k")) {
                "app" -> o.optString("app").takeIf { it.isNotEmpty() && it.length < 600 }?.let { Item(id, K.APP, app = it, cell = cell) }
                "folder" -> if (deep) null else o.optJSONArray("items").list().mapNotNull { of(it, true) }.takeIf { it.isNotEmpty() }
                    ?.let { Item(id, K.FOLDER, name = o.optString("name").take(60), items = it.toMutableList(), big = o.optBoolean("big"), cell = cell) }
                "widget" -> {
                    val w = o.optJSONArray("w")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() && it.length < 600 } }.orEmpty()
                    val wh = o.optJSONArray("wh")?.takeIf { it.length() == 2 }?.let { it.optInt(0, 2).coerceIn(1, 20) to it.optInt(1, 2).coerceIn(1, 20) }
                    if (w.isEmpty()) null else Item(id, K.WIDGET, w = w.toMutableList(), at = o.optInt("at").coerceIn(0, w.size - 1), size = o.optString("size", "S").takeIf { it in listOf("S", "M", "L", "W") } ?: "S", wh = wh, cell = cell)
                }
                else -> null
            }
        }
    }
}

class Page(val items: MutableList<Item> = ArrayList(), var hide: Boolean = false)

/** Every page and the dock. */
class Home(val pages: MutableList<Page> = mutableListOf(Page()), val dock: MutableList<Item> = ArrayList(), var side: MutableList<Item>? = null) {
    /** The widgets page, in reading order. A new home screen gets [usual]. */
    fun sideOr(usual: List<Pair<String, String>>): MutableList<Item> = side ?: usual.map { (w, s) -> Item.widget(w, s) }.toMutableList().also { side = it }

    fun json(): JSONObject = JSONObject()
        .put("pages", JSONArray(pages.map { p -> JSONObject().put("items", JSONArray(p.items.map { it.json() })).apply { if (p.hide) put("hide", true) } }))
        .put("dock", JSONArray(dock.map { it.json() })).apply { side?.let { l -> put("side", JSONArray(l.map { it.json() })) } }

    class Where(val list: MutableList<Item>, val i: Int, val page: Int = -1, val dock: Boolean = false, val folder: Item? = null)

    fun where(id: String): Where? {
        dock.forEachIndexed { i, x -> if (x.id == id) return Where(dock, i, dock = true) }
        pages.forEachIndexed { p, page -> page.items.forEachIndexed { i, x -> if (x.id == id) return Where(page.items, i, p) } }
        side?.let { l -> l.forEachIndexed { i, x -> if (x.id == id) return Where(l, i) } }
        for (x in dock + pages.flatMap { it.items }) x.items.forEachIndexed { j, y -> if (y.id == id) return Where(x.items, j, folder = x) }
        return null
    }

    fun take(id: String): Item? = where(id)?.let { it.list.removeAt(it.i) }

    /** Every widget, also the ones on the widgets page. */
    fun widgets(): List<Item> = (pages.flatMap { it.items } + side.orEmpty()).filter { it.isWidget }

    /** Every app, also the ones in folders. */
    fun apps(): List<Item> = (dock + pages.flatMap { it.items }).flatMap { if (it.isFolder) it.items else listOf(it) }.filter { it.isApp }

    /** Takes away everything that doesn't pass, and folders that end up empty. */
    fun keep(ok: (Item) -> Boolean) {
        for (l in listOf(dock) + pages.map { it.items }) { l.forEach { if (it.isFolder) it.items.removeAll { x -> !ok(x) } }; l.removeAll { !ok(it) || it.isFolder && it.items.isEmpty() } }
    }

    companion object {
        fun of(o: JSONObject): Home {
            val seen = HashSet<String>()
            fun uniq(l: List<Item>): MutableList<Item> = l.filter { x -> x.items.removeAll { !seen.add(it.id) }; seen.add(x.id) }.toMutableList()
            val pages = o.optJSONArray("pages").list().take(200).map { p -> Page(uniq(p.optJSONArray("items").list().mapNotNull { Item.of(it) }), p.optBoolean("hide")) }.toMutableList()
            if (pages.isEmpty()) pages += Page()
            if (pages.all { it.hide }) pages[0].hide = false
            return Home(pages, uniq(o.optJSONArray("dock").list().mapNotNull { Item.of(it) }.filter { !it.isWidget }), if (o.has("side")) uniq(o.optJSONArray("side").list().take(100).mapNotNull { Item.of(it) }.filter { it.isWidget }) else null)
        }
    }
}

fun JSONArray?.list(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

class Cell(val item: Item, val c: Int, val r: Int, val w: Int, val h: Int)

/** Places on the widgets page: each widget goes to the first gap it fits in. Rows are half as high as a small widget. */
fun flow(l: List<Item>, cols: Int): List<Cell> {
    val used = HashSet<Pair<Int, Int>>(); val out = ArrayList<Cell>()
    for (it in l) {
        val w = (if (it.size == "S") 1 else 2).coerceAtMost(cols); val h = when (it.size) { "L" -> 4; "W" -> 1; else -> 2 }; var r = 0
        while (true) { val c = (0..cols - w).firstOrNull { c -> (r until r + h).all { y -> (c until c + w).none { x -> x to y in used } } }; if (c == null) { r++; continue }
            for (y in r until r + h) for (x in c until c + w) used += x to y; out += Cell(it, c, r, w, h); break }
    }
    return out
}

/** The grid of a page, and the rules for what goes where on it. */
class Grid(val cols: Int, val rows: Int) {
    fun span(it: Item): Pair<Int, Int> {
        val s = when {
            it.isWidget -> it.wh ?: when (it.size) { "M" -> 4 to 2; "L" -> 4 to 4; "W" -> 99 to 1; else -> 2 to 2 }
            it.big -> 2 to 2
            else -> 1 to 1
        }
        return s.first.coerceAtMost(cols) to s.second.coerceAtMost(rows)
    }

    private inner class Used { 
        val on = BooleanArray(cols * rows)
        fun free(c: Int, r: Int, w: Int, h: Int): Boolean {
            if (c < 0 || r < 0 || c + w > cols || r + h > rows) return false
            for (y in r until r + h) for (x in c until c + w) if (on[y * cols + x]) return false
            return true
        }
        fun put(c: Int, r: Int, w: Int, h: Int) { for (y in r until minOf(rows, r + h)) for (x in c until minOf(cols, c + w)) on[y * cols + x] = true }
        fun first(w: Int, h: Int): Pair<Int, Int>? { for (r in 0..rows - h) for (c in 0..cols - w) if (free(c, r, w, h)) return c to r; return null }
    }

    /** Packs items into cells in reading order. What doesn't fit goes on to another page, so nothing is ever cut off. */
    fun pack(items: List<Item>, free: Boolean): List<List<Cell>> {
        val pages = ArrayList<List<Cell>>(); var left = items
        do {
            val used = Used(); val out = ArrayList<Cell>(); val rest = ArrayList<Item>(); val later = ArrayList<Item>()
            fun put(it: Item, c: Int, r: Int, w: Int, h: Int) { used.put(c, r, w, h); out += Cell(it, c, r, w, h) }
            for (it in left) {
                val cell = it.cell
                if (free && cell != null && pages.isEmpty()) { val (w, h) = span(it); if (used.free(cell % 100, cell / 100, w, h)) { put(it, cell % 100, cell / 100, w, h); continue } }
                later += it
            }
            var full = false
            for (it in later) {
                if (full) { rest += it; continue }
                val (w, h) = span(it); val at = used.first(w, h)
                if (at == null) { full = true; rest += it } else put(it, at.first, at.second, w, h)
            }
            pages += out; left = rest
        } while (left.isNotEmpty() && pages.size < 60)
        return pages
    }

    private fun cells(x: Item, c: Int, r: Int): List<Int> { val (a, b) = span(x); return (0 until b).flatMap { j -> (0 until a).map { i -> (r + j) * 100 + c + i } } }

    /**
     * Puts an item on a cell and moves whatever was there to the nearest free spot. False when the page is full, and then nothing has moved.
     * With [spill], what finds no spot goes there instead. [base] has the cells from before the drag, so things go back when you move on.
     */
    fun putFree(list: List<Item>, it: Item, col0: Int, row0: Int, base: Map<String, Int?>? = null, spill: MutableList<Item>? = null): Boolean {
        val was = list.map { x -> x to x.cell }
        if (base != null) list.forEach { x -> if (x !== it && x.id in base) x.cell = base[x.id] }
        val (w, h) = span(it); val col = col0.coerceIn(0, cols - w); val row = row0.coerceIn(0, rows - h)
        val mine = cells(it, col, row).toSet(); val used = HashSet(mine); val out = ArrayList<Item>()
        for (x in list) { val c = x.cell; if (x === it || c == null) continue; val l = cells(x, c % 100, c / 100); if (l.any { k -> k in mine }) out += x else used += l }
        val to = ArrayList<Pair<Item, Int>>()
        for (x in out) {
            val (a, b) = span(x); val c0 = x.cell!! % 100; val r0 = x.cell!! / 100; var best: Pair<Int, Int>? = null; var bd = 1e9
            for (r in 0..rows - b) for (c in 0..cols - a) { val d = hypot((c - c0).toDouble(), (r - r0) * 1.1); if (d < bd && cells(x, c, r).none { k -> k in used }) { bd = d; best = c to r } }
            if (best == null) { if (spill == null) { was.forEach { (y, c) -> y.cell = c }; return false }; spill += x; continue }
            used += cells(x, best.first, best.second); to += x to best.second * 100 + best.first
        }
        to.forEach { (x, k) -> x.cell = k }
        it.cell = row * 100 + col
        return true
    }

    /** Puts an item on the first page from [from] on that has room, or on a new page. */
    fun putNext(home: Home, x: Item, from: Int) {
        val (a, b) = span(x); var p = from
        while (true) {
            if (p >= home.pages.size) home.pages += Page()
            val q = home.pages[p++]; if (q.hide) continue
            val used = Used(); q.items.forEach { y -> y.cell?.let { c -> val (w, h) = span(y); used.put(c % 100, c / 100, w, h) } }
            val at = used.first(a, b) ?: continue
            x.cell = at.second * 100 + at.first; q.items += x; return
        }
    }

    /** Fixes every icon to its cell. A page that overflows on this screen becomes real pages first, so nothing jumps. */
    fun freeze(home: Home) {
        val out = ArrayList<Page>()
        for (p in home.pages) for (cells in pack(p.items, true)) out += Page(cells.map { c -> c.item.also { it.cell = c.r * 100 + c.c } }.toMutableList(), p.hide)
        home.pages.clear(); home.pages += out
    }
}
