package io.github.zahakj.tandem.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The deeper fade under a game card's words (WordShade.kt), on made-up art of every kind and every shape of the card. */
class WordShadeTest {
    private val w = 64
    private val h = 36
    private fun rgb(r: Int, g: Int, b: Int) = (0xff shl 24) or (r shl 16) or (g shl 8) or b
    private val arts: Map<String, (Int, Int) -> Int> = mapOf(
        "white" to { _, _ -> rgb(255, 255, 255) },
        "pale" to { x, y -> rgb(250, 232 - y / 3, 214 + x / 4) },
        "yellow" to { _, _ -> rgb(255, 236, 40) },
        "green" to { _, _ -> rgb(0, 255, 40) },
        "flames" to { x, y -> if ((x / 6 + y / 5) % 3 == 0) rgb(255, 250, 200) else if ((x / 6 + y / 5) % 3 == 1) rgb(255, 190, 30) else rgb(150, 30, 10) },
        "busy" to { x, y -> if ((x / 4 + y / 4) % 2 == 0) rgb(255, 255, 255) else rgb(10, 10, 20) },
        "one light patch" to { x, y -> if (x in 20..25 && y in 24..27) rgb(255, 255, 255) else rgb(16, 18, 30) },
        "middling" to { _, _ -> rgb(120, 124, 130) },
    )
    private val dark = Color(0xFF17141F)
    private val paper = Color(0xFFF2ECE4)
    private val cards = mapOf(
        "lower screen" to (CardFade(dark, false, 1.15f, false) to Rect(0.04f, 0.6f, 0.96f, 0.86f)),
        "lower screen, light theme" to (CardFade(paper, false, 1.15f, false) to Rect(0.04f, 0.6f, 0.96f, 0.86f)),
        "wide" to (CardFade(dark, true, 1.78f, false) to Rect(0.02f, 0.66f, 0.58f, 0.88f)),
        "wide, right to left" to (CardFade(dark, true, 1.78f, true) to Rect(0.42f, 0.66f, 0.98f, 0.88f)),
        "small" to (CardFade(dark, true, 1.33f, false) to Rect(0.03f, 0.58f, 0.61f, 0.86f)),
    )
    private fun light(px: (Int, Int) -> Int) = ArtLight.of(IntArray(w * h) { px(it % w, it / w) }, w, h)
    private fun white(ground: Color) = Contrast.ratio(Contrast.over(Color.White.copy(alpha = 0.9f), ground), ground)

    @Test fun everyWordReadsAndNothingChangesWhereItDid() {
        val wrong = ArrayList<String>()
        for ((name, px) in arts) for ((how, card) in cards) {
            val (fade, words) = card
            val d = WordDepths.of(light(px), fade, words)
            var before = 99f; var after = 99f
            light(px).under(words) { x, y, _ ->
                val seen = Contrast.over(Color(px((x * w).toInt(), (y * h).toInt())).copy(alpha = fade.shows(x, y)), fade.ground)
                before = minOf(before, white(seen))
                after = minOf(after, white(Contrast.over(d.ink.copy(alpha = d.at(fade.depth(x, y))), seen)))
            }
            println("card words: $name, $how: %.2f -> %.2f".format(before, after))
            if (after < 4.5f && before < 4.5f) wrong += "$name, $how: $after"
            if (before > 4.7f && d.depths != null) wrong += "$name, $how: read at $before and was shaded"
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun darkArtIsLeftAlone() {
        for ((fade, words) in cards.values.filter { it.first.ground == dark }) assertNull(WordDepths.of(light { x, y -> if ((x + y) % 7 == 0) rgb(70, 74, 90) else rgb(14, 16, 26) }, fade, words).depths)
    }

    /** No band and no edge: from nothing it only gets deeper towards the corner, a little at a time. */
    @Test fun itGoesOutSoftly() {
        for ((name, px) in arts) for ((how, card) in cards) {
            val d = WordDepths.of(light(px), card.first, card.second)
            if (d.depths == null) continue
            assertTrue("$name, $how starts at ${d.at(0f)}", d.at(0f) < 0.12f)
            for (i in 1..100) assertTrue("$name, $how jumps at $i", d.at(i / 100f) - d.at((i - 1) / 100f) in -0.02f..0.08f)
        }
    }
}
