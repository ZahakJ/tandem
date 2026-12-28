package io.github.zahakj.tandem.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.Button
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.PlayFrom
import io.github.zahakj.tandem.data.PlayLengths
import io.github.zahakj.tandem.data.ShelvesBy
import io.github.zahakj.tandem.data.ToolChoice
import io.github.zahakj.tandem.data.ToolPlan
import io.github.zahakj.tandem.data.ToolPlans
import io.github.zahakj.tandem.data.ToolsState
import io.github.zahakj.tandem.data.ToolsStore

/*
 * Change layout: a tool's layouts and choices, tried on the tool itself. The panel ([ToolChangePanel]) is the same in
 * the tool (the other screen, or the end side of the only one) and on Make it yours' Tools tab; what it changes is
 * ToolsStore, a draft until X saves it.
 */

/** The panel's highlight and what its buttons do. Row 0 is the layouts, the choices follow; on Make it yours -1 is which tool. */
object ToolChange {
    /** The tool being changed from inside it; null while the panel is closed (Make it yours has [inTool] false). */
    var plan by mutableStateOf<ToolPlan?>(null)
        private set
    val inTool: Boolean get() = plan != null
    var row by mutableIntStateOf(0)
        private set

    /** B with changes not saved: the question is up, on answer [askAt] (Save, Don't Save, Keep Editing). */
    var asking by mutableStateOf(false)
        private set
    var askAt by mutableIntStateOf(0)
        private set

    fun show(p: ToolPlan) {
        row = 0; asking = false; askAt = 0
        ToolsStore.begin()
        plan = p
        Sounds.page()
    }

    /** Closes, changes not saved dropped: the tool itself is closing. */
    fun drop() {
        if (plan == null) return
        ToolsStore.discard()
        plan = null; asking = false
    }

    private fun relaid(p: ToolPlan, layoutToo: Boolean) {
        when (p) { ToolPlans.PlayNext -> PlayNextUi.relaid(layoutToo); ToolPlans.Trophies -> TrophiesUi.relaid(layoutToo); ToolPlans.Journal -> JournalUi.relaid(); ToolPlans.Stats -> StatsUi.relaid() }
    }

    /** The highlight on the layouts again. */
    internal fun rest() { row = 0 }

    /** The highlight by [dy] rows; false at an end. */
    fun moveRow(p: ToolPlan, dy: Int): Boolean {
        val to = row + dy
        if (to !in (if (inTool) 0 else -1)..p.lines.size) return false
        row = to
        Sounds.move()
        return true
    }

    /** The options of row [r]: layouts or a choice's values. */
    fun options(p: ToolPlan, r: Int): List<String> = if (r == 0) p.layouts else p.lines[r - 1].values
    fun chosen(p: ToolPlan, r: Int): String = ToolsStore.of(p).let { if (r == 0) it.layout(p) else it.value(p, p.lines[r - 1].id) }

    /** Puts option [id] of row [r] on, at once. */
    fun put(p: ToolPlan, r: Int, id: String) {
        row = r
        if (chosen(p, r) == id) return
        if (!inTool) Studio.toolChanging()
        ToolsStore.update(p) { if (r == 0) it.withLayout(p, id) else it.withValue(p, p.lines[r - 1].id, id) }
        relaid(p, r == 0)
        if (!inTool) Studio.noteRows()
        Sounds.toggle()
    }

    /** The option [by] along; [round]: past the last comes the first (A), else it stops there. */
    fun step(p: ToolPlan, by: Int, round: Boolean = false) {
        if (row < 0) { Studio.stepTool(by, round); return }
        val all = options(p, row)
        val to = all.indexOf(chosen(p, row)) + by
        put(p, row, all.getOrNull(if (round) Math.floorMod(to, all.size) else to) ?: return)
    }

    internal fun pad(dx: Int, dy: Int) {
        val p = plan ?: return
        if (asking) { (askAt + if (dx != 0) dx else dy).let { if (it in 0..2) { askAt = it; Sounds.move() } }; return }
        if (dy != 0) moveRow(p, dy) else step(p, dx)
    }

    internal fun a() {
        val p = plan ?: return
        if (asking) answer(askAt) else step(p, 1, round = true)
    }

    internal fun b() {
        when {
            asking -> answer(2)
            ToolsStore.dirty -> { asking = true; askAt = 0; Sounds.select() }
            else -> { ToolsStore.discard(); plan = null; Sounds.back() }
        }
    }

