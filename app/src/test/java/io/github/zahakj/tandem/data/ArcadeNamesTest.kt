package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.io.File
import java.nio.file.Files

/** Arcade games under their titles, from the bundled list and LaunchBox's (ArcadeNames.kt). */
class ArcadeNamesTest {
    private lateinit var dir: File
    private val was = ArcadeNames.bundled
    private val wereOld = ArcadeNames.oldNames

    @Before fun setUp() {
        dir = Files.createTempDirectory("arcade").toFile()
        ArcadeNames.forget()
        ArcadeNames.bundled = { File("src/main/assets/arcade-names.tsv").bufferedReader() }
        ArcadeNames.oldNames = { File("src/main/assets/arcade-old-names.tsv").bufferedReader() }
        ArcadeNames.launchBoxDir = File(dir, "launchbox")
        ArcadeNames.cacheDir = File(dir, "cache").apply { mkdirs() }
    }

    @After fun tearDown() {
        ArcadeNames.forget()
        ArcadeNames.bundled = was
        ArcadeNames.oldNames = wereOld
        ArcadeNames.launchBoxDir = null
        ArcadeNames.cacheDir = null
        dir.deleteRecursively()
    }

    private fun system(id: String, vararg folders: String) =
        Platform(id, id, id, folders.toList().ifEmpty { listOf(id) }, setOf("zip"), emptySet(), listOf(id), emptyList())

    private fun game(p: Platform, stem: String) = Game(p, File("/ROMs/${p.id}/$stem.zip"), stem, null)

    private fun titles(p: Platform, vararg stems: String): Map<String, String> =
        ArcadeNames.titled(stems.map { game(p, it) }).associate { it.stem to it.fileTitle }

    private fun library(p: Platform, vararg stems: String) =
        ArcadeNames.library(listOf(PlatformLibrary(p, stems.map { game(p, it) }, ArtIndex(emptyList(), true, emptyList(), mainRoot = dir))), quick = false)

    /** What LaunchBox's download leaves, from a Mame.xml like its own. */
    private fun launchBox(xml: String): Int {
        val n = ArcadeNames.build(KXmlParser().apply { setInput("<?xml version=\"1.0\"?><LaunchBox>$xml</LaunchBox>".reader()) }, File(dir, "launchbox"))
        ArcadeNames.renewed()
        return n
    }

    private val arcade = system("arcade", "arcade", "mame")
    private val neogeo = system("neogeo")

    @Test fun aShortSetNameShowsTheGamesTitle() {
        val t = titles(neogeo, "mslug", "mslugx", "sonicwi2")
        assertEquals("Metal Slug - Super Vehicle-001", t["mslug"])
        assertEquals("Metal Slug X - Super Vehicle-001", t["mslugx"])
        // Two regional names are one game: the first shows, both find it.
        assertEquals("Aero Fighters 2", t["sonicwi2"])
        val n = ArcadeNames.of(game(neogeo, "sonicwi2"))!!
        assertTrue("Sonic Wings 2" in n.names)
        assertEquals("Street Fighter II': Champion Edition", titles(arcade, "sf2ce")["sf2ce"])
    }

    @Test fun setsNobodyListsKeepTheirFilesName() {
        assertEquals("nosuchset", titles(arcade, "nosuchset")["nosuchset"])
        assertNull(ArcadeNames.of(game(arcade, "nosuchset")))
        assertTrue(ArcadeNames.unnamed)
        // Another system's file that happens to be called like a set isn't one.
        val gba = system("gba")
        assertEquals("mslug", titles(gba, "mslug")["mslug"])
        assertNull(ArcadeNames.of(game(gba, "mslug")))
    }

    @Test fun aCloneWithNoTitleOfItsOwnHasItsParentsAndTwoSetsAreToldApart() {
        assertEquals("Galaga", titles(arcade, "galagamw")["galagamw"])
        val t = titles(arcade, "galaga", "galagamw", "1942", "nosuchset")
        assertEquals("Galaga", t["galaga"])
        assertEquals("Galaga (Midway set 1)", t["galagamw"])
        assertEquals("1942", t["1942"])
        // What only tells them apart is not searched for.
        val g = ArcadeNames.titled(listOf(game(arcade, "galaga"), game(arcade, "galagamw"))).last()
        assertEquals("Galaga", g.searchTitle)
        assertEquals(t.size, t.values.toSet().size)
    }

    @Test fun setsWithTheSameTitleAndVersionAddTheirNames() {
        ArcadeNames.bundled = { "a\t\tGame\t(set 1)\nb\ta\t\t(set 2)\nc\ta\t\t(set 2)\nd\ta\nx\t\tOther\ny\t\tOther\n".reader().buffered() }
        val t = titles(arcade, "a", "b", "c", "d", "x", "y")
        assertEquals(mapOf("a" to "Game", "b" to "Game (set 2) (b)", "c" to "Game (set 2) (c)", "d" to "Game (d)", "x" to "Other (x)", "y" to "Other (y)"), t)
    }

