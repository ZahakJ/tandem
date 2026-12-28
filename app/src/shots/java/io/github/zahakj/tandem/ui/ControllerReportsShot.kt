package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Gamepads
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Some handhelds report a change of their own keys every few seconds, for as long as they lie there. With no other controller
 * connected that is no news: closed Settings, which is composed all the time, must not be built again for it. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class ControllerReportsShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Passes [ms], and returns how often the list of settings was built in it. */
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

    @Test fun aReportThatChangesNothing() {
        Store.init(ApplicationProvider.getApplicationContext())
        while (Nav.back()) Unit
        Nav.route = Route.Home
        rule.mainClock.autoAdvance = false
        rule.setContent { TandemTheme { Box(Modifier.fillMaxSize()) { SettingsScreen() } } }
        // What its rows load on opening is in by then.
        pass(5000)
        assertTrue("there is a list", SharedCatalog.latest != null)
        val version = Gamepads.version
        val built = (1..4).sumOf { rule.runOnUiThread { Gamepads.changed() }; pass(3000) }
        assertEquals("no other controller", version, Gamepads.version)
        assertEquals("built for a report without news", 0, built)
    }
}
