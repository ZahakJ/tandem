package io.github.zahakj.tandem.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.data.Shrink
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A paper and the ribbon that goes with it. [ink]: what its pattern is printed in. */
internal data class Gift(val paper: Int, val ribbon: Int, val print: Print, val ink: Int = WHITE) {
    enum class Print { Plain, Dots, Lines, Stars }

    companion object {
        private const val CREAM = 0xFFF0E4CC.toInt()
        private const val MILK = 0xFFF7F1E8.toInt()
        private const val HONEY = 0xFFE9CDA2.toInt()

        /** [c]'s hue as a paper's color: never loud, never grey where [c] isn't. */
        private fun tone(c: Int, light: Float, turn: Float = 0f): Int {
            val hsl = FloatArray(3).also { ColorUtils.colorToHSL(c, it) }
            val s = if (hsl[1] < 0.08f) hsl[1] else hsl[1].coerceIn(0.24f, 0.4f)
            return ColorUtils.HSLToColor(floatArrayOf((hsl[0] + turn + 360f) % 360f, s, light))
        }

        /**
         * The four papers of a system, so a row of its new games looks like one collection: three in its [system]'s color,
         * one in the theme's [accent]. Quieter and deeper on a [dark] look.
         */
        fun papers(system: Color, accent: Color, dark: Boolean): List<Gift> {
            val s = system.copy(alpha = 1f).toArgb(); val a = accent.copy(alpha = 1f).toArgb()
            val deep = tone(s, if (dark) 0.34f else 0.4f)
            return listOf(
                Gift(tone(s, if (dark) 0.48f else 0.6f), CREAM, Print.Dots),
                Gift(mix(MILK, tone(s, 0.6f), if (dark) 0.14f else 0.1f), deep, Print.Lines, deep),
                Gift(tone(s, if (dark) 0.3f else 0.42f, 6f), HONEY, Print.Stars),
                Gift(tone(a, if (dark) 0.36f else 0.5f), MILK, Print.Plain),
            )
        }

        /** [game]'s own, the same every time. */
        fun of(game: Game): Gift {
            val t = Themes.live
            val all = papers(SystemColors.of(game.platform.id), t.accent, t.dark)
            // Well mixed: names that differ by a letter get papers that differ.
            var n = game.key.hashCode(); n = (n xor (n ushr 16)) * -0x7a143595; n = (n xor (n ushr 13)) * -0x3d4d51cb; n = n xor (n ushr 16)
            return all[Math.floorMod(n, all.size)]
        }
    }
}

private const val WHITE = -1
private const val BLACK = 0xFF000000.toInt()

private fun mix(a: Int, b: Int, t: Float) = ColorUtils.blendARGB(a, b, t)
private fun fade(c: Int, a: Float) = ColorUtils.setAlphaComponent(c, (a.coerceIn(0f, 1f) * 255).toInt())

/** A ribbon's color from its deepest fold to its sheen. */
internal class Satin(val mid: Int) {
    val light = mix(mid, WHITE, 0.34f)
    val sheen = mix(mid, WHITE, 0.66f)
    val dark = mix(mid, BLACK, 0.22f)
    val deep = mix(mid, BLACK, 0.45f)
}

/**
 * Draws the presents: paper, a satin ribbon round it and a bow. Everything is measured by the cover's shorter side, so it
 * keeps its proportions on any shape. Slow (soft shadows): each is drawn once into a picture ([GiftPictures]), never in a frame.
 */
internal object GiftPaper {
    /** How far down the ribbon crosses, how wide it is, and half the bow's width, by the shorter side. */
    const val CROSS = 0.43f
    const val BAND = 0.118f
    const val BOW = 0.36f

