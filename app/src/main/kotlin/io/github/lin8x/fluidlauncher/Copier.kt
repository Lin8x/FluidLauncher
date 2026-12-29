package io.github.lin8x.fluidlauncher

import android.accessibilityservice.AccessibilityService
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import io.github.lin8x.fluidlauncher.core.*

/**
 * Brings over the home screen of any launcher on the phone, by looking at it. Android keeps launchers' own data closed to other apps,
 * so this turns the pages the way a screen reader does and reads the names. It needs Accessibility access for a few seconds,
 * reads nothing but the launcher you chose, and switches itself off when it's done.
 */
object Copier {
    /** The launcher to copy, from tapping the button until it's done. */
    var from: ComponentName? = null; private set
    private var until = 0L; private var after: () -> Unit = {}

    /** Other home apps on this phone, the one in use first. */
    fun launchers(c: Context): List<ResolveInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME); val pm = c.packageManager; val now = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        return pm.queryIntentActivities(i, 0).filter { it.activityInfo.packageName != c.packageName && it.activityInfo.exported && it.priority >= 0 && it.activityInfo.packageName != "com.android.settings" }.distinctBy { it.activityInfo.packageName }.sortedBy { it.activityInfo.packageName != now }
    }
    /** Asks which launcher when there are several, says what will happen, and opens the phone's Accessibility page. */
    fun start(a: MainActivity, one: ResolveInfo? = null, then: () -> Unit) {
        val l = if (one != null) listOf(one) else launchers(a); if (l.isEmpty()) return Launcher.toast(t("There is no other home screen on this phone"))
        fun go(r: ResolveInfo) { wait(ComponentName(r.activityInfo.packageName, r.activityInfo.name), then); a.need(listOf(Perms.COPY), t("Copy the home screen of %s?", r.loadLabel(a.packageManager)), no = { stop() }) {} }
        if (l.size == 1) go(l[0]) else Launcher.ask(t("Which home screen?"), "", *(l.take(5).map { r -> Btn(r.loadLabel(a.packageManager).toString()) { go(r) } } + Btn(t("Cancel"))).toTypedArray())
    }
    fun wait(c: ComponentName, then: () -> Unit) { from = c; after = then; until = SystemClock.elapsedRealtime() + 600_000 }
    fun wanted() = from.takeIf { SystemClock.elapsedRealtime() < until }
    private fun stop() { if (!CopyService.busy) from = null }

    fun done(c: Context, pages: List<List<Seen>>, w: Float, h: Float) {
        from = null; runCatching { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Log.w(TAG, "can't come back", it) }
        val then = after; Launcher.main.postDelayed({ if (pages.all { it.isEmpty() }) Launcher.toast(t("Nothing could be read from that home screen")) else { val (rows, look) = SeenPages.rows(pages, w, h); Backup.moved(rows, look, then) } }, 700)
    }
}

