package io.github.zahakj.tandem.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zahakj.tandem.R
import io.github.zahakj.tandem.Tx
import io.github.zahakj.tandem.data.Store

/*
 * The Studio's deck (Studio.kt): what the other screen shows while the home is being dressed. Its tabs along the top,
 * then the tab's pictures: a part's board of knobs (each tile a picture of what the knob is set to), the options of
 * the knob held as a strip of pictures, the looks and themes to try on, the setups; the buttons along the bottom.
 *
 * Nothing here takes the focus: the Studio's own state says which tile is lit, so the D-pad moving is one tile
 * changing its ring, and holding it glides. Every tile can be tapped.
 */

private val TileShape = RoundedCornerShape(18.dp)
private val PictureShape = RoundedCornerShape(12.dp)

/**
 * A tile's ring while the D-pad is on it: the accent round it, and a little growth. The animation is read only where
 * the layer is scaled and where the ring is drawn, so a tile gaining or losing the D-pad is not composed again on
 * every frame of it (its picture with it), only drawn.
 */
@Composable
private fun Modifier.deckFocus(focused: Boolean, color: Color = Palette.Accent): Modifier {
    val f = animateFloatAsState(if (focused) 1f else 0f, Motion.focus(), label = "deck-focus")
    val density = androidx.compose.ui.platform.LocalDensity.current
    val wide = with(density) { 3.dp.toPx() }
    val round = with(density) { 18.dp.toPx() }
    val ring = remember(wide) { androidx.compose.ui.graphics.drawscope.Stroke(wide) }
    return graphicsLayer { val s = 1f + 0.035f * f.value; scaleX = s; scaleY = s }
        .drawWithContent {
            drawContent()
            val a = f.value
            if (a > 0.01f) drawRoundRect(
                color, Offset(wide / 2f, wide / 2f), Size(size.width - wide, size.height - wide), CornerRadius(round - wide / 2f), style = ring, alpha = a,
            )
        }
}

@Composable
fun StudioDeck(modifier: Modifier = Modifier) {
    // An opaque ground: the screen this covers must not show through the boards.
    Column(modifier.background(Palette.Night.copy(alpha = 1f)).swallowTaps().padding(horizontal = 16.dp, vertical = 12.dp)) {
        // Answered, the question stays as it was while the deck goes: the board never comes back for those frames.
        val left = Studio.left.takeIf { !Studio.open }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (!Studio.open) Studio.left = null } }
        if (Studio.leaving || left != null) { LeaveDeck(left); return@Column }
        DeckTabs()
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (Studio.tab) {
                Studio.Tab.Discover -> DiscoverDeck()
                Studio.Tab.Setups -> SetupsDeck()
                Studio.Tab.Parts -> {
                    val spot = StudioPlan.spot(Studio.spot)
                    val pointer = StudioPlan.pointer(Studio.spot, Studio.state())
                    BoardDeck(spot?.let { Tx.s(it.name) }.orEmpty(), spot?.glyph ?: Glyph.Grid, Tx.s(pointer ?: R.string.studio_parts_note), lit = Studio.level != Studio.Level.Spots)
                }
                Studio.Tab.Tune -> BoardDeck(Tx.s(R.string.tune_title), Glyph.Sliders, Tx.s(R.string.studio_tune_note), lit = true)
                Studio.Tab.Share -> BoardDeck(Tx.s(R.string.studio_tab_share), Glyph.Share, Tx.s(R.string.studio_share_note), lit = true)
            }
        }
        Spacer(Modifier.height(8.dp))
        DeckStatus()
        Spacer(Modifier.height(8.dp))
        DeckHints()
    }
}

/** Whether the draft holds anything not saved, and the two buttons that are always the same: X saves, Y takes back. */
@Composable
private fun DeckStatus() {
    val dirty = Studio.dirty
    val n = Studio.changes.size.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(if (dirty) Palette.Butter else Palette.Mint))
        ShrinkText(
            if (dirty) Tx.s(R.string.studio_unsaved, n) else Tx.s(R.string.studio_all_saved), MaterialTheme.typography.labelLarge, Modifier.weight(1f), maxLines = 1,
            color = if (dirty) Palette.textOn(Palette.Butter) else Palette.Muted,
        )
        if (Studio.canUndo) ButtonHint("Y", Tx.s(if (Studio.undone) R.string.apps_sketch_redo else R.string.grid_undo), Palette.Butter, onClick = { Studio.undoLast() })
        ButtonHint("X", Tx.s(R.string.studio_hint_save), if (dirty) Palette.Mint else Palette.Muted, onClick = { Studio.save() })
    }
}

