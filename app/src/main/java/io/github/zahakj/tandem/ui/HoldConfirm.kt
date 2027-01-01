package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.graphicsLayer
import io.github.zahakj.tandem.HeldPress
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Tandem's one confirm for things that can't be undone (deleting a game, a folder with its subfolders, a backup or a
 * screenshot, clearing sessions, resetting play history, restoring over the current data): hold A on the control.
 * A ring fills over HOLD_MS with a rising tone; letting go before it is full cancels, and the ring drains back.
 * Touch does the same with a press and hold. While such a control has the highlight, the row of buttons says "Hold A"
 * with its own words ([ChooseHint]), and holding that hint works too. Reversible actions don't ask at all: they offer Undo in their toast.
 */

/** How long A (or a finger) has to stay down. */
const val HOLD_MS = 800

/** How far the ring always gets, and in how long, before it falls back from a press that was too short: seen, not guessed. */
private const val HOLD_SEEN = 0.3f
private const val HOLD_SEEN_MS = 150

/** A popup is gone by then, and its buttons on the other screen too. */
private const val LEAVING_MS = 500L

/** The page A is pressed on: the screen and what is open over it. Compared by HeldPress; read as a key arrives. */
internal fun pageNow(): Any = Triple(Nav.route, Layers.top, Nav.overlayOpen)

/** A tile is up, or the A that lifted it is still down: that press is the move's until it ends (LiftRelease). */
internal fun tileMoving(): Boolean = IconGrid.moving != null || LiftRelease.pending

/**
 * False for what is left of a press of A or B that has nothing to do with this page any more ([HeldPress]): [event] as
 * MainActivity has it, [code] the button it stands for. [root]: the window the library is in.
 */
internal fun ownPress(event: android.view.KeyEvent, code: Int, root: () -> android.view.View?): Boolean {
    val key = when (TryOnKeys.of(code) ?: return true) {
        TryOnKeys.Role.Keep -> HeldPress.Key.A
        TryOnKeys.Role.Cancel -> HeldPress.Key.B
    }
    // A keyboard's Enter in a text field is typing: held, it makes line after line.
    if ((code == android.view.KeyEvent.KEYCODE_ENTER || code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) && root()?.findFocus()?.onCheckIsTextEditor() == true) return true
    return HeldPress.library.passes(key, event.action == android.view.KeyEvent.ACTION_DOWN, event.repeatCount, pageNow(), kept = tileMoving())
}

/** Remembers the press that goes on now; asked later, whether a long press may still count ([HeldPress.stands]). */
internal fun pressStands(): () -> Boolean {
    val press = HeldPress.library.press
    return { HeldPress.library.stands(press, pageNow()) }
}

