package io.github.zahakj.tandem.saves

import java.io.IOException
import java.io.InputStream

/*
 * Saves kept on the player's own PC (the folder is theirs; nothing here knows a server or an account). This file is
 * all the engine asks of a place that holds files. Paths are relative, with "/". On the PC the engine only makes
 * names of lower-case letters, digits, "-" and "." so that no two differ by case alone. Nothing here needs a lock, a
 * clock, a rename or a "create only if absent" on the PC: [SaveEngine] is built so that plain storage is enough.
 */

/** [path] isn't there. */
class SaveMissing(path: String) : IOException("missing: $path")

/** No room left for what was being written. Whatever was written of it is unfinished and is never taken for a save. */
class SaveStoreFull : IOException("no room left")

/** What was read isn't what its hash says, or a description of a save can't be trusted. Nothing was changed for it. */
class SaveDamaged(what: String) : IOException(what)

/** The save on this device kept changing while it was being read (its game may still be writing). Nothing was changed. */
class SaveBusy : IOException("the save is being written")

/** The PC's saves folder (and, with [LocalStore], the device's own storage). */
interface SaveStore {
    /** [modified] is for showing to the player only (0 when not known); nothing is decided with it. */
    data class Entry(val name: String, val size: Long, val folder: Boolean, val modified: Long = 0)

    /** What is directly in [dir]. A folder that isn't there is an empty list. */
    fun list(dir: String): List<Entry>

    /** The file's bytes. Throws [SaveMissing]. */
    fun read(path: String): InputStream

    /**
     * Writes [data] to [path], making its folders, replacing a file of that name. Everything written is read back
     * and checked before anything points to it, so a write cut short, or one whose answer was lost, is never taken
     * for a file. Throws [SaveStoreFull] when there is no room.
     */
    fun write(path: String, data: InputStream)

    /** Removes a file, or a folder with everything in it. Nothing there is not an error. */
    fun delete(path: String)
}

/** The device's own storage, where a save is swapped in by renaming. */
interface LocalStore : SaveStore {
    /**
     * Moves a file, or a folder with everything in it, making the folders [to] is in. The engine never moves onto a
     * name that is there. Throws [SaveMissing].
     */
    fun rename(from: String, to: String)

    /**
     * Puts the file [from] in [to]'s place in one step: whoever looks, at any moment and after a stop at any moment,
     * finds the old file or the new one there, whole. Nothing needs to be at [to]. Throws [SaveMissing].
     */
    fun swap(from: String, to: String)

    /**
     * Gives the file [path], or every file in the folder, the time it is now. A file that takes another's place can be
     * left with that one's time by the drive (Android's shared storage does), and a backup tool that goes by size and
     * time would never see that it changed.
     */
    fun touch(path: String)
}

internal fun SaveStore.entry(path: String): SaveStore.Entry? {
    val name = path.substringAfterLast('/')
    return list(path.substringBeforeLast('/', "")).firstOrNull { it.name == name }
}

internal fun SaveStore.has(path: String): Boolean = entry(path) != null

/** Every file under [dir], as paths relative to it, with its entry. */
internal fun SaveStore.walk(dir: String): List<Pair<String, SaveStore.Entry>> {
    val out = ArrayList<Pair<String, SaveStore.Entry>>()
    fun go(at: String, rel: String, depth: Int) {
        if (depth > 12) throw SaveDamaged("folders too deep")
        for (e in list(at)) {
            val r = if (rel.isEmpty()) e.name else "$rel/${e.name}"
            if (e.folder) go("$at/${e.name}", r, depth + 1) else out += r to e
        }
    }
    go(dir, "", 0)
    return out
}

/**
 * Writes what [open] gives to [path] and reads it back: it is there only if its bytes hash to [sha]. Bytes that
 * differ on the way out mean the source changed under us ([SaveBusy]); bytes that differ on the way back mean the
 * store didn't keep them ([SaveDamaged]); either way the file is removed again.
 */
internal fun SaveStore.put(path: String, sha: String, open: () -> InputStream) {
    val sent = Hashes.Counting(open())
    try { sent.use { write(path, it) } } catch (e: java.io.IOException) { runCatching { delete(path) }; throw e }
    if (sent.sha() != sha) { runCatching { delete(path) }; throw SaveBusy() }
    val back = try { Hashes.of(read(path)).first } catch (e: SaveMissing) { "" }
    if (back != sha) { runCatching { delete(path) }; throw SaveDamaged("not kept as written") }
}
