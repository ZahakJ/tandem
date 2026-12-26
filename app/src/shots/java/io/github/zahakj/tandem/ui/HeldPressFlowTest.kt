package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A held through a confirmation in a game's edit screen, on Tandem's own popups: nothing on the next page until it is
 * let go. The keys go through [ownPress] first, as MainActivity sends those for either screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class HeldPressFlowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var g: Game
    private var since = 0L

    private fun settle(ms: Long = 1000) {
        var spent = 0L
        while (spent < ms) { rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(10); spent += 100 }
    }

    private fun key(action: Int, repeat: Int = 0) {
        rule.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            if (action == KeyEvent.ACTION_DOWN && repeat == 0) since = now
            fun event(code: Int) = KeyEvent(since, now, action, code, repeat, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD)
            if (ownPress(event(KeyEvent.KEYCODE_BUTTON_A), KeyEvent.KEYCODE_BUTTON_A) { null }) rule.activity.dispatchKeyEvent(event(KeyEvent.KEYCODE_DPAD_CENTER))
        }
    }

    private fun press() { key(KeyEvent.ACTION_DOWN); key(KeyEvent.ACTION_UP); settle() }

    /** A down and kept down for [ms], repeating as Android does. */
    private fun hold(ms: Int) {
        key(KeyEvent.ACTION_DOWN)
        settle(400)
        for (i in 1..(ms - 400) / 100) { key(KeyEvent.ACTION_DOWN, i); settle(100) }
    }

    private fun on(route: String, item: String) { FocusMemory.remember(route, item); Nav.focusTick++; settle(); assertEquals(item, FocusMemory.holder(route)) }

    private fun section() = GameEditor.routeOf(g, GameEditSection.Danger) + ":section"

    private fun quiet() {
        assertFalse("archive", ArchiveGame.open); assertNull("delete", DeleteGame.request)
        assertNull("a question", Confirm.request); assertTrue("still editing", GameEditor.isOpen)
    }

    private fun start() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SettingsClarityShot.start(ctx)
        val snes = Platforms.all(ctx).first { it.id == "snes" }
        g = Game(snes, File(android.os.Environment.getExternalStorageDirectory(), "ROMs/snes/Star Drift.sfc").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(64)) }, "Star Drift", null)
        Libraries.all = listOf(PlatformLibrary(snes, listOf(g), ArtIndex(emptyList(), true, emptyList())))
        Store.update(g.key) { it.copy(playSeconds = 3600, playCount = 4, lastPlayed = 1_000_000, developer = "Kite Works", year = 1994) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { GameEditorOverlays(); ArchiveOverlays(); DeleteGameOverlay(); ConfirmOverlay() } }
            }
        }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        GameEditor.edit(g); GameEditor.section = GameEditSection.Danger
        settle(2500)
    }

    @Test fun clearingThePlayHistory() {
        start()
        on(section(), "reset")
        press()
        assertNotNull("asked", Confirm.request)
        on("confirm", "yes")
        // Too short: nothing is done, and it is still asked.
        hold(500); key(KeyEvent.ACTION_UP); settle()
        assertNotNull(Confirm.request); assertEquals(4, Store.get(g.key).playCount)
        hold(3000)
        assertEquals("done", 0, Store.get(g.key).playCount)
        quiet()
        key(KeyEvent.ACTION_UP); settle()
        quiet()
        // Let go and pressed again, it works.
        on(section(), "archive")
        press()
        assertTrue("archive asked for", ArchiveGame.open)
        ArchiveGame.close()
    }

    /** A row held in the list itself: the row goes, and the next one takes the highlight on the same page. */
    @Test fun aRowThatGoesAway() {
        start()
        on(section(), "resetdetails")
        hold(3000)
        assertNull("done", Store.get(g.key).developer)
        settle(); quiet()
        key(KeyEvent.ACTION_UP); settle()
        quiet(); assertEquals(4, Store.get(g.key).playCount)
        on(section(), "reset")
        press()
        assertNotNull("asked", Confirm.request)
        Confirm.close()
    }
}

/** The same with a finger. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h480dp-land-mdpi")
class HeldTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aFingerHeldThroughAConfirmation() {
        var next by mutableStateOf(false)
        var clicks by mutableIntStateOf(0)
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        rule.setContent {
            TandemTheme {
                Box(Modifier.fillMaxSize()) {
                    if (!next) HoldButton("Clear", Palette.Peach) { next = true }
                    else Box(Modifier.size(200.dp).clickable { clicks++ })
                }
            }
        }
        val at = Offset(30f, 20f)
        rule.onRoot().performTouchInput { down(at) }
        rule.mainClock.advanceTimeBy(HOLD_MS + 400L)
        rule.waitForIdle()
        assertTrue("confirmed", next)
        rule.onRoot().performTouchInput { advanceEventTime(900); move(); up() }
        rule.waitForIdle()
        assertEquals("the finger that confirmed", 0, clicks)
        rule.onRoot().performTouchInput { down(at); up() }
        rule.waitForIdle()
        assertEquals("a new touch", 1, clicks)
    }
}
