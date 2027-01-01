package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.zahakj.tandem.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The lower screen's row of buttons as it leaves, and what stands over it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w538dp-h468dp-land-xhdpi")
class FootRowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var open by mutableStateOf(true)

    @Before fun start() {
        rule.mainClock.autoAdvance = false
        ScreenRoles.hasBottom = true; ScreenRoles.bottomShowing = false
    }

    @After fun back() { Store.updateSettings { it.copy(reduceMotion = false) } }

    private fun step(ms: Long) { Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }

    private fun row(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and hasAnyAncestor(hasTestTag("keys-foot")), useUnmergedTree = true)
        .fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { n -> n.config[SemanticsProperties.Text].joinToString("") { it.text } }

    /** A tile's menu says "Hold to move it" and leaves A and B to the menu: all three stay until the row has faded. */
    @Test fun leavesWhole() {
        rule.setContent {
            TandemTheme {
                Box(Modifier.fillMaxSize()) {
                    KeyHints.Scope(KeyHints.POPUP, open, fallback = { ButtonHint("A", "Choose"); ButtonHint("B", "Close") }) { if (open) ButtonHint("Y", "Hold to move it") }
                    KeysFoot()
                }
            }
        }
        repeat(10) { step(100) }
        val whole = row()
        assertEquals("$whole", 3, listOf("Choose", "Close", "Hold to move it").count { it in whole })
        rule.runOnUiThread { open = false }
        val seen = ArrayList<List<String>>()
        repeat(40) { step(16); row().takeIf { it.isNotEmpty() }?.let { seen += it } }
        assertTrue("it fades", seen.isNotEmpty() && row().isEmpty())
        assertEquals(listOf(whole), seen.distinct())
    }

    /** With Reduce motion what stands over a taller row is moved at once, else it glides. */
    @Test fun raised() {
        rule.setContent { TandemTheme { Box(Modifier.fillMaxSize()) { KeyHints.Show(open = open) { for (i in 1..9) ButtonHint("Y", "A rather long word $i") }; KeysFoot() } } }
        fun turn(to: Boolean): Set<Float> {
            rule.runOnUiThread { open = to }
            return (0 until 40).map { step(16); KeyHints.raised }.toSet()
        }
        repeat(10) { step(100) }
        val low = turn(false).last(); val high = turn(true).last()
        assertTrue("the row is taller than a line: $low, $high", high > low)
        assertTrue("it glides", turn(false).size > 3)
        turn(true)
        Store.updateSettings { it.copy(reduceMotion = true) }
        assertEquals("down at once", setOf(low), turn(false) - high)
        assertEquals("up at once", setOf(high), turn(true) - low)
    }
}
