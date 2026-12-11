package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Handbook's Markdown → model (HandbookDoc.kt): what each construct of the guide becomes, links and anchors as
 * the website makes them, keys, tables, folds and right-to-left pages; then every real page of docs/guide, checked
 * the way scripts/build-docs.mjs checks the website (every link to a page or heading lands, every picture is there).
 */
class HandbookDocTest {
    private val pages = setOf("controls", "settings", "monitor", "themes")

    private fun page(md: String, slug: String = "controls", lang: String = "en") = HandbookMd.parse(md, slug, lang, "docs/guide", pages)

    private fun texts(inls: List<Inl>) = inls.filterIsInstance<Inl.Text>()

    @Test fun titleAndLedeComeOffTheTop() {
        val p = page("# Controller reference\n\nEvery button on every screen.\n\n## Home\n\nText.")
        assertEquals("Controller reference", p.title)
        assertEquals("Every button on every screen.", HandbookMd.plain(p.lede))
        assertTrue(p.blocks.first() is HbBlock.Heading)
    }

    @Test fun frontMatterSummaryWins() {
        val p = page("---\ntitle: Short\nsummary: \"A summary\"\n---\n# Long title\n\nFirst paragraph.\n")
        assertEquals("Short", p.title)
        assertEquals("A summary", HandbookMd.plain(p.lede))
    }

    @Test fun headingsGetGithubIdsAndTheContents() {
        val p = page("# T\n\nLede.\n\n## Look & feel\n\n### Wallpaper ›\n\n## Look & feel\n\n#### Deep\n")
        assertEquals(listOf("look--feel", "wallpaper-", "look--feel-1"), p.headings.map { it.id })
        assertEquals(listOf(2, 3, 2), p.headings.map { it.level })
        assertTrue("deep" in p.ids)
        assertEquals("Look & feel", p.heading("look--feel")?.text)
    }

    @Test fun linksStayInTheHandbookOrGoToTheWeb() {
        val p = page(
            "# T\n\nL.\n\nSee [Settings](settings.md#look--feel), [here](#home), [this](monitor.md), " +
                "[the reference](../SETTINGS.md#keys), [a site](https://example.org/x) and <https://github.com>.",
        )
        assertEquals(HbLink.Page("settings", "look--feel"), p.links[0])
        assertEquals(HbLink.Page("controls", "home"), p.links[1])
        assertEquals(HbLink.Page("monitor", null), p.links[2])
        assertEquals(HbLink.Web("${HandbookMd.REPO}/blob/main/docs/SETTINGS.md#keys"), p.links[3])
        assertEquals(HbLink.Web("https://example.org/x"), p.links[4])
        assertEquals(HbLink.Web("https://github.com"), p.links[5])
        val para = p.blocks[0] as HbBlock.Para
        val linked = texts(para.text).filter { it.link >= 0 }.map { it.text to it.link }
        assertEquals(listOf("Settings" to 0, "here" to 1, "this" to 2, "the reference" to 3, "a site" to 4, "https://github.com" to 5), linked)
    }

    @Test fun aLinkToAPageNotInTheHandbookGoesToGithub() {
        val p = page("# T\n\nL.\n\n[Building](building.md)")
        assertEquals(HbLink.Web("${HandbookMd.REPO}/blob/main/docs/guide/building.md"), p.links[0])
    }

    @Test fun keysBecomeButtonsEverywhere() {
        val p = page("# T\n\nL.\n\nPress <kbd>A</kbd>, :btn[L1] or **hold <kbd>Start</kbd>**; [<kbd>◀</kbd> back](#x).")
        val para = (p.blocks[0] as HbBlock.Para).text
        val keys = para.filterIsInstance<Inl.Key>()
        assertEquals(listOf("A", "L1", "Start", "◀"), keys.map { it.name })
        assertEquals(0, keys.last().link)
        // The bold around a key styles the words beside it.
        assertTrue(texts(para).any { it.text.contains("hold") && it.style and HbStyle.BOLD != 0 })
    }

    @Test fun inlineStyles() {
        val para = (page("# T\n\nL.\n\n**bold** *it* _it2_ ~~gone~~ `code *not it*` snake_case_name").blocks[0] as HbBlock.Para).text
        fun styleOf(word: String) = texts(para).first { it.text.contains(word) }.style
        assertEquals(HbStyle.BOLD, styleOf("bold"))
        assertEquals(HbStyle.ITALIC, styleOf("it2"))
        assertEquals(HbStyle.ITALIC, styleOf("it"))
        assertEquals(HbStyle.STRIKE, styleOf("gone"))
        assertEquals(HbStyle.CODE, styleOf("code *not it*"))
        assertEquals(0, styleOf("snake_case_name"))
    }