/** Leaving with changes not saved: the home before and after, what changed, and the three answers. */
@Composable
private fun LeaveDeck(left: Studio.Left? = null) {
    val was = if (left != null) left.was else Studio.savedLook
    val now = left?.now ?: Store.allSettings.look
    val lines = left?.lines ?: Studio.changes
    val before = if (left != null) left.before else Studio.beforeShot
    val after = if (left != null) left.after else Studio.afterShot
    // One block in the middle of the deck: the two pictures as wide as the deck has room, each right under its title;
    // what changed under them; the answers a step under that, the hints a step under those.
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.Center) {
        Text(Tx.s(R.string.studio_leave_title), style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        Spacer(Modifier.height(12.dp))
        // The pictures come once, as they will stay: no sketch stands in for the moment the home's picture takes.
        val seen = androidx.compose.animation.core.animateFloatAsState(if (left != null || Studio.shotTried) 1f else 0f, androidx.compose.animation.core.tween(if (Motion.still) 0 else 120), label = "leave-pictures")
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = seen.value }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The home as it was saved and as it is now: its own picture, taken the same way both times.
            @Composable
            fun Picture(title: String, look: io.github.zahakj.tandem.data.Look, shot: Studio.Shot?) {
                val spec = remember(look) { Themes.resolve(look) }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    val shape = if (shot != null) shot.image.width.toFloat() / shot.image.height.coerceAtLeast(1) else 16f / 9f
                    Box(Modifier.fillMaxWidth().aspectRatio(shape).clip(PictureShape).background(spec.background)) {
                        if (shot != null) {
                            // A video wallpaper isn't in the picture: a still of it lies under the home.
                            if (!shot.whole) SceneWallpaper(look, spec)
                            androidx.compose.foundation.Image(shot.image, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                        } else LayoutPreview(look.homeLayout, Modifier.fillMaxSize(), rounded = false, look = look, theme = spec)
                    }
                }
            }
            // A sketch for both when either picture is missing, so the two are never drawn in different ways.
            val both = before != null && after != null
            if (was != null) Picture(Tx.s(R.string.studio_compare_before), was, before.takeIf { both })
            Picture(Tx.s(R.string.studio_after), now, after.takeIf { both })
        }
        Spacer(Modifier.height(12.dp))
        Text(Tx.s(R.string.studio_unsaved, lines.size.coerceAtLeast(1)), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        // Two columns of what changed, three lines each at most.
        val room = 6
        val told = lines.take(if (lines.size > room) room - 1 else room)
        val more = if (lines.size > room) Tx.s(R.string.studio_more, lines.size - (room - 1)) else null
        val cells = told.map { it to Palette.Text } + listOfNotNull(more?.let { it to Palette.Muted })
        cells.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { (text, ink) -> ShrinkText(text, MaterialTheme.typography.bodyMedium, Modifier.weight(1f), maxLines = 1, color = ink) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                Triple(R.string.studio_hint_save, Palette.Mint, 0), Triple(R.string.studio_leave_discard, Palette.Peach, 1), Triple(R.string.studio_leave_stay, Palette.Lavender, 2),
            ).forEach { (label, color, i) ->
                val focused = Studio.leaveAt == i
                Box(
                    Modifier.weight(1f).height(52.dp).deckFocus(focused, color).clip(TileShape).background(if (focused) color.copy(alpha = 0.3f) else Palette.Card)
                        .swallowTaps { Studio.leaveWith(i) }.padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { ShrinkText(Tx.s(label), MaterialTheme.typography.titleMedium, maxLines = 1, color = Palette.Text, textAlign = TextAlign.Center) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.9f)).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        ) {
            ButtonHint("A", Tx.s(R.string.common_choose), Palette.Mint, onClick = { Studio.leaveWith(Studio.leaveAt) })
            ButtonHint("B", Tx.s(R.string.studio_leave_stay), Palette.Lavender, onClick = { Studio.leaveWith(2) })
        }
    }
}

