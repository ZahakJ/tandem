package io.github.zahakj.tandem.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HoldsTest {
    private val none = emptySet<Hold>()

    @Test fun gamesHoldItUnlessThePlayerWantsIt() {
        assertEquals(setOf(Hold.Game), Around(game = true).holds())
        assertEquals(none, Around(game = true, inGames = true).holds())
        assertEquals("tied to the game: with the switch off too", none, Around(game = true, tied = true).holds())
    }

    @Test fun sleepHoldsItUnlessThePlayerWantsIt() {
        assertEquals(setOf(Hold.Asleep), Around(asleep = true).holds())
        assertEquals(none, Around(asleep = true, screenOff = true).holds())
        assertEquals("a tie to a game says nothing about sleep", setOf(Hold.Asleep), Around(game = true, tied = true, asleep = true).holds())
    }

    @Test fun behindAGameItAsksForNothingAndLosesNothing() {
        assertFalse(Around(game = true, inGames = true).focus())
        assertEquals(none, Around(game = true, inGames = true, focusLost = true).holds())
        assertEquals(setOf(Hold.Focus), Around(focusLost = true).holds())
    }

    @Test fun silenceAndCallsAlwaysHold() =
        assertEquals(setOf(Hold.Unheard, Hold.Call), Around(game = true, tied = true, unheard = true, call = true).holds())

    @Test fun theTimerEndsGently() {
        val s = Sleepy.At(100_000)
        assertEquals(1f, Sleepy.level(s, 0), 0f)
        assertEquals(0.5f, Sleepy.level(s, 90_000), 0.001f)
        assertEquals(0f, Sleepy.level(s, 100_001), 0f)
        assertEquals(1f, Sleepy.level(Sleepy.EndOfSong, 0), 0f)
    }
}
