package io.github.zahakj.tandem.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The switches for what ES-DE and Cocoon give: off is neither read nor shown, no file is touched, on brings it back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TakingTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val top by lazy { File(ctx.cacheDir, "taking").apply { deleteRecursively(); mkdirs() } }
    private val media get() = File(top, "ES-DE/downloaded_media")
    private val roms get() = Library.romsDir
    private val aside get() = File(top, "aside.json")
    private val p = Platform("c64", "c64", "c64", listOf("c64"), setOf("rom"), emptySet(), listOf("c64"), emptyList(), emptySet())
    private val kite by lazy { Game(p, File(roms, "c64/Kite.rom"), "Kite", null) }
    private val before = EsDe.storages
    private var tick = System.currentTimeMillis()

    @Before fun set() {
        Store.init(ctx); SystemPrefs.init(ctx); Media.init(ctx)
        SystemPrefs.update { SystemsData() }
        Store.remove(kite.key)
        roms.deleteRecursively(); roms.mkdirs()
        EsDe.storages = { listOf(top) }; EsDePictures.reset(); EsDePictures.changed = {}; FileChecks.clear(); Media.forgetFolders()
    }
    @After fun unset() {
        SystemPrefs.update { SystemsData() }; Store.remove(kite.key); roms.deleteRecursively(); top.deleteRecursively()
        EsDe.storages = before; EsDe.media = emptyList(); EsDePictures.reset(); ScanCache.remember("es-de:media", emptyList())
    }

    private fun put(f: File, text: String = "x") = f.apply { parentFile!!.mkdirs(); writeText(text) }
    private fun switch(c: (SystemsData) -> SystemsData) = SystemPrefs.update(c)
    private fun library(quick: Boolean = false): PlatformLibrary {
        tick += 5_000
        for (d in listOf(top, roms)) d.walk().filter { it.isDirectory }.forEach { it.setLastModified(tick) }
        FileChecks.clear(); EsDe.find(quick)
        return PlatformLibrary(p, listOf(kite), ArtIndex(p.artIds, quick, listOf(roms), esde = { EsDe.of(p, listOf(File(roms, "c64")), listOf(roms), quick) }))
    }
    private fun files() = listOf(top, roms).flatMap { d -> d.walk().filter { it.isFile && it != aside }.map { it.path to it.readText() } }.toSet()
    private fun settle(): Boolean = Taking.settle(aside, listOf(library())).also { FileChecks.clear() }

    @Test fun esDesPicturesAndVideosEachOnTheirOwn() {
        val cover = put(File(media, "c64/covers/Kite.png")); val clip = put(File(media, "c64/videos/Kite.mp4"))
        val all = files()
        val l = library()
        assertEquals(cover, l.box(kite)); assertEquals(clip, l.art.esde(EsDeKind.Video, kite))
        switch { it.copy(esDePictures = false) }
        assertNull("at once, before any scan", l.box(kite))
        for (quick in listOf(false, true)) library(quick).let { assertNull(it.box(kite)); assertTrue(it.everyPicture(kite).isEmpty()); assertEquals(clip, it.art.esde(EsDeKind.Video, kite)) }
        switch { it.copy(esDeVideos = false) }
        assertNull(l.art.esde(EsDeKind.Video, kite))
        assertNull("nothing of ES-DE's is read at all", EsDe.of(p, emptyList(), emptyList(), false))
        switch { SystemsData() }
        library().let { assertEquals(cover, it.box(kite)); assertEquals(clip, it.art.esde(EsDeKind.Video, kite)) }
        assertEquals(all, files())
    }

    @Test fun anIndexKeptFromTheLastScanFollowsTheSwitches() {
        put(kite.file); put(File(roms, "downloaded_media/c64/icon/Kite.png"))
        library()
        fun box() = Library.scan(listOf(p), keep = true).first { it.platform.id == "c64" }.let { l -> l.box(l.games.single()) }
        assertNotNull(box())
        switch { it.copy(cocoonArt = false) }
        assertNull("no folder changed, only the switch", box())
        switch { it.copy(cocoonArt = true) }
        assertNotNull(box())
    }

    @Test fun whatIsOffIsForgottenByTheScanCacheToo() {
        put(File(media, "c64/covers/Kite.png")); put(File(media, "c64/videos/Kite.mp4"))
        library()
        assertTrue(ScanCache.knows(File(media, "c64/covers")))
        switch { it.copy(esDePictures = false) }
        Taking.forgetListings()
        assertFalse(ScanCache.knows(File(media, "c64/covers"))); assertTrue(ScanCache.knows(File(media, "c64/videos")))
    }

    /** A picture on screen is looked up again in the new library, not in the old one while the scan still runs. */
    @Test fun picturesOnScreenAreLookedUpAgainOnceTheScanIsUp() {
        fun shown() = io.github.zahakj.tandem.inside.GamePictures.revision
        Taking.landed(Taking.turn)
        val before = shown()
        val running = Taking.turn
        Taking.change(ctx) { it.copy(cocoonArt = false) }
        val by = System.currentTimeMillis() + 10_000
        while (Taking.turn == running && System.currentTimeMillis() < by) Thread.sleep(10)
        assertEquals("not before a scan is up", before, shown())
        Taking.landed(running)
        assertEquals("a scan begun before the switch has the old art", before, shown())
        assertEquals("nor are clips", running, Taking.seen)
        Taking.landed(Taking.turn)
        assertEquals(before + 1, shown())
        Taking.landed(Taking.turn)
        assertEquals("once is enough", before + 1, shown())
        assertEquals("clips too", Taking.turn, Taking.seen)
        io.github.zahakj.tandem.inside.GamePictures.shownAnew()
        assertEquals("a picture found for a game starts no clip anew", Taking.turn, Taking.seen)
    }

    @Test fun otherAppsArtGoesAndTandemsAndTheChosenStay() {
        val cocoons = put(File(roms, "downloaded_media/c64/icon/Kite.png"))
        val hero = put(File(roms, "downloaded_media/c64/hero/Kite.png")); val logo = File(roms, "downloaded_media/c64/icon/Kite__tandem.png")
        switch { it.copy(cocoonArt = false) }
        library().let { assertNull(it.box(kite)); assertNull(it.hero(kite)) }
        assertFalse("a scrape gets its own", Media.has(kite, MediaKind.Box))
        assertNotNull(Media.list).also { Media.list!!.add(hero) }
        assertEquals("Tandem's own download", hero, library().hero(kite))
        put(logo)
        assertEquals("one chosen in Tandem", logo, library().box(kite)); logo.delete()
        Store.update(kite.key) { it.copy(box = cocoons.path, lockedFields = setOf(MediaKind.Box.field)) }
        settle()
        assertEquals("one chosen from the other app's", cocoons, library().box(kite))
        Store.update(kite.key) { it.copy(lockedFields = emptySet()) }; aside.delete()
        settle()
        assertNull(Store.get(kite.key).box); assertNull(library().box(kite)); assertTrue(cocoons.isFile)
        switch { it.copy(cocoonArt = true) }
        settle()
        assertEquals(cocoons, library().box(kite))
    }

    @Test fun esDesFoldersInTandemsPlaceAreEsDes() {
        val shared = File(roms, "downloaded_media")
        put(File(top, "ES-DE/settings/es_settings.xml"), "<string name=\"MediaDirectory\" value=\"${shared.path}\" />")
        val cover = put(File(shared, "c64/covers/Kite.png")); val icon = put(File(shared, "c64/icon/Kite.png"))
        assertEquals(icon, library().box(kite))
        switch { it.copy(cocoonArt = false) }
        assertEquals("ES-DE's is still on", cover, library().box(kite))
        switch { it.copy(cocoonArt = true, esDePictures = false) }
        assertEquals(listOf(icon), library().everyPicture(kite))
    }

    @Test fun detailsGoAndComeBackAndThePlayersOwnStay() {
        put(File(top, "ES-DE/gamelists/c64/gamelist.xml"), "<gameList><game><path>./Kite.rom</path><name>Kite Deluxe</name><desc>A kite.</desc><developer>Kite Works</developer><favorite>true</favorite><playcount>4</playcount></game></gameList>")
        val all = files()
        Importer.importAll(listOf(library()), firstTime = true)
        Store.update(kite.key) { it.copy(developer = "Mine", publisher = "Scraped") }
        switch { it.copy(esDeDetails = false) }
        settle()
        Store.get(kite.key).let { m ->
            assertNull(m.title); assertNull(m.description); assertEquals("Mine", m.developer); assertEquals("Scraped", m.publisher)
            assertTrue(m.favorite); assertEquals(4, m.playCount)
        }
        assertEquals("an import brings nothing either", 0, Importer.importAll(listOf(library())).games)
        // Another source filled the gap meanwhile, and the player wrote a name.
        Store.update(kite.key) { it.copy(title = "My kite", lockedFields = setOf(MetaField.TITLE), description = "From elsewhere.") }
        settle()
        switch { it.copy(esDeDetails = true) }
        settle()
        Store.get(kite.key).let { m -> assertEquals("My kite", m.title); assertEquals("A kite.", m.description); assertEquals("Mine", m.developer) }
        assertEquals(all, files())
    }

    private val list get() = File(top, "ES-DE/gamelists/c64/gamelist.xml")
    private fun imported() { put(list, "<gameList><game><path>./Kite.rom</path><name>Kite Deluxe</name><desc>A kite.</desc></game></gameList>"); Importer.importAll(listOf(library()), firstTime = true) }

    @Test fun aListThatIsAwayGivesItsDetailsBackWhenItIsHereAgain() {
        imported()
        switch { it.copy(esDeDetails = false) }; settle()
        Store.update(kite.key) { it.copy(description = "From elsewhere.") }
        val away = File(top, "away.xml"); list.renameTo(away)
        switch { it.copy(esDeDetails = true) }; settle()
        assertEquals("From elsewhere.", Store.get(kite.key).description)
        away.renameTo(list)
        assertTrue(settle())
        assertEquals("A kite.", Store.get(kite.key).description); assertEquals("Kite Deluxe", Store.get(kite.key).title)
        assertFalse("done once, then left alone", settle())
    }

    @Test fun detailsFromSeveralListsAllComeBack() {
        val beside = put(File(roms, "c64/gamelist.xml"), "<gameList><game><path>./Kite.rom</path><name>Kite</name></game></gameList>")
        put(list, "<gameList><game><path>./Kite.rom</path><name>Kite Deluxe</name><desc>A kite.</desc><developer>Kite Works</developer></game></gameList>")
        Importer.importAll(listOf(library()), firstTime = true)
        val had = Store.get(kite.key)
        assertEquals("Kite", had.title); assertEquals("A kite.", had.description)
        switch { it.copy(esDeDetails = false) }; settle()
        assertNull(Store.get(kite.key).title); assertNull(Store.get(kite.key).description)
        // One of the two is away: what the other has comes, the rest when it is here again.
        val away = File(top, "away.xml"); list.copyTo(away); list.delete()
        switch { it.copy(esDeDetails = true) }; settle()
        assertEquals("Kite", Store.get(kite.key).title); assertNull(Store.get(kite.key).description)
        away.copyTo(list); settle()
        assertEquals(had, Store.get(kite.key)); assertTrue(beside.isFile)
        assertFalse(settle())
    }

    @Test fun aFlipTheAppWasEndedInIsFinishedByTheNextScan() {
        imported()
        switch { it.copy(esDeDetails = false) }
        assertFalse("no library yet: nothing is done, and nothing is said to be", Taking.settle(aside, emptyList()))
        assertFalse(aside.exists())
        assertTrue(settle()); assertNull(Store.get(kite.key).title)
        assertFalse(settle())
        // Ended after the notes were written and before the details went: both are there, and it is done again.
        val m = Store.get(kite.key)
        aside.writeText(aside.readText().replace("\"switches\":[true,true,true,false,true]", "\"switches\":[true,true,true,true,true]"))
        Store.update(kite.key) { it.copy(title = "Kite Deluxe") }
        assertTrue(settle()); assertEquals(m.title, Store.get(kite.key).title)
        switch { it.copy(esDeDetails = true) }
        assertTrue(settle()); assertEquals("Kite Deluxe", Store.get(kite.key).title); assertEquals("A kite.", Store.get(kite.key).description)
    }

    @Test fun oneSwitchFillsInNothingOfTheOthers() {
        imported()
        Store.update(kite.key) { GameMeta() }
        switch { it.copy(esDeVideos = false) }; settle()
        switch { it.copy(esDeVideos = true) }; settle()
        assertNull("details the player cleared stay cleared", Store.get(kite.key).title)
    }

    @Test fun picturesAListKeepsBesideTheGamesGoAndComeBackToo() {
        val pic = put(File(roms, "c64/media/kite-box.png"))
        put(File(roms, "c64/gamelist.xml"), "<gameList><game><path>./Kite.rom</path><image>./media/kite-box.png</image></game></gameList>")
        Importer.importAll(listOf(library()), firstTime = true)
        assertEquals(pic, library().box(kite))
        switch { it.copy(esDePictures = false) }; settle()
        assertNull(Store.get(kite.key).box); assertNull(library().box(kite)); assertTrue(pic.isFile)
        switch { it.copy(esDePictures = true) }; settle()
        assertEquals(pic, library().box(kite))
    }
}
