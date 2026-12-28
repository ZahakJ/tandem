package io.github.zahakj.tandem.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchScope
import androidx.compose.foundation.lazy.grid.LazyGridPrefetchStrategy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

/** Tiles changing places while their grid scrolls back ([SafePrefetch]): the grid by itself throws there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h600dp-land-mdpi")
class GridMoveCrashShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var keys by mutableStateOf(List(400) { "game:$it" })

    private fun frames(n: Int) = repeat(n) {
        rule.mainClock.advanceTimeByFrame(); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); rule.waitForIdle()
    }

    /** A tile in view goes to the very start while the grid scrolls back, under a card as wide as the grid. True when a tile on its way was listed without a line. */
    private fun moveAwayAndScrollBack(state: LazyGridState): Boolean {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.size(440.dp, 500.dp), state) {
                item("card", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.size(400.dp, 100.dp)) }
                items(keys, key = { it }) { Box(Modifier.animateItem().size(100.dp)) }
            }
        }
        frames(5)
        rule.runOnIdle { state.requestScrollToItem(100) }
        frames(5)
        rule.runOnIdle { val k = keys[105]; keys = listOf(k) + (keys - k) }
        var lineless = false
        repeat(8) {
            frames(1)
            rule.runOnIdle { lineless = lineless || state.layoutInfo.visibleItemsInfo.first().row < 0; state.dispatchRawDelta(-6f) }
        }
        return lineless
    }

    @Test
    fun tilesChangingPlacesWhileTheGridScrollsBackDoNotEndTheApp() {
        val state = gridState()
        assertTrue("the case was there", moveAwayAndScrollBack(state))
        val was = state.firstVisibleItemIndex
        rule.runOnIdle { state.dispatchRawDelta(-300f) }
        frames(2)
        assertTrue("and it scrolls on: $was, then ${state.firstVisibleItemIndex}", state.firstVisibleItemIndex < was)
    }

    /** Counts what is passed on to it. */
    @OptIn(ExperimentalFoundationApi::class)
    private class Counting : LazyGridPrefetchStrategy {
        var scrolls = 0
        override fun LazyGridPrefetchScope.onScroll(delta: Float, layoutInfo: LazyGridLayoutInfo) { scrolls++ }
        override fun LazyGridPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyGridLayoutInfo) = Unit
        override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) = Unit
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun aGridAtRestReadsAheadAsUsual() {
        val usual = Counting()
        val state = LazyGridState(0, 0, SafePrefetch(usual))
        rule.setContent {
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.size(440.dp, 500.dp), state) { items(keys, key = { it }) { Box(Modifier.size(100.dp)) } }
        }
        repeat(3) { rule.runOnIdle { state.dispatchRawDelta(30f) } }
        rule.runOnIdle { state.dispatchRawDelta(-30f) }
        assertEquals("each scroll, both ways, once", 4, usual.scrolls)
    }

    /** Once this fails the library has it right, and [SafePrefetch] can go. */
    @Test
    fun theGridByItselfThrowsThere() {
        val e = runCatching { moveAwayAndScrollBack(LazyGridState()) }.exceptionOrNull()
        assertEquals("$e", true, generateSequence(e) { it.cause }.any { it.message?.contains("currentLine > lineIndex") == true })
    }
}
