package io.github.lin8x.fluidlauncher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.roundToInt

/** A color from hue (0 to 360), strength and lightness (0 to 100). */
fun hsl(h: Int, s: Int, l: Int, a: Int = 255): Int {
    val c = (1 - abs(2 * l / 100f - 1)) * s / 100f; val x = c * (1 - abs(h / 60f % 2 - 1)); val m = l / 100f - c / 2
    val (r, g, b) = when ((h % 360) / 60) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
    fun q(v: Float) = ((v + m) * 255).roundToInt().coerceIn(0, 255)
    return (a shl 24) or (q(r) shl 16) or (q(g) shl 8) or q(b)
}
fun hex(s: String): Int = runCatching { s.removePrefix("#").toInt(16) or (255 shl 24) }.getOrDefault(0xff808080.toInt())
fun mix(a: Int, b: Int, k: Float): Int { fun c(s: Int) = ((a shr s and 255) + ((b shr s and 255) - (a shr s and 255)) * k).roundToInt().coerceIn(0, 255)
    return (255 shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0) }
fun lum(c: Int) = ((c shr 16 and 255) * .3f + (c shr 8 and 255) * .59f + (c and 255) * .11f) / 255
fun fade(c: Int, a: Float) = (c and 0xffffff) or ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

object Theme {
    var sysDark by mutableStateOf(false)
    /** The phone's own setting for removing animations. */
    var sysStill by mutableStateOf(false)
    var lowRam = false
    fun read(c: android.content.res.Configuration) { sysDark = c.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES }

    val dark get() = when (Store.str("theme")) { "Dark", "True black" -> true; "Light" -> false; else -> Walls.night ?: sysDark }
    val black get() = Store.str("theme") == "True black"
    val hue get() = if (Store.on("accentAuto")) Walls.hue else Store.int("accentHue")
    val accent get() = hsl(hue, Store.int("accentSat"), if (dark) 62 else 46)
    val still get() = when (Store.str("motion")) { "Off" -> true; "System" -> sysStill; else -> false }
    /** No shadows and no blur. */
    val plain get() = Store.on("perf") || lowRam
    val solid get() = plain || Store.on("lessGlass")
}
