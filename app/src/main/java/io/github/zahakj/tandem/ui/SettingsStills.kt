package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.SaverRule
import io.github.zahakj.tandem.data.ArtHome
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Fixed pictures for settings whose effect happens out of sight or later: the same made-up things for every value, so
 * only what the setting changes is different. [t] is the theme, `u` a hundredth of the picture's height.
 */

// --- The screensaver ----------------------------------------------------------------------------------------------------

/** One moment of screensaver [id], the same for everybody; a moon on black for the dark screen. */
@Composable
internal fun SaverStill(id: String) = MiniScreen(mirror = false) { t, _ -> saverStill(t, id, Offset.Zero, size) }

private fun DrawScope.saverStill(t: ThemeSpec, id: String, at: Offset, sz: Size): Unit = withTransform({
    clipRect(at.x, at.y, at.x + sz.width, at.y + sz.height)
    translate(at.x, at.y)
}) {
    val u = sz.height / 100
    val w = sz.width
    drawRect(Color.Black, size = sz)
    when (id) {
        Saver.Covers.id -> {
            for (i in 0 until 8) {
                val a = i * PI / 4 + 0.3
                val c = Offset(w / 2 + (cos(a) * w * 0.38f).toFloat(), 50 * u + (sin(a) * 35 * u).toFloat())
                rotate((i % 3 - 1) * 7f, c) { miniTile(t, c.x - 7 * u, c.y - 10 * u, 14 * u, 20 * u, i, 2 * u, 0.85f) }
            }
            clockFace(t.text, Offset(w / 2, 50 * u), 12 * u)
        }
        Saver.Art.id -> miniArt(t, 0f, 0f, w, 100 * u)
        Saver.Wall.id -> rotate(-12f, Offset(w / 2, 50 * u)) {
            for (r in -1..4) for (c in -1..8) miniTile(t, c * 23 * u - (r % 2) * 9 * u, r * 31 * u - 8 * u, 20 * u, 28 * u, r * 3 + c, 2.5f * u, 0.8f)
        }
        Saver.Lake.id -> {
            drawRect(Brush.verticalGradient(listOf(t.backgroundDeep, lerpTo(t.sky, t.backgroundDeep), t.backgroundDeep), 0f, 100 * u), size = sz)
            val moon = Offset(w * 0.7f, 22 * u)
            drawCircle(t.text, 7 * u, moon)
            val hills = Path().apply { moveTo(0f, 60 * u); lineTo(w * 0.22f, 36 * u); lineTo(w * 0.42f, 60 * u); lineTo(w * 0.62f, 42 * u); lineTo(w, 60 * u); close() }
            drawPath(hills, t.card)
            for (i in 0 until 4) miniBar(moon.x - (9 - i) * u, (66 + i * 8) * u, (18 - 2 * i) * u, 2 * u, t.text, 0.5f - i * 0.1f)
            for ((x, y) in listOf(0.18f to 74f, 0.36f to 84f, 0.5f to 71f)) {
                drawCircle(t.butter, 8 * u, Offset(w * x, y * u), alpha = 0.25f)
                drawRoundRect(t.butter, Offset(w * x - 3 * u, (y - 4) * u), Size(6 * u, 8 * u), CornerRadius(1.5f * u))
            }
        }
        Saver.Clock.id -> clockFace(t.text, Offset(w / 2, 50 * u), 28 * u)
        Saver.SHUFFLE -> listOf(Saver.Lake, Saver.Art, Saver.Wall, Saver.Clock).forEachIndexed { i, s ->
            saverStill(t, s.id, Offset(i % 2 * w / 2, i / 2 * 50 * u), Size(w / 2, 50 * u))
        }
        SaverRule.DARK -> glyph(Glyph.Moon, t.muted, Offset(w / 2, 50 * u), 26 * u)
    }
}

private fun lerpTo(c: Color, ground: Color) = androidx.compose.ui.graphics.lerp(ground, c, 0.35f)

private fun DrawScope.clockFace(c: Color, at: Offset, r: Float) {
    drawCircle(c, r, at, style = Stroke(r * 0.09f))
    drawLine(c, at, at + Offset(-r * 0.36f, -r * 0.34f), r * 0.11f, StrokeCap.Round)
    drawLine(c, at, at + Offset(r * 0.42f, -r * 0.5f), r * 0.08f, StrokeCap.Round)
}

// --- Games and art ------------------------------------------------------------------------------------------------------

