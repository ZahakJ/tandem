package io.github.zahakj.tandem

import android.os.SystemClock
import android.view.Choreographer

/**
 * B right after A (or Y, Start, ...) belongs to what that press opens. What opens takes B for itself only once it has
 * been composed, a few frames later: a B before that went to the page behind, which closed under what was opening over
 * it. So it waits for those frames, and then turns the opening round. A button still down counts too, for a moment:
 * a quick thumb is on B before A is let go, and most things open on that release. [frame] runs something on the next frame.
 */
internal class BackAfter(private val now: () -> Long, private val frame: (() -> Unit) -> Unit) {
    /** The buttons down whose press has not done anything yet, with when they went down. */
    private val held = HashMap<Int, Long>()
    private val due = ArrayDeque<() -> Unit>()
    private var wait = 0
    private var turning = false

    private val holding: Boolean get() = held.values.any { now() - it < HOLD_MS }

    /** A B now has to wait. */
    val busy: Boolean get() = wait > 0 || due.isNotEmpty() || holding

    fun down(button: Int) { held[button] = now() }
    fun up(button: Int) { held -= button }

    /** A press went to the screen, which may open something. */
    fun opening() { wait = FRAMES; turn() }

    /** The buttons down have had their command. */
    fun answered() { held.clear(); opening() }

    fun back(run: () -> Unit) { if (busy) { due += run; turn() } else run() }

    private fun turn() {
        if (turning) return
        turning = true
        frame {
            turning = false
            if (wait > 0) wait--
            if (wait == 0 && due.isNotEmpty() && !holding) {
                due.removeFirst()()
                // The next one is for what shows after this one.
                if (due.isNotEmpty()) wait = FRAMES
            }
            if (wait > 0 || due.isNotEmpty()) turn()
        }
    }

    internal companion object {
        /** A press reaches the screens' collectors in the first frame, what they open is composed in the second. */
        const val FRAMES = 3
        /** Longer than that the button is held, not on its way up. */
        const val HOLD_MS = 300L

        val buttons = BackAfter(SystemClock::uptimeMillis) { run -> Choreographer.getInstance().postFrameCallback { run() } }
    }
}
