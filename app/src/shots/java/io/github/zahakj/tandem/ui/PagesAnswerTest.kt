package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/**
 * Every page over the home that starts something (Make it yours, Play next, the Journal, Achievements, a game's play):
 * its button still does, whichever screen the library has been on since Tandem started.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1920dp-h1080dp-land-mdpi", shadows = [FilesAllowed::class])
class PagesAnswerTest {
    private val two = OneHighlightTest()
    private val dead = ArrayList<String>()

    @Before fun fresh() = two.freshFrames()
    @After fun gone() { put(); JournalData.extraPictures = emptyList(); two.c.pause().stop().destroy() }

    /** Everything closed again, and the home open. */
    private fun put() {
        Confirm.request = null
        if (Studio.open) { Studio.close(); if (Studio.leaving) Studio.leaveWith(1) }
        Places.closeAll()
        LaunchFx.problem = null
        while (Nav.back()) Unit
    }

    private fun game(): Game = Libraries.games.first { it.title == "Game 1" }

    /** How often a game was asked for: there is no emulator here, so the launcher says that it did not start. */
    private fun asked() = ShadowLog.getLogsForTag("Tandem").count { it.msg.orEmpty().startsWith("Not started") }
    private fun starts(press: () -> Unit): Boolean { val was = asked(); press(); return asked() > was }

    /** Each page opened afresh, with its button pressed as a player does; what did nothing goes in [dead]. */
    private fun all(a: MainActivity, at: String) {
        fun a() = two.press(a, KeyEvent.KEYCODE_BUTTON_A)
        fun down() = two.press(a, KeyEvent.KEYCODE_DPAD_DOWN)
        fun page(name: String, does: () -> Boolean) {
            if (!does()) dead += "$name, $at"
            put(); two.frames(60)
        }
        page("Setups") {
            Studio.show(tab = Studio.Tab.Setups); two.frames(60)
            if (Studio.setupAt == 0) two.press(a, KeyEvent.KEYCODE_DPAD_RIGHT)
            assertTrue("$at: the highlight is on a setup", Studio.setupAt > 0)
            a(); Confirm.request != null
        }
        page("Play next") {
            PlayNextUi.show(); two.frames(60)
            assertTrue("$at: Play next has a game", PlayNextUi.current?.game != null)
            starts { a() }
        }
        page("Journal") {
            JournalUi.showFinished(); two.frames(60)
            assertTrue("$at: the Journal is on a game", JournalUi.scene.hills.firstOrNull()?.game != null)
            starts { a() }
        }
        page("Achievements") {
            AchievementsUi.showGame(game()); two.frames(60)
            assertTrue("$at: Achievements has a game", AchievementsUi.game != null)
            starts { Buttons.press(Button.X); two.frames(12) }
        }
        page("A game's play") {
            PlayPageUi.show(game()); two.frames(60)
            repeat(3) { if (PlayPageUi.row != PlayPageUi.Row.Pictures) down() }
            assertTrue("$at: the highlight is on the pictures", PlayPageUi.row == PlayPageUi.Row.Pictures)
            a(); Nav.route == Route.Tool(GalleryUi.ID)
        }
    }

    private fun open(): MainActivity {
        val a = two.open()
        val g = game()
        Store.update(g.key) { it.copy(status = GameStatus.Finished.id, playSeconds = 7200, playCount = 2, lastPlayed = System.currentTimeMillis()) }
        JournalData.extraPictures = listOf(Shot(g.file, System.currentTimeMillis(), "test", g))
        two.frames(120)
        all(a, "at first")
        return a
    }

    @Test fun afterTheScreensSwapped() {
        val a = open()
        two.swap(true); all(a, "the library below")
        two.swap(false); all(a, "the library on top again")
        assertTrue("nothing happened: $dead", dead.isEmpty())
    }

    /** An app had the top screen and the library stood on the other one for a while, as the same activity's. */
    @Test fun afterTheLibraryWasAGuestBelow() {
        val a = open()
        val guest = Robolectric.buildActivity(ComponentActivity::class.java).create().start().resume().visible()
        guest.get().setContent { CompositionLocalProvider(LocalContext provides a) { TandemTheme { StudioHost(); PlayNextHost(); PlayPageHost(); AchievementsHost(); JournalHost() } } }
        two.frames(60)
        all(a, "the library below as a guest")
        guest.pause().stop().destroy(); two.frames(60)
        all(a, "the guest gone")
        assertTrue("nothing happened: $dead", dead.isEmpty())
    }
}
