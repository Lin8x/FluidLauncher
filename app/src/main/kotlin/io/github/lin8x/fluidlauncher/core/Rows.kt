package io.github.lin8x.fluidlauncher.core

/** Reads one setting: a Boolean, an Int or a String. */
typealias Get = (String) -> Any

enum class Kind { HEAD, TOGGLE, SLIDER, CHOICE, COLOR, SHAPES, FACES, WALLS, BADGES, LINK, DO, NOTE, OWN, KEPT }

/** One row on a settings page. The same list drives the pages, the search, the backups and "What you changed". */
class Row(
    val kind: Kind, val id: String, val label: String, val def: Any? = null, val opts: List<Any> = emptyList(),
    val min: Int = 0, val max: Int = 0, val unit: String = "", val step: Int = 1, val help: String = "", val syn: String = "",
    val icon: String = "", val menu: Boolean = false, val on: ((Get) -> Boolean)? = null,
) {
    /** The settings page this row is on. */
    lateinit var sec: Sec
    val stored get() = def != null
}

class Sec(val id: String, val name: String, val icon: String, val hide: Boolean = false, val preview: String = "", val rows: List<Row> = emptyList())

class Style(val name: String, val note: String, val set: Map<String, Any>, val anim: Map<String, Anim> = emptyMap())

private fun T(id: String, label: String, def: Boolean, help: String = "", syn: String = "", on: ((Get) -> Boolean)? = null) =
    Row(Kind.TOGGLE, id, label, def, help = help, syn = syn, on = on)
private fun N(id: String, label: String, def: Int, min: Int, max: Int, unit: String = "", help: String = "", syn: String = "", step: Int = 1, on: ((Get) -> Boolean)? = null) =
    Row(Kind.SLIDER, id, label, def, min = min, max = max, unit = unit, step = step, help = help, syn = syn, on = on)
private fun C(id: String, label: String, def: Any, opts: Collection<Any>, help: String = "", syn: String = "", kind: Kind = Kind.CHOICE, menu: Boolean = false, on: ((Get) -> Boolean)? = null) =
    Row(kind, id, label, def, opts as? List<Any> ?: opts.toList(), help = help, syn = syn, menu = menu, on = on)
private fun K(id: String, label: String, def: String, on: ((Get) -> Boolean)? = null) = Row(Kind.COLOR, id, label, def, syn = "colour", on = on)
/** A setting that a page of its own takes care of. */
private fun Kept(id: String, label: String, def: Any, opts: List<Any> = emptyList(), min: Int = 0, max: Int = 0) = Row(Kind.KEPT, id, label, def, opts, min, max)
private fun G(label: String) = Row(Kind.HEAD, "", label)
private fun Link(to: String, label: String, help: String, icon: String, syn: String = "") = Row(Kind.LINK, to, label, help = help, icon = icon, syn = syn)
private fun Do(run: String, label: String, help: String, icon: String, syn: String = "") = Row(Kind.DO, run, label, help = help, icon = icon, syn = syn)
private fun Note(label: String, help: String) = Row(Kind.NOTE, "", label, help = help)
private fun Own(what: String, label: String, help: String, syn: String = "") = Row(Kind.OWN, what, label, help = help, syn = syn)

val ACTS = listOf("Nothing", "Search", "All apps", "Quick panel", "Edit home screen", "Launcher settings", "Lock the phone", "Notifications", "Phone's quick settings", "First page", "Next page",
    "Widgets page", "Page overview", "Tidy up", "Add a widget", "Last app", "Next wallpaper", "Light or dark theme", "Hide or show all icons", "Decoy mode")
/** For a side of the screen that may do what the middle does. */
const val MIDDLE = "Same as the middle"
val SIDE_ACTS = listOf(MIDDLE) + ACTS
val FONTS = listOf("Standard", "Round", "Bookish", "Typewriter", "Narrow")
/** Icon packs that come with the launcher. Installed packs and your own are added to the list on the phone. */
val TUNE = listOf("Only missing", "Every icon", "Off")
val LOOKS = listOf("Default", "Automatic", "Dark", "Clear", "Tinted", "Themed")
val FX = listOf("None", "Neon", "3D", "Bubble", "Long shadow", "Sticker", "Two tones", "Pixels")
val PACKS = listOf("Built-in", "Pastel", "Line", "Ink")
val SHAPE_NAMES = listOf("Custom corners") + SHAPES.keys

