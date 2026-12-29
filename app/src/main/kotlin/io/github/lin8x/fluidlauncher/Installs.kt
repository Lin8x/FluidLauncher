package io.github.lin8x.fluidlauncher

import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf

/** Apps that are being downloaded, installed or updated right now, from any store, and how far they are. */
object Installs {
    /** From 0 to 1 for each package. Android counts the download as the first part and the installing as the rest. */
    private val now = mutableStateMapOf<String, Float>()
    private val ids = HashMap<Int, String>()

    fun of(pkg: String): Float? = now[pkg]
    fun word(p: Float) = if (p <= 0f) t("Waiting…") else if (p < .8f) t("Loading…") else t("Installing…")

    fun open(la: LauncherApps, main: Handler) {
        fun info(id: Int) = runCatching { la.allPackageInstallerSessions.firstOrNull { it.sessionId == id } }.getOrNull()
        /** Stores leave sessions behind that never go on. Only the ones being worked on count. */
        fun see(i: PackageInstaller.SessionInfo) { val p = i.appPackageName ?: return; if (i.isActive) { ids[i.sessionId] = p; now[p] = i.progress.coerceIn(0f, 1f) } else drop(i.sessionId) }
        val got = object : PackageInstaller.SessionCallback() {
            override fun onCreated(id: Int) { info(id)?.let(::see) }
            override fun onBadgingChanged(id: Int) { info(id)?.let(::see) }
            override fun onActiveChanged(id: Int, active: Boolean) { if (active) info(id)?.let(::see) else drop(id) }
            override fun onProgressChanged(id: Int, progress: Float) { val p = ids[id]; if (p == null) info(id)?.let(::see) else now[p] = progress.coerceIn(0f, 1f) }
            override fun onFinished(id: Int, success: Boolean) { val p = ids[id]; drop(id); Apps.refresh(p) }
        }
        runCatching { la.registerPackageInstallerSessionCallback({ main.post(it) }, got); la.allPackageInstallerSessions.forEach(::see) }.onFailure { Log.w(TAG, "can't follow installs", it) }
    }
    /** For the pictures of the tests. */
    @androidx.annotation.VisibleForTesting fun show(pkg: String, p: Float?) { if (p == null) now.remove(pkg) else now[pkg] = p }
    private fun drop(id: Int) { val p = ids.remove(id) ?: return; if (p !in ids.values) now.remove(p) }

    /** Taken off the phone to save space, but one tap brings it back. */
    fun archived(a: App) = Build.VERSION.SDK_INT >= 35 && a.info?.applicationInfo?.isArchived == true
}
