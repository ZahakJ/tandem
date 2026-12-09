package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The owner's Console bug: Y on a game in a system world › Edit game › Art › a screen's page › B, and the home behind
 * jumped to another game (the first one showing in its row), so closing the editor left the highlight elsewhere. The
 * page's highlighted row went away with the page, the focus fell out of the editor onto a home card, and that card's
 * onFocus rewrote the home's memory. Here: a Console row behind the real edit screen, every page of the Art section
 * opened and backed out of, and the row must still remember the game being edited. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class EditFocusShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var games: List<Game>

    private fun library() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx)
        val n3ds = Platforms.all(ctx).first { it.id == "n3ds" }
        games = listOf("Mario Kart 7", "Mario Sports Superstars", "Mario Tennis Open", "Metroid II", "Metroid Prime Federation Force", "Pilotwings Resort")
            .map { Game(n3ds, File("/sdcard/ROMs/3ds/$it.3ds"), it, null) }
        Libraries.all = listOf(PlatformLibrary(n3ds, games, ArtIndex(emptyList(), true, emptyList())))
    }

    private fun settle(ms: Long = 1500) {
        repeat((ms / 100).toInt()) {
            rule.mainClock.advanceTimeBy(100)
            rule.waitForIdle()
        }
    }

    private fun press(code: Int) {
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            val src = android.view.InputDevice.SOURCE_KEYBOARD
            rule.activity.dispatchKeyEvent(android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_DOWN, code, 0, 0, -1, 0, android.view.KeyEvent.FLAG_FROM_SYSTEM, src))
            rule.activity.dispatchKeyEvent(android.view.KeyEvent(now, now, android.view.KeyEvent.ACTION_UP, code, 0, 0, -1, 0, android.view.KeyEvent.FLAG_FROM_SYSTEM, src))
        }
    }

    private val route get() = Route.Home.key
    private fun entryKey(g: Game) = ConsoleWorld.ALL + g.key

    @Test fun backFromEveryArtPageKeepsTheGame() {
        library()
        Lang.choose("en")
        rule.mainClock.autoAdvance = false
        GameEditor.close()
        val target = games[4]
        // The Console's row with the highlight on the game, as it is when Y opens its menu.
        FocusMemory.remember(route, entryKey(target))
        var selected: String? = null
        var focus: androidx.compose.ui.focus.FocusManager? = null
        val entries = games.map { g ->
            HomeEntry(entryKey(g), g.title, g.platform.name, "", Palette.Sky, listOf(g), null, Selected.GameItem(g), game = g) {}
        }
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme {
                    focus = androidx.compose.ui.platform.LocalFocusManager.current
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize()) {
                            ConsoleRow(entries, entries, route) { e -> FocusMemory.remember(route, e.key); selected = e.key }
                        }
                        GameEditorOverlays()
                    }
                }
            }
        }
        // A controller, not a finger: out of touch mode, as on the Thor once a button is pressed.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        Nav.focusTick++
        settle()
        assertEquals(entryKey(target), selected)

        GameEditor.edit(target)
        GameEditor.section = GameEditSection.Art
        settle()
        val section = GameEditor.routeOf(target, GameEditSection.Art) + ":section"
        // The screens the Art section shows here (one without a second display), then the pictures.
        val screens = ScreenArtUi.screens(io.github.zahakj.tandem.LaunchDisplay.secondary(ApplicationProvider.getApplicationContext()) != null).map(ScreenArtUi::page)
        val cards = screens + GameEditPlan.SLOTS.map(GameEditPlan::slotId)
        for (p in cards) {
            // The highlight on the card, then A opens its page, as on the Thor.
            FocusMemory.remember(section, p)
            Nav.focusTick++
            settle()
            press(android.view.KeyEvent.KEYCODE_DPAD_CENTER)
            settle()
            // On the Thor the focus then fell out of the edit screen to the window, which handed it to the first card
            // it found. Drop it the same way: the next card must be the edit screen's, never one behind it.
            rule.runOnUiThread { focus!!.clearFocus(force = true); focus!!.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }
            settle()
            assertEquals("fell out on $p", entryKey(target), FocusMemory.get(route))
            assertEquals("fell out on $p", entryKey(target), selected)
            // B: one layer back, as MainActivity hands it on (KEYCODE_BACK).
            press(android.view.KeyEvent.KEYCODE_BACK)
            settle()
            assertEquals("back from $p", entryKey(target), FocusMemory.get(route))
            assertEquals("back from $p", entryKey(target), selected)
        }
        // Done: the editor closes and the row's highlight is back on the game.
        press(android.view.KeyEvent.KEYCODE_BACK)
        settle()
        assertEquals(entryKey(target), FocusMemory.get(route))
        assertEquals(entryKey(target), selected)
    }
}
