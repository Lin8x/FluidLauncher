package io.github.lin8x.fluidlauncher.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/** One part of the launcher that moves. r is how long one swing takes in seconds, z the damping (1 has no overshoot). */
class Cat(val id: String, val name: String, val icon: String, val r: Double, val z: Double, val styles: List<String>, val note: String, val loop: Boolean = false, val stagger: Int = -1)

/** What someone changed about one part. Null means "as it came". */
data class Anim(
    val on: Boolean = true, val style: String? = null, val speed: Int = 100, val bounce: Int = 0, val size: Int = 100, val delay: Int = 0,
    val stagger: Int? = null, val order: String? = null, val exact: Boolean = false, val ms: Int? = null, val damp: Int? = null, val curve: List<Double>? = null,
)

class Preset(val name: String, val speed: Int, val bounce: Int, val size: Int, val anim: Map<String, Anim> = emptyMap())

private fun styles(vararg p: Pair<String, String>) = p.associate { it.first to Anim(style = it.second) }

val CATS: List<Cat> = listOf(
    Cat("open", "Opening apps", "arrow-up", 0.46, 0.86, listOf("Zoom from icon", "Slide up", "Circle reveal", "Fade", "Pop", "Flip", "Drop in", "Slide from right"), "How an app grows out of its icon."),
    Cat("close", "Going home", "house", 0.5, 0.78, listOf("Back into icon", "Slide down", "Fade", "Shrink away", "Flip", "Fall"), "Where the app goes when you swipe up."),
    Cat("page", "Swiping pages", "layers", 0.4, 0.96, listOf("Slide", "Cube", "Stack", "Carousel", "Flip", "Zoom", "Windmill", "Tilt", "Accordion", "Fade", "Wave", "Tornado"), "How home pages move past each other."),
    Cat("folder", "Folders", "folder", 0.42, 0.82, listOf("Grow from folder", "Popup window", "Slide up", "Fade", "Unfold", "Fan out"), "Opening and closing a folder."),
    Cat("search", "Search", "search", 0.4, 0.94, listOf("Pull down", "Rise up", "Fade", "Zoom", "Drop"), "Pulling down on the home screen."),
    Cat("library", "All apps", "layout-grid", 0.42, 0.94, listOf("Blur in", "Slide up", "Fade", "Zoom", "Cascade"), "App groups, the app list and the drawer."),
    Cat("menu", "Long-press menus", "list", 0.36, 0.74, listOf("Grow from icon", "Drop down", "Fade", "Swing", "Slide"), "The menu when you hold an icon."),
    Cat("press", "Touching an icon", "hand", 0.26, 0.7, listOf("Dim", "Shrink", "Grow", "Bounce", "Glow", "Tilt", "None"), "What an icon does under your finger."),
    Cat("editfx", "Edit mode", "pencil", 0.26, 1.0, listOf("Breathe", "Float", "Glow", "Raise", "Tilt back", "Still"), "How icons show they are ready to move.", loop = true),
    Cat("reorder", "Moving icons", "grip-vertical", 0.4, 0.82, listOf("Slide", "Ripple", "Hop", "Fade"), "Icons making room for the one you drag."),
    Cat("drag", "Picking up", "mouse-pointer-2", 0.28, 0.7, listOf("Lift", "Lift and tilt", "Swing", "Flat"), "The icon you are holding."),
    Cat("arrive", "Unlocking", "lock-open", 0.62, 0.8, listOf("Fly in", "Rise", "Fade", "Wave", "Rain", "Spin in", "Zoom out", "Shuffle"), "Icons arriving after you unlock.", stagger = 22),
    Cat("applock", "Opening a locked app", "lock", 0.44, 0.95, listOf("Lift away", "Fade", "Zoom through", "Iris", "Slide aside"), "The PIN pad leaving after the right PIN."),
    Cat("widget", "Widgets", "blocks", 0.44, 0.84, listOf("Slide", "Flip", "Fade", "Zoom", "Cube"), "Turning through a stack of widgets."),
    Cat("dock", "Dock", "smartphone", 0.3, 0.72, listOf("Still", "Magnify", "Hop on open", "Lift"), "The bar at the bottom."),
    Cat("dots", "Page dots", "ellipsis", 0.3, 0.86, listOf("Fade", "Stretch", "Worm", "Grow", "Jump"), "The dots that show which page you are on."),
    Cat("badge", "Badges", "bell", 0.34, 0.55, listOf("Pop", "Pulse", "Drop", "Shake", "None"), "A new notification on an icon."),
    Cat("wall", "Wallpaper", "image", 0.6, 0.95, listOf("Zoom", "Slide with pages", "Drift", "Tilt with phone", "Still"), "How the wallpaper reacts to everything else."),
    Cat("remove", "Adding and removing", "trash-2", 0.36, 0.8, listOf("Shrink", "Blur away", "Fall", "Spin", "Burst"), "Icons and widgets coming and going."),
    Cat("sheet", "Panels and sheets", "app-window", 0.44, 0.92, listOf("Slide up", "Fade", "Zoom", "Drop"), "Widget picker, page overview and Quick panel."),
    Cat("nav", "Settings screens", "settings", 0.42, 1.0, listOf("Push", "Fade", "Slide up", "Zoom"), "Moving between settings pages."),
)

