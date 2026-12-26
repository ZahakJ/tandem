package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private val libraries = mapOf("mixed" to mixed, "few sittings" to fewSittings, "no details" to bare, "small" to small)

    private fun line(games: List<PlayGame>, span: PlaySpan, kind: PlayKind? = null) = PlayNext.ideas(games, now, zone, span, kind).ideas

    private fun leads(games: List<PlayGame>) = PlaySpan.entries.map { line(games, it).first().key }

    /** For reading: what each time gives, in the test's output. */
    @Test fun table() {
        for ((name, games) in libraries) for (span in PlaySpan.entries)
            println("TABLE | $name (${games.size}) | ${span.id} | ${line(games, span).take(3).joinToString(" | ") { "${it.key} [${it.kind.id}${if (it.fits) ", fits" else ""}] ${it.says}" }}")
    }

    @Test fun everyTimeLeadsWithAGameOfItsOwn() {
        for ((name, games) in libraries) assertEquals("$name: ${leads(games)}", 4, leads(games).toSet().size)
    }

    @Test fun theGamePlayedLastLeadsOneOfThemAtMost() {
        for ((name, games) in libraries) assertTrue("$name: ${leads(games)}", leads(games).count { it == "Amber Crown" } <= 1)
    }

    @Test fun allEveningIsNotTheSameAsNoChoice() {
        for ((name, games) in libraries) assertFalse(name, line(games, PlaySpan.Evening) == line(games, PlaySpan.Any))
    }

    @Test fun theKindOfGameSuitsTheTime() {
        val games = fewSittings.associateBy { it.game.key }
        fun buckets(span: PlaySpan) = line(fewSittings, span).take(3).map { it.key to games.getValue(it.key).game.buckets }
        val long = setOf("rpg", "strategy", "visualnovel")
        val quick = setOf("puzzle", "shooter", "fighting", "racing", "sports")
        assertTrue("${buckets(PlaySpan.Short)}", buckets(PlaySpan.Short).none { (_, b) -> b.any { it in long } })
        // A short kind of game only where its own length is known to fill the evening.
        assertTrue("${buckets(PlaySpan.Evening)}", buckets(PlaySpan.Evening).none { (key, b) -> b.any { it in quick } && games.getValue(key).game.ttbMain < 2 * hour })
    }

    @Test fun provenSittingsGoBeforeKinds() {
        assertEquals("Pocket Stacks", line(mixed, PlaySpan.Short).first().key)
        assertEquals("Kite Rally", line(mixed, PlaySpan.Hours).first().key)
        assertEquals("Iron Vale", line(mixed, PlaySpan.Evening).first().key)
    }

    @Test fun aGameShownForAnotherTimeGoesDown() {
        val was = line(mixed, PlaySpan.Short)
        val seen = PlayNext.ideas(mixed, now, zone, PlaySpan.Short, shown = setOf(was[0].key, was[1].key)).ideas
        assertFalse(seen.first().key in setOf(was[0].key, was[1].key))
        // With nothing else there it still comes up.
        val one = listOf(g("Pocket Stacks", "gb", "Puzzle"))
        for (span in PlaySpan.entries) assertEquals("Pocket Stacks", PlayNext.ideas(one, now, zone, span, shown = setOf("Pocket Stacks")).ideas.single().key)
    }

    @Test fun eachKindHasALineOfItsOwnForEachTimeToo() {
        for (kind in PlayKind.entries) assertEquals("$kind", 4, PlaySpan.entries.map { line(mixed, it, kind).first().key }.toSet().size)
    }

    @Test fun aGuessFromTheKindOfGameIsNeverSaid() {
        for (games in libraries.values) {
            val by = games.associateBy { it.game.key }
            for (span in PlaySpan.entries) for (i in line(games, span)) {
                val p = by.getValue(i.key)
                assertEquals(i.key, i.fits, PlayNext.fits(p.sitting, span))
                for (s in i.says) when (s) {
                    is PlaySay.Sittings -> assertEquals(p.sitting, s.seconds)
                    is PlaySay.Whole -> assertEquals(p.game.ttbMain, s.seconds)
                    is PlaySay.Left -> assertEquals(p.game.ttbMain - p.game.playSeconds, s.seconds.toLong())
                    else -> Unit
                }
            }
        }
    }

    @Test fun whatIsLeftOfAStoryCounts() {
        val soon = g("Soon Done", "psx", "Adventure", 5 * hour, 2, ago = 30, ttb = 6 * hour + 30 * min)
        val long = g("Long Way", "psx", "Adventure", 5 * hour, 2, ago = 30, ttb = 40 * hour)
        assertTrue(PlayNext.suits(soon, (90 * min).toInt(), PlaySpan.Hours) > PlayNext.suits(long, (35 * hour).toInt(), PlaySpan.Hours))
        assertTrue(PlayNext.suits(long, (35 * hour).toInt(), PlaySpan.Evening) > PlayNext.suits(soon, (90 * min).toInt(), PlaySpan.Evening))
    }

    @Test fun theSameLibraryGivesTheSameLineInAnyOrder() {
        for (span in PlaySpan.entries) assertEquals(line(mixed, span), line(mixed.reversed(), span))
    }
}
