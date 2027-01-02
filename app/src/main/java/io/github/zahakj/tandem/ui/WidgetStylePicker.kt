package io.github.zahakj.tandem.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.GridSpan
import io.github.zahakj.tandem.data.Widget
import io.github.zahakj.tandem.data.WidgetPlace
import io.github.zahakj.tandem.data.WidgetSize

/*
 * Choosing a widget's style: every style as the widget itself, drawn live with its own settings, side by side. The one
 * place for it is the widget's options (WidgetMenu), for the row, the bottom screen and the grid alike; the two
 * galleries show the same pictures while a widget is being added, where L2 and R2 go through them.
 */

/** [w] as it stands on its screen, shrunk to fit [box]. */
@Composable
internal fun WidgetPicture(w: Widget, area: WidgetArea, box: DpSize) {
    if (w.place != WidgetPlace.Grid) return ScaledPreview(w, w.size, area, box)
    val span = GridWidgets.spanFor(w.size)
    val wd = 86.dp * span.w + 10.dp * (span.w - 1)
    val hd = 86.dp * span.h + 10.dp * (span.h - 1)
    val scale = minOf(box.width / wd, box.height / hd, 1.5f)
    Box(Modifier.size(box), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(wd, hd).graphicsLayer { scaleX = scale; scaleY = scale }) { WidgetView(w, w.size, Modifier.fillMaxSize(), interactive = false, grid = true) }
    }
}

