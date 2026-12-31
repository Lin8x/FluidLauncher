package io.github.lin8x.fluidlauncher.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

/** The five steps of how much may change, each with what it means. */
val TIDY_LEVELS = listOf(
    "Only gaps" to "Closes gaps. Everything stays on its page, in the order it has now.",
    "Light" to "Things also move around on their own page, and an app may join a folder there that suits it.",
    "Balanced" to "Things may also go to a page close by. Apps that belong together find each other, and nearly empty pages are joined.",
    "Thorough" to "Every page after the first is put in order from front to back. Your folders stay, and apps you rarely use may go into them.",
    "Fresh start" to "Everything is placed again, as if you began today. Your folders stay, and so does what you keep under More options.",
)
/** One thing a tidy up can do. [id] is its setting. */
class TidyDo(val id: String, val way: String, val label: String, val help: String = "", val syn: String = "")
/** What can be ticked, in the order it counts. With nothing ticked a tidy up follows the way things are sorted already. */
val TIDY_DO = listOf(
    TidyDo("tidyType", "By type", "Group similar apps together", "Games next to games, music next to music", "category kind"), TidyDo("tidyInto", "Folders", "Put similar apps in folders", syn = "group category"),
    TidyDo("tidyCalm", "Calm first page", "Only favorites on the first page", syn = "calm clean empty"), TidyDo("tidyUse", "Most used", "Most used apps first", syn = "often frequent"),
    TidyDo("tidyColor", "By color", "Sort by color", syn = "colour rainbow hue"), TidyDo("tidyName", "A to Z", "Sort by name", syn = "alphabet letters abc"),
)

/** What someone chose for tidying up. [level] is 1 to 5, and [ways] is what they ticked, as [TidyDo.way]. */
class TidyWish(val level: Int, val ways: List<String>, val gather: String = "Automatic", val keepWidgets: Boolean = false, val keepDock: Boolean = true, val keepFirst: Boolean = false, val folders: Boolean = true, /** Whether gaps may stay on a page. */ val free: Boolean = true, /** The most rows of icons on a page, or 0 for as many as fit. Widgets and large folders come on top. */ val rows: Int = 0, /** The most widgets on a page, or 0 for no limit. */ val widgets: Int = 0)
/** What is known about the apps: what they are for, how much they are used (0 to 1), their color, and names. */
class TidyFacts(val cat: (String) -> String, val use: (String) -> Float, val name: (Item) -> String, val hue: (String) -> Float = { 0f }, val folderName: (String) -> String = { it })

/** A new layout. The items are copies, so nothing has changed yet. [joined] says which item went into which folder. */
class TidyPlan(val pages: List<List<Cell>>, val dock: List<Item>, val moved: Int, val joined: Map<String, String>, val made: List<String>, val before: Int, val after: Int) { val any get() = moved > 0 || made.isNotEmpty() }

/**
 * Works out a tidier home screen. The farther something would have to go, the better the reason it needs, and an app that is used
 * a lot needs a better one still. [level][TidyWish.level] sets how much a page of distance and a habit count.
 */
class Tidy(private val grid: Grid, private val x: TidyFacts, private val o: TidyWish) {
    private val L = o.level.coerceIn(1, 5); private val price = listOf(9f, 9f, .3f, .1f, 0f)[L - 1]; private val habit = listOf(9f, .6f, .5f, .25f, 0f)[L - 1]
    private val cap = grid.cols * grid.rows; private val calm = has("Calm first page"); private val now = o.ways.isEmpty(); private val few = o.rows in 1 until grid.rows; private val wide = o.widgets > 0 && !o.keepWidgets; private val much = if (few) grid.cols * o.rows else cap
    /** How things are sorted. The first counts most. */
    private val keys = listOf("By type", "Most used", "By color", "A to Z").filter { has(it) }; private val sorts = keys.isEmpty() || keys[0] == "By type"
    private fun has(way: String) = way in o.ways
    private val low = o.free && o.gather == "Bottom"
    /** Pages are filled from the bottom up, so what you use most ends up closest to your thumb. */
    private val up = low && L >= 4 && keys.firstOrNull() !in listOf("By color", "A to Z")

