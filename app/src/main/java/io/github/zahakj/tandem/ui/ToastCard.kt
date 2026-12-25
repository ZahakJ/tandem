package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import kotlinx.coroutines.delay

/** The readouts are gone after this long, and only then does the message come (ms). */
private const val CLEAR_MS = 90
private const val COME_MS = 240
private const val LEAVE_MS = 170

/** A touch past its place, and back. */
private val Settle = CubicBezierEasing(0.25f, 1.25f, 0.5f, 1f)

/** What a message holds, kept together so it leaves as it stood: words, picture and button. */
private data class Said(val text: String, val action: Toasts.Action?, val icon: String?)

/**
 * A message with Pip, for a couple of seconds, in the top corner where the battery and the clock are: it never covers
 * the card you're on. The readouts there go first and come back once it has left ([yieldsToToast]), so the two are
 * never seen through each other.
 */
@Composable
internal fun ToastCard() {
    val message = Toasts.message
    val id = Toasts.id
    LaunchedEffect(id) { if (message != null) { delay(Toasts.shownMs); if (Toasts.id == id) Toasts.message = null } }
    // A message with an action (Undo): Select runs it while it shows. Each new one hooks in again (the newest
    // handler goes first), so a popup opened while an earlier one showed (the Start panel) can't keep Select from it.
    val action = Toasts.action?.takeIf { message != null }
    key(if (action != null) id else -1) {
        InterceptButtons(action != null) { b -> if (b == Button.Select) { Toasts.act(); true } else false }
    }
    val said = rememberLatest(message?.let { Said(it, action, Toasts.icon) })
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
        AnimatedVisibility(
            message != null,
            enter = slideInVertically(Motion.timed(COME_MS, CLEAR_MS, Settle)) { -it } + fadeIn(Motion.timed(50, CLEAR_MS)),
            // Whole until it is off the screen: it slides out, and only fades where nothing moves.
            exit = if (Motion.still) fadeOut(Motion.fade(LEAVE_MS)) else slideOutVertically(Motion.timed(LEAVE_MS, 0, Motion.EmphasizedAccelerate)) { -it },
        ) {
            val s = said ?: return@AnimatedVisibility
            Row(
                // A rounded rectangle, not a pill: a two-line message keeps its text clear of the curved ends.
                Modifier.padding(horizontal = 14.dp, vertical = 6.dp).widthIn(max = 520.dp)
                    .clip(RoundedCornerShape(Radius.XL)).background(Palette.CardHigh)
                    .then(if (action != null) Modifier.swallowTaps { Toasts.act() } else Modifier)
                    .padding(start = 10.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pip(26.dp, mood = 1)
                Spacer(Modifier.width(10.dp))
                // An unlocked achievement brings its icon along.
                if (s.icon != null) {
                    coil.compose.AsyncImage(s.icon, null, Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Palette.Card))
                    Spacer(Modifier.width(10.dp))
                }
                Text(s.text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (s.action != null) {
                    Spacer(Modifier.width(12.dp))
                    ButtonHint("Select", s.action.label, Palette.Butter)
                }
            }
        }
    }
}

/** For what stands where a message comes ([ToastCard]): gone before it is there, and back once it has left. */
@Composable
internal fun Modifier.yieldsToToast(): Modifier {
    val away = Toasts.message != null
    // Its own tween: Motion.timed cuts a delay to 60 ms under Minimal, and they came back under the leaving message.
    val back = if (Motion.style == AnimationStyle.Off) snap<Float>() else tween(160, LEAVE_MS + 40)
    val a = animateFloatAsState(if (away) 0f else 1f, if (away) Motion.fade(CLEAR_MS) else back, label = "yields-to-toast")
    return graphicsLayer { alpha = a.value }
}
