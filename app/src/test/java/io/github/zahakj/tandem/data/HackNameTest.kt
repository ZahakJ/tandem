package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.remote.FakePc
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.File
import java.nio.file.Files

/** A hack is looked for by its own name first, and nothing changes for an ordinary dump ([HackName]). */
class HackNameTest {
    private lateinit var dir: File

    @Before fun setUp() { dir = Files.createTempDirectory("hack").toFile(); ScrapeMarks.init(dir) }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun game(name: String, system: String = "nds") =
        Game(Platform(system, system, system, listOf(system), setOf(system), emptySet(), listOf(system), emptyList()), File("/ROMs/$system/$name.nds"), io.github.zahakj.tandem.GameFinder.cleanTitle(name), null)

    @Test fun theNameOfAHack() {
        for (n in listOf("Star Drift (Night Tracks)", "Star Drift (Night Tracks v1.2)", "Star_Drift_(Night_Tracks)")) {
            assertEquals(n, listOf("Star Drift Night Tracks", "Night Tracks"), HackName.of(n)?.first)
        }
        // "X Hack" may be the hack's name or the original's, and a released game's tag the collection it is from: never alone.
        for (n in listOf("Star Drift (Night Tracks Hack)", "Star Drift (USA) (Night Tracks)", "Star Drift [Night Tracks Hack by Somebody]", "Star Drift (USA) (Night Tracks Mod)")) {
            assertEquals(n, listOf("Star Drift Night Tracks"), HackName.of(n)?.first)
        }
        assertEquals(listOf("Star Drift - Night Tracks", "Night Tracks"), HackName.of("Star Drift - Night Tracks")?.later)
        assertEquals(listOf("Star Drift - Night Tracks", "Night Tracks"), HackName.of("Star Drift - Night Tracks Hack (USA)")?.later)
    }

    @Test fun anOrdinaryDumpIsNotAHack() {
        for (n in listOf(
            "Star Drift", "Star Drift (USA)", "Star Drift (USA, Europe) (En,Fr,De)", "Star Drift (Europe) (Rev 1)", "Star Drift (Japan) (v1.1)", "Star Drift (U) [!]",
            "Star Drift (E) (M5) [b1]", "Star Drift (USA) (Disc 2)", "Star Drift (Disc 1)", "Star Drift (En,Es,Pt-BR)", "Star Drift (USA) (Beta 2)", "Star Drift (Proto)",
            "Star Drift (1998-03-02)", "Star Drift [0100ABCD12340000][v65536]", "Star Drift (T-En by Somebody)", "Star Drift [T+Eng1.0_Somebody]", "Star Drift (English Patched)",
            "Star Drift (USA) (Virtual Console)", "Star Drift (World) (Somebody Museum Archives Vol 1)", "Star Drift (Limited Edition)", "Star Drift (Color Hack)", "Star Drift (Hack)",
            "Star Drift (USA) (SGB Enhanced, GB Compatible)", "Star Drift (Japan) (Rumble Version)", "Star Drift (Unl)", "Star Drift - Night Tracks (USA)", "Star Drift - Night Tracks (Europe) (Rev 1)",
            "Star Drift (USA) (Greatest Hits)", "Star Drift (USA) (Player's Choice)", "Star Drift (USA) (Piko Interactive)", "Star Drift (Japan) (PlayStation the Best)",
            "Star Drift - Special Edition", "Star Drift - Tracks",
        )) assertNull(n, HackName.of(n))
    }

    @Test fun theOriginalIsNotTheHack() {
        val h = HackName.of("Star Drift DS (Night Tracks)")!!
        assertTrue(h.fits("Star Drift DS: Night Tracks")); assertTrue(h.fits("Night Tracks")); assertTrue(h.fits("Star Drift - Night Tracks"))
        assertTrue(h.isOriginal("Star Drift DS")); assertTrue(h.isOriginal("Night Racer")); assertTrue("a source that doesn't say", h.isOriginal(null))
        // "Brutal Drift", made from Star Drift.
        assertFalse(HackName.of("Brutal Drift (Star Drift Hack)")!!.fits("Star Drift"))
        val d = HackName.of("Star Drift - Night Tracks")!!
        assertTrue(d.isOriginal("Star Drift")); assertFalse("spelled another way", d.isOriginal("Star Drift: The Night Track")); assertFalse(d.isOriginal(null))
    }

    private fun json(vararg o: String) = FakePc.Say(200, """{"success":true,"data":[${o.joinToString(",")}]}""".toByteArray())

