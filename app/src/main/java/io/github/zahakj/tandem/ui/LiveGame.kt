package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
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
    LaunchedEffect(r.pkg, r.since, settled) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (settled) 60_000L - now % 60_000L else 1_000L - now % 1_000L)
        }
    }
    val ms = (now - r.since).coerceAtLeast(0)
    return if (settled) formatPlayTime(ms / 1000) else io.github.zahakj.tandem.monitor.NowPlaying.clock(ms)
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

    /** True from the first press until the window for the second runs out. */
    fun armed(pkg: String): Boolean = confirm.armed == pkg

    fun press(ctx: android.content.Context, r: RunningGame) {
        val prompt = if ((shown[r.pkg] ?: 0) > 0) null else Tx.s(R.string.home_resume_close_again, r.game?.title ?: r.appName)
        if (!confirm.press(r.pkg, prompt)) { if (prompt == null) Sounds.move(); return }
        closeRunning(ctx, r) { Nav.focusTick++ }
    }

    /** Forgets a first press (a screenshot starting afresh). */
    internal fun cancel() = confirm.cancel()

    internal fun showing(pkg: String, on: Boolean) {
        val n = (shown[pkg] ?: 0) + if (on) 1 else -1
        if (n > 0) shown[pkg] = n else shown.remove(pkg)
    }

    const val WINDOW_MS = PressTwice.WINDOW_MS
}

/**
 * Y Close game for [r], in a row of button hints. Pressed once it becomes the question itself, "Y Again to close", on
 * the peach of closing with a line that runs out with the time left to answer; left alone it turns back.
 */
@Composable
fun CloseHint(r: RunningGame, label: String = Tx.s(R.string.menus_game_close)) {
    DisposableEffect(r.pkg) {
        RunningClose.showing(r.pkg, true)
        onDispose { RunningClose.showing(r.pkg, false) }
    }
    val armed = RunningClose.armed(r.pkg)
    val left = remember { Animatable(0f) }
    LaunchedEffect(armed) {
        if (armed) { left.snapTo(1f); left.animateTo(0f, tween(RunningClose.WINDOW_MS.toInt(), easing = LinearEasing)) } else left.snapTo(0f)
    }
    val peach = Palette.Peach
    Box(
        Modifier
            .then(
                if (armed) Modifier.background(lerp(peach, Palette.NightDeep, 0.72f).copy(alpha = 0.92f), RoundedCornerShape(50))
                    .border(1.5.dp, peach.copy(alpha = 0.9f), RoundedCornerShape(50))
                else Modifier,
            )
            .drawBehind {
                val f = left.value
                if (f > 0f) {
                    val inset = size.height / 2f
                    val y = size.height - 4.dp.toPx()
                    val w = (size.width - inset * 2) * f
                    drawLine(peach, Offset(inset, y), Offset(inset + w, y), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            // The same room armed or not, so nothing around it moves when it asks.
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        ButtonHint("Y", if (armed) Tx.s(R.string.home_live_close_armed) else label, peach)
    }
}

/** "● Playing · 42:13" on a dark chip, for a running game's card or picture ([compact]: the dot and the word only). */
@Composable
fun LiveBadge(r: RunningGame, modifier: Modifier = Modifier, compact: Boolean = false) {
    val armed = RunningClose.armed(r.pkg)
    val clock = if (compact) null else rememberRunClock(r)
    Row(
        modifier.darkChip().padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot(size = 7.dp, color = if (armed) Palette.Peach else Palette.Mint)
        Spacer(Modifier.width(6.dp))
        Text(
            if (armed) Tx.s(R.string.home_live_badge_armed) else listOfNotNull(Tx.s(R.string.home_live_badge), clock).joinParts(),
            style = MaterialTheme.typography.labelMedium, color = if (armed) Palette.Peach else Color.White,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
