package io.github.zahakj.tandem

import java.util.PriorityQueue

/*
 * The pure half of System › Storage (ui/SystemStorage.kt): which category a folder counts towards, adding sizes up,
 * the largest files, sorting a folder's entries, reading `du`, `find` and `dumpsys diskstats`, and the rules for what
 * may be deleted. Paths are plain strings relative to the shared storage root ("ROMs/snes/x.sfc"), so it is all
 * unit-tested (StorageMapTest) without Android; SystemProbe.kt does the walking and the deleting.
 */

/** What the storage bar is split into, in the order it shows. */
enum class StorageKind { Games, Pc, Media, Emulators, Tandem, Apps, Other }

/**
 * Which [StorageKind] each folder belongs to: the longest rule that is the folder or one of its parents wins, and
 * anything no rule covers is [StorageKind.Other]. Rules are relative paths, matched without regard to case.
 */
class StorageRules(rules: Map<String, StorageKind>) {
    private val rules: Map<String, StorageKind> = rules.mapKeys { norm(it.key) }.filterKeys { it.isNotEmpty() }

    /** The kind of the folder or file at [rel]. */
    fun kindOf(rel: String): StorageKind {
        var p = norm(rel)
        while (p.isNotEmpty()) {
            rules[p]?.let { return it }
            p = p.substringBeforeLast('/', "")
        }
        return StorageKind.Other
    }

    /** The rule for exactly [rel], if there is one (the walk calls this per folder, inheriting from the parent otherwise). */
    fun ruleAt(rel: String): StorageKind? = rules[norm(rel)]

    companion object {
        fun norm(rel: String): String = rel.trim('/').lowercase()

        /** Folders emulators keep on shared storage (outside Android/data), by name at the top of it. */
        val EMULATOR_FOLDERS = setOf(
            "retroarch", "psp", "ppsspp", "dolphin-emu", "dolphin", "duckstation", "citra-emu", "citra", "azahar", "azahar-emu",
            "lime3ds", "yuzu", "eden", "sudachi", "citron", "winlator", "aethersx2", "nethersx2", "melonds", "drastic",
            "flycast", "redream", "vita3k", "gamenative", "mupen64plus", "mupen64plusae", "lemuroid", "pcsx2", "cemu", "mame4droid",
            "skyline", "strato", "ryujinx", "kenjinx", "dosbox", "magicdosbox", "scummvm",
        )

        /** Systems whose folders count as PC games, not console games. */
        val PC_SYSTEMS = setOf("windows", "steam", "pc", "pcgames")

        /**
         * The rules for a library: [roots] are the game folders (ROMs and any added), [systemFolders] each system's
         * folder (relative path → its platform id), [media] the downloaded art folders, [tandem] Tandem's own folders on
         * shared storage, [topFolders] the folder names at the storage root (to find emulators' own folders).
         */
        fun build(
            roots: List<String>,
            systemFolders: Map<String, String>,
            media: List<String>,
            tandem: List<String>,
            topFolders: List<String>,
        ): StorageRules {
            val map = LinkedHashMap<String, StorageKind>()
            // Anything in a game folder that isn't a system's folder is still games (subfolders, loose files).
            for (r in roots) map[r] = StorageKind.Games
            for ((rel, id) in systemFolders) map[rel] = if (id.lowercase() in PC_SYSTEMS) StorageKind.Pc else StorageKind.Games
            for (m in media) map[m] = StorageKind.Media
            for (t in tandem) map[t] = StorageKind.Tandem
            for (f in topFolders) if (f.lowercase() in EMULATOR_FOLDERS && norm(f) !in map.keys.map(::norm)) map[f] = StorageKind.Emulators
            map["Android/data"] = StorageKind.Apps
            map["Android/obb"] = StorageKind.Apps
            map["Android/media"] = StorageKind.Apps
            return StorageRules(map)
        }
    }
}

/** Bytes per [StorageKind]. */
class SizeTally {
    private val bytes = LongArray(StorageKind.entries.size)

