package io.github.zahakj.tandem.data

import android.content.Context
import io.github.zahakj.tandem.DateKind
import io.github.zahakj.tandem.Ago
import io.github.zahakj.tandem.Dates
import io.github.zahakj.tandem.Lang
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.YearShown
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/*
 * Versioned backups: snapshots of Tandem's own files in ROMs/tandem/backup/<yyyy-MM-dd_HH-mm-ss>/, each with a
 * manifest.json saying what is inside. Everything stays on the device's own storage.
 *
 * The files are grouped in four categories, chosen separately for backing up and for restoring. settings.json is
 * shared: its look fields belong to Look, its hidden folders to Game data, and a snapshot only holds the fields of
 * the categories it was made with. Scraping and RetroAchievements keys are left out unless asked for; restoring a
 * snapshot without them keeps the keys already on the device. Private mode is never turned off by a restore.
 *
 * [BackupFiles] is plain file work (tested in BackupTest); [Backups] connects it to the stores.
 */

/** [label] and [blurb] come from strings_data.xml; the English beside each is what the unit tests (no resources) see. */
enum class BackupCategory(
    val id: String,
    @androidx.annotation.StringRes private val labelRes: Int, private val labelEn: String,
    @androidx.annotation.StringRes private val blurbRes: Int, private val blurbEn: String,
) {
    Games("games", R.string.data_backup_games, "Game data", R.string.data_backup_games_blurb, "Favorites, details, play time, journal and hidden folders"),
    Look("look", R.string.data_backup_look, "Look", R.string.data_backup_look_blurb, "Theme, wallpapers, sounds, motion and saved setups"),
    Layout("layout", R.string.data_backup_layout, "Layout & folders", R.string.data_backup_layout_blurb, "Icon grid, folders, dock and widgets"),
    Systems("systems", R.string.data_backup_systems, "Systems & emulators", R.string.data_backup_systems_blurb, "Emulators, controllers, Monitor and scraping"),
    ;

    companion object {
        fun of(id: String): BackupCategory? = entries.firstOrNull { it.id == id }
    }

    val label: String get() = words(labelRes, labelEn)
    val blurb: String get() = words(blurbRes, blurbEn)
}

@Serializable
data class BackupCounts(val games: Int = 0, val tiles: Int = 0, val folders: Int = 0, val widgets: Int = 0, val sessions: Int = 0)

@Serializable
data class BackupManifest(
    val format: Int = 1,
    /** When it was made, ms. */
    val created: Long = 0,
    /** Made by Tandem before a big change (restore, Cocoon import, Quick look, reset), not by hand. */
    val automatic: Boolean = false,
    /** What it was made before ("Quick look"), for automatic ones. */
    val reason: String? = null,
    /** Tandem's version name. */
    val app: String = "",
    /** [BackupCategory.id]s it holds. */
    val categories: List<String> = emptyList(),
    val counts: BackupCounts = BackupCounts(),
    val files: List<String> = emptyList(),
    /** Whether account keys and logins were included. */
    val keys: Boolean = false,
    /** How many of the bottom screen's own pictures it holds ([BackupFiles.BOTTOM_PICTURES]), and how many it left out for their size. */
    val pictures: Int = 0,
    val picturesLeftOut: Int = 0,
    /** Their file names: what a restore needs, in the snapshot's own folder or in the automatic snapshots' store. */
    val pictureNames: List<String> = emptyList(),
) {
    val holds: Set<BackupCategory> get() = categories.mapNotNullTo(LinkedHashSet()) { BackupCategory.of(it) }
}

/** A snapshot on disk. [legacy] is the old single-slot backup (library.json and settings.json at the top). */
class BackupSnapshot(val dir: File, val manifest: BackupManifest, val legacy: Boolean = false) {
    val id: String get() = if (legacy) "" else dir.name
}

/** How restoring one category went. */
sealed interface RestoreOutcome {
    data object Restored : RestoreOutcome
    /** The snapshot holds nothing for it. */
    data object NotInBackup : RestoreOutcome
    data class Failed(val reason: String) : RestoreOutcome
}

class RestoreResult(val outcomes: Map<BackupCategory, RestoreOutcome>, /** Pictures of the bottom screen the snapshot names that did not come back. */ val picturesMissing: Int = 0, /** Saved setups in the snapshot this Tandem can't read. */ val setupsUnread: Int = 0) {
    val restored: List<BackupCategory> get() = outcomes.filterValues { it == RestoreOutcome.Restored }.keys.toList()
    val failed: Map<BackupCategory, String> get() = outcomes.mapNotNull { (c, o) -> (o as? RestoreOutcome.Failed)?.let { c to it.reason } }.toMap()
    val missing: List<BackupCategory> get() = outcomes.filterValues { it == RestoreOutcome.NotInBackup }.keys.toList()

