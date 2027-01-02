package io.github.zahakj.tandem

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.provider.Settings
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/*
 * The Android half of the System app (ui/SystemApp.kt): what runs and how much memory it takes, what fills the
 * storage, and deleting. Everything here blocks: call it off the main thread. Other apps can only be seen through
 * Shizuku (or root through it), the same privileged path Resume uses (Shell, Running.kt); without it the memory page
 * shows Tandem alone and the storage page what shared storage shows Tandem, and both say why.
 */

object MemoryProbe {
    private const val SPLIT = "--tandem-split--"

    /** One look at what runs. [privileged]: seen through Shizuku (every app); else only Tandem's own process. */
    class Look(val apps: List<AppMemory>, val tasks: Map<String, List<RunningTasks.Activity>>?, val privileged: Boolean, val at: Long = System.currentTimeMillis())

    fun meminfo(): MemInfo? = runCatching { MemoryMap.parseMemInfo(File("/proc/meminfo").readText()) }.getOrNull()

    /** What was measured last, kept while Tandem runs: the page opens with sizes that are right already. */
    @Volatile private var shares: MemoryShares? = null
    /** When it was last measured, or tried to. */
    @Volatile private var tried = 0L
    /** That came to nothing (an Android that doesn't answer): not asked again at every look. */
    @Volatile private var failed = false
    /** Android's own limit for a dump is 10 s; who waits for one here waits hardly longer. */
    private const val ANSWER_MS = 12_000L

    /** What runs, without sizes ([sized] has them). */
    fun look(ctx: Context): Look = look(ctx, null) { it }

    /**
     * What runs and what each takes, with what the kernel holds, together what is in use (MemoryShare.kt). Measured when
     * it is due, or wasn't since [asked] (elapsedRealtime, 0: nobody asked), which takes up to a second; sizes are null
     * where Android didn't say.
     */
    @Synchronized
    fun sized(ctx: Context, asked: Long = 0): Look {
        val mem = meminfo()
        return look(ctx, mem) { ps ->
            val now = android.os.SystemClock.elapsedRealtime()
            if (MemoryShares.wanted(shares, ps, now, tried, failed, asked)) measure(ps, mem, now)
            shares?.now(ps) ?: ps
        }
    }

    private fun measure(ps: List<ProcLine>, mem: MemInfo?, now: Long) {
        tried = now
        failed = true
        val parts = Shell.runWithin(ANSWER_MS, "sh", "-c", "dumpsys meminfo -c --oom; echo $SPLIT; grep VmSwap /proc/[0-9]*/status")?.split(SPLIT)
        val dump = parts?.getOrNull(0)?.let(MemoryShares::parse) ?: return
        failed = false
        shares = MemoryShares.of(dump, MemoryShares.parseSwap(parts.getOrNull(1).orEmpty()), mem, ps, now)
    }

    private fun look(ctx: Context, mem: MemInfo?, size: (List<ProcLine>) -> List<ProcLine>): Look {
        val out = Shell.runWithin(ANSWER_MS, "sh", "-c", "ps -A -o PID,UID,RSS,NAME; echo $SPLIT; dumpsys activity lru; echo $SPLIT; dumpsys activity activities")
        val parts = out?.split(SPLIT)
        val ps = parts?.getOrNull(0)?.let(MemoryMap::parsePs).orEmpty()
        if (ps.size < 3) return Look(listOf(own(ctx, mem)), null, privileged = false)
        val lru = parts?.getOrNull(1)?.let(MemoryMap::parseLru).orEmpty()
        return Look(MemoryShares.fit(MemoryMap.group(size(ps), lru), mem), RunningTasks.parse(parts?.getOrNull(2)), privileged = true)
    }

