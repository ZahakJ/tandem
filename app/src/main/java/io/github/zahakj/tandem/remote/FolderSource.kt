package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.Discs
import io.github.zahakj.tandem.NupFiles
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.SAXParserFactory

/**
 * A plain folder on a PC, shared read-only over WebDAV (`rclone serve webdav <folder> --read-only`). Only PROPFIND and
 * GET are ever sent. Folders are asked one level at a time; the next look skips a folder without sub-folders whose
 * date didn't change, so looking again at 10,000 games takes a handful of requests.
 */
class FolderSource(private val wire: Wire) : Source {
    /** One line of a folder's answer. */
    class Entry(val name: String, val folder: Boolean, val size: Long, val modified: Long)

    override fun check(): SourceInfo {
        folder("")
        return SourceInfo(wire.address.host)
    }

    /**
     * [AT_ONCE] folders are asked at a time. The insides of an unpacked game (thousands of files, none of them a game)
     * come last, so every game is known long before ([soFar]). However the answers arrive, the list is in one order.
     */
    override fun list(previous: RemoteListing?, soFar: (RemoteListing) -> Unit, progress: (Int) -> Unit): RemoteListing {
        val look = Look(previous?.let(::Before))
        val threads = List(AT_ONCE) { Thread(look::work, "tandem-pc-list").apply { isDaemon = true; priority = Thread.currentThread().priority } }
        threads.forEach { it.start() }
        val done = try { look.wait(soFar, progress) } catch (e: Throwable) {
            look.stop()
            wire.cut()
            throw e
        } finally { threads.forEach { runCatching { it.join() } } }
        val before = previous?.files.orEmpty().filter { it.name.endsWith(".m3u", true) }.associateBy { it.path }
        return done.with(playlists(done.files) { f -> previous?.playlists?.get(f.path)?.takeIf { before[f.path] == f } })
    }

    /** What the .m3u playlists among [files] say; [known] what the last look read of one that didn't change. */
    private fun playlists(files: List<RemoteFile>, known: (RemoteFile) -> List<String>?): Map<String, List<String>> {
        val out = LinkedHashMap<String, List<String>>()
        for (f in files) {
            if (!f.name.endsWith(".m3u", true) || f.size !in 1..PLAYLIST) continue
            out[f.path] = known(f) ?: open(f).use { s -> Discs.entries(String(s.stream.readBounded(PLAYLIST), Charsets.UTF_8)) }
        }
        return out
    }

