package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** AnimatedContent given a contentKey composes on every frame in a hidden window ([KeyedContent] says why): never used so. */
class KeyedContentUseTest {
    /** The calls of AnimatedContent in [code] that name a contentKey, by line. */
    private fun keyed(code: String): List<Int> = Regex("""\bAnimatedContent\s*\(""").findAll(code).mapNotNull { m ->
        var depth = 0
        val end = (m.range.last until code.length).firstOrNull { i -> if (code[i] == '(') depth++ else if (code[i] == ')') depth--; depth == 0 } ?: code.length
        (code.substring(0, m.range.first).count { it == '\n' } + 1).takeIf { "contentKey" in code.substring(m.range.last, end) }
    }.toList()

    @Test fun found() {
        assertEquals(listOf(2), keyed("x\nAnimatedContent(\n a, contentKey = { (it.b) }) { }"))
        assertEquals(emptyList<Int>(), keyed("AnimatedContent(a, label = \"b\") { }\nKeyedContent(a, contentKey = { it })"))
    }

    @Test fun nowhere() {
        val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
        val files = src.walk().filter { it.extension == "kt" }.toList()
        assert(files.size > 100)
        assertEquals("use KeyedContent", emptyList<String>(), files.flatMap { f -> keyed(f.readText()).map { "${f.name}:$it" } })
    }
}
