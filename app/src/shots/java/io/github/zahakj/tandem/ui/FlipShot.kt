package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Flipping fast through a coverflow, by button and by finger: the card in the middle, the highlight and what the other
 * screen shows end up the same. Only with `-Ptandem.shots`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w832dp-h468dp-land-xhdpi")
class FlipShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val route = "flip"
    private val items = List(60) { i -> FlowItem("k$i", "Card $i", "", Palette.Sky, Selected.Setting("Card $i", "", null, Palette.Sky)) {} }

    @Before fun open() {
        Store.init(ApplicationProvider.getApplicationContext<android.content.Context>())
        rule.mainClock.autoAdvance = false
        FocusMemory.remember(route, "k0")
        rule.setContent { TandemTheme { Box(Modifier.fillMaxSize()) { Coverflow(route, items, 160.dp, 220.dp, Modifier.fillMaxSize()) } } }
        settle()
        rule.runOnUiThread { Nav.focusTick++ }
        settle()
    }

    private fun settle() { repeat(40) { rule.mainClock.advanceTimeBy(50); rule.waitForIdle() } }

    private fun press(code: Int, down: Boolean = true, up: Boolean = true, repeat: Int = 0) = rule.runOnUiThread {
        val now = android.os.SystemClock.uptimeMillis()
        for (a in listOfNotNull(KeyEvent.ACTION_DOWN.takeIf { down }, KeyEvent.ACTION_UP.takeIf { up }))
            rule.activity.dispatchKeyEvent(KeyEvent(now, now, a, code, repeat, 0, -1, 0, KeyEvent.FLAG_FROM_SYSTEM, android.view.InputDevice.SOURCE_KEYBOARD))
    }

    /** The card in the middle, by its name's place on screen. */
    private fun middle(): String {
        val at = rule.onRoot().fetchSemanticsNode().boundsInRoot.center.x
        return items.flatMap { i -> rule.onAllNodes(hasText(i.title), useUnmergedTree = true).fetchSemanticsNodes().map { n -> i.title to n } }
            .minBy { (_, n) -> kotlin.math.abs(n.boundsInRoot.center.x - at) }.first
    }

    private fun agree(what: String) {
        val lit = items.first { it.key == FocusMemory.get(route) }.title
        assertEquals("$what: the other screen", lit, (Selection.current as Selected.Setting).title)
        assertEquals("$what: the middle card", lit, middle())
    }

    @Test fun byButton() {
        for (gap in listOf(16L, 32L, 48L, 80L, 120L, 200L)) {
            repeat(12) { press(KeyEvent.KEYCODE_DPAD_RIGHT); rule.mainClock.advanceTimeBy(gap); rule.waitForIdle() }
            settle(); agree("right every $gap ms")
            repeat(5) { press(KeyEvent.KEYCODE_DPAD_LEFT); rule.mainClock.advanceTimeBy(gap); rule.waitForIdle() }
            settle(); agree("left every $gap ms")
        }
    }

    @Test fun byFinger() {
        repeat(3) {
            rule.onRoot().performTouchInput { swipe(center.copy(x = width * 0.8f), center.copy(x = width * 0.2f), 90) }
            settle(); agree("swipe $it")
        }
        assert(FocusMemory.get(route) != "k0") { "the swipe moved nothing" }
    }
}
