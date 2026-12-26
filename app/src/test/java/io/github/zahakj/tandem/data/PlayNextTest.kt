package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Play next's ideas (PlayNext.kt) on a made-up library: what is said only with the facts that prove it, at the borders. */
class PlayNextTest {
    private val zone = ZoneOffset.UTC
    private val day = PlayNext.DAY
    private val min = 60L
    private val hour = 3600L
    /** Thursday 24 December 2026, 20:00. */
    private val now = LocalDate.of(2026, 12, 24).atTime(20, 0).toInstant(zone).toEpochMilli()

    private fun g(
        key: String, play: Long = 0, plays: Int = 0, last: Long = 0, ttb: Long = 0, status: String? = null, dev: String? = null, seen: Long = now - 20 * day,
        earned: Int = -1, total: Int = 0, hidden: Boolean = false, rating: Float? = 0.6f, title: String = key, finishedAt: Long = 0,
    ) = PlayGame(
        WeekGame(key, title, "snes", listOf("Platform"), dev, rating, false, hidden, status, finishedAt, finishedAt, play, last, seen, ttb.toInt(), earned, total), plays,
    )

    private fun ideas(games: List<PlayGame>, span: PlaySpan = PlaySpan.Any, kind: PlayKind? = null, list: List<String> = emptyList(), notNow: Map<String, Long> = emptyMap(), notForMe: Set<String> = emptySet()) =
        PlayNext.ideas(games, now, zone, span, kind, list, notNow, notForMe)

    private fun only(game: PlayGame, span: PlaySpan = PlaySpan.Any, kind: PlayKind? = null) = ideas(listOf(game), span, kind).ideas.firstOrNull()

    // ------------------------------------------------------------------------------------------- days ago

    @Test fun daysAreCalendarDaysNotHours() {
        // 20:00 now. Played at 23:00 yesterday is yesterday (21 hours); played at 00:30 today is today.
        assertEquals(1, PlayNext.daysBetween(now - 21 * hour * 1000, now, zone))
        assertEquals(0, PlayNext.daysBetween(now - 19 * hour * 1000 - 30 * min * 1000, now, zone))
        assertEquals(3, PlayNext.daysBetween(now - 3 * day, now, zone))
        // A clock set back never gives a day in the future.
        assertEquals(0, PlayNext.daysBetween(now + day, now, zone))
    }

    @Test fun aGameWithNoLastPlayNeverSaysWhen() {
        val i = only(g("comet", play = 2 * hour))!!
        assertEquals(listOf(PlaySay.Begun), i.says)
    }

    // ------------------------------------------------------------------------------------------- time left

    @Test fun leftIsSaidOnlyWithAKnownLengthNotYetReached() {
        val known = only(g("comet", play = 5 * hour, plays = 2, last = now - 3 * day, ttb = 7 * hour))!!
        assertEquals(listOf(PlaySay.Last(3), PlaySay.Left((2 * hour).toInt())), known.says)
        assertEquals(5 * hour, known.played)
        assertEquals((7 * hour).toInt(), known.whole)
        // No length stored: nothing about what is left, and no line of progress.
        val unknown = only(g("comet", play = 5 * hour, plays = 2, last = now - 3 * day))!!
        assertEquals(listOf(PlaySay.Last(3)), unknown.says)
        assertEquals(0, unknown.whole)
        // Played past the length: nothing is "left".
        val past = only(g("comet", play = 9 * hour, plays = 2, last = now - 3 * day, ttb = 7 * hour))!!
        assertFalse(past.says.any { it is PlaySay.Left })
        assertEquals(0, past.whole)
    }

    @Test fun leftStartsAtTwentyMinutes() {
        val under = only(g("comet", play = 7 * hour - 19 * min, plays = 2, last = now - day, ttb = 7 * hour))!!
        assertFalse(under.says.any { it is PlaySay.Left })
        val at = only(g("comet", play = 7 * hour - 20 * min, plays = 2, last = now - day, ttb = 7 * hour))!!
        assertTrue(at.says.contains(PlaySay.Left((20 * min).toInt())))
    }

