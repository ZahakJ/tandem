package io.github.zahakj.tandem.data

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.Platform
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * ES-DE's own pictures, clips and manuals, read where ES-DE keeps them: its media folder, which is
 * ES-DE/downloaded_media at the top of internal storage or of a card unless its settings name another. Strictly for
 * reading: nothing in here writes, and no save, clean-up or delete in Tandem ever aims at these folders.
 */
object EsDe {
    private const val HOME = "ES-DE"
    private const val REMEMBERED = "es-de:media"
    /** ES-DE's settings are a few kilobytes; a file far past that isn't them. */
    private const val MAX_SETTINGS = 1L shl 20

    /** The media folders the last scan found, first choice first. */
    @Volatile var media: List<File> = emptyList()
        internal set

    /** The top of every storage there is now, internal first (tests give their own). */
    @Volatile internal var storages: () -> List<File> = { listOfNotNull(runCatching { Environment.getExternalStorageDirectory() }.getOrNull()) }

    fun init(ctx: Context) {
        val app = ctx.applicationContext ?: ctx
        storages = {
            val internal = Environment.getExternalStorageDirectory()
            val others = runCatching { app.getSystemService(StorageManager::class.java).storageVolumes.filter { !it.isPrimary }.mapNotNull { it.directory } }.getOrNull()
            listOf(internal) + others.orEmpty()
        }
    }

    /** Where an ES-DE folder may be. */
    fun homes(): List<File> = storages().map { File(it, HOME) }

    /**
     * Finds the media folders. With [quick] (a start showing the last library) they are the ones remembered, without
     * touching storage; the scan after it looks again. Off the main thread.
     */
    fun find(quick: Boolean): List<File> {
        val known = ScanCache.recall(REMEMBERED).orEmpty().map(::File)
        if (quick) return known.also { media = it }
        val tops = storages()
        val found = tops.mapNotNull { folderOf(File(it, HOME), tops.first(), known) }.distinctBy { it.path.lowercase() }
        ScanCache.remember(REMEMBERED, found.map { it.path })
        media = found
        EsDePictures.recheck()
        return found
    }

    /** The media folder of the ES-DE folder [home], or null when there is none to read. */
    private fun folderOf(home: File, internal: File, known: List<File>): File? {
        if (!home.isDirectory) return null
        val own = File(home, "downloaded_media")
        val set = when (val value = setting(File(home, "settings/es_settings.xml"))) {
            // No settings to read, or cut off before this one: the folder it named last time, if there is one.
            null -> known.firstOrNull { !it.path.equals(own.path, ignoreCase = true) && it.isDirectory && home.isDirectory }.takeIf { File(home, "settings").isDirectory }
            else -> path(value, internal)
        }
        return listOfNotNull(set, own).firstOrNull { it.isDirectory && it.canRead() }
    }

    /**
     * "Game media directory" as a folder: blank is ES-DE's own; ~ is internal storage, the one shorthand of ES-DE's
     * that means something here. Null for anything that isn't a full path then.
     */
    internal fun path(value: String, internal: File): File? {
        val v = value.trim().replace('\\', '/')
        val full = if (v == "~" || v.startsWith("~/")) internal.path + v.drop(1) else v
        if (!full.startsWith("/") || '%' in full && !File(full).isDirectory) return null
        // The same place by its other names, so it is known for the folder it is.
        for (alias in listOf("/sdcard", "/storage/self/primary", "/mnt/sdcard")) {
            if (full == alias || full.startsWith("$alias/")) return File(internal.path + full.removePrefix(alias))
        }
        return File(full).takeIf { it.path != "/" }
    }

    /** ES-DE's ROMs folder by the settings in [home]; null when they don't name a folder of its own. */
    fun romsOf(home: File): String? = setting(File(home, "settings/es_settings.xml"), "ROMDirectory")?.takeIf { it.isNotBlank() }
        ?.let { path(it, storages().firstOrNull() ?: File("/"))?.path?.trimEnd('/') }

