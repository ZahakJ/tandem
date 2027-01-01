package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.ui.normalize
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Finding and sorting games by how long they take (GameLength.kt). */
@RunWith(RobolectricTestRunner::class)
class GameLengthTest {
    private fun h(n: Double) = (n * 3600).toLong()
    private fun game(name: String, length: Double? = null, left: Double? = null, progress: Float? = null, underWay: Boolean = left != null) =
        SmartGame(name, name, "gba", length = length?.let(::h), left = left?.let(::h), progress = progress, underWay = underWay)

    private val all = listOf(
        game("Endless Field"), game("Long Road", 60.0, 5.0, 0.9f), game("Short Circuit", 25.0, 20.0, 0.2f), game("Tiny Tale", 2.0),
        game("Evening Star", 3.2), game("Quest", 10.4, progress = 1f), game("Lost Log", underWay = true),
    )
    private fun SmartRule.names() = apply(all, 0) { it }.map { it.title }
    private fun typed(s: String) = GameLength.typed(normalize(s))
    private fun search(s: String, f: SearchFilter = SearchFilter()) = SearchFilter.results(all, normalize(s), f, 100, { normalize(it.title) }, { it }).first.map { it.title }

    @Test fun eachStepIsUpToItsHours() {
        assertEquals(listOf("Evening Star", "Tiny Tale"), SmartRule(length = GameLength.EVENING).names())
        // What can be done in an evening can be done in a weekend.
        assertEquals(listOf("Evening Star", "Quest", "Tiny Tale"), SmartRule(length = GameLength.WEEKEND).names())
        assertEquals(listOf("Evening Star", "Quest", "Short Circuit", "Tiny Tale"), SmartRule(length = GameLength.WEEKS).names())
        assertEquals(listOf("Long Road"), SmartRule(length = GameLength.LONG).names())
        assertEquals(listOf("Endless Field", "Lost Log"), SmartRule(length = GameLength.UNKNOWN).names())
    }

    /** The words beside a game and the step it is in never disagree. */
    @Test fun aStepGoesByTheRoundedHours() {
        for ((step, hours) in GameLength.HOURS) for (minutes in 0..45 * 60 step 7) {
            assertEquals(Math.round(minutes / 60.0) <= hours, GameLength.fits(step, minutes * 60L))
        }
    }

    @Test fun timeLeftIsOnlyForGamesUnderWay() {
        assertEquals(listOf("Long Road"), SmartRule(left = GameLength.WEEKEND).names())
        assertEquals(listOf("Lost Log"), SmartRule(left = GameLength.UNKNOWN).names())
    }

    /** A rule from a newer Tandem filters nothing rather than everything away. */
    @Test fun aStepNotKnownDoesNotFilter() {
        assertEquals(all.size, SmartRule(length = "decade", left = "under:x").names().size)
        assertFalse(GameLength.set("under:0"))
    }

    @Test fun withoutATimeLast() {
        assertEquals(listOf("Tiny Tale", "Evening Star", "Quest", "Short Circuit", "Long Road", "Endless Field", "Lost Log"), SmartRule(sort = SmartRule.SORT_LENGTH).names())
        // Nearest the end first, then the finished one, then those nothing is known of.
        assertEquals(listOf("Long Road", "Short Circuit", "Quest"), SmartRule(sort = SmartRule.SORT_PROGRESS).names().take(3))
    }

    @Test fun typedInEveryLanguage() {
        for (s in listOf("short", "Short", "قصيرة", "短い", "短", "court", "corto", "curto")) assertEquals(s, GameLength.EVENING, typed(s))
        for (s in listOf("long", "طويلة", "長い", "长", "largo", "longo")) assertEquals(s, GameLength.LONG, typed(s))
        for (s in listOf(
            "5h", "5 h", "under 5 hours", "less than 5 hours", "up to 5 hours", "أقل من 5 ساعات", "أقل من ٥ ساعات", "حتى 5 ساعات", "5時間以内", "5時間", "5時間未満",
            "少于5小时", "5 小时以内", "moins de 5 heures", "jusqu'à 5 heures", "menos de 5 horas", "hasta 5 horas", "até 5 horas",
        )) assertEquals(s, GameLength.under(5), typed(s))
    }

    @Test fun anythingElseIsAName() {
        for (s in listOf("", "5", "under", "under 5", "shorts", "short circuit", "the long road", "0h", "h5", "24 hour heroes", "5 horses")) assertNull(s, typed(s))
    }

    /** A game with the word in its name always comes first. */
    @Test fun aNameComesBeforeALength() {
        assertEquals(listOf("Short Circuit", "Tiny Tale", "Evening Star"), search("short"))
        assertEquals(listOf("Long Road"), search("long"))
        assertEquals(listOf("Short Circuit"), search("short c"))
        assertEquals(emptyList<String>(), search("short", SearchFilter(system = "snes")))
    }

    @Test fun chipsInUseComeFirst() {
        assertFalse(SearchFilter.Chip.Left in SearchFilter().chips(leftKnown = false))
        assertEquals(SearchFilter.Chip.entries, SearchFilter().chips(leftKnown = true))
        val f = SearchFilter(left = GameLength.WEEKEND, played = SmartRule.PLAYED_YES)
        assertEquals("one that is set stays, to be cleared", listOf(SearchFilter.Chip.Left, SearchFilter.Chip.Played, SearchFilter.Chip.System), f.chips(leftKnown = false).take(3))
    }

    @Test fun oneHiddenWhileItWaitedIsNotAskedFor() {
        val (a, b) = listOf("One", "Two").map { io.github.zahakj.tandem.Game(io.github.zahakj.tandem.Platforms.all(org.robolectric.RuntimeEnvironment.getApplication()).first(), java.io.File("/made/up/$it.bin"), it, null) }
        assertEquals(listOf(b to 9), askable(listOf(a to 7, b to 9)) { it == a })
    }

    @Test fun igdbIsAskedForManyAtOnce() {
        assertEquals("fields game_id,hastily,normally,completely; where game_id = (7,9); limit 500;", Igdb.timesBody(listOf(7, 9)))
        val t = Igdb.timesIn(JSONArray("""[{"id":1,"game_id":7,"hastily":7200,"completely":36000},{"id":2,"game_id":9},{"id":3,"game_id":11,"normally":5400}]"""))
        assertEquals(setOf(7, 11), t.keys)
        assertEquals(TimeToBeat(7200, 0, 36000, "Igdb"), t[7])
        assertEquals("IGDB", t[11]!!.source)
        assertEquals("a time kept by an older Tandem", "HowLongToBeat", TimeToBeat(3600).source)
        assertTrue(Igdb.MOST == 500)
    }
}