/** Two folders of games and where their art goes: into one folder of its own, on a card, or in with the games. */
@Composable
internal fun ArtPlaceScene(place: String, card: Boolean) = MiniScreen(mirror = false) { t, u ->
    val beside = place == ArtHome.WITH_GAMES
    val c = size.width / 2
    val fw = 46 * u
    val fh = 34 * u
    for (i in 0..1) {
        val at = Offset(c + (if (i == 0) -fw - 6 * u else 6 * u), 9 * u)
        folder(t.cardHigh, at, Size(fw, fh), u)
        val mid = at.y + fh * 0.6f
        glyph(Glyph.Gamepad, t.muted, Offset(at.x + fw * (if (beside) 0.29f else 0.5f), mid), 17 * u)
        if (beside) picture(t, Offset(at.x + fw * 0.71f, mid), 17 * u, u)
    }
    if (beside) {
        folder(t.muted.copy(alpha = 0.12f), Offset(c - fw / 2, 56 * u), Size(fw, fh), u)
        return@MiniScreen
    }
    val at = Offset(c - fw / 2, 56 * u)
    if (card) {
        val p = Path().apply {
            moveTo(at.x + 8 * u, at.y - 2 * u); lineTo(at.x + fw - 16 * u, at.y - 2 * u); lineTo(at.x + fw - 8 * u, at.y + 6 * u)
            lineTo(at.x + fw - 8 * u, at.y + fh); lineTo(at.x + 8 * u, at.y + fh); close()
        }
        drawPath(p, t.lavender.copy(alpha = 0.45f))
    } else folder(t.sky.copy(alpha = 0.4f), at, Size(fw, fh), u)
    if (card) picture(t, Offset(c, at.y + fh * 0.55f), 18 * u, u) else for (i in -1..1) picture(t, Offset(c + i * 14 * u, at.y + fh * 0.6f), 12 * u, u)
}

private fun DrawScope.folder(c: Color, at: Offset, sz: Size, u: Float) {
    val tab = Path().apply { moveTo(at.x + 3 * u, at.y + 8 * u); lineTo(at.x + 3 * u, at.y); lineTo(at.x + sz.width * 0.38f, at.y); lineTo(at.x + sz.width * 0.48f, at.y + 6 * u); lineTo(at.x + 3 * u, at.y + 6 * u); close() }
    drawPath(tab, c)
    drawRoundRect(c, Offset(at.x, at.y + 6 * u), Size(sz.width, sz.height - 6 * u), CornerRadius(4 * u))
}

private fun DrawScope.picture(t: ThemeSpec, at: Offset, side: Float, u: Float) {
    drawRoundRect(t.sky, at - Offset(side / 2, side / 2), Size(side, side), CornerRadius(3 * u))
    glyph(Glyph.Image, t.onAccent, at, side * 0.75f)
}

/** A game copied into a folder: in the library at once, or its place there still empty. */
@Composable
internal fun WatchScene(on: Boolean) = MiniScreen { t, u ->
    val c = size.width / 2
    folder(t.cardHigh, Offset(c - 23 * u, 8 * u), Size(46 * u, 34 * u), u)
    glyph(Glyph.Gamepad, t.peach, Offset(c, 28 * u), 19 * u)
    val w = 27 * u
    val x = c - 2 * w - 7.5f * u
    for (i in 0 until 4) {
        val left = x + i * (w + 5 * u)
        if (i < 3) miniTile(t, left, 60 * u, w, w, i, 6 * u)
        else if (on) {
            drawRoundRect(t.peach, Offset(left, 60 * u), Size(w, w), CornerRadius(6 * u))
            glyph(Glyph.Plus, t.onAccent, Offset(left + w / 2, 60 * u + w / 2), 15 * u)
            miniRing(t, left, 60 * u, w, w, 6 * u, u)
        } else drawRoundRect(t.muted, Offset(left, 60 * u), Size(w, w), CornerRadius(6 * u), style = dashes(u))
    }
}

private fun dashes(u: Float) = Stroke(1.2f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * u, 3 * u)))

/** The emulators a system offers: Tandem's own list, and with it on the ones ES-DE adds. */
@Composable
internal fun EsDeScene(on: Boolean) = MiniScreen { t, u ->
    val w = size.width - 28 * u
    for (i in 0 until 4) {
        val y = (9 + i * 21) * u
        val added = i >= 2
        if (added && !on) { drawRoundRect(t.muted.copy(alpha = 0.35f), Offset(14 * u, y), Size(w, 17 * u), CornerRadius(5 * u), style = dashes(u)); continue }
        drawRoundRect(if (added) t.sky.copy(alpha = 0.28f) else t.cardHigh, Offset(14 * u, y), Size(w, 17 * u), CornerRadius(5 * u))
        miniTile(t, 18 * u, y + 3 * u, 11 * u, 11 * u, i, 3 * u)
        miniBar(35 * u, y + 6.5f * u, w * (if (i % 2 == 0) 0.42f else 0.3f), 4 * u, t.text)
        if (added) glyph(Glyph.FileIn, t.sky, Offset(14 * u + w - 11 * u, y + 8.5f * u), 12 * u)
    }
}