/** The tabs, the one on show lit, between L1 and R1. */
@Composable
private fun DeckTabs() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ButtonHint("L1", "", Palette.Lavender, onClick = { Studio.stepTab(-1) })
        Studio.Tab.entries.forEach { t ->
            val on = t == Studio.tab
            // The glyph over the name: five names side by side have a fifth of the screen each, and a name beside
            // its glyph was cut short (Discover, Fine-tune). ShrinkText takes a long one down a size before cutting.
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (on) Palette.Accent else Palette.Card.copy(alpha = 0.7f))
                    .swallowTaps { Studio.goTab(t) }.padding(horizontal = 4.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(16.dp)) { GlyphIcon(t.glyph, if (on) Palette.OnAccent else Palette.Muted) }
                Spacer(Modifier.height(2.dp))
                ShrinkText(Tx.s(t.title), MaterialTheme.typography.labelMedium, color = if (on) Palette.OnAccent else Palette.Text, maxLines = 1)
            }
        }
        ButtonHint("R1", "", Palette.Lavender, onClick = { Studio.stepTab(1) })
    }
}

/** A board of knobs under its title; the knob held opens over it as its strip of options. */
@Composable
private fun BoardDeck(title: String, glyph: Glyph, note: String, lit: Boolean) {
    val rows = Studio.rows()
    val held = if (Studio.level == Studio.Level.Adjust) Studio.row() else null
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.height(if (held == null) FocusPictureHeight else 72.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // The mark and the title on one centre line; the help under both, from the same edge.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphChip(glyph, Palette.Accent, 32.dp, round = true)
                    Spacer(Modifier.width(10.dp))
                    ShrinkText(title, MaterialTheme.typography.titleLarge, Modifier.weight(1f), maxLines = 1, color = Palette.Text)
                }
                Spacer(Modifier.height(4.dp))
                // A row's help was written for Settings; where the Studio's buttons do other things it has its own.
                val about = held ?: (if (lit) Studio.row() else null)
                ShrinkText(
                    about?.let { r -> (StudioPlan.where(r.en, Store.settings.look.homeLayout) ?: StudioPlan.help[r.en])?.let { Tx.s(it) } ?: r.help?.takeIf { it.isNotBlank() } } ?: note,
                    MaterialTheme.typography.bodySmall, Modifier.height(36.dp), maxLines = 2, color = Palette.Muted,
                )
            }
            // What the row under the highlight looks like as it is set now; held, its options have their own.
            if (held == null && lit) Studio.row()?.let { FocusPicture(it) }
        }
        Spacer(Modifier.height(8.dp))
        when {
            held != null && held.en == DockPicker.ROW -> HeldDock(held)
            held != null && held.en == BarPicker.ROW -> HeldBar(held)
            held != null -> HeldKnob(held)
            rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(Tx.s(R.string.studio_part_empty), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center)
            }
            else -> Board(rows, if (lit) Studio.knob else -1)
        }
    }
}

