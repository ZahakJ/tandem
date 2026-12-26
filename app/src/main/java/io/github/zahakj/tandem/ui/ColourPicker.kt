package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * Any colour, wherever one is picked (the accent, a folder's or a tile's colour, a status of your own): the ready
 * swatches come first, and "Custom colour" opens this one picker. A wheel holds every hue (round it) at every
 * strength (from the white middle out), a slider beside it the brightness. The thing being coloured is shown in the
 * colour under the point, live, and nothing is changed until A keeps it: B leaves everything as it was.
 *
 * On a pad the D-pad or the stick moves the point (a held D-pad gathers speed), L1 / R1 darken and brighten, X types
 * a code instead (#RGB or #RRGGBB, with or without the #). By touch the wheel and the slider are dragged.
 */

/** The picker's arithmetic: a point in the wheel and a brightness, to a colour and back. */
internal object ColourMath {
    /** [x], [y] in the unit disc (right is red, hues run counter-clockwise on screen), [value] 0..1. */
    fun color(x: Float, y: Float, value: Float): Color {
        val hue = ((Math.toDegrees(atan2(-y, x).toDouble()) + 360.0) % 360.0).toFloat()
        return Color.hsv(hue.coerceIn(0f, 359.999f), hypot(x, y).coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    }

    /** Where [c] is in the wheel (x, y) and how bright (z). */
    fun point(c: Color): Triple<Float, Float, Float> {
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV((c.red * 255 + 0.5f).toInt(), (c.green * 255 + 0.5f).toInt(), (c.blue * 255 + 0.5f).toInt(), hsv)
        val a = hsv[0] * PI.toFloat() / 180f
        return Triple(cos(a) * hsv[1], -sin(a) * hsv[1], hsv[2])
    }

    /** [x], [y] kept inside the wheel. */
    fun inDisc(x: Float, y: Float): Pair<Float, Float> {
        val r = hypot(x, y)
        return if (r <= 1f) x to y else x / r to y / r
    }

    /** A typed code as a colour: three or six hex digits, with or without the #, spaces around ignored. */
    fun code(text: String): Color? {
        val hex = text.trim().removePrefix("#")
        if ((hex.length != 3 && hex.length != 6) || hex.any { it.digitToIntOrNull(16) == null }) return null
        val six = if (hex.length == 3) hex.map { "$it$it" }.joinToString("") else hex
        return Color(0xFF000000 or six.toLong(16))
    }

    /** How fast a held D-pad moves the point, in wheel radii a second, [held] seconds in: slow for aim, then quick. */
    fun speed(held: Float): Float = 0.22f + 1.3f * (held / 1.1f).coerceIn(0f, 1f)

    /** One press of the D-pad: a fine step. */
    const val NUDGE = 1f / 48f

    /** One press of L1 / R1. */
    const val SHADE = 0.04f
}

object ColourPicker {
    /** An open picker: what is coloured ([title]), shown in a colour by [preview], and where the kept one goes. */
    class Ask(val title: String, val start: Color, val preview: @Composable (Color) -> Unit, val onKeep: (Color) -> Unit)

    var ask by mutableStateOf<Ask?>(null)
        private set

    /** The point in the wheel, and the brightness. */
    var x by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(0f)
        private set
    var value by mutableFloatStateOf(1f)
        private set

    val open: Boolean get() = ask != null

    /** The colour under the point. */
    val color: Color get() = ColourMath.color(x, y, value)

    // The D-pad's held directions and for how long, and the stick.
    private var padX = 0
    private var padY = 0
    private var held = 0f
    private var stickX = 0f
    private var stickY = 0f
    private var keepDown = false
    private var cancelDown = false

    /** Opens the picker on [start]. [preview] draws the real thing in the colour it is given. */
    fun open(title: String, start: Color, preview: @Composable (Color) -> Unit, onKeep: (Color) -> Unit) {
        put(start)
        padX = 0; padY = 0; held = 0f; stickX = 0f; stickY = 0f; keepDown = false; cancelDown = false
        ask = Ask(title, start.copy(alpha = 1f), preview, onKeep)
    }

    /** Leaves without a change: nothing was touched, so nothing is put back. */
    fun cancel() { if (ask != null) { ask = null; Sounds.back(); Nav.focusTick++ } }

    fun keep() {
        val a = ask ?: return
        val c = color
        ask = null
        Sounds.confirm()
        a.onKeep(c)
        Nav.focusTick++
    }

    internal fun put(c: Color) { val (px, py, v) = ColourMath.point(c); x = px; y = py; value = v }

    /** The point, from a touch at ([px], [py]) in the unit disc. */
    internal fun point(px: Float, py: Float) { val (cx, cy) = ColourMath.inDisc(px, py); x = cx; y = cy }

    internal fun shade(v: Float) { value = v.coerceIn(0f, 1f) }

    /** X: the code typed instead. A code that is none says so and changes nothing. */
    fun type() {
        if (ask == null) return
        TextEntry.ask({ Tx.s(R.string.look_colour_code_title) }, color.toHex()) { text ->
            val c = ColourMath.code(text)
            if (c == null) { Toasts.show(Tx.s(R.string.look_accent_bad)); Sounds.error() } else put(c)
        }
    }

    /** The D-pad, A and B while the picker is the top thing open. True: the key is the picker's. */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (ask == null || TextEntry.request != null) return false
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -1; KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (dx != 0 || dy != 0) {
            if (down) {
                if (repeat == 0) { point(x + dx * ColourMath.NUDGE, y + dy * ColourMath.NUDGE); if (padX == 0 && padY == 0) held = 0f }
                if (dx != 0) padX = dx else padY = dy
            } else if (dx != 0) { if (padX == dx) padX = 0 } else if (padY == dy) padY = 0
            return true
        }
        val role = TryOnKeys.of(code) ?: return false
        // Only a press that began here counts: the A that opened the picker is still down when it appears.
        if (down) { if (repeat == 0) { if (role == TryOnKeys.Role.Keep) keepDown = true else cancelDown = true } }
        else if (role == TryOnKeys.Role.Keep) { if (keepDown) { keepDown = false; keep() } }
        else if (cancelDown) { cancelDown = false; cancel() }
        return true
    }

    /** The left stick: the point follows it. True: the move is the picker's. */
    fun onMotion(ev: MotionEvent): Boolean {
        if (ask == null || TextEntry.request != null) return false
        if (!ev.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) || ev.action != MotionEvent.ACTION_MOVE) return false
        stick(ev.getAxisValue(MotionEvent.AXIS_X), ev.getAxisValue(MotionEvent.AXIS_Y))
        return true
    }

    internal fun stick(sx: Float, sy: Float) {
        val dead = 0.18f
        stickX = if (kotlin.math.abs(sx) < dead) 0f else sx
        stickY = if (kotlin.math.abs(sy) < dead) 0f else sy
    }

    /** L1 / R1 (and X), as buttons. */
    internal fun onButton(b: Button): Boolean {
        if (ask == null) return false
        when (b) {
            Button.L1 -> shade(value - ColourMath.SHADE)
            Button.R1 -> shade(value + ColourMath.SHADE)
            Button.X -> type()
            else -> Unit
        }
        // Every button is the picker's while it is up: none reaches what is under it.
        return true
    }

    /** The point moved for [dt] seconds of what is held. Nothing held: nothing written. */
    internal fun step(dt: Float) {
        if (ask == null) return
        if (padX != 0 || padY != 0) {
            held += dt
            val v = ColourMath.speed(held) * dt
            // A diagonal is no faster than a straight line.
            val k = if (padX != 0 && padY != 0) 0.7071f else 1f
            point(x + padX * v * k, y + padY * v * k)
        } else held = 0f
        if (stickX != 0f || stickY != 0f) point(x + stickX * STICK * dt, y + stickY * STICK * dt)
    }

    /** The stick pushed all the way: wheel radii a second. */
    private const val STICK = 1.25f
}

