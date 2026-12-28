package io.github.zahakj.tandem.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * The icons of a zoom, a few a frame. L1 / R1 changes the size of every icon at once and brings in new ones; composed and
 * measured together they took three frames' time in the very first one. So the grid's places change at once (GridGlide.kt)
 * and the icons follow: one that was there is drawn from the size it had, scaled, which on its way is what it looks like
 * anyway, and one that comes in from past the edge is made on its way there. Nearest the highlight first, but one that is about
 * to show never waits: no place on the screen is ever empty for it.
 */

/** Which icons still have the size from before ([M]: what they are laid out by). One for each grid. */
internal class TileTurns<M : Any>(private val scope: CoroutineScope) {
    /** One icon: [has] is what it is laid out by now, null for one not made yet. */
    inner class Turn(var has: M?) {
        var tick by mutableIntStateOf(0)
        var want: M? = has
        var far = 0
        var shows: () -> Boolean = { false }
        fun take() { has = want; tick++ }
    }

    private val waiting = ArrayList<Turn>()
    private var job: Job? = null
    /** How many wait (tests). */
    internal val left: Int get() = waiting.size

    /** [t] is laid out by [want] when its turn comes; [far]: how many slots from the highlight; [shows]: whether its place is on the screen by the next frame. */
    fun ask(t: Turn, want: M, far: Int, shows: () -> Boolean = { false }) {
        t.want = want; t.far = abs(far); t.shows = shows
        if (t !in waiting) waiting += t
        if (job?.isActive != true) job = scope.launch {
            while (waiting.isNotEmpty()) withFrameNanos { next().forEach { it.take() } }
        }
    }

    fun drop(t: Turn) { waiting.remove(t) }

    /** The next few: every one that isn't there yet and is about to show, however many; then the others not there yet, then the ones that only change size. */
    internal fun next(): List<Turn> {
        val due = waiting.filter { it.has == null && it.shows() }
        val now = due + (waiting - due.toSet()).sortedWith(compareBy({ it.has != null }, { it.far })).take((EACH - due.size).coerceAtLeast(0))
        waiting.removeAll(now.toSet())
        return now
    }

    companion object {
        /** Icons a frame. Four made a whole frame's work of it: fewer long frames, but more late ones. */
        const val EACH = 2
    }
}

@Composable
internal fun <M : Any> rememberTileTurns(): TileTurns<M> { val scope = rememberCoroutineScope(); return remember { TileTurns(scope) } }

/**
 * What the icon composed here is laid out by: [now], or while [zooming] what it had until its turn comes, null when it
 * has not been made yet. [first]: it doesn't wait (the highlighted one, whose ring is drawn by its size). [shows]: whether its
 * place is on the screen by the next frame, where nothing may be missing.
 */
@Composable
internal fun <M : Any> TileTurns<M>.turnOf(now: M, zooming: Boolean, first: Boolean, far: Int, shows: () -> Boolean): M? {
    val t = remember { Turn(if (zooming && !first && !shows()) null else now) }
    t.tick
    val waits = zooming && !first
    val has = if (waits) t.has else now
    SideEffect {
        if (!waits) { t.has = now; drop(t) } else if (t.has !== now) ask(t, now, far, shows)
    }
    androidx.compose.runtime.DisposableEffect(t) { onDispose { drop(t) } }
    return has
}

/**
 * The corner of an icon [had] wide in a grid whose icons are [now] wide with this [corner]. The very same for every size of
 * grid it waits in: rounded a hair apart, each icon would be composed again for it.
 */
internal fun cornerAt(had: Dp, now: Dp, corner: Dp): Dp = had * (Math.round(corner / now * 1000f) / 1000f)

/** An icon laid out [had] wide in a place [now] wide, drawn at the size of its place. */
internal fun Modifier.asWide(had: Dp, now: Dp): Modifier = layout { m, _ ->
    val p = m.measure(Constraints())
    val s = now.roundToPx()
    layout(s, s) {
        if (had == now) p.place(0, 0)
        else p.placeWithLayer((s - p.width) / 2, (s - p.height) / 2) { scaleX = now / had; scaleY = scaleX }
    }
}
