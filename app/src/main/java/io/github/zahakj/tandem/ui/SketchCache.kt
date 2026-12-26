package io.github.zahakj.tandem.ui

import android.util.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.zahakj.tandem.data.FolderStyle
import io.github.zahakj.tandem.data.IconGridStore
import io.github.zahakj.tandem.data.Store
import kotlin.math.ceil

/**
 * The machines as pictures: a drawing is dozens of shapes, so each is drawn once per look and size and then only
 * copied. A few sizes serve them all (each a quarter larger than the one before), so a tile that grows or shrinks
 * draws nothing new most of the time. Every system Tandem knows fits at once on a grid of three rows; a usual library
 * takes a quarter of that.
 */
internal object SketchCache {
    private data class Key(val sketch: Sketch, val look: Any, val w: Int, val h: Int)

    private val kept = object : LruCache<Key, ImageBitmap>(16 shl 20) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Room around the box for what reaches past the machine: its shadow, its rim, its glow. */
    const val ROOM = 0.12f
    private val sizes = intArrayOf(48, 64, 80, 100, 128, 160, 200, 256, 320, 400, 512)

    /** The size drawn for a box whose longer side is [px]. */
    fun sizeFor(px: Float): Int = sizes.firstOrNull { it >= px - 0.5f } ?: sizes.last()

    fun clear() = kept.evictAll()

    /** [s] as large as it is in a box of [w] x [h], with [ROOM] of the box's longer side around it. */
    fun of(s: Sketch, tag: Any, w: Int, h: Int, look: () -> SketchLook): ImageBitmap {
        val key = Key(s, tag, w, h)
        kept.get(key)?.let { return it }
        val k = fitIn(s, w.toFloat(), h.toFloat())
        val mw = s.bounds.width * k
        val mh = s.bounds.height * k
        val room = maxOf(w, h) * ROOM
        val bmp = ImageBitmap(ceil(mw + room * 2).toInt(), ceil(mh + room * 2).toInt())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bmp), Size(bmp.width.toFloat(), bmp.height.toFloat())) {
            drawSketch(s, room, room, mw, mh, look(), fill = true)
        }
        kept.put(key, bmp)
        return bmp
    }
}

/**
 * The picture a tile is showing. It holds on to it, so a page with more tiles than the cache has room for still draws
 * each one once.
 */
internal class SketchHold {
    private var key: Any? = null
    private var bmp: ImageBitmap? = null

    fun get(s: Sketch, tag: Any, w: Int, h: Int, look: () -> SketchLook): ImageBitmap {
        val k = listOf(s, tag, w, h)
        bmp?.takeIf { key == k }?.let { return it }
        return SketchCache.of(s, tag, w, h, look).also { key = k; bmp = it }
    }
}

/** [drawSketch] from the picture [hold] keeps. [tag] names the [look]: the same tag is the same look. */
internal fun DrawScope.drawKeptSketch(hold: SketchHold, s: Sketch, x: Float, y: Float, w: Float, h: Float, tag: Any, alpha: Float = 1f, look: () -> SketchLook) {
    val long = maxOf(w, h)
    if (w <= 0f || h <= 0f) return
    val k = SketchCache.sizeFor(long) / long
    val bmp = hold.get(s, tag, (w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1), look)
    withTransform({ translate(x + w / 2f - bmp.width / k / 2f, y + h / 2f - bmp.height / k / 2f); scale(1f / k, 1f / k, Offset.Zero) }) { drawImage(bmp, Offset.Zero, alpha = alpha) }
}

/** What each system's picture shows: its own choice, else the one for every system, else the machine. */
internal object ArtSubjects {
    fun of(id: String, style: FolderStyle? = null, all: String? = Store.settings.look.artSubject): ArtSubject =
        ArtSubject.of((style ?: IconGridStore.config.styles["s:$id"])?.subject) ?: ArtSubject.of(all) ?: ArtSubject.Machine
}
