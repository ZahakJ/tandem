package io.github.zahakj.tandem

import io.github.zahakj.tandem.data.GameLength
import io.github.zahakj.tandem.data.HowFar
import android.os.Environment
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.data.ArtHome
import io.github.zahakj.tandem.data.ArtNames
import io.github.zahakj.tandem.data.CoverSource
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.Media
import io.github.zahakj.tandem.data.MediaKind
import io.github.zahakj.tandem.data.Packaging
import io.github.zahakj.tandem.data.EsDe
import io.github.zahakj.tandem.data.EsDeArt
import io.github.zahakj.tandem.data.EsDeKind
import io.github.zahakj.tandem.data.ScanCache
import io.github.zahakj.tandem.data.SortOrder
import io.github.zahakj.tandem.data.Store
import io.github.zahakj.tandem.data.SystemPrefs
import io.github.zahakj.tandem.inside.GamePictures
import java.io.File

/**
 * One game file. [group] is the subfolder it sits in (for example a genre), or null at the top level. [root] is the
 * game folder tree it was found in when that isn't the ROMs folder (LibraryRoots): its art is looked for there first.
 */
@androidx.compose.runtime.Immutable
data class Game(
    val platform: Platform,
    val file: File,
    val fileTitle: String,
    val group: String?,
    val root: File? = null,
    /** A game on several discs (Discs.kt): every disc in order, [file] being its playlist or disc 1. Empty for most games. */
    val discs: List<File> = emptyList(),
    /** A Switch game kept as a folder of unpacked files (base/exefs/main, GameFinder): only Peanuts Native plays it. */
    val unpacked: Boolean = false,
    /** A game kept as a Peanuts Native package (.nup, GameFinder): its title ID, from the folder Peanuts builds it in. */
    val titleId: String? = null,
    /** A game on the PC that isn't on this device (remote/): [file] is only its name there. Null for every game here. */
    val remote: io.github.zahakj.tandem.remote.RemoteGame? = null,
) {
    /** The name its art goes by: the file's without its extension, an unpacked game's whole folder name. */
    val stem: String get() = if (unpacked) file.name else file.nameWithoutExtension

    /** A game Peanuts Native keeps as its own package (.nup), with no dump beside it: only Peanuts plays it. */
    val nup: Boolean get() = NupFiles.isNup(file.name)

    /** Stable id for Tandem's data: survives moving the file between subfolders. */
    val key: String = "${platform.id}/${file.name}"

    val meta: GameMeta get() = Store.get(key).let { remote?.over(it) ?: it }
    val title: String get() = meta.title ?: fileTitle

    /** The player's own rating in half stars (1..10), or null (data/OwnStore.kt). */
    val myRating: Int? get() = io.github.zahakj.tandem.data.OwnStore.data.rating(key)
}

/**
 * Everything found for one system: its games, where their artwork is, and the [folders] found to be the system's in
 * every root (empty when its games were all found loose, among other systems').
 */
class PlatformLibrary(val platform: Platform, val games: List<Game>, val art: ArtIndex, val folders: List<File> = emptyList()) {
    /** This one's own number: what was worked out from another (before a scan) is told from it without holding on to that one. */
    val serial: Int = serials.incrementAndGet()

    private companion object { val serials = java.util.concurrent.atomic.AtomicInteger() }

    /** Subfolder names, in alphabetical order. */
    val groups: List<String> = games.mapNotNull { it.group }.distinct().sortedBy { it.lowercase() }

    fun gamesIn(group: String?): List<Game> = byGroup[group].orEmpty()

    /**
     * The games of each subfolder (null: the loose ones), in [games]' order, grouped once: opening a system asked for
     * each subfolder's games in turn, filtering every game of the system each time.
     */
    private val byGroup: Map<String?, List<Game>> by lazy { games.groupBy { it.group } }

    /**
     * The game's cover. For a system whose covers are tall retail cases (Switch and Switch 2,
     * [io.github.zahakj.tandem.data.Packaging.casesFirst]) a scan of the real box front comes before a square icon,
     * whether the icon was found in the art folders or picked as the box in its details (Cocoon's edits are icons);
     * a box picked from any other folder still wins. Not where the player asked for square covers.
     */
    fun box(game: Game): File? = ownBox(game) ?: if (ownWide(game) == null) GamePictures.cover(game) else null

    /** [box] without the picture out of the game's own file: what the player or a download gave it. */
    fun ownBox(game: Game): File? {
        val picked = FileChecks.file(game.meta.box)
        // A box the player chose in Edit game (the field locked) is theirs wherever it was saved, the icon folder included.
        val chosen = picked != null && io.github.zahakj.tandem.data.MediaKind.Box.field in game.meta.lockedFields
        if (!chosen && io.github.zahakj.tandem.data.CoverShape.forSystem(platform.id) != io.github.zahakj.tandem.data.CoverShape.Square && io.github.zahakj.tandem.data.Packaging.casesFirst(platform.id) && io.github.zahakj.tandem.data.Packaging.frontBeats(picked?.path)) {
            art.find(ArtIndex.Kind.Front, game)?.let { return it }
        }
        return picked ?: FileChecks.shown(game.meta.box) ?: art.find(ArtIndex.Kind.Box, game, game.meta.box) ?: platform.fallbackArt?.invoke(game) ?: game.remote?.let { io.github.zahakj.tandem.remote.PcCovers.of(it) }
            // The same game is on this device under another name: its cover is the one.
            ?: twin(game)?.let(::ownBox)
            ?: art.standIn(game)
    }
    /** The game on this device that [game], one on the PC, is a copy of. */
    private fun twin(game: Game): Game? = if (game.remote == null) null else io.github.zahakj.tandem.remote.PcGames.here(game)?.takeIf { it.key != game.key }