    /** One line for a toast. */
    fun message(): String {
        val parts = ArrayList<String>()
        if (restored.isNotEmpty()) names(restored).let { parts += words(R.string.data_backup_restored, "Restored $it", it) }
        failed.forEach { (c, why) -> parts += words(R.string.data_backup_failed, "${c.label} failed: $why", c.label, why) }
        if (missing.isNotEmpty()) names(missing).let { parts += words(R.string.data_backup_missing, "$it not in this backup", it) }
        if (picturesMissing > 0) parts += words(R.string.data_backup_pictures_missing, "Some bottom screen pictures didn't come back. Try again.")
        if (setupsUnread > 0) "%,d".format(Lang.locale, setupsUnread).let { n -> parts += words(R.plurals.data_backup_setups_unread, setupsUnread, if (setupsUnread == 1) "One saved setup couldn't be read" else "$n saved setups couldn't be read", n) }
        return parts.joinToString(" · ").ifEmpty { words(R.string.data_backup_nothing, "Nothing to restore") }
    }
}

/** The files, the categories they belong to, and the snapshot folder work. No Android here. */
object BackupFiles {
    const val MANIFEST = "manifest.json"
    const val KEEP_AUTOMATIC = 5
    /** Made before something shared is taken in ([SHARED]): kept apart, so trying many things never pushes the others out. */
    const val KEEP_SHARED = 3
    val SHARED = setOf("Bottom screen", "Shared look")
    /** Written by the app-preferences store when it has anything to keep. */
    const val APP_PREFS = "app-prefs.json"
    /** The bottom screen during a game (bottom/BottomFiles.kt): which setup is on, and the player's own setups, looks, pieces and moves as one file; their pictures beside them ([BOTTOM_PICTURES]). */
    const val BOTTOM = "bottom.json"
    const val BOTTOM_THINGS = "bottom-things.json"
    /** The Monitor's settings and buttons, with the handheld they are from (monitor/MonitorBackup.kt); on the device they live in the monitor's own folder. */
    const val MONITOR = "monitor.json"
    /**
     * The pictures the player added to the bottom screen: a folder in a snapshot with the look, and where they live in
     * Tandem's files. Only those a setup, look or piece of the snapshot uses, the smallest first, up to a limit: a
     * snapshot made by hand holds more than the automatic ones, of which several are kept.
     */
    const val BOTTOM_PICTURES = "bottom-pictures"
    const val BOTTOM_PICTURES_HOME = "bottom/pictures"
    const val PICTURES_BYTES = 64L * 1024 * 1024
    const val PICTURES_BYTES_AUTOMATIC = 16L * 1024 * 1024
    /** No picture of Tandem's own is larger (a GIF as it came is at most 8 MB): anything else in a snapshot's folder is not one. */
    const val PICTURE_BYTES = 16L * 1024 * 1024
    private val pictureName = Regex("[A-Za-z0-9]{1,24}\\.(webp|gif)")

    /**
     * The automatic snapshots' pictures, kept once for all of them beside the snapshots: a picture never changes under
     * its name, so the same megabytes are not written again for each snapshot. A snapshot made by hand has its own
     * copies in its folder and stands alone. Each manifest names the pictures it needs.
     */
    const val PICTURE_POOL = ".bottom-pictures"
    /** Tells Android's media scan to stay out: a player's own pictures never show up in a gallery from a backup. */
    const val NO_MEDIA = ".nomedia"

    /** Marks the backups' folder, and with it every snapshot in it, as no place for the media scan. */
    fun guard(root: File) { runCatching { if (root.isDirectory) File(root, NO_MEDIA).takeIf { !it.exists() }?.createNewFile() } }

    /**
     * Sees that the pictures in [from] that [texts] name are in [to], smallest first, up to [limit]: their names, and
     * how many stayed out. One that is there already is not written again. With [copy] off nothing is written at all,
     * and a picture that is not there yet stays out. A picture is named by its file's name without the ending, as the
     * bottom screen's files write it.
     */
    fun takePictures(from: File, to: File, texts: Collection<String>, limit: Long, copy: Boolean = true): Pair<List<String>, Int> {
        val used = from.listFiles().orEmpty()
            .filter { f -> f.isFile && pictureName.matches(f.name) && f.length() in 1..PICTURE_BYTES && texts.any { "\"" + f.nameWithoutExtension + "\"" in it } }
            .sortedWith(compareBy<File> { it.length() }.thenBy { it.name })
        var sum = 0L
        val taken = ArrayList<String>()
        for (f in used) {
            if (sum + f.length() > limit) break
            val there = File(to, f.name)
            if (!(there.isFile && there.length() == f.length())) {
                if (!copy) continue
                to.mkdirs()
                File(to, NO_MEDIA).takeIf { !it.exists() }?.createNewFile()
                val tmp = File(to, f.name + ".bak-tmp")
                f.copyTo(tmp, overwrite = true)
                if (!tmp.renameTo(there)) { tmp.delete(); continue }
            }
            sum += f.length(); taken += f.name
        }
        return taken to used.size - taken.size
    }

    /**
     * Puts a snapshot's pictures back into [to]: its own copies, and those its manifest names from the automatic
     * snapshots' store. A picture that is already there stays as it is, and none is ever taken away; a snapshot from
     * before pictures were held has neither, and nothing happens. How many came back. A manifest is a file anybody
     * can write: a name in it is a plain picture's name or it is not used, so nothing is read from another folder.
     */
    fun putPictures(s: BackupSnapshot, to: File): Int = putPicturesCounted(s, to).first