    private fun Canvas.fill(p: Path, shader: Shader? = null, color: Int = WHITE, blur: Float = 0f) = drawPath(p, brush(shader, color, blur))
    private fun brush(shader: Shader? = null, color: Int = WHITE, blur: Float = 0f, line: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        this.color = color
        if (shader != null) this.shader = shader
        // Android's radius for a soft edge of [blur].
        if (blur > 0f) maskFilter = BlurMaskFilter(max(0.05f, (blur - 0.5f) / 0.577f), BlurMaskFilter.Blur.NORMAL)
        if (line > 0f) { style = Paint.Style.STROKE; strokeWidth = line; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    }

    private fun ramp(x0: Float, y0: Float, x1: Float, y1: Float, colors: IntArray, at: FloatArray) = LinearGradient(x0, y0, x1, y1, colors, at, Shader.TileMode.CLAMP)

    /** A shape given in bow units round ([cx], [cy]): M x y, C x1 y1 x2 y2 x y, L x y, Q x1 y1 x y. */
    private fun shape(u: Float, cx: Float, cy: Float, way: Float, vararg p: Any): Path = Path().apply {
        var i = 0
        fun x() = cx + (p[i++] as Float) * u * way
        fun y() = cy + (p[i++] as Float) * u
        while (i < p.size) when (p[i++] as Char) {
            'M' -> moveTo(x(), y())
            'L' -> lineTo(x(), y())
            'Q' -> quadTo(x(), y(), x(), y())
            else -> cubicTo(x(), y(), x(), y(), x(), y())
        }
    }

    /** Flat paper of [w] by [h], its print sized by [s]. */
    fun sheet(c: Canvas, w: Float, h: Float, g: Gift, s: Float = min(w, h)) {
        val m = g.paper
        c.drawRect(0f, 0f, w, h, brush(ramp(0f, 0f, w, h, intArrayOf(mix(m, WHITE, 0.17f), m, mix(m, BLACK, 0.15f)), floatArrayOf(0f, 0.5f, 1f))))
        val soft = if (g.ink == WHITE) 1f else 0.5f
        // From the middle out, so it is cut alike at both sides.
        fun rows(step: Float, down: Float, each: (Float, Float) -> Unit) {
            var y = step * 0.5f; var r = 0
            while (y < h + step) {
                var x = w / 2 + (if (r % 2 == 1) step / 2 else 0f) - ceil(w / step) * step
                while (x < w + step) { each(x, y); x += step }
                y += step * down; r++
            }
        }
        when (g.print) {
            Gift.Print.Plain -> Unit
            Gift.Print.Dots -> { val p = brush(color = fade(g.ink, 0.34f * soft)); rows(s * 0.11f, 0.87f) { x, y -> c.drawCircle(x, y, max(0.6f, s * 0.008f), p) } }
            Gift.Print.Lines -> {
                val p = brush(color = fade(g.ink, 0.16f * soft), line = max(0.6f, s * 0.0055f)); val step = s * 0.062f
                var x = w / 2 - ceil(w / step) * step + step / 2
                while (x < w) { c.drawLine(x, 0f, x, h, p); x += step }
            }
            Gift.Print.Stars -> { val p = brush(color = fade(g.ink, 0.36f * soft)); val e = s * 0.017f; rows(s * 0.17f, 0.5f) { x, y ->
                c.drawPath(Path().apply { moveTo(x, y - e * 1.5f); quadTo(x, y, x + e, y); quadTo(x, y, x, y + e * 1.5f); quadTo(x, y, x - e, y); quadTo(x, y, x, y - e * 1.5f); close() }, p)
            } }
        }
        // Light lies over it in one broad slant.
        c.drawRect(0f, 0f, w, h, brush(ramp(w * 0.1f, 0f, w * 0.1f + s * 0.9f, s * 0.9f, intArrayOf(fade(WHITE, 0f), fade(WHITE, 0.1f), fade(WHITE, 0f)), floatArrayOf(0.1f, 0.42f, 0.8f))))
        // Where it is folded round the box.
        val e = s * 0.035f
        fun edge(l: Float, t: Float, r: Float, b: Float, x0: Float, y0: Float, x1: Float, y1: Float, k: Int, a: Float) =
            c.drawRect(l, t, r, b, brush(ramp(x0, y0, x1, y1, intArrayOf(fade(k, a), fade(k, a * 0.35f), fade(k, 0f)), floatArrayOf(0f, 0.45f, 1f))))
        edge(0f, 0f, e, h, 0f, 0f, e, 0f, WHITE, 0.22f); edge(0f, 0f, w, e, 0f, 0f, 0f, e, WHITE, 0.3f)
        edge(w - e, 0f, w, h, w, 0f, w - e, 0f, BLACK, 0.24f); edge(0f, h - e, w, h, 0f, h, 0f, h - e, BLACK, 0.28f)
    }

    /** A length of ribbon lying on the paper, its light across its width. */
    fun band(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Satin, upright: Boolean) {
        val t = if (upright) w else h
        c.drawRect(x + t * 0.1f, y + t * 0.12f, x + w + t * 0.1f, y + h + t * 0.12f, brush(color = fade(BLACK, 0.34f), blur = t * 0.16f))
        val across = if (upright) floatArrayOf(x, 0f, x + w, 0f) else floatArrayOf(0f, y, 0f, y + h)
        c.drawRect(x, y, x + w, y + h, brush(ramp(across[0], across[1], across[2], across[3], intArrayOf(r.dark, r.mid, r.light, r.sheen, r.light, r.mid, r.dark), floatArrayOf(0f, 0.1f, 0.26f, 0.36f, 0.48f, 0.78f, 1f))))
        val along = if (upright) floatArrayOf(0f, y, 0f, y + h) else floatArrayOf(x, 0f, x + w, 0f)
        c.drawRect(x, y, x + w, y + h, brush(ramp(along[0], along[1], along[2], along[3], intArrayOf(fade(WHITE, 0.16f), fade(WHITE, 0f), fade(BLACK, 0.1f), fade(BLACK, 0f), fade(BLACK, 0.2f)), floatArrayOf(0f, 0.28f, 0.5f, 0.72f, 1f))))
        // Its woven edges.
        val e = max(0.6f, t * 0.035f); val p = brush(color = fade(r.sheen, 0.35f))
        for (k in floatArrayOf(t * 0.07f, t * 0.93f)) if (upright) c.drawRect(x + k - e / 2, y, x + k + e / 2, y + h, p) else c.drawRect(x, y + k - e / 2, x + w, y + k + e / 2, p)
    }

    private val LOOP = arrayOf<Any>('M', .06f, -.06f, 'C', .2f, -.36f, .56f, -.6f, .86f, -.5f, 'C', 1.08f, -.42f, 1.06f, -.1f, .92f, .06f, 'C', .74f, .25f, .3f, .18f, .06f, .08f, 'L', .06f, -.06f)
    private val FRONT = arrayOf<Any>('M', .06f, -.06f, 'C', .2f, -.36f, .56f, -.6f, .86f, -.5f, 'C', 1.06f, -.43f, 1.07f, -.17f, .96f, -.02f, 'C', .9f, -.1f, .84f, -.1f, .74f, -.07f, 'C', .5f, 0f, .26f, .02f, .06f, .06f, 'L', .06f, -.06f)
    private val TAIL = arrayOf<Any>('M', -.02f, .02f, 'C', .14f, .26f, .26f, .5f, .42f, .9f, 'L', .555f, .745f, 'L', .74f, .76f, 'C', .56f, .46f, .38f, .22f, .14f, 0f, 'L', -.02f, .02f)
    private val GATHERS = arrayOf(
        arrayOf<Any>('M', -.045f, -.17f, 'C', -.04f, -.1f, -.02f, -.05f, .01f, -.01f),
        arrayOf<Any>('M', .05f, -.17f, 'C', .055f, -.11f, .06f, -.07f, .08f, -.03f),
        arrayOf<Any>('M', -.02f, .18f, 'C', -.03f, .12f, -.05f, .07f, -.085f, .03f),
    )
    private val KNOT = arrayOf<Any>('M', -.13f, -.13f, 'C', -.05f, -.17f, .05f, -.17f, .13f, -.13f, 'C', .175f, -.04f, .175f, .06f, .13f, .14f, 'C', .05f, .18f, -.05f, .18f, -.13f, .14f, 'C', -.175f, .06f, -.175f, -.04f, -.13f, -.13f)

    /** One loop of the bow, its knot at ([cx], [cy]): the inside of the ribbon in the dark, the front over it, pleated at the knot. */
    fun loop(c: Canvas, cx: Float, cy: Float, u: Float, r: Satin) {
        fun q(vararg p: Any) = shape(u, cx, cy, 1f, *p)
        fun stroke(p: Path, color: Int, w: Float, blur: Float = 0f) = c.drawPath(p, brush(color = color, line = w, blur = blur))
        c.fill(shape(u, cx + 0.04f * u, cy + 0.09f * u, 1f, *LOOP), color = fade(BLACK, 0.34f), blur = u * 0.07f)
        val all = q(*LOOP); val front = q(*FRONT)
        c.fill(all, ramp(cx, cy - .1f * u, cx + u, cy + .1f * u, intArrayOf(r.deep, r.dark, mix(r.dark, r.deep, .5f)), floatArrayOf(0f, .6f, 1f)))
        c.save(); c.clipPath(all)
        stroke(q('M', .3f, .2f, 'C', .6f, .22f, .8f, .15f, .95f, 0f), fade(r.light, .55f), u * .03f, u * .012f)
        c.fill(front, color = fade(BLACK, .5f), blur = u * .05f); c.restore()
        c.fill(front, ramp(cx + .06f * u, cy, cx + 1.02f * u, cy - .2f * u, intArrayOf(r.deep, r.dark, r.mid, r.light, r.mid, r.dark), floatArrayOf(0f, .14f, .36f, .66f, .88f, 1f)))
        c.save(); c.clipPath(front)
        stroke(q('M', .34f, -.3f, 'C', .5f, -.42f, .66f, -.46f, .84f, -.38f), fade(r.sheen, .9f), u * .09f, u * .045f)
        stroke(q('M', .5f, -.09f, 'C', .7f, -.16f, .84f, -.2f, .98f, -.1f), fade(r.deep, .45f), u * .07f, u * .04f)
        for (p in PLEATS) {
            stroke(q('M', .06f, 0f, 'Q', p[0], p[1], p[2], p[3]), fade(r.deep, p[4]), u * .028f, u * .014f)
            stroke(q('M', .07f, -.03f, 'Q', p[0], p[1] - .05f, p[2] + .05f, p[3] - .05f), fade(r.sheen, p[4] * .7f), u * .018f, u * .01f)
        }
        c.restore()
        stroke(q('M', .1f, -.13f, 'C', .24f, -.38f, .56f, -.6f, .86f, -.5f, 'C', .98f, -.45f, 1.03f, -.34f, 1.03f, -.24f), fade(r.sheen, .55f), max(.5f, u * .012f))
    }

    private val PLEATS = arrayOf(floatArrayOf(.3f, -.22f, .5f, -.3f, .5f), floatArrayOf(.3f, -.1f, .52f, -.14f, .55f), floatArrayOf(.26f, -.02f, .42f, -.04f, .35f))

    /** One end of the ribbon hanging from the knot, cut to a notch. */
    fun tail(c: Canvas, cx: Float, cy: Float, u: Float, r: Satin) {
        fun q(vararg p: Any) = shape(u, cx, cy, 1f, *p)
        c.fill(shape(u, cx + .03f * u, cy + .06f * u, 1f, *TAIL), color = fade(BLACK, .34f), blur = u * .05f)
        val t = q(*TAIL)
        c.fill(t, ramp(cx, cy, cx + .58f * u, cy + .82f * u, intArrayOf(r.deep, r.dark, r.light, r.mid, r.dark), floatArrayOf(0f, .24f, .52f, .78f, 1f)))
        c.save(); c.clipPath(t)
        c.drawPath(q('M', .1f, .12f, 'C', .26f, .32f, .4f, .52f, .55f, .76f), brush(color = fade(r.sheen, .55f), line = u * .05f, blur = u * .028f))
        c.drawPath(q('M', 0f, .06f, 'C', .15f, .3f, .27f, .52f, .42f, .9f), brush(color = fade(r.deep, .45f), line = u * .035f, blur = u * .02f))
        c.restore()
    }

    fun knot(c: Canvas, cx: Float, cy: Float, u: Float, r: Satin) {
        fun q(vararg p: Any) = shape(u, cx, cy, 1f, *p)
        c.fill(shape(u, cx + .02f * u, cy + .035f * u, 1f, *KNOT), color = fade(BLACK, .45f), blur = u * .035f)
        val k = q(*KNOT)
        c.fill(k, ramp(cx - .15f * u, cy - .12f * u, cx + .16f * u, cy + .12f * u, intArrayOf(r.mid, r.sheen, r.light, r.mid, r.dark), floatArrayOf(0f, .25f, .42f, .7f, 1f)))
        c.save(); c.clipPath(k)
        // Gathered: soft pleats that run in from above and below and end on the way, and the turn of the ribbon underneath.
        for (p in GATHERS) c.drawPath(q(*p), brush(color = fade(r.deep, .42f), line = u * .016f, blur = u * .012f))
        c.drawPath(q('M', -.16f, .1f, 'C', -.06f, .17f, .06f, .17f, .16f, .09f), brush(color = fade(r.deep, .4f), line = u * .05f, blur = u * .03f))
        c.drawPath(q('M', -.09f, -.115f, 'C', -.03f, -.14f, .04f, -.14f, .1f, -.11f), brush(color = fade(r.sheen, .7f), line = u * .02f, blur = u * .01f))
        c.restore()
    }

    /** The paper round a case's spine, the ribbon at the height it has on the cover. */
    fun spine(w: Int, h: Int, g: Gift): Bitmap = picture(w, h) { c ->
        val s = h * 0.7f; val b = s * BAND
        sheet(c, w.toFloat(), h.toFloat(), g, s)
        band(c, 0f, h * CROSS - b / 2, w.toFloat(), b, Satin(g.ribbon), upright = false)
        // Two wrapped side by side still read as two.
        c.drawRect(0f, 0f, 1f, h.toFloat(), brush(color = fade(BLACK, 0.4f)))
    }

    inline fun picture(w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap = Bitmap.createBitmap(max(1, w), max(1, h), Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
}

/** What a present is made of, each in a picture, to be taken apart. [w] x [h] is the size they were drawn for. */
internal class GiftParts(val w: Int, val h: Int, val gift: Gift) {
    val s = min(w, h).toFloat()
    val u = s * GiftPaper.BOW
    val b = s * GiftPaper.BAND
    private val satin = Satin(gift.ribbon)
    private fun part(w: Float, h: Float, draw: (Canvas) -> Unit) = GiftPaper.picture(ceil(w).toInt(), ceil(h).toInt(), draw)

    val sheet = part(w.toFloat(), h.toFloat()) { GiftPaper.sheet(it, w.toFloat(), h.toFloat(), gift) }
    val across = part(w.toFloat(), b * 2) { GiftPaper.band(it, 0f, b / 2, w.toFloat(), b, satin, upright = false) }
    val down = part(b * 2, h.toFloat()) { GiftPaper.band(it, b / 2, 0f, b, h.toFloat(), satin, upright = true) }
    val loop = part(u * 1.4f, u * 1.1f) { GiftPaper.loop(it, u * 0.14f, u * 0.7f, u, satin) }
    val tail = part(u, u * 1.15f) { GiftPaper.tail(it, u * 0.14f, u * 0.1f, u, satin) }
    val knot = part(u * 0.6f, u * 0.6f) { GiftPaper.knot(it, u * 0.3f, u * 0.3f, u, satin) }
    val lining = mix(gift.ribbon, WHITE, 0.4f)
    val bytes get() = listOf(sheet, across, down, loop, tail, knot).sumOf { it.allocationByteCount }
}

/** The presents as pictures, shared by every cover of a size. All of it goes once nothing is wrapped in sight. */
internal object GiftPictures {
    private const val ROOM = 20 * 1024 * 1024
    /** Most pixels one is drawn with; a larger one is drawn smaller and stretched. */
    private const val MOST = 1_600_000L

    private data class Of(val gift: Gift, val w: Int, val h: Int, val what: Int)

    private val held = object : LruCache<Of, Any>(ROOM) {
        override fun sizeOf(key: Of, value: Any) = when (value) { is Bitmap -> value.allocationByteCount; is GiftParts -> value.bytes; else -> 1 }
    }

    internal val bytes: Int get() = held.size()
    /** How many were drawn; for the test that counts. */
    @Volatile internal var drawn = 0

    private fun by(w: Int, h: Int) = Shrink.held(w, h, 1, MOST)
    private fun of(g: Gift, w: Int, h: Int, what: Int) = by(w, h).let { Of(g, max(1, w / it), max(1, h / it), what) }

    fun whole(g: Gift, w: Int, h: Int): Bitmap? = held.get(of(g, w, h, 0)) as Bitmap?

    /** The one there is already for a cover of [w] x [h] that is only just being made: its own, else another size of about the same shape. */
    fun near(g: Gift, w: Int, h: Int): Bitmap? = if (w <= 0 || h <= 0) null else whole(g, w, h) ?: held.snapshot().entries
        .filter { (k, v) -> k.what == 0 && k.gift == g && v is Bitmap && abs(k.w * h - k.h * w) < k.h * w * 0.12f }
        .minByOrNull { (k, _) -> abs(k.w - w) }?.value as Bitmap?

    fun parts(g: Gift, w: Int, h: Int): GiftParts? = held.get(of(g, w, h, 1)) as GiftParts?
    fun spine(g: Gift, w: Int, h: Int): Bitmap? = held.get(of(g, w, h, 2)) as Bitmap?

    private inline fun <T : Any> make(k: Of, draw: () -> T): T = synchronized(this) {
        @Suppress("UNCHECKED_CAST")
        (held.get(k) as T?) ?: draw().also { drawn++; held.put(k, it) }
    }

    fun makeParts(g: Gift, w: Int, h: Int): GiftParts = of(g, w, h, 1).let { k -> make(k) { GiftParts(k.w, k.h, g) } }
    fun makeSpine(g: Gift, w: Int, h: Int): Bitmap = of(g, w, h, 2).let { k -> make(k) { GiftPaper.spine(k.w, k.h, g).also { it.prepareToDraw() } } }

    /** The closed present: the same parts laid together, so nothing moves when it is taken apart. */
    fun makeWhole(g: Gift, w: Int, h: Int): Bitmap = of(g, w, h, 0).let { k ->
        make(k) {
            val satin = Satin(g.ribbon); val fw = k.w.toFloat(); val fh = k.h.toFloat()
            val s = min(fw, fh); val u = s * GiftPaper.BOW; val b = s * GiftPaper.BAND; val cx = fw / 2; val cy = fh * GiftPaper.CROSS
            GiftPaper.picture(k.w, k.h) { c ->
                GiftPaper.sheet(c, fw, fh, g)
                GiftPaper.band(c, cx - b / 2, 0f, b, fh, satin, upright = true)
                GiftPaper.band(c, 0f, cy - b / 2, fw, b, satin, upright = false)
                fun twice(draw: () -> Unit) { c.save(); c.scale(-1f, 1f, cx, 0f); draw(); c.restore(); draw() }
                twice { GiftPaper.tail(c, cx, cy, u, satin) }
                twice { GiftPaper.loop(c, cx, cy, u, satin) }
                GiftPaper.knot(c, cx, cy, u, satin)
            }.also { it.prepareToDraw() }
        }
    }

    fun clear() = held.evictAll()
}
