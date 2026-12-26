package io.github.zahakj.tandem

/**
 * A press belongs to the page it began on. Holding A to confirm closes the question while A is still down; what is
 * left of that press, its repeats and its release, does nothing on what shows next, until A is let go and pressed
 * again. One place for every screen and dialog: MainActivity asks it before anything else sees A or B, and so do the
 * companion's and Tandem Monitor's own windows. Pure, tested in HeldPressTest.
 *
 * A new press always goes through, however fast, and so does the D-pad, held or not. B's release goes through too: B
 * acts as it goes down, and the pages that take it wait for the release.
 */
class HeldPress {
    enum class Key { A, B }

    private var down = false
    private var began: Any? = null

    /** Changes with each press of A and when one ends or is [spend]: what a long press compares ([stands]). */
    var press = 0
        private set

    /**
     * True when this event may go on. [place] is what is open now: it only matters whether it is still the one the
     * press began on. [kept]: the release still belongs to what began, whatever opened (a tile being moved).
     */
    fun passes(key: Key, isDown: Boolean, repeat: Int, place: Any?, kept: Boolean = false): Boolean {
        // Nothing needs A or B repeated: long presses keep their own time.
        if (isDown && repeat > 0) return false
        if (key == Key.B) return true
        if (isDown) {
            down = true; began = place; press++
            return true
        }
        // Not down: the press began somewhere else, in another app or before the screensaver ended.
        val own = down && (kept || began == place)
        end()
        return own
    }

    /** The press has done what it was for (a hold confirmed): its release does nothing, on the same page either. */
    fun spend() { if (down) end() }

    /** The long press that began with [press] may still happen: A wasn't let go, and nothing opened or closed since. */
    fun stands(since: Int, place: Any?): Boolean = press == since && (!down || began == place)

    private fun end() { down = false; began = null; press++ }

    companion object {
        /** The library's: one for both screens, as its keys all go through MainActivity. */
        val library = HeldPress()
    }
}
