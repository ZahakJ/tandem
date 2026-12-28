package io.github.zahakj.tandem.data

import android.os.Environment
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.LibraryRoots
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Where art and videos are kept (Settings › Library & art › Save art to): in the ROMs folder, with each game (a game on
 * the card has its art on the card), or in a folder the player picked. Everything that saves, looks for, measures or
 * deletes art asks here. Every place holds the same `downloaded_media/<system>/<kind>/`, and one used before is still
 * read, so choosing another never hides a picture.
 */
object ArtHome {
    /** [SystemsData.artPlace]: each game's own game folder. Blank is the ROMs folder; anything else is a folder's path. */
    const val WITH_GAMES = "games"
    const val FOLDER = "downloaded_media"

    /** The top of the card or drive [path] is on, or null on the device's own storage, which is always there (tests have their own). */
    @Volatile internal var volumeOf: (String) -> File? = { LibraryRoots.volume(it)?.let(::File) }

    /** True while the card with this top can be used. Its folder stays for some seconds as it is taken out, so Android is asked too. */
    @Volatile internal var inPlace: (File) -> Boolean = { it.isDirectory && Environment.getExternalStorageState(it).startsWith(Environment.MEDIA_MOUNTED) }

    /** Asks the storage whether two paths are one file or folder: the same device and number there. Throws when it can't say. */
    @Volatile internal var oneFile: (File, File) -> Boolean = { a, b -> java.nio.file.Files.isSameFile(a.toPath(), b.toPath()) }

    /**
     * True when [a] and [b] are one file or folder, whatever they are called: Android's storage takes "Roms" and "ROMs"
     * for the same, and has several names itself. False when they are two for certain, null when nobody can say. Before
     * something is deleted because it is elsewhere too, this has to be false.
     */
    fun same(a: File, b: File): Boolean? = when {
        a.path.equals(b.path, true) || plain(a).equals(plain(b), true) -> true
        else -> try { oneFile(a, b) } catch (_: java.io.IOException) { null } catch (_: SecurityException) { null }
    }

    /** [same], for choosing what to spare: also true when nobody can say and both are there. */
    fun maybeSame(a: File, b: File): Boolean = same(a, b) ?: (a.exists() && b.exists())

    /** True when [inner] is [outer], or somewhere in it. Neither has to be there yet. */
    fun within(inner: File, outer: File): Boolean = generateSequence(File(plain(inner))) { it.parentFile }.any { same(it, outer) == true }

    /** The one name of [f], links followed, with the storage's other names (as apps, a computer or a root shell see it) made the usual one. */
    private fun plain(f: File): String {
        val p = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
        for ((r, to) in NAMES) if (r.containsMatchIn(p)) return r.replaceFirst(p, to)
        return p
    }

    private val NAMES = listOf(
        Regex("^/(?:sdcard|storage/self/primary|storage/sdcard0|mnt/sdcard)(?=/|$)") to "/storage/emulated/0",
        Regex("^/data/media/(?=[0-9])") to "/storage/emulated/",
        Regex("^/mnt/(?:media_rw|(?:user|pass_through|androidwritable|installer)/[0-9]+|runtime/[a-z]+)/") to "/storage/",
    )

    /** The place among those known that is the folder [f] by another name, as it is written there; else [f] itself. */
    fun known(f: File): File = (listOf(main) + all()).firstOrNull { same(it, f) == true } ?: f

    private val main: File get() = Library.romsDir
    val withGames: Boolean get() = SystemPrefs.data.artPlace == WITH_GAMES

    /** The folder the player picked, when that is what is chosen. */
    val picked: File? get() = SystemPrefs.data.artPlace.takeIf { it.startsWith("/") }?.let(::File)

    /** Where a download for [game] goes. */
    fun baseOf(game: Game): File = picked ?: if (withGames) game.root ?: main else main

    /** The places every game's art may be in, the one in use first: the folder picked, ROMs, and those picked before. */
    fun shared(): List<File> = (listOfNotNull(picked) + main + SystemPrefs.data.artPlaces.filter { it.startsWith("/") }.map(::File)).distinctBy { it.path.trimEnd('/') }

    /** Where [game]'s art may be, first choice first. */
    fun basesOf(game: Game): List<File> {
        val own = if (game.remote != null && withGames) Library.roots() else listOfNotNull(game.root)
        return (own + shared()).distinctBy { it.path.trimEnd('/') }
    }

    /** Every place there may be art in. */
    fun all(): List<File> = (shared() + Library.roots()).distinctBy { it.path.trimEnd('/') }

    /** [all] as the folders the art itself is in. */
    fun media(): List<File> = all().map { File(it, FOLDER) }

    /** True when [f] is on a card or drive that is out: not gone, only away. */
    fun away(f: File): Boolean = volumeOf(f.path)?.let { !inPlace(it) } == true

    /** True when art for [game] can't be saved now, because its place is on a card that is out. */
    fun away(game: Game): Boolean = away(baseOf(game))

    /** True when the file at [path] is no more, and not merely on a card that is out. */
    fun gone(path: String): Boolean = File(path).let { !it.isFile && !away(it) }

    /** Files moved since the last scan, by where that scan saw them ([ArtMove]). */
    internal val moved = ConcurrentHashMap<String, File>()

    fun now(f: File): File = if (moved.isEmpty()) f else moved[f.path] ?: f
}

/**
 * Art files by path, found under any name of the same file ([ArtHome.same]): what a game's details or a setting wrote
 * down may spell the folder another way than the disk does. Everything in the art code that asks whether a picture is
 * one of some others (picked, pinned, in use, moved) asks here.
 */
internal class ArtPaths<V : Any>(private val all: Map<String, V>) {
    private val named by lazy(LazyThreadSafetyMode.PUBLICATION) { all.entries.groupBy { tail(it.key) } }

    // Only those called the same in a folder called the same are asked about on the disk.
    private fun tail(path: String): String = path.split('/').filter(String::isNotEmpty).takeLast(2).joinToString("/").lowercase()

    operator fun get(path: String?): V? = if (path == null || all.isEmpty()) null else all[path] ?: named[tail(path)]?.firstOrNull { ArtHome.maybeSame(File(path), File(it.key)) }?.value
    operator fun contains(path: String?): Boolean = get(path) != null
    operator fun contains(f: File): Boolean = get(f.path) != null

    companion object {
        fun of(paths: Collection<String?>): ArtPaths<Unit> = ArtPaths(paths.filterNotNull().associateWith { })
    }
}

/** Art can't be saved now: its place is on a card that is out. */
internal class ArtAway : Exception()
