package io.github.zahakj.tandem.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetSize
import kotlin.math.min

/*
 * The styles of the widgets. Every kind that comes in more than one names them here, the one it always had first: a
 * widget with no style chosen, or one this Tandem doesn't know (from a newer backup), draws as that. What a style is
 * made of is one family: the card's own round corners, strokes from a share of the tile, the app's own type, the
 * theme's inks made readable, and words that shrink before they are cut.
 */

/**
 * One way a widget looks. [words]: it has words that can be left out. [tint]: it is drawn in a colour that can be chosen.
 * [sizes]: the sizes it is made for, when not all of its kind's.
 */
class WidgetStyle(val id: String, @StringRes private val nameRes: Int, val words: Boolean = false, val tint: Boolean = true, val sizes: List<WidgetSize>? = null) {
    val name: String get() = Tx.s(nameRes)
}

internal object WidgetStyles {
    /** A widget's own settings every kind with styles shares. */
    const val WORDS = "words"
    const val CARD = "card"
    const val COLOR = "color"
    /** [COLOR] when it is the theme's. */
    const val THEME = "theme"

    /** The style [w] draws in: the chosen one, or its kind's first when there is none or it is unknown here. */
    fun of(w: Widget, kind: WidgetKind? = Widgets.kind(w)): WidgetStyle? {
        val styles = kind?.styles ?: return null
        val chosen = w.options[kind.styleKey]
        return styles.firstOrNull { it.id == chosen } ?: styles.firstOrNull()
    }

    /** [w] in [style]. The first style is no setting at all, so a widget put back is exactly what it was. */
    fun wear(w: Widget, kind: WidgetKind, style: WidgetStyle): Widget =
        w.copy(options = if (style === kind.styles.first()) w.options - kind.styleKey else w.options + (kind.styleKey to style.id))

    /** The sizes offered for [w]: those its style is made for, and always the one it has. */
    fun sizes(w: Widget, kind: WidgetKind): List<WidgetSize> = of(w, kind)?.sizes?.let { s -> kind.sizes.filter { it in s || it == w.size } } ?: kind.sizes

    /** Sets [style] on the placed widget [id] at once; the message puts the widget back as it was. */
    fun choose(id: String, style: WidgetStyle) {
        val before = Widgets.byId(id) ?: return
        val kind = Widgets.kind(before) ?: return
        if (of(before, kind) === style) return
        io.github.zahakj.tandem.data.WidgetStore.updateWidget(id) { wear(it, kind, style) }
        Sounds.toggle()
        Undo.offer(Tx.s(R.string.widgets_style_set, style.name)) {
            // Only the style goes back: a size or a colour picked since stays.
            io.github.zahakj.tandem.data.WidgetStore.updateWidget(id) { w ->
                w.copy(options = before.options[kind.styleKey]?.let { w.options + (kind.styleKey to it) } ?: (w.options - kind.styleKey))
            }
        }
    }

    /** The options every kind in [styles] shares, each only where it changes something. */
    fun shared(styles: List<WidgetStyle>): List<WidgetOption> = listOf(
        toggleOption(WORDS, R.string.widgets_opt_words, true).only { of(it)?.words == true },
        toggleOption(CARD, R.string.widgets_opt_card, true),
    ).filter { it.key != WORDS || styles.any { s -> s.words } }

    /** The colour chosen for [w], or null for the theme's. */
    fun color(w: Widget): Color? = w.options[COLOR]?.takeIf { it != THEME }?.let { c ->
        when (c) {
            "mint" -> Palette.Mint; "sky" -> Palette.Sky; "lavender" -> Palette.Lavender; "peach" -> Palette.Peach; "butter" -> Palette.Butter
            "text" -> Palette.Text
            else -> parseColor(c)
        }
    }

    /** The ready colours: the theme's choice for the widget first, then the theme's own accents and its plain ink. */
    val ready = listOf(THEME, "text", "mint", "sky", "lavender", "peach", "butter")
}

/** The widget's own colour, or [theme], made to read on the theme's ground. */
@Composable
internal fun WidgetScope.tint(theme: Color = kind.accent): Color {
    val c = WidgetStyles.color(widget) ?: theme
    val card = Palette.Card
    val ink = Palette.Text
    // With no card it stands on the picture: as light as that is there, its scrim counted in.
    // A light look measures no ground; its pale scrim leaves a dark picture about this light.
    val grey = if (carded) null else LocalArtGround.current?.let { it() ?: if (Themes.live.dark) null else 0.68f }
    return remember(c, card, ink, grey) { Contrast.readable(c, grey?.let { Color(it, it, it) } ?: Contrast.over(card, Palette.NightDeep.copy(alpha = 1f)), ink, Contrast.LARGE) }
}

/** The quieter ink of its marks and second lines: on a picture, where the theme's muted one is lost, the ink itself. */
@Composable
internal fun WidgetScope.quiet(): Color = if (carded) Palette.Muted else Palette.Text.copy(alpha = 0.85f)

/** What fills a widget drawn with no card: straight on the picture, on a soft ground only as deep as its words need. */
@Composable
internal fun BoxScope.OnThePicture(content: @Composable BoxScope.() -> Unit) {
    val spot = rememberArtSpot(every = true)
    Box(Modifier.fillMaxSize().artScrim(spot, ArtScrim.Soft)) { ProvideArtNeed(spot) { content() } }
}

/** [text] trimmed to its line: no room over or under it that isn't the letters' own. */
internal fun TextStyle.tight(size: TextUnit): TextStyle = copy(
    fontSize = size, lineHeight = 1.0.em, platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/**
 * One line of [text] as large as [w] by [h] holds it, up to [most]: it grows as well as shrinks. Its size comes from
 * [model] when given (the widest it can become), so a changing number doesn't change the size of its digits.
 */
@Composable
internal fun BigLine(text: String, w: Dp, h: Dp, color: Color, weight: FontWeight = FontWeight.Black, modifier: Modifier = Modifier, most: Dp = Dp.Infinity, model: String = text, alignment: Alignment = Alignment.Center, /** Only as high as its letters, so what stands under it stays near. */ hug: Boolean = false) {
    val d = LocalDensity.current
    val base = LocalTextStyle.current.merge(androidx.compose.material3.MaterialTheme.typography.displaySmall).copy(fontWeight = weight, letterSpacing = 0.sp)
    val measurer = rememberTextMeasurer()
    val size = remember(model, w, h, most, base, d) {
        val at = with(d) { 100f.toSp() }
        val wide = measurer.measure(model, base.tight(at), maxLines = 1, softWrap = false).size.width.coerceAtLeast(1)
        // The line is as high as its type; the letters take about three quarters of it.
        val px = with(d) { min(min(w.toPx() * 98f / wide, h.toPx() * 1.22f), if (most == Dp.Infinity) Float.MAX_VALUE else most.toPx()) }
        with(d) { px.coerceAtLeast(1f).toSp() }
    }
    // Arabic letters reach further under their line.
    val deep = text.any { it in '\u0600'..'\u06FF' }
    Box(if (hug) modifier.height(minOf(h * (if (deep) 1.45f else 1.25f), with(d) { size.toDp() } * (if (deep) 1.36f else 0.94f))) else modifier, contentAlignment = alignment) {
        // A line is higher than its letters: laid out whole and centered, whatever room it is given.
        Text(text, Modifier.wrapContentSize(alignment, unbounded = true), style = base.tight(size), color = color, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
    }
}
