package io.github.zahakj.tandem.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.Buttons
import io.github.zahakj.tandem.data.Handbook
import io.github.zahakj.tandem.data.HbLink
import io.github.zahakj.tandem.data.Store
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Handbook on the smallest single screens: its cards and its tables never break a word in the middle. */
class HandbookOneShot : OneScreenPages() {
    /** The words broken in the middle of what is on the screen now. Japanese and Chinese may end a line after any sign. */
    private fun broken(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.flatMap { n ->
        val l = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: return@flatMap emptyList()
        val t = l.layoutInput.text.text
        fun inWord(i: Int) = i in t.indices && t[i].isLetter() && t[i].code < 0x2E80
        // A button drawn in the text is no letter of the word before it.
        (0 until l.lineCount - 1).map { l.getLineEnd(it) }.filter { inWord(it - 1) && inWord(it) && (t[it - 1].code > 0x24F) == (t[it].code > 0x24F) }.mapNotNull { at ->
            var a = at; var b = at
            while (inWord(a - 1)) a--
            while (inWord(b)) b++
            // An address or a file's name longer than any line may end where it has to.
            if (b - a > 26) null else t.substring(a, at) + "|" + t.substring(at, b)
        }
    }

    private fun whole(langs: List<String>, name: String) {
        open()
        val wrong = LinkedHashSet<String>(); var seen = 0
        for (lang in langs) for (s in listOf(nova, Size(640, 480))) {
            size = s
            fun look(page: String) { settle(200); seen++; broken().forEach { wrong += "$lang $s $page: $it" } }
            go("carousel", lang) { Handbook.init(rule.activity); Store.updateSettings { it.copy(reduceMotion = true) }; HandbookUi.open() }
            shoot("$lang $s home")
            for (e in Handbook.index(lang).flatMap { it.entries }) {
                rule.runOnUiThread { FocusMemory.remember("hb:home", "page:${e.slug}"); Nav.focusTick++ }
                look("home")
            }
            for (page in listOf("settings", "controls")) {
                go("carousel", lang) { HandbookUi.open(HbLink.Page(page, "")) }
                for (n in 0 until if (s == nova) 60 else 15) {
                    look(page)
                    if (n in listOf(1, 3, 12)) shoot("$lang $s $page $n")
                    rule.runOnUiThread { Buttons.press(Button.R2) }
                    settle(300)
                }
            }
            println("$lang $s: $seen looked at, ${wrong.size} broken")
        }
        sheetOut("handbook-$name")
        assertTrue(wrong.size.toString() + " words broken:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun noWordIsBroken() = whole(listOf("en", "fr", "ar", "ja"), "one")
    @Test fun noWordIsBrokenEither() = whole(listOf("es", "pt-BR", "zh-CN"), "two")
}