    @Test fun launchBoxsNamesAddToTheBundledOnesAndWin() {
        assertEquals("NAOMI's and Atomiswave's come from LaunchBox", "ikaruga", titles(system("naomi"), "ikaruga")["ikaruga"])
        val n = launchBox(
            """<MameFile><FileName>ikaruga</FileName><Name>Ikaruga</Name><Version>(GDL-0010)</Version><Genre>Shooter</Genre></MameFile>
            <MameFile><FileName>mslug</FileName><Name>Metal Slug &amp; Friends</Name></MameFile>
            <MameFile><FileName>snd</FileName><Name>Sound Chip</Name><Genre>System / Device</Genre></MameFile>
            <MameFile><FileName>ball</FileName><Name>A Table</Name><IsMechanical>true</IsMechanical></MameFile>""",
        )
        assertEquals(3, n)
        assertTrue(ArcadeNames.fromLaunchBox)
        assertEquals("Ikaruga", titles(system("naomi"), "ikaruga")["ikaruga"])
        assertEquals("Metal Slug & Friends", titles(neogeo, "mslug")["mslug"])
        // Tandem's own name still helps find it, and sets only it knows stay named.
        assertTrue("Metal Slug - Super Vehicle-001" in ArcadeNames.of(game(neogeo, "mslug"))!!.names)
        assertEquals("Metal Slug X - Super Vehicle-001", titles(neogeo, "mslugx")["mslugx"])
        assertEquals("ball", titles(arcade, "ball")["ball"])
        assertTrue(ArcadeNames.of(game(arcade, "snd").also { titles(arcade, "snd") })!!.part)
        // Deleted: back to the bundled names.
        File(dir, "launchbox").deleteRecursively()
        ArcadeNames.renewed()
        assertEquals("Metal Slug - Super Vehicle-001", titles(neogeo, "mslug")["mslug"])
    }

    @Test fun aMachinesOwnProgramsAreNoGamesUnlessThePlayerDidSomethingWithThem() {
        val libs = library(neogeo, "mslug", "neogeo", "qsound")
        assertEquals(listOf("mslug"), libs.single().games.map { it.stem })
        assertEquals(setOf("neogeo/neogeo.zip", "neogeo/qsound.zip"), ArcadeNames.left.keys)
        // A folder with nothing else in it shows no system, like an empty one.
        assertTrue(library(neogeo, "neogeo").isEmpty())
        Store.update("neogeo/neogeo.zip") { it.copy(favorite = true) }
        try {
            assertEquals(listOf("mslug", "neogeo"), library(neogeo, "mslug", "neogeo").single().games.map { it.stem })
        } finally { Store.remove("neogeo/neogeo.zip") }
    }

    @Test fun aTitleThePlayerSetWins() {
        Store.update("neogeo/mslug.zip") { it.copy(title = "My Slug") }
        try {
            val g = library(neogeo, "mslug").single().games.single()
            assertEquals("My Slug", g.title)
            assertEquals("My Slug", g.lookupNames.first())
            assertEquals("Metal Slug - Super Vehicle-001", g.fileTitle)
        } finally { Store.remove("neogeo/mslug.zip") }
    }

    @Test fun theNextStartReadsWhatWasKept() {
        titles(neogeo, "mslug", "nosuchset")
        val lines = File(dir, "cache/arcade-titles.tsv").readLines()
        assertEquals(3, lines.size)
        ArcadeNames.forget()
        // Only the list's first line is looked at: the same list, so the names kept from it stand.
        val first = File("src/main/assets/arcade-names.tsv").useLines { it.first() }
        ArcadeNames.bundled = { "$first\nmslug\t\tNot Read\n".reader().buffered() }
        assertEquals("Metal Slug - Super Vehicle-001", titles(neogeo, "mslug")["mslug"])
        // Another list: read again.
        ArcadeNames.bundled = { "# newer\nmslug\t\tRead\n".reader().buffered() }
        assertEquals("Read", titles(neogeo, "mslug")["mslug"])
    }

    @Test fun whatNoSourceHadUnderTheShortNameIsAskedForAgain() {
        val g = game(neogeo, "mslug")
        assertEquals("before its set is known", g.key, ScrapeMarks.key(g))
        ArcadeNames.titled(listOf(g))
        val named = ScrapeMarks.key(g)
        assertNotEquals(g.key, named)
        ArcadeNames.titled(listOf(g, game(neogeo, "mslugx")))
        assertEquals("the same names, the same mark", named, ScrapeMarks.key(g))
        val other = game(system("gba"), "Some Game")
        assertEquals(other.key, ScrapeMarks.key(other))
    }