@Composable
private fun Board(rows: List<SettingRow>, at: Int) {
    // Two whole lines at a time, as tall as the deck has room for: no line is ever half in view. The highlight going
    // past the second line turns to the next two; the marks under the board say which pair is on show.
    val lines = rows.chunked(StudioPlan.COLUMNS)
    val pages = lines.chunked(BOARD_LINES)
    // Another part's board starts at its own first page.
    val turned = remember(Studio.tab, Studio.spot) { IntArray(1) }
    if (at >= 0) turned[0] = at / (StudioPlan.COLUMNS * BOARD_LINES)
    val page = turned[0].coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        val marks = if (pages.size > 1) 18.dp else 0.dp
        val tall = ((maxHeight - marks - 8.dp - 10.dp * (BOARD_LINES - 1)) / BOARD_LINES).coerceIn(96.dp, 150.dp)
        Column(Modifier.fillMaxSize().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            pages.getOrNull(page).orEmpty().forEachIndexed { l, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEachIndexed { i, row -> KnobTile(row, focused = (page * BOARD_LINES + l) * StudioPlan.COLUMNS + i == at, tall = tall) }
                    repeat(StudioPlan.COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (pages.size > 1) Row(Modifier.align(Alignment.BottomCenter).height(marks), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            pages.forEachIndexed { i, p ->
                val on = i == page
                Box(
                    Modifier.size(if (on) 18.dp else 7.dp, 7.dp).clip(CircleShape).background(if (on) Palette.Accent else Palette.Muted.copy(alpha = 0.45f))
                        .swallowTaps { p.firstOrNull()?.firstOrNull()?.let { Studio.focusKnob(it.en) } },
                )
            }
        }
    }
}

/** How many lines of a board show at a time. */
private const val BOARD_LINES = 2

private val FocusPictureHeight = 76.dp

/** The row under the highlight as it is set now, drawn beside the board's title: a switch's picture changes as it flips. */
@Composable
private fun FocusPicture(row: SettingRow) {
    val flip = row.toggle?.let { on -> Pictures.toggles[row.en]?.let { p -> on to p } }
    val look = row.optionLook
    val selected = row.selected
    val preview = row.preview
    if (row.en in StudioPlan.heard) return
    if (flip == null && (look == null || selected == null) && (preview == null || row.toggle != null)) return
    Spacer(Modifier.width(10.dp))
    Box(Modifier.size(FocusPictureHeight * 1.6f, FocusPictureHeight).clip(PictureShape).background(Palette.NightDeep), contentAlignment = Alignment.Center) {
        when {
            flip != null -> flip.second(flip.first)
            look != null && selected != null -> look(selected)
            preview != null -> preview()
        }
    }
}

/** How far a tile's name or value shrinks before a letter of it is cut. */
private const val TileTextLeast = 0.55f

/** One knob on a board: a picture of what it is set to, its name and its value. */
@Composable
private fun RowScope.KnobTile(row: SettingRow, focused: Boolean, tall: androidx.compose.ui.unit.Dp = 132.dp) {
    Column(
        Modifier.weight(1f).height(tall).testTag(PictureFit.TILE).deckFocus(focused).clip(TileShape).background(Palette.Card.copy(alpha = if (focused) 1f else 0.82f))
            .swallowTaps { Studio.tapKnob(row.en) }.padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).pictureBox(row.fillsPicture).clip(PictureShape).background(Palette.NightDeep.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            KnobPicture(row)
        }
        Spacer(Modifier.height(6.dp))
        // A long name takes a second line, a little smaller, before a letter of it is lost; the block keeps its
        // height either way, so every tile on a board has the same picture.
        // Its room grows with the text size the handheld is set to, and the picture gives way.
        Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { 30.sp.toDp() }), contentAlignment = Alignment.CenterStart) {
            ShrinkText(row.label, MaterialTheme.typography.labelLarge, maxLines = 2, minScale = TileTextLeast, color = Palette.Text)
        }
        ShrinkText(row.shownValue.ifEmpty { row.aLabel }, MaterialTheme.typography.labelSmall, maxLines = 1, minScale = TileTextLeast, color = Palette.Muted)
    }
}

/** Whether the row's picture is a miniature that fills its box (an option's own look), not a drawing set in it. */
private val SettingRow.fillsPicture: Boolean get() = toggle == null && optionLook != null && selected != null && en !in TileDrawn

/**
 * Rows whose options all show the grid: on the board each has a drawing of what it changes instead (the grid's size, the
 * way it scrolls), so no two tiles there are the same picture as Home layout's.
 */
private val TileDrawn = setOf("Icon size", "Scrolling")

/** What a knob is set to, as a picture: its option's own miniature or drawing, a switch, a ladder, or its glyph. */
@Composable
private fun KnobPicture(row: SettingRow) {
    val look = row.optionLook
    val art = row.optionArt
    val selected = row.selected
    when {
        row.toggle != null -> FitPicture {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.icon?.let { GlyphChip(it, if (row.toggle) row.color else Palette.Muted, 34.dp, round = true) }
                Toggle(row.toggle, row.color)
            }
        }
        row.en in TileDrawn && selected != null -> FitPicture {
            if (row.en == "Icon size") IconSizeScene(row.color) else GridScrollScene(selected, row.color)
        }
        look != null && selected != null -> look(selected)
        art != null && selected != null -> FitPicture(most = 2.4f) { art(selected, Palette.textOn(row.color)) }
        row.slider != null -> Box(Modifier.fillMaxSize().padding(PictureFit.Clear), contentAlignment = Alignment.Center) {
            Ladder(row, Modifier.testTag(PictureFit.INK).fillMaxWidth(0.7f).fillMaxHeight(0.8f))
        }
        else -> row.icon?.let { FitGlyph(it, row.color) }
    }
}

/**
 * A number as a ladder: one bar for each step it has (Dials), lit up to the step it is on, so a press always lights
 * or dims exactly one. Never a bare slider.
 */
@Composable
private fun Ladder(row: SettingRow, modifier: Modifier) {
    val steps = Dials.of[row.en]
    val n = (steps?.count ?: 12).coerceIn(2, 40)
    val at = steps?.at ?: Math.round((row.slider ?: 0f) * (n - 1))
    val color = row.color
    val dim = Palette.Muted.copy(alpha = 0.28f)
    Canvas(modifier.mirroredInRtl()) {
        val gap = size.width / n * 0.3f
        val w = size.width / n - gap
        for (i in 0 until n) {
            val h = size.height * (0.25f + 0.75f * (i + 1) / n)
            drawRoundRect(if (i <= at) color else dim, Offset(i * (w + gap) + gap / 2, size.height - h), Size(w, h), CornerRadius(w / 2.5f))
        }
    }
}

