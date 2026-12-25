package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** A folder on a PC as Tandem's own systems and games, and blended into the library (FolderSource, RemoteIndex, Plan, Blend). */
class PcLibraryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val platforms = FakePc.platforms
    private fun p(id: String): Platform = platforms.first { it.id == id }
    private fun bytes(n: Int) = ByteArray(n) { (it * 7).toByte() }
    private val cue = "FILE \"Racer (Track 1).bin\" BINARY\n  TRACK 01 MODE2/2352\nFILE \"Racer (Track 2).bin\" BINARY\n"

    private val files = mapOf(
        "GameBoy/Tobu Tobu Girl.gb" to bytes(3000), "snes/Test Rom.sfc" to bytes(500), "snes/readme.txt" to bytes(5),
        "psx/Racer/Racer.cue" to cue.toByteArray(), "psx/Racer/Racer (Track 1).bin" to bytes(900), "psx/Racer/Racer (Track 2).bin" to bytes(100),
        "psx/Quest (Disc 1).chd" to bytes(40), "psx/Quest (Disc 2).chd" to bytes(41), "psp/Packed.zip" to bytes(60),
    )

    private fun listing(m: Map<String, ByteArray> = files): RemoteListing = FakePc(answer = FakePc.folder(m)).use { FolderSource(it.wire()).list(null) {} }

    @Test fun aFolderBecomesSystemsAndGames() {
        val games = RemoteIndex(listing()).games(platforms)
        assertEquals(listOf("Tobu Tobu Girl"), games.getValue("gb").map { it.title })
        assertEquals(listOf("Test Rom"), games.getValue("snes").map { it.title })
        val psx = games.getValue("psx")
        assertEquals(setOf("Racer", "Quest"), psx.map { it.title }.toSet())
        val racer = psx.first { it.title == "Racer" }.remote!!
        assertEquals(1000L + cue.length, racer.size)
        val quest = psx.first { it.title == "Quest" }
        assertEquals(2, quest.discs.size)
        assertEquals(81L, quest.remote!!.size)
        assertTrue(games.getValue("psp").single().remote!!.unpack)
    }

    @Test fun wrongPasswordAndOtherPagesSayWhat() {
        FakePc(answer = FakePc.folder(files, auth = Wire.basic("tandem", "right"))).use { pc ->
            assertEquals(SourceError.Kind.Denied, assertThrows(SourceError::class.java) { FolderSource(pc.wire(Wire.basic("tandem", "wrong"))).check() }.kind)
            assertNotNull(FolderSource(pc.wire(Wire.basic("tandem", "right"))).check())
        }
        FakePc { FakePc.Say(200, "<html>".toByteArray()) }.use { pc -> assertEquals(SourceError.Kind.NotIt, assertThrows(SourceError::class.java) { FolderSource(pc.wire()).check() }.kind) }
    }

    @Test fun aListCannotNameAnythingOutsideItsFolder() {
        fun xml(vararg href: String) = ("""<?xml version="1.0"?><multistatus xmlns="DAV:">""" + href.joinToString("") { "<response><href>$it</href><propstat><prop><getcontentlength>5</getcontentlength></prop></propstat></response>" } + "</multistatus>").toByteArray()
        val evil = xml("/gb/", "/gb/ok.gb", "/other/x.gb", "/gb/../../etc/passwd", "/gb/a/b.gb", "/gb/%2e%2e", "/gb/%2Fetc", "/gb/..%2f..%2fetc%2fpasswd", "http://elsewhere/gb/far.gb")
        val root = xml("/", "/gb/").let { String(it).replace("<getcontentlength>5</getcontentlength></prop></propstat></response></multistatus>", "<resourcetype><collection/></resourcetype></prop></propstat></response></multistatus>").toByteArray() }
        val l = FakePc { a -> FakePc.Say(207, if (a.path == "/") root else evil) }.use { FolderSource(it.wire()).list(null) {} }
        assertEquals(listOf("gb/ok.gb"), l.files.map { it.path } - "gb/far.gb")
        assertThrows(SourceError::class.java) { FolderSource.entries("<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY a \"b\">]><multistatus xmlns=\"DAV:\"/>".toByteArray(), "/") }
        // Names this device can't keep are counted, not listed.
        val bad = listing(mapOf("gb/a:b.gb" to bytes(3), "gb/con.gb" to bytes(3), "gb/fine.gb" to bytes(3)))
        assertEquals(listOf("gb/fine.gb"), bad.files.map { it.path })
        assertEquals(2, bad.skipped)
    }

    @Test fun plansTakeEveryTrackAndTheGameLast() {
        FakePc(answer = FakePc.folder(files)).use { pc ->
            val s = FolderSource(pc.wire())
            val i = RemoteIndex(s.list(null) {})
            val g = i.games(platforms).getValue("psx")
            val racer = Plans.make(s, i, g.first { it.title == "Racer" }.remote!!)
            assertEquals(listOf("Racer/Racer (Track 1).bin", "Racer/Racer (Track 2).bin", "Racer/Racer.cue"), racer.map { it.to })
            val quest = g.first { it.title == "Quest" }
            assertEquals(setOf("Quest (Disc 1).chd", "Quest (Disc 2).chd"), Plans.make(s, i, quest.remote!!, quest.discs.map { it.path.removePrefix(RemoteIndex.ROOT.path + "/") }).map { it.to }.toSet())
        }
    }

    @Test fun aSheetCannotReachOutsideItsFolder() {
        val m = mapOf("psx/G/G.cue" to "FILE \"../../gb/secret.gb\" BINARY\nFILE \"/etc/passwd\" BINARY\nFILE \"G.bin\" BINARY".toByteArray(), "psx/G/G.bin" to bytes(9), "gb/secret.gb" to bytes(9))
        FakePc(answer = FakePc.folder(m)).use { pc ->
            val s = FolderSource(pc.wire()); val i = RemoteIndex(s.list(null) {})
            assertEquals(listOf("G/G.bin", "G/G.cue"), Plans.make(s, i, i.games(platforms).getValue("psx").first().remote!!).map { it.to })
        }
    }

    @Test fun theListIsKeptForItsOwnPcOnly() {
        val l = listing().let { RemoteListing(it.files, it.folders, it.playlists, mapOf("gb" to RemoteDetails("1", "T", "S", listOf("Puzzle"), "D", null, 2017, "1", 0.8f, "/assets/a.png")), 3, mapOf("snes/Test Rom.sfc" to 99L)) }
        val f = File(tmp.root, "list.bin")
        RemoteIndex(l).save(f, "folder|a|u", 42)
        val back = RemoteIndex.load(f, "folder|a|u")!!
        assertEquals(42, back.at)
        assertTrue(back.index.listing.sameAs(l))
        assertEquals(l.added, back.index.listing.added)
        assertNull(RemoteIndex.load(f, "folder|b|u"))
        f.writeBytes(f.readBytes().copyOf(50))
        assertNull(RemoteIndex.load(f, "folder|a|u"))
    }

    // --- Blending ----------------------------------------------------------------------------------------------------

    private fun art(p: Platform) = ArtIndex(p.artIds, true, emptyList(), File("/sdcard/ROMs"))
    private fun local(id: String, name: String) = Game(p(id), File("/sdcard/ROMs/$id/$name"), name.substringBeforeLast('.'), null)
    private val blendList = listOf(p("gb"), p("snes"), p("psx"))

    @Test fun nothingOnThePcChangesNothing() {
        val libs = listOf(PlatformLibrary(p("gb"), listOf(local("gb", "A.gb")), art(p("gb"))))
        assertSame(libs, Blend.libraries(libs, blendList, emptyMap(), emptyMap(), Show.All, ::art))
    }

    @Test fun aGameOnBothShowsOnceAsTheOneHere() {
        val pc = RemoteIndex(listing()).games(platforms)
        val libs = listOf(PlatformLibrary(p("gb"), listOf(local("gb", "Tobu Tobu Girl.gb"), local("gb", "Mine.gb")), art(p("gb"))))
        fun blend(show: Show, same: Map<String, String> = emptyMap()) = Blend.libraries(libs, blendList, pc, same, show, ::art).associate { l -> l.platform.id to l.games }
        val all = blend(Show.All)
        assertEquals(listOf(null, null), all.getValue("gb").map { it.remote })
        assertEquals(setOf("gb", "snes", "psx"), all.keys)
        assertTrue(all.getValue("snes").all { it.remote != null })
        assertSame(libs, Blend.libraries(libs, blendList, pc, emptyMap(), Show.Device, ::art))
        assertEquals(listOf("Tobu Tobu Girl"), blend(Show.Pc).getValue("gb").map { it.title })
    }

    @Test fun onlyWhatIsKnownToBeTheSameIsListedOnce() {
        val pc = RemoteIndex(listing()).games(platforms)
        val libs = listOf(PlatformLibrary(p("snes"), listOf(local("snes", "Test Rom.smc")), art(p("snes"))))
        fun n(same: Map<String, String>) = Blend.libraries(libs, blendList, pc, same, Show.All, ::art).first { it.platform.id == "snes" }.games.size
        assertEquals(2, n(emptyMap()))
        assertEquals(1, n(mapOf("snes/Test Rom.sfc" to libs[0].games[0].key)))
        assertFalse(pc.isEmpty())
    }
}
