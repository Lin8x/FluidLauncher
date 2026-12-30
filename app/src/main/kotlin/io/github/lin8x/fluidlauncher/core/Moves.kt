package io.github.lin8x.fluidlauncher.core

/**
 * Tells an update that is really going on from one a store only prepares. Stores open updates long before they start,
 * nudge them now and then, and leave them half done. A real one keeps moving. Times are in milliseconds.
 */
class Moves(private var p: Float) {
    private val rises = ArrayList<Pair<Long, Float>>()
    /** Takes in how far it is. True while it should show. */
    fun at(now: Long, v: Float): Boolean {
        if (v > p) rises += now to v - p
        p = v; rises.removeAll { now - it.first > WINDOW }
        return rises.size >= 3 && rises.sumOf { it.second.toDouble() } >= .02
    }
    /** How long it may stand still before it's hidden again. The last part, the installing itself, reports little. */
    val quiet get() = if (p < .8f) WINDOW else WINDOW * 6
    companion object { const val WINDOW = 15_000L }
}
