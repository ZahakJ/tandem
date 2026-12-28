package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What fills a card is drawn smaller where the card is too low for it, and a card with no height at all breaks nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h600dp-mdpi")
class WholeInItsRoomTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theLastLineEndsInsideTheCardAtAnyHeight() {
        var high by mutableStateOf<Dp>(400.dp)
        rule.setContent {
            Box(Modifier.size(500.dp, high)) {
                Column(Modifier.wholeInItsRoom()) {
                    Spacer(Modifier.height(280.dp))
                    Spacer(Modifier.size(100.dp, 20.dp).testTag("last"))
                }
            }
        }
        fun last() = rule.onNodeWithTag("last").fetchSemanticsNode().let { n -> n.layoutInfo.coordinates.let { c -> var top = c; while (top.parentLayoutCoordinates != null) top = top.parentLayoutCoordinates!!; top.localBoundingBoxOf(c, clipBounds = false) } }
        rule.waitForIdle()
        assertEquals("nothing is smaller where there is room", 20f, last().height, 0.5f)
        for (h in listOf(299, 200, 100, 40)) {
            high = h.dp; rule.waitForIdle()
            assertTrue("$h: ends at ${last().bottom}", last().bottom <= h + 0.5f && last().height > 0f)
        }
        for (h in listOf(1, 0)) { high = h.dp; rule.waitForIdle() }
        high = 400.dp; rule.waitForIdle()
        assertEquals("and back", 20f, last().height, 0.5f)
    }
}
