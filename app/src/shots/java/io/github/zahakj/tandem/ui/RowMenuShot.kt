package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.test.onNodeWithTag

/** Y on a row of a folder shown as a list: the row itself is lifted, and it is put back without a flash. Only with `-Ptandem.shots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1580dp-h540dp-land-mdpi")
class RowMenuShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val stage by lazy { FolderStage(rule, "row-menu") }

    private fun menu(lang: String, alone: Boolean = false) {
        stage.open("list", lang, alone = alone)
        val tag = if (alone) "one" else lang
        val g = stage.games[2]
        stage.rest(g)
        val rest = stage.look("$tag-before-the-menu")
        rule.runOnUiThread { IconGrid.openMenu("game:${g.key}", stage.id) }
        stage.settle(1800)
        stage.look("$tag-menu")
        val b = rule.onNodeWithTag(LIFTED_TAG).fetchSemanticsNode().boundsInRoot
        assertTrue("a row is lifted: $b", b.width > b.height * 2.4f)
        // The row as it stood, highlight and all: the colours along its middle are those it had.
        val now = stage.look()
        val y = b.center.y.toInt(); val xs = (b.left.toInt() + 12 until b.right.toInt() - 12 step 3)
        fun far(a: Int, c: Int) = maxOf(kotlin.math.abs((a shr 16 and 255) - (c shr 16 and 255)), kotlin.math.abs((a shr 8 and 255) - (c shr 8 and 255)), kotlin.math.abs((a and 255) - (c and 255))) > 40
        val apart = xs.count { far(rest.getPixel(it, y), now.getPixel(it, y)) } / xs.count().toFloat()
        assertTrue("the lifted row is the row: $apart of it differs", apart < 0.1f)
        // Frame by frame as it goes back: the row never shows anything else.
        rule.runOnUiThread { IconGrid.closeMenu() }
        var worst = 0f
        repeat(24) { n ->
            stage.settle(16, 16)
            val f = stage.look("film-$tag/%03d".format(n))
            worst = maxOf(worst, xs.count { far(rest.getPixel(it, y), f.getPixel(it, y)) } / xs.count().toFloat()); f.recycle()
        }
        stage.close()
        assertTrue("no flash as the menu closes: $worst of the row differs", worst < 0.25f)
    }

    @Test fun rowInAListOneScreen() = menu("en", alone = true)
    @Test fun rowInAList() = menu("en")
    @Test fun rowInAListArabic() = menu("ar")
}