    fun add(kind: StorageKind, n: Long) { if (n > 0) bytes[kind.ordinal] += n }
    operator fun get(kind: StorageKind): Long = bytes[kind.ordinal]
    val total: Long get() = bytes.sum()
    fun toMap(): Map<StorageKind, Long> = StorageKind.entries.associateWith { bytes[it.ordinal] }

    companion object {
        /**
         * The bar's parts for a volume of which [used] bytes are taken: what was measured, with Other made up to the
         * used space that nothing measured explains (never below zero; measured parts that overshoot are scaled
         * down so the bar never claims more than is used).
         */
        fun split(measured: Map<StorageKind, Long>, used: Long): Map<StorageKind, Long> {
            if (used <= 0) return StorageKind.entries.associateWith { 0L }
            val known = measured.filterKeys { it != StorageKind.Other }.mapValues { it.value.coerceAtLeast(0) }
            val sum = known.values.sum() + (measured[StorageKind.Other] ?: 0).coerceAtLeast(0)
            if (sum > used) {
                val k = used.toDouble() / sum
                return StorageKind.entries.associateWith { ((measured[it] ?: 0).coerceAtLeast(0) * k).toLong() }
            }
            return StorageKind.entries.associateWith { if (it == StorageKind.Other) used - known.values.sum() else known[it] ?: 0L }
        }
    }
}

/** The [n] largest files offered, largest first. */
class LargestFiles(private val n: Int = 60) {
    class Hit(val rel: String, val bytes: Long, val modified: Long)

    private val heap = PriorityQueue<Hit>(n + 1, compareBy { it.bytes })

    /** Cheap for small files once the list is full: they are compared and dropped. */
    fun offer(rel: String, bytes: Long, modified: Long) {
        if (heap.size >= n && bytes <= (heap.peek()?.bytes ?: 0)) return
        heap += Hit(rel, bytes, modified)
        if (heap.size > n) heap.poll()
    }

    /** The smallest size still worth offering ([offer] drops anything not above it). */
    val floor: Long get() = if (heap.size >= n) heap.peek()?.bytes ?: 0 else 0

    fun result(): List<Hit> = heap.sortedByDescending { it.bytes }
}

/** One entry of a folder in the file browser. [bytes] is null for a folder not measured yet. */
data class FileEntry(val name: String, val rel: String, val isDir: Boolean, val bytes: Long?, val modified: Long)

enum class FileSort { Size, Name, Date }

object FileOrder {
    /**
     * Folders first, then files; within each, largest first ([FileSort.Size]: not yet measured last, then by name),
     * A to Z ([FileSort.Name], ignoring case) or newest first ([FileSort.Date]).
     */
    fun sort(entries: List<FileEntry>, by: FileSort): List<FileEntry> {
        val byName = compareBy<FileEntry> { it.name.lowercase() }.thenBy { it.name }
        val inGroup = when (by) {
            FileSort.Size -> compareBy<FileEntry> { it.bytes == null }.thenByDescending { it.bytes ?: 0 }.then(byName)
            FileSort.Name -> byName
            FileSort.Date -> compareByDescending<FileEntry> { it.modified }.then(byName)
        }
        return entries.sortedWith(compareBy<FileEntry> { !it.isDir }.then(inGroup))
    }

    fun next(by: FileSort): FileSort = FileSort.entries[(by.ordinal + 1) % FileSort.entries.size]
}

/**
 * What Y offers on a row of System › Storage, in order. Never empty, so Y on any row (a place, a folder, a file, a
 * cache, a big file) opens a menu with something to highlight; a menu without rows would be only the dim.
 */
object StorageActions {
    enum class Act { Open, ShowInFolder, ShowInFiles, Delete, Sort, Rescan }

