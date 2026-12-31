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
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.lin8x.fluidlauncher.core.Can
import io.github.lin8x.fluidlauncher.core.Heal
import io.github.lin8x.fluidlauncher.core.Kinds
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * One app you can open. The key is "package/activity", with "@serial" after it in a work or other profile.
 * A pinned shortcut has the key "s:package|id".
 */
class App(val key: String, val label: String, val pkg: String, val cls: String, val user: UserHandle, val cat: String, val added: Long, val system: Boolean, val away: Boolean = false, val info: LauncherActivityInfo? = null, val shortcut: ShortcutInfo? = null, /** Changes with every update of the app. */ val stamp: String = "", /** Taken off the phone to save space, but one tap brings it back. */ val archived: Boolean = false)

val CATEGORIES = listOf("Suggestions", "Recently added", "Social", "Productivity", "Entertainment", "Photos and video", "Games", "IT tools", "Utilities", "Travel", "Health and fitness", "Books and news", "Information", "Finance", "Shopping", "Work", Kinds.OTHER)

@SuppressLint("StaticFieldLeak")
object Apps {
    var all by mutableStateOf<List<App>>(emptyList()); private set
    var by: Map<String, App> = emptyMap(); private set
    /** The apps whose files are on the phone right now, as [Installs.key]. */
    var here by mutableStateOf<Set<String>>(emptySet()); private set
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
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) { force = true; refresh(null) }
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = refresh(null)
            override fun onPackagesSuspended(p: Array<out String>, u: UserHandle) = refresh(null)
            override fun onPackagesUnsuspended(p: Array<out String>, u: UserHandle) = refresh(null)
            override fun onShortcutsChanged(p: String, s: MutableList<ShortcutInfo>, u: UserHandle) = refresh(null)
        }, main)
        Disk.read("apps").let { o -> if (o.optString("for") == phone() && o.optInt("kinds") == KINDS) o.optJSONObject("apps")?.let { m -> known = m.keys().asSequence().mapNotNull { k -> m.optJSONArray(k)?.takeIf { it.length() == 4 }?.let { k to Known(it.optString(0), it.optString(1), it.optString(2), it.optLong(3)) } }.toMap() } }
        Installs.open(la, main); refresh(null)
    }

    // What was read last time. Asking every app for its name takes seconds on a full phone, and it only changes with an update.
    private class Known(val stamp: String, val label: String, val cat: String, val added: Long)
    @Volatile private var known: Map<String, Known> = emptyMap()
    private fun phone() = Build.FINGERPRINT + "|" + c.resources.configuration.locales.toLanguageTags()
    /** An app's name from last time, while the apps are still being read. */
    fun nameBefore(k: String) = known[k]?.label.orEmpty()

    /** Back to the moment before the apps have been read, for the tests. */
    @androidx.annotation.VisibleForTesting fun lose() { by = emptyMap(); all = emptyList(); here = emptySet(); ready = false; Icons.trim(true) }

    private val again = Runnable { work.execute { val t = SystemClock.elapsedRealtime(); val l = read(); Log.i(TAG, "${l.size} apps read in ${SystemClock.elapsedRealtime() - t} ms, ${Icons.since()} ms after the start"); main.post { got(l) } } }
    fun refresh(pkg: String?) { if (pkg != null) { force = true; Icons.forget(pkg); IconPacks.changed(pkg) }; main.removeCallbacks(again); main.postDelayed(again, if (ready) 250 else 0) }

    /** True when everything has to be drawn again, even if the list is the same. */
    private var force = false
    private var sign: List<Any> = emptyList(); private var readAt = 0L

    /** Takes in what was read, and gives back how many icons had lost their app and found it again. */
    private fun got(l: List<App>): Int {
        readAt = SystemClock.elapsedRealtime(); val there = l.filter { it.shortcut == null }.mapTo(HashSet()) { Installs.key(it.pkg, it.user) }
        // An app is gone for a moment while it is being updated. Its icon and name stay, and a little later it is looked for again.
        val m = LinkedHashMap<String, App>(); for (a in by.values) if (Installs.key(a.pkg, a.user) !in there && Installs.busy(a.pkg, a.user)) m[a.key] = a
        if (m.isNotEmpty()) { main.removeCallbacks(again); main.postDelayed(again, 15_000) }; for (a in l) m[a.key] = a
        val now = m.values.map { listOf(it.key, it.stamp, it.label, it.away, it.archived) }; val healed = Launcher.heal(l.filter { it.shortcut == null }.mapTo(HashSet()) { it.key })
        if (ready && !force && healed == 0 && now == sign) return 0
        sign = now; force = false; here = l.filter { it.shortcut == null && !it.archived }.mapTo(HashSet()) { Installs.key(it.pkg, it.user) }; by = m; all = l.filter { it.shortcut == null }; val first = !ready; ready = true
        Launcher.appsChanged(first); if (first) main.postDelayed({ val keys = m.keys.toSet(); work.execute { Icons.sweep(keys) } }, 20_000)
        return healed
    }

    /** Android doesn't tell about every change while the launcher is in the background, so coming back looks again. Nothing is drawn when nothing changed. */
    fun check() { if (ready && SystemClock.elapsedRealtime() - readAt > 10_000) { main.removeCallbacks(again); main.postDelayed(again, 700) } }
    /** Looks for an app that seems to be gone, right now. */
    fun seek(k: String, then: (App?) -> Unit) = work.execute { val l = read(); main.post { force = true; got(l); then(Heal.to(k, by.keys)?.let { by[it] }) } }
    /** Reads every app and draws every icon again. [then] gets how many icons found their app again. */
    fun repair(then: (Int) -> Unit) = work.execute { known = emptyMap(); val l = read(); Icons.wipe(); main.post { Installs.again(); force = true; then(got(l)) } }

    fun key(cn: ComponentName, u: UserHandle) = cn.packageName + "/" + cn.className + if (u == me) "" else "@" + um.getSerialNumberForUser(u)

    private fun read(): List<App> {
        val out = ArrayList<App>(); val lang = phone(); val old = if (lang == knownFor) known else if (knownFor == null) known else emptyMap(); knownFor = lang; val now = HashMap<String, Known>()
        for (u in la.profiles) try {
            val quiet = u != me && um.isQuietModeEnabled(u)
            val can by lazy { abilities() }; val list = la.getActivityList(null, u); check(u != me || list.isNotEmpty()) { "no apps at all" }
            for (a in list) {
                if (a.componentName.packageName == c.packageName && u != me) continue
                val i = a.applicationInfo; val k = key(a.componentName, u); val st = Integer.toHexString((i.sourceDir ?: "").hashCode())
                val n = old[k]?.takeIf { it.stamp == st && st != "0" } ?: a.label?.toString()?.trim().orEmpty().ifEmpty { i.packageName }.let { Known(st, it, if (u != me) "Work" else category(i, it, can), a.firstInstallTime) }; now[k] = n
                out += App(k, n.label, i.packageName, a.componentName.className, u, n.cat, n.added, i.flags and ApplicationInfo.FLAG_SYSTEM != 0, quiet, a, stamp = st, archived = Installs.archived(i))
            }
            if (canPin() && !quiet && um.isUserUnlocked(u)) la.getShortcuts(LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED), u)?.forEach { s ->
                out += App("s:${s.`package`}|${s.id}", (s.shortLabel ?: s.longLabel ?: s.id).toString(), s.`package`, "", u, "", 0, false, false, null, s, s.lastChangedTimestamp.toString()).also { now[it.key] = Known(it.stamp, it.label, "", 0) }
            }
        } catch (e: Exception) { Log.w(TAG, "a profile can't be read", e); val had = out.mapTo(HashSet()) { it.key }; for (a in by.values) if (a.user == u && had.add(a.key)) { out += a; known[a.key]?.let { now[a.key] = it } } }
        if (now.size != old.size || now.any { (k, v) -> old[k].let { it == null || it != v } }) Disk.write("apps", JSONObject().put("for", lang).put("kinds", KINDS).put("apps", JSONObject(now.mapValues { (_, v) -> JSONArray(listOf(v.stamp, v.label, v.cat, v.added)) } as Map<*, *>)))
        known = now
        return out.distinctBy { it.key }.sortedBy { it.label.lowercase() }
    }

    private var knownFor: String? = null
    /** Goes up when apps are sorted into groups in a new way, so that every app is looked at again. */
    private const val KINDS = 2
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
    } catch (e: Exception) { Log.w(TAG, "can't open", e); refresh(a.pkg); false }

    fun info(a: App) { runCatching { la.startAppDetailsActivity(ComponentName(a.pkg, a.cls.ifEmpty { a.pkg }), a.user, null, null) } }
    fun uninstall(a: App): Boolean = runCatching {
        c.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.pkg, null)).putExtra(Intent.EXTRA_USER, a.user).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun isHome(): Boolean = c.getSystemService(RoleManager::class.java).let { it.isRoleAvailable(RoleManager.ROLE_HOME) && it.isRoleHeld(RoleManager.ROLE_HOME) } ||
        c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName == c.packageName

    /** True when pressing home opens this launcher, whatever the phone's settings say about it. */
    fun takesHome() = c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == c.packageName

    // ---------- what an app is for ----------
    private fun category(i: ApplicationInfo, label: String, can: Map<Can, Set<String>>): String {
        val says = when (i.category) {
            ApplicationInfo.CATEGORY_GAME -> "Games"
            ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> "Entertainment"
            ApplicationInfo.CATEGORY_IMAGE -> "Photos and video"
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_NEWS -> "Books and news"
            ApplicationInfo.CATEGORY_MAPS -> "Travel"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            else -> ""
        }
        val able = can.filterValues { i.packageName in it }.keys.toMutableSet()
        runCatching { c.packageManager.getPackageInfo(i.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet() }.getOrNull()?.let { p ->
            if ("android.permission.MANAGE_OWN_CALLS" in p) able += Can.CALLS
            if (listOf("READ_CONTACTS", "RECORD_AUDIO", "CAMERA").all { "android.permission.$it" in p }) able += Can.CHATS
            if ("android.permission.REQUEST_INSTALL_PACKAGES" in p || "android.permission.INSTALL_PACKAGES" in p) able += Can.INSTALLS
            if (p.any { it.startsWith("android.permission.health.") }) able += Can.HEALTH
        }
        return Kinds.of(says, able, label, i.packageName)
    }

    /** Which apps can do what. Asked once for a whole list, and only when there is a new app in it. */
    private fun abilities(): Map<Can, Set<String>> {
        val pm = c.packageManager
        fun view(u: String) = Intent(Intent.ACTION_VIEW, Uri.parse(u))
        fun main(k: String) = Intent(Intent.ACTION_MAIN).addCategory(k)
        fun opens(vararg l: Intent) = l.flatMapTo(HashSet()) { x -> runCatching { pm.queryIntentActivities(x, PackageManager.MATCH_ALL).map { it.activityInfo.packageName } }.getOrDefault(emptyList()) }
        fun serves(a: String) = runCatching { pm.queryIntentServices(Intent(a), 0).mapTo(HashSet()) { it.serviceInfo.packageName } }.getOrDefault(HashSet())
        fun type(m: String) = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://x/y"), m)
        // An app that opens every kind of file says nothing about books.
        val any = opens(type("application/x-nothing-at-all"))
        return mapOf(
            Can.VPN to serves("android.net.VpnService"), Can.TEXTS to opens(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))) + opens(Intent(Intent.ACTION_DIAL)), Can.BROWSES to opens(view("https://example.org").addCategory(Intent.CATEGORY_BROWSABLE)),
            Can.BOOKS to opens(type("application/epub+zip"), type("application/x-mobipocket-ebook"), type("application/vnd.comicbook+zip")) - any, Can.CAMERA to opens(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)), Can.PICTURES to opens(main(Intent.CATEGORY_APP_GALLERY)),
            Can.PLAYS to opens(main(Intent.CATEGORY_APP_MUSIC)) + serves("android.media.browse.MediaBrowserService"), Can.CALENDAR to opens(main(Intent.CATEGORY_APP_CALENDAR)), Can.MAIL to opens(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))), Can.MAPS to opens(view("geo:0,0")),
            Can.SUMS to opens(main(Intent.CATEGORY_APP_CALCULATOR)), Can.ALARMS to opens(Intent(AlarmClock.ACTION_SHOW_ALARMS)), Can.FILES to opens(main("android.intent.category.APP_FILES")), Can.PAYS to serves("android.nfc.cardemulation.action.HOST_APDU_SERVICE"),
            Can.TYPES to serves("android.view.InputMethod"), Can.HOME to opens(main(Intent.CATEGORY_HOME)),
        )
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