/** The knob held: its options as a strip of pictures (or a dial's ladder), the one the D-pad is on lit. */
@Composable
private fun HeldKnob(row: SettingRow) {
    val options = row.options
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            row.icon?.let { GlyphChip(it, row.color, 30.dp); Spacer(Modifier.width(8.dp)) }
            Text(row.label, Modifier.weight(1f, fill = false).alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp))
            Text(
                options?.getOrNull(Studio.option)?.second ?: row.pickerExtra?.first?.takeIf { options != null } ?: row.value,
                Modifier.weight(1f, fill = false).alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = Palette.textOn(row.color, Palette.NightDeep),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (options == null) {
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // Mirrored with the row in right to left: each arrow points out, away from the dial.
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                ButtonHint(if (rtl) "▶" else "◀", "", row.color, onClick = { Studio.tapDial(-1) })
                Box(Modifier.weight(1f).fillMaxHeight(0.7f).clip(TileShape).background(Palette.Card).padding(22.dp)) {
                    Ladder(row, Modifier.fillMaxSize())
                }
                ButtonHint(if (rtl) "◀" else "▶", "", row.color, onClick = { Studio.tapDial(1) })
            }
            return@Column
        }
        val state = rememberLazyListState()
        KeepInView(state, Studio.option, room = 60.dp)
        val look = row.optionLook
        val art = row.optionArt
        val extra = row.pickerExtra
        val replays = row.en in StudioPlan.motion
        LazyRow(
            Modifier.fillMaxWidth().weight(1f).fadingEdges(state, horizontal = true, dpad = false), state = state,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(options, key = { _, o -> o.first }) { i, (id, label) ->
                OptionCard(label, row.optionDetails?.get(id), focused = i == Studio.option, inUse = id == row.selected, color = row.color, bleed = look != null, onTap = { Studio.tapOption(i) }) {
                    when {
                        look != null -> if (replays && i == Studio.option) Replaying { look(id) } else look(id)
                        art != null -> FitPicture(most = 3.4f) { art(id, Palette.textOn(row.color)) }
                        else -> Text(
                            label, Modifier.padding(10.dp).testTag(PictureFit.INK), style = MaterialTheme.typography.titleLarge, color = Palette.textOn(row.color),
                            maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (extra != null) item(key = "#extra") {
                OptionCard(extra.first, null, focused = Studio.option == options.size, inUse = false, color = row.color, bleed = false, onTap = { Studio.tapOption(options.size) }) {
                    FitGlyph(Glyph.Plus, row.color)
                }
            }
        }
    }
}

/** Starts [content] afresh every few seconds, so a movement that plays once plays for as long as it is looked at. */
@Composable
private fun Replaying(content: @Composable () -> Unit) {
    val beat = androidx.compose.runtime.produceState(0) { while (true) { kotlinx.coroutines.delay(2600); value++ } }
    androidx.compose.runtime.key(beat.value) { content() }
}

@Composable
private fun OptionCard(label: String, detail: String?, focused: Boolean, inUse: Boolean, color: Color, bleed: Boolean, onTap: () -> Unit, picture: @Composable () -> Unit) {
    Column(
        Modifier.width(196.dp).fillMaxHeight().testTag(PictureFit.TILE).deckFocus(focused).clip(TileShape).background(Palette.Card.copy(alpha = if (focused) 1f else 0.82f))
            .swallowTaps(onTap).padding(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).pictureBox(bleed).clip(PictureShape).background(Palette.NightDeep.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            picture()
        }
        Spacer(Modifier.height(6.dp))
        // The mark of what is on stands beside the name: over the picture it covered a part of it.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ShrinkText(label, MaterialTheme.typography.titleSmall, maxLines = 2, minScale = TileTextLeast, color = Palette.Text) }
            if (inUse) { Spacer(Modifier.width(6.dp)); InUseDot(color) }
        }
        if (detail != null) ShrinkText(detail, MaterialTheme.typography.labelSmall, maxLines = 2, minScale = TileTextLeast, color = Palette.Muted)
    }
}

/** The mark of what is on now: a dot in the accent with a rim, readable over any picture. */
@Composable
private fun InUseDot(color: Color, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    Box(modifier.size(size).clip(CircleShape).background(Palette.NightDeep).padding(2.dp).clip(CircleShape).background(color))
}

// --- Discover -----------------------------------------------------------------------------------------------------

/** The rails of looks: each card a live miniature in its own theme, with your own systems on it. */
@Composable
private fun DiscoverDeck() {
    // Nothing here reads which card the D-pad is on: a move recomposes the two cards whose ring changes and the line
    // under the rails, and holding the D-pad glides.
    val rails = StudioLooks.rails()
    val state = rememberLazyListState()
    RailInView(state)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).fadingEdges(state, dpad = false), state = state, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(rails, key = { _, r -> r.id }) { ri, r ->
                Column {
                    Text(r.title, Modifier.padding(start = 8.dp, top = 4.dp), style = MaterialTheme.typography.labelLarge, color = Palette.Muted, maxLines = 1)
                    val row = rememberLazyListState()
                    CardInView(row, r.id)
                    LazyRow(
                        Modifier.fillMaxWidth().fadingEdges(row, horizontal = true, dpad = false), state = row,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(r.cards, key = { _, c -> c.key }) { ci, c ->
                            val focused by remember(r.id, ri, ci) { androidx.compose.runtime.derivedStateOf { Studio.rail == ri && (Studio.cardAt[r.id] ?: 0) == ci } }
                            LookCard(c, ri, ci, focused = focused, tried = Studio.trying == c.key)
                        }
                    }
                }
            }
        }
        CardDetail()
    }
}

