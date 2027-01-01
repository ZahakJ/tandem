package io.github.zahakj.tandem.data

import java.io.File
import kotlin.math.abs

/**
 * The names pictures have in ROMs/downloaded_media, which other frontends read and write too. A download has the
 * game's plain name ("Zelda.png"), so they show it as well. A picture the player chose has a name of Tandem's own
 * ("Zelda__tandem.png"): a frontend that saves its art under the plain name never touches it.
 */
internal object ArtNames {
    private const val OWN = "tandem"

    /**
     * The names (less the extension) Tandem's own picture of a game may have, first choice first. A [twin] (another
     * game with the same file stem, "Zelda.xci" and "Zelda.nup") gets the file's extension after it.
     */
    fun own(stem: String, fileExt: String, platform: String, twin: Boolean): List<String> {
        val byExt = "${stem}__$OWN-${ext(fileExt)}"
        return listOfNotNull("${stem}__$OWN".takeIf { !twin }, byExt, "$byExt-$platform")
    }

    private fun ext(fileExt: String) = fileExt.lowercase().ifEmpty { "alt" }

    private fun suffix(name: String): String = name.substringBeforeLast('.').substringAfterLast("__", "").lowercase()

    /** The game a picture belongs to, by its name: "Zelda__tandem.png" and "Zelda.png" are "zelda"'s. */
    fun key(name: String): String {
        val cut = name.indexOf("__")
        return (if (cut > 0) name.substring(0, cut) else name.substringBeforeLast('.')).lowercase()
    }

    fun isOwn(name: String): Boolean = suffix(name).let { it == OWN || it.startsWith("$OWN-") }

    /** Which of a game's pictures in one folder shows, lowest first: its own, then the shared one, then a twin's own. */
    fun rank(name: String, fileExt: String): Int = suffix(name).let {
        when {
            it == "$OWN-${ext(fileExt)}" -> 0
            it == OWN -> 1
            it.startsWith("$OWN-") -> 3
            else -> 2
        }
    }

    /** True when another game in [keys] ("switch/Zelda.nup") has the same system and file stem as [gameKey]. */
    fun hasTwin(gameKey: String, stem: String, keys: Set<String>): Boolean {
        val start = gameKey.substringBefore('/') + "/" + stem + "."
        return keys.any { it != gameKey && it.startsWith(start, ignoreCase = true) && it.indexOf('.', start.length) < 0 }
    }
}

/**
 * Which files are pictures the player chose. Most are in a game's details; a box front or spine never is (and the
 * path of another may be lost), so for a locked kind without a path what the game has in its folder under one of [media]
 * counts. [artIds]: a system's art folders, null when it isn't known now (then every system's are looked in).
 */
internal class ArtPicks(private val media: () -> List<File>, private val artIds: (String) -> List<String>?) {
    /** The player's pictures of [kind] for the game [key] with details [m]; [keys]: every game's. */
    fun of(key: String, m: GameMeta, kind: MediaKind, keys: Set<String>): List<String> {
        if (kind.field !in m.lockedFields) return emptyList()
        kind.get(m)?.let { return listOf(it) }
        val platform = key.substringBefore('/')
        val systems = media().flatMap { m -> artIds(platform)?.map { File(m, it) } ?: m.listFiles().orEmpty().toList() }
        return systems.flatMap { inFolder(File(it, kind.dir), key, keys) }
    }

    private fun inFolder(dir: File, key: String, keys: Set<String>): List<String> {
        val all = dir.listFiles().orEmpty().filter { !it.name.startsWith(".") }
        for (stem in stems(key)) {
            val byRank = all.filter { ArtNames.key(it.name) == stem.lowercase() }.groupBy { ArtNames.rank(it.name, key.substringAfterLast('.', "")) }
            byRank[0]?.let { own -> return own.map { it.path } }
            // Another game's or this one's: only alone in having the name is it surely this one's.
            val shared = byRank[1].orEmpty()
            val files = if (shared.isNotEmpty() && !ArtNames.hasTwin(key, stem, keys)) shared else shared + byRank[2].orEmpty()
            if (files.isNotEmpty()) return files.map { it.path }
        }
        return emptyList()
    }