    /** Tandem's own process, all an app may read about without help: counted as [sized] counts everyone. */
    private fun own(ctx: Context, mem: MemInfo?): AppMemory {
        val status = runCatching { File("/proc/self/status").readLines() }.getOrDefault(emptyList())
        fun kb(key: String) = status.firstOrNull { it.startsWith("$key:") }?.substringAfter(':')?.trim()?.substringBefore(' ')?.toLongOrNull() ?: 0L
        val pss = runCatching { android.os.Debug.getPss() }.getOrDefault(0L)
        val fair = (pss - minOf(pss, kb("VmSwap")) * (1 - MemoryShares.packed(null, mem))).toLong().takeIf { pss > 0 }
        return AppMemory(ctx.packageName, listOf(ProcLine(Process.myPid(), Process.myUid(), kb("VmRSS"), ctx.packageName, fair)), ProcState.Front, Process.myUid(), true)
    }

    /** Every enabled keyboard's package: never closed. */
    fun inputs(ctx: Context): Set<String> = runCatching {
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_INPUT_METHODS).orEmpty()
            .split(':').map { it.substringBefore('/') }.filter { it.isNotBlank() }.toSet()
    }.getOrDefault(emptySet())

    /** The Home app in use (Tandem, or the one the user picked). */
    fun home(ctx: Context): String? = runCatching {
        ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.takeIf { it != "android" }
    }.getOrNull()

    /** Force-stops [pkg] through Shizuku (Android's own Force stop). True when the command ran. */
    fun close(pkg: String): Boolean = (Shell.run("am", "force-stop", pkg) != null).also { if (it) Log.i("Tandem", "System closed $pkg"); Processes.forget() }
}

/** A measured folder or file, relative to shared storage. */
@Serializable
data class SizedPath(val rel: String, val bytes: Long, val modified: Long = 0)

/** A cache folder inside an app's data, with the app it belongs to. */
@Serializable
data class CacheFolder(val path: String, val pkg: String, val bytes: Long, val modified: Long)

/** What fills the internal storage, as far as it has been measured ([complete] false while a scan is still going). */
@Serializable
data class StorageReport(
    val at: Long = 0,
    val total: Long = 0,
    val free: Long = 0,
    /** Measured bytes by [StorageKind] name. */
    val kinds: Map<String, Long> = emptyMap(),
    /** Each system's folder, biggest first. */
    val systems: List<SizedPath> = emptyList(),
    /** Every folder measured, up to [StorageProbe.DIR_DEPTH] deep, by relative path (lowercase keys are not used: exact). */
    val dirs: Map<String, Long> = emptyMap(),
    val largest: List<SizedPath> = emptyList(),
    val caches: List<CacheFolder> = emptyList(),
    /** Each emulator's data (Android/data, obb, media and diskstats), by package. */
    val emulators: Map<String, Long> = emptyMap(),
    val privileged: Boolean = false,
    val complete: Boolean = false,
) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    fun kind(k: StorageKind): Long = kinds[k.name] ?: 0
    /** The bar: measured parts, Other making up the rest of the used space. */
    val split: Map<StorageKind, Long> get() = SizeTally.split(StorageKind.entries.associateWith { kind(it) }, used)
}

object StorageProbe {
    /** Folder sizes are kept this deep (ROMs/snes/Folder/Sub); deeper ones are measured when opened. */
    const val DIR_DEPTH = 4
    private const val SPLIT = "--tandem-split--"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    val root: File get() = Environment.getExternalStorageDirectory()
    private val rootPath: String get() = runCatching { root.canonicalPath }.getOrDefault(root.path)

    /** [f] relative to shared storage, resolved where it really is (its folder's links followed); null when outside. */
    fun rel(f: File): String? {
        val abs = f.absoluteFile.normalize()
        val parent = runCatching { abs.parentFile?.canonicalPath }.getOrNull()
        val path = if (parent == null) runCatching { abs.canonicalPath }.getOrNull() ?: return null else "$parent/${abs.name}"
        val r = rootPath
        return when {
            path == r -> ""
            path.startsWith("$r/") -> path.removePrefix("$r/")
            // Shared storage has a second name (/sdcard, /storage/self/primary): the folder's own path then.
            abs.path == root.path -> ""
            abs.path.startsWith(root.path + "/") -> abs.path.removePrefix(root.path + "/")
            else -> null
        }
    }

    fun file(rel: String): File = if (rel.isEmpty()) root else File(root, rel)

