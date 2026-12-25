package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.PrivateOffline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/** Where Tandem talks to for games on a PC, and what it never does there (Address.kt, Wire.kt). */
class WireTest {
    private fun kind(block: () -> Unit): SourceError.Kind = assertThrows(SourceError::class.java) { block() }.kind
    private fun ip(s: String) = InetAddress.getByName(s)

    // --- Addresses ---------------------------------------------------------------------------------------------------

    @Test fun plainHttpIsForHomeOnly() {
        for (a in listOf("192.168.1.20:8080", "10.0.0.2", "172.16.4.4", "127.0.0.1:18090", "100.64.1.2", "nas", "pc.local:8080", "http://192.168.1.20", "http://[fd00::1]:80"))
            assertFalse(a, Address.parse(a).secure)
        for (a in listOf("games.example.com", "https://192.168.1.20", "https://games.example.com/dav")) assertTrue(a, Address.parse(a).secure)
        assertEquals(SourceError.Kind.NotPrivate, kind { Address.parse("http://8.8.8.8") })
        assertEquals(SourceError.Kind.NotPrivate, kind { Address.parse("http://172.32.0.1") })
        assertEquals(SourceError.Kind.NotPrivate, kind { Address.parse("http://100.128.0.1") })
    }

    @Test fun oddAddressesAreRefused() {
        for (a in listOf("", "ftp://pc", "http://user:pw@192.168.1.2", "http://192.168.1.2/?x=1", "http://192.168.1.2/#x", "http://192.168.1.2/../x", "http://192.168.1.2/%2e%2e/x", "a b", "http://192.168.1.2:99999", "http://1234567", "file:///etc"))
            assertEquals(a, SourceError.Kind.BadAddress, kind { Address.parse(a) })
    }

    @Test fun privateRanges() {
        for (a in listOf("10.1.2.3", "172.31.255.1", "192.168.0.1", "127.0.0.1", "169.254.1.1", "100.127.255.1", "::1", "fd12::1", "fe80::1", "::ffff:192.168.1.1")) assertTrue(a, Address.privateAddress(ip(a)))
        for (a in listOf("8.8.8.8", "172.15.0.1", "172.32.0.1", "100.63.0.1", "192.169.0.1", "0.0.0.0", "224.0.0.1", "2001:4860:4860::8888")) assertFalse(a, Address.privateAddress(ip(a)))
    }

    /** A home name that suddenly leads to the internet gets no password over plain http. */
    @Test fun aNameThatLeadsOutsideIsNotSentTo() {
        val w = Wire(Address.parse("nas:8080"), "Basic x", gate = {}, resolve = { listOf(ip("8.8.8.8")) }, connectMs = 200)
        assertEquals(SourceError.Kind.NotPrivate, kind { w.request("GET", "/") { it.status } })
    }

    // --- Requests ----------------------------------------------------------------------------------------------------

    @Test fun theKeyGoesInItsHeaderAndNowhereElse() {
        FakePc { FakePc.Say(200, "ok".toByteArray()) }.use { pc ->
            assertEquals("ok", pc.wire(Wire.bearer("rmm_secret")).request("GET", "/a?b=1") { it.text(100) })
            val a = pc.asked.single()
            assertEquals("Bearer rmm_secret", a.headers["authorization"])
            assertFalse("secret" in a.path)
            assertTrue(a.headers.filterKeys { it != "authorization" }.values.none { "secret" in it })
        }
    }

    @Test fun aRedirectElsewhereIsNeverFollowed() {
        FakePc { FakePc.Say(200) }.use { other ->
            var to = ""
            FakePc { a -> if (a.path == "/there") FakePc.Say(200, "here".toByteArray()) else FakePc.Say(302, headers = mapOf("Location" to to)) }.use { pc ->
                for (t in listOf("http://127.0.0.1:${other.port}/x", "//127.0.0.1:${other.port}/x", "https://127.0.0.1:${pc.port}/x", "http://localhost:${pc.port}/x", "file:///etc/passwd")) {
                    to = t
                    assertEquals(t, SourceError.Kind.Moved, kind { pc.wire("Basic x").request("GET", "/") { it.status } })
                }
                assertTrue(other.asked.isEmpty())
                to = "/there"
                assertEquals("here", pc.wire("Basic x").request("GET", "/") { it.text(10) })
                // Round and round ends.
                to = "/again"
                assertEquals(SourceError.Kind.Moved, kind { pc.wire().request("GET", "/") { it.status } })
            }
        }
    }

