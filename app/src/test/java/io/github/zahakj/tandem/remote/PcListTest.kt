package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameFinder
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.PrivateOffline
import io.github.zahakj.tandem.data.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Looking through a shared folder: how much at once, what comes first, which pictures and which copies belong to a game. */
class PcListTest {
    private val platforms = FakePc.platforms
    private fun p(id: String): Platform = platforms.first { it.id == id }
    private fun b(n: Int) = ByteArray(n)

    // --- The look ----------------------------------------------------------------------------------------------------

    private val many = (1..12).flatMap { s -> listOf("snes/Set $s/Game $s.sfc" to b(s), "gb/Box $s/Some $s.gb" to b(s)) }.toMap() + mapOf(
        "switch/Dump/base/exefs/main" to b(5), "switch/Dump/base/romfs/a/1.bin" to b(50), "switch/Dump/base/romfs/b/2.bin" to b(60),
        "switch/Pack/Pack.nup" to b(9), "switch/Pack/0100ABCD12340000-work/log/x.log" to b(3), "nds/Late.nds" to b(4),
    )

    @Test fun aFewFoldersAtATimeInOneOrder() {
        val now = AtomicInteger(); val most = AtomicInteger()
        val serve = FakePc.folder(many)
        fun list(): RemoteListing {
            // The first folders below the top wait for each other, so that as many as may be are asked at once however slow the computer is.
            val together = CountDownLatch(FolderSource.AT_ONCE)
            return FakePc { a ->
                most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
                if (a.method == "PROPFIND" && Percent.decode(a.path)!!.trim('/').isNotEmpty()) { together.countDown(); together.await(2, TimeUnit.SECONDS) }
                Thread.sleep((3..15).random().toLong())
                serve(a).also { now.decrementAndGet() }
            }.use { FolderSource(it.wire()).list(null) {} }
        }
        val first = list()
        assertEquals(FolderSource.AT_ONCE, most.get())
        repeat(3) { val l = list(); assertEquals(first.files, l.files); assertEquals(first.folders.keys.toList(), l.folders.keys.toList()) }
        assertEquals(many.keys.filter { "-work/" !in it }.toSet(), first.files.map { it.path }.toSet())
    }

    @Test fun theGamesComeBeforeAnUnpackedGamesInsides() {
        FakePc(answer = FakePc.folder(many)).use { pc ->
            val parts = CopyOnWriteArrayList<RemoteListing>()
            val l = FolderSource(pc.wire()).list(null, { parts += it }) {}
            val part = parts.last()
            assertTrue(part.partial); assertFalse(l.partial)
            assertTrue(part.files.none { "romfs" in it.path })
            // In the order the PC was asked, not by what was asked when the part was told: the insides are asked meanwhile.
            val inside = pc.asked.filter { it.method == "PROPFIND" }.map { "romfs" in it.path }
            assertTrue(inside.any { it })
            assertEquals("the insides come last", inside.sorted(), inside)
            fun names(x: RemoteListing) = RemoteIndex(x).games(platforms).mapValues { (_, g) -> g.map { it.title }.toSet() }
            assertEquals("every game is there already", names(l), names(part))
            fun dump(x: RemoteListing) = RemoteIndex(x).games(platforms).getValue("switch").first { it.title == "Dump" }.remote!!.size
            assertEquals(-1L to 115L, dump(part) to dump(l))
            // The build folder gives its game its ID and is never opened.
            assertTrue(pc.asked.none { "-work/" in it.path })
            assertEquals("0100ABCD12340000", RemoteIndex(l).games(platforms).getValue("switch").first { it.title == "Pack" }.titleId)
            // Looked at again, a folder that didn't change isn't asked.
            val before = pc.asked.size
            assertTrue(FolderSource(pc.wire()).list(l) {}.sameAs(l))
            assertTrue(pc.asked.size - before < before)
        }
    }

    @Test(timeout = 10_000) fun aLookEndsWithTheFirstThingThatGoesWrong() {
        val serve = FakePc.folder(many)
        FakePc { a -> if ("Set 3" in Percent.decode(a.path)!!) FakePc.Say(500) else serve(a) }.use { pc ->
            assertEquals(SourceError.Kind.Server, assertThrows(SourceError::class.java) { FolderSource(pc.wire()).list(null) {} }.kind)
        }
        var n = 0
        FakePc(answer = serve).use { pc -> assertThrows(PrivateOffline::class.java) { FolderSource(pc.wire(gate = { if (++n > 9) throw PrivateOffline() })).list(null) {} } }
        FakePc(answer = serve).use { pc -> assertThrows(SourceError::class.java) { FolderSource(pc.wire()).list(null) { throw SourceError(SourceError.Kind.Gone) } } }
    }