    @Test fun launchBoxIsAskedOnEveryListTheSystemsGamesAreOn() {
        fun row(id: Int, name: String, platform: String) = "<Game><DatabaseID>$id</DatabaseID><Name>$name</Name><Platform>$platform</Platform></Game>"
        val xml = "<LaunchBox>" + row(1, "Metal Slug", "SNK Neo Geo AES") + row(2, "Metal Slug 5", "SNK Neo Geo MVS") + row(3, "Pac-Man", "Arcade") +
            row(4, "The Game", "Arcade") + "<GameAlternateName><DatabaseID>1</DatabaseID><AlternateName>Metal Slug: Super Vehicle-001</AlternateName></GameAlternateName></LaunchBox>"
        LbIndexBuilder(File(dir, "index"), setOf("SNK Neo Geo AES", "SNK Neo Geo MVS", "Arcade")).parse(KXmlParser().apply { setInput(xml.reader()) })
        ArcadeNames.bundled = {
            "mslug\t\tMetal Slug - Super Vehicle-001\nmslug5\t\tMetal Slug 5\nmslug9\t\tMetal Slug 9\npacgal\tpacman\tPac-Gal\npacman\t\tPac-Man\nthegame\t\tThe Game\n".reader().buffered()
        }
        val games = listOf("mslug", "mslug5", "mslug9", "pacgal", "thegame").map { game(neogeo, it) }.let(ArcadeNames::titled)
        val found = LbIndex(File(dir, "index")).find(games.mapNotNull { lbQuery(it, it.lookupNames) }).mapKeys { it.key.substringAfter('/').removeSuffix(".zip") }
        assertEquals(1, found["mslug"]?.id)
        assertEquals("its very name on the second list, not the close one on the first", 2, found["mslug5"]?.id)
        assertFalse("a sequel nobody lists is not the game before it", "mslug9" in found)
        assertEquals("a version of a game has that game's details", 3, found["pacgal"]?.id)
        assertEquals(4, found["thegame"]?.id)
    }

    @Test fun libretrosPicturesGoByTheWholeTitleAndAreLookedForAmongMames() {
        fun list(system: String, vararg names: String) = File(dir, "cache/libretro-2/${system}_Named_Boxarts.txt").apply { parentFile!!.mkdirs() }
            .writeText(LibretroListing(LibretroHost.Server, names.toList()).serialize())
        list("SNK - Neo Geo", "3 Count Bout _ Fire Suplex (NGM-043)(NGH-043)", "Metal Slug X - Super Vehicle-001 (NGM-2500 ~ NGH-2500)")
        list("MAME", "Metal Slug - Super Vehicle-001", "Metal Slug X - Super Vehicle-001 (bootleg)", "Galaga (Midway set 1)", "Galaga (Namco rev. B)")
        list("FBNeo - Arcade Games", "Nothing")
        val art = Libretro(File(dir, "cache"))
        val games = ArcadeNames.titled(listOf("3countb", "mslugx", "mslug", "mslug3").map { game(neogeo, it) }).associateBy { it.stem }
        fun url(g: Game) = art.find(g, MediaKind.Box, Region.US)?.let { java.net.URLDecoder.decode(it, "UTF-8") }?.substringAfter(".com/")
        assertEquals("SNK - Neo Geo/Named_Boxarts/3 Count Bout _ Fire Suplex (NGM-043)(NGH-043).png", url(games.getValue("3countb")))
        assertEquals("SNK - Neo Geo/Named_Boxarts/Metal Slug X - Super Vehicle-001 (NGM-2500 ~ NGH-2500).png", url(games.getValue("mslugx")))
        assertEquals("MAME/Named_Boxarts/Metal Slug - Super Vehicle-001.png", url(games.getValue("mslug")))
        assertNull(url(games.getValue("mslug3")))
        val galaga = ArcadeNames.titled(listOf(game(arcade, "galagamw"))).single()
        assertEquals("the picture of this very set", "MAME/Named_Boxarts/Galaga (Midway set 1).png", url(galaga))
    }

