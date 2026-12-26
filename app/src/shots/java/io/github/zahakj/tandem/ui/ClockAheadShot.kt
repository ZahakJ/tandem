package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

/** A page composed ahead of time and opened minutes later shows the time it is, not the time it was made. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-xhdpi")
class ClockAheadShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @After fun clockBack() { WallClock.now = { System.currentTimeMillis() } }

    @Test fun aPageMadeAheadShowsTheTimeItIs() {
        val made = 1_750_000_020_000L
        val opened = made + 3 * 60_000L
        WallClock.now = { made }
        val hidden = rule.runOnUiThread { CappedLifecycleOwner(rule.activity).apply { cap = Lifecycle.State.CREATED; attach() } }
        lateinit var clock: State<Date>
        rule.setContent { CompositionLocalProvider(LocalLifecycleOwner provides hidden) { clock = rememberMinute() } }
        rule.waitForIdle()
        assertEquals("made", made, clock.value.time)
        WallClock.now = { opened }
        rule.runOnUiThread { hidden.cap = Lifecycle.State.RESUMED }
        rule.waitForIdle()
        assertEquals("opened three minutes later", opened, clock.value.time)
    }
}
