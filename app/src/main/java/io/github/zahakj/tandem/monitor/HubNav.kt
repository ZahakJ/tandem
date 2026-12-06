package io.github.zahakj.tandem.monitor

import android.view.KeyEvent

/*
 * Moving around Tandem's panel with the controller (pure, tested in HubNavTest).
 *
 * The panel is an overlay window in another process, not one of Tandem's screens, so it keeps its own highlight: a
 * spot in rows of items ([Grid]), moved by the D-pad and acted on with A. The Thor's D-pad reaches the window as
 * motion that Android turns into arrow keys; [Pad.of] reads those and the buttons.
 */

enum class Pad { Up, Down, Left, Right, A, B, X, Y, L1, R1, Start;

    companion object {
        fun of(keyCode: Int): Pad? = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> Up
            KeyEvent.KEYCODE_DPAD_DOWN -> Down
            KeyEvent.KEYCODE_DPAD_LEFT -> Left
            KeyEvent.KEYCODE_DPAD_RIGHT -> Right
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> A
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> B
            KeyEvent.KEYCODE_BUTTON_X -> X
            KeyEvent.KEYCODE_BUTTON_Y -> Y
            KeyEvent.KEYCODE_BUTTON_L1 -> L1
            KeyEvent.KEYCODE_BUTTON_R1 -> R1
            KeyEvent.KEYCODE_BUTTON_START -> Start
            else -> null
        }

        /** The key that stands for [p] (a press made from a hat or the stick). */
        fun keyCode(p: Pad): Int = when (p) {
            Up -> KeyEvent.KEYCODE_DPAD_UP
            Down -> KeyEvent.KEYCODE_DPAD_DOWN
            Left -> KeyEvent.KEYCODE_DPAD_LEFT
            Right -> KeyEvent.KEYCODE_DPAD_RIGHT
            A -> KeyEvent.KEYCODE_BUTTON_A
            B -> KeyEvent.KEYCODE_BUTTON_B
            X -> KeyEvent.KEYCODE_BUTTON_X
            Y -> KeyEvent.KEYCODE_BUTTON_Y
            L1 -> KeyEvent.KEYCODE_BUTTON_L1
            R1 -> KeyEvent.KEYCODE_BUTTON_R1
            Start -> KeyEvent.KEYCODE_BUTTON_START
        }
    }
}

/**
 * The D-pad when it comes as a hat (an Xbox-style pad, AXIS_HAT_X / Y) and the left stick, as D-pad presses: a press
 * when one is pushed past [on] in a direction it wasn't already, nothing more until it comes back under [off] (so one
 * push is one step, and a stick resting near the middle never jitters). Plain, tested in HubNavTest.
 */
class StickPad(private val on: Float = 0.5f, private val off: Float = 0.3f) {
    private var hat: Pad? = null
    private var stick: Pad? = null

    /** The presses a motion with these axes makes. */
    fun feed(hatX: Float, hatY: Float, x: Float, y: Float): List<Pad> {
        val out = ArrayList<Pad>(2)
        dir(hatX, hatY, hat).let { (now, pressed) -> hat = now; pressed?.let(out::add) }
        dir(x, y, stick).let { (now, pressed) -> stick = now; pressed?.let(out::add) }
        return out
    }

    private fun dir(x: Float, y: Float, was: Pad?): Pair<Pad?, Pad?> {
        val ax = kotlin.math.abs(x)
        val ay = kotlin.math.abs(y)
        val strong = maxOf(ax, ay)
        if (strong < off) return null to null
        if (strong < on) return was to null
        val now = if (ax >= ay) (if (x > 0) Pad.Right else Pad.Left) else (if (y > 0) Pad.Down else Pad.Up)
        return now to now.takeIf { it != was }
    }
}

/** A highlighted item: its row and its place in that row. */
data class Spot(val row: Int, val col: Int)

/**
 * Rows of items, [rows] holding how many each has. Up and down keep to the same part of the width (the third item of
 * six lands on the second of four); left and right stop at the ends, and swap in right to left ([rtl]), where the
 * first item is on the right.
 */
class Grid(val rows: List<Int>) {
    fun clamp(s: Spot): Spot {
        val live = rows.indices.filter { rows[it] > 0 }
        if (live.isEmpty()) return Spot(0, 0)
        val r = live.minByOrNull { kotlin.math.abs(it - s.row) } ?: 0
        return Spot(r, s.col.coerceIn(0, rows[r] - 1))
    }

    fun move(from: Spot, pad: Pad, rtl: Boolean = false): Spot {
        val s = clamp(from)
        return when (pad) {
            Pad.Left, Pad.Right -> {
                val forward = (pad == Pad.Right) != rtl
                Spot(s.row, (s.col + if (forward) 1 else -1).coerceIn(0, rows[s.row] - 1))
            }
            Pad.Up, Pad.Down -> {
                val step = if (pad == Pad.Down) 1 else -1
                var r = s.row + step
                while (r in rows.indices && rows[r] == 0) r += step
                if (r !in rows.indices) s else Spot(r, across(s.col, rows[s.row], rows[r]))
            }
            else -> s
        }
    }

    /** The place in a row of [to] items under place [col] of a row of [from]: the one whose middle is nearest. */
    private fun across(col: Int, from: Int, to: Int): Int {
        if (from <= 1 || to <= 1) return if (to <= 1) 0 else ((to - 1) / 2)
        val mid = (col + 0.5f) / from
        return (mid * to).toInt().coerceIn(0, to - 1)
    }
}