    private val STRING = Regex("""<string\b([^<>]*)>""")
    private val NAME = Regex("""\bname\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val VALUE = Regex("""\bvalue\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val ENTITY = Regex("""&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos);""")

    /** The media folder set in ES-DE's settings [file], blank when it is on its own; null when that can't be read. */
    internal fun setting(file: File, name: String = "MediaDirectory"): String? = runCatching {
        if (!file.isFile || file.length() !in 1..MAX_SETTINGS) null else setting(file.readText(), name)
    }.getOrNull()

    /** The file has no single root, so it isn't quite XML: read tag by tag, which also reads one cut off half way. */
    internal fun setting(text: String, name: String = "MediaDirectory"): String? {
        for (m in STRING.findAll(text)) {
            fun of(r: Regex) = r.find(m.groupValues[1])?.let { it.groups[1]?.value ?: it.groups[2]?.value }
            if (of(NAME) == name) return unescape(of(VALUE) ?: return null)
        }
        return null
    }

    private fun unescape(s: String): String = ENTITY.replace(s) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"
            else -> {
                val code = if (e[1] == 'x') e.drop(2).toInt(16) else e.drop(1).toInt()
                if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
            }
        }
    }

    /** Whether [path] is inside one of ES-DE's folders. */
    fun holds(path: String): Boolean = under(path) != null || "/$HOME/" in path

    private fun under(path: String): File? = media.firstOrNull { path.length > it.path.length && path[it.path.length] == '/' && path.startsWith(it.path) }

    /**
     * The art folder a picture is in, by name ("covers"). In ES-DE's folders the game's own subfolders come after it
     * (covers/Hacks/Game.png); anywhere else it is the folder the file is in.
     */
    fun artFolder(f: File): String {
        val base = under(f.path) ?: return f.parentFile?.name.orEmpty()
        val parts = f.path.substring(base.path.length + 1).split('/')
        return if (parts.size >= 3) parts[1] else f.parentFile?.name.orEmpty()
    }

    /** What the pictures of the system [p] go by: its names in ES-DE and its own folders' ([folders]). */
    fun names(p: Platform, folders: List<File>): Set<String> =
        (p.artIds + p.id + p.folders.filter { !it.startsWith("/") } + p.aliases + folders.map { it.name }).mapTo(LinkedHashSet()) { it.lowercase() }

    /** What there is for the system [p], whose games are in [folders]; null without ES-DE. [roots]: Tandem's game folders. */
    fun of(p: Platform, folders: List<File>, roots: List<File>, quick: Boolean): EsDeArt? =
        if (media.isEmpty() || EsDeKind.entries.none(Taking::esDe)) null else EsDeArt(media, names(p, folders), folders, roots, quick).takeIf { !it.isEmpty }
}

/** ES-DE's kinds of media and the folder each is in. */
enum class EsDeKind(val dir: String, val exts: List<String> = PICTURES) {
    Cover("covers"), Box3d("3dboxes"), Mix("miximages"), Back("backcovers"), Cart("physicalmedia"),
    Fanart("fanart"), Title("titlescreens"), Shot("screenshots"), Logo("marquees"),
    Video("videos", listOf("mp4", "webm", "mkv", "m4v", "mov")), Manual("manuals", listOf("pdf"));

    val picture: Boolean get() = exts === PICTURES
}

private val PICTURES = listOf("jpg", "png", "webp", "jpeg", "gif")

/**
 * One system's media in ES-DE's folders. A file is a game's when it has the game's exact name and sits where the game
 * does: ROMs/c64/Multi/Game.m3u has screenshots/Multi/Game.jpg. The names are the scan cache's own strings, sorted,
 * and a file is only made of one when it is asked for, so thousands of pictures cost next to nothing kept.
 */
class EsDeArt(media: List<File>, names: Set<String>, folders: List<File>, roots: List<File>, quick: Boolean) {
    /** [at]: where under the kind's folder [dir] is ("" for the folder itself), as the games' folders are named. */
    private class Place(val dir: File, val system: String, val at: String)
    private class Files(val names: Array<String>, val places: Array<Place>)

