package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Tandem's own icon family, drawn (never bitmaps): a colour tile with a soft light, a faint checker
 * pattern, and a chunky white symbol with a soft drop in the tile's own deep colour. Used for collections, genres,
 * user folders without contents and the built-in apps, so no two tiles on the grid ever look alike.
 */

enum class TIcon {
    // Built-in apps
    Gallery, Journal, Notes, Themes, Stats, Trophy, UpNext, Files, Controller, Gear, Plaza, System, Handbook, Shop, Music,
    // Collections
    Heart, Flame, NewBox, Rewind, Sprout, Genres, AllApps, Week,
    // Genres
    Sword, Flag, Puzzle, Target, Ball, Fist, Ghost, Note, Chess, Jump, Star, Bolt, Planet, Leaf, Diamond, Book,
    // Built-in folders (FolderLooks.kt)
    Apps, Emulator, Folder,
}

/** The icon for a genre name: a symbol that fits it, or one picked steadily from the name. */
fun genreIcon(name: String): TIcon {
    val n = name.lowercase()
    return when {
        "rpg" in n || "role" in n -> TIcon.Sword
        "action" in n && "adventure" in n -> TIcon.Bolt
        "mystery" in n || "novel" in n -> TIcon.Book
        "adventure" in n -> TIcon.Book
        "racing" in n || "driving" in n || "race" in n -> TIcon.Flag
        "puzzle" in n -> TIcon.Puzzle
        "shoot" in n || "shmup" in n || "fps" in n || "gun" in n -> TIcon.Target
        "sport" in n || "soccer" in n || "football" in n || "golf" in n || "tennis" in n -> TIcon.Ball
        "fight" in n || "beat" in n || "brawl" in n -> TIcon.Fist
        "horror" in n || "survival" in n -> TIcon.Ghost
        "music" in n || "rhythm" in n || "danc" in n -> TIcon.Note
        "strateg" in n || "tactic" in n || "board" in n || "card" in n -> TIcon.Chess
        "platform" in n || "jump" in n -> TIcon.Jump
        "action" in n -> TIcon.Bolt
        "sim" in n || "life" in n || "farm" in n -> TIcon.Leaf
        "space" in n || "sci" in n -> TIcon.Planet
        "retro" in n || "classic" in n -> TIcon.Star
        else -> listOf(TIcon.Star, TIcon.Diamond, TIcon.Planet, TIcon.Leaf, TIcon.Bolt)[(n.hashCode() and 0x7fffffff) % 5]
    }
}

/** A full tile: [color] background, the [icon] in white. Fills its box; the caller clips it to the tile shape. */
@Composable
fun TandemIconTile(icon: TIcon, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().drawWithCache {
        val w = size.width
        val h = size.height
        val base = Brush.linearGradient(
            listOf(lerp(color, Color.White, 0.22f), color, lerp(color, Color.Black, 0.18f)),
            start = Offset(0f, 0f), end = Offset(w * 0.6f, h),
        )
        val glow = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), center = Offset(w * 0.2f, h * 0.08f), radius = w * 0.8f)
        val cell = w / 3f
        val check = Color.White.copy(alpha = 0.08f)
        val deep = lerp(color, Color.Black, 0.42f).copy(alpha = 0.55f)
        onDrawBehind {
            drawRect(base)
            for (i in 0 until 3) for (j in 0 until 3) if ((i + j) % 2 == 1) drawRect(check, Offset(i * cell, j * cell), Size(cell, cell))
            drawRect(glow)
            // The symbol, centred at 62% of the tile, with a soft drop under it.
            val s = w * 0.62f
            val at = Offset((w - s) / 2f, (h - s) / 2f)
            translate(at.x, at.y + w * 0.025f) { drawTIcon(icon, s, deep, color) }
            translate(at.x, at.y) { drawTIcon(icon, s, Color.White, color) }
        }
    })
}

/** Just the symbol, in [ink], on a transparent background (menus and headers). */
@Composable
fun TIconGlyph(icon: TIcon, ink: Color, modifier: Modifier = Modifier, cut: Color = Color.Transparent) {
    Canvas(modifier.fillMaxSize()) {
        val s = size.minDimension
        translate((size.width - s) / 2f, (size.height - s) / 2f) { drawTIcon(icon, s, ink, cut) }
    }
}