    /**
     * [rel]: where the row is, relative to shared storage (null for a place that isn't one folder). [inFolder]: the
     * list is a folder's listing (sorting applies, and a file is already shown in its folder). [roms]: the ROMs
     * folder, relative, which the Files app browses.
     */
    fun of(opens: Boolean, rel: String?, isDir: Boolean, isCache: Boolean, inFolder: Boolean, roms: String?): List<Act> = buildList {
        if (opens) add(Act.Open)
        if (rel != null && !isCache) {
            if (!isDir && !inFolder && rel.contains('/')) add(Act.ShowInFolder)
            if (roms != null && !rel.equals(roms, true) && rel.startsWith("$roms/", ignoreCase = true)) add(Act.ShowInFiles)
        }
        if (rel != null || isCache) add(Act.Delete)
        if (inFolder) add(Act.Sort)
        add(Act.Rescan)
    }
}

/** A cache folder inside an app's data (an emulator's shader cache), as `find` and `du` saw it. */
data class CacheDir(val path: String, val bytes: Long, val modified: Long) {
    val pkg: String? get() = Regex("""/Android/data/([^/]+)/""").find("$path/")?.groupValues?.get(1)

    /** Not touched for [days] (its folder hasn't changed): a game no longer played, or an emulator no longer used. */
    fun old(now: Long, days: Int = StorageText.OLD_DAYS): Boolean = modified > 0 && now - modified > days * 86_400_000L
}

/** Reading what the shell commands print. */
object StorageText {
    const val OLD_DAYS = 30

    /** `du -sk a b …`: "1234\t/path" per line, in bytes by path. */
    fun parseDu(out: String): Map<String, Long> = out.lineSequence().mapNotNull { line ->
        val kb = line.substringBefore('\t').trim().toLongOrNull() ?: line.trim().substringBefore(' ').toLongOrNull() ?: return@mapNotNull null
        val path = if ('\t' in line) line.substringAfter('\t').trim() else line.trim().substringAfter(' ').trim()
        if (path.isEmpty()) null else path to kb * 1024
    }.toMap()

    /** Lines of "<kb> <mtime seconds> <path>" (SystemProbe's cache search) as [CacheDir]s, largest first. */
    fun parseCaches(out: String): List<CacheDir> = out.lineSequence().mapNotNull { line ->
        val parts = line.trim().split(' ', limit = 3)
        if (parts.size < 3) return@mapNotNull null
        val kb = parts[0].toLongOrNull() ?: return@mapNotNull null
        val t = parts[1].toLongOrNull() ?: 0L
        CacheDir(parts[2], kb * 1024, t * 1000)
    }.filter { it.bytes > 0 }.distinctBy { it.path }.sortedByDescending { it.bytes }.toList()

    /** What `dumpsys diskstats` says each package takes (code, data and cache together), in bytes. */
    fun parseDiskStats(out: String): Map<String, Long> {
        fun array(name: String): List<String>? = Regex("""^$name:\s*\[(.*)]\s*$""", RegexOption.MULTILINE).find(out)?.groupValues?.get(1)
            ?.split(',')?.map { it.trim().trim('"') }?.filter { it.isNotEmpty() }
        val names = array("Package Names") ?: return emptyMap()
        val parts = listOf("App Sizes", "App Data Sizes", "Cache Sizes").map { n -> array(n)?.map { it.toLongOrNull() ?: 0L } }
        return names.withIndex().associate { (i, pkg) -> pkg to parts.sumOf { it?.getOrNull(i) ?: 0L } }
    }

    /** Folder names apps keep caches in: "cache", "caches", "shader_cache", "vkcache"… */
    fun isCacheName(name: String): Boolean {
        val n = name.lowercase()
        return n == "caches" || n.endsWith("cache") && n.length <= 20
    }

    /**
     * A cache folder in [pkg]'s data: a cache by name, or an emulator's shader folder ("shader", "shaders": the
     * compiled shaders Eden, Citra and Dolphin build up while playing). Not RetroArch's: its "shaders" are presets,
     * not a cache.
     */
    fun isCacheDir(pkg: String?, name: String): Boolean {
        if (isCacheName(name)) return true
        return name.lowercase().contains("shader") && pkg?.lowercase()?.contains("retroarch") != true
    }
}

