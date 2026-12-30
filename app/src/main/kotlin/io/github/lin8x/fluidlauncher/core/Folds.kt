package io.github.lin8x.fluidlauncher.core

import kotlin.math.ceil
import kotlin.math.sqrt

/** How many apps an open folder shows across and down, and on how many pages. */
class Folds(val cols: Int, val rows: Int, n: Int) {
    val per = cols * rows; val pages = ((n + per - 1) / per).coerceAtLeast(1)

    companion object {
        /** Always [cols] by [rows], or with [fits] as large as [n] apps need, up to [most] across. A window that is not [short] has room for more rows. */
        fun of(n: Int, fits: Boolean, cols: Int, rows: Int, most: Int, short: Boolean): Folds {
            if (!fits) return Folds(cols, if (short) rows.coerceAtMost(2) else rows, n)
            val top = if (short) 2 else 5; var c = ceil(sqrt(n.toDouble())).toInt().coerceIn(2, most.coerceAtLeast(2)); while (c < most && c * top < n) c++
            return Folds(c, ((n + c - 1) / c).coerceIn(1, top), n)
        }
    }
}
