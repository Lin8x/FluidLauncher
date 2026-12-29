package io.github.lin8x.fluidlauncher

import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.VibratorManager
import android.os.Build
import android.os.Vibrator
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.lin8x.fluidlauncher.core.SHAPES
import io.github.lin8x.fluidlauncher.ui.Buzz
import io.github.lin8x.fluidlauncher.ui.Pins2
import io.github.lin8x.fluidlauncher.ui.Ts
import org.json.JSONObject

class FluidApp : Application() {
    override fun onCreate() {
        super.onCreate(); Disk.open(this); Words.load(this); Glyphs.load(this); configured(resources.configuration)
        // Tells a restart of the phone from a restart of just this app.
        val n = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0); val boot = Disk.read("boot").optInt("n", -1) != n; if (boot) Disk.write("boot", JSONObject().put("n", n))
        Locks.load(boot); Store.load(); Icons.open(this); IconPacks.open(this); Walls.open(this); Weather.load(); Widgets.open(this); Apps.open(this)
        Theme.lowRam = getSystemService(ActivityManager::class.java).isLowRamDevice
        Buzz.v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java)?.defaultVibrator else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        registerReceiver(object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = if (i.action == Intent.ACTION_SCREEN_OFF) screenOff() else unlocked() }, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) })
        if (Locks.homeLocked && Store.memo["setup"] != null) door()
        Launcher.main.postDelayed({ Backup.sweep() }, 15_000)
    }

    private fun configured(c: Configuration) {
        Theme.sysDark = c.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES; Ts.phone = c.fontScale
        Theme.sysStill = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); configured(c); Words.load(this) }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= TRIM_MEMORY_BACKGROUND) Icons.trim(true) else if (level >= TRIM_MEMORY_UI_HIDDEN) Icons.trim(false) }

    private fun screenOff() { Locks.screenOff(); Watch.stop(); Store.flush(); if (Locks.homeLocked && Store.memo["setup"] != null) door() }
    /** The PIN pad in front of the home screen. It is there before the screen comes on again, so nothing shows for a moment. */
    private fun door() { Launcher.closeAll(); Pins2.home { Launcher.arrive() } }
    private fun unlocked() { Watch.update(this); if (Launcher.pad != null && Locks.homeLocked) Pins2.home { Launcher.arrive() } else if (Launcher.front) Launcher.arrive() }
}

/** The icon the launcher shows in the app list. */
object LauncherIcon {
    class One(val alias: String, val name: String, val res: Int)
    val ALL = listOf(One("IconDefault", "Blue", R.mipmap.ic_launcher), One("IconDark", "Dark", R.mipmap.ic_launcher_dark), One("IconLight", "Light", R.mipmap.ic_launcher_light), One("IconMint", "Mint", R.mipmap.ic_launcher_mint), One("IconSunset", "Sunset", R.mipmap.ic_launcher_sunset), One("IconViolet", "Violet", R.mipmap.ic_launcher_violet))
    private fun cn(c: Context, a: String) = ComponentName(c.packageName, "io.github.lin8x.fluidlauncher.$a")
    fun current(c: Context) = ALL.drop(1).firstOrNull { c.packageManager.getComponentEnabledSetting(cn(c, it.alias)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }?.alias ?: ALL[0].alias
    /** The new one goes on before the others go off, so there is always one. */
    fun use(c: Context, alias: String) { for (a in ALL.sortedBy { it.alias != alias }) c.packageManager.setComponentEnabledSetting(cn(c, a.alias), if (a.alias == alias) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) }
    /** The icon in this launcher's own rounded shape. Android would cut it the way the phone does, and on some phones that is a plain square. */
    fun own(c: Context, alias: String, n: Int): ImageBitmap {
        val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val k = Canvas(b); val d = c.getDrawable(ALL.first { it.alias == alias }.res)
        if (d is AdaptiveIconDrawable) { val e = n / 4; for (l in listOf(d.background, d.foreground)) { l?.setBounds(-e, -e, n + e, n + e); l?.draw(k) } } else d?.run { setBounds(0, 0, n, n); draw(k) }
        // Cut with a soft edge.
        val p = pathOf(SHAPES.getValue("Smooth")); p.transform(Matrix().apply { setScale(n / 100f, n / 100f) }); p.fillType = Path.FillType.INVERSE_WINDING
        k.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }); return b.asImageBitmap()
    }
    fun pic(c: Context, x: One, n: Int = 192): ImageBitmap { val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); c.getDrawable(x.res)?.let { it.setBounds(0, 0, n, n); it.draw(Canvas(b)) }; return b.asImageBitmap() }
}
