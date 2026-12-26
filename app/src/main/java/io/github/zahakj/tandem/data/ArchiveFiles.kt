package io.github.zahakj.tandem.data

import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.ArtIndex
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.remote.RemoteGame
import io.github.zahakj.tandem.remote.Show
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Putting an archived game's files away and finding them again. The order makes every stop harmless: the note of the
 * game is on the storage before the first file goes, the game's own file goes first (while it is there the game counts
 * as here, and nothing more is ever deleted), and what is left is deleted later only if it is still the very same file.
 * Free of Android.
 */
object ArchiveFiles {
    enum class End { Done, Unsaved, Changed, Stuck }

    fun note(f: File): ArchivedFile = ArchivedFile(f.absolutePath, f.length(), f.lastModified())

    fun same(f: ArchivedFile): Boolean = File(f.path).let { it.isFile && it.length() == f.size && it.lastModified() == f.modified }

    fun exists(a: Archived): Boolean = File(a.path).exists()

    /** Deletes [a]'s files. [keep] writes the note through and says whether it did; [delete] removes one file and says whether it is gone. */
    fun putAway(a: Archived, keep: (Archived) -> Boolean, drop: (Archived) -> Unit, delete: (File) -> Boolean): End {
        if (!a.files.all(::same)) return End.Changed
        if (!keep(a.copy(left = a.files))) return End.Unsaved
        if (!same(a.files.first())) { drop(a); return End.Changed }
        delete(File(a.path))
        if (exists(a)) { drop(a); return End.Stuck }
        rest(a.copy(left = a.files), keep, delete)
        return End.Done
    }

    /** Goes on where [putAway] was cut short. A game whose own file is here is left alone, whatever else is. */
    fun rest(a: Archived, keep: (Archived) -> Boolean, delete: (File) -> Boolean): Archived {
        if (a.left.isEmpty() || exists(a)) return a
        val left = a.left.filter { f -> f.path != a.path && same(f) && !delete(File(f.path)) }
        val now = a.copy(left = left)
        if (now != a) keep(now)
        return now
    }

    /** The files of [a] that aren't here. */
    fun away(a: Archived): List<File> = a.files.map { File(it.path) }.filter { !it.isFile }

    /**
     * Files of [here] (the games on this device of the same system) that may be [a] under a new name: the same kind of
     * file, the same size and, tags and punctuation aside, the same name. For the player to say; only a game of one file.
     */
    fun renamed(a: Archived, here: List<File>, alike: (String, String) -> Boolean): File? {
        if (a.files.size != 1) return null
        val was = File(a.path)
        return here.filter { it.extension.equals(was.extension, true) && it.name != was.name && it.length() == a.bytes && alike(it.nameWithoutExtension, was.nameWithoutExtension) }.singleOrNull()
    }

    /** Gives [f] the name [a] had, in the folder it is in, so that everything kept for the game fits it again. Never over another file. */
    fun rename(f: File, a: Archived): Boolean {
        val to = File(f.parentFile, File(a.path).name)
        return try { Files.move(f.toPath(), to.toPath()); true } catch (_: IOException) { false }
    }

    /** The library with the archived games in it, and the keys of those that are here again. */
    class Blended(val libs: List<PlatformLibrary>, val back: Set<String>)

    /**
     * [libs] with every one of [games] in its place, as a game that isn't on this device. One whose file is there again
     * is simply a game; nothing is said of one this [Show] leaves out. The very same list when there is nothing to add.
     */
    fun blend(libs: List<PlatformLibrary>, platforms: List<Platform>, games: List<Archived>, show: Show, there: (Archived) -> Boolean = ::exists, art: (Platform) -> ArtIndex): Blended {
        if (games.isEmpty()) return Blended(libs, emptySet())
        val back = games.filter(there).mapTo(HashSet()) { it.key }
        val away = games.filter { it.key !in back && (show != Show.Pc || it.pc != null) }.groupBy { it.system }
        if (away.isEmpty()) return Blended(libs, back)
        val have = libs.associateBy { it.platform.id }
        val known = platforms.mapTo(HashSet()) { it.id }
        fun put(p: Platform): PlatformLibrary? {
            val lib = have[p.id]
            val mine = away[p.id].orEmpty().associateBy { it.key }.toMutableMap()
            if (mine.isEmpty()) return lib
            val list = lib?.games.orEmpty().map { g -> mine.remove(g.key)?.let { game(it, p, g) } ?: g }
            return PlatformLibrary(p, list + mine.values.map { game(it, p, null) }, lib?.art ?: art(p), lib?.folders.orEmpty())
        }
        // A system Tandem doesn't list (any more) shows nothing; its games wait in the note.
        return Blended(platforms.mapNotNull(::put) + libs.filter { it.platform.id !in known }, back)
    }

    /** [a] as the library shows it; [g] is what stands there now, the PC's game or one a scan still remembers. */
    private fun game(a: Archived, p: Platform, g: Game?): Game {
        val file = File(a.path)
        val r = g?.remote ?: RemoteGame(a.pc.orEmpty(), a.home.ifEmpty { file.name }, a.bytes, a.at, folder = false, unpack = false, details = null)
        return Game(p, file, g?.fileTitle ?: a.title, if (g != null && g.remote == null) g.group else a.group, g?.root, if (g?.remote != null) g.discs else a.discs.map(::File), remote = r.archived(a))
    }
}
