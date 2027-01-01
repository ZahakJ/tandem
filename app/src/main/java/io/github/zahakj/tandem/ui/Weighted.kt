package io.github.zahakj.tandem.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * The variable font [file] at [weight], drawn at [drawn] on its own scale. Not Compose's Font(): that sets every
 * weight through one Paint, and Android's Paint passes over a weight it had already, though the font is another. The
 * second of two fonts at one weight then stayed as thin as its file starts.
 */
internal data class Weighted(@FontRes val file: Int, override val weight: FontWeight, val drawn: Int = weight.weight) :
    AndroidFont(FontLoadingStrategy.Blocking, WeightLoader, FontVariation.Settings()) {
    override val style: FontStyle get() = FontStyle.Normal
}

private object WeightLoader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? = (font as? Weighted)?.let { f ->
        Paint().apply { typeface = context.resources.getFont(f.file); fontVariationSettings = "'wght' ${f.drawn}" }.typeface
    }
    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? = loadBlocking(context, font)
}
