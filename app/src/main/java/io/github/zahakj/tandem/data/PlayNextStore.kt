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

/** What Play next keeps: games set aside with "Not now" and until when ([notNow]), and how many ideas show at once ([view]). */
@Serializable
data class PlayNextState(val notNow: Map<String, Long> = emptyMap(), val view: String = ONE) {
    companion object {
        const val ONE = "one"
        const val THREE = "three"
    }
}

/**
 * `playnext.json` in the app's files folder ([PlayNextState]). Compose state in memory, written atomically on a
 * background thread like the other stores; in Tandem's backups with the game data, never in a shared look.
 */
object PlayNextStore {
    const val FILE = "playnext.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = Executors.newSingleThreadExecutor()
    private var dir: File? = null

    var state by mutableStateOf(PlayNextState())
        private set

    fun init(ctx: Context) {
        if (dir != null) return
        dir = ctx.applicationContext.filesDir
        reload()
    }

    /** Reads playnext.json again (after a restore). Blocking. */
    fun reload() {
        val d = dir ?: return
        val s = SafeJson.read<PlayNextState>(File(d, FILE), json) { PlayNextState() }
        synchronized(this) { state = s }
    }

    fun update(change: (PlayNextState) -> PlayNextState) {
        val (before, snapshot) = synchronized(this) { state.let { b -> b to change(b).also { state = it } } }
        if (snapshot != before) write()
    }

    /** Writes what is in memory; while a draft of the look is open, with the ideas at once that are saved ([Draft]). */
    internal fun write() {
        val d = dir ?: return
        val kept = state.let { s -> Draft.savedIdeas?.let { s.copy(view = it) } ?: s }
        writer.execute {
            val text = json.encodeToString(kept)
            val tmp = File(d, "$FILE.tmp")
            tmp.writeText(text)
            tmp.renameTo(File(d, FILE))
        }
    }

    fun encode(s: PlayNextState): String = json.encodeToString(s)

    fun decode(text: String): PlayNextState = json.decodeFromString(text)
}
