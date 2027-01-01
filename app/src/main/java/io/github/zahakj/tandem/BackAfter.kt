package io.github.zahakj.tandem

import android.os.SystemClock
import android.view.Choreographer

/**
 * Presses that come faster than the page they are for, kept in the order they were made.
 *
 * B right after A (or Y, Start, ...) belongs to what that press opens. What opens takes B for itself only once it has
 * been composed, a few frames later: a B before that went to the page behind, which closed under what was opening over
 * it. So it waits for those frames, and then turns the opening round. A button still down counts too, for a moment:
 * a quick thumb is on B before A is let go, and most things open on that release.
 *
 * And A right after B belongs to what B goes back to. That page has its highlight again only some frames later
 * ([landed]): an A before that went to the item of the page that was leaving, and was lost. The B after it, meant for
 * what that A should have opened, was then the home's own, which goes to its first tile. So A waits for the highlight,
 * and whatever comes while something waits is done after it.
 *
 * [frame] runs something on the next frame.
 */
internal class BackAfter(private val now: () -> Long, private val landed: () -> Boolean = { true }, private val frame: (() -> Unit) -> Unit) {
    /** The buttons down whose press has not done anything yet, with when they went down. */
    private val held = HashMap<Int, Long>()
    /** [button]: the one it is of, null for a B. */
    private class Due(val button: Int?, val run: () -> Unit)
    private val due = ArrayDeque<Due>()
    private var wait = 0
    /** Frames since B went back, while the page it went back to has no highlight yet; -1 when there is nothing to wait for. */
    private var since = -1
    private var wentAt = 0L
    private var turning = false

    private val holding: Boolean get() = held.values.any { now() - it < HOLD_MS }

    /** A B now has to wait. */
    val busy: Boolean get() = wait > 0 || due.isNotEmpty() || holding

    /** An A now has to wait: for the highlight, or for what waits already. */
    val behind: Boolean get() = due.isNotEmpty() || since >= 0

    /** Something waits, and what comes now is done after it. */
    val waiting: Boolean get() = due.isNotEmpty()

    fun down(button: Int) { held[button] = now() }
    fun up(button: Int) { held -= button }

    /** A press went to the screen, which may open something. */
    fun opening() { wait = FRAMES; turn() }

    /** The buttons down have had their command. */
    fun answered() { held.clear(); opening() }

    fun back(run: () -> Unit) { if (busy) { due += Due(null, run); turn() } else run() }

    /** B has gone back: the highlight is on its way to the page that shows now. */
    fun wentBack() { since = 0; wentAt = now(); turn() }

    /** The press of another [button], once it is its turn ([behind]). */
    fun then(button: Int, run: () -> Unit) { if (behind) { due += Due(button, run); turn() } else run() }

    /**
     * What is left of a press of [button] (its repeats, its release) goes with it: true when the press itself still waits, and
     * then right behind it, before a B that came while it was down. That B waits for the release, so it can't wait for the B.
     */
    fun rest(button: Int, run: () -> Unit): Boolean {
        val at = due.indexOfLast { it.button == button }
        if (at < 0) return false
        due.add(at + 1, Due(button, run))
        return true
    }

    private fun turn() {
        if (turning) return
        turning = true
        frame {
            turning = false
            if (wait > 0) wait--
            if (since >= 0 && (++since >= CLOSED && landed() || now() - wentAt >= LAND_MS)) since = -1
            while (due.isNotEmpty() && if (due.first().button == null) wait == 0 && !holding else since < 0) {
                val next = due.removeFirst()
                next.run()
                // The next one is for what shows after this one.
                if (next.button == null) { if (due.isNotEmpty()) wait = FRAMES; break }
            }
            if (wait > 0 || since >= 0 || due.isNotEmpty()) turn()
        }
    }

    internal companion object {
        /** A press reaches the screens' collectors in the first frame, what they open is composed in the second. */
        const val FRAMES = 3
        /** What B closes counts as open until the frame after it has been composed. */
        const val CLOSED = 2
        /** Longer than that the button is held, not on its way up. */
        const val HOLD_MS = 300L
        /** A page where nothing takes the highlight keeps A waiting no longer than this. */
        const val LAND_MS = 300L

        val buttons = BackAfter(SystemClock::uptimeMillis, { io.github.zahakj.tandem.ui.highlightLanded() }) { run -> Choreographer.getInstance().postFrameCallback { run() } }
    }
}
