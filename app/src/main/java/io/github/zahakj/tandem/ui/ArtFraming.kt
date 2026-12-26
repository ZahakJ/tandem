package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ArtFrame
import io.github.zahakj.tandem.data.Framing
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/*
 * Adjust: which part of a picture shows on a screen (data/ArtFrame.kt), for a game's art and for a wallpaper. The
 * screen being adjusted shows the result, full size, as it changes; the other one shows the whole picture with a
 * bright frame round the part that screen has, the rest dimmed. A handheld with one screen shows only the frame.
 *
 * The D-pad and the stick move the frame (held, it gathers speed), the shoulder buttons bring it closer or further
 * with a stop where the picture just fills the screen, and a finger drags and pinches on either screen. Y is Tandem's
 * own crop again, A keeps, B leaves it as it was.
 *
 * Every step is read where the picture is placed and the frame drawn: nothing is composed, laid out or read again.
 */
object ArtFraming {
    /** What is being adjusted: a picture of [pw] x [ph] on the [slot] screen of [w] x [h] px. */
    internal class Ask(
        val slot: ScreenSlot, val file: File, val pw: Float, val ph: Float, val w: Float, val h: Float, val tint: Color,
        /** Laid over the result as the screen itself does (a wallpaper's dimming). */
        val veil: Float,
        /** The frame it has now, or null; and what Tandem would show. */
        val saved: ArtFrame?, val auto: ArtFrame, val least: Float,
        val onKeep: (ArtFrame?) -> Unit,
    ) {
        val cover = Framing.cover(pw, ph, w, h)
        fun place(f: ArtFrame) = Framing.place(f, pw, ph, w, h)
        fun settle(f: ArtFrame) = Framing.settle(f, pw, ph, w, h, least)
    }

    internal var ask by mutableStateOf<Ask?>(null)
        private set
    val open: Boolean get() = ask != null

    /** The frame as it is drawn, on its way to [goal]. */
    internal var view by mutableStateOf(ArtFrame())
        private set
    private var goal = ArtFrame()

    /** What A would keep: what was there, Tandem's own crop, or the frame as it stands. */
    internal enum class Keeps { Same, Auto, Mine }
    internal var keeps by mutableStateOf(Keeps.Same)
        private set

    /** The screens there are, with their sizes in px. */
    internal val stages = androidx.compose.runtime.mutableStateMapOf<ScreenSlot, androidx.compose.ui.unit.IntSize>()

    private var padX = 0
    private var padY = 0
    private var held = 0f
    private var stickX = 0f
    private var stickY = 0f
    private var closer = 0
    private var zoomHeld = 0f
    /** Seconds the zoom still rests at the stop. */
    private var rest = 0f
    private var keepDown = false
    private var cancelDown = false
    private var asking = 0

    /** Opens the editor for the picture highlighted now; null where there is none to adjust. */
    internal var offered by mutableStateOf<(() -> Unit)?>(null)
        private set
    /** Whether the bottom screen says so itself, or the page that offers it does. */
    internal var hinted by mutableStateOf(true)
        private set

    /** The page on the bottom screen has R2 among its own hints: none is laid over them. */
    internal var inPage by mutableStateOf(false)

    /** While this is composed R2 adjusts [file] with [open], and the bottom screen says so ([hint]). Nothing for a null file, or a video. */
    @Composable
    fun Offer(file: File?, hint: Boolean = true, open: (File) -> Unit) {
        val go by androidx.compose.runtime.rememberUpdatedState(open)
        if (file == null || !can(file)) return
        DisposableEffect(file) {
            val mine: () -> Unit = { go(file) }
            offered = mine
            hinted = hint
            onDispose { if (offered === mine) offered = null }
        }
    }

    /** Pictures of these kinds can be adjusted; a video is drawn by the player, as it comes. */
    fun can(file: File): Boolean = file.extension.lowercase() !in ThemePacks.videoExtensions

