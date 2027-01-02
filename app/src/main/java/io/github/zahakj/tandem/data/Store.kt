package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.PerfProfile
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.bottom.BottomStore
import java.io.File
import java.util.concurrent.Executors
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream

/** Everything Tandem knows about one game beyond its file. Art paths are absolute file paths. */
@Serializable
data class GameMeta(
    val title: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val developer: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val players: String? = null,
    /** 0..1 */
    val rating: Float? = null,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    /** Emulator component to use instead of the system's default. */
    val emulator: String? = null,
    /**
     * An `am start` line of the user's that starts this game instead of its emulator (CustomLaunch.kt): read, never
     * run in a shell. Null plays in the emulator.
     */
    val launch: String? = null,
    /** Screen to start on: "top", "bottom", or null for the system's choice. */
    val screen: String? = null,
    /** The bottom screen while this game plays: "art", "tandem", "off", or null for the system's choice (GameCompanion). */
    val companion: String? = null,
    val box: String? = null,
    val hero: String? = null,
    val logo: String? = null,
    val screenshot: String? = null,
    /** Title-screen picture (scraped into downloaded_media/<system>/screenshot_title). */
    val titleScreen: String? = null,
    /** Short video clip (downloaded_media/<system>/videos), for the bottom screen. */
    val video: String? = null,
    /** How long the game takes, from HowLongToBeat or IGDB. */
    val timeToBeat: TimeToBeat? = null,
    /** Fields the user set by hand (see [MetaField]); scraping never overwrites these. */
    val lockedFields: Set<String> = emptySet(),
    val playCount: Int = 0,
    val playSeconds: Long = 0,
    val lastPlayed: Long = 0,
    val firstSeen: Long = 0,
    /** An Android app started on the other screen with this game (a guide, a map, a music player); see CompanionApps. */
    val companionApp: String? = null,
    /** Close [companionApp] when Tandem is back from the game (true), or leave it running. */
    val companionAppClose: Boolean = true,
    /** RetroAchievements game id chosen by hand: null finds it automatically, 0 means no achievements. */
    val raId: Int? = null,
    /** This game's logo size and place over its art; null is Tandem's own. */
    val logoFit: LogoFit? = null,
    /**
     * The public https address [box] was downloaded from, for the Discord status. Only credential-free addresses
     * ([CoverUrl.safe]); null when unknown or when the box came from the device or ScreenScraper.
     */
    val coverUrl: String? = null,
    /** Backlog, playing, finished… ([GameStatus] ids); null: none. */
    val status: String? = null,
    /** When [status] was set. */
    val statusAt: Long = 0,
    /** When the game was first finished or completed; kept when it is played again. */
    val finishedAt: Long = 0,
    /** This game's own performance profile on an AYN device (Performance.kt); null fields, or null, use the default. */
    val perf: PerfProfile? = null,
    /** A manual or guide chosen by hand (Manuals.kt): a file path. Null reads the one found by name in ROMs/manuals. */
    val manual: String? = null,
    /**
     * The picture pinned behind the game on the top screen, and on the bottom screen (the game's edit screen, Art ›
     * Screen backgrounds): a file path. Null is Auto (ArtPick chooses); a pin that has gone missing is Auto again.
     */
    val topArt: String? = null,
    val bottomArt: String? = null,
    /**
     * Which part of a picture shows on the top screen, and on the bottom one (ArtFrame.kt), by the picture's path, so
     * each keeps its own when another is chosen. A picture not here is cropped by Tandem.
     */
    val topFrames: Map<String, ArtFrame>? = null,
    val bottomFrames: Map<String, ArtFrame>? = null,
)

/** The averages of [source], in seconds; 0 when nobody has logged that one yet. [by]: a [ScrapeSource]'s name; "" is HowLongToBeat, which alone gave times once. */
@Serializable
data class TimeToBeat(val main: Int = 0, val extra: Int = 0, val complete: Int = 0, val by: String = "") {
    val source: String get() = (ScrapeSource.entries.firstOrNull { it.name == by } ?: ScrapeSource.Hltb).label
    val any: Boolean get() = main > 0 || extra > 0 || complete > 0

    companion object {
        /** "12 h", "12½ h", "45 min". */
        fun hours(seconds: Int): String {
            if (seconds < 3600) return Tx.s(R.string.data_time_minutes, maxOf(1, seconds / 60))
            val halves = Math.round(seconds / 1800.0).toInt()
            return Tx.s(R.string.data_time_hours, "${halves / 2}${if (halves % 2 == 1) "½" else ""}")
        }
    }
}