    /** Everything the player chose or pinned to a screen: Clear downloaded media keeps it. */
    fun all(meta: Map<String, GameMeta>): Set<String> = meta.flatMapTo(HashSet()) { (key, m) ->
        MediaKind.entries.flatMap { of(key, m, it, meta.keys) } + listOfNotNull(m.topArt, m.bottomArt)
    }

    /** What games other than [gameKey] chose or pinned, as far as a game with the file stem [stem] could touch it. */
    fun ofOthers(gameKey: String, stem: String, meta: Map<String, GameMeta>): Set<String> {
        val out = HashSet<String>()
        for ((key, m) in meta) {
            if (key == gameKey) continue
            val same by lazy(LazyThreadSafetyMode.NONE) { stems(key).any { it.equals(stem, ignoreCase = true) } }
            for (k in MediaKind.entries) if (k.field in m.lockedFields) k.get(m)?.let(out::add) ?: run { if (same) out += of(key, m, k, meta.keys) }
            m.topArt?.let(out::add)
            m.bottomArt?.let(out::add)
        }
        return out
    }

    /** The file stems the game [key] may have: an unpacked game's folder name is its stem whole, dots and all. */
    private fun stems(key: String): List<String> = key.substringAfter('/').let { listOf(it, it.substringBeforeLast('.')) }.distinct()
}

/**
 * The files Tandem downloaded (downloaded-media.txt), each with the size and date it had when Tandem wrote it. One
 * that changed since is another app's or the player's now, and is neither overwritten nor cleared.
 */
internal class DownloadList(private val file: File) {
    private class Stamp(val size: Long, val time: Long) {
        fun fits(f: File): Boolean {
            if (!f.isFile || f.length() != size) return false
            val off = abs(f.lastModified() - time)
            // Many cards keep the time of day without its zone: on a journey every file on one is some quarter hours off.
            return off <= SLACK_MS || off <= DAY_MS && ArtHome.volumeOf(f.path) != null && (off + SLACK_MS) % QUARTER_MS <= 2 * SLACK_MS
        }
    }

    /** Null: listed by an older Tandem, in a folder that couldn't be read then, so nothing is known of it. */
    private val stamps: LinkedHashMap<String, Stamp?> by lazy { read() }

    @Synchronized fun holds(f: File): Boolean = stamps[f.path]?.fits(f) == true

    /** Whether Tandem saved [path], without asking the storage whether it is still the same file. */
    @Synchronized fun lists(path: String): Boolean = path in stamps

    @Synchronized fun files(): List<File> = stamps.mapNotNull { (path, s) -> File(path).takeIf { s?.fits(it) == true } }

    @Synchronized fun add(f: File) {
        val s = stampOf(f)
        stamps.remove(f.path)
        stamps[f.path] = s
        file.appendText(line(f.path, s))
    }

    @Synchronized fun drop(path: String) {
        if (path !in stamps) return
        stamps.remove(path)
        write(stamps)
    }

    /** Deletes the files on the list, except those in [keep] and those changed since. Returns (files deleted, bytes freed). */
    @Synchronized fun clear(keep: Set<String>): Pair<Int, Long> {
        var n = 0
        var bytes = 0L
        val left = LinkedHashMap<String, Stamp?>()
        val kept = ArtPaths.of(keep)
        for ((path, s) in stamps) {
            val f = File(path)
            // On a card that is out: still Tandem's when it comes back.
            if (s?.fits(f) != true) { if (ArtHome.away(f)) left[path] = s; continue }
            val size = f.length()
            if (f !in kept && f.delete()) { n++; bytes += size } else left[path] = s
        }
        stamps.clear()
        stamps.putAll(left)
        write(stamps)
        return n to bytes
    }

    /** The files at [paths] are elsewhere now, each listed there already ([add]). */
    @Synchronized fun dropAll(paths: Collection<String>) {
        if (stamps.keys.removeAll(paths.toSet())) write(stamps)
    }

    private fun stampOf(f: File) = Stamp(f.length(), f.lastModified())
    private fun line(path: String, s: Stamp?) = if (s == null) "$path\n" else "$path\t${s.size}\t${s.time}\n"