/** The icon controls. The same list drives the page for all icons and the page for one app. */
val ICON: List<Row> = listOf(
    G("Shape"),
    C("shape", "Shape", "Custom corners", SHAPE_NAMES, "", "squircle circle round teardrop mask", Kind.SHAPES),
    N("radius", "Corner radius", 23, 0, 50, "%", "0 is a sharp square, 50 is a circle.", "round corners") { g -> g("eachCorner") == false },
    T("eachCorner", "Set each corner", false, "", "corner radius separate"),
    N("rTL", "Top left", 23, 0, 50, "%", "", "corner radius") { g -> g("eachCorner") == true },
    N("rTR", "Top right", 23, 0, 50, "%", "", "corner radius") { g -> g("eachCorner") == true },
    N("rBR", "Bottom right", 23, 0, 50, "%", "", "corner radius") { g -> g("eachCorner") == true },
    N("rBL", "Bottom left", 23, 0, 50, "%", "", "corner radius") { g -> g("eachCorner") == true },
    N("smooth", "Corner smoothness", 60, 0, 100, "%", "Lets the edge ease into the corner.", "squircle") { g -> g("shape") == "Custom corners" },
    G("Picture"),
    C("tune", "Fit icons automatically", "Only missing", TUNE, "Centers and resizes icons and gives them a matching background. Only missing does this for apps your icon pack doesn't cover.", "auto tune adaptive custom pack legacy fit other"),
    C("tuneBg", "Behind see-through icons", "Automatic", listOf("Automatic", "White", "Dark", "From the icon"), "Automatic picks a shade the icon stands out from.", "background plate") { g -> g("tune") != "Off" },
    N("artSize", "Picture size", 100, 40, 170, "%", "Grows or shrinks the drawing inside the shape.", "scale zoom foreground"),
    N("artTurn", "Turn", 0, -180, 180, "°", "", "rotate angle"),
    N("artX", "Move sideways", 0, -40, 40, "", "", "offset position"),
    N("artY", "Move up or down", 0, -40, 40, "", "", "offset position"),
    C("artColor", "Picture color", "Original", listOf("Original", "White", "Black", "Accent", "Your color"), "", "foreground tint"),
    K("artC", "Your picture color", "#ffffff") { g -> g("artColor") == "Your color" },
    G("Background"),
    C("iconBg", "Background", "Original", listOf("Original", "One color", "Two colors", "Accent", "See-through", "None"), "", "plate color gradient transparent"),
    K("bgA", "Color", "#1f7a6d") { g -> "color" in g("iconBg").toString() },
    K("bgB", "Second color", "#123c5a") { g -> g("iconBg") == "Two colors" },
    N("bgAngle", "Direction", 180, 0, 360, "°", "", "gradient angle", 5) { g -> g("iconBg") == "Two colors" },
    G("Edge and light"),
    N("borderW", "Border", 0, 0, 14, "", "", "outline stroke ring width"),
    K("borderC", "Border color", "#ffffff") { g -> g("borderW") != 0 },
    T("rim", "Light along the edge", true, "", "highlight border"),
    N("iconAlpha", "Opacity", 100, 15, 100, "%", "", "transparent see-through"),
    N("iconSat", "Color strength", 100, 0, 200, "%", "0 is grey.", "saturation grayscale black white"),
    N("iconBri", "Brightness", 100, 40, 160, "%", "", ""),
    G("Effect"),
    C("fx", "Effect", "None", FX, "Works on every icon, with any style and any icon pack.", "neon glow 3d gloss shadow sticker outline duotone pixel retro", Kind.FACES),
    N("fxAmt", "Effect strength", 60, 10, 100, "%", "", "") { g -> g("fx") != "None" },
    C("fxTone", "Effect color", "From the icon", listOf("From the icon", "Accent", "Your color"), "", "neon colour") { g -> g("fx") == "Neon" || g("fx") == "Two tones" },
    K("fxC", "Your effect color", "#ff3df0") { g -> (g("fx") == "Neon" || g("fx") == "Two tones") && g("fxTone") == "Your color" },
    // What else each effect is made of. The amounts are on top of the effect's strength.
    G("Neon details"),
    N("neonGlow", "Glow size", 100, 0, 250, "%", "How far the light spreads around the drawing.", "spread blur halo") { g -> g("fx") == "Neon" },
    N("neonEdge", "Light along the shape", 100, 0, 200, "%", "0 turns it off.", "border tube rim") { g -> g("fx") == "Neon" },
    C("neonArt", "Drawing", "Lighter", listOf("Lighter", "Same as the light", "White", "Its own colors"), "", "picture color") { g -> g("fx") == "Neon" },
    C("neonBack", "Behind it", "Dark", listOf("Dark", "From the icon", "Your color"), "", "background night") { g -> g("fx") == "Neon" },
    K("neonBackC", "Your color behind it", "#120a2e") { g -> g("fx") == "Neon" && g("neonBack") == "Your color" },
    G("3D details"),
    C("deepTone", "Color of the sides", "From the icon", listOf("From the icon", "Accent", "White", "Black", "Your color"), "From the icon is a darker shade of each part of the picture.", "3d colour side extrude") { g -> g("fx") == "3D" },
    K("deepC", "Your color for the sides", "#7a2be0") { g -> g("fx") == "3D" && g("deepTone") == "Your color" },
    N("deepSize", "Depth", 100, 0, 250, "%", "How far the picture stands out.", "3d thickness height extrude") { g -> g("fx") == "3D" },
    N("deepTurn", "Direction of the depth", 180, 0, 360, "°", "180 is down, 90 is right.", "angle turn", 5) { g -> g("fx") == "3D" },
    N("deepLight", "Light and shade", 100, 0, 200, "%", "Bright on one side of the tile, dark on the other.", "shine gloss") { g -> g("fx") == "3D" },
    N("deepEdge", "Tile edge", 100, 0, 250, "%", "How thick the edge of the tile looks.", "bevel border") { g -> g("fx") == "3D" },
    N("deepShadow", "Shadow under the picture", 100, 0, 200, "%", "", "drop") { g -> g("fx") == "3D" },
    G("Bubble details"),
    C("bubTone", "Color of the shine", "White", listOf("From the icon", "Accent", "White", "Black", "Your color"), "", "gloss highlight colour") { g -> g("fx") == "Bubble" },
    K("bubC", "Your color for the shine", "#ffd76b") { g -> g("fx") == "Bubble" && g("bubTone") == "Your color" },
    N("bubShine", "Shine on top", 100, 0, 200, "%", "", "gloss highlight") { g -> g("fx") == "Bubble" },
    N("bubSize", "Size of the shine", 100, 40, 140, "%", "", "gloss") { g -> g("fx") == "Bubble" },
    N("bubRim", "Dark rim", 100, 0, 200, "%", "", "edge depth") { g -> g("fx") == "Bubble" },
    N("bubBack", "Light from below", 100, 0, 200, "%", "", "reflection") { g -> g("fx") == "Bubble" },
    N("bubTurn", "Where the light comes from", 0, -180, 180, "°", "0 is the top.", "angle turn direction", 5) { g -> g("fx") == "Bubble" },
    G("Shadow details"),
    C("longTone", "Color of the shadow", "Black", listOf("From the icon", "Accent", "White", "Black", "Your color"), "", "colour") { g -> g("fx") == "Long shadow" },
    K("longC", "Your shadow color", "#123c5a") { g -> g("fx") == "Long shadow" && g("longTone") == "Your color" },
    N("longSize", "Length", 100, 5, 100, "%", "", "distance short") { g -> g("fx") == "Long shadow" },
    N("longTurn", "Direction of the shadow", 135, 0, 360, "°", "180 is down, 90 is right.", "angle turn", 5) { g -> g("fx") == "Long shadow" },
    T("longFade", "Fades out", false, "", "gradient") { g -> g("fx") == "Long shadow" },
    G("Sticker details"),
    C("stickTone", "Color of the edge", "White", listOf("From the icon", "Accent", "White", "Black", "Your color"), "", "outline border colour") { g -> g("fx") == "Sticker" },
    K("stickC", "Your edge color", "#ffe14d") { g -> g("fx") == "Sticker" && g("stickTone") == "Your color" },
    N("stickSize", "Edge width", 100, 0, 250, "%", "", "outline border thick") { g -> g("fx") == "Sticker" },
    N("stickShadow", "Shadow", 100, 0, 250, "%", "", "lift") { g -> g("fx") == "Sticker" },
    G("Two tones details"),
    C("duoDark", "Dark parts", "From the effect color", listOf("From the effect color", "Black", "Your color"), "", "shadows colour") { g -> g("fx") == "Two tones" },
    K("duoDarkC", "Your color for dark parts", "#1b1464") { g -> g("fx") == "Two tones" && g("duoDark") == "Your color" },
    C("duoLight", "Light parts", "From the effect color", listOf("From the effect color", "White", "Your color"), "", "highlights colour") { g -> g("fx") == "Two tones" },
    K("duoLightC", "Your color for light parts", "#ffb3c7") { g -> g("fx") == "Two tones" && g("duoLight") == "Your color" },
    T("duoFlip", "Swap light and dark", false, "", "invert negative") { g -> g("fx") == "Two tones" },
    G("Pixels details"),
    C("dotColors", "Number of colors", "All", listOf("All", "64", "27", "8"), "Fewer looks older.", "palette retro posterize") { g -> g("fx") == "Pixels" },
    N("dotGap", "Gap between pixels", 0, 0, 50, "%", "", "grid space") { g -> g("fx") == "Pixels" },
    N("dotRound", "Roundness", 0, 0, 50, "%", "50 turns them into dots.", "corner circle") { g -> g("fx") == "Pixels" },
)