    @Test fun anEndlessGameHasNothingLeft() {
        val i = only(g("meadow", play = 30 * hour, plays = 2, last = now - day, ttb = 40 * hour, status = "endless"))!!
        assertFalse(i.says.any { it is PlaySay.Left })
    }

    // ------------------------------------------------------------------------------------------- sittings

    @Test fun anAverageNeedsThreeSittings() {
        assertEquals(0, g("kite", play = 30 * min, plays = 2).sitting)
        assertEquals((15 * min).toInt(), g("kite", play = 45 * min, plays = 3).sitting)
        // Play time with no count of sittings (brought in from elsewhere) says nothing about them.
        assertEquals(0, g("kite", play = 10 * hour).sitting)
    }

    @Test fun twentyMinutesIsProvenOnlyByShortSittings() {
        val fits = only(g("kite", play = 3 * 25 * min, plays = 3, last = now - 4 * day), PlaySpan.Short)!!
        assertTrue(fits.fits)
        assertEquals(listOf(PlaySay.Last(4), PlaySay.Sittings((25 * min).toInt())), fits.says)
        // A second over: offered still, but nothing claims it fits.
        val over = only(g("kite", play = 3 * 25 * min + 3, plays = 3, last = now - 4 * day), PlaySpan.Short)!!
        assertFalse(over.fits)
        // Too few sittings to know: offered, unproven.
        val unknown = only(g("kite", play = 30 * min, plays = 2, last = now - 4 * day), PlaySpan.Short)!!
        assertFalse(unknown.fits)
        assertFalse(unknown.says.any { it is PlaySay.Sittings })
    }

    @Test fun sittingsProvenTooLongAreNotOfferedForTwentyMinutes() {
        assertNull(only(g("lantern", play = 3 * 45 * min + 3, plays = 3, last = now - day), PlaySpan.Short))
        assertTrue(only(g("lantern", play = 3 * 45 * min, plays = 3, last = now - day), PlaySpan.Short) != null)
        // With any time it is offered as ever.
        assertTrue(only(g("lantern", play = 3 * 50 * min, plays = 3, last = now - day)) != null)
    }

    @Test fun withNoTimeChosenNothingIsSaidToFit() {
        assertFalse(only(g("kite", play = 45 * min, plays = 3, last = now - day))!!.fits)
    }

    // ------------------------------------------------------------------------------------------- trophies

    @Test fun trophiesLeftNeedKnownTrophiesAndAFewToGo() {
        val near = only(g("drift", play = hour, plays = 1, last = now - day, earned = 18, total = 20))!!
        assertTrue(near.says.contains(PlaySay.Trophies(2)))
        val five = only(g("drift", play = hour, plays = 1, last = now - day, earned = 15, total = 20))!!
        assertTrue(five.says.contains(PlaySay.Trophies(5)))
        val six = only(g("drift", play = hour, plays = 1, last = now - day, earned = 14, total = 20))!!
        assertFalse(six.says.any { it is PlaySay.Trophies })
        val all = only(g("drift", play = hour, plays = 1, last = now - day, earned = 20, total = 20))!!
        assertFalse(all.says.any { it is PlaySay.Trophies })
        val none = only(g("drift", play = hour, plays = 1, last = now - day))!!
        assertFalse(none.says.any { it is PlaySay.Trophies })
    }

    // ------------------------------------------------------------------------------------------- never started

