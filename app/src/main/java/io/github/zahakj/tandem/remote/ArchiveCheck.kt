package io.github.zahakj.tandem.remote

import io.github.zahakj.tandem.PrivateOffline
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Why a game that was to be archived stays on this device. */
enum class Stays {
    /** The PC didn't answer for some minutes. */
    Away,
    /** Private mode closed the network. */
    Private,
    /** The PC refused, or gave an answer that makes no sense. */
    Denied,
    /** The PC doesn't have every file of it. */
    Missing,
    /** The PC's copy isn't the same. */
    Different,
    /** A file here changed meanwhile. */
    Changed,
    /** The game is open. */
    Open,
    /** What was connected as the PC is this device itself: there is only one copy. */
    Same,
    /** Android wouldn't delete it. */
    Stuck,
    /** Tandem's own note of it couldn't be written. */
    Unsaved,
}

/** Ends an archiving with everything still in place. */
class Stay(val why: Stays) : IOException("archive: ${why.name}")

/** Stopped by the player. */
class ArchiveStopped : IOException("archive: stopped")

/** A file here and the PC's file of the same name. */
class Twofold(val here: File, val there: RemoteFile)

/**
 * The proof that the PC has a game before it goes from here: every byte of the PC's copy is read over the network and
 * held against the file on this device ([compare]), and right before anything is deleted both are looked at once more
 * ([still]). A list, a size or a checksum the server keeps is never enough. Any doubt throws [Stay]. Never writes.
 */
class ArchiveCheck(
    private val pairs: List<Twofold>,
    private val source: Source,
    /** Throws to leave off: [ArchiveStopped] or [PrivateOffline]. */
    private val gate: () -> Unit = {},
    private val nap: (Long) -> Unit = { Thread.sleep(it) },
    private val progress: (Long) -> Unit = {},
) {
    private class Seen(val size: Long, val modified: Long, val validator: String?)

    private val seen = arrayOfNulls<Seen>(pairs.size)

    /** Reads both copies of every file from beginning to end. Blocking. */
    fun compare() = guarded {
        if (pairs.isEmpty()) throw Stay(Stays.Missing)
        var before = 0L
        for ((i, p) in pairs.withIndex()) { seen[i] = same(p, before); before += p.here.length() }
        progress(before)
    }

    /** Whether every file is still what [compare] saw, here and on the PC. Blocking. */
    fun still() = guarded {
        for ((i, p) in pairs.withIndex()) {
            val was = seen[i] ?: throw Stay(Stays.Missing)
            fun here() { if (!p.here.isFile || p.here.length() != was.size || p.here.lastModified() != was.modified) throw Stay(Stays.Changed) }
            here()
            patiently { _ ->
                source.open(p.there).use { r ->
                    if (r.from != 0L || r.total >= 0 && r.total != was.size || r.validator != was.validator) throw Stay(Stays.Different)
                    // It really hands it out, not only its name.
                    if (was.size > 0 && r.stream.read() < 0) throw SourceError(SourceError.Kind.Unreachable)
                }
            }
            here()
        }
    }

    /** What each file here was when it was compared, for the last look before it is deleted. */
    fun size(i: Int): Long = seen[i]!!.size
    fun modified(i: Int): Long = seen[i]!!.modified

    private fun same(p: Twofold, before: Long): Seen {
        val f = p.here
        val size = f.length()
        val modified = f.lastModified()
        if (!f.isFile) throw Stay(Stays.Changed)
        if (p.there.size >= 0 && p.there.size != size) throw Stay(Stays.Different)
        var validator: String? = null
        var at = 0L
        var furthest = 0L
        own { RandomAccessFile(f, "r") }.use { mine ->
            val theirs = ByteArray(256 * 1024)
            val ours = ByteArray(theirs.size)
            patiently { again ->
                source.open(p.there, at, validator).use { r ->
                    if (r.total >= 0 && r.total != size) throw Stay(Stays.Different)
                    // It starts over when the PC can't go on with the very same file.
                    at = r.from
                    validator = r.validator
                    if (at > size) throw Stay(Stays.Different)
                    own { mine.seek(at) }
                    while (true) {
                        gate()
                        val n = r.stream.read(theirs)
                        if (n < 0) break
                        if (at + n > size) throw Stay(Stays.Different)
                        own { mine.readFully(ours, 0, n) }
                        for (k in 0 until n) if (ours[k] != theirs[k]) throw Stay(Stays.Different)
                        at += n
                        // Only getting further counts: one that always breaks off at the same place isn't tried forever.
                        if (at > furthest) { furthest = at; again() }
                        progress(before + at)
                    }
                    if (at < size) { if (r.total < 0) throw Stay(Stays.Different); throw SourceError(SourceError.Kind.Unreachable) }
                }
            }
        }
        if (!f.isFile || f.length() != size || f.lastModified() != modified) throw Stay(Stays.Changed)
        return Seen(size, modified, validator)
    }

    /** Reading the file here: when that fails it isn't the PC's doing. */
    private inline fun <T> own(read: () -> T): T = try { read() } catch (_: IOException) { throw Stay(Stays.Changed) }

    /** Tries [ask] again while the PC may just be asleep, a few minutes in all. It says when it got on, for the waits to begin anew. */
    private fun patiently(ask: (again: () -> Unit) -> Unit) {
        var tries = 0
        while (true) {
            gate()
            try { ask { tries = 0 }; return } catch (e: Stay) { throw e } catch (e: ArchiveStopped) { throw e } catch (e: PrivateOffline) { throw e } catch (e: IOException) {
                if (e is SourceError && !e.passing) throw e
                if (tries >= WAITS.size) throw Stay(Stays.Away)
                var ms = WAITS[tries++]
                while (ms > 0) { gate(); nap(minOf(ms, 500L)); ms -= 500 }
            }
        }
    }

    private inline fun guarded(work: () -> Unit) = try { work() } catch (e: SourceError) { throw Stay(why(e)) }

    companion object {
        private val WAITS = longArrayOf(1_000, 3_000, 8_000, 20_000, 40_000, 60_000)

        fun why(e: SourceError): Stays = when {
            e.kind == SourceError.Kind.Gone -> Stays.Missing
            e.passing -> Stays.Away
            else -> Stays.Denied
        }

        /**
         * Each of [files] with the PC's file it is, or null when one has none: the same place beside the game's own
         * file and the same name, so that what is got back later is the same game under the same names.
         */
        fun pairs(main: File, files: List<File>, home: String, parts: List<Part>): List<Twofold>? {
            val at = main.absoluteFile.parentFile ?: return null
            val inside = home.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            if (home.substringAfterLast('/') != main.name) return null
            val there = parts.associateBy { it.to }
            return files.map { f ->
                val rel = f.absoluteFile.relativeToOrNull(at)?.path ?: return null
                Twofold(f, there[inside + rel]?.remote ?: return null)
            }.takeIf { it.isNotEmpty() }
        }

        /** Whether [host] is this very device: archiving against it would delete the only copy. */
        fun thisDevice(host: String, own: (java.net.InetAddress) -> Boolean = { it.isLoopbackAddress || it.isAnyLocalAddress || java.net.NetworkInterface.getByInetAddress(it) != null }): Boolean =
            try { java.net.InetAddress.getAllByName(host).any(own) } catch (_: IOException) { false }
    }
}