    /** 0 saves and closes, 1 drops the changes and closes, 2 goes on. */
    fun answer(i: Int) {
        val p = plan ?: return
        asking = false
        when (i) {
            0 -> { ToolsStore.save(); plan = null; Sounds.confirm(); Toasts.show(Tx.s(R.string.studio_saved)) }
            1 -> { ToolsStore.discard(); plan = null; relaid(p, true); Sounds.back() }
            else -> Sounds.back()
        }
    }

    private fun save() {
        if (!ToolsStore.dirty) { Sounds.error(); return }
        ToolsStore.save()
        ToolsStore.begin()
        Sounds.confirm()
        Toasts.show(Tx.s(R.string.studio_saved))
    }

    /** Y: everything as it was saved. */
    private fun putBack() {
        val p = plan ?: return
        if (!ToolsStore.dirty) { Sounds.error(); return }
        ToolsStore.putBack()
        relaid(p, true)
        Sounds.undo()
    }

    internal fun onButton(b: Button): Boolean {
        if (asking) return true
        when (b) {
            Button.X -> save()
            Button.Y -> putBack()
            Button.Start -> b()
            else -> Unit
        }
        return true
    }

    internal fun tapSave() = save()
    internal fun tapBack() = putBack()
}

/** The tools and their layouts in words. */
object ToolText {
    fun name(p: ToolPlan): String = Tx.s(when (p) { ToolPlans.Journal -> R.string.apps_journal_title; ToolPlans.Stats -> R.string.apps_stats_title; ToolPlans.Trophies -> R.string.apps_achievements_title; else -> R.string.playnext_title })
    fun icon(p: ToolPlan): TIcon = when (p) { ToolPlans.Journal -> TIcon.Journal; ToolPlans.Stats -> TIcon.Stats; ToolPlans.Trophies -> TIcon.Trophy; else -> TIcon.UpNext }
    /** The colour of its icon in the tool itself. */
    fun color(p: ToolPlan): Color = when (p) { ToolPlans.Journal -> Palette.Peach; ToolPlans.Stats -> Palette.Sky; ToolPlans.Trophies -> Palette.Butter; else -> Palette.Mint }

    fun row(p: ToolPlan, r: Int): String = if (r == 0) Tx.s(R.string.tools_layout) else Tx.s(
        when (p.lines[r - 1].id) {
            ToolPlans.LENGTHS -> R.string.tools_lengths
            ToolPlans.REASONS -> R.string.tools_reasons
            ToolPlans.WEEK -> R.string.tools_week
            ToolPlans.DAY_SHOWS -> R.string.tools_day_shows
            ToolPlans.NOTE_MARKS -> R.string.tools_note_marks
            ToolPlans.OPENS -> R.string.tools_opens
            ToolPlans.BEFORE -> R.string.tools_before
            ToolPlans.SHELVES_BY -> R.string.trophies_shelves_by
            ToolPlans.GOALS -> R.string.trophies_goals
            ToolPlans.SECRETS -> R.string.trophies_secrets
            else -> R.string.tools_from
        },
    )

