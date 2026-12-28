package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every translated page of the guide (docs/i18n/<language>/guide, every language there is) keeps its English page's
 * shape: the same blocks in the same order, the same headings, tables with the same rows and row notes, the same links
 * and pictures. The Handbook leans on that: links, Learn more and the app's own jumps use the English page's ids, and
 * a translation is shown at the heading or row in the same place (HbPage.localAnchor).
 */
class HandbookTranslationTest {
    private val root: File = listOf(File(".."), File(".")).first { File(it, "docs/guide/README.md").isFile }
    private val guide = File(root, "docs/guide")
    private val slugs = guide.listFiles().orEmpty().filter { it.name.endsWith(".md") && it.name != "README.md" }.map { it.name.removeSuffix(".md") }.toSet()
    private val english = slugs.associateWith { HandbookMd.parse(File(guide, "$it.md").readText(), it, "en", "docs/guide", slugs) }

    /** Every language folder's translated pages: language → slug → page. */
    private val translated: Map<String, Map<String, HbPage>> =
        File(root, "docs/i18n").listFiles().orEmpty().filter { File(it, "guide").isDirectory }.sortedBy { it.name }.associate { dir ->
            val lang = dir.name
            lang to File(dir, "guide").listFiles().orEmpty().filter { it.name.endsWith(".md") && it.name != "README.md" }.associate { f ->
                val slug = f.name.removeSuffix(".md")
                slug to HandbookMd.parse(f.readText(), slug, lang, "docs/i18n/$lang/guide", slugs)
            }
        }

    /** A block's shape: its kind and what is inside it, never its words. */
    private fun shape(b: HbBlock): String = when (b) {
        is HbBlock.Heading -> "h${b.level}"
        is HbBlock.Para -> "p"
        is HbBlock.Items -> (if (b.ordered) "ol" else "ul") + b.items.joinToString(",", "[", "]") { shape(it.blocks) }
        is HbBlock.Quote -> "quote" + shape(b.blocks)
        is HbBlock.Callout -> b.kind + shape(b.blocks)
        is HbBlock.Code -> "code"
        is HbBlock.Table -> "table ${b.head.size}×${b.rows.size}"
        is HbBlock.Shots -> "pictures ${b.images.size}"
        is HbBlock.Fold -> "fold" + shape(b.blocks)
        HbBlock.Rule -> "rule"
    }

    private fun shape(bs: List<HbBlock>): String = bs.joinToString(" ", "(", ")") { shape(it) }

    private fun pictures(bs: List<HbBlock>): List<String?> = bs.flatMap { b ->
        when (b) {
            is HbBlock.Shots -> b.images.map { it.asset }
            is HbBlock.Fold -> pictures(b.blocks)
            is HbBlock.Items -> b.items.flatMap { pictures(it.blocks) }
            is HbBlock.Callout -> pictures(b.blocks)
            is HbBlock.Quote -> pictures(b.blocks)
            else -> emptyList()
        }
    }

    /** Where [en] and [tr] differ in shape, in words; empty when they don't. */
    private fun mismatches(en: HbPage, tr: HbPage): List<String> {
        val out = ArrayList<String>()
        // The English heading a block is under, to say where.
        fun where(i: Int): String = (i downTo 0).firstNotNullOfOrNull { (en.blocks.getOrNull(it) as? HbBlock.Heading)?.let { h -> "under \"${HandbookMd.plain(h.text)}\"" } } ?: "at the top"
        val n = minOf(en.blocks.size, tr.blocks.size)
        val first = (0 until n).firstOrNull { shape(en.blocks[it]) != shape(tr.blocks[it]) }
        if (first != null) out += "block $first (${where(first)}): English ${shape(en.blocks[first])}, translated ${shape(tr.blocks[first])}"
        else if (en.blocks.size != tr.blocks.size) out += "${en.blocks.size} blocks in English, ${tr.blocks.size} translated (from ${where(n)})"
        if (en.ids.size != tr.ids.size) out += "${en.ids.size} headings in English, ${tr.ids.size} translated"
        for (i in 0 until n) {
            val a = en.blocks[i] as? HbBlock.Table ?: continue
            val b = tr.blocks[i] as? HbBlock.Table ?: continue
            for (r in a.rows.indices) if (a.ids.getOrElse(r) { emptyList() } != b.ids.getOrElse(r) { emptyList() }) out += "block $i (${where(i)}), row ${r + 1}: its <!-- row: … --> note differs"
        }
        if (en.links != tr.links) {
            val at = en.links.indices.firstOrNull { en.links[it] != tr.links.getOrNull(it) } ?: en.links.size
            out += "links differ from link ${at + 1}: English ${en.links.getOrNull(at)}, translated ${tr.links.getOrNull(at)}"
        }
        if (pictures(en.blocks) != pictures(tr.blocks)) out += "pictures differ: English ${pictures(en.blocks)}, translated ${pictures(tr.blocks)}"
        return out
    }

