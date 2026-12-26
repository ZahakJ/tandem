package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Backdrop
import io.github.zahakj.tandem.DeletePlanner
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.text.Normalizer

/** ES-DE's pictures, read in ES-DE's own folders: where they are, whose they are, and that nothing there is touched. */
class EsDeTest {
    @get:Rule val tmp = TemporaryFolder()

    private val internal by lazy { tmp.newFolder("internal") }
    private val roms by lazy { File(internal, "ROMs").apply { mkdirs() } }
    private val esde by lazy { File(internal, "ES-DE").apply { mkdirs() } }
    private val media get() = File(esde, "downloaded_media")
    private var tops: List<File> = emptyList()
    private val before = EsDe.storages

    @Before fun set() { tops = listOf(internal); EsDe.storages = { tops }; EsDePictures.reset(); EsDePictures.changed = {}; FileChecks.clear() }
    @After fun unset() { EsDe.storages = before; EsDe.media = emptyList(); EsDePictures.reset(); ScanCache.remember("es-de:media", emptyList()) }

    private fun system(id: String, vararg more: String, aliases: Set<String> = emptySet(), art: List<String> = listOf(id)) =
        Platform(id, id, id, listOf(id) + more, setOf("rom"), emptySet(), art, emptyList(), aliases)
    private val c64 = system("c64")

    private fun put(f: File, text: String = "a picture"): File = f.apply { parentFile!!.mkdirs(); writeText(text) }
    private fun art(path: String, text: String = "a picture", base: File = media) = put(File(base, path), text)
    private fun game(path: String, p: Platform = c64, discs: List<File> = emptyList()): Game {
        val f = File(roms, "${p.folders.first()}/$path")
        return Game(p, f, f.nameWithoutExtension, null, discs = discs)
    }
    /** What a scan makes of the folders as they are now. */
    private fun index(p: Platform = c64, quick: Boolean = false, roots: List<File> = listOf(roms), folders: List<File> = p.folders.map { File(roms, it) }): ArtIndex {
        if (!quick) touchAll()
        EsDe.find(quick)
        return ArtIndex(p.artIds, quick, roots, roms, esde = { EsDe.of(p, folders, roots, quick) })
    }
    private fun lib(g: Game, p: Platform = c64, index: ArtIndex = index(p)) = PlatformLibrary(p, listOf(g), index)
    private fun settings(value: String?, raw: String? = null) = put(
        File(esde, "settings/es_settings.xml"),
        raw ?: ("<?xml version=\"1.0\"?>\n<bool name=\"A\" value=\"true\" />\n<string name=\"Language\" value=\"\" />\n" +
            (if (value == null) "" else "<string name=\"MediaDirectory\" value=\"$value\" />\n") + "<string name=\"ROMDirectory\" value=\"/x\" />\n"),
    )
    private var clock = System.currentTimeMillis()
    /** Folder dates here can be a tick apart; on a handheld a scrape and a scan never are. */
    private fun touchAll() { clock += 5_000; tmp.root.walk().onEnter { !Files.isSymbolicLink(it.toPath()) }.filter { it.isDirectory }.forEach { it.setLastModified(clock) } }

    // --- Where ----------------------------------------------------------------------------------------------------

    @Test fun readsTheUsualFolder() {
        val f = art("c64/covers/Kite.png")
        val l = lib(game("Kite.rom"))
        assertEquals(f, l.box(game("Kite.rom")))
    }

    @Test fun blankOrMissingSettingIsTheUsualFolder() {
        art("c64/covers/Kite.png")
        for (value in listOf("", null, "   ")) { settings(value); assertEquals("[$value]", listOf(media), EsDe.find(false)) }
        for (raw in listOf("", "<?xml", "<string name=\"MediaDirectory\" value=\"/som", "not xml at all \u0000\u0001 <<<>>>", "<string name=\"MediaDirectory\"/>")) {
            settings(null, raw); assertEquals("[$raw]", listOf(media), EsDe.find(false))
        }
    }

