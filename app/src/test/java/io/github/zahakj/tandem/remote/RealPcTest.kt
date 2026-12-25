package io.github.zahakj.tandem.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

/**
 * The sources against a real server instead of the made-up one, skipped unless told where it is. Each is an
 * environment variable of words with spaces between them, and the folder the server shares, to compare every byte:
 *
 *     TANDEM_TEST_FOLDER="http://127.0.0.1:18090 tandem password /path/to/Games [certificate pin]"
 *     TANDEM_TEST_ROMM="http://127.0.0.1:18080 rmm_key /path/to/library/roms"
 *     TANDEM_TEST_PAIR="http://127.0.0.1:18080 user password"
 */
class RealPcTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun words(name: String): List<String> { val v = System.getenv(name); assumeTrue(!v.isNullOrBlank()); return v!!.trim().split(' ') }

    private fun getsEveryGame(open: () -> Source, local: File) {
        val source = open()
        val t0 = System.nanoTime()
        val list = source.list(null) {}
        val t1 = System.nanoTime()
        val again = source.list(list) {}
        val t2 = System.nanoTime()
        assertTrue("nothing changed", list.sameAs(again))
        val index = RemoteIndex(list)
        val games = index.games(FakePc.platforms).values.flatten()
        println("PC: ${list.files.size} files, ${games.size} games (few systems are known here), ${list.details.size} with details; list ${(t1 - t0) / 1_000_000} ms, again ${(t2 - t1) / 1_000_000} ms")
        assertTrue(games.isNotEmpty())
        val root = tmp.newFolder("ROMs")
        val done = HashMap<String, List<String>>()
        val failed = ArrayList<String>()
        val q = Queue(File(tmp.root, "queue.json"), { open() }, finished = { j, n -> done[j.id] = n }, nap = {}, room = { 1L shl 40 })
        val some = games.take(25)
        for (g in some) {
            val r = g.remote!!
            q.add(Job(r.path, r.path, g.title, g.platform.id, root.path, File(root, g.platform.id).path, Plans.make(source, index, r), r.unpack))
        }
        q.work()
        q.jobs.filter { it.stage != Stage.Done }.mapTo(failed) { "${it.title}: ${it.stage} ${it.trouble}" }
        assertEquals(emptyList<String>(), failed)
        assertEquals(some.size, done.size)
        val here = root.walkTopDown().filter { it.isFile }.toList()
        val there = local.walkTopDown().filter { it.isFile }.groupBy({ it.name }, ::md5)
        for (f in here) if (some.none { it.remote!!.unpack }) assertTrue(f.name, md5(f) in there[f.name].orEmpty())
        // Half of a file, then the rest of it.
        val f = list.files.first { it.size in 1000..5_000_000 }
        val (first, tag) = source.open(f).use { s -> ByteArray(500).also { b -> var n = 0; while (n < 500) n += s.stream.read(b, n, 500 - n) } to s.validator }
        val rest = source.open(f, 500, tag).use { s -> assertEquals(500L, s.from); s.stream.readBytes() }
        assertTrue(md5(first + rest) in there[f.name].orEmpty())
        println("PC: ${some.size} games got (${here.size} files, ${here.sumOf { it.length() }} bytes), a file in two parts, tag ${if (tag != null) "kept" else "none"}")
        source.close()
    }

    private fun md5(f: File) = MessageDigest.getInstance("MD5").let { d -> f.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }; d.digest().joinToString("") { "%02x".format(it) } }
    private fun md5(b: ByteArray) = MessageDigest.getInstance("MD5").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun aRealFolder() {
        val w = words("TANDEM_TEST_FOLDER")
        val open = { FolderSource(Wire(Address.parse(w[0]), Wire.basic(w[1], w[2]), w.getOrNull(4), gate = {})) }
        println("PC: " + open().check())
        getsEveryGame(open, File(w[3]))
    }

    @Test fun aRealFolderOfManyGames() {
        val w = words("TANDEM_TEST_MANY")
        val s = FolderSource(Wire(Address.parse(w[0]), Wire.basic(w[1], w[2]), gate = {}))
        val t0 = System.nanoTime(); val list = s.list(null) {}
        val t1 = System.nanoTime(); val games = RemoteIndex(list).games(FakePc.platforms).values.sumOf { it.size }
        val t2 = System.nanoTime()
        println("PC: ${list.files.size} files in ${(t1 - t0) / 1_000_000} ms, $games games in ${(t2 - t1) / 1_000_000} ms")
        assertTrue(list.files.size > 5_000)
    }

    /**
     * A folder on a PC in this home, read and nothing else: how it answers a stranger, whether the search finds it
     * (from this computer's own address there), and how long a look takes until its games and until all of it.
     *
     *     TANDEM_TEST_HOME="http://192.168.1.20:8080 tandem password 192.168.1.30"
     */
    @Test fun aRealHome() {
        val w = words("TANDEM_TEST_HOME")
        val a = Address.parse(w[0])
        println("PC: a stranger is told \"${Wire(a, null, gate = {}).greeting()}\"")
        val found = java.util.concurrent.CopyOnWriteArrayList<String>(); val over = java.util.concurrent.CountDownLatch(1)
        val t = System.nanoTime(); var at = 0L
        PcFinder(HomeWifi(java.net.InetAddress.getByName(w[3]), 24) { java.net.Socket() }, a.port, {}, found = { if (it == a.host) at = System.nanoTime() - t; found += it }, over = { over.countDown() }).start()
        over.await()
        println("PC: ${found.size} found, the right one ${if (a.host in found) "after ${at / 1_000_000} ms" else "missing"}, all asked in ${(System.nanoTime() - t) / 1_000_000} ms")
        assertTrue(a.host in found)
        repeat(3) {
            val s = FolderSource(Wire(a, Wire.basic(w[1], w[2]), gate = {}, known = Greeting.SHARE, lanes = FolderSource.AT_ONCE))
            val t0 = System.nanoTime(); var first = 0L; var games = 0
            val l = s.list(null, { if (first == 0L) { games = RemoteIndex(it).games(FakePc.platforms).values.sumOf { g -> g.size }; first = System.nanoTime() - t0 } }) {}
            val all = System.nanoTime() - t0
            val i = RemoteIndex(l); val g = i.games(FakePc.platforms).values.flatten()
            val art = PcPictures(i) { f -> s.open(f).use { it.stream.readBytes() } }
            println("PC: $games games after ${first / 1_000_000} ms; ${l.files.size} files, ${g.size} games after ${all / 1_000_000} ms; ${g.count { art.of(it.remote!!, io.github.zahakj.tandem.data.MediaKind.Box) != null }} with a picture there")
            s.close()
        }
    }

    @Test fun aRealRomm() {
        val w = words("TANDEM_TEST_ROMM")
        val open = { RommSource(Wire(Address.parse(w[0]), Wire.bearer(w[1]), gate = {})) }
        println("PC: " + open().check())
        getsEveryGame(open, File(w[2]))
        val s = open()
        val art = s.list(null) {}.details.values.firstOrNull { it.art != null }
        if (art != null) println("PC: cover of ${assertNotNull(s.art(art, 4_000_000)).let { s.art(art, 4_000_000)!!.size }} bytes")
        else println("PC: no covers there")
    }

    /** Both ways to connect, with the test server's own user approving as a browser would. */
    @Test fun aRealRommPairs() {
        val w = words("TANDEM_TEST_PAIR")
        val nobody = Wire(Address.parse(w[0]), null, gate = {})
        val user = Wire(Address.parse(w[0]), Wire.basic(w[1], w[2]), gate = {})
        fun post(path: String, body: String) = user.request("POST", path, mapOf("Accept" to "application/json", "Content-Type" to "application/json"), body.toByteArray()) { r ->
            r.status to r.text(1 shl 20)
        }
        val scopes = RommSource.READ.joinToString(",") { "\"$it\"" }

        val p = RommSource.startPairing(nobody, "tandem-test-" + System.nanoTime(), "Tandem test", "0")!!
        assertEquals(null, RommSource.askPairing(nobody, p))
        val yes = post("/api/auth/device/approve", """{"user_code":"${p.code}","approved_scopes":[$scopes]}""")
        assertTrue(yes.toString(), yes.first in 200..201)
        val key = RommSource.askPairing(nobody, p)!!
        println("PC: paired by device: " + RommSource(Wire(Address.parse(w[0]), Wire.bearer(key.token), gate = {})).check())

        val made = post("/api/client-tokens", """{"name":"Tandem test","scopes":[$scopes]}""").second
        val id = Regex("\"id\":\\s*(\\d+)").find(made)!!.groupValues[1]
        val code = Regex("\"code\":\\s*\"([^\"]+)\"").find(post("/api/client-tokens/$id/pair", "{}").second)!!.groupValues[1]
        val second = RommSource.exchange(nobody, code)
        println("PC: paired by code: " + RommSource(Wire(Address.parse(w[0]), Wire.bearer(second), gate = {})).check())
    }

    /**
     * A real rclone on this computer, sharing links into a "drive" of made-up files that goes and comes, and stopped and
     * started as a PC is. TANDEM_TEST_RCLONE is the program's path.
     */
    @Test(timeout = 90_000) fun aRealDriveComesAndGoes() {
        val program = words("TANDEM_TEST_RCLONE").first()
        val top = java.nio.file.Files.createTempDirectory("tandem-drive").toFile()
        val drive = java.io.File(top, "drive"); val away = java.io.File(top, "away"); val share = java.io.File(top, "share")
        val big = ByteArray(40_000_000) { (it * 7).toByte() }
        for (s in listOf("gba", "snes")) { java.io.File(drive, s).mkdirs(); java.io.File(share, s).mkdirs() }
        java.io.File(share, "nes").mkdirs(); java.io.File(share, "nes/Own.nes").writeBytes(ByteArray(40))
        for (n in 1..9) {
            java.io.File(drive, "gba/Gba $n.gba").writeBytes(if (n == 1) big else ByteArray(100 + n)); java.io.File(drive, "snes/Snes $n.sfc").writeBytes(ByteArray(200 + n))
            for (f in listOf("gba/Gba $n.gba", "snes/Snes $n.sfc")) java.nio.file.Files.createSymbolicLink(java.io.File(share, f).toPath(), java.io.File(drive, f).toPath())
        }
        // Below the ports handed out to connections: one that is trying again there could otherwise be put through to itself.
        val port = (20_000..30_000).first { p -> runCatching { java.net.ServerSocket(p).close() }.isSuccess }
        fun start() = ProcessBuilder(program, "serve", "webdav", share.path, "--copy-links", "--read-only", "--dir-cache-time", "1s", "--bwlimit", "20M", "--addr", "127.0.0.1:$port", "--user", "t", "--pass", "t").redirectErrorStream(true).redirectOutput(java.io.File(top, "log")).start().also { Thread.sleep(1_500) }
        fun wire() = Wire(Address.parse("127.0.0.1:$port"), Wire.basic("t", "t"), gate = {}, known = Greeting.SHARE, lanes = FolderSource.AT_ONCE)
        var pc = start()
        try {
            fun paths(l: RemoteListing) = RemoteIndex(l).games(FakePc.platforms).values.flatten().mapTo(HashSet()) { it.remote!!.path }
            fun look(was: RemoteListing?, full: Boolean = false): RemoteListing { val now = FolderSource(wire()).list(if (full) null else was) {}; return if (was == null) now else Losses.keep(was, now, paths(was), 5_000) }
            val first = look(null)
            assertEquals(19, first.files.size)
            // Unplugged in the middle of a download, and the PC restarted without it.
            val root = java.io.File(top, "ROMs").apply { mkdirs() }
            val q = Queue(java.io.File(top, "q"), source = { FolderSource(wire()) }, nap = { Thread.sleep(minOf(it, 5)) }, room = { Long.MAX_VALUE },
                lost = { s, _ -> try { s.open(RemoteFile("gba/Gba 2.gba", 102, 0)).use { it.stream.read() < 0 } } catch (e: SourceError) { if (e.passing) throw e; true } })
            q.add(Job("gba/Gba 1.gba", "k", "k", "gba", root.path, java.io.File(root, "gba").path, listOf(Part("gba/Gba 1.gba", big.size.toLong(), to = "Gba 1.gba"))))
            var broke: Throwable? = null
            val t = Thread { try { q.work() } catch (e: Throwable) { broke = e } }.also { it.start() }
            fun now() = "${q.jobs.single().let { "${it.stage} ${it.trouble}" }} ${q.waits}, ${q.gotBytes} bytes, $broke, " + java.io.File(top, "log").readText()
            fun soon(what: String, done: () -> Boolean) { val end = System.nanoTime() + 10_000_000_000; while (!done()) { if (System.nanoTime() > end) throw AssertionError("$what: ${now()}"); Thread.sleep(1) } }
            soon("a download under way") { q.gotBytes >= 1_000_000 }
            assertTrue("in the middle: ${now()}", t.isAlive && q.gotBytes < big.size)
            pc.destroyForcibly().waitFor(); drive.renameTo(away)
            soon("the queue stops for a PC that is off") { !t.isAlive }
            println("DRIVE: PC off in the middle: ${q.jobs.single().stage} ${q.waits}, ${q.got(q.jobs.single())} bytes kept")
            assertEquals(Waits.Pc, q.waits)
            pc = start()
            q.work()
            println("DRIVE: PC back without its drive: ${q.jobs.single().stage} ${q.waits}, ${q.got(q.jobs.single())} bytes kept")
            assertEquals(Waits.Files, q.waits)
            // A download that waits for a drive has everything asked for: links keep their folder's date.
            val gone = look(first, full = true)
            assertEquals(18, gone.away.size); assertEquals(first.files.toSet(), gone.files.toSet())
            away.renameTo(drive); Thread.sleep(1_500)
            val back = look(gone)
            assertTrue(back.away.isEmpty() && back.added.isEmpty()); assertEquals(first.files.toSet(), back.files.toSet())
            val had = q.got(q.jobs.single())
            q.work()
            assertEquals(Stage.Done, q.jobs.single().stage)
            assertTrue(java.io.File(root, "gba/Gba 1.gba").readBytes().contentEquals(big))
            println("DRIVE: all back; the download went on from $had")
            // One game really deleted.
            java.io.File(share, "gba/Gba 3.gba").delete(); Thread.sleep(1_500)
            assertEquals(18, look(back).let { assertTrue(it.away.isEmpty()); it.files.size })
        } finally { pc.destroyForcibly(); top.deleteRecursively() }
    }
}
