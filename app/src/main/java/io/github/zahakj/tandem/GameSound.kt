package io.github.zahakj.tandem

import android.content.Context
import android.os.IBinder
import android.util.Log
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableFloatStateOf
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zahakj.tandem.access.Access
import io.github.zahakj.tandem.access.Handheld
import io.github.zahakj.tandem.access.HelperLink
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * How loud the game is, beside the music: 1 as the game made it, 0 is "only my music". For the screens:
 *
 *     if (GameSound.possible()) …               // else there is nothing to show: no such row
 *     GameSound.of(pkg)                          // Compose state, 0 to 1
 *     GameSound.set(ctx, pkg, 0.4f)              // at once and from any thread; a slider may call it at each step
 *     GameSound.look()                           // as a page with it opens: what is really so
 *
 * It is the handheld's own device access that does it (access/GameLevel.kt), so it is possible only where that is on. It
 * lasts for as long as the game is open, and never longer than Tandem or that access. A game Tandem may not or cannot
 * set goes back to 1 here too, and [refused] says so.
 */
object GameSound {
    private const val TAG = "Tandem"

    var game by mutableStateOf<String?>(null)
        private set
    private var level by mutableFloatStateOf(1f)
    /** The app whose sound could not be set, the last time it was tried. */
    var refused by mutableStateOf<String?>(null)
        private set

    private val worker by lazy { Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "tandem-game-sound").apply { isDaemon = true } } }
    private val wish = AtomicReference<Pair<String, Float>?>(null)
    @Volatile private var keeper: GameSoundKeeper? = null
    /** The helper whose end is listened for; and whether it keeps a game turned down now. Only [worker] has to do with them. */
    private var heard: IBinder? = null
    private var held = false
    private var later: java.util.concurrent.ScheduledFuture<*>? = null
    private var tries = 0

    /** Whether a game's sound can be set on this handheld, as it is set up now. Cheap; any thread. */
    fun possible(): Boolean = Access.rests() && Access.leaving == null && Handheld.ready()

    fun of(pkg: String?): Float = if (pkg != null && pkg == game) level else 1f

    /** The game [pkg], in front, at [to] (0 to 1). Only an app Tandem knows as one that plays its games. */
    fun set(ctx: Context, pkg: String, to: Float) {
        val app = ctx.applicationContext
        val v = if (to.isNaN()) 1f else to.coerceIn(0f, 1f)
        game = pkg; level = v
        // Only the last of many steps is asked for.
        if (wish.getAndSet(pkg to v) == null) worker.execute {
            val (p, l) = wish.getAndSet(null) ?: return@execute
            val ok = (l == 1f || possible() && known(app, p)) && keeper(app).put(p, l)
            held = ok && l < 1f
            if (held) hear(app) else if (!ok) { if (l < 1f) Log.w(TAG, "The game's sound couldn't be set"); again(app) }
            if (wish.get() == null) { refused = p.takeIf { !ok && l < 1f }; level = if (ok) l else 1f }
        }
    }

    /** What is really so: a game that closed took its level along. */
    fun look() = worker.execute { if (wish.get() == null) game?.let { g -> if (of(g) < 1f) settle(g) } }

    private fun settle(g: String) {
        val now = runCatching { Handheld.link()?.levelOf(g) }.getOrNull() ?: 1f
        if (wish.get() == null && game == g) { level = now; held = now < 1f }
    }

    /** With Tandem's process: gives back what an earlier one left, as soon as device access is there. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        Handheld.whenUp { worker.execute { restore(app) } }
    }

    /** Tandem starts a game in [pkg], or brings it back. */
    internal fun launched(ctx: Context, pkg: String) {
        ours += pkg
        if (game == null) return
        worker.execute { if (game == pkg) settle(pkg) else if (keeper(ctx.applicationContext).put(pkg, 1f) && wish.get() == null) { game = pkg; level = 1f; held = false } }
    }

    /** Every game has its own sound again, before the way to do it is given up. Blocking, a few seconds at most. */
    internal fun letGo(ctx: Context) {
        val done = worker.submit { wish.set(null); level = 1f; held = false; if (!keeper(ctx.applicationContext).give()) again(ctx.applicationContext) }
        runCatching { done.get(4, java.util.concurrent.TimeUnit.SECONDS) }
    }

    /**
     * Gives back what is noted, unless a helper keeps it so right now. After a helper that ended nothing is turned down again
     * by itself: the game may have been closed and opened since, and would be silent for no reason anybody sees.
     */
    private fun restore(app: Context) {
        if (held) return
        if (keeper(app).give()) { tries = 0; if (wish.get() == null) level = 1f } else again(app)
    }

    /** Another try in a while, for as long as something is noted. */
    private fun again(app: Context) {
        if (keeper(app).noted() == null || later?.isDone == false) return
        later = worker.schedule({ later = null; restore(app) }, AGAIN_S[tries.coerceAtMost(AGAIN_S.lastIndex)], java.util.concurrent.TimeUnit.SECONDS)
        tries++
    }

    private fun ended(app: Context) { heard = null; held = false; restore(app) }

    private fun hear(app: Context) {
        val b = Handheld.link()?.binder ?: return ended(app)
        if (b === heard) return
        heard = b
        runCatching { b.linkToDeath({ worker.execute { if (heard === b) ended(app) } }, 0) }.onFailure { ended(app) }
    }

    /** The apps Tandem started a game in since it began: also Android games, which no list of emulators has. */
    private val ours: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Whether [pkg] is an app Tandem plays a game in; the helper has its own rules besides (access/GameLevel.kt). */
    internal fun known(ctx: Context, pkg: String) = pkg != ctx.packageName &&
        (pkg in RunningGames.emulatorPackages() || pkg in SleepFreeze.launchedIn(ctx) || pkg in ours || pkg == Sessions.openApp(ctx))

    private fun keeper(ctx: Context) = keeper ?: synchronized(this) {
        keeper ?: GameSoundKeeper(File(ctx.noBackupFilesDir, "game-sound")) { g, l -> helper()?.level(g, l) == true }.also { keeper = it }
    }

    private fun helper(): HelperLink? = Access.helper()
    private val AGAIN_S = longArrayOf(2, 5, 15, 60, 300)
}

/**
 * The promise that a game gets its sound back: its app is on disk before its level is changed and stays there until it is
 * back at 1, so what a crash or a kill of both Tandem and its helper leaves is given back by the next start. [note] is never
 * in a backup. [ask] the helper: whether that is so now. Blocking.
 */
internal class GameSoundKeeper(private val note: File, private val ask: (game: String, level: Float) -> Boolean) {
    /** [game] at [level], and no other any more. False: it is not, and has its own sound. */
    @Synchronized fun put(game: String, level: Float): Boolean {
        if (noted().let { it != null && it != game } && !give()) return false
        if (level == 1f) return give()
        // No note, no level.
        if (noted() != game && !write(game)) return false
        if (said(game, level)) return true
        give()
        return false
    }

    /** Whatever is noted is given back. True when nothing is left. */
    @Synchronized fun give(): Boolean {
        val g = noted() ?: return true
        if (!said(g, 1f)) return false
        note.delete()
        return true
    }

    fun noted(): String? = runCatching { note.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null } }.getOrNull()

    private fun said(game: String, level: Float) = runCatching { ask(game, level) }.getOrDefault(false)

    private fun write(game: String) = runCatching {
        val tmp = File(note.path + ".tmp")
        FileOutputStream(tmp).use { it.write(game.toByteArray()); it.fd.sync() }
        check(tmp.renameTo(note))
    }.isSuccess
}