    @Test fun aSetFolderIsRead() {
        val own = File(internal, "My Media & more").apply { mkdirs() }
        for (value in listOf(own.path, own.path + "/", "~/My Media & more", "/sdcard/My Media & more/", "/storage/self/primary/My Media & more")) {
            settings(value.replace("&", "&amp;"))
            assertEquals("[$value]", listOf(own.path), EsDe.find(false).map { it.path })
        }
        settings(own.path.replace("&", "&#x26;")); assertEquals(own.path, EsDe.find(false).single().path)
    }

    @Test fun aFolderThatMakesNoSenseHereFallsBack() {
        media.mkdirs()
        for (value in listOf("%ESPATH%/media", "%ROMPATH%/media", "media", "C:\\Games\\media", File(internal, "gone").path, "/")) {
            settings(value); assertEquals("[$value]", listOf(media), EsDe.find(false))
        }
    }

    @Test fun hugeSettingsAreLeftAlone() {
        media.mkdirs()
        settings(null, "<string name=\"MediaDirectory\" value=\"/x\" />" + " ".repeat(3 shl 20))
        assertNull(EsDe.setting(File(esde, "settings/es_settings.xml")))
        assertEquals(listOf(media), EsDe.find(false))
    }

    /** ES-DE saves its settings while Tandem looks: the folder named before still counts. */
    @Test fun halfWrittenSettingsKeepTheFolder() {
        val own = File(internal, "Media").apply { mkdirs() }; media.mkdirs()
        settings(own.path); assertEquals(listOf(own), EsDe.find(false))
        settings(null, "<?xml version=\"1.0\"?>\n<bool name=\"A\" val"); assertEquals(listOf(own), EsDe.find(false))
        settings(""); assertEquals(listOf(media), EsDe.find(false))
    }

    @Test fun aCardTakenOutAndPutBack() {
        val card = tmp.newFolder("card")
        tops = listOf(internal, card)
        val there = File(card, "Media")
        art("c64/covers/Kite.png", base = there)
        settings(there.path)
        val g = game("Kite.rom")
        assertEquals("Kite.png", index().find(ArtIndex.Kind.Box, g)?.name)
        val away = File(tmp.root, "away")
        assertTrue(there.renameTo(away)); FileChecks.clear(); EsDePictures.reset()
        assertNull(index().find(ArtIndex.Kind.Box, g))
        assertTrue(away.renameTo(there)); EsDePictures.reset()
        assertEquals("Kite.png", index().find(ArtIndex.Kind.Box, g)?.name)
    }

    @Test fun esDeOnACard() {
        val card = tmp.newFolder("card"); tops = listOf(internal, card)
        val f = art("c64/covers/Kite.png", base = File(card, "ES-DE/downloaded_media"))
        assertEquals(f, index().find(ArtIndex.Kind.Box, game("Kite.rom")))
        val first = art("c64/covers/Kite.png")
        assertEquals("internal storage first", first, index().find(ArtIndex.Kind.Box, game("Kite.rom")))
    }

    @Test fun installedLaterAndRemoved() {
        val g = game("Kite.rom")
        assertNull(index().find(ArtIndex.Kind.Box, g))
        val was = ScanCache.generation
        art("c64/covers/Kite.png")
        assertEquals("Kite.png", index().find(ArtIndex.Kind.Box, g)?.name)
        assertTrue("the library is put up anew", ScanCache.generation != was)
        esde.deleteRecursively(); EsDePictures.reset()
        assertNull(index().find(ArtIndex.Kind.Box, g))
        assertTrue(EsDe.media.isEmpty())
    }

    @Test fun aFolderThatCannotBeRead() {
        art("c64/covers/Kite.png")
        media.setReadable(false); assumeTrue(!media.canRead())
        try { assertNull(index().find(ArtIndex.Kind.Box, game("Kite.rom"))) } finally { media.setReadable(true) }
        val covers = File(media, "c64/covers"); covers.setReadable(false)
        try { assertNull(index().find(ArtIndex.Kind.Box, game("Kite.rom"))) } finally { covers.setReadable(true) }
        assertEquals("Kite.png", index().find(ArtIndex.Kind.Box, game("Kite.rom"))?.name)
    }

