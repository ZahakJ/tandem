package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/*
 * How a console is drawn (the drawings themselves are in ConsoleArt.kt). A drawing is a list of parts, each a shape and
 * what it is made of ([Stuff]), in units of a hundredth of its width: original, simplified drawings of the hardware's
 * proportions, with no logo, name or button symbol on them. The icon styles and the art sets give each part its paint
 * ([drawSketch]), so one drawing serves them all, with depth: hardware colours, metal, light tubes, ink.
 */

/** What a part is made of. A style that has its own colours goes by this. */
enum class Stuff { Body, Second, Dark, Screen, Light }

/** One shape of a drawing: filled, or a line [line] wide. [color] is its colour on the real thing. */
class Piece(val part: Stuff, val color: Color, val line: Float, build: Path.() -> Unit) {
    val path: Path by lazy { Path().apply(build) }
}

class Sketch(val pieces: List<Piece>, /** What was drawn, as text: two systems with the same one look the same. */ val signature: String) {
    /** Everything it covers, as one shape: its shadow, its rim and its size come from this. */
    val outline: Path by lazy {
        var all = Path()
        for (p in pieces) if (p.line == 0f && !p.path.isEmpty) all = Path().apply { op(all, p.path, PathOperation.Union) }
        all
    }
    val bounds: Rect by lazy {
        pieces.fold(null as Rect?) { r, p ->
            val b = p.path.getBounds().inflate(p.line / 2f)
            r?.let { Rect(minOf(it.left, b.left), minOf(it.top, b.top), maxOf(it.right, b.right), maxOf(it.bottom, b.bottom)) } ?: b
        } ?: Rect(0f, 0f, 100f, 100f)
    }
    val body: Color by lazy { pieces.firstOrNull { it.part == Stuff.Body }?.color ?: Color.Gray }
}

/** Draws a [Sketch]. The five colours are the hardware's; a part with a colour of its own passes it. */
class SketchPen(private val body: Color, private val second: Color, private val dark: Color, private val screen: Color, private val light: Color) {
    private val pieces = ArrayList<Piece>()
    private val said = StringBuilder()

    private fun of(p: Stuff) = when (p) { Stuff.Body -> body; Stuff.Second -> second; Stuff.Dark -> dark; Stuff.Screen -> screen; Stuff.Light -> light }
    private fun put(p: Stuff, c: Color?, line: Float, what: String, build: Path.() -> Unit) {
        pieces += Piece(p, c ?: of(p), line, build)
        said.append(p.ordinal).append(what).append(line).append((c ?: of(p)).toArgb()).append(';')
    }

    fun box(p: Stuff, l: Float, t: Float, r: Float, b: Float, round: Float = 0f, c: Color? = null) = corners(p, l, t, r, b, round, round, round, round, c)

    /** A box with its own rounding at each corner: top left, top right, bottom right, bottom left. */
    fun corners(p: Stuff, l: Float, t: Float, r: Float, b: Float, tl: Float, tr: Float, br: Float, bl: Float, c: Color? = null) = put(p, c, 0f, "b$l,$t,$r,$b,$tl,$tr,$br,$bl") {
        addRoundRect(RoundRect(l, t, r, b, CornerRadius(tl), CornerRadius(tr), CornerRadius(br), CornerRadius(bl)))
    }

