package io.github.lin8x.fluidlauncher

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ScrollView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lin8x.fluidlauncher.core.*
import kotlin.math.ceil
import kotlin.math.max

/** A widget of the launcher's own. [only] is a size it always has. */
class Wid(val id: String, val name: String, val icon: String, val only: String? = null)
/** A widget another app offers, with the cells it asks for. */
class Offer(val info: AppWidgetProviderInfo, val label: String, val app: String, val w: Int, val h: Int)

/**
 * The launcher's own widgets, and those of other apps.
 * One of another app is called "sys:number|package/class". Number 0 is one that came from a backup and still has to be connected.
 */
@SuppressLint("StaticFieldLeak")
object Widgets {
    val OWN = listOf(Wid("weather", "Weather", "cloud"), Wid("calendar", "Calendar", "calendar"), Wid("clock", "Clock", "clock"), Wid("battery", "Battery", "battery-charging"), Wid("photos", "Photo", "image"), Wid("music", "Music", "music"), Wid("notes", "Notes", "notebook-pen"), Wid("glance", "Glance", "clock", "W"))
    val BY = OWN.associateBy { it.id }
    private const val HOST = 0x464c
    private lateinit var c: Context; private lateinit var mgr: AppWidgetManager; private lateinit var host: AppWidgetHost
    private val views = HashMap<Int, AppWidgetHostView>()
    /** Goes up when another app's widgets came or went. */
    var rev by mutableIntStateOf(0); private set

    fun open(ctx: Context) {
        c = ctx; mgr = AppWidgetManager.getInstance(c)
        host = object : AppWidgetHost(c, HOST) {
            override fun onCreateView(x: Context, id: Int, i: AppWidgetProviderInfo?) = object : AppWidgetHostView(x) { override fun getErrorView(): View = View(x) }
            override fun onProvidersChanged() { rev++ }
            override fun onProviderChanged(id: Int, i: AppWidgetProviderInfo?) { views.remove(id); rev++; super.onProviderChanged(id, i) }
            override fun onAppWidgetRemoved(id: Int) { views.remove(id); rev++ }
        }
    }
    fun listen(on: Boolean) { runCatching { if (on) host.startListening() else host.stopListening() }.onFailure { Log.w(TAG, "widgets can't listen", it) } }

    fun isSys(w: String) = w.startsWith("sys:")
    fun idOf(w: String) = w.removePrefix("sys:").substringBefore('|').toIntOrNull() ?: 0
    fun provider(w: String): ComponentName? = ComponentName.unflattenFromString(w.substringAfter('|', ""))
    fun info(w: String): AppWidgetProviderInfo? { rev; val id = idOf(w); return if (id > 0) mgr.getAppWidgetInfo(id) else null }
    /** True for one that shows nothing yet: it came from a backup, or its app went away and came back. */
    fun waiting(w: String) = isSys(w) && info(w) == null
    fun name(w: String): String { if (!isSys(w)) return t(BY[w]?.name ?: "Widget"); val i = info(w) ?: find(w); return i?.loadLabel(c.packageManager) ?: t("Widget") }
    fun find(w: String): AppWidgetProviderInfo? { val p = provider(w) ?: return null; return runCatching { mgr.installedProviders.firstOrNull { it.provider == p } }.getOrNull() }

