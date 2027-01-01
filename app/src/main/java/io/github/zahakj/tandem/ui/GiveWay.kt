package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/*
 * The icons beside the highlighted one make room for it: as it grows they move a few points aside, and back as the
 * highlight goes on, by the very spring it grows by. A held direction moves none of them, only the ring runs.
 *
 * Nothing is composed for it. A tile's layer asks how far aside it is; only the ones beside a highlight read how far
 * that has come, so a step redraws their layers and no others.
 */

/** Where an item stands on the grid, in cells. */
internal class CellBox(val col: Int, val row: Int, val w: Int = 1, val h: Int = 1)

@Stable
internal class GiveWay(private val scope: CoroutineScope) {
    /** A tile that has, or just had, the highlight: how far the ones beside it have made room. */
    private class Lit(val key: String) {
        val level = Animatable(0f)
        /** Its slot when last looked up. */
        var slot = -1
    }

    private var lit by mutableStateOf(emptyList<Lit>())

    /** The highlight rests on [key], whose neighbours make room; the ones of any other come back. */
    fun rest(key: String) {
        val l = lit.firstOrNull { it.key == key } ?: Lit(key).also { lit = lit + it }
        for (o in lit) if (o !== l) leave(o)
        scope.launch { l.level.animateTo(1f, Motion.focus()) }
    }

    /** The highlight left [key]: the room it had closes. */
    fun leave(key: String) { lit.firstOrNull { it.key == key }?.let(::leave) }

    private fun leave(l: Lit) {
        scope.launch {
            l.level.animateTo(0f, Motion.focus())
            lit = lit - l
        }
    }

    /**
     * How far aside the item at [me] is now, in shares of the whole way: right and down positive, in the order of the cells.
     * [slotOf] finds a key's slot ([slot] when it is still there), [boxOf] where a slot's item stands. Read in a layer.
     */
    fun at(key: String, me: CellBox, slotOf: (String, Int) -> Int, boxOf: (Int) -> CellBox): Offset {
        var x = 0f
        var y = 0f
        for (l in lit) {
            if (l.key == key) continue
            l.slot = slotOf(l.key, l.slot)
            if (l.slot < 0) continue
            val way = way(me, boxOf(l.slot))
            if (way == Offset.Zero) continue
            val v = l.level.value
            x += way.x * v
            y += way.y * v
        }
        return Offset(x, y)
    }

    companion object {
        /** The most an icon moves aside, in dp, and of the gap between two: it never comes close to the next one. */
        const val MOST = 3f
        const val OF_GAP = 0.35f
        /** The ones at its corners, along each side. */
        private const val CORNER = 0.6f

        /** Which way [me] makes room for [o]: straight away from it beside, above or below, a little both ways at a corner. */
        fun way(me: CellBox, o: CellBox): Offset {
            val dx = (me.col + me.w / 2f) - (o.col + o.w / 2f)
            val dy = (me.row + me.h / 2f) - (o.row + o.h / 2f)
            val gapX = abs(dx) - (me.w + o.w) / 2f
            val gapY = abs(dy) - (me.h + o.h) / 2f
            // Not touching, or one over the other.
            if (gapX > 0.01f || gapY > 0.01f || gapX < -0.01f && gapY < -0.01f) return Offset.Zero
            val besideX = gapX > -0.01f
            val besideY = gapY > -0.01f
            val part = if (besideX && besideY) CORNER else 1f
            return Offset(if (besideX) sign(dx) * part else 0f, if (besideY) sign(dy) * part else 0f)
        }
    }
}
