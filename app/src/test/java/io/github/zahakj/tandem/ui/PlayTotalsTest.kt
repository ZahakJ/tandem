package io.github.zahakj.tandem.ui

import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Sessions
import io.github.zahakj.tandem.data.ExtrasStore
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.StatSpan
import io.github.zahakj.tandem.data.StatsStories
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** One made-up history, and the time played that Play next, the Journal, Trophies and every page of Stats say of it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PlayTotalsTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 12, 23)
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDate.of(2026, 12, day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun game(system: String, title: String) =
        Game(Platforms.all(ctx).first { it.id == system }, File(Library.romsDir, "$system/$title.zip"), title, null)
    private val coral by lazy { game("snes", "Coral Quest") }
    private val owl by lazy { game("gba", "Owl Lane") }
    private val kite by lazy { game("gba", "Star Kite") }
    private val gone by lazy { game("nes", "Brick Harbor") }

    /** A sitting as Sessions records one: the game's own time, and the session. */
    private fun played(g: Game, start: Long, minutes: Long) {
        Store.update(g.key) { it.copy(playSeconds = it.playSeconds + minutes * 60, playCount = it.playCount + 1, lastPlayed = start + minutes * 60_000) }
        HomeStore.addSession(g.key, start, minutes * 60)
    }

    @Before fun start() {
        Lang.init(ctx); Lang.choose("en")
        Store.init(ctx); HomeStore.init(ctx); ExtrasStore.init(ctx)
        JournalData.clock = { today }; JournalData.weekStart = DayOfWeek.MONDAY
        Libraries.all = listOf(coral, owl, kite).groupBy { it.platform }.map { (p, g) -> PlatformLibrary(p, g, ArtIndex(listOf(p.id), true, emptyList())) }
        played(owl, at(21, 14), 40)
        played(coral, at(21, 20), 65)
        played(coral, at(22, 23, 30), 75) // over midnight
    }

    @After fun clean() {
        listOf(coral, owl, kite, gone).forEach { Store.remove(it.key); HomeStore.forgetGame(it.key) }
        JournalData.clock = null; JournalData.weekStart = null; Libraries.all = null
    }

    private fun allSay(seconds: Long, inSessions: Long = seconds) {
        StatsData.gather()
        assertEquals("the rule", seconds, PlayFacts.total().all)
        assertEquals("Stats, all time", seconds, StatsText.all().hills.sumOf { it.amount })
        assertEquals("Stats, by system", seconds, StatsText.systems().hills.sumOf { it.amount })
        assertEquals("Trophies", seconds, Trophies.facts().totalSeconds)
        assertEquals("the Journal, beside its name", seconds, JournalData.total)
        assertEquals("the Journal's sessions", inSessions, JournalData.seconds)
        assertEquals("the Journal, day by day", inSessions, JournalData.days.values.sumOf { it.seconds })
        assertEquals("the Journal, by game", inSessions, JournalData.games.sumOf { it.seconds })
        assertEquals("Stats, the last 30 days", inSessions, StatsText.days().hills.sumOf { it.amount })
        for (s in StatSpan.entries) assertEquals("Stats, $s", inSessions, StatsText.span(s).hills.sumOf { it.amount })
    }

    @Test fun twoGamesInADayAndASittingOverMidnight() {
        allSay(180 * 60L)
        // A sitting is all of the day it began on, on every page.
        assertEquals(75 * 60L, JournalData.days.getValue(LocalDate.of(2026, 12, 22)).seconds)
        assertEquals(null, JournalData.days[today])
        assertEquals(listOf(105 * 60L, 75 * 60L, 0L), StatsStories.lastDays(HomeStore.sessions, 3, today, zone).map { it.second })
        assertEquals(setOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 22)), JournalDays.byDay(HomeStore.sessions, zone).keys)
    }

    /** A game still open counts nowhere until it ends, then the same everywhere. */
    @Test fun aSittingStillOpen() {
        Store.update(kite.key) { Sessions.opened(it, at(23, 9)) }
        allSay(180 * 60L)
        assertEquals("last played follows the start", at(23, 9), PlayFacts.lastPlayed(Libraries.games.first { it.key == kite.key }))
        played(kite, at(23, 9), 30)
        allSay(210 * 60L)
    }

    /** Time brought from another frontend: in the whole, and in no session. */
    @Test fun timeWithoutASession() {
        Store.update(coral.key) { it.copy(playSeconds = it.playSeconds + 121 * 60) }
        allSay(301 * 60L, inSessions = 180 * 60L)
    }

    /** A game deleted with its history kept: every page still counts its sessions, by system too. */
    @Test fun aGameThatIsGone() {
        Store.update(gone.key) { GameMeta(title = "Brick Harbor") }
        played(gone, at(21, 9), 121)
        allSay(301 * 60L)
    }
}
