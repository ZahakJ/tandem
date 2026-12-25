package io.github.zahakj.tandem.ui

import androidx.annotation.StringRes
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/*
 * The type Tandem is set in (Look.font, chosen in the Studio's Type part). Tandem's own is Nunito; the others are
 * families every Android handheld carries, so nothing is bundled and none can be missing: a family a device lacks
 * draws in its default face. Arabic, Japanese and Chinese fall back glyph by glyph, as with Nunito (Design.kt).
 */
class FontChoice(val id: String, @StringRes private val nameRes: Int, val family: FontFamily) {
    val name: String get() = Tx.s(nameRes)
}

object Fonts {
    private fun device(name: String) = DeviceFontFamilyName(name).let { n ->
        FontFamily(Font(n, FontWeight.Normal), Font(n, FontWeight.SemiBold), Font(n, FontWeight.Bold), Font(n, FontWeight.ExtraBold), Font(n, FontWeight.Black))
    }

    /** Tandem's own first (its id is the empty one: Look.font is null). */
    val all: List<FontChoice> = listOf(
        FontChoice("", R.string.studio_font_tandem, Nunito),
        FontChoice("clean", R.string.studio_font_clean, FontFamily.SansSerif),
        FontChoice("book", R.string.studio_font_book, FontFamily.Serif),
        FontChoice("terminal", R.string.studio_font_terminal, FontFamily.Monospace),
        FontChoice("narrow", R.string.studio_font_narrow, device("sans-serif-condensed")),
        FontChoice("hand", R.string.studio_font_hand, device("casual")),
    )

    /** The family for [id]; Tandem's own for null or an id this Tandem doesn't know. */
    fun family(id: String?): FontFamily = all.firstOrNull { it.id == id.orEmpty() }?.family ?: Nunito
}
