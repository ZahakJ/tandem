package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.data.HandbookMd
import io.github.zahakj.tandem.data.HbBlock
import io.github.zahakj.tandem.data.HbPage
import io.github.zahakj.tandem.data.rowIds
import io.github.zahakj.tandem.data.rowOf
import io.github.zahakj.tandem.data.settingAnchor
import io.github.zahakj.tandem.data.settingBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Learn more (Y on a Settings row) lands on that row of Every setting (docs/guide/settings.md), found by the row's id
 * (SettingRow.en: SettingsPlan places rows by it), never by the words it shows, among its own page's rows.
 */
class LearnMoreTest {
    private fun file(path: String) = listOf(File(path), File("..", path)).first { it.exists() }

    private val page = HandbookMd.parse(file("docs/guide/settings.md").readText(), "settings")

    /** The seven pages' English names, as their tiles say them (values/strings*.xml), the way Learn more takes them. */
    private val names: Map<String, String> by lazy {
        val all = file("app/src/main/res/values").listFiles()!!.filter { it.name.startsWith("strings") }.joinToString("\n") { it.readText() }
        SettingsCategories.ids.associateWith { id ->
            Regex("""<string name="settings_page_$id">([^<]*)</string>""").find(all)!!.groupValues[1].replace("\\'", "'").replace("&amp;", "&")
        }
    }

    /** Settings page [id]'s place in Every setting: its page's English name and, for a short page, its title. */
    private fun place(id: String): Pair<String, String?> = SettingsPlan.sub(id)?.let { names.getValue(it.parent) to it.title } ?: (names.getValue(id) to null)

    /** A row Settings places: its page, its group's English name (its key's first part) and its id. */
    private data class Placed(val page: String, val group: String, val id: String)

    private val rows: List<Placed> = SettingsPlan.pages.flatMap { (pageId, groups) ->
        groups.flatMap { g ->
            g.main.filter { it.label != SettingsPlan.ALL }.map { pick ->
                Placed(pageId, g.title, if (pick.section == SettingsPlan.LINK) SettingsPlan.sub(pick.label)!!.title else pick.label)
            }
        }
    }.filter { it.id !in HandbookUi.Topics }.distinct()

    @Test fun everyPageAndShortPageHasItsPlace() {
        val missing = SettingsPlan.pages.keys.filter { id -> place(id).let { (p, s) -> page.settingBlocks(p, s) } == null }
        assertTrue("Every setting has no part or label for: $missing", missing.isEmpty())
    }

    @Test fun everySettingsRowsLearnMoreLandsOnItsRow() {
        val lost = rows.filter { r ->
            val (p, s) = place(r.page)
            val anchor = page.settingAnchor(r.id, p, s, r.group)
            val at = anchor?.let { page.rowOf(it) }
            // On its row, and that row among its own page's (or short page's) rows.
            at == null || at.first !in page.settingBlocks(p, s)!!
        }
        assertTrue("Learn more finds no row among its own page's for: ${lost.joinToString { "${it.page} › ${it.group} › ${it.id}" }}", lost.isEmpty())
    }

    @Test fun twoRowsWithOneIdAreToldApartByTheirGroup() {
        val unclear = rows.filter { r ->
            val (p, s) = place(r.page)
            val want = HandbookMd.fold(r.id)
            val found = page.rowIds(page.settingBlocks(p, s)!!).filter { want in it.ids }
            found.size > 1 && found.count { it.group?.startsWith(HandbookMd.fold(r.group)) == true } != 1
        }
        assertEquals(emptyList<Placed>(), unclear)
    }

    /** Every translation of Every setting (docs/i18n/<language>/guide/settings.md), by language. */
    private val translations: Map<String, HbPage> by lazy {
        val i18n = file("docs/i18n")
        i18n.listFiles().orEmpty().mapNotNull { d -> File(d, "guide/settings.md").takeIf { it.isFile }?.let { d.name to HandbookMd.parse(it.readText(), "settings", d.name, "docs/i18n/${d.name}/guide") } }.toMap()
    }

    @Test fun everyTranslationsLearnMoreLandsOnTheSameRow() {
        // Learn more finds the row on the English page; a translation shows the row in the same place, with the same note.
        val lost = ArrayList<String>()
        for ((lang, tr) in translations) for (r in rows) {
            val (p, s) = place(r.page)
            val anchor = page.settingAnchor(r.id, p, s, r.group) ?: continue
            val en = page.rowOf(anchor)!!
            val at = tr.rowOf(tr.localAnchor(anchor, page))
            val same = at == en && (tr.blocks[en.first] as HbBlock.Table).ids.getOrNull(en.second) == (page.blocks[en.first] as HbBlock.Table).ids.getOrNull(en.second)
            if (!same) lost += "$lang: ${r.page} › ${r.group} › ${r.id}"
        }
        // And the rows Every setting doesn't list land on their own page's heading.
        for (lang in file("docs/i18n").listFiles().orEmpty().filter { File(it, "guide").isDirectory }.map { it.name }) for ((id, link) in HandbookUi.Topics) {
            val anchor = link.anchor ?: continue
            val en = HandbookMd.parse(file("docs/guide/${link.slug}.md").readText(), link.slug)
            val f = file("docs/i18n/$lang/guide").resolve("${link.slug}.md").takeIf { it.isFile } ?: continue
            if (HandbookMd.parse(f.readText(), link.slug, lang, "docs/i18n/$lang/guide").let { it.localAnchor(anchor, en) !in it.ids }) lost += "$lang: $id (${link.slug}#$anchor)"
        }
        assertTrue("Learn more lands elsewhere in a translation for: ${lost.joinToString()}", lost.isEmpty())
    }

    @Test fun aRowsNoteTakesThePlaceOfItsWords() {
        val p = HandbookMd.parse(
            "# T\n\n## Home\n\n| Setting | Default |\n| --- | --- |\n| Continue card <!-- row: Continue ribbon --> | On |\n| Grid shape › | |\n\n" +
                "**Home › Grid shape** (icon grid)\n\n| Setting | Default |\n| --- | --- |\n| Continue card | Off |\n\n## Other\n\n| Setting | Default |\n| --- | --- |\n| Continue ribbon | On |\n",
            "settings",
        )
        val first = p.blocks.indexOfFirst { it is HbBlock.Table }
        val second = p.blocks.withIndex().filter { it.value is HbBlock.Table }[1].index
        assertEquals(first to 0, p.rowOf(p.settingAnchor("Continue ribbon", "Home")!!))
        assertEquals(second to 0, p.rowOf(p.settingAnchor("Continue card", "Home", "Grid shape")!!))
        assertEquals(first to 1, p.rowOf(p.settingAnchor("Grid shape", "Home")!!))
        // The note is never shown.
        assertEquals("Continue card", HandbookMd.plain((p.blocks[first] as HbBlock.Table).rows[0][0]))
        // Another page's part is never searched: no row there, its heading.
        assertEquals("other", p.settingAnchor("Continue card", "Other"))
        assertNotNull(p.rowOf(p.settingAnchor("Continue ribbon", "Other")!!))
    }
}
