package io.github.lin8x.fluidlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.lin8x.fluidlauncher.*
import io.github.lin8x.fluidlauncher.core.*
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How bright an icon is drawn: below 1 while it is pressed, above 1 while it glows. */
val LocalShine = staticCompositionLocalOf<() -> Float> { { 1f } }

private val sameLook = object : SnapshotMutationPolicy<Look> { override fun equivalent(a: Look, b: Look) = a.key == b.key }

/** An app's icon with everything from the icon settings. The old picture stays until a new one is ready, so nothing flashes. */
@Composable fun AppIcon(app: String, size: Float, m: Modifier = Modifier, plain: Boolean = false, shadow: Boolean = true) {
    val look by remember(app, plain) { derivedStateOf(sameLook) { Apps.all; IconPacks.shown; Store.rev; Locks.version; Icons.look(app, plain = plain) } }
    val px = with(LocalDensity.current) { (ceil(size * density / 16) * 16).toInt().coerceIn(16, 512) }; val list = Apps.all
    var pic by remember(app) { mutableStateOf(Icons.cached(look.key + "@" + px)) }
    val app1 = Apps.by[app]; val load = Installs.of(app1?.pkg ?: app.removePrefix("s:").substringBefore('/').substringBefore('|'), app1?.user ?: Apps.me); val away = app1?.archived == true
    // While an app is missing its last picture stays, and until the apps have been read there is the one from last time.
    val ready = Apps.ready; LaunchedEffect(look.key, px, list, ready) { if (app1 == null && look.photo == null) { if (pic == null) pic = withContext(Icons.pool) { Icons.saved(look, px) }; if (pic != null || !ready) return@LaunchedEffect }; val had = Icons.cached(look.key + "@" + px); if (had != null) { pic = had; withContext(Icons.pool) { Icons.keep(look, px, had) } } else pic = withContext(Icons.pool) { Icons.make(look, px, true) } }
    val g = look.g; val strength = if (!shadow || Theme.plain || g("iconBg") == "None") 0 else Launcher.custom(app)["iconShadow"] as? Int ?: Store.int("iconShadow"); val soft = Store.int("shadowBlur"); val dist = Store.int("shadowDist") / 100f
    val sh = remember(strength, soft, look.key, px) { if (strength == 0) null else Icons.shadow(shapePath(g), soft, strength, px) }; val shine = LocalShine.current
    val veil = follow(load != null || away, "menu"); val far = remember { UiSpring(load ?: 0f) }; LaunchedEffect(load) { far.go(load ?: if (far.x > 0f) 1f else 0f, mv("menu").calm(1.0)) }
    val own = (Launcher.custom(app)["size"] as? Int ?: 100) / 100f
    Box(m.size(size.dp).then(if (own == 1f) Modifier else Modifier.graphicsLayer { scaleX = own; scaleY = own; compositingStrategy = CompositingStrategy.ModulateAlpha }).drawWithContent { drawContent(); if (veil.x > .01f) loading(shapePath(g), veil.x.coerceIn(0f, 1f), if (away && load == null) null else far.x) }.drawBehind {
        val w = this.size.width.roundToInt(); val p = pic ?: return@drawBehind; val b = shine()
        if (sh != null) drawImage(sh, dstOffset = IntOffset(-w / 4, (-w / 4 + w * dist).roundToInt()), dstSize = IntSize(w * 3 / 2, w * 3 / 2), filterQuality = FilterQuality.Low)
        drawImage(p, dstSize = IntSize(w, w), filterQuality = FilterQuality.Medium, colorFilter = shineOf(b))
    })
}
/** A dark veil in the shape of the icon with a round clock that fills up, or a cloud for an app that has to be downloaded again. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.loading(shape: String, a: Float, part: Float?) {
    val w = size.width; scale(w / 100, Offset.Zero) { drawPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString(shape).toPath(), Color.Black, alpha = .5f * a) }
    if (part == null) { val n = w * .4f; val o = (w - n) / 2; drawIntoCanvas { Glyphs.draw(it.nativeCanvas, "cloud", o, o, n, fade(-1, a), 2.2f) }; return }
    // As it finishes, the clock grows and clears away.
    val r = w * .27f; val line = w * .04f; drawCircle(Color.White, r, alpha = .85f * a, style = Stroke(line)); val q = r - line * 1.6f
    if (part > 0f) drawArc(Color.White, -90f, 360 * part.coerceIn(0f, 1f), true, Offset(center.x - q, center.y - q), Size(q * 2, q * 2), alpha = .85f * a)
}
fun shineOf(b: Float) = if (b == 1f) null else if (b < 1) ColorFilter.lighting(Color(b, b, b), Color.Black) else (b - 1).coerceAtMost(1f).let { ColorFilter.lighting(Color.White, Color(it, it, it)) }

/** The app's own icon. It comes from the app itself, so it is there from the first moment, before the list of apps is read. */
@Composable fun OwnIcon(size: Float, m: Modifier = Modifier) { val c = androidx.compose.ui.platform.LocalContext.current; val px = (size * Launcher.den).toInt().coerceIn(48, 640); val b = remember(px) { LauncherIcon.own(c, LauncherIcon.current(c), px) }; androidx.compose.foundation.Image(b, null, m.size(size.dp)) }
@Composable fun SelfIcon(size: Float) { val k = Apps.all.firstOrNull { Launcher.isSelf(it.key) }?.key; if (k != null) AppIcon(k, size, shadow = false) else OwnIcon(size) }

