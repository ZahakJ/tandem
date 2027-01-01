package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The end of a row: a direction with nothing more that way. What is highlighted leans that way and comes back, with one low
 * tick and one light buzz, so that the press is answered and not lost. Once for a press, however long it is held. With
 * motion off nothing leans; sound and buzz are the player's own settings.
 *
 * The one highlighted item (a card, a tile with its ring, a cover) reads [lean] while it is drawn: nothing recomposes.
 */
internal object RowEnd {
    /** How far, in dp, it leans at the most. */
    private const val REACH = 4f
    /** The push that takes a spring of this damping and stiffness [REACH] out: at its furthest after 27 ms, over within 0.2 s. */
    internal const val PUSH = 65f
    internal val back = Ahead(spring<Float>(0.7f, 900f))

    private val scope by lazy { CoroutineScope(AndroidUiDispatcher.Main + SupervisorJob()) }
    private val way = Animatable(0f)
    private var toward by mutableStateOf(Offset.Zero)
    private var answered = Long.MIN_VALUE

    /** Where the highlighted item stands off its place now, in pixels ([density]: pixels to a dp). Read while drawing. */
    fun lean(density: Float): Offset = way.value.let { if (it == 0f) Offset.Zero else toward * (it * REACH * density) }

    /** The direction being handed out: when its button went down, and whether a list still has more that way ([onItsWay]). */
    private var press = Long.MIN_VALUE
    private var onItsWay = false

    /** A direction pressed at [at] (KeyEvent.downTime) goes out to whatever has the highlight. */
    fun begins(at: Long) { press = at; onItsWay = false }

    /** The list is scrolling to a line that isn't there yet: no end. */
    fun onItsWay() { onItsWay = true }

    /** The highlight may not leave its row in direction [d]: that is the end of it. */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun stop(d: FocusDirection): FocusRequester {
        when (d) {
            FocusDirection.Left -> hit(KeyEvent.KEYCODE_DPAD_LEFT, press)
            FocusDirection.Right -> hit(KeyEvent.KEYCODE_DPAD_RIGHT, press)
            else -> {}
        }
        return FocusRequester.Cancel
    }

    /** Direction [code] found nothing. [press]: when the button went down (KeyEvent.downTime). */
    fun hit(code: Int, press: Long = this.press) {
        val to = when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Offset(-1f, 0f)
            KeyEvent.KEYCODE_DPAD_RIGHT -> Offset(1f, 0f)
            KeyEvent.KEYCODE_DPAD_UP -> Offset(0f, -1f)
            KeyEvent.KEYCODE_DPAD_DOWN -> Offset(0f, 1f)
            else -> return
        }
        if (onItsWay || press == answered) return
        answered = press
        Sounds.edge()
        if (Motion.still) return
        toward = to
        scope.launch { way.snapTo(0f); way.animateTo(0f, back, initialVelocity = PUSH) }
    }
}
