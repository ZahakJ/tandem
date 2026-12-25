package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.Platform
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ServerSocketFactory

/** A small HTTP server on this computer, for the client's tests: [answer] decides, [asked] remembers every request. */
class FakePc(sockets: ServerSocketFactory = ServerSocketFactory.getDefault(), private val answer: (Ask) -> Say) : Closeable {
    class Ask(val method: String, val path: String, val headers: Map<String, String>, val body: String)
    class Say(val status: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap(), /** Hangs up after this many bytes of the body. */ val cut: Int = -1, /** The whole answer as it is, in place of the rest. */ val raw: ByteArray? = null, /** Rests this long after every 64 KB. */ val pace: Long = 0)

    private val server: ServerSocket = sockets.createServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val asked = CopyOnWriteArrayList<Ask>()
    val port: Int get() = server.localPort
    @Volatile private var over = false

    init {
        Thread { while (!over) { val s = runCatching { server.accept() }.getOrNull() ?: break; Thread { runCatching { s.use(::serve) } }.apply { isDaemon = true }.start() } }.apply { isDaemon = true }.start()
    }

    private fun line(i: InputStream): String? {
        val b = StringBuilder()
        while (true) { val c = i.read(); if (c < 0) return if (b.isEmpty()) null else b.toString(); if (c == '\n'.code) return b.toString().trimEnd('\r'); b.append(c.toChar()) }
    }

    private fun serve(s: Socket) {
        val i = s.getInputStream().buffered()
        while (true) {
            val first = line(i)?.split(' ') ?: return
            val h = HashMap<String, String>()
            while (true) { val l = line(i) ?: return; if (l.isEmpty()) break; h[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':').trim() }
            val body = ByteArray(h["content-length"]?.toInt() ?: 0).also { b -> var at = 0; while (at < b.size) { val n = i.read(b, at, b.size - at); if (n < 0) return; at += n } }
            val a = Ask(first[0], first[1], h, String(body))
            asked += a
            val r = answer(a)
            val o = s.getOutputStream()
            if (r.raw != null) { o.write(r.raw); o.flush(); return }
            val head = StringBuilder("HTTP/1.1 ${r.status} X\r\n")
            if ("Content-Length" !in r.headers) head.append("Content-Length: ${r.body.size}\r\n")
            r.headers.forEach { (k, v) -> head.append("$k: $v\r\n") }
            o.write((head.toString() + "\r\n").toByteArray())
            if (r.cut >= 0) { o.write(r.body, 0, r.cut); o.flush(); return }
            if (r.pace == 0L) o.write(r.body) else for (at in r.body.indices step 65_536) { o.write(r.body, at, minOf(65_536, r.body.size - at)); o.flush(); Thread.sleep(r.pace) }
            o.flush()
        }
    }

    override fun close() { over = true; server.close() }

    fun wire(auth: String? = null, pin: String? = null, gate: () -> Unit = {}, scheme: String = "http", base: String = "") =
        Wire(Address.parse("$scheme://127.0.0.1:$port$base"), auth, pin, gate, connectMs = 2_000, readMs = 3_000)

    companion object {
        /**
         * Serves [files] (path to bytes) as a WebDAV folder with ranges and tags, for [user] and [password]. As rclone
         * 1.76 does, it says nothing of itself before the password; with [tells] as 1.53 to 1.75 did, what it is.
         */
        fun folder(files: Map<String, ByteArray>, auth: String? = null, tells: Boolean = false, realm: String = ""): (Ask) -> Say = answer@{ a ->
            val known = auth == null || a.headers["authorization"] == auth
            if (a.method == "OPTIONS" && (known || tells)) return@answer Say(200, headers = mapOf("Dav" to "1, 2", "Allow" to "OPTIONS, PROPFIND", "Server" to "rclone/v1.75.1"))
            if (!known) return@answer Say(401, "401 Unauthorized\n".toByteArray(), mapOf("Www-Authenticate" to "Basic realm=\"$realm\"", "Content-Type" to "text/plain"))
            val path = Percent.decode(a.path)!!.trim('/')
            when (a.method) {
                "PROPFIND" -> {
                    if (path.isNotEmpty() && files.keys.none { it.startsWith("$path/") }) return@answer Say(404)
                    val within = if (path.isEmpty()) "" else "$path/"
                    val names = files.keys.filter { it.startsWith(within) }.map { it.removePrefix(within) }
                    val dirs = names.filter { '/' in it }.map { it.substringBefore('/') }.distinct()
                    Say(207, dav(listOf(Triple(path, true, 0L)) + dirs.map { Triple(within + it, true, 0L) } + names.filter { '/' !in it }.map { Triple(within + it, false, files.getValue(within + it).size.toLong()) }))
                }
                "GET" -> {
                    val b = files[path] ?: return@answer Say(404)
                    val tag = "\"${b.contentHashCode()}\""
                    val from = Regex("""bytes=(\d+)-""").matchEntire(a.headers["range"].orEmpty())?.groupValues?.get(1)?.toInt()
                    if (from != null && a.headers["if-range"] == tag) Say(206, b.copyOfRange(from, b.size), mapOf("ETag" to tag, "Content-Range" to "bytes $from-${b.size - 1}/${b.size}"))
                    else Say(200, b, mapOf("ETag" to tag))
                }
                else -> Say(405)
            }
        }

        private fun dav(l: List<Triple<String, Boolean, Long>>): ByteArray = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?><D:multistatus xmlns:D="DAV:">""")
            for ((p, dir, size) in l) append("<D:response><D:href>/${Percent.path(p)}${if (dir && p.isNotEmpty()) "/" else ""}</D:href><D:propstat><D:prop><D:resourcetype>${if (dir) "<D:collection/>" else ""}</D:resourcetype>${if (dir) "" else "<D:getcontentlength>$size</D:getcontentlength>"}<D:getlastmodified>Tue, 01 Dec 2026 10:00:00 GMT</D:getlastmodified></D:prop></D:propstat></D:response>")
            append("</D:multistatus>")
        }.toByteArray()

        /** Tandem's own systems, read as GameFinderTest reads them. */
        val platforms: List<Platform> by lazy {
            Json.parseToJsonElement(File("src/main/assets/platforms.json").readText()).jsonObject.getValue("platforms").jsonArray.map { it.jsonObject }.map { o ->
                fun list(key: String) = (o[key] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
                val id = o.getValue("id").jsonPrimitive.content
                val name = o.getValue("name").jsonPrimitive.content
                Platform(
                    id = id, title = name, shortName = (o["short"] ?: o.getValue("name")).jsonPrimitive.content,
                    folders = list("folders").ifEmpty { listOf(id) }, extensions = list("extensions").map { it.lowercase() }.toSet(),
                    skipDirs = list("skipDirs").map { it.lowercase() }.toSet(), artIds = listOf(id), allPlayers = emptyList(),
                    aliases = list("aliases").map { it.lowercase() }.toSet(),
                )
            }
        }
    }
}
