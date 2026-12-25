package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.PrivateOffline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Looking for the PC: where it asks, what it sends, how much at once, and that it ends. */
class PcFinderTest {
    private val own = InetAddress.getByName("192.168.1.30")

    /** A home of one machine a [pc] address: every connection is noted, and only those lead anywhere. */
    private class Home(private val pc: Map<String, FakePc>, private val slowMs: Long = 0) {
        val tried = CopyOnWriteArrayList<InetSocketAddress>()
        val now = AtomicInteger(); val most = AtomicInteger()
        val socket: () -> Socket = {
            object : Socket() {
                override fun connect(endpoint: SocketAddress, timeout: Int) {
                    tried += endpoint as InetSocketAddress
                    most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
                    try {
                        if (slowMs > 0) Thread.sleep(slowMs)
                        val to = pc[endpoint.address.hostAddress] ?: throw IOException("nobody")
                        super.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), to.port), timeout)
                    } finally { now.decrementAndGet() }
                }
            }
        }
    }

    private fun search(home: Home, gate: () -> Unit = {}, prefix: Int = 24, longestMs: Long = 10_000): Pair<List<String>, Boolean> {
        val found = CopyOnWriteArrayList<String>(); val over = CountDownLatch(1)
        PcFinder(HomeWifi(own, prefix, home.socket), 8080, gate, 500, longestMs, null, { found += it }, { over.countDown() }).start()
        val ended = over.await(15, TimeUnit.SECONDS)
        return found to ended
    }

    @Test fun findsASharedFolderAndNothingElse() {
        val files = mapOf("snes/a.sfc" to ByteArray(3)); val auth = Wire.basic("tandem", "secret")
        // rclone 1.76, 1.75 and before, and long ago; and one without a password.
        val share = FakePc(answer = FakePc.folder(files, auth))
        val tells = FakePc(answer = FakePc.folder(files, auth, tells = true))
        val old = FakePc(answer = FakePc.folder(files, auth, realm = "rclone"))
        val open = FakePc(answer = FakePc.folder(files))
        val site = FakePc { FakePc.Say(200, "hello".toByteArray()) }
        val shut = FakePc { FakePc.Say(401, headers = mapOf("WWW-Authenticate" to "Basic realm=\"router\"")) }
        val camera = FakePc { FakePc.Say(401, headers = mapOf("WWW-Authenticate" to "Digest realm=\"\", nonce=\"1\"")) }
        val home = Home(mapOf("192.168.1.20" to share, "192.168.1.21" to tells, "192.168.1.22" to old, "192.168.1.23" to open, "192.168.1.1" to site, "192.168.1.5" to shut, "192.168.1.6" to camera))
        val (found, ended) = search(home)
        assertEquals((20..23).map { "192.168.1.$it" }.toSet() to true, found.toSet() to ended)
        // One request each, that names nobody and carries nothing.
        for (pc in listOf(share, tells, old, open, site, shut, camera)) {
            val a = pc.asked.single()
            assertEquals("OPTIONS" to "/", a.method to a.path)
            assertEquals("", a.body)
            assertEquals(emptySet<String>(), a.headers.keys.filter { "auth" in it || "cookie" in it }.toSet())
            // The program says its own name, as in every request; nothing about the person or the device.
            assertEquals(setOf("host", "connection", "user-agent", "accept-encoding"), a.headers.keys + setOf("host", "connection", "user-agent", "accept-encoding"))
            assertFalse((a.headers.toString() + a.path).let { "secret" in it || "192.168.1.30" in it })
            pc.close()
        }
        // The whole of its own network but itself, each once, on the one port, a few at a time.
        assertEquals((1..254).filter { it != 30 }.map { "192.168.1.$it" }.toSet(), home.tried.map { it.address.hostAddress }.toSet())
        assertEquals(253, home.tried.size)
        assertEquals(setOf(8080), home.tried.map { it.port }.toSet())
        assertTrue(home.most.get() <= PcFinder.AT_ONCE)
    }

    @Test fun neverMoreThanItsOwnCornerOfTheHomeNetwork() {
        fun of(a: String, prefix: Int) = PcFinder.candidates(InetAddress.getByName(a), prefix)
        assertEquals(253, of("10.4.7.9", 8).size)
        assertTrue(of("10.4.7.9", 8).all { it.startsWith("10.4.7.") })
        assertEquals("192.168.1.31", of("192.168.1.30", 24).let { l -> assertTrue("192.168.1.29" in l.take(2)); "192.168.1.31".takeIf { it in l.take(2) } })
        assertEquals((33..46).filter { it != 40 }.map { "192.168.1.$it" }.toSet(), of("192.168.1.40", 28).toSet())
        for (a in listOf("8.8.8.8", "100.64.1.2", "127.0.0.1", "169.254.3.4", "172.32.0.4", "fd00::5")) assertEquals(a, emptyList<String>(), of(a, 24))
        assertEquals(emptyList<String>(), of("192.168.1.30", 32))
    }

    @Test fun privateModeAsksNobody() {
        val home = Home(emptyMap())
        assertEquals(emptyList<String>() to true, search(home, gate = { throw PrivateOffline() }))
        assertEquals(0, home.tried.size)
    }

    @Test fun closingEndsItAtOnce() {
        val home = Home(emptyMap(), slowMs = 200)
        val over = AtomicInteger()
        val f = PcFinder(HomeWifi(own, 24, home.socket), 8080, {}, found = {}, over = { over.incrementAndGet() })
        f.start(); Thread.sleep(300); f.close()
        Thread.sleep(300)
        val then = home.tried.size
        Thread.sleep(700)
        assertEquals(then, home.tried.size)
        assertTrue(then <= 3 * PcFinder.AT_ONCE)
        assertEquals("nobody is told once it was closed", 0, over.get())
    }

    @Test fun itEndsByItself() {
        val home = Home(emptyMap(), slowMs = 400)
        val t = System.nanoTime()
        assertTrue(search(home, longestMs = 1_000).second)
        assertTrue((System.nanoTime() - t) / 1_000_000 < 3_000)
        assertTrue(home.tried.size < 100)
    }
}
