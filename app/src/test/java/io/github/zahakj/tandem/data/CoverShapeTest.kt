package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.remote.FakePc
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Covers of one shape first, and the same cover on every device: what a source's bad moment may and may not change. */
class CoverShapeTest {
    private val lb = ScrapeSource.LaunchBox
    private val sgdb = ScrapeSource.SteamGridDb
    private val iidb = ScrapeSource.Iidb
    private lateinit var dir: File
    private val game = Game(Platform("gba", "gba", "gba", listOf("gba"), setOf("gba"), emptySet(), listOf("gba"), emptyList()), File("/ROMs/gba/Moon Hop.gba"), "Moon Hop", null)

    @Before fun setUp() { dir = Files.createTempDirectory("shape").toFile(); ScrapeMarks.init(dir) }
    @After fun tearDown() { dir.deleteRecursively() }

    @Test fun shapesTakeRealCovers() {
        assertTrue(CoverShape.Square.fits(1024, 1024))
        assertTrue(CoverShape.Square.fits(500, 512))
        assertFalse(CoverShape.Square.fits(600, 900))
        assertFalse(CoverShape.Square.fits(900, 800))
        for ((w, h) in listOf(600 to 900, 660 to 930, 342 to 482, 1530 to 2160, 584 to 1000)) assertTrue("$w x $h", CoverShape.Tall.fits(w, h))
        assertFalse(CoverShape.Tall.fits(512, 512))
        assertFalse(CoverShape.Tall.fits(920, 430))
        assertFalse("unknown", CoverShape.Square.fits(0, 0))
        assertTrue(CoverShape.Box.fits(920, 430))
    }

    /** Pictures are named by their size here: "a-600x900". */
    private fun size(p: String): Pair<Int, Int>? = p.substringAfterLast('-').split('x').map { it.toInt() }.let { it[0] to it[1] }

    private val opened = ArrayList<String>()
    private fun search(shape: CoverShape, offers: Map<ScrapeSource, List<RankedUrl>>, gone: Set<String> = emptySet()) = ShapeSearch(
        offers.keys.toList(), shape, offer = { offers.getValue(it) },
        open = { _, a -> opened += a.url; a.url.takeIf { it !in gone } }, sizeOf = ::size, save = { _, a, _ -> File(a.url) },
    )

    @Test fun theFirstSourceInThePlayersOrderWithTheShapeWins() = runBlocking {
        val s = search(CoverShape.Square, linkedMapOf(
            // A box of the asked region isn't square: it doesn't win here as it would with As the box.
            lb to listOf(RankedUrl("lb-us-600x900", 0)),
            sgdb to listOf(RankedUrl("sgdb-1024x1024", 3, width = 1024, height = 1024)),
            iidb to listOf(RankedUrl("iidb-512x512", 0)),
        ))
        assertEquals("sgdb-1024x1024", s.run()!!.art.url)
        assertEquals(setOf(lb, sgdb), s.asked)
    }

    @Test fun aPictureKnownToHaveAnotherShapeIsNotFetched() = runBlocking {
        val s = search(CoverShape.Tall, linkedMapOf(sgdb to listOf(RankedUrl("a-512x512", 0, width = 512, height = 512), RankedUrl("b-600x900", 0, width = 600, height = 900))))
        assertEquals("b-600x900", s.run()!!.art.url)
        assertEquals(listOf("b-600x900"), opened)
    }

    @Test fun noneOfTheShapeIsNoneButTheyWereOffered() = runBlocking {
        val s = search(CoverShape.Square, linkedMapOf(lb to (1..9).map { RankedUrl("p$it-600x900", 0) }))
        assertNull(s.run())
        assertTrue(s.offered)
        assertEquals(ShapeSearch.PER_SOURCE, opened.size)
    }

    @Test fun onePictureThatDoesNotDownloadPassesToTheNext() = runBlocking {
        val s = search(CoverShape.Square, linkedMapOf(iidb to listOf(RankedUrl("a-512x512", 0), RankedUrl("b-512x512", 0))), gone = setOf("a-512x512"))
        assertEquals("b-512x512", s.run()!!.art.url)
    }

    @Test fun theChooserShowsTheShapeFirstThenTheUnknown() {
        fun c(url: String, w: Int, h: Int, rank: Int?) = Candidate(MediaKind.Box, "x", url, url, rank = rank, width = w, height = h)
        val all = listOf(c("box-us", 600, 900, 0), c("who-knows", 0, 0, 0), c("square", 512, 512, null), c("square-us", 500, 500, 0))
        val chain = RegionChain.of(Region.US)
        assertEquals(listOf("square-us", "square", "who-knows", "box-us"), Candidate.ordered(all, chain, CoverShape.Square).map { it.url })
        assertEquals(listOf("box-us", "who-knows", "square-us", "square"), Candidate.ordered(all, chain).map { it.url })
    }

