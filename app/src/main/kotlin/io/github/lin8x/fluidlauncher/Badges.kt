package io.github.lin8x.fluidlauncher

import io.github.lin8x.fluidlauncher.core.Cover
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** How many notifications wait in each app. Only counts are kept, never what they say. */
object Badges {
    /** By package, with "@user" after it for other profiles. */
    val count = mutableStateMapOf<String, Int>()
    /** The app a test badge is shown on for a moment. */
    val test = mutableStateMapOf<String, Int>()
    var service: BadgeService? = null

    fun of(app: String): Int {
        val a = Apps.by[app] ?: return 0; test[app]?.let { return it }
        if (a.shortcut != null || Store.on("decoyNotif") && Locks.decoy && !Locks.sees(app)) return 0
        return count[id(a.pkg, a.user.hashCode(), a.user == Apps.me)] ?: 0
    }
    private fun id(pkg: String, user: Int, me: Boolean) = if (me) pkg else "$pkg@$user"

    fun read(l: Array<StatusBarNotification>?) {
        val n = HashMap<String, Int>(); val byGroup = l.orEmpty().filter { !it.isOngoing && it.isClearable }.groupBy { id(it.packageName, it.user.hashCode(), it.user == Apps.me) }
        for ((k, v) in byGroup) { // A group's summary only counts when nothing else in the group does.
            val real = v.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }; n[k] = (real.ifEmpty { v.take(1) }).sumOf { it.notification.number.coerceIn(1, 999) }
        }
        for (k in count.keys.toList()) if (k !in n) count.remove(k); for ((k, v) in n) if (count[k] != v) count[k] = v
    }
    /** Puts away notifications decoy mode shouldn't show. */
    fun sift() { service?.sift() }
}

class BadgeService : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private val again = Runnable { sift(); runCatching { Badges.read(activeNotifications) } }
    private fun soon() { main.removeCallbacks(again); main.postDelayed(again, 120) }
    override fun onListenerConnected() { Badges.service = this; soon(); Music.open(this) }
    override fun onListenerDisconnected() { Badges.service = null; Badges.count.clear(); Music.close() }
    override fun onNotificationPosted(n: StatusBarNotification) = soon()
    override fun onNotificationRemoved(n: StatusBarNotification) = soon()
    fun sift() {
        if (!Locks.decoy || Store.mineGet("decoyNotif") != true) return; val ok = Locks.show.mapNotNull { Apps.by[it]?.pkg }.toSet() + packageName + "android" + "com.android.systemui"
        runCatching { for (n in activeNotifications) if (n.packageName !in ok && n.isClearable) snoozeNotification(n.key, 300_000) }
    }
}

/** What is playing, for the Music widget and the Quick panel. Comes with Notification access. */
object Music {
    var title by mutableStateOf(""); private set
    var artist by mutableStateOf(""); private set
    var art by mutableStateOf<ImageBitmap?>(null); private set
    /** Two colors out of the cover, see [Cover]. */
    var tones by mutableStateOf<Pair<Int, Int>?>(null); private set
    var playing by mutableStateOf(false); private set
    var pkg by mutableStateOf(""); private set
    private var ctl: MediaController? = null; private var mgr: MediaSessionManager? = null
    private val watch = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }
    private val cb = object : MediaController.Callback() { override fun onMetadataChanged(m: MediaMetadata?) = show()
        override fun onPlaybackStateChanged(s: PlaybackState?) = show()
        override fun onSessionDestroyed() = pick(null) }

    fun open(c: Context) { val m = c.getSystemService(MediaSessionManager::class.java) ?: return; mgr = m; val me = ComponentName(c, BadgeService::class.java); runCatching { m.addOnActiveSessionsChangedListener(watch, me); pick(m.getActiveSessions(me)) } }
    fun close() { runCatching { mgr?.removeOnActiveSessionsChangedListener(watch) }; pick(null) }
    private fun pick(l: List<MediaController>?) { ctl?.unregisterCallback(cb); ctl = l?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l?.firstOrNull(); ctl?.registerCallback(cb); show() }
    private fun show() {
        val m = ctl?.metadata; title = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(); artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(); playing = ctl?.playbackState?.state == PlaybackState.STATE_PLAYING; pkg = ctl?.packageName.orEmpty()
        val b = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON); tones = b?.let { colors(it) }; art = b?.let { if (it.width > 400) Bitmap.createScaledBitmap(it, 400, 400 * it.height / it.width.coerceAtLeast(1), true) else it }?.asImageBitmap()
    }
    private fun colors(b: Bitmap) = runCatching { val n = 32; val soft = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b; val s = Bitmap.createScaledBitmap(soft, n, n, true); val p = IntArray(n * n); s.getPixels(p, 0, n, 0, 0, n, n); Cover.tones(p) }.getOrNull()
    fun toggle() { ctl?.transportControls?.let { if (playing) it.pause() else it.play() } }
    fun next() { ctl?.transportControls?.skipToNext() }
    fun back() { ctl?.transportControls?.skipToPrevious() }
}