    /** An option in the words of the menu: a layout's name, or a choice's value. */
    fun option(p: ToolPlan, r: Int, id: String): String = if (r == 0) layout(id) else when (p.lines[r - 1].id) {
        ToolPlans.LENGTHS -> Tx.s(if (id == PlayLengths.Short.id) R.string.tools_lengths_short else R.string.tools_lengths_evening)
        ToolPlans.OPENS -> StatsText.span(StatsLook.span(id))
        ToolPlans.WEEK -> if (id == ToolPlans.REGION) Tx.s(R.string.tools_week_region) else java.time.DayOfWeek.valueOf(id.uppercase(java.util.Locale.ROOT)).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, io.github.zahakj.tandem.Lang.locale).replaceFirstChar { it.titlecase(io.github.zahakj.tandem.Lang.locale) }
        ToolPlans.DAY_SHOWS -> Tx.s(if (id == ToolPlans.EVERY) R.string.tools_day_every else R.string.tools_day_main)
        ToolPlans.REASONS, ToolPlans.SECRETS, ToolPlans.NOTE_MARKS, ToolPlans.BEFORE -> Tx.s(if (id == ToolChoice.ON) R.string.tools_shown else R.string.tools_hidden)
        ToolPlans.GOALS -> Tx.s(if (id == ToolChoice.ON) R.string.common_on else R.string.common_off)
        ToolPlans.SHELVES_BY -> Tx.s(when (id) { ShelvesBy.Earned.id -> R.string.trophies_by_earned; ShelvesBy.Nearest.id -> R.string.trophies_by_nearest; else -> R.string.trophies_by_played })
        else -> Tx.s(when (id) { PlayFrom.Started.id -> R.string.tools_from_started; PlayFrom.Fresh.id -> R.string.tools_from_fresh; else -> R.string.tools_from_all })
    }

    /** What differs from [was], a line for each ("Play next: One at a time"). */
    fun changes(was: ToolsState): List<String> = ToolPlans.all.flatMap { p ->
        (0..p.lines.size).mapNotNull { r ->
            val old = was.of(p).let { if (r == 0) it.layout(p) else it.value(p, p.lines[r - 1].id) }
            ToolChange.chosen(p, r).takeIf { it != old }?.let { Tx.s(R.string.studio_change_line, if (r == 0) name(p) else row(p, r), option(p, r, it)) }
        }
    }

    fun layout(id: String): String = Tx.s(
        when (id) {
            ToolPlans.ONE -> R.string.tools_layout_one
            ToolPlans.LIST -> R.string.playnext_list
            ToolPlans.MONTH -> R.string.tools_layout_month
            ToolPlans.DAY -> R.string.tools_layout_day
            ToolPlans.PLAYED -> R.string.tools_layout_played
            ToolPlans.RANGE -> R.string.tools_layout_range
            ToolPlans.HILLS -> R.string.tools_layout_hills
            ToolPlans.HOURS -> R.string.tools_layout_hours
            ToolPlans.CABINET -> R.string.trophies_layout_cabinet
            ToolPlans.CLOSEST -> R.string.trophies_view_closest
            ToolPlans.LATEST -> R.string.trophies_layout_latest
            else -> R.string.tools_layout_windows
        },
    )
}

/**
 * The tool while its layout is changed. With two screens it has its own to itself, the panel on the other; with one it
 * is drawn whole and smaller on the start side, the panel beside it.
 */
@Composable
internal fun ToolStage(changing: Boolean, content: @Composable () -> Unit) {
    val beside = changing && ScreenRoles.alone
    val rtl = isRtl
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.NightDeep)) {
        val part = 1f - PANEL
        Box(
            Modifier.size(maxWidth, maxHeight).graphicsLayer {
                if (beside) {
                    val s = part * 0.94f
                    scaleX = s; scaleY = s
                    translationX = -size.width * PANEL / 2f * if (rtl) -1f else 1f
                    shape = RoundedCornerShape(20.dp); clip = true
                }
            },
        ) {
            content()
            // Nothing in it is pressed while the panel is up.
            if (beside) Box(Modifier.fillMaxSize().swallowTaps())
        }
        if (beside) ToolChangeDeck(Modifier.align(Alignment.CenterEnd).width(maxWidth * PANEL).fillMaxHeight())
    }
}

/** How much of the only screen the panel takes. */
private const val PANEL = 0.42f

/** The panel with its own foot: in the tool, on the other screen or the end side of the only one. */
@Composable
internal fun ToolChangeDeck(modifier: Modifier) {
    val plan = ToolChange.plan
    Column(modifier.background(Palette.NightDeep).swallowTaps().padding(horizontal = 14.dp, vertical = 12.dp).testTag("tool-change"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (plan == null) return@Column
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(24.dp).background(ToolText.color(plan).copy(alpha = 0.2f), RoundedCornerShape(7.dp)).padding(5.dp)) { TIconGlyph(ToolText.icon(plan), ToolText.color(plan)) }
            FitText(ToolText.name(plan), LocalTextStyle.current.copy(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold), Modifier.weight(1f), color = Palette.Text)
            DraftMark()
        }
        if (ToolChange.asking) Leave(Modifier.weight(1f).fillMaxWidth())
        else Box(Modifier.weight(1f).fillMaxWidth()) { ToolChangePanel(plan, Modifier.fillMaxSize()) }
        // With the screens swapped the tool itself is on the bottom one and names the buttons ([ToolChangeHints]).
        if (ScreenRoles.alone || !ScreenRoles.libraryOnBottom) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KeyHintBar { ToolChangeHints() } }
    }
}