    fun volume(): Pair<Long, Long> = runCatching { StatFs(root.path).let { it.availableBytes to it.totalBytes } }.getOrDefault(0L to 0L)

    /** The library's game folders relative to shared storage (ROMs and the ones added). */
    fun libraryRoots(): List<String> = Library.roots().mapNotNull { rel(it) }.filter { it.isNotEmpty() }.distinct()

    /** Tandem's own folders on shared storage. */
    fun tandemFolders(ctx: Context): List<String> =
        listOfNotNull(rel(File(Library.romsDir, "tandem")), "Android/data/${ctx.packageName}", "Android/media/${ctx.packageName}")

    fun deleteRules(ctx: Context): DeleteRules = DeleteRules(libraryRoots(), tandemFolders(ctx))

    fun rules(ctx: Context): StorageRules {
        val roots = Library.roots()
        val systems = LinkedHashMap<String, String>()
        for (lib in Libraries.all.orEmpty()) {
            if (lib.platform.isApps) continue
            val folders = lib.folders + roots.flatMap { r -> lib.platform.folders.map { Library.folder(it, r) } }
            for (f in folders) if (f.isDirectory) rel(f)?.takeIf { it.isNotEmpty() }?.let { systems.putIfAbsent(it, lib.platform.id) }
        }
        val media = io.github.zahakj.tandem.data.ArtHome.media().mapNotNull(::rel)
        val top = root.list().orEmpty().toList()
        return StorageRules.build(libraryRoots(), systems, media, tandemFolders(ctx), top)
    }

    /** Emulator packages Tandem knows and that are installed. */
    fun emulatorPackages(): Set<String> =
        Libraries.all.orEmpty().flatMap { it.platform.allPlayers }.map { it.packageName }.filter { Emulators.isInstalled(it) }.toSet()

    /** A scan's progress, handed out as it goes. */
    fun interface Progress { fun report(r: StorageReport) }