    @Test fun sameMakerNeedsAFinishedGameOfThatMaker() {
        val lib = listOf(
            g("bay", play = 21 * hour, plays = 9, last = now - 40 * day, status = "finished", dev = "Harbor Lights", title = "Lantern Bay", finishedAt = now - 40 * day),
            g("bloom", dev = " harbor lights "),
        )
        assertEquals(listOf(PlaySay.Unstarted, PlaySay.Maker("Lantern Bay")), ideas(lib).ideas.single().says)
        // Played, not finished: no such claim.
        val unfinished = listOf(g("bay", play = 21 * hour, plays = 9, last = now - 40 * day, dev = "Harbor Lights"), g("bloom", dev = "Harbor Lights"))
        assertFalse(ideas(unfinished, kind = PlayKind.Fresh).ideas.single().says.any { it is PlaySay.Maker })
    }

    @Test fun addedAndWaitingKeepToTheirDays() {
        assertEquals(listOf(PlaySay.Added(14)), only(g("new", seen = now - 14 * day))!!.says)
        assertEquals(listOf(PlaySay.Unstarted), only(g("new", seen = now - 15 * day))!!.says)
        assertEquals(listOf(PlaySay.Unstarted), only(g("old", seen = now - 29 * day))!!.says)
        assertEquals(listOf(PlaySay.Waiting(now - 30 * day)), only(g("old", seen = now - 30 * day))!!.says)
        // No record of when it came: only that it was never started.
        assertEquals(listOf(PlaySay.Unstarted), only(g("old", seen = 0))!!.says)
    }

    @Test fun yourOwnListSaysSoAndComesFirst() {
        val lib = listOf(g("a", rating = 0.9f), g("b", rating = 0.2f))
        val out = ideas(lib, list = listOf("b")).ideas
        assertEquals("b", out.first().key)
        assertEquals(listOf(PlaySay.Queued), out.first().says)
    }

    // ------------------------------------------------------------------------------------------- quick to finish

    @Test fun quickToFinishNeedsAKnownShortLength() {
        assertEquals(listOf(PlaySay.Whole((3 * hour).toInt())), only(g("paper", ttb = 3 * hour), kind = PlayKind.Quick)!!.says)
        assertNull(only(g("paper", ttb = 3 * hour + 1), kind = PlayKind.Quick))
        assertNull(only(g("paper"), kind = PlayKind.Quick))
        // Started, with three hours or less left.
        val left = only(g("paper", play = 5 * hour, plays = 2, last = now - 2 * day, ttb = 8 * hour), kind = PlayKind.Quick)!!
        assertEquals(listOf(PlaySay.Last(2), PlaySay.Left((3 * hour).toInt())), left.says)
        assertNull(only(g("paper", play = 5 * hour - 1, plays = 2, last = now - 2 * day, ttb = 8 * hour), kind = PlayKind.Quick))
    }

    // ------------------------------------------------------------------------------------------- the line

    @Test fun noReasonLeadsTwiceInARowWhileAnotherIsLeft() {
        val lib = listOf(
            g("a", play = hour, plays = 1, last = now - day), g("b", play = hour, plays = 1, last = now - 2 * day), g("c", play = hour, plays = 1, last = now - 3 * day),
            g("d", seen = 0), g("e", seen = 0),
        )
        val out = ideas(lib).ideas
        assertEquals(5, out.size)
        val leads = out.map { it.lead!!::class }
        // Three of one and two of the other: they can alternate all the way.
        for (i in 1 until leads.size) assertTrue("$leads", leads[i] != leads[i - 1])
    }

    @Test fun whenOnlyOneKindOfReasonIsLeftItMayRepeat() {
        val lib = listOf(g("a", seen = 0), g("b", seen = 0), g("c", seen = 0))
        assertEquals(3, ideas(lib).ideas.size)
    }

    @Test fun aGameComesUpOnceEvenWhenTwoKindsWouldTakeIt() {
        val lib = listOf(g("paper", play = 5 * hour, plays = 2, last = now - 2 * day, ttb = 8 * hour))
        assertEquals(1, ideas(lib).ideas.size)
    }

    @Test fun theLineIsNeverLongerThanTwelve() {
        val lib = (1..40).map { g("g$it", seen = 0) }
        assertEquals(PlayNext.MOST, ideas(lib).ideas.size)
    }