/** What the buttons do in the change panel: on the bottom screen, or at the panel's foot on the only one. */
@Composable
internal fun RowScope.ToolChangeHints() {
    if (ToolChange.asking) {
        ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint)
        ButtonHint("B", Tx.s(R.string.studio_leave_stay), Palette.Lavender)
        return
    }
    val dirty = ToolsStore.dirty
    ButtonHint("◀▶", Tx.s(R.string.common_choose), Palette.Mint, tappable = false)
    ButtonHint("X", Tx.s(R.string.studio_hint_save), if (dirty) Palette.Sky else Palette.Muted, onClick = { ToolChange.tapSave() })
    if (dirty) ButtonHint("Y", Tx.s(R.string.tools_as_it_was), Palette.Butter, onClick = { ToolChange.tapBack() })
    ButtonHint("B", Tx.s(R.string.common_back), Palette.Lavender, onClick = { ToolChange.b() })
}

/** Leaving with changes not saved: the same question and answers as Make it yours. */
@Composable
private fun Leave(modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
    Text(Tx.s(R.string.studio_leave_title), color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 6.dp))
    listOf(R.string.studio_hint_save, R.string.studio_leave_discard, R.string.studio_leave_stay).forEachIndexed { i, s ->
        val on = i == ToolChange.askAt
        Box(
            Modifier.fillMaxWidth().height(44.dp * textRoom).clip(RoundedCornerShape(14.dp)).background(if (on) Palette.Accent else Palette.Card).swallowTaps { ToolChange.answer(i) }.padding(horizontal = 12.dp).testTag("tool-leave-$i"),
            contentAlignment = Alignment.Center,
        ) { FitText(Tx.s(s), LocalTextStyle.current.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold), color = if (on) Palette.OnAccent else Palette.Text) }
    }
}