    /** The game's wide key art; the background in its own file only when it has neither that nor a screenshot. */
    fun hero(game: Game): File? = ownHero(game) ?: if (screenshot(game) == null) GamePictures.wide(game) else null

    /** [hero] without the picture out of the game's own file. */
    fun ownHero(game: Game): File? = FileChecks.shown(game.meta.hero) ?: art.find(ArtIndex.Kind.Hero, game, game.meta.hero) ?: game.remote?.let { io.github.zahakj.tandem.remote.PcCovers.of(it, MediaKind.Hero) } ?: twin(game)?.let(::ownHero)
    /**
     * The game's logo, only if it can float over art: scrapers sometimes save a title card (an opaque picture) as the
     * "logo", which would cover the hero and look doubled. Those are skipped and the title is shown as text instead.
     */
    fun logo(game: Game): File? = (FileChecks.shown(game.meta.logo) ?: art.find(ArtIndex.Kind.Logo, game, game.meta.logo))?.takeIf { FileChecks.isCutout(it) }
    fun screenshot(game: Game): File? = FileChecks.shown(game.meta.screenshot)

    private fun ownWide(game: Game): File? = ownHero(game) ?: screenshot(game)

    /** Whether the player or a download gave the game a picture to be shown by: its own file isn't looked into then. */
    fun hasOwnArt(game: Game): Boolean = ownBox(game) != null || ownWide(game) != null
    /** A scan of the game's real box front, and of its spine, when there is one (only the Shelf view uses them). */
    fun boxFront(game: Game): File? = art.find(ArtIndex.Kind.Front, game)
    fun boxSpine(game: Game): File? = art.find(ArtIndex.Kind.Spine, game)

    /**
     * Every picture that could fill a screen behind the game, with what kind it is: the details' own choices first,
     * then what is in the art folders, then the box art. [io.github.zahakj.tandem.ui.ArtPick] chooses among them.
     */
    fun backdrops(game: Game): List<Backdrop> {
        val m = game.meta
        val out = ArrayList<Backdrop>(6)
        fun add(f: File?, kind: Backdrop.Kind) { if (f != null && out.none { it.file == f }) out += Backdrop(f, kind) }
        add(FileChecks.shown(m.hero), Backdrop.Kind.Key)
        add(FileChecks.shown(m.titleScreen), Backdrop.Kind.Title)
        add(FileChecks.shown(m.screenshot), Backdrop.Kind.Play)
        // One of those gone: another app changed the folder, maybe since the last scan.
        val changed = listOf(m.hero, m.titleScreen, m.screenshot).any { it != null && FileChecks.file(it) == null }
        for (f in art.wides(game)) if (!changed || FileChecks.file(f.path) != null) add(f, Backdrop.Kind.of(EsDe.artFolder(f)))
        add(ownBox(game), Backdrop.Kind.Box)
        // The background in the game's own file, or the tile made from its icon, which a screen shows whole.
        if (out.none { it.kind != Backdrop.Kind.Box }) add(GamePictures.wide(game), Backdrop.Kind.Key)
        if (out.isEmpty()) add(GamePictures.cover(game), Backdrop.Kind.Box)
        return out
    }

    /**
     * The pictures behind the game on one screen: the one pinned for that screen ([bottom] or the top) in its edit
     * screen when it is still there, alone, so ArtPick can only take it; else the ones Tandem goes by ([autoBackdrops]).
     */
    fun screenBackdrops(game: Game, bottom: Boolean): List<Backdrop> =
        pinned(game, bottom)?.let { listOf(Backdrop(it, Backdrop.Kind.Key)) } ?: autoBackdrops(game)

    /** What a screen with no picture of its own chosen for it shows: the hero the player chose, else every candidate, for ArtPick to choose. */
    fun autoBackdrops(game: Game): List<Backdrop> =
        chosenHero(game)?.let { listOf(Backdrop(it, Backdrop.Kind.Key)) } ?: backdrops(game)

    /** The hero the player chose in Edit game (locked, under Tandem's own name), if it is still there; not one a scrape brought. */
    fun chosenHero(game: Game): File? = game.meta.hero
        ?.takeIf { MediaKind.Hero.field in game.meta.lockedFields && io.github.zahakj.tandem.data.ArtNames.isOwn(File(it).name) }
        ?.let { FileChecks.file(it) }

    /** The picture pinned behind the game on the bottom screen ([bottom]) or the top one, if it is still there. */
    fun pinned(game: Game, bottom: Boolean): File? = FileChecks.file(if (bottom) game.meta.bottomArt else game.meta.topArt)

    /**
     * The game's key art as the layouts that fill the screen behind it draw it (Console, Carousel, Stage, Continue):
     * the picture chosen for that screen in Edit game when there is one ([bottom]: the bottom one, where the library is
     * with the screens swapped), else its hero, else a screenshot.
     */
    fun keyArt(game: Game, bottom: Boolean = false): File? = pinned(game, bottom) ?: hero(game) ?: screenshot(game)

