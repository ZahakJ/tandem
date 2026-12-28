package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Tandem's own tiles an import left on the grid beside the bar go once; whatever a player put there stays. */
class ImportTwinsTest {
    private val taken = listOf("themes", "journal", "gallery", "settings", "notes", "stats").map { "tandem:$it" }.toSet()
    private val imported = listOf("tandem:themes", "tandem:journal", "tandem:gallery", "tandem:settings", "app:made.up")
    private val home = IconGridConfig(order = imported + listOf("s:gba", "", "s:snes"), added = imported)

    @Test fun theImportsTwinsGoAndTheRestCloseUp() {
        val now = BarTiles.withoutTwins(home, imported, taken)
        assertEquals(listOf("app:made.up", "s:gba", "", "s:snes"), now.order)
        assertEquals(listOf("app:made.up"), now.added)
    }

    @Test fun aTilePutThereByHandStays() {
        val c = home.copy(order = home.order + listOf("app:tandem:journal", "tandem:notes"), added = home.added + listOf("app:tandem:journal", "tandem:notes"))
        val now = BarTiles.withoutTwins(c, imported, taken)
        assertEquals(listOf("app:made.up", "app:tandem:journal", "tandem:notes"), now.added)
    }

    @Test fun oneInAFolderStaysInIt() {
        val c = home.copy(folders = listOf(HomeFolder(id = "folder:1", name = "Mine", items = listOf("tandem:gallery"))))
        val now = BarTiles.withoutTwins(c, imported, taken)
        assertEquals(listOf("tandem:gallery", "app:made.up"), now.added)
    }

    @Test fun onlyOnceSoOnePutBackStays() {
        val now = BarTiles.withoutTwins(home, imported, taken)
        val back = now.copy(added = now.added + "tandem:journal")
        assertSame(back, BarTiles.withoutTwins(back, imported, taken))
    }

    @Test fun withoutAnImportNothingGoes() = assertEquals(home.added, BarTiles.withoutTwins(home, emptyList(), taken).added)
}