/** One hold control's progress. Made by [rememberHold]; read [progress] only in draw or layer lambdas. */
@Stable
class HoldState internal constructor(
    private val scope: CoroutineScope,
    /** What a press that lets go too soon says ("Hold A to delete"). */
    internal var hint: () -> String,
    /** The control's own words ("Clear"), for the row of buttons. */
    internal val label: () -> String,
    /** The popup it is in ([LocalLayer]); on a page none that [Layers] knows. */
    private val layer: Any?,
    internal var onConfirm: () -> Unit,
) {
    val progress = Animatable(0f)

    /** A popup came over its own, or over its page: A is that one's, though the highlight may still be here. */
    internal val covered: Boolean get() = Layers.top.let { it != null && it !== layer }
    internal fun on(popup: Any?): Boolean = layer === popup
    /** How many popups were open with its own when it had the highlight; none on a page. */
    private var depth = 0
    internal fun lit() { depth = if (layer != null && Layers.isOpen(layer)) Layers.count else 0 }

    /** Its popup has closed and fades away, with none come in its place. */
    internal val leaving: Boolean get() = Layers.count < depth && layer != null && !Layers.isOpen(layer)
    var holding by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var stream = 0
    private var done = false

    /** [stands]: asked when the ring is full, whether the press is still this page's ([pressStands]). */
    internal fun start(stands: () -> Boolean = { true }) {
        if (holding || covered) return
        holding = true
        done = false
        stream = Sounds.holdRise()
        // What was open as it began, for a finger as for a button: nothing is ever confirmed under a popup that came since.
        val over = Layers.top
        job?.cancel()
        job = scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
            holding = false
            Sounds.stopHold(stream)
            if (!stands() || Layers.top !== over) { progress.snapTo(0f); return@launch }
            done = true
            // A is still down: what is left of it does nothing on what shows next.
            HeldPress.library.spend()
            // Felt and heard on the frame the ring fills, before the action's own work.
            Feel.confirm()
            Sounds.confirm()
            onConfirm()
            progress.animateTo(0f, Motion.timed(260))
        }
    }

    /** The button or finger came up (or the focus left): cancels unless the hold already confirmed. */
    internal fun release(early: Boolean = true) {
        if (!holding) return
        holding = false
        if (done) return
        job?.cancel()
        Sounds.stopHold(stream)
        val far = progress.value
        job = scope.launch {
            if (early && far < HOLD_SEEN) {
                progress.animateTo(HOLD_SEEN, tween(HOLD_SEEN_MS, easing = LinearEasing))
                progress.animateTo(0f, Motion.timed(280))
            } else progress.animateTo(0f, Motion.timed(180))
        }
        // A quick press means the user didn't know: say how. A long one let go on purpose: say nothing.
        if (early && far < 0.5f) Toasts.show(hint())
    }

    internal fun dispose() { HoldFocus.off(this); if (holding) { holding = false; job?.cancel(); Sounds.stopHold(stream) } }
}

/** The hold control that has the highlight: what A does now is held, not pressed. */
internal object HoldFocus {
    var state by mutableStateOf<HoldState?>(null)
        private set

    fun on(s: HoldState) { s.lit(); state = s }
    fun off(s: HoldState) { if (state === s) state = null }
}

/**
 * "A Choose" for a page or a popup; "Hold A Clear" while the highlight is on something that acts only when held, and as
 * long as its popup fades away: a closed one has no highlight, and said "Choose" for its last moment.
 */
@Composable
internal fun ChooseHint() {
    // The row of a popup with another over it leaves the hold to that one: it has a row of its own.
    val mine = LocalLayer.current
    val under = mine != null && Layers.isOpen(mine) && Layers.top !== mine
    val now = HoldFocus.state?.takeUnless { it.covered || under && !it.on(mine) }
    var last by remember { mutableStateOf<HoldState?>(null) }
    if (now != null) last = now else if (last?.leaving == false) last = null
    val held = now ?: last
    if (now == null && held != null) LaunchedEffect(held) { delay(LEAVING_MS); last = null }
    if (held != null) ButtonHint("A", held.label(), Palette.Peach, held = held)
    else ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
}

/** [hint]: what a quick press says. [label]: the control's own words. */
@Composable
fun rememberHold(hint: String, label: String, onConfirm: () -> Unit): HoldState {
    val scope = rememberCoroutineScope()
    val action by rememberUpdatedState(onConfirm)
    val text by rememberUpdatedState(hint)
    val words by rememberUpdatedState(label)
    val layer = LocalLayer.current
    val state = remember(layer) { HoldState(scope, { text }, { words }, layer) { action() } }
    DisposableEffect(state) { onDispose { state.dispose() } }
    return state
}

private fun isSelect(k: Key) = k == Key.DirectionCenter || k == Key.Enter || k == Key.NumPadEnter || k == Key.ButtonA

/**
 * Makes the focusable control after it in the chain a hold control: A (DPAD_CENTER after MainActivity's mapping)
 * and touch go to [state] and never reach the control's own click. [requester] (attached by the caller) is focused
 * when a finger comes down. A finger that drags past the touch slop lets go, so a list can still scroll.
 */