    /**
     * Adjusts [file] on [slot]. [saved] is the frame it has, or null; [whole]: a small picture is shown whole there
     * rather than blown up (the bottom screen's art). [given]: what it shows by itself (a theme's own frame). [onKeep] gets the frame to keep, null for Tandem's own crop.
     */
    fun open(
        slot: ScreenSlot, file: File, saved: ArtFrame?, tint: Color = Color.Transparent, whole: Boolean = false, busiest: Boolean = true, veil: Float = 0f, given: ArtFrame? = null, onKeep: (ArtFrame?) -> Unit,
    ) {
        val room = stages[slot]
        val w = (room?.width ?: if (slot == ScreenSlot.Top) 1920 else 1240).toFloat()
        val h = (room?.height ?: 1080).toFloat()
        val turn = ++asking
        kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).launch {
            val read = withContext(Dispatchers.IO) { ArtPick.shownSize(file)?.let { it to if (busiest) ArtPick.cropAlignment(file, w / h) else Alignment.Center } }
            if (turn != asking) return@launch
            if (read == null) { Toasts.show(Tx.s(R.string.frame_unreadable)); Sounds.error(); return@launch }
            val (pw, ph) = read.first.let { it.first.toFloat() to it.second.toFloat() }
            show(slot, file, pw, ph, w, h, tint, veil, saved, given ?: automatic(pw, ph, w, h, read.second, whole), onKeep)
        }
    }

    /** What Tandem shows by itself: cropped at [align], or whole at the top when it would go soft ([whole], ContainedArt). */
    internal fun automatic(pw: Float, ph: Float, w: Float, h: Float, align: Alignment, whole: Boolean): ArtFrame {
        if (whole && Framing.cover(pw, ph, w, h) > ArtFit.SOFT) {
            val k = minOf(w / pw, h / ph, ArtFit.SOFT)
            return Framing.of(Framing.Place((w - pw * k) / 2f, 0f, pw * k, ph * k), pw, ph, w, h)
        }
        // An alignment gives its bias away by where it puts nothing at all in a space.
        val at = align.align(androidx.compose.ui.unit.IntSize.Zero, androidx.compose.ui.unit.IntSize(20_000, 20_000), LayoutDirection.Ltr)
        return Framing.automatic(at.x / 10_000f - 1f, at.y / 10_000f - 1f, pw, ph, w, h)
    }

    internal fun show(
        slot: ScreenSlot, file: File, pw: Float, ph: Float, w: Float, h: Float, tint: Color, veil: Float, saved: ArtFrame?, auto: ArtFrame, onKeep: (ArtFrame?) -> Unit,
    ) {
        val a = Ask(slot, file, pw, ph, w, h, tint, veil, saved, auto, minOf(Framing.whole(pw, ph, w, h), auto.zoom), onKeep)
        padX = 0; padY = 0; held = 0f; stickX = 0f; stickY = 0f; closer = 0; zoomHeld = 0f; rest = 0f; keepDown = false; cancelDown = false
        goal = a.settle(saved ?: auto)
        view = goal
        keeps = Keeps.Same
        Sounds.menuOpen()
        ask = a
    }

    fun cancel() { asking++; if (ask != null) { ask = null; Sounds.back(); Nav.focusTick++ } }

    fun keep() {
        val a = ask ?: return
        ask = null
        Sounds.confirm()
        a.onKeep(when (keeps) { Keeps.Same -> a.saved; Keeps.Auto -> null; Keeps.Mine -> a.settle(goal).copy(bytes = a.file.length()) })
        Nav.focusTick++
    }

    /** Y: Tandem's own crop. */
    fun automatic() {
        val a = ask ?: return
        goal = a.settle(a.auto)
        keeps = Keeps.Auto
        Sounds.toggle(false)
        if (Store.settings.reduceMotion) view = goal
    }

    private fun aim(f: ArtFrame, now: Boolean = false) {
        val a = ask ?: return
        val to = a.settle(f)
        if (to == goal) return
        goal = to
        keeps = Keeps.Mine
        if (now || Store.settings.reduceMotion) view = to
    }

    /** Moves the frame over the picture by a share of the screen's height: the same pace however close it is. */
    internal fun move(dx: Float, dy: Float) {
        val a = ask ?: return
        val p = a.place(goal)
        aim(goal.copy(x = goal.x + dx * a.h / p.width, y = goal.y + dy * a.h / p.height))
    }

    /** Closer (over 1) or further by [by], stopping where the picture just fills the screen. */
    internal fun zoom(by: Float) {
        if (ask == null || rest > 0f) return
        val to = Framing.stop(goal.zoom, goal.zoom * by)
        if (to == 1f && goal.zoom != 1f) { rest = REST; Sounds.key() }
        aim(goal.copy(zoom = to))
    }

    /** A finger on the screen itself: the picture goes with it by ([dx], [dy]) px, and pinched to [to] stays under the fingers at ([cx], [cy]). */
    internal fun drag(dx: Float, dy: Float, to: Float, cx: Float, cy: Float) {
        val a = ask ?: return
        val z = snapped(a, to)
        val p = a.place(goal)
        val k = z / goal.zoom
        aim(Framing.of(Framing.Place(cx - (cx - p.left) * k + dx, cy - (cy - p.top) * k + dy, p.width * k, p.height * k), a.pw, a.ph, a.w, a.h).copy(zoom = z), now = true)
    }

    /** A finger on the whole picture: the frame goes with it by ([dx], [dy]) shares of the picture. */
    internal fun dragFrame(dx: Float, dy: Float, to: Float) {
        val a = ask ?: return
        aim(goal.copy(x = goal.x + dx, y = goal.y + dy, zoom = snapped(a, to)), now = true)
    }

    /** A pinch near the stop is at it. */
    private fun snapped(a: Ask, to: Float): Float {
        val z = to.coerceIn(a.least, Framing.MAX_ZOOM)
        if (abs(z - 1f) > 0.03f) return z
        if (goal.zoom != 1f) Sounds.key()
        return 1f
    }

    internal val zoomNow: Float get() = goal.zoom

    /** The D-pad, A and B while this is up. True: the key is taken. */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (ask == null) return false
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) {
            if (down) {
                if (repeat == 0) { move(dx * NUDGE, dy * NUDGE); if (padX == 0 && padY == 0) held = 0f }
                if (dx != 0) padX = dx else padY = dy
            } else if (dx != 0) { if (padX == dx) padX = 0 } else if (padY == dy) padY = 0
            return true
        }
        val role = TryOnKeys.of(code) ?: return false
        // Only a press that began here counts.
        if (down) { if (repeat == 0) { if (role == TryOnKeys.Role.Keep) keepDown = true else cancelDown = true } }
        else if (role == TryOnKeys.Role.Keep) { if (keepDown) { keepDown = false; keep() } }
        else if (cancelDown) { cancelDown = false; cancel() }
        return true
    }

    /**
     * The shoulder buttons going down and up, seen before they become presses (MainActivity.handleKey): held, they
     * zoom for as long as they are held. The one that opened this is still down, and does nothing until it is let go.
     */
    fun onShoulder(code: Int, down: Boolean, repeat: Int) {
        if (ask == null) return
        val way = when (code) {
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_L2 -> -1
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_R2 -> 1
            else -> return
        }
        if (!down) { if (closer == way) closer = 0 }
        else if (repeat == 0) { closer = way; zoomHeld = 0f; zoom(if (way > 0) ZOOM_STEP else 1f / ZOOM_STEP) }
    }

    /** The left stick. True: taken. */
    fun onMotion(ev: MotionEvent): Boolean {
        if (ask == null || !ev.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) || ev.action != MotionEvent.ACTION_MOVE) return false
        // A D-pad that is a hat goes on, to come back as keys.
        if (ev.getAxisValue(MotionEvent.AXIS_HAT_X) != 0f || ev.getAxisValue(MotionEvent.AXIS_HAT_Y) != 0f) return false
        val hat = padX != 0 || padY != 0
        stick(ev.getAxisValue(MotionEvent.AXIS_X), ev.getAxisValue(MotionEvent.AXIS_Y))
        return !hat
    }

    internal fun stick(sx: Float, sy: Float) {
        val dead = 0.18f
        stickX = if (abs(sx) < dead) 0f else sx
        stickY = if (abs(sy) < dead) 0f else sy
    }

    internal fun onButton(b: Button): Boolean {
        if (ask == null) return false
        if (b == Button.Y || b == Button.Grab) { if (!io.github.zahakj.tandem.Buttons.repeat) automatic() }
        // Every other button is this one's while it is up: none reaches what is under it.
        return true
    }

    /** What is held, for [dt] seconds, and the picture on its way after it. Nothing held and arrived: nothing written. */
    internal fun step(dt: Float) {
        if (ask == null) return
        if (rest > 0f) rest -= dt
        if (padX != 0 || padY != 0) {
            held += dt
            val v = (0.2f + 1.1f * (held / 1.1f).coerceIn(0f, 1f)) * dt * if (padX != 0 && padY != 0) 0.7071f else 1f
            move(padX * v, padY * v)
        } else held = 0f
        if (stickX != 0f || stickY != 0f) move(stickX * abs(stickX) * STICK * dt, stickY * abs(stickY) * STICK * dt)
        if (closer != 0) {
            zoomHeld += dt
            // A press is a step; held past it, the zoom runs.
            if (zoomHeld > 0.16f) zoom(exp(closer * (0.35f + 0.75f * ((zoomHeld - 0.16f) / 0.8f).coerceIn(0f, 1f)) * dt))
        }
        if (view != goal) {
            val k = 1f - exp(-22f * dt)
            val g = goal
            val v = view
            val near = abs(g.x - v.x) < 0.0002f && abs(g.y - v.y) < 0.0002f && abs(g.zoom - v.zoom) < 0.0005f
            view = if (near) g else g.copy(x = v.x + (g.x - v.x) * k, y = v.y + (g.y - v.y) * k, zoom = v.zoom + (g.zoom - v.zoom) * k)
        }
    }

    /** One press of the D-pad, in screen heights; of a shoulder button; and the stick pushed all the way, in heights a second. */
    private const val NUDGE = 1f / 60f
    private const val ZOOM_STEP = 1.05f
    private const val STICK = 1.3f
    private const val REST = 0.24f
}

