package io.github.zahakj.tandem.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameFinder
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platforms
import io.github.zahakj.tandem.remote.FakePc
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder

/**
 * Which source's picture a hack gets ([HackName]) in a whole scrape and as an automatic cover, from two made-up
 * sources: ScreenScraper's pictures are red (the original's) and blue (the hack's), SteamGridDB's yellow and green.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HackScrapeTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val nds by lazy { Platforms.all(ctx).first { it.id == "nds" } }
    private val ss = ScrapeSource.ScreenScraper
    private val sgdb = ScrapeSource.SteamGridDb
    private val used = HashSet<String>()

    @Before fun start() { Store.init(ctx); Scraper.init(ctx); clean() }
    @After fun clean() {
        used.forEach(Store::remove); used.clear()
        Library.romsDir.deleteRecursively(); File(ctx.filesDir, "scrape-marks").deleteRecursively(); FileChecks.clear()
    }

    private fun game(stem: String) = Game(nds, File(Library.romsDir, "nds/$stem.nds").apply { parentFile!!.mkdirs(); writeText(stem) }, GameFinder.cleanTitle(stem), null).also { used += it.key }

    private fun png(color: Int) = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(color); compress(Bitmap.CompressFormat.PNG, 100, out); recycle() }
    }.toByteArray()

    private fun colour(b: Bitmap?): String {
        val c = (b ?: return "none").getPixel(b.width / 2, b.height / 2)
        val high = listOf(Color.red(c), Color.green(c), Color.blue(c)).map { it > 128 }
        return when (high) { listOf(true, false, false) -> "red"; listOf(false, false, true) -> "blue"; listOf(true, true, false) -> "yellow"; listOf(false, true, false) -> "green"; else -> "other" }
    }

    /** The two sources, knowing [atSs] and [atGrid] by name. A name is a hack's when it is longer than the original's. */
    private inner class Web(private val atSs: List<String>, private val atGrid: List<String>, private val original: String = "Star Drift", private val launchBox: Map<String, LbGame> = emptyMap()) : java.io.Closeable {
        private fun hack(name: String) = name != original
        private fun jeu(name: String) = """{"id":"1","noms":[{"region":"us","text":"$name"}],"synopsis":[{"langue":"en","text":"About $name"}],"systeme":{"id":"15"},"medias":[{"type":"box-2D","region":"us","url":"$at/${if (hack(name)) "blue" else "red"}.png","format":"png","size":"1"}]}"""
        private val pc: FakePc = FakePc { a ->
            val q = a.path.substringAfter('?', "").split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
            fun json(s: String) = FakePc.Say(200, s.toByteArray())
            when {
                a.path.endsWith(".png") -> FakePc.Say(200, png(when (a.path) { "/red.png" -> Color.RED; "/blue.png" -> Color.BLUE; "/yellow.png" -> Color.YELLOW; else -> Color.GREEN }))
                "jeuInfos" in a.path -> FakePc.Say(404)
                "jeuRecherche" in a.path -> json("""{"response":{"jeux":[${atSs.filter { Match.similarity(it, q.getValue("recherche")) > 0f }.joinToString(",") { jeu(it) }}]}}""")
                "autocomplete" in a.path -> URLDecoder.decode(a.path.substringAfterLast('/'), "UTF-8").let { asked ->
                    json("""{"data":[${atGrid.withIndex().filter { Match.similarity(it.value, asked) > 0f }.joinToString(",") { """{"id":${it.index + 1},"name":"${it.value}"}""" }}]}""")
                }
                "/grids/" in a.path -> a.path.substringAfter("/game/").substringBefore('?').toInt().let { id ->
                    json("""{"data":[{"id":$id,"score":1,"url":"$at/${if (hack(atGrid[id - 1])) "green" else "yellow"}.png","thumb":"$at/t.png","width":512,"height":512,"language":"en"}]}""")
                }
                else -> FakePc.Say(404)
            }
        }
        private val at: String get() = "http://127.0.0.1:${pc.port}"

        /** The questions so far; the pictures themselves don't count. */
        val asked: Int get() = pc.asked.count { !it.path.endsWith(".png") }

        fun options(order: List<ScrapeSource>, mode: ScrapeMode = ScrapeMode.Missing) =
            ScrapeOptions(setOf(MediaKind.Box), false, mode, Region.US, listOf("en"), sources = order, orders = mapOf(MediaKind.Box to order))

        fun sources(o: ScrapeOptions) = RunSources(
            o.sources, o, Libretro(ctx.cacheDir), ScreenScraper(ScrapeSettings(region = "us", language = "en"), at), 1, launchBox, null, null, SteamGridDb("test", at), null, note = {}, retryAfter = 1,
        )

        fun scrape(g: Game, order: List<ScrapeSource> = listOf(ss, sgdb), mode: ScrapeMode = ScrapeMode.Missing): String {
            val o = options(order, mode)
            runBlocking { Scraper.scrapeOne(g, o, sources(o)) }
            shadowOf(android.os.Looper.getMainLooper()).idle()
            return cover(g)
        }

        fun details(g: Game): GameMeta {
            val o = options(listOf(ss, ScrapeSource.LaunchBox)).copy(metadata = true)
            runBlocking { Scraper.scrapeOne(g, o, sources(o)) }
            shadowOf(android.os.Looper.getMainLooper()).idle()
            return Store.get(g.key)
        }

        fun automatic(g: Game, order: List<ScrapeSource> = listOf(ss, sgdb)): String {
            val o = options(order)
            return colour(CoverFinder.find(g, MediaKind.Box, CoverStyle.Any, sources(o)) { true }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) })
        }

        override fun close() = pc.close()
    }

    private fun cover(g: Game) = colour(Store.get(g.key).box?.let { BitmapFactory.decodeFile(it) })

    private val original = listOf("Star Drift")
    private val both = listOf("Star Drift", "Star Drift: Night Tracks")
    private val hacks = listOf("Star Drift (Night Tracks)", "Star Drift (Night Tracks Hack)", "Star Drift - Night Tracks")

    /** The original's cover for [h] with ScreenScraper first: its search takes only close names, and a whole "A - B" isn't close to A. */
    private fun usual(h: String) = if (" - " in h) "yellow" else "red"

    /** [stem]'s cover both ways: scraped, and found by itself. They must agree. */
    private fun pick(web: Web, stem: String, order: List<ScrapeSource> = listOf(ss, sgdb)): String {
        clean()
        val g = game(stem)
        val scraped = web.scrape(g, order)
        File(ctx.filesDir, "scrape-marks").deleteRecursively()
        assertEquals("$stem, by itself", scraped, web.automatic(g, order))
        return scraped
    }

    @Test fun onlyALowerSourceHasTheHack() = Web(original, both).use { w -> for (h in hacks) assertEquals(h, "green", pick(w, h)) }

    @Test fun onlyTheHigherSourceHasTheHack() = Web(both, original).use { w -> for (h in hacks) assertEquals(h, "blue", pick(w, h)) }

    @Test fun bothHaveTheHackAndThePlayersOrderDecides() = Web(both, both).use { w ->
        for (h in hacks) { assertEquals(h, "blue", pick(w, h)); assertEquals(h, "green", pick(w, h, listOf(sgdb, ss))) }
    }

    @Test fun noSourceHasTheHack() = Web(original, original).use { w ->
        for (h in hacks) { assertEquals(h, usual(h), pick(w, h)); assertEquals(h, "yellow", pick(w, h, listOf(sgdb, ss))) }
    }

    @Test fun onlyALowerSourceHasTheOriginal() = Web(emptyList(), original).use { w -> for (h in hacks) assertEquals(h, "yellow", pick(w, h)) }

    @Test fun anOrdinaryGameWithAnOddTagFollowsThePlayersOrder() = Web(both, both).use { w ->
        for (stem in listOf("Star Drift (USA)", "Star Drift (USA) (Paper Lantern)", "Star Drift (Lantern)", "Star Drift (Europe) (Rev 1) (Somebody Museum Archives)")) {
            assertEquals(stem, "red", pick(w, stem)); assertEquals(stem, "yellow", pick(w, stem, listOf(sgdb, ss)))
        }
    }

    /** ScreenScraper, asked first, knows only the original. */
    @Test fun aHackNeverHasItsOriginalsNameNorItsTextBesideItsOwn() {
        for (h in hacks) for ((text, about) in listOf("Drive all night" to "Drive all night", null to null)) {
            clean()
            val g = game(h)
            val lb = LbGame(1, "Star Drift: Night Tracks", 2020, null, null, null, emptyList(), null, text, null, emptyList())
            val m = Web(original, emptyList(), launchBox = mapOf(g.key to lb)).use { it.details(g) }
            assertEquals(h, "Star Drift: Night Tracks", m.title)
            assertEquals(h, about, m.description)
            assertEquals(h, 2020, m.year)
        }
    }

    /** It may be no hack at all, only a release Tandem doesn't know the words for. */
    @Test fun aHackNoSourceKnowsIsNamedLikeAnyGame() {
        for (h in listOf("Star Drift (Night Tracks)", "Star Drift (USA) (Paper Lantern)", "Star Drift (USA) (Greatest Hits)")) {
            clean()
            val g = game(h)
            val m = Web(original, emptyList()).use { it.details(g) }
            assertEquals(h, "Star Drift", m.title)
            assertEquals(h, "About Star Drift", m.description)
        }
    }

    private fun details(stem: String, vararg hits: Pair<ScrapeSource, Hit>): Details =
        runBlocking { detailsFrom(hits.map { it.first }, MetaType.entries, HackName.of(stem)!!) { s -> hits.first { it.first == s }.second } }

    private fun hit(d: Details, title: String? = d.name) = Hit(d, title = title) { emptyList() }

    /** The hack's source fills two, and the two that know the original one part of the rest each. */
    @Test fun whatTheTwoShareComesFromEverySourceThatHasIt() {
        val d = details(
            "Star Drift (Night Tracks)",
            ScrapeSource.LaunchBox to hit(Details(name = "Star Drift: Night Tracks", year = 2020, genres = listOf("Racing"), players = "2")),
            ss to hit(Details(name = "Star Drift", description = "Drive.", developer = "Moon Works", rating = 0.8f)),
            ScrapeSource.Hltb to hit(Details(time = TimeToBeat(3600))),
        )
        assertEquals(Details(name = "Star Drift: Night Tracks", year = 2020, genres = listOf("Racing"), players = "2", developer = "Moon Works", rating = 0.8f, time = TimeToBeat(3600)), d)
    }

    @Test fun aSourceThatDoesntSayWhatItFoundHasNotTheHack() {
        for (h in hacks) {
            val d = details(h, ScrapeSource.Hltb to hit(Details(time = TimeToBeat(3600))), ss to hit(Details(name = "Star Drift", description = "Drive.")))
            assertEquals(h, "Star Drift", d.name); assertEquals(h, "Drive.", d.description); assertNotNull(d.time)
        }
    }

    @Test fun aSourceIsAskedForTheHackAgainInTheEnd() = Web(original, original).use { w ->
        val g = game("Star Drift (Night Tracks)")
        w.scrape(g)
        val marks = File(ctx.filesDir, "scrape-marks").listFiles().orEmpty().filter { it.name.endsWith(".hackmiss") }
        assertTrue(marks.isNotEmpty())
        val then = System.currentTimeMillis() - 5 * 86_400_000L
        marks.forEach { it.setLastModified(then) }
        // Looked up for something else meanwhile: that says nothing new about the hack.
        for (s in listOf(ss, sgdb)) runBlocking { w.sources(w.options(listOf(ss, sgdb))).lookup(s, g, listOf(MediaKind.Hero), false) }
        for (m in marks) assertTrue(m.name, m.lastModified() < then + 60_000)
    }

    @Test fun aPicturePickedByHandStays() = Web(original, both).use { w ->
        for (h in hacks) {
            clean()
            val g = game(h)
            assertNotNull(runBlocking { Scraper.useLocal(g, MediaKind.Box, png(Color.WHITE)) })
            shadowOf(android.os.Looper.getMainLooper()).idle()
            for (mode in listOf(ScrapeMode.Missing, ScrapeMode.Refresh)) assertEquals("$h $mode", "other", w.scrape(g, mode = mode))
            assertEquals(h, 0, w.asked)
        }
    }

    @Test fun aLibraryOfOrdinaryNamesIsAskedNothingMore() {
        val tags = listOf("", " (USA)", " (Europe) (En,Fr,De)", " (Japan) (Rev 1)", " (USA) (Disc 1)", " (World) (v1.1)", " (U) [!]", " (USA) (Virtual Console)", " (T-En by Somebody)", " - Second Orbit (USA)")
        fun asked(stem: String, name: String) = Web(listOf(name), listOf(name), name).use { w -> clean(); w.scrape(game(stem)); w.asked }
        var all = 0
        for (i in 0 until 40) {
            val name = "Moon Hop $i"
            val stem = name + tags[i % tags.size]
            val shown = GameFinder.cleanTitle(stem)
            val n = asked(stem, shown)
            assertEquals(stem, asked(shown.replace(" - ", " "), shown.replace(" - ", " ")), n)
            all += n
        }
        println("40 ordinary games: $all questions")
        // What the others cost, when neither source has them as a hack.
        val plain = asked("Star Drift (USA)", "Star Drift")
        for ((stem, most) in listOf("Star Drift (USA) (Paper Lantern)" to 3, "Star Drift (Night Tracks)" to 5, "Star Drift - Night Tracks" to 7)) {
            val more = asked(stem, "Star Drift") - plain
            println("$stem: $more more than $plain")
            assertTrue("$stem: $more", more <= most)
        }
    }

    @Test fun whatWasNotFoundIsRemembered() {
        for (h in hacks + "Star Drift (USA) (Paper Lantern)") {
            // Nothing at all: a second scrape and an automatic cover ask nothing.
            Web(emptyList(), emptyList()).use { w ->
                clean()
                val g = game(h)
                assertEquals(h, "none", w.scrape(g))
                val first = w.asked
                assertTrue(first > 0)
                assertEquals(h, "none", w.scrape(g))
                assertEquals("$h, again", first, w.asked)
            }
            // The original's: the picture is there, and no source is asked by the hack's name again for something else.
            Web(original, original).use { w ->
                clean()
                val g = game(h)
                assertEquals(h, usual(h), w.scrape(g))
                val first = w.asked
                assertEquals(h, usual(h), w.scrape(g))
                assertEquals(h, first, w.asked)
                val o = w.options(listOf(ss, sgdb))
                runBlocking { w.sources(o).lookup(ss, g, listOf(MediaKind.Hero), false) }
                assertTrue("$h: its file and its title only, was ${w.asked - first}", w.asked - first <= 2 + if (" - " in h) 1 else 0)
            }
        }
    }

    @Test fun redoingAGamesArtAsksForTheHackAgain() {
        for (h in hacks) {
            clean()
            val g = game(h)
            Web(original, original).use { w -> assertEquals(h, usual(h), w.scrape(g)) }
            assertTrue("$h: remembered", ScrapeMarks.hackMissed(ScrapeMarks.key(g), sgdb))
            // A source has it since: Redo looks again at once, whatever was remembered.
            Web(original, both).use { w -> assertEquals(h, "green", w.scrape(g, mode = ScrapeMode.Refresh)) }
        }
    }
}