const val COLOUR_WHEEL_TAG = "colour-wheel"
const val COLOUR_SHADE_TAG = "colour-shade"

private val Hues = listOf(Color.Red, Color.Magenta, Color.Blue, Color.Cyan, Color.Green, Color.Yellow, Color.Red)

/** The picker, composed in the app root over the editors that open it, under the keyboard. */
@Composable
fun ColourPickerOverlay() {
    val ask = ColourPicker.ask
    val shown = rememberLatest(ask)
    val visible = ask != null
    PanelGuard(visible)
    InterceptButtons(visible, front = true) { b -> ColourPicker.onButton(b) }
    if (visible) LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { t ->
            if (last != 0L) ColourPicker.step(((t - last) / 1e9f).coerceIn(0f, 0.05f))
            last = t
        }
    }
    // The other screen says what the buttons do here, not what they do in the page under it.
    if (visible) HintsBelow.Show(ownsA = true) { ColourHints() }
    OverlayPanel(visible, onClose = { ColourPicker.cancel() }) {
        val a = shown ?: return@OverlayPanel
        // On a low screen the wheel is as large as the height allows, and everything beside it follows: the whole
        // picker, its buttons too, stays on the screen.
        androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
        val wheel = minOf(256.dp, maxHeight - 150.dp).coerceAtLeast(110.dp)
        PanelSurface(Modifier.width(minOf(700.dp, maxWidth)).testTag("colour-panel")) {
            Text(a.title, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                // Colours are where they are: the wheel and the slider do not turn round for a right-to-left language.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Wheel(Modifier.size(wheel))
                        Shade(Modifier.width(34.dp).height(wheel))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // The real thing, in the colour under the point.
                    Box(Modifier.fillMaxWidth().height(minOf(150.dp, wheel - 110.dp).coerceAtLeast(40.dp)).clip(RoundedCornerShape(18.dp)).background(Palette.CardHigh), contentAlignment = Alignment.Center) {
                        a.preview(ColourPicker.color)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val c = ColourPicker.color
                        // The colour it was, small, then the one it would be, with its code.
                        Box(Modifier.size(42.dp).clip(CircleShape).background(a.start).border(1.dp, Palette.Text.copy(alpha = 0.18f), CircleShape))
                        Box(
                            Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(21.dp)).background(c).border(1.dp, Palette.Text.copy(alpha = 0.18f), RoundedCornerShape(21.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Text(c.toHex(), style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr), color = readableOn(c), maxLines = 1) }
                    }
                    ButtonHint("X", Tx.s(R.string.look_colour_code), Palette.Butter, onClick = { ColourPicker.type() })
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ButtonHint("A", Tx.s(R.string.panels_layout_hint_keep), Palette.Mint, onClick = { ColourPicker.keep() })
                ButtonHint("B", Tx.s(R.string.menus_confirm_cancel), Palette.Lavender, onClick = { ColourPicker.cancel() })
                Spacer(Modifier.weight(1f))
                ButtonHint("L1", "", Palette.Sky, onClick = { ColourPicker.shade(ColourPicker.value - ColourMath.SHADE) })
                ButtonHint("R1", Tx.s(R.string.panels_quick_brightness), Palette.Sky, onClick = { ColourPicker.shade(ColourPicker.value + ColourMath.SHADE) })
            }
        }
        }
    }
}