    @Test fun aSystemsOwnShapeBeatsTheOneForEverySystem() {
        val systems = SystemsData(mapOf("gba" to SystemConfig(coverShape = "Square"), "psx" to SystemConfig(coverShape = "FromTheFuture"), "nes" to SystemConfig()))
        val o = ScrapeOptions.from(ScrapeSettings(coverShape = CoverShape.Tall), sources = listOf(sgdb)).copy(coverShapes = CoverShape.ofSystems(systems))
        assertEquals(CoverShape.Square, o.shapeFor("gba"))
        assertEquals(CoverShape.Tall, o.shapeFor("psx"))
        assertEquals(CoverShape.Tall, o.shapeFor("nes"))
        assertEquals(CoverShape.Box, ScrapeSettings().coverShape)
    }

    @Test fun redoCoversAsksForCoversAlone() {
        val o = ScrapeOptions.reshape(ScrapeSettings(coverShape = CoverShape.Square))
        assertEquals(setOf(MediaKind.Box), o.kinds)
        assertTrue(o.types.isEmpty() && o.reshape)
    }

    // --- A source's bad moment -----------------------------------------------------------------------------------

    private fun grid(id: Int, score: Int, side: String = "512") = """{"id":$id,"score":$score,"url":"http://pictures/$id.png","thumb":"http://pictures/t$id.png","width":$side,"height":$side,"language":"en"}"""
    private fun list(vararg o: String) = FakePc.Say(200, """{"success":true,"data":[${o.joinToString(",")}]}""".toByteArray())
    private val name = """{"id":7,"name":"Moon Hop"}"""

    private fun sources(sg: SteamGridDb?, unreachable: Set<ScrapeSource> = emptySet()) = RunSources(
        listOf(sgdb), ScrapeOptions(setOf(MediaKind.Box), false, ScrapeMode.Missing, Region.US, listOf("en")),
        Libretro(dir), null, 1, emptyMap(), null, null, sg, null, note = {}, unreachable = unreachable, retryAfter = 1,
    )

    @Test fun steamGridDbIsAskedForTheShapeOnly() = runBlocking {
        FakePc { a -> if ("autocomplete" in a.path) list(name) else list(grid(1, 5)) }.use { pc ->
            val s = sources(SteamGridDb("test", "http://127.0.0.1:${pc.port}"))
            val hit = s.lookup(sgdb, game, listOf(MediaKind.Box), false)!!
            val got = hit.covers(CoverShape.Square)
            assertEquals(512 to 512, got.single().let { it.width to it.height })
            assertTrue(pc.asked.last().path.contains("dimensions=1024x1024,512x512"))
            assertEquals(2, pc.asked.size)
            hit.covers(CoverShape.Tall)
            assertTrue(pc.asked.last().path.contains("dimensions=660x930,600x900,342x482"))
            assertEquals(3, pc.asked.size)
        }
    }

    @Test fun askedTooFastItWaitsAndGetsTheSamePictures() = runBlocking {
        val refused = java.util.concurrent.atomic.AtomicInteger()
        FakePc { a ->
            when {
                "autocomplete" in a.path -> list(name)
                refused.getAndIncrement() == 0 -> FakePc.Say(429, headers = mapOf("Retry-After" to "1"))
                else -> list(grid(1, 5))
            }
        }.use { pc ->
            val s = sources(SteamGridDb("test", "http://127.0.0.1:${pc.port}"))
            assertEquals("http://pictures/1.png", s.lookup(sgdb, game, listOf(MediaKind.Box), false)!!.covers(CoverShape.Square).single().url)
            assertFalse(s.unsure(listOf(sgdb), game, MediaKind.Box))
        }
    }

    @Test fun aServerInTroubleIsNotAnEmptyAnswer() = runBlocking {
        for ((status, unsure) in listOf(500 to true, 503 to true, 404 to false, 400 to false)) FakePc { a -> if ("autocomplete" in a.path) list(name) else FakePc.Say(status) }.use { pc ->
            val s = sources(SteamGridDb("test", "http://127.0.0.1:${pc.port}"))
            assertTrue(s.lookup(sgdb, game, listOf(MediaKind.Box), false)!!.media(MediaKind.Box).isEmpty())
            assertEquals("$status", unsure, s.unsure(listOf(sgdb), game, MediaKind.Box))
            // Only the kind it failed for, and only where the source was asked.
            assertFalse(s.unsure(listOf(sgdb), game, MediaKind.Logo))
            assertFalse(s.unsure(listOf(lb), game, MediaKind.Box))
        }
    }