    /** One thing on a page: [p] is its page and [o] its place in the order there, [c] and [r] the cell it had. */
    private inner class U(val it: Item, var p: Int, var o: Int, val w: Int, val h: Int, val c: Int, val r: Int) {
        /** The page it is still on, as long as [p] says the same. */
        var home = p
        val size = w * h; val app get() = it.isApp; val folder get() = it.isFolder; val widget get() = it.isWidget; val base get() = p * 5000 + o
        // Asked for over and over while sorting. A folder forgets them when something joins.
        private var g: String? = null; private var u = -1f
        val group: String get() = g ?: (if (app) x.cat(it.app) else if (folder) mainCat(it) else "").also { g = it }
        val use: Float get() { if (u < 0) u = if (app) x.use(it.app) else if (folder) (it.items.maxOfOrNull { a -> x.use(a.app) } ?: 0f) * .9f else 0f; return u }
        fun changed() { g = null; u = -1f }
    }
    private fun copy(i: Item) = Item(i.id, i.k, i.app, i.name, i.items.toMutableList(), i.big, i.w.toMutableList(), i.at, i.size, i.wh, i.cell)
    private fun mainCat(f: Item) = f.items.groupingBy { x.cat(it.app) }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
    /** How well an app suits a folder: how many of its kind are in there, and whether it is named after them. */
    private fun fits(app: String, f: Item): Float {
        val c = x.cat(app); if (c.isEmpty() || f.items.isEmpty()) return 0f
        val share = f.items.count { x.cat(it.app) == c } / f.items.size.toFloat() + if (Kinds.short(c).lowercase() in f.name.lowercase()) .35f else 0f
        return (share * if (c == "Utilities") .7f else 1f).coerceAtMost(1f)
    }

    private var all = ArrayList<U>(); private lateinit var was: List<List<Cell>>
    private fun loose() = all.filter { it.app }
    private fun folds() = all.filter { it.folder }
    private fun on(p: Int) = all.filter { it.p == p }
    private fun room(p: Int) = cap - on(p).sumOf { it.size }

    fun plan(pages: List<List<Cell>>, dock: List<Item>): TidyPlan {
        var r = once(pages, dock); if (L < 4) return r
        // A full page or a new folder can make room for something better, so it goes on until nothing would move any more.
        repeat(5) { val n = Tidy(grid, x, o).once(r.pages, r.dock); if (!n.any) return r; val joined = r.joined + n.joined; r = TidyPlan(n.pages, n.dock, moves(pages, dock, n.pages, n.dock, joined), joined, r.made + n.made, r.before, n.after) }
        return r
    }
    private fun moves(pages: List<List<Cell>>, dock0: List<Item>, out: List<List<Cell>>, dock: List<Item>, joined: Map<String, String>): Int {
        val old = HashMap<String, Triple<Int, Int, Int>>(); pages.forEachIndexed { i, l -> l.forEach { old[it.item.id] = Triple(i, it.c, it.r) } }
        var n = joined.keys.count { it in old } + dock.indices.count { dock[it].id != dock0[it].id }
        out.forEachIndexed { i, l -> l.forEach { c -> val w = old[c.item.id]; if (w != null && w != Triple(i, c.c, c.r)) n++ } }; return n
    }
    private fun once(pages: List<List<Cell>>, dock0: List<Item>): TidyPlan {
        was = pages; val joined = HashMap<String, String>(); val made = ArrayList<String>(); val dock = dock0.map { copy(it) }.toMutableList()
        pages.forEachIndexed { p, l -> l.sortedBy { (if (up) grid.rows - it.r else it.r) * 100 + it.c }.forEachIndexed { i, c -> all += U(copy(c.item), p, i, c.w, c.h, c.c, c.r) } }
        folders(joined, made); if (!o.keepDock && L >= 4) dock(dock)
        var n = max(1, pages.size)
        if ((few || wide) && L < 4) n = split(n)
        if (L == 3 && sorts) gather(n)
        if (L >= 4) n = sequence(n)
        if (L >= 3) join(n)

        var out = ArrayList<List<Cell>>(); var p = 0
        while (p < n) {
            val l = on(p).toMutableList(); var r = place(l); val more = ArrayList<U>()
            // Doesn't fit in that shape: what is last goes on to a page of its own, so nothing is ever cut off.
            while (r == null) { val u = last(l); l.remove(u); more.add(0, u); r = place(l) }
            if (more.isNotEmpty()) { more.forEach { it.p = n }; n++ }
            if (r.isNotEmpty()) out += r; p++
        }
        // Without gaps a page is only an order, and this is what that order looks like.
        if (!o.free) out = ArrayList(out.flatMap { l -> grid.pack(l.sortedBy { it.r * 100 + it.c }.map { it.item }, false) })

        return TidyPlan(out.ifEmpty { listOf(emptyList()) }, dock, moves(pages, dock0, out, dock, joined), joined, made, pages.count { it.isNotEmpty() }, out.size)
    }