/** [plan]'s layouts as small pictures, and its choices. [lit]: the highlight is in here (not on a tab over it). */
@Composable
internal fun ToolChangePanel(plan: ToolPlan, modifier: Modifier = Modifier, lit: Boolean = true) {
    val at = if (lit) ToolChange.row else -1
    val scroll = rememberScrollState()
    val places = remember(plan) { ChoicePlaces() }
    BoxWithConstraints(modifier) {
    // The pictures take what the choices leave, so all of it is in sight where that can be.
    val choice = (if (maxWidth < 420.dp) 86.dp else 54.dp) * textRoom
    val sketch = minOf((maxWidth - 20.dp) / 3 / 1.6f, (maxHeight - choice * plan.lines.size - 54.dp).coerceAtLeast(52.dp))
    val label = LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    val names = evenly(plan.layouts.map { ToolText.layout(it) }, label, 0.6f) { (maxWidth - 20.dp) / 3 }
    Column(Modifier.fillMaxSize().testTag("tool-change-list").fadingEdges(scroll, dpad = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(ToolText.row(plan, 0), color = Palette.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (id in plan.layouts) {
                val on = ToolChange.chosen(plan, 0) == id
                Column(Modifier.weight(1f).swallowTaps { ToolChange.put(plan, 0, id) }.testTag("tool-$id"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val shape = RoundedCornerShape(12.dp)
                    Box(Modifier.fillMaxWidth().height(sketch).clip(shape).background(Palette.Card).border(if (on && at == 0) 3.dp else 2.dp, if (on) chosenInk.copy(alpha = if (at == 0) 1f else 0.55f) else Color.Transparent, shape).padding(10.dp), contentAlignment = Alignment.Center) { Box(Modifier.aspectRatio(16f / 10f)) { LayoutSketch(id) } }
                    ShrinkText(ToolText.layout(id), names, maxLines = 1, minScale = 0.8f, color = if (on) Palette.Text else Palette.Muted)
                }
            }
        }
        for (r in 1..plan.lines.size) ChoiceLine(plan, r, r == at, places)
    }
    }
    // Up and Down bring the line into sight, whole; of one with no room for all of it, the value chosen.
    val value = if (at > 0) ToolChange.chosen(plan, at) else ""
    LaunchedEffect(at, value, scroll.maxValue, scroll.viewportSize) { if (at >= 0 && plan.lines.isNotEmpty()) scroll.animateScrollTo(places.scrollFor(at, value, plan.lines.size, scroll.viewportSize, scroll.maxValue)) }
}

/** Where the choices and their values stand in the panel's list, in px; written as they are placed. */
internal class ChoicePlaces {
    /** A line's top and height, by its row; and a value's, inside its line. */
    val lines = HashMap<Int, IntRange>()
    val values = HashMap<Pair<Int, String>, IntRange>()

    /** How far the list is scrolled for row [at] of [last] to stand whole in a [view] this high, its [value] where it can't. */
    fun scrollFor(at: Int, value: String, last: Int, view: Int, max: Int): Int {
        if (at == 0) return 0
        val line = lines[at] ?: return max * at / last
        val tall = line.last - line.first
        val chosen = values[at to value]
        if (tall > view && chosen != null) return (line.first + (chosen.first + chosen.last) / 2 - view / 2).coerceIn(0, max)
        return if (at == last) max else (line.first + tall / 2 - view / 2).coerceIn(0, max)
    }
}

/** [style] in the one size, down to [least] of it, in which each of [words] fits the [room] it has: words side by side are never of two sizes. */
@Composable
private fun evenly(words: List<String>, style: androidx.compose.ui.text.TextStyle, least: Float, room: (Int) -> Dp): androidx.compose.ui.text.TextStyle {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // A hair less than fits, so rounding never makes one of them smaller again.
    val rooms = words.indices.map(room)
    return androidx.compose.runtime.remember(words, rooms, style, least, density, measurer) {
        val by = words.indices.minOfOrNull { i -> with(density) { rooms[i].toPx() } * 0.985f / measurer.measure(words[i], style, softWrap = false, maxLines = 1).size.width.coerceAtLeast(1) } ?: 1f
        if (by >= 1f) style else style.copy(fontSize = style.fontSize * by.coerceAtLeast(least))
    }
}

/** A choice: its name, and every value in sight, the one chosen lit. Under its name where the panel is narrow. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChoiceLine(plan: ToolPlan, r: Int, lit: Boolean, places: ChoicePlaces) {
    val shape = RoundedCornerShape(14.dp)
    val line = remember { arrayOfNulls<LayoutCoordinates>(1) }
    BoxWithConstraints(Modifier.fillMaxWidth().onPlaced { line[0] = it; val y = it.positionInParent().y.toInt(); places.lines[r] = y..y + it.size.height }.clip(shape).background(Palette.Card).border(2.dp, if (lit) chosenInk else Color.Transparent, shape).padding(horizontal = 12.dp, vertical = 8.dp).testTag("tool-row-$r")) {
        val name: @Composable (Modifier) -> Unit = { m -> FitText(ToolText.row(plan, r), LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold), m, color = Palette.Text) }
        val under = maxWidth < 420.dp
        val ids = ToolChange.options(plan, r)
        val words = ids.map { ToolText.option(plan, r, it) }
        val plain = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
        val one: @Composable (Int, androidx.compose.ui.text.TextStyle, Modifier) -> Unit = { i, style, m ->
            val on = ids[i] == ToolChange.chosen(plan, r)
            Box(
                m.onPlaced { c -> line[0]?.takeIf { it.isAttached }?.let { val y = it.localPositionOf(c, Offset.Zero).y.toInt(); places.values[r to ids[i]] = y..y + c.size.height } }.height(28.dp * textRoom).clip(SmallShape).background(if (on) Palette.Accent else Palette.CardHigh).swallowTaps { ToolChange.put(plan, r, ids[i]) }.padding(horizontal = 11.dp).testTag("tool-row-$r-${ids[i]}"),
                contentAlignment = Alignment.Center,
            ) { FitText(words[i], style, color = if (on) Palette.OnAccent else Palette.Muted, minScale = 0.55f) }
        }
        if (under) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            name(Modifier.fillMaxWidth())
            // As many lines as they need: a word is never cut short.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { for (i in ids.indices) one(i, plain, Modifier) }
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            name(Modifier.weight(0.3f))
            Box(Modifier.weight(0.7f), contentAlignment = Alignment.CenterEnd) {
                val share = ((this@BoxWithConstraints.maxWidth - 12.dp) * 0.7f - 5.dp * (words.size - 1)) / words.sumOf { it.length + 5 }
                val style = evenly(words, plain, 0.55f) { share * (words[it].length + 5) - 22.dp }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End)) { for (i in ids.indices) one(i, style, Modifier.weight(words[i].length + 5f, fill = false)) }
            }
        }
    }
}

/** A layout as a small drawing in the look's own colours: what leads, and what stands with it. */
@Composable
internal fun LayoutSketch(id: String) {
    val art = listOf(Palette.Sky, Palette.Mint, Palette.Peach, Palette.Butter)
    val card = Palette.CardHigh
    val ink = Palette.Text
    val soft = Palette.Muted
    val ring = chosenInk
    Canvas(Modifier.fillMaxSize()) {
        mirroredInRtl {
            val w = size.width
            val h = size.height
            val u = w / 100f
            fun box(c: Color, x: Float, y: Float, bw: Float, bh: Float, r: Float = 3f) = drawRoundRect(c, Offset(x * u, y * h / 100f), Size(bw * u, bh * h / 100f), CornerRadius(r * u))
            when (id) {
                ToolPlans.WINDOWS -> for ((i, x) in listOf(0f, 29f, 74f).withIndex()) {
                    val bw = if (i == 1) 42f else 26f
                    if (i == 1) box(ring, x - 1.4f, -2f, bw + 2.8f, 104f, 5f)
                    box(card, x, 0f, bw, 100f, 4f)
                    box(art[i], x + 3f, 6f, bw - 6f, 54f)
                    box(ink, x + 3f, 68f, bw * 0.55f, 7f, 1.5f)
                    box(soft, x + 3f, 82f, bw * 0.75f, 5f, 1.2f)
                }
                ToolPlans.ONE -> {
                    box(art[0].copy(alpha = 0.35f), 0f, 0f, 100f, 100f, 4f)
                    box(art[0], 58f, 14f, 36f, 52f, 5f)
                    box(ink, 5f, 24f, 40f, 12f, 2f)
                    box(soft, 5f, 44f, 30f, 6f, 1.4f)
                    box(soft, 5f, 56f, 22f, 6f, 1.4f)
                    for (i in 0 until 4) box(card, 5f + i * 23f, 78f, 20f, 15f, 2.5f)
                }
                ToolPlans.MONTH -> {
                    box(ink, 0f, 8f, 20f, 9f, 1.8f)
                    box(soft, 0f, 24f, 14f, 6f, 1.3f)
                    for (i in 0 until 28) {
                        val x = 26f + i % 7 * 10.7f; val y = i / 7 * 25.5f
                        val c = "0110211.03301.2.0012.3......"[i]
                        if (i == 20) box(ring, x - 1.4f, y - 2f, 12f, 26.6f, 3f)
                        box(if (c == '.') card else art[c - '0'], x, y, 9.2f, 22.5f, 2f)
                    }
                }
                ToolPlans.DAY -> {
                    box(art[1].copy(alpha = 0.3f), 0f, 0f, 100f, 100f, 4f)
                    box(soft, 5f, 14f, 18f, 6f, 1.4f)
                    box(ink, 5f, 26f, 46f, 15f, 2.5f)
                    for (i in 0 until 3) {
                        val x = 5f + i * 31f
                        if (i > 0) box(ink.copy(alpha = 0.5f), x - 5f, 66f, 4f, 3f, 1f)
                        box(art[i], x, 54f, 25f, 27f, 3f)
                        box(ink, x, 87f, 16f, 5f, 1.2f)
                    }
                }
                ToolPlans.PLAYED -> for (i in 0 until 4) {
                    val x = i * 25.6f
                    if (i == 0) box(ring, -1.4f, -2f, 25.8f, 104f, 5f)
                    box(card, x, 0f, 23f, 100f, 4f)
                    box(ink, x + 2.5f, 6f, 11f, 6f, 1.3f)
                    box(art[i], x + 2.5f, 18f, 18f, 58f)
                    box(soft, x + 2.5f, 83f, 14f, 6f, 1.3f)
                }
                ToolPlans.RANGE -> {
                    for ((i, t) in listOf(82f, 46f, 100f, 62f).withIndex()) {
                        val cx = (19f + i * 20.6f) * u
                        val half = 17.5f * u
                        fun top(v: Float) = h * (1f - v / 100f)
                        val p = androidx.compose.ui.graphics.Path().apply { crag(cx, h, h - top(t), half, 0f, i + 1) }
                        drawPath(p, art[i])
                        clipPath(p) { drawRect(art[(i + 1) % 4], Offset(cx - half, h * (1f - t * 0.0045f)), Size(half * 2, h)) }
                    }
                }
                ToolPlans.HILLS -> for ((cx, t, c) in listOf(Triple(22f, 56f, 2), Triple(80f, 38f, 3), Triple(50f, 100f, 1))) {
                    val half = 25f
                    val p = androidx.compose.ui.graphics.Path().apply { moveTo((cx - half) * u, h); lineTo(cx * u, h * (1f - t / 100f)); lineTo((cx + half) * u, h); close() }
                    drawPath(p, art[c])
                    clipPath(p) { drawRect(Color.White, Offset((cx - half) * u, h * (1f - t / 100f)), Size(half * 2 * u, h * t * 0.0018f), alpha = 0.92f) }
                }
                ToolPlans.HOURS -> {
                    drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF5E86B8), Color(0xFFF0A070), Color(0xFF7A4A86), Color(0xFF1B1740))), Offset.Zero, size, CornerRadius(4f * u))
                    for ((x, y, t, c) in listOf(listOf(4f, 40f, 16f, 1f), listOf(24f, 56f, 22f, 0f), listOf(44f, 34f, 14f, 2f), listOf(44f, 62f, 10f, 1f), listOf(64f, 48f, 26f, 3f), listOf(83f, 70f, 14f, 1f))) box(art[c.toInt()], x, y, 13f, t, 2f)
                }
                ToolPlans.CABINET -> {
                    box(card, 0f, 0f, 100f, 52f, 4f)
                    box(art[1], 3f, 6f, 24f, 40f)
                    box(ink, 32f, 8f, 34f, 7f, 1.5f)
                    for (r in 0..1) for (i in 0 until 7) box(if (r == 0) art[3] else soft.copy(alpha = 0.5f), 32f + i * 9.4f, 22f + r * 14f, 7f, 10f, 2f)
                    for (r in 0..1) {
                        val y = 60f + r * 22f
                        box(art[if (r == 0) 0 else 2], 0f, y, 14f, 13f, 2f)
                        for (i in 0 until 9) box(if (i < 5 - r * 2) art[3] else soft.copy(alpha = 0.5f), 20f + i * 8.8f, y + 3f, 5.5f, 8f, 1.6f)
                        box(card, 0f, y + 15f, 100f, 3f, 1f)
                    }
                }
                ToolPlans.CLOSEST -> {
                    box(art[1].copy(alpha = 0.3f), 0f, 0f, 100f, 100f, 4f)
                    box(ring, 58f, 20f, 36f, 56f, 9f)
                    box(card, 61.5f, 25.5f, 29f, 45f, 6f)
                    box(art[3], 69f, 37f, 14f, 22f, 3f)
                    box(ink, 6f, 32f, 40f, 12f, 2f)
                    box(soft, 6f, 52f, 30f, 6f, 1.4f)
                    box(art[3], 6f, 66f, 36f, 5f, 1.4f)
                }
                ToolPlans.LATEST -> {
                    var x = 0f
                    for (i in 0 until 4) {
                        val bw = if (i == 0) 34f else 20f
                        if (i == 0) box(ring, -1.4f, -2f, bw + 2.8f, 104f, 5f)
                        box(card, x, 0f, bw, 100f, 4f)
                        box(soft, x + 3f, 7f, 10f, 6f, 1.3f)
                        val m = if (i == 0) 20f else 12f
                        box(if (i % 2 == 0) art[3] else art[2], x + (bw - m) / 2, 26f, m, m * 1.55f, m * 0.25f)
                        box(ink, x + 3f, 74f, bw - 6f, 6f, 1.3f)
                        box(soft, x + 3f, 86f, bw * 0.5f, 5f, 1.2f)
                        x += bw + 2.7f
                    }
                }
                else -> {
                    var x = 0f
                    for (i in 0 until 4) {
                        val bw = if (i == 0) 37f else 18f
                        if (i == 0) box(ring, -1.4f, -2f, bw + 2.8f, 104f, 5f)
                        box(card, x, 0f, bw, 100f, 4f)
                        box(art[i], x + 2.5f, 5f, bw - 5f, 66f)
                        box(ink, x + 2.5f, 79f, bw * 0.6f, 7f, 1.5f)
                        x += bw + 3f
                    }
                }
            }
        }
    }
}