    /**
     * Every picture that could be the game's cover, with what it is (data/CoverRule.kt chooses among them for each
     * block): the box picked in its details first, then from each art folder the picture that shows (a scan saved by a
     * scrape that the index hasn't seen yet too), then the details' key art, title screen and screenshot, then the
     * system's own fallback (an Android app's icon). Logos, spines and videos are never covers.
     */
    fun coverPictures(game: Game): List<Pair<File, CoverSource>> {
        val m = game.meta
        val out = LinkedHashMap<File, CoverSource>()
        fun add(f: File?, s: CoverSource?) { if (f != null && s != null && f !in out) out[f] = s }
        // A box Cocoon or a scrape filed among the icons is box art like any other; one picked from anywhere else is the player's.
        // The one chosen in Edit game (its field locked) stands before them all, though the picker saves it among the icons.
        val chosen = MediaKind.Box.field in m.lockedFields
        FileChecks.file(m.box)?.let { f -> add(f, if (chosen) CoverSource.Chosen else if (Packaging.frontBeats(f.path)) CoverSource.Box else CoverSource.Picked) }
            // Its path lost (a restored backup): it is still there under Tandem's own name.
            ?: if (chosen) Media.saved(game, MediaKind.Box)?.takeIf { io.github.zahakj.tandem.data.ArtNames.isOwn(it.name) }?.let { add(it, CoverSource.Chosen) } else Unit
        art.own(game).groupBy { it.parentFile?.path }.values.forEach { inFolder ->
            val shown = art.shown(game, inFolder.sortedByDescending { it.lastModified() }) ?: return@forEach
            add(shown, CoverSource.ofFolder(shown.parentFile?.name.orEmpty()))
        }
        Media.saved(game, MediaKind.Front)?.let { add(it, CoverSource.Scan) }
        for (p in listOf(m.hero, m.titleScreen, m.screenshot)) add(FileChecks.shown(p), CoverSource.Key)
        // ES-DE's fill in what is missing, and never compete with what is there.
        if (out.values.none { it.boxLike }) add(art.esde(EsDeKind.Cover, game), CoverSource.Box)
        if (CoverSource.Key !in out.values) for (f in art.wides(game)) add(f, CoverSource.Key)
        add(platform.fallbackArt?.invoke(game), CoverSource.Box)
        game.remote?.let { add(io.github.zahakj.tandem.remote.PcCovers.of(it), CoverSource.Box) }
        // A picture with the box in it, for want of the box itself.
        if (out.values.none { it.boxLike }) art.standIn(game)?.let { add(it, CoverSource.Box) }
        if (out.isEmpty()) twin(game)?.let { return coverPictures(it) }
        // Nothing of its own: the picture in the game's file, set in a tile, or else the background there.
        if (out.isEmpty()) GamePictures.cover(game)?.let { add(it, CoverSource.Box) } ?: add(GamePictures.wide(game), CoverSource.Key)
        return out.toList()
    }

    /** Every picture Tandem has for the game, for the art picker: its details' own, then everything in the art folders. */
    fun everyPicture(game: Game): List<File> {
        val m = game.meta
        val out = LinkedHashSet<File>()
        listOf(m.hero, m.titleScreen, m.screenshot, m.box, m.logo, m.topArt, m.bottomArt).forEach { p -> FileChecks.file(p)?.let(out::add) }
        out += art.every(game)
        platform.fallbackArt?.invoke(game)?.let(out::add)
        listOfNotNull(GamePictures.wide(game), GamePictures.cover(game)).forEach(out::add)
        return out.toList()
    }
}

/** A picture that can fill the screen behind a game, and what kind of picture it is (key art beats a screenshot). */
data class Backdrop(val file: File, val kind: Kind) {
    enum class Kind(val weight: Float) {
        Key(1f), Title(0.62f), Play(0.56f), Box(0.4f);

        companion object {
            fun of(dir: String): Kind = when (dir.lowercase()) {
                "hero", "fanart" -> Key
                "screenshot_title", "titlescreens" -> Title
                else -> Play
            }
        }
    }
}

/**
 * Whether an art file a game's details point at exists. Screens ask for every card on every recomposition, so the
 * answer is kept for a few seconds instead of touching storage each time.
 */
object FileChecks {
    private const val FRESH_MS = 15_000L
    private val known = java.util.concurrent.ConcurrentHashMap<String, Pair<Boolean, Long>>()

    fun file(path: String?): File? {
        if (path == null) return null
        val now = System.nanoTime() / 1_000_000
        val hit = known[path]
        val exists = if (hit != null && now - hit.second < FRESH_MS) hit.first else File(path).isFile.also { known[path] = it to now }
        return if (exists) File(path) else null
    }

    /**
     * The picture a game's details point at; when it is gone, the one now in the same folder under the game's plain
     * name in any format (another app saved its own there, or Tandem's own copy was removed), else null.
     */
    fun shown(path: String?): File? {
        file(path)?.let { return it }
        val f = File(path ?: return null)
        if (f.extension.lowercase() !in PICTURES) return null
        val stem = f.nameWithoutExtension.let { n -> if (ArtNames.isOwn(f.name)) n.substringBeforeLast("__") else n }
        return PICTURES.firstNotNullOfOrNull { file(File(f.parentFile, "$stem.$it").path) }
    }

    private val PICTURES = listOf("png", "jpg", "jpeg", "webp")

    /** The file at [path] was just saved or removed: whether it is there and whether it is a cut-out logo are asked anew. */
    fun forget(path: String) { known.remove(path); cutout.remove(path) }

    /** A logo's answer from [isCutout], for the file as it was at [modified]. */
    private class Cut(val modified: Long, val cutout: Boolean)

    private val cutout = java.util.concurrent.ConcurrentHashMap<String, Cut>()
    /** When each answer's file date was last checked, so it is checked at most every [FRESH_MS]. */
    private val cutoutChecked = java.util.concurrent.ConcurrentHashMap<String, Long>()
    @Volatile private var cutoutFile: File? = null
    private val cutoutSaving = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * True when the picture has transparent areas, the way a real logo does. Decided from a tiny decode (a few
     * kilobytes, once per file), checking the corners, which are see-through on cut-out logos. The answers are kept
     * on disk ([load]): a logo is decoded once, not on the main thread of every cold start's first frame.
     */
    fun isCutout(f: File): Boolean {
        val path = f.path
        val now = System.nanoTime() / 1_000_000
        val known = cutout[path]
        if (known != null) {
            val checked = cutoutChecked[path]
            if (checked != null && now - checked < FRESH_MS) return known.cutout
            cutoutChecked[path] = now
            if (f.lastModified() == known.modified) return known.cutout
        }
        val modified = f.lastModified()
        val answer = decideCutout(f)
        cutout[path] = Cut(modified, answer)
        cutoutChecked[path] = now
        saveCutouts()
        return answer
    }