fun folderColor(g: Get = Store.get): Color { val a = g("folderGlass") as Int / 100f; val kind = g("folderTone") as String; return if (kind == "Light" && Theme.dark) Color(200, 205, 220).copy(alpha = a * .75f) else tone(kind, g("folderC") as String).copy(alpha = a) }

/** A closed folder: its shape with small icons in it. */
@Composable fun FolderTile(it: Item, w: Float, h: Float, m: Modifier = Modifier) {
    val g = Launcher.ofFolder(it); val own = if (it.big) 1f else (g("folderIcon") as Int) / 100f
    val look = g("folderLook").toString(); val shape = g("folderShape").toString(); val path = remember(shape, if (shape == "Same as icons") shapePath(Store.get) else "") { androidx.compose.ui.graphics.vector.PathParser().parsePathString(if (shape == "Same as icons") shapePath(Store.get) else SHAPES[shape] ?: SHAPES.getValue("Smooth")).toPath() }
    val c = folderColor(g); val line = (g("folderBorder") as Int); val shine = LocalShine.current; val r = Store.int("widgetRadius")
    Box(m.size(w.dp, h.dp).then(if (own == 1f) Modifier else Modifier.graphicsLayer { scaleX = own; scaleY = own; compositingStrategy = CompositingStrategy.ModulateAlpha }).drawBehind {
        val f = shineOf(shine()); if (it.big) { drawRoundRect(c, cornerRadius = CornerRadius(r.dp.toPx()), colorFilter = f); if (line > 0) drawRoundRect(Color.White, cornerRadius = CornerRadius(r.dp.toPx()), style = Stroke(line * w / 100 * density)) }
        else scale(size.width / 100, size.height / 100, Offset.Zero) { drawPath(path, c, colorFilter = f); if (line > 0) clipPath(path) { drawPath(path, Color.White, style = Stroke(line * 2f)) } }
    }) {
        val fill = (g("folderFill") as Int) / 100f; val n = if (it.big) 3 else when (look) { "Grid of 9" -> 3; "Grid of 4" -> 2; "Row" -> 3; else -> 1 }; val items = it.items
        if (!it.big && (look == "Stack" || look == "Fan")) {
            val s = min(w, h) * .72f * fill; val i0 = s * .76f; val x0 = (w - i0) / 2; val y0 = (h - i0) / 2
            val at = if (look == "Stack") listOf(listOf(-.14f, .12f, 1f, 0f), listOf(.04f, -.02f, .94f, 0f), listOf(.2f, -.14f, .88f, 0f)) else listOf(listOf(-.22f, .06f, 1f, -18f), listOf(0f, -.08f, 1f, 0f), listOf(.22f, .06f, 1f, 18f))
            for (i in if (look == "Stack") listOf(2, 1, 0) else listOf(0, 2, 1)) items.getOrNull(i)?.let { x -> val (dx, dy, sc, rot) = at[i]; AppIcon(x.app, i0, Modifier.offset((x0 + dx * i0).dp, (y0 + dy * i0).dp).graphicsLayer { scaleX = sc; scaleY = sc; rotationZ = rot }, plain = true, shadow = false) }
        } else {
            val inset = if (it.big) .1f else if (n == 3) .14f else if (n == 2) .17f else .2f; val cw = w * (1 - 2 * inset) * fill; val ch = h * (1 - 2 * inset) * fill; val gap = min(cw, ch) * .07f; val iw = (cw - gap * (n - 1)) / n; val ih = (ch - gap * (n - 1)) / n; val s = min(iw, ih); val x0 = (w - cw) / 2; val y0 = (h - ch) / 2
            val row = !it.big && look == "Row"; val max = if (row) 3 else n * n
            for (i in 0 until min(max, items.size)) AppIcon(items[i].app, s, Modifier.offset((x0 + (i % n) * (iw + gap) + (iw - s) / 2).dp, (if (row) (h - s) / 2 else y0 + (i / n) * (ih + gap) + (ih - s) / 2).dp), plain = true, shadow = false)
        }
    }
}

