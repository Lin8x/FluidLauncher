package io.github.lin8x.fluidlauncher

import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.UserHandle
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import io.github.lin8x.fluidlauncher.core.Moves

/** Apps that are being downloaded, installed or updated right now, from any store, and how far they are. */
object Installs {
    /** How far it is, from 0 to 1, and whether the app was on the phone before. Android counts the download as the first part and the installing as the rest. */
    private class Now(val p: Float, val update: Boolean)
    private class Session(val pkg: String, val key: String, val update: Boolean, var seen: Float) { val moves = Moves(seen); var shown = false }
    private val now = mutableStateMapOf<String, Now>()
    private val ids = HashMap<Int, Session>()
    private lateinit var main: Handler
    private const val QUIET = 300_000L
    private var la: LauncherApps? = null

    private fun key(pkg: String, u: UserHandle) = pkg + "@" + u.hashCode()
    fun of(pkg: String, u: UserHandle = Apps.me): Float? = now[key(pkg, u)]?.p
    /** Whether a store has begun with this app, even if nothing shows because it isn't moving. */
    fun busy(pkg: String, u: UserHandle) = key(pkg, u).let { k -> k in now || ids.values.any { it.key == k } }
    /** What stands in place of the name while it goes on. */
    fun word(pkg: String, u: UserHandle = Apps.me): String? = now[key(pkg, u)]?.let { if (it.p <= 0f) t("Waiting…") else if (it.update) t("Updating…") else if (it.p < .8f) t("Loading…") else t("Installing…") }

    fun open(la: LauncherApps, h: Handler) {
        main = h; this.la = la
        fun info(id: Int) = runCatching { la.allPackageInstallerSessions.firstOrNull { it.sessionId == id } }.getOrNull()
        /** Stores leave sessions behind that never go on. Only the ones being worked on count. */
        fun see(i: PackageInstaller.SessionInfo) {
            val p = i.appPackageName ?: return; if (!i.isActive) return hide(i.sessionId); val v = i.progress.coerceIn(0f, 1f)
            val s = ids.getOrPut(i.sessionId) { Session(p, key(p, i.user), runCatching { la.getApplicationInfo(p, 0, i.user) }.getOrNull() != null, v) }; show(i.sessionId, s, v)
        }
        val got = object : PackageInstaller.SessionCallback() {
            override fun onCreated(id: Int) { info(id)?.let(::see) }
            override fun onBadgingChanged(id: Int) { info(id)?.let(::see) }
            override fun onActiveChanged(id: Int, active: Boolean) { if (active) info(id)?.let(::see) else hide(id) }
            override fun onProgressChanged(id: Int, progress: Float) { val s = ids[id]; if (s == null) info(id)?.let(::see) else show(id, s, progress.coerceIn(0f, 1f)) }
            override fun onFinished(id: Int, success: Boolean) { val p = ids[id]?.pkg; hide(id); ids.remove(id); Apps.refresh(p) }
        }
        runCatching { la.registerPackageInstallerSessionCallback({ main.post(it) }, got); la.allPackageInstallerSessions.forEach(::see) }.onFailure { Log.w(TAG, "can't follow installs", it) }
    }
    /** Stores also open updates long before they start, or leave them half done. So an app that is already there only shows one that moves. */
    private fun show(id: Int, s: Session, p: Float) {
        val t = android.os.SystemClock.uptimeMillis(); if (s.update) { if (p == s.seen) return; if (s.moves.at(t, p)) s.shown = true }
        s.seen = p; if (s.update && !s.shown) return
        now[s.key] = Now(p, s.update); main.removeCallbacksAndMessages(s)
        main.postAtTime({ hide(id) }, s, t + if (s.update) s.moves.quiet else QUIET)
    }
    private fun hide(id: Int) { val s = ids[id] ?: return; s.shown = false; main.removeCallbacksAndMessages(s); now.remove(s.key) }

    /** Android doesn't tell about everything while the launcher is in the background. What has ended meanwhile goes away. */
    fun check() { val l = runCatching { la?.allPackageInstallerSessions }.getOrNull() ?: return; val on = l.filter { it.isActive }.map { it.sessionId }.toSet(); for (id in ids.keys.toList()) if (id !in on) { hide(id); if (l.none { it.sessionId == id }) ids.remove(id) } }

    /** For the pictures of the tests. */
    @androidx.annotation.VisibleForTesting fun show(pkg: String, p: Float?, update: Boolean = false) { val k = key(pkg, Apps.me); if (p == null) now.remove(k) else now[k] = Now(p, update) }

    /** Taken off the phone to save space, but one tap brings it back. */
    fun archived(a: App) = Build.VERSION.SDK_INT >= 35 && a.info?.applicationInfo?.isArchived == true
}
