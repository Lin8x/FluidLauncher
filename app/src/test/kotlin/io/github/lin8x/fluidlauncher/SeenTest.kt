package io.github.lin8x.fluidlauncher

import io.github.lin8x.fluidlauncher.core.*
import org.junit.Assert.*
import org.junit.Test

class SeenTest {
    private val apps = listOf("Mail" to "a.mail/M", "Maps" to "a.maps/M", "Clock" to "a.clock/C", "Clock" to "b.clock/C", "Mail Plus" to "a.plus/P")

    @Test fun namesFindTheirApps() {
        assertEquals("a.mail/M", SeenPages.match("Mail", "", apps)); assertEquals("a.mail/M", SeenPages.match("", "mail, 3 notifications", apps)); assertEquals("a.plus/P", SeenPages.match("", "Mail Plus, 1 new", apps))
        assertEquals("b.clock/C", SeenPages.match("Clock", "", apps, setOf("a.clock/C"))); assertNull(SeenPages.match("", "Mailbox", apps)); assertNull(SeenPages.match("Page 1 of 2", "", apps))
    }

    /** A 1080 x 2400 screen with [cols] columns, 40 px at the sides, and rows 280 px apart from 200. */
    private fun at(c: Int, r: Int, app: String, cols: Int = 4, inside: List<Seen>? = null): Seen { val w = 1000f / cols; return Seen(app, app, 40 + c * w + 10, 200 + r * 280f, w - 20, 260f, inside = inside) }
    private fun dock(c: Int, app: String) = Seen(app, app, 40 + c * 250f + 10, 2100f, 230f, 200f)
    private fun made(pages: List<List<Seen>>) = SeenPages.rows(pages, 1080f, 2400f).let { (r, l) -> OldBackup.convert(r, l, false) { it.takeIf { k -> k != "gone/G" && k != "?/?" } } }

    @Test fun pagesDockFolderAndWidget() {
        val d = listOf(dock(0, "d/1"), dock(1, "d/2"), dock(2, "d/3"), dock(3, "d/4")); val f = at(3, 0, "", inside = listOf(Seen("x", "x/X", 0f, 0f, 1f, 1f), Seen("y", "y/Y", 0f, 0f, 1f, 1f)))
        val wide = Seen("Weather", "w/W", 50f, 760f, 980f, 540f, widget = true)
        val m = made(listOf(listOf(at(0, 0, "a/A"), at(1, 0, "b/B"), f, wide, at(2, 5, "c/C")) + d, listOf(at(1, 2, "e/E"), at(2, 2, "gone/G"), Seen("Web page", "", 60f, 200f, 230f, 260f)) + d))
        assertEquals(4, m.cols); assertEquals(listOf("d/1", "d/2", "d/3", "d/4"), m.home.dock.map { it.app }); assertEquals(2, m.home.pages.size); val p = m.home.pages[0].items.associateBy { it.app.ifEmpty { if (it.isFolder) "folder" else "widget" } }
        assertEquals(0, p["a/A"]!!.cell); assertEquals(1, p["b/B"]!!.cell); assertEquals(3, p["folder"]!!.cell); assertEquals(502, p["c/C"]!!.cell); assertEquals(listOf("x/X", "y/Y"), p["folder"]!!.items.map { it.app })
        assertEquals(200, p["widget"]!!.cell); assertEquals(4 to 2, p["widget"]!!.wh); assertEquals(listOf(201), m.home.pages[1].items.map { it.cell }); assertEquals(listOf("gone/G", "Web page").sorted(), m.missing.sorted())
    }

    @Test fun fiveColumnsAndOnePage() {
        val m = made(listOf(listOf(at(0, 0, "a/A", 5), at(1, 0, "b/B", 5), at(4, 3, "c/C", 5)) + Seen("d/1", "d/1", 200f, 2100f, 200f, 200f, dock = true)))
        assertEquals(5, m.cols); assertEquals(listOf(0, 1, 304), m.home.pages[0].items.map { it.cell }.sortedBy { it }); assertEquals(1, m.home.dock.size)
    }

    @Test fun aSinglePageHasItsDockAtTheBottom() {
        val m = made(listOf(listOf(at(0, 0, "a/A"), at(1, 5, "b/B"), dock(0, "d/1"), dock(3, "d/2")))); assertEquals(listOf("d/1", "d/2"), m.home.dock.map { it.app }); assertEquals(2, m.home.pages[0].items.size)
    }

    @Test fun nothingSeen() { val m = made(listOf(emptyList())); assertEquals(0, m.apps); assertEquals(1, m.home.pages.size) }
}