    /** Reads the answers [isCutout] kept. Call off the main thread, early (LibraryScan.prefetch does). */
    fun load(ctx: android.content.Context) {
        if (cutoutFile != null) return
        val f = File(ctx.applicationContext.filesDir, "cutouts.txt")
        runCatching {
            if (f.isFile) f.forEachLine { line ->
                val a = line.indexOf('\t')
                val b = line.indexOf('\t', a + 1)
                if (a > 0 && b > a) cutout.putIfAbsent(line.substring(b + 1), Cut(line.substring(0, a).toLong(), line[a + 1] == '1'))
            }
        }
        cutoutFile = f
    }

    /** Writes the answers a few seconds after a new one, off the main thread. */
    private fun saveCutouts() {
        val f = cutoutFile ?: return
        if (!cutoutSaving.compareAndSet(false, true)) return
        Thread({
            runCatching {
                Thread.sleep(3_000)
                cutoutSaving.set(false)
                val tmp = File(f.path + ".tmp")
                tmp.bufferedWriter().use { w -> for ((p, c) in cutout) w.append(c.modified.toString()).append('\t').append(if (c.cutout) '1' else '0').append('\t').append(p).append('\n') }
                tmp.renameTo(f)
            }.onFailure { cutoutSaving.set(false) }
        }, "tandem-cutouts").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    private fun decideCutout(f: File): Boolean {
        val ext = f.extension.lowercase()
        if (ext == "jpg" || ext == "jpeg") return false
        return runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(f.path, bounds)
            val opts = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 64)
            }
            val b = android.graphics.BitmapFactory.decodeFile(f.path, opts) ?: return@runCatching true
            val w = b.width - 1; val h = b.height - 1
            val corners = listOf(b.getPixel(0, 0), b.getPixel(w, 0), b.getPixel(0, h), b.getPixel(w, h))
            val transparent = b.hasAlpha() && corners.count { (it ushr 24) < 40 } >= 2
            b.recycle()
            transparent
        }.getOrDefault(true)
    }

    /** After files were deleted, or a rescan. The logo answers stay; each file's date is checked again first. */
    fun clear() { known.clear(); cutoutChecked.clear() }
}

/** What a scan has found so far, for a screen that watches one (the first setup). Told from the scan's own thread; the screen looks when it likes. */
object ScanWatch {
    /** Somebody is looking: only then anything is told. */
    @Volatile var on = false
    private val counts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** The game found last. */
    @Volatile var last: File? = null
        private set

    internal fun heard(p: Platform, f: File) { counts.merge(p.id, 1, Int::plus); last = f }
    fun clear() { counts.clear(); last = null }
    /** How many games of each system so far. */
    fun now(): Map<String, Int> = HashMap(counts)
}

object Library {
    /**
     * Tandem's own folder on internal storage: its data (ROMs/tandem, manuals, notes, screenshots, scraped art) lives
     * here, and it is always read for games too. It needn't exist: games can be anywhere (LibraryRoots), and the
     * folder is made the first time Tandem saves something of its own.
     */
    val romsDir: File = File(Environment.getExternalStorageDirectory(), "ROMs")

    /** Games found so far by the scan running now (the startup splash counts them up). */
    @Volatile var found = 0
        private set

    /** Per root path, the games left out as copies of ones an earlier root holds (see [LibraryRoots.shadowed]). */
    var shadowed by mutableStateOf<Map<String, LibraryRoots.Shadowed>>(emptyMap())
        private set

    /**
     * Finds every game. With [quick], folders are read from the scan cache without touching storage, so the library
     * shows instantly at startup; a normal scan then only re-lists folders that changed.
     *
     * With [keep], a system none of whose folders changed since it was last read stays the very one that shows: a picture
     * saved for one game makes one system anew, not the whole library and all that is worked out from it. Without, the
     * pictures' dates are asked again too (a rescan the player asked for).
     */
    fun scan(found: List<Platform>, quick: Boolean = false, keep: Boolean = false): List<PlatformLibrary> {
        val shown = if (keep) Libraries.all.orEmpty().associateBy { it.platform.id } else emptyMap()
        // Read anew each time: one that says the same is the one its games already have.
        val platforms = if (keep) found.map { p -> shown[p.id]?.platform?.takeIf(p::saysSame) ?: p } else found
        if (!quick) this.found = 0
        val roots = roots()
        EsDe.find(quick)
        EsDeEmulators.follow(platforms)
        if (!quick) io.github.zahakj.tandem.remote.Archiving.tidy()
        val all = find(platforms, quick, roots) { n -> if (!quick) this.found += n }
        shadowed = all.shadowed
        val libs = io.github.zahakj.tandem.data.ArcadeNames.library(platforms.mapNotNull { platform ->
            val games = all.games[platform.id].orEmpty()
            if (games.isEmpty()) null
            else all.folders[platform.id].orEmpty().let { folders ->
                PlatformLibrary(platform, games, art(platform, folders, roots, quick, keep), folders)
            }
        }, quick)
        // The games' manuals (ROMs/manuals) are matched by name like their art, so they are looked for with the games.
        Manuals.index(libs, quick)
        ScanCache.save()
        // Discs that were games of their own before they were one multi-disc game hand it their records (Discs.kt).
        val moves = Discs.moves(libs.flatMap { it.games }, Store.meta, io.github.zahakj.tandem.data.HomeStore.sessions.mapTo(HashSet()) { it.k })
        if (moves.isNotEmpty()) {
            Store.updateAll(moves.mapNotNull { (key, m) -> m.first?.let { merged -> key to { _: GameMeta -> merged } } }.toMap())
            moves.values.flatMap { it.second }.forEach { Store.remove(it) }
            val keys = moves.flatMap { (key, m) -> m.second.map { it to key } }.toMap()
            io.github.zahakj.tandem.data.HomeStore.rekey(keys)
            io.github.zahakj.tandem.data.OwnStore.update { it.rekeyed(keys) }
        }
        // Remember when each game first showed up, for "Recently added".
        val now = System.currentTimeMillis()
        val known = Store.meta
        Store.updateAll(
            libs.flatMap { it.games }.filter { (known[it.key]?.firstSeen ?: 0L) == 0L }
                .associate { g -> g.key to { m: GameMeta -> m.copy(firstSeen = g.file.lastModified().takeIf { it > 0 } ?: now) } },
        )
        // The games on the PC, when one is connected; the very same list when none is (remote/).
        val all0 = io.github.zahakj.tandem.remote.PcGames.blend(libs, platforms, quick, roots)
        // The archived ones keep their places.
        val whole = io.github.zahakj.tandem.remote.Archiving.blend(all0, platforms, quick, roots)
        // Theirs beside this device's: two sets of one arcade game are told apart wherever they are.
        val named = if (whole === libs) whole else io.github.zahakj.tandem.data.ArcadeNames.library(whole, quick, again = true)
        if (!keep) return named
        return named.map { l -> shown[l.platform.id]?.takeIf { it.art === l.art && it.platform === l.platform && it.folders == l.folders && it.games == l.games } ?: l }
    }

