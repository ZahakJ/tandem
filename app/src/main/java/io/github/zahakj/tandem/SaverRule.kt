package io.github.zahakj.tandem

/**
 * When the screensaver comes, how long it stays, and when Tandem keeps the screen on for it. Plain, without Android
 * ([io.github.zahakj.tandem.ui.HomeHost] runs it): SaverRuleTest.
 *
 * Android turns the screen off at its own timeout, a minute on some handhelds, and runs a screensaver of its own
 * only while charging. So a screensaver set to come after ten minutes never came. Once it is switched on, Tandem in
 * front keeps the screen on until it has come and gone, then lets go, and the device sleeps by its own rules.
 */
object SaverRule {
    /** The times it can start after, in minutes; 2 is the shortest. */
    val STARTS = listOf(2, 5, 10, 15, 30)
    /** How long it can play before the screen goes dark, in minutes. */
    val RUNS = listOf(5, 10, 30, 60)
    /** On battery, at this charge or less, the screen is not kept on, and goes dark in place of a screensaver. */
    const val LOW_BATTERY = 15
    /** The choice that is no picture at all. */
    const val DARK = "dark"

    enum class Step {
        /** Nothing: the device's own rules, as if there were no screensaver. */
        Leave,
        /** The screen stays on, waiting for the time to come. */
        Hold,
        /** The screensaver shows, and the screen stays on for it. */
        Show,
        /** Black, and the screen may go off. */
        Dark,
    }

    /**
     * What to do now. [startAfter]: minutes without input before it comes, 0 when it is switched off. [idleMs]: since
     * the last input. [shownMs]: since it came, null while it isn't there (it can be started by hand, switched off or
     * not). [asked]: something waits for an answer or has the other screen, so it doesn't come over it. [low]: the battery is
     * nearly empty, so nothing holds the screen on; the device's own timeout may well turn it off before the time comes.
     */
    fun step(startAfter: Int, runMinutes: Int, saver: String, idleMs: Long, shownMs: Long?, asked: Boolean, low: Boolean): Step {
        if (shownMs != null) return if (low || saver == DARK || shownMs >= runMinutes * 60_000L) Step.Dark else Step.Show
        if (startAfter <= 0 || asked) return Step.Leave
        if (idleMs < startAfter * 60_000L) return if (low) Step.Leave else Step.Hold
        return if (low || saver == DARK) Step.Dark else Step.Show
    }

    /**
     * Whether what runs is looked at first: an open game alone ([held]) keeps the screensaver, which would be [next], from
     * coming, and nobody looked since the last input. It may have ended meanwhile. Still open, it is looked at now and then.
     */
    fun looksFirst(next: Step, held: Boolean, now: Long, lookedAt: Long, touchedAt: Long): Boolean =
        held && (next == Step.Show || next == Step.Dark) && (lookedAt < touchedAt || now - lookedAt >= LOOK_MS)

    private const val LOOK_MS = 5 * 60_000L

    /** Whether the screen is kept on during [s]. */
    fun holds(s: Step): Boolean = s == Step.Hold || s == Step.Show

    fun low(level: Int, plugged: Boolean): Boolean = !plugged && level in 0..LOW_BATTERY
}
