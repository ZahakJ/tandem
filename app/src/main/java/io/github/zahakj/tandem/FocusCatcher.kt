package io.github.zahakj.tandem

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Makes a screen the one keys go to again, without touching anything on it: the companion took the keys to the bottom
 * screen, and the game on the top one must have them back.
 *
 * Android moves the keys to a screen only when it is touched (or an activity starts there): moving the game's task to
 * the front, or focusing it as the shell, doesn't do it on Android 13. So a tiny, clear window that takes the focus is
 * put in a corner of that screen for a moment, touched there through the shell (Shizuku, else root): the screen comes
 * to the top, and when the window goes a moment later the game under it, the screen's own focused app, has the keys.
 * The game never sees a touch. Without the shell, an invisible activity of Tandem's is started on that screen and
 * finishes at once ([FocusTrampoline]): an activity start brings its screen up too, at the cost of a moment's pause.
 */
object FocusCatcher {
    private val main = Handler(Looper.getMainLooper())
    /** Big enough to be found by a touch, at the left edge's middle (clear of the status bar and any cutout). */
    private const val SIZE = 48

    /** Whether it can touch now (a shell to touch with); without one [focus] falls back to [FocusTrampoline]. */
    fun able(): Boolean = Shell.ready() || io.github.zahakj.tandem.monitor.RootShell.worthTrying()

    /** Gives the keys to display [displayId]. Any thread. */
    fun focus(ctx: Context, displayId: Int) {
        val app = ctx.applicationContext
        if (!able()) { FocusTrampoline.start(app, displayId); return }
        main.post {
            val display = app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(displayId) ?: return@post
            val wctx = runCatching { app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null) }.getOrNull() ?: return@post
            val wm = wctx.getSystemService(WindowManager::class.java)
            val v = View(wctx).apply { setBackgroundColor(android.graphics.Color.TRANSPARENT) }
            val h = runCatching { wm.currentWindowMetrics.bounds.height() }.getOrDefault(SIZE * 2).coerceAtLeast(SIZE * 2)
            val params = WindowManager.LayoutParams(
                SIZE, SIZE, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                // Focusable (a window that can't take keys doesn't bring its screen up when touched), never modal.
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSPARENT,
            ).apply {
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                x = 0; y = 0
                title = "Tandem focus"
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            if (runCatching { wm.addView(v, params) }.onFailure { Log.w("Tandem", "Focus catcher refused", it) }.isFailure) return@post
            val gone = Runnable { runCatching { wm.removeViewImmediate(v) } }
            // However it ends, the window goes.
            main.postDelayed(gone, 1_500)
            Thread({
                // Once it is drawn, so it is there to be touched.
                Thread.sleep(250)
                tap(displayId, SIZE / 2, h / 2)
                Thread.sleep(150)
                main.removeCallbacks(gone)
                main.post(gone)
            }, "tandem-focus").start()
        }
    }

    /** A touch at ([x], [y]) on display [displayId], through the shell (Shizuku, else root). Blocking. */
    fun tap(displayId: Int, x: Int, y: Int) {
        val tap = arrayOf("input", "-d", displayId.toString(), "tap", x.toString(), y.toString())
        if (Shell.run(*tap) != null) return
        runCatching {
            if (!io.github.zahakj.tandem.monitor.RootShell.worthTrying()) return
            ProcessBuilder("su", "-c", tap.joinToString(" ")).redirectErrorStream(true).start().waitFor()
        }
    }
}