const val FRAMING_CANVAS_TAG = "framing-canvas"
const val FRAMING_LIVE_TAG = "framing-live"

/** The buttons and the clock, once in the app root. */
@Composable
fun ArtFramingHost() {
    val visible = ArtFraming.open
    PanelGuard(visible)
    InterceptButtons(visible, front = true) { b -> ArtFraming.onButton(b) }
    // R2 opens it wherever a picture can be adjusted; the press may come as the side panel's, which shares the button.
    val offer = ArtFraming.offered
    InterceptButtons(offer != null && !visible, front = true) { b ->
        if (b != Button.R2 && b != Button.SidePanel || TextEntry.request != null || Confirm.request != null) return@InterceptButtons false
        if (!io.github.zahakj.tandem.Buttons.repeat) offer?.invoke()
        true
    }
    if (visible) LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { t ->
            if (last != 0L) ArtFraming.step(((t - last) / 1e9f).coerceIn(0f, 0.05f))
            last = t
        }
    }
}

/** One screen's share of it, over everything there (SwapStage): the result, or the whole picture and its frame. */
@Composable
fun ArtFramingStage(slot: ScreenSlot) {
    DisposableEffect(slot) { onDispose { ArtFraming.stages.remove(slot) } }
    Spacer(Modifier.fillMaxSize().onSizeChanged { ArtFraming.stages[slot] = it })
    val ask = ArtFraming.ask
    val shown = rememberLatest(ask)
    val alpha = animateFloatAsState(if (ask != null) 1f else 0f, Motion.fade(180), label = "framing")
    val gone by remember { derivedStateOf { alpha.value == 0f } }
    if (slot == ScreenSlot.Bottom) OfferHint(ArtFraming.offered.takeIf { ask == null && ArtFraming.hinted && !ArtFraming.inPage })
    val a = shown ?: return
    if (ask == null && gone) return
    // One screen, or another app on the top one: the frame alone.
    val alone = ArtFraming.stages.size < 2 || io.github.zahakj.tandem.LibraryGuest.host != null
    TandemTheme {
        Box(
            Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }.background(Palette.NightDeep)
                // Nothing under it hears a finger.
                .pointerInput(Unit) { awaitEachGesture { do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed }) } },
        ) {
            if (a.slot == slot && !alone) {
                Live(a)
                if (slot == ScreenSlot.Bottom) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)) { Hints(Modifier.darkChip().padding(horizontal = 16.dp, vertical = 9.dp)) }
            } else Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Heading(a)
                Whole(a, Modifier.fillMaxWidth().weight(1f))
                ZoomTrack(a, Modifier.padding(top = 6.dp).width(220.dp).height(18.dp))
                if (slot == ScreenSlot.Bottom || alone) Hints(Modifier.padding(top = 8.dp))
            }
        }
    }
}