    @Test fun privateModeStopsBeforeAndInTheMiddle() {
        var closed = true
        val gate = { if (closed) throw PrivateOffline() }
        FakePc { FakePc.Say(200, ByteArray(4 shl 20)) }.use { pc ->
            val w = pc.wire(gate = gate)
            assertThrows(PrivateOffline::class.java) { w.request("GET", "/") { it.status } }
            assertTrue("nothing was asked", pc.asked.isEmpty())
            closed = false
            val (r, end) = w.open("GET", "/")
            end.use {
                val b = ByteArray(1000)
                assertTrue(r.body.read(b) > 0)
                closed = true
                assertThrows(PrivateOffline::class.java) { r.body.read(b) }
            }
        }
    }

    @Test fun answersHaveLimits() {
        FakePc { FakePc.Say(200, ByteArray(5000)) }.use { pc -> assertEquals(SourceError.Kind.TooBig, kind { pc.wire().request("GET", "/") { it.bytes(4000) } }) }
        FakePc { FakePc.Say(200, raw = ("HTTP/1.1 200 OK\r\n" + "A: b\r\n".repeat(200_000)).toByteArray()) }.use { pc -> assertThrows(SourceError::class.java) { pc.wire().request("GET", "/") { it.status } } }
        FakePc { FakePc.Say(200, raw = "SSH-2.0-OpenSSH\r\n\r\n".toByteArray()) }.use { pc -> assertThrows(SourceError::class.java) { pc.wire().request("GET", "/") { it.status } } }
        // Hung up early: never taken for the whole of it.
        FakePc { FakePc.Say(200, ByteArray(5000), cut = 100) }.use { pc -> assertEquals(SourceError.Kind.Unreachable, kind { pc.wire().request("GET", "/") { it.bytes(9000) } }) }
    }

    @Test fun chunkedAnswersAreRead() {
        FakePc { FakePc.Say(200, raw = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\nabcd\r\n3;x=y\r\nefg\r\n0\r\n\r\n".toByteArray()) }.use { pc -> assertEquals("abcdefg", pc.wire().request("GET", "/") { it.text(100) }) }
    }

    @Test fun nothingThereIsUnreachable() {
        val port = FakePc { FakePc.Say(200) }.let { it.close(); it.port }
        assertEquals(SourceError.Kind.Unreachable, kind { Wire(Address.parse("127.0.0.1:$port"), null, gate = {}, connectMs = 500).request("GET", "/") { it.status } })
    }

    /** A firewall that drops the attempt is told from a PC that says no: a full line of waiting connections drops them too. */
    @Test fun droppedIsSilentAndRefusedIsNot() {
        fun fails(port: Int) = assertThrows(SourceError::class.java) { Wire(Address.parse("127.0.0.1:$port"), null, gate = {}, connectMs = 400).request("GET", "/") { it.status } }
        val gone = FakePc { FakePc.Say(200) }.let { it.close(); it.port }
        assertFalse(fails(gone).silent)
        java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { full ->
            val waiting = List(4) { java.net.Socket().also { s -> runCatching { s.connect(full.localSocketAddress, 200) } } }
            try { fails(full.localPort).let { assertTrue(it.silent); assertEquals(SourceError.Kind.Unreachable, it.kind); assertTrue(it.passing) } } finally { waiting.forEach { it.close() } }
        }
    }

    @Test fun percentPaths() {
        assertEquals("a%20b/c%23%3F%25/%C3%A9", Percent.path("a b/c#?%/é"))
        assertEquals("a b/é", Percent.decode("a%20b/%C3%A9"))
        assertNull(Percent.decode("%zz"))
    }
}