    /** An app joins a folder that suits it when it isn't used much and the folder isn't far. Enough others of one kind get a new folder. */
    private fun folders(joined: HashMap<String, String>, made: ArrayList<String>) {
        if (L < 2 || !(has("Folders") || calm && o.ways.size == 1 || now && folds().isNotEmpty())) return
        fun put(u: U, f: Item) { f.items += u.it.also { it.cell = null }; joined[u.it.id] = f.id; all.remove(u) }
        // What you open most stays loose. Apps used the same go by their name here, so it comes out the same every time.
        val most = loose().sortedWith(compareBy({ -it.use }, { it.it.app })).take(if (has("Folders") && L > 3) 4 else 8).toSet()
        for (u in loose()) { if (o.keepFirst && u.p == 0 || L > 3 && u in most) continue
            val (f, s) = folds().map { f -> f to fits(u.it.app, f.it) - abs(f.p - u.p) * price - u.use.pow(3) * habit * 1.4f }.maxByOrNull { it.second } ?: continue
            if (s > .55f) { put(u, f.it); f.changed() }
        }
        if (!o.folders || now && L < 3) return
        val least = if (L < 4) 4 else 3
        val kinds = loose().filter { u -> u !in most && u.group.isNotEmpty() && !(u.p == 0 && (o.keepFirst || L == 3 && now)) }.groupBy { it.group to if (L == 2) it.p else 0 }
        for ((k, l0) in kinds) {
            val l1 = l0.sortedBy { it.base }; val mid = l1[l1.size / 2].p; val l = l1.filter { abs(it.p - mid) * price < .5f }; if (l.size < least) continue
            val at = l.first { it.p == mid }; var id = "f-t" + k.first.filter { it.isLetter() } + mid; while (was.any { q -> q.any { it.item.id == id } } || all.any { it.it.id == id }) id += "x"
            val f = Item(id, Item.K.FOLDER, name = x.folderName(k.first)); all += U(f, at.p, at.o, 1, 1, at.c, at.r); l.sortedByDescending { it.use }.forEach { put(it, f) }; made += f.name
        }
    }

    /** The apps you use most trade places with the ones in the dock. */
    private fun dock(dock: MutableList<Item>) {
        val apps = dock.filter { it.isApp }; val pool = apps.map { Triple(it, x.use(it.app) + habit * .3f, null as U?) } + loose().map { Triple(it.it, it.use, it) }
        val top = pool.sortedByDescending { it.second }.take(apps.size); val come = top.mapNotNull { it.third }; val go = apps.filter { a -> top.none { it.first === a } }
        go.zip(come).forEach { (a, u) -> val i = all.indexOf(u); dock[dock.indexOf(a)] = u.it.also { it.cell = null }; all[i] = U(a, u.p, u.o, 1, 1, u.c, u.r) }
    }