    /** Every widget of other apps, ready to pick from. */
    fun offers(cw: Float, ch: Float, cols: Int, rows: Int): List<Offer> { rev; val d = c.resources.displayMetrics.density; val pm = c.packageManager
        return Apps.all.map { it.user }.distinct().ifEmpty { listOf(Apps.me) }.flatMap { u -> runCatching { mgr.getInstalledProvidersForProfile(u) }.getOrDefault(emptyList()) }.filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 && it.provider.packageName != c.packageName }.map { i ->
            val app = runCatching { pm.getApplicationInfo(i.provider.packageName, 0).loadLabel(pm).toString() }.getOrDefault(i.provider.packageName)
            val four = Build.VERSION.SDK_INT >= 31 && i.targetCellWidth > 0 && i.targetCellHeight > 0
            Offer(i, i.loadLabel(pm), app, (if (four) i.targetCellWidth else ceil(i.minWidth / d / cw).toInt()).coerceIn(1, cols), (if (four) i.targetCellHeight else ceil(i.minHeight / d / ch).toInt()).coerceIn(1, rows))
        }.sortedWith(compareBy({ it.app.lowercase() }, { it.label.lowercase() }))
    }
    /** The picture an app gives of its widget. Not on the main thread. */
    fun preview(i: AppWidgetProviderInfo): ImageBitmap? = runCatching {
        val d = i.loadPreviewImage(c, 0) ?: i.loadIcon(c, 0) ?: return null; val w = d.intrinsicWidth.coerceIn(1, 2000); val h = d.intrinsicHeight.coerceIn(1, 2000); val s = minOf(1f, 600f / max(w, h))
        val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888); d.setBounds(0, 0, b.width, b.height); d.draw(android.graphics.Canvas(b)); b.asImageBitmap()
    }.getOrNull()

    // ---------- connecting one ----------
    private var pending: Pending? = null
    /** The one last picked up in the picker. It may be from a work profile. */
    var offered: AppWidgetProviderInfo? = null
    private class Pending(val id: Int, val info: AppWidgetProviderInfo, val done: (String?) -> Unit)
    /** Gets a widget running. The phone may ask first, and some widgets have a page of their own to set up. */
    fun connect(a: Activity, i: AppWidgetProviderInfo, done: (String?) -> Unit) {
        val id = host.allocateAppWidgetId(); val p = Pending(id, i, done); pending = p
        val ok = runCatching { mgr.bindAppWidgetIdIfAllowed(id, i.profile, i.provider, null) }.getOrDefault(false)
        if (ok) return setUp(a, p)
        val q = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, i.provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, i.profile)
        @Suppress("DEPRECATION") runCatching { a.startActivityForResult(q, BIND) }.onFailure { finish(false) }
    }
    @SuppressLint("InlinedApi") private fun setUp(a: Activity, p: Pending) {
        val optional = p.info.widgetFeatures.let { it and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0 && it and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0 }
        if (p.info.configure == null || optional) return finish(true)
        runCatching { host.startAppWidgetConfigureActivityForResult(a, p.id, 0, SETUP, null) }.onFailure { finish(true) }
    }
    fun result(a: Activity, code: Int, ok: Boolean): Boolean { val p = pending ?: return false; when (code) { BIND -> if (ok) setUp(a, p) else finish(false); SETUP -> finish(ok); else -> return false }; return true }
    private fun finish(ok: Boolean) { val p = pending ?: return; pending = null; if (!ok) runCatching { host.deleteAppWidgetId(p.id) }; p.done(if (ok) "sys:${p.id}|${p.info.provider.flattenToString()}" else null) }
    fun canChange(w: String) = info(w)?.let { it.configure != null && it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0 } == true
    fun change(a: Activity, w: String) { runCatching { host.startAppWidgetConfigureActivityForResult(a, idOf(w), 0, SETUP, null) } }
    const val BIND = 71; const val SETUP = 72

    fun drop(w: String) { val id = idOf(w); if (isSys(w) && id > 0) { views.remove(id); runCatching { host.deleteAppWidgetId(id) } } }
    /** Waits a while first, so Undo can bring it back. */
    fun dropLater(w: String) { if (isSys(w)) Launcher.main.postDelayed({ if (listOf(Store.mine, Store.decoy).none { x -> (x.home.pages.flatMap { it.items }).any { w in it.w } }) drop(w) }, 120_000) }

    // ---------- showing one ----------
    /** The running view of a widget. There is one of each, so it leaves wherever it was. */
    fun view(w: String): AppWidgetHostView? { val id = idOf(w); val i = info(w) ?: return null; val v = views.getOrPut(id) { host.createView(c, id, i).apply { setPadding(0, 0, 0, 0) } }; (v.parent as? ViewGroup)?.removeView(v); return v }
    fun size(w: String, dw: Float, dh: Float) { val v = views[idOf(w)] ?: return; if (Build.VERSION.SDK_INT >= 31) v.updateAppWidgetSize(Bundle(), listOf(SizeF(dw, dh))) else @Suppress("DEPRECATION") v.updateAppWidgetSize(Bundle(), dw.toInt(), dh.toInt(), dw.toInt(), dh.toInt()) }
    /** A still picture of it, for menus and while it is dragged. */
    fun shot(w: String): ImageBitmap? { val v = views[idOf(w)] ?: return null; if (v.width <= 0 || v.height <= 0) return null; return runCatching { Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }.asImageBitmap() }.getOrNull() }
    fun scrolls(w: String): Boolean { fun any(v: View): Boolean = v is AdapterView<*> || v is ScrollView || v is ViewGroup && (0 until v.childCount).any { any(v.getChildAt(it)) }
        return views[idOf(w)]?.let { any(it) } == true }
    /** Smallest size in cells. */
    fun least(w: String, cw: Float, ch: Float): Pair<Int, Int> { if (!isSys(w)) return 2 to if (BY[w]?.only == "W") 1 else 2; val i = info(w) ?: return 1 to 1; val d = c.resources.displayMetrics.density; val mw = if (i.minResizeWidth > 0) minOf(i.minResizeWidth, i.minWidth) else i.minWidth; val mh = if (i.minResizeHeight > 0) minOf(i.minResizeHeight, i.minHeight) else i.minHeight; return max(1, ceil(mw / d / (cw * 1.15f)).toInt()) to max(1, ceil(mh / d / (ch * 1.15f)).toInt()) }

    /** What tapping one of the launcher's own widgets does. */
    fun tap(w: String, from: Box4?, id: String) {
        val L = Launcher; fun go(use: String) { val a = Apps.forUse(use); if (a != null) L.openApp(a.key, from, id) else L.toast(t("No app for this on your phone")) }
        when (w) {
            "weather" -> if (Weather.now == null) L.openSheet("city") else { val a = Apps.all.firstOrNull { "weather" in it.pkg.lowercase() || it.label.equals("weather", true) }; if (a != null && Locks.sees(a.key)) L.openApp(a.key, from, id) else L.openSheet("city") }
            "calendar" -> go("calendar"); "clock", "glance" -> go("clock"); "battery" -> L.phoneSettings(Intent.ACTION_POWER_USAGE_SUMMARY)
            "photos" -> if (Store.memo[mk("photo")] == null) L.act?.pickPhoto { Store.remember(mk("photo"), it) } else go("photos")
            "music" -> { val a = Apps.all.firstOrNull { it.pkg == Music.pkg }; if (a != null) L.openApp(a.key, from, id) else go("music") }
            "notes" -> L.openSheet("notes")
        }
    }
    /** Decoy mode has notes and a photo of its own. */
    fun mk(k: String) = if (Locks.decoy) "decoy.$k" else k
}
