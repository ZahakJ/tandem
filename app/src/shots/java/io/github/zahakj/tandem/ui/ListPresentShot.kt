package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Libraries

/** A present in a folder shown as a list: the large one opens with its row's and is never followed by an empty frame. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class ListPresentShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun opensWithItsRow() = opens("list-present", false)
    @Test fun opensWithItsRowOneScreen() = opens("list-present-one", true)

    /** The Library's card beside its list. */
    @Test fun opensWithItsRowInTheLibrary() = opens("library-present", false, library = true)
    @Test fun opensWithItsRowInTheLibraryOneScreen() = opens("library-present-one", true, library = true)

    private fun opens(sub: String, alone: Boolean, library: Boolean = false) {
        val stage = FolderStage(rule, sub)
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        stage.open("list", alone = alone)
        val g = stage.games.first { it.meta.playCount == 0 && it != stage.games[0] }
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(wrapNew = true)) }
        rule.runOnUiThread {
            val all = Libraries.all.orEmpty().flatMap { l -> l.games.map { it.key } }.toSet()
            NewWrap.arrived(ctx, Libraries.all!!, all - g.key + "one that was there", emptySet())
        }
        if (!library) stage.rest(g) else {
            rule.runOnUiThread { IconGrid.openFolder = null; io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(homeLayout = "list")) } }
            stage.settle(3000)
            repeat(3) { rule.runOnUiThread { FocusMemory.remember(Route.Home.key, LayoutFocus.LIBRARY + g.key); Nav.focusTick++ }; stage.settle(1200) }
            assertEquals("the highlight is on it", g.key, (io.github.zahakj.tandem.Selection.current as? io.github.zahakj.tandem.Selected.GameItem)?.game?.key)
        }
        stage.settle(1500)
        assertTrue("it waits", NewWrap.has(g))
        // The large present's place: the upper part of the panel beside the list, without its soft edges.
        val card = if (library) rule.onNodeWithTag(LIBRARY_PANE_TAG).fetchSemanticsNode().boundsInRoot else null
        // On the Library's card the game's logo comes low on the picture: above it.
        val x = card?.let { (it.center.x - it.height * 0.18f).toInt() until (it.center.x + it.height * 0.18f).toInt() } ?: (620 until 880)
        val y = card?.let { (it.top + it.height * 0.1f).toInt() until (it.top + it.height * 0.34f).toInt() } ?: (130 until 250)
        fun part(b: android.graphics.Bitmap) = IntArray((x.count() / 4) * (y.count() / 4)) { n -> b.getPixel(x.first + n % (x.count() / 4) * 4, y.first + n / (x.count() / 4) * 4) }
        fun apart(a: IntArray, b: IntArray) = a.indices.count { maxOf(kotlin.math.abs((a[it] shr 16 and 255) - (b[it] shr 16 and 255)), kotlin.math.abs((a[it] shr 8 and 255) - (b[it] shr 8 and 255)), kotlin.math.abs((a[it] and 255) - (b[it] and 255))) > 40 } / a.size.toFloat()
        val shut = part(stage.look("closed"))
        rule.runOnUiThread { NewWrap.press(ctx, g) }
        val frames = ArrayList<IntArray>(); val times = ArrayList<Float>()
        repeat(80) { n ->
            stage.settle(16, 16)
            times += NewWrap.openingOf(g.key)?.ms ?: -1f
            val b = stage.look(if (n % 2 == 0) "film/%03d".format(n) else null); frames += part(b); b.recycle()
        }
        stage.settle(1500)
        val open = part(stage.look("open"))
        io.github.zahakj.tandem.data.Store.updateSettings { it.copy(look = it.look.copy(wrapNew = false)) }
        NewWrap.arrived(ctx, emptyList(), emptySet(), emptySet()); stage.close()
        assertTrue("the picture is another than the present's", apart(shut, open) > 0.3f)
        val half = times.indexOfFirst { it > 640f }
        assertTrue("it is opening: $times", half > 0)
        assertTrue("well into it the large present isn't shut any more: ${apart(shut, frames[half])}", apart(shut, frames[half]) > 0.2f)
        // Nothing empty: once the paper is off, every frame has the game's picture.
        val after = times.withIndex().filter { (n, t) -> n > half && (t > 950f || t < 0f) }.maxOf { (n, _) -> apart(open, frames[n]) }
        assertTrue("no empty moment after the paper: $after", after < 0.25f)
    }
}
