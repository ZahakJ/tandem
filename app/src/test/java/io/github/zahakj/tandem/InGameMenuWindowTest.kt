package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.monitor.MonitorLink
import io.github.zahakj.tandem.monitor.MonitorSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSettings
import java.util.concurrent.TimeUnit

/** The menu's window on a handheld with one screen: there from a press to a press, and nothing of it otherwise. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InGameMenuWindowTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private val menu = MonitorSettings(oneOpens = MonitorSettings.OPENS_MENU)

    private fun pass(ms: Long) = ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)
    private fun down(code: Int, repeat: Int = 0) = InGameMenu.key(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, code, repeat))
    private fun up(code: Int) = InGameMenu.key(KeyEvent(0, 0, KeyEvent.ACTION_UP, code, 0))

    @Before fun start() {
        Store.init(ctx); SystemPrefs.init(ctx)
        ShadowSettings.setCanDrawOverlays(true)
        MonitorLink.settings = menu
    }

    @After fun end() { InGameMenu.dismiss(); MonitorLink.settings = MonitorSettings() }

    @Test fun theButtonOpensAndClosesIt() {
        assertTrue(GameCompanion.panelPress(ctx)); assertTrue(InGameMenu.shown)
        assertTrue(GameCompanion.panelPress(ctx)); pass(200)
        assertFalse(InGameMenu.shown)
    }

    private fun flags(): Int {
        val views = Class.forName("android.view.WindowManagerGlobal").let { g -> g.getMethod("getInstance").invoke(null).let { i -> g.getDeclaredField("mParams").apply { isAccessible = true }.get(i) as List<*> } }
        return views.filterIsInstance<android.view.WindowManager.LayoutParams>().last { it.title == "Tandem menu" }.flags
    }

    /** It is added without the keys, for the bars' sake; they are asked for in the same breath, not a frame later. */
    @Test fun itTakesTheKeysAtOnce() {
        assertTrue(GameCompanion.panelPress(ctx))
        assertEquals(0, flags() and android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
    }

    /** Android ended Tandem behind the game: no library, but the game keeps its name; a hidden one doesn't say it. */
    @Test fun theGameKeepsItsNameWithoutTheLibrary() {
        val before = Libraries.all; val p = ctx.getSharedPreferences("session", Context.MODE_PRIVATE)
        try {
            Libraries.all = null
            p.edit().putString("key", "snes/harbor.sfc").putLong("start", 5L).putString("title", "Harbor Lights").putString("system", "snes").commit()
            InGameMenu.playing(ctx).let { assertEquals("Harbor Lights", it.title); assertEquals("snes", it.systemId); assertEquals(5L, it.start) }
            Store.update("snes/harbor.sfc") { it.copy(hidden = true) }
            assertEquals(MenuGame.NONE, InGameMenu.playing(ctx))
        } finally { Libraries.all = before; p.edit().clear().commit(); Store.update("snes/harbor.sfc") { it.copy(hidden = false) } }
    }

    /** Hidden through its folder: without the library only the start knows that, so no name is kept there. */
    @Test fun aGameOfAHiddenFolderKeepsNoName() {
        val before = Libraries.all; val kept = Store.settings.hiddenFolders
        val snes = Platforms.all(ctx).first { it.id == "snes" }
        fun game(name: String, folder: String?) = Game(snes, java.io.File("/storage/emulated/0/ROMs/snes/" + (folder?.let { "$it/" } ?: "") + "$name.sfc"), name, folder)
        try {
            Libraries.all = null
            Store.updateSettings { it.copy(hiddenFolders = listOf(io.github.zahakj.tandem.data.HiddenFolder("snes", "Private", listOf("snes/Private")))) }
            Sessions.start(ctx, game("Harbor Lights", null), newPlay = true)
            assertEquals("Harbor Lights", InGameMenu.playing(ctx).title)
            Sessions.start(ctx, game("Night Ferry", "Private"), newPlay = true)
            assertEquals(MenuGame.NONE, InGameMenu.playing(ctx))
        } finally { Libraries.all = before; Store.updateSettings { it.copy(hiddenFolders = kept) }; ctx.getSharedPreferences("session", Context.MODE_PRIVATE).edit().clear().commit() }
    }

    /** Side, with the Monitor over Resume and no Home, is kept; then the process starts again, with nothing read. */
    private fun startedAgain() {
        Store.updateSettings { it.copy(look = it.look.copy(overGame = OverGame(OverGame.SIDE, order = listOf("monitor", "resume", "home"), hidden = listOf("home")))) }
        Store.flush()
        // The store may still write where an earlier test had it: this is where it is read from now.
        java.io.File(ctx.filesDir, "settings.json").writeText(Store.json.encodeToString(Settings.serializer(), Store.allSettings))
        for (n in listOf("metaFile", "settingsFile")) Store.javaClass.getDeclaredField(n).apply { isAccessible = true; set(Store, null) }
        Store.javaClass.getDeclaredMethod("setAllSettings", Settings::class.java).apply { isAccessible = true }.invoke(Store, Settings())
        assertFalse(Store.isRead); assertEquals(OverGame.PLAIN, Store.settings.look.overGame.look)
    }

    /** Waits for [what], five seconds at most; the menu's own clock stands still. */
    private fun until(what: () -> Boolean) { repeat(500) { pass(0); if (what()) return; Thread.sleep(10) } }

    @Test fun afterAndroidEndedTandemItOpensAsThePlayerChose() {
        startedAgain()
        try {
            assertTrue("the press is the menu's", GameCompanion.panelPress(ctx))
            if (InGameMenu.shown) assertEquals("never shown in another look", OverGame.SIDE, Store.settings.look.overGame.look)
            until { InGameMenu.shown }
            assertTrue(InGameMenu.shown)
            assertEquals(OverGame.SIDE, Store.settings.look.overGame.look)
            // Its rows are the player's too: the Monitor stands over Resume, and Home is put away.
            assertEquals(MenuItem.Resume, InGameMenu.at)
            down(KeyEvent.KEYCODE_DPAD_UP); up(KeyEvent.KEYCODE_DPAD_UP)
            assertEquals(MenuItem.Monitor, InGameMenu.at)
            repeat(9) { down(KeyEvent.KEYCODE_DPAD_DOWN); up(KeyEvent.KEYCODE_DPAD_DOWN); assertNotEquals(MenuItem.Home, InGameMenu.at) }
        } finally { InGameMenu.dismiss(); Store.updateSettings { it.copy(look = it.look.copy(overGame = OverGame())) }; Store.flush() }
    }

    @Test fun theServiceReadsTheSettingsBeforeAnyPress() {
        startedAgain()
        try {
            InGameMenu.prepare(ctx)
            until { Store.isRead }
            assertEquals(OverGame.SIDE, Store.settings.look.overGame.look)
            assertTrue(GameCompanion.panelPress(ctx)); assertTrue("nothing left to wait for", InGameMenu.shown)
        } finally { InGameMenu.dismiss(); Store.updateSettings { it.copy(look = it.look.copy(overGame = OverGame())) }; Store.flush() }
    }

    @Test fun aSecondPressWhileItWaitsTakesItBack() {
        startedAgain()
        try {
            assertTrue(GameCompanion.panelPress(ctx)); assertTrue(GameCompanion.panelPress(ctx))
            until { Store.isRead }; Thread.sleep(50); pass(0)
            assertFalse(InGameMenu.shown)
        } finally { InGameMenu.dismiss(); Store.updateSettings { it.copy(look = it.look.copy(overGame = OverGame())) }; Store.flush() }
    }

    @Test fun theReleaseThatClosesItIsNeverTheGames() {
        GameCompanion.panelPress(ctx)
        assertTrue(down(KeyEvent.KEYCODE_BUTTON_B)); pass(200)
        assertTrue("still held: the window waits for the release", InGameMenu.shown)
        assertTrue(up(KeyEvent.KEYCODE_BUTTON_B))
        assertFalse(InGameMenu.shown)
    }

    @Test fun aScreensaverNeverStandsOverIt() {
        for (what in listOf(Intent.ACTION_DREAMING_STARTED, Intent.ACTION_SCREEN_OFF)) {
            GameCompanion.panelPress(ctx); assertTrue(InGameMenu.shown)
            ctx.sendBroadcast(Intent(what)); pass(0)
            assertFalse(what, InGameMenu.shown)
        }
    }

    @Test fun aButtonHeldForGoodDoesntKeepIt() {
        GameCompanion.panelPress(ctx)
        down(KeyEvent.KEYCODE_BUTTON_B); pass(700)
        assertFalse(InGameMenu.shown)
    }

    @Test fun aButtonHeldInTheGameDoesNothing() {
        GameCompanion.panelPress(ctx)
        assertTrue(down(KeyEvent.KEYCODE_BUTTON_B, repeat = 7)); assertTrue(up(KeyEvent.KEYCODE_BUTTON_B)); pass(200)
        assertTrue(InGameMenu.shown)
        // Nothing of the controller's goes on to the game; the volume keys go on to Android.
        assertTrue(down(KeyEvent.KEYCODE_BUTTON_R2)); assertTrue(down(KeyEvent.KEYCODE_BUTTON_THUMBL))
        assertFalse(down(KeyEvent.KEYCODE_VOLUME_UP))
    }

    @Test fun aHeldButtonNeverComesThroughToTheGame() {
        // Held far longer than the menu needs to go, it repeats all the while: the window waits for its release.
        GameCompanion.panelPress(ctx)
        down(KeyEvent.KEYCODE_BUTTON_B)
        repeat(60) { pass(50); assertTrue(down(KeyEvent.KEYCODE_BUTTON_B, repeat = it + 1)) }
        assertTrue(InGameMenu.shown)
        up(KeyEvent.KEYCODE_BUTTON_B)
        assertFalse(InGameMenu.shown)
    }

    @Test fun aPictureWaitsForTheButtonToo() {
        GameCompanion.panelPress(ctx)
        while (InGameMenu.at != MenuItem.Home) { down(KeyEvent.KEYCODE_DPAD_DOWN); up(KeyEvent.KEYCODE_DPAD_DOWN) }
        down(KeyEvent.KEYCODE_BUTTON_A); pass(200)
        assertTrue(InGameMenu.shown)
        up(KeyEvent.KEYCODE_BUTTON_A)
        assertFalse(InGameMenu.shown)
    }

    @Test fun aDirectionHeldInTheGameDoesNothing() {
        GameCompanion.panelPress(ctx)
        val at = InGameMenu.at
        // The D-pad's repeats, and a stick pushed all the while.
        repeat(5) { assertTrue(down(KeyEvent.KEYCODE_DPAD_DOWN, repeat = 9 + it)) }
        repeat(5) { stick(0.9f + it * 0.01f) }
        assertEquals(at, InGameMenu.at)
        // Let go and pushed again it is the menu's: one push, one step.
        stick(0f); stick(0.9f); stick(1f)
        assertNotEquals(at, InGameMenu.at)
    }

    @Test fun aStickPushedInTheMenuDoesntCarryOver() {
        GameCompanion.panelPress(ctx)
        stick(0f); stick(0.9f)
        down(KeyEvent.KEYCODE_BUTTON_B); up(KeyEvent.KEYCODE_BUTTON_B); pass(200)
        assertTrue("the stick is still out", InGameMenu.shown)
        pass(2000); assertTrue(InGameMenu.shown)
        stick(0f)
        assertFalse(InGameMenu.shown)
    }

    @Test fun aControllerGoneWithItsStickPushedDoesntKeepIt() {
        GameCompanion.panelPress(ctx)
        stick(0f); stick(0.9f)
        down(KeyEvent.KEYCODE_BUTTON_B); up(KeyEvent.KEYCODE_BUTTON_B); pass(4500)
        assertFalse(InGameMenu.shown)
    }

    @Test fun aButtonNotNamedDoesNothing() {
        GameCompanion.panelPress(ctx)
        assertTrue(down(KeyEvent.KEYCODE_BUTTON_X)); up(KeyEvent.KEYCODE_BUTTON_X); pass(300)
        assertTrue(InGameMenu.shown)
    }

    /** The left stick up or down, as a controller says it. */
    @Test fun whatWasHeldAsItCameIsSeen() {
        val z = android.view.MotionEvent.AXIS_Z; val gas = android.view.MotionEvent.AXIS_GAS
        for (axis in listOf(android.view.MotionEvent.AXIS_Y, z, gas, android.view.MotionEvent.AXIS_RTRIGGER)) {
            GameCompanion.panelPress(ctx)
            assertEquals(false to false, InGameMenu.sticks)
            stick(0.8f, axis); assertEquals("axis $axis held", true to true, InGameMenu.sticks)
            stick(0f, axis); assertEquals("axis $axis let go", true to false, InGameMenu.sticks)
            // Pushed again here and still held as the menu goes.
            stick(0.8f, axis); assertEquals(true to true, InGameMenu.sticks)
            InGameMenu.dismiss()
        }
        // One at rest first was not held: what comes after is the menu's own.
        GameCompanion.panelPress(ctx)
        stick(0.05f); stick(0.9f)
        assertEquals(false to true, InGameMenu.sticks)
    }

    private fun stick(y: Float, axis: Int = android.view.MotionEvent.AXIS_Y) {
        val c = arrayOf(android.view.MotionEvent.PointerCoords().apply { setAxisValue(axis, y) })
        val p = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0 })
        InGameMenu.motion(android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_MOVE, 1, p, c, 0, 0, 1f, 1f, 1, 0, android.view.InputDevice.SOURCE_JOYSTICK, 0))
    }

    @Test fun theScreenGoingOffTakesItAway() {
        GameCompanion.panelPress(ctx)
        ctx.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)); pass(50)
        assertFalse(InGameMenu.shown)
    }

    @Test fun theMonitorFirstOrNoLeaveToDrawIsTheMonitors() {
        // As a player from before the menu has it.
        MonitorLink.settings = MonitorSettings()
        assertFalse(GameCompanion.panelPress(ctx)); assertFalse(InGameMenu.shown)
        MonitorLink.settings = menu
        ShadowSettings.setCanDrawOverlays(false)
        assertFalse(GameCompanion.panelPress(ctx)); assertFalse(InGameMenu.shown)
    }
}
