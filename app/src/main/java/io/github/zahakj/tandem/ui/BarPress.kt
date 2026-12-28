package io.github.zahakj.tandem.ui

/**
 * Down in the top bar goes to the page on the press, not on the release: held, it did nothing until it was let go. The
 * page still never gets half a press: the release of the press that left the bar is not for it. Held on, Android's
 * repeats begin once the held pace does, and move on through the page like any held D-pad.
 *
 * Not told apart by when the press began: a stick's release, which Android makes up, doesn't say. Pure, so it is unit tested.
 */
internal class BarPress {
    private var left = false

    /** A new press of Down, wherever it goes: whatever was left of the one before is over. */
    fun fresh() { left = false }

    /** Down on a bar button: true when it goes to the page now. */
    fun leaves(repeat: Int): Boolean {
        if (repeat > 0) return false
        left = true
        return true
    }

    /** Down let go: true when its press was the bar's, and the release stops here. */
    fun ends(): Boolean = left.also { left = false }
}
