package io.github.zahakj.tandem.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** scripts/pictures.json, the guide's pictures to take on a handheld: complete, and each with a place in the guide. */
class PicturesListTest {
    private val root = if (File("docs/guide").isDirectory) File(".") else File("..")
    private val tags = listOf("en", "ar", "es", "fr", "ja", "pt-BR", "zh-CN")
    private val list = Json.parseToJsonElement(File(root, "scripts/pictures.json").readText()).jsonObject.getValue("pictures").jsonArray.map { it.jsonObject }

    private fun JsonObject.text(k: String) = getValue(k).jsonPrimitive.content
    private fun guide(tag: String) = File(root, if (tag == "en") "docs/guide" else "docs/i18n/$tag/guide").listFiles().orEmpty().filter { it.extension == "md" }.map { it.readText() }

    @Test fun everyPictureHasItsWordsInEveryLanguage() {
        for (p in list) for (k in listOf("alt", "title")) {
            val words = p[k]?.jsonObject ?: continue
            // A picture of one language only (ar/…) has its words in that one: the other pages show their own.
            val own = p.text("file").substringBefore('/').takeIf { it != "en" && it in tags }
            assertEquals("${p.text("file")} $k", own?.let(::setOf) ?: tags.toSet(), words.keys)
            for ((tag, w) in words) assertTrue("${p.text("file")} $k $tag", w.jsonPrimitive.content.let { it.isNotBlank() && ']' !in it && '\n' !in it && (k == "alt" || '"' !in it) })
        }
        assertTrue(list.all { it.containsKey("alt") })
    }

    @Test fun everyPageIsOneTandemCanPutUp() {
        // The guide's pages only: those for trying out and for films stand in lists of their own after them.
        val stage = File(root, "app/src/pictures/java/io/github/zahakj/tandem/ui/PictureStage.kt").readText().substringBefore("private val trials")
        val pages = Regex("""^ {8}"([a-z-]+)" to \{""", RegexOption.MULTILINE).findAll(stage).map { it.groupValues[1] }.toSet()
        // A picture with "from" is drawn by a picture test of its own.
        assertEquals(pages, list.filter { "from" !in it }.map { it.text("page") }.toSet())
        assertEquals(list.size, list.map { it.text("file") }.distinct().size)
        for (p in list) {
            assertTrue(p.text("file"), p.text("screen") in setOf("top", "bottom"))
            assertTrue(p.text("file"), p.getValue("lang").jsonArray.map { it.jsonPrimitive.content }.let { it.isNotEmpty() && (setOf("en", "ar")).containsAll(it) })
        }
    }

    @Test fun everyGuidePictureIsShownOrHasAPlaceKept() {
        for (tag in tags) {
            val pages = guide(tag)
            for (p in list) {
                val file = p.text("file")
                if (!file.startsWith("guide/")) continue
                val shown = pages.any { "assets/screenshots/$file" in it }
                assertTrue("$tag: $file has no place", shown)
                // One the guide doesn't show yet needs a caption too.
                if (pages.any { "Screenshot to add: site/assets/screenshots/$file" in it }) assertTrue("$file: no title", p.containsKey("title"))
            }
        }
    }
}