    /** One look through the folder, by a few threads at once. */
    private inner class Look(private val old: Before?) {
        private inner class Dir(val path: String, val date: Long) { var files: List<RemoteFile> = emptyList(); var inside: List<Dir> = emptyList(); var asked = false }

        private val root = Dir("", 0)
        private val lock = Object()
        private val next = ArrayDeque<Dir>().apply { add(root) }
        /** The insides of unpacked games, for when nothing else is left. */
        private val later = ArrayDeque<Dir>()
        private var working = 0
        private var folders = 0
        private var files = 0
        private var skipped = 0
        private var why: Throwable? = null
        private var over = false
        /** Everything but [later] is there. */
        private var most = false

        fun stop() = synchronized(lock) { over = true; lock.notifyAll() }

        fun work() {
            while (true) {
                val d = synchronized(lock) {
                    while (!over && next.isEmpty() && (later.isEmpty() || !most) && (working > 0 || later.isNotEmpty())) lock.wait()
                    if (over) return
                    val d = next.removeFirstOrNull() ?: later.removeFirstOrNull() ?: run { over = true; lock.notifyAll(); return }
                    working++
                    if (++folders > MOST_FOLDERS || files >= MOST_FILES) { fail(SourceError(SourceError.Kind.TooBig)); return }
                    d
                }
                try { ask(d) } catch (e: Throwable) { synchronized(lock) { fail(e) }; return }
            }
        }

        private fun fail(e: Throwable) { if (why == null && !over) why = e; over = true; working--; lock.notifyAll() }

        private fun ask(d: Dir) {
            val dir = d.path
            val same = if (d.date > 0 && old != null && old.dates[dir] == d.date && dir !in old.parents && dir !in old.away) old.files[dir] else null
            val mine = ArrayList<RemoteFile>()
            val inside = ArrayList<Dir>()
            var left = 0
            if (same != null) mine += same else {
                val seen = HashSet<String>()
                // Listed a moment ago and not there now: a link whose drive has gone.
                val there = try { folder(dir) } catch (e: SourceError) { if (dir.isEmpty() || e.kind != SourceError.Kind.Gone) throw e; emptyList() }
                for (e in there) {
                    if (e.name.startsWith(".")) continue
                    if (!SafePath.name(e.name) || !SafePath.path(join(dir, e.name))) { left++; continue }
                    if (!seen.add(e.name)) continue
                    if (e.folder) inside += Dir(join(dir, e.name), e.modified) else mine += RemoteFile(join(dir, e.name), e.size, e.modified)
                }
            }
            val names = inside.mapTo(HashSet()) { it.path.substringAfterLast('/') }
            synchronized(lock) {
                d.files = mine; d.inside = inside; d.asked = true
                files += mine.size; skipped += left
                for (i in inside) {
                    val n = i.path.substringAfterLast('/')
                    // A game's build folder holds nothing to fetch.
                    if (NupFiles.workId(n) != null) { i.asked = true; continue }
                    if ((n == "romfs" && "exefs" in names) || (n == "content" && "code" in names && "meta" in names)) later += i else next += i
                }
                working--
                if (next.isEmpty() && working == 0 && later.isEmpty()) over = true
                lock.notifyAll()
            }
        }

        /** Tells how it goes until all is there. The callbacks run on the caller's own thread, and may throw to end it. */
        fun wait(soFar: (RemoteListing) -> Unit, progress: (Int) -> Unit): RemoteListing {
            var at = System.nanoTime()
            var rest = FIRST_MS
            var told = 0
            while (true) {
                var part: RemoteListing? = null
                val n: Int
                synchronized(lock) {
                    val games = next.isEmpty() && working == 0 && later.isNotEmpty() && !most
                    if (!over && !games) lock.wait(TELL_MS)
                    why?.let { throw it }
                    if (over && working == 0) return listing(false)
                    n = files
                    if (next.isEmpty() && working == 0 && later.isNotEmpty() && !most) { part = listing(true); most = true; lock.notifyAll() }
                    else if (!most && n > told && System.nanoTime() - at > rest * 1_000_000) { part = listing(true); rest *= 2 }
                }
                progress(n)
                part?.let { told = n; soFar(it.with(emptyMap())); at = System.nanoTime() }
            }
        }

        /** What was asked so far, folder by folder. */
        private fun listing(partial: Boolean): RemoteListing {
            val all = ArrayList<RemoteFile>(files)
            val dates = LinkedHashMap<String, Long>()
            val at = ArrayDeque<Dir>().apply { add(root) }
            while (at.isNotEmpty()) { val d = at.removeFirst(); if (!d.asked) continue; dates[d.path] = d.date; all += d.files; at += d.inside }
            return RemoteListing(all, dates, skipped = skipped, partial = partial)
        }
    }

    private fun RemoteListing.with(playlists: Map<String, List<String>>) = RemoteListing(files, folders, playlists, details, skipped, added, partial)

    private class Before(l: RemoteListing) {
        val dates = l.folders
        val parents: Set<String> = l.folders.keys.filter { it.isNotEmpty() }.mapTo(HashSet()) { it.substringBeforeLast('/', "") }
        /** Only folders with something in them: an empty one is asked again, whatever its date says. */
        val files: Map<String, List<RemoteFile>> = l.files.groupBy { it.path.substringBeforeLast('/', "") }
        /** Folders something in is out of reach. A folder of links keeps its date when what they lead to goes and comes. */
        val away: Set<String> = HashSet<String>().apply { for (p in l.away.keys) { var d = p.substringBeforeLast('/', ""); while (add(d) && d.isNotEmpty()) d = d.substringBeforeLast('/', "") } }
    }

    /** What is in [dir] (its own line left out). */
    private fun folder(dir: String): List<Entry> {
        val path = "/" + if (dir.isEmpty()) "" else Percent.path(dir) + "/"
        return wire.request("PROPFIND", path, mapOf("Depth" to "1", "Accept" to "application/xml"), ASK.toByteArray(), "application/xml; charset=utf-8") { r ->
            when (r.status) {
                207 -> entries(r.body, wire.address.base + path)
                else -> throw refused(r.status)
            }
        }
    }

