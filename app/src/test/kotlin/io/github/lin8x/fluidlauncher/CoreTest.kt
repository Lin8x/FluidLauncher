package io.github.lin8x.fluidlauncher

import io.github.lin8x.fluidlauncher.core.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private val defaults: Get = { DEFAULTS.getValue(it) }

    @Test fun `every setting has a value that is one of its own choices`() {
        assertTrue(ROWS.size > 180)
        for ((id, r) in ROWS) assertEquals(id, r.def, clean(id, r.def))
        assertEquals(ROWS.size, SECTIONS.flatMap { it.rows }.count { it.stored })
        for (r in ROWS.values) r.on?.invoke(defaults)
    }

    @Test fun `ready-made styles only use settings that exist`() {
        for (s in STYLES) { for ((k, v) in s.set) assertEquals("${s.name} $k", v, clean(k, v)); for ((k, a) in s.anim) assertTrue(a.style!! in CAT.getValue(k).styles) }
        for (p in PRESETS) for ((k, a) in p.anim) assertTrue(a.style!! in CAT.getValue(k).styles)
    }

    @Test fun `values from other versions are repaired or dropped`() {
        assertEquals(50, clean("radius", 900)); assertNull(clean("radius", "big")); assertNull(clean("shape", "Blob")); assertNull(clean("wA", "red"))
        assertEquals("Open Maps", clean("gUp", "Open Maps")); assertNull(clean("nothing", 1))
    }

    @Test fun `settings search finds names, other words and animations`() {
        assertTrue(findSettings("squircle").any { it.row == "shape" })
        assertTrue(findSettings("cube").any { it.page == "anim:page" })
        assertTrue(findSettings("").isEmpty())
    }

    @Test fun `shapes are closed paths inside their box`() {
        for ((n, p) in SHAPES) { assertTrue(n, p.startsWith("M") && p.endsWith("Z")); assertFalse(n, "NaN" in p) }
        assertTrue(shapePath(defaults).startsWith("M31.28 0H68.72C"))
        assertEquals("M0 0H100C100 0 100 0 100 0V100C100 100 100 100 100 100H0C0 100 0 100 0 100V0C0 0 0 0 0 0Z", corners(listOf(0, 0, 0, 0), 60))
    }

    // ---------- springs ----------
    @Test fun `a spring arrives and stops`() {
        val s = Spring(0f); var done = 0; s.go(1f, Motion.move("open", defaults, emptyMap(), false)) { done++ }
        var n = 0; while (s.frame(1 / 60.0) && n < 1000) n++
        assertEquals(1f, s.x, 0f); assertEquals(1, done); assertTrue("$n frames", n in 10..120); assertFalse(s.busy)
    }
    @Test fun `less motion jumps straight there`() { val s = Spring(0f); s.go(1f, Motion.move("open", defaults, emptyMap(), true)); assertEquals(1f, s.x, 0f); assertFalse(s.busy) }
    @Test fun `curves take the same time and hit their ends`() {
        for (c in CURVES.values) { assertEquals(0.0, Motion.bez(c, 0.0), .001); assertEquals(1.0, Motion.bez(c, 1.0), .001) }
        val s = Spring(0f); s.go(5f, Move(false, .4, 1.0, 0.1, CURVES.getValue("Even"))); var t = 0.0; while (s.frame(.01)) t += .01
        assertEquals(.56, t, .03); assertEquals(5f, s.x, 0f)
    }
    @Test fun `speed makes springs shorter`() {
        val a = Motion.move("open", defaults, mapOf("open" to Anim(speed = 200)), false); assertEquals(.23, a.r, .001)
        assertTrue(Motion.settle(.4, 1.0) > Motion.settle(.2, 1.0))
    }

    // ---------- the grid ----------
    private fun app(n: Int, cell: Int? = null) = Item("a$n", Item.K.APP, app = "p/$n", cell = cell)
    private fun wide(n: String, w: Int, h: Int, cell: Int? = null) = Item(n, Item.K.WIDGET, w = mutableListOf("clock"), wh = w to h, cell = cell)

    @Test fun `packing never overlaps and never loses anything`() {
        val g = Grid(4, 6); val l = listOf(wide("w", 2, 2)) + (1..30).map { app(it) } + wide("x", 4, 2); val pages = g.pack(l, false)
        assertEquals(l.size, pages.sumOf { it.size })
        for (p in pages) { val on = HashSet<Int>(); for (c in p) for (y in c.r until c.r + c.h) for (x in c.c until c.c + c.w) { assertTrue(on.add(y * 10 + x)); assertTrue(x < 4 && y < 6) } }
    }
    // ---------- what apps are for ----------
    private fun kind(label: String, pkg: String = "org.example.one", says: String = "", vararg can: Can) = Kinds.of(says, can.toSet(), label, pkg)
    @Test fun `apps land in the group they belong to`() {
        // The three that used to be called utilities: a chat app, a book app and a VPN.
        assertEquals("Social", kind("Birdgram", can = arrayOf(Can.CALLS))); assertEquals("Social", kind("Birdgram", can = arrayOf(Can.CHATS))); assertEquals("Social", kind("Birdgram", "org.birdgram.messenger"))
        assertEquals("Books and news", kind("Moonleaf", can = arrayOf(Can.BOOKS))); assertEquals("Books and news", kind("My Books")); assertEquals("Books and news", kind("Leaf Reader"))
        assertEquals("IT tools", kind("Safe Tunnel")); assertEquals("IT tools", kind("Hideaway", says = "Productivity", can = arrayOf(Can.VPN))); assertEquals("IT tools", kind("FluidNettest")); assertEquals("IT tools", kind("Pocket SSH"))
        assertEquals("Utilities", kind("Sums", can = arrayOf(Can.SUMS))); assertEquals("Utilities", kind("Calculator")); assertEquals("Utilities", kind("Swift Web", can = arrayOf(Can.BROWSES, Can.VPN)))
        assertEquals("Productivity", kind("Sheets", "com.example.apps.sheets")); assertEquals("Travel", kind("Easy Booking")); assertEquals("Utilities", kind("Big Store", can = arrayOf(Can.INSTALLS))); assertEquals("Shopping", kind("Big Store")); assertEquals("Finance", kind("North Bank", can = arrayOf(Can.CHATS))); assertEquals("Games", kind("Anything", says = "Games", can = arrayOf(Can.CALLS)))
    }
    @Test fun `an app that gives no hint stays without a group`() {
        for (l in listOf("Orbit", "Feather", "Ready", "Payload", "Trainer", "Rooted", "Shipping")) assertEquals(l, "", kind(l))
        assertEquals("Productivity", kind("Orbit", says = "Productivity")); assertEquals("IT tools", Kinds.short("IT tools")); assertEquals("Photos", Kinds.short("Photos and video"))
    }

    // ---------- tidying up ----------
    private val kinds = listOf("Games", "Travel", "Finance", "Utilities", "Social and more")
    private fun facts() = TidyFacts({ k -> k.substringAfter('/').toIntOrNull()?.let { kinds[it % 5] }.orEmpty() }, { k -> (k.substringAfter('/').toIntOrNull() ?: 0) * 37 % 41 / 41f }, { it.name + it.app }, { k -> k.length * 40f }, { it.substringBefore(' ') })
    /** Four pages with widgets, folders and gaps, one of them nearly empty. */
    private fun messy(g: Grid): List<List<Cell>> { var n = 0
        fun some(c: Int) = (0 until c).map { app(n++) }
        fun fold(c: Int) = Item("f${n++}", Item.K.FOLDER, name = "Games", items = some(c).toMutableList())
        val l = listOf(listOf(wide("w1", 2, 2)) + some(9), some(6) + fold(4) + wide("w2", 4, 2) + some(3), some(12) + fold(3).also { it.big = true }, some(2)); return l.flatMap { p -> p.forEachIndexed { i, x -> if (i % 3 == 0 && !x.isWidget) x.cell = (g.rows - 1 - i / 3) * 100 + (i * 7) % g.cols }; g.pack(p, true) } }
    private fun ids(l: List<Item>) = l.flatMap { if (it.isFolder) it.items.map { x -> x.app } else listOf(it.app.ifEmpty { it.id }) }.sorted()

    /** Everything that can be ticked together. */
    private val WAYS = (0 until 64).map { n -> TIDY_DO.filterIndexed { i, _ -> n shr i and 1 == 1 }.map { it.way } }
    @Test fun `ticking two ways sorts by both`() {
        val g = Grid(4, 6); val now = g.pack((0..19).map { app(it) }, true); val f = facts(); fun of(vararg w: String) = Tidy(g, f, TidyWish(5, w.toList())).plan(now, emptyList()).pages.flatten().sortedBy { it.r * 100 + it.c }.map { it.item.app }
        val both = of("By type", "A to Z"); val runs = both.map { f.cat(it) }.let { l -> l.filterIndexed { i, c -> i == 0 || l[i - 1] != c } }; assertEquals("each kind is together", runs.toSet().size, runs.size)
        for (l in both.groupBy { f.cat(it) }.values) assertEquals("and in order of name", l.sorted(), l)
        val name = of("A to Z"); assertEquals(name.sorted(), name)
    }

    @Test fun `tidying up never loses anything and never overlaps`() {
        val twice = LinkedHashMap<String, Int>()
        for (g in listOf(Grid(4, 6), Grid(3, 4), Grid(8, 5))) for (free in listOf(true, false)) for (keep in listOf(true, false)) for (gather in listOf("Automatic", "Bottom")) for (style in if (gather == "Bottom") WAYS.filter { it.size < 2 } else WAYS) for (level in 1..5) {
            val now = messy(g); val dock = (100..103).map { app(it) }; val all = ids(now.flatten().map { it.item } + dock); val say = "$style $level ${g.cols}x${g.rows} free $free keep $keep $gather"; val was = now.map { p -> p.map { listOf(it.item.id, it.c, it.r, it.item.items.size) } }
            val p = Tidy(g, facts(), TidyWish(level, style, gather, keep, keep, keep, true, free)).plan(now, dock)
            assertEquals(say, all, ids(p.pages.flatten().map { it.item } + p.dock)); assertEquals("nothing has changed yet: $say", was, now.map { l -> l.map { listOf(it.item.id, it.c, it.r, it.item.items.size) } })
            val names = p.pages.flatten().map { it.item.id }; assertEquals(say, names.size, names.toSet().size)
            for (l in p.pages) { val on = HashSet<Int>(); for (c in l) for (y in c.r until c.r + c.h) for (x in c.c until c.c + c.w) { assertTrue(say, on.add(y * 100 + x)); assertTrue(say, x < g.cols && y < g.rows) } }
            if (keep) assertEquals(say, dock.map { it.id }, p.dock.map { it.id }); if (style.isNotEmpty() && "Folders" !in style && style != listOf("Calm first page")) assertTrue(say, p.made.isEmpty())
            if (keep && free) for (c in now.flatten().filter { it.item.isWidget }) assertTrue("widgets stay: $say", p.pages.flatten().any { it.item.id == c.item.id && it.c == c.c && it.r == c.r })
            // What was put in order is in order: doing it again at the gentlest step changes nothing.
            if (!free) assertEquals(say, 0, Tidy(g, facts(), TidyWish(1, style, free = false)).plan(p.pages, p.dock).moved)
            if (level > 3) twice[say] = Tidy(g, facts(), TidyWish(level, style, gather, keep, keep, keep, true, free)).plan(p.pages, p.dock).moved
        }
        val again = twice.filterValues { it > 0 }; assertTrue("${again.size} of ${twice.size} aren't tidy yet after tidying up: ${again.entries.take(12)}", again.isEmpty())
    }
    @Test fun `a page gets no more rows of icons than you allow`() {
        val twice = LinkedHashMap<String, Int>()
        for (g in listOf(Grid(4, 6), Grid(3, 4), Grid(8, 5))) for (rows in 1 until g.rows) for (free in listOf(true, false)) for (keep in listOf(true, false)) for (gather in listOf("Automatic", "Bottom")) for (style in WAYS.filter { it.size < 2 }) for (level in 1..5) {
            val now = messy(g); val dock = (100..103).map { app(it) }; val o = TidyWish(level, style, gather, keep, true, keep, true, free, rows); val p = Tidy(g, facts(), o).plan(now, dock); val say = "$rows rows $style $level ${g.cols}x${g.rows} free $free keep $keep $gather"
            assertEquals(say, ids(now.flatten().map { it.item } + dock), ids(p.pages.flatten().map { it.item } + p.dock))
            for (l in p.pages) { val on = HashSet<Int>(); for (c in l) for (y in c.r until c.r + c.h) for (x in c.c until c.c + c.w) { assertTrue(say, on.add(y * 100 + x)); assertTrue(say, x < g.cols && y < g.rows) } }
            if (free) p.pages.forEachIndexed { i, l -> if (i > 0 || !keep) assertTrue("page $i: $say", l.filter { it.w * it.h == 1 }.map { it.r }.distinct().size <= rows) }
            if (level > 3) twice[say] = Tidy(g, facts(), o).plan(p.pages, p.dock).moved
        }
        val again = twice.filterValues { it > 0 }; assertTrue("${again.size} of ${twice.size} aren't tidy yet: ${again.entries.take(12)}", again.isEmpty())
        // Without a limit, or with one that the page can't reach, nothing is different.
        val g = Grid(4, 6); val now = messy(g); fun of(rows: Int): List<List<List<Any>>> { return Tidy(g, facts(), TidyWish(5, listOf("By type"), rows = rows)).plan(now, emptyList()).pages.map { l -> l.map { listOf(it.item.id, it.c, it.r) } } }; assertEquals(of(0), of(6)); assertEquals(of(0), of(14)); assertTrue(of(2).size > of(0).size)
    }

    @Test fun `a page gets no more widgets than you allow, and the bottom gets what is used most`() {
        val twice = LinkedHashMap<String, Int>(); val f = facts()
        for (g in listOf(Grid(4, 6), Grid(8, 5))) for (most in 1..3) for (rows in listOf(0, 2)) for (gather in listOf("Automatic", "Bottom")) for (style in WAYS.filter { it.size < 2 }) for (first in listOf(true, false)) for (level in 1..5) {
            val now = g.pack(listOf(wide("v1", 2, 2), wide("v2", 2, 1), wide("v3", 2, 1), wide("v4", 1, 1)) + (100..105).map { app(it) }, true) + messy(g).drop(1); val o = TidyWish(level, style, gather, false, true, first, true, true, rows, most); val p = Tidy(g, f, o).plan(now, emptyList()); val say = "$most widgets $rows rows $style $level ${g.cols}x${g.rows} $gather first $first"
            assertEquals(say, ids(now.flatten().map { it.item }), ids(p.pages.flatten().map { it.item })); p.pages.forEachIndexed { i, l -> if (i > 0 || !first) assertTrue("page $i: $say", l.count { it.item.isWidget } <= most) }
            for (l in p.pages) { val on = HashSet<Int>(); for (c in l) for (y in c.r until c.r + c.h) for (x in c.c until c.c + c.w) { assertTrue(say, on.add(y * 100 + x)); assertTrue(say, x < g.cols && y < g.rows) } }
            if (level > 3) twice[say] = Tidy(g, f, o).plan(p.pages, p.dock).moved
        }
        val again = twice.filterValues { it > 0 }; assertTrue("${again.size} of ${twice.size} aren't tidy yet: ${again.entries.take(12)}", again.isEmpty())
        val g = Grid(4, 6); val now = g.pack((0..9).map { app(it) }, true); val l = Tidy(g, f, TidyWish(5, listOf("Most used"), "Bottom")).plan(now, emptyList()).pages.single()
        fun use(r: Int): List<Float> { return l.filter { it.r == r }.map { f.use(it.item.app) } }; assertEquals(4, use(5).size); assertEquals(2, use(3).size); for (level in 1..5) for (style in WAYS.filter { it.size < 2 && it != listOf("Folders") && it != listOf("Calm first page") }) { val r = Tidy(g, f, TidyWish(level, style, "Bottom", folders = false)).plan(now, emptyList()).pages.single().groupBy { it.r }.mapValues { it.value.size }; assertEquals("$style $level", mapOf(3 to 2, 4 to 4, 5 to 4), r.toSortedMap()) }
        assertTrue("most used lowest", use(5).min() >= use(4).max() && use(4).min() >= use(3).max())
    }

    @Test fun `a gentle tidy up keeps things where they are`() {
        val g = Grid(4, 6); val now = messy(g)
        fun page(l: List<List<Cell>>) = l.flatMapIndexed { i, p -> p.map { it.item.id to i } }.toMap()
        val was = page(now)
        fun moves(level: Int) = Tidy(g, facts(), TidyWish(level, listOf("By type"))).plan(now, emptyList()).let { p -> val then = page(p.pages); was.keys.count { then[it] != was[it] } }
        val one = Tidy(g, facts(), TidyWish(1, listOf("By type"))).plan(now, emptyList())
        for ((a, b) in now.zip(one.pages)) assertEquals("only gaps keeps the order", a.filter { !it.item.isWidget && !it.item.big }.sortedBy { it.r * 100 + it.c }.map { it.item.id }, b.filter { !it.item.isWidget && !it.item.big }.sortedBy { it.r * 100 + it.c }.map { it.item.id })
        assertEquals(0, moves(1)); assertEquals(0, moves(2)); assertTrue("${moves(3)} then ${moves(5)}", moves(3) <= moves(5))
        // Something tidy stays as it is.
        val tidy = listOf(g.pack((0..7).map { app(it / 4 * 1 + it % 4 * 5) }.distinctBy { it.id }, true).single()); assertFalse(Tidy(g, facts(), TidyWish(1, emptyList())).plan(tidy, emptyList()).any)
    }
    @Test fun `folders are made for apps that belong together`() {
        val g = Grid(4, 6); val now = g.pack((0..19).map { app(it) }, true); val p = Tidy(g, facts(), TidyWish(5, listOf("Folders"))).plan(now, emptyList()); assertTrue(p.made.isNotEmpty())
        for (f in p.pages.flatten().map { it.item }.filter { it.isFolder }) assertEquals(1, f.items.map { facts().cat(it.app) }.toSet().size); assertTrue("a short name", "Social" in p.made || p.made.none { "Social" in it })
        assertTrue(Tidy(g, facts(), TidyWish(5, listOf("Folders"), folders = false)).plan(now, emptyList()).made.isEmpty())
        val top = Tidy(g, facts(), TidyWish(5, listOf("Most used"), keepDock = false)).plan(now, listOf(app(0))); assertEquals("the dock gets the one used most", (0..19).maxByOrNull { facts().use("p/$it") }, top.dock.single().app.drop(2).toInt())
    }
    @Test fun `a new app finds its place`() {
        val g = Grid(3, 2); val cat = facts().cat; val gone = Page(mutableListOf(app(50, 0)), hide = true)
        fun home() = Home(mutableListOf(Page(mutableListOf(app(1, 0), app(2, 102))), Page(mutableListOf(app(3, 1), Item("f", Item.K.FOLDER, items = mutableListOf(app(5), app(10), app(6)), cell = 2))), gone))
        home().let { h -> val x = app(20); assertNull(g.addNew(h, x, "After the last icon", true, cat)); assertEquals(100, x.cell); assertTrue(x in h.pages[1].items) }
        home().let { h -> val x = app(20); g.addNew(h, x, "First free spot", true, cat); assertEquals(1, x.cell); assertTrue(x in h.pages[0].items) }
        home().let { h -> val x = app(20); assertEquals("f", g.addNew(h, x, "A folder that fits", true, cat)?.id); assertNull(g.addNew(h, app(21), "A folder that fits", true, cat)) }
        val h = home(); for (i in 20..23) g.addNew(h, app(i), "After the last icon", true, cat); assertEquals("a full page gets another one", 4, h.pages.size); assertEquals(0, h.pages[3].items.single().cell); assertEquals("a hidden page stays alone", 1, gone.items.size)
        val o = home(); o.pages.forEach { p -> p.items.forEach { it.cell = null } }; val x = app(20); g.addNew(o, x, "First free spot", false, cat); assertNull(x.cell); assertTrue(x in o.pages[0].items)
    }
    @Test fun `gaps stay where they are when icons go anywhere`() {
        val c = Grid(4, 6).pack(listOf(app(1, 503), app(2, 0)), true).single(); assertEquals(5 to 3, c.first { it.item.id == "a1" }.let { it.r to it.c })
    }
    @Test fun `dropping on something moves it to the nearest gap`() {
        val g = Grid(4, 6); val a = app(1, 101); val b = app(2, 0); val l = listOf(a, b)
        assertTrue(g.putFree(l, b, 1, 1)); assertEquals(101, b.cell); assertNotEquals(101, a.cell)
        val one = Grid(2, 2); val full = (0..3).map { app(it, it / 2 * 100 + it % 2) }; val extra = wide("w", 2, 1); val was = full.map { it.cell }
        assertFalse(one.putFree(full + extra, extra, 0, 0)); assertEquals(was, full.map { it.cell })
        val spill = ArrayList<Item>(); assertTrue(one.putFree(full + extra, extra, 0, 0, null, spill)); assertEquals(2, spill.size)
    }
    @Test fun `a full page goes on to the next one`() {
        val g = Grid(2, 2); val h = Home(mutableListOf(Page((0..3).map { app(it, it / 2 * 100 + it % 2) }.toMutableList()))); val x = app(9)
        g.putNext(h, x, 0); assertEquals(2, h.pages.size); assertEquals(0, x.cell)
        val f = Home(mutableListOf(Page((0..8).map { app(it) }.toMutableList()))); g.freeze(f); assertEquals(3, f.pages.size); assertTrue(f.pages.all { p -> p.items.all { it.cell != null } })
    }
    @Test fun `a home screen survives being saved`() {
        val h = Home(mutableListOf(Page(mutableListOf(app(1, 3), Item.folder("Games", listOf(app(2), app(3))), wide("w", 3, 2, 200))), Page(mutableListOf(app(4)), hide = true)), mutableListOf(app(5)))
        val o = Home.of(JSONObject(h.json().toString())); assertEquals(h.json().toString(), o.json().toString())
        assertEquals(5, o.apps().size); assertEquals("Games", o.where("a2")!!.folder!!.name); o.take("a2"); assertNull(o.where("a2"))
        o.keep { it.app != "p/3" }; assertFalse(o.pages[0].items.any { it.isFolder })
    }
    @Test fun `broken home screens still open`() {
        val h = Home.of(JSONObject("""{"pages":[{"items":[{"k":"app"},{"k":"what"},{"k":"app","app":"a","id":"1"},{"k":"app","app":"a","id":"1"},{"k":"folder","items":[]}],"hide":true}],"dock":[{"k":"widget","w":["clock"]}]}"""))
        assertEquals(1, h.pages[0].items.size); assertTrue(h.dock.isEmpty()); assertFalse(h.pages[0].hide)
        assertEquals(1, Home.of(JSONObject()).pages.size)
    }

    // ---------- search ----------
    @Test fun `names match by start, word, middle and typo`() {
        assertEquals(5, score("cam", "Camera", true)); assertEquals(4, score("hall", "Chess Hall", true)); assertEquals(3, score("ess", "Chess", true))
        assertEquals(1, score("camrea", "Camera", true)); assertEquals(0, score("camrea", "Camera", false)); assertEquals(5, score("cafe", "Café", true)); assertEquals(0, score("", "Camera", true))
    }
    @Test fun `sums are worked out and other text is left alone`() {
        assertEquals("48", number(calc("12*4")!!)); assertEquals("0.3", number(calc("0.1+0.2")!!)); assertEquals("14", number(calc("2+3x4")!!)); assertEquals("5", number(calc("10%*50")!!))
        assertEquals("-6", number(calc("(1-4)*2")!!)); for (s in listOf("12", "a+1", "1/0", "2+", "((1+2", "1234-", "")) assertNull(s, calc(s))
    }

    // ---------- PINs ----------
    @Test fun `PINs match only themselves`() {
        val a = Pins.make("4821", 1000); val b = Pins.make("9070", 1000)
        assertEquals(1, Pins.match("4821", a, b, 1000)); assertEquals(2, Pins.match("9070", a, b, 1000)); assertEquals(0, Pins.match("0000", a, b, 1000)); assertEquals(0, Pins.match("4821", null, null, 1000))
        val back = Pins.Hash.of(a.toString())!!; assertEquals(1, Pins.match("4821", back, null, 1000)); assertNull(Pins.Hash.of("nonsense")); assertFalse("482190736154" in Pins.make("482190736154", 1000).toString())
        assertNotEquals(a.toString(), Pins.make("4821", 1000).toString())
    }
    @Test fun `waits grow after five misses`() {
        assertEquals(listOf(0L, 0L, 30_000L, 60_000L, 120_000L, 900_000L), listOf(0, 4, 5, 6, 7, 40).map { Pins.waitMs(it) })
        assertTrue(Pins.easy("1111") && Pins.easy("3456") && Pins.easy("8765")); assertFalse(Pins.easy("4821")); assertFalse(Pins.ok("123")); assertTrue(Pins.ok("123456789012"))
    }

    // ---------- icon fitting ----------
    private val n = Fit.N
    private fun draw(f: (Int, Int) -> Int) = IntArray(n * n) { f(it % n, it / n) }
    private val red = 0xffcc2020.toInt(); private val blue = 0xff2040cc.toInt()

    @Test fun `a drawing on its own tile is taken apart`() {
        val f = Fit.of(draw { x, y -> if (x in 70..110 && y in 60..130) -1 else blue })!!
        assertEquals(Fit.Kind.PLATE, f.kind); assertEquals(blue, f.tile(.5f, .5f)); assertEquals(0, f.art[0] ushr 24); assertEquals(255, f.art[90 * n + 90] ushr 24)
        assertEquals(90.5f, f.ox, 1f); assertTrue(f.scale > 1)
    }
    @Test fun `a see-through picture gets a background it stands out from`() {
        val dark = Fit.of(draw { x, y -> if (x in 80..110 && y in 40..150) red else 0 })!!; assertEquals(Fit.Kind.CUTOUT, dark.kind); assertTrue((dark.flat and 255) > 200)
        val light = Fit.of(draw { x, y -> if (x in 80..110 && y in 40..150) -1 else 0 })!!; assertTrue((light.flat and 255) < 80)
        assertEquals(-1, Fit.of(draw { x, y -> if (x in 80..110 && y in 40..150) red else 0 }, "White")!!.flat)
    }
    @Test fun `a photo fills the shape and nothing gives nothing`() {
        assertEquals(Fit.Kind.PICTURE, Fit.of(draw { x, y -> (255 shl 24) or ((x * 37 xor y * 91) and 255 shl 16) or ((x * y) and 255 shl 8) or (y * 53 and 255) })!!.kind); assertNull(Fit.of(draw { _, _ -> 0 }))
    }
    @Test fun `glass stays readable over anything`() {
        for (tint in listOf(0f, .13f, .5f, 1f)) for (lo in listOf(0f, .3f, .6f, .9f)) for (w in listOf(true, false, null)) {
            val hi = minOf(1f, lo + .3f); val p = Clear.pane(tint, .3f, lo, hi, 4.5f, w); assertTrue(p.alpha in .3f..1f); if (w != null) assertEquals(w, p.white)
            val back = tint * p.alpha + (if (p.white) hi else lo) * (1 - p.alpha); if (p.alpha < 1f) assertTrue("$tint $lo $w", Clear.contrast(if (p.white) 1f else Clear.INK, back) >= 4.49f)
        }
        assertTrue(Clear.pane(1f, .6f, .1f, .2f, 6f, false).alpha < .75f); assertTrue(Clear.contrast(0f, 1f) > 20f)
        val m = Clear.Map(2, 2, floatArrayOf(0f, .2f, .8f, 1f)); assertArrayEquals(floatArrayOf(0f, .2f, .1f), m.of(0f, 0f, 1f, .4f), .001f); assertEquals(1f, m.of(.6f, .6f, .1f, .1f)[2], .001f)
    }

    @Test fun `the widgets page has no overlaps and keeps its order`() {
        val l = listOf("M", "S", "S", "W", "L", "S", "M", "S").map { Item.widget("clock", it) }
        for (cols in listOf(2, 4)) { val c = flow(l, cols); assertEquals(l.map { it.id }, c.map { it.item.id }); val on = HashSet<Int>(); for (x in c) for (i in 0 until x.w) for (j in 0 until x.h) { assertTrue(x.c + i < cols); assertTrue(on.add((x.r + j) * 10 + x.c + i)) } }
        val h = Home(side = l.toMutableList()); val again = Home.of(org.json.JSONObject(h.json().toString())); assertEquals(l.map { it.id to it.size }, again.side!!.map { it.id to it.size }); assertNotNull(again.where(l[2].id)); assertEquals(8, again.widgets().size)
        assertNull("a new home screen has the usual widgets", Home.of(org.json.JSONObject(Home().json().toString())).side)
    }
    @Test fun `fitting icons was a yes or no before`() { assertEquals("Off", clean("tune", false)); assertEquals("Every icon", clean("tune", true)); assertEquals("Only missing", clean("tune", "Only missing")); assertNull(clean("tune", "x")) }
    @Test fun `the list in the app names the city around you`() {
        fun at(lat: Double, lon: Double) = java.io.File("src/main/assets/cities.txt").useLines { Cities.near(it, lat, lon) }
        assertEquals("Paris", at(48.86, 2.34)); assertEquals("Denver", at(39.74, -104.98)); assertEquals("Nairobi", at(-1.29, 36.82)); assertEquals("Suva", at(-18.13, 178.44)); assertNull("the middle of the sea", at(-40.0, -120.0))
        assertEquals("over the date line", "B", Cities.near(sequenceOf("0\t17000\t0\tA", "0\t-17995\t0\tB"), 0.0, 179.95))
    }
    @Test fun `the music widget takes its colors from the cover`() {
        fun of(vararg part: Pair<Long, Int>) = Cover.tones(part.flatMap { (c, n) -> List(n) { c.toInt() } }.toIntArray())
        fun part(c: Int, s: Int) = c.shr(s).and(255)
        fun lum(c: Int) = (part(c, 16) * .3f + part(c, 8) * .59f + part(c, 0) * .11f) / 255
        val red = of(0xffe02020 to 600, 0xffffffff to 400)!!; assertTrue(part(red.first, 16) > 2 * part(red.first, 0))
        val two = of(0xff2060ff to 600, 0xffffc020 to 400)!!; assertTrue("blue first", part(two.first, 0) > part(two.first, 16)); assertTrue("then yellow", part(two.second, 16) > part(two.second, 0))
        val warm = of(0xffd8352a to 580, 0xffffb020 to 420)!!; assertTrue("red, not brown", part(warm.first, 16) > 3 * part(warm.first, 8))
        val grey = of(0xff000000 to 500, 0xffffffff to 500)!!; assertEquals(part(grey.first, 16), part(grey.first, 0))
        assertNull(of(0x00ffffffL to 100)); assertNotNull(of(0xff000000 to 100))
        for (c in listOf(0xffffff00, 0xffffffff, 0xff00ffff, 0xff000000, 0xffff80c0, 0xff80ff80, 0xff101080)) { val t = of(c to 100)!!; for (x in listOf(t.first, t.second)) assertTrue("white reads well on it", Clear.contrast(1f, lum(x)) >= 4.5f) }
    }
    @Test fun `quick page swipes all count`() {
        assertEquals("a flick", 1, Motion.turn(0, 0f, .05f, 2f, 1f)); assertEquals("the same the other way", -1, Motion.turn(0, 0f, -.05f, -2f, 1f))
        assertEquals("a second flick before the first has landed", 2, Motion.turn(1, .7f, .8f, 2f, 1f)); assertEquals(1, Motion.turn(2, 2.3f, 2.2f, -2f, 1f)); assertEquals("back on the way", 1, Motion.turn(2, 1.4f, 1.3f, -2f, 1f))
        assertEquals("let go early", 0, Motion.turn(0, 0f, .3f, .1f, 1f)); assertEquals("let go late", 1, Motion.turn(0, 0f, .6f, 0f, 1f)); assertEquals("no speed known, and the page before was still moving", 3, Motion.turn(2, 1.3f, 2f, 0f, 1f)); assertEquals(0, Motion.turn(1, 1.7f, 1f, 0f, 1f)); assertEquals("held on the way and let go", 1, Motion.turn(2, 1.4f, 1.3f, 0f, 1f)); assertEquals("never two at once", 1, Motion.turn(0, 0f, 1.9f, .3f, 1f))
    }
    @Test fun `an app is found again when its entry has a new name`() {
        val have = setOf("a.b/a.b.New", "a.b/a.b.Other", "a.b/a.b.New@10", "c.d/c.d.Main", "s:a.b|x")
        assertEquals("there already", "c.d/c.d.Main", Heal.to("c.d/c.d.Main", have)); assertEquals("the same name elsewhere", "a.b/a.b.New", Heal.to("a.b/a.b.old.New", have))
        assertEquals("the closest", "a.b/a.b.Other", Heal.to("a.b/a.b.Oth", have)); assertEquals("its own profile", "a.b/a.b.New@10", Heal.to("a.b/a.b.Gone@10", have))
        assertNull("another profile", Heal.to("c.d/c.d.Main@10", have)); assertNull("not on the phone", Heal.to("x.y/x.y.Main", have)); assertNull("a shortcut", Heal.to("s:a.b|gone", have)); assertNull("longer name", Heal.to("a/a.Main", have))
        assertEquals(mapOf("c.d/c.d.Was" to "c.d/c.d.Main"), Heal.moves(listOf("c.d/c.d.Was", "c.d/c.d.Main", "x.y/z"), have))
    }
    @Test fun `a folder keeps its grid or fits its apps`() {
        fun of(n: Int, fits: Boolean, short: Boolean = false) = Folds.of(n, fits, 3, 3, 4, short).let { Triple(it.cols, it.rows, it.pages) }
        for (n in listOf(0, 1, 9)) assertEquals(Triple(3, 3, 1), of(n, false)); assertEquals("the next page", Triple(3, 3, 2), of(10, false)); assertEquals(Triple(3, 2, 2), of(9, false, true))
        assertEquals(Triple(2, 1, 1), of(1, true)); assertEquals(Triple(2, 2, 1), of(4, true)); assertEquals(Triple(3, 2, 1), of(5, true)); assertEquals(Triple(3, 3, 1), of(9, true)); assertEquals(Triple(4, 3, 1), of(12, true)); assertEquals(Triple(4, 5, 2), of(21, true)); assertEquals("wider when it's low", Triple(4, 2, 1), of(8, true, true))
        assertTrue("folderGrid" in FOLD_KEYS && "folderSize" in FOLD_KEYS && "folderTap" !in FOLD_KEYS)
    }
    @Test fun `only updates that keep moving show`() {
        val a = Moves(.1f); assertFalse("one nudge", a.at(0, .15f)); assertFalse("the same again", a.at(1000, .15f)); assertFalse("another a minute later", a.at(60_000, .2f)); assertFalse(a.at(120_000, .3f))
        val b = Moves(0f); b.at(0, .01f); b.at(300, .02f); assertTrue("a real one", b.at(600, .05f)); assertTrue(b.quiet < 20_000); b.at(900, .85f); assertTrue("installing says little", b.quiet > 60_000)
    }
    @Test fun `a style keeps the size of an icon`() {
        // Drawings of different sizes, as in icons made for Android: each stays as it was.
        for (r in listOf(30, 48, 66)) { val p = draw { x, y -> if ((x - 96) * (x - 96) + (y - 96) * (y - 96) < r * r) red else 0 }; val f = Fit.layer(p)!!; assertEquals(Fit.span(p), f.span(), .02f) }
        // One on its own tile keeps its size on that tile.
        val t = Fit.of(draw { x, y -> if (x in 40..151 && y in 40..151 && (x - 96) * (x - 96) + (y - 96) * (y - 96) < 56 * 56) -1 else blue })!!; assertEquals(Fit.Kind.PLATE, t.kind); assertEquals(.58f, t.span(), .04f)
        // A drawing that brings its own full background is taken off it.
        assertTrue(Fit.layer(draw { x, y -> if (x in 60..130 && y in 60..130) -1 else blue })!!.span() < .6f)
    }

    // ---------- backgrounds ----------
    private fun with(vararg p: Pair<String, Any>): Get = { k -> p.toMap()[k] ?: DEFAULTS.getValue(k) }
    private val sun = 432 to 1018; private fun slots(vararg p: Pair<String, Any>, has: Set<String> = emptySet()) = Backs.slots(with(*p), sun) { it in has }

    @Test fun `a background has a light and a dark version, or is always the same`() {
        assertEquals(listOf("Alpenglow|false|false", "Alpenglow|true|false"), slots().map { it.id }); assertEquals(listOf("Waves|false|true", "Waves|true|true"), slots("wallpaper" to "Waves").map { it.id })
        val one = slots("wallOne" to true, "wallL" to "City|D|M", "wallWhen" to "My times"); assertEquals(listOf("City|true|true"), one.map { it.id }); assertEquals("City", Backs.showing(one, 700.0, false, 30).now.name)
        assertEquals("Forest", slots("wallpaper" to "Forest", "wallL" to "bg1.webp|L")[0].name); assertEquals("bg1.webp", slots("wallL" to "bg1.webp|L|M", has = setOf("bg1.webp"))[0].name); assertFalse(slots("wallL" to "Plain|L|M")[0].move)
        assertEquals("Alpenglow", slots("wallpaper" to OWN_PHOTO)[0].name); assertEquals(OWN_PHOTO, slots("wallpaper" to OWN_PHOTO, has = setOf(OWN_PHOTO))[1].name)
    }

    @Test fun `every minute of the day shows the right background`() {
        for ((a, b) in listOf(420 to 1140, 1140 to 420, 0 to 30, 1410 to 0)) { val l = slots("wallWhen" to "My times", "wallFrom" to a, "wallTo" to b)
            for (m in 0 until 1440) { val light = Math.floorMod(m - a, 1440) < Math.floorMod(b - a, 1440); val s = Backs.showing(l, m.toDouble(), light, 0); assertEquals("$a to $b at $m", !light, s.now.night); assertEquals(1f, s.mix) } }
        val l = slots("wallWhen" to "My times"); assertEquals(.5f, Backs.showing(l, 1155.0, false, 30).mix, .001f); assertTrue(Backs.showing(l, 1155.0, false, 30).now.night); assertFalse(Backs.showing(l, 1155.0, false, 30).was.night); assertEquals(1f, Backs.showing(l, 1200.0, false, 30).mix)
        assertTrue(Backs.showing(slots(), 700.0, true, 30).now.night); assertFalse(Backs.showing(slots(), 100.0, false, 30).now.night); assertEquals(432, slots("wallWhen" to "At sunset")[0].from)
        assertTrue(Backs.fits(1430, 20)); assertFalse(Backs.fits(600, 600)); assertFalse(Backs.fits(600, 620)); assertFalse(Backs.fits(620, 600))
    }

    @Test fun `sunrise and sunset are right to a few minutes`() {
        fun near(want: Pair<Int, Int>, got: Pair<Int, Int>?) { assertNotNull(got); assertEquals(want.first.toFloat(), got!!.first.toFloat(), 6f); assertEquals(want.second.toFloat(), got.second.toFloat(), 6f) }
        near(4 * 60 + 43 to 21 * 60 + 21, Backs.sun(51.5, -.1, 172, 60)); near(8 * 60 + 4 to 15 * 60 + 53, Backs.sun(51.5, -.1, 355, 0)); near(7 * 60 + 16 to 16 * 60 + 31, Backs.sun(40.7, -74.0, 355, -300)); near(5 * 60 + 41 to 20 * 60 + 5, Backs.sun(-33.9, 151.2, 355, 660))
        assertNull(Backs.sun(69.6, 18.9, 172, 120)); assertNull(Backs.sun(69.6, 18.9, 355, 60))
    }

    @Test fun `the lock screen has its own wallpaper`() {
        fun lock(vararg o: Pair<String, Any>) = Backs.lock({ k -> o.toMap()[k] ?: DEFAULTS[k]!! }, 400 to 1100) { it == "bg1.webp" }.map { it.id + "|" + it.from }
        assertEquals("left alone", emptyList<String>(), lock()); assertEquals("a photo that is gone", emptyList<String>(), lock("lockL" to "bg2.webp|L")); assertEquals(listOf("bg1.webp|false|false|null"), lock("lockOne" to true, "lockL" to "bg1.webp|L", "wallWhen" to "At sunset"))
        assertEquals("the other half has what the home screen has", listOf("Desert|false|false|400", "City|true|true|1100"), lock("wallpaper" to "Desert", "lockD" to "City|D|M", "wallWhen" to "At sunset")); assertEquals(listOf("Forest|true|false|400", "City|true|false|1100"), lock("wallOne" to true, "wallL" to "Forest|D", "lockD" to "City|D", "wallWhen" to "At sunset"))
    }

    @Test fun `photos fill the screen, fit in whole and stay where they are put`() {
        fun at(f: Placing): Spot { return Backs.spot(900f, 600f, 1000f, 2000f, f) }; var s = at(Placing()); assertEquals(3000f, s.w, .01f); assertEquals(2000f, s.h, .01f); assertTrue(s.full); s = at(Placing(true)); assertEquals(1000f, s.w, .01f); assertEquals(666.67f, s.h, .01f); assertFalse(s.full)
        var f = Backs.move(900f, 600f, 1000f, 2000f, Placing(auto = true), 500f, 300f); assertEquals(.5f, f.x, .001f); assertEquals(0f, f.y); assertFalse(f.auto); f = Backs.move(900f, 600f, 1000f, 2000f, f, 9000f, 0f); assertEquals("the left edge stays covered", 1000f, at(f).x, .01f)
        val cov = at(Placing()).cov; assertEquals(3f, cov, .001f); assertEquals(Placing(), Backs.size(Placing(), cov, cov * 1.02f)); assertEquals(Placing(true), Backs.size(Placing(), cov, .98f)); for (z in listOf(.3f, .6f, 1.5f, 2.5f, 4f, 9f)) assertEquals(z, at(Backs.size(Placing(), cov, z)).z, .001f); assertEquals(9f, at(Backs.size(Placing(), cov, 99f)).z, .001f)
    }

    private fun some(r: java.util.Random) = Placing(r.nextBoolean(), 30f + r.nextInt(300), r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, r.nextInt(4) * 90, r.nextBoolean(), r.nextInt(91) - 45, (.1f + r.nextFloat() * .9f).let { w -> (.1f + r.nextFloat() * .9f).let { h -> Crop(r.nextFloat() * (1 - w), r.nextFloat() * (1 - h), w, h) } })
    @Test fun `a turned, cropped and tilted picture never has an empty corner`() {
        val r = java.util.Random(4)
        repeat(3000) { val iw = 100f + r.nextInt(3000); val ih = 100f + r.nextInt(3000); val w = 300f + r.nextInt(900); val h = 300f + r.nextInt(900); val f = some(r); val s = Backs.spot(iw, ih, w, h, f); val l = Backs.lay(iw, ih, w, h, f); val det = l[0] * l[3] - l[2] * l[1]
            for (cx in listOf(-.5f, .5f)) for (cy in listOf(-.5f, .5f)) { val x = w / 2 + s.x + cx * s.w - l[4]; val y = h / 2 + s.y + cy * s.h - l[5]; val u = (l[3] * x - l[2] * y) / det; val v = (l[0] * y - l[1] * x) / det; assertTrue("$f: $u, $v", u in -.004f..1.004f && v in -.004f..1.004f) }
            assertEquals("not stretched", 1f, kotlin.math.hypot(l[0], l[1]) / iw / (kotlin.math.hypot(l[2], l[3]) / ih), .001f); assertEquals(f.flip, det < 0)
            if (s.full) assertTrue("covers the screen", kotlin.math.abs(s.x) <= (s.w - w) / 2 + .1f && kotlin.math.abs(s.y) <= (s.h - h) / 2 + .1f) }
    }
    @Test fun `turning four times and flipping twice change nothing`() {
        val c = Crop(.1f, .2f, .3f, .4f); fun same(a: Placing, b: Placing) { assertEquals(a.turn, b.turn); assertEquals(a.flip, b.flip); assertEquals(a.tilt, b.tilt); assertEquals(a.crop.x, b.crop.x, .001f); assertEquals(a.crop.y, b.crop.y, .001f); assertEquals(a.crop.w, b.crop.w, .001f) }
        for (flip in listOf(false, true)) { val f = Placing(crop = c, flip = flip, tilt = 7); same(f, Backs.turn(Backs.turn(Backs.turn(Backs.turn(f))))); same(f, Backs.flip(Backs.flip(f))); assertEquals(Crop(.4f, .1f, .4f, .3f).x, Backs.turn(f).crop.x, .001f) }
    }
    @Test fun `cropping keeps its shape and stays inside`() {
        val r = java.util.Random(5)
        repeat(3000) { val ar = .3f + r.nextFloat() * 3; val shape = if (r.nextInt(3) == 0) 0f else .4f + r.nextFloat() * 2; var c = if (shape > 0) Backs.cropTo(some(r).crop, shape, ar) else some(r).crop
            repeat(4) { c = Backs.pull(c, r.nextInt(3) - 1 to r.nextInt(3) - 1, r.nextFloat() * 2 - 1, r.nextFloat() * 2 - 1, shape, ar, .1f); assertTrue("$c", c.x >= -.001f && c.y >= -.001f && c.x + c.w <= 1.001f && c.y + c.h <= 1.001f && c.w > 0 && c.h > 0); if (shape > 0) assertEquals(shape, c.w * ar / c.h, .01f * shape) } }
        val c = Crop(.25f, .25f, .5f, .5f); assertEquals(-1 to -1, Backs.grab(c, 252f, 248f, 1000f, 1000f, 28f)); assertEquals(1 to 0, Backs.grab(c, 745f, 500f, 1000f, 1000f, 28f)); assertEquals(0 to 0, Backs.grab(c, 500f, 500f, 1000f, 1000f, 28f)); assertNull(Backs.grab(c, 50f, 50f, 1000f, 1000f, 28f))
    }
    @Test fun `a new picture is fitted by itself`() {
        val n = Backs.EYE; fun pic(f: (Int, Int) -> Int) = IntArray(n * n) { val v = f(it % n, it / n); v shl 16 or (v shl 8) or v }
        val noise = { x: Int, y: Int -> 60 + (x * 37 + y * 91) * 53 % 180 }; val whole = Crop()
        val same = Backs.auto(listOf(pic(noise)), 1080f, 2400f, 1080f, 2400f); assertEquals(whole, same.crop); assertTrue(same.auto); assertTrue(!same.whole && same.x == 0f && same.y == 0f)
        val bars = Backs.auto(listOf(pic { x, y -> if (y < 12 || y >= n - 12) 4 else noise(x, y) }), 1080f, 2400f, 1080f, 2400f); assertEquals(13f / n, bars.crop.y, .001f); assertEquals((n - 26f) / n, bars.crop.h, .001f); assertEquals(1f, bars.crop.w)
        assertEquals("dark ground is no bar", whole, Backs.auto(listOf(pic { x, y -> if (y >= n - 12) 4 else noise(x, y) }), 1080f, 2400f, 1080f, 2400f).crop); assertEquals("a dark moment is no bar", whole, Backs.auto(listOf(pic { _, _ -> 0 }, pic(noise)), 1080f, 2400f, 1080f, 2400f).crop)
        val side = Backs.auto(listOf(pic { x, y -> if (x > n * 3 / 4) noise(x, y) else 90 }), 1600f, 900f, 1080f, 2400f); assertFalse("it fills around the interesting part", side.whole); assertTrue("${side.x}", side.x < -.4f)
        assertTrue("too much would be lost", Backs.auto(listOf(pic(noise)), 1600f, 900f, 1080f, 2400f).whole); assertTrue(Backs.auto(emptyList(), 10f, 10f, 10f, 10f).auto)
        val k = Backs.TASTE; val t = Backs.tones(IntArray(k * k) { if (it / k < k / 2) 0xff2040c0.toInt() else if (it % k < 20) 0xffe08020.toInt() else 0xfff0f0f0.toInt() }); assertEquals(listOf("#2040c0", "#e08020", "#f0f0f0"), t.list); assertEquals(2, t.pairs.size); assertEquals("#2040c0", t.pairs[0].first)
        assertEquals(listOf("#000000"), Backs.tones(IntArray(k * k)).list)
    }

    @Test fun `older backgrounds keep looking the same`() {
        assertEquals("Desert", clean("wallpaper", "Desert noon")); assertEquals("City", clean("decoyWall", "Night city")); assertEquals(mapOf("wallOne" to true, "wallL" to "Plain|D"), Backs.moved("Black")); assertTrue(Backs.moved("Forest").isEmpty())
        for ((k, v) in Backs.moved("Night city")) assertEquals(v, clean(k, v)); assertNull(clean("wallL", "City")); assertEquals("", clean("wallL", "")); assertNull(clean("wallD", "a|b|L")); assertEquals(1439, clean("wallTo", 5000)); assertNull(clean("wC", "dark"))
        assertTrue(findSettings("video").any { it.row == "wallpaper" }); assertTrue(findSettings("sunset").none { it.label.isEmpty() || it.row.isNotEmpty() && ROWS.getValue(it.row).kind == Kind.KEPT })
    }
}
