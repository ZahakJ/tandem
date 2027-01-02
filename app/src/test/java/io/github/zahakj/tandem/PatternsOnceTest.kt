package io.github.zahakj.tandem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * On Android a pattern lies outside the Java heap, up to some tens of KB each, until a collection comes by: made anew for
 * every name of a library or every line of a page that was 30 MB in one go, and Android never got all of it back.
 */
class PatternsOnceTest {
    private val main = File("src/main/java/io/github/zahakj/tandem").let { if (it.isDirectory) it else File("app/$it") }
    private val made = Regex("""(?<!\w)Regex\(|\.toRegex\(|Pattern\.compile\(""")
    private val once = Regex("""^\s*(private |internal )?val \w+ = Regex\(""")

    /** One with something of the line in it can't be made ahead. */
    private val changes = Regex("""\$[{a-z]""")

    @Test fun whatReadsEveryNameOrLineMakesItsPatternsOnce() {
        for (name in listOf("GameFinder.kt", "Discs.kt", "data/HandbookDoc.kt", "data/HackName.kt", "data/ScrapeSources.kt", "data/SystemArt.kt")) {
            val lines = File(main, name).readLines()
            assertTrue(name, lines.any(once::containsMatchIn))
            val again = lines.filter { made.containsMatchIn(it) && !once.containsMatchIn(it) && !changes.containsMatchIn(it) }
            assertEquals("$name makes these anew each time", emptyList<String>(), again.map(String::trim))
        }
    }
}
