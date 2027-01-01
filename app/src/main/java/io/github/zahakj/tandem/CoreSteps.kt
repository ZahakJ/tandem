package io.github.zahakj.tandem

import android.content.Context
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What is left to do once Tandem got RetroArch for somebody: it comes without the cores that play their games, and a
 * game then opens to a black screen that says nothing. Without root nobody can tell whether a core is there, so this
 * keeps in mind which systems RetroArch was got for and when the steps were shown (ui/CoreStepsPanel.kt):
 * once on the home, once more in place of the first game that would need them, and from Start for as long as they are due.
 */
object CoreSteps {
    /** What is known of it, kept in a file of its own. */
    data class State(
        /** The systems RetroArch was got for whose games nobody has played in it yet. */
        val systems: Set<String> = emptySet(),
        /** The steps came up by themselves, or were seen where RetroArch was got. */
        val told: Boolean = false,
        /** They stood in the way of a game once. */
        val held: Boolean = false,
        /** RetroArch was opened from them. */
        val opened: Boolean = false,
    ) {
        /** RetroArch is in for [more]. */
        fun got(more: Collection<String>) = if (systems.containsAll(more)) this else State(systems + more)

        /** A game of [system] was really played in it: its core is there. */
        fun played(system: String) = (systems - system).let { if (it.isEmpty()) State() else copy(systems = it) }

        /** The first game of [system] that would open to a black screen. */
        fun holds(system: String) = system in systems && !held && !opened
    }

    private const val FILE = "retro_cores"
    /** Shorter than this, it may have been the black screen. */
    const val PLAYED_S = 120L

    var state by mutableStateOf(State())
        private set
    @Volatile private var read = false

    /** Reads what was kept; nothing after the first time. */
    @Synchronized fun load(ctx: Context) {
        if (read) return
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        state = State(p.getStringSet("systems", null).orEmpty().toSet(), p.getBoolean("told", false), p.getBoolean("held", false), p.getBoolean("opened", false))
        read = true
    }

    @Synchronized private fun change(ctx: Context, to: (State) -> State) {
        load(ctx)
        val now = to(state)
        if (now == state) return
        state = now
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putStringSet("systems", now.systems).putBoolean("told", now.told).putBoolean("held", now.held).putBoolean("opened", now.opened).apply()
    }

    fun got(ctx: Context, systems: Collection<String>) = change(ctx) { it.got(systems) }
    fun told(ctx: Context) = change(ctx) { if (it.systems.isEmpty()) it else it.copy(told = true) }
    fun held(ctx: Context) = change(ctx) { it.copy(told = true, held = true) }
    fun opened(ctx: Context) = change(ctx) { if (it.systems.isEmpty()) it else it.copy(told = true, opened = true) }
    fun done(ctx: Context) = change(ctx) { State() }

    /** [key]'s game was played for [seconds]. */
    fun played(ctx: Context, key: String, seconds: Long) {
        load(ctx)
        if (seconds < PLAYED_S || state.systems.isEmpty()) return
        val game = Libraries.games.firstOrNull { it.key == key } ?: return
        if (game.platform.playerFor(game)?.let(RetroArchCores::core) != null) change(ctx) { it.played(game.platform.id) }
    }

    /** The systems with games here that RetroArch was got for and still plays, but for those whose core is known to be there. */
    fun systems(libs: List<PlatformLibrary>, due: Set<String> = state.systems): List<Platform> =
        if (due.isEmpty() || !BuildConfig.PICTURES && !Emulators.isInstalled(Platforms.RETROARCH)) emptyList()
        else libs.filter { l -> l.platform.id in due && l.games.firstOrNull()?.let { waits(l.platform, l.platform.playerFor(it)) } == true }.map { it.platform }

    /** [p]'s games play in RetroArch, by [player] or for want of any (with root, one whose core is missing is no player), and its core isn't known to be there. */
    internal fun waits(p: Platform, player: LaunchSpec?): Boolean = (if (player != null) listOf(player) else p.allPlayers).any { RetroArchCores.core(it) != null && RetroArchCores.there(it) != true }

    /** [plan] would be the first to open RetroArch without its core, as far as anybody can tell. */
    fun holds(ctx: Context, plan: Launcher.Plan): Boolean {
        load(ctx)
        return state.holds(plan.game.platform.id) && RetroArchCores.core(plan.spec) != null && RetroArchCores.there(plan.spec) != true
    }
}
