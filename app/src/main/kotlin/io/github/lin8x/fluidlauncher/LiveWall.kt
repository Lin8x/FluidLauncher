package io.github.lin8x.fluidlauncher

import android.os.Parcel
import android.service.wallpaper.WallpaperService
import android.view.Surface
import android.view.SurfaceHolder

/** The launcher's background as a wallpaper of the phone, for a lock screen that moves. It only runs while it can be seen. */
class LiveWall : WallpaperService() {
    override fun onCreateEngine(): Engine = Moving()

    private inner class Moving : Engine() {
        private var film: Film? = null; var reel: Reel? = null; private set; private val time = FilmTime(0.0); private var turn = 0
        override fun onCreate(h: SurfaceHolder) { super.onCreate(h); all += this }
        override fun onDestroy() { all -= this; stop(); super.onDestroy() }
        override fun onVisibilityChanged(v: Boolean) { if (v) show() else stop() }
        override fun onSurfaceChanged(h: SurfaceHolder, format: Int, w: Int, hi: Int) { super.onSurfaceChanged(h, format, w, hi); if (isVisible) show() }
        override fun onSurfaceDestroyed(h: SurfaceHolder) { stop(); super.onSurfaceDestroyed(h) }
        private fun stop(then: () -> Unit = {}) { turn++; reel?.stop(); reel = null; val f = film; film = null; if (f == null) then() else { val n = turn; f.stop { Launcher.main.post { if (n == turn) then() } } } }

        /** The painter has to let go of the screen before a video can have it. */
        fun show() = stop { start() }
        private fun start() {
            val s = surfaceHolder.surface; if (!isVisible || !s.isValid) return; Walls.tick(); val x = Walls.showing(); val l = Walls.shots(x); val own = Walls.own(); val sat = Store.int("wallSat"); val move = Walls.moving(l)
            // A video and the painter can't share one connection to the screen, so each gets its own and gives it back.
            if (move && l[0].m != null) { reel = Reel(copy(s), l[0].m!!, time, true); return }
            val still = if (move) null else Walls.still(l, x.mix, surfaceHolder.surfaceFrame.width(), surfaceHolder.surfaceFrame.height())
            film = Film(copy(s), surfaceHolder.surfaceFrame.width(), surfaceHolder.surfaceFrame.height(), time, { c, w, h, t -> if (still != null) c.drawBitmap(still.value, null, android.graphics.RectF(0f, 0f, w, h), null) else Walls.frame(c, l, x.mix, sat, own, w, h, t) }).also { it.go = move; it.speed = Store.int("wallSpeed") / 100f }
        }
        private fun copy(s: Surface): Surface { val p = Parcel.obtain(); try { s.writeToParcel(p, 0); p.setDataPosition(0); return Surface.CREATOR.createFromParcel(p) } finally { p.recycle() } }
    }
    companion object { private val all = HashSet<Moving>()
        /** For tests. */
        fun playing() = all.any { it.reel?.shown == true }
        /** Another background was picked. */
        fun again() = all.toList().forEach { it.show() } }
}