val SECTIONS: List<Sec> = listOf(
    Sec("styles", "Ready-made styles", "wand-sparkles"),
    Sec("home", "Home screen", "smartphone", preview = "0 1", rows = listOf(
        G("Grid"),
        N("cols", "Columns", 0, 0, 12, "", "0 picks a number that fits the screen.", "grid width across"),
        N("rows", "Rows", 0, 0, 14, "", "0 picks a number that fits the screen.", "grid height down"),
        T("free", "Place icons anywhere", true, "Icons and widgets stay where you put them, with gaps if you like. Off closes every gap.", "free placement gap auto arrange"),
        T("lockLayout", "Lock the layout", false, "Nothing can be moved or removed by accident.", "freeze"),
        G("Moving icons"),
        C("dragJoin", "Dropping on the middle of an icon", "Folders and apps", listOf("Folders and apps", "Only folders", "Never"), "Puts it in the folder, or makes a new one. Around the middle, icons make room instead.", "drag drop create folder merge"),
        N("dragEdge", "Page turning area", 100, 50, 200, "%", "How far from the side of the screen a dragged icon brings the next page.", "drag edge screen switch move"),
        G("Space around the icons"),
        N("margin", "Left and right", 100, 0, 300, "%", "", "padding side margins"),
        N("padTop", "Top", 0, 0, 200, "", "", "padding margin"),
        N("padBottom", "Bottom", 0, 0, 200, "", "", "padding margin"),
        G("Pages"),
        T("loop", "Loop around", false, "Swiping past the last page comes back to the first.", "infinite scroll endless"),
        T("today", "Widgets page", true, "A scrolling page of widgets left of the first page.", "left minus one feed"),
        Do("pages", "Page overview", "See every page at once and hide the ones you don't need.", "layers", "edit pages hide"),
        Link("tidy", "Tidy up", "Sorts pages, folders and widgets. You see it before anything changes.", "wand-sparkles", "organize arrange sort clean"),
        G("New apps"),
        T("newApps", "Add new apps to the home screen", true, "Apps you install from now on get an icon by themselves.", "install automatic auto add"),
        C("newWhere", "Where they go", "After the last icon", listOf("After the last icon", "First free spot", "A folder that fits"), "", "install place position") { g -> g("newApps") == true },
        G("Page marker"),
        C("pageMark", "Marker", "Search button", listOf("Search button", "Dots", "Line", "Numbers", "Nothing"), "", "indicator dots pill"),
        C("markPos", "Where", "Above the dock", listOf("Above the dock", "Top"), "", "indicator position"),
        C("markColor", "Marker color", "White", listOf("White", "Accent"), "", ""),
        N("markSize", "Marker size", 100, 60, 200, "%", "", ""),
        G("Status bar"),
        T("statusBar", "Show the status bar", true, "Clock and battery along the top.", "fullscreen immersive hide"),
    )),
    Sec("tidy", "Tidy up", "wand-sparkles", hide = true, rows = listOf(
        N("tidyLevel", "How much to change", 3, 1, 5, "", "", "rough strong light tidy"),
        N("tidyRows", "Most icon rows per page", 0, 0, 14, "", "0 uses as many as fit. Widgets and large folders don't count.", "max maximum limit rows tidy"),
        N("tidyWids", "Most widgets per page", 0, 0, 4, "", "0 is no limit.", "max maximum limit widgets tidy"),
        C("tidyGather", "Icons gather", "Automatic", listOf("Automatic", "Top", "Bottom"), "", "thumb reach one hand") { g -> g("free") == true },
    ) + TIDY_DO.map { T(it.id, it.label, false, it.help, "tidy sort order " + it.syn) } + Link("tidymore", "More options", "App groups, and what stays where it is", "sliders-horizontal")),
    Sec("tidymore", "More options", "sliders-horizontal", hide = true, rows = listOf(
        Link("groups", "App groups", "See which apps belong together, and move them.", "tag", "category sort type"),
        T("tidyFirst", "Keep the first page", false, "Its icons and folders stay on it at every step.", "pin"),
        T("tidyDock", "Keep the dock", true, "Off lets Thorough and Fresh start put your most used apps there.", "pin"),
        T("tidyWidgets", "Keep widgets where they are", false, "", "pin"),
        T("tidyFolders", "Make new folders", true, "When enough loose apps belong together.", "group"),
    )),
    Sec("groups", "App groups", "tag", hide = true),
    Sec("labels", "App names", "type", preview = "icons", rows = listOf(
        T("updateSign", "Show updates on icons", false, "A progress sign while a store updates an app. New apps always show theirs.", "updating installing download progress"),
        T("labels", "Show app names", true, "Hiding them makes icons a little larger.", "labels text titles"),
        C("labelFont", "Font", "Standard", FONTS, "", "typeface letters"),
        N("labelSize", "Size", 100, 60, 180, "%", "", "label font"),
        N("labelWeight", "Thickness", 500, 300, 800, "", "", "bold light weight", 50),
        C("labelCase", "Letters", "As written", listOf("As written", "lowercase", "UPPERCASE"), "", "capitals"),
        C("labelLines", "Lines", 1, listOf(1, 2), "Two lines leave room for long names.", "wrap"),
        N("labelGap", "Distance from the icon", 5, 0, 20, "", "", ""),
        G("Color"),
        C("labelColor", "Name color", "Automatic", listOf("Automatic", "White", "Black", "Accent", "Your color"), "Automatic looks at your wallpaper.", "label colour"),
        K("labelC", "Your name color", "#ffe9b8") { g -> g("labelColor") == "Your color" },
        N("labelShadow", "Shadow", 55, 0, 100, "%", "Keeps names readable on bright wallpapers.", ""),
        T("labelPill", "Backdrop behind names", false, "", "pill background"),
    )),
    Sec("icons", "App icons", "layout-grid", preview = "icons", rows = listOf(
        N("iconSize", "Size", 100, 40, 180, "%", "", "bigger smaller scale"),
        Link("oneapp", "Change one app", "Its own style, effect, size, icon pack, name and gestures.", "pencil", "single icon rename custom picture"),
        G("Style for all icons"),
        C("look", "Style", "Default", LOOKS, "Goes for every icon, also the ones from your icon packs. Themed follows your accent color.", "monochrome minimal glass theme", Kind.FACES),
        N("tintHue", "Tint color", 38, 0, 360, "hue", "", "colour") { g -> g("look") == "Tinted" },
        N("tintSat", "Tint strength", 85, 0, 100, "%", "", "") { g -> g("look") == "Tinted" },
        C("pack", "Icon pack", "Built-in", PACKS, "Installed packs show up here by themselves.", "theme custom own", menu = true),
        Link("packs", "Your icon packs", "Add your own, give its icons to apps, see how they are fitted.", "package", "custom import zip"),
        *ICON.toTypedArray(),
        G("Shadow"),
        N("iconShadow", "Strength", 20, 0, 100, "%", "", "shadow depth drop"),
        N("shadowDist", "Distance", 5, 0, 30, "", "", "shadow offset"),
        N("shadowBlur", "Softness", 7, 0, 30, "", "", "shadow blur"),
    )),
    Sec("oneapp", "Change one app", "pencil", hide = true),
    Sec("dock", "Dock", "app-window", preview = "0.74 1", rows = listOf(
        T("dock", "Show the dock", true, "", "hotseat favorites tray"),
        N("dockMax", "Apps in the dock", 4, 2, 14, "", "", "hotseat count"),
        C("dockRows", "Rows", 1, listOf(1, 2), "", ""),
        C("dockPos", "Where", "Automatic", listOf("Automatic", "Bottom", "Side"), "Automatic moves it to the side on short, wide screens.", "position left right"),
        C("dockSearch", "Search button", "Off", listOf("Off", "Left", "Right"), "", "search in dock"),
        T("dockLabels", "Names in the dock", false, "", ""),
        G("Size"),
        N("dockIconSize", "Icon size", 100, 50, 160, "%", "", "bigger smaller"),
        N("dockPad", "Thickness", 34, 4, 70, "", "", "padding height"),
        N("dockInset", "Space at the sides", 12, 0, 90, "", "", "margin width"),
        N("dockLift", "Distance from the bottom", 12, 0, 90, "", "", "margin"),
        T("dockFit", "Only as wide as its apps", false, "", "width shrink"),
        G("Look"),
        C("dockStyle", "Style", "Glass", listOf("Glass", "Clear", "Solid", "Outline", "Full width", "None"), "", "background"),
        C("dockTone", "Color", "Light", listOf("Light", "Dark", "Accent", "Your color"), "", "tint"),
        K("dockC", "Your dock color", "#7a3b2e") { g -> g("dockTone") == "Your color" },
        N("dockGlass", "Opacity", 32, 0, 100, "%", "", "transparency"),
        N("dockBlur", "Blur behind", 26, 0, 60, "", "", "glass frost"),
        N("dockRadius", "Corner radius", 36, 0, 60, "", "", "round"),
        N("dockBorder", "Border", 0, 0, 6, "", "", "outline"),
        N("dockShadow", "Shadow", 0, 0, 100, "%", "", ""),
    )),
    Sec("folders", "Folders", "folder", preview = "folders", rows = listOf(
        G("On the home screen"),
        C("folderLook", "Preview", "Grid of 9", listOf("Grid of 9", "Grid of 4", "Stack", "Fan", "Row", "First app"), "What you see before opening it.", ""),
        C("folderShape", "Shape", "Same as icons", listOf("Same as icons") + SHAPES.keys, "", ""),
        N("folderIcon", "Folder size", 100, 60, 130, "%", "A large folder keeps the size of its spot.", "bigger smaller icon"),
        N("folderFill", "Preview size", 100, 60, 130, "%", "", "padding"),
        C("folderTone", "Color", "Light", listOf("Light", "Dark", "Accent", "Your color"), "", "background tint"),
        K("folderC", "Your folder color", "#3c5a2e") { g -> g("folderTone") == "Your color" },
        N("folderGlass", "Opacity", 34, 0, 100, "%", "", "opacity transparency"),
        N("folderBorder", "Border", 0, 0, 8, "", "", "outline"),
        G("When open"),
        C("folderGrid", "Grid", "Always the same", listOf("Always the same", "Fits its apps"), "Always the same keeps your columns and rows, however many apps are inside. Fits its apps grows and shrinks with them.", "columns rows auto adjust size 3x3"),
        C("folderCols", "Columns", 3, listOf(2, 3, 4, 5, 6), "", "apps across") { g -> g("folderGrid") == "Always the same" },
        C("folderRows", "Rows", 3, listOf(2, 3, 4, 5), "More apps go on the next page.", "apps down scroll") { g -> g("folderGrid") == "Always the same" },
        N("folderSize", "Size when open", 100, 70, 130, "%", "As far as the screen has room.", "bigger smaller panel"),
        N("panelRadius", "Corner radius", 38, 0, 60, "", "", "round"),
        N("panelAlpha", "Opacity", 27, 5, 100, "%", "", ""),
        T("folderTitle", "Show the name", true, "", ""),
        T("folderNames", "App names inside", true, "", ""),
        G("Behavior"),
        C("folderTap", "Tapping a folder", "Open the folder", listOf("Open the folder", "Open first app"), "With Open first app, swipe up on the folder to look inside.", "cover swipe"),
        T("folderClose", "Close after opening an app", true, "", ""),
    )),
    Sec("library", "All apps", "library", preview = "drawer", rows = listOf(
        C("library", "How to open it", "Both", listOf("Both", "Swipe up", "Last page", "Off"), "Swipe up anywhere on the home screen for every app with a search field, swipe past the last page, or both.", "app drawer list where"),
        C("libLook", "Layout", "Groups", listOf("Groups", "Shelves", "A to Z list", "Grid"), "Shelves and Groups sort apps by what they are for.", "categories alphabetical"),
        C("upLook", "Layout on swipe up", "Grid", listOf("Grid", "A to Z list", "Groups", "Shelves"), "Can differ from the last page.", "drawer categories alphabetical") { g -> g("library") == "Both" },
        C("libSort", "Order", "Name", listOf("Name", "Most used", "Newest", "Color"), "", "sort"),
        G("Size"),
        N("libCols", "Columns", 0, 0, 12, "", "0 picks a number that fits the screen.", ""),
        N("libIcon", "Icon size", 100, 50, 160, "%", "", ""),
        T("libNames", "App names", true, "", ""),
        N("libRow", "Row height", 100, 70, 160, "%", "", "spacing"),
        G("Look"),
        C("libBg", "Background", "Blurred wallpaper", listOf("Blurred wallpaper", "Solid", "See-through"), "", ""),
        N("libDim", "Darkness", 28, 0, 90, "%", "", ""),
        C("libSearch", "Search field", "Top", listOf("Top", "Bottom", "Hidden"), "Bottom is easier to reach.", ""),
        T("libLetters", "Letters along the edge", true, "Jump to a letter in the A to Z list.", "fast scroll alphabet"),
        T("libKeyboard", "Open the keyboard right away", false, "Swipe up and start typing.", "search"),
        Do("libraryTry", "Try it", "Opens All apps with your changes.", "play", ""),
    )),
    Sec("search", "Search", "search", rows = listOf(
        G("What to look through"),
        T("sApps", "Apps", true, "", ""),
        T("sPeople", "People", true, "Needs the Contacts permission, asked the first time.", ""),
        T("sSettings", "Launcher settings", true, "", ""),
        T("sCalc", "Calculator", true, "Type 12*4.", ""),
        T("sWeb", "Search the web", true, "Opens your browser. Nothing is sent while you type.", ""),
        T("sHidden", "Hidden apps", false, "Only when you type the full name.", ""),
        T("sFuzzy", "Forgive typos", true, "", ""),
        G("Before you type"),
        T("sSuggest", "Suggested apps", true, "Worked out on this phone from what you open.", "predicted recent"),
        N("sCount", "How many", 8, 4, 16, "", "", "", 4) { g -> g("sSuggest") == true },
        T("sShort", "Shortcuts", true, "", ""),
        G("Look"),
        C("sPos", "Search field", "Bottom", listOf("Bottom", "Top"), "Bottom is easier to reach with a thumb.", ""),
        N("sRadius", "Field corner radius", 24, 0, 26, "", "", ""),
        T("sKeyboard", "Open the keyboard right away", true, "", ""),
        Do("searchTry", "Try it", "Opens search with your changes.", "play", ""),
    )),
    Sec("widgets", "Widgets", "blocks", preview = "0 0.5", rows = listOf(
        Do("widget", "Add a widget", "Pick one up and drag it to its place.", "plus", ""),
        G("Look"),
        N("widgetRadius", "Corner radius", 22, 0, 50, "", "", "round"),
        N("widgetGlass", "See-through", 0, 0, 100, "%", "Lets the wallpaper show through.", "transparent opacity"),
        N("widgetGap", "Space around", 0, 0, 24, "", "", "padding margin"),
        N("widgetBorder", "Border", 0, 0, 6, "", "", "outline"),
        N("widgetShadow", "Shadow", 0, 0, 100, "%", "", ""),
        N("widgetText", "Text size", 100, 70, 150, "%", "", "font"),
        T("widgetLabels", "Names below widgets", true, "", ""),
        T("musicArt", "Music widget in the cover's colors", true, "Its background follows the song that is playing.", "album art song color colour"),
        G("Glance"),
        C("glance", "Shows", "Clock and date", listOf("Clock and date", "Date and weather", "Greeting"), "The line of text at the top of the first page.", "at a glance clock"),
        C("glanceAlign", "Side", "Left", listOf("Left", "Center", "Right"), "", ""),
        C("glanceFont", "Font", "Standard", FONTS, "", ""),
        N("glanceSize", "Size", 100, 50, 150, "%", "", ""),
        N("glanceWeight", "Thickness", 600, 200, 800, "", "", "bold", 50),
        T("clock24", "24-hour clock", false, "", "military time"),
        G("Weather"),
        Own("place", "Place", "Your rough area, or a city you type.", "location city"),
        C("weatherUnit", "Degrees", "Automatic", listOf("Automatic", "Celsius", "Fahrenheit"), "", "temperature unit"),
    )),
    Sec("gestures", "Gestures", "hand", rows = listOf(
        G("One finger"),
        C("gUp", "Swipe up", "All apps", ACTS, "All apps opens with its search field. Starts above the bottom edge; the edge itself belongs to the phone.", "", menu = true),
        C("gDown", "Swipe down", "Notifications", ACTS, "Notifications opens them together with the phone's quick settings.", "control center panel shade", menu = true),
        T("gSplit", "Left and right do their own thing", false, "Swiping down near a side can do something else than in the middle.", "swipe down sides control quick settings"),
        C("gDownL", "Swipe down on the left", MIDDLE, SIDE_ACTS, "", "", menu = true) { g -> g("gSplit") == true },
        C("gDownR", "Swipe down on the right", "Phone's quick settings", SIDE_ACTS, "Brightness, wifi and the phone's other switches.", "control center panel", menu = true) { g -> g("gSplit") == true },
        C("gDouble", "Double tap", "Nothing", ACTS, "On an empty spot.", "tap lock sleep", menu = true),
        C("gHold", "Hold an empty spot", "Edit home screen", ACTS, "", "", menu = true),
        C("gHome", "Home, when already home", "First page", ACTS, "", "home button", menu = true),
        C("gDots", "Tap the page marker", "Search", ACTS, "", "", menu = true),
        G("Two fingers"),
        C("gPinch", "Pinch in", "Edit home screen", ACTS, "", "", menu = true),
        C("gSpread", "Spread out", "Nothing", ACTS, "", "", menu = true),
        C("gTwoDown", "Two fingers down", "Quick panel", ACTS, "", "", menu = true),
        C("gTwoUp", "Two fingers up", "All apps", ACTS, "", "", menu = true),
        C("gTwistR", "Twist right", "Nothing", ACTS, "", "rotate", menu = true),
        C("gTwistL", "Twist left", "Nothing", ACTS, "", "rotate", menu = true),
        G("On an icon"),
        C("iconSwipe", "Swipe up on an icon", "Nothing", listOf("Nothing", "Open its menu", "Edit icon", "Search"), "Any app can have its own. Always opens folders.", ""),
        T("removeX", "Remove buttons while editing", true, "A small cross on every icon.", "delete"),
        G("Feel"),
        N("hold", "Long press", 420, 150, 1000, "ms", "How long to hold before something happens.", "touch hold delay", 10),
        N("swipe", "Swipe sensitivity", 100, 40, 250, "%", "Higher turns pages with a smaller flick.", ""),
        T("haptics", "Vibration", true, "", "haptic feedback"),
        T("hapticPage", "Vibrate when pages turn", false, "Also when you swipe through a stack of widgets.", "haptic swipe page") { g -> g("haptics") == true },
        N("hapticStrength", "Vibration strength", 100, 20, 200, "%", "", "") { g -> g("haptics") == true },
    )),
    Sec("animations", "Animations", "sparkles", rows = listOf(
        N("speed", "Overall speed", 100, 20, 400, "%", "Everything at once.", "fast slow duration animation", 5),
        N("bounce", "Overall bounce", 0, -40, 60, "", "Below zero is calmer, above is springier.", "spring overshoot damping elastic"),
        N("size", "Size of movements", 100, 0, 250, "%", "How far things travel, tilt and grow.", "intensity strength amount", 5),
        N("bhBlur", "Blur behind", 100, 0, 100, "%", "While an app, folder or panel opens.", "background"),
        N("bhDim", "Darken behind", 100, 0, 250, "%", "", "background dim", 5),
        N("bhZoom", "Shrink behind", 100, 0, 300, "%", "How far the home screen steps back.", "background scale", 5),
    )),
    Sec("appearance", "Colors and text", "palette", preview = "0 1", rows = listOf(
        G("Colors"),
        C("theme", "Theme", "System", listOf("System", "Light", "Dark", "True black"), "", "dark mode night oled"),
        T("accentAuto", "Take the accent from the wallpaper", false, "", "dynamic color"),
        N("accentHue", "Accent color", 212, 0, 360, "hue", "Switches, buttons and Themed icons.", "colour") { g -> g("accentAuto") == false },
        N("accentSat", "Accent strength", 92, 0, 100, "%", "", ""),
        G("Panels and text"),
        C("font", "Font", "Standard", FONTS, "Everywhere in the launcher.", "typeface letters"),
        N("uiRadius", "Corner radius of panels", 32, 0, 40, "", "Menus, sheets and settings.", "round"),
        N("uiBlur", "Blur", 34, 0, 60, "", "How soft the wallpaper gets behind glass and open folders.", "glass frost panel"),
        N("uiAlpha", "Panel opacity", 72, 20, 100, "%", "", "transparent"),
        G("Launcher icon"),
        Own("appicon", "Icon color", "Your app list and settings show the one you pick.", "app icon alternate"),
    )),
    Sec("walls", "Wallpaper", "image", rows = listOf(
        C("wallpaper", "Wallpaper", "Alpenglow", WALLS, "Still or moving, always the same or light and dark.", "background picture photo video gif crop trim zoom fit turn flip blur darken saturation color effects live moving dynamic animated light dark night day schedule time sunset sunrise", Kind.WALLS),
        Kept("wallOne", "Always the same wallpaper", false), Kept("wallWhen", "Switch to dark", WALL_WHEN[0], WALL_WHEN), Kept("wallL", "Light wallpaper", ""), Kept("wallD", "Dark wallpaper", ""), Kept("lockOne", "Always the same lock screen", false), Kept("lockL", "Light lock screen", ""), Kept("lockD", "Dark lock screen", ""),
        Kept("wallFrom", "Light from", 420, max = 1439), Kept("wallTo", "Dark from", 1140, max = 1439), Kept("wA", "Top color", "#f08a5d"), Kept("wB", "Bottom color", "#2b3a67"), Kept("wC", "Top color, dark", "#5b2c22"), Kept("wD", "Bottom color, dark", "#0e1430"),
    )),
    Sec("wallmore", "Wallpaper options", "sliders-horizontal", hide = true, rows = listOf(
        // What older versions set for all wallpapers at once, see Walls.adopt.
        Kept("wallBlur", "Blur", 0, max = 100), Kept("wallDim", "Darken", 0, max = 80), Kept("wallSat", "Color", 100, max = 200), Kept("wallDark", "Darken photos at night", true), Kept("phoneWall", "Set it on the phone too", "Home screen", listOf("Home screen", "Home and lock screen", "No")),
        G("Moving wallpapers"),
        T("wallMove", "Let wallpapers move", true, "Off keeps moving wallpapers and videos still.", "live animate dynamic video"),
        N("wallSpeed", "Speed", 100, 25, 300, "%", "Videos keep their own speed.", "", 5) { g -> g("wallMove") == true },
        C("wallRest", "Stands still", "After 30 seconds", WALL_REST.keys, "When you don't touch the phone. It moves on when you do. It never moves behind other apps or with the screen off.", "battery pause") { g -> g("wallMove") == true },
        T("wallSave", "Stand still when the battery is low", true, "Below 20%, or while the phone saves battery.", "power") { g -> g("wallMove") == true },
        G("Switching"),
        C("wallFade", "The change happens", "Over 30 minutes", WALL_FADE.keys, "", "blend fade gradual") { g -> Backs.timed(g) },
        T("wallTheme", "Switch the theme as well", false, "The launcher goes light and dark at the same times.", "dark mode night") { g -> Backs.timed(g) && g("theme") == "System" },
        G("On the phone"),
        Own("phonewall", "", "", "phone's own system wallpaper"),
        N("phoneDim", "Darken it", 0, 0, 80, "%", "", "dim wallpaper background") { g -> g("wallpaper") == PHONES },
        T("wallPhone", "Set it on the phone too", true, "Your home screen wallpaper becomes the phone's own as well, and follows the times you set. The launcher can't bring the old one back.", "system android whole phone") { g -> g("wallpaper") != PHONES },
        T("wallLive", "Moves on the lock screen too", false, "Android asks you once. Without this, the lock screen shows a still picture of it. Videos fill the lock screen there, without your crop and effects.", "live lock screen") { g -> g("lockL") != "" || g("lockD") != "" },
    )),
    Sec("packs", "Icon packs", "package"),
    Sec("badges", "Notification badges", "bell", preview = "badges", rows = listOf(
        C("badges", "Show", "Numbers", listOf("Numbers", "Dots", "Off"), "Needs Notification access, asked when you turn it on.", "notification count unread", Kind.BADGES),
        C("badgeMax", "Highest number", "99", listOf("9", "99", "999"), "Above it, a plus shows instead: 99+.", "count limit") { g -> g("badges") == "Numbers" },
        Do("badge", "Send a test notification", "Goes home and shows a badge arrive.", "bell", ""),
        C("badgePos", "Corner", "Top right", listOf("Top right", "Top left", "Bottom right", "Bottom left"), "", "position"),
        C("badgeColor", "Color", "Red", listOf("Red", "Accent", "Black", "White", "Your color"), "", ""),
        K("badgeC", "Your badge color", "#7b2fd0") { g -> g("badgeColor") == "Your color" },
        N("badgeSize", "Size", 100, 60, 180, "%", "", ""),
        N("badgeRadius", "Corner radius", 50, 0, 50, "%", "", "round square"),
        N("badgeRing", "Ring around", 0, 0, 5, "", "", "border outline"),
        T("badgeFolders", "On folders too", true, "", ""),
    )),
    Sec("access", "Accessibility", "accessibility", rows = listOf(
        N("textSize", "Text size", 100, 85, 200, "%", "", "font bigger large", 5),
        T("bold", "Bold text", false, "", ""),
        C("motion", "Motion", "Standard", listOf("Standard", "System", "Quick", "Off"), "System follows the phone's own setting for removing animations.", "reduce animation"),
        T("lessGlass", "Less glass", false, "Solid panels instead of blurred ones.", "reduce transparency blur"),
        T("contrast", "High contrast", false, "", ""),
        T("dysFont", "Easier-to-read letters", false, "Wider spacing and rounder letters.", "dyslexia font"),
        T("perf", "Performance mode", false, "Drops shadows and blur. Turns on by itself on phones with little memory.", "fast lag battery"),
    )),
    Sec("locks", "App locks", "lock", rows = listOf(
        G("Unlocking"),
        T("lockBio", "Fingerprint or face", true, "Uses the phone's own. The PIN always works too.", "biometric"),
        C("relock", "Ask again", "Every time", listOf("Every time", "After 1 minute", "After 5 minutes", "When the screen turns off"), "", "timeout relock"),
        T("padShuffle", "Shuffle the keys", false, "So someone watching your hand learns nothing.", "random scramble keypad"),
        G("How locked apps look"),
        C("lockFace", "What opens", "PIN pad", listOf("PIN pad", "Fake error"), "The fake error looks like the app froze. Hold its title to get the PIN pad.", "disguise crash"),
        T("lockMark", "Small lock on the icon", true, "", ""),
        T("lockCount", "Hide the number on badges", false, "Locked apps show a dot instead of a count.", ""),
        G("Lock more than apps"),
        T("homeLock", "Home screen", false, "Asks for the PIN after the phone unlocks.", "launcher"),
        T("lockSettings", "Launcher settings", false, "", ""),
        T("lockHidden", "Hidden apps", true, "Asks before showing which apps are hidden.", ""),
        G("Where locks work"),
        C("lockReach", "Covers apps opened from", "The launcher", listOf("The launcher", "Anywhere"), "Anywhere includes notifications and links. It needs two permissions, Usage access and Display over other apps, asked when you pick it.", "notifications recents"),
        Note("Good to know", "App locks keep people out who borrow your phone. They don't encrypt an app's data. For that, use the phone's own private space."),
    )),
    Sec("lockapps", "Locked apps", "lock"),
    Sec("decoyapps", "Apps in decoy mode", "ghost"),
    Sec("decoy", "Decoy mode", "ghost", rows = listOf(
        G("What it looks like"),
        C("decoyWall", "Wallpaper", "Same as now", listOf("Same as now") + PAINTED, "", "background"),
        T("decoyNotif", "Hide notifications from other apps", true, "Needs Notification access. They come back a few minutes after you leave decoy mode.", ""),
        G("Ways to switch to it"),
        T("flipHide", "Turn the phone face down", false, "Switches quietly while you put it on the table.", "panic quick hide"),
        T("decoyStart", "Start in it after a restart", false, "", ""),
        C("decoyBio", "Fingerprint opens", "Your home", listOf("Your home", "Decoy mode"), "When the home screen is locked.", "biometric"),
        Link("gestures", "Use a gesture", "Pick Decoy mode for any swipe, pinch or double tap.", "hand", "panic quick hide"),
    )),
    Sec("privacy", "Privacy and hidden apps", "eye-off", rows = listOf(
        Own("hidden", "Hidden apps", "Hide one from its long-press menu.", "secret"),
        Note("Telemetry: none", "The launcher only goes online to check for updates and for the weather, and you can turn both off."),
    )),
    Sec("perms", "Permissions", "shield-check"),
    Sec("backup", "Backup and import", "archive", rows = listOf(
        Own("files", "Backup", "Your pages, folders, looks and gestures in one file. PINs, locks and decoy mode are never in it.", "export import save restore file other launcher layout"),
        Own("backup", "Settings code", "Everything you changed, as text you can keep or share.", "export import share theme restore"),
    )),
    Sec("changed", "What you changed", "list"),
    Sec("about", "Help and about", "info", rows = listOf(
        Own("about", "FluidLauncher", "", "version update license source code"),
        G("Updates"),
        T("autoUpdate", "Look for updates", true, "About once a day. Nothing about you is sent.", "update check"),
        T("beta", "Include test versions", false, "Newer, and less tried out.", "beta prerelease"),
        G("Help"),
        Do("repair", "Repair apps and icons", "For an app that isn't found, a wrong icon, or a download sign that stays. Your home screen stays as it is.", "refresh-cw", "fix refresh reload troubleshoot missing broken stuck updating installing"),
        Do("diag", "Copy diagnostics", "Version, screen size and settings. No app names or personal data.", "clipboard", ""),
        Do("setup", "Run setup again", "Keeps your home screen and what you already allowed.", "play", "onboarding first run welcome guide"),
        Do("reset", "Reset settings to defaults", "Keeps your pages, folders, widgets and hidden apps.", "rotate-ccw", "erase wipe defaults"),
    )),
)

