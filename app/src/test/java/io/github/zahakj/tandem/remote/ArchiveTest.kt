package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.DeletePlanner
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.PrivateOffline
import io.github.zahakj.tandem.data.ArchiveData
import io.github.zahakj.tandem.data.ArchiveFiles
import io.github.zahakj.tandem.data.ArchiveStore
import io.github.zahakj.tandem.data.Archived
import io.github.zahakj.tandem.data.ArchivedFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Archiving (ArchiveCheck, ArchiveRun, ArchiveFiles, ArchiveStore): a file goes only when a second copy was read, and every way to be cut short leaves the game whole. */
class ArchiveTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var root: File
    private lateinit var own: File
    private val big = ByteArray(900_000) { (it * 31 % 251).toByte() }
    private fun bytes(n: Int, seed: Int) = ByteArray(n) { ((it + seed) * 17 % 253).toByte() }

    @Before fun folders() {
        root = tmp.newFolder("ROMs"); own = tmp.newFolder("own")
        ArchiveStore.initIn(own)
        put("gb/Big.gb", big)
    }

    private fun put(at: String, b: ByteArray, time: Long = 1_700_000_000_000): File = File(root, at).also { it.parentFile!!.mkdirs(); it.writeBytes(b); it.setLastModified(time) }

    /** Tandem ended at this very moment. */
    private class Killed : Error()

    /** One try at archiving [main] against [pc]; the seams are where a test cuts in. */
    private inner class Try(
        val main: File = File(root, "gb/Big.gb"), val pc: FakePc?, val home: String = main.name,
        val open: () -> Boolean = { false }, val gate: () -> Unit = {}, val progress: (Long) -> Unit = {},
        val keep: (Archived) -> Boolean = ArchiveStore::put, val delete: (File) -> Boolean = { it.delete() },
        /** What the PC's list says; by default what it serves. */
        val listed: List<String>? = null,
    ) {
        var slept = 0L
        val system: String = main.parentFile!!.name
        val key = "$system/${main.name}"
        private fun files() = DeletePlanner.gameFiles(main, listOf(root), listOf(File(root, system)), emptyList()).takeIf { it.ok }?.files?.map { it.file.absoluteFile }?.sortedBy { it != main.absoluteFile }
        fun go(): Archived {
            val s = pc?.let { FolderSource(it.wire()) }
            return ArchiveRun(
                note = { f -> Archived(key, system, main.nameWithoutExtension, f.map(ArchiveFiles::note), pc = if (pc == null) null else "$system/${main.name}", home = home) },
                files = ::files, open = open,
                check = if (s == null) null else { f ->
                    val parts = (listed ?: f.map { "$system/${it.name}" }).map { Part(it, File(root, it).length(), to = it.substringAfter('/')) }
                    ArchiveCheck(ArchiveCheck.pairs(main, f, home, parts) ?: throw Stay(Stays.Missing), s, gate, nap = { slept += it }, progress = progress)
                },
                keep = keep, drop = { ArchiveStore.remove(setOf(it.key)) }, delete = delete,
            ).go()
        }
        fun why(): Stays? = try { go(); null } catch (e: Stay) { e.why }
    }

    private val file get() = File(root, "gb/Big.gb")
    private fun stays(why: Stays, t: Try) {
        val before = t.main.takeIf { it.isFile }?.readBytes()
        assertEquals(why, t.why())
        assertArrayEquals("the game is untouched", before, t.main.readBytes())
        assertNull("and not noted as archived", ArchiveStore.of(t.key))
    }

    // --- The PC's copy ------------------------------------------------------------------------------------------------

    @Test fun theSameCopyIsReadWholeAndOnlyThenTheGameGoes() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            val seen = ArrayList<Long>()
            val a = Try(pc = pc, progress = { seen += it; assertTrue("nothing goes while it is read", file.isFile) }).go()
            assertFalse(file.exists())
            assertEquals("all of it was read", big.size.toLong(), seen.max())
            assertEquals("asked once more right before", 2, pc.asked.count { it.method == "GET" })
            assertEquals(a.key, ArchiveStore.of("gb/Big.gb")!!.key)
            assertTrue("nothing is left to do", ArchiveStore.of("gb/Big.gb")!!.left.isEmpty())
            // From the storage, as after a restart.
            ArchiveStore.reload()
            assertEquals(big.size.toLong(), ArchiveStore.of("gb/Big.gb")!!.bytes)
        }
    }

    @Test fun oneOtherByteKeepsIt() {
        for (at in listOf(0, 450_000, big.size - 1)) FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big.copyOf().also { it[at] = (it[at] + 1).toByte() }))).use { stays(Stays.Different, Try(pc = it)) }
    }

    @Test fun anotherSizeKeepsIt() {
        for (b in listOf(big.copyOf(big.size - 1), big + 1, ByteArray(0))) FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to b))).use { stays(Stays.Different, Try(pc = it)) }
    }

    @Test fun aFileThePcOnlyListsKeepsIt() = FakePc(answer = FakePc.folder(emptyMap())).use { stays(Stays.Missing, Try(pc = it)) }

    @Test fun aPcThatRefusesKeepsIt() = FakePc { FakePc.Say(401) }.use { stays(Stays.Denied, Try(pc = it)) }

    @Test fun aPcThatIsAwayKeepsItAfterAFewMinutes() {
        FakePc { FakePc.Say(503) }.use { pc ->
            val t = Try(pc = pc)
            stays(Stays.Away, t)
            assertTrue("${t.slept} ms", t.slept in 60_000..180_000)
        }
    }

    @Test fun aPcThatGoesInTheMiddleKeepsIt() {
        val serve = FakePc.folder(mapOf("gb/Big.gb" to big))
        var n = 0
        FakePc { a -> if (++n == 1) serve(a).let { FakePc.Say(it.status, it.body, it.headers + ("Content-Length" to "${big.size}"), cut = 400_000) } else FakePc.Say(503) }.use { stays(Stays.Away, Try(pc = it)) }
    }

    @Test fun aLineThatAlwaysBreaksAtTheSamePlaceIsNotTriedForever() {
        FakePc { FakePc.Say(200, big, mapOf("Content-Length" to "${big.size}"), cut = 300_000) }.use { stays(Stays.Away, Try(pc = it)) }
    }

    @Test fun aCutLineGoesOnWhereItStopped() {
        val serve = FakePc.folder(mapOf("gb/Big.gb" to big))
        var n = 0
        FakePc { a -> serve(a).let { if (++n == 1) FakePc.Say(it.status, it.body, it.headers + ("Content-Length" to "${big.size}"), cut = 400_000) else it } }.use { pc ->
            Try(pc = pc).go()
            assertFalse(file.exists())
            assertEquals("bytes=400000-", pc.asked[1].headers["range"])
        }
    }

    @Test fun anotherFileAfterACutIsReadFromTheStartAndKeepsIt() {
        // Its first half is other bytes than what was read before the line broke.
        val other = big.copyOf().also { it[10] = 1 }
        var n = 0
        FakePc { a -> if (++n == 1) FakePc.folder(mapOf("gb/Big.gb" to big))(a).let { FakePc.Say(it.status, it.body, it.headers + ("Content-Length" to "${big.size}"), cut = 400_000) } else FakePc.folder(mapOf("gb/Big.gb" to other))(a) }.use { stays(Stays.Different, Try(pc = it)) }
    }

    @Test fun aCopyThatChangesOrGoesAfterItWasReadKeepsIt() {
        val served = hashMapOf("gb/Big.gb" to big)
        FakePc { a -> FakePc.folder(served)(a) }.use { pc ->
            // Between the reading and the deleting.
            stays(Stays.Different, Try(pc = pc, open = { served["gb/Big.gb"] = big.copyOf().also { it[5] = 9 }; false }))
            served["gb/Big.gb"] = big
            stays(Stays.Missing, Try(pc = pc, open = { served.clear(); false }))
        }
        var gone = false
        FakePc { a -> if (gone) FakePc.Say(503) else FakePc.folder(mapOf("gb/Big.gb" to big))(a) }.use { pc -> stays(Stays.Away, Try(pc = pc, open = { gone = true; false })) }
    }

    @Test fun thisVeryDeviceIsNoPc() {
        assertTrue(ArchiveCheck.thisDevice("127.0.0.1"))
        assertTrue(ArchiveCheck.thisDevice("localhost"))
        val mine = java.net.NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }
        if (mine != null) assertTrue(ArchiveCheck.thisDevice(mine.hostAddress!!))
        assertFalse(ArchiveCheck.thisDevice("192.0.2.7"))
    }

    // --- This side ----------------------------------------------------------------------------------------------------

    @Test fun aFileThatChangesHereMeanwhileStays() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            // Written to while it is read, right after, and only its date.
            for (cut in listOf<(Try) -> Unit>({ file.appendBytes(byteArrayOf(1)) }, { file.setLastModified(1_800_000_000_000) })) {
                put("gb/Big.gb", big)
                var once = false
                lateinit var t: Try
                t = Try(pc = pc, progress = { if (!once) { once = true; cut(t) } })
                assertEquals(Stays.Changed, t.why())
                assertTrue(file.isFile); assertNull(ArchiveStore.of(t.key))
                put("gb/Big.gb", big)
                var asked = 0
                t = Try(pc = pc, open = { if (++asked == 1) cut(t); false })
                assertEquals(Stays.Changed, t.why())
                assertTrue(file.isFile); assertNull(ArchiveStore.of(t.key))
            }
        }
    }

    @Test fun aFileDeletedHereMeanwhileIsNotNotedAsArchived() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            assertEquals(Stays.Changed, Try(pc = pc, open = { file.delete(); false }).why())
            assertNull(ArchiveStore.of("gb/Big.gb"))
        }
    }

    @Test fun anOpenGameStays() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            stays(Stays.Open, Try(pc = pc, open = { true }))
            // Opened during the last question to the PC.
            var asked = 0
            stays(Stays.Open, Try(pc = pc, open = { ++asked == 2 }))
        }
    }

    @Test fun stoppingAndPrivateModeLeaveEverything() {
        for (e in listOf(ArchiveStopped(), PrivateOffline())) FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            var n = 0
            val r = runCatching { Try(pc = pc, gate = { if (++n == 4) throw e }).go() }
            assertSame(e, r.exceptionOrNull())
            assertArrayEquals(big, file.readBytes())
            assertNull(ArchiveStore.of("gb/Big.gb"))
        }
    }

    @Test fun withoutANoteNothingGoes() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            stays(Stays.Unsaved, Try(pc = pc, keep = { false }))
            // For real: the folder can't be written to.
            ArchiveStore.initIn(File(own, "not/there"))
            stays(Stays.Unsaved, Try(pc = pc))
        }
    }

    @Test fun aFileAndroidKeepsIsStillAGame() = FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { stays(Stays.Stuck, Try(pc = it, delete = { false })) }

    // --- Games of several files ----------------------------------------------------------------------------------------

    private val cue = "FILE \"Disc (Track 1).bin\" BINARY\nFILE \"Disc (Track 2).bin\" BINARY\n".toByteArray()
    private val disc = mapOf("psx/Disc.cue" to cue, "psx/Disc (Track 1).bin" to bytes(300_000, 1), "psx/Disc (Track 2).bin" to bytes(200_000, 2))
    private fun disc(): File { disc.forEach { (p, b) -> put(p, b) }; put("psx/Disc.srm", bytes(128, 3)); put("psx/Disc.sav", bytes(128, 4)); return File(root, "psx/Disc.cue") }

    @Test fun everyTrackIsComparedAndSavesStay() {
        val main = disc()
        FakePc(answer = FakePc.folder(disc)).use { pc ->
            Try(main, pc).go()
            assertEquals(listOf("Disc.sav", "Disc.srm"), File(root, "psx").list()!!.sorted())
            assertEquals(3, ArchiveStore.of("psx/Disc.cue")!!.files.size)
            assertEquals("the game's own file is the first", main.path, ArchiveStore.of("psx/Disc.cue")!!.path)
        }
    }

    @Test fun oneBadTrackKeepsAllOfThem() {
        val main = disc()
        for ((why, there) in listOf(
            Stays.Different to (disc + ("psx/Disc (Track 2).bin" to bytes(200_000, 9))),
            Stays.Missing to (disc - "psx/Disc (Track 2).bin"),
        )) FakePc(answer = FakePc.folder(there)).use { stays(why, Try(main, it)); assertEquals(5, File(root, "psx").list()!!.size) }
        // The PC's list doesn't even have it.
        FakePc(answer = FakePc.folder(disc)).use { stays(Stays.Missing, Try(main, it, listed = listOf("psx/Disc.cue", "psx/Disc (Track 1).bin"))) }
    }

    @Test fun onlyFilesOfTheSameNameInTheSamePlaceArePairs() {
        val f = File(root, "psx/sub/Disc.cue"); val t = File(root, "psx/sub/tracks/1.bin")
        fun parts(vararg to: String) = to.map { Part("x/$it", 1, to = it) }
        assertEquals(listOf("x/sub/Disc.cue", "x/sub/tracks/1.bin"), ArchiveCheck.pairs(f, listOf(f, t), "sub/Disc.cue", parts("sub/tracks/1.bin", "sub/Disc.cue"))!!.map { it.there.path })
        assertNull(ArchiveCheck.pairs(f, listOf(f, t), "sub/Disc.cue", parts("sub/Disc.cue", "sub/1.bin")))
        assertNull("another name on the PC", ArchiveCheck.pairs(f, listOf(f), "sub/Disc (USA).cue", parts("sub/Disc (USA).cue")))
        assertNull(ArchiveCheck.pairs(f, emptyList(), "sub/Disc.cue", parts("sub/Disc.cue")))
    }

    // --- Tandem ended in the middle ------------------------------------------------------------------------------------

    @Test fun endedBetweenTheNoteAndTheDeletingTheGameIsSimplyHere() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc -> runCatching { Try(pc = pc, delete = { throw Killed() }).go() } }
        ArchiveStore.reload()
        val a = ArchiveStore.of("gb/Big.gb")!!
        assertSame("nothing more goes", a, ArchiveFiles.rest(a, ArchiveStore::put) { error("deleted ${it.name}") })
        assertEquals(setOf("gb/Big.gb"), ArchiveFiles.blend(emptyList(), FakePc.platforms, listOf(a), Show.All, art = ::art).back)
        assertArrayEquals(big, file.readBytes())
    }

    @Test fun endedInTheMiddleOfTheDeletingTheRestGoesNextTime() {
        val main = disc()
        var n = 0
        FakePc(answer = FakePc.folder(disc)).use { pc -> runCatching { Try(main, pc, delete = { if (++n == 2) throw Killed(); it.delete() }).go() } }
        ArchiveStore.reload()
        val a = ArchiveStore.of("psx/Disc.cue")!!
        assertFalse("its own file went first", main.exists())
        val now = ArchiveFiles.rest(a, ArchiveStore::put) { it.delete() }
        assertTrue(now.left.isEmpty())
        assertEquals(listOf("Disc.sav", "Disc.srm"), File(root, "psx").list()!!.sorted())
        ArchiveStore.reload(); assertTrue(ArchiveStore.of("psx/Disc.cue")!!.left.isEmpty())
    }

    @Test fun whatIsNotTheSameFileAnyMoreIsNeverDeletedLater() {
        val main = disc()
        var n = 0
        FakePc(answer = FakePc.folder(disc)).use { pc -> runCatching { Try(main, pc, delete = { if (++n == 2) throw Killed(); it.delete() }).go() } }
        // Another file of that name came meanwhile.
        put("psx/Disc (Track 1).bin", bytes(10, 5))
        ArchiveFiles.rest(ArchiveStore.of("psx/Disc.cue")!!, ArchiveStore::put) { it.delete() }
        assertTrue(File(root, "psx/Disc (Track 1).bin").isFile)
        assertFalse(File(root, "psx/Disc (Track 2).bin").exists())
        // The whole game was put back: nothing goes, whatever the note still says.
        disc()
        val all = disc.keys.map { ArchiveFiles.note(File(root, it)) }.sortedBy { !it.path.endsWith(".cue") }
        ArchiveFiles.rest(Archived("psx/Disc.cue", "psx", "Disc", all, left = all), ArchiveStore::put) { error("deleted ${it.name}") }
        assertEquals(5, File(root, "psx").list()!!.size)
    }

    @Test fun aTrackAndroidKeepsIsTriedAgain() {
        val main = disc()
        FakePc(answer = FakePc.folder(disc)).use { pc -> Try(main, pc, delete = { !it.name.contains("Track 2") && it.delete() }).go() }
        assertEquals(listOf("Disc (Track 2).bin"), ArchiveStore.of("psx/Disc.cue")!!.left.map { File(it.path).name })
        ArchiveFiles.rest(ArchiveStore.of("psx/Disc.cue")!!, ArchiveStore::put) { it.delete() }
        assertFalse(File(root, "psx/Disc (Track 2).bin").exists())
    }

    // --- Without a PC -------------------------------------------------------------------------------------------------

    @Test fun ownCopyKeepsTheSameCare() {
        stays(Stays.Open, Try(pc = null, open = { true }))
        stays(Stays.Unsaved, Try(pc = null, keep = { false }))
        stays(Stays.Stuck, Try(pc = null, delete = { false }))
        Try(pc = null).go()
        assertFalse(file.exists())
        assertNull(ArchiveStore.of("gb/Big.gb")!!.pc)
    }

    @Test fun aFileBackUnderAnotherNameIsOfferedAndTakesItsOldName() {
        val a = Try(pc = null).go()
        val b = put("gb/Big (World).gb", big)
        val here = listOf(b, put("gb/Small.gb", bytes(5, 1)), put("gb/Other.gb", big), put("gb/Big (World).gbc", big))
        assertEquals("the name and the size", b, ArchiveFiles.renamed(a, here, Twins::alike))
        assertNull("two that fit: neither", ArchiveFiles.renamed(a, here + put("gb/BIG.gb", big), Twins::alike))
        assertTrue(ArchiveFiles.rename(b, a))
        assertTrue(ArchiveFiles.exists(a)); assertFalse(b.exists())
        // Never over a file.
        val c = put("gb/Big (Europe).gb", bytes(7, 7))
        assertFalse(ArchiveFiles.rename(c, a))
        assertArrayEquals(big, file.readBytes()); assertTrue(c.isFile)
    }

    // --- The library ---------------------------------------------------------------------------------------------------

    private fun art(@Suppress("UNUSED_PARAMETER") p: io.github.zahakj.tandem.Platform) = ArtIndex(emptyList(), true, emptyList(), root)
    private val gb = FakePc.platforms.first { it.id == "gb" }
    private fun game(name: String) = Game(gb, File(root, "gb/$name"), name.substringBeforeLast('.'), null)

    @Test fun anArchivedGameKeepsItsPlaceAndItsKey() {
        val a = Try(pc = null).go()
        val libs = listOf(PlatformLibrary(gb, listOf(game("Ant.gb"), game("Big.gb"), game("Cat.gb")), art(gb)))
        fun names(l: List<PlatformLibrary>) = l.flatMap { it.games }.map { it.key }
        val still = ArchiveFiles.blend(libs, FakePc.platforms, listOf(a), Show.All, art = ::art)
        assertEquals("where the last scan had it", listOf("gb/Ant.gb", "gb/Big.gb", "gb/Cat.gb"), names(still.libs))
        assertNotNull(still.libs[0].games[1].remote!!.archived)
        assertNull(still.libs[0].games[0].remote)
        assertEquals(listOf("gb/Big.gb"), names(ArchiveFiles.blend(emptyList(), FakePc.platforms, listOf(a), Show.All, art = ::art).libs))
        // On a list of the PC's games only when the PC has it.
        assertTrue(ArchiveFiles.blend(emptyList(), FakePc.platforms, listOf(a), Show.Pc, art = ::art).libs.isEmpty())
        assertEquals(listOf("gb/Big.gb"), names(ArchiveFiles.blend(emptyList(), FakePc.platforms, listOf(a.copy(pc = "gb/Big.gb")), Show.Pc, art = ::art).libs))
        assertSame("nothing archived, nothing changed", libs, ArchiveFiles.blend(libs, FakePc.platforms, emptyList(), Show.All, art = ::art).libs)
        put("gb/Big.gb", big)
        val back = ArchiveFiles.blend(libs, FakePc.platforms, listOf(a), Show.All, art = ::art)
        assertSame(libs, back.libs); assertEquals(setOf("gb/Big.gb"), back.back)
    }

    @Test fun backupsCarryTheListAndNoWorkLeftOver() {
        val f = listOf(ArchivedFile("/x/ROMs/gb/A.gb", 1, 1))
        ArchiveStore.put(Archived("gb/A.gb", "gb", "A", f, left = f))
        val text = ArchiveStore.encode(ArchiveStore.data)
        assertFalse("left" in text)
        ArchiveStore.put(Archived("gb/B.gb", "gb", "B", listOf(ArchivedFile("/x/ROMs/gb/B.gb", 1, 1))))
        // The older backup is put back: a game archived since then isn't lost.
        File(own, ArchiveStore.FILE).writeText(text)
        ArchiveStore.restored()
        assertEquals(setOf("gb/A.gb", "gb/B.gb"), ArchiveStore.data.games.map { it.key }.toSet())
        assertEquals("nonsense is left out", emptyList<Archived>(), ArchiveStore.sane(ArchiveData(listOf(Archived("gb/A.gb", "nes", "A", f), Archived("gb/A.gb", "gb", "A", emptyList())))).games)
    }
}
