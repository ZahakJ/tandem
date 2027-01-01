package io.github.zahakj.tandem.data

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.music.Again
import io.github.zahakj.tandem.music.TuneRef
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Where the player was: what they listened to ([from], see [io.github.zahakj.tandem.music.From]), the song and how far in. */
@Serializable
data class MusicPlace(val from: String, val tune: TuneRef? = null, val own: String? = null, val ms: Long = 0)

/** The music app's settings and what the player made in it. The songs themselves are read from their files (MusicLib). */
@Serializable
data class MusicPrefs(
    /** Folders with songs besides the music folder (ui/Sound.kt, Music.dir). */
    val folders: List<String> = emptyList(),
    /** Favorite songs, the newest last. */
    val loved: List<TuneRef> = emptyList(),
    /** The album goes on when a game starts, and with the screen off. */
    val inGames: Boolean = false,
    val screenOff: Boolean = false,
    /** While music is on, its cover stands small outside the music app (ui/MusicSign.kt). */
    val sign: Boolean = true,
    /** How loud, 0..1; and behind a game, where it is a level of its own. */
    val level: Float = 0.8f,
    val gameLevel: Float = 0.5f,
    val shuffle: Boolean = false,
    val again: Again = Again.Off,
    val place: MusicPlace? = null,
    /** The album that starts with a game: the game's key to what plays ([MusicPlace.from]). */
    val games: Map<String, String> = emptyMap(),
    /** How loud a game is beside the music, by its key (music/GameMix.kt). */
    val sounds: Map<String, io.github.zahakj.tandem.music.Mixed> = emptyMap(),
) {
    /** As read from a file, which can be a backup somebody wrote in: every level from 0 to 1, and a soundtrack that is still there. */
    fun within() = copy(place = place?.copy(own = io.github.zahakj.tandem.audio.Tracks.now(place.own)), level = level.coerceIn(0f, 1f), gameLevel = gameLevel.coerceIn(0f, 1f), sounds = sounds.mapValues { (_, m) -> m.copy(level = m.level.coerceIn(0f, 1f)) })
}

/** `music.json` in the app's files folder, written like [HomeStore]. */
object MusicStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val writer = SafeSave.writer()
    private var dir: File? = null

    var prefs by mutableStateOf(MusicPrefs())
        private set

    @Synchronized fun init(ctx: Context) {
        if (dir != null) return
        dir = ctx.applicationContext.filesDir
        reload()
    }

    /** Reads music.json again (after a restore). Blocking. */
    fun reload() {
        val d = dir ?: return
        val p = SafeJson.read<MusicPrefs>(File(d, FILE), json) { MusicPrefs() }.within()
        synchronized(this) { prefs = p }
    }

    fun update(change: (MusicPrefs) -> MusicPrefs) {
        Stores.app?.let(::init)
        val now = synchronized(this) { change(prefs).also { if (it == prefs) return; prefs = it } }
        val d = dir ?: return
        writer.execute { SafeSave.text(File(d, FILE), writer) { json.encodeToString(now) } }
    }

    fun encode(p: MusicPrefs): String = json.encodeToString(p)

    const val FILE = "music.json"
}
