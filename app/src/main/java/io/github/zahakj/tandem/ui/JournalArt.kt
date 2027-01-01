package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zahakj.tandem.Libraries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The Journal's pictures: a game's art in a small place, and the breath of it behind a page. Both take what the rest of
 * Tandem shows for the game.
 */

/**
 * The light a page stands in: the art of the game played most, so soft that only its colors are left. How bright it may
 * get is settled when it is made, not by the picture, so words read the same over every game ([washInk]).
 */
private object Wash {
    private const val WIDE = 48
    private const val HIGH = 27
    /** The light of the picture [from] names ([StatsArt.mark]). */
    private class Soft(val from: String, val image: ImageBitmap)
    private val kept = LruCache<String, Soft>(8)

    fun now(key: String, dark: Boolean): ImageBitmap? = kept.get("$key:$dark")?.image

    /** The one there is stays as long as the game's picture is the same one. */
    suspend fun of(ctx: Context, key: String, dark: Boolean): ImageBitmap? {
        val from = StatsArt.mark(key) ?: return null
        kept.get("$key:$dark")?.let { if (it.from == from) return it.image }
        val b = StatsArt.load(ctx, key) ?: return null
        return withContext(Dispatchers.Default) { soft(b, dark) }.also { kept.put("$key:$dark", Soft(from, it)) }
    }

    private fun soft(b: Bitmap, dark: Boolean): ImageBitmap {
        val small = Bitmap.createScaledBitmap(b, WIDE, HIGH, true)
        val px = IntArray(WIDE * HIGH)
        small.getPixels(px, 0, WIDE, 0, 0, WIDE, HIGH)
        val hsv = FloatArray(3)
        for (i in px.indices) {
            android.graphics.Color.colorToHSV(px[i], hsv)
            if (dark) { hsv[1] *= 0.92f; hsv[2] = hsv[2].coerceIn(0.12f, MOST) } else { hsv[1] *= 0.5f; hsv[2] = hsv[2].coerceAtLeast(LEAST) }
            px[i] = android.graphics.Color.HSVToColor(hsv)
        }
        var a = px
        repeat(3) { a = over(a, 1, 0); a = over(a, 0, 1) }
        return Bitmap.createBitmap(a, WIDE, HIGH, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** Each point the mean of those within [REACH] of it, along one side. */
    private fun over(px: IntArray, dx: Int, dy: Int): IntArray = IntArray(px.size) { i ->
        val x = i % WIDE; val y = i / WIDE
        var r = 0; var g = 0; var b = 0
        for (k in -REACH..REACH) {
            val c = px[(y + dy * k).coerceIn(0, HIGH - 1) * WIDE + (x + dx * k).coerceIn(0, WIDE - 1)]
            r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
        }
        val n = REACH * 2 + 1
        (255 shl 24) or (r / n shl 16) or (g / n shl 8) or b / n
    }

    private const val REACH = 4
    /** The brightest point on a dark look, the darkest on a light one. */
    const val MOST = 0.55f
    const val LEAST = 0.82f
}

/** How much of the ground the wash takes. */
private fun washPart(dark: Boolean) = if (dark) 0.4f else 0.55f

/** The colors of words on a washed page: readable where the wash is at its strongest. */
internal val washInk: RowInk
    @Composable get() {
        val t = Themes.live
        return remember(t) {
            val v = if (t.dark) Wash.MOST else Wash.LEAST
            RowInk.of(t, lerp(t.backgroundDeep.copy(alpha = 1f), Color(v, v, v), washPart(t.dark)))
        }
    }

/** The wash of the game [key] over the whole place; another game's comes in over it, none lets the ground be. */
@Composable
internal fun JournalWash(key: String?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val dark = Themes.live.dark
    var under by remember(dark) { mutableStateOf<ImageBitmap?>(null) }
    var over by remember(dark) { mutableStateOf(key?.let { Wash.now(it, dark) }) }
    val part = remember(dark) { Animatable(1f) }
    LaunchedEffect(key, dark, io.github.zahakj.tandem.inside.GamePictures.revision) {
        val next = key?.let { Wash.of(ctx, it, dark) }
        if (next === over) return@LaunchedEffect
        under = over; over = next
        if (Motion.still) part.snapTo(1f) else { part.snapTo(0f); part.animateTo(1f, Motion.timed(420)) }
        under = null
    }
    val deep = Palette.NightDeep
    val most = washPart(dark)
    Spacer(modifier.fillMaxSize().testTag("journal-wash").drawBehind {
        drawRect(deep)
        val to = IntSize(size.width.toInt() + 1, size.height.toInt() + 1)
        val k = part.value
        under?.let { drawImage(it, dstSize = to, alpha = most * (1f - k), filterQuality = FilterQuality.High) }
        over?.let { drawImage(it, dstSize = to, alpha = most * k, filterQuality = FilterQuality.High) }
    })
}

/**
 * A game as a small wide picture: its wide art, a screenshot or its cover, cropped to the place, with none of a
 * tile's marks on it. A game with no picture, or no longer in the library, is drawn as a session's cover is.
 */
@Composable
internal fun DayArt(key: String) {
    val g = JournalData.game(key)
    val meta = g?.meta
    val file = remember(key, meta, io.github.zahakj.tandem.inside.GamePictures.revision) { g?.let { game -> Libraries.of(game)?.let { it.hero(game) ?: it.screenshot(game) ?: it.box(game) } } }
    // Asked for as the big picture is: one already there is drawn at once.
    if (file != null) AsyncImage(rememberSizedRequest(file, with(LocalDensity.current) { 158.dp.roundToPx() * 2 }), null, Modifier.fillMaxSize().background(Palette.Card), contentScale = ContentScale.Crop) else SessionArt(key, g)
}

/**
 * The tone a page's title ends in: the cover's own hue, as bright as it goes and well coloured, so it reads on a
 * dark cover as on a pale one. A cover with no colour to speak of, or no cover, gives [none].
 */
internal fun tone(cover: Color?, none: Color = Palette.Peach): Color {
    if (cover == null) return none
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(cover.toArgb(), hsv)
    if (hsv[1] < 0.12f) return none
    hsv[1] = hsv[1].coerceIn(0.5f, 0.72f)
    hsv[2] = 1f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
