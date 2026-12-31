package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.lin8x.fluidlauncher.core.Item
import io.github.lin8x.fluidlauncher.ui.*
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlin.math.ceil

/** The home screen's window. What it shows is in ui/, what it does is in [Launcher]. */
class MainActivity : ComponentActivity() {
    private val L = Launcher
    /** True while another app or a page of the phone is in front. */
    var covered = false; private set
    private val work = Executors.newSingleThreadExecutor { Thread(it, "files") }
    private var size: () -> Unit = {}

    override fun onCreate(b: Bundle?) {
        bars(false); super.onCreate(b); atHome = intent.hasCategory(Intent.CATEGORY_HOME); if (toHome()) return
        if (atHome) L.act?.takeIf { it !== this }?.finishAndRemoveTask()
        L.act = this; L.den = resources.displayMetrics.density
        onBackPressedDispatcher.addCallback(this) { if (!L.back() && !Apps.isHome()) moveTaskToBack(true) }
        setContent {
            val d = LocalDensity.current; val dir = LocalLayoutDirection.current; val ins = WindowInsets.systemBars.union(WindowInsets.displayCutout); val z = d.density
            val t = ins.getTop(d) / z; val lo = ins.getBottom(d) / z; val le = ins.getLeft(d, dir) / z; val ri = ins.getRight(d, dir) / z; var px by remember { mutableStateOf(0 to 0) }
            Box(Modifier.fillMaxSize().onSizeChanged { px = it.width to it.height }) {
                SideEffect { size = { if (px.first > 0) { val w = px.first / z; val h = px.second / z; val new = L.W != w || L.H != h; L.den = z; L.inT = t; L.inB = lo; L.inL = le; L.inR = ri; L.W = w; L.H = h; if (new) L.sized() } }; size() }
                Screen()
            }
            // Dark clock and battery on a light page or wallpaper, and no screenshots of a PIN pad.
            val page = L.setup != null || L.topWin != null; val light = if (page) !Theme.dark else Walls.top * (1 - Store.int("wallDim") / 100f) > .62f; LaunchedEffect(light) { bars(light) }
            // The phone's own wallpaper can't be blurred by an app, but Android can blur it behind the window.
            val mist = Build.VERSION.SDK_INT >= 31 && Store.str("wallpaper") == "Phone's own" && !Theme.solid && Walls.mist; val far = Store.int("uiBlur")
            LaunchedEffect(mist, far) { if (!mist) mist(0f) else androidx.compose.runtime.snapshotFlow { ceil(maxOf(Behind.blur(), L.mP.x.coerceIn(0f, 1f)) * 6) / 6 }.collect { mist(it * far * 1.4f) } }
            val secret = L.pad != null || L.wins.any { it.pad != null }; LaunchedEffect(secret) { if (secret) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        }
        applied(""); if (Store.memo["setup"] == null) Setup.resume(); if (b == null) opened(intent)
    }

    /** True for the window Android uses as the home screen. Opened from its icon, the launcher is an ordinary app that swiping up would close. */
    private var atHome = false
    /** Once this is the phone's home app, there is only the home window: an ordinary one hands over and goes away. */
    private fun toHome(): Boolean {
        if (atHome || !Apps.takesHome()) return false; if (intent.action != Intent.ACTION_MAIN) passed = intent
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)); finishAndRemoveTask(); return true
    }
    private companion object { var passed: Intent? = null }

    private fun mist(dp: Float) {
        if (Build.VERSION.SDK_INT < 31) return; val px = (dp * L.den).toInt(); val a = window.attributes; val f = WindowManager.LayoutParams.FLAG_BLUR_BEHIND; val on = a.flags and f != 0; if (px == 0 && !on || on && a.blurBehindRadius == px) return
        a.blurBehindRadius = px; a.flags = if (px > 0) a.flags or f else a.flags and f.inv(); window.attributes = a
    }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); Theme.read(c) }
    private fun bars(light: Boolean) { val s = if (light) SystemBarStyle.light(0, 0) else SystemBarStyle.dark(0); enableEdgeToEdge(s, s); window.isNavigationBarContrastEnforced = false }
    /** After a setting changed. Empty means any of them. */
    fun applied(k: String) {
        if (k.isEmpty() || k == "statusBar") WindowCompat.getInsetsController(window, window.decorView).let { it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; if (Store.on("statusBar")) it.show(WindowInsetsCompat.Type.statusBars()) else it.hide(WindowInsetsCompat.Type.statusBars()) }
        // The phone only draws its own wallpaper when it can be seen.
        if (k.isEmpty() || k == "wallpaper") if (Store.str("wallpaper") == "Phone's own") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER) else window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    }

    override fun onStart() { super.onStart(); L.act = this; L.front = true; Widgets.listen(true); Clock.listen(this, true); Watch.stop() }
    override fun onResume() {
        super.onResume(); if (toHome()) return; Installs.check(); Apps.check(); Walls.poke(); Walls.checkLive(); Theme.read(resources.configuration); Walls.mist = Build.VERSION.SDK_INT >= 31 && windowManager.isCrossWindowBlurEnabled; L.act = this; passed?.let { passed = null; opened(it) }; size(); Perms.rev++; if (covered) { covered = false; L.returned() }; L.main.postDelayed({ settle() }, 250); settled()
    }
    override fun onPause() { super.onPause(); covered = true }
    override fun onStop() { super.onStop(); Store.flush(); if (L.act !== this) return; L.front = false; Widgets.listen(false); Clock.listen(this, false); Watch.update(this) }
    override fun onDestroy() { if (L.act === this) L.act = null; work.shutdown(); super.onDestroy() }

    /** Things that wait until nothing else needs you: the news after an update, and the daily look for a new one. */
    fun settled() { L.main.postDelayed({
        if (L.act !== this || covered || L.setup != null || L.pad != null || L.sheet != null || L.topWin != null) return@postDelayed; val v = BuildConfig.VERSION_NAME; val old = Store.memo["seen"]
        if (old != v) { Store.remember("seen", v); if (old != null && BuildConfig.NEWS.isNotEmpty() && !Locks.decoy) return@postDelayed L.openSheet("news") }; UpdateFlow.auto(this); notHome()
    }, 1500) }

    /** Opened as an ordinary app, everything looks right until you swipe up and land on the other home screen. Asks once a day. */
    private fun notHome() {
        val day = LocalDate.now().toString(); if (Apps.takesHome() || Locks.decoy || L.ask != null || Store.memo["homeAsk"] == day) return; Store.remember("homeAsk", day)
        L.ask(t("Make FluidLauncher your home screen?"), t("It isn't your home app yet, so swiping up or pressing home shows your other home screen."), Btn(t("Choose home app")) { ask(Perms.HOME) }, Btn(t("Not now")))
    }

    // ---------- being asked for something ----------
    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i); setIntent(i); if (i.action == Intent.ACTION_MAIN && i.hasCategory(Intent.CATEGORY_HOME)) { if (hasWindowFocus() && i.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT == 0) L.homePressed() else L.homeFrom() } else opened(i)
    }
    private fun opened(i: Intent) { if (L.setup != null && Setup.end.to != 0f) return; when (i.action) { Intent.ACTION_APPLICATION_PREFERENCES -> L.openSettings(); LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT, LauncherApps.ACTION_CONFIRM_PIN_APPWIDGET -> pin(i) } }
    /** Another app wants to put a shortcut or a widget on the home screen. */
    private fun pin(i: Intent) {
        val r = getSystemService(LauncherApps::class.java).getPinItemRequest(i)?.takeIf { it.isValid } ?: return; val s = r.shortcutInfo
        if (s != null) { val n = (s.shortLabel ?: s.longLabel ?: "").toString(); L.ask(t("Add “%s” to your home screen?", n), "", Btn(t("Add")) { if (runCatching { r.accept() }.getOrDefault(false)) { Apps.refresh(null); L.main.postDelayed({ L.add("s:${s.`package`}|${s.id}") }, 900) } else L.toast(t("The shortcut couldn't be added")) }, Btn(t("Cancel"))) }
        else r.getAppWidgetProviderInfo(this)?.let { w -> L.ask(t("Add “%s” to your home screen?", w.loadLabel(packageManager)), t("Then tap where it should go."), Btn(t("Add")) { widget(w) }, Btn(t("Cancel"))) }
    }
    private fun widget(w: AppWidgetProviderInfo) { L.closeAll(); L.editMode(true); if (!L.edit) return; val g = L.geo; val d = L.den; Widgets.offered = w
        L.place = Item(Item.newId("w"), Item.K.WIDGET, w = mutableListOf("sys:0|" + w.provider.flattenToString()), wh = ceil(w.minWidth / d / g.cw).toInt().coerceIn(1, g.cols) to ceil(w.minHeight / d / g.ch).toInt().coerceIn(1, g.rows)) }

    override fun onUserInteraction() { super.onUserInteraction(); Walls.poke() }
    @SuppressLint("RestrictedApi") override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode == KeyEvent.KEYCODE_ESCAPE) { if (e.action == KeyEvent.ACTION_UP) onBackPressedDispatcher.onBackPressed(); return true }; return super.dispatchKeyEvent(e) }
    fun hideKeys() { WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime()) }
    /** Pulls down the notifications. Android has no official way to do this, only one every phone has. */
    @SuppressLint("WrongConstant", "PrivateApi") fun shade(quick: Boolean) { runCatching { Class.forName("android.app.StatusBarManager").getMethod(if (quick) "expandSettingsPanel" else "expandNotificationsPanel").invoke(getSystemService("statusbar")) }.onFailure { L.toast(if (quick) t("This phone doesn't let apps open the quick settings") else t("This phone doesn't let apps open the notifications")) } }

    // ---------- permissions ----------
    private class Need(val ids: List<String>, val no: () -> Unit, val yes: () -> Unit)
    private var need: Need? = null; private var asked: String? = null; private var askedAt = 0L
    private val prompt = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> Perms.rev++
        // After two refusals Android answers for you, at once. Then the only way is the phone's settings.
        val id = asked; if (!ok && id != null && SystemClock.elapsedRealtime() - askedAt < 400) { asked = null; go(Perms.details(this)) } }
    private val page = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { Perms.rev++; if (asked == Perms.HOME && SystemClock.elapsedRealtime() - askedAt < 400 && !Apps.isHome()) { asked = null; go(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) } }
    private fun go(i: Intent) { runCatching { page.launch(i) }.recoverCatching { page.launch(Perms.details(this)) }.onFailure { L.toast(t("The phone has no page for this")) } }
    /** Opens the phone's own prompt or page for one permission. */
    fun ask(id: String) { asked = id; askedAt = SystemClock.elapsedRealtime(); val r = Perms.runtime(id); if (r != null && !Perms.has(this, id)) prompt.launch(r) else go(Perms.intent(this, id)) }

    /** Says what is missing and why, asks for each in turn, and then runs [yes], or [no] as soon as one is refused. */
    fun need(ids: List<String>, title: String, no: () -> Unit = {}, yes: () -> Unit) {
        val l = ids.filter { !Perms.has(this, it) }; if (l.isEmpty()) return yes()
        L.ask(title, l.mapNotNull { Perms.BY[it] }.joinToString("\n\n") { listOf(t(it.name) + ".", t(it.why), t(it.more), if (Perms.held(it.id)) t(Perms.GREY) else "").filter { s -> s.isNotEmpty() }.joinToString(" ") }, Btn(t("Continue")) { need = Need(l, no, yes); ask(l[0]) }, Btn(t("Not now"), f = no))
    }
    private fun settle() { val n = need ?: return; if (covered) return; val left = n.ids.filter { !Perms.has(this, it) }; when { left.isEmpty() -> { need = null; n.yes() }; asked in left || asked == null -> { need = null; n.no() }; else -> ask(left[0]) } }

    // ---------- files ----------
    private var photo: (Uri) -> Unit = {}; private var many: (List<Uri>) -> Unit = {}; private var target: (Uri?) -> Unit = {}; private var source: (Uri) -> Unit = {}
    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(photo) }
    private val pickMany = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) many(it) }
    private val pickOne = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(source) }
    private val create = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { target(it) }
    private fun files(f: () -> Unit) { runCatching(f).onFailure { L.toast(t("This phone has no app to choose files with")) } }

    /** Keeps a copy of a picture you pick, and gives its name. */
    fun pickPhoto(name: String? = null, side: Int = 1400, then: (String) -> Unit) {
        photo = { u -> work.execute { val n = if (name != null) Pics.keep(applicationContext, u, side, name) else Pics.keep(applicationContext, u, side); L.main.post { if (n == null) L.toast(t("That picture couldn't be read")) else then(n) } } }
        files { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    /** Copies a photo or video in for the background. */
    fun pickMedia(video: Boolean? = null, then: (Medium) -> Unit) {
        photo = { u -> L.toast(t("Adding it")); Media.add(applicationContext, u) { m, why -> if (m == null) L.toast(why) else { L.hideToast(); then(m) } } }
        files { pickPhoto.launch(PickVisualMediaRequest(when (video) { true -> ActivityResultContracts.PickVisualMedia.VideoOnly; false -> ActivityResultContracts.PickVisualMedia.ImageOnly; null -> ActivityResultContracts.PickVisualMedia.ImageAndVideo })) }
    }
    fun openMany(then: (List<Uri>) -> Unit) { many = then; files { pickMany.launch(arrayOf("*/*")) } }
    fun openBackup(then: () -> Unit = {}) { source = { Backup.open(applicationContext, it, then) }; files { pickOne.launch(arrayOf("*/*")) } }
    fun restoreCopy(f: java.io.File) = Backup.restoreCopy(f)
    fun saveTo(pass: CharArray?) {
        target = { u -> if (u == null) pass?.fill('0') else { L.toast(t("Saving the backup")); Backup.save(applicationContext, u, pass) { ok -> L.toast(if (ok) t("Backup saved") else t("The backup couldn't be saved there")) } } }
        files { create.launch("FluidLauncher ${LocalDate.now()}.flbackup") }
    }
}
