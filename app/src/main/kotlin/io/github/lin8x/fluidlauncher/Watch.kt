package io.github.lin8x.fluidlauncher

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.lin8x.fluidlauncher.ui.*

/**
 * Covers locked apps that were opened from somewhere else: a notification, a link, the recent apps.
 * It only looks while another app is in front, and only with "Anywhere" on and both permissions given.
 */
object Watch {
    private const val EVERY = 600L
    private var thread: HandlerThread? = null; private var h: Handler? = null; private var since = 0L; private var cur = ""

    fun wanted(c: Context) = Store.str("lockReach") == "Anywhere" && Locks.hasPin && Locks.locked.isNotEmpty() && Perms.has(c, Perms.USAGE) && Perms.has(c, Perms.OVERLAY)
    fun update(c: Context) {
        if (Launcher.front || !wanted(c) || !c.getSystemService(PowerManager::class.java).isInteractive) return stop(); if (thread != null) return
        val a = c.applicationContext; val m = a.getSystemService(UsageStatsManager::class.java); since = System.currentTimeMillis() - 1500; val t = HandlerThread("watch").also { it.start(); thread = it }; val k = Handler(t.looper); h = k
        k.post(object : Runnable { override fun run() {
            val now = System.currentTimeMillis(); val e = runCatching { m.queryEvents(since, now) }.getOrNull(); var top: String? = null; val x = UsageEvents.Event()
            while (e != null && e.hasNextEvent()) { e.getNextEvent(x); since = maxOf(since, x.timeStamp + 1); if (x.eventType == UsageEvents.Event.ACTIVITY_RESUMED) top = x.packageName }
            if (top != null) { val p = top; Launcher.main.post { if (thread === t) seen(a, p) } }; if (thread === t) k.postDelayed(this, EVERY)
        } })
    }
    fun stop() { thread?.quitSafely(); thread = null; h = null }

    /** The locked app a package belongs to. */
    private fun lockOf(p: String) = Locks.locked.firstOrNull { it.startsWith("$p/") && '@' !in it }
    private fun seen(c: Context, p: String) {
        if (p == c.packageName) return; if (p != cur) { lockOf(cur)?.let { Locks.left(it) }; cur = p }
        val k = lockOf(p) ?: return; if (Locks.needs(k)) runCatching { c.startActivity(Intent(c, LockActivity::class.java).putExtra("app", k).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
    }
    /** The launcher itself opened an app. What was open before counts as left. */
    fun opened(p: String) { if (p != cur) lockOf(cur)?.let { Locks.left(it) }; cur = p }
}

/** The PIN pad over a locked app. The app stays covered until the PIN is right. */
class LockActivity : ComponentActivity() {
    private var app by mutableStateOf("")
    override fun onCreate(b: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.auto(0, 0) { Theme.dark }, SystemBarStyle.auto(0, 0) { Theme.dark }); super.onCreate(b); window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        app = intent.getStringExtra("app").orEmpty(); if (app.isEmpty()) return finish(); onBackPressedDispatcher.addCallback(this) { home() }
        setContent {
            val d = LocalDensity.current; val bars = WindowInsets.systemBars; val top = bars.getTop(d) / d.density; val low = bars.getBottom(d) / d.density; var ok by remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalDensity provides Density(d.density, 1f)) { Box(Modifier.fillMaxSize().background(Pal.g).onSizeChanged { Launcher.den = d.density; Launcher.W = it.width / d.density; Launcher.H = it.height / d.density; ok = true }) {
                SideEffect { Launcher.inT = top; Launcher.inB = low }; if (!ok || app.isEmpty()) return@Box; val k = app; var fake by remember(k) { mutableStateOf(Store.str("lockFace") == "Fake error") }
                val q = remember(k) { val yes = { Locks.opened(k); finish() }; PadReq(Launcher.nameOf(k), t("Type your PIN to open it"), k, cancel = { home() }, bio = yes) { v, q -> Locks.check(v) { r -> q.busy = false; when (r) { Locks.Try.OK -> yes(); Locks.Try.DECOY -> { Locks.enter(); home() }; Locks.Try.EXIT -> { Locks.leave(); home() }; Locks.Try.NO -> q.wrong(t("Wrong PIN")) } } } }
                if (fake) Frozen(k, { home() }) { fake = false } else Pad(q, false, own = true, top = top)
            } }
        }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); app = i.getStringExtra("app") ?: app }
    private fun home() { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
}