/** A game's page with the pictures and the details another app has of it, or the plain tile and name Tandem has without. */
@Composable
internal fun TakenScene(pictures: Boolean, details: Boolean) = MiniScreen { t, u ->
    val w = 50 * u
    val h = 66 * u
    val x = 14 * u
    val y = (size.height - h) / 2
    if (pictures) miniArt(t, x, y, w, h)
    else {
        drawRoundRect(t.cardHigh, Offset(x, y), Size(w, h), CornerRadius(6 * u))
        glyph(Glyph.Gamepad, t.muted, Offset(x + w / 2, y + h / 2), 20 * u)
    }
    val tx = x + w + 12 * u
    val room = size.width - tx - 14 * u
    miniBar(tx, y + 4 * u, room * 0.7f, 7 * u, t.text)
    if (details) {
        miniBar(tx, y + 18 * u, room * 0.45f, 4 * u, t.sky)
        for (i in 0 until 4) miniBar(tx, y + (30 + i * 9) * u, room * (if (i == 3) 0.55f else 1f), 3.5f * u, t.muted)
    }
}

// --- Playing ------------------------------------------------------------------------------------------------------------

/** Another app's home on top, the middle button pressed, and whose panel opens below: Tandem's, or the maker's. */
@Composable
internal fun MiddleAwayScene(on: Boolean) = MiniScreen(mirror = false) { t, u ->
    val c = size.width / 2
    val top = Size(84 * u, 40 * u)
    val low = Size(56 * u, 40 * u)
    val a = Offset(c - top.width / 2, 6 * u)
    val b = Offset(c - low.width / 2, 53 * u)
    glass(t, a, top, u) { for (i in 0 until 10) drawCircle(t.muted, 4.5f * u, a + Offset((12 + i % 5 * 15) * u, (13 + i / 5 * 15) * u), alpha = 0.55f) }
    val ink = if (on) t.sky else t.butter
    glass(t, b, low, u) {
        drawRoundRect(ink.copy(alpha = 0.25f), b, low, CornerRadius(4 * u))
        glyph(if (on) Glyph.Pip else Glyph.Gauge, ink, b + Offset(low.width / 2, low.height / 2), 26 * u)
    }
    val press = Offset(b.x + low.width + 14 * u, b.y + low.height / 2)
    drawCircle(t.text, 4 * u, press)
    drawCircle(t.text, 8 * u, press, style = Stroke(1.6f * u))
}

/** A clip and the sounds in it: the game's, and with it on the voice's. */
@Composable
internal fun ClipVoiceScene(on: Boolean) = MiniScreen { t, u ->
    val w = size.width - 28 * u
    miniArt(t, 14 * u, 7 * u, w, 40 * u)
    drawCircle(Color.Black.copy(alpha = 0.6f), 9 * u, Offset(size.width / 2, 27 * u))
    glyph(Glyph.Play, Color.White, Offset(size.width / 2, 27 * u), 10 * u)
    for (i in 0..1) {
        val y = (62 + i * 21) * u
        val live = i == 0 || on
        val ink = if (!live) t.muted else if (i == 0) t.mint else t.peach
        glyph(if (i == 0) Glyph.Gamepad else Glyph.Mic, ink, Offset(21 * u, y), 14 * u)
        val left = 36 * u
        if (!live) { miniBar(left, y - u, size.width - 14 * u - left, 2 * u, t.muted, 0.35f); continue }
        val n = 22
        val step = (size.width - 14 * u - left) / n
        for (k in 0 until n) {
            val h = (4 + 11 * kotlin.math.abs(sin(k * (if (i == 0) 0.9 else 1.7) + i)).toFloat()) * u
            miniBar(left + k * step, y - h / 2, step * 0.55f, h, ink)
        }
    }
}

/** Pip about to speak: humming out loud, or its speaker crossed out and nothing to hear. */
@Composable
internal fun PipVoiceScene(on: Boolean, speaks: Boolean) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    // Heard once when it is switched on. The words are never shown, they only shape the hum.
    if (speaks) LaunchedEffect(Unit) { delay(300); Sounds.pipSays("Your library is ready to play") } // tx-ok: never shown
    MiniScreen { t, u ->
        val y = 50 * u
        val x = size.width * 0.7f
        if (on) for (k in 0 until 7) {
            val h = listOf(12, 26, 40, 24, 46, 30, 14)[k] * u
            miniBar(x + (k - 3) * 9 * u - 2.5f * u, y - h / 2, 5 * u, h, t.lavender)
        } else {
            glyph(Glyph.Speaker, t.muted, Offset(x, y), 34 * u)
            val r = 19 * u
            drawLine(t.peach, Offset(x - r, y - r), Offset(x + r, y + r), 4 * u, StrokeCap.Round)
        }
    }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(0.46f), contentAlignment = Alignment.CenterEnd) { Pip(72.dp, mood = if (on) 1 else 0) }
        Spacer(Modifier.weight(0.54f))
    }
}
