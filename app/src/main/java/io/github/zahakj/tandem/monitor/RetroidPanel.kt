package io.github.zahakj.tandem.monitor

import android.content.Context
import android.os.SystemClock
import android.util.Log
import io.github.zahakj.tandem.Shell

/*
 * Retroid's own panel (com.retroidpocket.dualscreen.assistant on a Retroid Pocket Duo), as far as Tandem has to do with it.
 *
 * - Its monitor button is AYN's middle button by another name: the system sends the same broadcast to everyone at once
 *   (MonitorService.MIDDLE_ACTION): a down, a down marked long once it has been held, and a release that never says it was a
 *   long one. Retroid's panel opens or closes on the release of a short press; a long one turns the bottom screen
 *   off or on, and the release after it does nothing.
 * - Nobody can keep that broadcast from it, nor send it one (Android protects it: the system's alone), and Tandem never
 *   switches it off, stops it or changes a setting of its. So when the player gives the button to Tandem's panel, Retroid's opens
 *   with the same press and is closed again as the player would, with Back, sent to it once it has the focus: it may flash
 *   for a moment. That takes Shizuku's shell; without it the button stays Retroid's. With the choice taken back, or
 *   Tandem gone, nothing is left to undo.
 * - Its app opens the same panel as an ordinary app would, which is how a button the player picked opens it.
 */
object RetroidPanel {
    const val PACKAGE = "com.retroidpocket.dualscreen.assistant"

    /** Whether its panel is there. Its app has no screen of its own to open (switched off in the firmware): only the button does. */
    fun installed(ctx: Context): Boolean = runCatching { ctx.packageManager.getApplicationInfo(PACKAGE, 0).enabled }.getOrDefault(false)

    /**
     * Closes Retroid's panel, if the press just made opens it: looked for over a second, and sent Back once it has the focus of its
     * screen, so no other app ever gets that Back. Blocking; needs a shell. True when it was closed.
     */
    fun close(): Boolean {
        if (!Shell.ready()) return false
        val until = SystemClock.uptimeMillis() + LOOK_MS
        do {
            val display = focused(Shell.run("sh", "-c", COMMAND))
            if (display != null) {
                Shell.run("input", "-d", display.toString(), "keyevent", "4")
                Log.i(MonitorPrefs.TAG, "Retroid's panel opened with Tandem's; closed it")
                return true
            }
            Thread.sleep(60)
        } while (SystemClock.uptimeMillis() < until)
        return false
    }

    /** How long after a press its panel may still come up. */
    private const val LOOK_MS = 1_000L

    /** The shell command whose output [focused] reads: each screen and the window that has its focus. */
    const val COMMAND = "dumpsys window displays | grep -E 'mDisplayId=|mCurrentFocus='"

    private val screenLine = Regex("""Display: mDisplayId=(\d+)""")
    private val panelLine = Regex("""mCurrentFocus=Window\{\S+ u\d+ ${Regex.escape(PACKAGE)}\}""")

    /** The screen on which Retroid's panel has the focus (a window named by the package alone, unlike its app's), or null. */
    fun focused(dump: String?): Int? {
        var display: Int? = null
        for (line in dump.orEmpty().lineSequence()) {
            screenLine.find(line)?.let { display = it.groupValues[1].toInt() }
            if (panelLine.containsMatchIn(line)) return display
        }
        return null
    }
}

/** Two short presses in a row, on a button whose single press is somebody else's. Pure, tested in RetroidPanelTest. */
class DoubleTap(private val gapMs: Long = GAP_MS) {
    private var last = -1L

    /** A short press ended at [now]: true when it is the second of two. */
    fun tap(now: Long): Boolean {
        val second = last >= 0 && now - last in 0..gapMs
        last = if (second) -1L else now
        return second
    }

    companion object {
        const val GAP_MS = 500L
    }
}
