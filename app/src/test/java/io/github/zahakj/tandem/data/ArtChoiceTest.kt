package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.remote.FakePc
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The player's own source order and cover style: what they decide, and what stays as it was while they are untouched. */
class ArtChoiceTest {
    private val ss = ScrapeSource.ScreenScraper
    private val lb = ScrapeSource.LaunchBox
    private val sgdb = ScrapeSource.SteamGridDb
    private val iidb = ScrapeSource.Iidb
    private lateinit var dir: File

    @Before fun setUp() { dir = Files.createTempDirectory("choice").toFile(); ScrapeMarks.init(dir) }
    @After fun tearDown() { dir.deleteRecursively() }

    private fun game(system: String, title: String = "Moon Hop") =
        Game(Platform(system, system, system, listOf(system), setOf(system), emptySet(), listOf(system), emptyList()), File("/ROMs/$system/$title.rom"), title, null)

    /** SteamGridDB and iiDB first, as a player who wants their covers sets it. */
    private val grids = ScrapeSettings(region = "us", language = "en", order = listOf(sgdb, iidb, ss, lb))

    private fun run(s: ScrapeSettings, sg: SteamGridDb? = null): RunSources {
        val o = ScrapeOptions.from(s, sources = s.sourceOrder)
        return RunSources(o.sources, o, Libretro(dir), null, 1, emptyMap(), null, null, sg, null, note = {}, retryAfter = 1)
    }

    private fun pick(s: ScrapeSettings, kind: MediaKind, offers: Map<ScrapeSource, List<RankedUrl>>, system: String = "gba"): String? = runBlocking {
        val r = run(s)
        val g = game(system)
        ArtSearch(r.orderFor(kind, g), offer = { offers[it].orEmpty() }, fetch = { _, a -> File(a.url) }, preferred = r.promoted(kind, g), inOrder = r.inOrder(kind)).run()?.art?.url
    }

    private val neutral = RegionChain.of(Region.US).neutral

    @Test fun aChangedOrderComesBeforeTheRegion() {
        val offers = mapOf(sgdb to listOf(RankedUrl("sgdb", neutral)), lb to listOf(RankedUrl("lb-us", 0, "us")))
        assertEquals("sgdb", pick(grids, MediaKind.Box, offers))
        assertEquals("untouched: as before", "lb-us", pick(grids.copy(order = ScrapeSource.defaultOrder), MediaKind.Box, offers))
    }

    /** Square covers with SteamGridDB and iiDB first: ScreenScraper's scan from the player's own region doesn't win. */
    @Test fun forDsGbaAnd3dsTheOrderHoldsBeforeAScanFromTheRegion() = runBlocking {
        for (system in listOf("nds", "gba", "n3ds")) {
            val s = grids.copy(coverShape = CoverShape.Square)
            val r = run(s); val g = game(system)
            val scan = RankedUrl("ss-us", 0, "us")
            assertEquals(listOf(sgdb, iidb, ss, lb), r.orderFor(MediaKind.Box, g).take(4))
            // A square one from the first source is taken and nobody else is asked.
            val sizes = mapOf("sgdb-square" to (512 to 512), "iidb-square" to (600 to 600), "ss-us" to (900 to 1000), "sgdb-tall" to (600 to 900))
            suspend fun square(vararg offers: Pair<ScrapeSource, String>) = ShapeSearch<String>(r.orderFor(MediaKind.Box, g), CoverShape.Square,
                offer = { src -> offers.filter { it.first == src }.map { RankedUrl(it.second, if (src == ss) 0 else neutral) } },
                open = { _, a -> a.url }, sizeOf = { sizes[it] }, save = { _, a, _ -> File(a.url) }).run()?.art?.url
            assertEquals(system, "sgdb-square", square(sgdb to "sgdb-square", iidb to "iidb-square", ss to "ss-us"))
            assertEquals(system, "iidb-square", square(sgdb to "sgdb-tall", iidb to "iidb-square", ss to "ss-us"))
            assertEquals(system, null, square(sgdb to "sgdb-tall", ss to "ss-us"))
            // No square one anywhere: the order again, not the region.
            assertEquals(system, "sgdb-tall", pick(s, MediaKind.Box, mapOf(sgdb to listOf(RankedUrl("sgdb-tall", neutral)), ss to listOf(scan)), system))
        }
    }

    @Test fun aChangedOrderIsNotOverruledForHeroesAndLogos() {
        val offers = mapOf(iidb to listOf(RankedUrl("iidb", neutral)), sgdb to listOf(RankedUrl("sgdb", neutral)))
        for (k in listOf(MediaKind.Hero, MediaKind.Logo)) {
            assertEquals("iidb", pick(grids.copy(order = listOf(iidb, ss, lb, sgdb)), k, offers, "switch"))
            assertEquals("untouched: as before", "sgdb", pick(grids.copy(order = ScrapeSource.defaultOrder), k, offers, "switch"))
        }
    }

