package io.github.lin8x.fluidlauncher

import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A rectangle in dp. */
data class Box4(val x: Float, val y: Float, val w: Float, val h: Float) {
    val cx get() = x + w / 2; val cy get() = y + h / 2; val right get() = x + w; val bottom get() = y + h
    fun has(px: Float, py: Float, pad: Float = 0f) = px >= x - pad && px < right + pad && py >= y - pad && py < bottom + pad
    fun move(dx: Float, dy: Float) = Box4(x + dx, y + dy, w, h)
}

/** Where everything on the home screen goes, worked out from the size of the window and the settings. All in dp. */
class Geo(val W: Float, val H: Float, inT: Float, val inB: Float, inL: Float, inR: Float, dockCount: Int, edit: Boolean, textScale: Float, private val g: Get = Store.get) {
    private fun i(k: String) = g(k) as Int
    private fun s(k: String) = g(k).toString()
    private fun b(k: String) = g(k) as Boolean
    val short = H < 480; val tiny = H < 340; val big = min(W, H) >= 600; val wide = W >= 700
    val side = s("dockPos").let { it == "Side" || it == "Automatic" && short && W > H }
    val unit = (min(W, H * if (short) 1.15f else 1f) / 390).coerceIn(.78f, if (big) 1.22f else 1.1f)
    val labels = b("labels"); private val lines = i("labelLines"); private val edge = max(inL, inR)
    /** Where the pages start: below the status bar, and while editing also below the Edit and Done buttons. */
    val rest = max(if (tiny) 26f else if (short) 32f else 58 * (H / 844).coerceIn(.72f, 1f), inT + if (short) 4f else 10f) + if (short) 0f else i("padTop").toFloat()
    val raised = max(rest, inT + 52); val top = if (edit) raised else rest
    val full = s("dockStyle") == "Full width"; val hasDock = b("dock")
    val gap = if (full) 0f else inB + max(0f, i("dockLift") * unit - if (inB > 0) 8f else 0f)
    val inset = if (full) 0f else max(i("dockInset") * unit, if (side) 0f else edge)
    private val maxDock = i("dockMax"); val search = s("dockSearch")
    val dRows = if (side || dockCount + (if (edit) 1 else 0) <= ceil(maxDock / i("dockRows").toFloat())) 1 else i("dockRows")
    private val slots = max(1, ceil(maxDock / dRows.toFloat()).toInt()) + if (search != "Off") 1 else 0
    private val dLab = if (b("dockLabels")) 15f * textScale else 0f
    private val want = 60 * unit * i("iconSize") / 100f * if (labels) 1f else 1.12f
    val dockIcon = min(want * i("dockIconSize") / 100f, if (side) H / (slots * 1.25f) - dLab else (W - inset * 2 - 6) / (slots * 1.18f)).coerceAtLeast(16f)
    val dCell = dockIcon + dLab; val dockT = dCell * dRows + i("dockPad") * unit * (1 + (dRows - 1) * .4f)
    /** How much of the bottom (or side) the dock takes. */
    val dock = if (hasDock) dockT + (if (full) inB else gap) + (if (side) inR else 0f) else if (side) 0f else 10 + inB
    val dots = if (s("pageMark") == "Nothing" || s("markPos") == "Top") 6f else if (tiny) 18f else 34 * unit
    val mx = (if (big) W * .06f else W * .04f) * i("margin") / 100f + edge
    val aw = W - mx * 2 - if (side) dock + 8 else 0f; val ah = H - top - (if (side) dots + inB else dock + dots) - i("padBottom")
    val cols = i("cols").takeIf { it > 0 } ?: if (big || side || W > 560) floor(aw / (want * 1.62f)).toInt().coerceIn(4, 9) else 4
    val rows = i("rows").takeIf { it > 0 } ?: floor((ah + top - rest) / (want * if (labels) 1.56f else 1.4f)).toInt().coerceIn(2, if (big) 6 else 7)
    val cw = aw / cols; val ch = max(20f, ah / rows)
    val icon = min(want, min(cw * .86f, max(20f, (ah + top - rest) / rows) * if (labels) (if (lines == 2) .6f else .7f) else .86f)).coerceAtLeast(16f)
    val labelGap = i("labelGap") * unit; val labelSize = icon * .195f * i("labelSize") / 100f * textScale; val labelH = labelSize * 1.28f * lines
    val grid = Grid(cols, rows)

    /** Where an app's picture sits in its cell. */
    private val iconY = if (labels) max(0f, (ch - icon - labelGap - labelH) / 2) else (ch - icon) / 2
    val widgetY = if (labels && b("widgetLabels")) iconY else (ch - icon) / 2
    fun face(it: Item, w: Int, h: Int) = if (it.isWidget || it.big) Box4((cw - icon) / 2, if (it.big) iconY else widgetY, w * cw - (cw - icon), h * ch - ch + icon) else Box4((cw - icon) / 2, iconY, icon, icon)

    // The dock.
    private val n = min(dockCount, maxDock); private val sr = if (search != "Off") 1 else 0
    val per = if (dRows > 1) ceil(maxDock / dRows.toFloat()).toInt() else n; private val across = max(1, min(per, n)) + sr
    private val room = if (side) H - 24 - max(0f, inT - 12) else W - inset * 2
    val len = if (side) room else if (b("dockFit") || big) min(room, across * dockIcon * 1.45f + 24) else room
    val step = (len - 16) / max(across, if (b("dockFit") || big) 1 else min(4, slots)); private val off = (len - step * across) / 2
    val shift = if (search == "Left") 1 else 0; val slotsNow = across; private val rg = (dockT - dCell * dRows) / (dRows + 1)
    val dockBox = if (side) Box4(W - dockT - (if (full) 0f else 12f) - inR, 12f + max(0f, inT - 12), dockT, len) else Box4((W - len) / 2, H - gap - dockT - if (full) inB else 0f, len, dockT)
    /** The picture of the dock's i-th app, inside the dock. */
    fun dockAt(i: Int): Box4 = slot(i % max(1, per) + shift, i / max(1, per))
    fun searchAt() = slot(if (shift == 1) 0 else across - 1, 0)
    private fun slot(i: Int, row: Int): Box4 { val a = off + step * i + (step - dockIcon) / 2; val b = rg + row * (dCell + rg); return if (side) Box4(b, a, dockIcon, dockIcon) else Box4(a, b, dockIcon, dockIcon) }
    val dotsY = if (g("markPos") == "Top") top - 26 - 4 else if (side) H - 38 - inB else if (hasDock) dockBox.y - 8 * unit - 30 else H - dock - 32

    /** Icons across in All apps. */
    val libCols = i("libCols").takeIf { it > 0 } ?: max(4, floor((min(W, 1100f) - 24) / (icon * 1.6f)).toInt())
}

/** A page as it is shown: which page of the layout it comes from, and what is on it. */
class PageV(val src: Int, val over: Int, val cells: List<Cell>)
