package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * A held D-pad on a real grid while something takes the tile it waits for away: a finger that ends the glide bringing it,
 * or the game leaving the grid. The highlight goes on, it never stands still for the rest of the hold.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h600dp-land-mdpi")
class HeldFingerShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val route = "test:held"
    private val lanes = 4
    private var keys by mutableStateOf(List(400) { "game:$it" })
    private val nav = SlotFocus()
    private val state = LazyGridState()
    private var time = 1_000_000L
    private var repeats = 0

    private fun frames(n: Int) = repeat(n) {
        rule.mainClock.advanceTimeByFrame(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); rule.waitForIdle()
    }

    private fun open() {
        rule.mainClock.autoAdvance = false
        FocusMemory.forget(route); FocusMemory.remember(route, keys[0])
        rule.setContent {
            LazyVerticalGrid(GridCells.Fixed(lanes), Modifier.size(440.dp, 500.dp), state) {
                itemsIndexed(keys, key = { _, k -> k }) { i, k -> Box(Modifier.size(100.dp).slotFocus(nav, k, i).focusable()) }
            }
            FollowSlots(state, nav, vertical = true, lanes, first = 0, slots = keys.size, pad = 20.dp, follow = true) { it }
        }
        frames(10)
        rule.runOnIdle { nav.requester(keys[0]).requestFocus() }
        frames(5)
    }

    /** Down, [n] times, a repeat every 50 ms as the pad gives them; true when the last was taken. */
    private fun hold(n: Int): Boolean {
        var taken = false
        repeat(n) {
            time += 50
            val e = androidx.compose.ui.input.key.KeyEvent(android.view.KeyEvent(1_000_000L, time, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_DOWN, repeats++))
            rule.runOnIdle { taken = slotKey(e, nav, route, keys, IntArray(0), lanes, true, state::places) }
            frames(3)
        }
        return taken
    }

    private val row: Int get() = keys.indexOf(FocusMemory.get(route)) / lanes

    @Test
    fun aFingerOnTheGridDoesNotEndTheHold() {
        open()
        hold(8)
        val before = row
        assertTrue("it runs: $before", before >= 6)
        val root = rule.onAllNodes(isRoot())[0]
        // The finger takes the grid and pushes it back: the glide ends with the next tiles still outside.
        root.performTouchInput { down(Offset(200f, 100f)); moveBy(Offset(0f, 60f)); moveBy(Offset(0f, 250f)) }
        frames(2)
        hold(12)
        assertTrue("still running under the finger: $before, then $row", row >= before + 4)
        root.performTouchInput { up() }
        hold(12)
        frames(60)
        assertTrue("in sight once the finger is gone: row $row", state.places(FocusMemory.get(route)!!))
        assertEquals("and it has the focus: nothing waits", null, nav.pending)
    }

    @Test
    fun aGameThatLeavesTheGridIsNotWaitedFor() {
        open()
        hold(6)
        val gone = keys[80]
        rule.runOnIdle { nav.pending = gone; nav.pendingAt = time; nav.endedFor = -1; keys = keys - gone }
        frames(2)
        val before = row
        hold(4)
        assertTrue("it goes on: $before, then $row", row >= before + 3)
    }

    @Test
    fun aGameThatIsRememberedAndLeavesLetsTheKeyThrough() {
        open()
        rule.runOnIdle { FocusMemory.remember(route, keys[80]); nav.pending = keys[80]; keys = keys - keys[80] }
        frames(2)
        assertFalse("not swallowed: the page finds the highlight a place", hold(1))
    }
}