    /** Apps go to a page where more of their kind are, if that is worth the way. */
    private fun gather(n: Int) {
        val kinds = loose().filter { it.group.isNotEmpty() }.groupBy { it.group }.mapValues { (_, l) -> l.groupingBy { it.p }.eachCount() to l.size.toFloat() }
        val go = loose().filter { it.group in kinds && (it.p > 0 || !o.keepFirst) }.mapNotNull { u -> val (on, sum) = kinds.getValue(u.group); fun share(p: Int) = (on[p] ?: 0) / sum
            (0 until n).filter { it != u.p && (it > 0 || !o.keepFirst) }.map { q -> Triple(u, q, share(q) - share(u.p) - abs(q - u.p) * price - u.use * habit * if (u.p > 0) .2f else 1f) }.maxByOrNull { it.third }?.takeIf { it.third > 0 } }
        for ((u, q) in go.sortedByDescending { it.third }) if (room(q) >= 1 && (!few || place(on(q) + u, true) != null)) { u.p = q; u.o += 500 }
    }

    private fun crowded(l: List<U>) = wide && !(o.keepFirst && l.any { it.p == 0 }) && l.count { it.widget } > o.widgets
    /** The last thing there is, so an icon before a widget, unless there are too many widgets. */
    private fun last(l: List<U>) = if (crowded(l)) l.filter { it.widget }.maxByOrNull { it.o }!! else l.sortedWith(compareBy({ -it.size }, { it.o })).last()
    /** A page with too many rows goes on to a new one right after it. Gives back how many pages there are. */
    private fun split(n0: Int): Int {
        var n = n0; var p = 0
        while (p < n) {
            val l = on(p).toMutableList(); val more = ArrayList<U>(); while (place(l, true) == null) { val u = last(l); l.remove(u); more.add(0, u) }
            if (more.isNotEmpty()) { for (u in all) if (u.p > p) { u.p++; u.home++ }; more.forEach { it.p = p + 1 }; n++ }; p++
        }
        return n
    }

    /** Fills the pages again from front to back. Gives back how many there are. */
    private fun sequence(n: Int): Int {
        val first = if (o.keepFirst || L == 4 && !calm) 1 else 0
        // Widgets that are too many go one page on, and from there on again if need be.
        var most = n; if (wide) { var q = 0; while (q < most) { val l = on(q).toMutableList(); while (crowded(l)) { val u = last(l); l.remove(u); u.p = q + 1; u.o -= 1000; most = max(most, q + 2) }; q++ } }
        if (few && first == 1) { val l = on(0).toMutableList(); while (place(l, true) == null) { val u = last(l); l.remove(u); u.p = 1; u.o -= 1000 } }
        val stay = all.filter { it.widget || it.p < first }.toMutableList(); var rest = sorted(all.filter { it !in stay })
        if (calm && first == 0) { val top = rest.filter { it.app }.sortedByDescending { it.use }.take(grid.cols); top.forEach { it.p = 0; it.o = 0 }; stay += top; rest = rest.filter { it !in top } }
        fun left(q: Int) = cap - stay.filter { it.p == q }.sumOf { it.size }
        var p = if (calm) 1 else first; var free = left(p); val here = ArrayList<U>()
        rest.forEachIndexed { i, u -> u.o = 10 + i; while (free < u.size || few && place(stay.filter { it.p == p } + here + u, true) == null) { free = left(++p); here.clear() }; u.p = p; here += u; free -= u.size }
        return max(most, p + 1)
    }

