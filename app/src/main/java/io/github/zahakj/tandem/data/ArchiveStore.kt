package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** One file of an archived game: where it was, and what it looked like just before it went. */
@Serializable
data class ArchivedFile(val path: String, val size: Long, val modified: Long)

/**
 * A game whose files were put away while its place in Tandem stays: its tile, its folders, its status and its play time
 * all go by [key], as before. [files] begins with the game's own file (the sheet of a disc game), [path].
 */
@Serializable
data class Archived(
    /** Game.key: "system/file name". */
    val key: String,
    val system: String,
    /** The name shown until the library knows a better one. */
    val title: String,
    val files: List<ArchivedFile>,
    val discs: List<String> = emptyList(),
    val group: String? = null,
    /** Where the game is on the PC, when that copy was compared; null when the player keeps a copy of their own. */
    val pc: String? = null,
    /** The path its files are kept under inside the system's folder (RemoteGame.home). */
    val home: String = "",
    val at: Long = 0,
    /** Files that are still to go: Tandem was stopped in the middle, or one could not be deleted yet. */
    val left: List<ArchivedFile> = emptyList(),
) {
    val path: String get() = files.first().path
    val bytes: Long get() = files.sumOf { it.size }
}

/** `archive.json`: every archived game, by its key. */
@Serializable
data class ArchiveData(val games: List<Archived> = emptyList())

/**
 * The archived games, in the app's files folder and in Tandem's backups. Written through to the storage before a
 * file is deleted ([put]), so that a game is never gone without Tandem knowing of it.
 */
object ArchiveStore {
    const val FILE = "archive.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private var dir: File? = null

    var data by mutableStateOf(ArchiveData())
        private set

    @Synchronized fun init(ctx: Context) { if (dir == null) initIn(ctx.applicationContext.filesDir) }

    /** [init] with the files folder itself (tests). */
    internal fun initIn(d: File) { dir = d; reload() }

    /** Reads the file again (after a restore). Blocking. */
    fun reload() {
        val d = dir ?: return
        val read = SafeJson.read<ArchiveData>(File(d, FILE), json) { ArchiveData() }
        synchronized(this) { data = sane(read) }
    }

    /**
     * A backup was put back: its games, and those archived since then, whose files don't come back with it. Blocking.
     */
    fun restored() {
        val before = data.games
        reload()
        val new = data.games.mapTo(HashSet()) { it.key }
        before.filter { it.key !in new }.forEach(::put)
    }

    /** Entries that say where their files were; anything else can't be shown or brought back. */
    fun sane(d: ArchiveData): ArchiveData = ArchiveData(d.games.filter { a -> a.key.startsWith(a.system + "/") && a.files.isNotEmpty() && a.files.all { it.path.startsWith("/") } }.distinctBy { it.key })

    fun of(key: String): Archived? = data.games.firstOrNull { it.key == key }

    /** Keeps [a], and says whether it is safely on the storage. Blocking. */
    fun put(a: Archived): Boolean = write { d -> ArchiveData(d.games.filter { it.key != a.key } + a) }

    fun remove(keys: Set<String>): Boolean = if (data.games.none { it.key in keys }) true else write { d -> ArchiveData(d.games.filter { it.key !in keys }) }

    /** Nothing changes, here or on the storage, unless the write went through. */
    private fun write(change: (ArchiveData) -> ArchiveData): Boolean = synchronized(this) {
        Stores.app?.let(::init)
        val d = dir ?: return false
        val next = change(data)
        val tmp = File(d, "$FILE.tmp")
        val ok = runCatching {
            tmp.outputStream().use { o -> o.write(json.encodeToString(next).toByteArray()); o.fd.sync() }
            tmp.renameTo(File(d, FILE))
        }.getOrDefault(false)
        if (ok) data = next else runCatching { tmp.delete() }
        ok
    }

    /** For a backup: what was still to be deleted that day is no business of the day it is put back. */
    fun encode(d: ArchiveData): String = json.encodeToString(ArchiveData(d.games.map { it.copy(left = emptyList()) }))
}