    @Test fun everyTranslatedPageKeepsItsEnglishPagesShape() {
        val problems = ArrayList<String>()
        for ((lang, pages) in translated) for ((slug, tr) in pages) {
            val en = english[slug]
            if (en == null) { problems += "$lang/$slug: no English page of that name"; continue }
            mismatches(en, tr).forEach { problems += "$lang/$slug: $it" }
        }
        assertTrue("Translated pages that don't keep their English page's shape:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** On GitHub a picture is looked for from the page's own folder, so its path has to lead to a file from there, in every language. */
    @Test fun everyPicturesPathLeadsToAFile() {
        val pages = (listOf(File(root, "docs"), guide) + File(root, "docs/i18n").listFiles().orEmpty().map { File(it, "guide") })
            .flatMap { it.listFiles().orEmpty().toList() }.filter { it.name.endsWith(".md") } + File(root, "README.md")
        val picture = Regex("""!\[[^\]]*]\(([^)\s]+)|<img[^>]*\ssrc="([^"]+)"""")
        // An example written as code is no picture.
        val code = Regex("(?s)```.*?```|`[^`\n]*`")
        var seen = 0
        val problems = pages.flatMap { page ->
            picture.findAll(page.readText().replace(code, "")).map { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
                .filterNot { it.startsWith("http") || it.startsWith("data:") }.onEach { seen++ }
                .filterNot { File(page.parentFile, it).isFile }.map { "${page.relativeTo(root)}: $it" }.toList()
        }
        assertTrue("no pictures found, so nothing was looked at", seen > 100)
        assertTrue("${problems.size} pictures whose path leads to no file:\n" + problems.take(40).joinToString("\n"), problems.isEmpty())
    }

    @Test fun everyLinkInATranslationLands() {
        val problems = ArrayList<String>()
        for ((lang, pages) in translated) for ((slug, tr) in pages) for (l in tr.links) {
            if (l !is HbLink.Page) continue
            val en = english[l.slug]
            if (en == null) { problems += "$lang/$slug → ${l.slug}: no such page"; continue }
            val anchor = l.anchor ?: continue
            if (anchor !in en.ids) continue // HandbookDocTest checks the English pages' links.
            val target = pages[l.slug] ?: en
            if (target !== en && target.localAnchor(anchor, en) !in target.ids) problems += "$lang/$slug → ${l.slug}#$anchor: no such heading in the translation"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun aTranslatedReadmeNamesTheSameSections() {
        val en = HandbookMd.index(File(guide, "README.md").readText(), slugs)
        val problems = ArrayList<String>()
        for (lang in translated.keys) {
            val f = File(root, "docs/i18n/$lang/guide/README.md").takeIf { it.isFile } ?: continue
            val tr = HandbookMd.index(f.readText(), slugs, "docs/i18n/$lang/guide")
            if (tr.size != en.size) problems += "$lang/README: ${tr.size} sections, English has ${en.size}"
            tr.forEachIndexed { i, s ->
                val mine = en.getOrNull(i)?.entries?.map { it.slug }.orEmpty()
                val stray = s.entries.map { it.slug } - mine.toSet()
                if (stray.isNotEmpty()) problems += "$lang/README: section ${i + 1} (${s.title}) lists $stray, which the English one has elsewhere"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** A card on the Handbook's home has two lines for what a page is about, under a title that takes two. */
    @Test fun whatAPageIsAboutFitsItsCard() {
        val readmes = mapOf("en" to File(guide, "README.md")) + translated.keys.associateWith { File(root, "docs/i18n/$it/guide/README.md") }
        val long = readmes.filterValues { it.isFile }.flatMap { (lang, f) ->
            // A Japanese or Chinese character is as wide as two letters.
            fun width(s: String) = s.sumOf { c -> if (c.code >= 0x2E80) 2L else 1L }
            HandbookMd.index(f.readText(), slugs).flatMap { it.entries }.filter { it.summary.isBlank() || width(it.summary) > 46 }.map { "$lang/${it.slug}: ${it.summary}" }
        }
        assertTrue(long.joinToString("\n"), long.isEmpty())
    }

    @Test fun brazilianPortugueseReadsItsOwnFolder() {
        assertEquals("pt-BR", Handbook.langFor(java.util.Locale.forLanguageTag("pt-BR")))
    }

    /** Languages whose whole Handbook is translated: every page and the index, nothing shown in English. */
    private val whole = listOf("fr", "es")

    @Test fun aWholeTranslationHasEveryPageAndItsIndexNamesThemAsTheyAre() {
        val problems = ArrayList<String>()
        for (lang in whole) {
            val pages = translated[lang].orEmpty()
            (slugs - pages.keys).forEach { problems += "$lang/$it: not translated" }
            val f = File(root, "docs/i18n/$lang/guide/README.md")
            if (!f.isFile) { problems += "$lang/README: not translated"; continue }
            // The index names each page by its own title (or its start, as "Switch games" does), so the Handbook's home
            // and the page say the same.
            for (e in HandbookMd.index(f.readText(), slugs, "docs/i18n/$lang/guide").flatMap { it.entries }) {
                val title = pages[e.slug]?.title ?: continue
                if (!title.startsWith(e.title)) problems += "$lang/README names ${e.slug} \"${e.title}\", its page says \"$title\""
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun anEnglishIdLandsOnTheSameHeadingOrRowOfATranslation() {
        val en = HandbookMd.parse("# T\n\nLede.\n\n## One\n\n| Setting | Default |\n| --- | --- |\n| Accent color | On |\n\n## Two\n\n### One\n", "t")
        val tr = HandbookMd.parse("# T\n\n前書き。\n\n## ひとつ\n\n| 設定 | 初期値 |\n| --- | --- |\n| アクセントカラー | オン |\n\n## ふたつ\n\n### ひとつ\n", "t", "ja")
        assertEquals("ひとつ", tr.localAnchor("one", en))
        assertEquals("ふたつ", tr.localAnchor("two", en))
        assertEquals("ひとつ-1", tr.localAnchor("one-1", en))
        // Its own ids stay its own; an id neither has lands nowhere.
        assertEquals("ふたつ", tr.localAnchor("ふたつ", en))
        assertTrue(tr.localAnchor("three", en) !in tr.ids)
        // A row of Every setting, found on the English page, is the same row here.
        val row = en.settingAnchor("Accent color", "One")!!
        assertEquals(en.rowOf(row), tr.rowOf(tr.localAnchor(row, en)))
    }
}
