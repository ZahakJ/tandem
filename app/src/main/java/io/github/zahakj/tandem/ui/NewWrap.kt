package io.github.zahakj.tandem.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import io.github.zahakj.tandem.data.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import io.github.zahakj.tandem.Game
import io.github.zahakj.tandem.PlatformLibrary
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * New games come wrapped (Look.wrapNew): a game that was not in the library before has paper and a ribbon over its
 * cover until the highlight first rests on it, then it unwraps, once and for good.
 */
internal object NewWrap {
    /** More than this, at once or waiting to be opened, is a library being copied over, not presents. */
    const val MOST = 24
    /** How long the highlight rests on a game before it opens, so passing over a row leaves them wrapped. */
    const val REST_MS = 260L
    private const val PREFS = "new_wrap"
    private const val KEYS = "keys"

    /** The games still wrapped, by key. */
    var wrapped by mutableStateOf<Set<String>>(emptySet())
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Reads what was left wrapped last time. Blocking. */
    fun load(ctx: Context) { wrapped = prefs(ctx).getStringSet(KEYS, null).orEmpty().toSet() }

    /**
     * The games in [now] that are new: on this device, in no library Tandem had shown ([had]), and never heard of before
     * ([known]: a card put back in brings no new games). None for a first library, or for a whole pile at once.
     */
    fun fresh(now: List<Game>, had: Set<String>, known: Set<String>): Set<String> {
        if (had.isEmpty()) return emptySet()
        val new = now.asSequence().filter { it.remote == null && it.key !in had && it.key !in known }.map { it.key }.take(MOST + 1).toSet()
        return if (new.size > MOST) emptySet() else new
    }

    /**
     * A scan ended: its new games are wrapped, when they should be. Never with the [first] library: during the setup, or
     * when only Android's own games were there, which nobody put in a folder.
     */
    fun arrived(ctx: Context, libs: List<PlatformLibrary>, had: Set<String>, known: Set<String>, first: Boolean = false) {
        if (!Store.settings.look.wrapNew) { if (wrapped.isNotEmpty()) keep(ctx, emptySet()); return }
        if (first) return
        val now = libs.flatMap { it.games }
        // Played before its paper came off: it is no present any more.
        val played = now.filterTo(HashSet()) { it.key in wrapped && it.meta.playCount > 0 }.mapTo(HashSet()) { it.key }
        // Files copied slowly come a few to a scan: the ones waiting count too. Not one that is gone, whose card may come back.
        val waiting = now.count { it.key in wrapped && it.key !in played }
        val new = fresh(now, had, known).takeIf { waiting + it.size <= MOST }.orEmpty()
        if (new.isNotEmpty() || played.isNotEmpty()) keep(ctx, wrapped - played + new)
    }

    fun open(ctx: Context, key: String) { if (key in wrapped) keep(ctx, wrapped - key) }

    private fun keep(ctx: Context, keys: Set<String>) {
        wrapped = keys
        prefs(ctx).edit().putStringSet(KEYS, keys).apply()
    }
}

/** The paper over [game]'s cover, if it is still wrapped; it fills the cover and opens by itself under the highlight. */
@Composable
internal fun WrapOver(game: Game) {
    // By this game alone: opening one leaves every other cover as it is.
    val on by remember(game.key) { derivedStateOf { game.key in NewWrap.wrapped && Store.settings.look.wrapNew } }
    if (!on || game.meta.playCount > 0) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val opened = remember(game.key) { Animatable(0f) }
    val still = Themes.still || Store.settings.reduceMotion
    LaunchedEffect(game.key) {
        snapshotFlow { (Selection.current as? Selected.GameItem)?.game?.key == game.key }.collectLatest { here ->
            if (!here && opened.value == 0f) return@collectLatest
            // Left while it opens, it goes on where it was, without another sound.
            if (opened.value == 0f) { delay(NewWrap.REST_MS); Sounds.found() }
            opened.animateTo(1f, if (still) tween(160) else tween(820, easing = LinearEasing))
            NewWrap.open(ctx.applicationContext, game.key)
        }
    }
    val paper = Palette.forName(game.platform.id)
    val ribbon = Palette.Butter
    Canvas(Modifier.fillMaxSize().clipToBounds()) { wrapping(opened.value, paper, ribbon, still) }
}

/**
 * Paper, ribbon and bow over the whole canvas, [p] of the way open: the ribbon slips off first, then the paper parts in
 * the middle and a few sparks fly. [still]: it only fades.
 */
