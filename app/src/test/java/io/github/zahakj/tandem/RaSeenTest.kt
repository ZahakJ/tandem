package io.github.zahakj.tandem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The line about the last game played, kept for that game alone (RaSeen.kt). The people and games here are made up. */
class RaSeenTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun profile(line: String, game: Int = 7, at: String = "2026-12-20 18:30:00") =
        RaList.parseProfile("""{"User":"Somebody","UserPic":"/p.png","MemberSince":"2020-01-01 00:00:00","RichPresenceMsg":"$line","RichPresenceMsgDate":"$at","LastGameID":$game,"TotalPoints":12}""", "m")!!

    @Test fun aLineForItsGame() {
        val (id, line) = RaSeen.of(profile("In the Lower Harbour, 3 lamps lit"))!!
        assertEquals(7, id)
        assertEquals("In the Lower Harbour, 3 lamps lit", line.text)
        assertEquals(1797791400000L, line.at)
        assertNull("only that it was played", RaSeen.of(profile("Playing Coral Quest")))
        assertNull(RaSeen.of(profile("")))
        assertNull("no game said", RaSeen.of(profile("In the harbour", game = 0)))
        assertEquals("no date said", 0L, RaSeen.of(profile("In the harbour", at = ""))!!.second.at)
    }

    @Test fun eachGameKeepsItsLast() {
        val d = tmp.root
        assertTrue(RaSeen.read(d).isEmpty())
        RaSeen.keep(d, profile("At the pier"))
        RaSeen.keep(d, profile("On the roof", game = 9))
        RaSeen.keep(d, profile("In the lighthouse"))
        RaSeen.keep(d, profile("Playing Coral Quest"))
        assertEquals(mapOf("9" to "On the roof", "7" to "In the lighthouse"), RaSeen.read(d).mapValues { it.value.text })
        repeat(320) { RaSeen.keep(d, profile("Room $it", game = 100 + it)) }
        assertEquals(300, RaSeen.read(d).size)
        RaSeen.forget(d)
        RaSeen.keep(d, profile("Late answer")) { false }
        assertTrue("an answer after signing out is not kept", RaSeen.read(d).isEmpty())
        File(d, "ra/seen.json").writeText("not json")
        assertTrue(RaSeen.read(d).isEmpty())
    }
}
