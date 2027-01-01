package io.github.zahakj.tandem.ui

import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GameMeta
import io.github.zahakj.tandem.data.GameStatus
import io.github.zahakj.tandem.data.HomeStore
import io.github.zahakj.tandem.data.HowFar
import io.github.zahakj.tandem.data.JournalDays
import io.github.zahakj.tandem.data.OwnMark
import io.github.zahakj.tandem.data.OwnStore
import io.github.zahakj.tandem.data.Store
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * How far along a game is, as its page and its details say and draw it: the [lead], one quieter line, and how much of the
 * way to the peak is land already. A mark the player set is in one of the two lines until the game is finished; one set
 * after that is, too.
 */
internal class GameWay(
    val lead: String, val quiet: String?,
    /** How much of the way is played, 0..1; null where that isn't known: there are words then, and no way ahead. */
    val part: Float?,
    val end: End,
    /** Steps still to come, and when each step done came (epoch ms). */
    val ahead: Int = 0, val steps: List<Long> = emptyList(),
    /** The [lead] says a share of the story that is known, not estimated: it stands large, and the time under it. */
    val share: Boolean = false,
) {
    /** What stands on the peak: nothing where its place is only an estimate. */
    enum class End { None, Flag, Reached }

    companion object {
        /** Over the usual time nobody knows where the end is: near, and still ahead. */
        private const val PAST = 0.9f

        fun of(m: GameMeta, story: GameFeats.Story?, mark: OwnMark?, pace: Float, today: LocalDate): GameWay? {
            val said = mark?.words?.takeIf { it.isNotBlank() }
            val own = said?.let { Tx.s(R.string.howfar_your_mark, it) }
            val usual = HowFar.usual(m)
            val steps = story?.steps
            if (HowFar.finished(m)) {
                val day = m.finishedAt.takeIf { it > 0 }?.let { JournalDays.dayOf(it, JournalData.zone) }
                // A mark from the way there has done its work; one set since is about playing it again.
                val again = own.takeIf { mark != null && (m.finishedAt <= 0 || mark.at > m.finishedAt) }
                return GameWay(day?.let { Tx.s(R.string.howfar_finished_on, PlayPageText.date(it, today)) } ?: Tx.s(R.string.howfar_finished), again, 1f, End.Reached, steps = story?.at.orEmpty())
            }
            if (steps != null && steps.done > 0) {
                val lead = if (steps.through) Tx.s(R.string.howfar_story_done) else Tx.s(R.string.howfar_story, HowFar.percent(steps.done / steps.all.toFloat()))
                val quiet = own ?: usual?.takeIf { !steps.through }?.let(HowFar::usually)
                return GameWay(lead, quiet, steps.done / steps.all.toFloat(), if (steps.through) End.Reached else End.Flag, (steps.all - steps.done - 1).coerceAtLeast(0), story?.at.orEmpty(), share = !steps.through)
            }
            val part = HowFar.progress(m, steps, mark?.mark, pace) ?: PAST.takeIf { HowFar.past(m, pace) }
            if (said != null) return GameWay(said, usual?.takeIf { m.status != GameStatus.Endless.id }?.let(HowFar::usually), part, End.None)
            if (HowFar.past(m, pace)) return usual?.let { GameWay(HowFar.most(it), null, PAST, End.None) }
            if (part == null) return null
            return GameWay(Tx.s(R.string.howfar_about, HowFar.percent(part)), HowFar.left(m, pace)?.let { HowFar.aboutLeft(it, own = pace != 1f) }, part, End.None)
        }

        fun of(key: String, m: GameMeta, today: LocalDate = PlayPageData.today()): GameWay? =
            of(m, GameFeats.stories[key], OwnStore.data.marks[key], GamePace.now, today)
    }
}

/** The player's pace over all their games ([HowFar.pace]), worked out off the main thread when what it comes from changes. */
internal object GamePace {
    var now by mutableFloatStateOf(1f)
        private set

    suspend fun follow() = snapshotFlow { Store.meta to HomeStore.sessions }.conflate().collect { (metas, sessions) ->
        now = withContext(Dispatchers.Default) { HowFar.pace(metas, sessions) }
        // A library being filled changes many times a second.
        delay(500)
    }
}