    /** ES-DE set to the folder Tandem saves in: one copy of each picture, and what only ES-DE has is found too. */
    @Test fun setToTandemsOwnFolder() {
        val own = File(roms, "downloaded_media").apply { mkdirs() }
        settings(own.path)
        val cover = art("c64/covers/Kite.png", base = own); val fan = art("c64/fanart/Kite.jpg", base = own)
        val sub = art("c64/covers/Hacks/Moth.png", base = own); val mix = art("c64/miximages/Owl.png", base = own)
        val i = index()
        assertEquals(listOf(cover, fan), i.every(game("Kite.rom")))
        assertEquals(sub, i.find(ArtIndex.Kind.Box, game("Hacks/Moth.rom")))
        assertEquals(mix, i.standIn(game("Owl.rom")))
    }

    @Test fun setToAGameFolder() {
        settings(roms.path)
        val f = art("c64/covers/Kite.png", base = roms)
        assertEquals(listOf(f), index().every(game("Kite.rom")))
    }

    @Test fun linksAreNotFollowed() {
        val f = art("c64/covers/Hacks/Kite.png")
        Files.createSymbolicLink(File(media, "c64/covers/Hacks/again").toPath(), File(media, "c64/covers").toPath())
        Files.createSymbolicLink(File(media, "c64/covers/up").toPath(), media.toPath())
        assertEquals(listOf(f), index().every(game("Hacks/Kite.rom")))
        assertEquals(listOf(f), index(quick = true).every(game("Hacks/Kite.rom")))
    }

    // --- Whose ----------------------------------------------------------------------------------------------------

    @Test fun systemsByEitherName() {
        val n3ds = system("n3ds", "3ds", aliases = setOf("3ds"), art = listOf("n3ds", "3ds"))
        val md = system("genesis", "megadrive", "md", aliases = setOf("megadrive"), art = listOf("genesis", "megadrive"))
        for ((p, name) in listOf(n3ds to "n3ds", n3ds to "3ds", md to "megadrive", md to "genesis", md to "MegaDrive")) {
            media.deleteRecursively(); EsDePictures.reset()
            val f = art("$name/covers/Kite.png")
            assertEquals(name, f, index(p).find(ArtIndex.Kind.Box, game("Kite.rom", p)))
        }
    }

    @Test fun namesAsPeopleWriteThem() {
        val e = "Pok\u00e9 Caf\u00e9"
        val names = listOf(
            "H.E.R.O.", "Kite__two", "Kite (Europe) [!]", "Salt & Sand", "\u0637\u0627\u0626\u0631 \u0627\u0644\u0648\u0631\u0642", "\u7d19\u98db\u884c\u6a5f \u30ac\u30a4\u30c9",
            e, "KITE upper", "Kite v1.2", "Kite's #1 100%", "\u0130zmir", "...And Kite",
        )
        for (n in names) for (saved in listOf(n, Normalizer.normalize(n, Normalizer.Form.NFD))) {
            media.deleteRecursively(); EsDePictures.reset()
            val f = art("c64/covers/$saved.png"); art("c64/covers/Kite.png"); art("c64/covers/Kite v1.png")
            assertEquals(n, f, index().find(ArtIndex.Kind.Box, game("$n.rom")))
            assertEquals("$n, the other way round", f, index().find(ArtIndex.Kind.Box, game(Normalizer.normalize(n, Normalizer.Form.NFD) + ".rom")))
        }
        assertEquals("Kite.png", index().find(ArtIndex.Kind.Box, game("Kite.rom"))?.name)
        assertEquals("Kite.png", index().find(ArtIndex.Kind.Box, game("KITE.rom"))?.name)
    }

    @Test fun aLongerNameIsAnotherGame() {
        art("c64/covers/Kite 2.png"); art("c64/covers/Kite.2.png"); art("c64/covers/Kites.png")
        assertNull(index().find(ArtIndex.Kind.Box, game("Kite.rom")))
    }