fun Modifier.holdToConfirm(state: HoldState, requester: FocusRequester? = null): Modifier =
    onFocusChanged { if (it.hasFocus) HoldFocus.on(state) else { HoldFocus.off(state); state.release(early = false) } }
        .onPreviewKeyEvent { e ->
            if (!isSelect(e.key)) return@onPreviewKeyEvent false
            when (e.type) {
                KeyEventType.KeyDown -> if (e.nativeKeyEvent.repeatCount == 0) state.start(pressStands())
                KeyEventType.KeyUp -> state.release()
            }
            true
        }
        .pointerInput(state) {
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                // Taken in the first pass, so the control's own tap handling below never sees this gesture.
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                down.consume()
                requester?.let { runCatching { it.requestFocus() } }
                // No press of a button to ask about: a finger lies on this very control, and when the page or popup goes, the
                // control goes with it and lets go (dispose). Only a button can stay down while what it was pressed on is gone.
                state.start()
                var dragged = false
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if ((c.position - down.position).getDistance() > slop) { dragged = true; break }
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) break
                }
                state.release(early = !dragged)
            }
        }

/** A ring around the content: a faint track, and an arc that fills clockwise as the hold goes on. */
fun Modifier.holdArc(state: HoldState, color: Color, width: Dp = 2.4.dp): Modifier = drawWithContent {
    drawContent()
    val w = width.toPx()
    val inset = w / 2
    val arc = Size(size.width - w, size.height - w)
    drawArc(color.copy(alpha = 0.3f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
    val p = state.progress.value
    if (p > 0.001f) drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
}

/** The hold ring with the A button in the middle. */
@Composable
fun HoldRing(state: HoldState, color: Color, size: Dp = 20.dp) {
    Box(Modifier.size(size).holdArc(state, color), contentAlignment = Alignment.Center) {
        Text("A", style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1) // tx-ok: a button letter
    }
}

/** Fills the control from the start side (the right in right to left) as the hold goes on, a wash over its content. */
fun Modifier.holdFill(state: HoldState, color: Color, round: Dp): Modifier = drawWithContent {
    drawContent()
    val p = state.progress.value
    if (p > 0.001f) mirroredInRtl { drawRoundRect(color.copy(alpha = 0.32f), size = Size(size.width * p, size.height), cornerRadius = CornerRadius(round.toPx())) }
}

/** A button that acts only when held: its ring at the end fills, and the button with it. [hint] is what a quick press says. */
@Composable
fun HoldButton(text: String, color: Color, modifier: Modifier = Modifier, hint: String = holdHint(text.lowercase()), onConfirm: () -> Unit) {
    val state = rememberHold(hint, text, onConfirm)
    val requester = remember { FocusRequester() }
    // The button's letter stands only where the button acts: on the row that is chosen.
    var on by remember { mutableStateOf(false) }
    RowButton(
        Answer(text, end = { Box(Modifier.graphicsLayer { alpha = if (on) 1f else 0f }) { HoldRing(state, color) } }),
        modifier.onFocusChanged { on = it.hasFocus }.focusRequester(requester).holdToConfirm(state, requester).holdFill(state, color, AnswerCorner), color, onClick = {},
    )
}

/** What a hold control's quick press says, for touch and controller alike ("Hold A, or press and hold, to delete"). */
fun holdHint(verb: String) = Tx.s(R.string.menus_hold_hint, verb)

/**
 * The other half of the confirm pattern: a reversible action asks nothing and says what it did in a toast with
 * Undo (Select, or a tap on the toast), up as long as the grid's own undo toasts.
 */
object Undo {
    const val TOAST_MS = 6000L

    fun offer(label: String, revert: () -> Unit) = Toasts.show(label, TOAST_MS, Toasts.Action(Tx.s(R.string.menus_undo)) {
        revert()
        Sounds.undo()
        Toasts.show(Tx.s(R.string.menus_undone))
        Nav.focusTick++
    })
}