val CAT: Map<String, Cat> = CATS.associateBy { it.id }

val PRESETS: List<Preset> = listOf(
    Preset("Fluid", 100, 0, 100),
    Preset("Snappy", 155, -10, 90),
    Preset("Gentle", 70, -15, 85),
    Preset("Bouncy", 95, 32, 125),
    Preset("Cinematic", 48, -8, 130, styles("page" to "Cube", "arrive" to "Fly in", "wall" to "Drift", "folder" to "Unfold")),
    Preset("Playful", 100, 26, 130, styles("page" to "Carousel", "press" to "Bounce", "editfx" to "Float", "arrive" to "Wave", "dock" to "Hop on open", "dots" to "Worm", "remove" to "Burst", "reorder" to "Hop", "folder" to "Fan out")),
    Preset("Crisp", 125, -10, 100, styles("open" to "Zoom from icon", "library" to "Slide up", "folder" to "Popup window", "press" to "Shrink", "dots" to "Stretch", "arrive" to "Rise")),
    Preset("Calm", 110, -30, 40, styles("open" to "Fade", "close" to "Fade", "page" to "Slide", "folder" to "Fade", "search" to "Fade", "arrive" to "Fade", "editfx" to "Still", "wall" to "Still", "menu" to "Fade")),
)

val CURVES: Map<String, List<Double>> = linkedMapOf("Smooth" to listOf(.25, .9, .3, 1.0), "Quick start" to listOf(.05, .8, .1, 1.0), "Slow start" to listOf(.7, 0.0, .9, .6),
    "Even" to listOf(0.0, 0.0, 1.0, 1.0), "Overshoot" to listOf(.3, 1.4, .5, 1.0), "Wind up" to listOf(.5, -.4, .3, 1.2))
val ORDERS = listOf("From the middle", "From the edges", "Top to bottom", "Bottom to top", "All at once", "Random")

/** How one movement should run right now: a spring (r, z) or a curve that always takes the same time. */
class Move(val off: Boolean, val r: Double, val z: Double, val delay: Double = 0.0, val curve: List<Double>? = null, val speed: Double = 1.0) {
    fun calm(least: Double) = Move(off, r, max(z, least), delay, curve, speed)
}

/** Every movement in the launcher goes through here, so the Animations settings can change any of it. */
object Motion {
    /** The page to go to when the finger lets go at [x]. [from] is the page it was on or on its way to, so quick swipes one after another all count.
     * [start] is where the pages were when the finger took them: more than half a screen from there turns the page, even if they were still moving. */
    fun turn(from: Int, start: Float, x: Float, v: Float, s: Float): Int = if (kotlin.math.abs(v) > .55f / s) (if (v > 0) from + 1 else from - 1) else if (kotlin.math.abs(x - start) > .5f) (if (x > start) from + 1 else from - 1) else (x + v * .22f * s).let { kotlin.math.floor(it + .5f).toInt() }.coerceIn(from - 1, from + 1)
    fun move(cat: String, g: Get, anim: Map<String, Anim>, reduced: Boolean): Move {
        val c = CAT.getValue(cat); val o = anim[cat] ?: Anim()
        if (reduced || !o.on) return Move(true, .01, 1.0)
        val quick = if (g("motion") == "Quick") 1.8 else 1.0
        val speed = (g("speed") as Int) / 100.0 * o.speed / 100.0 * quick
        val z = (c.z - (g("bounce") as Int) / 100.0 * .6 - o.bounce / 100.0 * .6).coerceIn(.18, 1.4)
        if (o.exact) return Move(false, (o.ms ?: (c.r * 1000).toInt()) / 1000.0 / speed, (o.damp ?: (c.z * 100).toInt()) / 100.0, o.delay / 1000.0 / speed, null, speed)
        return Move(false, c.r / speed, z, o.delay / 1000.0 / speed, o.curve, speed)
    }