/** The curves drawn so far, each read once. */
private val curves = HashMap<String, Path>()

/**
 * Draws [icon] in a square of [s] px at the origin, in [ink]. [cut] is the colour of details punched into filled
 * shapes (the tile colour), so the symbol reads as one chunky sticker.
 */
fun DrawScope.drawTIcon(icon: TIcon, s: Float, ink: Color, cut: Color) {
    val u = s / 24f
    val sw = 2.4f * u
    val stroke = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, c: Color = ink, w: Float = sw) = drawLine(c, p(x1, y1), p(x2, y2), w, StrokeCap.Round)
    fun circle(x: Float, y: Float, r: Float, fill: Boolean = true, c: Color = ink) =
        if (fill) drawCircle(c, r * u, p(x, y)) else drawCircle(c, r * u, p(x, y), style = stroke)
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, fill: Boolean = true, c: Color = ink) =
        if (fill) drawRoundRect(c, p(x, y), Size(w * u, h * u), CornerRadius(r * u))
        else drawRoundRect(c, p(x, y), Size(w * u, h * u), CornerRadius(r * u), style = stroke)
    // Straight edges with their corners rounded off by [round], so nothing looks cut out with scissors at a large size.
    fun poly(vararg pts: Float, c: Color = ink, round: Float = 0.6f) {
        val n = pts.size / 2
        val path = Path()
        for (i in 0 until n) {
            val at = Offset(pts[i * 2], pts[i * 2 + 1])
            fun toward(k: Int): Offset {
                val d = Offset(pts[k * 2], pts[k * 2 + 1]) - at
                val far = d.getDistance()
                return at + d * (minOf(round, far / 2f) / far)
            }
            val a = toward((i + n - 1) % n)
            val b = toward((i + 1) % n)
            if (i == 0) path.moveTo(a.x * u, a.y * u) else path.lineTo(a.x * u, a.y * u)
            path.quadraticBezierTo(at.x * u, at.y * u, b.x * u, b.y * u)
        }
        path.close()
        drawPath(path, c)
    }
    /** Round things: an SVG path in the same 24 x 24 square. */
    fun curve(d: String, c: Color = ink) = scale(u, u, Offset.Zero) { drawPath(curves.getOrPut(d) { PathParser().parsePathString(d).toPath() }, c) }
    val hole = if (cut.alpha < 0.01f) Color.Transparent else cut
    // Details punched into a filled shape: the tile colour, or (on a transparent glyph) just left out.
    fun punch(block: () -> Unit) { if (hole != Color.Transparent) block() }
    when (icon) {
        TIcon.Handbook -> {
            // Pip peeking over an open book, reading: the handbook.
            if (hole == Color.Transparent) rect(4.5f, 2f, 15f, 9.6f, 3.2f, fill = false) else rect(4.5f, 2f, 15f, 9.6f, 3.2f)
            punch { rect(6.4f, 3.8f, 11.2f, 6f, 1.8f, c = hole) }
            circle(9.7f, 7.4f, 1f); circle(14.3f, 7.4f, 1f)
            rect(9.6f, 11.4f, 4.8f, 1.8f, 0.9f)
            poly(12f, 15.4f, 7f, 13.4f, 2.2f, 14.3f, 2.2f, 21.8f, 7f, 20.9f, 12f, 22.8f)
            poly(12f, 15.4f, 17f, 13.4f, 21.8f, 14.3f, 21.8f, 21.8f, 17f, 20.9f, 12f, 22.8f, c = ink.copy(alpha = ink.alpha * 0.8f))
            punch {
                line(4.6f, 16.4f, 9.4f, 17.6f, hole, 1.1f * u); line(4.6f, 19f, 9.4f, 20.2f, hole, 1.1f * u)
                line(14.6f, 17.6f, 19.4f, 16.4f, hole, 1.1f * u); line(14.6f, 20.2f, 19.4f, 19f, hole, 1.1f * u)
            }
        }
        TIcon.Plaza -> {
            // Two friends side by side, the smaller one waving: the people you passed.
            circle(8.2f, 7.6f, 4.3f)
            rect(2.5f, 13.2f, 11.4f, 9f, 4.5f)
            circle(16.8f, 10f, 3.5f)
            rect(12.6f, 15f, 8.6f, 7.2f, 3.6f)
            line(20.4f, 15.6f, 22f, 11.6f, w = 2.3f * u)
            punch {
                circle(6.8f, 7.4f, 0.75f, c = hole); circle(9.6f, 7.4f, 0.75f, c = hole)
                circle(15.7f, 9.8f, 0.6f, c = hole); circle(17.9f, 9.8f, 0.6f, c = hole)
                line(12.4f, 15.2f, 12.4f, 22f, hole, 0.9f * u)
            }
        }
        TIcon.Gallery -> {
            rect(2.5f, 4f, 19f, 16f, 3.5f)
            punch { rect(4.5f, 6f, 15f, 12f, 2f, c = hole) }
            if (hole == Color.Transparent) rect(2.5f, 4f, 19f, 16f, 3.5f, fill = false)
            circle(15.5f, 9.5f, 1.9f)
            poly(4.5f, 18f, 10f, 11f, 13.5f, 15f, 15.5f, 13f, 19.5f, 18f)
        }
        TIcon.Journal -> {
            rect(4f, 2.5f, 15f, 19f, 3f)
            punch {
                line(8.5f, 8f, 15.5f, 8f, hole, 1.8f * u); line(8.5f, 11.5f, 15.5f, 11.5f, hole, 1.8f * u); line(8.5f, 15f, 13f, 15f, hole, 1.8f * u)
                line(6.6f, 3.5f, 6.6f, 20.5f, hole, 1.2f * u)
            }
            poly(15f, 1.5f, 19.5f, 1.5f, 19.5f, 8.5f, 17.25f, 6.8f, 15f, 8.5f)
        }
        TIcon.Notes -> {
            // A spiral pad with a pencil leaning on it.
            rect(3f, 4.5f, 14.5f, 17.5f, 2.6f)
            punch {
                line(6.5f, 10.5f, 14f, 10.5f, hole, 1.7f * u); line(6.5f, 14f, 14f, 14f, hole, 1.7f * u); line(6.5f, 17.5f, 11f, 17.5f, hole, 1.7f * u)
            }
            for (x in listOf(6.5f, 10.25f, 14f)) { rect(x - 0.9f, 2f, 1.8f, 5f, 0.9f); punch { circle(x, 6.2f, 0.55f, c = hole) } }
            line(13.5f, 21f, 21f, 9.5f, w = 3.2f * u)
            punch { line(19.2f, 12.2f, 20.6f, 10.1f, hole, 1.2f * u) }
            poly(12.6f, 22.3f, 12.9f, 19.6f, 14.9f, 20.9f)
        }
        TIcon.Themes -> {
            curve("M12 2.5C6.6 2.5 2.4 6.7 2.4 12C2.4 17.3 6.6 21.5 11.6 21.5C13 21.5 13.9 20.5 13.9 19.2C13.9 18.5 13.6 18 13.2 17.5C12.3 16.2 13.1 14.8 14.7 14.8H17C19.6 14.8 21.6 12.8 21.6 10.3C21.6 5.9 17.3 2.5 12 2.5Z")
            punch { circle(6.6f, 12.6f, 1.6f, c = hole); circle(8.6f, 7.8f, 1.6f, c = hole); circle(13.5f, 6.2f, 1.6f, c = hole); circle(17.8f, 9.4f, 1.6f, c = hole) }
        }
        TIcon.Stats -> {
            rect(3.5f, 13f, 4.2f, 7.5f, 1.4f); rect(9.9f, 8.5f, 4.2f, 12f, 1.4f); rect(16.3f, 3.5f, 4.2f, 17f, 1.4f)
            line(2.5f, 21.8f, 21.5f, 21.8f, w = 1.6f * u)
        }
        TIcon.Trophy -> {
            curve("M7 3H17Q17.6 3 17.6 3.7C17.6 6.5 17.5 9 16.6 11C15.7 13.1 14.2 14.4 12 14.4C9.8 14.4 8.3 13.1 7.4 11C6.5 9 6.4 6.5 6.4 3.7Q6.4 3 7 3Z")
            drawArc(ink, 90f, 180f, false, p(2.5f, 4f), Size(6f * u, 7f * u), style = stroke)
            drawArc(ink, -90f, 180f, false, p(15.5f, 4f), Size(6f * u, 7f * u), style = stroke)
            rect(10.6f, 13.5f, 2.8f, 4f, 0.6f); rect(7f, 17.5f, 10f, 3.5f, 1.4f)
            punch { poly(12f, 5.2f, 12.9f, 7.2f, 15f, 7.4f, 13.4f, 8.8f, 13.9f, 10.9f, 12f, 9.8f, 10.1f, 10.9f, 10.6f, 8.8f, 9f, 7.4f, 11.1f, 7.2f, c = hole, round = 0.25f) }
        }
        TIcon.UpNext -> {
            rect(2.5f, 4f, 11f, 3f, 1.5f); rect(2.5f, 10.5f, 8f, 3f, 1.5f); rect(2.5f, 17f, 11f, 3f, 1.5f)
            poly(14.5f, 8.5f, 21.5f, 12f, 14.5f, 15.5f)
        }
        TIcon.Shop -> {
            // A bag with an arrow coming down into it: your own games, fetched.
            drawArc(ink, 180f, 180f, false, p(8f, 2.6f), Size(8f * u, 9f * u), style = stroke)
            poly(4.6f, 7.6f, 19.4f, 7.6f, 20.8f, 21.4f, 3.2f, 21.4f)
            punch { line(12f, 10.8f, 12f, 17f, hole, 2f * u); line(9.2f, 14.6f, 12f, 17.6f, hole, 2f * u); line(14.8f, 14.6f, 12f, 17.6f, hole, 2f * u) }
        }
        TIcon.Music -> {
            // One big note, its head tipped as it is written, its flag blown back.
            line(12.6f, 16.6f, 12.6f, 4.2f, w = 2.6f * u)
            curve("M11.3 3.4C11.3 2.5 12.4 2.1 13.1 2.7C14.6 5.4 19.6 6 19.4 11.6C19.35 12.7 18.1 13 17.6 12C16.6 9.8 14.6 9.2 11.3 8.9Z")
            rotate(-18f, p(8.9f, 17.4f)) { drawOval(ink, p(4.1f, 13.7f), Size(9.6f * u, 7.4f * u)) }
        }
        TIcon.Files -> {
            poly(2.5f, 6f, 2.5f, 20f, 21.5f, 20f, 21.5f, 8f, 11.5f, 8f, 9.5f, 5f, 2.5f, 5f)
            punch { rect(6f, 11f, 12f, 1.8f, 0.9f, c = hole); rect(6f, 14.6f, 8f, 1.8f, 0.9f, c = hole) }
        }
        TIcon.System -> {
            // A chip with its pins, a little meter punched into it: what runs and what fills the handheld.
            for (k in 0 until 3) {
                val o = 8.2f + k * 3.8f
                line(o, 2.6f, o, 5.5f); line(o, 18.5f, o, 21.4f); line(2.6f, o, 5.5f, o); line(18.5f, o, 21.4f, o)
            }
            rect(5f, 5f, 14f, 14f, 3.2f)
            if (hole == Color.Transparent) rect(5f, 5f, 14f, 14f, 3.2f, fill = false)
            punch { rect(8f, 12.5f, 2.2f, 3.5f, 0.8f, c = hole); rect(10.9f, 9.5f, 2.2f, 6.5f, 0.8f, c = hole); rect(13.8f, 11f, 2.2f, 5f, 0.8f, c = hole) }
        }
        TIcon.Gear -> {
            for (k in 0 until 8) rotate(k * 45f, p(12f, 12f)) { rect(10.1f, 1.6f, 3.8f, 5f, 1.2f) }
            circle(12f, 12f, 7.4f)
            if (hole == Color.Transparent) circle(12f, 12f, 7.4f, fill = false)
            punch { circle(12f, 12f, 3.1f, c = hole) }
        }
        TIcon.Controller -> {
            curve("M7.6 6.8H16.4C18.4 6.8 19.7 8 20.2 9.8L21.9 15.7C22.5 17.9 21.4 19.4 19.6 19.4C18.3 19.4 17.5 18.6 16.8 17.6L15.4 15.6H8.6L7.2 17.6C6.5 18.6 5.7 19.4 4.4 19.4C2.6 19.4 1.5 17.9 2.1 15.7L3.8 9.8C4.3 8 5.6 6.8 7.6 6.8Z")
            punch {
                line(7.5f, 9.6f, 7.5f, 13f, hole, 1.7f * u); line(5.8f, 11.3f, 9.2f, 11.3f, hole, 1.7f * u)
                circle(15.7f, 10.2f, 1.1f, c = hole); circle(17.7f, 12.4f, 1.1f, c = hole)
            }
            drawArc(ink, 220f, 100f, false, p(7f, 0.5f), Size(10f * u, 8f * u), style = Stroke(1.6f * u, cap = StrokeCap.Round))
        }
        TIcon.Heart -> {
            curve("M12 21C7 17 2.4 13.2 2.4 8.9C2.4 5.9 4.6 3.7 7.4 3.7C9.3 3.7 11 4.7 12 6.3C13 4.7 14.7 3.7 16.6 3.7C19.4 3.7 21.6 5.9 21.6 8.9C21.6 13.2 17 17 12 21Z")
            punch { circle(7.6f, 8.2f, 1.3f, c = Color.White.copy(alpha = 0.6f)) }
        }
        TIcon.Flame -> {
            curve("M12.4 1.8C13 5.2 15.3 6.7 17 8.8C18.6 10.7 19.6 12.6 19.6 15C19.6 19 16.3 22.2 12 22.2C7.7 22.2 4.4 19 4.4 14.9C4.4 12.5 5.3 10.6 6.5 9.2C7 10.6 7.7 11.4 8.7 11.7C8.9 7.9 9.6 4.4 12.4 1.8Z")
            punch { curve("M12 12C13.2 13.8 15 15 15 17.2C15 18.9 13.7 20.2 12 20.2C10.3 20.2 9 18.9 9 17.2C9 15 10.8 13.8 12 12Z", hole) }
        }
        TIcon.NewBox -> {
            poly(3f, 9f, 12f, 5f, 21f, 9f, 21f, 18f, 12f, 22f, 3f, 18f)
            punch { line(3f, 9f, 12f, 13f, hole, 1.4f * u); line(12f, 13f, 21f, 9f, hole, 1.4f * u); line(12f, 13f, 12f, 22f, hole, 1.4f * u) }
            poly(19f, 0.5f, 20f, 3f, 22.5f, 4f, 20f, 5f, 19f, 7.5f, 18f, 5f, 15.5f, 4f, 18f, 3f)
        }
        TIcon.Rewind -> {
            circle(12f, 12.5f, 9f)
            punch { line(12f, 12.5f, 12f, 7.5f, hole, 2.2f * u); line(12f, 12.5f, 15.5f, 14.5f, hole, 2.2f * u) }
            poly(1.5f, 4.5f, 7.5f, 3f, 5.5f, 9f)
        }
        TIcon.Week -> {
            // A calendar page with a star on it: this week's picks.
            rect(3f, 5f, 18f, 16.5f, 3f)
            rect(6.5f, 2f, 2.4f, 5f, 1.2f); rect(15.1f, 2f, 2.4f, 5f, 1.2f)
            punch {
                rect(3f, 9f, 18f, 1.6f, 0.8f, c = hole)
                poly(12f, 11f, 13.06f, 13.84f, 16.09f, 13.97f, 13.71f, 15.86f, 14.53f, 18.78f, 12f, 17.1f, 9.47f, 18.78f, 10.29f, 15.86f, 7.91f, 13.97f, 10.94f, 13.84f, c = hole, round = 0.3f)
            }
        }
        TIcon.Sprout -> {
            line(12f, 21.5f, 12f, 11f)
            curve("M12 12.2C6.6 12.6 3 9.4 2.9 4C8.3 3.8 12 7 12 12.2Z")
            curve("M12 10.4C12 5.4 15.8 2.2 21.2 2.4C21.4 7.8 17.6 11 12 10.4Z")
            rect(6f, 19.5f, 12f, 3f, 1.5f)
        }
        TIcon.Genres -> {
            rect(7f, 2.5f, 13f, 14f, 2.5f, c = ink.copy(alpha = ink.alpha * 0.55f))
            rect(4f, 6f, 13f, 15.5f, 2.5f)
            punch { poly(8.5f, 10f, 13.5f, 13.75f, 8.5f, 17.5f, c = hole) }
        }
        TIcon.AllApps -> { for (i in 0 until 3) for (j in 0 until 3) rect(3f + i * 6.5f, 3f + j * 6.5f, 5f, 5f, 1.6f) }
        TIcon.Apps -> {
            // Four app tiles, one of them round and lifted a little: the Apps folder.
            rect(3f, 3f, 8f, 8f, 2.6f); rect(3f, 13f, 8f, 8f, 2.6f); rect(13f, 13f, 8f, 8f, 2.6f)
            circle(17f, 7f, 4.4f)
            punch { circle(17f, 7f, 1.6f, c = hole) }
        }
        TIcon.Emulator -> {
            // A cartridge with a play arrow on its label.
            poly(5f, 2.5f, 19f, 2.5f, 19f, 5f, 20.5f, 5f, 20.5f, 21.5f, 3.5f, 21.5f, 3.5f, 5f, 5f, 5f)
            punch {
                rect(6.5f, 8f, 11f, 9f, 1.8f, c = hole)
                for (k in 0 until 4) rect(7f + k * 2.8f, 19f, 1.4f, 2.5f, 0.4f, c = hole)
            }
            poly(10.5f, 10f, 14.8f, 12.5f, 10.5f, 15f)
        }
        TIcon.Folder -> {
            poly(2.5f, 5.5f, 2.5f, 19.5f, 21.5f, 19.5f, 21.5f, 8f, 11.5f, 8f, 9.5f, 4.5f, 3.5f, 4.5f)
            punch { rect(2.5f, 10f, 19f, 1.6f, 0.8f, c = hole) }
        }
        TIcon.Sword -> {
            poly(19.5f, 2.5f, 21.5f, 4.5f, 10f, 16f, 8f, 14f)
            line(5f, 12f, 12f, 19f); line(7f, 17f, 3.5f, 20.5f, w = 3f * u)
        }
        TIcon.Book -> {
            poly(12f, 6f, 6f, 3.5f, 2.5f, 4.5f, 2.5f, 19f, 6f, 18f, 12f, 20.5f)
            poly(12f, 6f, 18f, 3.5f, 21.5f, 4.5f, 21.5f, 19f, 18f, 18f, 12f, 20.5f, c = ink.copy(alpha = ink.alpha * 0.75f))
        }
        TIcon.Flag -> {
            line(5f, 2.5f, 5f, 21.5f)
            poly(5f, 3f, 20f, 3f, 17f, 7.5f, 20f, 12f, 5f, 12f)
            punch { rect(8f, 3.5f, 3f, 3.6f, 0f, c = hole); rect(14f, 3.5f, 3f, 3.6f, 0f, c = hole); rect(11f, 7.6f, 3f, 3.8f, 0f, c = hole) }
        }
        TIcon.Puzzle -> {
            curve("M4.4 7H9.3C8.8 6.4 8.5 5.7 8.5 5C8.5 3.3 10.1 2 12 2C13.9 2 15.5 3.3 15.5 5C15.5 5.7 15.2 6.4 14.7 7H19.6C20.4 7 21 7.6 21 8.4V12.3C20.4 11.8 19.7 11.5 19 11.5C17.3 11.5 16 13 16 14.8C16 16.6 17.3 18.1 19 18.1C19.7 18.1 20.4 17.8 21 17.3V20.1C21 20.9 20.4 21.5 19.6 21.5H4.4C3.6 21.5 3 20.9 3 20.1V8.4C3 7.6 3.6 7 4.4 7Z")
        }
        TIcon.Target -> {
            circle(12f, 12f, 9f, fill = false); circle(12f, 12f, 4.5f, fill = false); circle(12f, 12f, 1.6f)
            line(12f, 1f, 12f, 5f, w = 1.8f * u); line(12f, 19f, 12f, 23f, w = 1.8f * u); line(1f, 12f, 5f, 12f, w = 1.8f * u); line(19f, 12f, 23f, 12f, w = 1.8f * u)
        }
        TIcon.Ball -> {
            circle(12f, 12f, 9.5f)
            punch {
                poly(12f, 8f, 15.5f, 10.5f, 14.2f, 14.5f, 9.8f, 14.5f, 8.5f, 10.5f, c = hole)
                line(12f, 8f, 12f, 3f, hole, 1.4f * u); line(15.5f, 10.5f, 20.5f, 9f, hole, 1.4f * u); line(8.5f, 10.5f, 3.5f, 9f, hole, 1.4f * u)
                line(14.2f, 14.5f, 17f, 19f, hole, 1.4f * u); line(9.8f, 14.5f, 7f, 19f, hole, 1.4f * u)
            }
        }
        TIcon.Fist -> {
            rect(5f, 6f, 14f, 10f, 3.5f); rect(6f, 13f, 12f, 8.5f, 3f)
            punch { line(9.5f, 7f, 9.5f, 11f, hole, 1.3f * u); line(14f, 7f, 14f, 11f, hole, 1.3f * u) }
            rect(2.5f, 10f, 5f, 5.5f, 2.5f)
        }
        TIcon.Ghost -> {
            curve("M4.5 10.2C4.5 5.9 7.8 2.5 12 2.5C16.2 2.5 19.5 5.9 19.5 10.2V20.6Q19.5 21.6 18.7 21L17.3 19.6Q16.9 19.2 16.4 19.6L14.9 21Q14.4 21.4 13.9 21L12.5 19.6Q12 19.2 11.5 19.6L10.1 21Q9.6 21.4 9.1 21L7.6 19.6Q7.1 19.2 6.7 19.6L5.3 21Q4.5 21.6 4.5 20.6Z")
            punch { circle(9.3f, 10.5f, 1.7f, c = hole); circle(14.7f, 10.5f, 1.7f, c = hole) }
        }
        TIcon.Note -> {
            line(9f, 17.5f, 9f, 4.5f); line(19f, 15.5f, 19f, 2.5f)
            poly(9f, 4.5f, 19f, 2.5f, 19f, 6.5f, 9f, 8.5f)
            circle(6.5f, 17.5f, 3f); circle(16.5f, 15.5f, 3f)
        }
        TIcon.Chess -> {
            circle(12f, 5.5f, 3f)
            curve("M9.2 8.5H14.8C14.2 12 14.6 15 16.8 18.2H7.2C9.4 15 9.8 12 9.2 8.5Z")
            rect(5f, 18f, 14f, 3.5f, 1.5f)
        }
        TIcon.Jump -> {
            circle(15f, 4.5f, 2.6f)
            line(14f, 8f, 11f, 13.5f, w = 3f * u); line(11f, 13.5f, 6f, 15f); line(11f, 13.5f, 13f, 18f)
            line(13f, 9f, 18.5f, 10.5f); line(12.5f, 9.5f, 7.5f, 8.5f)
            rect(2f, 19.5f, 9f, 2.6f, 1.3f); rect(14f, 19.5f, 8f, 2.6f, 1.3f)
        }
        TIcon.Star -> {
            poly(*FloatArray(20) { k ->
                val r = if (k / 2 % 2 == 0) 10.4f else 4.6f
                val a = -PI / 2 + k / 2 * PI / 5
                if (k % 2 == 0) 12f + r * cos(a).toFloat() else 12.6f + r * sin(a).toFloat()
            }, round = 1f)
        }
        TIcon.Bolt -> poly(13.5f, 1.5f, 4.5f, 13.5f, 11f, 13.5f, 9.5f, 22.5f, 19.5f, 9.5f, 12.5f, 9.5f)
        TIcon.Planet -> {
            circle(12f, 12f, 6.5f)
            drawOval(ink, p(1.5f, 9f), Size(21f * u, 6f * u), style = Stroke(1.8f * u))
            punch { drawArc(hole, 200f, 140f, false, p(1.5f, 9f), Size(21f * u, 6f * u), style = Stroke(1.2f * u)) }
        }
        TIcon.Leaf -> {
            curve("M4 20.2C2.9 10.5 8.6 3.2 20.7 3.3C21 14.4 14.8 21 4 20.2Z")
            punch { line(5f, 19f, 15f, 9f, hole, 1.4f * u) }
        }
        TIcon.Diamond -> {
            poly(6f, 3.5f, 18f, 3.5f, 22f, 9f, 12f, 21.5f, 2f, 9f)
            punch { line(2f, 9f, 22f, 9f, hole, 1.2f * u); line(9f, 3.5f, 12f, 9f, hole, 1.2f * u); line(15f, 3.5f, 12f, 9f, hole, 1.2f * u) }
        }
    }
}