/** Every setting with a value, by its id. */
val ROWS: Map<String, Row> = LinkedHashMap<String, Row>().also { m ->
    SECTIONS.forEach { s -> s.rows.forEach { r -> r.sec = s; if (r.stored) m[r.id] = r } }
}
val DEFAULTS: Map<String, Any> = ROWS.mapValues { it.value.def!! }
val ICON_KEYS = ICON.filter { it.stored }.map { it.id }

/** The settings list, in groups. */
val GROUPS = listOf(listOf("styles", "walls", "appearance", "animations"), listOf("home", "icons", "labels", "dock", "folders", "widgets", "badges"),
    listOf("library", "search", "gestures"), listOf("locks", "decoy", "privacy", "perms"), listOf("access", "backup", "changed", "about"))

/** What a single folder can have of its own: everything about folders but how they behave. */
val FOLD_ROWS: List<Row> by lazy { section("folders").rows.takeWhile { it.kind != Kind.HEAD || it.label != "Behavior" } }
val FOLD_KEYS: Set<String> by lazy { FOLD_ROWS.filter { it.stored }.map { it.id }.toSet() }

fun section(id: String): Sec = SECTIONS.first { it.id == id }

/** The page a page belongs under, or null for the top ones. */
fun parentOf(page: String): String? = when {
    page.startsWith("anim:") -> "animations"
    page.startsWith("app:") -> "oneapp"
    page.startsWith("fold:") -> "folders"
    page == "oneapp" || page == "packs" -> "icons"
    page == "wallmore" -> "walls"
    page == "tidy" -> "home"
    page == "tidymore" -> "tidy"
    page == "groups" -> "tidymore"
    page == "lockapps" -> "locks"
    page == "decoyapps" -> "decoy"
    else -> null
}

