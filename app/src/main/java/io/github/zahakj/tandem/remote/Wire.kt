package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.NetGate
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/**
 * Every request to the PC goes through here, and only to [address]. A small HTTP/1.1 client over a socket of its own,
 * for three reasons: Android's own refuses WebDAV's PROPFIND, plain http stays forbidden for the rest of Tandem, and
 * the address a name leads to is checked on the very connection the password is sent on ([Address.privateAddress]).
 *
 * - [gate] runs before each request and on each block read, so private mode stops a download in the middle.
 * - Redirects are followed at most [HOPS] times and only within the same origin; any other ends in Moved.
 * - [auth] goes out as the Authorization header alone; nothing here writes a log.
 * - With [known], each new connection is asked what it is first, naming nobody ([Greeting]): the password follows on
 *   that very connection only when it still answers as the PC did. An address handed on to another machine gets nothing.
 * - Heads, bodies and times have limits.
 * - https checks the certificate as Android always does, or, with [pin], accepts exactly that certificate.
 */
class Wire(
    val address: Address,
    private val auth: String?,
    /** SHA-256 of the one certificate to accept, for a PC that made its own; null for the usual checks. */
    private val pin: String? = null,
    private val gate: () -> Unit = NetGate::check,
    private val resolve: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    private val connectMs: Int = 6_000,
    private val readMs: Int = 20_000,
    /** Where a connection comes from: [PcFinder] keeps its own to the Wi-Fi. */
    private val socket: () -> Socket = ::Socket,
    /** How the PC answered a stranger when it was connected ([greeting]); null to ask nothing first. */
    private val known: String? = null,
    /** How many connections are kept for the next requests: as many as are asked at once. */
    private val lanes: Int = 1,
) {
    /** What came back. [body] ends where the answer does. */
    class Reply(val status: Int, private val headers: Map<String, String>, val length: Long, val body: InputStream) {
        fun header(name: String): String? = headers[name.lowercase()]

        /** The whole body, at most [max] bytes; more is TooBig. */
        fun bytes(max: Int): ByteArray {
            if (length > max) throw SourceError(SourceError.Kind.TooBig)
            val out = java.io.ByteArrayOutputStream(if (length > 0) length.toInt() else 8 * 1024)
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = body.read(buf)
                if (n < 0) break
                if (out.size() + n > max) throw SourceError(SourceError.Kind.TooBig)
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }

        fun text(max: Int): String = String(bytes(max), Charsets.UTF_8)
    }

    private class Line(val socket: Socket, val input: BufferedInputStream) { var reusable = false }

    private val idle = ArrayDeque<Line>()
    private val live: MutableSet<Socket> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** What goes out with a request: [length] bytes, from the start each time it is opened. */
    class Upload(val length: Long, val type: String, val open: () -> InputStream)

    /** Sends a request and hands its answer to [read]. [path] is encoded and follows the address's own folder. */
    fun <T> request(
        method: String, path: String, headers: Map<String, String> = emptyMap(), body: ByteArray? = null,
        type: String = "application/json", read: (Reply) -> T,
    ): T = request(method, path, headers, body?.let { b -> Upload(b.size.toLong(), type) { b.inputStream() } }, read)

    /** The same with a body that is read as it goes. */
    fun <T> request(method: String, path: String, headers: Map<String, String>, body: Upload?, read: (Reply) -> T): T {
        val (reply, end) = send(method, address.base + path, headers, body)
        try { return read(reply) }
        // Hung up in the middle of the answer (Tandem's own say what they mean already).
        catch (e: IOException) { throw if (e.javaClass.name.startsWith("java")) broken(e) else e }
        finally { end.close() }
    }

    /** Like [request], leaving the answer open: close what comes with it. */
    fun open(method: String, path: String, headers: Map<String, String> = emptyMap()): Pair<Reply, Closeable> =
        send(method, address.base + path, headers, null)

    fun close() { synchronized(idle) { idle.toList().also { idle.clear() } }.forEach { it.socket.quietly() } }

    /** Ends every connection at once, the ones being read too. */
    fun cut() { live.toList().forEach { it.quietly() }; close() }

    /** What answers at the address, asked without a name or a password. */
    fun greeting(): String { gate(); val line = connect(); try { return greet(line) } catch (e: IOException) { throw e as? SourceError ?: broken(e) } finally { line.socket.quietly() } }

    private fun greet(line: Line): String {
        val (reply, end) = exchange(line, "OPTIONS", address.base + "/", emptyMap(), null, stranger = true)
        try { reply.bytes(64 * 1024); return Greeting.of(reply) } finally { end.close() }
    }

    /** A new connection, to the PC that was connected and no other. */
    private fun known(): Line {
        val line = connect()
        if (known.isNullOrEmpty() || auth == null || address.secure) return line
        try {
            if (greet(line) != known) throw SourceError(SourceError.Kind.NotIt)
        } catch (e: IOException) { line.socket.quietly(); throw e as? SourceError ?: broken(e) }
        return if (line.reusable) line else connect()
    }

    private fun send(method: String, target: String, headers: Map<String, String>, body: Upload?): Pair<Reply, Closeable> {
        var at = target
        for (hop in 0..HOPS) {
            val (reply, end) = once(method, at, headers, body)
            if (reply.status !in REDIRECTS) return reply to end
            val to = reply.header("location")
            end.close()
            at = sameOrigin(to, at) ?: throw SourceError(SourceError.Kind.Moved)
            // Only a plain read may be sent somewhere else on the same server.
            if (body != null && method != "PROPFIND") throw SourceError(SourceError.Kind.Moved)
        }
        throw SourceError(SourceError.Kind.Moved)
    }

    /** The path a redirect leads to when it stays on this very server; null otherwise. */
    private fun sameOrigin(location: String?, from: String): String? {
        val l = location?.trim()?.takeIf { it.isNotEmpty() && it.length < 4_000 && it.none { c -> c <= ' ' || c == '\\' } } ?: return null
        if (l.startsWith("//")) return null
        if (l.startsWith("/")) return l.substringBefore('#')
        if ("://" !in l) return (from.substringBefore('?').substringBeforeLast('/') + "/" + l).substringBefore('#')
        val u = runCatching { java.net.URI(l) }.getOrNull() ?: return null
        if (u.rawUserInfo != null) return null
        val secure = u.scheme.equals("https", true)
        if (!secure && !u.scheme.equals("http", true)) return null
        val port = if (u.port == -1) (if (secure) 443 else 80) else u.port
        val host = u.host?.removePrefix("[")?.removeSuffix("]")
        if (secure != address.secure || port != address.port || !host.equals(address.host, true)) return null
        return u.rawPath.orEmpty().ifEmpty { "/" } + (u.rawQuery?.let { "?$it" } ?: "")
    }

    private fun once(method: String, target: String, headers: Map<String, String>, body: Upload?): Pair<Reply, Closeable> {
        gate()
        val kept = synchronized(idle) { idle.removeLastOrNull() }
        if (kept != null) {
            // A kept connection may have been closed by the PC meanwhile: reads are simply asked again on a new one.
            if (method == "GET" || method == "HEAD" || method == "PROPFIND") {
                try { return exchange(kept, method, target, headers, body) } catch (e: SourceError) { kept.socket.quietly(); throw e } catch (_: IOException) { kept.socket.quietly() }
            } else kept.socket.quietly()
        }
        val fresh = known()
        try {
            return exchange(fresh, method, target, headers, body)
        } catch (e: SourceError) {
            fresh.socket.quietly(); throw e
        } catch (e: IOException) {
            fresh.socket.quietly(); throw broken(e)
        }
    }

    private fun connect(): Line {
        val all = try { resolve(address.host) } catch (e: IOException) { throw SourceError(SourceError.Kind.Unreachable, cause = e) }
        val usable = if (address.secure) all else all.filter(Address::privateAddress)
        if (all.isEmpty()) throw SourceError(SourceError.Kind.Unreachable)
        if (usable.isEmpty()) throw SourceError(SourceError.Kind.NotPrivate)
        var last: IOException? = null
        for (ip in usable.take(4)) {
            gate()
            val s = socket()
            live += s
            live.removeAll { it.isClosed }
            try {
                s.tcpNoDelay = true
                try { s.connect(InetSocketAddress(ip, address.port), connectMs) }
                catch (e: java.net.SocketTimeoutException) { throw SourceError(SourceError.Kind.Unreachable, cause = e, silent = true) }
                s.soTimeout = readMs
                val line = if (address.secure) secured(s) else s
                return Line(line, BufferedInputStream(line.getInputStream(), 64 * 1024))
            } catch (e: SourceError) { s.quietly(); if (!e.silent) throw e; last = e } catch (e: IOException) { s.quietly(); last = e }
        }
        throw last as? SourceError ?: broken(last ?: IOException("no address"))
    }

    private fun secured(plain: Socket): SSLSocket {
        var seen: String? = null
        val factory = if (pin == null) SSLSocketFactory.getDefault() as SSLSocketFactory else {
            val only = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw CertificateException()
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    val leaf = chain?.firstOrNull() ?: throw CertificateException("no certificate")
                    seen = fingerprint(leaf.encoded)
                    if (!MessageDigest.isEqual(seen!!.toByteArray(), pin.toByteArray())) throw CertificateException("another certificate")
                }
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            SSLContext.getInstance("TLS").apply { init(null, arrayOf(only), null) }.socketFactory
        }
        val s = factory.createSocket(plain, address.host, address.port, true) as SSLSocket
        s.soTimeout = readMs
        // The name must be the certificate's too. A pinned certificate is known by itself, whatever name is on it.
        if (pin == null) s.sslParameters = s.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
        try { s.startHandshake() } catch (e: SSLException) {
            s.quietly()
            if (pin != null && seen != null && seen != pin) throw SourceError(SourceError.Kind.OtherCertificate, detail = seen)
            if (pin == null && untrusted(e)) throw SourceError(SourceError.Kind.NewCertificate, detail = peek(), cause = e)
            // Plain http answering where https was asked for, and the like.
            throw SourceError(SourceError.Kind.NotIt, cause = e)
        }
        return s
    }

    private fun untrusted(e: Throwable): Boolean = generateSequence(e) { it.cause }.take(8).any { it is CertificateException || it is java.security.cert.CertPathValidatorException }

    /** The fingerprint of the certificate the PC shows, read on a connection that is dropped before anything is sent on it. */
    private fun peek(): String? {
        var seen: String? = null
        val looks = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw CertificateException()
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                seen = chain?.firstOrNull()?.let { fingerprint(it.encoded) }
                throw CertificateException("only looking")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(resolve(address.host).first(), address.port), connectMs)
                s.soTimeout = readMs
                (SSLContext.getInstance("TLS").apply { init(null, arrayOf(looks), null) }.socketFactory.createSocket(s, address.host, address.port, true) as SSLSocket).startHandshake()
            }
        }
        return seen
    }

    private fun exchange(line: Line, method: String, target: String, headers: Map<String, String>, body: Upload?, /** Names nobody, and hands the connection back to its caller. */ stranger: Boolean = false): Pair<Reply, Closeable> {
        val head = buildString {
            append(method).append(' ').append(target.ifEmpty { "/" }).append(" HTTP/1.1\r\n")
            append("Host: ").append(address.hostHeader).append("\r\n")
            append("User-Agent: Tandem\r\nAccept-Encoding: identity\r\nConnection: keep-alive\r\n")
            auth?.takeIf { !stranger }?.let { append("Authorization: ").append(it).append("\r\n") }
            for ((k, v) in headers) append(k).append(": ").append(v).append("\r\n")
            if (body != null) append("Content-Type: ").append(body.type).append("\r\nContent-Length: ").append(body.length).append("\r\n")
            append("\r\n")
        }
        // Nothing typed or received may add a line of its own.
        if (head.any { it.code > 0xff } || head.split("\r\n").any { l -> l.any { it < ' ' } }) throw SourceError(SourceError.Kind.BadAddress)
        val out = line.socket.getOutputStream()
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        // An answer may come before all is sent (no room, not allowed): the PC then stops listening, and says why.
        val stopped = if (body != null) send(body, out) else { out.flush(); null }
        val input = line.input
        var status: Int
        var fields: Map<String, String>
        do {
            val first = (if (stopped == null) line(input, HEAD) else try { line(input, HEAD) } catch (_: IOException) { throw stopped }) ?: throw stopped ?: EOFException()
            status = Regex("""HTTP/1\.[01] (\d{3})( .*)?""").matchEntire(first)?.groupValues?.get(1)?.toInt() ?: throw SourceError(SourceError.Kind.NotIt)
            fields = head(input)
        } while (status in 100..199)
        // Taken whole though not all of it was sent: that can't be.
        if (stopped != null && status < 400) throw stopped
        val length = fields["content-length"]?.trim()?.toLongOrNull()?.takeIf { it >= 0 } ?: -1L
        val chunked = fields["transfer-encoding"]?.contains("chunked", true) == true
        val empty = method == "HEAD" || status == 204 || status == 304
        val stream: Ending = when {
            empty -> Sized(input, 0)
            chunked -> Chunked(input)
            length >= 0 -> Sized(input, length)
            else -> Rest(input)
        }
        val keep = stopped == null && (empty || chunked || length >= 0) && !fields["connection"].orEmpty().contains("close", true)
        val end = Closeable {
            if (!keep || !stream.finished) line.socket.quietly()
            else if (stranger) line.reusable = true
            else synchronized(idle) { idle.addLast(line); if (idle.size > lanes) idle.removeFirst() else null }?.socket?.quietly()
        }
        return Reply(status, fields, if (chunked) -1 else if (empty) 0 else length, Gated(stream)) to end
    }

    /** Sends [body]; hands back why the PC stopped taking it. */
    private fun send(body: Upload, out: java.io.OutputStream): IOException? {
        val b = ByteArray(64 * 1024)
        var left = body.length
        body.open().use { from ->
            while (left > 0) {
                val n = from.read(b, 0, minOf(b.size.toLong(), left).toInt())
                if (n < 0) throw EOFException("shorter than it said")
                gate()
                try { out.write(b, 0, n) } catch (e: IOException) { return e }
                left -= n
            }
        }
        return try { out.flush(); null } catch (e: IOException) { e }
    }

    private fun head(input: InputStream): Map<String, String> {
        val out = HashMap<String, String>()
        var left = HEAD
        while (true) {
            val l = line(input, left) ?: throw EOFException()
            if (l.isEmpty()) return out
            left -= l.length
            if (left <= 0 || out.size > 100) throw SourceError(SourceError.Kind.TooBig)
            val c = l.indexOf(':')
            if (c > 0) out.putIfAbsent(l.substring(0, c).trim().lowercase(), l.substring(c + 1).trim())
        }
    }

    private fun broken(e: IOException): SourceError = SourceError(SourceError.Kind.Unreachable, cause = e)

    // --- Bodies ----------------------------------------------------------------------------------------------------

    /** Runs [gate] on every block, so nothing more is read once private mode is on. */
    private inner class Gated(private val inner: InputStream) : InputStream() {
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
        override fun read(b: ByteArray, off: Int, len: Int): Int { gate(); return inner.read(b, off, len) }
    }

    private abstract class Ending : InputStream() {
        var finished = false
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
    }

    private class Sized(private val from: InputStream, private var left: Long) : Ending() {
        init { finished = left == 0L }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val n = from.read(b, off, minOf(len.toLong(), left).toInt())
            if (n < 0) throw EOFException("cut short")
            left -= n
            if (left == 0L) finished = true
            return n
        }
    }

    private class Rest(private val from: InputStream) : Ending() {
        override fun read(b: ByteArray, off: Int, len: Int): Int = from.read(b, off, len)
    }

    private class Chunked(private val from: InputStream) : Ending() {
        private var left = 0L
        private var first = true
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (finished) return -1
            if (left == 0L) {
                if (!first && line(from, 8) != "") throw IOException("bad chunk")
                first = false
                val size = line(from, 200)?.substringBefore(';')?.trim()?.takeIf { it.length in 1..15 }?.toLongOrNull(16)?.takeIf { it >= 0 } ?: throw IOException("bad chunk")
                if (size == 0L) {
                    var trailers = 0
                    while (true) { val l = line(from, HEAD) ?: throw EOFException(); if (l.isEmpty()) break; if (++trailers > 50) throw IOException("bad chunk") }
                    finished = true
                    return -1
                }
                left = size
            }
            val n = from.read(b, off, minOf(len.toLong(), left).toInt())
            if (n < 0) throw EOFException("cut short")
            left -= n
            return n
        }
    }

    companion object {
        private const val HOPS = 3
        private const val HEAD = 32 * 1024
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)

        private fun Socket.quietly() { runCatching { close() } }

        /** One line of a head, without its end; null at the end of the stream. */
        private fun line(input: InputStream, max: Int): String? {
            val out = StringBuilder()
            while (true) {
                val c = input.read()
                if (c < 0) return if (out.isEmpty()) null else throw EOFException()
                if (c == '\n'.code) return out.toString().removeSuffix("\r")
                if (out.length >= max) throw SourceError(SourceError.Kind.TooBig)
                out.append(c.toChar())
            }
        }

        /** A certificate's SHA-256, as "3F 9A …" pairs without spaces, uppercase. */
        fun fingerprint(certificate: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(certificate).joinToString("") { "%02X".format(java.util.Locale.ROOT, it.toInt() and 0xff) }

        fun basic(user: String, password: String): String =
            "Basic " + java.util.Base64.getEncoder().encodeToString("$user:$password".toByteArray(Charsets.UTF_8))

        fun bearer(token: String): String = "Bearer $token"
    }
}
