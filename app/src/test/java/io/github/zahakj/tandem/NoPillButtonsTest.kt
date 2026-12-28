package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * What is pressed has the corners of ui/RowButton.kt (ButtonShape), never round ends. It reads the source: a FocusCard or
 * a clickable with fully round corners, or with corners half its height, fails. Round glyphs of the system bar aren't buttons
 * with words, so they pass.
 */
class NoPillButtonsTest {
    private val pressed = Regex("""\bFocusCard\(|\.clickable\b""")
    private val height = Regex("""\bheight\((\d+)\.dp""")
    private val round = Regex("""RoundedCornerShape\((\d+)(\.dp)?\)""")

    /** The words of the call that starts at [from], up to its closing bracket. */
    private fun call(s: String, from: Int): String {
        var depth = 0
        for (i in from until s.length) {
            if (s[i] == '(') depth++
            if (s[i] == ')' && --depth == 0) return s.substring(from, i)
        }
        return s.substring(from)
    }

    private fun pills(s: String): List<Int> = pressed.findAll(s).filter { m ->
        val said = if (m.value == "FocusCard(") call(s, m.range.first) else s.substring(maxOf(0, m.range.first - 300), m.range.first).let { it.substring(maxOf(0, it.lastIndexOf("odifier"))) }
        val high = height.findAll(said).lastOrNull()?.groupValues?.get(1)?.toInt()
        round.findAll(said).any { r ->
            val n = r.groupValues[1].toInt()
            if (r.groupValues[2].isEmpty()) n >= 50 else high != null && n * 2 >= high
        }
    }.map { m -> s.substring(0, m.range.first).count { it == '\n' } + 1 }.toList()

    @Test
    fun nothingPressedHasRoundEnds() {
        val ui = listOf("src/main/java", "app/src/main/java").map { File(it, "io/github/zahakj/tandem/ui") }.first { it.isDirectory }
        val found = ui.listFiles { f -> f.extension == "kt" }!!.sorted().flatMap { f -> pills(f.readText()).map { "${f.name}:$it" } }
        assertEquals("pill buttons: use RowButton, TapButton or ButtonShape", emptyList<String>(), found)
    }
}
