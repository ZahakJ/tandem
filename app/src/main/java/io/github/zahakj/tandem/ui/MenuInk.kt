package io.github.zahakj.tandem.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import io.github.zahakj.tandem.data.OverGame

/**
 * The menu's colors over a game (MenuLooks.kt): a ground that runs from [top] to [low], and the one raised key the
 * highlight is, with a darker [lip] under it. [sky] and [hill] draw a place for a game without art.
 */
class MenuInk(
    val top: Color, val low: Color, val ink: Color, val quiet: Color, val key: Color, val lip: Color, val onKey: Color,
    val line: Color, val sky: Color, val hill: Color, val light: Boolean,
) {
    /** For what the plain look and the achievements draw with. */
    val play: PlayInk get() = PlayInk(low, lerp(low, ink, 0.12f), ink, quiet, key, onKey)

    companion object {
        fun of(tone: PlayInk.Tone, colors: String): MenuInk = when (colors) {
            OverGame.THEME -> theme()
            OverGame.DARK -> dark(tone)
            OverGame.LIGHT -> light(tone)
            else -> game(tone)
        }

        private fun hsv(h: Float, s: Float, v: Float) = Color.hsv(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))

        /**
         * A game's hue as a deep ground has it. Yellow and orange go olive and mud when they are only made darker, so they deepen
         * as paint does: orange to chestnut and ember, yellow to amber, and what is nearer green to green.
         */
        private val Deep = listOf(0f to 0f, 15f to 11f, 30f to 17f, 45f to 22f, 60f to 28f, 68f to 33f, 71.9f to 34f, 72f to 96f, 80f to 100f, 95f to 112f, 120f to 125f, 140f to 140f, 360f to 360f)
        internal fun deep(hue: Float): Float {
            val h = ((hue % 360f) + 360f) % 360f
            val n = Deep.indexOfLast { it.first <= h }.coerceAtMost(Deep.size - 2)
            val (a, x) = Deep[n]; val (b, y) = Deep[n + 1]
            return x + (y - x) * (h - a) / (b - a)
        }

        private fun game(t: PlayInk.Tone): MenuInk {
            val s = t.strength.coerceIn(0f, 1f)
            val h = t.hue
            val d = deep(h)
            // How warm it is: warm grounds want more color and light to look rich, and a shade that goes redder, not greener.
            val w = ((d.let { if (it > 180f) it - 360f else it } + 20f) / 30f).coerceIn(0f, 1f) * ((60f - d.let { if (it > 180f) it - 360f else it }) / 20f).coerceIn(0f, 1f)
            val shade = d + 14f - 22f * w
            val ink = Color(0xFFFFFAF2)
            val rich = 0.14f + 0.5f * s + 0.32f * w
            val low = hsv(shade, 0.16f + 0.52f * s + 0.28f * w, 0.19f + 0.05f * w)
            return MenuInk(
                hsv(d, rich, 0.33f + 0.12f * w * rich.coerceAtMost(1f)), low, ink, lerp(ink, low, 0.2f),
                hsv(h + 6f, 0.03f + 0.13f * s, 1f), hsv(d + 6f, 0.1f + 0.36f * s + 0.1f * w, 0.72f + 0.06f * w), hsv(shade, 0.3f + 0.4f * s, 0.2f),
                Color.White.copy(alpha = 0.24f), hsv(h, 0.1f + 0.4f * s, 0.8f), hsv(d + 24f - 20f * w, 0.14f + 0.44f * s + 0.1f * w, 0.52f + 0.08f * w), false,
            )
        }

        private fun dark(t: PlayInk.Tone): MenuInk {
            val s = t.strength.coerceIn(0f, 1f)
            val ink = Color(0xFFF7F5FA)
            val low = hsv(t.hue, 0.22f, 0.065f)
            return MenuInk(
                hsv(t.hue, 0.2f, 0.12f), low, ink, lerp(ink, low, 0.26f),
                hsv(t.hue, 0.1f + 0.34f * s, 0.95f), hsv(t.hue, 0.16f + 0.44f * s, 0.6f), hsv(t.hue, 0.6f, 0.11f),
                Color.White.copy(alpha = 0.16f), hsv(t.hue, 0.3f, 0.3f), hsv(t.hue, 0.3f, 0.19f), false,
            )
        }

        private fun light(t: PlayInk.Tone): MenuInk {
            val s = t.strength.coerceIn(0f, 1f)
            val ink = hsv(t.hue + 10f, 0.4f + 0.3f * s, 0.2f)
            val low = hsv(t.hue, 0.03f + 0.1f * s, 0.95f)
            return MenuInk(
                hsv(t.hue, 0.01f + 0.04f * s, 1f), low, ink, lerp(ink, low, 0.2f),
                hsv(t.hue, 0.2f + 0.42f * s, 0.42f), hsv(t.hue, 0.26f + 0.46f * s, 0.24f), Color(0xFFFFFCF6),
                Color.White, hsv(t.hue, 0.08f + 0.3f * s, 0.94f), hsv(t.hue + 20f, 0.1f + 0.36f * s, 0.78f), true,
            )
        }

        /** The player's own Tandem. */
        private fun theme(): MenuInk {
            val t = Themes.live
            val ground = t.background.copy(alpha = 1f)
            val accent = Palette.readable(Palette.highlightFor(Palette.Mint)).compositeOver(ground)
            val top = lerp(ground, accent, 0.14f)
            val low = t.backgroundDeep.compositeOver(ground)
            return MenuInk(
                top, low, t.text, lerp(t.text, low, 0.2f), accent, lerp(accent, Color.Black, 0.34f),
                if (contrast(accent, t.onAccent) >= 4.5f) t.onAccent else if (accent.luminance() > 0.18f) Color(0xFF17131F) else Color.White,
                Color.White.copy(alpha = if (t.dark) 0.18f else 0.9f), lerp(ground, accent, 0.5f), lerp(ground, accent, 0.28f), !t.dark,
            )
        }

        internal fun contrast(a: Color, b: Color): Float {
            val x = a.luminance(); val y = b.luminance()
            return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
        }
    }
}