    private fun json(vararg o: String) = FakePc.Say(200, """{"success":true,"data":[${o.joinToString(",")}]}""".toByteArray())
    private fun name(id: Int, name: String = "Moon Hop") = """{"id":$id,"name":"$name"}"""

    @Test fun equallyCloseNamesGiveTheSameGameWhateverOrderTheyCameIn() {
        for (names in listOf(listOf(name(41), name(7)), listOf(name(7), name(41)))) FakePc { json(*names.toTypedArray()) }.use { pc ->
            assertEquals(7, SteamGridDb("test", "http://127.0.0.1:${pc.port}").find("Moon Hop")?.first)
        }
    }

    @Test fun aNameAScrapeFilledInDoesNotChangeWhichGameIsLookedUp() {
        // The first run on a device searches by the file's name; later ones, and other devices, must not search by another.
        val r = run(grids)
        val g = game("gba")
        assertEquals("Moon Hop", r.nameOf(g))
        Store.update(g.key) { it.copy(title = "Moon Hop: Special Edition") }
        try { assertEquals("Moon Hop", r.nameOf(g)) } finally { Store.update(g.key) { it.copy(title = null) } }
    }

    @Test fun aTitleThePlayerGaveIsWhatIsSearched() {
        val g = game("gba")
        Store.update(g.key) { it.copy(title = "Moon Hop Gold", lockedFields = setOf(MetaField.TITLE)) }
        try { assertEquals(listOf("Moon Hop Gold"), g.searchTitles("Moon Hop")); assertEquals("Moon Hop Gold", run(grids).nameOf(g)) } finally { Store.update(g.key) { it.copy(title = null, lockedFields = emptySet()) } }
    }

    /** SteamGridDB as it answers a search: the games whose names share a word with what was asked, in its own order. */
    private fun library(vararg games: Pair<Int, String>) = FakePc { a ->
        val asked = java.net.URLDecoder.decode(a.path.substringAfterLast('/'), "UTF-8")
        json(*games.filter { (_, n) -> Match.similarity(n, asked) > 0f }.map { (id, n) -> name(id, n) }.toTypedArray())
    }

    private fun found(file: String, known: String?, vararg games: Pair<Int, String>): Int? = library(*games).use { pc ->
        SteamGridDb("test", "http://127.0.0.1:${pc.port}").find(game("arcade", file).searchTitles(known))?.first
    }

    @Test fun anOddFileNameGivesWayToTheKnownTitle() {
        val games = arrayOf(3 to "2041", 5 to "2041: Frozen Orbit", 8 to "2041: Counter Orbit", 9 to "Moon Hop 3", 12 to "MH3 Randomizer")
        // Another game is called just that: the file's name fits it, but one word says too little.
        assertEquals(8, found("2041", "2041: Counter Orbit", *games))
        assertEquals(9, found("mh3", "Moon Hop 3", *games))
        // The known title finds nothing: what the file's name found stands.
        assertEquals(3, found("2041", "Something Else Entirely", *games))
        assertEquals("nothing known", 3, found("2041", null, *games))
        assertEquals("neither", null, found("zzz", "Something Else Entirely", *games))
    }

    @Test fun aFileNameThatIsSureIsNotAskedAgain() {
        library(9 to "Moon Hop 3", 10 to "Moon Hop 3 Deluxe").use { pc ->
            assertEquals(9, SteamGridDb("test", "http://127.0.0.1:${pc.port}").find(game("gba", "Moon Hop 3").searchTitles("Moon Hop 3 Deluxe"))?.first)
            assertEquals(1, pc.asked.size)
        }
    }

    @Test fun aNameThatOnlyLooksLikeItTriesTheNextAndTheNearestWins() {
        assertEquals(4, found("Moon Hop Adventure Pack", "Moon Hop Adventure", 2 to "Moon Hop Pack", 4 to "Moon Hop Adventure"))
    }

    @Test fun insideTheFirstSourceTheRegionAndLanguageStillChoose() {
        val s = grids.copy(order = listOf(ss, sgdb))
        assertEquals("us", pick(s, MediaKind.Box, mapOf(ss to listOf(RankedUrl("eu", 2), RankedUrl("us", 0)), sgdb to listOf(RankedUrl("sgdb", 0)))))
        assertEquals("us", pick(s, MediaKind.Box, mapOf(ss to listOf(RankedUrl("us-fr", 0, languageRank = 1), RankedUrl("us", 0)))))
    }

    @Test fun aSourceWithNothingPassesToTheNext() =
        assertEquals("iidb", pick(grids, MediaKind.Box, mapOf(iidb to listOf(RankedUrl("iidb", neutral)), lb to listOf(RankedUrl("lb-us", 0)))))