    @Test fun escapesAndBreaks() {
        val para = (page("# T\n\nL.\n\nA \\*star\\* and a\\\nbreak").blocks[0] as HbBlock.Para).text
        assertEquals("A *star* and a break", HandbookMd.plain(para))
        assertTrue(para.contains(Inl.Break))
    }

    @Test fun tables() {
        val p = page(
            "# T\n\nL.\n\n| Group | Setting | Default | What it does |\n| --- | :---: | ---: | :--- |\n" +
                "| Colour | Accent colour | the theme's | Your colour, `a|b` and <kbd>A</kbd>. |\n| Colour | Pipe \\| here |\n",
        )
        val t = p.blocks[0] as HbBlock.Table
        assertEquals(listOf("Group", "Setting", "Default", "What it does"), t.head.map { HandbookMd.plain(it) })
        assertEquals(listOf(0, 1, 2, -1), t.align)
        assertEquals(2, t.rows.size)
        assertEquals("Your colour, a|b and A.", HandbookMd.plain(t.rows[0][3]))
        assertTrue(t.rows[0][3].any { it is Inl.Key })
        assertEquals("Pipe | here", HandbookMd.plain(t.rows[1][1]))
        // A short row is filled out to the header's width.
        assertEquals(4, t.rows[1].size)
    }

    @Test fun aSettingsRowIsFoundByItsName() {
        val p = page(
            "# T\n\nL.\n\n| Setting | Default | What it does |\n| --- | --- | --- |\n| Top screen, Bottom screen | x | y |\n| **Wallpaper ›** | | z |\n\n" +
                "| Group | Setting | Default | What it does |\n| --- | --- | --- | --- |\n| Colour | Accent colour | a | b |\n",
            slug = "settings",
        )
        assertEquals(0 to 0, p.findRow("Bottom screen"))
        assertEquals(0 to 1, p.findRow("Wallpaper"))
        assertEquals(1 to 0, p.findRow("accent colour"))
        assertNull(p.findRow("Colour"))
        assertNull(p.findRow("Nothing like it"))
    }

    @Test fun callouts() {
        val p = page("# T\n\nL.\n\n> [!WARNING]\n> Back up first.\n\n> **Tip:** Hold it.\n\n> Just a quote.")
        assertEquals("warning", (p.blocks[0] as HbBlock.Callout).kind)
        val tip = p.blocks[1] as HbBlock.Callout
        assertEquals("tip", tip.kind)
        assertEquals("Hold it.", HandbookMd.plain(tip.blocks))
        assertTrue(p.blocks[2] is HbBlock.Quote)
    }

    @Test fun listsNestAndTick() {
        val p = page("# T\n\nL.\n\n- one\n  - inner\n- [x] done\n- [ ] not yet\n\n3. three\n4. four\n")
        val ul = p.blocks[0] as HbBlock.Items
        assertFalse(ul.ordered)
        assertEquals(3, ul.items.size)
        assertTrue(ul.items[0].blocks.any { it is HbBlock.Items })
        assertEquals(true, ul.items[1].task)
        assertEquals(false, ul.items[2].task)
        val ol = p.blocks[1] as HbBlock.Items
        assertTrue(ol.ordered)
        assertEquals(3, ol.start)
    }

    @Test fun picturesBecomeShotsWithTheirAsset() {
        val p = page(
            "# T\n\nL.\n\n![The home](../../site/assets/screenshots/guide/home.webp \"The home screen\") ![Below](../../site/assets/screenshots/home-bottom.webp)\n\n" +
                "Text with ![inline](https://example.org/a.png) a picture.",
        )
        val shots = p.blocks[0] as HbBlock.Shots
        assertEquals(listOf("handbook/img/guide/home.webp", "handbook/img/home-bottom.webp"), shots.images.map { it.asset })
        assertEquals("The home screen", shots.images[0].caption)
        assertEquals("The home", shots.images[0].alt)
        assertTrue(p.blocks[1] is HbBlock.Para)
        assertNull((p.blocks[2] as HbBlock.Shots).images[0].asset)
    }