    fun dot(p: Stuff, x: Float, y: Float, r: Float, c: Color? = null) = oval(p, x, y, r, r, c)
    fun oval(p: Stuff, x: Float, y: Float, rx: Float, ry: Float, c: Color? = null) = put(p, c, 0f, "o$x,$y,$rx,$ry") { addOval(Rect(x - rx, y - ry, x + rx, y + ry)) }
    /** A slice of a circle, from [start] degrees (0 is to the right) over [sweep]. */
    fun wedge(p: Stuff, x: Float, y: Float, r: Float, start: Float, sweep: Float, c: Color? = null) = put(p, c, 0f, "w$x,$y,$r,$start,$sweep") {
        moveTo(x, y); arcTo(Rect(x - r, y - r, x + r, y + r), start, sweep, false); close()
    }
    fun ring(p: Stuff, x: Float, y: Float, rx: Float, ry: Float, w: Float, c: Color? = null) = put(p, c, w, "r$x,$y,$rx,$ry") { addOval(Rect(x - rx, y - ry, x + rx, y + ry)) }
    fun line(p: Stuff, x1: Float, y1: Float, x2: Float, y2: Float, w: Float, c: Color? = null) = put(p, c, w, "l$x1,$y1,$x2,$y2") { moveTo(x1, y1); lineTo(x2, y2) }

    /** Corners joined by straight lines, x and y in turn. */
    fun poly(p: Stuff, vararg at: Float, c: Color? = null) = put(p, c, 0f, "p" + at.joinToString(",")) {
        for (i in at.indices step 2) if (i == 0) moveTo(at[0], at[1]) else lineTo(at[i], at[i + 1])
        close()
    }

    /** Any outline: "M x,y L x,y Q x,y,x,y C … Z", as in an SVG path. [w] draws it as a line. */
    fun path(p: Stuff, d: String, w: Float = 0f, c: Color? = null) = put(p, c, w, d) {
        for (step in STEP.findAll(d)) {
            val n = step.groupValues[2].trim().split(' ', ',').filter { it.isNotEmpty() }.map { it.toFloat() }
            when (step.groupValues[1]) {
                "M" -> moveTo(n[0], n[1])
                "L" -> for (i in n.indices step 2) lineTo(n[i], n[i + 1])
                "Q" -> quadraticTo(n[0], n[1], n[2], n[3])
                "C" -> cubicTo(n[0], n[1], n[2], n[3], n[4], n[5])
                "Z" -> close()
            }
        }
    }

    /** A direction pad: one plus. */
    fun dpad(x: Float, y: Float, r: Float, p: Stuff = Stuff.Dark, c: Color? = null) {
        val t = r * 0.36f
        path(p, "M ${x - t},${y - r} L ${x + t},${y - r} ${x + t},${y - t} ${x + r},${y - t} ${x + r},${y + t} ${x + t},${y + t} ${x + t},${y + r} ${x - t},${y + r} ${x - t},${y + t} ${x - r},${y + t} ${x - r},${y - t} ${x - t},${y - t} Z", c = c)
    }

    /** Four round buttons in a diamond, [d] from its middle; their colours from the top, clockwise. */
    fun diamond(x: Float, y: Float, d: Float, r: Float, p: Stuff = Stuff.Light, cs: List<Color> = emptyList()) {
        dot(p, x, y - d, r, cs.getOrNull(0)); dot(p, x + d, y, r, cs.getOrNull(1)); dot(p, x, y + d, r, cs.getOrNull(2)); dot(p, x - d, y, r, cs.getOrNull(3))
    }

    /** [n] upright slots side by side: vents, ribs, contacts. */
    fun ribs(p: Stuff, l: Float, t: Float, r: Float, b: Float, n: Int, w: Float, c: Color? = null) {
        for (i in 0 until n) { val x = l + (r - l) * i / (n - 1).coerceAtLeast(1); line(p, x, t, x, b, w, c) }
    }

    /** [n] level slots, one under another. */
    fun slats(p: Stuff, l: Float, t: Float, r: Float, b: Float, n: Int, w: Float, c: Color? = null) {
        for (i in 0 until n) { val y = t + (b - t) * i / (n - 1).coerceAtLeast(1); line(p, l, y, r, y, w, c) }
    }

