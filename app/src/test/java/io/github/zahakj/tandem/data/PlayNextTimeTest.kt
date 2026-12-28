package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Play next's choices of time on made-up libraries as people have them: large, a few games played, most never started. */
class PlayNextTimeTest {
    private val zone = ZoneOffset.UTC
    private val day = PlayNext.DAY
    private val min = 60L
    private val hour = 3600L
    private val now = LocalDate.of(2026, 12, 24).atTime(20, 0).toInstant(zone).toEpochMilli()

    private fun g(
        title: String, system: String, genre: String?, play: Long = 0, plays: Int = 0, ago: Int = -1, ttb: Long = 0,
        rating: Float? = 0.6f, status: String? = null, maker: String? = null, seen: Int = 200,
    ) = PlayGame(
        WeekGame(
            title, title, system, listOfNotNull(genre), maker, rating, status = status, statusAt = if (status == "finished") now - ago * day else 0,
            playSeconds = play, lastPlayed = if (ago >= 0) now - ago * day else 0, firstSeen = now - seen * day, ttbMain = ttb.toInt(),
        ), plays,
    )

    /** [n] games never started, of every kind and system; every third with a known length. */
    private fun shelf(n: Int): List<PlayGame> {
        val kinds = listOf(
            Triple("Puzzle", "gb", 3L), Triple("Role Playing Game", "snes", 32L), Triple("Platformer", "genesis", 5L), Triple("Shoot 'em up", "arcade", 1L),
            Triple("Action-Adventure", "ps2", 14L), Triple("Racing", "n64", 6L), Triple("Strategy", "gba", 22L), Triple("Fighting", "neogeo", 2L),
            Triple("Visual Novel", "psp", 18L), Triple("Sports", "psx", 0L), Triple("RPG", "switch", 45L),
        )
        return (0 until n).map { i ->
            val (genre, system, length) = kinds[i % kinds.size]
            g("$genre ${i / kinds.size + 1}", system, genre, ttb = if (i % 3 == 0) length * hour else 0, rating = 0.4f + (i * 7 % 11) / 20f, maker = "Maker ${i % 25}")
        }
    }

    /** Six games on the go, one finished, the rest never started. */
    private val mixed = listOf(
        g("Amber Crown", "snes", "RPG", 12 * hour, 8, ago = 1, ttb = 30 * hour, status = "playing"),
        g("Pocket Stacks", "gb", "Puzzle", 3 * hour, 9, ago = 3),
        g("Kite Rally", "n64", "Racing", 5 * hour, 6, ago = 6),
        g("Iron Vale", "ps2", "RPG", 26 * hour, 9, ago = 12, ttb = 45 * hour),
        g("Harbor Nights", "psx", "Adventure", 4 * hour, 2, ago = 20, ttb = 6 * hour),
        g("Moss Garden", "switch", "Simulation", 1 * hour, 2, ago = 40),
        g("Lantern Bay", "psx", "RPG", 21 * hour, 9, ago = 50, ttb = 20 * hour, status = "finished", maker = "Maker 4"),
    ) + shelf(193)

    /** Nothing sat down with three times yet: only genre, system and a length here and there to go by. */
    private val fewSittings = listOf(
        g("Amber Crown", "snes", "RPG", 2 * hour, 1, ago = 1),
        g("Moon Cadets", "arcade", "Shoot 'em up", 20 * min, 1, ago = 9),
        g("Harbor Nights", "psx", "Adventure", 1 * hour, 2, ago = 25),
    ) + shelf(197)

    /** No details at all: not a genre, a length or a rating. */
    private val bare = listOf(g("Amber Crown", "snes", null, 2 * hour, 1, ago = 0, rating = null)) + (1..60).map { g("Game $it", "snes", null, rating = null) }

    private val small = listOf(
        g("Amber Crown", "snes", "RPG", 12 * hour, 8, ago = 1, ttb = 30 * hour),
        g("Pocket Stacks", "gb", "Puzzle"), g("Kite Rally", "n64", "Racing"), g("Iron Vale", "ps2", "RPG"),
    )

    /** The four that matter most: three games, nothing played, no length known anywhere, and a big one. */
    private val three = listOf(g("Amber Crown", "snes", "RPG"), g("Pocket Stacks", "gb", "Puzzle"), g("Kite Rally", "n64", "Racing"))
    private val unplayed = shelf(40)
    private val noLengths = listOf(g("Amber Crown", "snes", "RPG", 2 * hour, 1, ago = 1), g("Kite Rally", "n64", "Racing", 1 * hour, 2, ago = 4)) + shelf(30).map { p -> PlayGame(p.game.copy(ttbMain = 0)) }
    private val big = (0 until 5).flatMap { n -> mixed.map { p -> PlayGame(p.game.copy(key = p.game.key + " " + n, lastPlayed = if (p.game.lastPlayed > 0) p.game.lastPlayed - n * 3 * day else 0), p.plays) } } + shelf(3000)

