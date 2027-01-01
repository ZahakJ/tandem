package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.graphics.drawable.AnimatedImageDrawable
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import android.util.Log
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import java.util.Collections
import java.util.WeakHashMap

/**
 * Plays every GIF and animated WebP Tandem shows (wallpapers, tiles, the bottom screen's page), and takes pictures of
 * the screen while they play ([picture]).
 *
 * Android's own way to a picture draws it with a renderer made for it alone and deleted at once. With a running GIF in
 * it, that renderer has asked Android's drawing thread to come back for the next frame (CanvasContext::prepareTree), and
 * the thread comes back to one that is gone: Tandem closes (SIGSEGV in RenderThread::postFrameCallback). So while one
 * plays, the picture is drawn by a renderer of Tandem's that is never deleted, only stopped, which also takes back what
 * it asked for. No GIF is touched: stopping one and starting it again would send it back to its first frame.
 *
 * Main thread only.
 */
internal object MovingPictures {
    // What is playing. Held weakly: a drawable nobody shows any more goes by itself.
    private val playing: MutableSet<AnimatedImageDrawable> = Collections.newSetFromMap(WeakHashMap())

    /** The renderer for pictures, made with the first one it is needed for and kept as long as Tandem runs. */
    private val kept by lazy { HardwareRenderer().apply { setOpaque(false) } }

    val any: Boolean get() = playing.any { it.isRunning }

    fun play(d: AnimatedImageDrawable) {
        playing += d
        if (!d.isRunning) d.start()
    }

    fun rest(d: AnimatedImageDrawable) {
        playing -= d
        if (d.isRunning) d.stop()
    }

    /** [layer] as it is now, drawn by the renderer that stays. Null when that can't be had. */
    fun draw(layer: GraphicsLayer): ImageBitmap? {
        return shoot(layer.size.width, layer.size.height) { canvas ->
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(canvas), layer.size.toSize()) { drawLayer(layer) }
        }?.asImageBitmap()
    }

    /** The frame [d] is at, in its own size, without stopping it. Null when that can't be had. */
    fun still(d: AnimatedImageDrawable): Bitmap? = stillBy(d)

    /** How [still] is taken; a test without hardware buffers says it itself. */
    internal var stillBy: (AnimatedImageDrawable) -> Bitmap? = { d ->
        shoot(d.intrinsicWidth, d.intrinsicHeight) { canvas ->
            val was = d.copyBounds()
            d.setBounds(0, 0, d.intrinsicWidth, d.intrinsicHeight)
            try { d.draw(canvas) } finally { d.bounds = was }
        }
    }

    private fun shoot(w: Int, h: Int, paint: (android.graphics.Canvas) -> Unit): Bitmap? {
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val node = RenderNode("picture").apply { setPosition(0, 0, w, h) }
            val canvas = node.beginRecording()
            try { paint(canvas) } finally { node.endRecording() }
            // A reader for each picture: its buffer is the picture's own, and is never drawn to again.
            ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2, HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT).use { reader ->
                try {
                    kept.start()
                    kept.setSurface(reader.surface)
                    kept.setContentRoot(node)
                    val said = kept.createRenderRequest().setWaitForPresent(true).syncAndDraw()
                    check(said and NOT_DRAWN == 0) { "not drawn: $said" }
                } finally {
                    kept.stop()
                    kept.setContentRoot(null)
                    kept.setSurface(null)
                }
                reader.acquireNextImage()?.use { image ->
                    if (Build.VERSION.SDK_INT >= 33) image.fence.use { if (it.isValid) it.await(java.time.Duration.ofMillis(200)) }
                    image.hardwareBuffer?.use { Bitmap.wrapHardwareBuffer(it, null) }
                }
            }
        }.onFailure { Log.w("Tandem", "Picture of the screen: not drawn", it) }.getOrNull()
    }

    private const val NOT_DRAWN = HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND or HardwareRenderer.SYNC_CONTEXT_IS_STOPPED or HardwareRenderer.SYNC_FRAME_DROPPED

    /** Runs [take] with every one of them stopped. They then start from their first frame: only for when [draw] can't. */
    inline fun <T> stopped(take: () -> T): T {
        val ran = running()
        ran.forEach { it.stop() }
        try { return take() } finally { ran.forEach { if (it in running(false) && !it.isRunning) it.start() } }
    }

    fun running(now: Boolean = true): List<AnimatedImageDrawable> = playing.filter { !now || it.isRunning }
}

/**
 * This layer as a picture. Always this, never toImageBitmap itself, where a GIF may be on the layer ([MovingPictures]).
 * toImageBitmap draws at once, on this thread, so no GIF can start in the middle of it.
 */
internal suspend fun GraphicsLayer.picture(): ImageBitmap =
    if (!MovingPictures.any) toImageBitmap() else MovingPictures.draw(this) ?: MovingPictures.stopped {
        Log.w("Tandem", "Picture of the screen: the GIFs were stopped for it")
        toImageBitmap()
    }
