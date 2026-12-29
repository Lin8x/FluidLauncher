package io.github.lin8x.fluidlauncher.core

import java.net.URLDecoder
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** One row of the layout table in another launcher's backup. */
class OldRow(val id: Long, val title: String, val intent: String, val container: Long, val screen: Long, val x: Double, val y: Double, val w: Double, val h: Double, val type: Int, val provider: String)

/** What a backup says about its grid and look. Zero or empty when it doesn't say. */
class OldLook(val cols: Int = 0, val rows: Int = 0, val dock: Int = 0, val pack: String = "")

class Moved(val home: Home, val cols: Int, val rows: Int, val dock: Int, val apps: Int, val folders: Int, val widgets: Int, val missing: List<String>)

/** Reads layouts from .novabackup and .lawnchairbackup files. Unpacking them and reading their tables is in Import.kt. */
object OldBackup {
    /** The settings file inside a backup: a plain list of names and values. */
    fun prefs(xml: ByteArray): Map<String, String> {
        val f = DocumentBuilderFactory.newInstance()
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { f.isExpandEntityReferences = false }
        if (xml.decodeToString().contains("<!DOCTYPE", true)) return emptyMap()
        val root = f.newDocumentBuilder().parse(xml.inputStream()).documentElement ?: return emptyMap(); val out = HashMap<String, String>(); val l = root.childNodes
        for (i in 0 until l.length) { val e = l.item(i) as? org.w3c.dom.Element ?: continue; val n = e.getAttribute("name"); if (n.isNotEmpty()) out[n] = if (e.hasAttribute("value")) e.getAttribute("value") else e.textContent.orEmpty() }
        return out
    }

    private val SIZE = Regex("(\\d{1,2})\\s*[x,]\\s*(\\d{1,2})")

    fun look(p: Map<String, String>): OldLook {
        val g = SIZE.find(p["desktop_grid"].orEmpty()) // rows first
        val cols = g?.groupValues?.get(2)?.toInt() ?: (p["desktop_grid_cols"] ?: p["pref_workspaceColumns"])?.toIntOrNull() ?: 0
        val rows = g?.groupValues?.get(1)?.toInt() ?: (p["desktop_grid_rows"] ?: p["pref_workspaceRows"])?.toIntOrNull() ?: 0
        val dock = (p["dock_grid_cols"] ?: p["pref_hotseatColumns"])?.toIntOrNull() ?: 0
        return OldLook(cols, rows, dock, p["theme_icon_pack"].orEmpty().split(':').getOrNull(2).orEmpty())
    }

    /** The grid from the small description file (info.pb): field 7 holds "columns,rows" and the number of dock places. */
    fun info(pb: ByteArray): OldLook {
        fun fields(b: ByteArray): List<Pair<Int, Any>> {
            val out = ArrayList<Pair<Int, Any>>(); var i = 0
            fun num(): Long { var v = 0L; var s = 0; while (i < b.size && s < 64) { val x = b[i++].toInt(); v = v or ((x and 127).toLong() shl s); if (x >= 0) return v; s += 7 }; return v }
            while (i < b.size) {
                val key = num().toInt(); val f = key ushr 3
                when (key and 7) { 0 -> out += f to num(); 1 -> i += 8; 5 -> i += 4; 2 -> { val n = num(); if (n < 0 || n > b.size - i) return out; out += f to b.copyOfRange(i, i + n.toInt()); i += n.toInt() } else -> return out }
            }
            return out
        }
        val grid = fields(pb).firstOrNull { it.first == 7 && it.second is ByteArray }?.second as? ByteArray ?: return OldLook()
        val l = fields(grid); val m = SIZE.find((l.firstOrNull { it.first == 1 }?.second as? ByteArray)?.decodeToString().orEmpty())
        return OldLook(m?.groupValues?.get(1)?.toInt() ?: 0, m?.groupValues?.get(2)?.toInt() ?: 0, (l.firstOrNull { it.first == 2 }?.second as? Long)?.toInt()?.coerceIn(0, 20) ?: 0)
    }

