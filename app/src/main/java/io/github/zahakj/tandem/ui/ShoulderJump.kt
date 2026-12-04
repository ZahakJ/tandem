package io.github.zahakj.tandem.ui

import android.view.KeyEvent
import androidx.annotation.StringRes
import io.github.zahakj.tandem.R

/*
 * L1 and R1 inside a folder, a system or a collection, by how it is shown. Only a grid has a zoom (bigger or smaller
 * tiles); in every other view the shoulders move the highlight a long way at once, the way that view is laid out:
 *
 * - Grid: zoom, as on the home grid.
 * - List: a page up or down (five rows).
 * - Carousel: five covers back or on, towards the end in the reading direction (to the left in right to left).
 * - Shelf: the shelf above or below.
 * - Case: a page up or down (three rows of cartridges).
 *
 * L2 / R2 still jump by letter (QuickJump) in every view. The hint row names what the shoulders do here ([label]).
 * Plain Kotlin, tested in ShoulderJumpTest.
 */
object ShoulderJump {
    /** A jump: the D-pad key to press and how many times. */
    data class Move(val key: Int, val steps: Int)

    /** True when L1 / R1 zoom in [view] (only the grid). */
    fun zooms(view: String): Boolean = view == "grid" || view !in VIEWS

    private val VIEWS = setOf("grid", "list", "carousel", "shelf", "case")

    /** What L1 ([by] -1) or R1 (1) does in [view], or null where they zoom. */
    fun move(view: String, by: Int, rtl: Boolean): Move? {
        if (by == 0 || zooms(view)) return null
        val forward = by > 0
        return when (view) {
            "list" -> Move(if (forward) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP, 5)
            "carousel" -> Move(if (forward != rtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT, 5)
            "shelf" -> Move(if (forward) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP, 1)
            else -> Move(if (forward) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP, 3)
        }
    }

    /** The hint for L1 / R1 in [view]: Zoom, Page, Skip 5 or Shelf. */
    @StringRes
    fun label(view: String): Int = when {
        zooms(view) -> R.string.screens_switch_zoom
        view == "carousel" -> R.string.screens_switch_skip
        view == "shelf" -> R.string.screens_switch_shelf
        else -> R.string.screens_switch_page
    }

    /** Does the jump for L1 / R1 in [view]; false where they zoom instead. */
    fun run(ctx: android.content.Context, view: String, by: Int): Boolean {
        val m = move(view, by, rtlNow) ?: return false
        (ctx as? io.github.zahakj.tandem.MainActivity)?.pageJump(m.key, m.steps)
        return true
    }
}
