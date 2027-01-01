package io.github.zahakj.tandem.ui

import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import io.github.zahakj.tandem.ActiveHost
import io.github.zahakj.tandem.MainActivity
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.ExtrasStore

/*
 * Feel each move: a very light tick from the handheld's motor every time the highlight moves (grids, menus, the edit
 * screen: wherever the move sound plays), a slightly fuller one for a page turned with L1 / R1 (and none for the
 * highlight settling on the new page: SettleGate), and a fuller one when a tile is picked up or dropped. Through the window's
 * own haptic feedback, so Android's touch-feedback setting still decides whether anything is felt at all.
 */

/**
 * At most one tick per [gapMs]; while a direction is held (key repeats), one per [heldGapMs], so a fast scroll is a
 * gentle patter instead of a constant buzz. Pure, so it is unit tested.
 */
class TickGate(private val gapMs: Long = 35L, private val heldGapMs: Long = 140L) {
    private var last = Long.MIN_VALUE / 2

    fun allow(now: Long, held: Boolean): Boolean {
        if (now - last < if (held) heldGapMs else gapMs) return false
        last = now
        return true
    }
}

/**
 * After a page turn (L1 / R1 to the next tab, section or page) the new page puts its highlight where it belongs, and
 * that focus settling must not tick: one turn is one page sound and one page feel. For [windowMs] after [page], a
 * highlight move counts only once a D-pad press came after the turn ([direction]); the press that turned the page (a
 * grid's edge) doesn't count either. Pure, so it is unit tested.
 */
class SettleGate(private val windowMs: Long = 450L) {
    private var pageAt = Long.MIN_VALUE / 2
    private var directionAt = Long.MIN_VALUE / 2

    fun page(now: Long) { pageAt = now }

    fun direction(now: Long) { directionAt = now }

    fun allowMove(now: Long): Boolean = now - pageAt >= windowMs || directionAt > pageAt
}

/**
 * Whose move a highlight's tick is. Every row and tile hears that the highlight came to it, also when nobody moved it: a
 * page closed and the one under it finds its place again, row by row, which rattled like a burst of shots. So a highlight
 * that arrives ticks only for a press of a direction, once for each ([press], [spend]), and not long after it. Any other
 * button ends what a press without a move left over ([drop]). Pure, so it is unit tested.
 */
class StepGate(private val windowMs: Long = 700L) {
    private var pressedAt = NONE

    fun press(now: Long) { pressedAt = now }

    fun drop() { pressedAt = NONE }

    /** The highlight arrived: true for the first time after a press. */
    fun spend(now: Long): Boolean = (pressedAt != NONE && now - pressedAt < windowMs).also { pressedAt = NONE }

    companion object {
        private const val NONE = Long.MIN_VALUE

        fun moves(code: Int): Boolean = when (code) {
            android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
            android.view.KeyEvent.KEYCODE_BUTTON_L1, android.view.KeyEvent.KEYCODE_BUTTON_R1, android.view.KeyEvent.KEYCODE_BUTTON_L2, android.view.KeyEvent.KEYCODE_BUTTON_R2 -> true
            else -> false
        }
    }
}

object Feel {
    const val OFF = "off"
    const val LIGHT = "light"
    const val FIRM = "firm"

    val levels: List<Pair<String, String>>
        get() = listOf(OFF to Tx.s(R.string.controls_feel_off), LIGHT to Tx.s(R.string.controls_feel_light), FIRM to Tx.s(R.string.controls_feel_firm))

    private val gate = TickGate()

    private val level: String get() = ExtrasStore.settings.feelMoves

    /** The highlight moved. */
    fun move() {
        val l = level
        if (l == OFF || !gate.allow(SystemClock.uptimeMillis(), Selection.held)) return
        perform(if (l == FIRM) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.CLOCK_TICK)
    }

    /**
     * A page turned (L1 / R1): one tick a little fuller than a move's, so a new tab feels different from a new row.
     * Held shoulders patter at most about eight a second, as the page sound does.
     */
    fun page() {
        val l = level
        if (l == OFF || !pageGate.allow(SystemClock.uptimeMillis(), held = false)) return
        perform(if (l == FIRM) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /** A went down, or there is nothing more that way: as light as a step. */
    fun press() {
        val l = level
        if (l == OFF) return
        perform(if (l == FIRM) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.CLOCK_TICK)
    }

    /** A menu or a folder opened, or the screens change places. */
    fun open() {
        val l = level
        if (l == OFF || !openGate.allow(SystemClock.uptimeMillis(), held = false)) return
        perform(if (l == FIRM) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private val openGate = TickGate(gapMs = 115L, heldGapMs = 115L)

    private val pageGate = TickGate(gapMs = 115L, heldGapMs = 115L)

    /** Something was picked up, dropped or confirmed: one fuller tap. */
    fun thump() {
        if (level == OFF) return
        perform(HapticFeedbackConstants.CONFIRM)
    }

    /**
     * Something that can't be taken back was confirmed (a hold filled, a running game closed): one strong click,
     * felt on the press's own frame.
     *
     * The window's haptic feedback isn't reliable for this: Android drops it when touch vibration is off system-wide,
     * and touch vibrations can be refused while Android still counts the caller as a background app (Tandem just back
     * from a game, exactly when the Resume page is used). So it goes straight to the motor as hardware feedback (a
     * button was pressed), which neither of those stops. With Feel each move off, it is the window's own long-press
     * buzz, as before.
     */
    fun confirm() {
        if (level == OFF) { perform(HapticFeedbackConstants.LONG_PRESS); return }
        val host = ActiveHost.token as? MainActivity ?: return
        val v = vibrator ?: host.applicationContext.getSystemService(Vibrator::class.java)?.also { vibrator = it } ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val effect = VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK))
            else @Suppress("DEPRECATION") v.vibrate(effect)
        }
    }

    private var vibrator: Vibrator? = null

    /** A setting's new value, felt right away. */
    fun sample(l: String) {
        if (l == OFF) return
        perform(if (l == FIRM) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun perform(constant: Int) {
        val view = (ActiveHost.token as? MainActivity)?.window?.decorView ?: return
        runCatching { view.performHapticFeedback(constant) }
    }
}