    @Test fun aKindGoesByItsOwnOrderAndTheOthersByTheOneForAll() {
        val s = ScrapeSettings(region = "us").moved(iidb, -9, ArtGroup.Covers)
        assertEquals(setOf(MediaKind.Box, MediaKind.Front, MediaKind.Spine), s.chosenOrders.keys)
        assertEquals(iidb, s.orderOf(ArtGroup.Covers).first())
        assertEquals(ScrapeSource.defaultOrder, s.sourceOrder)
        val offers = mapOf(iidb to listOf(RankedUrl("iidb", neutral)), lb to listOf(RankedUrl("lb-us", 0)))
        assertEquals("iidb", pick(s, MediaKind.Box, offers))
        assertEquals("lb-us", pick(s, MediaKind.Logo, offers))
        assertEquals("lb-us", pick(s.sameOrder(ArtGroup.Covers), MediaKind.Box, offers))
        // An order for all changed later leaves a kind's own alone.
        assertEquals("iidb", pick(s.moved(lb, -9), MediaKind.Box, offers))
    }

    @Test fun movingASourceWithoutPicturesChangesNoPicture() =
        assertEquals(emptyMap<MediaKind, List<ScrapeSource>>(), ScrapeSettings().moved(ScrapeSource.Hltb, -9).chosenOrders)

    @Test fun theChooserListsFirstWhatAScrapeWouldTake() {
        fun c(source: String, url: String, rank: Int?, styled: Boolean = false, w: Int = 0) = Candidate(MediaKind.Box, source, url, url, rank = rank, width = w, height = w, styled = styled)
        val all = listOf(c("LaunchBox", "lb-us", 0), c("libretro", "lr-us", 0), c("SteamGridDB", "sgdb", null), c("iiDB", "iidb", null))
        val chain = RegionChain.of(Region.US)
        assertEquals(listOf("sgdb", "iidb", "lb-us", "lr-us"), Candidate.ordered(all, chain, order = grids.sourceOrder, inOrder = true).map { it.url })
        // Untouched, equals stay as they came.
        assertEquals(listOf("lr-us", "lb-us", "iidb", "sgdb"), Candidate.ordered(all.reversed(), chain).map { it.url })
        val more = all + c("SteamGridDB", "material", null, styled = true, w = 600)
        assertEquals("material", Candidate.ordered(more, chain, order = listOf(iidb), inOrder = true).first().url)
    }

    // --- Cover style ---------------------------------------------------------------------------------------------

    private fun grid(id: Int, style: String, score: Int = 0, w: Int = 512, h: Int = 512) =
        """{"id":$id,"score":$score,"style":"$style","url":"http://pictures/$id.png","thumb":"http://pictures/t$id.png","width":$w,"height":$h,"language":"en"}"""

    private fun first(pc: FakePc, style: CoverStyle) =
        SteamGridDb("test", "http://127.0.0.1:${pc.port}").candidates(7, MediaKind.Box, listOf("en"), style = style).first()

    @Test fun theStyleComesFirstAndForAMissingOneTheNextBest() {
        FakePc { a -> if ("1024x1024" in a.path) json(grid(1, "alternate", 9), grid(2, "blurred", 5)) else json(grid(3, "material", 1, 600, 900)) }.use { pc ->
            assertEquals("http://pictures/1.png", first(pc, CoverStyle.Any).url)
            assertEquals("http://pictures/2.png", first(pc, CoverStyle.Blurred).url)
            assertEquals("the tall list has it", "http://pictures/3.png", first(pc, CoverStyle.Material).url)
            val none = first(pc, CoverStyle.WhiteLogo)
            assertEquals("http://pictures/1.png", none.url)
            assertEquals(false, none.styled)
            assertEquals("nothing more is asked", 8, pc.asked.size)
        }
    }

    @Test fun aStyleBeyondTheFirstFiftyIsAskedForByName() {
        val fifty = (1..50).map { grid(it, "alternate", 90 - it) }.toTypedArray()
        FakePc { a -> if ("styles=no_logo" in a.path) json(grid(99, "no_logo")) else json(*fifty) }.use { pc ->
            assertEquals("http://pictures/99.png", first(pc, CoverStyle.NoLogo).url)
        }
    }

    // --- Redo covers ---------------------------------------------------------------------------------------------

    @Test fun whatWasRedoneUnderTheseChoicesIsNotRedoneAgain() {
        val picture = File(dir, "p.png").apply { writeText("x") }
        val key = "gba/Moon Hop.gba"
        val now = ScrapeOptions.from(grids, sources = grids.sourceOrder).choices("gba")!!
        ScrapeMarks.choose(key, MediaKind.Box, now)
        assertEquals(true, ScrapeMarks.chosen(key, MediaKind.Box, picture, now))
        val other = ScrapeOptions.from(grids.copy(coverStyle = CoverStyle.Blurred), sources = grids.sourceOrder).choices("gba")!!
        assertEquals(false, ScrapeMarks.chosen(key, MediaKind.Box, picture, other))
        assertEquals("nothing chosen", null, ScrapeOptions.from(ScrapeSettings(), sources = ScrapeSource.defaultOrder).choices("gba"))
    }

    @Test fun settingsFromBeforeReadAsUntouched() {
        val old = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; coerceInputValues = true }.decodeFromString<ScrapeSettings>("""{"region":"us"}""")
        assertEquals(CoverStyle.Any, old.coverStyle)
        assertEquals(emptyMap<MediaKind, List<ScrapeSource>>(), old.chosenOrders)
    }
}
