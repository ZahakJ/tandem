package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.first
import kotlin.math.floor
import kotlin.math.hypot

/*
 * The game card's words on bright art (Spotlight.kt). Its art already fades towards the corner where the words are; on art
 * too bright for them that fade only goes deeper, in the art's own dark colour. The shade is drawn in the art's own layer:
 * it is measured on that picture and no other, it comes and goes with it, and there is no block behind the words. Nothing is
 * drawn, and no word changes, where they read already.
 */

/** The shape of the card's fade: along the foot, or ([wide]) round the corner the words start from. [aspect]: width by height. */
internal data class CardFade(val ground: Color, val wide: Boolean, val aspect: Float, val rtl: Boolean) {
    /** How much of the art the fade leaves at a point (0 to 1 each way). */
    fun shows(x: Float, y: Float): Float = if (wide) along(away(x, y) / reach, Corner) else along(y, Foot)

    private val reach = maxOf(aspect * 0.82f, 1.2f)
    private fun away(x: Float, y: Float) = hypot((if (rtl) 1f - x else x) * aspect, 1f - y)

    /** How far along the shade a point is: 0 where it has gone out, 1 at the foot or in the corner. */
    fun depth(x: Float, y: Float): Float = if (wide) (1f - away(x, y) / (reach * SHADE)).coerceIn(0f, 1f) else y

    companion object {
        /** The shade goes out further from the corner than the art's fade, so it ends softly past the words. */
        const val SHADE = 1.4f
        val Corner = arrayOf(0f to 0.3f, 0.45f to 0.55f, 0.8f to 0.92f, 1f to 1f)
        val Foot = arrayOf(0f to 1f, 0.38f to 1f, 0.75f to 0.5f, 1f to 0.32f)

        private fun along(t: Float, stops: Array<Pair<Float, Float>>): Float {
            if (t <= stops[0].first) return stops[0].second
            for (i in 1 until stops.size) if (t <= stops[i].first) {
                val (a, x) = stops[i - 1]; val (b, y) = stops[i]
                return x + (y - x) * (t - a) / (b - a)
            }
            return stops.last().second
        }
    }
}

/** A shade for one picture: its colour, how deep it is along [CardFade.depth], and the lightest grey it leaves under the words. */
internal class WordDepths(val ink: Color, val depths: FloatArray?, val ground: Float) {
    fun at(t: Float): Float {
        val d = depths ?: return 0f
        val p = (t * d.size - 0.5f).coerceIn(0f, d.size - 1f)
        val i = p.toInt().coerceAtMost(d.size - 2)
        return d[i] + (d[i + 1] - d[i]) * (p - i)
    }

    companion object {
        private const val STEPS = 20
        /** How far the shade takes to come in, in steps: no edge to see. */
        private const val SOFT = 6
        /** The lightest grey the card's white (0.9 of it) has 4.5:1 on, and the one a shade goes down to, strong colours told. */
        const val READS = 0.43f
        private const val AIM = 0.41f

        /** For [words], their place on the card (0 to 1), on [light] as [fade] leaves it. Pure. */
        fun of(light: ArtLight, fade: CardFade, words: Rect): WordDepths {
            val behind = ArtLight.greyOf(fade.ground)
            val ink = light.shade
            val dark = ArtLight.greyOf(ink)
            val need = FloatArray(STEPS)
            var most = 0f
            light.under(words) { x, y, grey ->
                val seen = fade.shows(x, y).let { grey * it + behind * (1f - it) }
                most = maxOf(most, seen)
                if (seen > READS) {
                    val k = (fade.depth(x, y) * STEPS).toInt().coerceIn(0, STEPS - 1)
                    val a = (seen - AIM) / (seen - dark).coerceAtLeast(0.05f)
                    // The steps beside it too: the shade runs straight from one to the next.
                    for (i in maxOf(0, k - 1)..minOf(STEPS - 1, k + 1)) need[i] = maxOf(need[i], a)
                }
            }
            if (most <= READS) return WordDepths(ink, null, most)
            // Towards the corner it lets go only slowly, so it never lies across the picture as a band.
            for (i in 1 until STEPS) need[i] = maxOf(need[i], need[i - 1] * 0.97f)
            val from = need.indexOfFirst { it > 0f }
            val soft = minOf(SOFT, from)
            for (i in 1..soft) { val t = 1f - i / (soft + 1f); need[from - i] = need[from] * t * t * (3f - 2f * t) }
            val made = WordDepths(ink, need, 0f)
            var left = 0f
            light.under(words) { x, y, grey ->
                val seen = fade.shows(x, y).let { grey * it + behind * (1f - it) }
                val a = made.at(fade.depth(x, y))
                left = maxOf(left, seen * (1f - a) + dark * a)
            }
            return WordDepths(ink, need, left)
        }
    }
}

/** The shade of one game's card, from its own picture ([LocalWordShade] hands it the picture's measurement). */
@Stable
internal class WordShade(first: CardFade) {
    /** Another look or another size of the card changes it under the same picture. */
    var fade by mutableStateOf(first)
    internal var art by mutableStateOf<ArtReport?>(null)
    /** Measured before: it is there with the first frame of the art. */
    internal var known = false
    /** Where the words rest on the card (0 to 1), whatever moves; in the rows the picture is measured in, so a line sliding in asks seldom. */
    var words by mutableStateOf(Rect.Zero)
        private set
    fun rest(at: Rect) { words = at.copy(top = floor(at.top * ArtLight.ROWS + 0.01f) / ArtLight.ROWS) }
    private val come = Animatable(0f)
    /** The art is drawn: until then the last game's shows through, which has its own. */
    var shown by mutableStateOf(false)
    private val made by derivedStateOf { art?.light?.takeIf { words.width > 0f && words.height > 0f }?.let { WordDepths.of(it, fade, words) } }

    /** The lightest grey under the words; null until it is measured. */
    val ground: Float? by derivedStateOf { made?.ground }

    suspend fun arrive(still: Boolean) {
        snapshotFlow { art?.light != null }.first { it }
        if (known || still) come.snapTo(1f) else come.animateTo(1f, Motion.timed(300))
    }

    /** Made once for a picture; then only [alpha] moves, read as it is drawn. */
    fun brush(size: Size): Brush? {
        val m = made ?: return null
        val d = m.depths ?: return null
        val n = d.size
        return if (!fade.wide) Brush.verticalGradient(*Array(n) { i -> (i + 0.5f) / n to m.ink.copy(alpha = d[i]) }, startY = 0f, endY = size.height)
        else Brush.radialGradient(
            *Array(n) { i -> (i + 0.5f) / n to m.ink.copy(alpha = d[n - 1 - i]) },
            center = Offset(if (fade.rtl) size.width else 0f, size.height), radius = maxOf(size.width * 0.82f, size.height * 1.2f) * CardFade.SHADE,
        )
    }

    fun alpha(): Float = if (!shown) 0f else if (known) 1f else come.value
}

/** Inside: the backdrop tells this card's words how light it is. */
internal val LocalWordShade = staticCompositionLocalOf<WordShade?> { null }

@Composable
internal fun rememberWordShade(key: Any, fade: CardFade): WordShade {
    val shade = remember(key) { WordShade(fade) }
    SideEffect { shade.fade = fade }
    val still = Motion.style == AnimationStyle.Off || io.github.zahakj.tandem.data.Store.settings.reduceMotion
    LaunchedEffect(shade) { shade.arrive(still) }
    return shade
}