    /** [putPictures], with how many pictures the snapshot names that are still not in [to] afterwards. */
    fun putPicturesCounted(s: BackupSnapshot, to: File): Pair<Int, Int> {
        if (s.legacy) return 0 to 0
        val own = File(s.dir, BOTTOM_PICTURES).listFiles().orEmpty().toList()
        val pool = s.dir.parentFile?.let { File(it, PICTURE_POOL) }
        val shared = if (pool == null) emptyList() else s.manifest.pictureNames.filter { n -> pictureName.matches(n) && own.none { it.name == n } }.map { File(pool, it) }
        var sum = 0L
        var put = 0
        for (f in (own + shared).sortedBy { it.name }) {
            if (!f.isFile || !pictureName.matches(f.name) || f.length() !in 1..PICTURE_BYTES || sum + f.length() > PICTURES_BYTES) continue
            sum += f.length()
            val there = File(to, f.name)
            if (there.exists()) continue
            to.mkdirs()
            val tmp = File(to, f.name + ".bak-tmp")
            f.copyTo(tmp, overwrite = true)
            if (tmp.renameTo(there)) put++ else tmp.delete()
        }
        return put to s.manifest.pictureNames.count { n -> pictureName.matches(n) && !File(to, n).exists() }
    }

    /** Takes from the automatic snapshots' store what none of them names any more. How many went. */
    @Synchronized fun sweepPictures(root: File): Int {
        val pool = File(root, PICTURE_POOL).takeIf { it.isDirectory } ?: return 0
        val named = list(root).filter { it.manifest.automatic && !it.legacy }.flatMapTo(HashSet()) { it.manifest.pictureNames }
        return pool.listFiles().orEmpty().count { it.isFile && it.name != NO_MEDIA && it.name !in named && it.delete() }
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; prettyPrint = false }
    private val nameFormat get() = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)

    /** A file (or, with [fields], some top-level fields of it) that belongs to a category. */
    class Part(val file: String, val fields: Set<String>? = null)

    private val lookFields = setOf("look", "reduceMotion", "bottomMode", "showTitles", "keepCoverRatio", "sort")
    private val gameFields = setOf("hiddenFolders")

    val parts: Map<BackupCategory, List<Part>> = mapOf(
        BackupCategory.Games to listOf(
            Part("library.json"), Part("sessions.json"), Part("journal.json"), Part("achievements.json"), Part("steam.json"), Part("settings.json", gameFields),
            Part(WeekStore.FILE), Part(PlayNextStore.FILE), Part(PlazaStore.FILE), Part(OwnStore.FILE), Part(ArchiveStore.FILE), Part(MusicStore.FILE),
        ),
        BackupCategory.Look to listOf(Part("settings.json", lookFields), Part("extras.json"), Part(BOTTOM), Part(BOTTOM_THINGS), Part(ToolsStore.FILE), Part(SetupStore.FILE)),
        BackupCategory.Layout to listOf(Part("icon-grid.json"), Part("home.json"), Part("widgets.json")),
        BackupCategory.Systems to listOf(Part("systems.json"), Part("controllers.json"), Part("scraping.json"), Part(APP_PREFS), Part(MONITOR)),
    )

    /** Files that are never read from a snapshot when they are larger than Tandem would write them. */
    private val largest = mapOf(SetupStore.FILE to SetupRules.BYTES, MONITOR to io.github.zahakj.tandem.monitor.MonitorBackup.BYTES)

    /** Every file a snapshot can hold. */
    val allFiles: List<String> = parts.values.flatten().map { it.file }.distinct()

    /** Account keys and logins: left out unless asked for, and kept from the device when a snapshot has none. */
    val secrets: Map<String, Set<String>> = mapOf(
        "scraping.json" to setOf("ssUser", "ssPassword", "ssDevId", "ssDevPassword", "sgdbKey", "igdbClientId", "igdbSecret", "ssVerifiedUser"),
        "achievements.json" to setOf("key"),
        "steam.json" to setOf("key"),
    )

    /** The categories that use [file]. */
    fun categoriesOf(file: String): Set<BackupCategory> = parts.filterValues { list -> list.any { it.file == file } }.keys

    /**
     * Writes a snapshot of [categories] under [root]. [sources] give each file's current text (null: there is none),
     * and are only asked for the files the categories need. Written into a hidden folder and renamed when complete,
     * so a half-written snapshot never shows up. One at a time, and never while old ones are pruned: a snapshot's
     * pictures are in the store from the moment it is written until nothing names them.
     */
    @Synchronized fun write(
        root: File,
        sources: Map<String, () -> String?>,
        categories: Set<BackupCategory>,
        automatic: Boolean,
        reason: String? = null,
        app: String = "",
        withKeys: Boolean = false,
        now: Long = System.currentTimeMillis(),
        /** The folder of the bottom screen's own pictures, taken with the look. */
        pictures: File? = null,
        /** A game is in front: an automatic snapshot writes no picture now, and names only those its store already has. */
        quiet: Boolean = false,
    ): BackupSnapshot {
        require(categories.isNotEmpty()) { "Nothing chosen" }
        root.mkdirs()
        guard(root)
        val name = freeName(root, nameFormat.format(Date(now)))
        val temp = File(root, ".$name.partial")
        temp.deleteRecursively()
        if (!temp.mkdirs()) error(words(R.string.data_backup_cant_write_to, "Couldn't write to ${root.name}", root.name))
        try {
            val texts = LinkedHashMap<String, String>()
            for (file in allFiles) {
                val uses = categoriesOf(file).filter { it in categories }
                if (uses.isEmpty()) continue
                val raw = sources[file]?.invoke() ?: continue
                texts[file] = trim(file, raw, categories, withKeys) ?: continue
            }
            texts.forEach { (file, text) -> atomicWrite(File(temp, file), text) }
            val (held, leftOut) = if (pictures != null && BackupCategory.Look in categories) listOfNotNull(texts[BOTTOM], texts[BOTTOM_THINGS]).let { named ->
                if (automatic) takePictures(pictures, File(root, PICTURE_POOL), named, PICTURES_BYTES_AUTOMATIC, copy = !quiet)
                else takePictures(pictures, File(temp, BOTTOM_PICTURES), named, PICTURES_BYTES)
            } else emptyList<String>() to 0
            val manifest = BackupManifest(
                created = now, automatic = automatic, reason = reason, app = app,
                categories = BackupCategory.entries.filter { it in categories }.map { it.id },
                counts = counts(texts), files = texts.keys.toList(), keys = withKeys, pictures = held.size, picturesLeftOut = leftOut, pictureNames = held,
            )
            atomicWrite(File(temp, MANIFEST), json.encodeToString(manifest))
            val dir = File(root, name)
            if (!temp.renameTo(dir)) error(words(R.string.data_backup_cant_finish, "Couldn't finish the backup"))
            return BackupSnapshot(dir, manifest)
        } catch (e: Exception) {
            temp.deleteRecursively()
            throw e
        }
    }

    /** "2026-10-24_14-03-00", or with "-2", "-3"... when two snapshots fall in the same second. */
    private fun freeName(root: File, base: String): String {
        var name = base
        var n = 2
        while (File(root, name).exists()) name = "$base-${n++}"
        return name
    }

    /**
     * What of [raw] goes into a snapshot of [categories]: shared files lose other categories' fields, keys go unless
     * asked. Null for a file that holds keys and can't be read as JSON: the keys can't be taken out of it, so it stays out.
     */
    private fun trim(file: String, raw: String, categories: Set<BackupCategory>, withKeys: Boolean): String? {
        val drop = HashSet<String>()
        for ((cat, list) in parts) {
            if (cat in categories) continue
            list.filter { it.file == file }.forEach { p -> p.fields?.let(drop::addAll) }
        }
        if (!withKeys) secrets[file]?.let(drop::addAll)
        if (drop.isEmpty()) return raw
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return raw.takeIf { withKeys || file !in secrets }
        return json.encodeToString(JsonObject(obj.filterKeys { it !in drop }))
    }

    /** Counts for the manifest, read from the files' JSON. */
    fun counts(texts: Map<String, String>): BackupCounts {
        fun el(name: String): JsonElement? = texts[name]?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }
        val games = (el("library.json") as? JsonObject)?.size ?: 0
        val sessions = (el("sessions.json") as? JsonArray)?.size ?: 0
        val grid = el("icon-grid.json") as? JsonObject
        val folders = (grid?.get("folders") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        fun strings(e: JsonElement?) = (e as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
        val tiles = (strings(grid?.get("order")) + strings(grid?.get("added")) + folders.flatMap { strings(it["items"]) })
            .filter { !it.startsWith("folder:") }.distinct().size
        val widgets = el("widgets.json")?.let { w -> (w as? JsonObject)?.get("widgets")?.let { (it as? JsonArray)?.size } ?: DEFAULT_WIDGETS }
            ?: 0
        return BackupCounts(games, tiles, folders.size, widgets, sessions)
    }

    /** WidgetStore.DEFAULT_WIDGETS.size: a widgets.json without a list shows the defaults. */
    private const val DEFAULT_WIDGETS = 3

    /** Snapshots under [root], newest first, with the old single-slot backup (if any) last. */
    fun list(root: File): List<BackupSnapshot> {
        val found = root.listFiles().orEmpty()
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .mapNotNull { d ->
                val m = runCatching { json.decodeFromString<BackupManifest>(File(d, MANIFEST).readText()) }.getOrNull() ?: return@mapNotNull null
                BackupSnapshot(d, m)
            }
            .sortedWith(compareByDescending<BackupSnapshot> { it.manifest.created }.thenByDescending { it.dir.name })
        return found + listOfNotNull(legacy(root))
    }

    /** The old Back up Tandem slot: library.json and settings.json straight in [root]. */
    private fun legacy(root: File): BackupSnapshot? {
        val lib = File(root, "library.json").takeIf { it.isFile } ?: return null
        val texts = mapOf("library.json" to runCatching { lib.readText() }.getOrDefault(""))
        val files = listOf("library.json", "settings.json").filter { File(root, it).isFile }
        val cats = if ("settings.json" in files) listOf(BackupCategory.Games.id, BackupCategory.Look.id) else listOf(BackupCategory.Games.id)
        return BackupSnapshot(root, BackupManifest(created = lib.lastModified(), categories = cats, counts = counts(texts), files = files), legacy = true)
    }

    /** Deletes old automatic snapshots beyond [keep], and beyond [shared] of those before something shared; manual ones always stay. Returns how many went. */
    @Synchronized fun prune(root: File, keep: Int = KEEP_AUTOMATIC, shared: Int = KEEP_SHARED): Int {
        val (before, others) = list(root).filter { it.manifest.automatic && !it.legacy }.partition { it.manifest.reason in SHARED }
        val old = others.drop(keep) + before.drop(shared)
        old.forEach { delete(it) }
        return old.size
    }

    /** Deletes [s], and with it the pictures in the automatic snapshots' store that no snapshot names any more. */
    @Synchronized fun delete(s: BackupSnapshot): Boolean =
        if (s.legacy) listOf("library.json", "settings.json").map { File(s.dir, it).delete() }.any { it }
        else s.dir.deleteRecursively().also { s.dir.parentFile?.let(::sweepPictures) }

    /**
     * Restores [categories] from [s] into [filesDir]. Each category stands alone: its files are read and checked
     * first ([check] throws for a file its store can't read), then written, then [reload] makes its stores read
     * them again. A failure in one category leaves the others to go ahead.
     */
    fun restore(
        s: BackupSnapshot,
        filesDir: File,
        categories: Set<BackupCategory>,
        check: (file: String, text: String) -> Unit = { _, _ -> },
        reload: (BackupCategory) -> Unit = {},
    ): RestoreResult {
        // Parts of a file stay as they are on the device, and [reload] reads files this never touched: whatever the stores
        // still hold has to be in them first, or it is gone.
        if (!SafeSave.settled()) return RestoreResult(categories.associateWith { RestoreOutcome.Failed(words(R.string.library_save_not_written, "your changes can't be saved right now")) })
        val out = LinkedHashMap<BackupCategory, RestoreOutcome>()
        var picturesMissing = 0
        var setupsUnread = 0
        for (cat in BackupCategory.entries.filter { it in categories }) {
            out[cat] = runCatching {
                val present = parts.getValue(cat).filter { File(s.dir, it.file).isFile }
                if (present.isEmpty()) return@runCatching RestoreOutcome.NotInBackup
                var unread = 0
                val texts = present.map { p ->
                    val from = File(s.dir, p.file)
                    if (from.length() > (largest[p.file] ?: Long.MAX_VALUE)) throw IllegalStateException(words(R.string.data_backup_cant_read, "couldn't read ${p.file}", p.file))
                    val text = from.readText()
                    val merged = merge(p, text, File(filesDir, p.file)) { unread += it }
                    runCatching { check(p.file, merged) }.getOrElse { throw IllegalStateException(words(R.string.data_backup_cant_read, "couldn't read ${p.file}", p.file)) }
                    p.file to merged
                }
                filesDir.mkdirs()
                // The player's own setups that can't be read are kept first, or nothing is put back.
                if (texts.any { it.first == SetupStore.FILE }) runCatching { SetupRules.keepUnread(File(filesDir, SetupStore.FILE)) }.getOrElse { error(words(R.string.data_backup_cant_write, "Couldn't write ${SetupStore.FILE}", SetupStore.FILE)) }
                // The bottom screen's pictures before its files: if they can't be written, the look is not restored
                // and says so, and no setup is left pointing at a picture that is not there.
                if (cat == BackupCategory.Look) picturesMissing = putPicturesCounted(s, File(filesDir, BOTTOM_PICTURES_HOME)).second
                texts.forEach { (file, text) -> File(filesDir, file).let { f -> SafeSave.instead(f) { atomicWrite(f, text) } } }
                reload(cat)
                setupsUnread += unread
                RestoreOutcome.Restored
            }.getOrElse { RestoreOutcome.Failed(it.message?.takeIf { m -> m.isNotBlank() } ?: words(R.string.data_backup_cant_restore, "couldn't restore")) }
        }
        return RestoreResult(out, picturesMissing, setupsUnread)
    }

    /** The text to put in place for [p]: the snapshot's, with the device's keys kept and private mode left on. Saved setups join those on the device; [unread] hears how many of them can't be read. */
    private fun merge(p: Part, text: String, current: File, unread: (Int) -> Unit): String {
        if (p.file == SetupStore.FILE) {
            val theirs = runCatching { SetupRules.read(text) }.getOrElse { throw IllegalStateException(words(R.string.data_backup_cant_read, "couldn't read ${p.file}", p.file)) }
            val mine = if (current.isFile) SetupRules.decode(current.readText()) else emptyList()
            unread(theirs.unread)
            return SetupRules.encode(SetupRules.join(mine, theirs.setups))
        }
        val backup = runCatching { json.parseToJsonElement(text) }.getOrElse { throw IllegalStateException(words(R.string.data_backup_cant_read, "couldn't read ${p.file}", p.file)) }
        val keys = secrets[p.file]
        val guard = p.file == "home.json"
        if (p.fields == null && keys == null && !guard) return text
        val now = runCatching { json.parseToJsonElement(current.readText()).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        val from = backup as? JsonObject ?: throw IllegalStateException(words(R.string.data_backup_cant_read, "couldn't read ${p.file}", p.file))
        val result = LinkedHashMap<String, JsonElement>()
        if (p.fields != null) {
            // Only these fields come from the snapshot; a field it doesn't have was at its default then.
            result.putAll(now.filterKeys { it !in p.fields })
            p.fields.forEach { f -> from[f]?.let { result[f] = it } }
        } else {
            result.putAll(from)
        }
        keys?.forEach { k -> if (k !in from) now[k]?.let { result[k] = it } }
        if (guard && (now["privateMode"] as? JsonPrimitive)?.booleanOrNull == true) result["privateMode"] = JsonPrimitive(true)
        return json.encodeToString(JsonObject(result))
    }

    fun atomicWrite(file: File, text: String) {
        val tmp = File(file.path + ".bak-tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            tmp.delete()
            error(words(R.string.data_backup_cant_write, "Couldn't write ${file.name}", file.name))
        }
    }

    // ---- Words ----

    /** "1,204 games · 38 tiles · 6 folders · 2 days ago". Zero counts are left out. */
    fun summary(m: BackupManifest, now: Long = System.currentTimeMillis()): String {
        val c = m.counts
        return listOfNotNull(
            count(c.games, R.plurals.data_backup_count_games, "game"), count(c.tiles, R.plurals.data_backup_count_tiles, "tile"),
            count(c.folders, R.plurals.data_backup_count_folders, "folder"), count(c.widgets, R.plurals.data_backup_count_widgets, "widget"), ago(m.created, now),
        ).joinToString(" · ")
    }

    private fun count(n: Int, @androidx.annotation.PluralsRes id: Int, word: String): String? = if (n <= 0) null else
        "%,d".format(Lang.locale, n).let { num -> words(id, n, "$num ${if (n == 1) word else word + "s"}", num) }

    /** "just now", "5 minutes ago", "3 hours ago", "yesterday", "2 days ago", then the date. */
    fun ago(then: Long, now: Long): String {
        if (Tx.ready) return Dates.relative(then, now, days = 30, date = DateKind.Date)
        // Before Tandem's language is loaded (the tests): English.
        val a = Ago.of(then, now, days = 30)
        return when (a.unit) {
            Ago.Unit.JustNow -> "just now" // tx-ok: English before the language is loaded
            Ago.Unit.Minutes -> if (a.n == 1) "a minute ago" else "${a.n} minutes ago" // tx-ok: English before the language is loaded
            Ago.Unit.Hours -> if (a.n == 1) "an hour ago" else "${a.n} hours ago" // tx-ok: English before the language is loaded
            Ago.Unit.Yesterday -> "yesterday" // tx-ok: English before the language is loaded
            Ago.Unit.Days -> "${a.n} days ago" // tx-ok: English before the language is loaded
            Ago.Unit.Date -> SimpleDateFormat("d MMM yyyy", Lang.locale).format(Date(then))
        }
    }

    /** "24 Oct 2026, 14:03", in the chosen calendar. */
    fun date(m: BackupManifest): String = Dates.text(m.created, BackupDate)

    private val BackupDate = DateKind(null, YearShown.Always, time = true) { SimpleDateFormat("d MMM yyyy, HH:mm", Lang.locale).format(Date(it.toInstant().toEpochMilli())) }
}

/**
 * Backups for the app: the stores' current state as files, the snapshot folder, automatic snapshots before big
 * changes, and reloading the stores after a restore. Nothing here logs game titles.
 */
object Backups {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = Executors.newSingleThreadExecutor { r ->
        Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "tandem-backup")
    }

    val root: File get() = File(io.github.zahakj.tandem.Library.romsDir, "tandem/backup")

    /**
     * The stores' state right now, encoded later (on a background thread): the values are taken here, so a change
     * made right after this call isn't in the snapshot.
     */
    fun capture(ctx: Context): Map<String, () -> String?> {
        initAll(ctx)
        val meta = Store.meta
        val settings = Store.allSettings
        val home = HomeStore.settings
        val sessions = HomeStore.sessions
        val ra = HomeStore.ra
        val steam = SteamStore.account
        val widgets = WidgetStore.config
        val grid = IconGridStore.config
        val systems = SystemPrefs.data
        val controllers = ControllerStore.settings
        val extras = ExtrasStore.saved
        val notes = ExtrasStore.notes
        val scrape = ScrapeConfig.settings
        val appPrefs = AppPrefs.data
        val week = WeekStore.state
        val playNext = PlayNextStore.state
        val tools = ToolsStore.saved
        val plaza = PlazaStore.data
        val own = OwnStore.data
        val archive = ArchiveStore.data
        val music = MusicStore.prefs
        val setups = SetupStore.setups
        val monitor = io.github.zahakj.tandem.monitor.MonitorPrefs.saved(ctx)
        val bottom = File(ctx.filesDir, BackupFiles.BOTTOM).takeIf { it.isFile && it.length() < 1 shl 20 }?.let { runCatching { it.readText() }.getOrNull() }
        val things = io.github.zahakj.tandem.bottom.BottomStore.bundle()
        return mapOf(
            "library.json" to { json.encodeToString(meta) },
            BackupFiles.BOTTOM to { bottom },
            BackupFiles.BOTTOM_THINGS to { things },
            "settings.json" to { json.encodeToString(settings) },
            "home.json" to { json.encodeToString(home) },
            "sessions.json" to { json.encodeToString(sessions) },
            "achievements.json" to { json.encodeToString(ra) },
            "steam.json" to { json.encodeToString(steam) },
            "widgets.json" to { json.encodeToString(widgets) },
            "icon-grid.json" to { json.encodeToString(grid) },
            "systems.json" to { json.encodeToString(systems) },
            "controllers.json" to { json.encodeToString(controllers) },
            "extras.json" to { json.encodeToString(extras) },
            "journal.json" to { json.encodeToString(notes) },
            "scraping.json" to { json.encodeToString(scrape) },
            BackupFiles.APP_PREFS to { AppPrefs.encode(appPrefs) },
            WeekStore.FILE to { WeekStore.encode(week) },
            PlayNextStore.FILE to { PlayNextStore.encode(playNext) },
            ToolsStore.FILE to { ToolsJson.encode(tools) },
            PlazaStore.FILE to { PlazaStore.encode(plaza) },
            OwnStore.FILE to { OwnStore.encode(own) },
            ArchiveStore.FILE to { ArchiveStore.encode(archive) },
            MusicStore.FILE to { MusicStore.encode(music) },
            BackupFiles.MONITOR to { monitor?.let { io.github.zahakj.tandem.monitor.MonitorBackup.write(it, io.github.zahakj.tandem.monitor.MonitorDevice.name) } },
            SetupStore.FILE to { setups.takeIf { it.isNotEmpty() }?.let { SetupRules.encode(it.takeLast(SetupRules.MOST)) } },
        )
    }

    private fun initAll(ctx: Context) {
        Store.init(ctx); HomeStore.init(ctx); WidgetStore.init(ctx); IconGridStore.init(ctx); SystemPrefs.init(ctx)
        ControllerStore.init(ctx); ExtrasStore.init(ctx); ScrapeConfig.init(ctx); AppPrefs.init(ctx); SteamStore.init(ctx); WeekStore.init(ctx); PlayNextStore.init(ctx); ToolsStore.init(ctx); PlazaStore.init(ctx); OwnStore.init(ctx); ArchiveStore.init(ctx); MusicStore.init(ctx); SetupStore.init(ctx)
    }

    fun appVersion(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()

    /** A manual snapshot; blocking, so call it off the main thread with a [capture] taken before. */
    fun backUp(ctx: Context, sources: Map<String, () -> String?>, categories: Set<BackupCategory>, withKeys: Boolean): BackupSnapshot =
        BackupFiles.write(root, sources, categories, automatic = false, app = appVersion(ctx), withKeys = withKeys, pictures = File(ctx.applicationContext.filesDir, BackupFiles.BOTTOM_PICTURES_HOME))

    /** Blocking automatic snapshot of everything, then old automatic ones are pruned. Null when it couldn't be written. */
    fun autoNow(ctx: Context, sources: Map<String, () -> String?>, reason: String): BackupSnapshot? = runCatching {
        BackupFiles.write(
            root, sources, BackupCategory.entries.toSet(), automatic = true, reason = reason, app = appVersion(ctx),
            pictures = File(ctx.applicationContext.filesDir, BackupFiles.BOTTOM_PICTURES_HOME),
            // With a game's session open no picture is written: the game keeps the disk to itself.
            quiet = runCatching { io.github.zahakj.tandem.Sessions.openKey(ctx) != null }.getOrDefault(false),
        )
            .also { BackupFiles.prune(root) }
    }.onFailure { android.util.Log.w("Tandem", "Automatic backup failed: ${it.javaClass.simpleName}") }.getOrNull()

    /** An automatic snapshot before a big change ("Quick look"): the state is taken now, the files written in the background. */
    fun auto(ctx: Context, reason: String, saving: Boolean = false) {
        // In a draft nothing is on disk yet: a snapshot now would only push a real one out. [saving]: the draft is
        // being saved, and what it replaces is what the caller has put in memory for this call.
        if (Draft.on && !saving) return
        val app = ctx.applicationContext
        val sources = runCatching { capture(app) }.getOrNull() ?: return
        writer.execute { autoNow(app, sources, reason) }
    }

    /** [auto] waited for: false when there is no snapshot to go back to, and whatever was to change must not. */
    suspend fun before(ctx: Context, reason: String): Boolean {
        if (Draft.on) return true
        val app = ctx.applicationContext
        val sources = runCatching { capture(app) }.getOrNull() ?: return false
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { writer.submit<BackupSnapshot?> { autoNow(app, sources, reason) }.get() != null }
    }

    /** Blocking: the snapshots, newest first. */
    fun list(): List<BackupSnapshot> = runCatching { BackupFiles.guard(root); BackupFiles.list(root) }.getOrDefault(emptyList())

    /** Blocking: puts [categories] of [s] back, each on its own, and has the stores read their files again. */
    fun restore(ctx: Context, s: BackupSnapshot, categories: Set<BackupCategory>): RestoreResult {
        initAll(ctx)
        // One left behind by a Tandem that was stopped in the middle is not this backup's.
        val monitor = File(ctx.applicationContext.filesDir, BackupFiles.MONITOR).also { it.delete() }
        val done = BackupFiles.restore(s, ctx.applicationContext.filesDir, categories, ::check) { cat ->
            when (cat) {
                BackupCategory.Games -> { Store.reload(); HomeStore.reload(); ExtrasStore.reload(); SteamStore.reload(); WeekStore.reload(); PlayNextStore.reload(); PlazaStore.reload(); OwnStore.reload(); ArchiveStore.restored(); MusicStore.reload() }
                BackupCategory.Look -> { Store.reload(); ExtrasStore.reload(); ToolsStore.reload(); SetupStore.reload(); io.github.zahakj.tandem.bottom.BottomStore.restored(File(ctx.applicationContext.filesDir, BackupFiles.BOTTOM_THINGS)) }
                BackupCategory.Layout -> { IconGridStore.reload(); HomeStore.reload(); WidgetStore.reload() }
                BackupCategory.Systems -> { SystemPrefs.reload(); AppPrefs.reload(); ControllerStore.reload(); ScrapeConfig.reload()
                    if (!io.github.zahakj.tandem.monitor.MonitorLink.restored(ctx, monitor)) error(words(R.string.data_backup_cant_write, "Couldn't write ${BackupFiles.MONITOR}", BackupFiles.MONITOR)) }
            }
        }
        // A backup from before your list had a file of its own has it with the widgets.
        PlayNextStore.adopt()
        // And one from before each of Tandem's own apps had one place may have them twice.
        io.github.zahakj.tandem.ui.OwnApps.tidy(ctx)
        return done
    }

    /** Throws when a store couldn't read [text] (it would quietly start over with defaults). */
    private fun check(file: String, text: String) {
        when (file) {
            "library.json" -> json.decodeFromString<Map<String, GameMeta>>(text)
            "settings.json" -> json.decodeFromString<Settings>(text)
            "home.json" -> json.decodeFromString<HomeSettings>(text)
            "sessions.json" -> json.decodeFromString<List<PlaySession>>(text)
            "achievements.json" -> json.decodeFromString<RaAccount>(text)
            "steam.json" -> json.decodeFromString<SteamAccount>(text)
            "widgets.json" -> json.decodeFromString<WidgetConfig>(text)
            "icon-grid.json" -> GridJson.decode(text)
            "systems.json" -> json.decodeFromString<SystemsData>(text)
            "controllers.json" -> json.decodeFromString<ControllerSettings>(text)
            "extras.json" -> json.decodeFromString<ExtrasSettings>(text)
            "journal.json" -> json.decodeFromString<JournalNotes>(text)
            "scraping.json" -> Json { ignoreUnknownKeys = true; coerceInputValues = true }.decodeFromString<ScrapeSettings>(text)
            BackupFiles.APP_PREFS -> json.decodeFromString<AppsData>(text)
            WeekStore.FILE -> WeekStore.decode(text)
            PlayNextStore.FILE -> PlayNextStore.decode(text)
            ToolsStore.FILE -> requireNotNull(ToolsJson.decode(text))
            PlazaStore.FILE -> PlazaStore.decode(text)
            OwnStore.FILE -> OwnStore.decode(text)
            ArchiveStore.FILE -> json.decodeFromString<ArchiveData>(text)
            MusicStore.FILE -> json.decodeFromString<MusicPrefs>(text)
            BackupFiles.MONITOR -> io.github.zahakj.tandem.monitor.MonitorBackup.read(text)
            else -> json.parseToJsonElement(text)
        }
    }
}

/**
 * Text in Tandem's language; [english] (the same words) where there are no resources, as in BackupTest, which
 * checks the file work here without Android.
 */
/** The names of [cats] as a list in the language (English commas before Tx is loaded, as [words]). */
private fun names(cats: List<BackupCategory>): String =
    if (Tx.ready) Tx.list(cats) { it.label } else cats.joinToString(", ") { it.label }

private fun words(@androidx.annotation.StringRes id: Int, english: String, vararg args: Any): String =
    if (Tx.ready) Tx.s(id, *args) else english

/** A count's words, the same way. */
private fun words(@androidx.annotation.PluralsRes id: Int, n: Int, english: String, vararg args: Any): String =
    if (Tx.ready) Tx.p(id, n, *args) else english
