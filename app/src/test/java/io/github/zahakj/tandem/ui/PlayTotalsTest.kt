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
import io.github.zahakj.tandem.data.StatTimes
import io.github.zahakj.tandem.data.Store
import org.junit.After
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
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
        // Games of tests before this one in the same process count as gone ones, whose time is kept.
        (Store.meta.keys + HomeStore.sessions.map { it.k }).forEach { Store.remove(it); HomeStore.forgetGame(it) }
        // One of them reads settings with "show hidden games" on, which stay in memory.
        Store.updateSettings { it.copy(showHidden = false) }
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

    /** Stats is worked out again only when the play data says something else, and opens on what is known. */
    @Test fun statsIsGatheredWhenItChanges() {
        StatsData.gather()
        val v = StatsData.version
        val mounts = StatsData.mounts
        StatsData.gather(); StatsData.ready()
        runBlocking { StatsData.refresh() }
        Store.update("gba/not in the library.zip") { it.copy(playCount = 0) }
        runBlocking { StatsData.refresh() }
        assertEquals("nothing new", v, StatsData.version)
        assertSame(mounts, StatsData.mounts)

        played(owl, at(23, 9), 30)
        StatsData.ready()
        assertSame("the page opens on what is known", mounts, StatsData.mounts)
        runBlocking { StatsData.refresh() }
        assertEquals("and has the new sitting a moment later", v + 1, StatsData.version)
        assertEquals(210 * 60L, StatsData.mounts.days.sumOf { it.seconds })

        // Hidden since: never on the page, not even as it opens.
        Store.update(coral.key) { it.copy(hidden = true) }
        StatsData.ready()
        assertEquals(setOf(owl.key), StatsData.perGame.keys)
        assertEquals(listOf(owl.key), StatsText.time(StatTimes.back(StatSpan.Week, 0, today, DayOfWeek.MONDAY)).hills.map { it.key })
        assertTrue(StatsData.games.none { it.key == coral.key })
    }

    private fun allSay(seconds: Long, inSessions: Long = seconds) {
        JournalData.gather(); StatsData.gather()
        assertEquals("the rule", seconds, PlayFacts.total().all)
        assertEquals("Stats, all time", seconds, StatsText.all().hills.sumOf { it.amount })
        assertEquals("Stats, by system", seconds, StatsText.systems().hills.sumOf { it.amount })
        assertEquals("Trophies", seconds, Trophies.facts().totalSeconds)
        // The Journal is of sittings only: time without one is in Stats, and in no day.
        assertEquals("the Journal, beside its month", inSessions, JournalData.month(YearMonth.from(today)).seconds)
        assertEquals("the Journal, day by day", inSessions, JournalData.days.values.sumOf { it.seconds })
        assertEquals("the Journal, by game", inSessions, JournalData.days.values.sumOf { d -> d.games.sumOf { d.of(it) } })
        for (s in StatSpan.entries) assertEquals("Stats, $s", inSessions, StatsText.time(StatTimes.back(s, 0, today, DayOfWeek.MONDAY)).hills.sumOf { it.amount })
        assertEquals("Stats, its mountains", inSessions, StatsData.mounts.days.sumOf { it.seconds })
    }

    @Test fun twoGamesInADayAndASittingOverMidnight() {
        allSay(180 * 60L)
        // A sitting is all of the day it began on, on every page.
        assertEquals(75 * 60L, JournalData.days.getValue(LocalDate.of(2026, 12, 22)).seconds)
        assertEquals(null, JournalData.days[today])
        assertEquals(setOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 22)), JournalDays.byDay(HomeStore.sessions, zone).keys)
    }

    /** A game still open counts nowhere until it ends, then the same everywhere. */
    @Test fun aSittingStillOpen() {
        Store.update(kite.key) { Sessions.opened(it, at(23, 9)) }
        allSay(180 * 60L)
        assertEquals("last played follows the start", at(23, 9), lastPlayed(kite))
        played(kite, at(23, 9), 30)
        allSay(210 * 60L)
    }

    private fun lastPlayed(g: Game) = PlayFacts.lastPlayed(Libraries.games.first { it.key == g.key })
    private fun open(g: Game, start: Long) { Store.update(g.key) { Sessions.opened(it, start) }; HomeStore.start(g.key, start) }

    /** Picked up again two hours after the sitting before: last played is now, not then, also once Tandem starts anew. */
    @Test fun anOpenSittingSoonAfterTheLast() {
        assertEquals("the sitting over midnight, by its start", at(22, 23, 30), lastPlayed(coral))
        open(coral, at(23, 3))
        assertEquals(at(23, 3), lastPlayed(coral))
        HomeStore.flush(); HomeStore.reload()
        assertEquals("read back", at(23, 3), lastPlayed(coral))
        allSay(180 * 60L)
        played(coral, at(23, 3), 20)
        assertEquals("ended", at(23, 3), lastPlayed(coral))
        HomeStore.editSessions { l -> l.filterNot { it.k == coral.key && it.s == at(23, 3) } }
        assertEquals("deleted by hand: the one before", at(22, 23, 30), lastPlayed(coral))
        open(coral, at(23, 8)); open(owl, at(23, 9))
        assertEquals("another game started since", at(23, 9), lastPlayed(owl))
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

    /** Deleted with its history kept, a game takes nothing with it: not the time it was brought from elsewhere with either. */
    @Test fun aDeletedGameKeepsTheTimeItCameWith() {
        Store.update(coral.key) { it.copy(playSeconds = it.playSeconds + 121 * 60) }
        Store.update(kite.key) { it.copy(playSeconds = 50 * 60, playCount = 3) } // brought in, never played here
        allSay(351 * 60L, inSessions = 180 * 60L)
        DeleteGame.forget(coral, keepStats = true); DeleteGame.forget(kite, keepStats = true)
        allSay(351 * 60L, inSessions = 180 * 60L)
        // Deleted with its history, it is gone from all of them.
        DeleteGame.forget(owl, keepStats = false)
        allSay(311 * 60L, inSessions = 140 * 60L)
    }
}