    /** Nearly empty pages are joined with one before. */
    private fun join(n: Int) {
        for (p in n - 1 downTo 1) { val l = on(p); val s = l.sumOf { it.size }; if (s == 0 || s > much * .5f || o.keepWidgets && l.any { it.widget }) continue
            val q = (p - 1 downTo if (o.keepFirst || calm || L == 4) 1 else 0).firstOrNull { q -> room(q) >= s && place(on(q) + l, true) != null } ?: continue
            l.forEach { it.p = q; it.o += 1000 } }
    }

    private fun sorted(l0: List<U>): List<U> {
        val l = l0.sortedBy { it.base }; if (L == 1) return l
        // Something big always gets the top of its page, so it doesn't say which kind comes first.
        var kinds = l.sortedBy { if (it.size > 1) 1 else 0 }.groupBy { it.group }.values.map { k -> k.sortedBy { it.base } }; if (L == 5 || up) kinds = kinds.sortedByDescending { k -> k.sumOf { it.use.toDouble() } / k.size }
        val out = if (keys.isEmpty() || keys == listOf("By type")) kinds.flatMap { k -> if (L > 3) k.sortedByDescending { it.use } else k } else {
            // The first way sorts roughly, and the next ones sort inside of that. The last one is exact.
            val no = HashMap<U, Int>(); kinds.forEachIndexed { i, k -> for (u in k) no[u] = i }
            fun of(k: String, exact: Boolean): Comparator<U> = when (k) {
                "By type" -> compareBy { no[it] }
                "Most used" -> compareBy { if (exact) -it.use else -(it.use * 4).toInt().coerceAtMost(3).toFloat() }
                "By color" -> compareBy { val h = if (it.app) x.hue(it.it.app) else 999f; if (exact) h else (h / 60).toInt().coerceAtMost(9).toFloat() }
                else -> compareBy { x.name(it.it).lowercase().let { n -> if (exact) n else n.take(1) } }
            }
            l.sortedWith(keys.mapIndexed { i, k -> of(k, i == keys.lastIndex) }.reduce { a, b -> a.then(b) }.let { c -> if (L > 3) c.thenBy { x.name(it.it).lowercase() }.thenBy { it.it.id } else c })
        }
        return if (has("Folders") || calm) out.sortedBy { if (it.folder != up) 0 else 1 } else out
    }

    /** At a light touch icons only trade places, and only when that brings similar ones together by more than the way costs. */
    private fun settle(l: List<U>, at: List<Pair<Int, Int>>): List<U> {
        val most = keys.firstOrNull() == "Most used"; if (L !in 2..3 || !sorts && !most) return sorted(l)
        val a = l.sortedBy { it.base }.toMutableList(); val n = a.size; val home = a.withIndex().associate { it.value to it.index }; val cost = if (L == 2) .5f else .24f
        val way = Array(n) { i -> FloatArray(n) { j -> hypot((at[i].first - at[j].first).toFloat(), (at[i].second - at[j].second).toFloat()) } }
        val next = List(n) { i -> (0 until n).filter { way[i][it] == 1f }.map { it to if (at[i].second != at[it].second) .7f else 1f } }
        /** What it is worth to have [u] at [i], while [v] is at [j]. */
        fun worth(u: U, i: Int, v: U, j: Int): Float { val far = way[i][home.getValue(u)] * cost * (.7f + u.use * .6f); if (most) return u.use * (if (low) i + 1 else n - i) * .35f - far
            var s = 0f; if (u.group.isNotEmpty()) for ((k, w) in next[i]) { val b = if (k == j) v else a[k]; if (b !== u && b.group == u.group) s += w }; return s - far }
        repeat(60) {
            var bi = -1; var bj = -1; var best = .05f
            for (i in 0 until n) for (j in i + 1 until n) { val u = a[i]; val v = a[j]; val g = worth(u, j, v, i) + worth(v, i, u, j) - worth(u, i, v, j) - worth(v, j, u, i); if (g > best) { best = g; bi = i; bj = j } }
            if (bi < 0) return a; val t = a[bi]; a[bi] = a[bj]; a[bj] = t
        }
        return a
    }

