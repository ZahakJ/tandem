package io.github.zahakj.tandem.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Selected
import io.github.zahakj.tandem.Selection
import io.github.zahakj.tandem.Tx

/*
 * Choices that show their options, the one kit every screen uses, so none is a blind ‹ value › stepper:
 *
 *  - a few short options: a segmented track ([SegmentTrack]), every option in sight and the one in use lit by a pill
 *    that slides to it. Left and Right move it and stop at the ends, A steps round, a tap picks;
 *  - many options or long names (a system, a language, a look): the value in a pill with a grid mark ([PickValue]),
 *    and A opens [ChoicePopup], a grid of option cards, each with its picture when it has one, the one in use ticked
 *    and highlighted when it opens. A picks, B closes; either way the highlight goes back to the row;
 *  - numbers: a slider ([ValueTrack]) with its track, fill, knob and value; Left and Right adjust it. A number the
 *    theme can decide shows a "Theme" stop at the low end, filled while the theme decides;
 *  - things switched on and off that have a picture or an icon (kinds of artwork, backup parts): tiles with a tick
 *    ([PictureToggle], [TickCard], [TickChip]), not rows of "On" and "Off".
 *
 * Settings rows (SettingRowCard) draw the same pieces as the other screens' rows, so a choice looks and behaves the
 * same wherever it is.
 */

/** One option of a choice: its [label], a line on what it means, and a picture ([art]) or an icon ([glyph]). */
class PickOption<T>(
    val value: T,
    val label: String,
    val detail: String? = null,
    val glyph: Glyph? = null,
    val art: (@Composable () -> Unit)? = null,
)

/** How tall a segmented track (and a [PickValue]) is. */
private val TrackHeight = 30.dp

/** Options that fit on a settings row as a segmented track: two to four, each short. */
internal fun fitsOnRow(options: List<Pair<String, String>>): Boolean =
    options.size in 2..4 && options.all { labelWidth(it.second) <= 13 } && options.sumOf { labelWidth(it.second) } <= 30

/** A label's width counted in Latin letters: a Japanese or Chinese character is about two of them wide. */
internal fun labelWidth(s: String): Int = s.sumOf { if (CjkBreaks.isCjk(it)) 2 else 1 }

/**
 * [labels] side by side in a track, the [selected] one lit by a block that slides to it. [onPick] makes each
 * option tappable; the D-pad is the row's (see [SegmentRow], SettingRowCard). Given a width, the options share it;
 * without one each gets the width of the longest (within what the row leaves), so the track sits at the end of a row.
 * With [art], each option is a small picture of itself instead of its name (a ring's thickness, a corner, a shape),
 * drawn in the ink it is given: dark on the lit pill, light on the track.
 */
