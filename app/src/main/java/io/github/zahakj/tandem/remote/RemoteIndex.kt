package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.GameFinder
import io.github.zahakj.tandem.NupFiles
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.ScanCache
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** What makes a [Game] one on the PC: the files it is made of there, and what the source says about it. */
class RemoteGame(
    /** The file or folder the game is, in the shared folder. */
    val path: String,
    /** The path its files are kept under on this device, inside the system's own folder. */
    val home: String,
    val size: Long,
    val modified: Long,
    /** The game is a whole folder. */
    val folder: Boolean,
    /** A .zip in a system whose games can't stay zipped: unpacked once it is here. */
    val unpack: Boolean,
    val details: RemoteDetails?,
    /** Its files can't be found on the PC right now ([Losses]). */
    val away: Boolean = false,
    /** Set for a game that was on this device and is archived (data/ArchiveStore.kt); the PC may not have it at all. */
    val archived: io.github.zahakj.tandem.data.Archived? = null,
) {
    fun archived(a: io.github.zahakj.tandem.data.Archived) = RemoteGame(path, home, size, modified, folder, unpack, details, away, a)

    private var from: GameMeta? = null
    private var said: GameMeta? = null

    /** [own], what Tandem keeps about the game, filled up with what the PC says. Nothing here is ever stored. */
    fun over(own: GameMeta): GameMeta {
        said?.let { if (from === own) return it }
        val d = details
        val m = own.copy(
            firstSeen = if (own.firstSeen > 0) own.firstSeen else modified,
            title = own.title ?: d?.title,
            description = own.description ?: d?.summary,
            genres = own.genres.ifEmpty { d?.genres.orEmpty() },
            developer = own.developer ?: d?.developer,
            publisher = own.publisher ?: d?.publisher,
            year = own.year ?: d?.year,
            players = own.players ?: d?.players,
            rating = own.rating ?: d?.rating,
        )
        said = m
        from = own
        return m
    }

    override fun equals(other: Any?): Boolean = other is RemoteGame && other.path == path && other.size == size && other.modified == modified && other.away == away && other.details == details && other.archived == archived
    override fun hashCode(): Int = path.hashCode()
}

/**
 * The games of a [RemoteListing], found by Tandem's own scanner run over the list as if it were a disk (GameFinder), so
 * a folder on the PC is read by exactly the rules a folder on the device is. Pure.
 */
class RemoteIndex(val listing: RemoteListing) {
    private val byPath = listing.files.associateBy { it.path }
    private val tree = HashMap<String, Pair<MutableList<String>, LinkedHashSet<String>>>()

    init {
        for (f in listing.files) {
            var dir = f.path.substringBeforeLast('/', "")
            node(dir).first += f.name
            // Every folder on the way is in its own parent's list.
            while (dir.isNotEmpty()) {
                val parent = dir.substringBeforeLast('/', "")
                if (!node(parent).second.add(dir.substringAfterLast('/'))) break
                dir = parent
            }
        }
        // A game's build folder is known by its name alone (NupFiles.workId): it is listed, never looked into.
        for (dir in listing.folders.keys) if (NupFiles.workId(dir.substringAfterLast('/')) != null) node(dir.substringBeforeLast('/', "")).second += dir.substringAfterLast('/')
    }

    private fun node(dir: String) = tree.getOrPut(dir) { mutableListOf<String>() to LinkedHashSet() }

    fun file(path: String): RemoteFile? = byPath[path]

    /** Every file at or under [path]. */
    fun under(path: String): List<RemoteFile> = byPath[path]?.let(::listOf) ?: listing.files.filter { it.path.startsWith("$path/") }

    /** Every folder with something in it. */
    fun folders(): Set<String> = tree.keys

    /** The files straight inside [dir]. */
    fun inFolder(dir: String): List<String> = tree[dir]?.first.orEmpty()

