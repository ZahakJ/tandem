package io.github.zahakj.tandem.remote

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Downloads (Queue.kt): whole or not at all, going on where they stopped, and never over a file that is here. */
class QueueTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var root: File
    private lateinit var store: File
    private val big = ByteArray(900_000) { (it * 31 % 251).toByte() }
    private var closed = false
    private val done = ArrayList<Pair<String, List<String>>>()

    @Before fun folders() { root = tmp.newFolder("ROMs"); store = File(tmp.root, "queue.json") }

    private fun queue(pc: FakePc, room: Long = 1L shl 40) = Queue(
        store, { FolderSource(pc.wire(gate = { if (closed) throw io.github.zahakj.tandem.PrivateOffline() })) },
        finished = { j, n -> done += j.id to n }, closed = { closed }, nap = {}, room = { room },
    )
    private fun md5(b: ByteArray) = MessageDigest.getInstance("MD5").digest(b).joinToString("") { "%02x".format(it) }
    private fun job(path: String = "gb/Big.gb", b: ByteArray = big, md5: String? = null, unpack: Boolean = false, size: Long = b.size.toLong()) =
        Job(path, path, "Big", "gb", root.path, File(root, "gb").path, listOf(Part(path, size, md5 = md5, to = path.substringAfter('/'))), unpack)
    private val target get() = File(root, "gb/Big.gb")
    private fun clean() = assertFalse("nothing left behind", File(root, Queue.HIDDEN).exists())

    @Test fun aGameArrivesWhole() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            val q = queue(pc); q.add(job(md5 = md5(big))); q.work()
            assertArrayEquals(big, target.readBytes())
            assertEquals(Stage.Done, q.jobs.single().stage)
            assertEquals(listOf("gb/Big.gb" to listOf("Big.gb")), done)
            clean()
        }
    }

    @Test fun aCutLineGoesOnWhereItStopped() {
        val serve = FakePc.folder(mapOf("gb/Big.gb" to big))
        var n = 0
        FakePc { a -> serve(a).let { if (++n == 1) FakePc.Say(it.status, it.body, it.headers + ("Content-Length" to "${big.size}"), cut = 400_000) else it } }.use { pc ->
            val q = queue(pc); q.add(job(md5 = md5(big))); q.work()
            assertArrayEquals(big, target.readBytes())
            assertEquals("bytes=400000-", pc.asked[1].headers["range"])
        }
    }

    @Test fun aPcThatIsAwayIsSaidUntilItAnswers() {
        val serve = FakePc.folder(mapOf("gb/Big.gb" to big))
        var n = 0
        FakePc { a -> if (++n <= 3) FakePc.Say(503, ByteArray(0)) else serve(a) }.use { pc ->
            val seen = mutableListOf<Boolean>()
            lateinit var q: Queue
            q = Queue(store, { FolderSource(pc.wire()) }, nap = { if (seen.size < n) seen += q.stalled }, room = { 1L shl 40 })
            q.add(job(md5 = md5(big))); q.work()
            assertEquals(listOf(false, true, true), seen)
            assertEquals(false, q.stalled)
            assertArrayEquals(big, target.readBytes())
        }
    }

    @Test fun aPcThatStaysAwayIsLeftAfterAFewMinutesAndEverythingWaits() {
        val m = mapOf("gb/Big.gb" to big, "gb/Two.gb" to big)
        var away = true
        FakePc { a -> if (away) FakePc.Say(503, ByteArray(0)) else FakePc.folder(m)(a) }.use { pc ->
            var slept = 0L
            val seen = mutableListOf<Boolean>()
            lateinit var q: Queue
            q = Queue(store, { FolderSource(pc.wire()) }, nap = { slept += it; seen += q.stalled }, room = { 1L shl 40 })
            for (p in m.keys) q.add(job(p)); q.work()
            assertTrue("$slept ms", slept in 60_000..180_000)
            assertEquals(Waits.Pc, q.waits)
            assertEquals("nothing failed, nothing was tried in vain", listOf(Stage.Waiting, Stage.Waiting), q.jobs.map { it.stage })
            // Tried again: still said until bytes come, and then all of it goes on by itself.
            seen.clear(); q.work(); assertTrue(seen.all { it })
            away = false; q.work()
            assertNull(q.waits)
            assertEquals(listOf(Stage.Done, Stage.Done), q.jobs.map { it.stage })
        }
    }

    @Test fun aLowBatteryStopsItWhereItIsUntilItCharges() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            var low = false
            lateinit var q: Queue
            q = Queue(store, { FolderSource(pc.wire()) }, nap = {}, room = { 1L shl 40 }, weak = { if (q.gotBytes >= 300_000) low = true; low })
            q.add(job(md5 = md5(big))); q.work()
            assertEquals(Waits.Power, q.waits)
            assertEquals(Stage.Waiting, q.jobs.single().stage)
            val asked = pc.asked.size
            q.work()
            assertEquals("asks nothing while it is low", asked, pc.asked.size)
            val charged = Queue(store, { FolderSource(pc.wire()) }, nap = {}, room = { 1L shl 40 })
            charged.load(); charged.work()
            assertArrayEquals(big, target.readBytes())
            assertTrue(pc.asked.last().headers["range"]!!.startsWith("bytes="))
        }
    }

    @Test fun aBatteryIsLowFrom15PercentUnlessItCharges() {
        assertTrue(PcGames.weak(15, false))
        assertFalse(PcGames.weak(15, true))
        assertFalse(PcGames.weak(16, false))
        assertFalse("not known", PcGames.weak(-1, false))
    }

    @Test fun itGoesOnAfterTandemWasEnded() {
        val part = 300_000
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            lateinit var first: Queue
            // Ends in the middle, the way a killed process does: private mode here, a new Queue from the file after.
            first = Queue(store, { FolderSource(pc.wire(gate = { if (first.gotBytes >= part) throw io.github.zahakj.tandem.PrivateOffline() })) }, nap = {}, room = { 1L shl 40 })
            first.add(job()); first.work()
            assertFalse(target.exists())
            assertEquals(Stage.Waiting, first.jobs.single().stage)
            val q = queue(pc); q.load()
            val kept = q.got(q.jobs.single())
            assertTrue("$kept", kept >= part)
            q.work()
            assertArrayEquals(big, target.readBytes())
            assertEquals("bytes=$kept-", pc.asked.last().headers["range"])
        }
    }

    @Test fun aFileThatChangedMeanwhileStartsOver() {
        var now = big
        FakePc { a -> FakePc.folder(mapOf("gb/Big.gb" to now))(a) }.use { pc ->
            lateinit var first: Queue
            first = Queue(store, { FolderSource(pc.wire(gate = { if (first.gotBytes >= 300_000) throw io.github.zahakj.tandem.PrivateOffline() })) }, nap = {}, room = { 1L shl 40 })
            first.add(job()); first.work()
            now = big.reversedArray()
            val q = queue(pc); q.load(); q.work()
            assertArrayEquals("all of the new one, no mix", now, target.readBytes())
        }
    }

    @Test fun nothingHereIsEverReplaced() {
        target.parentFile!!.mkdirs(); target.writeText("mine")
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            val q = queue(pc); q.add(job()); q.work()
            assertEquals(Trouble.Exists, q.jobs.single().trouble)
            assertEquals("mine", target.readText())
            assertTrue("not even asked for", pc.asked.isEmpty())
        }
    }

    @Test fun damagedAndOtherSizesDoNotLand() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            val q = queue(pc); q.add(job(md5 = md5(byteArrayOf(1)))); q.work()
            assertEquals(Trouble.Damaged, q.jobs.single().trouble)
            q.add(job(size = 5)); q.work()
            assertEquals(Trouble.Changed, q.jobs.single().trouble)
            q.add(job("gb/None.gb")); q.cancel("gb/Big.gb"); q.work()
            assertEquals(Trouble.Gone, q.jobs.single().trouble)
            assertTrue(File(root, "gb").list().isNullOrEmpty())
        }
    }

    @Test fun noRoomAndNoFolderAreSaid() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            val q = queue(pc, room = 1000); q.add(job()); q.work()
            assertEquals(Trouble.NoRoom, q.jobs.single().trouble)
            val q2 = queue(pc); q2.add(job().copy(id = "x", root = root.path + "/gone")); q2.work()
            assertEquals(Trouble.NoFolder, q2.job("x")!!.trouble)
        }
    }

    @Test fun privateModeKeepsItsPlaceAndAsksNothing() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            closed = true
            val q = queue(pc); q.add(job()); q.work()
            assertTrue(pc.asked.isEmpty())
            assertEquals(Stage.Waiting, q.jobs.single().stage)
        }
    }

    @Test fun pauseCancelAndOrder() {
        val m = (1..3).associate { "gb/$it.gb" to ByteArray(1000 * it) }
        FakePc(answer = FakePc.folder(m)).use { pc ->
            val q = queue(pc)
            for ((p, b) in m) q.add(job(p, b))
            q.pause("gb/2.gb"); q.first("gb/3.gb"); q.work()
            assertEquals(listOf("gb/3.gb", "gb/1.gb"), done.map { it.first })
            assertEquals(Stage.Paused, q.job("gb/2.gb")!!.stage)
            q.cancel("gb/2.gb"); q.work()
            assertNull(q.job("gb/2.gb"))
            assertFalse(File(root, "gb/2.gb").exists())
            q.clearDone()
            assertFalse("an empty list keeps no file", store.exists())
            clean()
        }
    }

    @Test fun aZipIsUnpackedWithoutReplacing() {
        val f = tmp.newFile(); ZipOutputStream(f.outputStream()).use { z -> z.putNextEntry(ZipEntry("Big.gb")); z.write(big); z.closeEntry() }
        val zip = f.readBytes()
        FakePc(answer = FakePc.folder(mapOf("gb/Big.zip" to zip, "gb/Bad.zip" to big))).use { pc ->
            val q = queue(pc); q.add(job("gb/Big.zip", zip, unpack = true)); q.work()
            assertArrayEquals(big, target.readBytes())
            assertEquals(listOf("Big.gb"), done.single().second)
            q.clearDone(); q.add(job("gb/Big.zip", zip, unpack = true)); q.work()
            assertEquals(Trouble.Exists, q.jobs.single().trouble)
            q.add(job("gb/Bad.zip", unpack = true)); q.work()
            assertEquals(Trouble.BadZip, q.job("gb/Bad.zip")!!.trouble)
        }
    }

    @Test fun aTamperedListCannotLeadOutside() {
        FakePc(answer = FakePc.folder(mapOf("gb/Big.gb" to big))).use { pc ->
            val q = queue(pc); q.add(job().copy(parts = listOf(Part("gb/Big.gb", big.size.toLong(), to = "../../out.gb"))))
            val q2 = queue(pc); q2.load()
            assertTrue(q2.jobs.isEmpty())
            q.work()
            assertFalse(File(tmp.root, "out.gb").exists())
        }
    }
}