const val ADJUST_TAG = "adjust-chip"

/**
 * "R2 Adjust" on the picture it is about, for the eye and for a finger: over the foot of a preview or a highlighted card.
 * The room round the chip is its own, so a finger has as much as it needs and never presses the card under it.
 */
@Composable
internal fun AdjustChip(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val go by androidx.compose.runtime.rememberUpdatedState(onClick)
    Box(modifier.testTag(ADJUST_TAG).pointerInput(Unit) { detectTapGestures { go() } }.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)) {
        Row(Modifier.darkChip().padding(start = 5.dp, end = 11.dp, top = 4.dp, bottom = 4.dp)) { ButtonHint("R2", Tx.s(R.string.frame_adjust), Palette.Sky, tappable = false) }
    }
}

/** "R2 Adjust" along the foot of the bottom screen, while a picture can be adjusted. */
@Composable
private fun OfferHint(offer: (() -> Unit)?) {
    val last = rememberLatest(offer)
    androidx.compose.animation.AnimatedVisibility(offer != null, enter = androidx.compose.animation.fadeIn(Motion.fade(160)), exit = androidx.compose.animation.fadeOut(Motion.fade(120))) {
        // Bare: the screen under it keeps showing what it shows; the theme's own ground would cover it whole.
        TandemTheme(bare = true) {
            Box(Modifier.fillMaxSize().padding(bottom = 14.dp), contentAlignment = Alignment.BottomCenter) {
                Row(Modifier.darkChip().padding(horizontal = 14.dp, vertical = 7.dp)) { ButtonHint("R2", Tx.s(R.string.frame_adjust), Palette.Sky, onClick = { last?.invoke() }) }
            }
        }
    }
}

