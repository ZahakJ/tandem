package io.github.zahakj.tandem.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Privacy
import io.github.zahakj.tandem.ui.UpNext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Your list as it may be shown, read over and over while the highlight moves, with 1,500 games. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayListReadTest {
    private val platform by lazy { Platforms.load(ApplicationProvider.getApplicationContext<Context>()).first { it.id == "snes" } }
    private fun library(count: Int) = listOf(PlatformLibrary(platform, List(count) { Game(platform, File("/roms/snes/Made Up %04d.sfc".format(it)), "Made Up %04d".format(it), null) }, ArtIndex(platform.artIds, true, emptyList(), File("/roms"))))

    @After fun end() { Libraries.all = null; PlayNextStore.update { PlayNextState() } }

    /** As it was read before: every game gone through at every read. */
    private fun plain(): List<Pair<UpNextEntry, Game?>> {
        val byKey = Libraries.games.associateBy { it.key }
        return PlayNextStore.list.mapNotNull { e -> val g = e.key?.let(byKey::get); if (g != null && !Privacy.canShow(g)) null else e to g }
    }

    private fun micros(times: Int, read: () -> Any): Double {
        repeat(times) { read() }
        val from = System.nanoTime()
        repeat(times) { read() }
        return (System.nanoTime() - from) / 1000.0 / times
    }

    @Test fun itIsWorkedOutOnceUntilSomethingChanges() {
        Store.init(ApplicationProvider.getApplicationContext<Context>())
        Libraries.all = library(1500)
        val games = Libraries.games
        PlayNextStore.updateList { List(20) { UpNextEntry(games[it * 70].key, null, it + 1L) } + UpNextEntry(null, "a note", 99) }
        assertEquals(plain(), UpNext.shown())
        assertEquals(21, UpNext.shown().size)
        assertSame(UpNext.shown(), UpNext.shown())
        PlayNextStore.move(0, 3)
        assertEquals(plain(), UpNext.shown())
        Libraries.all = library(100)
        assertEquals("a game that is gone is a row without one", plain(), UpNext.shown())
        assertTrue(UpNext.shown().count { it.second != null } < 20)
        Libraries.all = library(1500)
        val before = micros(300) { plain() }
        val after = micros(300) { UpNext.shown() }
        println("PlayList here: a read of the list with 1,500 games: %.1f µs before, %.1f µs now".format(before, after))
        assertTrue("$before µs before, $after µs now", after < before / 5)
    }
}