    /** Each system's games, by system id. */
    fun games(platforms: List<Platform>): Map<String, List<Game>> {
        val finder = GameFinder(
            platforms, readPlaylist = { m3u -> listing.playlists[rel(m3u)].orEmpty() }, readId = { null },
            list = { dir -> tree[rel(dir)]?.let { ScanCache.Listing(1, it.first, it.second.toList()) } ?: NOTHING },
        )
        val found = finder.find(ROOT, tag = null, main = false)
        val zipped = HashMap<String, MutableList<Game>>()
        for (p in platforms) {
            if (p.source != null || "zip" in p.extensions || p.id in NEVER_ZIPPED || p.extensions.isEmpty()) continue
            for (dir in found.folders[p.id].orEmpty()) for (name in tree[rel(dir)]?.first.orEmpty()) {
                if (name.endsWith(".zip", true)) zipped.getOrPut(p.id) { mutableListOf() } += Game(p, File(dir, name), GameFinder.cleanTitle(name.dropLast(4)), null)
            }
        }
        val out = LinkedHashMap<String, List<Game>>()
        for (id in found.games.keys + zipped.keys) {
            val homes = found.folders[id].orEmpty().map(::rel).sortedByDescending { it.length }
            val plain = found.games[id].orEmpty().map { it to false }
            out[id] = (plain + zipped[id].orEmpty().map { it to true }).mapNotNull { (g, unpack) -> remote(g, homes, unpack) }.distinctBy { it.key }
        }
        return out
    }

    private fun remote(g: Game, homes: List<String>, unpack: Boolean): Game? {
        val path = rel(g.file)
        val one = byPath[path]
        val parts = if (one != null) (listOf(path) + g.discs.map(::rel)).distinct().flatMap(::withTracks).distinct() else under(path)
        if (parts.isEmpty()) return null
        val home = homes.firstOrNull { path.startsWith("$it/") }?.let { path.removePrefix("$it/") } ?: path.substringAfterLast('/')
        val details = listing.details[path] ?: g.discs.firstNotNullOfOrNull { listing.details[rel(it)] } ?: listing.details[path.substringBeforeLast('/', "")]
        return g.copy(
            remote = RemoteGame(
                path, home, if (parts.any { it.size < 0 } || (one == null && listing.partial)) -1 else parts.sumOf { it.size }, parts.maxOf { listing.added[it.path] ?: it.modified },
                folder = one == null, unpack = unpack, details = details, away = listing.away.isNotEmpty() && parts.any { it.path in listing.away },
            ),
        )
    }

    /**
     * The file at [path] and, for a sheet, the files beside it that begin with its name ("Game (Track 1).bin"): its
     * size to show in lists. What is really fetched is read from the sheet itself ([Plans]).
     */
    private fun withTracks(path: String): List<RemoteFile> {
        val f = byPath[path] ?: return emptyList()
        if (f.name.substringAfterLast('.', "").lowercase() !in SHEETS) return listOf(f)
        val dir = path.substringBeforeLast('/', "")
        val stem = f.name.substringBeforeLast('.')
        return listOf(f) + inFolder(dir).filter { it != f.name && it.startsWith(stem) && it.substringAfterLast('.').lowercase() in TRACKS }.mapNotNull { byPath[if (dir.isEmpty()) it else "$dir/$it"] }
    }

