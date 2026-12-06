package io.github.zahakj.tandem.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PS4 games get their details like any other: every text source knows the system, and title ids match. */
class Ps4ScrapeTest {
    @Test fun everyTextSourceKnowsThePs4() {
        assertEquals(60, ScrapeSystems.screenScraper(listOf("ps4")))
        assertEquals("Sony Playstation 4", ScrapeSystems.launchBox(listOf("ps4")))
        assertEquals(48, ScrapeSystems.igdb(listOf("ps4")))
    }

    @Test fun aShortcutsTitleIdIsItsSerial() {
        assertEquals("CUSA04943", ScrapeSystems.serial("[ps4_title_id] CUSA04943"))
        assertEquals("CUSA03173", ScrapeSystems.serial("[ps4_title_id]   cusa03173  "))
        assertEquals("PCSA00011", ScrapeSystems.serial("[vita_game_id] PCSA00011"))
        assertEquals("BLUS-30001", ScrapeSystems.serial("BLUS-30001"))
    }

    @Test fun aFileNamedByItsTitleIdHasThatSerial() {
        assertEquals("CUSA04943", ScrapeSystems.serial("CUSA04943"))
    }

    @Test fun namesAndOtherIdsAreNoSerial() {
        assertNull(ScrapeSystems.serial("Gravity Rush 2"))
        assertNull(ScrapeSystems.serial("Bloodborne"))
        assertNull(ScrapeSystems.serial("[steam] 1594838860"))
        assertNull(ScrapeSystems.serial("0100F2C0115B6000"))
        assertNull(ScrapeSystems.serial(""))
        assertNull(ScrapeSystems.serial(null))
    }

    @Test fun handPlacedArtDoesNotStopTheDetails() {
        val everyPicture = { _: MediaKind -> true }
        for (mode in ScrapeMode.entries) {
            val o = ScrapeOptions(kinds = setOf(MediaKind.Box, MediaKind.Hero, MediaKind.Logo), metadata = true, mode = mode, region = Region.US, languages = listOf("en"))
            val (kinds, types) = o.needs(GameMeta(), everyPicture)
            if (mode != ScrapeMode.Refresh) assertTrue("$mode fetched art it has", kinds.isEmpty())
            assertTrue("$mode skipped the description", MetaType.Description in types)
        }
    }

    @Test fun aSystemAddedSinceTheDownloadIsFetchedOnWifi() {
        val have = setOf("Sony Playstation Vita", "Nintendo Switch")
        val wanted = have + "Sony Playstation 4"
        assertEquals(setOf("Sony Playstation 4"), DetailsFill.platformsToAdd(wanted, have, emptySet(), offWifi = false, privateMode = false))
    }

    @Test fun nothingIsFetchedWhenTheIndexHasEverySystem() {
        val have = setOf("Sony Playstation 4", "Nintendo Switch")
        assertTrue(DetailsFill.platformsToAdd(setOf("Sony Playstation 4"), have, emptySet(), offWifi = false, privateMode = false).isEmpty())
    }

    @Test fun nothingIsFetchedOffWifiInPrivateModeOrTwice() {
        val wanted = setOf("Sony Playstation 4")
        assertTrue(DetailsFill.platformsToAdd(wanted, emptySet(), emptySet(), offWifi = true, privateMode = false).isEmpty())
        assertTrue(DetailsFill.platformsToAdd(wanted, emptySet(), emptySet(), offWifi = false, privateMode = true).isEmpty())
        assertTrue(DetailsFill.platformsToAdd(wanted, emptySet(), wanted, offWifi = false, privateMode = false).isEmpty())
    }
}