@Composable
private fun RailInView(state: androidx.compose.foundation.lazy.LazyListState) {
    KeepInView(state, Studio.rail)
}

@Composable
private fun CardInView(state: androidx.compose.foundation.lazy.LazyListState, rail: String) {
    KeepInView(state, Studio.cardAt[rail] ?: 0, room = 60.dp)
}

/** What the card in focus is, in a line or two. */
@Composable
private fun CardDetail() {
    ShrinkText(Studio.focusedCard()?.detail.orEmpty(), MaterialTheme.typography.bodySmall, Modifier.padding(horizontal = 8.dp).height(34.dp), maxLines = 2, minScale = TileTextLeast, color = Palette.Muted)
}

@Composable
private fun LookCard(c: StudioLooks.Card, rail: Int, at: Int, focused: Boolean, tried: Boolean) {
    // A card's theme, and whether it is the look in use, are worked out once per look.
    val now = Store.allSettings.look
    val spec = c.specFor(now)
    val inUse = remember(c, now) { c.inUse(now) }
    val accent = spec?.accent ?: Palette.Accent
    Column(Modifier.width(184.dp).height(142.dp).testTag(PictureFit.TILE).deckFocus(focused, accent).clip(TileShape).background(spec?.card ?: Palette.Card).swallowTaps { Studio.tapCard(rail, at) }) {
        // The miniature is of the look the card gives: the home it would put on.
        val gives = remember(c, now) { c.change?.invoke(now) }
        Box(Modifier.fillMaxWidth().weight(1f).pictureBox(bleed = spec != null && gives != null), contentAlignment = Alignment.Center) {
            // Only the look that is on the home moves: a miniature set going as the highlight passes costs a frame.
            // In a layer of its own: the ring fading in over the card draws the card again, not this picture.
            if (spec != null && gives != null) ThemeMiniature(gives, Modifier.fillMaxSize().graphicsLayer(), moving = tried, spec = spec)
            else FitGlyph(c.glyph, Palette.Accent)
            if (tried) Text(
                Tx.s(R.string.studio_trying), Modifier.align(Alignment.TopStart).padding(6.dp).darkChip().padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = Palette.OnChip, maxLines = 1,
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ShrinkText(c.name, MaterialTheme.typography.labelLarge, maxLines = 1, minScale = TileTextLeast, color = spec?.text ?: Palette.Text)
                ShrinkText(c.sub, MaterialTheme.typography.labelSmall, maxLines = 1, minScale = TileTextLeast, color = spec?.muted ?: Palette.Muted)
            }
            if (!tried && inUse) InUseDot(accent, size = 11.dp)
        }
    }
}

// --- Setups -------------------------------------------------------------------------------------------------------