/** Whether something may be deleted from System, and if so with what warning. */
sealed interface DeleteVerdict {
    data object Ok : DeleteVerdict
    /** May go, after saying [why] (an app's cache, a folder holding games). */
    data class Warn(val why: Why) : DeleteVerdict
    data class Refuse(val why: Why) : DeleteVerdict

    enum class Why {
        Outside, StorageRoot, LibraryRoot, HoldsLibrary, SystemFolder, Tandem, AndroidFolder,
        /** Warn: a cache inside an app's own data. */
        AppCache,
        /** Warn: a folder with games in it (a system's folder): the library loses them. */
        HoldsGames,
    }
}

/**
 * The rules for deleting a file or folder from System's file browser. All paths are relative to the shared storage
 * root (already resolved: links followed for the folder it sits in). Never: anything outside shared storage, the
 * root, a game folder (ROMs) itself or a folder holding one, Android's standard folders, Tandem's own data, anything
 * under Android/ but an app's cache folders (those with a warning).
 */
class DeleteRules(
    /** Game folders (ROMs and any added), relative. */
    libraryRoots: List<String>,
    /** Tandem's own folders on shared storage (ROMs/tandem, Android/data/<Tandem>), relative. */
    tandem: List<String>,
) {
    private val roots = libraryRoots.map(StorageRules::norm).filter { it.isNotEmpty() }
    private val own = tandem.map(StorageRules::norm).filter { it.isNotEmpty() }

    /**
     * The verdict for [rel] (null when it isn't inside shared storage). [holdsGames]: the library has games inside it
     * (asked only for folders, by the caller).
     */
    fun check(rel: String?, isDir: Boolean, holdsGames: Boolean = false): DeleteVerdict {
        if (rel == null || rel.startsWith("..") || rel.startsWith("/")) return DeleteVerdict.Refuse(DeleteVerdict.Why.Outside)
        val p = StorageRules.norm(rel)
        if (p.isEmpty() || p == ".") return DeleteVerdict.Refuse(DeleteVerdict.Why.StorageRoot)
        if (p.split('/').any { it == ".." }) return DeleteVerdict.Refuse(DeleteVerdict.Why.Outside)
        if (own.any { p == it || p.startsWith("$it/") }) return DeleteVerdict.Refuse(DeleteVerdict.Why.Tandem)
        if (roots.any { p == it }) return DeleteVerdict.Refuse(DeleteVerdict.Why.LibraryRoot)
        if (roots.any { it.startsWith("$p/") }) return DeleteVerdict.Refuse(DeleteVerdict.Why.HoldsLibrary)
        val parts = p.split('/')
        if (parts[0] == "android") {
            // Only a cache folder in an app's own data, at least one level in: Android/data/<pkg>/…/cache.
            val inData = parts.size >= 4 && (parts[1] == "data" || parts[1] == "media")
            return if (inData && isDir && parts.drop(3).any { StorageText.isCacheDir(parts[2], it) }) DeleteVerdict.Warn(DeleteVerdict.Why.AppCache)
            else DeleteVerdict.Refuse(DeleteVerdict.Why.AndroidFolder)
        }
        if (parts.size == 1 && parts[0] in STANDARD) return DeleteVerdict.Refuse(DeleteVerdict.Why.SystemFolder)
        if (isDir && holdsGames) return DeleteVerdict.Warn(DeleteVerdict.Why.HoldsGames)
        return DeleteVerdict.Ok
    }

    companion object {
        /** Android's standard folders at the top of shared storage (their contents may go, never the folder). */
        val STANDARD = setOf(
            "android", "dcim", "download", "documents", "music", "movies", "pictures", "alarms", "notifications",
            "podcasts", "ringtones", "audiobooks", "recordings",
        )
    }
}