    private val libraries = mapOf("mixed" to mixed, "few sittings" to fewSittings, "no details" to bare, "small" to small, "three" to three, "nothing played" to unplayed, "no lengths" to noLengths, "big" to big)

    private fun board(games: List<PlayGame>, lengths: PlayLengths = PlayLengths.Evening, list: List<String> = emptyList()) = PlayNext.board(games, now, zone, lengths, list = list)

    /** For reading: what each length gives, in the test's output. */
    @Test fun table() {
        for ((name, games) in libraries) for (l in PlayLengths.entries) board(games, l).let { b ->
            for (s in b.spans) println("$name | ${s.id}: " + b.line(s).joinToString { "${it.key} (${it.fit(s)})" }.ifEmpty { "${b.note(s)}" })
        }
    }

    /** The whole point: another length is another game, in every library with as many games as there are lengths. */
    @Test fun everyLengthHasAGameOfItsOwn() {
        for ((name, games) in libraries) for (l in PlayLengths.entries) {
            val b = board(games, l)
            val leads = b.spans.mapNotNull { b.lead(it)?.key }
            assertEquals("$name ${l.id}: $leads", leads.size, leads.toSet().size)
            assertEquals("$name ${l.id}: $leads", 3, leads.size)
        }
    }

    /** Not only the first: no game is in two lines, so going along one never shows what another length has. */
    @Test fun noGameIsInTwoLines() {
        for ((name, games) in libraries) for (l in PlayLengths.entries) board(games, l).let { b ->
            val all = b.spans.flatMap { b.line(it) }.map { it.key }
            assertEquals(name, all.size, all.toSet().size)
        }
    }

    @Test fun twoGamesLeaveOneLengthSayingSo() {
        val b = board(three.take(2))
        assertEquals(2, b.spans.count { b.lead(it) != null })
        assertEquals(PlayNote.NoMore, b.spans.single { b.lead(it) == null }.let(b::note))
    }

    /** Proof goes before a guess: the game with sittings of twenty minutes leads that length, whatever its kind. */
    @Test fun provenSittingsGoBeforeKinds() {
        val b = board(mixed)
        assertEquals("Pocket Stacks", b.lead(PlaySpan.Short)!!.key)
        assertEquals(PlayFit.Yes, b.lead(PlaySpan.Short)!!.fit(PlaySpan.Short))
        assertEquals(PlayFit.Yes, b.lead(PlaySpan.Evening)!!.fit(PlaySpan.Evening))
        for (s in b.spans) assertTrue(b.line(s).none { it.fit(s) == PlayFit.No })
    }

    /** With nothing proven, the kind of game goes by the length: puzzles for minutes, role playing for the evening. */
    @Test fun theKindOfGameSuitsTheTime() {
        val games = fewSittings.associateBy { it.game.key }
        val b = board(fewSittings)
        fun kinds(s: PlaySpan) = b.line(s).map { games.getValue(it.key).game }
        assertTrue(kinds(PlaySpan.Short).toString(), kinds(PlaySpan.Short).none { w -> w.genres.any { it == "RPG" || it == "Role Playing Game" } })
        assertTrue(kinds(PlaySpan.Evening).toString(), kinds(PlaySpan.Evening).none { w -> w.genres.any { it == "Puzzle" || it == "Shoot 'em up" } })
    }

    /** What is only a guess is never claimed: neither a fit nor a length. */
    @Test fun aGuessIsNeverSaid() {
        for (games in listOf(three, bare, noLengths)) for (l in PlayLengths.entries) board(games, l).let { b ->
            for (i in b.spans.flatMap { b.line(it) } + b.any) {
                assertTrue(i.key, i.fits.isEmpty() && i.misses.isEmpty() && !i.known)
                assertTrue(i.key, i.says.none { it is PlaySay.Sittings || it is PlaySay.Left || it is PlaySay.Whole })
            }
            assertTrue(b.learning)
        }
    }

    /** Your list takes its games out of the ideas, and the lengths still differ. */
    @Test fun yourListLeavesTheLengthsApart() {
        val list = listOf("Pocket Stacks", "Amber Crown")
        val b = board(mixed, list = list)
        val leads = b.spans.map { b.lead(it)!!.key }
        assertEquals(3, leads.toSet().size)
        assertTrue(leads.none { it in list })
    }

    @Test fun theSameLibraryGivesTheSameBoardInAnyOrder() {
        for ((_, games) in libraries) {
            val a = board(games)
            val b = board(games.shuffled(java.util.Random(7)))
            assertEquals(a.lines, b.lines)
            assertEquals(a.any, b.any)
        }
    }
}