    @Test fun theSameNameInTwoFolders() {
        val top = art("c64/covers/Kite.png"); val hack = art("c64/covers/Hacks/Kite.png"); val deep = art("c64/screenshots/Hacks/More/Kite.png")
        val i = index()
        assertEquals(top, i.find(ArtIndex.Kind.Box, game("Kite.rom")))
        assertEquals(hack, i.find(ArtIndex.Kind.Box, game("Hacks/Kite.rom")))
        assertNull("nothing of the others'", i.find(ArtIndex.Kind.Box, game("Demos/Kite.rom")))
        assertNull(i.esde(EsDeKind.Shot, game("Kite.rom")))
        assertNull(i.esde(EsDeKind.Shot, game("Hacks/Kite.rom")))
        assertEquals(deep, i.esde(EsDeKind.Shot, game("Hacks/More/Kite.rom")))
    }

    @Test fun foldersThatAreGames() {
        val f = art("c64/covers/Kite.m3u.png")
        assertEquals(f, index().find(ArtIndex.Kind.Box, game("Kite.m3u/Kite.m3u")))
        val mirrored = art("c64/covers/Multi/Moth/Moth.png")
        assertEquals(mirrored, index().find(ArtIndex.Kind.Box, game("Multi/Moth/Moth.m3u")))
        val disc = art("c64/covers/Owl (Disc 1).png")
        val g = game("Owl.m3u", discs = listOf(File(roms, "c64/Owl (Disc 1).rom"), File(roms, "c64/Owl (Disc 2).rom")))
        assertEquals(disc, index().find(ArtIndex.Kind.Box, g))
    }

    // --- Which ----------------------------------------------------------------------------------------------------

    @Test fun whatWasThereStays() {
        val card = tmp.newFolder("cardgames")
        art("c64/covers/Kite.png"); art("c64/fanart/Kite.jpg"); art("c64/marquees/Kite.png")
        val inRoms = put(File(roms, "downloaded_media/c64/covers/Kite.png"))
        val shot = put(File(roms, "downloaded_media/c64/screenshots/Kite.png"))
        val g = game("Kite.rom")
        val i = index(roots = listOf(roms, card))
        assertEquals(inRoms, i.find(ArtIndex.Kind.Box, g))
        assertEquals("a screenshot was the hero, and stays it", shot, i.find(ArtIndex.Kind.Hero, g))
        assertEquals(listOf(shot), i.wides(g))
        val own = put(File(card, "downloaded_media/c64/covers/Kite.png"))
        assertEquals(own, index(roots = listOf(roms, card)).find(ArtIndex.Kind.Box, g.copy(root = card)))
    }

    @Test fun eachKindInItsPlace() {
        val g = game("Kite.rom")
        val all = EsDeKind.entries.associateWith { art("c64/${it.dir}/Kite.${it.exts.first()}") }
        val l = lib(g)
        assertEquals(all[EsDeKind.Cover], l.box(g))
        assertEquals(all[EsDeKind.Fanart], l.hero(g))
        assertEquals(listOf(all[EsDeKind.Fanart], all[EsDeKind.Title], all[EsDeKind.Shot]), l.art.wides(g))
        assertEquals(all[EsDeKind.Logo], l.art.find(ArtIndex.Kind.Logo, g))
        assertEquals(all[EsDeKind.Video], l.art.esde(EsDeKind.Video, g))
        assertEquals(all[EsDeKind.Manual], l.art.esde(EsDeKind.Manual, g))
        assertEquals("each picture once", all.filterKeys { it.picture }.values.toList(), l.art.every(g))
    }

    @Test fun aMixStandsInOnlyWithoutACover() {
        val g = game("Kite.rom")
        val mix = art("c64/miximages/Kite.png")
        assertEquals(mix, lib(g).box(g))
        val box = art("c64/3dboxes/Kite.png")
        assertEquals(box, lib(g).box(g))
        val cover = put(File(roms, "downloaded_media/c64/icon/Kite.png"))
        assertEquals(cover, lib(g).box(g))
    }

