package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrapeLanguagesTest {
    private val texts = listOf("ja" to "日本", "en" to "English", "pt" to "Português", "de" to "Deutsch")

    private fun pick(vararg langs: String) = ScrapeLanguages.pick(texts, langs.toList(), { it.first }, { it.second })

    @Test fun `the user's pick wins over the device and English`() {
        assertEquals(listOf("ja", "pt", "en"), ScrapeLanguages.chain("ja", "pt"))
        assertEquals("日本", pick("ja", "pt", "en"))
    }

    @Test fun `the device language is first when the user picked none`() {
        assertEquals(listOf("pt", "en"), ScrapeLanguages.chain("", "pt"))
    }

    @Test fun `a device language the list lacks is skipped`() {
        assertEquals(listOf("en"), ScrapeLanguages.chain("", "ar"))
    }

    @Test fun `English is not asked twice`() {
        assertEquals(listOf("en"), ScrapeLanguages.chain("en", "en"))
        assertEquals(listOf("en", "fr"), ScrapeLanguages.chain("en", "fr"))
    }

    @Test fun `English is the fallback when the first languages have no text`() {
        assertEquals("English", pick("fr", "en"))
    }

    @Test fun `no text in the chain gives nothing, not another language`() {
        assertNull(ScrapeLanguages.pick(texts, listOf("fr", "en"), { it.first }, { if (it.first == "en") " " else it.second }))
        assertNull(ScrapeLanguages.pick(listOf("de" to "Deutsch"), listOf("fr", "en"), { it.first }, { it.second }))
    }
}
