package io.github.zahakj.tandem.data

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import okio.Path.Companion.toOkioPath
import okio.buffer

/** Art saved in ROMs, with the games or in a folder picked ([ArtHome]), and moved from one to another ([ArtMover]). Every folder is the test's own. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ArtPlaceTest {
    @get:Rule val tmp = TemporaryFolder()

    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val ds = Platform("nds", "nds", "nds", listOf("nds"), setOf("nds"), emptySet(), listOf("nds"), emptyList())
    private val volume = ArtHome.volumeOf
    private val inPlace = ArtHome.inPlace
    private val oneFile = ArtHome.oneFile
    /** The card is being taken out: its folder is still there, but nothing can be done with it. */
    private var leaving = false
    /** A card: [away] takes it out. */
    private val card by lazy { tmp.newFolder("card") }
    private val games by lazy { File(card, "Games").apply { mkdirs() } }
    private val picked by lazy { File(card, "Art").apply { mkdirs() } }
    private val list get() = Media.list!!

    @Before fun start() {
        Store.init(ctx); Media.init(ctx)
        ArtHome.inPlace = { it.isDirectory && !leaving }
        ArtHome.volumeOf = { p -> File(tmp.root, "card").takeIf { p == it.path || p.startsWith(it.path + "/") } }
        clean()
    }

    @After fun end() { leaving = false; CardLeaving.look(); clean(); ArtHome.volumeOf = volume; ArtHome.inPlace = inPlace; ArtHome.oneFile = oneFile }

    private fun clean() {
        Store.meta.keys.filter { "Moon Hop" in it }.forEach(Store::remove)
        list.clear(emptySet()); Library.romsDir.deleteRecursively(); ArtHome.moved.clear(); FileChecks.clear(); Media.forgetFolders()
        SystemPrefs.update { it.copy(artPlace = "", artPlaces = emptyList(), roots = emptyList()) }
    }

    /** A picture asked for before the card was let go of is not opened after it: a file left open there gets Tandem closed. */
    @Test fun nothingMoreIsOpenedOnACardThatIsLeaving() = kotlinx.coroutines.runBlocking {
        fun file(dir: File) = File(dir, "a.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val loader = coil.ImageLoader.Builder(ctx).build()
        val options = coil.request.Options(ctx)
        suspend fun asked(f: File) = (CardLeaving.Pictures.create(f, options, loader).fetch() as coil.fetch.SourceResult).source
        val there = asked(file(picked)); val inside = asked(file(tmp.newFolder("inside")))
        CardLeaving.leaves(card.path + "/")
        assertTrue(CardLeaving.has(File(picked, "a.png")) && !CardLeaving.has(File(card.path + "2", "a.png")))
        assertTrue(runCatching { there.source().readByteArray() }.isFailure)
        assertEquals(3, inside.source().readByteArray().size)
        // Still on its way out, then back.
        leaving = true; CardLeaving.look(); assertTrue(CardLeaving.has(picked))
        leaving = false; CardLeaving.look(); assertFalse(CardLeaving.has(picked))
        assertEquals(3, asked(File(picked, "a.png")).source().readByteArray().size)
    }

    /** A picture on a card is in memory, and its file closed, before anything of it is decoded; one not on a card is read as ever. */
    @Test fun aPictureOnACardIsReadWholeAndClosed() {
        fun open(f: File) = File("/proc/self/fd").listFiles().orEmpty().count { runCatching { java.nio.file.Files.readSymbolicLink(it.toPath()).toString() }.getOrNull() == f.path }
        val data = ByteArray(700_000) { (it * 31).toByte() }
        val there = File(picked, "big.png").apply { writeBytes(data) }
        val inside = File(tmp.newFolder("in"), "big.png").apply { writeBytes(data) }
        val a = CardLeaving.files.source(there.toOkioPath()); val b = CardLeaving.files.source(inside.toOkioPath())
        assertEquals(0, open(there)); assertEquals(1, open(inside))
        org.junit.Assert.assertArrayEquals(data, a.buffer().readByteArray()); b.close()
    }

    private fun place(id: String) {
        SystemPrefs.update { it.copy(artPlace = id, artPlaces = (it.artPlaces + it.artPlace).filter(String::isNotEmpty).distinct() - id, roots = listOf(games.path)) }
        Media.forgetFolders()
    }

    private fun away(out: Boolean) { File(tmp.root, if (out) "card" else "drawer").renameTo(File(tmp.root, if (out) "drawer" else "card")); FileChecks.clear(); Media.forgetFolders() }

    private fun game(name: String, root: File? = null) = Game(ds, File(root ?: Library.romsDir, "nds/$name.nds"), name, null, root)
    private fun png(color: Int = Color.RED) = ByteArrayOutputStream().also { o -> Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
    private fun rel(f: File?, base: File) = f?.path?.removePrefix(base.path + "/downloaded_media/")
    private fun index() = ArtIndex(ds.artIds, false, Library.roots())
    private fun mover(room: (File) -> Long = { Long.MAX_VALUE / 2 }, inUse: Set<String> = emptySet(), all: List<Game> = emptyList(), quiet: () -> Unit = {}) = ArtMover(
        list, ArtHome.media(), { r, _ -> if (ArtHome.withGames) ArtMover.homes(all)[ArtMover.gameOf(r)] else ArtHome.picked ?: Library.romsDir }, inUse, room, quiet, ArtMove::repoint,
    )

    @Test fun aDownloadGoesToThePlaceChosen() {
        val onCard = game("Moon Hop A", games)
        val main = game("Moon Hop B")
        fun saved(g: Game) = Media.save(g, MediaKind.Box, png(), "SteamGridDB")!!
        // As ever: ROMs, whatever folder the game is in.
        for (g in listOf(onCard, main)) assertEquals("nds/icon/${g.stem}.jpg", rel(saved(g), Library.romsDir))
        place(ArtHome.WITH_GAMES)
        assertEquals("nds/icon/Moon Hop A.jpg", rel(saved(onCard), games))
        assertEquals("nds/icon/Moon Hop B.jpg", rel(saved(main), Library.romsDir))
        // The one in ROMs had its day.
        assertFalse(File(Library.romsDir, "downloaded_media/nds/icon/Moon Hop A.jpg").exists())
        place(picked.path)
        for (g in listOf(onCard, main)) {
            val f = saved(g)
            assertEquals("nds/icon/${g.stem}.jpg", rel(f, picked))
            assertEquals(f, index().find(ArtIndex.Kind.Box, g))
            assertEquals(f, Media.saved(g, MediaKind.Box))
            assertTrue(Media.has(g, MediaKind.Box))
        }
        assertEquals(2, list.files().size)
    }

    /** Two of one name share the picture in ROMs: one getting its own on the card doesn't take the other's. */
    @Test fun aGameOfTheSameNameKeepsItsPicture() {
        val a = game("Moon Hop A", games); val b = Game(ds, File(Library.romsDir, "nds/Moon Hop A.zip"), "Moon Hop A", null, null)
        val was = Media.save(b, MediaKind.Box, png())!!
        val before = Libraries.all
        try {
            Libraries.all = listOf(PlatformLibrary(ds, listOf(a, b), index()))
            place(ArtHome.WITH_GAMES)
            assertEquals("nds/icon/Moon Hop A.jpg", rel(Media.save(a, MediaKind.Box, png(Color.BLUE)), games))
            assertTrue(was.isFile)
        } finally { Libraries.all = before }
    }

    @Test fun aCardThatIsInIsOfferedOnce() {
        val card = "/storage/1234-ABCD/Tandem"
        assertEquals(listOf("", ArtHome.WITH_GAMES, card), io.github.zahakj.tandem.ui.ArtPlaceUi.placesOffered(emptyList(), listOf(card)))
        val mine = "/storage/1234-ABCD/Art"
        assertEquals(listOf("", ArtHome.WITH_GAMES, mine), io.github.zahakj.tandem.ui.ArtPlaceUi.placesOffered(listOf(mine), listOf(card)))
    }

    /** Two short choices would fit on the row, but "Pick a folder…" is only in the picker. */
    @Test fun aRowWithACardMoreOpensThePicker() {
        fun row(extra: Pair<String, () -> Unit>?) = io.github.zahakj.tandem.ui.choice(
            "Save art to", io.github.zahakj.tandem.ui.Glyph.Drive, androidx.compose.ui.graphics.Color.White, options = listOf("" to "ROMs", ArtHome.WITH_GAMES to "Games"), current = "", extra = extra,
        ) {}
        assertTrue(row(null).segmented)
        assertTrue(row("Pick a folder…" to {}).picker)
    }

    @Test fun artInAPlaceUsedBeforeStillShows() {
        val g = game("Moon Hop A")
        place(picked.path)
        val f = Media.save(g, MediaKind.Front, png())!!
        place("")
        assertEquals(f, index().find(ArtIndex.Kind.Front, g))
        assertTrue(Media.has(g, MediaKind.Front))
    }

    @Test fun aChoiceMadeInAnotherPlaceIsReplacedAndPutBack() {
        val g = game("Moon Hop A")
        val first = Media.choose(g, MediaKind.Hero, png(Color.RED))!!.file
        place(picked.path)
        val second = Media.choose(g, MediaKind.Hero, png(Color.BLUE))!!
        assertTrue(second.file.path.startsWith(picked.path))
        assertFalse(first.exists())
        second.undo!!()
        assertTrue(first.isFile); assertFalse(second.file.exists())
        // A scrape leaves it alone, though its own place has nothing.
        Store.update(g.key) { it.copy(lockedFields = setOf(MediaKind.Hero.field)) }
        assertNull(Media.save(g, MediaKind.Hero, png(Color.GREEN)))
    }

    @Test fun withTheCardOutNothingIsSavedElsewhereAndNothingIsForgotten() {
        place(picked.path)
        val g = game("Moon Hop A")
        val f = Media.save(g, MediaKind.Box, png())!!
        Store.update(g.key) { it.copy(box = f.path) }
        away(true)
        val other = game("Moon Hop B")
        assertTrue(ArtHome.away(other))
        assertNull(Media.save(other, MediaKind.Box, png()))
        assertNull(Media.choose(other, MediaKind.Hero, png()))
        assertFalse(File(Library.romsDir, "downloaded_media").exists()); assertFalse(card.exists())
        assertNull(index().find(ArtIndex.Kind.Box, g))
        // It has its cover, on the card; clearing the rest forgets neither it nor whose it is.
        assertTrue(Media.has(g, MediaKind.Box))
        Scraper.clearDownloaded()
        assertEquals(f.path, Store.get(g.key).box)
        away(false)
        assertEquals(f, index().find(ArtIndex.Kind.Box, g))
        assertTrue(list.holds(f))
        assertNotNull(Media.save(other, MediaKind.Box, png()))
    }

    @Test fun aScrapeWaitsForTheCardAndDoesThatGameAgain() = kotlinx.coroutines.runBlocking {
        place(picked.path)
        val g = game("Moon Hop A")
        away(true)
        var waits = 0; var tries = 0
        Scraper.withItsCard(g, { waits++; away(false); leaving = false }) {
            // It goes again as the first try saves.
            if (++tries == 1) leaving = true
            if (Media.save(g, MediaKind.Box, png()) == null && ArtHome.away(g)) throw ArtAway()
        }
        assertEquals(2 to 2, waits to tries)
        assertTrue(File(picked, "downloaded_media/nds/icon/Moon Hop A.jpg").isFile)
        assertFalse(File(Library.romsDir, "downloaded_media").exists())
    }

    @Test fun onlyTandemsOwnDownloadsMove() {
        val g = game("Moon Hop A")
        val box = Media.save(g, MediaKind.Box, png(), "SteamGridDB")!!
        val hero = Media.save(g, MediaKind.Hero, png())!!
        val mine = Media.choose(g, MediaKind.Logo, png())!!.file
        val theirs = File(Library.romsDir, "downloaded_media/nds/fanart/Moon Hop A.png").apply { parentFile!!.mkdirs(); writeBytes(png()) }
        val edited = Media.save(game("Moon Hop B"), MediaKind.Box, png())!!.apply { writeText("another app's") }
        val used = Media.save(game("Moon Hop C"), MediaKind.Box, png())!!
        Store.update(g.key) { it.copy(box = box.path, logo = mine.path, topArt = hero.path, topFrames = mapOf(hero.path to ArtFrame(1.5f, 0f, 0f))) }
        val before = index()
        place(picked.path)
        val date = box.lastModified()
        val m = mover(inUse = setOf(used.path))
        assertEquals(setOf(box, hero), m.plan().map { it.from }.toSet())
        assertEquals(ArtMover.End.Done, m.run(m.plan(), { true }) { _, _ -> })
        val newBox = File(picked, "downloaded_media/nds/icon/Moon Hop A.jpg")
        val newHero = File(picked, "downloaded_media/nds/hero/Moon Hop A.jpg")
        assertEquals(newBox.path, Store.get(g.key).box)
        assertEquals(newHero.path, Store.get(g.key).topArt)
        assertEquals(setOf(newHero.path), Store.get(g.key).topFrames!!.keys)
        assertEquals("SteamGridDB", Media.sourceOf(newBox.path))
        assertTrue(kotlin.math.abs(newBox.lastModified() - date) < 2_000)
        assertTrue(list.holds(newBox)); assertFalse(box.exists()); assertFalse(hero.exists())
        for (f in listOf(mine, theirs, edited, used)) assertTrue(f.path, f.isFile)
        // The library shows them at once, before the next scan, and the same ones after it.
        assertEquals(newBox, before.find(ArtIndex.Kind.Box, g)); assertEquals(newBox, index().find(ArtIndex.Kind.Box, g))
        assertEquals(mine, index().find(ArtIndex.Kind.Logo, g))
        assertTrue(m.plan().isEmpty())
        // And back again.
        place("")
        assertEquals(2, mover().plan().size)
        mover().let { it.run(it.plan(), { true }) { _, _ -> } }
        assertEquals(box.path, Store.get(g.key).box); assertEquals(box, before.find(ArtIndex.Kind.Box, g))
    }

    private fun link(name: String, to: File) = File(tmp.root, name).also { java.nio.file.Files.createSymbolicLink(it.toPath(), to.toPath()) }
    private fun go(m: ArtMover, steps: List<ArtMover.Step> = m.plan()) = ArrayList<Boolean>().also { said -> assertEquals(ArtMover.End.Done, m.run(steps, { true }) { _, ok -> said += ok }) }

    /** Android's storage takes "Roms" and "ROMs" for one folder. This disk doesn't, so a link stands in for the second name. */
    @Test fun aFolderByAnotherNameIsTheSamePlaceAndNothingGoes() {
        val g = game("Moon Hop A")
        val data = png()
        val box = Media.save(g, MediaKind.Box, data, "SteamGridDB")!!
        val saved = box.readBytes()
        Store.update(g.key) { it.copy(box = box.path) }
        val other = link("Roms", Library.romsDir)
        for (at in listOf(other, File(Library.romsDir.parentFile, "Roms"), File(Library.romsDir.parentFile, "roms"))) {
            place(at.path)
            val m = mover()
            assertTrue(at.path, m.plan().isEmpty()); assertEquals(ArtMover.Near.Same, m.near)
            // And if such a step came about all the same, the last look before copying and deleting finds it.
            if (at == other) assertEquals(listOf(false), go(m, listOf(ArtMover.Step(box, File(at, "downloaded_media/nds/icon/${box.name}"), box.length()))))
            assertTrue(at.path, box.isFile); org.junit.Assert.assertArrayEquals(saved, box.readBytes())
            assertEquals(box.path, Store.get(g.key).box); assertTrue(list.holds(box))
        }
        assertEquals(Library.romsDir, ArtHome.known(File(Library.romsDir.parentFile, "Roms")))
    }

    /** One file with two names in two folders: only its number on the storage says so. */
    @Test fun oneFileWithTwoNamesIsNotTwo() {
        val box = Media.save(game("Moon Hop A"), MediaKind.Box, png())!!
        val there = File(picked, "downloaded_media/nds/icon/${box.name}").apply { parentFile!!.mkdirs() }
        java.nio.file.Files.createLink(there.toPath(), box.toPath())
        place(picked.path)
        assertEquals(listOf(false), go(mover()))
        assertTrue(box.isFile); assertTrue(there.isFile); assertTrue(list.holds(box))
    }

    /** The top of a card and a folder on it are two places as good as any; only art inside other art is not touched. */
    @Test fun aFolderInTheOtherIsAPlaceOfItsOwn() {
        val rel = Media.save(game("Moon Hop A"), MediaKind.Box, png())!!.let { rel(it, Library.romsDir)!! }
        var from = Library.romsDir
        for (to in listOf(File(card, "Art"), card, File(card, "Art/More"), File(card, "Art"), File(Library.romsDir, "Art"), Library.romsDir)) {
            to.mkdirs()
            place(if (to == Library.romsDir) "" else to.path)
            assertEquals(to.path, listOf(true), go(mover()))
            assertTrue(to.path, File(to, "downloaded_media/$rel").isFile); assertFalse(from.path, File(from, "downloaded_media/$rel").exists())
            from = to
        }
    }

    @Test fun artInsideOtherArtIsLeftAlone() {
        val box = Media.save(game("Moon Hop A"), MediaKind.Box, png())!!
        for (at in listOf(File(Library.romsDir, "downloaded_media/Art"), File(link("in", Library.romsDir), "downloaded_media/Art"))) {
            place(at.path)
            val m = mover()
            assertTrue(at.path, m.plan().isEmpty()); assertEquals(at.path, ArtMover.Near.Nested, m.near)
            assertTrue(box.isFile)
        }
        // And the other way about: what is in there, to the folder around it.
        val inner = File(Library.romsDir, "downloaded_media/Art").apply { mkdirs() }
        place(inner.path)
        val one = Media.save(game("Moon Hop B"), MediaKind.Box, png())!!
        assertEquals("nds/icon/Moon Hop B.jpg", rel(one, inner))
        place("")
        val m = mover()
        assertTrue(m.plan().none { it.from == one }); assertEquals(ArtMover.Near.Nested, m.near)
        assertTrue(one.isFile)
    }

    @Test fun whenNobodyCanSayThatTheyAreTwoBothStay() {
        val g = game("Moon Hop A")
        val box = Media.save(g, MediaKind.Box, png())!!
        Store.update(g.key) { it.copy(box = box.path) }
        place(picked.path)
        val there = File(picked, "downloaded_media/nds/icon/${box.name}")
        ArtHome.oneFile = { _, _ -> throw java.io.IOException("can't say") }
        repeat(2) {
            assertEquals(listOf(false), go(mover()))
            assertTrue(box.isFile); assertTrue(there.isFile); assertEquals(box.path, Store.get(g.key).box); assertTrue(list.holds(box))
        }
        // Asked again just before the old one goes: it can't be said any more by then.
        ArtHome.oneFile = oneFile
        there.delete()
        var after = false
        ArtHome.oneFile = { a, b -> if (after) throw java.io.IOException("can't say") else oneFile(a, b) }
        val m = mover(quiet = { after = true })
        go(m)
        assertTrue(box.isFile); assertTrue(there.isFile)
        // And once it can be, it moves.
        ArtHome.oneFile = oneFile
        go(mover())
        assertFalse(box.exists()); assertTrue(there.isFile)
    }

    /** What is saved takes the place of the one in another folder, unless that folder is the same one by another name. */
    @Test fun aPictureChosenInAFolderWithTwoNamesStays() {
        val g = game("Moon Hop A")
        val other = link("Roms", Library.romsDir.apply { mkdirs() })
        place(other.path)
        for (i in 0..1) {
            val f = Media.choose(g, MediaKind.Box, png(if (i == 0) Color.RED else Color.BLUE))!!.file
            assertTrue(f.isFile)
            val s = Media.save(game("Moon Hop B"), MediaKind.Hero, png())!!
            assertTrue(s.isFile)
        }
    }

    /** Details that spell the folder another way ("roms") than the disk's own list. */
    private fun spelled(f: File) = f.path.replace(Library.romsDir.path, File(Library.romsDir.parentFile, Library.romsDir.name.lowercase()).path).also { assertTrue(it != f.path) }

    @Test fun aPinSpelledAnotherWayMovesWithItsPicture() {
        val g = game("Moon Hop A")
        val hero = Media.save(g, MediaKind.Hero, png())!!
        Store.update(g.key) { it.copy(hero = spelled(hero), topArt = spelled(hero), topFrames = mapOf(spelled(hero) to ArtFrame(1.5f, 0f, 0f))) }
        place(picked.path)
        assertEquals(listOf(true), go(mover()))
        val now = File(picked, "downloaded_media/nds/hero/${hero.name}").path
        val m = Store.get(g.key)
        assertEquals(listOf(now, now, setOf(now)), listOf(m.hero, m.topArt, m.topFrames!!.keys))
    }

    @Test fun aPinSpelledAnotherWayIsKeptWhenThePictureIsTakenAway() {
        val g = game("Moon Hop A")
        val hero = Media.choose(g, MediaKind.Hero, png())!!.file
        Store.update(g.key) { it.copy(topArt = spelled(hero)) }
        Media.removeOwn(g, MediaKind.Hero)
        assertFalse(hero.exists())
        assertTrue(File(Store.get(g.key).topArt!!).isFile)
    }

    @Test fun aPictureInUseSpelledAnotherWayStays() {
        val box = Media.save(game("Moon Hop A"), MediaKind.Box, png())!!
        place(picked.path)
        assertTrue(mover(inUse = setOf(spelled(box))).plan().isEmpty())
    }

    @Test fun theStoragesOtherNamesAreKnown() {
        val a = File("/storage/emulated/0/ROMs")
        for (b in listOf("/sdcard/ROMs", "/storage/emulated/0/Roms", "/data/media/0/roms", "/mnt/user/0/emulated/0/ROMs", "/storage/self/primary/ROMs", "/storage/emulated/0/x/../ROMs")) assertEquals(b, true, ArtHome.same(a, File(b)))
        assertEquals(true, ArtHome.same(File("/storage/AB12-CD34/Art"), File("/mnt/media_rw/AB12-CD34/art")))
        for (b in listOf("/storage/emulated/0/ROMs2", "/storage/emulated/10/ROMs", "/storage/AB12-CD34/ROMs")) assertTrue(b, ArtHome.same(a, File(b)) != true)
    }

    @Test fun aPickStillShowsOverTheDownloadThatMovedAway() {
        val g = game("Moon Hop A", games)
        Media.save(g, MediaKind.Front, png())
        val mine = Media.choose(g, MediaKind.Front, png(Color.BLUE))!!.file
        for (id in listOf(picked.path, ArtHome.WITH_GAMES)) {
            place(id)
            mover(all = listOf(g)).let { m -> m.run(m.plan(), { true }) { _, moved -> assertTrue(moved) } }
            assertEquals(id, mine, index().find(ArtIndex.Kind.Front, g))
        }
        assertTrue(File(games, "downloaded_media/nds/box2dfront/Moon Hop A.jpg").isFile)
    }

    @Test fun withTheGamesEachGoesToItsOwnFolder() {
        val a = game("Moon Hop A", games); val b = game("Moon Hop B"); val twin = game("Moon Hop C"); val twin2 = Game(ds, File(games, "nds/Moon Hop C.zip"), "Moon Hop C", null, games)
        for (g in listOf(a, b, twin)) Media.save(g, MediaKind.Box, png())
        // Of a game that isn't there now.
        Media.save(game("Moon Hop Gone"), MediaKind.Box, png())
        place(ArtHome.WITH_GAMES)
        assertEquals(listOf(File(games, "downloaded_media/nds/icon/Moon Hop A.jpg")), mover(all = listOf(a, b, twin, twin2)).plan().map { it.to })
    }

    @Test fun aMoveStopsAnywhereAndGoesOn() {
        val all = (1..100).map { game("Moon Hop $it") }
        for (g in all) Media.save(g, MediaKind.Box, png())
        place(picked.path)
        fun everyOneWhole() = all.forEach { g -> assertTrue(g.stem, listOf(Library.romsDir, picked).any { File(it, "downloaded_media/nds/icon/${g.stem}.jpg").isFile }) }
        var n = 0
        val m = mover()
        assertEquals(ArtMover.End.Stopped, m.run(m.plan(), { n++ < 50 }) { _, _ -> })
        everyOneWhole()
        assertEquals(50, m.plan().size)
        // Tandem was closed after a copy, before its original went: that one is only cleared up.
        val half = m.plan().first()
        half.to.parentFile!!.mkdirs(); half.from.copyTo(half.to)
        // The card goes in the middle of it.
        n = 0
        assertEquals(ArtMover.End.CardOut, mover().let { x -> x.run(x.plan(), { if (++n == 10) away(true); true }) { _, _ -> } })
        away(false)
        everyOneWhole()
        n = 0
        assertEquals(ArtMover.End.CardOut, mover().let { x -> x.run(x.plan(), { if (++n == 5) leaving = true; true }) { _, moved -> assertTrue(moved) } })
        leaving = false
        everyOneWhole()
        assertEquals(ArtMover.End.Done, mover().let { x -> x.run(x.plan(), { true }) { _, moved -> assertTrue(moved) } })
        assertEquals(100, list.files().size)
        assertTrue(list.files().all { it.path.startsWith(picked.path) })
        assertFalse(picked.walk().any { it.name.endsWith(".part") })
        assertFalse(File(Library.romsDir, "downloaded_media/nds").exists())
    }

    /** Every screen looks at its games again when files change place: all at once, and in a quiet moment. */
    @Test fun theNewPlacesAreTakenOverTogetherOnceNothingIsPressed() {
        val all = (1..1200).map { game("Moon Hop $it") }
        val png = png()
        for (g in all) Media.save(g, MediaKind.Box, png)
        place(picked.path)
        var quiet = 0
        val m = mover(quiet = {
            quiet++
            assertTrue(all.all { File(Library.romsDir, "downloaded_media/nds/icon/${it.stem}.jpg").isFile })
        })
        assertEquals(ArtMover.End.Done, m.run(m.plan(), { true }) { _, _ -> })
        assertEquals(1, quiet)
        // The card goes while it waits: the art that shows is the old one, and nothing is lost.
        place("")
        val back = mover(quiet = { away(true) })
        assertEquals(ArtMover.End.CardOut, back.run(back.plan(), { true }) { _, _ -> })
        away(false)
        assertTrue(all.all { File(picked, "downloaded_media/nds/icon/${it.stem}.jpg").isFile })
    }

    /** The row stays from start to end (gone for a moment, the highlight jumps to another), and the count on it builds nothing again. */
    @Test fun theRowStaysWhileArtMoves() = kotlinx.coroutines.runBlocking {
        Media.save(game("Moon Hop A"), MediaKind.Box, png())
        place(picked.path)
        val rows = ArrayList<io.github.zahakj.tandem.ui.SettingRow?>()
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val run = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val drawn = Composition(object : AbstractApplier<Unit>(Unit) {
            override fun insertTopDown(index: Int, instance: Unit) {}
            override fun insertBottomUp(index: Int, instance: Unit) {}
            override fun remove(index: Int, count: Int) {}
            override fun move(from: Int, to: Int, count: Int) {}
            override fun onClear() {}
        }, recomposer)
        suspend fun settle() = repeat(30) { Snapshot.sendApplyNotifications(); clock.sendFrame(0L); delay(10) }
        try {
            drawn.setContent { rows += io.github.zahakj.tandem.ui.ArtPlaceUi.look(ArtMove.running) }
            settle()
            assertNotNull(rows.last())
            rows.clear()
            ArtMove.running = true; settle()
            val built = rows.size
            for (n in 1..20) { ArtMove.state = ArtMove.State(20, 1, n); settle() }
            assertEquals(built, rows.size)
            ArtMove.state = null; ArtMove.running = false; settle()
            assertTrue(rows.size > built)
            assertTrue(rows.all { it != null })
        } finally {
            ArtMove.state = null; ArtMove.running = false
            drawn.dispose(); recomposer.cancel(); run.cancel()
        }
    }

    @Test fun aPictureOnTheScreenStaysWhenItsFileMoves() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        io.github.zahakj.tandem.ui.Images.install(ctx)
        val g = game("Moon Hop A")
        val old = Media.save(g, MediaKind.Hero, png())!!
        val new = File(picked, "downloaded_media/nds/hero/${old.name}").apply { parentFile!!.mkdirs(); writeBytes(old.readBytes()); setLastModified(old.lastModified()) }
        val back = { f: File -> listOf(Backdrop(f, Backdrop.Kind.entries.first())) }
        val pick = io.github.zahakj.tandem.ui.ArtPick.choose(back(old), 1280, 960)!!
        assertNull(io.github.zahakj.tandem.ui.ArtPick.cached(back(new), 1280, 960))
        val cache = coil.Coil.imageLoader(ctx).memoryCache!!
        val seen = coil.memory.MemoryCache.Value(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))
        val shapes = listOf("sized:%s#0", "cover:%s:64x96#0", "blur:%s@0", "framed:%s:0:small", "%s@0")
        for (k in shapes) cache[coil.memory.MemoryCache.Key(k.format(old.path))] = seen
        ArtMove.repoint(mapOf(old to new))
        val now = io.github.zahakj.tandem.ui.ArtPick.cached(back(new), 1280, 960)!!
        assertEquals(new.path, now.file.path)
        assertEquals(pick.align, now.align)
        for (k in shapes) assertNotNull(k, cache[coil.memory.MemoryCache.Key(k.format(new.path))])
        cache.clear()
    }

    @Test fun theOtherScreenFollowsTheRowToItsEnd() {
        fun said(value: String, a: String) = io.github.zahakj.tandem.Selected.Setting("Move downloaded art", value, null, androidx.compose.ui.graphics.Color.White, a)
        val moving = said("Moving", "Stop")
        val done = said("3 files moved", "Do it")
        assertTrue(io.github.zahakj.tandem.ui.follows(moving, moving, done))
        // In place: neither the start nor the end is another page to fade to.
        assertEquals(io.github.zahakj.tandem.ui.samePage(moving), io.github.zahakj.tandem.ui.samePage(done))
        assertFalse(io.github.zahakj.tandem.ui.follows(done, moving, done))
        // Something else of that name is spoken of, with a button of its own: it stays.
        assertFalse(io.github.zahakj.tandem.ui.follows(said("Card", "Choose"), moving, done))
    }

    @Test fun roomIsLookedAtFirstAndSomethingElseThereStays() {
        val g = game("Moon Hop A")
        val f = Media.save(g, MediaKind.Box, png())!!
        place(picked.path)
        assertTrue(mover(room = { 1000 }).let { it.missing(it.plan()) } > 0)
        assertEquals(0, mover().let { it.missing(it.plan()) })
        val there = File(picked, "downloaded_media/nds/icon/Moon Hop A.jpg").apply { parentFile!!.mkdirs(); writeText("theirs") }
        mover().let { m -> m.run(m.plan(), { true }) { _, moved -> assertFalse(moved) } }
        assertEquals("theirs", there.readText()); assertTrue(f.isFile)
    }

    @Test fun picturesNamedInTheSettingsAreFound() {
        val text = """{"iconFile":"/x/downloaded_media/nds/icon/Moon \"Hop\".png","wall":"file:/x/downloaded_media/a.jpg","n":"downloaded_media"}"""
        assertEquals(setOf("/x/downloaded_media/nds/icon/Moon \"Hop\".png", "/x/downloaded_media/a.jpg"), ArtMover.named(sequenceOf(text)))
    }

    /** Memory cards keep the hour without its zone. */
    @Test fun aCardFromAnotherTimeZoneIsStillKnown() {
        val f = Media.save(game("Moon Hop A"), MediaKind.Box, png())!!
        val was = f.lastModified()
        f.setLastModified(was + 3 * 3_600_000)
        assertFalse(list.holds(f))
        place(picked.path)
        val on = Media.save(game("Moon Hop B"), MediaKind.Box, png())!!
        val then = on.lastModified()
        on.setLastModified(then - 5 * 3_600_000 - 1_000); assertTrue(list.holds(on))
        on.setLastModified(then + 100_000); assertFalse(list.holds(on))
    }
}
