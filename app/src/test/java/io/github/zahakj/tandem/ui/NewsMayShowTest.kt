package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.SecondaryHome
import io.github.zahakj.tandem.data.SystemPrefs
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When a game counts as in front on the other screen, and when Tandem's own news (a new version) may come up. */
@RunWith(RobolectricTestRunner::class)
class NewsMayShowTest {
    @After fun back() {
        ScreenRoles.bottomTaken = false; ScreenRoles.gameBelow = null; SecondaryHome.inFront = false; Toasts.message = null
        ScreenRoles.hasBottom = true; ScreenRoles.plainSecond = false
        SystemPrefs.update { it.copy(singleScreen = false) }
    }

    private fun other(taken: Boolean = false, home: Boolean = false, below: Boolean? = null, started: Boolean = false, open: Boolean = false, plain: Boolean = false, used: Boolean = true) =
        ScreenRoles.gameOnOther(taken, home, below, started, open, plain, used)

    @Test fun aGameLeftOpenBehindTandemIsNotInFront() {
        assertFalse(other(open = true))
        // Its own screen was the bottom one before, and Tandem's bottom screen has it again.
        assertFalse(other(open = true, started = true))
    }

    @Test fun aGameOnTheOtherScreenIsInFront() {
        assertTrue(other(taken = true, below = true))
        assertTrue("found there by itself", other(taken = true, open = true))
        assertTrue("without device access", other(taken = true, started = true))
        assertTrue("a screen only games use", other(plain = true, open = true))
        assertFalse(other(plain = true))
    }

    @Test fun anAppOnTheOtherScreenIsNoGameEvenWithOneOpenBehind() {
        assertFalse(other(taken = true, below = false))
        assertFalse(other(taken = true, below = false, open = true, started = true))
        assertFalse(other(taken = true))
    }

    @Test fun aGameThatEndedThereIsOver() = assertFalse(other(taken = true, home = true, below = true, started = true))

    @Test fun sentBelowThenTheScreenIsGoneAndTandemBackInFront() {
        ScreenRoles.gameBelow = true; ScreenRoles.bottomTaken = true
        assertTrue(ScreenRoles.gameOnOther())
        ScreenRoles.hasBottom = false
        assertFalse("unplugged", ScreenRoles.gameOnOther())
        ScreenRoles.noPageBelow()
        assertFalse(ScreenRoles.bottomTaken)
        // A screen plugged in again, or one that never takes a page of Tandem's: nothing of before counts.
        ScreenRoles.plainSecond = true
        assertFalse(ScreenRoles.gameOnOther())
        assertTrue(newsMayShow())
    }

    /** A game left open behind Tandem has no screen, and the screensaver comes; on a second screen only games use it may be in front. */
    @Test fun theScreensaverComesWithAGameLeftOpen() {
        val games = io.github.zahakj.tandem.RunningGames
        fun list(l: List<io.github.zahakj.tandem.RunningGame>) = games.javaClass.getDeclaredMethod("setList", List::class.java).apply { isAccessible = true }.invoke(games, l)
        list(listOf(io.github.zahakj.tandem.RunningGame("one.player", "Player", null, 1L)))
        try {
            // Two screens, both Tandem's: the second can take games too.
            ScreenRoles.plainSecond = true
            assertFalse(saverWouldIntrude())
            ScreenRoles.hasBottom = false
            assertTrue(saverWouldIntrude())
        } finally { list(emptyList()) }
        assertFalse(saverWouldIntrude())
    }

    @Test fun singleScreenModeHasNoOtherScreen() {
        ScreenRoles.gameBelow = true; ScreenRoles.bottomTaken = true
        SystemPrefs.update { it.copy(singleScreen = true) }
        assertFalse(ScreenRoles.gameOnOther())
        assertTrue(newsMayShow())
        assertFalse(other(taken = true, below = true, open = true, started = true, used = false))
        assertFalse(other(plain = true, open = true, used = false))
    }

    @Test fun newsShowsBesideAnAppButNotBesideAGameOrOverAnotherMessage() {
        assertTrue(newsMayShow())
        ScreenRoles.bottomTaken = true
        ScreenRoles.gameBelow = false
        assertTrue("a video below", newsMayShow())
        assertTrue("the screensaver still keeps away from it", saverWouldIntrude())
        ScreenRoles.gameBelow = true
        assertFalse("a game below", newsMayShow())
        assertTrue("after a day without a look", newsMayShow(anyway = true))
        ScreenRoles.bottomTaken = false
        Toasts.message = "Saved"
        assertFalse(newsMayShow())
    }
}
