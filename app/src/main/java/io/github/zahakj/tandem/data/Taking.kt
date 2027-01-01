package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.FileChecks
import io.github.zahakj.tandem.Libraries
import io.github.zahakj.tandem.Library
import io.github.zahakj.tandem.PlatformLibrary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/**
 * What Tandem takes from other apps (Settings › Library & art › ES-DE & Cocoon). Off is not read and not shown; the
 * files themselves are never touched, and on again brings all of it back. What the player chose in Tandem always stays.
 */
object Taking {
    /** Makes this object, and [seen] with it, before anything is drawn (TandemApplication); the write keeps the call in the shrunk app. */
    fun make() { seen = 0 }

    /** Whose game list or picture it is. */
    enum class From { EsDe, Cocoon }

    /** Whether ES-DE's media of [kind] is taken: its manuals go with its pictures. */
    fun esDe(kind: EsDeKind): Boolean = SystemPrefs.data.let { if (kind == EsDeKind.Video) it.esDeVideos else it.esDePictures }

    fun details(from: From): Boolean = SystemPrefs.data.let { if (from == From.EsDe) it.esDeDetails else it.cocoonDetails }

    /** The switches for pictures and videos as they are: an art index made under others is made anew. */
    val art: List<Boolean> get() = SystemPrefs.data.let { listOf(it.esDePictures, it.esDeVideos, it.cocoonArt) }

    private val ES_DE_DIRS = EsDeKind.entries.associateBy { it.dir }

    /**
     * For the art folder [dir] (`…/downloaded_media/<system>/<kind>`): which file names in it are left out, or null
     * when none are. ES-DE may keep its media in the very folder Tandem uses; its kinds of folders are ES-DE's then,
     * the rest Cocoon's and other apps'.
     */
    internal fun leftOut(dir: File): ((String) -> Boolean)? {
        val d = SystemPrefs.data
        if (d.esDePictures && d.esDeVideos && d.cocoonArt) return null
        val base = dir.parentFile?.parentFile?.path ?: return null
        val kind = ES_DE_DIRS[dir.name.lowercase()]?.takeIf { EsDe.media.any { it.path.equals(base, ignoreCase = true) } }
        if (if (kind != null) esDe(kind) else d.cocoonArt) return null
        if (Media.list == null) Stores.app?.let(Media::init)
        val downloads = Media.list
        val chosen = chosen()
        return { name ->
            val path = "${dir.path}/$name"
            !ArtNames.isOwn(name) && downloads?.lists(path) != true && path !in chosen.paths && "${dir.name}/${ArtNames.key(name)}" !in chosen.names
        }
    }

    /** Whether the picture or clip at [f], in one of the art folders, is one to show. */
    fun shows(f: File): Boolean = f.parentFile?.let(::leftOut)?.invoke(f.name) != true

    /** Whether a picture a game list names, or a game's details point at, is one to take; [from]: whose list it is. */
    internal fun takes(path: String, from: From?): Boolean {
        // One of the places Tandem saves in, whoever else does.
        if (ArtHome.media().any { path.startsWith(it.path + "/", ignoreCase = true) }) return shows(File(path))
        // ES-DE's own folder: <media>/<system>/<kind>/…, with the games' subfolders after it.
        EsDe.media.firstOrNull { path.startsWith(it.path + "/", ignoreCase = true) }?.let { base ->
            val kind = path.substring(base.path.length + 1).split('/').getOrNull(1)?.lowercase()
            return esDe(ES_DE_DIRS[kind] ?: EsDeKind.Cover)
        }
        return when (from) {
            From.EsDe -> SystemPrefs.data.esDePictures
            From.Cocoon -> SystemPrefs.data.cocoonArt
            null -> true
        }
    }

    /** The pictures the player chose or pinned: by path, and by folder and game for a choice whose path isn't kept. */
    private class Chosen(val of: Map<String, GameMeta>, val paths: Set<String>, val names: Set<String>)
    @Volatile private var known: Chosen? = null

