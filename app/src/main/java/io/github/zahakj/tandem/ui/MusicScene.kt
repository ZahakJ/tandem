package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.music.Pane

/** A cover and the light it lets in ([Pane]). Made once for each album, off the main thread. */
@Immutable
class CoverLight(val cover: ImageBitmap, val pane: Bitmap, val sky: Color, val middle: Color, val ground: Color) {
    /** Its edge would be lost on a dark wall. */
    val dark: Boolean = (sky.luminance() + middle.luminance() + ground.luminance()) / 3 < .09f


    companion object {
        private const val SMALL = 64

        fun of(cover: Bitmap): CoverLight {
            val small = Bitmap.createScaledBitmap(cover, SMALL, SMALL, true).let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
            val px = IntArray(SMALL * SMALL)
            small.getPixels(px, 0, SMALL, 0, 0, SMALL, SMALL)
            val spots = Pane.spots(px, SMALL, SMALL)
            fun c(from: Int, to: Int) = Color(Pane.rows(spots, from, to))
            return CoverLight(cover.asImageBitmap(), Bitmap.createBitmap(Pane.light(spots), Pane.SIDE, Pane.SIDE, Bitmap.Config.ARGB_8888), c(0, 2), c(3, 5), c(6, 8))
        }
    }
}

/** The covers of albums that have none: a view of their own, always the same for the same name. */
object OwnCovers {
    /** Sky above, sky at the horizon, the light in it, the land. */
    private val views = listOf(
        listOf(0xFF35406E, 0xFFE58F7B, 0xFFFFE0B0, 0xFF2A2B52), listOf(0xFF2F6F86, 0xFFA9DCC3, 0xFFFFF4CF, 0xFF1F4A5C),
        listOf(0xFF5A3E78, 0xFFE99AA8, 0xFFFFD9C2, 0xFF3A2858), listOf(0xFF2C5A8C, 0xFFF1C27D, 0xFFFFF0CC, 0xFF243F63),
        listOf(0xFF3E6B57, 0xFFE3D28A, 0xFFFFF7D6, 0xFF274A40), listOf(0xFF6A3B47, 0xFFF0A46C, 0xFFFFE6BE, 0xFF47283A),
    ).map { v -> v.map { Color(it) } }

    fun draw(name: String, px: Int = 384): Bitmap {
        val seed = name.lowercase().hashCode() and 0x7fffffff
        val (high, low, sun, land) = views[seed % views.size]
        val a = (seed / 7 % 100) / 100f; val b = (seed / 701 % 100) / 100f
        val out = ImageBitmap(px, px)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(out), Size(px.toFloat(), px.toFloat())) {
            val w = size.width
            drawRect(Brush.verticalGradient(0f to high, .72f to low, 1f to low))
            val at = Offset(w * (.26f + .48f * a), w * (.36f + .16f * b))
            drawCircle(Brush.radialGradient(listOf(sun.copy(alpha = .55f), Color.Transparent), at, w * .42f), w * .42f, at)
            drawCircle(sun, w * .105f, at)
            for (i in 0..2) {
                val y = w * (.64f + .12f * i)
                val lean = (if ((seed shr i) and 1 == 0) 1 else -1) * w * (.05f + .05f * a)
                drawPath(hill(w, w, y, lean), lerp(lerp(low, land, .55f), land, i / 2f))
            }
        }
        return out.asAndroidBitmap()
    }
}

/** A hill over the whole width [w], from [y] down to [h]. */
private fun hill(w: Float, h: Float, y: Float, lean: Float) = Path().apply {
    moveTo(0f, y + lean); cubicTo(w * .3f, y - lean * 1.8f, w * .62f, y + lean * 1.8f, w, y - lean); lineTo(w, h); lineTo(0f, h); close()
}

/**
 * Where things stand in the room, for a room of [size] pixels. [window] is the cover, [floor] where the floor begins,
 * [reach] the part of the floor's width the light keeps to.
 */
internal class RoomPlan(val size: Size, val window: Rect, val floor: Float, private val reach: ClosedFloatingPointRange<Float> = 0f..1f) {
    /** The light on the floor at [progress] through the song: near edge left and right, then far edge right and left. */
    fun patch(progress: Float): FloatArray {
        val w = window.width
        val from = size.width * reach.start + w * .62f; val to = size.width * reach.endInclusive - w * .62f
        val far = from + (to - from) * progress.coerceIn(0f, 1f)
        // The nearer to the window, the less the sun's way moves it.
        val near = window.center.x + (far - window.center.x) * .55f
        val y0 = floor + (size.height - floor) * .10f; val y1 = size.height * .985f
        return floatArrayOf(near - w * .5f, y0, near + w * .5f, y0, far + w * .62f, y1, far - w * .62f, y1)
    }
}