    /** [libs] as a scan found them; a system shown anew meanwhile for pictures found in its games ([GamePictures]) stays that one. */
    fun told(libs: List<PlatformLibrary>): List<PlatformLibrary> {
        val now = Libraries.all.orEmpty().associateBy { it.platform.id }
        return libs.map { l -> now[l.platform.id]?.takeIf { it.art === l.art && it.platform === l.platform && it.games === l.games && it.folders === l.folders } ?: l }
    }

    /** A system's art index, what it was made for, and every folder it was read from as that was. */
    private class KeptArt(val art: ArtIndex, val made: List<Any?>, val read: Map<File, ScanCache.Listing>)

    private val arts = java.util.concurrent.ConcurrentHashMap<String, KeptArt>()

    private fun art(p: Platform, folders: List<File>, roots: List<File>, quick: Boolean, keep: Boolean): ArtIndex {
        val made = listOf(p.artIds, folders, roots, ArtHome.shared(), ArtHome.withGames, ArtHome.all(), EsDe.media, EsDe.names(p, folders), io.github.zahakj.tandem.data.Taking.art)
        if (keep) arts[p.id]?.takeIf { it.made == made && it.read.all { (dir, was) -> ScanCache.list(dir, quick) === was } }?.let { return it.art }
        val (art, read) = ScanCache.noting { ArtIndex(p.artIds, quick, roots, esde = { EsDe.of(p, folders, ArtHome.all(), quick) }) }
        arts[p.id] = KeptArt(art, made, read)
        return art
    }

    /**
     * Every tree games are read from: the ROMs folder, then the folders added in Settings (LibraryRoots), in the
     * order they were added. A root that isn't there right now (an SD card taken out, or no ROMs folder at all)
     * lists as empty, so its games are simply missing until it is back.
     */
    fun roots(): List<File> = listOf(romsDir) + SystemPrefs.data.roots.map(::File)

    /** What the game folders hold: each system's games, by system id, and the folders found to be each system's. */
    class Found(val games: Map<String, List<Game>>, val folders: Map<String, List<File>>, val shadowed: Map<String, LibraryRoots.Shadowed> = emptyMap())

    /**
     * The games of [platforms]: from their own source (Android games), or from every root, each walked once and its
     * files handed to the systems they belong to (GameFinder: a folder per system, one system's folder, or a mix).
     * Game keys are "system/file name", so the same name twice (two subfolders, both n3ds/ and 3ds/, or the same
     * file in two roots) would clash; the first one found wins, with roots in order (the ROMs folder first), the
     * folders platforms.json names in its order, then other folders named for the system, then files found loose.
     * [counted] hears how many games each root added, for the splash.
     */
    fun find(platforms: List<Platform>, quick: Boolean = false, roots: List<File> = roots(), counted: (Int) -> Unit = {}): Found {
        val finder = GameFinder(platforms, heard = if (quick || !ScanWatch.on) null else ScanWatch::heard) { ScanCache.list(it, quick) }
        val perRoot = LinkedHashMap<String, MutableList<List<Game>>>()
        val folders = LinkedHashMap<String, MutableList<File>>()
        for (root in roots) {
            val main = root == romsDir
            val found = finder.find(root, tag = if (main) null else root, main = main)
            for ((id, games) in found.games) perRoot.getOrPut(id) { mutableListOf() } += games
            for ((id, dirs) in found.folders) folders.getOrPut(id) { mutableListOf() } += dirs
            if (main) for (p in platforms) {
                // A folder added in Systems is a full path of its own: walked once, with the ROMs folder.
                val own = p.folders.filter { it.startsWith("/") }.map(::File)
                if (own.isEmpty() || p.source != null) continue
                perRoot.getOrPut(p.id) { mutableListOf() } += own.flatMap { finder.walk(it, p, group = null, depth = 0, tag = null) }
                folders.getOrPut(p.id) { mutableListOf() } += own.filter { it.isDirectory }
            }
            counted(found.games.values.sumOf { it.size })
        }
        val games = platforms.associate { p ->
            // The Windows system also has the games installed in DroidDeck and GameNative, which no folder holds.
            // A Peanuts package of a game whose dump another root (or a Systems folder) holds is the dump's twin.
            val merged = LibraryRoots.merge(perRoot[p.id].orEmpty()) { it.key }.let { if (p.id == GameFinder.UNPACKED) GameFinder.withoutPackedTwins(it) else it }
            p.id to AppLibraries.withLibrary(p, p.source?.invoke(p) ?: merged)
        }
        // Copies of a game an earlier root already gave, per root, so Game folders can say why a folder looks empty.
        val shadowed = HashMap<String, LibraryRoots.Shadowed>()
        for (p in platforms) {
            if (p.source != null) continue
            for ((root, s) in LibraryRoots.shadowed(perRoot[p.id].orEmpty(), { it.key }) { it.root?.path ?: romsDir.path }) {
                val was = shadowed[root]
                shadowed[root] = LibraryRoots.Shadowed((was?.count ?: 0) + s.count, (was?.listedFrom ?: emptySet()) + s.listedFrom)
            }
        }
        return Found(games, folders, shadowed)
    }