@Composable
private fun SetupsDeck() {
    val cards = StudioLooks.setups()
    val at = Studio.setupAt.coerceIn(0, (cards.size - 1).coerceAtLeast(0))
    val state = rememberLazyListState()
    val lines = cards.chunked(StudioPlan.COLUMNS)
    KeepInView(state, at / StudioPlan.COLUMNS)
    Column(Modifier.fillMaxSize()) {
        ShrinkText(Tx.s(R.string.studio_setup_replaces), MaterialTheme.typography.bodySmall, Modifier.padding(horizontal = 8.dp), maxLines = 2, color = Palette.Muted)
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).fadingEdges(state, dpad = false), state = state,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(lines, key = { _, line -> line.first().key }) { l, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEachIndexed { i, c -> SetupTile(c, focused = l * StudioPlan.COLUMNS + i == at) { Studio.tapSetup(l * StudioPlan.COLUMNS + i) } }
                    repeat(StudioPlan.COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        ShrinkText(cards.getOrNull(at)?.detail.orEmpty(), MaterialTheme.typography.bodySmall, Modifier.padding(horizontal = 8.dp).height(34.dp), maxLines = 2, minScale = TileTextLeast, color = Palette.Muted)
    }
}

/** A whole home as a tile: a sketch of its layout in its own theme, its name, and a dot while it is the one on. */
@Composable
private fun RowScope.SetupTile(c: StudioLooks.SetupCard, focused: Boolean, onTap: () -> Unit) {
    val spec = remember(c.key, c.look, c.theme) { c.look?.let { Themes.resolve(it) } ?: c.theme }
    Column(Modifier.weight(1f).height(142.dp).testTag(PictureFit.TILE).deckFocus(focused, c.color).clip(TileShape).background(spec?.card ?: Palette.Card).swallowTaps(onTap)) {
        Box(Modifier.fillMaxWidth().weight(1f).pictureBox(bleed = true), contentAlignment = Alignment.Center) {
            if (c.look != null) LayoutPreview(c.layout, Modifier.fillMaxSize(), rounded = false, look = c.look, theme = spec)
            else LayoutPreview(c.layout, Modifier.fillMaxSize(), rounded = false, sketch = c.sketch, theme = c.theme)
            c.glyph?.let { g ->
                Box(Modifier.fillMaxSize().background(Palette.Night.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) { FitGlyph(g, c.color) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                ShrinkText(c.name, MaterialTheme.typography.labelLarge, maxLines = 1, minScale = TileTextLeast, color = spec?.text ?: Palette.Text)
                ShrinkText(c.kind, MaterialTheme.typography.labelSmall, maxLines = 1, minScale = TileTextLeast, color = spec?.muted ?: Palette.Muted)
            }
            if (c.inUse()) InUseDot(c.color, size = 11.dp)
        }
    }
}

// --- Buttons ------------------------------------------------------------------------------------------------------

/** What the buttons do right now, each one tappable. */
@Composable
private fun DeckHints() {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Palette.Card.copy(alpha = 0.9f)).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
    ) {
        if (Studio.comparing) {
            Text(Tx.s(R.string.studio_compare_before), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = Palette.Butter, maxLines = 1)
            ButtonHint("A", Tx.s(R.string.studio_compare_back), Palette.Mint, onClick = { Studio.tapCompare() })
            return@Row
        }
        val a: String
        val b: String
        // Read through a derived state: the hints change when the answer does, not on every move.
        val wears by remember { androidx.compose.runtime.derivedStateOf { Studio.focusedCard()?.change != null } }
        when {
            Studio.tab == Studio.Tab.Discover -> {
                a = Tx.s(if (wears) R.string.studio_hint_wear else R.string.settings_a_open)
                b = Tx.s(if (Studio.trying != null) R.string.studio_hint_take_off else R.string.common_close)
            }
            Studio.tab == Studio.Tab.Setups -> { a = Tx.s(R.string.studio_hint_put_on); b = Tx.s(R.string.common_close) }
            Studio.tab == Studio.Tab.Parts && Studio.level == Studio.Level.Spots -> { a = Tx.s(R.string.settings_a_open); b = Tx.s(R.string.common_close) }
            Studio.holdsDock -> {
                a = Tx.s(if (DockPicker.onDock(LocalContext.current)) R.string.studio_dock_remove else R.string.studio_dock_add)
                b = Tx.s(R.string.studio_dock_done)
            }
            Studio.holdsBar -> {
                a = Tx.s(if (BarPicker.shown()) R.string.menus_keyboard_hide else R.string.menus_keyboard_show)
                b = Tx.s(R.string.studio_dock_done)
            }
            Studio.level == Studio.Level.Adjust -> { a = Tx.s(R.string.studio_hint_keep); b = Tx.s(R.string.studio_hint_put_back) }
            else -> {
                val row = Studio.row()
                a = if (row != null && row.toggle == null && (row.options != null || row.onLeft != null)) Tx.s(R.string.studio_hint_try) else row?.aLabel ?: Tx.s(R.string.settings_a_open)
                b = Tx.s(if (Studio.tab == Studio.Tab.Parts) R.string.studio_hint_parts else R.string.common_close)
            }
        }
        if (Studio.holdsDock) { if (DockPicker.onDock(LocalContext.current)) ButtonHint("L1 R1", Tx.s(R.string.studio_dock_move), Palette.Sky) }
        else if (Studio.level == Studio.Level.Adjust && Studio.onBoard && !Studio.holdsBar) ButtonHint("◀▶", Tx.s(R.string.studio_hint_try), Palette.Sky)
        // Nothing to choose, nothing to press.
        if (Studio.level == Studio.Level.Adjust || Studio.row()?.fixed != true) ButtonHint("A", a, Palette.Mint, onClick = { Studio.tapA() })
        ButtonHint("Select", Tx.s(R.string.studio_compare_before), Palette.Butter, onClick = { Studio.tapCompare() })
        ButtonHint("B", b, Palette.Lavender, onClick = { Studio.tapB() })
    }
}

/** Bar icons, held: the system bar's buttons in its order, the ones put away faint ([BarPicker]). */
@Composable
private fun HeldBar(row: SettingRow) {
    val all = BarPicker.list()
    val at = all.indexOf(BarPicker.at).coerceAtLeast(0)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            row.icon?.let { GlyphChip(it, row.color, 30.dp); Spacer(Modifier.width(8.dp)) }
            Text(row.label, Modifier.weight(1f, fill = false).alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp))
            Text(row.value, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = Palette.textOn(row.color, Palette.NightDeep), maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
        val state = rememberLazyListState()
        KeepInView(state, at, room = 60.dp)
        LazyRow(
            Modifier.fillMaxWidth().weight(1f).fadingEdges(state, horizontal = true, dpad = false), state = state,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(all, key = { _, id -> id }) { i, id ->
                val on = BarPicker.shown(id)
                val ink by animateFloatAsState(if (on) 1f else 0.35f, Motion.fade(160), label = "bar-icon")
                OptionCard(
                    SystemBar.item(id)?.title.orEmpty(), null, focused = i == at, inUse = on, color = row.color, bleed = false,
                    onTap = { Studio.tapBarIcon(id) },
                ) { FitPicture { Box(Modifier.graphicsLayer { alpha = ink }.testTag(PictureFit.INK)) { BarButton(id, 52.dp) } } }
            }
        }
    }
}