    @Test fun datesAreReadAsTheyAreWritten() {
        assertEquals(java.time.Instant.parse("2026-12-01T10:00:00Z").toEpochMilli(), FolderSource.date("Tue, 01 Dec 2026 10:00:00 GMT"))
        assertEquals(FolderSource.date("Tue, 01 Dec 2026 10:00:00 GMT"), FolderSource.date("Tue, 1 Dec 2026 10:00:00 GMT"))
        assertEquals(0L, FolderSource.date("yesterday"))
        assertEquals(0L, FolderSource.date("Tue, 41 Dec 2026 10:00:00 GMT"))
    }

    // --- The PC and nobody else ----------------------------------------------------------------------------------------

    /** Another machine got the PC's address: it is asked what it is, and never handed the password. */
    @Test fun thePasswordWaitsForThePcItself() {
        val auth = Wire.basic("tandem", "secret")
        fun wire(pc: FakePc) = Wire(Address.parse("127.0.0.1:${pc.port}"), auth, gate = {}, known = Greeting.SHARE)
        for (say in listOf<(FakePc.Ask) -> FakePc.Say>(
            { FakePc.Say(200, "hello".toByteArray()) }, { FakePc.Say(401, headers = mapOf("WWW-Authenticate" to "Basic realm=\"router\"")) }, { FakePc.Say(404) }, { FakePc.Say(200, raw = "SSH-2.0-x\r\n".toByteArray()) },
        )) FakePc(answer = say).use { other ->
            assertEquals(SourceError.Kind.NotIt, assertThrows(SourceError::class.java) { FolderSource(wire(other)).check() }.kind)
            assertTrue(other.asked.isNotEmpty() && other.asked.all { it.method == "OPTIONS" && "authorization" !in it.headers })
        }
        // The PC, before and after an update of its program.
        for (tells in listOf(false, true)) FakePc(answer = FakePc.folder(many, auth, tells)).use { pc ->
            assertEquals(Greeting.SHARE, wire(pc).greeting())
            FolderSource(wire(pc)).list(null) {}
            assertTrue("asked once a connection", pc.asked.count { it.method == "OPTIONS" } <= FolderSource.AT_ONCE * 12)
        }
    }

    // --- Pictures ------------------------------------------------------------------------------------------------------

    @Test fun picturesAreFoundWherePeopleKeepThem() {
        val xml = """<?xml version="1.0"?><gameList><game><path>./Listed.sfc</path><image>./art/shot.png</image><thumbnail>./art/listed.jpg</thumbnail></game>
            <game><path>./Bad.sfc</path><image>../../secret.png</image></game><game><path>./Gone.sfc</path><image>./art/gone.png</image></game></gameList>"""
        val files = mapOf(
            "switch/Own/Own.nup" to b(9), "switch/Own/Own.png" to b(8), "switch/Loose_[0100ABCD12340000].nup" to b(9), "switch/Two/Two.nup" to b(9), "switch/Two/cover.jpg" to b(8),
            "gba/A Game.gba" to b(9), "downloaded_media/gba/covers/A Game.png" to b(8), "downloaded_media/gba/fanart/A Game.jpg" to b(8),
            "gba/B Game.gba" to b(9), "gba/media/box2dfront/b game.PNG" to b(8), "gba/C Game.gba" to b(9), "gba/images/C Game-image.webp" to b(8), "gba/D Game.gba" to b(9), "gba/images/D Game.txt" to b(8),
            "snes/Listed.sfc" to b(9), "snes/Bad.sfc" to b(9), "snes/Gone.sfc" to b(9), "snes/art/listed.jpg" to b(8), "snes/art/shot.png" to b(8), "snes/gamelist.xml" to xml.toByteArray(), "secret.png" to b(8),
            "switch/Dump/base/exefs/main" to b(9), "switch/Dump.png" to b(8),
        )
        FakePc(answer = FakePc.folder(files)).use { pc ->
            val s = FolderSource(pc.wire()); val i = RemoteIndex(s.list(null) {})
            var read = 0
            val art = PcPictures(i) { f -> read++; s.open(f).use { it.stream.readBytes() } }
            val games = i.games(platforms).values.flatten().associateBy { it.title }
            fun of(t: String, k: MediaKind = MediaKind.Box) = art.of(games.getValue(t).remote!!, k)?.path
            assertEquals("switch/Own/Own.png", of("Own"))
            assertEquals("switch/Two/cover.jpg", of("Two"))
            assertEquals("downloaded_media/gba/covers/A Game.png", of("A Game"))
            assertEquals("downloaded_media/gba/fanart/A Game.jpg", of("A Game", MediaKind.Hero))
            assertEquals("gba/media/box2dfront/b game.PNG", of("B Game"))
            assertEquals("gba/images/C Game-image.webp", of("C Game"))
            assertNull(of("D Game"))
            assertEquals("switch/Dump.png", of("Dump"))
            assertNull(of("Loose"))
            assertEquals("snes/art/listed.jpg", of("Listed"))
            assertEquals("snes/art/shot.png", of("Listed", MediaKind.Hero))
            assertNull("a list can't name a file outside its folder", of("Bad"))
            assertNull(of("Gone"))
            assertEquals("a gamelist is read once", 1, read)
        }
    }