    /** Rows of keys as one part: [rows] over [t] to [b], [cols] in each, a row set in a little like a real one's. */
    fun keys(p: Stuff, l: Float, t: Float, r: Float, b: Float, rows: Int, cols: Int, c: Color? = null, gap: Float = 0.22f, slant: Float = 0f) = put(p, c, 0f, "k$l,$t,$r,$b,$rows,$cols,$slant") {
        val h = (b - t) / rows; val w = (r - l) / cols
        for (y in 0 until rows) for (x in 0 until cols) {
            // [slant]: the far row is that much narrower at either end.
            val far = slant * (rows - 1 - y) / (rows - 1).coerceAtLeast(1)
            val k = (r - l - 2 * far) / (r - l)
            val x0 = l + far + x * w * k
            addRoundRect(RoundRect(x0 + w * k * gap / 2, t + y * h + h * gap / 2, x0 + w * k * (1 - gap / 2), t + (y + 1) * h - h * gap / 2, CornerRadius(minOf(w, h) * 0.16f)))
        }
    }

    /** What a label shows: hills and a sun, our own on every game. */
    fun scene(l: Float, t: Float, r: Float, b: Float, sky: Color? = null, sun: Color = Color(0xFFFFE08A)) {
        val w = r - l; val h = b - t
        box(Stuff.Screen, l, t, r, b, minOf(w, h) * 0.04f, sky)
        path(Stuff.Dark, "M $l,$b L ${l + w * 0.32f},${t + h * 0.45f} ${l + w * 0.52f},${t + h * 0.74f} ${l + w * 0.68f},${t + h * 0.55f} $r,$b Z")
        dot(Stuff.Light, l + w * 0.74f, t + h * 0.26f, minOf(w, h) * 0.11f, sun)
    }

    fun done() = Sketch(pieces.toList(), said.toString())

    private companion object { val STEP = Regex("([MLQCZ])([^MLQCZ]*)") }
}

fun sketch(body: Long, second: Long, dark: Long = 0xFF24242B, screen: Long = 0xFF8FB8C9, light: Long = 0xFFF2F2F4, draw: SketchPen.() -> Unit): Sketch =
    SketchPen(Color(body), Color(second), Color(dark), Color(screen), Color(light)).apply(draw).done()

/** The share of its box a machine may cover, so that all of them weigh the same to the eye. */
private const val WEIGHT = 0.66f

/** Fits [s] in the box at ([x], [y]), as large as it goes, and runs [block] in the drawing's own units. */
/** How much [s] is enlarged in a box of [w] x [h]: as large as it goes, but a broad machine gives up a little of its width to look no larger than its neighbours. */
internal fun fitIn(s: Sketch, w: Float, h: Float): Float {
    val b = s.bounds
    return minOf(w / b.width, h / b.height, kotlin.math.sqrt(WEIGHT * w * h / (b.width * b.height)))
}

private inline fun DrawScope.fitted(s: Sketch, x: Float, y: Float, w: Float, h: Float, fill: Boolean, block: DrawScope.() -> Unit) {
    val b = s.bounds
    val k = if (fill) minOf(w / b.width, h / b.height) else fitIn(s, w, h)
    withTransform({
        translate(x + (w - b.width * k) / 2f - b.left * k, y + (h - b.height * k) / 2f - b.top * k)
        scale(k, k, Offset.Zero)
    }) { block() }
}

private val joined = { w: Float -> Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round) }

/** How a style paints a drawing. */
sealed interface SketchLook {
    /** The hardware's own colours, lit from above: [depth] thickness under it, [rim] around it, [gloss] on it. */
    data class Real(val shadow: Color, val rim: Color? = null, val rimWidth: Float = 3f, val gloss: Float = 0.3f, val depth: Color? = null, val hard: Boolean = false) : SketchLook
    /** Colours without any light: flat areas, [rim] around it. */
    data class Flat(val rim: Color?, val rimWidth: Float = 3f) : SketchLook
    /** Each part in a colour of the style's, by what it is made of; [edge] cuts its shapes apart. */
    data class Tones(val paint: (Stuff) -> Color, val shadow: Color? = null, val edge: Color? = null, val lift: Offset = Offset(1.5f, 4f)) : SketchLook
    /** Clear plastic in the hardware's colours: the shapes show through each other. */
    data class Clear(val tint: Color) : SketchLook
    /** Polished metal, each part its own shade, [tint] in the reflections. */
    data class Metal(val tint: Color) : SketchLook
    /** Light tubes along every edge, in [colour] of each part; [ground] hides what is behind the machine. */
    data class Tubes(val ground: Color? = null, val colour: (Piece) -> Color) : SketchLook
    /** Thin lines, [colour] by part; [ground] hides what is behind the machine. */
    data class Lines(val width: Float, val ground: Color? = null, val colour: (Stuff) -> Color) : SketchLook
}

