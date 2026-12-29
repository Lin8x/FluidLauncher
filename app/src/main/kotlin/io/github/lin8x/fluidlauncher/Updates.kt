package io.github.lin8x.fluidlauncher

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lin8x.fluidlauncher.core.Release
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.random.Random

/** The signing certificate, shown in About and checked before an update is installed. */
object SigningKey {
    val OFFICIAL = BuildConfig.OFFICIAL_CERT_SHA256.lowercase(Locale.ROOT)
    fun hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    fun installed(c: Context): String = runCatching { hex(c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!.apkContentsSigners[0].toByteArray()) }.getOrDefault("")
    /** The package name and certificate of an APK file, both empty when it isn't validly signed. */
    fun of(c: Context, f: File): Pair<String, String> = runCatching { val i = c.packageManager.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES)!!; val s = i.signingInfo!!.apkContentsSigners; require(s.size == 1); i.packageName to hex(s[0].toByteArray()) }.getOrDefault("" to "")
    fun isOfficial(h: String) = OFFICIAL.length == 64 && h == OFFICIAL
}

/**
 * Updates from the project's releases page. It downloads the APK, checks its size, its SHA-256 against SHA256SUMS and its signing certificate
 * against the official one, and hands it to Android's installer, which always asks. Copies from a store leave all of this to the store.
 */
object Updates {
    private const val API = "https://api.github.com/repos/" + BuildConfig.REPO
    private val HOSTS = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")
    class Stop(val why: String) : Exception(why)

    /** True when the app that installed this copy also updates it. */
    fun managed(c: Context): Boolean {
        if (BuildConfig.STORE) return true
        val by = runCatching { if (Build.VERSION.SDK_INT >= 30) c.packageManager.getInstallSourceInfo(c.packageName).installingPackageName else @Suppress("DEPRECATION") c.packageManager.getInstallerPackageName(c.packageName) }.getOrNull()
        return by != null && by != c.packageName && by != "com.android.shell" && !by.endsWith(".packageinstaller")
    }

    private fun link(u: URL) = (u.openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 60_000; setRequestProperty("User-Agent", "FluidLauncher-updater") }
    private fun text(u: String): String { val c = link(URL(u)); try { if (c.responseCode != 200) error("HTTP ${c.responseCode}"); return c.inputStream.use { String(it.readBytes()) } } finally { c.disconnect() } }

    /** The newest release, when it is newer than this copy. */
    fun check(beta: Boolean): Release? {
        val l = JSONArray(text("$API/releases?per_page=20"))
        return (0 until l.length()).mapNotNull { Release.of(l.getJSONObject(it), BuildConfig.REPO) }.filter { beta || !it.test }.maxWithOrNull { a, b -> if (Release.newer(a.version, b.version)) 1 else if (Release.newer(b.version, a.version)) -1 else 0 }?.takeIf { Release.newer(it.version, BuildConfig.VERSION_NAME) }
    }

    fun download(c: Context, r: Release, progress: (Long) -> Unit): File {
        val bad = t("The download didn't work. Try again."); val dir = File(c.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }; val out = File(dir, Release.APK); val sums = text(r.sums); var u = URL(r.apk); var hash: String? = null
        for (hop in 0..4) {
            if (u.protocol != "https" || u.host.lowercase(Locale.ROOT) !in HOSTS || u.userInfo != null) throw Stop(bad)
            val k = link(u); k.instanceFollowRedirects = false
            try {
                val code = k.responseCode; if (code in listOf(301, 302, 303, 307, 308)) { u = URL(u, k.getHeaderField("Location") ?: throw Stop(bad)); continue }; if (code != 200) throw Stop(bad)
                val md = MessageDigest.getInstance("SHA-256"); var done = 0L; var told = 0L
                k.inputStream.use { i -> out.outputStream().use { o -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; done += n; if (done > r.size) throw Stop(bad); md.update(b, 0, n); o.write(b, 0, n); if (done - told > r.size / 100) { told = done; progress(done) } } } }
                if (done != r.size) throw Stop(bad); hash = md.digest().joinToString("") { "%02x".format(it) }
            } finally { k.disconnect() }
            break
        }
        val why = when { hash == null -> bad; hash != Release.sum(sums, Release.APK) || r.digest.isNotEmpty() && hash != r.digest -> t("The file isn't the one that was released, so it was deleted."); else -> wrong(c, out) }
        if (why != null) { out.delete(); throw Stop(why) }; return out
    }

    private fun wrong(c: Context, f: File): String? {
        val (pkg, cert) = SigningKey.of(c, f); val pm = c.packageManager
        if (pkg != c.packageName || !SigningKey.isOfficial(cert)) return t("The file isn't signed with the official key, so it was deleted.")
        if (cert != SigningKey.installed(c)) return t("Your copy isn't an official build, so it can't be updated from here.")
        return if (runCatching { pm.getPackageArchiveInfo(f.path, 0)!!.longVersionCode > pm.getPackageInfo(c.packageName, 0).longVersionCode }.getOrDefault(false)) null else t("The file isn't newer than what you have.")
    }

    fun install(c: Context, f: File) {
        val pi = c.packageManager.packageInstaller; val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED) }
        val id = pi.createSession(p)
        pi.openSession(id).use { s -> s.openWrite(Release.APK, 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            s.commit(PendingIntent.getBroadcast(c, id, Intent(c, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0).intentSender) }
    }
}