    /** A folder from platforms.json is under [root] (the ROMs folder, or another root); one added in Systems is a full path. */
    fun folder(name: String, root: File = romsDir): File = if (name.startsWith("/")) File(name) else File(root, name)

    /** "Mario Kart 7 (USA) (En,Fr,Es)" -> "Mario Kart 7". */
    fun cleanTitle(stem: String): String = GameFinder.cleanTitle(stem)

    /** The key [g] sorts by when games go by name: without a leading article unless that's switched off (SortKeys). */
    fun nameKey(g: Game, articles: List<String> = io.github.zahakj.tandem.data.SortKeys.current()): String =
        io.github.zahakj.tandem.data.SortKeys.name(g.title, articles, Store.settings.ignoreArticles)

    /**
     * [games] in [order], names compared by [nameKey]. With [favorites] (the favourites' keys as the list opened,
     * when Favourites first is on) those come first, each part in [order].
     */
    fun sorted(games: List<Game>, order: SortOrder, favorites: Set<String>? = null): List<Game> {
        val articles = io.github.zahakj.tandem.data.SortKeys.current()
        val keyed = games.map { it to nameKey(it, articles) }
        val byName = compareBy<Pair<Game, String>> { it.second }
        val cmp: Comparator<Pair<Game, String>> = when (order) {
            SortOrder.Name -> byName
            SortOrder.Recent -> compareByDescending<Pair<Game, String>> { it.first.meta.lastPlayed }.then(byName)
            SortOrder.MostPlayed -> compareByDescending<Pair<Game, String>> { it.first.meta.playSeconds }.then(byName)
            SortOrder.Year -> compareBy<Pair<Game, String>> { it.first.meta.year ?: Int.MAX_VALUE }.then(byName)
            SortOrder.Rating -> compareByDescending<Pair<Game, String>> { it.first.meta.rating ?: -1f }.then(byName)
            SortOrder.Added -> compareByDescending<Pair<Game, String>> { it.first.meta.firstSeen }.then(byName)
            SortOrder.System -> compareBy<Pair<Game, String>> { it.first.platform.name.lowercase() }.then(byName)
            SortOrder.MyRating -> compareByDescending<Pair<Game, String>> { it.first.myRating ?: -1 }.then(byName)
            SortOrder.Length -> compareBy<Pair<Game, String>> { HowFar.usual(it.first.meta) ?: Long.MAX_VALUE }.then(byName)
            SortOrder.Progress -> {
                val pace = Collections.pace()
                compareByDescending<Pair<Game, String>> { GameLength.nearness(HowFar.progress(it.first.meta, pace = pace)) }.then(byName)
            }
        }
        val first = if (favorites.isNullOrEmpty()) cmp else compareBy<Pair<Game, String>> { it.first.key !in favorites }.then(cmp)
        return keyed.sortedWith(first).map { it.first }
    }

    /** The favourites' keys among [games] now, for [sorted], or null when Favourites first is off. */
    fun favoritesNow(games: List<Game>): Set<String>? =
        if (!Store.settings.favoritesFirst) null else games.filter { it.meta.favorite }.mapTo(HashSet()) { it.key }
}

/**
 * Finds artwork in `<root>/downloaded_media/<system>/<kind>/`, the layout ES-DE and similar frontends use, in every
 * root games come from and every place Tandem saves art in ([ArtHome]). A game's art is looked for in its own root
 * first, then in the shared places, which count as one folder: where a picture is among them makes no difference to
 * which one shows. When art is saved with the games, its own root is one of them. A file belongs to a game when its name is the game's file name (without
 * extension), optionally followed by "__" and anything else, which is how some frontends keep several versions of
 * the same picture. Within a folder Tandem's own ([ArtNames][io.github.zahakj.tandem.data.ArtNames]) comes first, then
 * the newest edit.
 */
