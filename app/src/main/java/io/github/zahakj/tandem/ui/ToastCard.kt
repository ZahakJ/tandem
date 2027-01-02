package io.github.zahakj.tandem.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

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
    val cut = remember { intArrayOf(-1) }
    // How big the icons are now says nothing about what is opened over them: it goes at once.
    LaunchedEffect(id) {
        if (message == null || !Toasts.zoom) return@LaunchedEffect
        snapshotFlow { listOf(Layers.top, Nav.route, Nav.overlayOpen, Places.open, FolderPopup.route, IconGrid.openFolder) }.drop(1).first()
        if (Toasts.id == id) { cut[0] = id; Toasts.message = null }
    }
    // A message with an action (Undo): Select runs it while it shows. Each new one hooks in again (the newest
    // handler goes first), so a popup opened while an earlier one showed (the Start panel) can't keep Select from it.
    val action = Toasts.action?.takeIf { message != null }
    key(if (action != null) id else -1) {
        InterceptButtons(action != null) { b -> if (b == Button.Select) { Toasts.act(); true } else false }
    }
    val said = rememberLatest(message?.let { Said(it, action, Toasts.icon) })
    // Over an open folder it stands where the folder's name is, clear of the buttons beside it.
    val spot = ToastPlace.now
    val held = remember { arrayOfNulls<ToastPlace.Spot>(1) }
    val heldFor = remember { intArrayOf(-1) }
    // The zoom's note keeps the place it came at: what opens over it ends it, and it never shows at the corner first.
    if (message != null && !(Toasts.zoom && heldFor[0] == id && held[0] != null)) { held[0] = spot; heldFor[0] = id }
    val at = held[0]
    // The folder opens or closes meanwhile: it is gone from the one place and comes in at the other.
    key(at) {
      val shown = remember { MutableTransitionState(false) }
      shown.targetState = message != null
      Box(Modifier.fillMaxSize().then(if (at != null) Modifier.toastAt(at) else Modifier), contentAlignment = Alignment.TopEnd) {
        AnimatedVisibility(
            shown,
            enter = if (at != null) fadeIn(Motion.timed(120, CLEAR_MS)) else slideInVertically(Motion.timed(COME_MS, CLEAR_MS, Settle)) { -it } + fadeIn(Motion.timed(50, CLEAR_MS)),
            // Whole until it is off the screen: it slides out, and only fades where nothing moves.
            exit = if (at != null || Motion.still) fadeOut(Motion.fade(if (cut[0] == id) 30 else LEAVE_MS)) else slideOutVertically(Motion.timed(LEAVE_MS, 0, Motion.EmphasizedAccelerate)) { -it },
        ) {
            val s = said ?: return@AnimatedVisibility
            Row(
                // A rounded rectangle, not a pill.
                (if (at != null) Modifier else Modifier.padding(horizontal = 14.dp, vertical = 6.dp)).widthIn(max = 520.dp)
                    // In the grid's strip it reads as the name it stands for: a card there would touch the screen's edge.
                    .then(if (at?.page == true) Modifier else Modifier.clip(RoundedCornerShape(10.dp)).background(Palette.CardHigh))
                    .then(if (action != null) Modifier.swallowTaps { Toasts.act() } else Modifier)
                    .then(if (at?.page == true) Modifier else Modifier.padding(start = 10.dp, end = 18.dp, top = 7.dp, bottom = 7.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pip(if (at?.page == true) 30.dp else 26.dp, mood = 1)
                Spacer(Modifier.width(10.dp))
                // An unlocked achievement brings its icon along.
                if (s.icon != null) {
                    coil.compose.AsyncImage(s.icon, null, Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Palette.Card))
                    Spacer(Modifier.width(10.dp))
                }
                Text(s.text, Modifier.weight(1f, fill = false), style = at?.style ?: MaterialTheme.typography.titleSmall, maxLines = if (at?.page == true && !at.foot) 1 else 2, overflow = TextOverflow.Ellipsis)
                if (s.action != null) {
                    Spacer(Modifier.width(12.dp))
                    ButtonHint("Select", s.action.label, Palette.Butter)
                }
            }
        }
      }
    }
}

/**
 * Where a message goes while a folder is open over the page: on the folder's header ([FolderSheet]). The icon grid has
 * such a place too (no layer), for how big its icons are now.
 */
internal object ToastPlace {
    /** The header of a folder in the popup [layer], and where the folder's name stands in it. */
    class Spot(val layer: Any?) {
        /** In a page's own strip, not over a folder's header. */
        val page: Boolean get() = layer == null || layer is KeptLayer
        /** The foot of a home with its bar at the top: any message stands there, over nothing. */
        var foot = false
        /** How the words beside it are written, for a page's strip. */
        var style: androidx.compose.ui.text.TextStyle? = null
        var name by mutableStateOf(Rect.Zero)
        var header by mutableStateOf(Rect.Zero)
        /** The message is wider than the name's place: the buttons beside it stand aside too. */
        var wide by mutableStateOf(false)
    }

    private val open = mutableStateListOf<Spot>()
    /** The folder on top, unless a menu or a panel is open over it. */
    val now: Spot? get() = open.lastOrNull { layerActive(it.layer) && (Toasts.zoom || !it.page || it.foot && Nav.route == Route.Home) }

    @Composable
    fun rememberSpot(): Spot {
        val layer = LocalLayer.current
        val spot = remember(layer) { Spot(layer) }
        DisposableEffect(spot) { open.add(spot); onDispose { open.remove(spot) } }
        return spot
    }
}

/** Puts a message on [spot], from the start of the folder's name on, never past the header. */
private fun Modifier.toastAt(spot: ToastPlace.Spot): Modifier = layout { m, c ->
    val rtl = layoutDirection == LayoutDirection.Rtl
    val left = if (rtl) spot.header.left else spot.name.left
    val right = if (rtl) spot.name.right else spot.header.right
    val room = (right - left).toInt().coerceIn(0, c.maxWidth)
    // A home drawn small (Make it yours on one screen) has a short foot: the words are whole all the same, about its middle.
    val over = spot.foot && m.maxIntrinsicWidth(c.maxHeight) > room
    val p = m.measure(Constraints(maxWidth = if (over) c.maxWidth else room, maxHeight = c.maxHeight))
    layout(c.maxWidth, c.maxHeight) {
        val from = coordinates?.positionInRoot() ?: Offset.Zero
        if (over) { p.place((spot.header.center.x - from.x - p.width / 2f).roundToInt().coerceIn(0, c.maxWidth - p.width), (spot.header.top - from.y).roundToInt().coerceAtLeast(0)); return@layout }
        val x = if (rtl) right - p.width else left
        spot.wide = p.width > spot.name.width
        p.place((x - from.x).roundToInt(), (spot.header.center.y - from.y - p.height / 2f).roundToInt().coerceAtLeast(0))
    }
}

/** For what stands where a message comes ([ToastCard]): gone before it is there, and back once it has left. */
@Composable
internal fun Modifier.yieldsToToast(there: Boolean = true): Modifier {
    val away = there && Toasts.message != null
    // Its own tween: Motion.timed cuts a delay to 60 ms under Minimal, and they came back under the leaving message.
    val back = if (Motion.style == AnimationStyle.Off) snap<Float>() else tween(160, LEAVE_MS + 40)
    val a = animateFloatAsState(if (away) 0f else 1f, if (away) Motion.fade(CLEAR_MS) else back, label = "yields-to-toast")
    return graphicsLayer { alpha = a.value }
}
