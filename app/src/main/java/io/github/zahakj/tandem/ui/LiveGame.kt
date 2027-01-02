package io.github.zahakj.tandem.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.RunningGame
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.delay

/*
 * A game running now, the same everywhere it shows (the Console's card and hero, the Resume page, Now playing, the
 * switcher, the bottom screen): a mint dot with a slow pulse, how long it has been open, and Close on Y as a hint that
 * turns into its own question when pressed once (press twice: closing loses what isn't saved). No floating ✕.
 */

/**
 * The pulse of a game running now: a dot with a ring that swells and fades every 1.6 s. Drawn from Ambient's clock in
 * the draw phase, so it recomposes nothing, rests with the rest of the ambient motion when Tandem is idle and stands
 * still with Reduce motion.
 */
@Composable
fun LiveDot(modifier: Modifier = Modifier, size: Dp = 9.dp, color: Color = Palette.Mint) {
    val moving = rememberAmbient() && !Store.settings.reduceMotion
    Box(
        modifier.size(size).drawBehind {
            val r = this.size.minDimension / 2f
            if (moving) {
                val t = Ambient.loop(1600)
                drawCircle(color.copy(alpha = 0.55f * (1f - t)), r * (1f + 1.5f * t))
            }
            drawCircle(color, r)
        },
    )
}

/**
 * How long [r] has been open, "42:13", counting up once a second while something shows it; once Tandem has settled
 * (nothing pressed for a while, Ambient) once a minute as "42 min", so an idle home draws nothing per second. Null when
 * the start is unknown (an emulator opened outside Tandem).
 */
@Composable
fun rememberRunClock(r: RunningGame): String? {
    if (r.since <= 0) return null
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val settled = Ambient.settled
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(r.pkg, r.since, settled, owner) {
        owner.everyWhileShown({ if (settled) 60_000L - now % 60_000L else 1_000L - now % 1_000L }, now = true) { now = System.currentTimeMillis() }
    }
    val ms = (now - r.since).coerceAtLeast(0)
    return if (settled) formatPlayLong(ms / 1000) else io.github.zahakj.tandem.monitor.NowPlaying.clock(ms)
}

/**
 * Close for a game running now, on Y pressed twice wherever the game is highlighted on a home (App.kt, the Resume page,
 * Now playing). While a [CloseHint] for the game is on screen the question is asked there, in the hint; otherwise a
 * toast asks it.
 */
object RunningClose {
    private val confirm = PressTwice()
    /** Games whose Close hint is on screen now, counted (both screens can show one). */
    private val shown = mutableStateMapOf<String, Int>()
    /** Those of them that stand in a page itself, not in the row beside it. */
    private val placed = mutableStateMapOf<String, Int>()
    /** Those in the home's corner strip ([HomeCorners]). */
    private val cornered = mutableStateMapOf<String, Int>()

    /** True from the first press until the window for the second runs out. */
    fun armed(pkg: String): Boolean = confirm.armed == pkg

    fun press(ctx: android.content.Context, r: RunningGame) {
        val prompt = if (asksInHint(r.pkg)) null else Tx.s(R.string.home_resume_close_again, r.game?.title ?: r.appName)
        if (!confirm.press(r.pkg, prompt)) { if (prompt == null) Sounds.move(); return }
        closeRunning(ctx, r) { Nav.focusTick++ }
    }

    /**
     * The running game that Y closes with [game] highlighted, asked by the key and by the hints alike: on the home with
     * nothing open over it. A tile of the icon grid has its own menu on Y, running or not.
     */
    fun byY(game: Game?): RunningGame? = runningOf(game)?.takeIf {
        Nav.route == Route.Home && FolderPopup.route == null && !IconGrid.folderStands && !(IconGrid.enabled && FocusMemory.onGridTile)
    }

    /** Forgets a first press (a screenshot starting afresh). */
    internal fun cancel() = confirm.cancel()

    internal fun showing(pkg: String, on: Boolean, home: Boolean = true, corner: Boolean = false) {
        for (m in listOfNotNull(shown, placed.takeIf { home }, cornered.takeIf { corner })) {
            val n = (m[pkg] ?: 0) + if (on) 1 else -1
            if (n > 0) m[pkg] = n else m.remove(pkg)
        }
    }

    /** The page has a Close for the game where the game is. */
    internal fun onHome(pkg: String): Boolean = (placed[pkg] ?: 0) > 0

    /** The home's corner strip has one. */
    internal fun inCorner(pkg: String): Boolean = (cornered[pkg] ?: 0) > 0

    /** The question has a hint to stand in: no toast asks it. */
    internal fun asksInHint(pkg: String): Boolean = (shown[pkg] ?: 0) > 0

    /** The game being closed now: from the press until it has gone, so its card can answer at once: the emulator takes
     * half a second or more to go (FocusCard's going). */
    var leaving by mutableStateOf<String?>(null)
        private set
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    internal fun leaves(pkg: String) { leaving = pkg }

    /** The close is over. [gone]: its card is on its way out and stays as it is till then; else it comes back up. */
    internal fun left(pkg: String, gone: Boolean) {
        val over = Runnable { if (leaving == pkg) leaving = null }
        if (gone) main.postDelayed(over, 450) else over.run()
    }

    const val WINDOW_MS = PressTwice.WINDOW_MS
}

/**
 * The pill of a close that asks to be pressed again. While [armed] it fills with a dark peach and its outline is the
 * time left to answer: whole at first, then drawing in evenly from both sides to the middle of the top edge. Nothing is
 * drawn inside, so it never meets the button's badge or the words, and it reads the same in either direction.
 */