    @Test fun oneHiccupIsAskedAgain() = runBlocking {
        val n = java.util.concurrent.atomic.AtomicInteger()
        FakePc { if (n.getAndIncrement() == 0) FakePc.Say(502) else list(name) }.use { pc ->
            val s = sources(SteamGridDb("test", "http://127.0.0.1:${pc.port}"))
            assertNotNull(s.lookup(sgdb, game, listOf(MediaKind.Box), false))
            assertFalse(s.unsure(listOf(sgdb), game, MediaKind.Box))
        }
    }

    @Test fun aSourceThatWasAwayFromTheStartLeavesItsGamesUnsure() {
        val s = sources(null, unreachable = setOf(ScrapeSource.Igdb))
        assertTrue(s.unsure(listOf(lb, ScrapeSource.Igdb), game, MediaKind.Box))
        assertFalse(s.unsure(listOf(lb), game, MediaKind.Box))
    }

    @Test fun iidbWaitsOutAShortLimit() {
        val n = java.util.concurrent.atomic.AtomicInteger()
        FakePc { if (n.getAndIncrement() == 0) FakePc.Say(429, headers = mapOf("Retry-After" to "1")) else FakePc.Say(200, "{}".toByteArray()) }.use { pc ->
            IidbClient("test", patient = true, base = "http://127.0.0.1:${pc.port}").resolve("Moon Hop", "gba", Region.US, listOf("boxart"))
            assertEquals(2, pc.asked.size)
        }
    }

    @Test fun whatPassesAndWhatDoesNot() {
        assertTrue(passing(java.net.UnknownHostException()))
        assertTrue(passing(HttpError(429, "")))
        assertTrue(passing(SourceDown("quota", passing = true)))
        assertFalse(passing(SourceDown("key")))
        assertFalse(passing(HttpError(404, "")))
        assertFalse(passing(IllegalStateException()))
    }

    // --- The same answers in another order -----------------------------------------------------------------------

    @Test fun equalVotesGoByNumberWhateverOrderTheyCameIn() {
        val a = (1..8).map { SteamGridDb.Image("u$it", "t$it", 512, 512, "en", score = if (it == 5) 3 else 0, id = it) }
        val want = listOf("u5", "u1", "u2", "u3", "u4", "u6", "u7", "u8")
        repeat(20) { assertEquals(want, SteamGridDb.ranked(MediaKind.Box, a.shuffled(java.util.Random(it.toLong())), listOf("en")).map { i -> i.url }) }
    }

    @Test fun closeNamesTieTheSameWayEverywhere() {
        val scored = ('a'..'z').map { "Moon Hop $it" to 0.8f } + ("Moon Hop Zero" to 0.9f)
        val want = listOf("Moon Hop Zero", "Moon Hop a", "Moon Hop b")
        repeat(20) { assertEquals(want, Libretro.closest(scored.shuffled(java.util.Random(it.toLong())), 3)) }
    }

    // --- What is remembered --------------------------------------------------------------------------------------

    @Test fun anUnsurePictureIsLookedForAgainAFewTimes() {
        val picture = File(dir, "p.png").apply { writeText("x") }
        val key = "gba/Moon Hop.gba"
        assertFalse(ScrapeMarks.unsure(key, MediaKind.Box, picture))
        ScrapeMarks.doubt(key, MediaKind.Box)
        assertTrue(ScrapeMarks.unsure(key, MediaKind.Box, picture))
        assertFalse(ScrapeMarks.unsure(key, MediaKind.Hero, picture))
        repeat(3) { ScrapeMarks.doubt(key, MediaKind.Box) }
        assertFalse("a source that never answers", ScrapeMarks.unsure(key, MediaKind.Box, picture))
        ScrapeMarks.settle(key, MediaKind.Box)
        ScrapeMarks.doubt(key, MediaKind.Box)
        assertTrue(ScrapeMarks.unsure(key, MediaKind.Box, picture))
        // A picture put there since isn't the one in doubt.
        picture.setLastModified(System.currentTimeMillis() + 60_000)
        assertFalse(ScrapeMarks.unsure(key, MediaKind.Box, picture))
    }
}