    // ------------------------------------------------------------------------------------------- left out

    @Test fun hiddenFinishedShelvedAndNotForMeNeverAppear() {
        val lib = listOf(
            g("hidden", hidden = true), g("done", play = hour, plays = 1, status = "finished"), g("full", play = hour, plays = 1, status = "completed"),
            g("shelved", play = hour, plays = 1, status = "shelved"), g("no"), g("yes"),
        )
        assertEquals(listOf("yes"), ideas(lib, notForMe = setOf("no")).ideas.map { it.key })
    }

    @Test fun notNowKeepsAGameAwayForThreeDaysAndNoLonger() {
        val lib = listOf(g("a"), g("b"))
        val aside = PlayNext.setAside(emptyMap(), "a", now)
        assertEquals(now + 3 * day, aside["a"])
        assertEquals(listOf("b"), PlayNext.ideas(lib, now, zone, notNow = aside).ideas.map { it.key })
        assertEquals(listOf("b"), PlayNext.ideas(lib, now + 3 * day - 1, zone, notNow = aside).ideas.map { it.key })
        assertEquals(setOf("a", "b"), PlayNext.ideas(lib, now + 3 * day, zone, notNow = aside).ideas.map { it.key }.toSet())
        // Setting another aside later drops what has run out.
        assertEquals(setOf("b"), PlayNext.setAside(aside, "b", now + 4 * day).keys)
    }

    // ------------------------------------------------------------------------------------------- notes

    @Test fun anEmptyLibrarySaysSo() {
        assertEquals(PlayIdeas.Empty, ideas(emptyList()))
        assertEquals(PlayNote.NoGames, ideas(listOf(g("hidden", hidden = true))).note)
    }

    @Test fun aLibraryNeverPlayedStillHasPlacesToStart() {
        val out = ideas(listOf(g("a"), g("b")))
        assertEquals(PlayNote.NoHistory, out.note)
        assertEquals(2, out.ideas.size)
        // One play anywhere and it is no longer said.
        assertNull(ideas(listOf(g("a"), g("b", play = 60, plays = 1, last = now))).note)
    }

    @Test fun choicesThatLeaveNothingSaySo() {
        val out = ideas(listOf(g("a")), kind = PlayKind.Carry)
        assertTrue(out.ideas.isEmpty())
        assertEquals(PlayNote.NothingFits, out.note)
    }

    @Test fun everythingSetAsideSaysSo() {
        val out = ideas(listOf(g("a")), notNow = mapOf("a" to now + day))
        assertTrue(out.ideas.isEmpty())
        assertEquals(PlayNote.AllSetAside, out.note)
    }

    // ------------------------------------------------------------------------------------------- speed

    @Test fun aLineOverThreeThousandGamesIsMadeWithinAFrameOrTwo() {
        val lib = (1..3000).map { i ->
            when (i % 4) {
                0 -> g("g$i", play = i * 60L, plays = 1 + i % 7, last = now - (i % 200) * day, ttb = if (i % 3 == 0) 6 * hour else 0)
                1 -> g("g$i", ttb = (1 + i % 9) * hour, dev = "Maker ${i % 40}")
                2 -> g("g$i", play = 9 * hour, plays = 4, last = now - 50 * day, status = "finished", dev = "Maker ${i % 40}", finishedAt = now - 50 * day)
                else -> g("g$i", seen = now - (i % 90) * day)
            }
        }
        repeat(20) { ideas(lib) }
        val runs = 50
        val start = System.nanoTime()
        repeat(runs) { ideas(lib, span = if (it % 2 == 0) PlaySpan.Any else PlaySpan.Short) }
        val ms = (System.nanoTime() - start) / 1e6 / runs
        println("PlayNext: a line over 3000 games in %.2f ms".format(ms))
        assertEquals(PlayNext.MOST, ideas(lib).ideas.size)
        assertTrue("took $ms ms", ms < 100)
    }
}