/** The result as the screen will show it. */
@Composable
private fun Live(a: ArtFraming.Ask) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.fillMaxSize().clipToBounds().testTag(FRAMING_LIVE_TAG).pointerInput(a) {
                fingers(slop = viewConfiguration.touchSlop) { pan, zoom, at -> ArtFraming.drag(pan.x, pan.y, zoom, at.x, at.y) }
            },
        ) {
            if (a.least < 0.999f) Box(Modifier.graphicsLayer { alpha = if (a.place(ArtFraming.view).covers(a.w, a.h)) 0f else 1f }) { FrameFill(a.file, a.tint) }
            Box(Modifier.fillMaxSize().frameEdges { _, _ -> a.place(ArtFraming.view) }) {
                AsyncImage(
                    rememberFramedRequest(a.file, a.w.toInt(), a.h.toInt(), 2f), null,
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                        .requiredSize(with(density) { (a.pw * a.cover).toDp() }, with(density) { (a.ph * a.cover).toDp() })
                        .graphicsLayer {
                            val p = a.place(ArtFraming.view)
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = p.left; translationY = p.top
                            scaleX = p.width / size.width; scaleY = p.height / size.height
                        },
                    contentScale = ContentScale.FillBounds,
                )
            }
            if (a.veil > 0f) Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = a.veil)))
        }
    }
}