    /** SteamGridDB with [games], as it answers a search; what it finds for [file], and how often it was asked. */
    private fun grid(file: String, vararg games: Pair<Int, String>): Pair<Int?, Int> = FakePc { a ->
        val asked = java.net.URLDecoder.decode(a.path.substringAfterLast('/'), "UTF-8")
        json(*games.filter { (_, n) -> Match.similarity(n, asked) > 0f }.map { (id, n) -> """{"id":$id,"name":"$n"}""" }.toTypedArray())
    }.use { pc -> val g = game(file); SteamGridDb("test", "http://127.0.0.1:${pc.port}").find(g.searchTitles(), HackName.of(g))?.first to pc.asked.size }

    @Test fun aHackFindsItsOwnPageAndElseTheOriginals() {
        val original = 1 to "Star Drift DS"
        for (n in listOf("Star Drift DS (Night Tracks)", "Star Drift DS - Night Tracks")) {
            assertEquals(n, 1, grid(n, original).first)
            assertEquals(n, 2, grid(n, original, 2 to "Star Drift DS: Night Tracks").first)
            assertEquals(n, 2, grid(n, original, 2 to "Night Tracks").first)
            assertEquals(n, 1, grid(n, original, 3 to "Night Racer").first)
        }
        assertEquals(2, grid("Star Drift DS (USA) (Night Tracks)", original, 2 to "Star Drift DS: Night Tracks").first)
        assertEquals("another game of that name", 1, grid("Star Drift DS (USA) (Night Tracks)", original, 2 to "Night Tracks").first)
    }

    @Test fun anOrdinaryDumpIsAskedOnceAndFindsWhatItDid() {
        val games = arrayOf(1 to "Star Drift", 2 to "Star Drift: Night Tracks", 3 to "Night Tracks")
        for ((n, id) in listOf("Star Drift (USA)" to 1, "Star Drift (Europe) (Rev 1)" to 1, "Star Drift - Night Tracks (USA)" to 2, "Star Drift - Night Tracks" to 2, "Night Tracks (Japan)" to 3)) {
            assertEquals(n, id to 1, grid(n, *games))
        }
    }

    private fun launchBox(vararg names: String): (String) -> Int? {
        val index = File(dir, "index").apply { deleteRecursively() }
        val xml = "<LaunchBox>" + names.mapIndexed { i, n -> "<Game><DatabaseID>${i + 1}</DatabaseID><Name>$n</Name><Platform>Nintendo DS</Platform></Game>" }.joinToString("") + "</LaunchBox>"
        LbIndexBuilder(index, setOf("Nintendo DS")).parse(KXmlParser().apply { setInput(xml.reader()) })
        return { n -> LbIndex(index).find(RunSources.launchBoxQueries(listOf(game(n)))).values.singleOrNull()?.id }
    }

    /** A subtitle alone may be another game's whole name: the usual names go before it, close ones too. */
    @Test fun launchBoxAsksForABareSubtitleLast() {
        assertEquals(2, launchBox("Night Tracks", "Star Drift: Night Tracks Special")("Star Drift - Night Tracks"))
        assertEquals(1, launchBox("Night Tracks", "Star Drift")("Star Drift - Night Tracks"))
    }

    @Test fun launchBoxHasTheHackBeforeTheOriginal() {
        val both = launchBox("Star Drift", "Star Drift: Night Tracks")
        assertEquals(2, both("Star Drift (Night Tracks)")); assertEquals(2, both("Star Drift - Night Tracks")); assertEquals(1, both("Star Drift (USA)"))
        val named = launchBox("Star Drift", "Night Tracks")
        assertEquals(2, named("Star Drift (Night Tracks)")); assertEquals(2, named("Star Drift - Night Tracks")); assertEquals(1, named("Star Drift (USA) (Night Tracks)"))
        assertEquals(1, launchBox("Star Drift")("Star Drift (Night Tracks)"))
    }

    @Test fun aSourceSaysWhichGameItFound() {
        FakePc { json("""{"id":1,"name":"Star Drift"}""") }.use { pc ->
            val s = ScrapeSettings(region = "us", language = "en")
            val o = ScrapeOptions.from(s, sources = listOf(ScrapeSource.SteamGridDb))
            fun run(o: ScrapeOptions) = RunSources(o.sources, o, Libretro(dir), null, 1, emptyMap(), null, null, SteamGridDb("test", "http://127.0.0.1:${pc.port}"), null, note = {}, retryAfter = 1)
            val g = game("Star Drift (Night Tracks)")
            val hit = runBlocking { run(o).lookup(ScrapeSource.SteamGridDb, g, listOf(MediaKind.Box), false) }!!
            assertEquals("Star Drift", hit.title)
            assertTrue(run(o).hackOf(g)!!.isOriginal(hit.title))
            assertNull("a name typed by the player", run(o.copy(searchName = "Star Drift")).hackOf(g))
        }
    }
}