class ArtIndex(
    artIds: List<String>, quick: Boolean = false, roots: List<File> = listOf(Library.romsDir),
    /** A test's own ROMs folder, with nothing kept anywhere else. */
    mainRoot: File? = null,
    /** Where any game's art may be, the place in use first ([ArtHome.shared]). */
    places: List<File> = if (mainRoot == null) ArtHome.shared() else listOf(mainRoot),
    /** Art is saved with the games. */
    private val withGames: Boolean = mainRoot == null && ArtHome.withGames,
    /** ES-DE's own folders, looked in after every root's; asked for once those are read. */
    esde: () -> EsDeArt? = { null },
) {
    enum class Kind(val dirs: List<String>, val esde: List<EsDeKind> = emptyList()) {
        Box(listOf("icon", "covers", "box2dfront", "boxart"), listOf(EsDeKind.Cover)),
        Hero(listOf("hero", "fanart", "screenshot_title", "titlescreens", "screenshot_gameplay", "screenshots"), listOf(EsDeKind.Fanart, EsDeKind.Title, EsDeKind.Shot)),
        Logo(listOf("logo", "marquees", "wheel"), listOf(EsDeKind.Logo)),
        /** Scans of the real retail box's front and spine, for the Shelf view (MediaKind.Front and .Spine). */
        Front(listOf("box2dfront")),
        Spine(listOf("box2dside")),
    }

    /**
     * One art folder's pictures, sorted by the game they are for. The names are the scan cache's own strings and a file is only
     * made of one when it is asked for: kept as files, once for each way they are looked up, the pictures of 16,000
     * games took more memory than all their details.
     */
    private class Shelf(val dir: File, names: List<String>) {
        private val names: Array<String>
        /** Of each name's key ([key]), in the same order. */
        private val hashes: IntArray
        init {
            val all = names.map { key(it).hashCode() to it }.sortedBy { it.first }
            this.names = Array(all.size) { all[it].second }
            hashes = IntArray(all.size) { all[it].first }
        }

        /** Calls [take] with each picture of [key], in the order the folder lists them. */
        inline fun each(key: String, take: (File) -> Unit) {
            val h = key.hashCode()
            var lo = 0
            var hi = hashes.size
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (hashes[mid] < h) lo = mid + 1 else hi = mid }
            while (lo < hashes.size && hashes[lo] == h) { val n = names[lo++]; if (key(n) == key) take(File(dir, n)) }
        }

        /** The keys here with more than one picture. */
        fun several(): Set<String> {
            val out = HashSet<String>()
            for (i in 1 until hashes.size) if (hashes[i] == hashes[i - 1]) key(names[i]).let { if (it == key(names[i - 1])) out += it }
            return out
        }

        fun keys(): Sequence<String> = names.asSequence().map(::key)
    }

    /** One system's folder of one name, in every root together. */
    private class Folder(private val shelves: List<Shelf>) {
        /** Each game's pictures here that has several, newest edit first: asked of the storage once, as they are read. */
        private val several: Map<String, List<File>>
        init {
            val keys = shelves.flatMapTo(HashSet()) { it.several() }
            shelves.forEachIndexed { i, a -> if (i > 0) for (k in a.keys()) for (j in 0 until i) shelves[j].each(k) { keys += k } }
            several = keys.associateWith { k -> listed(k).map { it to it.lastModified() }.sortedByDescending { it.second }.map { it.first } }
        }

        private fun listed(key: String): List<File> = ArrayList<File>(1).also { out -> for (s in shelves) s.each(key) { out += it } }

        /** [key]'s pictures here, newest edit first. */
        fun of(key: String): List<File> = several[key] ?: listed(key)
        /** The same as the storage lists them. */
        fun every(key: String): List<File> = if (key in several) listed(key) else of(key)
    }

    /** What the media folders of some roots hold together: for each kind its folders with something in them, the preferred first. */
    private class Found(private val byKind: Map<Kind, List<Folder>>) {
        /** [key]'s pictures of [kind] in the first folder that has any, newest edit first; null when none has. */
        fun of(kind: Kind, key: String): List<File>? = byKind[kind].orEmpty().firstNotNullOfOrNull { f -> f.of(key).ifEmpty { null } }
        /** [key]'s wide pictures, folder by folder in [Kind.Hero]'s order of preference. */
        fun wides(key: String): List<List<File>> = byKind[Kind.Hero].orEmpty().mapNotNull { f -> f.of(key).ifEmpty { null } }
        /** Every picture of [key] in any art folder, for the art picker (several versions of one kind included). */
        fun every(key: String): Set<File> = LinkedHashSet<File>().also { out -> for (kind in Kind.entries) for (f in byKind[kind].orEmpty()) out += f.every(key) }
    }

    private val listed = HashMap<String, List<String>>()
    private val shared = if (roots.isEmpty()) emptyList() else places.filter { it != (mainRoot ?: Library.romsDir) || it in roots }
    private val common = read(shared, artIds, quick)
    /** By root, for those with folders of their own. */
    private val perRoot: Map<String, Found> = roots.filter { it !in shared }.associate { r -> r.path to read(if (withGames) listOf(r) + shared else listOf(r), artIds, quick) }
    /** For a game that isn't here, whose art stayed with where it was. */
    private val anywhere: Found = if (withGames && perRoot.isNotEmpty()) read((roots + shared).distinct(), artIds, quick) else common
    private val esde: EsDeArt? = esde()

    init { listed.clear() }

    /** Where [game]'s art is looked for, in order. */
    private fun order(game: Game): List<Found> {
        if (withGames && game.remote != null) return listOf(anywhere)
        val own = game.root?.path?.let(perRoot::get) ?: return listOf(common)
        return if (withGames) listOf(own) else listOf(own, common)
    }

    private fun names(root: File, folder: File, quick: Boolean): List<String> = listed.getOrPut(folder.path) {
        // Most folders a system could have aren't there: with no art in this place at all, none is asked after.
        val none = listed.getOrPut(root.path) { ScanCache.list(File(root, ArtHome.FOLDER), quick).dirs }.isEmpty()
        if (none) emptyList() else ScanCache.list(folder, quick).files
    }

    private fun read(from: List<File>, artIds: List<String>, quick: Boolean): Found {
        // Two kinds may look in one folder: it is there once.
        val folders = HashMap<String, Folder?>()
        fun folder(id: String, dir: String): Folder? = folders.getOrPut("$id/$dir") {
            from.mapNotNull { root ->
                val at = File(root, "${ArtHome.FOLDER}/$id/$dir")
                val all = names(root, at, quick)
                val leftOut = if (all.isEmpty()) null else io.github.zahakj.tandem.data.Taking.leftOut(at)
                (if (leftOut == null) all else all.filterNot(leftOut)).ifEmpty { null }?.let { Shelf(at, it) }
            }.ifEmpty { null }?.let(::Folder)
        }
        return Found(Kind.entries.associateWith { kind -> artIds.flatMap { id -> kind.dirs.mapNotNull { folder(id, it) } } })
    }

    /**
     * The one of [files] (one folder's, newest edit first) that shows for [game]. One of Tandem's own names is looked
     * at first, being gone the moment the player goes back to the shared art, before the next scan.
     */
    fun shown(game: Game, files: List<File>): File? {
        if (files.size == 1 && !ArtNames.isOwn(files[0].name)) return ArtHome.now(files[0])
        return files.map(ArtHome::now).sortedBy { ArtNames.rank(it.name, if (game.unpacked) "" else game.file.extension) }
            .firstOrNull { !ArtNames.isOwn(it.name) || FileChecks.file(it.path) != null }
    }

    /** Every picture of [game] in the art folders of every root it draws art from (its own root's first), then ES-DE's. */
    fun every(game: Game): List<File> {
        val own = own(game)
        val theirs = esde?.pictures(game, stems(game)).orEmpty()
        return if (theirs.isEmpty()) own else (own + theirs).distinct()
    }

    /** ES-DE's file of [kind] for [game], if any. */
    fun esde(kind: EsDeKind, game: Game): File? = esde?.find(kind, game, stems(game))

    /** How many of [kind] ES-DE has for the system. */
    fun esdeCount(kind: EsDeKind): Int = esde?.count(kind) ?: 0

    /** A picture that has the game's box in it among others: a cover only when there is no real one anywhere. */
    fun standIn(game: Game): File? = esde(EsDeKind.Box3d, game) ?: esde(EsDeKind.Mix, game)

    /** [every] without ES-DE's. */
    fun own(game: Game): List<File> {
        val order = order(game)
        val out = LinkedHashSet<File>()
        for (key in artKeys(game)) for (found in order) found.every(key).mapTo(out, ArtHome::now)
        return out.toList()
    }

    /** [stored]: the picture the game's details point at. When that is gone the last scan may be out of date, so files are checked. */
    fun find(kind: Kind, game: Game, stored: String? = null): File? {
        if (stored != null && FileChecks.file(stored) == null) return there(kind, game) ?: theirs(kind, game)
        val order = order(game)
        for (key in artKeys(game)) for (found in order) {
            val files = found.of(kind, key) ?: continue
            return shown(game, files) ?: there(kind, game) ?: theirs(kind, game)
        }
        return theirs(kind, game)
    }

    private fun theirs(kind: Kind, game: Game): File? = if (esde == null) null else kind.esde.firstNotNullOfOrNull { esde(it, game) }

    /** [find] among the files that are really there. */
    private fun there(kind: Kind, game: Game): File? = own(game).filter { FileChecks.file(it.path) != null && it.parentFile?.name in kind.dirs }
        .groupBy { it.parentFile }.entries.sortedBy { kind.dirs.indexOf(it.key?.name) }
        .firstNotNullOfOrNull { (_, files) -> shown(game, files.sortedByDescending { it.lastModified() }) }

    /** [artKeys] as they are written: ES-DE's files have the game's exact name. */
    private fun stems(game: Game): List<String> {
        val disc = game.discs.firstOrNull()?.nameWithoutExtension
        return if (disc == null || disc == game.stem) listOf(game.stem) else listOf(game.stem, disc)
    }

    /** The names a game's art is under: its file's, then a multi-disc game's first disc's (art scraped before the discs were one game). */
    private fun artKeys(game: Game): List<String> {
        val own = game.stem.lowercase()
        val disc = game.discs.firstOrNull()?.nameWithoutExtension?.lowercase()
        val keys = if (disc == null || disc == own) listOf(own) else listOf(own, disc)
        // A Peanuts package or an unpacked dump is named as Peanuts or the dump tool spelled it, its art may be named
        // by the game's title ("The Legend of Zelda Ocarina of Time" for "…: Ocarina of Time").
        if (!game.nup && !game.unpacked && game.remote == null) return keys
        val titled = titleKey(game.title)
        return if (titled.isEmpty() || titled in keys) keys else keys + titled
    }

    companion object {
        private fun key(name: String): String = ArtNames.key(name)

        /** A title as art files are named after it: "Fire Emblem: Three Houses" is "fire emblem three houses". */
        fun titleKey(title: String): String = title.replace(Regex("""[:/\\?*"<>|]"""), " ").replace(Regex("""\s+"""), " ").trim().lowercase()
    }

    /**
     * The game's wide pictures (key art, title screens, screenshots), best kind first: its own root's, then those of
     * kinds its root has none of from the ROMs folder; ES-DE's when there are none at all.
     */
    fun wides(game: Game): List<File> {
        val own = ownWides(game)
        return if (own.isNotEmpty() || esde == null) own else Kind.Hero.esde.mapNotNull { esde(it, game) }
    }

    private fun ownWides(game: Game): List<File> {
        val keys = artKeys(game)
        val order = order(game)
        val wides = keys.firstNotNullOfOrNull { k -> order.map { it.wides(k) }.takeIf { all -> all.any { it.isNotEmpty() } } } ?: return emptyList()
        if (wides.size == 1) return wides[0].mapNotNull { shown(game, it) }
        val out = ArrayList<File>()
        for (found in wides) for (f in found.mapNotNull { shown(game, it) }) {
            if (out.none { it.parentFile?.name.equals(f.parentFile?.name, ignoreCase = true) }) out += f
        }
        return out
    }

}
