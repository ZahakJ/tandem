package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Undo after Hide this game: the game is back, and so is the highlight on it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class HideUndoTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle(ms: Int = 2500) = repeat(ms / 50) { rule.mainClock.advanceTimeBy(50); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (it % 5 == 0) Thread.sleep(5) }

    @Test(timeout = 180_000) fun theHighlightIsBackOnTheGame() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "list")) }
        SearchState.reset()
        Nav.route = Route.Home
        val home = Route.Home.key
        FocusMemory.forget(home)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) { TandemTheme { Box(Modifier.fillMaxSize()) { HomeSlots(Libraries.all.orEmpty()) } } }
        }
        settle()
        val first = FocusMemory.holder(home)
        val g = Libraries.all.orEmpty().flatMap { it.games }.first { LayoutFocus.LIBRARY + it.key == first }
        rule.runOnUiThread { hideGameAction(g).onClick(); Nav.focusTick++ }
        settle()
        assertTrue(Store.get(g.key).hidden)
        val beside = FocusMemory.holder(home)
        assertNotEquals("a neighbour has it meanwhile", first, beside)
        assertTrue("a game has it: $beside", beside?.startsWith(LayoutFocus.LIBRARY) == true)
        rule.runOnUiThread { Toasts.act() }
        settle()
        assertTrue(!Store.get(g.key).hidden)
        assertEquals("the game has the highlight again", first, FocusMemory.holder(home))
    }
}
