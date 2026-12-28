package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Library
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Moves Tandem's own downloads to the place chosen for them ([ArtHome]). Only files on the [DownloadList], as Tandem left
 * them: art from another app or picked by the player is never touched. Each is copied, compared with the original and
 * known to the library at its new place before the old one goes, so it can stop, or be stopped, at any moment: a file is
 * always whole in one place at least, and what is left is found again by looking.
 */
internal class ArtMover(
    private val list: DownloadList,
    /** Every place's art folder (`…/downloaded_media`) and, for a file under one, by its path there, the place it belongs in; null leaves it. */
    private val media: List<File>,
    private val belongs: (rel: String, from: File) -> File?,
    /** Files something else points at by name (a folder's own picture, a wallpaper): they stay. */
    inUse: Set<String> = emptySet(),
    private val room: (File) -> Long = { f -> generateSequence(f) { it.parentFile }.firstOrNull(File::exists)?.usableSpace ?: 0 },
    /** Waits for a moment when nobody presses anything: taking a batch over has every screen look at its games again. */
    private val quiet: () -> Unit = {},
    /** The files in this map are at their new places too: whatever names the old ones names those from now on. */
    private val repoint: (Map<File, File>) -> Unit,
) {
    private val inUse = ArtPaths.of(inUse)

    class Step(val from: File, val to: File, val size: Long)

    enum class End { Done, Stopped, CardOut, Full }

    /** Why files stayed out of the last [plan]: the art folder they are in and the new one are the same, or one is in the other. */
    enum class Near { Same, Nested }

    var near: Near? = null
        private set

    private fun near(from: File, to: File): Near? = when {
        ArtHome.same(from, to) == true -> Near.Same
        ArtHome.within(from, to) || ArtHome.within(to, from) -> Near.Nested
        else -> null
    }

    /** What there is to move now. Reads the disk. */
    fun plan(): List<Step> = HashMap<Pair<String, String>, Near?>().let { pairs -> near = null; list.files().mapNotNull { f ->
        val home = media.filter { f.path.startsWith(it.path + "/") }.maxByOrNull { it.path.length } ?: return@mapNotNull null
        val rel = f.path.substring(home.path.length + 1)
        val was = home.parentFile ?: return@mapNotNull null
        val base = belongs(rel, was) ?: return@mapNotNull null
        val to = File(base, "${ArtHome.FOLDER}/$rel")
        if (to.path == f.path || f in inUse || ArtHome.away(to)) return@mapNotNull null
        pairs.getOrPut(was.path to base.path) { near(home, File(base, ArtHome.FOLDER)) }?.let { near = it; return@mapNotNull null }
        Step(f, to, f.length())
    } }

    /** How much more room the places in [steps] need than they have; 0 when there is enough. */
    fun missing(steps: List<Step>): Long = steps.groupBy { ArtHome.volumeOf(it.to.path)?.path }.maxOfOrNull { (volume, all) ->
        // On the same storage the old copies go as each batch is done.
        val (near, far) = all.partition { ArtHome.volumeOf(it.from.path)?.path == volume }
        val more = far.sumOf { it.size } + near.sumOf { it.size }.coerceAtMost(BATCH_BYTES) + RESERVE
        (more - room(all.first().to)).coerceAtLeast(0)
    } ?: 0

    /**
     * Moves [steps] while [go] says so, telling [moved] of each file copied (or left where it was: false). What a batch
     * copied is taken over by the library together, as each time every screen looks at its games again.
     */
    fun run(steps: List<Step>, go: () -> Boolean, moved: (Step, Boolean) -> Unit): End {
        var i = 0
        var failed = 0
        while (i < steps.size) {
            val batch = LinkedHashMap<File, Step>()
            var bytes = 0L
            var end: End? = null
            while (i < steps.size && batch.size < BATCH && bytes < BATCH_BYTES) {
                if (!go()) { end = End.Stopped; break }
                val s = steps[i]
                val done = try { copy(s).also { failed = 0 } } catch (_: IOException) {
                    if (ArtHome.away(s.from) || ArtHome.away(s.to)) { end = End.CardOut; break }
                    if (room(s.to) < s.size + LEAST) { end = End.Full; break }
                    // Not one file's trouble, but the storage's.
                    if (++failed == ENOUGH) { end = End.Stopped; break }
                    false
                }
                i++
                if (done) { batch[s.from] = s; bytes += s.size }
                moved(s, done)
            }
            // With the card out nothing is taken over: the old ones still show, and the copies are found there the next time.
            if (batch.values.any { ArtHome.away(it.to) || ArtHome.away(it.from) }) return End.CardOut
            if (batch.isNotEmpty()) {
                quiet()
                if (batch.values.any { ArtHome.away(it.to) || ArtHome.away(it.from) }) return End.CardOut
                repoint(batch.mapValues { it.value.to })
                for (s in batch.values) {
                    // Another app's by now, or not two files for certain any more: both stay.
                    if (list.holds(s.from) && ArtHome.same(s.from, s.to) == false && s.from.delete()) s.from.parentFile?.let { if (it.delete()) it.parentFile?.delete() }
                }
                list.dropAll(batch.keys.filter { !it.exists() && !ArtHome.away(it) }.map { it.path })
            }
            end?.let { return it }
        }
        return End.Done
    }

    /** Copies one file and compares it, or false when its new place has something else, or it isn't Tandem's any more. */
    private fun copy(s: Step): Boolean {
        // Asked first: no folder is made where the card was.
        if (ArtHome.away(s.to) || ArtHome.away(s.from)) throw IOException("the card is out")
        if (!list.holds(s.from)) return false
        if (s.to.exists()) {
            // The very same file under another name has the same in it, and is the only one.
            if (ArtHome.same(s.from, s.to) != false || !same(s.from, s.to)) return false
        } else {
            val dir = s.to.parentFile ?: return false
            if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("no folder")
            val tmp = File(dir, ".${s.to.name}.part")
            try {
                FileOutputStream(tmp).use { out -> s.from.inputStream().use { it.copyTo(out, 1 shl 16) }; out.fd.sync() }
                if (!same(s.from, tmp)) throw IOException("not the same")
                tmp.setLastModified(s.from.lastModified())
                if (s.to.exists() || !tmp.renameTo(s.to)) throw IOException("not renamed")
            } finally { tmp.delete() }
            // Nobody can say that these are two: both stay, and nothing is taken over.
            if (ArtHome.same(s.from, s.to) != false) return false
        }
        list.add(s.to)
        return true
    }

    private fun same(a: File, b: File): Boolean {
        if (a.length() != b.length()) return false
        val p = ByteArray(1 shl 16)
        val q = ByteArray(1 shl 16)
        a.inputStream().use { x -> java.io.DataInputStream(b.inputStream()).use { y ->
            while (true) {
                val n = x.read(p)
                if (n < 0) return true
                try { y.readFully(q, 0, n) } catch (_: java.io.EOFException) { return false }
                for (i in 0 until n) if (p[i] != q[i]) return false
            }
        } }
    }

    companion object {
        private const val BATCH = 20_000
        private const val BATCH_BYTES = 512L shl 20
        /** Room left over on the storage, for everything else there. */
        const val RESERVE = 50L shl 20
        /** So many copies failing one after another end it. */
        private const val ENOUGH = 5
        private const val LEAST = 1L shl 20

        /** The game a picture at [rel] ("nds/icon/Moon Hop__tandem.png") is of: its system's art folder and its file's name. */
        fun gameOf(rel: String): String = rel.substringBefore('/').lowercase() + "/" + ArtNames.key(rel.substringAfterLast('/'))

        /** Where [games]' downloads belong when art is saved with the games: two of one name in two folders share it in ROMs. */
        fun homes(games: List<io.github.zahakj.tandem.Game>): Map<String, File> {
            val out = HashMap<String, File>()
            for (g in games) if (g.remote == null) for (id in g.platform.artIds.ifEmpty { listOf(g.platform.id) }) {
                val root = g.root ?: Library.romsDir
                out.merge(id.lowercase() + "/" + g.stem.lowercase(), root) { a, b -> if (a.path == b.path) a else Library.romsDir }
            }
            return out
        }

        private val PATH = Regex(""""(?:file:)?((?:[^"\\]|\\.)*/downloaded_media/(?:[^"\\]|\\.)+)"""")

        /** The art files named in Tandem's settings [text]s (a folder's own picture, a wallpaper). */
        fun named(texts: Sequence<String>): Set<String> =
            texts.flatMapTo(HashSet()) { t -> PATH.findAll(t).map { it.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\") } }
    }
}
