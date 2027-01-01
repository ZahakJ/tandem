package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Wherever Y opens a menu its hint is the menu's three lines: no page writes "Options", "Actions" or "More" beside pages that draw it. */
class MenuHintTest {
    @Test fun everyMenuHintHasTheMenusLines() {
        val main = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }
        val hint = Regex("""ButtonHint\("Y", Tx\.s\(R\.string\.\w*(options|actions|(?<!learn_)more)\)[^\n]*""")
        val all = main.walkTopDown().filter { it.extension == "kt" }.flatMap { f -> hint.findAll(f.readText()).map { f.name to it.value } }.toList()
        assertTrue("only ${all.size} found", all.size > 15)
        assertEquals(emptyList<String>(), all.filter { "Glyph.Menu" !in it.second }.map { "${it.first}: ${it.second}" })
    }
}