    private fun write(all: Map<String, Stamp?>) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(all.entries.joinToString("") { (p, s) -> line(p, s) })
        if (!tmp.renameTo(file)) tmp.delete()
    }

    /**
     * An older Tandem listed paths only, in the order it saved them, so their dates only go up: a file dated later
     * than one listed after it, or than the list itself, was changed by someone else and leaves the list.
     */
    private fun read(): LinkedHashMap<String, Stamp?> {
        val out = LinkedHashMap<String, Stamp?>()
        if (!file.isFile) return out
        var plain = false
        file.forEachLine { l ->
            if (l.isEmpty()) return@forEachLine
            val parts = l.split('\t')
            val size = parts.getOrNull(parts.size - 2)?.toLongOrNull()
            val time = parts.last().toLongOrNull()
            val stamped = parts.size >= 3 && size != null && time != null
            val path = if (stamped) parts.dropLast(2).joinToString("\t") else l
            out.remove(path)
            out[path] = if (stamped) Stamp(size!!, time!!) else null.also { plain = true }
        }
        if (!plain) return out
        var next = file.lastModified()
        for ((path, s) in out.entries.map { it.key to it.value }.asReversed()) {
            if (s != null) { next = minOf(next, s.time); continue }
            val f = File(path)
            // Gone for good, unless its whole folder can't be read right now.
            if (!f.isFile) { if (f.parentFile?.isDirectory == true) out.remove(path); continue }
            val now = stampOf(f)
            if (now.time > next + ORDER_SLACK_MS) out.remove(path) else out[path] = now
            next = minOf(next, now.time)
        }
        runCatching { write(out) }
        return out
    }

    private companion object {
        /** Some storage keeps dates to two seconds. */
        const val SLACK_MS = 2_000L
        const val QUARTER_MS = 15 * 60_000L
        const val DAY_MS = 27 * 3_600_000L
        /** Several downloads are saved at once, so an old list is only roughly in order. */
        const val ORDER_SLACK_MS = 10 * 60_000L
    }
}

/** Where one picture or clip of a game goes in its folder [dir]. */
internal class ArtPlace(
    private val dir: File,
    private val stem: String,
    /** [ArtNames.own]. */
    private val own: List<String>,
    /** Pictures that must stay as they are: other games' picks, pinned screen pictures. */
    kept: Set<String>,
    private val downloads: DownloadList?,
) {
    private val kept = ArtPaths.of(kept)
    private val files = dir.listFiles().orEmpty().filter { !it.name.startsWith(".") }
    private fun named(name: String) = files.filter { it.nameWithoutExtension.equals(name, ignoreCase = true) }

    /**
     * Saves a file [write] fills as <name>.[ext], through a temporary file. [chosen]: the player picked it, so it goes
     * under Tandem's own name. A download goes under the plain one, unless something there isn't Tandem's own
     * download as it left it: then that stays and the download goes under Tandem's own name too. [locked]: the game's
     * picture of this kind is the player's choice ([picks], see [ArtPicks]), which a download never replaces (null
     * then); without knowing which one it is, anything there may be.
     */
    fun save(ext: String, chosen: Boolean, locked: Boolean = false, picks: Collection<String> = emptyList(), write: (File) -> Unit): File? {
        val plain = named(stem)
        val mine = own.firstOrNull { n -> named(n).none { it in kept } } ?: return null
        val picked = ArtPaths.of(picks)
        if (!chosen && locked && (named(mine).isNotEmpty() || files.any { it in picked } || picks.isEmpty() && plain.isNotEmpty())) return null
        val name = if (chosen || plain.any { it in kept || downloads?.holds(it) != true }) mine else stem
        val target = File(dir, "$name.$ext")
        val tmp = File(dir, ".$name.$ext.part")
        try { write(tmp) } catch (e: Exception) { tmp.delete(); throw e }
        if (!tmp.renameTo(target)) { tmp.delete(); return null }
        // Tandem's older copy in another format goes, and one it had to keep under its own name before.
        val older = named(name) + if (name == stem && !locked) named(mine) else emptyList()
        for (f in older) if (f.name != target.name && f !in kept) {
            // One that is this very file by its name in other letters only leaves the list.
            if (!ArtHome.maybeSame(f, target)) f.delete()
            downloads?.drop(f.path)
        }
        if (chosen) downloads?.drop(target.path) else downloads?.add(target)
        return target
    }
}