@Composable
internal fun Modifier.closingPill(armed: Boolean): Modifier {
    val left = rememberTimeLeft(armed)
    val asked = animateFloatAsState(if (armed) 1f else 0f, Motion.timed(if (armed) 140 else 220), label = "close-asked")
    val peach = Palette.Peach
    val fill = lerp(peach, Palette.NightDeep, 0.72f)
    return drawWithCache {
        val line = 2.dp.toPx()
        val h = size.height - line
        val r = min(BarCorner.toPx() - line / 2f, h / 2f)
        val (l, t, w) = Triple(line / 2f, line / 2f, size.width - line)
        // Clockwise from the middle of the bottom edge, so half way along is the middle of the top.
        val rim = Path().apply {
            moveTo(l + w / 2f, t + h)
            lineTo(l + r, t + h)
            arcTo(Rect(l, t + h - 2 * r, l + 2 * r, t + h), 90f, 90f, false)
            arcTo(Rect(l, t, l + 2 * r, t + 2 * r), 180f, 90f, false)
            arcTo(Rect(l + w - 2 * r, t, l + w, t + 2 * r), 270f, 90f, false)
            arcTo(Rect(l + w - 2 * r, t + h - 2 * r, l + w, t + h), 0f, 90f, false)
            close()
        }
        val measure = PathMeasure().apply { setPath(rim, false) }
        val part = Path()
        val stroke = Stroke(line, cap = StrokeCap.Round)
        onDrawBehind {
            val a = asked.value
            if (a <= 0f) return@onDrawBehind
            drawRoundRect(fill.copy(alpha = 0.94f * a), cornerRadius = CornerRadius(BarCorner.toPx()))
            drawPath(rim, peach.copy(alpha = 0.22f * a), style = stroke)
            val f = left.value
            if (f > 0f) {
                part.reset()
                measure.getSegment(measure.length * (1f - f) / 2f, measure.length * (1f + f) / 2f, part, true)
                drawPath(part, peach.copy(alpha = a), style = stroke)
            }
        }
    }
}

/**
 * Y Close game for [r], in a row of button hints. Pressed once it becomes the question itself, "Y Again to close", on
 * the peach of closing with the time left to answer in its outline ([closingPill]); left alone it turns back.
 * It stands in one place: with the game on the home, else in the home's corner strip ([spare]), else in the details' row
 * ([LocalHintsAway]). One that isn't drawn doesn't count as shown, so a toast asks then; nor does one on a card that
 * isn't highlighted ([lit] false): that only says what Y would do there, and may be scrolled half away.
 */
@Composable
fun CloseHint(r: RunningGame, label: String = Tx.s(R.string.menus_game_close), spare: Boolean = LocalSpareClose.current, lit: Boolean = true) {
    if (LocalCorner.current?.says("Y") == false) return
    val row = "Y" in LocalHintsAway.current
    // The home's own goes as soon as its page is left: the details' row, still there, doesn't take it over then.
    val elsewhere = PageAlong.kept(row && (HomeHints.off || RunningClose.onHome(r.pkg) || RunningClose.inCorner(r.pkg)))
    if (LocalHintSink.current?.quiet == true || elsewhere || spare && RunningClose.onHome(r.pkg)) return
    if (!lit) return CloseHintPill(armed = false, label)
    DisposableEffect(r.pkg, row, spare) {
        RunningClose.showing(r.pkg, true, home = !row && !spare, corner = spare)
        onDispose { RunningClose.showing(r.pkg, false, home = !row && !spare, corner = spare) }
    }
    CompositionLocalProvider(LocalHintsAway provides emptySet()) { CloseHintPill(RunningClose.armed(r.pkg), label) }
}

/** [CloseHint]'s look. */
@Composable
internal fun CloseHintPill(armed: Boolean, label: String) {
    LocalHintSink.current?.let { sink -> sink.Say("Y") { CloseHintPill(armed, label) }; return }
    // In the home's corner strip it stays within the strip, which is as high as the one in the other corner.
    val spare = LocalSpareClose.current
    val high = if (spare) 3.dp else 6.dp
    Box(
        // The same height armed or not, and its width eases to the longer words, so nothing around it jumps when it asks.
        // It stays in a row that gives way (FitHints): Y asks here, and nowhere else while this is up.
        // (The corner strip slides together by itself once the question is over, and picks its size once for that.)
        // A row too low for it keeps its height, and the pill stands over its edges rather than squash the badge.
        Modifier.layoutId(HintId("Y", HintPart.Stays)).wrapContentHeight(unbounded = true).closingPill(armed).animateContentSize(if (spare && !armed) androidx.compose.animation.core.snap() else Motion.timed(200)).padding(horizontal = 10.dp, vertical = high),
    ) {
        ButtonHint("Y", if (armed) Tx.s(R.string.home_live_close_armed) else label, Palette.Peach)
    }
}

/** "● Playing · 42:13" on a dark chip, for a running game's card or picture ([compact]: the dot and the word only). */
@Composable
fun LiveBadge(r: RunningGame, modifier: Modifier = Modifier, compact: Boolean = false) {
    val armed = RunningClose.armed(r.pkg)
    val clock = if (compact) null else rememberRunClock(r)
    Row(
        modifier.darkChip(MarkShape).padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot(size = 7.dp, color = if (armed) Palette.Peach else Palette.Mint)
        Spacer(Modifier.width(6.dp))
        Text(
            if (armed) Tx.s(R.string.home_live_badge_armed) else listOfNotNull(Tx.s(R.string.home_live_badge), clock).joinParts(),
            style = MaterialTheme.typography.labelMedium, color = if (armed) Palette.Peach else Palette.OnChip,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
