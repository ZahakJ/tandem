package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Files says "Deleted" only when all of it is gone ([deleteAll]). Temporary files only. */
class FilesDeleteTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun folder(): File = File(tmp.root, "snes").apply {
        File(this, "in").mkdirs()
        for (n in listOf("a.sfc", "b.sfc", "in/c.sfc")) File(this, n).writeText("x")
    }

    @Test fun allOfAFolder() {
        val f = folder()
        assertEquals(Gone.All, deleteAll(f)); assertFalse(f.exists())
    }

    @Test fun oneFile() {
        val f = File(folder(), "a.sfc")
        assertEquals(Gone.All, deleteAll(f)); assertFalse(f.exists())
    }

    /** One file deep inside stays: so do the folders it is in, and everything else goes. */
    @Test fun partOfAFolder() {
        val f = folder()
        assertEquals(Gone.Part, deleteAll(f) { it.name != "c.sfc" && it.delete() })
        assertTrue(File(f, "in/c.sfc").exists())
        assertFalse(File(f, "a.sfc").exists()); assertFalse(File(f, "b.sfc").exists())
    }

    @Test fun nothing() {
        val f = folder()
        assertEquals(Gone.Nothing, deleteAll(f) { false })
        assertEquals(Gone.Nothing, deleteAll(File(f, "a.sfc")) { false })
        assertTrue(File(f, "a.sfc").exists())
    }

    /** Gone by itself meanwhile: there is nothing left to complain about. */
    @Test fun alreadyGone() = assertEquals(Gone.All, deleteAll(File(tmp.root, "none")))
}
