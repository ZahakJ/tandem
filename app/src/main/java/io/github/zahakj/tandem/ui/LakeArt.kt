package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import coil.transform.Transformation
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What Lantern lake is painted with. Whatever keeps its shape (a lantern with its game's cover, the hills, the ripples)
 * is painted once, away from the main thread, so a step of the scene only puts pictures in their places.
 */
internal object LakeArt {
    private fun c(argb: Long) = Color(argb)
    private fun vertical(from: Float, to: Float, vararg stops: Pair<Float, Color>) =
        LinearGradient(0f, from, 0f, to, IntArray(stops.size) { stops[it].second.toArgb() }, FloatArray(stops.size) { stops[it].first }, Shader.TileMode.CLAMP)

    fun smooth(p: Float): Float { val x = p.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }

    /** How far the lanterns are lit: not at all by day, fully from dusk to dawn. */
    fun lit(sky: SkyAt): Float = smooth((sky.night - 0.05f) / 0.3f)

    // --- a soft dab, the one shape all light and mist is made of

    val dab: Bitmap by lazy {
        val n = 128
        alpha(n, n) { x, y ->
            val r = sqrt((x - 63.5f) * (x - 63.5f) + (y - 63.5f) * (y - 63.5f)) / 63.5f
            if (r >= 1f) 0f else (1f - r).pow(2.2f)
        }
    }

    private fun alpha(w: Int, h: Int, at: (Int, Int) -> Float): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val row = bmp.rowBytes
        val bytes = ByteArray(row * h)
        for (y in 0 until h) for (x in 0 until w) bytes[y * row + x] = (at(x, y).coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        bmp.copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        return bmp
    }

    /** A way of light on the water, wider towards us: many dabs in one picture, so a step puts down one and not ten.
     * Each of [n] dabs is at [at] of the height, [wide] and [high] in parts of the picture and as strong as [strong]; [peak] is the sum of them where it is brightest. */
    class Way(n: Int, at: (Float) -> Float, wide: (Float) -> Float, high: Float, strong: (Float) -> Float) {
        val peak: Float
        val picture: Bitmap
        init {
            val w = 64; val h = 160
            val sum = FloatArray(w * h)
            for (k in 0 until n) {
                val v = k / (n - 1f)
                for (y in 0 until h) for (x in 0 until w) {
                    val dx = ((x + 0.5f) / w - 0.5f) * 2f / wide(v); val dy = ((y + 0.5f) / h - at(v)) / high
                    val r = sqrt(dx * dx + dy * dy)
                    if (r < 1f) sum[y * w + x] += strong(v) * (1f - r).pow(2.2f)
                }
            }
            peak = sum.max()
            picture = alpha(w, h) { x, y -> sum[y * w + x] / peak }
        }
    }

    /** Under a lantern: from a little less than half its depth to beyond it. */
    val lanternWay by lazy { Way(8, { 0.17f + 0.66f * it }, { (0.34f + 0.4f * it) / 0.74f }, 0.17f, { 0.42f * (1f - abs(it - 0.62f) * 0.9f) }) }
    /** Under the sun and the moon: from the far shore on. */
    val lightWay by lazy { Way(11, { 0.1f + 0.8f * it }, { (16f + 34f * it) / 50f }, 0.1f, { 0.6f - 0.3f * abs(it - 0.7f) }) }

    /** Puts dabs on a canvas without making anything new for each. */
    class Brush {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val to = RectF()
        fun dab(canvas: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Color, alpha: Float, blend: BlendMode = BlendMode.PLUS) {
            if (alpha <= 0.004f) return
            paint.color = color.copy(alpha = alpha.coerceIn(0f, 1f)).toArgb()
            paint.blendMode = blend
            to.set(x - rx, y - ry, x + rx, y + ry)
            canvas.drawBitmap(dab, null, to, paint)
        }

        /** The light of [way] from [y0] down to [y1], [rx] to each side of [x]. */
        fun way(canvas: Canvas, way: Way, x: Float, y0: Float, y1: Float, rx: Float, color: Color, alpha: Float, blend: BlendMode) {
            if (alpha <= 0.004f) return
            paint.color = color.copy(alpha = (alpha * way.peak).coerceIn(0f, 1f)).toArgb()
            paint.blendMode = blend
            to.set(x - rx, y0, x + rx, y1)
            canvas.drawBitmap(way.picture, null, to, paint)
        }

        /** A picture in the middle of ([x], [y]), [wide] across. */
        fun picture(canvas: Canvas, b: Bitmap, x: Float, y: Float, wide: Float, alpha: Float = 1f) {
            paint.color = -0x1000000
            paint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
            paint.blendMode = BlendMode.SRC_OVER
            val high = wide * b.height / b.width
            to.set(x - wide / 2, y - high / 2, x + wide / 2, y + high / 2)
            canvas.drawBitmap(b, null, to, paint)
        }
    }

    // --- lanterns

    /** The paper round it, in parts of the lantern's width. */
    const val MARGIN = 0.06f
    /** How wide its mouth is, in parts of its width. */
    private const val MOUTH = 0.375f

    /** How high a lantern is for its width, for a cover [tall] times as high as wide. */
    fun tall(tall: Float): Float = (tall * 0.82f + 0.36f).coerceIn(1.12f, 1.56f)

    private fun body(w: Float, h: Float) = Path().apply {
        val t = 0.5f * w
        val b = MOUTH * w
        moveTo(-b, h)
        cubicTo(-b * 1.12f, h * 0.78f, -t, h * 0.56f, -t, h * 0.3f)
        cubicTo(-t, h * 0.1f, -t * 0.62f, 0f, 0f, 0f)
        cubicTo(t * 0.62f, 0f, t, h * 0.1f, t, h * 0.3f)
        cubicTo(t, h * 0.56f, b * 1.12f, h * 0.78f, b, h)
        arcTo(RectF(-b, h - b * 0.17f, b, h + b * 0.17f), 0f, 180f)
        close()
    }

    /** A paper lantern [px] wide, [lit] from within; [cover] is printed on it and glows through the paper. */
    fun lantern(px: Int, cover: Bitmap?, lit: Float): Bitmap {
        val w = px.toFloat()
        val h = w * if (cover == null) 1.3f else tall(cover.height.toFloat() / cover.width)
        val m = ceil(w * MARGIN)
        val out = Bitmap.createBitmap((w + 2 * m).toInt(), ceil(h + w * 0.065f + 2 * m).toInt(), Bitmap.Config.ARGB_8888)
        val x = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val all = RectF(-w, -m, w, h * 1.3f)
        val brush = Brush()
        x.translate(m + w / 2, m)
        x.save()
        x.clipPath(body(w, h))
        // The paper itself.
        paint.shader = vertical(
            0f, h, 0f to lerp(c(0xFFF4EBDA), c(0xFFC9561F), lit), 0.5f to lerp(c(0xFFF6EEDD), c(0xFFFF9A3C), lit), 1f to lerp(c(0xFFFFF8EA), c(0xFFFFE08E), lit),
        )
        x.drawRect(all, paint)
        paint.shader = null
        if (cover != null) print(x, cover, w, h, lit)
        // The flame's light in it, strongest at the mouth.
        brush.dab(x, 0f, h, w * 0.66f, h * 0.5f, c(0xFFFFC060), 0.7f * lit, BlendMode.SCREEN)
        brush.dab(x, 0f, h * 1.02f, w * 0.4f, h * 0.24f, c(0xFFFFF3C8), 0.9f * lit, BlendMode.SCREEN)
        // It is round: darker to its sides and its top.
        val shade = lerp(c(0xFFB9BED0), c(0xFF8A2E14), lit)
        paint.blendMode = BlendMode.MULTIPLY
        paint.shader = LinearGradient(
            -w / 2, 0f, w / 2, 0f, intArrayOf(shade.copy(alpha = 0.7f).toArgb(), shade.copy(alpha = 0.2f).toArgb(), shade.copy(alpha = 0f).toArgb(), shade.copy(alpha = 0f).toArgb(), shade.copy(alpha = 0.22f).toArgb(), shade.copy(alpha = 0.75f).toArgb()),
            floatArrayOf(0f, 0.13f, 0.3f, 0.72f, 0.88f, 1f), Shader.TileMode.CLAMP,
        )
        x.drawRect(all, paint)
        paint.shader = vertical(0f, h * 0.4f, 0f to shade.copy(alpha = 0.6f), 1f to shade.copy(alpha = 0f))
        x.drawRect(all, paint)
        paint.shader = null
        paint.blendMode = BlendMode.SRC_OVER
        // Bamboo ribs from the crown to the mouth, each with the light on its one side, and two hoops round it.
        val rib = lerp(c(0xFF6B6250), c(0xFF5A1C08), lit)
        paint.style = Paint.Style.STROKE
        for (f in floatArrayOf(-0.74f, -0.28f, 0.28f, 0.74f)) for (light in listOf(false, true)) {
            val seam = Path().apply {
                moveTo(MOUTH * w * f, h + 0.06f * w * sqrt(1 - f * f))
                cubicTo(0.42f * w * f, h * 0.78f, 0.5f * w * f, h * 0.56f, 0.5f * w * f, h * 0.3f)
                cubicTo(0.5f * w * f, h * 0.12f, 0.36f * w * f, h * 0.015f, 0f, 0f)
                if (light) offset(w * 0.011f, 0f)
            }
            paint.color = (if (light) c(0xFFFFF0CC).copy(alpha = 0.2f) else rib.copy(alpha = 0.32f)).toArgb()
            paint.strokeWidth = w * if (light) 0.009f else 0.011f
            x.drawPath(seam, paint)
        }
        paint.color = rib.copy(alpha = 0.22f).toArgb()
        paint.strokeWidth = w * 0.01f
        for ((y, r) in listOf(0.3f to 0.5f * w, 0.66f to 0.455f * w)) x.drawArc(RectF(-r, h * y - r * 0.15f, r, h * y + r * 0.15f), 0f, 180f, false, paint)
        x.restore()
        // The mouth, seen from below.
        val b = MOUTH * w
        val mouth = RectF(-b, h - b * 0.17f, b, h + b * 0.17f)
        paint.style = Paint.Style.FILL
        paint.color = lerp(c(0xFF8E8470), c(0xFFFFC65A), lit).toArgb()
        x.drawOval(mouth, paint)
        x.save()
        x.clipPath(Path().apply { addOval(mouth, Path.Direction.CW) })
        brush.dab(x, 0f, h, b * 0.9f, b * 0.3f, Color.White, 0.9f * lit)
        x.restore()
        paint.style = Paint.Style.STROKE
        paint.color = lerp(c(0xFF6E5B40), c(0xFF7A3512), lit).toArgb()
        paint.strokeWidth = w * 0.026f
        x.drawOval(mouth, paint)
        return out
    }

    /** The cover on the paper: its colors run out into the paper at the sides, in the middle it is as bright as itself. */
    private fun print(x: Canvas, cover: Bitmap, w: Float, h: Float, lit: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cw = w * 0.84f
        // A very long cover shows its middle.
        val ch = minOf(cw * cover.height / cover.width, h * 0.9f)
        // All of its width where the print is whole, so a title keeps its first and last letters; its edge runs on into the fade.
        val scale = w * 0.68f / cover.width
        val cy = h * 0.52f - ch / 2
        // Shrunk to a few pixels and stretched again, which blurs it.
        val tiny = Bitmap.createScaledBitmap(cover, 8, 8, true)
        var luma = 0f
        for (i in 0 until 64) { val p = tiny.getPixel(i % 8, i / 8); luma += (0.3f * (p shr 16 and 255) + 0.59f * (p shr 8 and 255) + 0.11f * (p and 255)) / 255f / 64f }
        val wash = Canvas().let { q -> Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).also { q.setBitmap(it); q.drawBitmap(tiny, 0f, 0f, null); q.drawColor(0x4DFFFFFF) } }
        paint.blendMode = BlendMode.MULTIPLY
        paint.alpha = 148
        x.drawBitmap(wash, null, RectF(-w * 0.6f, -h * 0.08f, w * 0.6f, h * 1.02f), paint)

        // A dark game's lantern is a light as well: more of the flame comes through it.
        val dark = (0.42f - luma).coerceAtLeast(0f) * lit
        val to = Matrix().apply { setScale(scale, scale); postTranslate(-cover.width * scale / 2, h * 0.52f - cover.height * scale / 2) }
        val art = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(to) }
        val area = RectF(-w * 0.6f, -h * 0.1f, w * 0.6f, h * 1.1f)
        val layer = x.saveLayer(area, Paint().apply { alpha = 225 })
        paint.blendMode = BlendMode.SRC_OVER
        paint.alpha = 255
        paint.shader = art
        val edge = w * 0.05f
        // Soft edges: the print itself fades out, whatever is on it.
        paint.maskFilter = BlurMaskFilter(w * 0.05f, BlurMaskFilter.Blur.NORMAL)
        x.drawRoundRect(RectF(-cw / 2 + edge, cy + edge, cw / 2 - edge, cy + ch - edge), w * 0.1f, w * 0.1f, paint)
        paint.maskFilter = null
        paint.shader = null
        val over = Paint()
        over.blendMode = BlendMode.SRC_ATOP
        over.shader = RadialGradient(0f, h * 0.95f, h, intArrayOf(c(0xFFFFC878).copy(alpha = (0.2f * lit + 0.75f * dark).coerceAtMost(0.5f)).toArgb(), c(0xFFFFB65C).copy(alpha = (0.08f * lit + 0.35f * dark).coerceAtMost(0.3f)).toArgb()), null, Shader.TileMode.CLAMP)
        x.drawRect(area, over)
        x.restoreToCount(layer)
        // Its light parts shine.
        if (lit > 0f) {
            val shine = x.saveLayer(area, Paint().apply { blendMode = BlendMode.SCREEN; alpha = (0.4f * lit * (1f - 0.7f * luma) * 255).toInt() })
            paint.shader = art
            paint.maskFilter = BlurMaskFilter(w * 0.05f, BlurMaskFilter.Blur.NORMAL)
            x.drawRoundRect(RectF(-cw / 2 + edge, cy + edge, cw / 2 - edge, cy + ch - edge), w * 0.1f, w * 0.1f, paint)
            x.restoreToCount(shine)
        }
    }

    /** Prints a game's cover on a lantern, on Coil's worker. */
    class Print(private val px: Int, private val lit: Float, stamp: Int) : Transformation {
        override val cacheKey = "lake-lantern:$px:$lit:$stamp"
        override suspend fun transform(input: Bitmap, size: coil.size.Size): Bitmap = lantern(px, input, lit)
    }

    /** The flame at a lantern's mouth, 1 by 1.6. */
    val flame: Bitmap by lazy {
        val s = 60f
        Bitmap.createBitmap(60, 96, Bitmap.Config.ARGB_8888).also { b ->
            val x = Canvas(b)
            x.translate(s / 2, 74f)
            val path = Path().apply {
                moveTo(0f, -70f); cubicTo(9f, -46f, 27f, -22f, 18f, 2f); cubicTo(12f, 15f, -12f, 15f, -18f, 2f); cubicTo(-27f, -22f, -9f, -46f, 0f, -70f); close()
            }
            x.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.NORMAL)
                shader = vertical(-70f, 14f, 0f to c(0xFFFFD98A).copy(alpha = 0f), 0.35f to c(0xFFFFF0B8).copy(alpha = 0.9f), 1f to Color.White)
            })
        }
    }

    val moon: Bitmap by lazy {
        val n = 160
        val r = n / 2f
        Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888).also { b ->
            val x = Canvas(b)
            val disc = Path().apply { addCircle(r, r, r - 1.5f, Path.Direction.CW) }
            val brush = Brush()
            x.drawPath(disc, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c(0xFFFBF4DF).toArgb() })
            val seas = listOf(floatArrayOf(-0.35f, -0.25f, 0.42f, 0.2f), floatArrayOf(0.3f, 0.1f, 0.36f, 0.17f), floatArrayOf(-0.1f, 0.5f, 0.4f, 0.15f), floatArrayOf(0.25f, -0.5f, 0.24f, 0.14f), floatArrayOf(-0.6f, 0.25f, 0.25f, 0.12f))
            for ((a, d, s, o) in seas) brush.dab(x, r + a * r, r + d * r, s * r * 1.5f, s * r * 1.3f, c(0xFF9A93A0), o * 3f, BlendMode.SRC_ATOP)
            brush.dab(x, r * 1.9f, r * 1.7f, r * 1.3f, r * 1.3f, c(0xFF4A5478), 0.35f, BlendMode.SRC_ATOP)
        }
    }

    // --- noise, for the hills and the ripples

    private val grid = Random(7).let { r -> FloatArray(65_536) { r.nextFloat() } }
    private fun noise(x: Float, y: Float): Float {
        val fx = floor(x); val fy = floor(y)
        val i = fx.toInt(); val j = fy.toInt()
        val p = smooth(x - fx); val q = smooth(y - fy)
        fun g(a: Int, b: Int) = grid[(a and 255) + ((b and 255) shl 8)]
        val up = g(i, j) + (g(i + 1, j) - g(i, j)) * p
        val low = g(i, j + 1) + (g(i + 1, j + 1) - g(i, j + 1)) * p
        return up + (low - up) * q
    }
    private fun rough(x0: Float, y0: Float, times: Int): Float {
        var x = x0; var y = y0; var a = 0.5f; var sum = 0f; var all = 0f
        repeat(times) { sum += a * noise(x, y); all += a; a /= 2; x = x * 2.03f + 17f; y = y * 2.03f + 31f }
        return sum / all
    }

    /**
     * The ripples on a piece of the lake [w] x [h] px that begins [from] below the shore, on a lake [all] deep (both in
     * the same px): finer the further away, and even where they would be finer than a pixel.
     */
    fun ripples(w: Int, h: Int, from: Float, all: Float, seed: Int): Bitmap = alpha(w, h) { i, j ->
        val z = 1f / ((from + j) / all * 0.95f + 0.045f)
        val x = (i.toFloat() / w - 0.5f) * z * (w / all) * 5.2f
        val y = z * 26f
        val n = rough(x + seed * 11, y * 1.35f + seed * 5, 3) * 0.6f + noise(x * 2.6f + seed, y * 3.1f) * 0.2f + rough(x * 3.1f + seed * 3, y * 2.9f + 4, 2) * 0.2f
        val a = smooth((n - 0.46f) / 0.17f)
        a + (0.36f - a) * smooth(z / 16f - 0.45f)
    }

    // --- the shore

    /** Where the houses of the village stand, in parts of the width, and how large each is. */
    val houses = listOf(0.538f to 0.2f, 0.546f to 0.75f, 0.5575f to 0.35f, 0.566f to 1f, 0.5785f to 0.5f, 0.606f to 0.15f, 0.614f to 0.6f, 0.6245f to 0.3f, 0.688f to 0.55f, 0.697f to 0.2f)

    private fun ridge(x: Float, k: Int): Float {
        val o = k * 37.7f
        val f = floatArrayOf(2.2f, 2.9f, 3.4f, 4.2f)[k]
        return rough(x * f + o, o, 5) * 0.75f + 0.25f * abs(sin(x * f * 1.3f + k * 1.9f))
    }

    private fun Path.pine(x: Float, y: Float, h: Float, r: Random) {
        val n = 6
        moveTo(x, y - h)
        for (i in 1..n) { val p = i.toFloat() / n; val w = h * 0.2f * p * (0.85f + 0.3f * r.nextFloat()); lineTo(x + w, y - h + h * p * 0.94f); lineTo(x + w * 0.45f, y - h + h * p * 0.9f) }
        lineTo(x, y)
        for (i in n downTo 1) { val p = i.toFloat() / n; val w = h * 0.2f * p * (0.85f + 0.3f * r.nextFloat()); lineTo(x - w * 0.45f, y - h + h * p * 0.9f); lineTo(x - w, y - h + h * p * 0.94f) }
        close()
    }

    /** How much of the sky's height the land takes, and how far it reaches over each side, for it wanders. */
    const val LAND = 0.4f
    const val SPARE = 0.015f

    /** The land: rows of hills in the mist, the nearer the darker, woods, and a village with its pier. [w] is the screen's
     * width and [h] the shore's height on it, [u] a dp; the picture is as wide as both and [SPARE] at each side. */
    fun land(sky: SkyAt, w: Float, h: Float, u: Float): Bitmap {
        val spare = w * SPARE
        val high = h * LAND
        val out = Bitmap.createBitmap((w + 2 * spare).toInt().coerceAtLeast(1), ceil(high).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val x = Canvas(out)
        x.translate(spare, high - h)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val brush = Brush()
        val s = sky.colors
        val dark = lerp(c(0xFF16304A), c(0xFF050A18), (sky.night * 1.3f).coerceAtMost(1f))
        val talls = floatArrayOf(0.30f, 0.235f, 0.16f, 0.085f)
        val nears = floatArrayOf(0.3f, 0.5f, 0.7f, 0.88f)
        val mist = floatArrayOf(0.085f, 0.05f, 0.024f)
        for (k in 0..3) {
            val tall = h * talls[k]
            val r = Random(k + 90)
            fun top(p: Float) = h - tall * (0.35f + 0.75f * ridge(p, k)) * (if (k == 3) 0.55f + 0.65f * (abs(p - 0.52f) * 2).pow(1.5f) else 1f)
            val path = Path().apply {
                moveTo(-spare, h + 2)
                for (i in -4..264) lineTo(w * i / 260f, top(i / 260f))
                lineTo(w + spare, h + 2)
                close()
            }
            if (k >= 2) {
                val n = if (k == 2) 170 else 120
                for (i in 0 until n) {
                    val p = (i + r.nextFloat()) / n
                    if (k == 3 && p > 0.36f && p < 0.74f && r.nextFloat() < 0.8f) continue
                    path.pine(w * p, top(p) + 3 * u, (if (k == 2) 5 + 5 * r.nextFloat() else 9 + 15 * r.nextFloat() * (0.4f + abs(p - 0.5f) * 1.4f)) * u, r)
                }
            }
            paint.shader = vertical(h - tall * 1.1f, h, 0f to lerp(lerp(s[3], s[1], 0.5f), dark, nears[k]), 1f to lerp(lerp(s[3], s[2], 0.35f), dark, nears[k] * 0.72f))
            x.drawPath(path, paint)
            if (k < 3) for (i in 0..4) brush.dab(x, w * ((i * 0.27f + k * 0.13f) % 1.2f - 0.1f), h - h * mist[k], w * 0.3f, h * 0.06f, lerp(s[4], Color.White, 0.2f * (1f - sky.night)), 0.42f - 0.05f * k, BlendMode.SRC_OVER)
        }
        paint.shader = null
        val wall = lerp(dark, Color.Black, 0.3f).toArgb()
        paint.color = wall
        x.drawRect(w * 0.485f, h - 2.2f * u, w * 0.635f, h - u, paint)
        for (i in 0..8) x.drawRect(w * (0.49f + i * 0.017f), h - 2 * u, w * (0.49f + i * 0.017f) + 0.8f * u, h + u, paint)
        val lit = lit(sky)
        houses.forEachIndexed { i, (at, big) ->
            val left = w * at; val y = h - u
            val hh = (4 + 4 * big) * u; val ww = (5 + 5 * big) * u
            paint.color = wall
            x.drawRect(left, y - hh, left + ww, h + 2, paint)
            x.drawPath(Path().apply { moveTo(left - 1.6f * u, y - hh); lineTo(left + ww / 2, y - hh - 3.6f * u); lineTo(left + ww + 1.6f * u, y - hh); close() }, paint)
            if (lit > 0.05f) {
                brush.dab(x, left + ww / 2, y - hh / 2, 11 * u, 7 * u, c(0xFFFF9E40), 0.3f * lit)
                // Dim, and over their glow: they stand nearly still all night (SaverShot.hourLake).
                paint.color = c(0xFFC97628).copy(alpha = 0.8f * lit).toArgb()
                x.drawRect(left + ww * 0.28f, y - hh * 0.68f, left + ww * 0.48f, y - hh * 0.34f, paint)
                if (i % 2 == 1) x.drawRect(left + ww * 0.6f, y - hh * 0.68f, left + ww * 0.8f, y - hh * 0.34f, paint)
            }
        }
        return out
    }

    /** What lies thinly over the sky: the milky way by night, long clouds in the last light and by day. A quarter as large as the sky. */
    fun haze(sky: SkyAt, w: Float, h: Float): Bitmap {
        val out = Bitmap.createBitmap((w / 4).toInt().coerceAtLeast(1), (h / 4).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val x = Canvas(out)
        x.scale(out.width / w, out.height / h)
        val u = w / 832f
        val brush = Brush()
        val night = (sky.night - 0.2f) * 1.25f
        if (night > 0f) {
            val r = Random(41)
            val tints = listOf(c(0xFF6A78C8), c(0xFF9A78C0), c(0xFF4F86B8))
            for (i in 0..45) {
                val p = i / 45f
                brush.dab(x, w * (0.2f + 0.85f * p) + (r.nextFloat() - 0.5f) * 70 * u, h * (0.62f - 0.72f * p) + (r.nextFloat() - 0.5f) * 46 * u, (40 + 50 * r.nextFloat()) * u, (26 + 30 * r.nextFloat()) * u, tints[i % 3], 0.06f * night, BlendMode.SRC_OVER)
            }
        }
        val clouds = 1f - smooth((sky.night - 0.75f) / 0.25f)
        if (clouds > 0f) {
            val r = Random(12)
            val tint = lerp(sky.colors[4], Color.White, 0.35f * (1f - sky.night))
            for (i in 0..8) {
                val y = h * (0.24f + 0.055f * i + 0.03f * r.nextFloat())
                val at = w * r.nextFloat()
                repeat(7) { brush.dab(x, at + (r.nextFloat() - 0.5f) * w * 0.42f, y + (r.nextFloat() - 0.5f) * 6 * u, (60 + 90 * r.nextFloat()) * u, (3 + 4.5f * r.nextFloat()) * u, tint, 0.2f * clouds, BlendMode.SRC_OVER) }
            }
        }
        return out
    }
}