class CopyService : AccessibilityService() {
    companion object { @Volatile var busy = false; private set }
    private var note: TextView? = null
    // Not used here. Android itself needs them to keep what this service reads up to date.
    override fun onAccessibilityEvent(e: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onDestroy() { busy = false; super.onDestroy() }

    override fun onServiceConnected() {
        // Switched on without being asked for: there is nothing to do, so it goes off again.
        val cn = Copier.wanted(); if (cn == null) return disableSelf(); if (busy) return; busy = true
        serviceInfo = serviceInfo.apply { packageNames = arrayOf(cn.packageName) }; banner()
        val b = getSystemService(WindowManager::class.java).let { if (android.os.Build.VERSION.SDK_INT >= 30) it.maximumWindowMetrics.bounds else Rect().also { r -> val p = android.graphics.Point(); @Suppress("DEPRECATION") it.defaultDisplay.getRealSize(p); r.set(0, 0, p.x, p.y) } }
        Thread({ val l = runCatching { copy(cn) }.onFailure { Log.w(TAG, "can't copy", it) }.getOrDefault(emptyList()); Launcher.main.post { note?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }; Copier.done(this, l, b.width().toFloat(), b.height().toFloat()); busy = false; disableSelf() } }, "copy").start()
    }
    private fun banner() {
        val d = resources.displayMetrics.density; val p = (16 * d).toInt(); val v = TextView(this).apply { text = t("Copying your home screen. Please don't touch the screen."); setTextColor(-1); textSize = 15f; setPadding(p, p / 2, p, p / 2); background = GradientDrawable().apply { setColor(0xee1c1c1f.toInt()); cornerRadius = 22 * d } }
        val l = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = (48 * d).toInt() }
        runCatching { getSystemService(WindowManager::class.java).addView(v, l); note = v }
    }

    // ---------- turning the pages ----------
    private lateinit var pkg: String
    private fun nap(ms: Long) = SystemClock.sleep(ms)
    private fun home(cn: ComponentName) { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    private fun root(): AccessibilityNodeInfo? { if (android.os.Build.VERSION.SDK_INT >= 33) clearCache(); for (i in 0..20) { rootInActiveWindow?.takeIf { it.packageName == pkg }?.let { return it }; nap(150) }; return null }
    private fun all(n: AccessibilityNodeInfo?, out: ArrayList<AccessibilityNodeInfo> = ArrayList(), depth: Int = 0): List<AccessibilityNodeInfo> { if (n == null || depth > 40 || out.size > 3000) return out; out += n; if (!widget(n)) for (i in 0 until n.childCount) all(n.getChild(i), out, depth + 1); return out }
    private fun box(n: AccessibilityNodeInfo) = Rect().also { n.getBoundsInScreen(it) }
    private fun widget(n: AccessibilityNodeInfo) = n.className?.contains("AppWidgetHostView") == true
    private fun turn(forward: Boolean): Boolean { val a = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        val n = all(root()).filter { it.isScrollable && it.actionList.any { x -> x.id == a } }.maxByOrNull { box(it).let { b -> b.width().toLong() * b.height() } } ?: return false; return n.performAction(a).also { nap(900) } }

    private fun copy(cn: ComponentName): List<List<Seen>> {
        pkg = cn.packageName; val folder = folderWords(); val apps = Apps.all.filter { it.shortcut == null && it.user == Apps.me }.map { it.label to it.key }; val used = HashSet<String>(); val pages = ArrayList<List<Seen>>(); val seen = HashSet<String>()
        home(cn); nap(1200); if (root() == null) return pages
        for (i in 0..25) { val was = look(apps, folder, used, false).map { it.sign }; if (!turn(false)) break
            // Before the first page some launchers have a news feed of another app. One step back leaves it.
            if (rootInActiveWindow?.packageName != pkg) { performGlobalAction(GLOBAL_ACTION_BACK); nap(900); if (rootInActiveWindow?.packageName != pkg) { home(cn); nap(1000) }; break }
            if (look(apps, folder, used, false).map { it.sign } == was) break }
        for (i in 0..25) { val l = look(apps, folder, used, true); if (l.isNotEmpty() && !seen.add(l.joinToString { it.sign })) break; pages += l; if (!turn(true) || rootInActiveWindow?.packageName != pkg) break }
        return pages
    }
    /** The word this launcher uses for a folder, in the phone's language, so that nothing else is ever tapped. */
    private fun folderWords(): List<String> { val out = arrayListOf("folder"); runCatching { val r = packageManager.getResourcesForApplication(pkg); for (n in listOf("folder_name_format_exact", "folder_name_format_overflow", "folder_name_format")) { val id = r.getIdentifier(n, "string", pkg); if (id != 0) out += r.getString(id).split(Regex("[^\\p{L}]+")).first { it.length > 2 }.lowercase() } }; return out.distinct() }

    private fun look(apps: List<Pair<String, String>>, folder: List<String>, used: HashSet<String>, deep: Boolean): List<Seen> {
        val r = root() ?: return emptyList(); val b = box(r); val out = ArrayList<Seen>(); val nodes = all(r).filter { it.isVisibleToUser }
        for (n in nodes) {
            val q = box(n); if (q.centerX() !in b.left until b.right || q.centerY() !in b.top until b.bottom || q.width() < 8) continue; val x = q.left.toFloat(); val y = q.top.toFloat(); val w = q.width().toFloat(); val h = q.height().toFloat()
            val text = n.text?.toString().orEmpty().trim(); val desc = n.contentDescription?.toString().orEmpty().trim()
            if (widget(n)) { provider(n, desc)?.let { out += Seen(desc, it, x, y, w, h, widget = true) }; continue }
            if (text.isEmpty() && desc.isEmpty() || !n.isClickable && !n.isLongClickable || w > b.width() * .5f || h > b.height() * .4f) continue
            val dock = generateSequence(n) { it.parent }.take(8).any { it.viewIdResourceName?.contains("hotseat") == true }; val app = SeenPages.match(text, desc, apps, used)
            val fold = app == null && folder.any { f -> desc.lowercase().split(Regex("[^\\p{L}]+")).contains(f) || n.viewIdResourceName?.contains("folder") == true }
            if (out.any { it.x <= x && it.y <= y && it.x + it.w >= x + w && it.y + it.h >= y + h }) continue
            if (fold) { val name = text.ifEmpty { desc.substringAfter(':', "").substringBeforeLast(',').trim() }; out += Seen(name, "", x, y, w, h, dock, inside = if (deep) open(n, apps) else emptyList()) }
            else if (app != null) { if (deep) used += app; out += Seen(text.ifEmpty { desc }, app, x, y, w, h, dock) } else if (n.isLongClickable && text.isNotEmpty()) out += Seen(text, "", x, y, w, h, dock)
        }
        return out
    }
    private fun open(n: AccessibilityNodeInfo, apps: List<Pair<String, String>>): List<Seen> {
        val before = all(root()).filter { it.isVisibleToUser }.map { it.text?.toString() + box(it) }.toSet(); if (!n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return emptyList(); nap(900); val out = LinkedHashMap<String, Seen>()
        for (i in 0..8) { val had = out.size; for (k in all(root()).filter { it.isVisibleToUser && it.isClickable }) { val s = k.text?.toString().orEmpty(); if (s + box(k) in before) continue; val a = SeenPages.match(s, k.contentDescription?.toString().orEmpty(), apps) ?: continue; out.getOrPut(a) { Seen(s, a, 0f, 0f, 1f, 1f) } }; if (out.size == had || !turn(true)) break }
        performGlobalAction(GLOBAL_ACTION_BACK); nap(700); return out.values.toList()
    }
    /** Which widget it is. A launcher shows its name, and what is in it belongs to its app. */
    private fun provider(n: AccessibilityNodeInfo, name: String): String? {
        fun owner(x: AccessibilityNodeInfo?, d: Int = 0): String? { if (x == null || d > 12) return null; x.packageName?.toString()?.takeIf { it != pkg }?.let { return it }; for (i in 0 until x.childCount) owner(x.getChild(i), d + 1)?.let { return it }; return null }
        val l = AppWidgetManager.getInstance(this).installedProviders; val o = owner(n); val same = l.filter { it.loadLabel(packageManager).equals(name, true) }
        return (same.firstOrNull { it.provider.packageName == o } ?: same.singleOrNull() ?: l.filter { it.provider.packageName == o }.singleOrNull())?.provider?.flattenToString()
    }
}