    /** Writes the list in a compact form of its own. */
    fun save(to: File, source: String, at: Long) {
        val tmp = File(to.path + ".tmp")
        DataOutputStream(BufferedOutputStream(GZIPOutputStream(tmp.outputStream()), 64 * 1024)).use { o ->
            o.writeInt(MAGIC); o.writeUTF(source); o.writeLong(at); o.writeInt(listing.skipped)
            o.writeInt(listing.folders.size)
            for ((p, t) in listing.folders) { o.writeUTF(p); o.writeLong(t) }
            o.writeInt(listing.files.size)
            for (f in listing.files) { o.writeUTF(f.path); o.writeLong(f.size); o.writeLong(f.modified); o.writeUTF(f.md5.orEmpty()); o.writeUTF(f.ref.orEmpty()); o.writeLong(listing.added[f.path] ?: 0L) }
            o.writeInt(listing.playlists.size)
            for ((p, l) in listing.playlists) { o.writeUTF(p); o.writeInt(l.size); l.forEach { o.writeUTF(it.take(1000)) } }
            o.writeInt(listing.details.size)
            for ((p, d) in listing.details) {
                o.writeUTF(p); o.writeUTF(d.id)
                for (s in listOf(d.title, d.summary, d.developer, d.publisher, d.players, d.art)) o.writeUTF(s.orEmpty().take(8_000))
                o.writeInt(d.genres.size); d.genres.forEach { o.writeUTF(it.take(200)) }
                o.writeInt(d.year ?: 0); o.writeFloat(d.rating ?: -1f)
            }
            for (m in listOf(listing.away, listing.gone)) { o.writeInt(m.size); for ((p, t) in m) { o.writeUTF(p); o.writeLong(t) } }
        }
        if (!tmp.renameTo(to)) tmp.delete()
    }

    class Saved(val index: RemoteIndex, val at: Long)

    companion object {
        private const val MAGIC = 0x54505332 // "TPS2"
        /** The form before games could be out of reach. */
        private const val OLD = 0x54505331
        /** The shared folder as the scanner sees it: a name no system answers to. */
        val ROOT = File("/tandem-pc-games")
        private val NOTHING = ScanCache.Listing(0, emptyList(), emptyList())
        /** Systems whose games are shortcuts or whose .zip could be anything. */
        private val NEVER_ZIPPED = setOf("windows", "android", "ps4", "psvita", "palm", "j2me", "pico8", "tic80", "wasm4", "ngage", "switch2")

        private val SHEETS = setOf("cue", "gdi", "ccd", "mds")
        private val TRACKS = setOf("bin", "img", "sub", "raw", "wav", "mdf", "iso", "ogg", "flac", "mp3")

        private fun rel(f: File): String = f.path.removePrefix(ROOT.path).trimStart('/')

        /** How often a list was read, for the test that a start reads none. */
        @Volatile internal var loads = 0
            private set

        /** The list kept for [source]; null when there is none, it is another source's or it can't be read. */
        fun load(from: File, source: String): Saved? = runCatching {
            loads++
            if (!from.isFile) return null
            DataInputStream(BufferedInputStream(GZIPInputStream(from.inputStream()), 64 * 1024)).use { i ->
                val form = i.readInt()
                if (form != MAGIC && form != OLD || i.readUTF() != source) return null
                val at = i.readLong()
                val skipped = i.readInt()
                fun text() = i.readUTF().ifEmpty { null }
                val folders = LinkedHashMap<String, Long>()
                repeat(i.readInt()) { folders[i.readUTF()] = i.readLong() }
                val files = ArrayList<RemoteFile>()
                val added = HashMap<String, Long>()
                repeat(i.readInt()) { files += RemoteFile(i.readUTF(), i.readLong(), i.readLong(), text(), text()); i.readLong().let { t -> if (t > 0) added[files.last().path] = t } }
                val lists = LinkedHashMap<String, List<String>>()
                repeat(i.readInt()) { val p = i.readUTF(); lists[p] = List(i.readInt()) { i.readUTF() } }
                val details = LinkedHashMap<String, RemoteDetails>()
                repeat(i.readInt()) {
                    val p = i.readUTF(); val id = i.readUTF()
                    val s = List(6) { text() }
                    val genres = List(i.readInt()) { i.readUTF() }
                    val year = i.readInt().takeIf { it > 0 }
                    val rating = i.readFloat().takeIf { it >= 0 }
                    details[p] = RemoteDetails(id, s[0], s[1], genres, s[2], s[3], year, s[4], rating, s[5])
                }
                fun days(): Map<String, Long> = if (form == OLD) emptyMap() else HashMap<String, Long>().also { m -> repeat(i.readInt()) { m[i.readUTF()] = i.readLong() } }
                val away = days()
                Saved(RemoteIndex(RemoteListing(files, folders, lists, details, skipped, added, away = away, gone = days())), at)
            }
        }.getOrNull()
    }
}
