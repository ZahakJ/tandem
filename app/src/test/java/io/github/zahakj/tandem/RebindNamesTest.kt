package io.github.zahakj.tandem

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

/**
 * Rebind lists every command by name. Where there is one screen, X only searches, and the Search command is listed
 * too: two rows, two names, in every language.
 */
class RebindNamesTest {
    private fun text(file: File, name: String): String? =
        Regex("<string name=\"$name\">(.*?)</string>").find(file.readText())?.groupValues?.get(1)

    @Test fun xAndSearchAreToldApartOnOneScreen() {
        val folders = File("src/main/res").listFiles { f -> f.name.startsWith("values") && File(f, "strings_controls.xml").exists() }.orEmpty()
        assert(folders.size >= 7) { "only ${folders.size} languages found" }
        for (f in folders) {
            val file = File(f, "strings_controls.xml")
            val x = text(file, "controls_command_action_one")
            val search = text(file, "controls_command_search")
            assertNotNull("${f.name}: X's name on one screen", x)
            assertNotNull("${f.name}: Search", search)
            assertNotEquals("${f.name}: both rows read the same", search, x)
            assertNotEquals("${f.name}: X's name is the two-screen one", text(file, "controls_command_action"), x)
        }
    }
}
