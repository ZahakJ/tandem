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
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Whichever layout is chosen from Start › Layout, something in it has the highlight. In [HomeSlots], as the app has them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class LayoutHighlightTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle(ms: Int = 2500) = repeat(ms / 50) { rule.mainClock.advanceTimeBy(50); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (it % 5 == 0) Thread.sleep(5) }

    private fun lit() = FocusCards.holds(rule.activity.window.decorView)

    /** Opens the try-on, goes to [layout] and keeps it. */
    private fun choose(layout: String) {
        rule.runOnUiThread { LayoutSwitch.show(LayoutSwitch.Kind.Home) }
        settle(300)
        rule.runOnUiThread {
            while (LayoutSwitch.options()[LayoutSwitch.index].first != layout) LayoutSwitch.step(1)
            LayoutSwitch.keep()
        }
        settle()
        assertEquals(layout, Store.settings.look.homeLayout)
    }

    @Test fun everyLayoutHasAHighlight() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "console")) }
        Nav.route = Route.Home
        ConsoleWorld.reset(); FocusMemory.forget(Route.Home.key)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) { TandemTheme { Box(Modifier.fillMaxSize()) { HomeSlots(Libraries.all.orEmpty()) } } }
        }
        settle()
        assertTrue("console, at the start", lit())

        val without = ArrayList<String>()
        // From every layout to the Library, and on to the next.
        for (l in LayoutSwitch.options().map { it.first }.filter { it != "list" }) {
            choose(l)
            if (!lit()) without += l
            choose("list")
            if (!lit()) without += "list after $l"
            if (FocusMemory.get(Route.Home.key)?.startsWith(LayoutFocus.LIBRARY) != true) without += "no game after $l"
        }
        assertTrue("nothing highlighted: $without", without.isEmpty())

        // A game highlighted before is the one highlighted in the Library, wherever it is in the list.
        choose("console")
        val game = Libraries.all.orEmpty().flatMap { it.games }.maxBy { it.title }
        rule.runOnUiThread { Selection.current = Selected.GameItem(game) }
        choose("list")
        assertEquals(LayoutFocus.LIBRARY + game.key, FocusMemory.get(Route.Home.key))
        assertTrue("the game's own row", lit())

        // Passed on the way to another layout, before a row had it: nothing waits for one there.
        rule.runOnUiThread { LayoutSwitch.aim("list", Selected.GameItem(game)); LayoutSwitch.aim("grid", Selected.GameItem(game)) }
        assertEquals(false, SearchState.toRow)
    }

    /** A filter that hides the game highlighted before leaves the highlight on its chip; without a chip, a row has it. */
    @Test fun aFilterKeepsItsChip() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        HomeLayoutsShot().apply { library(); loader() }
        Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "list")) }
        SearchState.reset()
        Nav.route = Route.Home
        FocusMemory.forget(Route.Home.key); FocusMemory.forget(SearchFilters.ROUTE)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) { TandemTheme { Box(Modifier.fillMaxSize()) { HomeSlots(Libraries.all.orEmpty()) } } }
        }
        settle()
        val chip = { FocusMemory.holder(SearchFilters.ROUTE) }
        val row = { FocusMemory.holder(Route.Home.key) }
        val first = Libraries.all.orEmpty().flatMap { it.games }.first { LayoutFocus.LIBRARY + it.key == row() }
        val other = Libraries.all.orEmpty().first { l -> l.platform.id != first.platform.id && l.games.isNotEmpty() }.platform.id

        val up = { for (act in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) rule.activity.dispatchKeyEvent(android.view.KeyEvent(act, android.view.KeyEvent.KEYCODE_DPAD_UP)) }
        rule.runOnUiThread { up() }
        settle(600)
        assertTrue("Up reaches the chips", chip() != null)

        // The game remembered is hidden: neither the list changing nor the focus handed back takes it from the chip.
        rule.runOnUiThread { SearchState.filter = SearchState.filter.copy(system = other) }
        settle()
        assertTrue("the chip keeps it as the list changes: ${row()}", chip() != null && row() == null)
        rule.runOnUiThread { Nav.focusTick++ }
        settle()
        assertTrue("the chip keeps it, asked again: ${row()}", chip() != null && row() == null)
        // And so with the game in the list.
        rule.runOnUiThread { SearchState.filter = SearchState.filter.copy(system = null) }
        settle()
        rule.runOnUiThread { Nav.focusTick++ }
        settle()
        assertTrue("the chip keeps it from the game's own row too: ${row()}", chip() != null && row() == null)

        // Not on the chips: the first row stands in for the hidden game.
        rule.runOnUiThread { SearchState.inFilters = false; SearchState.filter = SearchState.filter.copy(system = other); Nav.focusTick++ }
        settle()
        assertTrue("a row has it: ${chip()}", row()?.startsWith(LayoutFocus.LIBRARY) == true && chip() == null)
        assertEquals("the chips are done with it", false, SearchState.inFilters)

        // From the chips to another layout and back: the Library lights a game again, not the chip it was left on.
        rule.runOnUiThread { SearchState.filter = SearchState.filter.copy(system = null) }
        settle()
        for (l in listOf("carousel", "console", "grid")) {
            for (n in 1..40) { if (chip() != null) break; rule.runOnUiThread { up() }; settle(150) }
            assertTrue("on a chip, before $l", chip() != null)
            choose(l)
            choose("list")
            assertTrue("a row has it after $l: ${chip()}", row()?.startsWith(LayoutFocus.LIBRARY) == true && chip() == null)
        }
        SearchState.reset()
    }
}