/** Every color raised to the light half, and a little fuller. */
private val stained by lazy {
    android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
        setSaturation(1.5f)
        postConcat(android.graphics.ColorMatrix(floatArrayOf(.50f, 0f, 0f, 0f, 122f, 0f, .50f, 0f, 0f, 118f, 0f, 0f, .50f, 0f, 108f, 0f, 0f, 0f, 1f, 0f)))
    })
}

/** Grain of a painted wall, so that it is a wall and its shades don't band. One small picture, made once, laid side by side. */
private val grain by lazy {
    val rnd = java.util.Random(7)
    val b = Bitmap.createBitmap(IntArray(96 * 96) { (rnd.nextInt(14) shl 24) or if (rnd.nextBoolean()) 0xFFFFFF else 0 }, 96, 96, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(b.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/**
 * The room a song plays in: the cover is its window, and the cover's colors fall on the floor as light. The light goes
 * across the room as the song goes on. Two layers: the room, drawn once, and the light, drawn again only when
 * [progress] says something else (once a second at most, see rememberPlace). Nothing here runs by itself. The wall goes
 * on [above] the room, behind the bar at the top.
 */
@Composable
internal fun WindowRoom(light: CoverLight, plan: (Size, Density) -> RoomPlan, progress: () -> Float, modifier: Modifier = Modifier, above: Dp = 0.dp) {
    val night = Palette.Night
    val day = night.luminance() > .5f
    // By day a white wall and a wooden floor in the sun; at night the wall takes the cover's color.
    val wall = if (day) lerp(lerp(night, Color.White, .45f), light.middle, .06f) else lerp(night, light.middle, .20f)
    val floor = if (day) lerp(lerp(wall, Color(0xFFB98F63), .42f), light.middle, .08f) else lerp(lerp(wall, Color(0xFF6B4A36), .34f), Color.Black, .16f)
    val glow = if (day) lerp(light.sky, Color(0xFFFFF6E0), .72f) else lerp(light.sky, Color.White, .22f)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val room = plan(size, this)
            val win = room.window
            val deep = size.height - room.floor
            val top = Offset(0f, -above.toPx()); val whole = Size(size.width, room.floor - top.y)
            // The wall: lighter by the window, darker to the far corner and up under the ceiling.
            drawRect(wall, top, whole)
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (day) .06f else .30f), Color.Transparent), top.y, room.floor * .45f), top, whole)
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (day) .06f else .28f)), win.right, size.width), top, whole)
            drawRect(Brush.radialGradient(listOf(glow.copy(alpha = if (day) .70f else .42f), glow.copy(alpha = if (day) .25f else .13f), Color.Transparent), win.center, win.width * 1.7f), top, whole)
            // The floor: boards going away from us, and the wall's shade where the two meet.
            drawRect(Brush.verticalGradient(listOf(lerp(floor, Color.Black, if (day) .05f else .16f), lerp(floor, Color.White, if (day) .10f else .05f)), room.floor, size.height), Offset(0f, room.floor), Size(size.width, deep))
            val line = Color.Black.copy(alpha = if (day) .07f else .20f)
            val eye = Offset(size.width * .5f, room.floor - deep * 1.6f)
            for (i in -9..9) {
                val x = size.width * (.5f + i * .115f)
                val back = eye.x + (x - eye.x) * (room.floor - eye.y) / (size.height - eye.y)
                drawLine(line, Offset(back, room.floor), Offset(x, size.height), 1.dp.toPx())
            }
            val board = deep * .075f
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (day) .16f else .34f), Color.Transparent), room.floor, room.floor + deep * .22f), Offset(0f, room.floor), Size(size.width, deep * .22f))
            drawRect(lerp(wall, Color.White, if (day) .55f else .07f), Offset(0f, room.floor - board), Size(size.width, board))
            drawLine(Color.Black.copy(alpha = if (day) .10f else .30f), Offset(0f, room.floor - board), Offset(size.width, room.floor - board), 1.dp.toPx())
            drawRect(grain, top, Size(size.width, size.height - top.y), alpha = if (day) .5f else .7f)
        }
        val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
        val beam = remember { Path() }
        val fall = remember { Matrix() }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val room = plan(size, this)
            val win = room.window
            val q = room.patch(progress())
            // The light on its way through the air, hardly there.
            beam.rewind(); beam.moveTo(win.left, win.bottom); beam.lineTo(win.right, win.bottom); beam.lineTo(q[2], q[3]); beam.lineTo(q[0], q[1]); beam.close()
            drawPath(beam, Brush.verticalGradient(listOf(glow.copy(alpha = if (day) .30f else .12f), Color.Transparent), win.bottom, q[1]))
            val s = Pane.SIDE.toFloat()
            fall.setPolyToPoly(floatArrayOf(0f, 0f, s, 0f, s, s, 0f, s), 0, q, 0, 4)
            // Light is added to the floor, so its boards show through; it isn't a sheet laid on it.
            paint.blendMode = if (day) android.graphics.BlendMode.HARD_LIGHT else android.graphics.BlendMode.SCREEN
            paint.alpha = if (day) 235 else 240
            // By day it is stained glass: the dark in a cover lets the sun through as it is, and never dirties the floor.
            paint.colorFilter = if (day) stained else null
            drawIntoCanvas { it.nativeCanvas.drawBitmap(light.pane, fall, paint) }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val win = plan(size, this).window
            val r = CornerRadius(6.dp.toPx())
            for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = if (day) .05f else .12f), win.topLeft + Offset(-i.dp.toPx(), (i * 2).dp.toPx()), Size(win.width + (i * 2).dp.toPx(), win.height), r)
            drawCover(light.cover, win, r)
            // A dark cover would melt into the wall at night, a pale one by day: a thin light round it, or a thin shade.
            val rim = 1.5.dp.toPx()
            val edge = if (day) Color.Black.copy(alpha = .10f) else lerp(glow, Color.White, .4f).copy(alpha = if (light.dark) .42f else .12f)
            drawRoundRect(edge, win.topLeft + Offset(rim / 2, rim / 2), Size(win.width - rim, win.height - rim), r, Stroke(rim))
            // The sill.
            drawRoundRect(lerp(wall, Color.White, if (day) .85f else .30f), Offset(win.left - win.width * .035f, win.bottom), Size(win.width * 1.07f, 6.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (day) .10f else .24f), Color.Transparent), win.bottom + 6.dp.toPx(), win.bottom + 16.dp.toPx()), Offset(win.left, win.bottom + 6.dp.toPx()), Size(win.width, 10.dp.toPx()))
        }
    }
}