/** Where the whole picture and the frame are drawn in a [room]: both always in view, as large as that allows. */
internal class FrameView(a: ArtFraming.Ask, f: ArtFrame, room: Size) {
    val picture: Rect
    val frame: Rect

    init {
        val p = a.place(f)
        // In the picture's own px.
        val k = p.width / a.pw
        val fr = Rect(-p.left / k, -p.top / k, (a.w - p.left) / k, (a.h - p.top) / k)
        val all = Rect(minOf(0f, fr.left), minOf(0f, fr.top), maxOf(a.pw, fr.right), maxOf(a.ph, fr.bottom))
        val c = minOf(room.width / all.width, room.height / all.height)
        val ox = (room.width - all.width * c) / 2f - all.left * c
        val oy = (room.height - all.height * c) / 2f - all.top * c
        picture = Rect(ox, oy, ox + a.pw * c, oy + a.ph * c)
        frame = Rect(ox + fr.left * c, oy + fr.top * c, ox + fr.right * c, oy + fr.bottom * c)
    }
}

/** All of the picture, with the frame over it. */
@Composable
private fun Whole(a: ArtFraming.Ask, modifier: Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.testTag(FRAMING_CANVAS_TAG)) {
            // Room round it for the frame's own line.
            val line = with(LocalDensity.current) { 3.dp.toPx() }
            val room = Size(constraints.maxWidth - line * 2, constraints.maxHeight - line * 2)
            if (room.width <= 0f || room.height <= 0f) return@BoxWithConstraints
            val density = LocalDensity.current
            val fit = minOf(room.width / a.pw, room.height / a.ph)
            Box(
                Modifier.fillMaxSize().pointerInput(a) {
                    fingers(slop = viewConfiguration.touchSlop) { pan, zoom, _ ->
                        val v = FrameView(a, ArtFraming.view, room).picture
                        ArtFraming.dragFrame(pan.x / v.width, pan.y / v.height, zoom)
                    }
                },
            ) {
                AsyncImage(
                    rememberSizedRequest(a.file, 1280), null,
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                        .requiredSize(with(density) { (a.pw * fit).toDp() }, with(density) { (a.ph * fit).toDp() })
                        .graphicsLayer {
                            val v = FrameView(a, ArtFraming.view, room).picture
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = v.left + line; translationY = v.top + line
                            scaleX = v.width / size.width; scaleY = v.height / size.height
                        },
                    contentScale = ContentScale.FillBounds,
                )
                val dim = Palette.NightDeep.copy(alpha = 0.66f)
                Canvas(Modifier.fillMaxSize()) {
                    val v = FrameView(a, ArtFraming.view, room)
                    val f = v.frame.translate(line, line)
                    val p = v.picture.translate(line, line)
                    // Outside the frame, over the picture alone.
                    val top = f.top.coerceIn(p.top, p.bottom)
                    val bottom = f.bottom.coerceIn(p.top, p.bottom)
                    drawRect(dim, p.topLeft, Size(p.width, top - p.top))
                    drawRect(dim, Offset(p.left, bottom), Size(p.width, p.bottom - bottom))
                    drawRect(dim, Offset(p.left, top), Size((f.left - p.left).coerceAtLeast(0f), bottom - top))
                    drawRect(dim, Offset(f.right, top), Size((p.right - f.right).coerceAtLeast(0f), bottom - top))
                    val r = CornerRadius(7.dp.toPx())
                    fun ring(grow: Float, width: Float, c: Color) = drawRoundRect(c, Offset(f.left - grow, f.top - grow), Size(f.width + grow * 2, f.height + grow * 2), r, Stroke(width))
                    ring(0f, line * 2f, Color.Black.copy(alpha = 0.45f))
                    ring(0f, line, Color.White)
                }
            }
        }
    }
}