enum class SortOrder(@androidx.annotation.StringRes private val labelRes: Int) {
    Name(R.string.data_sort_name), Recent(R.string.data_sort_recent), MostPlayed(R.string.data_sort_most),
    Year(R.string.data_sort_year), Rating(R.string.data_sort_rating), Added(R.string.data_sort_added),
    /** By system, then by name: for lists that mix systems (collections); one system's list reads as by name. */
    System(R.string.data_sort_system),
    /** The player's own rating (OwnStore), the best first; [Rating] is the downloaded one. */
    MyRating(R.string.data_sort_my_rating),
    /** The shortest first; by how near its end a game is. A game nothing is known of comes last. */
    Length(R.string.length_sort), Progress(R.string.length_sort_progress);

    val label: String get() = Tx.s(labelRes)
}

@Serializable
data class Settings(
    val sort: SortOrder = SortOrder.Name,
    /** Sorting by name skips a leading "The", "A"… (SortKeys). */
    val ignoreArticles: Boolean = true,
    /** Favourites first in every list sorted by [sort], as it was when the list opened. */
    val favoritesFirst: Boolean = false,
    val showHidden: Boolean = false,
    val showTitles: Boolean = false,
    /** Covers shown whole, shrunk to the card with their own proportion, instead of cropped to fill it. */
    val keepCoverRatio: Boolean = false,
    val autoImportDone: Boolean = false,
    /** Bottom screen while browsing: "details", "art" (animated art only), "both" (art with info on top) or "clock". */
    val bottomMode: String = "details",
    val reduceMotion: Boolean = false,
    /** The first-run welcome (layout, Cocoon things, resume, Home screen) has been shown. */
    val welcomeDone: Boolean = false,
    /** The step the first setup stands at (Setup.Step), where it goes on after Tandem was closed. Null once it was gone through; with [welcomeDone], it was put off. */
    val setupAt: String? = null,
    /** The emulators chosen in it so far, by system, for the same. */
    val setupPicks: Map<String, String> = emptyMap(),
    /** "Import my Cocoon setup" ran once (by itself on the first start that found a Cocoon backup, or by hand). */
    val cocoonSetupDone: Boolean = false,
    /** Themes, layout, wallpapers, prompts and sound; see Look.kt. */
    val look: Look = Look(),
    /**
     * This setup knows Cloud as the built-in music of whoever never chose one: it began with it, or was given the
     * music it played before by name (Store.keepSoundtrack). False only in settings written by an older Tandem.
     */
    val calmDefault: Boolean = false,
    /** Folders and whole systems hidden like hidden games (see HiddenFolders.kt). */
    val hiddenFolders: List<HiddenFolder> = emptyList(),
    /** Battery saver is on: what it changed, to put back when it goes off (BatterySaver in QuickPanel.kt). */
    val batterySaver: BatteryBefore? = null,
    /** Notice games copied in (or an SD card put back) while Tandem is on screen, without a rescan (FolderWatch.kt). */
    val watchFolders: Boolean = true,
    /** Games with no art show the picture in their own file (inside/GamePictures.kt). */
    val gamePictures: Boolean = true,
    /** Look for a new Tandem on GitHub every few hours while Tandem is open (Updates.kt); only in builds with the updater (BuildConfig.SELF_UPDATE). */
    val checkUpdates: Boolean = true,
    /** The newest What's new deck seen ("0.9.0"; ui/whatsnew/WhatsNew.kt); null before the first. */
    val whatsNewSeen: String? = null,
    /** Show What's new by itself on the first start of a new version (Settings › Play & system › Show what's new). */
    val whatsNew: Boolean = true,
    /** Showcase was offered to someone whose one row of icons is still Classic (OneRowOffer.kt), and they answered. */
    val rowOffered: Boolean = false,
    /** A Shizuku user was told that the handheld has device access of its own (ui/AccessWins.kt), or answered setup where it has. */
    val accessTold: Boolean = false,
    /** How the quick panel's Wi-Fi list is sorted and filtered (RadioLists.kt), as last chosen in it. */
    val wifiList: io.github.zahakj.tandem.RadioListPrefs = io.github.zahakj.tandem.RadioListPrefs(),
    /** The same for the Bluetooth list. */
    val btList: io.github.zahakj.tandem.RadioListPrefs = io.github.zahakj.tandem.RadioListPrefs(),
)