// ---------- names ----------
@Composable fun labelColor(): Color = when (Store.str("labelColor")) { "White" -> Color.White; "Black" -> Color(0xff111111); "Accent" -> Pal.acc; "Your color" -> Store.str("labelC").col; else -> Pal.onWall }
/** The shadow under a name. Where the wallpaper is close to the name's own color, it gets as strong as it has to. */
@Composable fun labelShade(behind: Float = Walls.lum, dark: Boolean = Store.str("labelColor") == "Black" || Store.str("labelColor") == "Automatic" && Pal.lightWall): Shadow? { val s = Store.int("labelShadow"); val d = LocalDensity.current.density; if (s == 0) return null; val l = behind * (1 - Store.int("wallDim") / 100f)
    return if (dark) Shadow(Color.White.copy(alpha = max(min(1f, s / 80f), ((.7f - l) * 4).coerceIn(0f, 1f))), Offset.Zero, 6 * d)
    else Shadow(Color.Black.copy(alpha = max(s / 100f, ((l - .3f) * 3.2f).coerceIn(0f, .95f))), Offset(0f, d), (3 + if (l > .42f) 2 + l * 4 else 0f) * d) }

@Composable fun Label(s: String, size: Float, w: Float, m: Modifier = Modifier, c: Color = labelColor(), shade: Shadow? = labelShade(), lines: Int = 1, pill: Boolean = false) {
    val case = Store.str("labelCase"); val text = if (case == "lowercase") s.lowercase() else if (case == "UPPERCASE") s.uppercase() else s
    Box(m.width(w.dp), Alignment.TopCenter) { Tx(text, size, if (pill) Modifier.clip(round(40)).background(Color.Black.copy(alpha = .34f)).padding(horizontal = 8.dp, vertical = 1.dp) else Modifier, Store.int("labelWeight"), if (pill) Color.White else c, TextAlign.Center, lines, Store.str("labelFont"), scale = false, shadow = if (pill) null else shade) }
}

// ---------- badges ----------
fun badgeCount(it: Item): Int = when { it.isApp -> if (Launcher.custom(it.app)["noBadge"] == true) 0 else Badges.of(it.app); it.isFolder && Store.on("badgeFolders") -> it.items.sumOf { x -> if (Launcher.custom(x.app)["noBadge"] == true) 0 else Badges.of(x.app) }; else -> 0 }

