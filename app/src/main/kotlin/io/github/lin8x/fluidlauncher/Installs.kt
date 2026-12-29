package io.github.lin8x.fluidlauncher

import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.UserHandle
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf

/** Apps that are being downloaded, installed or updated right now, from any store, and how far they are. */
object Installs {
    /** How far it is, from 0 to 1, and whether the app was on the phone before. Android counts the download as the first part and the installing as the rest. */
    private class Now(val p: Float, val update: Boolean)
    private class Session(val pkg: String, val key: String, val update: Boolean, var seen: Float)
    private val now = mutableStateMapOf<String, Now>()
    private val ids = HashMap<Int, Session>()
    private lateinit var main: Handler
    private const val QUIET = 60_000L

    private fun key(pkg: String, u: UserHandle) = pkg + "@" + u.hashCode()
    fun of(pkg: String, u: UserHandle = Apps.me): Float? = now[key(pkg, u)]?.p
    /** Whether a store has begun with this app, even if nothing shows because it isn't moving. */
    fun busy(pkg: String, u: UserHandle) = key(pkg, u).let { k -> k in now || ids.values.any { it.key == k } }
    /** What stands in place of the name while it goes on. */
    fun word(pkg: String, u: UserHandle = Apps.me): String? = now[key(pkg, u)]?.let { if (it.p <= 0f) t("Waiting…") else if (it.update) t("Updating…") else if (it.p < .8f) t("Loading…") else t("Installing…") }

    fun open(la: LauncherApps, h: Handler) {
        main = h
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
        if (s.update && p == s.seen) return
        s.seen = p; now[s.key] = Now(p, s.update); main.removeCallbacksAndMessages(s)
        if (s.update) main.postAtTime({ hide(id) }, s, android.os.SystemClock.uptimeMillis() + if (p < .8f) QUIET else QUIET * 5)
    }
    private fun hide(id: Int) { val s = ids[id] ?: return; main.removeCallbacksAndMessages(s); now.remove(s.key) }

    /** For the pictures of the tests. */
    @androidx.annotation.VisibleForTesting fun show(pkg: String, p: Float?, update: Boolean = false) { val k = key(pkg, Apps.me); if (p == null) now.remove(k) else now[k] = Now(p, update) }

    /** Taken off the phone to save space, but one tap brings it back. */
    fun archived(a: App) = Build.VERSION.SDK_INT >= 35 && a.info?.applicationInfo?.isArchived == true
}
