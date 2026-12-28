package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/**
 * What Play next keeps: games set aside with "Not now" and until when ([notNow]), and your own list in your own order
 * ([list]: games, or notes in your words). A null list was never kept here: it is still in widgets.json, where it
 * lived as "Up next" until 0.15 ([PlayNextStore.adopt]). Older files also say how many ideas show at once ("view"):
 * "three" of them side by side is what Three windows does, the layout everyone starts with, so it is not kept.
 */
@Serializable
data class PlayNextState(val notNow: Map<String, Long> = emptyMap(), val list: List<UpNextEntry>? = null)

/**
 * `playnext.json` in the app's files folder ([PlayNextState]). Compose state in memory, written atomically on a
 * background thread like the other stores; in Tandem's backups with the game data, never in a shared look, and never
 * held back by a draft of the look: a list is not a setting.
 */
object PlayNextStore {
    const val FILE = "playnext.json"
    /** Your list once more, written with every change: an older Tandem writes [FILE] without it, and doesn't know this one. */
    const val OWN = "playnext-list.json"
    /** widgets.json as it was before the list moved out of it, kept for good. */
    const val KEPT = "widgets.before-list.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = Executors.newSingleThreadExecutor()
    private var dir: File? = null

    var state by mutableStateOf(PlayNextState())
        private set

    /** Your list, first to last. */
    val list: List<UpNextEntry> get() = state.list.orEmpty()

    @Synchronized fun init(ctx: Context) {
        if (dir != null) return
        WidgetStore.init(ctx)
        dir = ctx.applicationContext.filesDir
        reload()
        adopt()
    }

    /**
     * Reads playnext.json again (after a restore). Blocking. A file from before the list was kept here leaves the list
     * as it is until [adopt] has looked for the old one.
     */
    fun reload() {
        val d = dir ?: return
        val s = SafeJson.read<PlayNextState>(File(d, FILE), json) { PlayNextState() }
        synchronized(this) {
            waiting = s.list == null
            state = if (waiting) s.copy(list = state.list) else s
        }
    }

    /** What was read last had no list of its own. */
    private var waiting = false

    /**
     * Moves the list out of widgets.json, once: at the first start of this version, and after a backup from an older
     * one was put back. The old file is copied to [KEPT] and the new one is safely written before the old list goes,
     * so a stop anywhere on the way loses nothing. A list already kept here is never replaced by an old one: what an
     * older Tandem, put back for a while, added there comes after it. Blocking.
     */
    fun adopt() {
        val d = dir ?: return
        val old = WidgetStore.config.upNext
        val moved = moved(d)
        val own = SafeJson.read<PlayNextState>(File(d, OWN), json) { PlayNextState() }.list
        // An older Tandem wrote playnext.json without the list: it is as it last was here.
        val last = own ?: moved.takeIf { it.isNotEmpty() }
        if (waiting && state.list == null && last != null) {
            val made = synchronized(this) { state.copy(list = last).also { state = it } }
            if (!saved(d, made)) return
            waiting = false
        }
        if (old.isEmpty()) {
            // Nothing to move. A list that stood while an older file was read is written again with it, and one from a
            // backup, or from before there was a second copy, gets its copy.
            if (state.list != null && (waiting || own != state.list)) write()
            waiting = false
            return
        }
        val from = File(d, "widgets.json")
        val kept = File(d, KEPT)
        if (waiting) {
            val made = synchronized(this) { state.copy(list = old).also { state = it } }
            if (!saved(d, made)) return
        } else {
            // On the list already is on the list, whenever it was added; one taken off here and added again there is news.
            val new = old.filter { it !in moved && list.none { l -> l.same(it) } }.distinctBy { it.key to it.note }
            if (new.isNotEmpty()) {
                val made = synchronized(this) { state.copy(list = list + new).also { state = it } }
                if (!saved(d, made)) return
            }
        }
        if (from.isFile && !kept.exists() && runCatching { from.copyTo(kept) }.isFailure) return
        waiting = false
        WidgetStore.update { it.copy(upNext = emptyList()) }
    }

    private fun UpNextEntry.same(o: UpNextEntry) = key == o.key && note == o.note

    /** The entries that moved out of widgets.json already ([KEPT]): found there again, they are no news. */
    private fun moved(d: File): List<UpNextEntry> = SafeJson.read<WidgetConfig>(File(d, KEPT), json) { WidgetConfig() }.upNext

    fun update(change: (PlayNextState) -> PlayNextState) {
        Stores.app?.let(::init)
        val (before, after) = synchronized(this) { state.let { b -> b to change(b).also { state = it } } }
        if (after != before) write()
    }

    fun updateList(change: (List<UpNextEntry>) -> List<UpNextEntry>) = update { it.copy(list = change(it.list.orEmpty())) }

    /** Moves the entry at [from] to [to], the others closing up. */
    fun move(from: Int, to: Int) = updateList { l ->
        if (from !in l.indices || to !in l.indices) l else l.toMutableList().apply { add(to, removeAt(from)) }
    }

    private fun write() {
        val d = dir ?: return
        writer.execute { saved(d, state) }
    }

    /** The last write failed: what is in memory is newer than the files. */
    @Volatile private var unsaved = false

    /** Tries a write that failed once more, as Tandem goes to the background. */
    fun flush() { if (unsaved) write() }

    /** [save], or false with the old file as it was (a full or failing storage): the next change, or [flush], writes all of it again. */
    private fun saved(d: File, s: PlayNextState): Boolean = runCatching { save(d, s) }
        .onFailure { runCatching { android.util.Log.w("Tandem", "$FILE not written", it) } }.isSuccess.also { unsaved = !it }

    @Synchronized
    private fun save(d: File, s: PlayNextState) {
        put(d, FILE, s)
        if (s.list != null) put(d, OWN, PlayNextState(list = s.list))
    }

    private fun put(d: File, name: String, s: PlayNextState) {
        val tmp = File(d, "$name.tmp")
        tmp.writeText(json.encodeToString(s))
        check(tmp.renameTo(File(d, name))) { "$name not written" }
    }

    fun encode(s: PlayNextState): String = json.encodeToString(s)

    fun decode(text: String): PlayNextState = json.decodeFromString(text)
}
