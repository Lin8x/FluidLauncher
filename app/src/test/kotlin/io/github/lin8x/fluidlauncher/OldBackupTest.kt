package io.github.lin8x.fluidlauncher

import io.github.lin8x.fluidlauncher.core.*
import org.junit.Assert.*
import org.junit.Test

/** Made-up layouts in the two formats. */
class OldBackupTest {
    private fun go(c: String) = "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;component=$c;end"
    private var id = 0L
    private fun row(intent: String, container: Long = -100, screen: Long = 0, x: Double = 0.0, y: Double = 0.0, type: Int = 0, title: String = "", w: Double = 1.0, h: Double = 1.0, provider: String = "", key: Long = ++id) =
        OldRow(key, title, intent, container, screen, x, y, w, h, type, provider)
    private val all: (String) -> String? = { it }

    @Test fun `targets`() {
        assertEquals("a.b/a.b.Main", OldBackup.target(row(go("a.b/.Main")))); assertEquals("a.b/c.D", OldBackup.target(row(go("a.b/c.D#2"))))
        assertEquals("s:a.b|new", OldBackup.target(row("#Intent;action=x;package=a.b;S.shortcut_id=new;end", type = 6)))
        assertNull(OldBackup.target(row("#Intent;action=own.ACTION;component=a.b/.X;end", type = 1))); assertNull(OldBackup.target(row("", type = 0)))
    }

    @Test fun `pages, folders, dock and widgets come over`() {
        val f = row("", type = 2, title = "Play", x = 1.0)
        val rows = listOf(row(go("a/.A")), f, row(go("b/.B"), container = f.id, x = 1.0), row(go("c/.C"), container = f.id), row("", type = 4, provider = "w/.W", x = 0.0, y = 2.0, w = 4.0, h = 2.0),
            row(go("d/.D"), screen = 3, x = 2.0, y = 4.0), row(go("e/.E"), container = -101, x = 1.0), row(go("g/.G"), container = -101, x = 0.0), row(go("gone/.X"), title = "Gone", y = 1.0))
        val m = OldBackup.convert(rows, OldLook(5, 6, 4), true) { if (it.startsWith("gone")) null else it }
        assertEquals(2, m.home.pages.size); assertEquals(listOf("Gone"), m.missing); assertEquals(6, m.apps); assertEquals(1, m.folders); assertEquals(1, m.widgets)
        assertEquals(listOf("c/c.C", "b/b.B"), m.home.pages[0].items.first { it.isFolder }.items.map { it.app }); assertEquals(402, m.home.pages[1].items.single().cell)
        assertEquals(listOf("g/g.G", "e/e.E"), m.home.dock.map { it.app }); assertEquals(5 to 6, m.cols to m.rows); assertEquals(4, m.dock)
        assertEquals("sys:0|w/.W", m.home.pages[0].items.first { it.isWidget }.now)
    }

    @Test fun `the other format keeps dock places in the screen number`() {
        val m = OldBackup.convert(listOf(row(go("a/.A"), container = -101, screen = 2), row(go("b/.B"), container = -101, screen = 0)), OldLook(), false, all); assertEquals(listOf("b/b.B", "a/a.A"), m.home.dock.map { it.app })
    }

    @Test fun `drawer folders are found by their number`() {
        val f = row("#Intent;action=x;S.data=FOLDER%3A-204;end", type = 2, title = "Work"); val m = OldBackup.convert(listOf(f, row(go("a/.A"), container = -204)), OldLook(4, 5), true, all); assertEquals(1, m.home.pages[0].items.single().items.size)
    }

    @Test fun `half steps and overlaps find another place`() {
        val m = OldBackup.convert(listOf(row(go("a/.A"), x = .5, y = 0.0), row(go("b/.B"), x = 0.0, y = 0.0), row(go("c/.C"), x = 9.0, y = 9.0)), OldLook(4, 4), true, all)
        assertEquals(3, m.home.pages.sumOf { it.items.size }); assertEquals(3, m.home.pages[0].items.map { it.cell }.toSet().size)
    }

    @Test fun `grid size from settings and from the description`() {
        val p = OldBackup.prefs("""<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name="desktop_grid">6x5 subgrid</string><int name="dock_grid_cols" value="5" /><string name="theme_icon_pack">x:y:pack.name</string></map>""".toByteArray())
        val l = OldBackup.look(p); assertEquals(listOf(5, 6, 5), listOf(l.cols, l.rows, l.dock)); assertEquals("pack.name", l.pack)
        val pb = byteArrayOf(8, 1, 58, 7, 10, 3, '4'.code.toByte(), ','.code.toByte(), '7'.code.toByte(), 16, 5); val i = OldBackup.info(pb); assertEquals(listOf(4, 7, 5), listOf(i.cols, i.rows, i.dock))
        assertEquals(0, OldBackup.info(byteArrayOf(58, 127, 1)).cols); assertTrue(OldBackup.prefs("<!DOCTYPE a [<!ENTITY b 'c'>]><map/>".toByteArray()).isEmpty())
    }
    @Test fun `an empty layout still gives a page`() { assertEquals(1, OldBackup.convert(emptyList(), OldLook(), true, all).home.pages.size) }
}