    /** The app an entry opens, as "package/class", or "s:package|id" for a shortcut. Null when it's neither. */
    fun target(row: OldRow): String? {
        val i = row.intent; if (i.isEmpty()) return null
        val part = { k: String -> Regex("[;#]$k=([^;]*)").find(i)?.groupValues?.get(1)?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) } }
        if (row.type == 6) { val id = part("S\\.shortcut_id") ?: return null; val p = part("package") ?: part("component")?.substringBefore('/') ?: return null; return "s:$p|$id" }
        if (row.type != 0 && row.type != 1) return null
        val c = part("component") ?: return part("package")
        // A launch without the usual action is another launcher's own command, or a shortcut that only it understands.
        if (row.type == 1 && part("action") != "android.intent.action.MAIN") return null
        val pkg = c.substringBefore('/'); val cls = c.substringAfter('/', "").substringBefore('#')
        return if (cls.isEmpty()) pkg else "$pkg/" + if (cls.startsWith(".")) pkg + cls else cls
    }

    /**
     * Turns the rows into pages, folders and a dock. [find] gives the key of an installed app for a [target], or null when it isn't installed.
     * [dockByCell]: one of the two formats keeps the dock position in the column, the other in the screen number.
     */
    fun convert(rows: List<OldRow>, look: OldLook, dockByCell: Boolean, find: (String) -> String?): Moved {
        val desk = rows.filter { it.container == -100L && it.type >= 0 }
        val cols = (if (look.cols > 0) look.cols else desk.maxOfOrNull { ceil(it.x + it.w).toInt() } ?: 0).coerceIn(2, 12)
        val high = (if (look.rows > 0) look.rows else desk.maxOfOrNull { ceil(it.y + it.h).toInt() } ?: 0).coerceIn(2, 14)
        val grid = Grid(cols, high); val missing = LinkedHashSet<String>(); var apps = 0; var folders = 0; var widgets = 0
        fun app(r: OldRow): Item? { val t = target(r) ?: return null; val k = find(t); if (k == null) { missing += r.title.ifEmpty { t.substringBefore('/') }.take(60); return null }; apps++; return Item.app(k) }
        fun item(r: OldRow): Item? = when (r.type) {
            2 -> {
                val drawer = Regex("FOLDER(?:%3A|:)(-?\\d+)").find(r.intent)?.groupValues?.get(1)?.toLongOrNull()
                val inside = rows.filter { it.container == r.id || drawer != null && it.container == drawer }.sortedBy { it.screen * 1000 + it.y * 100 + it.x }.mapNotNull(::app).distinctBy { it.app }
                if (inside.isEmpty()) null else { folders++; Item.folder(r.title.trim().take(60).ifEmpty { "Folder" }, inside) }
            }
            4 -> if ('/' in r.provider) { widgets++; Item(Item.newId("w"), Item.K.WIDGET, w = mutableListOf("sys:0|" + r.provider), wh = r.w.roundToInt().coerceIn(1, cols) to r.h.roundToInt().coerceIn(1, high)) } else null
            else -> app(r)
        }
        val home = Home(ArrayList())
        for ((_, l) in desk.groupBy { it.screen }.toSortedMap()) {
            val page = Page(); val late = ArrayList<Item>(); home.pages += page
            for (r in l.sortedBy { it.y * 100 + it.x }) {
                val x = item(r) ?: continue; val c = floor(r.x).toInt(); val y = floor(r.y).toInt(); val (w, h) = grid.span(x)
                x.cell = y * 100 + c
                // Half steps and things that overlapped in the old grid go to the nearest gap instead.
                val clear = c >= 0 && y >= 0 && c + w <= cols && y + h <= high && page.items.none { o -> val (a, b) = grid.span(o); val oc = o.cell!! % 100; val or = o.cell!! / 100; c < oc + a && oc < c + w && y < or + b && or < y + h }
                if (clear) page.items += x else { x.cell = null; late += x }
            }
            for (x in late) grid.putNext(home, x, home.pages.indexOf(page))
        }
        home.pages.removeAll { it.items.isEmpty() }; if (home.pages.isEmpty()) home.pages += Page()
        val dock = rows.filter { it.container == -101L }.sortedBy { if (dockByCell) it.screen * 100 + it.x else it.screen.toDouble() }.mapNotNull { r -> item(r)?.takeIf { !it.isWidget } }
        home.dock += dock.take(14)
        return Moved(home, cols, high, look.dock.takeIf { it in 2..14 } ?: home.dock.size.coerceIn(2, 14), apps, folders, widgets, missing.toList())
    }
}