    @Test fun foldsHoldMarkdownAndTheirHeadings() {
        val p = page("# T\n\nL.\n\n<details>\n<summary>More about <kbd>Y</kbd></summary>\n\n### Inside\n\nBody **text**.\n\n</details>\n\nAfter.")
        val fold = p.blocks[0] as HbBlock.Fold
        assertEquals("More about Y", HandbookMd.plain(fold.summary))
        assertTrue(fold.blocks.first() is HbBlock.Heading)
        assertTrue("inside" in p.ids)
        assertTrue(p.blocks[1] is HbBlock.Para)
    }

    @Test fun codeAndCommentsAndRules() {
        val p = page("# T\n\nL.\n\n<!-- A note for editors -->\n\n```sh\nadb install -r x.apk\n```\n\n---\n\n    indented\n")
        assertEquals(HbBlock.Code("adb install -r x.apk", "sh"), p.blocks[0])
        assertEquals(HbBlock.Rule, p.blocks[1])
        assertEquals("indented", (p.blocks[2] as HbBlock.Code).text)
    }

    @Test fun rightToLeftPages() {
        val p = HandbookMd.parse("# الدليل\n\nكل شيء هنا.\n\n## ابدأ من هنا\n\nاضغط <kbd>A</kbd> ثم [الإعدادات](settings.md#look--feel).", "handbook", "ar", "docs/i18n/ar/guide", pages)
        assertTrue(p.rtl)
        assertEquals("ابدأ-من-هنا", p.headings.single().id)
        // A translated page's link to a page lands on the same page in the handbook.
        assertEquals(HbLink.Page("settings", "look--feel"), p.links.single())
        assertFalse(page("# T\n\nL.").rtl)
    }

    @Test fun theIndexIsTheReadmesTables() {
        val readme = "# Guide\n\nIntro.\n\n## Start\n\n| Page | What |\n| --- | --- |\n| [Every setting](settings.md) | Every row |\n| [Reference](../SETTINGS.md) | Not a page |\n\n## Playing\n\n| Page | What |\n| --- | --- |\n| [Controls](controls.md) | Buttons |\n"
        val idx = HandbookMd.index(readme, pages)
        assertEquals(listOf("Start", "Playing"), idx.map { it.title })
        assertEquals(listOf("settings"), idx[0].entries.map { it.slug })
        assertEquals("Every row", idx[0].entries[0].summary)
    }

    @Test fun searchFindsHeadingsAndWords() {
        val a = page("# Controller reference\n\nButtons.\n\n## Settings\n\nL1 and R1 flip pages.\n\n## Home\n\nThe café is open.", "controls")
        val b = page("# Every setting\n\nRows.\n\n## Controls\n\nSwap A and B.", "settings")
        val s = HbSearch(listOf(a, b))
        val flip = s.find("flip")
        assertEquals("settings", flip.first().entry.anchor)
        assertTrue(flip.first().marks.isNotEmpty())
        assertEquals("controls", s.find("CAFE").single().entry.page.slug)
        assertEquals("controls", s.find("controls").first().entry.anchor)
        assertTrue(s.find("nothing here at all").isEmpty())
    }

    // --- The real guide -------------------------------------------------------------------------------------------------

    private val root: File = listOf(File(".."), File(".")).first { File(it, "docs/guide/README.md").isFile }

