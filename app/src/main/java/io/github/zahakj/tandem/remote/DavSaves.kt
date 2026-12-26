package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.saves.SaveMissing
import io.github.zahakj.tandem.saves.SaveStore
import io.github.zahakj.tandem.saves.SaveStoreFull
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream

/**
 * The player's saves folder on their PC, shared for writing over WebDAV apart from the games (`rclone serve webdav
 * <folder>` without `--read-only`, on a port and with a password of its own). PROPFIND, GET, PUT, MKCOL and DELETE are
 * all it sends, and only below that folder. Whether the folder is the right one is not decided here: its marker is
 * ([io.github.zahakj.tandem.saves.SaveEngine]). What is sent waits in [spool] first, so the PC is told its length and an
 * answer cut short is known for what it is.
 */
class DavSaves(private val wire: Wire, private val spool: File) : SaveStore, java.io.Closeable {
    /** Folders known to be there. Forgotten as soon as something says otherwise. */
    private val made = HashSet<String>()

    override fun list(dir: String): List<SaveStore.Entry> {
        if (dir.isNotEmpty()) safe(dir)
        val path = "/" + if (dir.isEmpty()) "" else Percent.path(dir) + "/"
        return wire.request("PROPFIND", path, mapOf("Depth" to "1", "Accept" to "application/xml"), FolderSource.ASK.toByteArray(), "application/xml; charset=utf-8") { r ->
            when (r.status) {
                207 -> FolderSource.entries(r.body, wire.address.base + path).map { SaveStore.Entry(it.name, it.size, it.folder, it.modified) }
                // A folder that isn't there yet holds nothing; the shared one itself missing is trouble with the PC.
                404 -> if (dir.isEmpty()) throw FolderSource.refused(404) else emptyList()
                else -> throw FolderSource.refused(r.status)
            }
        }
    }

    override fun read(path: String): InputStream {
        val (r, end) = wire.open("GET", "/" + Percent.path(safe(path)))
        if (r.status != 200) { end.close(); throw if (r.status == 404) SaveMissing(path) else FolderSource.refused(r.status) }
        return object : FilterInputStream(r.body) { override fun close() = end.close() }
    }

    override fun write(path: String, data: InputStream) {
        safe(path)
        spool.mkdirs()
        val tmp = File.createTempFile("save", null, spool)
        try {
            try { tmp.outputStream().use { data.copyTo(it) } } catch (e: java.io.IOException) { throw if (spool.usableSpace < ROOM) SaveStoreFull() else e }
            folders(path.substringBeforeLast('/', ""))
            var status = put(path, tmp)
            // A folder made earlier is gone again: made once more.
            if (status == 404 || status == 409) { made.clear(); folders(path.substringBeforeLast('/', "")); status = put(path, tmp) }
            when (status) { in 200..299 -> Unit; 413, 507 -> throw SaveStoreFull(); else -> throw unwritten(status) }
        } finally { tmp.delete() }
    }

    private fun put(path: String, f: File): Int = wire.request("PUT", "/" + Percent.path(path), emptyMap(), Wire.Upload(f.length(), "application/octet-stream") { f.inputStream() }) { it.drained() }

    private fun folders(dir: String) {
        if (dir.isEmpty() || dir in made) return
        folders(dir.substringBeforeLast('/', ""))
        when (val s = wire.request("MKCOL", "/" + Percent.path(dir) + "/") { it.drained() }) {
            // 405: it is there already.
            in 200..299, 405 -> made += dir
            507 -> throw SaveStoreFull()
            else -> throw unwritten(s)
        }
    }

    /** A share that is only for reading says so in many ways: rclone answers 404 to a PUT and 415 to a MKCOL. */
    private fun unwritten(status: Int): SourceError = if (status in setOf(403, 404, 405, 409, 415)) SourceError(SourceError.Kind.Scope, status) else FolderSource.refused(status)

    override fun delete(path: String) {
        made.removeAll { it == path || it.startsWith("$path/") }
        val s = wire.request("DELETE", "/" + Percent.path(safe(path))) { it.drained() }
        if (s !in 200..299 && s != 404) throw FolderSource.refused(s)
    }

    override fun close() = wire.close()

    /** The status, with the rest of the answer read so that the connection can be used again. */
    private fun Wire.Reply.drained(): Int { runCatching { bytes(64 * 1024) }; return status }

    private fun safe(path: String): String { if (!SafePath.path(path)) throw SourceError(SourceError.Kind.BadAddress); return path }

    private companion object { const val ROOM = 1L shl 20 }
}
