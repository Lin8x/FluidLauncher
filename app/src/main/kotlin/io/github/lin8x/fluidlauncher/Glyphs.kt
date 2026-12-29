package io.github.lin8x.fluidlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import java.util.concurrent.ConcurrentHashMap

/** A path in SVG notation as something Android can draw. */
fun pathOf(d: String): Path = PathParser().parsePathString(d).toPath().asAndroidPath()

/** The line drawings used on buttons and rows: assets/glyphs.txt, on a 24 by 24 grid. */
object Glyphs {
    private var data: Map<String, String> = emptyMap()
    private val paths = ConcurrentHashMap<String, Path>()

    fun load(c: Context) {
        data = c.assets.open("glyphs.txt").bufferedReader().useLines { l -> l.filter { !it.startsWith("#") && '\t' in it }.associate { it.substringBefore('\t') to it.substringAfter('\t') } }
    }
    val names get() = data.keys.sorted()
    fun path(name: String): Path = paths.getOrPut(name) { data[name]?.let { runCatching { pathOf(it) }.getOrNull() } ?: Path() }

    fun draw(c: Canvas, name: String, x: Float, y: Float, size: Float, color: Int, stroke: Float = 2f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = stroke; this.color = color }
        c.save(); c.translate(x, y); c.scale(size / 24, size / 24); c.drawPath(path(name), p); c.restore()
    }
}
