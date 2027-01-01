package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Whatever a screen remembers of a game's pictures is looked up again when the games' art changes though their details
 * don't (a switch under ES-DE & Cocoon, a picture found in a game's own file): its keys name `GamePictures.revision`,
 * or the library itself. Without one of them the old picture stays until another game is highlighted. It reads the
 * source: every `remember` and `produceState` whose body looks a game's picture up.
 */
class PicturesFollowTest {
    private val start = Regex("""\b(?:remember|rememberMade|produceState)(?:<[^>\n]*>)?\s*(?=[({])""")
    private val looks = Regex(
        """Libraries\.of\([\s\S]*?\.(box|hero|logo|screenshot|keyArt|ownBox|backdrops|screenBackdrops|autoBackdrops|coverPictures)\b""" +
            """|(?<![.\w])(gameShots|covers|coversOf|heroFor|heroOf|showingOf|gameArtFiles|videoSnapFor)\(|FolderLooks\.(hero|logo|gameHero)\(|ScreenArt\.options\(""",
    )
    private val follows = Regex("""GamePictures\.revision|Libraries\.all|Taking\.seen|\blibs\b""")

    private fun end(s: String, from: Int, open: Char, close: Char): Int {
        var deep = 0
        for (i in from until s.length) if (s[i] == open) deep++ else if (s[i] == close && --deep == 0) return i
        return s.length - 1
    }

    private fun lookups(s: String): List<Pair<Int, String>> = start.findAll(s).mapNotNull { m ->
        var at = m.range.last + 1
        var keys = ""
        if (s[at] == '(') { val e = end(s, at, '(', ')'); keys = s.substring(at, e + 1); at = e + 1; while (at < s.length && s[at] == ' ') at++ }
        if (at >= s.length || s[at] != '{' || !looks.containsMatchIn(s.substring(at, end(s, at, '{', '}') + 1))) null
        else s.substring(0, m.range.first).count { it == '\n' } + 1 to keys
    }.toList()

    @Test fun everyRememberedPictureFollowsTheGamesArt() {
        val all = File("src/main/java/io/github/zahakj/tandem").walk().filter { it.extension == "kt" }
            .flatMap { f -> lookups(f.readText()).map { (line, keys) -> "${f.name}:$line" to keys } }.toList()
        assertTrue("the reading of the source finds them: ${all.size}", all.size > 30)
        assertEquals("add GamePictures.revision to the keys", emptyList<String>(), all.filter { !follows.containsMatchIn(it.second) }.map { it.first + " " + it.second })
    }
}