    private fun chosen(): Chosen {
        val meta = Store.meta
        known?.let { if (it.of === meta) return it }
        val paths = HashSet<String>()
        val names = HashSet<String>()
        for ((key, m) in meta) {
            m.topArt?.let(paths::add); m.bottomArt?.let(paths::add)
            if (m.lockedFields.isEmpty()) continue
            for (k in MediaKind.entries) if (k.field in m.lockedFields) {
                k.get(m)?.let(paths::add) ?: names.add("${k.dir}/${key.substringAfter('/').substringBeforeLast('.').lowercase()}")
            }
        }
        return Chosen(meta, paths, names).also { known = it }
    }

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "tandem-taking").apply { isDaemon = true } }

    /** Held while games' details are brought in line, and while a game list is imported: never both at once. */
    internal val lock = Any()

    /** Changes the switches and follows them through the library: at once on screen, the rest in the background. */
    fun change(ctx: Context, change: (SystemsData) -> SystemsData) {
        SystemPrefs.update(change)
        val app = ctx.applicationContext
        worker.execute {
            Media.forgetFolders()
            forgetListings()
            follow(app)
            refresh(app)
        }
    }

    /** After a scan: finishes what the app was ended in, or what a card that was out kept from being done. Costs nothing when there is nothing. */
    fun resume(ctx: Context) {
        val app = ctx.applicationContext
        worker.execute { if (follow(app)) refresh(app) }
    }

    private fun follow(app: Context): Boolean = runCatching { settle(File(app.filesDir, ASIDE)) }
        .onFailure { android.util.Log.w("Tandem", "what other apps give wasn't followed", it) }.getOrDefault(false)

    /** Counts what [refresh] asked for: a scan takes it as it begins and hands it to [landed] once its library is up. */
    @Volatile internal var turn = 0
        private set

    /** The [turn] whose library is up. A clip on screen is looked up again by it, and by nothing else, for it would start anew. */
    internal var seen by mutableIntStateOf(0)
        private set

    /** Main thread, once a scan that began at [turn] has its library up: pictures on screen are looked up again in it. */
    internal fun landed(turn: Int) {
        if (turn == seen) return
        seen = turn
        io.github.zahakj.tandem.inside.GamePictures.shownAnew()
    }

    private fun refresh(app: Context) {
        FileChecks.clear()
        // The library is read again though no folder changed: what is left out is no longer kept in memory.
        ScanCache.bump()
        turn++
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            io.github.zahakj.tandem.ui.LibraryScan.request(app, announce = false, onlyIfChanged = false)
        }
    }

    private const val ASIDE = "taken-back.json"
    private val json = Json { ignoreUnknownKeys = true }

    /** A picture a game's details pointed at, and whose list named it (null: where it is says whose it is). */
    @Serializable internal data class Pic(val path: String, val from: From? = null)

    /** What was taken out of the games' details, so it can come back, and the switches and game folders that was done for. */
    @Serializable internal data class Aside(
        val details: Map<From, Map<String, Set<String>>> = emptyMap(),
        val pictures: Map<String, Map<String, Pic>> = emptyMap(),
        val switches: List<Boolean> = List(5) { true },
        val places: Set<String> = emptySet(),
    )

    private fun switches(): List<Boolean> = art + From.entries.map(::details)
    private fun places(): Set<String> = (Library.roots() + EsDe.homes()).filter { it.isDirectory }.mapTo(HashSet()) { it.path }

    /**
     * Brings the games' details in line with the switches. What came from another app that is off goes, unless the
     * player wrote or locked it, and is noted in [file]; what is noted comes back once its app is on and its list or
     * picture is there. Nothing else is filled in. The notes are on the disk before a detail goes and stay until it is
     * back there, so ending the app halfway loses nothing: the next scan does the rest. True when a game changed. Blocking.
     */
    internal fun settle(file: File, libs: List<PlatformLibrary> = Libraries.all.orEmpty()): Boolean = synchronized(lock) {
        // Not loaded yet: the scan that loads it asks again.
        if (libs.isEmpty()) return false
        val was = if (file.isFile) SafeJson.read<Aside>(file, json) { Aside() } else Aside()
        val now = switches()
        val places = places()
        // Another card in: its games haven't been looked at.
        val anew = now != was.switches || now.any { !it } && !was.places.containsAll(places)
        if (!anew && was.details.isEmpty() && was.pictures.isEmpty()) return false

        val meta = Store.meta
        var aside = was
        var changed = false
        if (anew && now.any { !it }) {
            val gone = From.entries.filter { !details(it) }.associateWith { Importer.given(libs, it) }.filterValues { it.isNotEmpty() }
            val pics = HashMap<String, Map<String, Pic>>()
            for ((key, m) in meta) MediaKind.entries.filter { k -> k.field !in m.lockedFields && k.get(m)?.let { !takes(it, null) } == true }
                .let { ks -> if (ks.isNotEmpty()) pics[key] = ks.associate { it.field to Pic(it.get(m)!!) } }
            for (from in From.entries) if (!if (from == From.EsDe) SystemPrefs.data.esDePictures else SystemPrefs.data.cocoonArt)
                for ((key, named) in Importer.pictures(libs, from)) pics[key] = named.mapValues { Pic(it.value, from) } + pics[key].orEmpty()
            aside = aside.copy(
                details = From.entries.associateWith { f -> join(was.details[f].orEmpty(), gone[f].orEmpty()) { x, y -> x + y } }.filterValues { it.isNotEmpty() },
                pictures = join(was.pictures, pics) { x, y -> x + y },
            )
            save(file, aside)
            val fields = join(gone[From.EsDe].orEmpty(), gone[From.Cocoon].orEmpty()) { x, y -> x + y }
            Store.updateAll((fields.keys + pics.keys).associateWith { key -> { m: GameMeta ->
                val old = meta[key] ?: GameMeta()
                // One edited in the meantime stays.
                MediaKind.entries.fold(Importer.without(m, fields[key].orEmpty(), old)) { acc, k ->
                    if (k.field !in acc.lockedFields && k.get(acc) != null && k.get(acc) == pics[key]?.get(k.field)?.path) k.set(acc, null) else acc
                }
            } })
            Store.flush()
            changed = fields.isNotEmpty() || pics.isNotEmpty()
        }

        // And back: only what is noted, and a note goes only when its game has that detail again.
        val wanted = aside.details.filterKeys(::details)
        val back = if (wanted.isEmpty()) emptyMap() else Importer.giveBack(libs, wanted)
        val here = aside.pictures.mapValues { (_, by) -> by.filterValues { takes(it.path, it.from) && File(it.path).isFile } }.filterValues { it.isNotEmpty() }
        if (here.isNotEmpty()) Store.updateAll(here.mapValues { (_, by) -> { m: GameMeta ->
            MediaKind.entries.fold(m) { acc, k -> by[k.field]?.let { p -> if (k.get(acc) == null && k.field !in acc.lockedFields) k.set(acc, p.path) else acc } ?: acc }
        } })
        if (back.isNotEmpty() || here.isNotEmpty()) { Store.flush(); changed = true }
        val left = aside.copy(
            details = aside.details.mapValues { (f, by) -> by.mapValues { (key, names) -> names - back[f]?.get(key).orEmpty() }.filterValues { it.isNotEmpty() } }.filterValues { it.isNotEmpty() },
            pictures = aside.pictures.mapValues { (key, by) -> by - here[key].orEmpty().keys }.filterValues { it.isNotEmpty() },
            switches = now, places = if (now == was.switches) was.places + places else places,
        )
        if (left != was) save(file, left)
        changed
    }

    private fun <V> join(a: Map<String, V>, b: Map<String, V>, both: (V, V) -> V): Map<String, V> =
        HashMap(a).also { out -> for ((k, v) in b) out[k] = out[k]?.let { both(it, v) } ?: v }

    private fun save(file: File, aside: Aside) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(Aside.serializer(), aside))
        if (!tmp.renameTo(file)) throw java.io.IOException("the notes couldn't be saved")
    }

    /** The names of files nobody asks for now, thousands of them, go from the scan cache too. */
    internal fun forgetListings() {
        val own = ArtHome.media().map { it.path.lowercase() }
        val bases = EsDe.media.map { it.path.lowercase() }.filter { it !in own }
        if (bases.isEmpty() || EsDeKind.entries.all(::esDe)) return
        ScanCache.forget { path ->
            val p = path.lowercase()
            bases.any { b -> p.startsWith("$b/") && ES_DE_DIRS[p.substring(b.length + 1).split('/').getOrNull(1)]?.let { !esDe(it) } == true }
        }
    }
}