    override fun open(file: RemoteFile, from: Long, validator: String?): RemoteStream {
        val headers = LinkedHashMap<String, String>()
        // Without something to tell the file is still the same one, it starts over.
        if (from > 0 && validator != null) { headers["Range"] = "bytes=$from-"; headers["If-Range"] = validator }
        val (r, end) = wire.open("GET", "/" + Percent.path(file.path), headers)
        return answered(r, end, from)
    }

    override fun close() = wire.close()

    companion object {
        /** How many folders are asked at a time, each on a connection of its own. */
        const val AT_ONCE = 4
        /** A look tells what it has this often, and hands over the games so far after this long, then twice that. */
        private const val TELL_MS = 200L
        private const val FIRST_MS = 1_000L
        private const val MOST_XML = 48L * 1024 * 1024
        private const val MOST_FILES = 250_000
        private const val MOST_FOLDERS = 40_000
        private const val PLAYLIST = 64 * 1024L
        internal const val ASK = """<?xml version="1.0" encoding="utf-8"?><propfind xmlns="DAV:"><prop><resourcetype/><getcontentlength/><getlastmodified/></prop></propfind>"""

        private fun join(dir: String, name: String) = if (dir.isEmpty()) name else "$dir/$name"

        private fun java.io.InputStream.readBounded(max: Long): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val b = ByteArray(8192)
            while (out.size() <= max) { val n = read(b); if (n < 0) return out.toByteArray(); out.write(b, 0, n) }
            throw SourceError(SourceError.Kind.TooBig)
        }

        fun refused(status: Int): SourceError = SourceError(
            when (status) {
                401 -> SourceError.Kind.Denied
                403 -> SourceError.Kind.Scope
                404, 410 -> SourceError.Kind.Gone
                200, 400, 405, 415, 501 -> SourceError.Kind.NotIt
                else -> SourceError.Kind.Server
            },
            status,
        )

        /** A GET's answer as a [RemoteStream], whatever part of the file the server chose to send. */
        fun answered(r: Wire.Reply, end: java.io.Closeable, from: Long): RemoteStream {
            try {
                // A weak tag may stand for a different file, so only a strong one or a date can go on with it.
                val tag = r.header("etag")?.takeIf { it.length < 300 && !it.startsWith("W/") } ?: r.header("last-modified")?.takeIf { it.length < 100 }
                return when (r.status) {
                    200 -> RemoteStream(r.body, 0, r.length, tag, end::close)
                    206 -> {
                        val m = Regex("""bytes (\d{1,18})-(\d{1,18})/(\d{1,18}|\*)""").matchEntire(r.header("content-range").orEmpty()) ?: throw SourceError(SourceError.Kind.Server, 206)
                        val start = m.groupValues[1].toLong()
                        if (start != from) throw SourceError(SourceError.Kind.Server, 206)
                        RemoteStream(r.body, start, m.groupValues[3].toLongOrNull() ?: -1, tag, end::close)
                    }
                    // Asked past the end: the file got shorter, so it starts over.
                    416 -> throw SourceError(SourceError.Kind.Gone, 416)
                    else -> throw refused(r.status)
                }
            } catch (e: SourceError) { end.close(); throw e }
        }

        /** The entries of a PROPFIND's [xml] for the folder at [asked] (encoded, "/" at the end). */
        internal fun entries(xml: ByteArray, asked: String): List<Entry> = entries(ByteArrayInputStream(xml), asked)

