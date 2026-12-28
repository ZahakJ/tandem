package io.github.zahakj.tandem.ui.setup

import android.app.Application
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Handheld
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.data.Settings
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.EmulatorSetup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** A press after a touch reaches the setup: its window never stays in touch mode, where Android keeps the first one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class TouchSetupTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** What the window does as a finger comes down: the test's own instrumentation doesn't reach it. */
    private fun touch(view: View) = rule.runOnUiThread {
        val root = View::class.java.getMethod("getViewRootImpl").invoke(view)!!
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(root, true)
        Unit
    }

    private fun touched(setup: Boolean): Boolean {
        lateinit var view: View
        rule.setContent { view = LocalView.current; Box(Modifier.fillMaxSize()); if (setup) EveryPressCounts() }
        rule.waitForIdle()
        touch(view)
        rule.waitForIdle()
        return view.isInTouchMode
    }

    /** Touched, then Down and A: "Not now" is what was meant, whatever the question would have started. */
    @Test fun notNowAfterATouchStartsNothing() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Store.init(app)
        val said = ArrayList<String>()
        Setup.keep = { said += it; true }
        fun press(code: Int) { Setup.onKey(app, code, true, 0); Setup.onKey(app, code, false, 0) }
        lateinit var view: View
        rule.setContent { view = LocalView.current; Box(Modifier.fillMaxSize()); EveryPressCounts() }
        for ((step, what) in listOf(Setup.Step.Files to "files", Setup.Step.Covers to "covers", Setup.Step.Resume to "access", Setup.Step.HomeScreen to "home")) {
            for (down in listOf(false, true)) {
                rule.runOnUiThread {
                    Store.updateSettings { Settings(welcomeDone = false, reduceMotion = true) }
                    Setup.like = Setup.Like(files = step != Setup.Step.Files)
                    Setup.begin(app, step)
                }
                rule.waitForIdle()
                assertEquals(step, Setup.step)
                said.clear()
                touch(view)
                rule.waitForIdle()
                assertFalse("$step", view.isInTouchMode)
                rule.runOnUiThread { if (down) press(KeyEvent.KEYCODE_DPAD_DOWN); press(KeyEvent.KEYCODE_BUTTON_A) }
                assertEquals("$step", if (down) emptyList() else listOf(what), said.toList())
                rule.runOnUiThread { if (Setup.open) Setup.later() }
                rule.waitForIdle()
            }
        }
    }

    /** The emulators, what Android asks about them, and the panel: only the row meant is taken. */
    @Test fun afterATouchOnlyTheRowMeantIsTaken() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Store.init(app)
        val switch = Platforms.all(app).first { it.id == "switch" }
        val dir = File(app.cacheDir, "roms").apply { mkdirs() }
        Libraries.all = listOf(PlatformLibrary(switch, listOf(Game(switch, File(dir, "Paper Lantern.nsp"), "Paper Lantern", null)), ArtIndex(listOf("switch"), true, emptyList())))
        EmulatorSetup.like = Handheld(34, 16, true, true)
        Setup::class.java.getDeclaredField("picks").apply { isAccessible = true }.set(Setup, null)
        val said = ArrayList<String>()
        Setup.keep = { said += it; true }
        rule.setContent { Box(Modifier.fillMaxSize()); EveryPressCounts() }
        fun touch() { rule.waitForIdle(); touch(rule.activity.window.decorView); rule.waitForIdle(); assertFalse(rule.activity.window.decorView.isInTouchMode) }
        fun press(code: Int) = rule.runOnUiThread { Setup.onKey(app, code, true, 0); Setup.onKey(app, code, false, 0); Unit }
        fun open(step: Setup.Step, mayInstall: Boolean = true) {
            shadowOf(app.packageManager).setCanRequestPackageInstalls(mayInstall)
            rule.runOnUiThread {
                if (Setup.open) Setup.later()
                Store.updateSettings { Settings(welcomeDone = false, reduceMotion = true) }
                Setup.like = Setup.Like(bare = true)
                Setup.begin(app, step)
            }
            rule.waitForIdle()
            assertEquals(step, Setup.step)
            said.clear()
            touch()
        }
        // The highlight waits on Download: A is a yes, Up and A only opens the system's choice.
        open(Setup.Step.Emulators)
        assertEquals(1, Setup.rows().size)
        assertEquals(1, Setup.wanted().size)
        assertEquals(1, Setup.at)
        press(KeyEvent.KEYCODE_BUTTON_A)
        assertEquals(listOf("emulators"), said.toList())
        open(Setup.Step.Emulators)
        press(KeyEvent.KEYCODE_DPAD_UP); press(KeyEvent.KEYCODE_BUTTON_A)
        assertEquals(0, Setup.choosing)
        assertEquals(emptyList<String>(), said.toList())
        // Whether Tandem may install: asked first, and "Not now" there is one press down.
        for (down in listOf(false, true)) {
            open(Setup.Step.Emulators, mayInstall = false)
            press(KeyEvent.KEYCODE_BUTTON_A)
            assertTrue(Setup.allowing)
            touch()
            if (down) press(KeyEvent.KEYCODE_DPAD_DOWN)
            press(KeyEvent.KEYCODE_BUTTON_A)
            assertEquals(if (down) emptyList() else listOf("installs"), said.toList())
        }
        // The panel: the highlight moves with the first press, and nothing is taken before A.
        open(Setup.Step.Panel)
        val was = Setup.at
        press(if (was == 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP)
        assertNotEquals(was, Setup.at)
        assertEquals(emptyList<String>(), said.toList())
        press(KeyEvent.KEYCODE_BUTTON_A)
        assertEquals(listOf("panel"), said.toList())
    }

    @After fun over() {
        if (Setup.open) rule.runOnUiThread { Setup.later() }
        Setup.keep = null; Setup.like = null; Libraries.all = null; EmulatorSetup.like = null
    }

    @Test fun aTouchLeavesNoTouchMode() = assertFalse(touched(setup = true))

    /** What it is there for: without it the window stays in it. */
    @Test fun elsewhereItStays() = assertTrue(touched(setup = false))
}
