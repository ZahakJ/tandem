package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.text.TextLayoutResult
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Look
import io.github.zahakj.tandem.data.PlazaStore
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.pass.AvatarSpec
import io.github.zahakj.tandem.pass.Visitor
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Every home's row of buttons as it comes (small pictures) and in words, in dark and light, with large text and right to left. */
class HintStyleShot : OneScreenPages() {
    @Test fun homesWithOneScreen() = homes("one", nova, null)
    /** Room enough for the Continue card's own buttons. */
    @Test fun homesOnAWideScreen() = homes("wide", Size(854, 480), null)
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun homesWithTwoScreens() = homes("two", Size(832, 468), Size(538, 468))

    /** The card of a tool highlighted in the bar, and the Plaza with somebody met: their menu is said as on the homes. */
    @Test @Config(qualifiers = "w2740dp-h1000dp-land-mdpi") fun theToolsAndThePlaza() {
        size = Size(832, 468); other = Size(538, 468)
        open()
        val wrong = ArrayList<String>()
        val was = PlazaStore.data
        try {
            for (words in listOf(false, true)) {
                // The menu's hint on the lower screen: its three lines, or its word.
                fun menu(now: Bitmap, word: Int): Pair<Int, Int> {
                    val tag = hasTestTag("button-hint"); val said = Tx.s(word)
                    fun count(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().count { it.layoutInfo.isPlaced && it.boundsInRoot.left >= size.w * 2f && drawn(now, it.boundsInRoot) }
                    return count(tag and hasContentDescription(": $said", substring = true)) to count(hasText(said) and hasAnyAncestor(tag))
                }
                val due = if (words) 0 to 1 else 1 to 0
                val style = { Store.updateSettings { it.copy(look = it.look.copy(hintStyle = if (words) "words" else Look().hintStyle)) } }
                go("grid", "en", then = style) { TopBarFocus.returnTo = "journal"; Nav.focusTick++ }
                shoot("tool words $words") { now -> menu(now, R.string.screens_hint_options).let { if (it != due) wrong += "a tool's card, words $words: $it (signs, words), not $due" } }
                go("grid", "en", then = style) {
                    PlazaStore.update { it.copy(on = false, made = true, visitors = listOf("Mika", "Juno", "Rafi").mapIndexed { i, n -> Visitor(key = "f%063x".format(i + 1), name = n, greeting = 1, avatar = AvatarSpec.random(Random(i)), firstMet = 1_700_000_000_000L, lastMet = 1_700_000_000_000L) }) }
                    Nav.goNow(Route.Tool(PlazaUi.ID))
                }
                shoot("plaza words $words") { now -> menu(now, R.string.plaza_hint_options).let { if (it != due) wrong += "the Plaza, words $words: $it (signs, words), not $due" } }
            }
            sheetOut("hints-tools")
            size = Size(832, 468)
            // Nobody met yet, somebody, somebody with games to show: the buttons lie over none of the card's words.
            for ((lang, font) in listOf("en" to 1f, "fr" to 1.3f, "ar" to 1.3f)) for (words in listOf(false, true)) for (met in 0..2) {
                size = size.copy(font = font)
                go("grid", lang, then = { Store.updateSettings { it.copy(look = it.look.copy(hintStyle = if (words) "words" else Look().hintStyle)) } }) { plaza(met) }
                val what = "the Plaza, $lang, words $words, $met met"
                shoot("plaza $lang words $words met $met") {
                    val tag = hasTestTag("button-hint")
                    fun below(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && it.boundsInRoot.left >= size.w * 2f && it.boundsInRoot.height > 1f }
                    val bar = below(tag).map { it.boundsInRoot }
                    if (bar.size < 2) wrong += "$what: ${bar.size} hints below"
                    // The bar reaches 8 dp past its hints, and there is air over it.
                    else for (n in below(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and !hasAnyAncestor(tag))) if (n.boundsInRoot.bottom > bar.minOf { it.top } - 24f) wrong += "$what: the buttons lie over ${n.config[SemanticsProperties.Text]}"
                }
                if (met == 0) answers(what, wrong)
            }
            sheetOut("plaza-foot")
        } finally { PlazaStore.update { was } }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The empty square with one screen: only its corner, and the buttons answer. */
    @Test fun emptyPlazaWithOneScreen() {
        size = nova; other = null
        open()
        val wrong = ArrayList<String>()
        val was = PlazaStore.data
        try {
            for (lang in listOf("en", "ar")) { go("grid", lang) { plaza(0) }; shoot("plaza $lang met 0"); answers("one screen, $lang", wrong) }
            go("grid", "en") { plaza(1) }; shoot("plaza en met 1")
        } finally { PlazaStore.update { was } }
        sheetOut("plaza-one")
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** The Plaza with [met] people: one without a favorite game, two with games to show. */
    private fun plaza(met: Int) {
        PlazaStore.update { it.copy(on = false, made = true, visitors = crowd().take(met).map { v -> if (met == 1) v.copy(favorite = null) else v.copy(favorite = "Star Courier", recent = "Moss Garden") }) }
        Nav.goNow(Route.Tool(PlazaUi.ID))
    }

    /** On the empty square something has the focus, X opens Me and B leaves, each at the first press. */
    private fun answers(what: String, wrong: MutableList<String>) {
        // As the app's own window hands them on; the plain one of a test does not. None: B.
        fun press(b: Button?) { rule.runOnUiThread { if (b == null) rule.activity.onBackPressedDispatcher.onBackPressed() else Buttons.press(b) }; settle(900) }
        if (rule.onAllNodes(isFocused()).fetchSemanticsNodes().isEmpty()) wrong += "$what: nothing has the focus"
        press(Button.Y)
        if (Nav.route != Route.Tool(PlazaUi.ID)) wrong += "$what: Y went to ${Nav.route}"
        press(Button.X)
        if (Nav.route != Route.Tool(MeEditor.ROUTE_ID)) wrong += "$what: X did not open Me, ${Nav.route}"
        press(null)
        if (Nav.route != Route.Tool(PlazaUi.ID)) wrong += "$what: B did not come back from Me, ${Nav.route}"
        press(null)
        if (Nav.route != Route.Home) wrong += "$what: B did not leave, ${Nav.route}"
    }

    private class Way(val lang: String, val font: Float, val theme: String, val words: Boolean = false) {
        override fun toString() = "$lang-$theme" + (if (font > 1f) "-large" else "") + if (words) "-words" else ""
    }

    private fun homes(name: String, main: Size, beside: Size?) {
        size = main; other = beside
        open()
        val wrong = ArrayList<String>()
        for (way in listOf(Way("en", 1f, "pastel-night"), Way("en", 1f, "paper"), Way("ar", 1.3f, "pastel-night"), Way("fr", 1.3f, "paper"), Way("en", 1f, "pastel-night", words = true))) {
            size = main.copy(font = way.font)
            // With two screens: all of them below where that was chosen, and as it comes both screens taken together.
            for (layout in HomeLayouts.map { it.first }) for (at in if (beside == null) listOf(null) else listOf("bottom", null)) {
                go(layout, way.lang, then = { Store.updateSettings { it.copy(look = it.look.copy(theme = way.theme, hintStyle = if (way.words) "words" else Look().hintStyle, hintsAt = at)) } }) {}
                shoot(listOfNotNull(layout, at).joinToString(" ")) { now -> wrong += check("$name $way $layout ${at ?: "as it comes"}", now, way, if (at == null) 0f else main.w * 2f) }
            }
            sheetOut("hints-$name-$way")
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    private fun check(what: String, now: Bitmap, way: Way, from: Float): List<String> {
        val wrong = ArrayList<String>()
        val tag = hasTestTag("button-hint")
        fun seen(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced && it.boundsInRoot.left >= from && drawn(now, it.boundsInRoot) }
        val hints = seen(tag)
        if (hints.isEmpty()) return listOf("$what: no hints")
        val edge = (size.w + (other?.w ?: 0)) * 2f
        fun low(r: androidx.compose.ui.geometry.Rect) = other != null && r.left >= size.w * 2f
        for (h in hints) if (h.boundsInRoot.right > edge) wrong += "$what: a hint leaves the screen, ${h.boundsInRoot}"
        // One alone in its strip has to say what it does in words. Only search and the menu may stand alone: the magnifier
        // and the three lines are known from every other row.
        val search = ": ${Tx.s(R.string.screens_hint_search)}"
        // The menu is its three lines, heard as Options.
        val options = Tx.s(R.string.screens_hint_options)
        val strips = seen(hasTestTag("hint-pill")).map { it.boundsInRoot }
        fun strip(r: androidx.compose.ui.geometry.Rect) = strips.indexOfFirst { it.contains(r.center) }
        for (row in hints.groupBy { low(it.boundsInRoot) to strip(it.boundsInRoot) }.values) {
            val sign = row.singleOrNull()?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: continue
            if (!sign.endsWith(search) && !sign.endsWith(": $options")) wrong += "$what: a picture stands alone, $sign"
        }
        val menu = seen(tag and hasContentDescription(": $options", substring = true)).size
        // (The icon grid may have it beside the dock alone, as a sign of its own.)
        val corner = seen(hasTestTag("bare-hint") and hasContentDescription(": $options", substring = true)).size
        if (!way.words && menu != 1 && !(menu == 0 && corner == 1)) wrong += "$what: the menu's sign is there $menu times"
        for (n in seen(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and hasAnyAncestor(tag))) {
            val said = n.config[SemanticsProperties.Text].joinToString(" ")
            if (!way.words && said == options) wrong += "$what: the menu is a word"
            val l = ArrayList<TextLayoutResult>().also { l -> n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l) }.firstOrNull() ?: continue
            if (l.isLineEllipsized(0) || l.multiParagraph.maxIntrinsicWidth - l.size.width > 1) wrong += "$what: \"$said\" is cut"
        }
        // Side by side in one strip (a home has one in each lower corner), all as far apart. (L1 and R1 with the magnifier may stand between two of them.)
        val zoom = seen(hasText("L1")).map { it.boundsInRoot.center }
        val gaps = hints.map { it.boundsInRoot }.sortedBy { it.left }.zipWithNext()
            .filter { (a, b) -> low(a) == low(b) && strip(a) == strip(b) && abs(a.center.y - b.center.y) < 8f && b.left >= a.right && zoom.none { it.x in a.right..b.left && abs(it.y - a.center.y) < 24f } }.groupBy({ (a, _) -> low(a) to strip(a) }) { (a, b) -> b.left - a.right }
        // (Each closes up by itself where it has no room.)
        for (g in gaps.values) if (g.max() - g.min() > 3f) wrong += "$what: the gaps are $g"
        return wrong
    }
}