    // --- Copies --------------------------------------------------------------------------------------------------------

    private fun here(id: String, vararg names: String, ids: Map<String, String> = emptyMap()) = PlatformLibrary(
        p(id), names.map { Game(p(id), File("/sdcard/ROMs/$id/$it"), GameFinder.cleanTitle(it.substringBeforeLast('.')), null, titleId = ids[it]) }, ArtIndex(p(id).artIds, true, emptyList(), File("/sdcard/ROMs")),
    )
    private fun there(vararg paths: Pair<String, Int>) = FakePc(answer = FakePc.folder(paths.associate { it.first to b(it.second) })).use { RemoteIndex(FolderSource(it.wire()).list(null) {}).games(platforms) }

    @Test fun theSameGameUnderAnotherNameIsNoSecondCopy() {
        val pc = there("switch/Some_Game_[0100ABCD12340000].nup" to 3, "switch/Other/Other.nup" to 4, "switch/Third_[0100000000020000].nup" to 5, "gba/Pokemon - Red.gba" to 6, "gba/Kart (Europe).gba" to 7, "gba/Kart (Japan).gba" to 8, "gba/Kart (USA) (Demo).gba" to 9)
        assertEquals(setOf("Some Game", "Other", "Third"), pc.getValue("switch").map { it.title }.toSet())
        val libs = listOf(
            here("switch", "Renamed.nsp", "Third.nsp", "Other.nsp", ids = mapOf("Renamed.nsp" to "0100ABCD12340000", "Third.nsp" to "0100000000099000")),
            here("gba", "Pokémon Red (USA).gba", "Kart (USA, Europe).gba"),
        )
        assertEquals(
            mapOf(
                "switch/Some_Game_[0100ABCD12340000].nup" to "switch/Renamed.nsp", "switch/Other/Other.nup" to "switch/Other.nsp",
                "gba/Pokemon - Red.gba" to "gba/Pokémon Red (USA).gba", "gba/Kart (Europe).gba" to "gba/Kart (USA, Europe).gba",
            ),
            Twins.of(libs, pc),
        )
    }

    @Test fun oneFileInTwoPlacesOfThePcShowsOnce() {
        val l = there("switch/Some_Game_[0100ABCD12340000].nup" to 30, "switch/Some Game/Some Game.nup" to 30, "switch/Next/Next.nup" to 30, "switch/Next_[0100ABCD12350000].nup" to 31).getValue("switch")
        assertEquals(listOf("Next", "Next", "Some Game"), Twins.once(l).map { it.title }.sorted())
        assertEquals("switch/Some Game/Some Game.nup", Twins.once(l).first { it.title == "Some Game" }.remote!!.path)
    }

    @Test fun aNameReadsAsPeopleWriteIt() {
        assertEquals("Some Game", GameFinder.cleanTitle("Some_Game_[0100ABCD12340000]"))
        assertEquals("Mario Kart 7", GameFinder.cleanTitle("Mario Kart 7 (USA) (En,Fr,Es)"))
        assertEquals("snake_case demo", GameFinder.cleanTitle("snake_case demo"))
    }
}