/** The number or dot in the corner of an icon that is [ic] large. */
@Composable fun Badge(n: Int, ic: Float, quiet: Boolean = false, mode: String = Store.str("badges")) {
    if (n <= 0 || mode == "Off") return; val dot = mode == "Dots" || quiet; val k = Store.int("badgeSize") / 100f; val pos = Store.str("badgePos"); val left = "left" in pos; val low = "Bottom" in pos
    val c = when (Store.str("badgeColor")) { "Accent" -> Pal.acc; "Black" -> Color(0xff111111); "White" -> Color.White; "Your color" -> Store.str("badgeC").col; else -> Color(0xffe5352b) }; val top = Store.str("badgeMax").toInt()
    val a = remember { UiSpring(1f) }; var was by remember { mutableIntStateOf(0) }; LaunchedEffect(n) { if (n > was && st("badge") != "None") { a.set(0f); a.go(1f, "badge") }; was = n }
    val side = ic * (if (dot) .2f else .36f) * k; val r = side * Store.int("badgeRadius") / 100f; val ring = Store.int("badgeRing"); val y = ic / 2 + ic * (if (low) .22f else -.58f) + if (dot) side * (if (low) -.1f else .4f) else 0f; val x = ic / 2 + ic * (if (left) -.62f else if (dot) .34f else .28f) + if (dot) side * (if (left) -.6f else -.15f) else 0f
    Box(Modifier.offset(x.dp, y.dp).graphicsLayer {
        val q = 1 - a.x; if (q == 0f) return@graphicsLayer; val s = sz("badge")
        when (st("badge")) { "Pop" -> { scaleX = max(0f, a.x); scaleY = scaleX }; "Pulse" -> { scaleX = 1 + .7f * s * q; scaleY = scaleX }; "Drop" -> { translationY = -50 * s * q * density; alpha = a.x.coerceIn(0f, 1f) }; "Shake" -> rotationZ = 18 * s * q; else -> alpha = a.x.coerceIn(0f, 1f) }
    }.defaultMinSize(side.dp, side.dp).height(side.dp).drawBehind { if (ring > 0) { val w = ring.dp.toPx(); drawRoundRect(Color.White, Offset(-w, -w), Size(size.width + w * 2, size.height + w * 2), CornerRadius(r.dp.toPx() + w)) }; drawRoundRect(c, cornerRadius = CornerRadius(r.dp.toPx())) }.padding(horizontal = if (dot) 0.dp else (ic * .09f).dp), Alignment.Center) {
        if (!dot) Tx(if (n > top) "$top+" else "$n", ic * .225f * k, w = 600, c = if (c.luminance() > .6f) Color(0xff101014) else Color.White, font = "Standard", scale = false, lines = 1)
    }
}

/** What an item looks like, without its name: used on pages, in the dock, under the finger and in menus. */
@Composable fun ItemFace(it: Item, w: Float, h: Float, m: Modifier = Modifier, live: Boolean = true) = Box(m.size(w.dp, h.dp)) {
    when { it.isApp -> AppIcon(it.app, w); it.isFolder -> FolderTile(it, w, h); else -> WidgetStack(it, w, h, live) }
}
fun titleOf(it: Item): String = when { it.isApp -> Apps.by[it.app]?.let { a -> Installs.word(a.pkg, a.user) } ?: Launcher.nameOf(it.app); it.isFolder -> it.name; else -> Widgets.name(it.now) }

/** Follows a yes or no with a spring. */
@Composable fun follow(on: Boolean, cat: String): UiSpring { val s = remember { UiSpring(if (on) 1f else 0f) }; LaunchedEffect(on) { if (s.to != (if (on) 1f else 0f)) s.go(if (on) 1f else 0f, cat) }; return s }
