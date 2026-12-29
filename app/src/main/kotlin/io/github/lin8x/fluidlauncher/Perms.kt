package io.github.lin8x.fluidlauncher

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** What the launcher may ask for. Everything works without them, except the part each one is for. */
class Perm(val id: String, val name: String, val icon: String, val why: String, val more: String = "", val page: Boolean = false)

object Perms {
    const val HOME = "home"; const val NOTIF = "notif"; const val CONTACTS = "contacts"; const val LOCATION = "location"; const val ACCESS = "access"; const val USAGE = "usage"; const val OVERLAY = "overlay"; const val INSTALL = "install"; const val COPY = "copy"
    val ALL = listOf(
        Perm(HOME, "Default home app", "house", "Shows FluidLauncher when you press home."),
        Perm(NOTIF, "Notification access", "bell", "Counts unread notifications for badges and shows what is playing.", "The phone lets an app with this access read your notifications. FluidLauncher only counts them. It doesn't save or send them.", true),
        Perm(CONTACTS, "Contacts", "users", "Finds people when you search.", "They stay on this phone."),
        Perm(LOCATION, "Approximate location", "map-pin", "Shows the weather where you are.", "Only your rough area is used, never your exact spot."),
        Perm(ACCESS, "Accessibility", "accessibility", "Locks the phone with a gesture.", "It is only used to turn the screen off, not to read what is on it.", true),
        Perm(USAGE, "Usage access", "activity", "Notices when a locked app opens from somewhere else.", "Needed for app locks that work anywhere.", true),
        Perm(OVERLAY, "Display over other apps", "layers", "Shows the PIN pad over a locked app.", "Needed for app locks that work anywhere.", true),
        Perm(INSTALL, "Install updates", "download", "Installs new versions of FluidLauncher.", "Not needed if a store installs your updates.", true),
    ).filter { it.id != INSTALL || !BuildConfig.STORE }
    /** Not in the list, because it switches itself off again. */
    private val COPYING = Perm(COPY, "Accessibility", "copy", "Android doesn't let apps read another launcher's layout, so FluidLauncher turns its pages and reads the names.", "On the next screen, turn on “FluidLauncher: copy a home screen”. It starts at once, takes a few seconds, reads only that home screen, and switches itself off.", true)
    const val GREY = "If the switch is grey, tap it once. Then open the phone's settings, Apps, FluidLauncher, the three dots, and choose Allow restricted settings."
    /** Android 13 and up hold these back for apps that didn't come from a store. */
    fun held(id: String) = Build.VERSION.SDK_INT >= 33 && !BuildConfig.STORE && id in listOf(NOTIF, ACCESS, COPY)
    val BY = (ALL + COPYING).associateBy { it.id }
    /** Goes up when the launcher comes back to the front, so pages show what changed in the phone's settings. */
    var rev by mutableIntStateOf(0)

    fun has(c: Context, id: String): Boolean { rev; return when (id) {
        HOME -> Apps.isHome()
        NOTIF -> Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }
        CONTACTS -> c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        LOCATION -> c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        ACCESS -> service(c, ScreenLockService::class.java)
        COPY -> service(c, CopyService::class.java)
        USAGE -> c.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
        OVERLAY -> Settings.canDrawOverlays(c)
        INSTALL -> c.packageManager.canRequestPackageInstalls()
        else -> false
    } }

    private fun service(c: Context, k: Class<*>) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').any { ComponentName.unflattenFromString(it) == ComponentName(c, k) }

    /** The prompt for a runtime permission, or null when it has a page in the phone's settings instead. */
    fun runtime(id: String) = when (id) { CONTACTS -> Manifest.permission.READ_CONTACTS; LOCATION -> Manifest.permission.ACCESS_COARSE_LOCATION; else -> null }

    /** Opens the phone's own page or prompt. */
    fun intent(c: Context, id: String): Intent {
        val me = Uri.fromParts("package", c.packageName, null); val cn = ComponentName(c, BadgeService::class.java)
        return when (id) {
            HOME -> c.getSystemService(RoleManager::class.java).let { if (it.isRoleAvailable(RoleManager.ROLE_HOME) && !it.isRoleHeld(RoleManager.ROLE_HOME)) it.createRequestRoleIntent(RoleManager.ROLE_HOME) else Intent(Settings.ACTION_HOME_SETTINGS) }
            NOTIF -> if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString()) else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            ACCESS, COPY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me)
            INSTALL -> Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, me)
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me)
        }
    }
    fun details(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))
}

/** Only turns the screen off. It asks Android for no events and can't read the screen (res/xml/lock_service.xml). */
class ScreenLockService : AccessibilityService() {
    override fun onServiceConnected() { me = this }
    override fun onDestroy() { if (me === this) me = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    companion object { private var me: ScreenLockService? = null; fun lock() = me?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true }
}
