package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.bottom.FitRows
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A finger on a page being arranged goes by the rows as they lie now, not as they lay when the page was first touched. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h600dp-land-mdpi")
class PageFingerTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Five rows on 500 dp, the first [first] tall and the others alike. */
    private fun rows(first: Float): FitRows.Laid {
        val each = (500f - first) / 4
        return FitRows.Laid(FloatArray(5) { if (it == 0) 0f else first + each * (it - 1) }, FloatArray(5) { if (it == 0) first else each }, 40f)
    }

    @Test fun tapsAndDragsFollowTheRows() {
        val said = ArrayList<String>()
        val touch = PieceTouch({ x, y -> said += "tap $x $y" }, { x, y -> said += "grab $x $y" }, { x, y -> said += "drag $x $y" }, { said += "release" })
        var laid by mutableStateOf(rows(300f))
        rule.setContent { Box(Modifier.size(600.dp, 500.dp).testTag("page").arranged(touch, PageCells(laid, 0f, 100f, false, 1f))) }
        fun said(what: String, y: Float) {
            said.clear()
            rule.onNodeWithTag("page").performTouchInput { down(Offset(150f, y)); up() }
            rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
            rule.onNodeWithTag("page").performTouchInput { down(Offset(150f, y)); moveTo(Offset(250f, y)); moveTo(Offset(350f, y)); up() }
            rule.mainClock.advanceTimeBy(500); rule.waitForIdle()
            assertEquals(what, listOf("tap 1", "grab", "release"), listOf(said.first().substringBeforeLast(' '), said[1].substringBefore(' '), said.last()))
            assertEquals(what, setOf(what), said.filter { it != "release" }.map { it.substringAfterLast(' ') }.toSet())
        }
        said("0", 200f)
        rule.runOnUiThread { laid = rows(100f) }
        rule.waitForIdle()
        // The same place is the second row now.
        said("1", 150f)
        said("2", 250f)
        rule.runOnUiThread { laid = rows(300f) }
        rule.waitForIdle()
        said("0", 250f)
    }
}
