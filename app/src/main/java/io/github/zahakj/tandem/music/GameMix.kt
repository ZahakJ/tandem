package io.github.zahakj.tandem.music

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.GameCompanion
import io.github.zahakj.tandem.GameSound
import io.github.zahakj.tandem.Sessions
import io.github.zahakj.tandem.data.MusicStore
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** How loud the player wants a game beside their music; [only]: not at all while the music plays. */
@Serializable
data class Mixed(val level: Float = 1f, val only: Boolean = false)

/**
 * The game's sound beside the player's own music: what they chose for each game, kept with the music's settings, and set
 * again (GameSound.kt) as the game comes, since a level there lasts only while the game is open. It belongs to the music:
 * with none on, and with "Only my music" also while it is paused, the game sounds as it was made. All on the main thread
 * but [started].
 */
object GameMix {
    /** The game played now, by its key, and the app it plays in. */
    data class Beside(val key: String, val pkg: String)

    var game by mutableStateOf<Beside?>(null)
        private set
    /** As [look] found it: a page and the controller's way through it always say the same. */
    private var can by mutableStateOf(false)

    /** Whether there is a game whose sound can be set: else no screen shows anything of it. */
    val offered: Boolean get() = game != null && can && Album.on
    private val chosen: Mixed get() = game?.let { MusicStore.prefs.sounds[it.key] } ?: Mixed()
    /** It was tried and the game keeps its own sound. */
    val refused: Boolean get() = game != null && GameSound.refused == game?.pkg
    val level: Float get() = if (refused) 1f else chosen.level
    val only: Boolean get() = !refused && chosen.only

    private val main = Handler(Looper.getMainLooper())
    /** Stand-ins for tests. */
    internal var possible: () -> Boolean = GameSound::possible
    internal var ask: (Context, String, Float) -> Unit = GameSound::set
    internal var isAt: (String) -> Float = GameSound::of
    internal var playing: (Context) -> Beside? = { ctx ->
        // Gone back to by Android's own list of apps, the companion beside it says which game it is.
        val c = GameCompanion.current()?.info?.value?.takeIf { !it.noGame }
        val key = Sessions.openKey(ctx) ?: c?.key; val pkg = if (Sessions.openKey(ctx) != null) Sessions.openApp(ctx) else c?.pkg?.ifEmpty { null }
        if (key != null && pkg != null && pkg != ctx.packageName) Beside(key, pkg) else null
    }
    internal var open: (String) -> Boolean = { pkg -> io.github.zahakj.tandem.RunningGames.list.any { it.pkg == pkg } }
    private var app: Context? = null

    /** A page or a menu with it opens. */
    fun look(ctx: Context) {
        see(ctx)
        if (game == null) return
        GameSound.look()
        main.removeCallbacks(again); main.postDelayed(again, LOOK_MS)
    }

    /**
     * Tandem's note of the game ends as Tandem comes to the front, also with the game still open behind it: then it stays the
     * game it was. One that has closed is let go, and gets its sound
     * back; so is an Android game, which Tandem doesn't see running, until it is started again or its companion names it.
     */
    private fun see(ctx: Context) {
        val now = playing(ctx)
        if (now != null) play(ctx, now) else { can = possible(); if (!unsure && game?.let { open(it.pkg) } == false) over() }
    }

    /** Nobody has looked yet whether the game is still open: as Tandem comes to the front the list of open ones is an old one. */
    private var unsure = false
    fun unsure() { unsure = true }

    /** The list of open games is new: one that isn't there has closed. */
    fun looked(ctx: Context) { unsure = false; if (game != null) see(ctx) }

    /** [g] is the game now; one before it has its own sound again. */
    internal fun play(ctx: Context, g: Beside) {
        app = ctx.applicationContext
        game?.let { if (it.pkg != g.pkg && isAt(it.pkg) != 1f) ask(ctx, it.pkg, 1f) }
        game = g; can = possible(); unsure = false
    }

    /** Sets the game's level; it can be heard again if it was off. */
    fun level(v: Float) = choose { Mixed((v.coerceIn(0f, 1f) * 100).roundToInt() / 100f) }

    /** "Only my music". Off, the game is heard, also when it had been turned all the way down. */
    fun only(on: Boolean) = choose { if (on) it.copy(only = true) else Mixed(it.level.takeIf { l -> l > 0f } ?: 1f) }

    private fun choose(to: (Mixed) -> Mixed) {
        val g = game ?: return
        // It couldn't be set the last time: another try with what is kept, which stays as the player chose it.
        if (refused) return follow()
        val v = to(chosen)
        MusicStore.update { it.copy(sounds = if (v == Mixed()) it.sounds - g.key else it.sounds + (g.key to v)) }
        follow()
    }

    /** The music began, paused or ended, or something was chosen: the game is set to what it should be now. */
    fun follow() {
        val g = game ?: return
        val ctx = app ?: return
        val to = heard(chosen, Album.on, Album.beside)
        if (isAt(g.pkg) != to && (to == 1f || possible())) ask(ctx, g.pkg, to)
    }

    private val again = Runnable { follow() }

    /** Tandem starts a game or brings it back. Only one in front can be set, and it takes a while to come. Any thread. */
    fun started(ctx: Context) {
        val a = ctx.applicationContext
        main.post { main.removeCallbacksAndMessages(LATER); for (ms in COMES_MS) main.postAtTime({ see(a); follow() }, LATER, android.os.SystemClock.uptimeMillis() + ms) }
    }

    /** No game runs any more. */
    fun over() {
        main.removeCallbacksAndMessages(LATER)
        val g = game ?: return
        val ctx = app ?: return
        if (isAt(g.pkg) != 1f) ask(ctx, g.pkg, 1f)
        game = null
    }

    /** How loud the game is to be. [on]: music is on; [plays]: the player hasn't paused it. Plain. */
    internal fun heard(m: Mixed, on: Boolean, plays: Boolean): Float = when {
        !on -> 1f
        m.only && plays -> 0f
        else -> m.level
    }

    private val LATER = Any()
    private val COMES_MS = longArrayOf(3_000, 6_000, 12_000, 25_000, 50_000)
    private const val LOOK_MS = 400L
}
