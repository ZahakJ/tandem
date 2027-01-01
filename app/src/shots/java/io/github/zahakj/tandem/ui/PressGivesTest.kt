package io.github.zahakj.tandem.ui

import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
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

/** A card (the bar's and the dock's icons are ones) gives way as A goes down, before it is let go, and springs back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-mdpi")
class PressGivesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var at: LayoutCoordinates? = null
    private var opened = 0

    private fun settle(ms: Int) = repeat(ms / 16 + 1) { rule.mainClock.advanceTimeBy(16); Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle() }
    private fun key(action: Int) = rule.runOnUiThread { rule.activity.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_DPAD_CENTER)) }
    /** How large it is drawn, of its own size. */
    private fun size(): Float = at!!.let { c -> (c.localToRoot(Offset(100f, 0f)) - c.localToRoot(Offset.Zero)).x / 100f }

    private fun card(still: Boolean) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Store.updateSettings { it.copy(reduceMotion = still) }
        val ask = FocusRequester()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Themes.Driver()
            TandemTheme { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FocusCard(Modifier.size(42.dp).focusRequester(ask), onClick = { opened++ }) { Box(Modifier.fillMaxSize().onGloballyPositioned { at = it }) }
            } }
        }
        settle(600)
        rule.runOnUiThread { ask.requestFocus() }
        settle(1000)
    }

    @Test fun itGivesAndSpringsBack() {
        card(still = false)
        val rest = size()
        assertTrue("grown at rest: $rest", rest > 1.01f)
        key(KeyEvent.ACTION_DOWN)
        settle(64)
        assertTrue("a short tap is seen: ${size()} of $rest", size() < rest - 0.04f)
        settle(100)
        assertTrue("gave way: ${size()}", size() < 0.97f)
        assertEquals("nothing opens before it is let go", 0, opened)
        key(KeyEvent.ACTION_UP)
        assertEquals("opens as it is let go, not after the spring", 1, opened)
        settle(600)
        assertEquals(rest, size(), 0.003f)
    }

    @Test fun withReduceMotionItStaysAsItIs() {
        card(still = true)
        val rest = size()
        key(KeyEvent.ACTION_DOWN)
        settle(64)
        assertEquals(rest, size(), 0.001f)
        key(KeyEvent.ACTION_UP)
        assertEquals(1, opened)
    }

    /** What the layouts that draw their item themselves go by (Stage, Spotlight, Orbit, Prism, cartridges, the shelf). */
    @Test fun aLayoutsOwnItemGivesToo() {
        val press = TilePress()
        var sink: androidx.compose.runtime.State<Float>? = null
        SettingsClarityShot.start(ApplicationProvider.getApplicationContext())
        Store.updateSettings { it.copy(reduceMotion = false) }
        rule.mainClock.autoAdvance = false
        rule.setContent { Themes.Driver(); TandemTheme { sink = press.sink() } }
        settle(300)
        assertEquals(1f, dip(sink!!.value), 0f)
        rule.runOnUiThread { press.pressed = true }
        settle(200)
        assertEquals(0.955f, dip(sink!!.value), 0.004f)
        rule.runOnUiThread { press.pressed = false }
        settle(600)
        assertEquals(1f, dip(sink!!.value), 0.002f)
        rule.runOnUiThread { Store.updateSettings { it.copy(reduceMotion = true) }; press.pressed = true }
        settle(200)
        assertEquals("nothing moves with Reduce motion", 1f, dip(sink!!.value), 0f)
    }
}
