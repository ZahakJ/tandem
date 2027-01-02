package io.github.zahakj.tandem.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.MenuItem
import io.github.zahakj.tandem.data.OverGame
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the menu over a game says stands whole, and a touch on its edge is on it from its first frame. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class MenuFitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val ink = MenuInk.of(PlayInk.Tone(206f, 0.9f), OverGame.GAME)
    private val title = "Coral Quest: The Long Way Home"
    private val facts = SheetFacts(title, "42 min", clock = "9:41 PM", battery = "82%")
    private val hints = listOf(SheetHint("A", "", Glyph.Tick), SheetHint("B", "", Glyph.Close))
    private fun rows(n: Int) = MenuItem.entries.take(n).map { PlayRow(it, it.name, menuGlyph(it), if (it == MenuItem.Achievements) "12 / 40" else null) }

    /** Every place where [words] stand, and none of them cut. */
    private fun whole(words: String, where: String, always: Boolean = true) {
        val nodes = rule.onAllNodes(hasText(words), useUnmergedTree = true).fetchSemanticsNodes()
        if (always) assertTrue("$where: $words is there", nodes.isNotEmpty())
        for (n in nodes) {
            val said = ArrayList<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(said)
            assertEquals(1, said.size)
            val cut = said[0].let { l -> (0 until l.lineCount).any(l::isLineEllipsized) || l.getLineEnd(l.lineCount - 1, visibleEnd = true) < words.length }
            assertFalse("$where: $words is cut", cut)
        }
    }

    private class Case(val look: String, val wide: Float, val high: Float, val density: Float, val rows: Int)

    @Test fun countsAndLongNamesStandWhole() {
        Store.init(rule.activity)
        var c by mutableStateOf(Case(OverGame.SIDE, 569f, 427f, 1.125f, 6))
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(c.density, 1f)) {
                TandemTheme(bare = true) { SheetType {
                    Box(Modifier.size(c.wide.dp, c.high.dp)) {
                        val m = Modifier.width(GameSheetWidth(c.wide.dp))
                        if (c.look == OverGame.CARD) CardSheet(facts, ink, rows(c.rows), 1, hints, null, m, still = true)
                        else SideSheet(facts, ink, rows(c.rows), 1, hints, null, m, still = true)
                    }
                } }
            }
        }
        // A 4:3 screen itself, and the picture of one in the settings, whose dots are others.
        for (look in listOf(OverGame.SIDE, OverGame.CARD)) for (density in listOf(1.125f, 1.33f, 1.54f)) for (n in 6..9) {
            c = Case(look, 569f, 427f, density, n); rule.waitForIdle()
            whole("12 / 40", "$look, 4:3, $n rows, $density"); whole("Achievements", "$look, 4:3, $n rows, $density")
            whole("42 min", "$look, 4:3, $n rows, $density", always = false)
        }
        // 16:9 with every row but one: the picture gives way to the name's second line.
        for (n in 6..8) { c = Case(OverGame.SIDE, 832f, 468f, 1.15f, n); rule.waitForIdle(); whole(title, "16:9, $n rows"); whole("12 / 40", "16:9, $n rows") }
    }

    /** A card at 94 % of its size and a bar still coming up: what counts as on them is where they will stand. */
    @Test fun theEdgeIsWhereItWillStand() {
        Store.init(rule.activity)
        var shown by mutableFloatStateOf(0f)
        var card = 0f to 0f; var bar = 0f to 0f
        rule.setContent {
            TandemTheme(bare = true) {
                Box(Modifier.size(832.dp, 468.dp)) {
                    CardSheet(facts, ink, rows(7), 0, hints, null, Modifier.width(290.dp), shown = shown, body = { a, b -> card = a to b })
                    BarSheet(facts, ink, rows(7), 0, hints, null, shown = shown, body = { a, b -> bar = a to b })
                }
            }
        }
        rule.waitForIdle()
        val first = card to bar
        assertTrue("$card", card.second > card.first && card.first > 0f); assertTrue("$bar", bar.second > bar.first && bar.first > 0f)
        // Grown, and placed again there.
        shown = 1f; rule.waitForIdle()
        rule.runOnUiThread { rule.activity.window.decorView.requestLayout() }; rule.waitForIdle()
        assertEquals(first, card to bar)
        // And that is where the card is drawn: its first row begins under its top by no more than its head.
        val resume = rule.onAllNodes(hasText("Resume"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("$resume in $card", resume.top > card.first && resume.bottom < card.second)
    }
}