/** Turns a stored value into one this version can use, or null when it can't. */
fun clean(id: String, v: Any?): Any? {
    val r = ROWS[id] ?: return null
    return when (r.def) {
        is Boolean -> v as? Boolean
        is Int -> (v as? Number)?.toInt()?.let { n -> if (r.max > r.min) n.coerceIn(r.min, r.max) else n.takeIf { it in r.opts } }
        // This was a yes or no before, and some backgrounds had other names.
        else -> (if (id == "wallpaper" || id == "decoyWall") (v as? String)?.let { Backs.renamed(it) } else if (id == "tune" && v is Boolean) (if (v) "Every icon" else "Off") else v as? String)?.takeIf { s ->
            when {
                r.kind == Kind.COLOR || r.kind == Kind.KEPT && r.def.toString().startsWith("#") -> Regex("#[0-9a-fA-F]{6}").matches(s)
                id == "wallL" || id == "wallD" || id == "lockL" || id == "lockD" -> Backs.valid(s)
                id == "pack" -> s.length <= 200
                r.opts === ACTS || r.opts === SIDE_ACTS -> s in r.opts || s.startsWith("Open ") && s.length <= 300
                else -> s in r.opts
            }
        }
    }
}

private fun styles(vararg p: Pair<String, String>) = p.associate { it.first to Anim(style = it.second) }