    /**
     * Measures shared storage: one walk (no links followed, Android/ left to [privileged]) adding every file to its
     * kind, folder sizes, the largest files; then, through Shizuku, the apps' own folders, emulator caches and
     * Android's per-app sizes. Hands out partial results about every half second. Returns null when [alive] said
     * stop (the page closed). Blocking and slow: a background thread at background priority.
     */
    fun scan(ctx: Context, alive: () -> Boolean, progress: Progress): StorageReport? {
        val old = Process.getThreadPriority(Process.myTid())
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        try {
            val (free, total) = volume()
            val rules = rules(ctx)
            val rootsSet = libraryRoots().map { it.lowercase() }.toSet()
            val tally = SizeTally()
            val dirs = HashMap<String, Long>()
            val largest = LargestFiles(60)
            var lastReport = System.currentTimeMillis()
            fun partial(complete: Boolean, extra: Map<StorageKind, Long> = emptyMap(), caches: List<CacheFolder> = emptyList(), emus: Map<String, Long> = emptyMap(), privileged: Boolean = false) = StorageReport(
                at = System.currentTimeMillis(), total = total, free = free,
                kinds = StorageKind.entries.associate { it.name to tally[it] + (extra[it] ?: 0) },
                systems = rulesSystems(rules, dirs, rootsSet),
                dirs = HashMap(dirs), largest = largest.result().map { SizedPath(it.rel, it.bytes, it.modified) },
                caches = caches, emulators = emus, privileged = privileged, complete = complete,
            )
            val rootP = root.toPath()
            // Kinds of the folders being walked, innermost last, with their running sizes.
            val kinds = ArrayDeque<StorageKind>()
            val sizes = ArrayDeque<Long>()
            var seen = 0
            var stopped = false
            runCatching {
                Files.walkFileTree(rootP, object : SimpleFileVisitor<Path>() {
                    override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                        if (!alive()) { stopped = true; return FileVisitResult.TERMINATE }
                        val rel = rootP.relativize(dir).toString()
                        if (rel.equals("Android", ignoreCase = true)) return FileVisitResult.SKIP_SUBTREE
                        kinds.addLast(rules.ruleAt(rel) ?: kinds.lastOrNull() ?: StorageKind.Other)
                        sizes.addLast(0L)
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        if ((++seen and 255) == 0) {
                            if (!alive()) { stopped = true; return FileVisitResult.TERMINATE }
                            val now = System.currentTimeMillis()
                            if (now - lastReport > 500) { lastReport = now; progress.report(partial(false)) }
                        }
                        if (!attrs.isRegularFile) return FileVisitResult.CONTINUE
                        val n = attrs.size()
                        tally.add(kinds.lastOrNull() ?: StorageKind.Other, n)
                        if (sizes.isNotEmpty()) sizes[sizes.lastIndex] = sizes.last() + n
                        if (n > largest.floor && n > 8L * 1024 * 1024) largest.offer(rootP.relativize(file).toString(), n, attrs.lastModifiedTime().toMillis())
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE

                    override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                        kinds.removeLastOrNull()
                        val n = sizes.removeLastOrNull() ?: 0L
                        if (sizes.isNotEmpty()) sizes[sizes.lastIndex] = sizes.last() + n
                        val rel = rootP.relativize(dir).toString()
                        if (rel.count { it == '/' } < DIR_DEPTH) dirs[rel] = n
                        return FileVisitResult.CONTINUE
                    }
                })
            }.onFailure { Log.w("Tandem", "Storage walk stopped", it) }
            if (stopped || !alive()) return null
            progress.report(partial(false))
            // Tandem's own data, inside its private folders and its folder on shared storage.
            val extra = HashMap<StorageKind, Long>()
            extra[StorageKind.Tandem] = listOfNotNull(ctx.cacheDir, ctx.filesDir, ctx.noBackupFilesDir, ctx.codeCacheDir, ctx.externalCacheDir, ctx.getExternalFilesDir(null))
                .sumOf { sizeOf(it, alive) ?: 0L }
            if (!alive()) return null
            val priv = privileged(ctx, alive)
            if (!alive()) return null
            if (priv != null) {
                extra[StorageKind.Apps] = priv.apps
                extra[StorageKind.Emulators] = priv.emulators.values.sum()
            }
            return partial(true, extra, priv?.caches.orEmpty(), priv?.emulators.orEmpty(), priv != null)
        } finally {
            Process.setThreadPriority(old)
        }
    }

    private fun rulesSystems(rules: StorageRules, dirs: Map<String, Long>, roots: Set<String>): List<SizedPath> =
        dirs.filter { (rel, _) -> rel.isNotEmpty() && rules.ruleAt(rel).let { it == StorageKind.Games || it == StorageKind.Pc } && rel.lowercase() !in roots }
            .map { SizedPath(it.key, it.value) }.sortedByDescending { it.bytes }.take(40)

    private class Privileged(val apps: Long, val emulators: Map<String, Long>, val caches: List<CacheFolder>)

    /**
     * Through Shizuku: the apps' own folders (Android/data, obb, media), each emulator's, its cache folders (with
     * when they last changed) and Android's per-app sizes (`dumpsys diskstats`, which counts code, data and cache).
     * Null without Shizuku.
     */
    private fun privileged(ctx: Context, alive: () -> Boolean): Privileged? {
        if (!Shell.ready()) return null
        val base = "${root.path}/Android"
        val emus = emulatorPackages().filter { it.matches(Regex("[A-Za-z0-9_.]+")) }
        val out = Shell.run("sh", "-c", io.github.zahakj.tandem.access.Rules.STORAGE, "sh", base, *emus.toTypedArray()) ?: return null
        if (!alive()) return null
        val parts = out.split(SPLIT)
        val totals = StorageText.parseDu(parts.getOrNull(0).orEmpty())
        val per = StorageText.parseDu(parts.getOrNull(1).orEmpty())
        val caches = StorageText.parseCaches(parts.getOrNull(2).orEmpty()).mapNotNull { c ->
            val pkg = c.pkg ?: return@mapNotNull null
            if (!StorageText.isCacheDir(pkg, c.path.substringAfterLast('/'))) return@mapNotNull null
            // The handheld's own access clears those of the players Tandem knows only: one it can't clear isn't offered.
            if (io.github.zahakj.tandem.access.Access.rests() && pkg !in io.github.zahakj.tandem.access.Rules.known) return@mapNotNull null
            CacheFolder(c.path, pkg, c.bytes, c.modified)
        }
        val disk = StorageText.parseDiskStats(parts.getOrNull(3).orEmpty())
        val emuBytes = emus.associateWith { p ->
            val external = listOf("data/$p", "obb/$p", "media/$p").sumOf { per[it] ?: 0L }
            maxOf(external, disk[p] ?: 0L)
        }.filterValues { it > 0 }
        val self = ctx.packageName
        val apps = if (disk.isNotEmpty()) disk.filterKeys { it !in emuBytes.keys && it != self }.values.sum()
        else (listOf("data", "obb", "media").sumOf { totals[it] ?: 0L } - emus.sumOf { p -> listOf("data/$p", "obb/$p", "media/$p").sumOf { per[it] ?: 0L } }).coerceAtLeast(0)
        return Privileged(apps, emuBytes, caches)
    }

    /** The bytes in [dir], links not followed; null when stopped. */
    fun sizeOf(dir: File, alive: () -> Boolean): Long? {
        if (!dir.exists()) return 0L
        var total = 0L
        var seen = 0
        var stopped = false
        runCatching {
            Files.walkFileTree(dir.toPath(), object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if ((++seen and 255) == 0 && !alive()) { stopped = true; return FileVisitResult.TERMINATE }
                    if (attrs.isRegularFile) total += attrs.size()
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
            })
        }
        return if (stopped) null else total
    }

    // --- Keeping the last result ----------------------------------------------------------------------------

    private fun cacheFile(ctx: Context) = File(ctx.applicationContext.filesDir, "system-storage.json")

    fun load(ctx: Context): StorageReport? = runCatching { json.decodeFromString<StorageReport>(cacheFile(ctx).readText()) }.getOrNull()

    fun save(ctx: Context, r: StorageReport) { runCatching { cacheFile(ctx).writeText(json.encodeToString(r)) } }

    // --- Deleting ---------------------------------------------------------------------------------------------

    /**
     * Deletes [f] (a file, or a folder with everything in it, links removed as links) after checking [rules] again,
     * here, where it happens. A cache inside an app's data goes through Shizuku. The bytes freed, or null when it
     * was refused or failed.
     */
    fun delete(ctx: Context, f: File, bytes: Long, holdsGames: Boolean): Long? {
        val rel = rel(f)
        val verdict = deleteRules(ctx).check(rel, f.isDirectory || rel?.startsWith("Android/", ignoreCase = true) == true, holdsGames)
        if (verdict is DeleteVerdict.Refuse) return null
        if (verdict == DeleteVerdict.Warn(DeleteVerdict.Why.AppCache)) {
            // Shared storage's own path for the app's folder, as Shizuku's shell sees it; never a pattern or a shell line.
            val path = "${root.path}/$rel"
            if (!path.startsWith("${root.path}/Android/data/") && !path.startsWith("${root.path}/Android/media/")) return null
            return if (Shell.run("rm", "-rf", "--", path) != null) bytes.also { Log.i("Tandem", "System cleared a cache: $rel") } else null
        }
        val result = DeletePlanner.delete(listOf(DeleteFile(f, bytes, f.isDirectory)), listOf(root))
        return if (result.failed.isEmpty()) result.freed.also { Log.i("Tandem", "System deleted ${if (f.isDirectory) "a folder" else "a file"}") } else null
    }

    /** Empties Tandem's own cache folders (pictures fetched, shares, thumbnails); they fill again as needed. */
    fun clearOwnCache(ctx: Context): Long {
        var freed = 0L
        for (d in listOfNotNull(ctx.cacheDir, ctx.externalCacheDir)) for (f in d.listFiles().orEmpty()) {
            val n = sizeOf(f) { true } ?: 0L
            if (runCatching { f.deleteRecursively() }.getOrDefault(false)) freed += n
        }
        return freed
    }
}