    @Test fun subfoldersKnowTheirKind() {
        val f = art("c64/fanart/Hacks/Kite.jpg")
        val g = game("Hacks/Kite.rom")
        assertEquals("fanart", index().let { EsDe.artFolder(f) })
        assertEquals(Backdrop.Kind.Key, lib(g).backdrops(g).first().kind)
    }

    // --- Files ----------------------------------------------------------------------------------------------------

    @Test fun emptyFilesAreNoPictures() {
        art("c64/covers/Kite.jpg", ""); val good = art("c64/covers/Kite.png")
        assertEquals(good, index().find(ArtIndex.Kind.Box, game("Kite.rom")))
        good.writeText(""); EsDePictures.reset()
        assertNull(index().find(ArtIndex.Kind.Box, game("Kite.rom")))
    }

    @Test fun onlyPicturesAndNoCleanUps() {
        art("c64/covers/.nomedia", ""); art("c64/covers/Kite.txt"); art("c64/covers/.Kite.png"); art("c64/covers/Kite.png.part")
        art("CLEANUP/2026-01-02_101010/c64/covers/Kite.png"); art("c64/covers/CLEANUP/Kite.png"); art("c64/custom/Kite.png")
        assertTrue(index().every(game("Kite.rom")).isEmpty())
        assertTrue(index().every(game("CLEANUP/Kite.rom")).isEmpty())
        for (ext in listOf("jpg", "png", "webp", "jpeg", "gif", "PNG")) {
            val f = art("c64/covers/Moth $ext.$ext"); assertEquals(f, index().find(ArtIndex.Kind.Box, game("Moth $ext.rom")))
        }
    }

    @Test fun namesThatDifferOnlyInCapitalsEachGetTheirOwn() {
        // Only on storage that tells capitals apart; made in both orders, as folders list files in no order of their own.
        val pairs = listOf("Kite" to "KITE", "MOTH" to "Moth").flatMap { (a, b) -> listOf(a, b) }.map { it to art("c64/covers/$it.png", it) }
        if (pairs.map { it.second.canonicalPath }.toSet().size < 4 || pairs.any { (n, f) -> f.readText() != n }) return
        for ((name, f) in pairs) assertEquals(f, index().find(ArtIndex.Kind.Box, game("$name.rom")))
        assertEquals("neither is its very name: always the same one", File(pairs[1].second.path), index().find(ArtIndex.Kind.Box, game("kite.rom")))
    }

    @Test fun aNewScrapeUnderTheSameName() {
        val f = art("c64/covers/Kite.png", "half a pic")
        val told = ArrayList<File>(); EsDePictures.changed = { told += it }
        val g = game("Kite.rom")
        assertEquals(f, index().find(ArtIndex.Kind.Box, g))
        EsDe.find(false); assertTrue("nothing changed", told.isEmpty())
        f.writeText("the whole picture"); f.setLastModified(clock + 60_000)
        EsDe.find(false); assertEquals(listOf(f), told)
        assertEquals(f, index().find(ArtIndex.Kind.Box, g))
        assertTrue(f.delete())
        EsDe.find(false)
        assertNull("gone while the old index is still up", index(quick = true).find(ArtIndex.Kind.Box, g))
    }

    @Test fun newOnesShowAfterAScan() {
        val g = game("Kite.rom"); art("c64/covers/Moth.png")
        assertNull(index().find(ArtIndex.Kind.Box, g))
        val f = art("c64/covers/Kite.png")
        assertNull("a start from the cache looks at nothing", index(quick = true).find(ArtIndex.Kind.Box, g))
        assertEquals(f, index().find(ArtIndex.Kind.Box, g))
        assertEquals(f, index(quick = true).find(ArtIndex.Kind.Box, g))
    }

    // --- Only read ------------------------------------------------------------------------------------------------

    private fun print(dir: File) = dir.walk().associate { it.path to if (it.isFile) "${it.length()} ${it.lastModified()} ${it.readText()}" else "dir" }

