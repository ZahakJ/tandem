package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** What a single press on the icon grid shows: the highlight's frame first, its details on the next (Selection.follow). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DetailsFollowTest {
    private val a = Selected.App("a")
    private val b = Selected.App("b")

    @Before fun fresh() { Selection.holding(false); Selection.current = Selected.Home; ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS) }

    private fun later(s: Selected) = Selection.follow(later = true) { Selection.current = s }

    @Test fun aSinglePressWaitsForTheHighlightsFrame() {
        later(a)
        assertEquals("not in the press itself", Selected.Home, Selection.current)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(a, Selection.current)
    }

    @Test fun theDetailsComeOnTheSecondFrame() {
        later(a)
        val seen = ArrayList<Selected>()
        val frames = android.view.Choreographer.getInstance()
        frames.postFrameCallback { seen += Selection.current; frames.postFrameCallback { seen += Selection.current } }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(listOf(Selected.Home, a), seen)
    }

    @Test fun onlyTheLastOfTwoQuickPressesIsShown() {
        val seen = ArrayList<String>()
        Selection.follow(later = true) { seen += "a" }
        Selection.follow(later = true) { seen += "b" }
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(listOf("b"), seen)
    }

    @Test fun somethingElseHighlightedMeanwhileStays() {
        later(a)
        Selection.current = b
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals("the one waiting never comes back over it", b, Selection.current)
    }

    @Test fun aPopupKeepsWhatWasJustHighlighted() {
        later(a)
        Selection.popup("test", true)
        Selection.current = b
        Selection.popup("test", false)
        assertEquals(a, Selection.current)
    }

    private fun pause(ms: Long) = ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
    private fun step(s: Selected, name: String) = Selection.follow(later = true, pass = { Selection.Passing(name, "", null, androidx.compose.ui.graphics.Color.Red) }) { Selection.current = s }

    /** What the page left still waited to say is its own last word: kept with it, and never said over the new page. */
    @Test fun aPageThatOpensHasTheLastWordOfTheOneBefore() {
        while (Nav.back()) Unit
        step(a, "A"); pause(80); step(b, "B")
        assertEquals("B", Selection.passing?.title)
        Nav.goNow(Route.Settings)
        assertEquals(null, Selection.passing)
        val row = Selected.Setting("row", "", null, androidx.compose.ui.graphics.Color.Red, "")
        Selection.current = row
        pause(500)
        assertEquals(row, Selection.current)
        Nav.back()
        assertEquals(b, Selection.current)
    }

    /** Turned round at once, the item that has the highlight again is no quick step: its details stay, no light card comes over them. */
    @Test fun backOnTheSameItemPassesNothingBy() {
        while (Nav.back()) Unit
        step(a, "A"); pause(1000)
        Nav.goNow(Route.Settings)
        Selection.follow { Selection.current = b }
        pause(50)
        Nav.back()
        step(a, "A")
        assertEquals(null, Selection.passing)
        assertEquals(a, Selection.current)
    }

    /** Held: the name and small picture come with each step, the details once the highlight rests, with no change of their own. */
    @Test fun aHeldDpadShowsWhatItPassesAndThenTheDetails() {
        fun pass(s: Selected, name: String) = Selection.follow(later = true, pass = { Selection.Passing(name, "", null, androidx.compose.ui.graphics.Color.Red) }) { Selection.current = s }
        Selection.holding(true)
        pass(a, "A")
        assertEquals("A", Selection.passing?.title)
        assertEquals(Selected.Home, Selection.current)
        pass(b, "B")
        assertEquals("B", Selection.passing?.title)
        Selection.holding(false)
        assertEquals("let go: the details at once", b, Selection.current)
        assertEquals(null, Selection.passing)
        assertEquals(true, Selection.caught)
        later(a)
        assertEquals(false, Selection.caught)
    }

    /** Tapped fast it is the same run: names and small pictures, and one change of details at the end of it. */
    @Test fun quickTapsPassByToo() {
        val said = ArrayList<String>()
        fun tap(name: String) = Selection.follow(later = true, pass = { Selection.Passing(name, "", null, androidx.compose.ui.graphics.Color.Red) }) { said += name }
        fun wait(ms: Long) = ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
        tap("A"); assertEquals("one press: no card", null, Selection.passing)
        wait(90); tap("B"); assertEquals("B", Selection.passing?.title)
        wait(90); tap("C"); assertEquals("C", Selection.passing?.title)
        wait(Selection.SETTLE_MS + 10)
        assertEquals(listOf("A", "C"), said)
        assertEquals(null, Selection.passing)
        wait(500); tap("D"); assertEquals("after a rest, a press of its own", null, Selection.passing)
    }

    @Test fun aQuickTapNeverComesBackOverSomethingElse() {
        later(Selected.App("before"))
        ShadowLooper.idleMainLooper(90, java.util.concurrent.TimeUnit.MILLISECONDS)
        later(a)
        Selection.current = b
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(b, Selection.current)
    }

    /** The last-played card and the dock: on a press as the tiles, held at once and never overtaken by what came before. */
    @Test fun whatHasNothingToShowInPassing() {
        fun next(s: Selected) = Selection.followNext { Selection.current = s }
        next(a)
        assertEquals("a press: the highlight's frame first", Selected.Home, Selection.current)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals(a, Selection.current)
        Selection.holding(true)
        later(Selected.App("tile"))
        next(b)
        assertEquals("held: at once", b, Selection.current)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals("the tile before it never comes back over it", b, Selection.current)
        Selection.holding(false)
        assertEquals(b, Selection.current)
    }
}