        /** The same, read as it arrives: the answer for a big folder is many megabytes, and is never held whole. */
        internal fun entries(body: InputStream, asked: String): List<Entry> {
            val xml = Bounded(body).buffered(32 * 1024)
            // No document type means no entities to expand; it can only stand before the first element.
            xml.mark(OPENING)
            val opening = ByteArray(OPENING).let { b -> var n = 0; while (n < b.size) { val r = xml.read(b, n, b.size - n); if (r < 0) break; n += r }; String(b, 0, n, Charsets.ISO_8859_1) }
            xml.reset()
            val first = Regex("""<[A-Za-z_]""").find(opening)?.range?.first ?: throw SourceError(SourceError.Kind.NotIt)
            if (opening.substring(0, first).contains("<!DOCTYPE", true)) throw SourceError(SourceError.Kind.NotIt)
            val folder = segments(asked) ?: throw SourceError(SourceError.Kind.NotIt)
            val out = ArrayList<Entry>()
            var any = false
            val handler = object : DefaultHandler() {
                private val text = StringBuilder()
                private var href = ""; private var dir = false; private var size = -1L; private var date = 0L
                private var depth = 0
                // Neighbours mostly share a date.
                private var said = ""; private var saidDate = 0L
                private fun dateOf(t: String): Long { if (t != said) { saidDate = date(t); said = t }; return saidDate }
                override fun startElement(uri: String?, local: String?, q: String?, a: Attributes?) {
                    if (++depth > 40) throw SourceError(SourceError.Kind.NotIt)
                    text.setLength(0)
                    when (name(local, q)) { "multistatus" -> any = true; "response" -> { href = ""; dir = false; size = -1; date = 0 }; "collection" -> dir = true }
                }
                override fun characters(c: CharArray, s: Int, n: Int) { if (text.length + n < 8_000) text.append(c, s, n) }
                override fun endElement(uri: String?, local: String?, q: String?) {
                    depth--
                    val t = text.toString().trim()
                    when (name(local, q)) {
                        "href" -> if (href.isEmpty()) href = t
                        "getcontentlength" -> size = t.toLongOrNull()?.takeIf { it >= 0 } ?: -1
                        "getlastmodified" -> date = dateOf(t)
                        "response" -> {
                            // Only what lies straight inside the folder asked about counts, wherever the answer points.
                            val name = straight(href, asked) ?: segments(if ("://" in href) "/" + href.substringAfter("://").substringAfter('/', "") else href)
                                ?.takeIf { it.size == folder.size + 1 && it.subList(0, folder.size) == folder }?.last()
                            if (name != null) {
                                if (out.size >= MOST_FILES) throw SourceError(SourceError.Kind.TooBig)
                                out += Entry(name, dir, if (dir) 0 else size, date)
                            }
                        }
                    }
                    text.setLength(0)
                }
            }
            try {
                SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().parse(object : java.io.FilterInputStream(xml) { override fun close() = Unit }, handler)
                // A parser closes what it read; what stands after the end is still read here, so that the connection can be used again.
                val rest = ByteArray(1024); while (xml.read(rest) >= 0) Unit
            } catch (e: org.xml.sax.SAXException) { throw SourceError(SourceError.Kind.NotIt, cause = e) }
            if (!any) throw SourceError(SourceError.Kind.NotIt)
            return out
        }

        /** The name [href] adds to [asked] when both are written alike, as they mostly are; null to look closer. */
        private fun straight(href: String, asked: String): String? {
            if (!href.startsWith(asked)) return null
            val rest = href.substring(asked.length).removeSuffix("/")
            return if (rest.isEmpty() || rest.any { it == '/' || it == '?' }) null else Percent.decode(rest)?.takeIf { '/' !in it }
        }

        /** An answer longer than [MOST_XML] is more than Tandem accepts. */
        private class Bounded(private val from: InputStream) : InputStream() {
            private var left = MOST_XML
            override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }
            override fun read(b: ByteArray, off: Int, len: Int): Int = from.read(b, off, len).also { n -> if (n > 0) { left -= n; if (left < 0) throw SourceError(SourceError.Kind.TooBig) } }
        }

        private const val OPENING = 4096

        private fun name(local: String?, q: String?): String = (local?.ifEmpty { null } ?: q.orEmpty().substringAfter(':')).lowercase()

        /** The decoded names of an encoded path; null when one can't be read or hides a slash. */
        private fun segments(path: String): List<String>? =
            path.substringBefore('?').split('/').filter { it.isNotEmpty() }.map { Percent.decode(it)?.takeIf { d -> '/' !in d } ?: return null }

        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        private val DATE = Regex("""[A-Z][a-z]{2}, (\d\d) ([A-Z][a-z]{2}) (\d{4}) (\d\d):(\d\d):(\d\d) GMT""")

        /** "Tue, 01 Dec 2026 10:00:00 GMT", read by hand: Android's own reader takes seconds for a big folder. */
        internal fun date(t: String): Long = runCatching {
            val m = DATE.matchEntire(t)?.groupValues ?: return@runCatching ZonedDateTime.parse(t, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            (LocalDate.of(m[3].toInt(), MONTHS.indexOf(m[2]) + 1, m[1].toInt()).toEpochDay() * 86_400 + m[4].toInt() * 3_600 + m[5].toInt() * 60 + m[6].toInt()) * 1_000
        }.getOrDefault(0L)
    }
}