    private val systems = folders.map { nfc(it.path) }
    private val files: Map<EsDeKind, Files>
    val isEmpty: Boolean get() = files.isEmpty()

    init {
        val found = HashMap<EsDeKind, MutableList<Pair<String, Place>>>()
        for (base in media) {
            // The very folder Tandem's own art index has just read: only what that one doesn't look at is new.
            val shared = roots.any { File(it, "downloaded_media").path.equals(base.path, ignoreCase = true) }
            for (system in ScanCache.list(base, quick).dirs.sorted()) {
                if (system.lowercase() !in names) continue
                val home = File(base, system)
                for (name in ScanCache.list(home, quick).dirs.sorted()) {
                    val kind = EsDeKind.entries.firstOrNull { it.dir.equals(name, ignoreCase = true) } ?: continue
                    if (!Taking.esDe(kind)) continue
                    val read = shared && kind in SHARED
                    walk(File(home, name), system, "", 0, quick, trust = quick || read) { file, place ->
                        if (!(read && place.at.isEmpty()) && file.substringAfterLast('.', "").lowercase() in kind.exts) found.getOrPut(kind) { ArrayList() } += file to place
                    }
                }
            }
        }
        files = found.mapValues { (_, list) ->
            val sorted = list.sortedWith { a, b -> compare(a.first, b.first).let { if (it != 0) it else a.first.compareTo(b.first) } }
            Files(Array(sorted.size) { sorted[it].first }, Array(sorted.size) { sorted[it].second })
        }
    }

    private fun walk(dir: File, system: String, at: String, depth: Int, quick: Boolean, trust: Boolean = quick, take: (String, Place) -> Unit) {
        val here = ScanCache.list(dir, trust)
        val place = Place(dir, system, nfc(at))
        for (n in here.files) take(n, place)
        if (depth == MAX_DEPTH) return
        // By name: storage lists folders in no order of its own, and the same picture must win every time.
        for (n in here.dirs.sorted()) {
            if (n.startsWith(".") || n.equals("CLEANUP", ignoreCase = true)) continue
            val sub = File(dir, n)
            // Never through a link, which may lead back up; a start from the cache keeps to what a scan walked.
            if (if (quick) !ScanCache.knows(sub) else isLink(sub)) continue
            walk(sub, system, if (at.isEmpty()) n else "$at/$n", depth + 1, quick, take = take)
        }
    }

    /** [game]'s file of [kind] under the first of [stems] that has one, or null. */
    fun find(kind: EsDeKind, game: Game, stems: List<String>): File? {
        // Off since the scan: not shown from now on, though the next scan is what lets go of the names.
        if (!Taking.esDe(kind)) return null
        val all = files[kind] ?: return null
        val file = game.file
        val parent = file.parentFile
        // ES-DE takes a folder named like a game file (Game.m3u/Game.m3u) for the game: its media is the folder's.
        if (parent != null && parent.name.equals(file.name, ignoreCase = true)) look(all, kind, file.name, parent.parentFile)?.let { return it }
        return stems.firstNotNullOfOrNull { look(all, kind, it, parent) }
    }

    /** Every picture of [game], covers first. */
    fun pictures(game: Game, stems: List<String>): List<File> = EsDeKind.entries.filter { it.picture }.mapNotNull { find(it, game, stems) }

    fun count(kind: EsDeKind): Int = if (Taking.esDe(kind)) files[kind]?.names?.size ?: 0 else 0