/** How close it is, with the stop marked. */
@Composable
private fun ZoomTrack(a: ArtFraming.Ask, modifier: Modifier) {
    val accent = Palette.Sky
    val rail = Palette.Text.copy(alpha = 0.22f)
    val mark = Palette.Text.copy(alpha = 0.6f)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(modifier) {
            val from = ln(a.least)
            val span = ln(Framing.MAX_ZOOM) - from
            val knob = 6.dp.toPx()
            fun at(z: Float) = knob + (size.width - knob * 2) * ((ln(z) - from) / span).coerceIn(0f, 1f)
            val y = size.height / 2f
            val h = 4.dp.toPx()
            drawRoundRect(rail, Offset(knob, y - h / 2), Size(size.width - knob * 2, h), CornerRadius(h / 2))
            val stop = at(1f)
            drawRoundRect(mark, Offset(stop - 1.dp.toPx(), y - 6.dp.toPx()), Size(2.dp.toPx(), 12.dp.toPx()), CornerRadius(1.dp.toPx()))
            drawCircle(accent, knob, Offset(at(ArtFraming.view.zoom), y))
        }
    }
}

@Composable
private fun Heading(a: ArtFraming.Ask) {
    val soft by remember(a) { derivedStateOf { a.cover * ArtFraming.view.zoom > ArtFit.SOFT * 1.01f } }
    Row(Modifier.fillMaxWidth().height(34.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlyphIcon(if (a.slot == ScreenSlot.Top) Glyph.TopScreen else Glyph.BottomScreen, Palette.Sky, Modifier.size(20.dp))
        Text(Tx.s(if (a.slot == ScreenSlot.Top) R.string.library_screenart_top else R.string.library_screenart_bottom), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (soft) Text(Tx.s(R.string.frame_soft), style = MaterialTheme.typography.labelLarge, color = Palette.Peach, maxLines = 1)
        val auto = when (ArtFraming.keeps) { ArtFraming.Keeps.Same -> a.saved == null; ArtFraming.Keeps.Auto -> true; ArtFraming.Keeps.Mine -> false }
        if (auto) Pill(Tx.s(R.string.frame_auto), Palette.Mint)
    }
}

@Composable
private fun Hints(modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            ButtonHint("◀▶", "", Palette.Sky)
            ButtonHint("▲▼", Tx.s(R.string.frame_move), Palette.Sky)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            ButtonHint("L1", "", Palette.Sky, onClick = { ArtFraming.zoom(1f / TAP_ZOOM) })
            ButtonHint("R1", Tx.s(R.string.frame_zoom), Palette.Sky, onClick = { ArtFraming.zoom(TAP_ZOOM) })
        }
        ButtonHint("Y", Tx.s(R.string.frame_auto), Palette.Butter, onClick = { ArtFraming.automatic() })
        ButtonHint("A", Tx.s(R.string.panels_layout_hint_keep), Palette.Mint)
        ButtonHint("B", Tx.s(R.string.menus_confirm_cancel), Palette.Lavender)
    }
}

private const val TAP_ZOOM = 1.12f

/** One finger drags, two pinch as well: [on] gets the move in px, the zoom it comes to, and the middle of the fingers. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.fingers(slop: Float, on: (pan: Offset, zoom: Float, at: Offset) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false).consume()
    // The pinch is counted on its own, so one resting at the stop goes on past it.
    var zoom = ArtFraming.zoomNow
    var far = Offset.Zero
    var begun = false
    do {
        val e = awaitPointerEvent()
        val pan = e.calculatePan()
        val by = e.calculateZoom()
        far += pan
        if (!begun && (far.getDistance() > slop || abs(by - 1f) > 0.01f)) begun = true
        if (begun && (pan != Offset.Zero || by != 1f)) {
            zoom = (zoom * by).coerceIn(0.02f, Framing.MAX_ZOOM)
            on(pan, zoom, e.calculateCentroid().takeIf { it != Offset.Unspecified } ?: Offset.Zero)
        }
        e.changes.forEach { it.consume() }
    } while (e.changes.any { it.pressed })
}
