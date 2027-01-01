package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tandem's own tiles an import left on the grid beside the bar go once ([OwnPlaces.tidy]); whatever a player put there stays. */
class ImportTwinsTest {
    private val imported = listOf("tandem:themes", "tandem:journal", "tandem:gallery", "tandem:settings", "app:made.up")
    private val home = IconGridConfig(order = imported + listOf("s:gba", "", "s:snes"), added = imported)

    private fun tidy(c: IconGridConfig, imported: List<String> = this.imported) =
        OwnPlaces.tidy(c, OwnPlaces.State(added = c.added, hidden = c.hidden, order = c.order), imported.toSet())

    @Test fun theImportsTwinsGoAndTheRestCloseUp() {
        val now = tidy(home)
        assertEquals(listOf("app:made.up", "s:gba", "", "s:snes"), now.order)
        assertEquals(listOf("app:made.up"), now.added)
    }

    @Test fun aTilePutThereByHandStays() {
        val c = home.copy(order = home.order + listOf("app:tandem:journal", "tandem:notes"), added = home.added + listOf("app:tandem:journal", "tandem:notes"))
        val now = tidy(c)
        assertEquals(listOf("app:made.up", "app:tandem:journal", "tandem:notes"), now.added)
        assertEquals(listOf("app:made.up", "s:gba", "", "s:snes", "app:tandem:journal", "tandem:notes"), now.order)
    }

    @Test fun oneInAFolderStaysInIt() {
        val c = home.copy(folders = listOf(HomeFolder(id = "folder:1", name = "Mine", items = listOf("tandem:gallery"))))
        val now = tidy(c)
        assertEquals(listOf("tandem:gallery", "app:made.up"), now.added)
        assertEquals(c.folders, now.folders)
    }

    @Test fun onlyOnceSoOnePutBackStays() {
        val now = tidy(home)
        val back = now.copy(added = now.added + "tandem:journal", order = now.order + "tandem:journal")
        assertEquals(back.order to back.added, tidy(back).let { it.order to it.added })
    }

    @Test fun withoutAnImportNothingGoes() {
        val now = tidy(home, emptyList())
        assertEquals(home.added, now.added)
        assertEquals(home.order, now.order)
    }
}