/** Draws [s] in the box at ([x], [y]). [fill]: right up to its edges, whatever its neighbours weigh. */
fun DrawScope.drawSketch(s: Sketch, x: Float, y: Float, w: Float, h: Float, look: SketchLook, fill: Boolean = false) = fitted(s, x, y, w, h, fill) {
    val b = s.bounds
    fun fill(p: Piece, brush: Brush) = drawPath(p.path, brush, style = if (p.line > 0f) joined(p.line) else Fill)
    fun fill(p: Piece, c: Color) = drawPath(p.path, c, style = if (p.line > 0f) joined(p.line) else Fill)
    when (look) {
        is SketchLook.Real -> {
            translate(if (look.hard) 3f else 1f, if (look.hard) 4f else 5f) {
                drawPath(s.outline, look.shadow)
                look.rim?.let { drawPath(s.outline, look.shadow, style = joined(look.rimWidth * 2)) }
            }
            look.rim?.let { drawPath(s.outline, it, style = joined(look.rimWidth * 2)) }
            look.depth?.let { d -> translate(0f, 2.4f) { drawPath(s.outline, d) } }
            for (p in s.pieces) {
                val r = p.path.getBounds()
                if (p.line > 0f || r.height < 3f) { fill(p, p.color); continue }
                // Screens catch the light across; the rest is lit from above.
                if (p.part == Stuff.Screen) fill(p, Brush.linearGradient(listOf(lerp(p.color, Color.White, 0.35f), p.color, lerp(p.color, Color.Black, 0.25f)), r.topLeft, r.bottomRight))
                else fill(p, Brush.verticalGradient(listOf(lerp(p.color, Color.White, 0.22f), p.color, lerp(p.color, Color.Black, 0.18f)), r.top, r.bottom))
                // A fine edge keeps parts of one colour apart.
                if (r.width > 9f && r.height > 5f) drawPath(p.path, lerp(p.color, Color.Black, 0.45f).copy(alpha = 0.45f), style = Stroke(0.7f))
            }
            if (look.gloss > 0f) clipPath(s.outline) {
                drawPath(s.outline, Color.White.copy(alpha = look.gloss * 1.4f), style = Stroke(1.6f))
                drawPath(Path().apply { moveTo(b.left, b.top); lineTo(b.left + b.width * 0.62f, b.top); lineTo(b.left + b.width * 0.3f, b.bottom); lineTo(b.left, b.bottom); close() },
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = look.gloss * 0.5f), Color.Transparent), b.top, b.bottom))
            }
        }
        is SketchLook.Flat -> {
            look.rim?.let { drawPath(s.outline, it, style = joined(look.rimWidth * 2)) }
            for (p in s.pieces) fill(p, p.color)
        }
        is SketchLook.Tones -> {
            look.shadow?.let { c -> translate(look.lift.x, look.lift.y) { drawPath(s.outline, c) } }
            for (p in s.pieces) {
                fill(p, look.paint(p.part))
                val r = p.path.getBounds()
                if (look.edge != null && p.line == 0f && r.width > 7f && r.height > 4f) drawPath(p.path, look.edge, style = Stroke(1.1f))
            }
        }
        is SketchLook.Clear -> {
            drawPath(s.outline, lerp(s.body, Color.White, 0.55f).copy(alpha = 0.45f))
            for (p in s.pieces) {
                val c = lerp(p.color, look.tint, 0.15f)
                fill(p, c.copy(alpha = when (p.part) { Stuff.Body -> 0.42f; Stuff.Second -> 0.5f; else -> 0.78f }))
                if (p.line == 0f) drawPath(p.path, lerp(c, Color.White, 0.6f).copy(alpha = 0.55f), style = Stroke(0.8f))
            }
            drawPath(s.outline, Color.White.copy(alpha = 0.9f), style = joined(1.6f))
        }
        is SketchLook.Metal -> {
            translate(1f, 4f) { drawPath(s.outline, Color.Black.copy(alpha = 0.45f)) }
            for (p in s.pieces) {
                val r = p.path.getBounds()
                val m = when (p.part) {
                    Stuff.Body -> listOf(Color.White, Color(0xFFC9D0DA), Color(0xFF7D8696), Color(0xFFEDF1F6), Color(0xFF9AA3B2))
                    Stuff.Second -> listOf(Color(0xFFDDE2EA), Color(0xFF8A93A3), Color(0xFF596273), Color(0xFFB9C1CD))
                    Stuff.Light -> listOf(Color.White, Color(0xFFE8ECF2), Color(0xFFB4BCC9))
                    Stuff.Screen -> listOf(lerp(look.tint, Color.White, 0.55f), look.tint, lerp(look.tint, Color.Black, 0.5f))
                    Stuff.Dark -> listOf(Color(0xFF3E4552), Color(0xFF171B23))
                }
                if (p.line > 0f || r.height < 1f) fill(p, m[m.size / 2]) else fill(p, Brush.verticalGradient(m, r.top, r.bottom))
                if (p.line == 0f && r.width > 9f && r.height > 5f) drawPath(p.path, Color.Black.copy(alpha = 0.35f), style = Stroke(0.7f))
            }
            drawPath(s.outline, Color.White.copy(alpha = 0.55f), style = Stroke(0.9f))
        }
        is SketchLook.Tubes -> {
            look.ground?.let { drawPath(s.outline, it) }
            for ((wid, al) in listOf(8f to 0.12f, 4.6f to 0.25f, 1.9f to 1f)) for (p in s.pieces) {
                val r = p.path.getBounds()
                // Tubes run round what is large enough to bend one around; the small things are lamps.
                val c = look.colour(p)
                if (p.line > 0f) { if (r.width + r.height > 5f && p.line > 0.9f) drawPath(p.path, c.copy(alpha = al), style = joined(wid * 0.7f)) }
                else if (r.width < 7f && r.height < 7f) drawPath(p.path, c.copy(alpha = al))
                else drawPath(p.path, if (al == 1f) lerp(c, Color.White, 0.45f) else c.copy(alpha = al), style = joined(wid))
            }
        }
        is SketchLook.Lines -> for (p in s.pieces) {
            if (look.ground != null && p === s.pieces.first()) drawPath(s.outline, look.ground)
            val r = p.path.getBounds()
            if (p.line > 0f) drawPath(p.path, look.colour(p.part).copy(alpha = 0.7f), style = joined(minOf(p.line, look.width * 0.6f)))
            else if (r.width < 5f && r.height < 5f) drawPath(p.path, look.colour(p.part))
            else drawPath(p.path, look.colour(p.part), style = joined(if (p.part == Stuff.Body) look.width else look.width * 0.7f))
        }
    }
}

/** A rim that keeps a machine of [body] clear of a tile of [tile]: light around dark machines, deep around light ones. */
internal fun rimFor(body: Color, tile: Color): Color = if (body.luminance() < 0.18f || (body.luminance() < 0.4f && tile.luminance() < 0.4f)) Color.White.copy(alpha = 0.92f) else lerp(tile, Color.Black, 0.62f).copy(alpha = 0.85f)