val STYLES: List<Style> = listOf(
    Style("Signature", "Glass dock, app groups on the last page, search on a swipe up. The default.", mapOf()),
    Style("Thumb first", "Dark dock with search built in, all apps on a swipe up, gaps allowed.", mapOf("radius" to 32, "free" to true, "dockSearch" to "Right", "dockTone" to "Dark", "dockGlass" to 40, "dockRadius" to 30, "dockIconSize" to 92, "dockPad" to 26, "library" to "Swipe up", "libLook" to "Shelves", "libSearch" to "Bottom", "gUp" to "All apps", "folderLook" to "Grid of 4", "folderTone" to "Dark", "folderCols" to 4, "panelAlpha" to 50, "pageMark" to "Dots", "removeX" to false, "widgetLabels" to false, "accentHue" to 168, "accentSat" to 78, "wallpaper" to "Forest"), styles("folder" to "Popup window", "library" to "Slide up", "press" to "Shrink", "arrive" to "Rise", "dots" to "Stretch")),
    Style("Round and simple", "Circles in your accent color, no dock background.", mapOf("shape" to "Circle", "cols" to 5, "dockMax" to 5, "dockStyle" to "None", "library" to "Swipe up", "gUp" to "All apps", "pageMark" to "Dots", "libLook" to "Grid", "gDown" to "Notifications", "look" to "Themed", "badges" to "Dots", "wallpaper" to "Paper folds", "speed" to 125, "bounce" to -10, "size" to 100), styles("open" to "Zoom from icon", "library" to "Slide up", "folder" to "Popup window", "press" to "Shrink", "dots" to "Stretch", "arrive" to "Rise")),
    Style("Soft squares", "Cushion icons, bright colors, stretchy page dots.", mapOf("shape" to "Cushion", "iconSize" to 106, "dockStyle" to "None", "pageMark" to "Dots", "library" to "Swipe up", "gUp" to "All apps", "libLook" to "Grid", "gDown" to "Notifications", "wallpaper" to "Color wash", "speed" to 105)),
    Style("Power grid", "Dense, loops around, cube pages, everything on a gesture.", mapOf("radius" to 18, "smooth" to 0, "cols" to 5, "rows" to 8, "iconSize" to 90, "labelSize" to 90, "library" to "Swipe up", "gUp" to "All apps", "libLook" to "Grid", "gDown" to "Notifications", "gDouble" to "Lock the phone", "loop" to true, "today" to false, "dockMax" to 6, "dockIconSize" to 85, "pageMark" to "Line", "folderTap" to "Open first app", "iconSwipe" to "Open its menu", "rim" to false, "wallpaper" to "Desert", "speed" to 130), styles("page" to "Cube")),
    Style("Quiet", "Few icons, no names, no color, very little motion.", mapOf("labels" to false, "cols" to 3, "rows" to 5, "dock" to false, "pack" to "Ink", "shape" to "Circle", "pageMark" to "Nothing", "badges" to "Off", "wallpaper" to "Grey", "today" to false, "library" to "Swipe up", "gUp" to "All apps", "libLook" to "A to Z list", "speed" to 110, "bounce" to -30, "size" to 40), styles("open" to "Fade", "close" to "Fade", "page" to "Slide", "folder" to "Fade", "search" to "Fade", "arrive" to "Fade", "editfx" to "Still", "wall" to "Still", "menu" to "Fade")),
    Style("All glass", "Clear icons and widgets over a loud wallpaper.", mapOf("look" to "Clear", "widgetGlass" to 85, "dockStyle" to "Clear", "wallpaper" to "Color wash", "labels" to false)),
    Style("Big and easy", "Large icons and bold names. Hard to miss.", mapOf("cols" to 3, "rows" to 5, "iconSize" to 135, "labelSize" to 120, "labelWeight" to 700, "dockMax" to 3, "dockIconSize" to 115, "textSize" to 120, "wallpaper" to "Forest", "lockLayout" to true, "iconBri" to 105)),
    Style("Paper stickers", "White borders, slight tilt, playful motion.", mapOf("radius" to 28, "borderW" to 9, "artTurn" to -6, "rim" to false, "iconShadow" to 45, "shadowDist" to 6, "labelFont" to "Round", "labelWeight" to 700, "glanceFont" to "Round", "wallpaper" to "Desert", "dockTone" to "Light", "speed" to 100, "bounce" to 26, "size" to 130), styles("page" to "Carousel", "press" to "Bounce", "editfx" to "Float", "arrive" to "Wave", "dock" to "Hop on open", "dots" to "Worm", "remove" to "Burst", "reorder" to "Hop", "folder" to "Fan out")),
    Style("Typewriter", "Ink icons, small letters, sharp corners.", mapOf("pack" to "Ink", "radius" to 4, "smooth" to 0, "font" to "Typewriter", "labelFont" to "Typewriter", "labelCase" to "lowercase", "glanceFont" to "Typewriter", "glanceWeight" to 400, "uiRadius" to 4, "widgetRadius" to 4, "dockRadius" to 4, "panelRadius" to 4, "wallpaper" to "City", "wallL" to "City|D", "rim" to false)),
)

class Found(val page: String, val row: String, val label: String, val where: String, val icon: String)

/** Finds settings pages, rows and animations by name, by other words for them, and by their help text. */
fun findSettings(query: String): List<Found> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    fun hit(t: String) = t.lowercase().let { l -> l.split(Regex("[^a-z0-9]+")).any { it.startsWith(q) } || q in l }
    val out = ArrayList<Found>()
    for (s in SECTIONS) {
        if (s.id !in listOf("oneapp", "lockapps", "decoyapps") && hit(s.name)) out += Found(s.id, "", s.name, "Settings", s.icon)
        for (r in s.rows) if (r.kind != Kind.HEAD && r.kind != Kind.KEPT && r.id != "tidy" && r.label.isNotEmpty() && (hit(r.label) || r.syn.isNotEmpty() && hit(r.syn) || q.length > 3 && hit(r.help))) out += Found(s.id, r.id, r.label, s.name, s.icon)
    }
    for (c in CATS) if (hit(c.name) || hit(c.note) || c.styles.any(::hit)) out += Found("anim:" + c.id, "", c.name, "Animations", c.icon)
    return out
}
