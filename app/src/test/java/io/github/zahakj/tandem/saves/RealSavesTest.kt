package io.github.zahakj.tandem.saves

import io.github.zahakj.tandem.remote.Address
import io.github.zahakj.tandem.remote.DavSaves
import io.github.zahakj.tandem.remote.Greeting
import io.github.zahakj.tandem.remote.SourceError
import io.github.zahakj.tandem.remote.Wire
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** The saves folder shared by a real rclone on this computer (TANDEM_TEST_RCLONE: its path), with made-up saves. Skipped without it. */
class RealSavesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val program = System.getenv("TANDEM_TEST_RCLONE").orEmpty()
    private val port = kotlin.random.Random.nextInt(20_000, 30_000)
    private var pc: Process? = null
    private val folder by lazy { File(tmp.root, "saves on the PC").apply { mkdirs() } }
    private val phone = PlainStore()

    @Before fun there() = assumeTrue(program.isNotEmpty())
    @After fun over() { pc?.destroyForcibly()?.waitFor() }

    private fun start(vararg more: String, before: List<String> = emptyList()) {
        pc = ProcessBuilder(before + listOf(program, "serve", "webdav", folder.path, "--addr", "127.0.0.1:$port", "--user", "tandem", "--pass", "p w") + more).redirectErrorStream(true).redirectOutput(File(tmp.root, "log")).start()
        for (i in 0 until 100) { if (runCatching { Socket("127.0.0.1", port).close() }.isSuccess) return; Thread.sleep(50) }
        error("rclone didn't start: " + File(tmp.root, "log").readText())
    }
    private fun stop() { over(); pc = null }

    private fun store(at: Int = port, pass: String = "p w") = DavSaves(Wire(Address.parse("127.0.0.1:$at"), Wire.basic("tandem", pass), gate = {}, known = Greeting.SHARE, connectMs = 1_000, readMs = 5_000), File(tmp.root, "spool"))
    private fun kind(f: () -> Unit) = try { f(); null } catch (e: SourceError) { e.kind }

    private val id = "ab".repeat(16)
    private inner class Hand(val name: String) {
        val file = File(tmp.root, "$name/RetroArch/saves/Odd ñ & 'name' #1 100%.srm").apply { parentFile!!.mkdirs() }
        val game = GameSave("gba-odd-0123456789", "retroarch.mgba", listOf(SavePart("srm", file.path, false)), File(tmp.root, "$name/ROMs/tandem/saves/x").path)
        fun engine(at: Int = port) = SaveEngine(store(at), phone, Device(name.repeat(16).take(16), name), id)
        fun sync(at: Int = port, answer: Answer? = null) = engine(at).sync(game, answer)
    }
    private fun bytes(seed: Int, n: Int = 32_768) = ByteArray(n) { (it * 7 + seed).toByte() }

    @Test(timeout = 120_000) fun twoDevicesAndAQuestion() {
        start()
        assertEquals(SetUp.Created(id), SaveEngine.setUp(store(), id))
        assertEquals(SetUp.Existing(id), SaveEngine.setUp(store(), "cd".repeat(16)))
        val a = Hand("a"); val b = Hand("b")
        a.file.writeBytes(bytes(1)); a.file.setLastModified(1_000) // a clock years behind
        assertTrue(a.sync() is Outcome.Uploaded); assertTrue(a.sync() is Outcome.Same)
        assertTrue(b.sync() is Outcome.Downloaded); assertTrue(b.file.readBytes().contentEquals(bytes(1)))
        a.file.writeBytes(bytes(2)); b.file.writeBytes(bytes(3)); a.file.setLastModified(5_000); b.file.setLastModified(5_000)
        assertTrue(a.sync() is Outcome.Uploaded)
        val q = b.sync() as Outcome.Conflict
        assertTrue("nothing is decided", b.file.readBytes().contentEquals(bytes(3)))
        assertTrue(b.sync(answer = Answer.KeepOther(q.id, q.others.single().claim!!)) is Outcome.Downloaded)
        assertTrue(b.file.readBytes().contentEquals(bytes(2)))
        assertTrue(a.sync().let { it is Outcome.Same || it is Outcome.Downloaded }); assertTrue(a.file.readBytes().contentEquals(bytes(2)))
        // The save not chosen is still on both sides.
        fun held(d: File) = d.walk().any { it.isFile && it.length() == 32_768L && it.readBytes().contentEquals(bytes(3)) }
        assertTrue(held(folder)); assertTrue(held(File(tmp.root, "b/ROMs")))
    }

    @Test(timeout = 60_000) fun saysWhatIsWrong() {
        start("--read-only")
        assertEquals(SourceError.Kind.Denied, kind { store(pass = "no").list("") })
        val k = kind { SaveEngine.setUp(store(), id) }
        println("SAVES: a read-only share says $k")
        assertEquals(SourceError.Kind.Scope, k)
        stop()
        assertEquals(SourceError.Kind.Unreachable, kind { store().list("") })
        val a = Hand("a").apply { file.writeBytes(bytes(1)) }
        assertEquals(Outcome.Unavailable(Outcome.Why.Offline), a.sync())
    }

    /** The drive the folder is on isn't there: rclone shares the empty place under it. Nothing is written, and all goes on when it is back. */
    @Test(timeout = 90_000) fun theDriveIsGone() {
        start("--dir-cache-time", "1s")
        SaveEngine.setUp(store(), id)
        val a = Hand("a").apply { file.writeBytes(bytes(1)) }
        assertTrue(a.sync() is Outcome.Uploaded)
        val away = File(tmp.root, "away"); folder.renameTo(away); folder.mkdirs(); Thread.sleep(1_500)
        a.file.writeBytes(bytes(2))
        assertEquals(Outcome.Unavailable(Outcome.Why.NoMarker), a.sync())
        assertEquals("nothing is written beside the drive", 0, folder.list()!!.size)
        folder.delete(); away.renameTo(folder); Thread.sleep(1_500)
        assertTrue(a.sync() is Outcome.Uploaded)
    }

    /** The Wi-Fi goes after every so many bytes, the last one too: whatever is cut, no save is lost and the next try goes through. */
    @Test(timeout = 180_000) fun cutAnywhere() {
        start()
        SaveEngine.setUp(store(), id)
        val a = Hand("a"); val b = Hand("b")
        a.file.writeBytes(bytes(0)); assertTrue(a.sync() is Outcome.Uploaded); assertTrue(b.sync() is Outcome.Downloaded)
        var up = 0L; var down = 0L
        val parts = listOf(0.002, 0.05, 0.15, 0.3, 0.45, 0.6, 0.75, 0.85) + (0..14).map { 0.93 + it * 0.01 }
        var sent = 0; var got = 0
        for ((i, part) in parts.withIndex()) {
            val was = bytes(2 * i + 1); val now = bytes(2 * i + 2)
            // How much a whole one takes, each way, measured anew: a little more with every save the PC keeps.
            a.file.writeBytes(was)
            up = Cut(port, Long.MAX_VALUE).use { c -> assertTrue(a.sync(c.port) is Outcome.Uploaded); c.passed }
            down = Cut(port, Long.MAX_VALUE).use { c -> assertTrue(b.sync(c.port) is Outcome.Downloaded); c.passed }
            a.file.writeBytes(now)
            Cut(port, (up * part).toLong()).use { c ->
                val o = a.sync(c.port)
                assertTrue("$part $o", o is Outcome.Uploaded || o is Outcome.Unavailable)
                if (o is Outcome.Uploaded) sent++
            }
            assertTrue(a.file.readBytes().contentEquals(now))
            assertTrue(a.sync().let { it is Outcome.Uploaded || it is Outcome.Same })
            Cut(port, (down * part).toLong()).use { c ->
                val o = b.sync(c.port)
                assertTrue("$part $o", o is Outcome.Downloaded || o is Outcome.Unavailable)
                if (o is Outcome.Downloaded) got++
                assertTrue(b.file.readBytes().let { it.contentEquals(was) || it.contentEquals(now) })
            }
            assertTrue(b.sync().let { it is Outcome.Downloaded || it is Outcome.Same })
            assertTrue(b.file.readBytes().contentEquals(now))
        }
        println("SAVES: of ${parts.size} cuts up to and past the end, $sent uploads ($up bytes) and $got downloads ($down bytes) were whole before it")
        // Cuts on both sides of the end, or the last bytes were never tried.
        assertTrue(sent in 1 until parts.size); assertTrue(got in 1 until parts.size)
    }

    /** No room on the PC: a folder in memory of 200 KB, made without any rights on this computer. */
    @Test(timeout = 60_000) fun thePcIsFull() {
        val sh = "mount -t tmpfs -o size=200k none '${folder.path}' && exec \"$@\""
        assumeTrue(runCatching { ProcessBuilder("unshare", "-rm", "sh", "-c", "mount -t tmpfs none /tmp").start().waitFor() == 0 }.getOrDefault(false))
        start(before = listOf("unshare", "-rm", "sh", "-c", sh, "sh"))
        SaveEngine.setUp(store(), id)
        val a = Hand("a").apply { file.writeBytes(bytes(1)) }
        assertTrue(a.sync() is Outcome.Uploaded)
        a.file.writeBytes(bytes(2, 400_000))
        val o = a.sync()
        println("SAVES: a full PC says $o")
        assertTrue(o is Outcome.Full || o is Outcome.Unavailable)
        assertTrue(a.file.readBytes().contentEquals(bytes(2, 400_000)))
        // The one that is there is whole.
        val b = Hand("b"); assertTrue(b.sync() is Outcome.Downloaded); assertTrue(b.file.readBytes().contentEquals(bytes(1)))
    }

    /** A way to [to] that hangs up on everything after [budget] bytes in all. */
    private class Cut(private val to: Int, private val budget: Long) : java.io.Closeable {
        private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        val port get() = server.localPort
        private val left = java.util.concurrent.atomic.AtomicLong(budget)
        /** Bytes that went over it, both ways. */
        val passed get() = budget - left.get()
        private val open = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
        init {
            thread(isDaemon = true) {
                while (true) {
                    val c = try { server.accept() } catch (e: Exception) { break }
                    if (left.get() <= 0) { c.close(); continue }
                    val s = Socket("127.0.0.1", to); open += c; open += s
                    pump(c, s); pump(s, c)
                }
            }
        }
        private fun pump(a: Socket, b: Socket) = thread(isDaemon = true) {
            try {
                val buf = ByteArray(1024)
                while (true) {
                    val n = a.getInputStream().read(buf); if (n < 0) break
                    val may = left.getAndAdd(-n.toLong()).coerceIn(0, n.toLong()).toInt()
                    b.getOutputStream().write(buf, 0, may); b.getOutputStream().flush()
                    if (may < n) { open.forEach { runCatching { it.close() } }; break }
                }
            } catch (_: Exception) { }
            runCatching { a.close() }; runCatching { b.close() }
        }
        override fun close() { server.close(); open.forEach { runCatching { it.close() } } }
    }
}
