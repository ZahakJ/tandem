package io.github.zahakj.tandem.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** The PC answers and its games aren't there: a drive unplugged, back, or not there yet; and games really deleted (Losses.kt, Queue.kt). */
class PcAwayTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun b(n: Int) = ByteArray(n) { (it * 31 + n).toByte() }
    private val all = (1..6).flatMap { listOf("gba/Gba $it.gba" to b(100 + it), "snes/Snes $it.sfc" to b(200 + it), "whole/nes/Nes $it.nes" to b(300 + it)) }.toMap() + ("switch/Own/Own.nup" to b(50))

    /**
     * A share of [all] whose drive can go: [empty] folders of links stay with nothing in them and the date they had,
     * [out] folders are links themselves and leave the list. [stale]: rclone still lists what it saw, and a file ends at once.
     */
    private inner class Share(var files: Map<String, ByteArray> = all) {
        var empty = setOf<String>(); var out = setOf<String>(); var stale = false; var root = true
        fun answer(a: FakePc.Ask): FakePc.Say {
            val path = Percent.decode(a.path)!!.trim('/')
            if (!root) return FakePc.Say(404)
            fun off(p: String) = (empty + out).any { p == it && it in out || p.startsWith("$it/") }
            if (stale) return if (a.method == "GET" && off(path)) FakePc.Say(200, files.getValue(path), mapOf("ETag" to "\"${files.getValue(path).contentHashCode()}\""), cut = 0) else FakePc.folder(files)(a)
            if (off(path)) return FakePc.Say(404)
            // An empty folder is still listed, as rclone lists one whose links lead nowhere.
            val now = files.filterKeys { !off(it) } + empty.associate { "$it/.keep" to ByteArray(0) }
            return FakePc.folder(now)(a)
        }
        fun gone() { empty = setOf("gba"); out = setOf("whole", "snes") }
        fun back() { empty = emptySet(); out = emptySet(); root = true; stale = false }
    }

    private fun games(l: RemoteListing) = RemoteIndex(l).games(FakePc.platforms).values.flatten()
    private fun titles(l: RemoteListing, away: Boolean? = null) = games(l).filter { away == null || it.remote!!.away == away }.map { it.title }.toSet()
    private fun paths(l: RemoteListing) = games(l).mapTo(HashSet()) { it.remote!!.path }
    /** One look, as PcGames takes it. */
    private fun look(pc: FakePc, was: RemoteListing?, at: Long = 1_000, full: Boolean = false): RemoteListing {
        val now = try { FolderSource(pc.wire()).list(if (full) null else was) {} } catch (e: SourceError) { if (e.kind != SourceError.Kind.Gone || was == null) throw e; RemoteListing(emptyList()) }
        return if (was == null) now else Losses.keep(was, now, paths(was), at)
    }

    @Test fun anUnpluggedDriveKeepsItsGames() {
        val share = Share()
        FakePc(answer = share::answer).use { pc ->
            val first = look(pc, null)
            assertEquals(19, titles(first).size)
            share.gone()
            // A folder of links keeps its date, so a quick look doesn't see those go: they stay as they were, and a download tells.
            assertEquals(setOf("Own") + (1..6).map { "Gba $it" }, titles(look(pc, first, 5_000), away = false))
            for (full in listOf(true, false)) {
                val away = look(pc, first, 5_000, full = true)
                assertEquals("nothing leaves the list", titles(first), titles(away))
                assertEquals(setOf("Own"), titles(away, away = false))
                assertEquals(first.added, away.added)
                // Every later look, of either kind, says the same; and once it is back all is as it was, with no press.
                val still = look(pc, look(pc, away, 6_000, !full), 7_000, full)
                assertEquals(away.away, still.away)
                assertTrue(still.away.values.all { it == 5_000L })
                share.back()
                val back = look(pc, still, 9_000)
                assertEquals(emptyMap<String, Long>(), back.away)
                assertEquals(first.files.toSet(), back.files.toSet())
                assertEquals("nothing is new", emptyMap<String, Long>(), back.added)
                share.gone()
            }
        }
    }

    @Test fun theShareItselfGoneOrNotThereYet() {
        val share = Share().apply { gone(); empty = setOf("gba", "switch") }
        FakePc(answer = share::answer).use { pc ->
            // The program was up before the drive: nothing yet, and an empty folder is asked again though its date is the same.
            val early = look(pc, null)
            assertEquals(0, titles(early).size)
            share.back()
            val first = look(pc, early)
            assertEquals(19, titles(first).size)
            share.root = false
            assertEquals(titles(first), titles(look(pc, first), away = true))
        }
    }

    @Test fun deletedGamesGo() {
        val share = Share()
        FakePc(answer = share::answer).use { pc ->
            val first = look(pc, null)
            share.files = all - "gba/Gba 2.gba"
            val less = look(pc, first, full = true)
            assertEquals(titles(first) - "Gba 2", titles(less)); assertTrue(less.away.isEmpty())
            // A few at once are deleted too; a moved game is where it is now.
            share.files = all.filterKeys { it !in setOf("gba/Gba 1.gba", "snes/Snes 1.sfc", "whole/nes/Nes 6.nes") }
            assertEquals(16, titles(look(pc, first, full = true)).size)
            share.files = all.mapKeys { (k, _) -> k.replace("whole/nes/", "nes/") }
            val moved = look(pc, first, full = true)
            assertEquals(19, titles(moved).size); assertTrue(moved.away.isEmpty())
            // One deleted while the drive is away, too: it can't be told, so it waits with the others and goes when they are back.
            share.files = all - "gba/Gba 2.gba"; share.gone()
            val away = look(pc, first, full = true)
            assertTrue("Gba 2" in titles(away, away = true))
            share.back()
            assertEquals(titles(first) - "Gba 2", titles(look(pc, away)))
        }
    }

    @Test fun aLossStandsInTheEnd() {
        val share = Share()
        FakePc(answer = share::answer).use { pc ->
            val first = look(pc, null).let { RemoteListing(it.files, it.folders, added = mapOf("gba/Gba 3.gba" to 77L)) }
            share.files = all.filterKeys { !it.startsWith("gba/") }
            val away = look(pc, first, 10_000, full = true)
            assertEquals(6, titles(away, away = true).size)
            assertEquals(6, titles(look(pc, away, 10_000 + Losses.STANDS_MS - 1), away = true).size)
            val stands = look(pc, away, 10_000 + Losses.STANDS_MS)
            assertEquals(13, titles(stands).size)
            // Back after all: each has the day it had, and none is new.
            share.files = all
            val back = look(pc, stands, 99_999_999_999)
            assertEquals(19, titles(back).size)
            assertEquals(77L, back.added["gba/Gba 3.gba"])
            assertNull(back.added["gba/Gba 1.gba"])
        }
    }

    @Test fun theListRemembers() {
        val l = RemoteListing(listOf(RemoteFile("gb/a.gb", 1, 2), RemoteFile("gb/b.gb", 1, 2)), mapOf("gb" to 5L), away = mapOf("gb/a.gb" to 9L), gone = mapOf("gb/c.gb" to 0L, "gb/d.gb" to 8L))
        val f = File(tmp.root, "l"); RemoteIndex(l).save(f, "x", 1)
        val back = RemoteIndex.load(f, "x")!!.index.listing
        assertEquals(l.away to l.gone, back.away to back.gone)
    }

    // --- Downloads -----------------------------------------------------------------------------------------------------

    private val big = b(700_000)
    private fun job(path: String, size: Int): Job { val root = File(tmp.root, "ROMs").apply { mkdirs() }; return Job(path, path, path, "gb", root.path, File(root, "gb").path, listOf(Part(path, size.toLong(), to = path.substringAfterLast('/')))) }

    @Test(timeout = 60_000) fun aDownloadWaitsForTheDriveAndGoesOn() {
        val files = mapOf("gb/Big.gb" to big, "gb/Other.gb" to b(9), "gb/Third.gb" to b(8))
        var state = "cut"
        val asked = ConcurrentHashMap.newKeySet<String>()
        FakePc { a ->
            val say = FakePc.folder(files)(a)
            if (a.method == "GET" && "Big" in a.path) asked += a.headers["range"].orEmpty()
            when { state == "away" -> FakePc.Say(404); state == "cut" && "Big" in a.path -> { state = "away"; FakePc.Say(say.status, say.body, say.headers, cut = 300_000) }; else -> say }
        }.use { pc ->
            val near = files.keys - "gb/Big.gb"
            val q = Queue(File(tmp.root, "q"), source = { FolderSource(pc.wire()) }, nap = {}, room = { Long.MAX_VALUE },
                lost = { s, _ -> near.none { n -> try { s.open(RemoteFile(n, 1, 0)).use { true } } catch (_: SourceError) { false } } })
            q.add(job("gb/Big.gb", big.size))
            q.work()
            assertEquals(Stage.Waiting to Waits.Files, q.jobs.single().stage to q.waits)
            val got = q.got(q.jobs.single())
            assertTrue("what came is kept", got in 1..300_000)
            q.work()
            assertEquals(Waits.Files, q.waits)
            state = "there"
            q.work()
            assertEquals(Stage.Done, q.jobs.single().stage)
            assertTrue(File(tmp.root, "ROMs/gb/Big.gb").readBytes().contentEquals(big))
            assertTrue("gone on from there", "bytes=$got-" in asked)
        }
    }

    /** The file is missing, and the PC goes off just as Tandem asks about the ones beside it. */
    @Test(timeout = 60_000) fun thePcGoesWhileItsNeighboursAreAsked() {
        val files = HashMap(mapOf("gb/Big.gb" to big, "gb/Other.gb" to b(9)))
        val full = HashMap(files); files -= "gb/Big.gb"
        var asked = 0
        // One request, for the neighbour, is hung up on without a word.
        FakePc { a -> if (a.method == "GET" && "Other" in a.path) { asked++; FakePc.Say(0, raw = ByteArray(0)) } else FakePc.folder(if (asked == 0) files else full)(a) }.use { pc ->
            val q = Queue(File(tmp.root, "q"), source = { FolderSource(pc.wire()) }, nap = {}, room = { Long.MAX_VALUE },
                lost = { s, _ -> s.open(RemoteFile("gb/Other.gb", 9, 0)).use { it.stream.read() < 0 } })
            q.add(job("gb/Big.gb", big.size))
            q.work()
            assertTrue(asked > 0)
            assertEquals(Stage.Waiting to Waits.Pc, q.jobs.single().stage to q.waits)
            q.work()
            assertEquals(Stage.Done, q.jobs.single().stage)
            assertTrue(File(tmp.root, "ROMs/gb/Big.gb").readBytes().contentEquals(big))
        }
    }

    @Test(timeout = 60_000) fun aDeletedGameFailsAndAnotherOneInItsPlaceStartsOver() {
        val files = HashMap(mapOf("gb/Big.gb" to big, "gb/Other.gb" to b(9)))
        FakePc { a -> FakePc.folder(files)(a) }.use { pc ->
            val q = Queue(File(tmp.root, "q"), source = { FolderSource(pc.wire()) }, nap = {}, room = { Long.MAX_VALUE },
                lost = { s, _ -> try { s.open(RemoteFile("gb/Other.gb", 1, 0)).use { false } } catch (_: SourceError) { true } })
            files -= "gb/Big.gb"
            q.add(job("gb/Big.gb", big.size)); q.work()
            assertEquals(Stage.Failed to Trouble.Gone, q.jobs.single().let { it.stage to it.trouble })
        }
    }

    /** rclone's own memory of a folder: the file is listed, answers 200 and ends at once. That is a PC to wait for, and nothing here is spoilt. */
    @Test(timeout = 60_000) fun aFileThatEndsAtOnceWaits() {
        val share = Share().apply { gone(); stale = true }
        FakePc(answer = share::answer).use { pc ->
            val q = Queue(File(tmp.root, "q"), source = { FolderSource(pc.wire()) }, nap = {}, room = { Long.MAX_VALUE })
            q.add(job("gba/Gba 1.gba", 101)); q.work()
            assertEquals(Stage.Waiting, q.jobs.single().stage)
            assertFalse(File(tmp.root, "ROMs/gb/Gba 1.gba").exists())
            share.back(); q.work()
            assertEquals(Stage.Done, q.jobs.single().stage)
        }
    }
}
