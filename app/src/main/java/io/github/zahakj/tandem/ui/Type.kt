package io.github.zahakj.tandem.ui

import androidx.annotation.FontRes
import androidx.annotation.StringRes
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.FontIds

/*
 * The type Tandem is set in (Look.font, chosen in the Studio's Type part). Nunito is Tandem's own, with five more
 * that come with it (scripts/fonts.py makes them: the same line height, about the same width), then families every
 * Android handheld carries. Letters a font lacks (Arabic, Japanese, Chinese) fall back glyph by glyph to Android's own, as with Nunito (Design.kt).
 */
class FontChoice(val id: String, @StringRes private val nameRes: Int, val family: FontFamily) {
    val name: String get() = Tx.s(nameRes)
}

object Fonts {
    private fun device(name: String) = DeviceFontFamilyName(name).let { n ->
        FontFamily(Font(n, FontWeight.Normal), Font(n, FontWeight.SemiBold), Font(n, FontWeight.Bold), Font(n, FontWeight.ExtraBold), Font(n, FontWeight.Black))
    }

    /** One that comes with Tandem, a variable font: [drawn] is the weight it has at each of the usual ones. */
    private fun ours(@FontRes file: Int, drawn: (Int) -> Int) = FontFamily(
        listOf(400, 600, 700, 800, 900).map { w -> Weighted(file, FontWeight(w), drawn(w)) },
    )

    /** The ones everybody with Tandem has ([io.github.zahakj.tandem.data.Ids.font]), Tandem's own first. */
    val all: List<FontChoice> = listOf(
        FontChoice(FontIds.TANDEM, R.string.studio_font_tandem, Nunito),
        FontChoice("bubble", R.string.studio_font_bubble, ours(R.font.font_bubble) { minOf(it, 800) }),
        FontChoice("story", R.string.studio_font_story, ours(R.font.font_story) { it }),
        FontChoice("racer", R.string.studio_font_racer, ours(R.font.font_racer) { it }),
        FontChoice("pixel", R.string.studio_font_pixel, /* Heavier, its dots run into each other. */ ours(R.font.font_pixel) { 450 + (it - 400) * 2 / 5 }),
        FontChoice("easy", R.string.studio_font_easy, ours(R.font.font_easy) { minOf(it, 700) }),
        FontChoice("clean", R.string.studio_font_clean, FontFamily.SansSerif),
        FontChoice("book", R.string.studio_font_book, FontFamily.Serif),
        FontChoice("terminal", R.string.studio_font_terminal, FontFamily.Monospace),
        FontChoice("narrow", R.string.studio_font_narrow, device("sans-serif-condensed")),
        FontChoice("hand", R.string.studio_font_hand, device("casual")),
    )

    private fun known(id: String?): FontChoice = FontIds.known(id).let { k -> all.firstOrNull { it.id == k } } ?: all.first()

    /** The family for [id]; Tandem's own for a name this Tandem doesn't know. */
    fun family(id: String?): FontFamily = known(id).family

    fun name(id: String?): String = known(id).name

    /** What the Font row offers over the theme's own [theme]: that first when it names one, then all. */
    fun options(theme: String?): List<Pair<String, String>> =
        (if (theme != null) listOf("" to Tx.s(R.string.look_theme_decides, name(theme))) else emptyList()) + all.map { it.id to it.name }

    /** The one of [options] that is on: [font] as the look has it. */
    fun picked(font: String?, theme: String?): String = when {
        font == null -> if (theme != null) "" else FontIds.TANDEM
        else -> known(font).id
    }
}