@Composable
fun SegmentTrack(
    labels: List<String>, selected: Int, color: Color, modifier: Modifier = Modifier,
    art: (@Composable (i: Int, ink: Color) -> Unit)? = null,
    /** One that can't be had now stands there faint. */
    ready: (Int) -> Boolean = { true },
    onPick: ((Int) -> Unit)? = null,
) {
    if (labels.isEmpty()) return
    val n = labels.size
    val at by animateFloatAsState(selected.coerceIn(0, n - 1).toFloat(), Motion.focus(), label = "segment")
    // The tap handlers outlive a recomposition; they call the row's latest pick, not the one they were made with.
    val pick by rememberUpdatedState(onPick)
    val lit = selected in labels.indices
    // Where each option sits (px, from the start), as last laid out: the pill glides between them. Options share
    // the width evenly when that fits each one's name; otherwise each takes its own name's width, so the longest
    // ("PlayStation") keeps its size instead of shrinking.
    val starts = remember(n) { IntArray(n + 1) }
    Layout(
        content = {
            labels.forEachIndexed { i, label ->
                val ink by animateColorAsState(if (i == selected) Palette.OnAccent else Palette.Text.copy(alpha = if (ready(i)) 0.78f else 0.3f), Motion.fade(160), label = "segment-ink")
                Box(
                    Modifier.fillMaxHeight()
                        .then(if (onPick != null) Modifier.clip(ButtonShape).clickable(remember { MutableInteractionSource() }, null) { pick?.invoke(i) } else Modifier)
                        .padding(horizontal = if (art != null) 7.dp else 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (art != null) art(i, ink)
                    else ShrinkToFit { Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1) }
                }
            }
        },
        // The pill is drawn, so its glide doesn't recompose the labels.
        modifier = modifier.height(TrackHeight).clip(BarShape).background(color.copy(alpha = 0.1f)).padding(3.dp)
            .drawBehind {
                if (!lit || starts[n] == 0) return@drawBehind
                val i = at.toInt().coerceIn(0, n - 1)
                val f = at - i
                val j = (i + 1).coerceAtMost(n - 1)
                val x = starts[i] + (starts[j] - starts[i]) * f
                val w = (starts[i + 1] - starts[i]) + ((starts[j + 1] - starts[j]) - (starts[i + 1] - starts[i])) * f
                // Options run from the start side, so in right to left the first is on the right and the pill with it.
                mirroredInRtl { drawRoundRect(color, Offset(x, 0f), Size(w, size.height), CornerRadius(AnswerCorner.toPx())) }
            },
    ) { measurables, constraints ->
        // Asked how wide it would like to be, nobody says how tall it may get.
        val h = if (constraints.hasBoundedHeight) constraints.maxHeight else TrackHeight.roundToPx()
        val naturals = measurables.map { it.maxIntrinsicWidth(h) }
        val natural = naturals.max()
        val room = if (constraints.hasBoundedWidth) constraints.maxWidth else natural * n
        val widths: List<Int> = when {
            natural * n <= room -> List(n) { if (constraints.hasFixedWidth) room / n else natural.coerceAtLeast(constraints.minWidth / n) }
            // Even shares would squeeze the longest name: each its own width, the spare room shared out.
            naturals.sum() <= room -> { val spare = (room - naturals.sum()) / n; naturals.map { it + spare } }
            // Not room for every name whole: the room left beside their padding is shared out by length, so all shrink alike.
            else -> {
                val pad = ((if (art != null) 7.dp else 10.dp) * 2).roundToPx()
                val sum = naturals.sumOf { (it - pad).coerceAtLeast(1) }
                val words = (room - pad * n).coerceAtLeast(0)
                naturals.map { pad + ((it - pad).coerceAtLeast(1).toLong() * words / sum).toInt() }
            }
        }
        val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i], h)) }
        var x = 0
        for (i in 0 until n) { starts[i] = x; x += widths[i] }
        starts[n] = x
        layout(x, h) { placeables.forEachIndexed { i, p -> p.placeRelative(starts[i], 0) } }
    }
}

/** Where a step goes in the choices of a [SegmentRow]. */
internal object Segments {
    /** From [at] one step [by] (-1 or 1), on past those not [ready]; with none that way the nearest one, which says why it can't be had. */
    fun beside(at: Int, by: Int, n: Int, ready: (Int) -> Boolean): Int {
        if (at + by !in 0 until n) return at
        return generateSequence(at + by) { it + by }.takeWhile { it in 0 until n }.firstOrNull(ready) ?: (at + by)
    }

    /** The next one after [at] that is [ready], going round; with none, just the next. */
    fun round(at: Int, n: Int, ready: (Int) -> Boolean): Int = (1 until n).map { (at + it).mod(n) }.firstOrNull(ready) ?: (at + 1).mod(n)
}

/**
 * A row for a choice with a few short options: its [label] (and a line, [detail]) beside a [SegmentTrack] of
 * [labels]. One stop for the D-pad: Left and Right move the choice and stop at the ends, A steps round to the next.
 * [trackWidth] is how wide the track is; null puts it under the label, across the whole row (a narrow column).
 */