    /** Gives everything on a page its cell, or null when it doesn't fit. */
    private fun place(l: List<U>, test: Boolean = false): List<Cell>? {
        if (crowded(l)) return null; val used = BooleanArray(cap); val out = ArrayList<Cell>()
        fun free(c: Int, r: Int, w: Int, h: Int) = c >= 0 && r >= 0 && c + w <= grid.cols && r + h <= grid.rows && (r until r + h).all { y -> (c until c + w).none { used[y * grid.cols + it] } }
        fun put(u: U, c: Int, r: Int) { for (y in r until r + u.h) for (i in c until c + u.w) used[y * grid.cols + i] = true; out += Cell(u.it, c, r, u.w, u.h) }
        val (wide, small) = l.partition { it.size > 1 }; val later = ArrayList<U>()
        for (u in wide.filter { it.widget || L < 3 }.sortedBy { it.o }) if ((o.keepWidgets || L < 3) && u.p == u.home && free(u.c, u.r, u.w, u.h)) put(u, u.c, u.r) else later += u
        for (u in later + wide.filter { !it.widget && L >= 3 }) { val k = (0 until cap).firstOrNull { free(it % grid.cols, it / grid.cols, u.w, u.h) } ?: return null; put(u, k % grid.cols, k / grid.cols) }
        val down = low || o.free && o.gather == "Automatic" && calm; var cells = (0 until cap).filter { !used[it] }.map { it % grid.cols to it / grid.cols }
        if (few && !(o.keepFirst && l.any { it.p == 0 })) { val rows = cells.map { it.second }.distinct().let { if (down) it.takeLast(o.rows) else it.take(o.rows) }; cells = cells.filter { it.second in rows } }
        if (cells.size < small.size) return null; if (test) return out
        var from = 0
        if (down) { var r = grid.rows - 1; while (r > 0 && cells.count { it.second >= r } < small.size) r--; from = cells.indexOfFirst { it.second >= r }.coerceAtLeast(0) }
        // At the bottom the lowest rows are full, and what is missing is missing in the top one.
        val pool = cells.drop(from); val spots = if (small.isEmpty()) emptyList() else if (up) pool.sortedBy { -it.second }.take(small.size) else if (down) { val top = pool.count { it.second == pool[0].second }; pool.take(top - (pool.size - small.size)) + pool.drop(top) } else cells.subList(from, from + small.size); settle(small, spots).forEachIndexed { i, u -> put(u, spots[i].first, spots[i].second) }
        return out
    }
}

/** Where a new app goes: "After the last icon", "First free spot" or "A folder that fits". Gives back the folder it went into, or null. */
fun Grid.addNew(home: Home, x: Item, where: String, free: Boolean, cat: (String) -> String): Item? {
    val c = cat(x.app); val open = home.pages.filter { !it.hide }
    if (where == "A folder that fits" && c.isNotEmpty()) open.flatMap { it.items }.filter { it.isFolder && it.items.isNotEmpty() }.maxByOrNull { f -> f.items.count { cat(it.app) == c } / f.items.size.toFloat() }
        ?.takeIf { f -> f.items.count { cat(it.app) == c } * 2 > f.items.size }?.let { it.items += x; return it }
    val gap = where == "First free spot"
    for (p in if (gap) open else open.takeLast(1)) {
        val now = pack(p.items, free); if (now.size > 1 && free) continue
        if (!free) { if (!gap || pack(p.items + x, false).size == now.size) { p.items += x; return null }; continue }
        val used = HashSet<Int>(); for (q in now[0]) for (r in q.r until q.r + q.h) for (i in q.c until q.c + q.w) used += r * cols + i
        val k = (if (gap) 0 else (used.maxOrNull() ?: -1) + 1).let { from -> (from until cols * rows).firstOrNull { it !in used } } ?: continue
        x.cell = k / cols * 100 + k % cols; p.items += x; return null
    }
    if (free) x.cell = 0; home.pages += Page(mutableListOf(x)); return null
}
