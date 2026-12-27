package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The places of the home's icons (SwapFx.tiles): only of those there are, however far the grid has been. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h600dp-land-mdpi")
class SwapTilesShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun clear() = SwapFx.tiles.clear()

    @Test fun aLongWayDownKeepsOnlyWhatIsThere() {
        val state = LazyGridState()
        rule.setContent {
            LazyVerticalGrid(GridCells.Fixed(7), Modifier.height(400.dp), state) { items(1500, key = { "t$it" }) { Box(Modifier.size(100.dp).swapTile("t$it")) } }
        }
        rule.waitForIdle()
        val first = SwapFx.tiles.size
        assertTrue("on show: $first", first >= 28)
        for (to in 0..1400 step 70) { rule.runOnIdle { runBlocking { state.scrollToItem(to) } }; rule.waitForIdle() }
        val shown = state.layoutInfo.visibleItemsInfo.map { "t${it.index}" }.toSet()
        assertTrue("all on show are known", SwapFx.tiles.keys.containsAll(shown))
        assertTrue("none that is gone", SwapFx.tiles.values.all { it.isAttached })
        assertTrue("${SwapFx.tiles.size} kept, $first at first", SwapFx.tiles.size <= first * 2)
    }

    /** The other screen's grid has the icon before this one lets go of it: it stays known. */
    @Test fun theNewGridKeepsItsOwn() {
        var other by mutableStateOf(false)
        var old by mutableStateOf(true)
        rule.setContent {
            if (old) Box(Modifier.size(10.dp).swapTile("a"))
            if (other) Box(Modifier.size(20.dp).swapTile("a"))
        }
        rule.runOnIdle { other = true }; rule.waitForIdle()
        rule.runOnIdle { old = false }; rule.waitForIdle()
        assertEquals(20, SwapFx.tiles["a"]!!.size.width)
        rule.runOnIdle { other = false }; rule.waitForIdle()
        assertTrue(SwapFx.tiles.isEmpty())
    }
}
