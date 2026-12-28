package io.github.zahakj.tandem

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** When RetroArch's steps are due, and that they come once (CoreSteps.kt). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoreStepsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @After fun over() = CoreSteps.done(app)

    private fun library(id: String, games: Int = 1): PlatformLibrary = Platforms.all(app).first { it.id == id }.let { p ->
        PlatformLibrary(p, List(games) { Game(p, File("/sdcard/ROMs/$id/Coral Quest $it.bin"), "Coral Quest $it", null) }, ArtIndex(listOf(id), false, emptyList(), File("/sdcard/ROMs")))
    }

    private fun plan(id: String) = library(id).let { l -> Launcher.Plan(l.games.first(), l.platform.allPlayers.first { RetroArchCores.core(it) != null }, null, null, false) }

    @Test fun nothingIsDueUntilRetroArchWasGot() {
        assertFalse(CoreSteps.holds(app, plan("snes")))
        CoreSteps.told(app); CoreSteps.opened(app)
        assertEquals(CoreSteps.State(), CoreSteps.state)
    }

    @Test fun theFirstGameIsHeldOnce() {
        CoreSteps.got(app, listOf("snes", "gba"))
        assertTrue(CoreSteps.holds(app, plan("snes")))
        assertFalse(CoreSteps.holds(app, plan("n64")))
        CoreSteps.held(app)
        assertFalse(CoreSteps.holds(app, plan("snes")))
        assertFalse(CoreSteps.holds(app, plan("gba")))
        assertTrue(CoreSteps.state.told)
    }

    @Test fun seenOnTheHomeTheFirstGameStillSaysItUnlessRetroArchWasOpened() {
        CoreSteps.got(app, listOf("snes"))
        CoreSteps.told(app)
        assertTrue(CoreSteps.holds(app, plan("snes")))
        CoreSteps.opened(app)
        assertFalse(CoreSteps.holds(app, plan("snes")))
        assertEquals(setOf("snes"), CoreSteps.state.systems)
    }

    @Test fun aSystemReallyPlayedIsDone() {
        val s = CoreSteps.State().got(listOf("snes", "gba")).copy(told = true)
        assertEquals(setOf("gba"), s.played("snes").systems)
        assertTrue(s.played("snes").told)
        assertEquals(CoreSteps.State(), s.played("snes").played("gba"))
    }

    @Test fun moreSystemsAreSaidAnewButTheSameOnesAreNot() {
        val s = CoreSteps.State().got(listOf("snes")).copy(told = true, held = true, opened = true)
        assertEquals(s, s.got(listOf("snes")))
        assertEquals(CoreSteps.State(setOf("snes", "gba")), s.got(listOf("gba")))
    }

    @Test fun aSystemWaitsForItsCoreOnlyWhileRetroArchPlaysIt() {
        val nds = library("nds").platform
        val core = nds.allPlayers.first { RetroArchCores.core(it) != null }
        val other = nds.allPlayers.first { RetroArchCores.core(it) == null }
        assertTrue(CoreSteps.waits(nds, core))
        assertTrue(CoreSteps.waits(nds, null))
        assertFalse(CoreSteps.waits(nds, other))
    }
}