    private fun look(all: Files, kind: EsDeKind, stem: String, parent: File?): File? {
        val start = nfc(stem) + "."
        var lo = 0
        var hi = all.names.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (compare(all.names[mid], start) < 0) lo = mid + 1 else hi = mid }
        var best: ArrayList<Int>? = null
        val home = parent?.let { nfc(it.path) }.orEmpty()
        val rel = systems.filter { home.equals(it, ignoreCase = true) || home.startsWith("$it/", ignoreCase = true) }
            .maxByOrNull { it.length }?.let { home.substring(it.length).trimStart('/') }
        while (lo < all.names.size) {
            val n = nfc(all.names[lo])
            if (!n.startsWith(start, ignoreCase = true)) break
            // "Game.2.png" is another game's.
            if (n.indexOf('.', start.length) < 0 && sits(all.places[lo], home, rel)) best = (best ?: ArrayList(2)).also { it += lo }
            lo++
        }
        val hits = best ?: return null
        // The game's very name before one that differs in capitals, then the better kind of file.
        if (hits.size > 1) hits.sortWith(compareBy({ !nfc(all.names[it]).startsWith(start) }, { kind.exts.indexOf(all.names[it].substringAfterLast('.').lowercase()) }))
        // An empty file is a download that broke off.
        return hits.firstNotNullOfOrNull { i -> File(all.places[i].dir, all.names[i]).takeIf { EsDePictures.there(it, null) } }
    }

    /** Whether media at [p] is that of a game in the folder [home], [rel] being that under its system's folder (null when it is in none). */
    private fun sits(p: Place, home: String, rel: String?): Boolean = when {
        rel != null && rel.equals(p.at, ignoreCase = true) -> true
        p.at.isEmpty() -> rel == null || home.substringAfterLast('/').equals(p.system, ignoreCase = true)
        rel == null -> home.endsWith("/" + p.at, ignoreCase = true)
        else -> home.endsWith("/${p.system}/${p.at}", ignoreCase = true)
    }

    private companion object {
        const val MAX_DEPTH = 6
        /** What Tandem's own index reads in a media folder ([io.github.zahakj.tandem.ArtIndex.Kind]). */
        val SHARED = setOf(EsDeKind.Cover, EsDeKind.Fanart, EsDeKind.Title, EsDeKind.Shot, EsDeKind.Logo)

        fun compare(a: String, b: String): Int = String.CASE_INSENSITIVE_ORDER.compare(nfc(a), nfc(b))
        /** Accents written as one letter: some systems save them as two. */
        fun nfc(s: String): String = if (s.all { it.code < 0x300 } || Normalizer.isNormalized(s, Normalizer.Form.NFC)) s else Normalizer.normalize(s, Normalizer.Form.NFC)
        fun isLink(f: File): Boolean = runCatching { java.nio.file.Files.isSymbolicLink(f.toPath()) }.getOrDefault(false)
    }
}

/**
 * The files of ES-DE's that were shown, as they were: ES-DE scrapes again under the same name, and a scan only sees
 * that a folder changed. Each is looked at again now and then, and at every scan, and one that changed is loaded anew.
 */
internal object EsDePictures {
    private const val FRESH_MS = 15_000L
    private const val MAX = 4_000
    private class Seen(val length: Long, val modified: Long, val at: Long)
    private val seen = ConcurrentHashMap<String, Seen>()

    /** A picture changed under its name: what the screens keep of it goes. */
    @Volatile var changed: (File) -> Unit = { io.github.zahakj.tandem.ui.Images.forget(it) }

    /** Whether [f] is there with something in it, asked of the storage at most every few seconds ([now] for tests). */
    fun there(f: File, now: Long?): Boolean {
        val t = now ?: (System.nanoTime() / 1_000_000)
        seen[f.path]?.let { if (t - it.at < FRESH_MS) return it.length > 0 }
        return look(f, t)
    }

    private fun look(f: File, t: Long): Boolean {
        val length = f.length()
        val s = Seen(length, if (length > 0) f.lastModified() else 0, t)
        if (seen.size >= MAX) seen.clear()
        val was = seen.put(f.path, s)
        if (was != null && was.length > 0 && length > 0 && (was.length != s.length || was.modified != s.modified)) runCatching { changed(f) }
        return length > 0
    }

    /** Looks at every one again. Off the main thread. */
    fun recheck() { val t = System.nanoTime() / 1_000_000; for (p in seen.keys.toList()) look(File(p), t) }

    fun reset() = seen.clear()
}
