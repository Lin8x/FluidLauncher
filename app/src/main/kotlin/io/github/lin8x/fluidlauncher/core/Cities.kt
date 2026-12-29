package io.github.lin8x.fluidlauncher.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/** Names the city around a spot from the list in the app, for phones that can't. Nothing leaves the phone. */
object Cities {
    /** The closest place, where a big city counts as a little closer than a village. Null far from everything. */
    fun near(lines: Sequence<String>, lat: Double, lon: Double): String? {
        var best: String? = null; var least = 60.0; val narrow = cos(Math.toRadians(lat))
        for (l in lines) {
            val a = l.indexOf('\t'); val b = l.indexOf('\t', a + 1); val c = l.indexOf('\t', b + 1); if (a < 0 || b < 0 || c < 0) continue
            val y = (l.substring(0, a).toIntOrNull() ?: continue) / 100.0 - lat; if (y > .7) break; if (y < -.7) continue
            var x = abs((l.substring(a + 1, b).toIntOrNull() ?: continue) / 100.0 - lon); if (x > 180) x = 360 - x
            val km = hypot(y, x * narrow) * 111.2 - (l[b + 1] - '0') * .6
            if (km < least) { least = km; best = l.substring(c + 1) }
        }
        return best
    }
}