/** The wheel's own buttons, for the other screen: Make it yours' deck draws them too (StudioDeck.kt). */
@Composable
internal fun ColourHints() {
    ButtonHint("A", Tx.s(R.string.panels_layout_hint_keep), Palette.Mint, onClick = { ColourPicker.keep() })
    ButtonHint("B", Tx.s(R.string.menus_confirm_cancel), Palette.Lavender, onClick = { ColourPicker.cancel() })
    ButtonHint("X", Tx.s(R.string.look_colour_code), Palette.Butter, onClick = { ColourPicker.type() })
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        ButtonHint("L1", "", Palette.Sky, onClick = { ColourPicker.shade(ColourPicker.value - ColourMath.SHADE) })
        ButtonHint("R1", Tx.s(R.string.panels_quick_brightness), Palette.Sky, onClick = { ColourPicker.shade(ColourPicker.value + ColourMath.SHADE) })
    }
}

/** Every hue round the wheel at every strength, as bright as the slider says, and the point. */
@Composable
private fun Wheel(modifier: Modifier) {
    Canvas(
        modifier.testTag(COLOUR_WHEEL_TAG).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                fun at(p: Offset) { val r = size.width / 2f; ColourPicker.point((p.x - r) / r, (p.y - size.height / 2f) / r) }
                at(down.position); down.consume()
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    at(c.position); c.consume()
                }
            }
        },
    ) {
        val r = size.minDimension / 2f
        drawCircle(Brush.sweepGradient(Hues, center), r)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, r), r)
        val dark = 1f - ColourPicker.value
        if (dark > 0.001f) drawCircle(Color.Black.copy(alpha = dark), r)
        // The point: a ring that shows on any colour, filled with the colour it is on.
        val at = Offset(center.x + ColourPicker.x * r, center.y + ColourPicker.y * r)
        val knob = 11.dp.toPx()
        drawCircle(Color.Black.copy(alpha = 0.45f), knob + 1.5.dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
        drawCircle(ColourPicker.color, knob, at)
        drawCircle(Color.White, knob, at, style = Stroke(3.dp.toPx()))
    }
}

/** The brightness, dark at the bottom, of the hue and strength under the point. */
@Composable
private fun Shade(modifier: Modifier) {
    Canvas(
        modifier.testTag(COLOUR_SHADE_TAG).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val pad = size.width / 2f
                fun at(p: Offset) = ColourPicker.shade(1f - (p.y - pad) / (size.height - 2 * pad))
                at(down.position); down.consume()
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    at(c.position); c.consume()
                }
            }
        },
    ) {
        val w = size.width
        val full = ColourMath.color(ColourPicker.x, ColourPicker.y, 1f)
        drawRoundRect(Brush.verticalGradient(listOf(full, Color.Black)), size = Size(w, size.height), cornerRadius = CornerRadius(w / 2f))
        val y = w / 2f + (1f - ColourPicker.value) * (size.height - w)
        val at = Offset(w / 2f, y)
        val knob = w / 2f - 3.dp.toPx()
        drawCircle(Color.Black.copy(alpha = 0.45f), knob + 1.5.dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
        drawCircle(ColourPicker.color, knob, at)
        drawCircle(Color.White, knob, at, style = Stroke(3.dp.toPx()))
    }
}

/** The mark of "any colour": every hue in a ring, for the option that opens the picker. */
@Composable
fun AnyColourMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        drawCircle(Brush.sweepGradient(Hues, center), r)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, r * 0.9f), r)
    }
}
