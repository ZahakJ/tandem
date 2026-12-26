package io.github.zahakj.tandem

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Shelved is a status and Archive deletes a game's files: no language may use one word for both. */
class ArchiveWordsTest {
    private val res: File = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }

    private fun word(folder: File, file: String, name: String): String =
        Regex("<string name=\"$name\"[^>]*>(.*?)</string>").find(File(folder, file).readText())!!.groupValues[1].lowercase()

    @Test fun shelvedIsNeverArchived() {
        val folders = res.listFiles { f -> File(f, "strings_archive.xml").isFile }!!
        assertTrue("every language is looked at", folders.size >= 7)
        for (f in folders) {
            val said = word(f, "strings_data.xml", "data_status_shelved") + " " + word(f, "strings_data.xml", "data_status_shelved_blurb")
            for (name in listOf("archive_yes", "archive_state")) {
                val root = word(f, "strings_archive.xml", name).take(5)
                assertFalse("${f.name}: Shelved says $root", root in said)
            }
        }
    }
}
