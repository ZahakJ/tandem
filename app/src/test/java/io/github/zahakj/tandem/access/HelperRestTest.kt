package io.github.zahakj.tandem.access

import io.github.zahakj.tandem.RunningGames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the helper cleans up (access/Tidy.kt), and when looking at running games lets it rest (RunningGames.nextLook). */
class HelperRestTest {
    @Test fun cleansUpOnceQuiet() {
        val t = Tidy()
        assertTrue(t.worked(0))
        // One look is planned, however many calls come.
        assertFalse(t.worked(500))
        assertEquals(500L, t.due(2_000))
        assertNull(t.due(2_500))
        assertTrue(t.worked(3_000))
    }

    @Test fun cleansUpUnderCallsThatNeverStop() {
        val t = Tidy()
        t.worked(0)
        var now = 0L
        while (true) { now += 1_000; t.worked(now); if (t.due(now) == null) break; assertTrue(now < Tidy.MOST_MS) }
        assertEquals(Tidy.MOST_MS, now)
    }

    @Test fun cleansUpOnlyWhatIsWorthIt() {
        val t = Tidy()
        assertTrue(t.worth(20L shl 20))
        t.done(4L shl 20)
        assertFalse(t.worth((4L shl 20) + 1000))
        assertTrue(t.worth(6L shl 20))
    }

    /** When a game left open behind Tandem is looked at in [ms], with presses at [presses], and how often that woke the home. */
    private fun looks(ms: Long, rests: Boolean, vararg presses: Long): Pair<List<Long>, Int> {
        val out = arrayListOf(0L); var now = 0L; var woke = 0
        while (true) {
            val touched = presses.filter { it <= now }.maxOrNull() ?: -100_000L
            val wait = RunningGames.nextLook(now, out.last(), 12_000, rests, since = 0, touchedAt = touched)
            if (wait == 0L) { out += now; continue }
            now = if (wait != null) now + wait else presses.filter { it > now }.minOrNull() ?: break
            if (now > ms) break
            woke++
        }
        return out to woke
    }

    @Test fun anOpenGameDoesntKeepTheHelperUpWithNobodyThere() {
        assertEquals(listOf(0L, 12_000L, 24_000L) to 3, looks(600_000, rests = true))
        // The first press after a while is answered at once, and it goes on for as long as somebody is there.
        assertEquals(listOf(0L, 12_000L, 24_000L, 300_000L, 312_000L, 324_000L) to 7, looks(600_000, true, 300_000))
    }

    @Test fun whereLookingKeepsNothingUpItGoesOn() {
        assertEquals(51, looks(600_000, rests = false).first.size)
    }
}
