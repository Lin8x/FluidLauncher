package io.github.lin8x.fluidlauncher

import android.graphics.Canvas
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import kotlin.math.min

/** How long a background has been moving. It outlives the picture, so it goes on where it stopped. */
class FilmTime(@Volatile var t: Double)

/** Paints a moving background away from the main thread, about 30 times a second. Owns [to] and lets go of it at the end. */
class Film(private val to: Surface, @Volatile var w: Int, @Volatile var h: Int, private val time: FilmTime, private val paint: (Canvas, Float, Float, Double) -> Unit, private val first: () -> Unit = {}) {
    /** Off lets it come to rest gently. */
    @Volatile var go = true
    /** Something else needs every frame right now: a page turns, a finger is down. */
    @Volatile var wait = false
    @Volatile var speed = 1f
    @Volatile private var over = false
    private var amt = 0f; private var last = 0L; private var shown = false; private var tries = 0
    private val step = object : Runnable { override fun run() {
        if (over) return; val now = SystemClock.uptimeMillis(); val gone = if (last == 0L) 0L else now - last; val dt = min(100L, gone) / 1000f; last = now
        // Coming to rest goes by the clock, so a slow phone doesn't go on painting behind something for seconds.
        if (!(wait && shown)) { amt += ((if (go) 1f else 0f) - amt) * min(1f, (if (go) dt else gone / 1000f) * 2.5f); if (!go && amt < .02f) amt = 0f; if (amt > 0 || !shown) { time.t += dt * amt * speed; if (!frame()) { if (!over && tries++ < 20) work.postDelayed(this, 100); return }; tries = 0 } }
        work.postDelayed(this, if (go || amt > 0) (33 - (SystemClock.uptimeMillis() - now)).coerceIn(4, 33) else 200)
    } }
    init { work.post(step) }

    private fun frame(): Boolean {
        val c = try { to.lockHardwareCanvas() } catch (e: Exception) { Log.w(TAG, "the background stands still", e); return false }
        try { paint(c, c.width.toFloat(), c.height.toFloat(), time.t) } finally { try { to.unlockCanvasAndPost(c) } catch (e: Exception) { Log.w(TAG, "the background stands still", e); return false } }
        frames++; if (!shown) { shown = true; main.post(first) }; return true
    }
    /** Paints once more, for a picture that doesn't move by itself. */
    fun again() { work.post { if (!over) frame() } }
    /** Nothing touches the surface once [then] runs. */
    fun stop(then: () -> Unit = {}) { over = true; work.removeCallbacks(step); work.post { to.release(); then() } }

    companion object {
        private val main = Handler(Looper.getMainLooper())
        private val work by lazy { Handler(HandlerThread("moving background", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper) }
        /** For tests. */
        @Volatile var frames = 0
    }
}

/** Plays a part of a video over and over, without sound. Belongs to the main thread, owns [to]. */
class Reel(private val to: Surface, private val m: Medium, private val time: FilmTime, private val crop: Boolean = false, private val first: () -> Unit = {}) {
    private val main = Handler(Looper.getMainLooper()); private var ready = false; private var over = false; private var seek = false; private var tries = 0
    var from = m.from; var till = m.to; var shown = false; private set
    var go = true; set(v) { field = v; run() }
    private var p = MediaPlayer()
    private val watch = object : Runnable { override fun run() { if (over) return; if (ready && go) { val at = runCatching { p.currentPosition }.getOrDefault(0); time.t = at / 1000.0; if (!seek && (at >= till - 40 || at < from - 400)) to(from) }; main.postDelayed(this, 60) } }

    init { open() }
    /** Whoever had the screen before may need a moment to let go of it. */
    private fun open() {
        if (over) return
        try {
            p.setSurface(to); p.setDataSource(m.file.path); p.setVolume(0f, 0f); p.isLooping = true
            p.setOnPreparedListener { if (over) return@setOnPreparedListener; ready = true; if (crop) runCatching { p.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING) }; val at = (time.t * 1000).toInt(); to(if (at in from until till) at else from); run(); main.post(watch) }
            p.setOnSeekCompleteListener { seek = false }
            p.setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START && !over) { shown = true; first() }; false }
            p.setOnErrorListener { _, a, b -> Log.w(TAG, "the video stopped: $a, $b"); ready = false; true }
            p.prepareAsync()
        } catch (e: Exception) { if (tries++ < 15) { p.release(); p = MediaPlayer(); main.postDelayed({ open() }, 120) } else Log.w(TAG, "can't play the video", e) }
    }
    private fun run() { if (ready && !over) runCatching { if (go) p.start() else if (p.isPlaying) p.pause() } }
    fun to(ms: Int) { if (ready && !over) { seek = true; runCatching { p.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST) } } }
    fun stop() { if (over) return; over = true; main.removeCallbacks(watch); runCatching { p.setSurface(null) }; p.release(); to.release() }
}
