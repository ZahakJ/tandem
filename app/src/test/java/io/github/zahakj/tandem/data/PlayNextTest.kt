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

    private fun board(games: List<PlayGame>, list: List<String> = emptyList(), notNow: Map<String, Long> = emptyMap(), notForMe: Set<String> = emptySet(), from: PlayFrom = PlayFrom.All, lengths: PlayLengths = PlayLengths.Evening) =
        PlayNext.board(games, now, zone, lengths, from, list, notNow, notForMe)

    private fun only(game: PlayGame, lengths: PlayLengths = PlayLengths.Evening) = board(listOf(game), lengths = lengths).any.firstOrNull()

    // ------------------------------------------------------------------------------------------- days ago

    @Test fun daysAreCalendarDaysNotHours() {
        // 20:00 now. Played at 23:00 yesterday is yesterday (21 hours); played at 00:30 today is today.
        assertEquals(1, PlayNext.daysBetween(now - 21 * hour * 1000, now, zone))
        assertEquals(0, PlayNext.daysBetween(now - 19 * hour * 1000 - 30 * min * 1000, now, zone))
        assertEquals(3, PlayNext.daysBetween(now - 3 * day, now, zone))
        // A clock set back never gives a day in the future.
        assertEquals(0, PlayNext.daysBetween(now + day, now, zone))
    }

    @Test fun aGameWithNoLastPlayNeverSaysWhen() = assertEquals(listOf(PlaySay.Begun), only(g("comet", play = 2 * hour))!!.says)

    // ------------------------------------------------------------------------------------------- time left

    @Test fun leftIsSaidOnlyWithAKnownLengthNotYetReached() {
        val known = only(g("comet", play = 5 * hour, plays = 2, last = now - 3 * day, ttb = 7 * hour))!!
        assertEquals(listOf(PlaySay.Left((2 * hour).toInt(), (7 * hour).toInt()), PlaySay.Last(3)), known.says)
        assertEquals(PlayKind.Near, known.kind)
        assertEquals(5 * hour, known.played)
        assertEquals((7 * hour).toInt(), known.whole)
        // No length stored: nothing about what is left, and no line of progress.
        val unknown = only(g("comet", play = 5 * hour, plays = 2, last = now - 3 * day))!!
        assertEquals(listOf(PlaySay.Last(3)), unknown.says)
        assertEquals(PlayKind.Carry, unknown.kind)
        assertEquals(0, unknown.whole)
        assertFalse(unknown.known)
        // Played past the length: nothing is "left".
        val past = only(g("comet", play = 9 * hour, plays = 2, last = now - 3 * day, ttb = 7 * hour))!!
        assertFalse(past.says.any { it is PlaySay.Left })
        assertEquals(0, past.whole)
    }

    @Test fun leftStartsAtTwentyMinutes() {
        assertFalse(only(g("comet", play = 7 * hour - 19 * min, plays = 2, last = now - day, ttb = 7 * hour))!!.says.any { it is PlaySay.Left })
        assertTrue(only(g("comet", play = 7 * hour - 20 * min, plays = 2, last = now - day, ttb = 7 * hour))!!.says.any { it is PlaySay.Left })
    }

    @Test fun anEndlessGameHasNothingLeft() {
        val i = only(g("meadow", play = 30 * hour, plays = 2, last = now - day, ttb = 40 * hour, status = "endless"))!!
        assertFalse(i.says.any { it is PlaySay.Left })
    }

    @Test fun nearlyDoneNeedsHalfOfItPlayed() {
        // A short game just begun has little left too, and is not nearly done.
        assertEquals(PlayKind.Carry, only(g("paper", play = 20 * min, plays = 1, last = now - day, ttb = 3 * hour))!!.kind)
        assertEquals(PlayKind.Near, only(g("paper", play = 3 * hour, plays = 1, last = now - day, ttb = 6 * hour))!!.kind)
        assertEquals(PlayKind.Carry, only(g("paper", play = 3 * hour - 60, plays = 1, last = now - day, ttb = 6 * hour))!!.kind)
    }

    // ------------------------------------------------------------------------------------------- what fits

    @Test fun anAverageNeedsThreeSittings() {
        assertEquals(0, g("kite", play = 30 * min, plays = 2).sitting)
        assertEquals((15 * min).toInt(), g("kite", play = 45 * min, plays = 3).sitting)
        // Play time with no count of sittings (brought in from elsewhere) says nothing about them.
        assertEquals(0, g("kite", play = 10 * hour).sitting)
    }

    @Test fun sittingsProveAFitAndTheOppositeAtTheBorder() {
        fun fits(sitting: Long, s: PlaySpan) = PlayNext.fit(g("kite", play = 3 * sitting, plays = 3, last = now - day), s)
        assertEquals(PlayFit.Yes, fits(25 * min, PlaySpan.Short))
        assertEquals(PlayFit.No, fits(25 * min + 1, PlaySpan.Short))
        assertEquals(PlayFit.Yes, fits(25 * min + 1, PlaySpan.Hours))
        assertEquals(PlayFit.Yes, fits(2 * hour, PlaySpan.Hours))
        assertEquals(PlayFit.No, fits(2 * hour + 1, PlaySpan.Hours))
        assertEquals(PlayFit.Yes, fits(90 * min, PlaySpan.Evening))
        assertEquals(PlayFit.No, fits(90 * min - 1, PlaySpan.Evening))
        // The shorter three: every length of sitting up to an hour and a half fits exactly one.
        for (s in listOf(1L, 15 * min, 15 * min + 1, 40 * min, 40 * min + 1, 90 * min)) assertEquals("$s", 1, PlayLengths.Short.spans.count { fits(s, it) == PlayFit.Yes })
    }

    @Test fun withoutSittingsWhatIsLeftOfAShortStoryIsProof() {
        fun fits(ttb: Long, s: PlaySpan) = PlayNext.fit(g("paper", ttb = ttb), s)
        assertEquals(PlayFit.Yes, fits(hour, PlaySpan.Hours))
        assertEquals("over long before the evening is", PlayFit.No, fits(hour, PlaySpan.Evening))
        assertEquals("not finished in twenty minutes, which says nothing about a sitting", PlayFit.Unknown, fits(hour, PlaySpan.Short))
        assertEquals(PlayFit.Unknown, fits(30 * hour, PlaySpan.Evening))
        assertEquals(PlayFit.Unknown, fits(0, PlaySpan.Hours))
    }

    /** Nothing fits twenty minutes or the evening: the nearest does for each, and says how long it is. */
    @Test fun aLengthNothingFitsHasTheNearest() {
        fun at(k: String, m: Long, ago: Int) = g(k, play = 4 * m * min, plays = 4, last = now - ago * day)
        val games = listOf(at("fifty", 50, 1), at("sixty", 60, 2), at("seventy", 70, 3), at("eighty", 80, 4), g("bare"), g("listed", play = 4 * 26 * min, plays = 4, last = now - day))
        // One nobody knows the length of isn't the nearest to anything, but goes before one proven not to fit.
        board(games, list = listOf("listed")).let { a ->
            val led = a.spans.single { a.lead(it)!!.key == "bare" }
            assertEquals(PlayFit.Unknown, a.lead(led)!!.fit(led))
            assertTrue(a.lead(led)!!.says.none { it is PlaySay.Closest })
        }
        val b = board(games, list = listOf("listed"), notForMe = setOf("bare"))
        // The best game leads the length it fits, whatever the others lack.
        assertEquals("fifty", b.lead(PlaySpan.Hours)!!.key)
        assertEquals("sixty", b.lead(PlaySpan.Short)!!.key)
        assertEquals("eighty", b.lead(PlaySpan.Evening)!!.key)
        assertEquals(PlaySay.Closest((60 * min).toInt(), true), b.lead(PlaySpan.Short)!!.says.first())
        assertEquals("never said to fit", PlayFit.No, b.lead(PlaySpan.Short)!!.fit(PlaySpan.Short))
        for (s in b.spans) assertNull(b.note(s))
        val all = b.spans.flatMap { b.line(it) }.map { it.key }
        assertEquals("in one line each", all.size, all.toSet().size)
        assertEquals("nearest first", listOf("fifty", "sixty", "seventy", "eighty"), b.ideas(PlaySpan.Short).map { it.key }.filter { it != "bare" })
        assertEquals("nearest first", listOf("eighty", "seventy", "sixty", "fifty"), b.ideas(PlaySpan.Evening).map { it.key })
    }

    /** What is left of a short story is a length too. */
    @Test fun aShortStoryCanBeTheNearest() {
        val b = board(listOf(g("paper", ttb = hour), g("kite", ttb = 80 * min), g("moon", play = 3 * hour, plays = 3, last = now)))
        val evening = b.lead(PlaySpan.Evening)!!
        assertEquals(PlaySay.Closest((if (evening.key == "kite") 80 * min else hour).toInt(), false), evening.says.first())
    }

    /** Behind the nearest, too, a game says how long it is, whatever else speaks for it. */
    @Test fun allInALineNothingFitsSayHowLong() {
        val done = g("done", play = 9 * hour, plays = 3, last = now - day, status = "finished", dev = "Kite Works", finishedAt = now - day)
        val b = board(listOf(done) + (1..16).map { g("short$it", ttb = hour + it * min, dev = "Kite Works") })
        val line = b.line(PlaySpan.Evening)
        assertTrue("more than the nearest: ${line.map { it.key }}", line.size > 1)
        assertTrue(line.first().says.first() is PlaySay.Closest)
        for (i in line.drop(1)) {
            assertEquals(PlayFit.No, i.fit(PlaySpan.Evening))
            assertTrue("${i.key}: ${i.says}", i.says.first() is PlaySay.Whole)
        }
    }

    @Test fun theOnlyGameIsNotShownTwice() {
        val b = board(listOf(g("lantern", play = 3 * 3 * hour, plays = 3, last = now - day)))
        assertNull(b.lead(PlaySpan.Short))
        assertNull(b.lead(PlaySpan.Hours))
        assertEquals("lantern", b.lead(PlaySpan.Evening)!!.key)
        assertEquals(PlayNote.NothingFits, b.note(PlaySpan.Short))
    }

    // ------------------------------------------------------------------------------------------- trophies

    @Test fun trophiesLeftNeedKnownTrophiesAndAFewToGo() {
        fun says(earned: Int, total: Int) = only(g("drift", play = hour, plays = 1, last = now - day, earned = earned, total = total))!!.says
        assertTrue(says(18, 20).contains(PlaySay.Trophies(2)))
        assertTrue(says(15, 20).contains(PlaySay.Trophies(5)))
        assertFalse(says(14, 20).any { it is PlaySay.Trophies })
        assertFalse(says(20, 20).any { it is PlaySay.Trophies })
        assertFalse(says(-1, 0).any { it is PlaySay.Trophies })
    }

    // ------------------------------------------------------------------------------------------- never started

    @Test fun sameMakerNeedsAFinishedGameOfThatMaker() {
        val lib = listOf(
            g("bay", play = 21 * hour, plays = 9, last = now - 40 * day, status = "finished", dev = "Harbor Lights", title = "Lantern Bay", finishedAt = now - 40 * day),
            g("bloom", dev = " harbor lights "),
        )
        assertEquals(listOf(PlaySay.Unstarted, PlaySay.Maker("Lantern Bay")), board(lib).any.single().says)
        // Played, not finished: no such claim.
        val unfinished = listOf(g("bay", play = 21 * hour, plays = 9, last = now - 40 * day, dev = "Harbor Lights"), g("bloom", dev = "Harbor Lights"))
        assertFalse(board(unfinished, from = PlayFrom.Fresh).any.single().says.any { it is PlaySay.Maker })
    }

    @Test fun addedAndWaitingKeepToTheirDays() {
        assertEquals(listOf(PlaySay.Unstarted, PlaySay.Added(14)), only(g("new", seen = now - 14 * day))!!.says)
        assertEquals(listOf(PlaySay.Unstarted), only(g("new", seen = now - 15 * day))!!.says)
        assertEquals(listOf(PlaySay.Unstarted), only(g("old", seen = now - 29 * day))!!.says)
        assertEquals(listOf(PlaySay.Unstarted, PlaySay.Waiting(now - 30 * day)), only(g("old", seen = now - 30 * day))!!.says)
        // No record of when it came: only that it was never started.
        assertEquals(listOf(PlaySay.Unstarted), only(g("old", seen = 0))!!.says)
    }

    // ------------------------------------------------------------------------------------------- your list

    @Test fun aGameOnYourListIsNeverAnIdeaToo() {
        val b = board(listOf(g("a", rating = 0.9f), g("b", rating = 0.2f), g("c")), list = listOf("a", "gone"))
        val shown = b.any + b.spans.flatMap { b.line(it) + b.ideas(it) }
        assertEquals(setOf("b", "c"), shown.map { it.key }.toSet())
        assertEquals(listOf("a"), b.listed.keys.toList())
    }

    @Test fun yourListShowsWhatIsFinishedOrSetAsideToo() {
        val lib = listOf(g("done", play = 9 * hour, plays = 4, status = "finished"), g("a"), g("hidden", hidden = true))
        val b = board(lib, list = listOf("a", "done", "hidden"), notNow = mapOf("a" to now + day))
        assertEquals(listOf("a", "done"), b.listed.keys.toList())
        assertEquals(PlayKind.Done, b.listed["done"]!!.kind)
        assertEquals("nothing else to suggest, and it says why", PlayNote.OnList, b.note(PlaySpan.Hours))
    }

    // ------------------------------------------------------------------------------------------- the line

    @Test fun noReasonLeadsTwiceInARowWhileAnotherIsLeft() {
        val lib = listOf(
            g("a", play = hour, plays = 1, last = now - day), g("b", play = hour, plays = 1, last = now - 2 * day), g("c", play = hour, plays = 1, last = now - 3 * day),
            g("d", seen = 0), g("e", seen = 0),
        )
        val leads = board(lib).any.map { it.lead!!::class }
        assertEquals(5, leads.size)
        for (i in 1 until leads.size) assertTrue("$leads", leads[i] != leads[i - 1])
    }

    @Test fun noLineIsLongerThanItsRoom() {
        val b = board((1..60).map { g("g$it", seen = 0) })
        assertEquals(PlayNext.MOST, b.any.size)
        assertTrue(b.spans.all { b.line(it).size <= PlayNext.EACH })
    }

    // ------------------------------------------------------------------------------------------- left out

    @Test fun hiddenFinishedShelvedAndNotForMeNeverAppear() {
        val lib = listOf(
            g("hidden", hidden = true), g("done", play = hour, plays = 1, status = "finished"), g("full", play = hour, plays = 1, status = "completed"),
            g("shelved", play = hour, plays = 1, status = "shelved"), g("no"), g("yes"),
        )
        assertEquals(listOf("yes"), board(lib, notForMe = setOf("no")).any.map { it.key })
    }

    @Test fun ideasFromKeepsToStartedOrNot() {
        val lib = listOf(g("begun", play = hour, plays = 1, last = now - day), g("new"))
        assertEquals(listOf("begun"), board(lib, from = PlayFrom.Started).any.map { it.key })
        assertEquals(listOf("new"), board(lib, from = PlayFrom.Fresh).any.map { it.key })
        assertEquals(PlayNote.NothingFits, board(listOf(g("new")), from = PlayFrom.Started).note(PlaySpan.Hours))
    }

    @Test fun notNowKeepsAGameAwayForThreeDaysAndNoLonger() {
        val lib = listOf(g("a"), g("b"))
        val aside = PlayNext.setAside(emptyMap(), "a", now)
        fun at(t: Long) = PlayNext.board(lib, t, zone, notNow = aside).any.map { it.key }.toSet()
        assertEquals(now + 3 * day, aside["a"])
        assertEquals(setOf("b"), at(now))
        assertEquals(setOf("b"), at(now + 3 * day - 1))
        assertEquals(setOf("a", "b"), at(now + 3 * day))
        // Setting another aside later drops what has run out.
        assertEquals(setOf("b"), PlayNext.setAside(aside, "b", now + 4 * day).keys)
    }

    // ------------------------------------------------------------------------------------------- notes

    @Test fun anEmptyLibrarySaysSo() {
        assertEquals(PlayNote.NoGames, board(emptyList()).note(PlaySpan.Hours))
        assertEquals(PlayNote.NoGames, board(listOf(g("hidden", hidden = true))).note(PlaySpan.Any))
        assertEquals(PlayNote.NoGames, PlayBoard.Empty.note(PlaySpan.Evening))
    }

    @Test fun everythingSetAsideSaysSo() = assertEquals(PlayNote.AllSetAside, board(listOf(g("a")), notNow = mapOf("a" to now + day)).note(PlaySpan.Hours))

    // ------------------------------------------------------------------------------------------- speed

    @Test fun aBoardOverThreeThousandGamesIsMadeWithinAFrameOrTwo() {
        val lib = (1..3000).map { i ->
            when (i % 4) {
                0 -> g("g$i", play = i * 60L, plays = 1 + i % 7, last = now - (i % 200) * day, ttb = if (i % 3 == 0) 6 * hour else 0)
                1 -> g("g$i", ttb = (1 + i % 9) * hour, dev = "Maker ${i % 40}")
                2 -> g("g$i", play = 9 * hour, plays = 4, last = now - 50 * day, status = "finished", dev = "Maker ${i % 40}", finishedAt = now - 50 * day)
                else -> g("g$i", seen = now - (i % 90) * day)
            }
        }
        repeat(20) { board(lib) }
        val runs = 50
        val start = System.nanoTime()
        repeat(runs) { board(lib) }
        val ms = (System.nanoTime() - start) / 1e6 / runs
        println("PlayNext: a board over 3000 games in %.2f ms".format(ms))
        assertTrue("$ms ms", ms < 200)
    }
}
