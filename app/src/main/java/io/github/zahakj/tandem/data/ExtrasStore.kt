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
 * Settings for motion flair (floating titles), the Recently played strip and the built-in apps, kept apart from the
 * library settings so they never collide with theme changes.
 */
@Serializable
data class ExtrasSettings(
    /** Logos, icons and titles float gently and rise in when they change. */
    val floating: Boolean = true,
    /** 0 = subtle, 1 = normal, 2 = lively. */
    val intensity: Int = 1,
    /** The icon grid's Recently played strip: "button" (L2 shows it), "always" or "off". */
    val recentStrip: String = "button",
    /** Show a name under the highlighted icon when icon labels are off. */
    val focusLabels: Boolean = true,
    /** Coming Home while a game runs lands on the Resume page left of the icon grid. */
    val resumeLanding: Boolean = true,
    /** With no game running, the icon grid's wide first card shows the last games played (L2 / R2 step through them). */
    val continueCard: Boolean = true,
    /** L2 / R2 on that card flip through the recent games; off, it shows only the last one and L2 / R2 keep their home meaning. */
    val continueFlip: Boolean = true,
    /** A light tick from the motor on every highlight move: "off", "light" or "firm" (ui/Feel.kt). */
    val feelMoves: String = "light",
    /** Animated pictures (GIF, animated WebP) on tiles play "always", only while "focused", or never ("off"). */
    val animatedArt: String = "always",
    /** When each system bar button (ui/SystemBar.kt) was last opened, by its id (epoch ms). Only in the file: read [ExtrasStore.barSeen]. */
    val barSeen: Map<String, Long> = emptyMap(),
)

/** Notes the Journal keeps: per session ("<game key>@<start ms>") and per game (game key). */
@Serializable
data class JournalNotes(
    val sessions: Map<String, String> = emptyMap(),
    val games: Map<String, String> = emptyMap(),
)

/** When each of Tandem's trophies was first earned (TrophyList ids, epoch ms). */
@Serializable
data class TrophyRecord(val unlocked: Map<String, Long> = emptyMap())

/** `extras.json` (settings) and `journal.json` (notes) in the app's files folder, written like [HomeStore]. */
object ExtrasStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = Executors.newSingleThreadExecutor()
    private var dir: File? = null

    var settings by mutableStateOf(ExtrasSettings())
        private set
    /**
     * [ExtrasSettings.barSeen], kept apart from [settings] (empty there): it changes in the frame a button of the bar opens its
     * place, and everything that reads any of the settings, closed Settings among it, was composed again for it.
     */
    var barSeen by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    /** The settings with everything the file holds. */
    val saved: ExtrasSettings get() = synchronized(this) { settings.copy(barSeen = barSeen) }
    var notes by mutableStateOf(JournalNotes())
        private set
    var trophies by mutableStateOf(TrophyRecord())
        private set

    @Synchronized fun init(ctx: Context) {
        if (dir != null) return
        val d = ctx.applicationContext.filesDir
        dir = d
        reload()
    }

    /** Reads extras.json, journal.json and trophies.json again (after a restore). Blocking. */
    fun reload() {
        val d = dir ?: return
        val s = SafeJson.read<ExtrasSettings>(File(d, "extras.json"), json) { ExtrasSettings() }
        val n = SafeJson.read<JournalNotes>(File(d, "journal.json"), json) { JournalNotes() }
        val t = SafeJson.read<TrophyRecord>(File(d, "trophies.json"), json) { TrophyRecord() }
        synchronized(this) { settings = s.copy(barSeen = emptyMap()); barSeen = s.barSeen; notes = n; trophies = t }
    }

    fun update(change: (ExtrasSettings) -> ExtrasSettings) {
        Stores.app?.let(::init)
        synchronized(this) { settings = change(settings).copy(barSeen = emptyMap()) }
        save()
    }

    /** The button [id] of the system bar was opened [now]. */
    fun seen(id: String, now: Long) {
        Stores.app?.let(::init)
        synchronized(this) { barSeen = barSeen + (id to now) }
        save()
    }

    private fun save() { if (!Draft.on) write("extras.json", json.encodeToString(saved)) }

    fun updateNotes(change: (JournalNotes) -> JournalNotes) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) { change(notes).also { notes = it } }
        write("journal.json", json.encodeToString(snapshot))
    }

    fun updateTrophies(change: (TrophyRecord) -> TrophyRecord) {
        Stores.app?.let(::init)
        val snapshot = synchronized(this) { change(trophies).also { trophies = it } }
        write("trophies.json", json.encodeToString(snapshot))
    }

    private fun write(name: String, text: String) {
        val d = dir ?: return
        writer.execute {
            val tmp = File(d, "$name.tmp")
            tmp.writeText(text)
            tmp.renameTo(File(d, name))
        }
    }
}
