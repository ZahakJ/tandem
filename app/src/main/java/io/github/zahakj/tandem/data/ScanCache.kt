package io.github.zahakj.tandem.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Remembers what was in every folder Tandem scanned (games and artwork), so:
 * - at startup the library is built from memory without touching the storage at all, and
 * - a rescan only lists folders whose modification time changed (adding, removing or renaming a file updates it).
 * Kept as scan-cache.json in Tandem's files folder; deleting it just means one slower scan.
 */
object ScanCache {
    @Serializable
    data class Listing(val modified: Long, val files: List<String>, val dirs: List<String>)

    private val EMPTY = Listing(0, emptyList(), emptyList())
    private val json = Json { ignoreUnknownKeys = true }
    private var file: File? = null
    private val listings = ConcurrentHashMap<String, Listing>()
    @Volatile private var dirty = false

    /** Bumped whenever a folder's contents changed since it was last listed, so callers can skip no-op rescans. */
    @Volatile var generation = 0
        private set

    /** Games changed somewhere no folder shows (DroidDeck's or GameNative's library): the next scan replaces the library. */
    fun bump() { generation++ }

    fun init(ctx: Context) {
        if (file != null) return
        synchronized(this) {
            if (file != null) return
            val f = File(ctx.applicationContext.filesDir, "scan-cache.json")
            runCatching { json.decodeFromString<Map<String, Listing>>(f.readText()) }.getOrNull()?.let(listings::putAll)
            file = f
        }
    }

    /**
     * What is in [dir]. With [trust], a remembered listing is returned as is (fast startup); otherwise the folder's
     * modification time is checked and it is only listed again when it changed.
     */
    fun list(dir: File, trust: Boolean): Listing = look(dir, trust).also { noted.get()?.put(dir, it) }

    private val noted = ThreadLocal<MutableMap<File, Listing>>()

    /** What [make] makes, and every folder it listed with what was in it: listed again, one that didn't change is the same object. */
    fun <T> noting(make: () -> T): Pair<T, Map<File, Listing>> {
        val all = HashMap<File, Listing>()
        noted.set(all)
        return try { make() to all } finally { noted.remove() }
    }

    private fun look(dir: File, trust: Boolean): Listing {
        val key = dir.path
        val known = listings[key]
        if (trust && known != null) return known
        val modified = dir.lastModified()
        if (modified == 0L) {
            // Gone (or never there). Remembered as missing (modified 0), so a start trusting the cache doesn't look
            // for it again: most art folders a system could have (downloaded_media/<id>/<kind>) don't exist, and
            // checking each one on shared storage was most of a cold start's library read. Read from the disk it is another
            // object than [EMPTY]: given back as it is, or every system with a folder missing counted as changed ([noting]).
            if (known != null && known.modified == 0L) return known
            listings[key] = EMPTY
            dirty = true
            if (known != null) generation++
            return EMPTY
        }
        if (known != null && known.modified == modified) return known
        val entries = dir.listFiles() ?: return EMPTY
        val (dirs, files) = entries.partition { it.isDirectory }
        val fresh = Listing(modified, files.map { it.name }, dirs.map { it.name })
        listings[key] = fresh
        dirty = true
        if (known == null || known.files != fresh.files || known.dirs != fresh.dirs) generation++
        return fresh
    }

    /** Whether [dir] was listed by a scan and there then. */
    fun knows(dir: File): Boolean = listings[dir.path]?.let { it.modified != 0L } == true

    /** Something a scan worked out, kept with the listings under [key] (never a path) for the next start. */
    fun remember(key: String, values: List<String>) {
        if (listings[key]?.files.orEmpty() == values) return
        listings[key] = Listing(0, values, emptyList())
        dirty = true
        generation++
    }

    fun recall(key: String): List<String>? = listings[key]?.files

    /** Lets go of the folders [gone] says nobody looks in any more. */
    @Synchronized fun forget(gone: (String) -> Boolean) { if (listings.keys.removeAll { gone(it) }) dirty = true }

    /** Writes the cache if anything changed. Call off the main thread after a scan. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    fun save() {
        val target = file ?: return
        if (!dirty) return
        dirty = false
        runCatching {
            val tmp = File(target.path + ".tmp")
            // Piece by piece: as one text, the names of a large library asked for tens of MB each time a picture was saved.
            tmp.outputStream().buffered(64 * 1024).use { json.encodeToStream(HashMap(listings), it) }
            tmp.renameTo(target)
        }
    }
}
