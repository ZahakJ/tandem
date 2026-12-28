package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** Settings is composed while it is closed. It must cost nothing then: its list is built once and left alone. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class SettingsRestShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Passes [ms], and returns how often the list was built in it. What rows load comes from other threads, which get their time too. */
    private fun pass(ms: Int): Int {
        var was = SharedCatalog.latest
        var built = 0
        repeat(ms / 16) {
            Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeBy(16)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            rule.waitForIdle()
            if (it % 4 == 0) Thread.sleep(4)
            if (SharedCatalog.latest !== was) { was = SharedCatalog.latest; built++ }
        }
        return built
    }

    private fun zoom(rows: Int) = rule.runOnUiThread { updateLook { it.copy(gridRows = rows) } }

    @Before fun closed() {
        Store.init(ApplicationProvider.getApplicationContext())
        while (Nav.back()) Unit
        Nav.route = Route.Home
        updateLook { it.copy(homeLayout = "grid", gridRows = 3, gridScroll = "horizontal") }
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.fillMaxSize()) { SettingsScreen() } } }
        // What its rows load on opening is in by then.
        pass(5000)
        assertTrue("there is a list", SharedCatalog.latest != null)
    }

    @Test fun nobodyTouchesAnything() = assertEquals("built while nothing happens", 0, pass(10_000))

    /** Some handhelds report a change of their own keys every few seconds. With no other controller connected that is no news. */
    @Test fun aReportThatChangesNothing() {
        val built = (1..4).sumOf { rule.runOnUiThread { io.github.zahakj.tandem.Gamepads.changed() }; pass(3000) }
        assertEquals("built for a report without news", 0, built)
    }

    /** After a change it settles again: what that change loads anew must not ask for the next build. */
    @Test fun afterAChange() {
        zoom(4)
        pass(5000)
        assertEquals("built long after the change", 0, pass(10_000))
    }

    /** Zooming the grid doesn't build it in the middle, only at rest. */
    @Test fun aZoomIsLeftToRest() {
        zoom(4)
        assertEquals("built while the grid zooms", 0, pass(1000))
        assertTrue("and never after it", pass(3000) >= 1)
    }

    /** Rows left to the grid, as they are for whoever never zoomed: at rest nothing differs from the real look, so opening Settings builds nothing for it. */
    @Test fun rowsLeftToTheGrid() {
        rule.runOnUiThread { GridScale.shown = 3 }
        zoom(0)
        pass(5000)
        assertEquals(Store.allSettings.look, RestedLook.look)
        rule.runOnUiThread { GridScale.shown = 4; updateLook { it.copy(gridRows = 4) } }
        assertEquals("built while the grid zooms", 0, pass(1000))
        pass(3000)
        assertEquals(Store.allSettings.look, RestedLook.look)
    }

    /** Opened right after a zoom, it says what the grid has now. */
    @Test fun openedBeforeItRested() {
        val was = SharedCatalog.latest
        zoom(4)
        pass(100)
        assertSame(was, SharedCatalog.latest)
        rule.runOnUiThread { Nav.route = Route.Settings }
        pass(100)
        assertNotSame(was, SharedCatalog.latest)
        rule.runOnUiThread { Nav.route = Route.Home }
    }
}