/**
 * The same room's wall behind the covers, with a little of [light]'s light lying across it. Drawn once; only a change
 * of the light fades, and then nothing here runs.
 */
@Composable
internal fun WallLight(light: CoverLight?, above: Dp) {
    val night = Palette.Night
    val day = night.luminance() > .5f
    val wall = if (day) lerp(night, Color.White, .40f) else lerp(night, Color(0xFF6A6478), .13f)
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val top = Offset(0f, -above.toPx()); val whole = Size(size.width, size.height - top.y)
        drawRect(wall, top, whole)
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (day) .06f else .28f), Color.Transparent), top.y, size.height * .5f), top, whole)
        drawRect(grain, top, whole, alpha = if (day) .5f else .7f)
    }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    val fall = remember { Matrix() }
    androidx.compose.animation.Crossfade(light, Modifier.fillMaxSize(), Motion.fade(420), label = "wall-light") { l ->
        if (l != null) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val s = Pane.SIDE.toFloat(); val w = size.width; val h = size.height; val up = -above.toPx()
            // Slanting down across the wall, as from a window high on the side where reading begins.
            val q = floatArrayOf(w * .10f, up, w * .68f, up, w * 1.04f, h * 1.05f, w * .40f, h * 1.05f)
            if (layoutDirection == LayoutDirection.Rtl) for (i in q.indices step 2) q[i] = w - q[i]
            fall.setPolyToPoly(floatArrayOf(0f, 0f, s, 0f, s, s, 0f, s), 0, q, 0, 4)
            paint.alpha = if (day) 120 else 62
            paint.colorFilter = if (day) stained else null
            drawIntoCanvas { it.nativeCanvas.drawBitmap(l.pane, fall, paint) }
        }
    }
}

/** The cover filling [to], cut to a square from its middle. */
private fun DrawScope.drawCover(c: ImageBitmap, to: Rect, r: CornerRadius) {
    val side = minOf(c.width, c.height)
    clipPath(Path().apply { addRoundRect(RoundRect(to, r)) }) {
        drawImage(
            c, IntOffset((c.width - side) / 2, (c.height - side) / 2), IntSize(side, side),
            IntOffset(to.left.toInt(), to.top.toInt()), IntSize(to.width.toInt() + 1, to.height.toInt() + 1), filterQuality = FilterQuality.Medium,
        )
    }
}