    @Test fun nothingInThereIsEverTouched() {
        val g = game("Kite.rom"); put(g.file)
        for (k in EsDeKind.entries) art("c64/${k.dir}/Kite.${k.exts.first()}")
        val i = index(); val was = print(esde)
        i.every(g); lib(g, index = i).backdrops(g)
        // What Delete game looks through for art, and what it would refuse were a file from there handed to it.
        val own = put(File(roms, "downloaded_media/c64/covers/Kite.png"))
        val root = File(roms, "downloaded_media")
        assertEquals(listOf(own), DeletePlanner.artFiles("Kite", listOf(File(root, "c64")), root, emptySet()).map { it.file })
        val asked = DeletePlanner.artFiles("Kite", listOf(File(media, "c64")), media, emptySet())
        assertTrue(asked.isNotEmpty())
        assertEquals(0, DeletePlanner.delete(asked, listOf(roms, root)).deleted)
        assertEquals(was, print(esde))
        // Clear downloaded media goes by the list of what Tandem saved.
        val list = DownloadList(File(tmp.root, "downloads.txt")).apply { add(own) }
        assertEquals(1, list.clear(emptySet()).first)
        assertEquals(was, print(esde))
    }

    @Test fun staysOutOfSharedLooks() {
        val f = art("c64/fanart/Kite.jpg"); EsDe.find(false)
        assertTrue(LookFile.localOnly(f.path))
        val own = File(internal, "Media").apply { mkdirs() }; settings(own.path); EsDe.find(false)
        assertTrue(LookFile.localOnly(File(own, "c64/fanart/Kite.jpg").path))
        assertFalse(LookFile.localOnly(File(internal, "Pictures/Kite.jpg").path))
        assertTrue("a backup holds Tandem's own files alone", BackupFiles.allFiles.none { it.contains('/') || it.substringAfterLast('.') != "json" })
    }

    // --- Size -----------------------------------------------------------------------------------------------------

    private fun size(games: Int, systems: Int, kinds: List<String>): String {
        val ps = (1..systems).map { system("sys$it") }
        val each = games / systems
        for (p in ps) {
            for (n in 1..each) put(File(roms, "${p.id}/Game number $n.rom"), "")
            for (k in kinds) for (n in 1..each) art("${p.id}/$k/Game number $n.png", "x")
        }
        val gs = ps.associateWith { p -> (1..each).map { game("Game number $it.rom", p) } }
        fun ms(f: () -> Unit): Long { val t = System.nanoTime(); f(); return (System.nanoTime() - t) / 1_000_000 }
        fun plain(quick: Boolean) = ps.map { ArtIndex(it.artIds, quick, listOf(roms), roms) }
        fun full(quick: Boolean): List<ArtIndex> {
            EsDe.find(quick); return ps.map { p -> ArtIndex(p.artIds, quick, listOf(roms), roms, esde = { EsDe.of(p, listOf(File(roms, p.id)), listOf(roms), quick) }) }
        }
        fun heap(): Long { repeat(3) { System.gc(); Thread.sleep(50) }; return Runtime.getRuntime().run { totalMemory() - freeMemory() } / 1024 }
        plain(false)
        val a = ms { plain(false) }
        val first = ms { full(false) }
        val h = heap()
        var kept: List<ArtIndex>? = null
        val again = ms { kept = full(false) }
        val more = heap() - h
        val start = ms { full(true) }
        val find = ms { for ((n, p) in ps.withIndex()) for (g in gs.getValue(p)) assertTrue(kept!![n].find(ArtIndex.Kind.Box, g) != null) }
        // The very same answers with every picture, not only quick ones.
        return "$games games, ${kinds.size * games} pictures, $systems systems: without ES-DE $a ms; first scan $first ms, a rescan $again ms, a start $start ms; " +
            "index $more kB; every cover found in $find ms"
    }

    @Test fun manyPictures() {
        val out = listOf(size(5_000, 20, listOf("covers")), run { media.deleteRecursively(); size(5_000, 60, listOf("covers", "fanart", "marquees", "screenshots")) })
        out.forEach { println("ESDE $it") }
    }
}
