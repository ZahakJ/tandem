package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which copied text is offered as which source's key (KeyShapes.kt). */
class KeyShapesTest {
    private val sgdb = "feedc0de00000000000000000000abcd"
    private val twitchId = "gp762nuuoqcoxypju8c569th9wz7q5"
    private val twitchSecret = "41vpdji4e9gif29md0ouet6fktd2g1"
    private val ellipsis = Char(0x2026)

    @Test fun oneLineTakesTheFirstFilledLineWithoutWhatACopyBringsAlong() {
        val zwsp = Char(0x200B); val bom = Char(0xFEFF); val nbsp = Char(0x00A0)
        assertEquals(sgdb, KeyShapes.oneLine("  $sgdb \n"))
        assertEquals(sgdb, KeyShapes.oneLine("$zwsp$sgdb$bom$nbsp"))
        assertNull(KeyShapes.oneLine(" \n\t"))
        assertNull(KeyShapes.oneLine(null))
        // A password keeps its quotes and inner spaces; a key loses the quotes around it.
        assertEquals("pa ss\"", KeyShapes.oneLine("\n\n pa ss\" \nsomething else"))
        assertEquals(sgdb, KeyShapes.keyText("\n\"$sgdb\"\n"))
        assertEquals(sgdb, KeyShapes.keyText("${Char(0x201C)}$sgdb${Char(0x201D)}"))
        assertNull(KeyShapes.keyText("\"\""))
    }

    @Test fun steamGridDbKeysAre32HexDigits() {
        assertTrue(KeyShapes.looksLikeSgdbKey(sgdb))
        assertTrue(KeyShapes.looksLikeSgdbKey(sgdb.uppercase()))
        assertFalse(KeyShapes.looksLikeSgdbKey(sgdb.dropLast(1)))
        assertFalse(KeyShapes.looksLikeSgdbKey(sgdb + "0"))
        assertFalse(KeyShapes.looksLikeSgdbKey(sgdb.replaceFirst('b', 'g')))
        assertFalse(KeyShapes.looksLikeSgdbKey("https://www.steamgriddb.com/profile/preferences/api"))
    }

    @Test fun twitchKeysAre30LettersAndDigits() {
        assertTrue(KeyShapes.looksLikeTwitchKey(twitchId))
        assertTrue(KeyShapes.looksLikeTwitchKey(twitchSecret))
        assertFalse(KeyShapes.looksLikeTwitchKey(twitchId.dropLast(1)))
        assertFalse(KeyShapes.looksLikeTwitchKey(sgdb))
        assertFalse(KeyShapes.looksLikeTwitchKey("gp762nuuoqcoxypju8c569th9wz7q-"))
    }

    @Test fun aCopiedKeyGoesToItsSourcesField() {
        assertEquals("key", KeyShapes.fieldFor(ScrapeSource.SteamGridDb, " $sgdb\n", mapOf("key" to "")))
        // A Twitch key isn't SteamGridDB's, nor the other way round.
        assertNull(KeyShapes.fieldFor(ScrapeSource.SteamGridDb, twitchId, mapOf("key" to "")))
        assertNull(KeyShapes.fieldFor(ScrapeSource.Igdb, sgdb, mapOf("id" to "", "secret" to "")))
        // Sources without a recognisable key never get the offer.
        assertNull(KeyShapes.fieldFor(ScrapeSource.ScreenScraper, sgdb, mapOf("devid" to "", "devpw" to "")))
        assertNull(KeyShapes.fieldFor(ScrapeSource.LaunchBox, sgdb, emptyMap()))
        assertNull(KeyShapes.fieldFor(ScrapeSource.SteamGridDb, null, mapOf("key" to "")))
    }

    @Test fun twitchsIdAndSecretFillInOrder() {
        assertEquals("id", KeyShapes.fieldFor(ScrapeSource.Igdb, twitchId, mapOf("id" to "", "secret" to "")))
        assertEquals("secret", KeyShapes.fieldFor(ScrapeSource.Igdb, twitchSecret, mapOf("id" to twitchId, "secret" to "")))
        // The id just used isn't offered again for the secret.
        assertNull(KeyShapes.fieldFor(ScrapeSource.Igdb, twitchId, mapOf("id" to twitchId, "secret" to "")))
        // Both in: nothing left to fill.
        assertNull(KeyShapes.fieldFor(ScrapeSource.Igdb, "a".repeat(30), mapOf("id" to twitchId, "secret" to twitchSecret)))
    }

    @Test fun aSavedKeyIsntOfferedAgain() {
        assertNull(KeyShapes.fieldFor(ScrapeSource.SteamGridDb, sgdb, mapOf("key" to sgdb)))
        // A different key copied over a saved one is offered (a new key replaces the old).
        assertEquals("key", KeyShapes.fieldFor(ScrapeSource.SteamGridDb, sgdb, mapOf("key" to "0".repeat(32))))
    }

    @Test fun previewShowsOnlyThreeCharacters() {
        assertEquals("fee$ellipsis", KeyShapes.preview(sgdb))
        assertEquals("ab$ellipsis", KeyShapes.preview("ab"))
    }
}