internal fun DrawScope.wrapping(p: Float, paper: Color, ribbon: Color, still: Boolean) {
    if (p >= 1f) return
    val w = size.width; val h = size.height
    val s = minOf(w, h)
    val fade = if (still) 1f - p else 1f
    val slip = if (still) 0f else (p / 0.35f).coerceIn(0f, 1f).let { it * it }
    val part = if (still) 0f else ((p - 0.3f) / 0.7f).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }
    // The two halves of the paper, each carrying its own pattern out over the edge.
    for (side in 0..1) {
        val from = if (side == 0) 0f else w / 2
        translate(left = (if (side == 0) -1 else 1) * part * w * 0.56f) {
            clipRect(from, 0f, from + w / 2, h) {
                drawRect(paper, alpha = fade)
                val step = s * 0.2f
                var y = step * 0.4f; var row = 0
                while (y < h) {
                    var x = if (row % 2 == 0) step * 0.4f else step * 0.9f
                    while (x < w) { drawCircle(Color.White, s * 0.028f, Offset(x, y), alpha = 0.34f * fade); x += step }
                    y += step * 0.62f; row++
                }
                // The torn edge catches the light.
                if (part > 0f) drawRect(Color.White, Offset(w / 2 - s * 0.02f, 0f), Size(s * 0.04f, h), alpha = 0.7f)
            }
        }
    }
    val band = s * 0.13f
    val left = fade * (1f - slip)
    val dark = lerp(ribbon, Color.Black, 0.18f)
    if (left > 0f) {
        drawRect(ribbon, Offset(w / 2 - band / 2, -h * slip), Size(band, h), alpha = left)
        drawRect(ribbon, Offset(w * slip, h * 0.42f - band / 2), Size(w, band), alpha = left)
        val c = Offset(w / 2, h * 0.42f - s * 0.25f * slip)
        for (dir in listOf(-1f, 1f)) {
            val loop = Path().apply {
                moveTo(c.x, c.y)
                cubicTo(c.x + dir * s * 0.1f, c.y - s * 0.26f, c.x + dir * s * 0.36f, c.y - s * 0.2f, c.x + dir * s * 0.3f, c.y - s * 0.02f)
                cubicTo(c.x + dir * s * 0.24f, c.y + s * 0.08f, c.x + dir * s * 0.1f, c.y + s * 0.06f, c.x, c.y)
                close()
            }
            drawPath(loop, if (dir < 0) ribbon else lerp(ribbon, Color.White, 0.18f), alpha = left)
        }
        drawRoundRect(dark, Offset(c.x - s * 0.065f, c.y - s * 0.065f), Size(s * 0.13f, s * 0.13f), CornerRadius(s * 0.045f), alpha = left)
    }
    if (part > 0f) for (i in 0 until 8) {
        val a = i * 45f + 14f
        rotate(a, Offset(w / 2, h * 0.45f)) {
            val r = s * (0.12f + 0.42f * part)
            drawCircle(if (i % 2 == 0) ribbon else Color.White, s * 0.028f * (1f - part * 0.6f), Offset(w / 2 + r, h * 0.45f), alpha = 1f - part)
        }
    }
}

/** The paper round the spine of [game]'s case, while it is still wrapped: its cover opens it (WrapOver). */
@Composable
internal fun WrapSpine(game: Game) {
    val on by remember(game.key) { derivedStateOf { game.key in NewWrap.wrapped && Store.settings.look.wrapNew } }
    if (!on || game.meta.playCount > 0) return
    val paper = Palette.forName(game.platform.id)
    val ribbon = Palette.Butter
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        val w = size.width; val h = size.height
        drawRect(paper)
        val step = w * 0.5f
        var y = step * 0.4f; var row = 0
        while (y < h) {
            for (x in if (row % 2 == 0) listOf(0.25f, 0.75f) else listOf(0f, 0.5f, 1f)) drawCircle(Color.White, w * 0.07f, Offset(w * x, y), alpha = 0.34f)
            y += step * 0.62f; row++
        }
        // The ribbon goes round the case at the height it has on the cover.
        drawRect(ribbon, Offset(0f, h * 0.42f - w * 0.16f), Size(w, w * 0.32f))
        // Two wrapped side by side still read as two.
        drawRect(Color.Black, size = Size(1f, h), alpha = 0.4f)
    }
}

/** A row of games with a new one in it, wrapped, or as it always was: what the setting changes. */
@Composable
internal fun WrapScene(on: Boolean) = MiniScreen { t, u ->
    val w = (size.width - u * 44f) / 3
    val h = w * 1.3f
    val top = (size.height - h) / 2
    for (i in 0..2) {
        val at = Offset(u * 14f + i * (w + u * 8f), top)
        drawRoundRect(t.accents[(i + 1) % t.accents.size], at, Size(w, h), CornerRadius(u * 5f))
        if (i == 1 && on) translate(at.x, at.y) {
            clipRect(0f, 0f, w, h) { DrawScopeSize(this, w, h) { wrapping(0f, t.lavender, t.butter, still = false) } }
        }
    }
}

/** Draws [what] as if the canvas were [w] by [h]. */
private inline fun DrawScopeSize(scope: DrawScope, w: Float, h: Float, what: DrawScope.() -> Unit) {
    val was = scope.drawContext.size
    scope.drawContext.size = Size(w, h)
    try { scope.what() } finally { scope.drawContext.size = was }
}