/** The styles of [w] under their name, the one it has marked; A puts the lit one on at once. [lit]: the one the highlight is on, null as it leaves them. */
@Composable
internal fun StyleRow(w: Widget, kind: WidgetKind, area: WidgetArea, routeKey: String, lit: (WidgetStyle?) -> Unit = {}) {
    val now = WidgetStyles.of(w, kind)
    val scroll = rememberScrollState()
    Column {
        Text(Tx.s(R.string.widgets_opt_style), Modifier.padding(start = 14.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth().onFocusChanged { if (!it.hasFocus) lit(null) }.fadingEdges(scroll, horizontal = true).focusRow().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (style in kind.styles) {
                val on = style === now
                FocusCard(
                    Modifier.size(122.dp, 112.dp).remembersFocus(routeKey, "style:${style.id}", on).semantics { selected = on },
                    glow = kind.accent, shape = RoundedCornerShape(16.dp), onFocus = { lit(style) }, onClick = { WidgetStyles.choose(w.id, style) },
                ) { StyleCard(w, kind, style, area, on, DpSize(106.dp, 74.dp)) }
            }
        }
    }
}

/** One style: the widget in it, and its name; the chosen one has a tick and the colour of its kind. */
@Composable
private fun StyleCard(w: Widget, kind: WidgetKind, style: WidgetStyle, area: WidgetArea, on: Boolean, box: DpSize) {
    val accent = Palette.readable(kind.accent)
    Column(Modifier.fillMaxSize().background(if (on) kind.accent.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 8.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        WidgetPicture(remember(w, style) { WidgetStyles.wear(w, kind, style) }, area, box)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (on) Text("✓", style = MaterialTheme.typography.labelMedium, color = accent)
            Box(Modifier.weight(1f, fill = false)) { ShrinkText(style.name, MaterialTheme.typography.labelMedium, maxLines = 1, minScale = 0.75f, color = if (on) accent else Palette.Text, textAlign = TextAlign.Center) }
        }
    }
}

/** What a ready colour is called, for a screen reader: its dot has no word. */
private fun colorName(c: String): String = Tx.s(
    when (c) {
        WidgetStyles.THEME -> R.string.widgets_color_theme
        "text" -> R.string.widgets_color_text
        "mint" -> R.string.look_swatch_mint
        "sky" -> R.string.look_swatch_sky
        "lavender" -> R.string.look_swatch_lavender
        "peach" -> R.string.look_swatch_peach
        "butter" -> R.string.look_swatch_butter
        else -> R.string.widgets_color_any
    },
)

/** The widget's colour: the theme's, the ready ones, or any (ColourPicker). All in sight, on a second line where one is too short: nothing to scroll for. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ColorRow(w: Widget, kind: WidgetKind, area: WidgetArea, routeKey: String) {
    val now = w.options[WidgetStyles.COLOR] ?: WidgetStyles.THEME
    val own = now !in WidgetStyles.ready
    val set = { v: String -> if (v == WidgetStyles.THEME) Widgets.dropOption(w.id, WidgetStyles.COLOR) else Widgets.setOption(w.id, WidgetStyles.COLOR, v) }
    Column {
        Text(Tx.s(R.string.widgets_opt_color), Modifier.padding(start = 14.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall)
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().focusRow().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in WidgetStyles.ready + "any") {
                val on = if (c == "any") own else now == c
                val color = if (c == "any") (if (own) parseColor(now) else null) else WidgetStyles.color(w.copy(options = mapOf(WidgetStyles.COLOR to c))) ?: kind.accent
                val title = Tx.s(R.string.widgets_opt_color)
                val said = colorName(c)
                FocusCard(
                    Modifier.height(40.dp).then(if (c == WidgetStyles.THEME) Modifier else Modifier.width(34.dp)).remembersFocus(routeKey, "color:$c", false).semantics { selected = on; contentDescription = said },
                    glow = kind.accent, shape = RoundedCornerShape(14.dp), lifts = false,
                    onClick = {
                        if (c != "any") { set(c); Sounds.toggle() }
                        else ColourPicker.open(title, WidgetStyles.color(w) ?: kind.accent, { p -> WidgetPicture(w.copy(options = w.options + (WidgetStyles.COLOR to hexOf(p))), area, DpSize(200.dp, 150.dp)) }) { k -> set(hexOf(k)) }
                    },
                ) {
                    Row((if (c == WidgetStyles.THEME) Modifier.fillMaxHeight().padding(horizontal = 8.dp) else Modifier.fillMaxSize()), Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                        Box(Modifier.size(24.dp).then(if (on) Modifier.border(2.dp, Palette.Text, CircleShape).padding(4.dp) else Modifier), contentAlignment = Alignment.Center) {
                            if (color != null) Box(Modifier.fillMaxSize().clip(CircleShape).background(color)) else AnyColourMark(Modifier.fillMaxSize())
                        }
                        if (c == WidgetStyles.THEME) Text(said, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun hexOf(c: androidx.compose.ui.graphics.Color): String = "#%06X".format(java.util.Locale.ROOT, (c.red * 255 + 0.5f).toInt().shl(16) or (c.green * 255 + 0.5f).toInt().shl(8) or (c.blue * 255 + 0.5f).toInt())

/** What is being added, by kind: the style picked for it in a gallery. Forgotten when the gallery goes. */
internal class StylePicks {
    private val picks = androidx.compose.runtime.mutableStateMapOf<String, String>()
    fun of(k: WidgetKind): WidgetStyle? = k.styles.firstOrNull { it.id == picks[k.id] } ?: k.styles.firstOrNull()
    fun set(k: WidgetKind, s: WidgetStyle) { picks[k.id] = s.id }
    /** [d] styles on, round the ends; false when [k] has only the one. */
    fun step(k: WidgetKind, d: Int): Boolean {
        if (k.styles.size < 2) return false
        set(k, k.styles[(k.styles.indexOf(of(k)) + d).mod(k.styles.size)])
        return true
    }
    /** The size a new widget of [k] starts at: its usual one, or the first its style is made for. */
    fun size(k: WidgetKind): WidgetSize = of(k)?.sizes?.let { s -> k.defaultSize.takeIf { it in s } ?: k.sizes.firstOrNull { it in s } } ?: k.defaultSize
    /** The settings a new widget of [k] starts with. */
    fun options(k: WidgetKind): Map<String, String> = of(k)?.let { WidgetStyles.wear(Widget("", k.id), k, it).options }.orEmpty()
}

/** The styles of the widget being added as small pictures between L2 and R2; a tap picks one too. */
@Composable
internal fun StyleStrip(kind: WidgetKind, span: GridSpan, picks: StylePicks, modifier: Modifier = Modifier) {
    if (kind.styles.size < 2) return
    val now = picks.of(kind)
    val scroll = rememberScrollState()
    val cell: Dp = 50.dp
    val step = with(LocalDensity.current) { (cell + 8.dp).roundToPx() }
    LaunchedEffect(kind, now) { scroll.animateScrollTo(((kind.styles.indexOf(now) - 1) * step).coerceAtLeast(0)) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ButtonHint("L2", "", Palette.Muted)
            Row(Modifier.weight(1f, fill = false).fadingEdges(scroll, horizontal = true).horizontalScroll(scroll), Arrangement.spacedBy(8.dp)) {
                for (s in kind.styles) {
                    val shape = RoundedCornerShape(11.dp)
                    Box(
                        Modifier.size(cell).clip(shape).background(Palette.Text.copy(alpha = 0.06f)).then(if (s === now) Modifier.border(2.dp, Palette.readable(kind.accent), shape) else Modifier)
                            .tapOnly { picks.set(kind, s); Sounds.select() }.semantics { selected = s === now; contentDescription = s.name },
                        contentAlignment = Alignment.Center,
                    ) { WidgetPicture(remember(kind, s, span) { WidgetStyles.wear(Widget("style-${kind.id}", kind.id, GridWidgets.sizeFor(span).let { z -> s.sizes?.let { o -> z.takeIf { it in o } ?: kind.sizes.first { it in o } } ?: z }, WidgetPlace.Grid), kind, s) }, WidgetArea.Top, DpSize(cell - 8.dp, cell - 8.dp)) }
                }
            }
            ButtonHint("R2", "", Palette.Muted)
        }
        Spacer(Modifier.height(4.dp))
        Text(now?.name.orEmpty(), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A finger's tap, and no stop for the controller. */
private fun Modifier.tapOnly(onTap: () -> Unit): Modifier = pointerInput(onTap) { detectTapGestures { onTap() } }