/** The settings Battery saver changes, as they were before it went on. */
@Serializable
data class BatteryBefore(
    val reduceMotion: Boolean,
    val videoSnaps: Boolean,
    val kenBurns: Boolean,
    val music: Boolean,
    val motion: String?,
)

/**
 * A ROM folder, or a whole system ([folder] null), kept out of sight like a hidden game. [paths] are where its games
 * live, relative to the ROMs folder ("snes/RPG") or absolute for folders outside it: everything under them is
 * hidden, at any depth, including games copied in later. [known] are a few of its games' keys, which stay the same
 * when the folder is renamed, so a renamed folder can be found again. Only paths and keys: never titles or art.
 */
@Serializable
data class HiddenFolder(
    val system: String,
    val folder: String? = null,
    val paths: List<String> = emptyList(),
    val known: List<String> = emptyList(),
)

/**
 * Tandem's own data, as plain JSON in the app's files folder. Keys are "<system>/<file name>", so moving a game
 * between subfolders keeps its details.
 */
object Store {
    internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    // Below the UI threads: encoding a big library is never worth a dropped frame.
    private val writer = SafeSave.writer(Executors.newSingleThreadExecutor { r ->
        Thread({ runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }; r.run() }, "tandem-store")
    })
    /** Where it is kept; null until it has been read, and then nothing is written. */
    @Volatile private var metaFile: File? = null
    @Volatile private var settingsFile: File? = null
    /** Changes asked for before that, with nothing to read from yet: made again on what is read. */
    private val early = ArrayList<() -> Unit>()

    // Compose state, so any screen showing a game's details updates as soon as they change.
    // Whoever reads the whole of it is told of any change to any game: one game's details are read through [get].
    var meta by mutableStateOf<Map<String, GameMeta>>(emptyMap())
        private set

    /**
     * A count for each game's own details ([get]), so a card is told when its game changes and not when any does. Games
     * share them by the hash of their key: with two on the same one, a card is redrawn once for nothing, that is all.
     */
    private val heard = Array(2048) { mutableIntStateOf(0) }
    private val stamps = java.util.concurrent.atomic.AtomicInteger()
    /** [meta] for [get], which is told by [heard] and must not listen to the whole. Set before either says anything. */
    @Volatile private var known: Map<String, GameMeta> = emptyMap()

    /** Puts [m] in the place of [meta], and tells those who read one of [keys] (null: whatever is different). */
    private fun put(m: Map<String, GameMeta>, keys: Collection<String>?) {
        val was = known
        known = m
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
            for (k in keys ?: (was.keys + m.keys)) if (was[k] != m[k]) heard[slot(k)].intValue = stamps.incrementAndGet()
            meta = m
        }
    }

    private fun slot(key: String): Int { val h = key.hashCode(); return (h xor (h ushr 16)) and (heard.size - 1) }

    /**
     * The settings as one value. Reading it (or its look) in a composable redraws that composable for any change to
     * any setting: read fields through [settings] instead, and use this to copy or keep the whole of them.
     */
    var allSettings by mutableStateOf(Settings())
        private set

    /** The settings field by field (LiveSettings.kt): a reader is told only when a field it read changes. */
    val settings = LiveSettings { allSettings }

    fun init(ctx: Context) = initIn(ctx.filesDir)

    /** What is kept has been read: before that, [settings] says only the defaults. */
    val isRead: Boolean get() = settingsFile != null

    /** [init] with the files folder itself (tests). */
    @Synchronized internal fun initIn(dir: File) {
        if (metaFile != null) return
        val meta = File(dir, "library.json")
        val settings = File(dir, "settings.json")
        read(meta, settings)
        // Only now: whoever finds a file here finds what was in it as well.
        metaFile = meta
        settingsFile = settings
        BottomStore.init(dir)
        early.toList().also { early.clear() }.forEach { it() }
    }

    /**
     * Makes a change in memory, on what is kept: read first if nothing has. False: there is nowhere to read from yet, so
     * it is not to be written, and [again] makes it once there is. Both in one step, so it is never made twice.
     */
    private fun made(again: () -> Unit, make: () -> Unit): Boolean {
        Stores.app?.let(::init)
        return synchronized(this) { make(); (metaFile != null).also { if (!it) early += again } }
    }

    /** Reads library.json and settings.json again (after a restore). Blocking. */
    fun reload() { read(metaFile ?: return, settingsFile ?: return) }

    private fun read(metaFile: File, settingsFile: File) {
        val loaded = SafeJson.load<Map<String, GameMeta>>(metaFile, json)
        owed = !loaded.kept; held = false
        val m = loaded.value ?: emptyMap()
        val (s, back) = readSettings(settingsFile)
        synchronized(this) { put(m, null); allSettings = s }
        if (back) writer.execute { save(settingsFile) { write(it, s) } }
    }

    /**
     * The settings in [file], and whether they should be written back now: what an update made explicit
     * ([keepSoundtrack]) is written down at once, and so is a first start's beginning, so neither depends on a
     * setting being changed before Tandem is closed. A file that couldn't be read is left as it is.
     */
    internal fun readSettings(file: File): Pair<Settings, Boolean> {
        val loaded = SafeJson.load<Settings>(file, json)
        val before = loaded.value ?: fallbackSettings(file.parentFile, loaded.outcome)
        val s = keepSoundtrack(before)
        val first = loaded.value == null && before.calmDefault
        return s to (first || loaded.value != null && s != before)
    }

    /** Files only a Tandem that has run before has: any of them means this isn't a first start. */
    private val dataFiles = listOf("settings.json", "library.json", "icon-grid.json", "home.json", "widgets.json", "sessions.json", "systems.json")

    /**
     * The settings when settings.json can't be used: the defaults, but a Tandem that has run before (the file is there
     * but unreadable, or other data of Tandem's is) never starts over. No welcome, no first import over the library's
     * details, no Cocoon import over the home.
     */
    internal fun fallbackSettings(dir: File?, outcome: SafeJson.Outcome): Settings {
        val ranBefore = outcome == SafeJson.Outcome.Broken || dir != null && dataFiles.any { File(dir, it).isFile }
        // A first start gets the one-row view Showcase; a Tandem from before it keeps its row as it was (null, Classic).
        // A first start also begins with Cloud; a Tandem from before it is given its old music in keepSoundtrack.
        return if (!ranBefore) Settings(look = Look(oneRow = OneRow.SHOWCASE, tileArt = "named", capturePile = true, wrapNew = true), calmDefault = true)
        else Settings(autoImportDone = true, welcomeDone = true, cocoonSetupDone = true)
    }

    /**
     * Whoever had Tandem before Cloud became the default goes on hearing what they heard. Settings written by such a
     * Tandem ([Settings.calmDefault] is not in them) that name Plaza or Terrace keep it; ones that never chose,
     * or name a soundtrack gone longer ago (Calm, Meadow Tales), played Plaza, and now say so. This happens once.
     *
     * One that was taken out later is given the one in its place, still as picked (Tracks.now), whenever it is read.
     *
     * After that, and in a new setup, no soundtrack means the default, Cloud, and an id Tandem doesn't know is
     * forgotten (with that it was picked).
     */
    internal fun keepSoundtrack(s: Settings): Settings {
        val tracks = io.github.zahakj.tandem.audio.Tracks
        val id = tracks.now(s.look.soundtrack)
        return when {
            id != s.look.soundtrack -> s.copy(calmDefault = true, look = s.look.copy(soundtrack = id))
            !s.calmDefault -> s.copy(calmDefault = true, look = if (id in tracks.ids) s.look else s.look.copy(soundtrack = tracks.BEFORE_AIR, soundtrackPicked = false))
            id == null || id in tracks.ids -> s
            else -> s.copy(look = s.look.copy(soundtrack = null, soundtrackPicked = false))
        }
    }

    /** Shared "nothing known" value, so looking up a game without details doesn't allocate. */
    private val NoMeta = GameMeta()

    /** What is known of one game. A composable that reads it is redrawn when this game changes, and for no other. */
    fun get(key: String): GameMeta { heard[slot(key)].intValue; return known[key] ?: NoMeta }

    fun update(key: String, change: (GameMeta) -> GameMeta) {
        val may = made({ update(key, change) }) { put(known + (key to change(known[key] ?: GameMeta())), listOf(key)) }
        if (may) saveMeta()
    }

    /** Forgets everything about one game (it was deleted). */
    fun remove(key: String) {
        var had = false
        val may = made({ remove(key) }) { had = key in known; if (had) put(known - key, listOf(key)) }
        if (may && had) saveMeta()
    }

    fun updateAll(changes: Map<String, (GameMeta) -> GameMeta>) {
        if (changes.isEmpty()) return
        val may = made({ updateAll(changes) }) { put(known.toMutableMap().also { m -> changes.forEach { (k, f) -> m[k] = f(m[k] ?: GameMeta()) } }, changes.keys) }
        if (may) saveMeta()
    }

    fun updateSettings(change: (Settings) -> Settings) {
        val may = made({ updateSettings(change) }) { allSettings = change(allSettings) }
        // A draft of the look (Draft.kt) keeps it in memory until it is committed.
        if (Draft.on || !may) return
        val snapshot = allSettings
        val file = settingsFile ?: return
        writer.execute { save(file) { write(it, snapshot) } }
    }

    /**
     * Changes the settings on screen only, without saving them: a layout tried from Start (LayoutSwitch). The next
     * [updateSettings] saves whatever is on screen; to drop the try, call this again with the old values.
     */
    fun previewSettings(change: (Settings) -> Settings) {
        Stores.app?.let(::init)
        synchronized(this) { allSettings = change(allSettings) }
    }

    /** Waits for every write asked for so far (tests). */
    internal fun flush() { writer.submit {}.get() }

    private val forget = java.util.concurrent.atomic.AtomicBoolean(false)

    /** The player took games or their history away: the save this asks for also deletes the copy [keepFuller] may have kept. */
    internal fun forgetKept() { forget.set(true); if (metaFile != null) saveMeta() }

    private val metaQueued = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Writes the details in the background. Changes that come in while a write is already waiting share it (the
     * write takes the latest), so a burst of updates encodes the whole library once, not once per change.
     */
    private fun saveMeta() {
        if (!metaQueued.compareAndSet(false, true)) return
        writer.execute {
            metaQueued.set(false)
            val gone = forget.getAndSet(false)
            metaFile?.let { file -> save(file, keep = !gone) { write(it, meta) } }
        }
    }

    /** library.json couldn't be read, and couldn't be copied either: the next save moves it aside, never over it. */
    @Volatile private var owed = false

    /** Even that failed: the library isn't being saved, and the player is told once (see LibraryHeld). */
    var held by mutableStateOf(false)
        private set

    /** Said by whoever filled a file ([write]): [save] takes nothing else, so text made and never written doesn't compile. */
    internal class Filled(val file: File)

    private fun write(file: File, settings: Settings): Filled { file.writeText(json.encodeToString(settings)); return Filled(file) }

    /**
     * The details of the whole library into [file], piece by piece: as one text, a library of 17,000 games asked for some
     * 200 MB of memory for a file of 20, every few seconds of a scrape.
     */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    internal fun write(file: File, meta: Map<String, GameMeta>): Filled {
        file.outputStream().buffered(64 * 1024).use { json.encodeToStream(meta, it) }
        return Filled(file)
    }

    /**
     * The floor under all of it: a well-filled library.json about to become nearly empty is kept beside itself for a month.
     * Not when the player did it ([forgetKept]): then no copy of what they took away stays anywhere.
     */
    private fun keepFuller(file: File, now: Long, keep: Boolean) {
        val kept = File(file.path + ".before")
        if (!keep) kept.delete()
        else if (file.length() > 16_384 && now < file.length() / 10) runCatching { file.copyTo(kept, overwrite = true).setLastModified(System.currentTimeMillis()) }
        else if (kept.isFile && System.currentTimeMillis() - kept.lastModified() > 30L * 24 * 3600_000) kept.delete()
    }

    /**
     * Has [write] fill [file] through a temporary file, so a half-written file never replaces a good one. A write that
     * fails (a full card: a scrape fills it with pictures) keeps the old file and the details in memory, and is tried
     * again ([SafeSave]).
     */
    private fun save(file: File, keep: Boolean = true, write: (File) -> Filled) {
        val library = file == metaFile
        val saved = SafeSave.keep(file, writer) {
            try {
                SafeSave.whole(file, ready = { tmp ->
                    if (library) keepFuller(file, tmp.length(), keep)
                    // Moved, not copied: that needs no room, and works on a file that can't be read at all.
                    if (library && owed) { check(SafeJson.setAside(file)) { "${file.name} can't be set aside" }; owed = false; held = false }
                }) { tmp -> check(write(tmp).file == tmp) }
            } catch (e: Throwable) { if (library && owed) held = true; throw e }
        }
        // A newer save may take this one's place before it went through: the copy still has to go.
        if (!saved && !keep) forget.set(true)
    }
}