/** Choose dock apps, held: the dock's apps in their order, a line, then every other app ([DockPicker]). */
@Composable
private fun HeldDock(row: SettingRow) {
    val ctx = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val saved = io.github.zahakj.tandem.data.HomeStore.settings.dock
    val dock = Dock.pinned(ctx)
    val all = DockPicker.order(dock, DockPicker.apps.map { it.pkg })
    val at = all.indexOf(DockPicker.at).coerceAtLeast(0)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            row.icon?.let { GlyphChip(it, row.color, 30.dp); Spacer(Modifier.width(8.dp)) }
            Text(row.label, Modifier.weight(1f, fill = false).alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp))
            Text(
                Tx.p(R.plurals.home_play_dock_count, dock.size), Modifier.weight(1f, fill = false).alignByBaseline(),
                style = MaterialTheme.typography.titleMedium, color = Palette.textOn(row.color, Palette.NightDeep), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        val state = rememberLazyListState()
        // The line between the two groups is an item too.
        KeepInView(state, if (at >= dock.size) at + 1 else at, room = 60.dp)
        LazyRow(
            Modifier.fillMaxWidth().weight(1f).fadingEdges(state, horizontal = true, dpad = false), state = state,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            all.forEachIndexed { i, key ->
                if (i == dock.size) item(key = "#line") {
                    Box(Modifier.fillMaxHeight().padding(vertical = 14.dp).width(2.dp).clip(CircleShape).background(Palette.Muted.copy(alpha = 0.4f)))
                }
                item(key = key) {
                    val on = i < dock.size
                    OptionCard(
                        DockPicker.label(ctx, key), if (on) Tx.numbers((i + 1).toString()) else null, focused = i == at, inUse = on, color = row.color, bleed = false,
                        onTap = { Studio.tapDockApp(key) },
                    ) { FitPicture { AppIcon(key, Modifier.size(52.dp).testTag(PictureFit.INK)) } }
                }
            }
        }
    }
}