    fun style(cat: String, anim: Map<String, Anim>, reduced: Boolean): String {
        val c = CAT.getValue(cat); val o = anim[cat] ?: Anim()
        if (!o.on || reduced) return when (cat) { "editfx", "wall", "dock" -> "Still"; "press", "badge" -> "None"; "page" -> "Slide"; "drag" -> "Flat"; else -> "Fade" }
        return o.style?.takeIf { it in c.styles } ?: c.styles[0]
    }

    fun size(cat: String, g: Get, anim: Map<String, Anim>): Float = (g("size") as Int) / 100f * (anim[cat]?.size ?: 100) / 100f

    /** The height of a curve at time x, both from 0 to 1. */
    fun bez(c: List<Double>, x: Double): Double {
        fun f(a: Double, b: Double, t: Double) = 3 * a * t * (1 - t) * (1 - t) + 3 * b * t * t * (1 - t) + t * t * t
        var lo = 0.0; var hi = 1.0
        repeat(18) { val m = (lo + hi) / 2; if (f(c[0], c[2], m) < x) lo = m else hi = m }
        return f(c[1], c[3], (lo + hi) / 2)
    }

    /** Where a spring that started at 0 and wants to be at 1 is after t seconds. */
    fun step(t: Double, r: Double, z: Double): Double {
        val w = 2 * PI / r
        if (z < 1) { val wd = w * sqrt(1 - z * z); return 1 - exp(-z * w * t) * (cos(wd * t) + z * w / wd * sin(wd * t)) }
        if (z < 1.001) return 1 - exp(-w * t) * (1 + w * t)
        val s = sqrt(z * z - 1); val a = -w * (z - s); val b = -w * (z + s)
        return 1 + (b * exp(a * t) - a * exp(b * t)) / (a - b)
    }

    /** Seconds until a spring has settled. */
    fun settle(r: Double, z: Double): Double {
        var t = 0.0
        for (i in 1 until 240) { val x = i * r / 24; if (abs(step(x, r, z) - 1) > .003) t = x }
        return t + r / 24
    }

    /** Resistance past an edge. */
    fun rubber(x: Float, dim: Float, c: Float = .55f): Float = (1 - 1 / (abs(x) * c / dim + 1)) * dim * sign(x)
}

/** A number driven by a real spring (or curve). It can be grabbed, thrown and redirected at any time. */
open class Spring(start: Float, private val eps: Float = .001f) {
    open var x: Float = start
    var v = 0f
    var to = start; private set
    var busy = false; protected set
    private var m = Move(true, .01, 1.0)
    private var done: (() -> Unit)? = null
    private var from = start
    private var t = 0.0

    /** Called when it starts to move, so something can call [frame] until it says it's done. */
    open fun wake() {}

    fun set(value: Float) { busy = false; done = null; to = value; v = 0f; x = value }
    /** Moves under the finger. The gesture hands its own speed over on release. */
    fun hold(value: Float) { busy = false; done = null; x = value }

    fun go(target: Float, move: Move, speed: Float? = null, end: (() -> Unit)? = null) {
        to = target; m = move; if (speed != null) v = speed
        done = null; from = x; t = -move.delay
        if (move.off) { set(target); end?.invoke(); return }
        done = end; busy = true; wake()
    }

    /** Moves on by dt seconds. False once it has arrived. */
    open fun frame(dt: Double): Boolean {
        if (!busy) return false
        t += dt; if (t < 0) return true
        val c = m.curve
        if (c != null) {
            val p = (t / (m.r * 1.15)).coerceAtMost(1.0)
            if (p >= 1) return end()
            x = from + (to - from) * Motion.bez(c, p).toFloat()
            return true
        }
        val w = 2 * PI / m.r; val k = w * w; val d = 2 * m.z * w; val n = max(1, ceil(dt / .004).toInt()); val h = dt / n
        var px = x.toDouble(); var pv = v.toDouble()
        repeat(n) { pv += (-k * (px - to) - d * pv) * h; px += pv * h }
        v = pv.toFloat()
        if (abs(px - to) < eps && abs(pv) < eps * 12) return end()
        x = px.toFloat()
        return true
    }

    private fun end(): Boolean { busy = false; v = 0f; x = to; val f = done; done = null; f?.invoke(); return busy }
}
