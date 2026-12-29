package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/**
 * One app you can open. The key is "package/activity", with "@serial" after it in a work or other profile.
 * A pinned shortcut has the key "s:package|id".
 */
class App(val key: String, val label: String, val pkg: String, val cls: String, val user: UserHandle, val cat: String, val added: Long, val system: Boolean, val away: Boolean = false, val info: LauncherActivityInfo? = null, val shortcut: ShortcutInfo? = null)

val CATEGORIES = listOf("Suggestions", "Recently added", "Social", "Productivity", "Entertainment", "Photos and video", "Games", "Utilities", "Travel", "Health and fitness", "Information", "Finance", "Shopping", "Work")

@SuppressLint("StaticFieldLeak")
object Apps {
    var all by mutableStateOf<List<App>>(emptyList()); private set
    var by: Map<String, App> = emptyMap(); private set
    /** True once the list has been read for the first time. */
    var ready by mutableStateOf(false); private set
    private lateinit var c: Context
    private lateinit var la: LauncherApps
    private lateinit var um: UserManager
    private val main = Handler(Looper.getMainLooper())
    private val work = Executors.newSingleThreadExecutor { Thread(it, "apps") }
    val me: UserHandle = Process.myUserHandle()

    fun open(ctx: Context) {
        c = ctx; la = c.getSystemService(LauncherApps::class.java); um = c.getSystemService(UserManager::class.java)
        // The launcher draws its own sign on apps that were archived, in the shape of the icon.
        if (android.os.Build.VERSION.SDK_INT >= 35) runCatching { la.setArchiveCompatibility(LauncherApps.ArchiveCompatibilityParams().apply { setEnableIconOverlay(false); setEnableUnarchivalConfirmation(true) }) }
        la.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) { refresh(p); Launcher.uninstalled(p, u) }
            override fun onPackageAdded(p: String, u: UserHandle) = refresh(p)
            override fun onPackageChanged(p: String, u: UserHandle) = refresh(p)
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = refresh(null)
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = refresh(null)
            override fun onPackagesSuspended(p: Array<out String>, u: UserHandle) = refresh(null)
            override fun onPackagesUnsuspended(p: Array<out String>, u: UserHandle) = refresh(null)
            override fun onShortcutsChanged(p: String, s: MutableList<ShortcutInfo>, u: UserHandle) = refresh(null)
        }, main)
        Installs.open(la, main); refresh(null)
    }

    /** Back to the moment before the apps have been read, for the tests. */
    @androidx.annotation.VisibleForTesting fun lose() { by = emptyMap(); all = emptyList(); ready = false; Icons.trim(true) }

    private val again = Runnable { work.execute { val l = read(); main.post { got(l) } } }
    fun refresh(pkg: String?) { if (pkg != null) { Icons.forget(pkg); IconPacks.changed(pkg) }; main.removeCallbacks(again); main.postDelayed(again, if (ready) 250 else 0) }

    private fun got(l: List<App>) {
        // An app is gone for a moment while it is being updated. Its icon and name stay.
        val m = LinkedHashMap<String, App>(); for (a in by.values) if (Installs.busy(a.pkg, a.user)) m[a.key] = a; for (a in l) m[a.key] = a
        by = m; all = l.filter { it.shortcut == null }; val first = !ready; ready = true
        Launcher.appsChanged(first)
    }

    fun key(cn: ComponentName, u: UserHandle) = cn.packageName + "/" + cn.className + if (u == me) "" else "@" + um.getSerialNumberForUser(u)

    private fun read(): List<App> {
        val out = ArrayList<App>()
        for (u in la.profiles) try {
            val quiet = u != me && um.isQuietModeEnabled(u)
            for (a in la.getActivityList(null, u)) {
                if (a.componentName.packageName == c.packageName && u != me) continue
                val i = a.applicationInfo
                out += App(key(a.componentName, u), a.label?.toString()?.trim().orEmpty().ifEmpty { i.packageName }, i.packageName, a.componentName.className, u,
                    if (u != me) "Work" else category(i), a.firstInstallTime, i.flags and ApplicationInfo.FLAG_SYSTEM != 0, quiet, a)
            }
            if (canPin() && !quiet && um.isUserUnlocked(u)) la.getShortcuts(LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED), u)?.forEach { s ->
                out += App("s:${s.`package`}|${s.id}", (s.shortLabel ?: s.longLabel ?: s.id).toString(), s.`package`, "", u, "", 0, false, false, null, s)
            }
        } catch (e: Exception) { Log.w(TAG, "a profile can't be read", e) }
        return out.distinctBy { it.key }.sortedBy { it.label.lowercase() }
    }

    fun canPin() = runCatching { la.hasShortcutHostPermission() }.getOrDefault(false)

    /** The long-press shortcuts an app offers. */
    fun shortcuts(a: App): List<ShortcutInfo> = if (!canPin() || a.shortcut != null) emptyList() else runCatching {
        la.getShortcuts(LauncherApps.ShortcutQuery().setPackage(a.pkg).setActivity(ComponentName(a.pkg, a.cls)).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST), a.user)
    }.getOrNull().orEmpty().filter { it.isEnabled }.sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank })).take(4)
    fun open(s: ShortcutInfo, r: Rect?, o: Bundle?) = runCatching { la.startShortcut(s, r, o) }.isSuccess
    fun shortcutIcon(s: ShortcutInfo, dpi: Int) = runCatching { la.getShortcutIconDrawable(s, dpi) }.getOrNull()
    fun pinned(pkg: String, u: UserHandle): List<String> = by.values.filter { it.shortcut != null && it.pkg == pkg && it.user == u }.map { it.shortcut!!.id }
    /** Keeps the phone's list of pinned shortcuts the same as what is on the home screens. */
    fun unpin(key: String) { val a = by[key] ?: return; val s = a.shortcut ?: return; runCatching { la.pinShortcuts(a.pkg, pinned(a.pkg, a.user) - s.id, a.user) }; refresh(null) }

    fun start(a: App, r: Rect?, o: Bundle?): Boolean = try {
        if (a.shortcut != null) la.startShortcut(a.shortcut, r, o) else la.startMainActivity(ComponentName(a.pkg, a.cls), a.user, r, o)
        true
    } catch (e: Exception) { Log.w(TAG, "can't open", e); false }

    fun info(a: App) { runCatching { la.startAppDetailsActivity(ComponentName(a.pkg, a.cls.ifEmpty { a.pkg }), a.user, null, null) } }
    fun uninstall(a: App): Boolean = runCatching {
        c.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.pkg, null)).putExtra(Intent.EXTRA_USER, a.user).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun isHome(): Boolean = c.getSystemService(RoleManager::class.java).let { it.isRoleAvailable(RoleManager.ROLE_HOME) && it.isRoleHeld(RoleManager.ROLE_HOME) } ||
        c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName == c.packageName

    /** True when pressing home opens this launcher, whatever the phone's settings say about it. */
    fun takesHome() = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName

    // ---------- what an app is for ----------
    private val WORDS = listOf(
        "Finance" to "bank|wallet|budget|money|finance|crypto|invest|stock|pay|tax", "Shopping" to "shop|store|market|deliver|mall|sale", "Health and fitness" to "health|fitness|workout|yoga|medic|sleep|steps|running",
        "Travel" to "map|travel|transit|flight|hotel|taxi|metro|navig|bike|ride|train|compass", "Photos and video" to "camera|photo|gallery|video|image|picture", "Entertainment" to "music|podcast|radio|movie|audio|player|stream|tv",
        "Social" to "messag|chat|social|contact|dialer|phone|mms|sms|call|meet", "Productivity" to "mail|calendar|note|office|docs|sheet|task|file|document|drive|remind|keep", "Information" to "weather|news|read|book|dictionary|wiki|learn|recipe",
        "Games" to "game|puzzle|chess|arcade",
    ).map { (k, v) -> k to Regex("(^|[^a-z])($v)") }

    private fun category(i: ApplicationInfo): String = when (i.category) {
        ApplicationInfo.CATEGORY_GAME -> "Games"
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Entertainment"
        ApplicationInfo.CATEGORY_IMAGE -> "Photos and video"
        ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        ApplicationInfo.CATEGORY_NEWS -> "Information"
        ApplicationInfo.CATEGORY_MAPS -> "Travel"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
        else -> { val s = (i.packageName + " " + (runCatching { i.loadLabel(c.packageManager) }.getOrNull() ?: "")).lowercase(); WORDS.firstOrNull { it.second.containsMatchIn(s) }?.first ?: "Utilities" }
    }

    /** The app the phone uses for something, like "phone" or "browser". Null when it has none or can't decide. */
    fun forUse(use: String): App? {
        val i = when (use) {
            "phone" -> Intent(Intent.ACTION_DIAL)
            "browser" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org")).addCategory(Intent.CATEGORY_BROWSABLE)
            "messages" -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
            "music" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "photos" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
            "calendar" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            "clock" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            "mail" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL)
            "maps" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)
            "contacts" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS)
            "calculator" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            "files" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, "android.intent.category.APP_FILES")
            "store" -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MARKET)
            "settings" -> Intent(android.provider.Settings.ACTION_SETTINGS)
            else -> return null
        }
        val pm = c.packageManager; fun mine(pkg: String) = all.firstOrNull { it.pkg == pkg && it.user == me }
        pm.resolveActivity(i, 0)?.activityInfo?.packageName?.let { mine(it) }?.let { return it }
        return pm.queryIntentActivities(i, 0).firstNotNullOfOrNull { mine(it.activityInfo.packageName) }
    }
}
