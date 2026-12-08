package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * The Brazilian Portuguese guide keeps the English pages' shape: links and Learn more find a place in a translation by
 * its position (HbPage.localAnchor, HbPage.settingAnchor).
 */
class HandbookTranslationTest {
    private fun file(path: String) = listOf(File(path), File("..", path)).first { it.exists() }
    private val english = file("docs/guide").listFiles()!!.filter { it.extension == "md" }.sortedBy { it.name }
    private val translated = File(file("docs/guide").parentFile, "i18n/pt-BR/guide")

    private fun shape(blocks: List<HbBlock>): String = blocks.joinToString(",") { b ->
        when (b) {
            is HbBlock.Heading -> "h${b.level}"
            is HbBlock.Para -> "p"
            is HbBlock.Items -> "l[" + b.items.joinToString("|") { shape(it.blocks) } + "]"
            is HbBlock.Quote -> "q[${shape(b.blocks)}]"
            is HbBlock.Callout -> "${b.kind}[${shape(b.blocks)}]"
            is HbBlock.Code -> "code"
            is HbBlock.Table -> "t${b.head.size}x${b.rows.size}"
            is HbBlock.Shots -> "s${b.images.size}"
            is HbBlock.Fold -> "f[${shape(b.blocks)}]"
            HbBlock.Rule -> "r"
        }
    }

    @Test fun brazilianPortugueseReadsItsOwnFolder() {
        assertEquals("pt-BR", Handbook.langFor(Locale.forLanguageTag("pt-BR")))
    }

    @Test fun everyPageIsTranslatedWithTheSameShapeAndLinks() {
        for (en in english) {
            val slug = en.nameWithoutExtension
            val pt = File(translated, en.name)
            assertEquals("missing ${en.name}", true, pt.exists())
            val a = HandbookMd.parse(en.readText(), slug)
            val b = HandbookMd.parse(pt.readText(), slug, "pt-BR", "docs/i18n/pt-BR/guide")
            assertEquals(en.name, shape(a.blocks), shape(b.blocks))
            assertEquals(en.name, a.ids.size, b.ids.size)
            assertEquals(en.name, a.links.size, b.links.size)
        }
    }

    @Test fun anEnglishAnchorLandsOnTheSameHeading() {
        val a = HandbookMd.parse("# T\n\n## One\n\ntext\n\n## Two\n", "x")
        val b = HandbookMd.parse("# T\n\n## Um\n\ntexto\n\n## Dois\n", "x", "pt-BR")
        assertEquals("dois", b.localAnchor("two", a))
        assertEquals("um", b.localAnchor("um", a))
        assertEquals("row:1:0", b.localAnchor("row:1:0", a))
    }
}