    @Test fun everyArcadeSystemAndNoOther() {
        val all = kotlinx.serialization.json.Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).let { it as kotlinx.serialization.json.JsonObject }
            .getValue("platforms").let { it as kotlinx.serialization.json.JsonArray }.map { it as kotlinx.serialization.json.JsonObject }
        val ids = all.filter { o ->
            fun list(k: String) = (o[k] as? kotlinx.serialization.json.JsonArray).orEmpty().map { (it as kotlinx.serialization.json.JsonPrimitive).content }
            val id = (o.getValue("id") as kotlinx.serialization.json.JsonPrimitive).content
            ArcadeNames.applies(Platform(id, id, id, list("folders"), emptySet(), emptySet(), listOf(id) + list("artIds"), emptyList(), list("aliases").toSet()))
        }.map { (it.getValue("id") as kotlinx.serialization.json.JsonPrimitive).content }.toSet()
        assertEquals(setOf("arcade", "neogeo", "naomi", "atomiswave", "model3", "stv"), ids)
        // The ones ES-DE's lists add.
        for (id in listOf("mame", "fbneo", "cps1", "cps2", "cps3", "model2", "naomi2")) {
            assertTrue(id, ArcadeNames.applies(system(id)))
            assertNotNull(id, ScrapeSystems.launchBox(listOf(id)))
        }
        assertFalse(ArcadeNames.applies(system("neogeocd")))
        assertFalse(ArcadeNames.applies(system("dreamcast")))
    }

    @Test fun theBundledListIsWhole() {
        val lines = File("src/main/assets/arcade-names.tsv").readLines()
        assertTrue(lines.first().startsWith("# MAME "))
        val rows = lines.drop(1).map { it.split('\t') }
        val titles = rows.associate { it[0] to it.getOrElse(2) { "" } }
        assertEquals("each set once", rows.size, titles.size)
        assertTrue(rows.size > 14_000)
        for (r in rows) {
            val parent = r.getOrElse(1) { "" }
            assertTrue(r[0], r.size in 1..4 && r[0] == r[0].lowercase() && (parent.isEmpty() || parent in titles))
            assertTrue(r[0], titles.getValue(r[0]).isNotEmpty() || titles[parent].orEmpty().isNotEmpty())
        }
        assertTrue("no machine's own programs in it", titles.keys.none { it in ArcadeNames.FIRMWARE })
        assertTrue(File("src/main/assets/licenses/BSD-3-Clause-MAME.txt").readText().contains("Redistributions in binary form"))
    }

    // --- Names of older versions of MAME -------------------------------------------------------------------------------

    private fun lists(today: String, old: String) {
        ArcadeNames.bundled = { ("# list\n" + today).reader().buffered() }
        ArcadeNames.oldNames = { ("# old\n" + old).reader().buffered() }
    }

    @Test fun aSetUnderItsOldName() {
        assertEquals("Michael Jackson's Moonwalker", titles(arcade, "moonwalk").getValue("moonwalk"))
        val n = ArcadeNames.of(game(arcade, "moonwalk"))!!
        assertEquals("the file's own name stays the set's", "moonwalk", n.set)
        assertTrue(n.names.contains("Michael Jackson's Moonwalker"))
        assertEquals(n.names, run { titles(arcade, "mwalk"); ArcadeNames.of(game(arcade, "mwalk"))!!.names })
    }

    @Test fun todaysNameWinsOverAnOldOneUsedAgain() {
        lists("kite\t\tKite Fighter\nmoth\t\tMoth Attack", "kite\tmoth\nmth\tmoth")
        assertEquals(mapOf("kite" to "Kite Fighter", "mth" to "Moth Attack"), titles(arcade, "kite", "mth"))
        // The other way round too: known to LaunchBox's list alone.
        launchBox("<MameFile><FileName>mth</FileName><Name>Mammoth</Name></MameFile>")
        assertEquals(mapOf("kite" to "Kite Fighter", "mth" to "Mammoth"), titles(arcade, "kite", "mth"))
    }

    @Test fun anOldNameOfASetInNeitherListStaysAsItIs() {
        lists("moth\t\tMoth Attack", "kite\tkites")
        assertEquals("kite", titles(arcade, "kite").getValue("kite"))
        launchBox("<MameFile><FileName>kites</FileName><Name>Kite Fighter</Name><CloneOf>kitesj</CloneOf><Version>(US)</Version></MameFile>")
        assertEquals("Kite Fighter", titles(arcade, "kite").getValue("kite"))
    }

    @Test fun anOldAndATodaysSetOfOneGameAreToldApart() {
        lists("moth\t\tMoth Attack\t(World)\nmothj\tmoth\t\t(Japan)", "mthj\tmothj")
        assertEquals(mapOf("moth" to "Moth Attack", "mthj" to "Moth Attack (Japan)"), titles(arcade, "moth", "mthj"))
    }

    @Test fun theOldNamesAreNoNamesOfToday() {
        fun lines(f: String) = File("src/main/assets/$f").readLines().filter { !it.startsWith("#") }.map { it.split('\t') }
        val today = lines("arcade-names.tsv").mapTo(HashSet()) { it[0] }
        val old = lines("arcade-old-names.tsv")
        assertTrue(old.size > 1000)
        assertEquals("each once, with nothing but today's name", old.size, old.filter { it.size == 2 && it[0] != it[1] }.map { it[0] }.toSet().size)
        assertEquals(emptyList<String>(), old.map { it[0] }.filter { it in today })
        assertEquals("none leads to another old one", emptyList<String>(), old.map { it[1] }.filter { n -> old.any { it[0] == n } })
    }
}
