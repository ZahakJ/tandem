package io.github.zahakj.tandem.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The file and folder in a game's details (GameWhere.kt). */
class GameWhereTest {
    private val sd = "/storage/emulated/0"

    @Test fun aFileAndItsFolder() {
        assertEquals(GameWhere("Star Drift (USA).nds", "ROMs/nds/Hacks"), GameWhere.here("$sd/ROMs/nds/Hacks/Star Drift (USA).nds", sd))
        assertEquals(GameWhere("Star Drift.nds", "1234-ABCD/Games/nds"), GameWhere.here("/storage/1234-ABCD/Games/nds/Star Drift.nds", sd))
    }

    @Test fun aGameThatIsAFolderOrSeveralFiles() {
        assertEquals(GameWhere("Star Drift/", "ROMs/ps3"), GameWhere.here("$sd/ROMs/ps3/Star Drift", sd, whole = true))
        assertEquals(GameWhere("Star Drift.m3u", "ROMs/psx", 3), GameWhere.here("$sd/ROMs/psx/Star Drift.m3u", sd, discs = 3))
        assertEquals("no discs listed is one file", 1, GameWhere.here("$sd/ROMs/psx/Star Drift.chd", sd, discs = 0).discs)
    }

    @Test fun aGameOnThePc() {
        assertEquals(GameWhere("Star Drift.iso", "ps2/Racing", onPc = true), GameWhere.pc("ps2/Racing/Star Drift.iso"))
        assertEquals(GameWhere("Star Drift/", "ps3", onPc = true), GameWhere.pc("/ps3/Star Drift/", whole = true))
        assertEquals(GameWhere("Star Drift.iso", null, onPc = true), GameWhere.pc("Star Drift.iso"))
    }

    @Test fun longNamesKeepBothEnds() {
        val name = "Star Drift - The Very Long Way Home (Europe) (Hack by Somebody v1.2).nds"
        assertEquals(name, MiddleCut.of(name) { true })
        for (room in 8..name.length) {
            val s = MiddleCut.of(name) { it.length <= room }
            assertTrue("$room: $s", s.length <= room)
            if (room < name.length) { assertTrue(s, '…' in s); assertTrue(s, name.startsWith(s.substringBefore('…'))); assertTrue(s, name.endsWith(s.substringAfter('…'))) }
        }
        assertTrue(MiddleCut.of(name) { it.length <= 30 }.endsWith("v1.2).nds"))
        // Even no room at all ends.
        assertEquals("…", MiddleCut.of(name) { false })
    }

    @Test fun aPairIsNeverCutInTwo() {
        val name = "\uD83C\uDF19".repeat(12)
        for (room in 1..24) {
            val s = MiddleCut.of(name) { it.length <= room }
            s.forEachIndexed { i, c ->
                if (c.isHighSurrogate()) assertTrue("$room", s.getOrNull(i + 1)?.isLowSurrogate() == true)
                if (c.isLowSurrogate()) assertTrue("$room", s.getOrNull(i - 1)?.isHighSurrogate() == true)
            }
        }
    }
}