@Composable
fun SegmentRow(
    label: String, detail: String?, labels: List<String>, selected: Int, color: Color, modifier: Modifier,
    glyph: Glyph? = null, trackWidth: Dp? = 300.dp, onFocus: () -> Unit = {},
    /** Whether one can be chosen now: the D-pad and A go on past those that can't. */
    ready: (Int) -> Boolean = { true }, onPick: (Int) -> Unit,
) {
    val n = labels.size
    FocusCard(
        modifier.fillMaxWidth().sideSteps { by ->
            val next = Segments.beside(selected, by, n, ready)
            if (next != selected) onPick(next)
        },
        glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onFocus = onFocus,
        onClick = { if (n > 0) onPick(Segments.round(selected, n, ready)) },
    ) {
        Column(Modifier.fillMaxWidth().padding(start = if (glyph != null) rowIconInset else 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)) {
            // No label: the track alone, across the row.
            if (label.isNotEmpty() || glyph != null) Row(verticalAlignment = Alignment.CenterVertically) {
                if (glyph != null) {
                    GlyphChip(glyph, color, size = 32.dp, round = true)
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (trackWidth != null) {
                    Spacer(Modifier.width(10.dp))
                    SegmentTrack(labels, selected, color, Modifier.width(trackWidth), ready = ready, onPick = onPick)
                }
            }
            if (trackWidth == null) {
                if (label.isNotEmpty() || glyph != null) Spacer(Modifier.height(6.dp))
                SegmentTrack(labels, selected, color, Modifier.fillMaxWidth(), ready = ready, onPick = onPick)
            }
        }
    }
}

/** A row with a switch: its [label], a line on it ([detail]), and the switch, which A flips. */
@Composable
fun SwitchCard(label: String, detail: String?, on: Boolean, color: Color, modifier: Modifier, glyph: Glyph? = null, onFocus: () -> Unit = {}, onClick: () -> Unit) {
    FocusCard(modifier.fillMaxWidth(), glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onFocus = onFocus, onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(start = if (glyph != null) rowIconInset else 14.dp, end = 12.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (glyph != null) {
                GlyphChip(glyph, color, size = 32.dp, round = true)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = linesOf(2), overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            Toggle(on, color)
        }
    }
}

/** The chosen value of a choice that opens a [ChoicePopup]: the value in a pill, with the grid mark that says so. */
@Composable
fun PickValue(value: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        // The value as plain words (not a pill), with the grid mark.
        modifier.heightIn(min = TrackHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShrinkText(value, MaterialTheme.typography.labelLarge, Modifier.weight(1f, fill = false), color = Palette.Muted, maxLines = 2, textAlign = TextAlign.End)
        Spacer(Modifier.width(SettingsGrid.MarkGap))
        // The mark for "opens a grid of options", where a stepper had its arrows.
        GlyphIcon(Glyph.Grid, color.copy(alpha = 0.8f), Modifier.size(SettingsGrid.Mark))
    }
}

/**
 * A row for a choice with many options: its [label], a line ([detail]), and the chosen [value] with the choice's
 * picture ([art]) when it has one. A opens the options ([ChoicePopup]).
 */
@Composable
fun PickRow(
    label: String, detail: String?, value: String, color: Color, modifier: Modifier,
    glyph: Glyph? = null, art: (@Composable () -> Unit)? = null, acts: Boolean = false, onFocus: () -> Unit = {}, onClick: () -> Unit,
) {
    FocusCard(modifier.fillMaxWidth(), glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onFocus = onFocus, onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(start = if (glyph != null || art != null) rowIconInset else 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                art != null -> Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) { art() }
                glyph != null -> GlyphChip(glyph, color, size = 32.dp, round = true)
            }
            if (glyph != null || art != null) Spacer(Modifier.width(10.dp))
            // The name keeps its side of the row: a long value (a system's whole name) takes two lines on its own side.
            Column(Modifier.weight(1f).testTag("pick-label")) {
                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            // A row that does something ([acts]) says how much in a word or two and leaves the rest to its name.
            if (acts) Text(value, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.titleSmall, color = Palette.Muted, maxLines = 1)
            else PickValue(value, color, Modifier.weight(1.2f, fill = false))
        }
    }
}

/**
 * A number as a slider: a track filled up to [fraction] (0..1) with a knob there, which glides when the number
 * changes (drawn, so a step doesn't recompose the row). [value] shows the number after it; [start] and [end] name
 * the ends, under it. [themed] adds a "Theme" stop in front for a number the theme can decide, filled (and the track
 * greyed) while it does; null for numbers without one. [trackWidth] fixes the track's width; null lets it fill.
 */
@Composable
fun ValueTrack(
    fraction: Float, color: Color, modifier: Modifier = Modifier, start: String? = null, end: String? = null,
    value: String? = null, themed: Boolean? = null, focused: Boolean = false, trackWidth: Dp? = null,
) {
    val at = animateFloatAsState(fraction.coerceIn(0f, 1f), Motion.focus(), label = "track")
    val fill = if (themed == true) Palette.Muted.copy(alpha = 0.7f) else color
    val knobInk = Palette.OnAccent
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (themed != null) {
            Box(
                Modifier.clip(MarkShape)
                    .then(if (themed) Modifier.background(color) else Modifier.border(1.dp, Palette.Muted.copy(alpha = 0.5f), MarkShape))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) { Text(Tx.s(R.string.settings_slider_theme), style = MaterialTheme.typography.labelMedium, color = if (themed) Palette.OnAccent else Palette.Muted, maxLines = 1) }
            Spacer(Modifier.width(8.dp))
        }
        Column(if (trackWidth != null) Modifier.weight(1f, fill = false).width(trackWidth) else Modifier.weight(1f)) {
            // Drawn from the start side: in right to left the fill grows leftwards (Left on the D-pad adds).
            Canvas(Modifier.fillMaxWidth().height(20.dp).mirroredInRtl()) {
                val h = 6.dp.toPx()
                val r = 8.dp.toPx()
                val span = size.width - 2 * r
                val y = size.height / 2
                drawRoundRect(fill.copy(alpha = 0.2f), Offset(r, y - h / 2), Size(span, h), CornerRadius(h / 2))
                val x = r + span * at.value
                drawRoundRect(fill, Offset(r, y - h / 2), Size((x - r).coerceAtLeast(h), h), CornerRadius(h / 2))
                if (focused) drawCircle(fill.copy(alpha = 0.25f), r * 1.6f, Offset(x, y))
                drawCircle(fill, r, Offset(x, y))
                drawCircle(knobInk.copy(alpha = 0.9f), r * 0.45f, Offset(x, y))
            }
            if (start != null || end != null) {
                Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Text(start.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
                    Text(end.orEmpty(), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1)
                }
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            // One width for every number that fits it, ranged to the end, so the tracks above each other line up.
            Text(value, Modifier.widthIn(min = 56.dp), style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** How a [ChoicePopup] or [PictureToggle] says "this one": a filled round check. */
@Composable
fun TickBadge(on: Boolean, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val fill by animateColorAsState(if (on) color else Palette.Muted.copy(alpha = 0.22f), Motion.fade(160), label = "check")
    Box(modifier.size(size).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
        if (on) Text("✓", style = MaterialTheme.typography.labelMedium, color = Palette.OnAccent, maxLines = 1)
    }
}

/** The narrowest a [ChoicePopup] gets: its title, what is chosen now and both hints side by side. */
private val MinPicker = 460.dp

/** The focus key of the extra card at the end of a [ChoicePopup]. */
private const val EXTRA_KEY = "extra"

/**
 * The options of a choice as a grid of cards in a popup: each with its picture or icon, its name and a line on it;
 * the one in use ticked and tinted, and highlighted when the popup opens. A picks and closes, B closes; [onClose]
 * hands the highlight back to the row that opened it (bump [Nav.focusTick]). [extra] is one more card at the end
 * that does something else (Custom colour…). [onFocus] hears the option highlighted (null for the extra card).
 *
 * Cards with pictures are sized so every row of them fits the popup whole when it can; when there are too many
 * the grid scrolls, keeping the highlighted card in view.
 */
@Composable
fun <T> ChoicePopup(
    open: Boolean, title: String, subtitle: String?, choices: List<PickOption<T>>, selected: T?, color: Color, route: String,
    onClose: () -> Unit, glyph: Glyph? = null, extra: Pair<String, () -> Unit>? = null,
    /** The option whose picture R2 adjusts now, and what that opens: its card says so. */
    adjust: Pair<T?, () -> Unit>? = null,
    onFocus: ((PickOption<T>?) -> Unit)? = null, onPick: (T) -> Unit,
) {
    val shown = rememberLatest(if (open) choices else null)
    PanelGuard(open)
    // Shoulder buttons, Start and the rest stay with the popup, not the screen under it.
    InterceptButtons(open) { true }
    OverlayPanel(open, onClose = onClose) {
        val list = shown ?: return@OverlayPanel
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val keys = list.indices.map { "c:$it" } + listOfNotNull(EXTRA_KEY.takeIf { extra != null })
            // The option in use holds the highlight each time the popup opens.
            remember(open) {
                if (open) {
                    FocusMemory.forget(route)
                    val at = list.indexOfFirst { it.value == selected }
                    if (at >= 0) FocusMemory.remember(route, "c:$at")
                }
            }
            val target = rememberFocusTarget(route, keys)
            val pictures = list.any { it.art != null }
            val details = list.any { it.detail != null }
            val count = keys.size
            val columns = when {
                count <= 4 -> count
                pictures || maxWidth < 700.dp -> 4
                else -> 5
            }.coerceAtLeast(1)
            // The cards' width, and the popup's: never so narrow that the title and Back have no room (one or two options).
            val cards = (columns * (if (pictures) 196 else 176)).dp
            val width = maxOf(cards, MinPicker).coerceAtMost(maxWidth)
            val now = list.firstOrNull { it.value == selected }?.label
            PanelSurface(Modifier.width(width).heightIn(max = maxHeight), buttons = { AskHints() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    glyph?.let { GlyphChip(it, color, 40.dp); Spacer(Modifier.width(12.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (now != null) Text(Tx.s(R.string.settings_picker_now, now), style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (!ScreenRoles.alone) {
                        Spacer(Modifier.width(12.dp))
                        ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
                        Spacer(Modifier.width(12.dp))
                        ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender)
                    }
                }
                Spacer(Modifier.height(6.dp))
                // The space left under the title, so picture cards can be sized to fit it.
                BoxWithConstraints(Modifier.weight(1f, fill = false).widthIn(max = cards).align(Alignment.CenterHorizontally)) {
                    val gap = 14.dp
                    val rows = (count + columns - 1) / columns
                    // Two lines of name over two of detail, also where Android's text is set larger.
                    val tileH = if (!pictures) (if (details) 78.dp else 56.dp) * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f) else {
                        val band = if (details) 50.dp else 34.dp
                        val cardW = (maxWidth - FocusRoomSide * 2 - gap * (columns - 1)) / columns
                        val ideal = cardW / 1.6f + band + 6.dp
                        val fit = (maxHeight - FocusRoom * 2 - gap * (rows - 1)) / rows
                        // Never so small the picture stops reading; past that the grid scrolls instead.
                        minOf(ideal, fit).coerceAtLeast(band + 64.dp)
                    }
                    // Room for the tick only in a menu that has one, and one size of letters for all the names.
                    val tick = if (list.any { it.value == selected }) TileTick else 0.dp
                    // An icon takes its room from its own tile's name only: most often that is the one with the plus.
                    val room = (maxWidth - FocusRoomSide * 2 - gap * (columns - 1)) / columns - rowIconInset - TileEnd
                    val names = if (pictures) TileNames(1f, emptySet()) else tileNames(
                        list.map { it.label to room - tick - (if (it.glyph != null) TileIcon + TileIconGap else 0.dp) } + listOfNotNull(extra?.let { it.first to room - TileIcon - TileIconGap }),
                        MaterialTheme.typography.titleSmall,
                    )
                    val grid = rememberLazyGridState()
                    KeepInView(grid, keys.indexOf(target))
                    LazyVerticalGrid(
                        GridCells.Fixed(columns), Modifier.fadingEdges(grid), state = grid,
                        contentPadding = PaddingValues(horizontal = FocusRoomSide, vertical = FocusRoom),
                        horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        itemsIndexed(list, key = { i, _ -> "c:$i" }) { i, c ->
                            ChoiceTile(
                                c.label, c.detail, c.glyph, c.art, c.value == selected, color, pictures,
                                Modifier.height(tileH).takesFocus(route, "c:$i", target == "c:$i"),
                                adjust = adjust?.takeIf { it.first == c.value }?.second, onFocus = { onFocus?.invoke(c) }, names = names, tick = tick,
                            ) { onPick(c.value); Sounds.toggle(); onClose() }
                        }
                        if (extra != null) item(key = EXTRA_KEY) {
                            ChoiceTile(
                                extra.first, null, Glyph.Plus.takeIf { !pictures }, if (pictures) ({ ExtraArt(color) }) else null, false, color, pictures,
                                Modifier.height(tileH).takesFocus(route, EXTRA_KEY, target == EXTRA_KEY),
                                onFocus = { onFocus?.invoke(null) }, names = names, tick = 0.dp,
                            ) { onClose(); extra.second() }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One option in a [ChoicePopup]. In a popup with [pictures], the picture fills the top of the card and the name sits
 * under it; otherwise the icon sits beside the name. The one in use ([on]) is tinted deeper, its name in the colour,
 * with a tick in the corner. It keeps its size under the highlight, which stands clear of the tiles beside it.
 */
@Composable
private fun ChoiceTile(
    label: String, detail: String?, glyph: Glyph?, art: (@Composable () -> Unit)?, on: Boolean, color: Color, pictures: Boolean,
    modifier: Modifier, adjust: (() -> Unit)? = null, onFocus: () -> Unit, names: TileNames, tick: Dp, onClick: () -> Unit,
) {
    // It grows little, so the highlighted card stays clear of the ones beside it.
    FocusCard(modifier.fillMaxWidth(), glow = color, shape = RoundedCornerShape(16.dp), onFocus = onFocus, growth = 6.dp, onClick = onClick) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(color.copy(alpha = if (on) 0.3f else 0.1f), color.copy(alpha = if (on) 0.1f else 0.03f)))),
        ) {
            val ink = if (on) color else Palette.Text
            if (pictures) {
                Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(11.dp)).background(Palette.NightDeep.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            art != null -> art()
                            glyph != null -> GlyphChip(glyph, color, size = 40.dp, round = true)
                        }
                        if (adjust != null) AdjustChip(Modifier.align(Alignment.BottomCenter), adjust)
                    }
                    Spacer(Modifier.height(4.dp))
                    ShrinkToFit(Modifier.fillMaxWidth()) { Text(label, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, textAlign = TextAlign.Center) }
                    if (detail != null) ShrinkToFit(Modifier.fillMaxWidth()) { Text(detail, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, textAlign = TextAlign.Center) }
                }
            } else {
                Row(Modifier.fillMaxSize().padding(start = rowIconInset, end = TileEnd), verticalAlignment = Alignment.CenterVertically) {
                    if (glyph != null) {
                        GlyphChip(glyph, color, size = TileIcon, round = true)
                        Spacer(Modifier.width(TileIconGap))
                    }
                    Column(Modifier.weight(1f)) {
                        val name = MaterialTheme.typography.titleSmall
                        Text(label, Modifier.testTag("choice-name"), style = name.scaled(names.by), color = ink, maxLines = if (label in names.long) 1 else 2, softWrap = label !in names.long, overflow = TextOverflow.Ellipsis)
                        if (detail != null) Text(detail, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(tick))
                }
            }
            if (on) TickBadge(true, color, Modifier.align(Alignment.TopEnd).padding(if (pictures) 12.dp else 6.dp), size = 20.dp)
        }
    }
}

/** The picture on an extra card (Custom colour…): a plus on the choice's colour. */
@Composable
private fun ExtraArt(color: Color) {
    Box(Modifier.fillMaxSize().background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Text("+", style = MaterialTheme.typography.displaySmall, color = color)
    }
}

/**
 * The popup a settings choice row with many options opens (A on the row): a [ChoicePopup] of the row's options, each
 * card with the row's miniature of it when it has one. The row keeps its place in [FocusMemory], and [close] hands
 * the highlight back to it.
 */
object ChoicePicker {
    internal const val ROUTE = "choicepicker"

    var row by mutableStateOf<SettingRow?>(null)
        private set

    fun open(r: SettingRow) {
        if (r.options.isNullOrEmpty()) return
        row = r
    }

    fun close() { row = null; Nav.focusTick++ }
}

/** Place once in the app root, over the screens. */
@Composable
fun ChoicePickerOverlay() {
    // The row was picked up with its words: they don't outlive a change of language.
    val spoken = io.github.zahakj.tandem.Lang.revision.intValue
    val opened = remember { intArrayOf(spoken) }
    androidx.compose.runtime.LaunchedEffect(spoken) { if (opened[0] != spoken) { opened[0] = spoken; if (ChoicePicker.row != null) ChoicePicker.close() } }
    val open = ChoicePicker.row
    val r = rememberLatest(open) ?: return
    // The option highlighted, for R2 (Adjust) on a wallpaper that is a picture.
    var at by remember(r) { mutableStateOf(r.selected) }
    val adjusts = remember(r, at, open != null) { at?.takeIf { open != null }?.let { r.adjust?.invoke(it) } }
    ArtFraming.Offer(adjusts?.file) { adjusts?.open?.invoke() }
    val look = r.optionLook
    val choices = remember(r) {
        r.options.orEmpty().map { (id, label) -> PickOption(id, label, detail = r.optionDetails?.get(id), art = look?.let { l -> { l(id) } }) }
    }
    ChoicePopup(
        open != null, r.label, null, choices, r.selected, r.color, ChoicePicker.ROUTE,
        onClose = { ChoicePicker.close() }, glyph = r.icon, extra = r.pickerExtra, adjust = adjusts?.let { a -> at to a.open },
        onFocus = { c ->
            at = c?.value
            Selection.current = if (c != null) Selected.Setting(r.label, c.label, r.help, r.color, Tx.s(R.string.common_choose))
            else Selected.Setting(r.label, r.pickerExtra?.first.orEmpty(), r.help, r.color, Tx.s(R.string.settings_a_open))
        },
    ) { id -> if (id != r.selected || r.pickAgain) r.pick?.invoke(id) }
}
/**
 * Something switched on and off that has a picture, as a tile: the picture ([art], or [glyph] on a chip), its
 * name, a line on it, and a check. Off, the tile fades back and loses its tint.
 */
@Composable
fun PictureToggle(
    label: String, detail: String?, on: Boolean, color: Color, modifier: Modifier,
    glyph: Glyph? = null, art: (@Composable () -> Unit)? = null, onFocus: () -> Unit = {}, onClick: () -> Unit,
) {
    FocusCard(modifier, glow = color, shape = RoundedCornerShape(16.dp), onFocus = onFocus, onClick = onClick) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(color.copy(alpha = if (on) 0.24f else 0.06f), color.copy(alpha = if (on) 0.06f else 0.02f))))
                .padding(8.dp),
        ) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)).background(Palette.NightDeep.copy(alpha = 0.35f))
                        .graphicsLayer { alpha = if (on) 1f else 0.45f },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        art != null -> art()
                        glyph != null -> GlyphChip(glyph, if (on) color else Palette.Muted, size = 40.dp, round = true)
                    }
                }
                TickBadge(on, color, Modifier.align(Alignment.TopEnd).padding(5.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (on) Palette.Text else Palette.Text.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Something switched on and off with an icon and a line about it, as a card for a grid of two or three across: the
 * icon, its name over two lines on it, and a tick. Off, it fades back.
 */
@Composable
fun TickCard(label: String, detail: String?, on: Boolean, glyph: Glyph, color: Color, modifier: Modifier, lines: Int = 2, onFocus: () -> Unit = {}, onClick: () -> Unit) {
    FocusCard(modifier, glow = color, shape = RoundedCornerShape(16.dp), lifts = false, onFocus = onFocus, onClick = onClick) {
        Row(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(color.copy(alpha = if (on) 0.22f else 0.06f), color.copy(alpha = if (on) 0.06f else 0.02f))))
                .padding(start = rowIconInset, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphChip(glyph, if (on) color else Palette.Muted, size = if (oneNarrow) 30.dp else 38.dp, round = true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).graphicsLayer { alpha = if (on) 1f else 0.7f }) {
                Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, maxLines = lines, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            TickBadge(on, color)
        }
    }
}

/** A compact on/off chip with a check, for short words without pictures (kinds of details). */
@Composable
fun TickChip(label: String, on: Boolean, color: Color, modifier: Modifier, note: String? = null, onFocus: () -> Unit = {}, onClick: () -> Unit) {
    FocusCard(modifier.height(40.dp), glow = color, shape = ButtonShape, lifts = false, onFocus = onFocus, onClick = onClick) {
        Row(
            Modifier.fillMaxSize().background(color.copy(alpha = if (on) 0.2f else 0.06f)).padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TickBadge(on, color, size = 26.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.Text else Palette.Text.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = Palette.Peach, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** What stands beside a name on its tile: the icon before it, and the room for the tick and the edge after it. */
private val TileIcon = 30.dp
private val TileIconGap = 8.dp
private val TileTick = 24.dp
private val TileEnd = 10.dp

/**
 * The largest size, of the whole one, at which every name stands whole in two lines of its own room, with no word broken
 * inside. Tandem's own words are kept short enough (MenuTilesShot has the fullest menus); a folder's name may not fit,
 * and is then one line with its end left off: the others don't shrink for it.
 */
@Composable
private fun tileNames(names: List<Pair<String, Dp>>, style: androidx.compose.ui.text.TextStyle): TileNames {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(0)
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(names, style, density, measurer) {
        fun fits(name: String, room: Dp, by: Float): Boolean {
            val st = style.scaled(by)
            val px = with(density) { room.roundToPx() }.coerceAtLeast(1)
            // Chinese and Japanese break anywhere, as they should.
            val words = name.split(' ', '\u200B').filter { w -> w.isNotEmpty() && w.all { it.code < 0x2E80 } }
            return words.all { measurer.measure(it, st, maxLines = 1, softWrap = false).size.width <= px } &&
                !measurer.measure(name, st, maxLines = 2, constraints = Constraints(maxWidth = px)).hasVisualOverflow
        }
        val (sized, long) = names.partition { (name, room) -> fits(name, room, LeastLetters) }
        val by = generateSequence(1f) { it - 0.05f }.takeWhile { it > LeastLetters }.firstOrNull { by -> sized.all { (name, room) -> fits(name, room, by) } } ?: LeastLetters
        TileNames(by, long.mapTo(HashSet()) { it.first })
    }
}

/** How large a menu's names are, of their whole size, and the ones too [long] for their tile at any size. */
private class TileNames(val by: Float, val long: Set<String>)

private const val LeastLetters = 0.72f

/** Letters and the space between them alike: that space alone, left as it was, made a word too wide again. */
private fun androidx.compose.ui.text.TextStyle.scaled(by: Float): androidx.compose.ui.text.TextStyle =
    if (by == 1f) this else copy(fontSize = fontSize * by, letterSpacing = if (letterSpacing.isSpecified) letterSpacing * by else letterSpacing)
