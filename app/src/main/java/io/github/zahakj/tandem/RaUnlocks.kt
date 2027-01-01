package io.github.zahakj.tandem

import io.github.zahakj.tandem.ui.Sounds
import io.github.zahakj.tandem.ui.Toasts
import io.github.zahakj.tandem.ui.raDateMs
import io.github.zahakj.tandem.ui.raVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What RetroAchievements gave during a game, said once on the way back (Steam's: SteamAchievements.afterSession). The
 * game's progress is asked for as its page would ask, a moment after the return and once more if nothing was there
 * yet: an emulator sends an unlock at once, but a slow line can bring it later. Nothing runs while a game does.
 */
object RaUnlocks {
    private val LOOKS_MS = longArrayOf(4_000, 40_000)
    private const val SHOW_MS = 4200L
    /** The handheld's clock and the service's needn't agree to the second. */
    private const val SLACK_MS = 60_000L

    private var job: Job? = null
    private val said = HashSet<Int>()

    /** Those of [p] earned since [start], the oldest first. The same one is never told twice ([said]). */
    internal fun fresh(p: RetroAchievements.Progress, start: Long, said: Set<Int>): List<RetroAchievements.Achievement> =
        p.achievements.filter { it.earned && it.id !in said && raDateMs(it.earnedAt) >= start - SLACK_MS }.sortedBy { raDateMs(it.earnedAt) }

    /** [key]'s game, started at [start], was just left. Main thread. */
    fun afterSession(ctx: android.content.Context, key: String, start: Long) {
        if (!RetroAchievements.enabled || NetGate.closed) return
        job?.cancel()
        job = MainScope().launch {
            for (wait in LOOKS_MS) {
                delay(wait)
                // Another game is up: this is no time to say anything, and its own return comes.
                if (Sessions.openKey(ctx) != null) return@launch
                val game = Libraries.byKey(key) ?: continue
                val p = withContext(Dispatchers.Default) { runCatching { RetroAchievements.progress(game, 0) }.getOrNull() } ?: continue
                val new = fresh(p, start, said)
                if (new.isEmpty()) continue
                said += new.map { it.id }
                raVersion++
                Sounds.goodNews()
                val text = if (new.size == 1) Tx.s(R.string.achievements_new, new[0].title) else Tx.p(R.plurals.achievements_new_many, new.size, new.size, game.title)
                Toasts.show(text, SHOW_MS, icon = new.last().badgeUrl.ifBlank { null })
                return@launch
            }
        }
    }
}
