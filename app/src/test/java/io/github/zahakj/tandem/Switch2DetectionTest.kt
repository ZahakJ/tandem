package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which Switch games are Switch 2 games: only those whose title ID starts 04, from the game's own ID, a [04…] tag in
 * its file's name, or Peanuts Native's row for it. Rows as Peanuts' ctl/library.json lists them (made-up titles).
 */
class Switch2DetectionTest {
    private val sd = "/storage/emulated/0/ROMs/switch"
    private fun row(id: String, name: String) = PeanutsNative.Entry(id, name, "ready", false)

    // Both Peanuts apps list Switch games packed as .nup; Native+ lists the Switch 2 ones too.
    private val official = mapOf(
        "$sd/Moss Valley/Moss Valley.nup" to row("0100AAAA00000000", "Moss Valley"),
        "$sd/LANTERN ROAD/LANTERN ROAD.nup" to row("0100FFFF55550000", "LANTERN ROAD"),
    )
    private val plus = mapOf(
        "$sd/LANTERN ROAD/LANTERN ROAD.nup" to row("0100FFFF55550000", "LANTERN ROAD"),
        "$sd/Sky Relay/Sky Relay.nup" to row("0400AA0011220000", "Sky Relay"),
        "$sd/Kite Raiders" to row("0400380020056000", "Kite Raiders"),
    )
    private val libs = mapOf(PeanutsNative.PKG to official, PeanutsNative.PLUS to plus)

    private fun two(path: String, title: String, id: String? = null, l: Map<String, Map<String, PeanutsNative.Entry>> = libs) =
        NupFiles.isSwitch2("switch", id, path, title, l)

    @Test fun switchDumpsAreSwitch() {
        assertFalse(two("$sd/Puddle Patrol [0100ABCD12340000][v0].nsp", "Puddle Patrol"))
        assertFalse(two("$sd/Tide Pool [0100ABCD12340800][v65536].xci", "Tide Pool"))
        // Dumps without IDs: Switch, Peanuts read or not.
        assertFalse(two("$sd/Celery Quest.nsp", "Celery Quest"))
        assertFalse(two("$sd/Celery Quest.xci", "Celery Quest", l = emptyMap()))
    }

    @Test fun switchGamesPackedByPeanutsAreSwitch() {
        // A .nup is no sign of Switch 2: Switch games are packed too, in either app.
        assertFalse(two("$sd/LANTERN ROAD/LANTERN ROAD.nup", "LANTERN ROAD"))
        assertFalse(two("$sd/Moss Valley/Moss Valley.nup", "Moss Valley", id = "0100AAAA00000000"))
        // The dump beside its package, found through the package's row.
        assertFalse(two("$sd/Moss Valley.nsp", "Moss Valley"))
        assertFalse(two("$sd/Lantern Road.nsp", "Lantern Road"))
    }

    @Test fun switch2GamesBy04() {
        assertTrue(two("$sd/Sky Relay/Sky Relay.nup", "Sky Relay", id = "0400AA0011220000"))
        assertTrue(two("$sd/Sky Relay/Sky Relay.nup", "Sky Relay"))
        assertTrue(two("$sd/Comet Rally [0400BB0022330000].xci", "Comet Rally", l = emptyMap()))
        assertTrue(two("$sd/Kite Raiders", "Kite Raiders"))
        assertTrue(two("/sdcard/ROMs/switch/Kite Raiders", "Kite Raiders"))
    }

    @Test fun theGamesOwnIdBeatsTheLibrary() {
        // A Switch game Peanuts happens to list under a Switch 2 game's name stays a Switch game when it has its own ID.
        assertFalse(two("$sd/Sky Relay [0100CCCC00000000].nsp", "Sky Relay"))
        assertFalse(two("$sd/Sky Relay/Sky Relay.nup", "Sky Relay", id = "0100CCCC00000000"))
    }

    @Test fun aFileRowBeatsANameRow() {
        // Native+ lists a Switch 2 game named like the Switch game the official app lists by its file: the file wins.
        val official = mapOf("$sd/Echo Shore/Echo Shore.nup" to row("0100DDDD00000000", "Echo Shore"))
        val plus = mapOf("$sd/Echo Shore 2/Echo Shore 2.nup" to row("0400DDDD00000000", "Echo Shore"))
        assertFalse(two("$sd/Echo Shore.nsp", "Echo Shore", l = mapOf(PeanutsNative.PLUS to plus, PeanutsNative.PKG to official)))
    }

    @Test fun otherSystemsAreNever() {
        assertFalse(NupFiles.isSwitch2("n3ds", "0400AA0011220000", "$sd/x.3ds", "x", libs))
    }

    @Test fun titleKeysMatchArtNamedByTitle() {
        assertEquals("the legend of kites ocarina of wind", ArtIndex.titleKey("The Legend of Kites: Ocarina of Wind"))
        assertEquals("fire emblem three houses", ArtIndex.titleKey("Fire Emblem: Three Houses"))
    }
}