/** What the update sheet and About show, step by step. */
object UpdateFlow {
    sealed interface Phase {
        data object Idle : Phase
        data object Checking : Phase
        data object UpToDate : Phase
        class Loading(val part: Float) : Phase
        data object Ready : Phase
        class Failed(val why: String) : Phase
    }
    var phase by mutableStateOf<Phase>(Phase.Idle); private set
    var release by mutableStateOf<Release?>(null); private set
    private var file: File? = null; private val work = Executors.newSingleThreadExecutor { Thread(it, "updates") }; private val main = Handler(Looper.getMainLooper())
    private val busy get() = phase is Phase.Checking || phase is Phase.Loading
    private const val HOUR = 3_600_000L

    /** About once a day, a little earlier or later for everyone, so not every phone asks at the same moment. */
    fun auto(c: Context) {
        if (busy || !Store.on("autoUpdate") || Locks.decoy || Updates.managed(c)) return; val now = System.currentTimeMillis(); if (now < (Store.memo["nextCheck"]?.toLongOrNull() ?: 0)) return
        Store.remember("nextCheck", (now + 23 * HOUR + Random.nextLong(0, 2 * HOUR)).toString()); look(false)
    }
    fun checkNow(@Suppress("UNUSED_PARAMETER") c: Context) { if (!busy) look(true) }
    private fun look(asked: Boolean) {
        val beta = Store.on("beta"); phase = Phase.Checking
        work.execute { val r = runCatching { Updates.check(beta) }.onFailure { Log.w(TAG, "no update check", it) }
            main.post { when { r.isFailure -> phase = if (asked) Phase.Failed(t("Couldn't check. Are you online?")) else Phase.Idle; r.getOrNull() == null -> { release = null; phase = Phase.UpToDate }
                else -> { val n = r.getOrNull()!!; release = n; phase = Phase.Idle; if (asked || Store.memo["offered"] != n.version && Launcher.front && Launcher.topWin == null && Launcher.setup == null && Launcher.sheet == null && Launcher.pad == null) { Store.remember("offered", n.version); open() } } } } }
    }
    fun open() { if (release != null) Launcher.openSheet("update") }

    fun update(a: Activity) {
        val r = release ?: return; if (busy) return; if (file != null) return install(a); val c = a.applicationContext; phase = Phase.Loading(0f)
        work.execute { val f = runCatching { Updates.download(c, r) { n -> main.post { if (phase is Phase.Loading) phase = Phase.Loading(n.toFloat() / r.size) } } }.onFailure { Log.w(TAG, "no update", it) }
            main.post { f.onSuccess { file = it; phase = Phase.Ready; install(a) }.onFailure { phase = Phase.Failed((it as? Updates.Stop)?.why ?: t("The download didn't work. Try again.")) } } }
    }
    fun install(a: Activity) {
        val f = file ?: return; val go = { Backup.keep(); Store.flush(); Disk.flush(); runCatching { Updates.install(a, f) }.onFailure { failed(t("Android couldn't open the update.")) }; Unit }
        if (a.packageManager.canRequestPackageInstalls()) go() else (a as? MainActivity)?.need(listOf(Perms.INSTALL), t("Install the update?")) { go() }
    }
    fun failed(why: String) { phase = Phase.Failed(why); file = null }
}

/** Android's installer reports here. When it wants a yes from you, this shows its question. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> { val ask = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_INTENT); if (ask != null) runCatching { (Launcher.act ?: c).startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateFlow.failed(t("The update was cancelled."))
            else -> { Log.w(TAG, "install: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)); UpdateFlow.failed(t("Android couldn't install the update.")) }
        }
    }
}