    @Test fun everyGuidePageReadsAndEveryLinkLands() {
        val dir = File(root, "docs/guide")
        val files = dir.listFiles().orEmpty().filter { it.name.endsWith(".md") && it.name != "README.md" }
        val slugs = files.map { it.name.removeSuffix(".md") }.toSet()
        val parsed = files.associate { f -> f.name.removeSuffix(".md") to HandbookMd.parse(f.readText(), f.name.removeSuffix(".md"), "en", "docs/guide", slugs) }
        val problems = ArrayList<String>()
        for ((slug, p) in parsed) {
            assertTrue("$slug has no title", p.title.isNotBlank())
            for (l in p.links) if (l is HbLink.Page) {
                val target = parsed[l.slug]
                if (target == null) problems += "$slug → ${l.slug}: no such page"
                else if (l.anchor != null && l.anchor !in target.ids && !Regex("-\\d+$").containsMatchIn(l.anchor)) problems += "$slug → ${l.slug}#${l.anchor}: no such heading"
            }
            fun pictures(bs: List<HbBlock>): List<HbImage> = bs.flatMap { b ->
                when (b) {
                    is HbBlock.Shots -> b.images
                    is HbBlock.Fold -> pictures(b.blocks)
                    is HbBlock.Items -> b.items.flatMap { pictures(it.blocks) }
                    is HbBlock.Callout -> pictures(b.blocks)
                    is HbBlock.Quote -> pictures(b.blocks)
                    else -> emptyList()
                }
            }
            for (im in pictures(p.blocks)) {
                val asset = im.asset ?: continue
                if (!File(root, "site/assets/screenshots/" + asset.removePrefix("handbook/img/")).isFile) problems += "$slug shows $asset, which isn't there"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        val index = HandbookMd.index(File(dir, "README.md").readText(), slugs)
        assertTrue(index.size >= 4)
        // Every page is somewhere in the index.
        val listed = index.flatMap { s -> s.entries.map { it.slug } }.toSet()
        assertEquals(slugs - listed, emptySet<String>())
        // Learn more: a settings row the guide lists is found.
        assertNotNull(parsed["settings"]!!.findRow("Accent colour"))
        assertNotNull(parsed["settings"]!!.findRow("Swap A and B"))
    }

    @Test fun everySettingHasTheCompanionsRows() {
        val src = java.io.File("../docs/guide/settings.md").takeIf { it.isFile } ?: java.io.File("docs/guide/settings.md")
        val p = HandbookMd.parse(src.readText(), "settings")
        for (row in listOf("Capture notice", "Companion apps", "Middle button opens", "Voice in clips")) {
            org.junit.Assert.assertNotNull(row, p.findRow(row))
        }
    }

    // --- Pictures taken in a page's language ----------------------------------------------------------------------------

    @Test fun aTranslatedPageShowsItsOwnPictureWhereThereIsOne() {
        val there = setOf("handbook/img/ar/guide/console.webp")
        assertEquals("handbook/img/ar/guide/console.webp", HandbookMd.localPicture("handbook/img/guide/console.webp", "ar") { it in there })
        assertEquals("handbook/img/guide/library.webp", HandbookMd.localPicture("handbook/img/guide/library.webp", "ar") { it in there })
        assertEquals("handbook/img/guide/console.webp", HandbookMd.localPicture("handbook/img/guide/console.webp", "en") { true })
        assertEquals("handbook/img/guide/console.webp", HandbookMd.localPicture("handbook/img/guide/console.webp", "fr") { it in there })
        // A translated page keeps the English page's path (from docs/guide); only what is shown changes.
        val md = "# الدليل\n\n![الواجهة](../../site/assets/screenshots/guide/console.webp) ![المكتبة](../../site/assets/screenshots/guide/library.webp)"
        val p = HandbookMd.parse(md, "controls", "ar", "docs/i18n/ar/guide", pages) { HandbookMd.localPicture(it, "ar") { a -> a in there } }
        val shown = p.blocks.filterIsInstance<HbBlock.Shots>().single().images.map { it.asset }
        assertEquals(listOf("handbook/img/ar/guide/console.webp", "handbook/img/guide/library.webp"), shown)
    }

    /** A WebP's width × height from its header (VP8, VP8L or VP8X). */
    private fun webpSize(f: File): Pair<Int, Int> {
        val b = f.readBytes()
        fun u(i: Int) = b[i].toInt() and 0xff
        return when (String(b, 12, 4, Charsets.US_ASCII)) {
            "VP8X" -> (1 + (u(24) or (u(25) shl 8) or (u(26) shl 16))) to (1 + (u(27) or (u(28) shl 8) or (u(29) shl 16)))
            "VP8 " -> ((u(26) or (u(27) shl 8)) and 0x3fff) to ((u(28) or (u(29) shl 8)) and 0x3fff)
            "VP8L" -> { val v = u(21) or (u(22) shl 8) or (u(23) shl 16) or (u(24) shl 24); (1 + (v and 0x3fff)) to (1 + ((v shr 14) and 0x3fff)) }
            else -> 0 to 0
        }
    }

    @Test fun everyLocalPictureStandsInForAnEnglishOneOfTheSameSize() {
        val shots = File(root, "site/assets/screenshots")
        val langs = File(root, "docs/i18n").listFiles().orEmpty().filter { File(it, "guide").isDirectory }.map { it.name }
        val problems = ArrayList<String>()
        for (lang in langs) {
            val dir = File(shots, lang).takeIf { it.isDirectory } ?: continue
            dir.walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(dir).invariantSeparatorsPath
                val en = File(shots, rel)
                when {
                    !f.name.endsWith(".webp") -> problems += "$lang/$rel: not a WebP"
                    !en.isFile -> problems += "$lang/$rel: no English $rel for it to stand in for"
                    webpSize(f) != webpSize(en) -> problems += "$lang/$rel is ${webpSize(f)}, the English one ${webpSize(en)}"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
