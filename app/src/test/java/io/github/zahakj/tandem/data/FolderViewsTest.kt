package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A folder's view: its own choice, or the games view setting; and what the file keeps of it. */
class FolderViewsTest {
    @Test fun aFolderWithoutAChoiceFollowsTheSetting() {
        for (v in listOf("grid", "list", "carousel", "shelf", "case")) assertEquals(v, FolderViews.shown(null, v))
    }

    @Test fun aFoldersOwnChoiceStays() {
        assertEquals("shelf", FolderViews.shown("shelf", "list"))
        assertEquals("grid", FolderViews.shown("grid", "list"))
        assertEquals("list", FolderViews.shown("list", "grid"))
    }

    @Test fun aViewFoldersDoNotHaveIsTheGrid() {
        assertEquals("grid", FolderViews.shown(null, "world"))
        assertEquals("list", FolderViews.shown("something", "list"))
    }

    @Test fun xGoesThroughEveryViewListIncluded() {
        val seen = ArrayList<String>()
        var v = FolderViews.GRID
        repeat(5) { seen += v; v = FolderViews.next(v) }
        assertEquals(setOf("grid", "list", "shelf", "case", "carousel"), seen.toSet())
        assertEquals("back at the start", FolderViews.GRID, v)
    }

    @Test fun anOlderFileKeepsItsChoices() {
        // As 0.14.14 wrote it: a view only where it was not the grid.
        val old = """{"version":3,"folders":[{"id":"a","name":"A","view":"shelf"},{"id":"b","name":"B"},{"id":"c","name":"C","view":"case"}]}"""
        val c = GridJson.decode(old)
        assertEquals(listOf("shelf", null, "case"), c.folders.map { it.view })
    }

    @Test fun aChoiceIsWrittenAndNoChoiceIsNot() {
        val c = GridJson.decode("""{"version":3,"folders":[{"id":"a","name":"A"},{"id":"b","name":"B"}]}""")
        val text = GridJson.encode(c.copy(folders = listOf(c.folders[0].copy(view = "grid"), c.folders[1])))
        val back = GridJson.decode(text)
        assertEquals("the grid, chosen, is kept apart from never chosen", listOf("grid", null), back.folders.map { it.view })
        assertTrue(text, "\"view\":\"grid\"" in text)
        assertFalse("no view is written for the folder without one: $text", Regex("\"id\":\"b\"[^}]*\"view\"").containsMatchIn(text))
        assertNull(back.folders[1].view)
    }
}
