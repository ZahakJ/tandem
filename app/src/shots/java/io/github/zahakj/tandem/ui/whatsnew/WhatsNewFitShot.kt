package io.github.zahakj.tandem.ui.whatsnew

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.ui.TandemTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every slide of every deck, drawn whole on a handheld's top screen in seven languages, and checked: no line of a
 * slide (its chip, title and words, the header and the buttons) may be cut short, overflow its box or sit outside the
 * card. Two screens: the Thor's top (1920×1080 px at 369 dpi, 832×468 dp) and a Retroid Pocket's 1080p 16:9 top at
 * 480 dpi (640×360 dp), the smaller room. The other screen's list of slides is checked at the Thor's bottom screen
 * (1080×1240 px, 468×538 dp). PNGs of each slide land in the shots folder. Only with `-Ptandem.shots[=folder]`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-land-mdpi")
class WhatsNewFitShot {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val dir by lazy { File(System.getProperty("tandem.shots") ?: "build/shots").apply { mkdirs() } }

    private fun save(name: String) {
        val bmp = io.github.zahakj.tandem.ui.SettingsClarityShot.picture(rule.activity)
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * Every text in [scope] (but not in a slide's picture, a drawing of Tandem whose sample labels may be cut like
     * Tandem cuts them) that is ellipsised, has lines it could not show, runs past its own box, or reaches outside
     * the nearest of [scope] and [WordsTag] around it. Words that scroll ([mayScroll]) may run past the words' box
     * downwards and upwards, never sideways; without [mayScroll] words that scroll at all count as cut.
     */
    private fun cutTexts(scope: String, where: String, mayScroll: Boolean = false): List<String> {
        val bad = ArrayList<String>()
        val found = rule.onAllNodes(hasTestTag(scope), useUnmergedTree = true).fetchSemanticsNodes()
        if (found.isEmpty()) return listOf("$where: no $scope\n" + rule.onRoot(useUnmergedTree = true).printToString())
        val box = found.first().boundsInRoot
        val words = rule.onAllNodes(hasTestTag(WordsTag), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        val inWords = hasAnyAncestor(hasTestTag(WordsTag))
        val scrolls = rule.onAllNodes(inWords and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange), useUnmergedTree = true)
            .fetchSemanticsNodes().any { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f }
        if (scrolls && !mayScroll) bad += "$where: the words scroll"
        val texts = rule.onAllNodes(
            hasAnyAncestor(hasTestTag(scope)) and !hasAnyAncestor(hasTestTag(VisualTag)) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        for (n in texts) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: continue
            if (text.isBlank()) continue
            val results = ArrayList<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val r = results.firstOrNull() ?: continue
            val lines = 0 until r.lineCount
            val why = buildList {
                if (lines.any { r.isLineEllipsized(it) }) add("ellipsised")
                if (r.multiParagraph.didExceedMaxLines) add("lines left out")
                if (r.multiParagraph.height > r.size.height + 1f) add("taller than its box")
                // A line laid out unbounded (a short label) fits by its measure; its ends sit too far out to compare. A
                // pixel or two of hanging punctuation (Japanese 。) is no cut.
                val bounded = r.multiParagraph.width < 100_000f
                if (bounded) lines.firstOrNull { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 2f }
                    ?.let { add("wider than its box (line $it: ${r.getLineLeft(it)}..${r.getLineRight(it)} in ${r.size.width})") }
                val word = words != null && inWords.matches(n)
                val within = if (word) words!! else box
                val b = n.boundsInRoot
                val sideways = b.left < within.left - 1f || b.right > within.right + 1f
                if (!b.isEmpty && (if (word && scrolls) sideways else !within.contains(b))) add("outside ${n.boundsInRoot} of $within")
            }
            if (why.isNotEmpty()) bad += "$where: \"$text\" ${why.joinToString()}"
        }
        return bad
    }

    /** The Japanese [title]'s lines that end inside a word: between two kanji, two katakana, or a kanji and the kana after it. */
    private fun splitWords(title: String, where: String): List<String> {
        val n = rule.onAllNodes(hasAnyAncestor(hasTestTag(WordsTag)) and androidx.compose.ui.test.hasText(title), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return listOf("$where: no title")
        val r = ArrayList<TextLayoutResult>().also { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.first()
        fun kanji(c: Char) = c in '\u4E00'..'\u9FFF'
        fun katakana(c: Char) = c in '\u30A1'..'\u30FA' || c == 'ー'
        fun hiragana(c: Char) = c in '\u3041'..'\u3096'
        return (1 until r.lineCount).map { r.getLineStart(it) }.filter { at ->
            val a = title[at - 1]; val b = title[at]
            kanji(a) && (kanji(b) || hiragana(b)) || katakana(a) && katakana(b) || b == 'ー'
        }.map { "$where: \"$title\" breaks inside a word before \"${title.substring(it)}\"" }
    }

    private fun Rect.contains(o: Rect): Boolean = o.left >= left - 1f && o.top >= top - 1f && o.right <= right + 1f && o.bottom <= bottom + 1f

    private fun deck(device: String, density: Float, tag: String, mayScroll: Boolean, only: String? = null, font: Float = 1f, light: Boolean = false) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        Store.updateSettings { it.copy(look = it.look.copy(theme = if (light) "paper" else io.github.zahakj.tandem.data.Look().theme)) }
        io.github.zahakj.tandem.ui.Themes.init(ApplicationProvider.getApplicationContext())
        if (only != null) sampleGames(ApplicationProvider.getApplicationContext())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, font)) {
                TandemTheme { Box(Modifier.fillMaxSize()) { WhatsNewOverlay() } }
            }
        }
        val bad = ArrayList<String>()
        for (d in Decks.all.filter { only == null || it.version == only }) {
            WhatsNew.show(d)
            rule.waitForIdle()
            for (i in d.slides.indices) {
                WhatsNew.go(i)
                rule.waitForIdle()
                rule.mainClock.advanceTimeBy(3000)
                rule.waitForIdle()
                // Pictures read off the main thread.
                if (d.version == "0.20.0" && !drawn020) save("wnfit-$device-plain-${d.slides[i].id}-$tag")
                if (d.version == "0.20.0") for (n in 0 until 200) { if (drawn020) break; Thread.sleep(25); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
                if (only != null || d.version == "0.20.0") repeat(10) { Thread.sleep(25); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
                val where = "$device ${d.version} ${d.slides[i].id} $tag"
                bad += cutTexts(DeckTag, where, mayScroll && Decks.all.indexOf(d) < whole)
                if (tag == "ja" && Decks.all.indexOf(d) >= titled) bad += splitWords(io.github.zahakj.tandem.Tx.s(d.slides[i].title), where)
                save("wnfit-$device-${shortVersion(d.version)}-${i + 1}-${d.slides[i].id}-$tag")
            }
            WhatsNew.close()
            rule.mainClock.advanceTimeBy(1000)
        }
        assertTrue("Cut or overflowing text:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** On the Thor every slide's words must show whole without scrolling; on the smaller Retroid the decks before 0.16 may scroll. */
    private val whole get() = Decks.all.indexOfFirst { it.version == "0.16.0" }
    /** From here on no Japanese title may break inside a word. */
    private val titled get() = Decks.all.indexOfFirst { it.version == "0.20.0" }
    private fun thor(tag: String) = deck("thor", 369f / 160f, tag, mayScroll = false)
    private fun retroid(tag: String) = deck("retroid", 3f, tag, mayScroll = true)

    @Test fun thorEnglish() = thor("en")
    @Test fun thorArabic() = thor("ar")
    @Test fun thorFrench() = thor("fr")
    @Test fun thorJapanese() = thor("ja")
    @Test fun thorChinese() = thor("zh-CN")
    @Test fun thorSpanish() = thor("es")
    @Test fun thorPortuguese() = thor("pt-BR")
    @Test fun retroidEnglish() = retroid("en")
    @Test fun retroidArabic() = retroid("ar")
    @Test fun retroidFrench() = retroid("fr")
    @Test fun retroidJapanese() = retroid("ja")
    @Test fun retroidChinese() = retroid("zh-CN")
    @Test fun retroidSpanish() = retroid("es")
    @Test fun retroidPortuguese() = retroid("pt-BR")

    /** The newest deck on a 4:3 screen of 569 by 427 dp, and with large text and in a light theme on 16:9: the words whole everywhere. */
    private fun square(tag: String, font: Float = 1f) = deck(if (font > 1f) "square-large" else "square", 2.25f, tag, mayScroll = false, only = "0.20.0", font = font)

    @Config(qualifiers = SQUARE) @Test fun squareEnglish() = square("en")
    @Config(qualifiers = SQUARE) @Test fun squareArabic() = square("ar")
    @Config(qualifiers = SQUARE) @Test fun squareFrench() = square("fr")
    @Config(qualifiers = SQUARE) @Test fun squareLarge() = square("en", 1.3f)
    private fun wideLarge(tag: String) = deck("wide-large", 3f, tag, mayScroll = false, only = "0.20.0", font = 1.3f)
    @Test fun wideLargeEnglish() = wideLarge("en")
    @Test fun wideLargeArabic() = wideLarge("ar")
    @Test fun wideLargeFrench() = wideLarge("fr")
    @Test fun wideLargeJapanese() = wideLarge("ja")
    @Test fun wideLargeSpanish() = wideLarge("es")
    @Test fun wideLargePortuguese() = wideLarge("pt-BR")
    @Test fun wideLargeChinese() = wideLarge("zh-CN")
    @Test fun wideLight() = deck("wide-light", 3f, "en", mayScroll = false, only = "0.20.0", light = true)

    /** The other screen's list: every slide's short name whole, at the Thor's bottom screen. */
    private fun companion(tag: String) {
        Store.init(ApplicationProvider.getApplicationContext())
        Lang.choose(tag)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(369f / 160f, 1f)) {
                TandemTheme { Box(Modifier.fillMaxSize().padding(16.dp)) { WhatsNewCompanion() } }
            }
        }
        val bad = ArrayList<String>()
        for (d in Decks.all) {
            WhatsNew.show(d)
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(1500)
            rule.waitForIdle()
            bad += cutTexts(CompanionTag, "companion ${d.version} $tag")
            save("wnfit-companion-${shortVersion(d.version)}-$tag")
            WhatsNew.close()
        }
        assertTrue("Cut or overflowing text:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Config(qualifiers = BOTTOM) @Test fun companionEnglish() = companion("en")
    @Config(qualifiers = BOTTOM) @Test fun companionArabic() = companion("ar")
    @Config(qualifiers = BOTTOM) @Test fun companionFrench() = companion("fr")
    @Config(qualifiers = BOTTOM) @Test fun companionJapanese() = companion("ja")
    @Config(qualifiers = BOTTOM) @Test fun companionChinese() = companion("zh-CN")

    private companion object {
        const val SQUARE = "w1280dp-h960dp-land-mdpi"
        /** The Thor's bottom screen, in pixels (drawn at 369 dpi). */
        const val BOTTOM = "w1080dp-h1240dp-port-mdpi"
    }
}
