package io.github.zahakj.tandem.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zahakj.tandem.EmulatorApp
import io.github.zahakj.tandem.Fit
import io.github.zahakj.tandem.Platform
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx

/*
 * Which emulator plays what, as rows: a system, and beside it the emulator that Left and Right change. The first setup
 * asks with them (setup/SetupPanel.kt) and "Get emulators" is made of them (EmulatorsUi.kt).
 */

/** One row: systems that get the same emulator and have no other choice share it. */
internal class EmulatorChoice(val systems: List<Platform>, val options: List<EmulatorApp>)

/** The rows for the systems and what could play each, in their order. */
internal fun emulatorChoices(by: List<Pair<Platform, List<EmulatorApp>>>): List<EmulatorChoice> {
    val single = by.filter { it.second.size == 1 }.groupBy { it.second.single().id }
    return by.mapNotNull { (s, o) ->
        if (o.isEmpty()) null
        else if (o.size > 1) EmulatorChoice(listOf(s), o)
        else single.getValue(o.single().id).takeIf { it.first().first === s }?.let { g -> EmulatorChoice(g.map { it.first }, o) }
    }
}

/** What sets [a] apart, as its maker says it, and whether it may be too much for this handheld. No word on how fast or how well. */
internal fun emulatorWhy(a: EmulatorApp, fit: Fit): String {
    val why = when (a.id) {
        "peanuts" -> R.string.start_why_built
        "edenduo" -> R.string.start_why_companion
        "eden" -> R.string.start_why_switch
        "edenlegacy" -> R.string.start_why_older
        "retroarch" -> R.string.start_why_many
        "watermelon", "cemuplus" -> R.string.start_why_two
        "flycast" -> R.string.start_why_flycast
        "mame4droid" -> R.string.start_why_arcade
        "gamenative" -> R.string.getemu_why_pc_stores
        "droiddeck" -> R.string.getemu_why_pc_files
        else -> R.string.start_why_only
    }
    return listOfNotNull(Tx.s(why), if (fit == Fit.Good) null else Tx.s(R.string.start_slow)).joinToString(" ")
}

/** The row of [r], which gets [a] (null: none). [size] is its file's, [first] false where a row before it brings the same one; [most] names, then how many more. */
internal fun emulatorAnswer(r: EmulatorChoice, a: EmulatorApp?, fit: Fit, first: Boolean, size: String?, most: Int = Int.MAX_VALUE, ticked: Boolean? = null): Answer = Answer(
    if (r.systems.size == 1) r.systems[0].name else Tx.list(r.systems.take(most)) { it.shortName.ifBlank { it.name } } + if (r.systems.size > most) " " + iso("+${r.systems.size - most}") else "",
    a?.name ?: Tx.s(R.string.start_none), if (a == null) null else if (!first) Tx.s(R.string.start_included) else size,
    a?.let { emulatorWhy(it, fit) } ?: Tx.s(R.string.start_none_line), arrows = r.options.size > 1, quiet = a == null, ticked = ticked, icon = { side -> SystemsIcon(r.systems, side) },
)

/** Up to three systems' icons over each other, in the room of one, however many: the names of the rows stand under each other. */
@Composable
internal fun SystemsIcon(systems: List<Platform>, side: Dp) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    val n = minOf(3, systems.size)
    val each = side * (if (n > 1) 0.68f else 1f)
    Box(Modifier.size(side)) {
        systems.take(3).forEachIndexed { i, p -> val at = (side - each) * (if (n > 1) i / (n - 1f) else 0f); Box(Modifier.offset(at, at).size(each)) { SystemIcon(p, each) } }
    }
}

/** Large text on a small screen: what a row says besides its name goes under it. */
internal val rowNarrow: Boolean @Composable get() = oneNarrow && LocalDensity.current.fontScale > 1.15f

private val large: Float @Composable get() = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

/** A row's height on the page, also in large text. */
private val rowHigh: Dp @Composable get() = (if (rowNarrow) 50.dp else 49.dp) * large

/** The same with what is the matter under its name: two lines on a small screen. */
private val toldHigh: Dp @Composable get() = (if (oneNarrow) 86.dp else 66.dp) * large

/**
 * [all] as rows, only whole ones, each a little taller where that fills the room, and under them one line: [line] and how
 * many more there are. [fill]: the list takes all the room there is, so what follows stands at the foot. [told]: each has
 * room for a detail. [row] gets its place and the height of its words.
 */
@Composable
internal fun <T> ColumnScope.RowList(all: List<T>, fill: Boolean, told: Boolean = false, line: (@Composable () -> Unit)? = null, row: @Composable (T, Modifier, Dp) -> Unit) {
    val scroll = rememberScrollState()
    val edge = 5.dp
    val high = if (told) toldHigh else rowHigh
    val words = 40.dp * large
    BoxWithConstraints(Modifier.weight(1f, fill = fill)) {
        val fits = ((maxHeight - edge * 2 + AnswerGap) / (high + AnswerGap)).toInt().coerceAtLeast(1)
        val shown = minOf(fits, all.size).coerceAtLeast(1)
        val each = if (fill && all.size >= fits) ((maxHeight - edge * 2 + AnswerGap) / fits - AnswerGap).coerceIn(high, high * 1.2f) else high
        PaddedScrolling(edge) {
            Column(
                Modifier.heightIn(max = edge * 2 + each * shown + AnswerGap * (shown - 1))
                    // The highlight's glow has its room beside the rows.
                    .layout { m, c ->
                        val out = 8.dp.roundToPx()
                        val p = m.measure(c.copy(maxWidth = c.maxWidth + out * 2))
                        layout(p.width - out * 2, p.height) { p.place(-out, 0) }
                    }
                    .verticalScroll(scroll).padding(horizontal = 8.dp, vertical = edge),
                verticalArrangement = Arrangement.spacedBy(AnswerGap),
            ) { all.forEach { row(it, Modifier.fillMaxWidth().height(each), if (told) words else each) } }
        }
    }
    val more = scroll.maxValue in 1 until Int.MAX_VALUE
    val under = if (more) ((scroll.maxValue - scroll.value).toFloat() / (scroll.maxValue + scroll.viewportSize) * all.size + 0.4f).toInt() else 0
    if (line != null || more) Row(Modifier.fillMaxWidth().padding(top = 3.dp).heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { line?.invoke() }
        if (under > 0) Text(Tx.p(R.plurals.start_more_below, under), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
    }
}
